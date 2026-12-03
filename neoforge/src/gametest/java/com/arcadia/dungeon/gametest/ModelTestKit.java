package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.archive.DeferredFiles;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelJson;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.model.ModelService;
import com.arcadia.dungeon.model.ModelSetup;
import com.arcadia.dungeon.net.ModelChunk;
import com.arcadia.dungeon.net.ModelUpload;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Aides des GameTests des modèles : service de test, joueurs factices (éditeurs ou non), paquets qu'ils reçoivent,
 * modèles et images d'essai.
 */
public final class ModelTestKit {

    private ModelTestKit() {}

    static final AtomicInteger NAMES = new AtomicInteger();

    static final Set<UUID> EDITORS = ConcurrentHashMap.newKeySet();

    static final Map<UUID, List<CustomPacketPayload>> SENT = new ConcurrentHashMap<>();

    // ---------------------------------------------------------------- outils

    static ModelService service() {
        ModelService service = ModelSetup.service();
        service.sender((player, payload) ->
                SENT.computeIfAbsent(player.getUUID(), id -> new CopyOnWriteArrayList<>()).add(payload));
        service.mayEdit(player -> EDITORS.contains(player.getUUID()));
        return service;
    }

    static ServerPlayer player(GameTestHelper helper, boolean editor) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "mo_" + NAMES.incrementAndGet()));
        if (editor) {
            EDITORS.add(player.getUUID());
        }
        return player;
    }

    static void cleanup(MinecraftServer server, ModelService service, String id) {
        service.reset(server, "test", id);
        DeferredFiles.flush();
    }

    static <T> T last(ServerPlayer player, Class<T> type) {
        List<CustomPacketPayload> sent = SENT.getOrDefault(player.getUUID(), List.of());
        for (int i = sent.size() - 1; i >= 0; i--) {
            if (type.isInstance(sent.get(i))) {
                return type.cast(sent.get(i));
            }
        }
        return null;
    }

    /** Ce que le client aurait après les morceaux reçus : JSON et PNG du modèle, ou {@code null} (absent, retiré). */
    static byte[][] received(ServerPlayer player, String id) {
        ModelChunk.Assembly assembly = null;
        int revision = -1;
        byte[][] current = null;
        for (CustomPacketPayload payload : SENT.getOrDefault(player.getUUID(), List.of())) {
            if (!(payload instanceof ModelChunk chunk) || !chunk.id().equals(id)) {
                continue;
            }
            if (chunk.total() == 0) {
                current = null;
                assembly = null;
                continue;
            }
            if (assembly == null || revision != chunk.revision()) {
                assembly = new ModelChunk.Assembly(chunk.total(), chunk.jsonLength(), chunk.rawLength());
                revision = chunk.revision();
            }
            if (assembly.add(chunk.index(), chunk.data()) && assembly.complete()) {
                current = assembly.finish();
                assembly = null;
            }
        }
        return current;
    }

    static boolean decodes(ModelUpload upload) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeUtf(upload.id());
            buf.writeVarInt(upload.index());
            buf.writeVarInt(upload.total());
            buf.writeVarInt(upload.jsonLength());
            buf.writeLong(upload.base());
            buf.writeByteArray(upload.data());
            ModelUpload.CODEC.decode(buf);
            return true;
        } catch (RuntimeException e) {
            return false;
        } finally {
            buf.release();
        }
    }

    static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    /** Le même JSON, allongé par des espaces (toujours valide) jusqu'à {@code size} octets. */
    static byte[] padded(byte[] json, int size) {
        if (json.length >= size) {
            return json;
        }
        // Blancs tirés au hasard (graine fixe) : le remplissage ne disparaît pas à la compression de l'envoi.
        byte[] out = Arrays.copyOf(json, size);
        byte[] blanks = {' ', '\t', '\n', '\r'};
        java.util.Random random = new java.util.Random(size);
        for (int i = json.length; i < size; i++) {
            out[i] = blanks[random.nextInt(blanks.length)];
        }
        return out;
    }

    static byte[] giantHeader(byte[] png) {
        byte[] out = png.clone();
        out[16] = 0x7F;
        out[20] = 0x7F;
        return out;
    }

    static String tooManyBones() {
        StringBuilder s = new StringBuilder("{\"schema_version\": 1, \"texture\": {\"width\": 128, \"height\": 128},"
                + " \"bones\": [{\"name\": \"root\", \"parent\": \"\"}");
        for (int i = 0; i < ModelLimits.MAX_BONES; i++) {
            s.append(", {\"name\": \"b").append(i).append("\", \"parent\": \"root\"}");
        }
        return s.append("]}").toString();
    }

    /** Modèle par défaut livré avec le mod. */
    static byte[] json(String id) {
        byte[] bytes = resource("/assets/arcadia_dungeon/arcadia_models/" + id + ".json");
        ModelDefinition model = ModelJson.parse(bytes);
        if (model.bones().isEmpty()) {
            throw new AssertionError("modèle par défaut vide : " + id);
        }
        return bytes;
    }

    static byte[] png(String id) {
        String path = id.startsWith("trap_") ? "trap/" + id.substring(5)
                : id.startsWith("chest_") ? "chest/" + id.substring(6)
                : id.equals("engineer_turret") ? "turret" : id;
        return resource("/assets/arcadia_dungeon/textures/entity/" + path + ".png");
    }

    static byte[] resource(String path) {
        try (InputStream in = ModelGameTests.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new AssertionError("ressource absente : " + path);
            }
            return in.readAllBytes();
        } catch (IOException e) {
            throw new AssertionError(e.getMessage(), e);
        }
    }
}
