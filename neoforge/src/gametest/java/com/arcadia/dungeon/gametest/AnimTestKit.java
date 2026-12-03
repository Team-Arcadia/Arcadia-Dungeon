package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.archive.DeferredFiles;
import com.arcadia.dungeon.core.anim.AnimJson;
import com.arcadia.dungeon.model.AnimService;
import com.arcadia.dungeon.model.ModelService;
import com.arcadia.dungeon.model.ModelSetup;
import com.arcadia.dungeon.net.AnimSync;
import com.arcadia.dungeon.net.AnimUpload;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

/**
 * Aides des GameTests des clips d'animation : service de test, joueurs factices (éditeurs ou non), paquets qu'ils
 * reçoivent, clips d'essai.
 */
public final class AnimTestKit {

    private AnimTestKit() {}

    static final AtomicInteger NAMES = new AtomicInteger();

    static final Set<UUID> EDITORS = ConcurrentHashMap.newKeySet();

    static final Map<UUID, List<CustomPacketPayload>> SENT = new ConcurrentHashMap<>();

    // ---------------------------------------------------------------- outils

    static AnimService service() {
        ModelService service = ModelSetup.service();
        service.sender((player, payload) ->
                SENT.computeIfAbsent(player.getUUID(), id -> new CopyOnWriteArrayList<>()).add(payload));
        service.mayEdit(player -> EDITORS.contains(player.getUUID()));
        return service.anims();
    }

    static ServerPlayer player(GameTestHelper helper, boolean editor) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "an_" + NAMES.incrementAndGet()));
        if (editor) {
            EDITORS.add(player.getUUID());
        }
        return player;
    }

    static void cleanup(MinecraftServer server, AnimService anims, String model) {
        anims.resetAll(server, "test", model);
        DeferredFiles.flush();
    }

    static long count(Path folder) throws IOException {
        if (!Files.isDirectory(folder)) {
            return 0;
        }
        try (Stream<Path> list = Files.list(folder)) {
            return list.filter(p -> p.getFileName().toString().endsWith(".json")).count();
        }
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

    static int sent(ServerPlayer player, Class<?> type) {
        int count = 0;
        for (CustomPacketPayload payload : SENT.getOrDefault(player.getUUID(), List.of())) {
            if (type.isInstance(payload)) {
                count++;
            }
        }
        return count;
    }

    /**
     * Ce que le client aurait après les morceaux reçus, selon la règle de {@code ModelClient} (le rang 0 recommence
     * l'assemblage, {@code total} 0 retire) : le JSON du clip, ou {@code null} (absent, retiré).
     */
    static byte[] received(ServerPlayer player, String model, String state) {
        AnimSync.Assembly assembly = null;
        byte[] current = null;
        for (CustomPacketPayload payload : SENT.getOrDefault(player.getUUID(), List.of())) {
            if (!(payload instanceof AnimSync chunk) || !chunk.model().equals(model) || !chunk.state().equals(state)) {
                continue;
            }
            if (chunk.total() == 0) {
                current = null;
                assembly = null;
                continue;
            }
            if (assembly == null || chunk.index() == 0 || !assembly.matches(chunk.total(), chunk.rawLength())) {
                if (chunk.index() != 0) {
                    assembly = null;
                    continue;
                }
                assembly = new AnimSync.Assembly(chunk.total(), chunk.rawLength());
            }
            if (!assembly.add(chunk.index(), chunk.data())) {
                assembly = null;
            } else if (assembly.complete()) {
                current = assembly.finish();
                assembly = null;
            }
        }
        return current;
    }

    /** Vrai si le paquet, écrit sans les bornes de l'émetteur, passe le décodage du serveur. */
    static boolean decodes(AnimUpload upload) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeUtf(upload.model());
            buf.writeUtf(upload.state());
            buf.writeVarInt(upload.index());
            buf.writeVarInt(upload.total());
            buf.writeByteArray(upload.data());
            AnimUpload.CODEC.decode(buf);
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

    /** Petit clip valide pour ce modèle (vérifié par le cœur avant de servir). */
    static byte[] clip(String model) {
        byte[] json = bytes("{\"schema_version\": 1, \"model\": \"" + model + "\", \"length\": 20, \"end\": \"loop\","
                + " \"layers\": []}");
        AnimJson.parse(json);
        return json;
    }
}
