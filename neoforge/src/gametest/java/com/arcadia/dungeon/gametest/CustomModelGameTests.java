package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.admin.AdminService;
import com.arcadia.dungeon.archive.DatapackExport;
import com.arcadia.dungeon.archive.DatapackImport;
import com.arcadia.dungeon.archive.DatapackWriter;
import com.arcadia.dungeon.archive.DeferredFiles;
import com.arcadia.dungeon.core.admin.ContentOverrides.Kind;
import com.arcadia.dungeon.core.enemy.EnemyWriter;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelJson;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.model.ModelTemplates;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.model.CustomModels;
import com.arcadia.dungeon.model.ModelDummies;
import com.arcadia.dungeon.model.ModelService;
import com.arcadia.dungeon.model.ModelSetup;
import com.arcadia.dungeon.model.ModelStore;
import com.arcadia.dungeon.net.ModelChunk;
import com.arcadia.dungeon.net.ModelResult;
import com.arcadia.dungeon.net.ModelUpload;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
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
import java.util.zip.CRC32;
import java.util.zip.Deflater;

/**
 * Modèles personnalisés (créés de zéro dans l'Atelier) : création acceptée et refusée, identifiant en double,
 * plafond, suppression refusée tant qu'un ennemi le porte, attribution à un ennemi par le configurateur et repli,
 * synchro à la connexion, fichiers du monde et relecture, export puis import, mannequin. Espace
 * {@code -Pgametests=models}.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_models")
@PrefixGameTestTemplate(false)
public final class CustomModelGameTests {

    private static final String SOLDIER = "arcadia_dungeon:sanctum_soldier";
    private static final AtomicInteger NAMES = new AtomicInteger();
    private static final Set<UUID> EDITORS = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, List<CustomPacketPayload>> SENT = new ConcurrentHashMap<>();

    private CustomModelGameTests() {}

    /** Création par le réseau : acceptée, diffusée, nommée ; identifiants interdits, non-éditeur et doublon refusés. */
    @GameTest(template = "empty", batch = "models_custom_create", timeoutTicks = 300)
    public static void customModelIsCreatedThenDuplicateIsRefused(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelService service = service();
        String id = "gt_cree";
        service.reset(server, "test", id);
        ServerPlayer editor = player(helper, true);
        ServerPlayer stranger = player(helper, false);
        ServerPlayer watcher = player(helper, false);
        service.connect(watcher);
        ModelDefinition model = ModelTemplates.create(ModelTemplates.Kind.HUMANOID, 64, 64);
        byte[] json = ModelJson.bytes(model, "Garde d'essai");
        byte[] png = png(ModelTemplates.fill(model), 64, 64);
        int before = CustomModels.count();
        // Sans permission : rien de gardé. Identifiants interdits : refusés.
        service.onUpload(stranger, ModelUpload.split(id, json, png, 0).get(0));
        helper.assertTrue(ModelStore.get(id) == null, "créé sans permission");
        helper.assertTrue(!ModelStore.check("history", json, png).ok() && !ModelStore.check("Gt-Cree", json, png).ok()
                && !ModelStore.check("a".repeat(ModelLimits.MAX_CUSTOM_ID + 1), json, png).ok(),
                "identifiant interdit accepté");
        helper.assertTrue(!ModelStore.check(id, json, png(ModelTemplates.blank(32, 32), 32, 32)).ok(),
                "texture d'une autre taille acceptée");
        helper.assertTrue(!ModelStore.check(id, ModelJson.bytes(ModelTemplates.create(ModelTemplates.Kind.EMPTY, 64,
                64)), png).ok(), "modèle vide (aucun cube) accepté");
        helper.runAfterDelay(2, () -> service.onUpload(editor, ModelUpload.split(id, json, png, 0).get(0)));
        helper.runAfterDelay(30, () -> {
            ModelResult created = last(editor, ModelResult.class);
            helper.assertTrue(created != null && created.ok(), "création refusée : " + created);
            ModelStore.Entry entry = ModelStore.get(id);
            helper.assertTrue(entry != null && Arrays.equals(entry.json(), json), "modèle absent après création");
            helper.assertTrue(ModelJson.label(entry.json()).equals("Garde d'essai"), "nom affiché perdu");
            helper.assertTrue(CustomModels.count() == before + 1 && CustomModels.allIds().contains(id),
                    "pas compté parmi les modèles personnalisés");
            helper.assertTrue(received(watcher, id), "création pas diffusée");
            // Un autre éditeur crée sous le même identifiant (il part de zéro) : refusé, rien n'est écrasé.
            ServerPlayer second = player(helper, true);
            byte[] other = ModelJson.bytes(ModelTemplates.create(ModelTemplates.Kind.BLOCK, 64, 64));
            service.onUpload(second, ModelUpload.split(id, other, png, 0).get(0));
            helper.runAfterDelay(30, () -> {
                ModelResult duplicate = last(second, ModelResult.class);
                helper.assertTrue(duplicate != null && !duplicate.ok() && duplicate.conflict()
                        && duplicate.problem().startsWith("id_taken"), "doublon : " + duplicate);
                helper.assertTrue(Arrays.equals(ModelStore.get(id).json(), json), "doublon : modèle écrasé");
                // Son auteur le modifie en partant de la version en place : accepté.
                service.onUpload(editor, ModelUpload.split(id, other, png, created.current()).get(0));
            });
        });
        helper.runAfterDelay(90, () -> {
            ModelResult updated = last(editor, ModelResult.class);
            helper.assertTrue(updated != null && updated.ok() && Arrays.equals(ModelStore.get(id).json(),
                    ModelJson.bytes(ModelTemplates.create(ModelTemplates.Kind.BLOCK, 64, 64))),
                    "mise à jour refusée : " + updated);
            service.disconnect(watcher);
            cleanup(server, service, id);
            helper.succeed();
        });
    }

    /** Attribution à un ennemi, repli, suppression refusée tant qu'il le porte, puis permise. */
    @GameTest(template = "empty", batch = "models_custom_assign", timeoutTicks = 200)
    public static void assignedModelCannotBeDeleted(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelService service = service();
        String id = "gt_porte";
        service.reset(server, "test", id);
        ServerPlayer editor = player(helper, true);
        ModelDefinition model = ModelTemplates.create(ModelTemplates.Kind.HUMANOID, 64, 64);
        byte[] png = png(ModelTemplates.fill(model), 64, 64);
        try {
            // Modèle pas encore publié : le configurateur refuse de l'attribuer.
            AdminService.Result early = ArcadiaDungeon.content().saveEnemy(server, SOLDIER, enemy(id), "test");
            helper.assertTrue(!early.message().isEmpty() && early.message().contains("content_model_missing"),
                    "attribution d'un modèle absent : " + early);
            helper.assertTrue(!ArcadiaDungeon.content().saveEnemy(server, SOLDIER, enemy("Pas Bon"), "test")
                    .message().isEmpty(), "identifiant de modèle invalide accepté");
            helper.assertTrue(service.publish(server, "test", id, ModelJson.bytes(model), png).isEmpty(), "publication");
            EnemyEntity plain = spawn(helper);
            helper.assertTrue(plain.modelId().isEmpty(), "ennemi habillé sans réglage : " + plain.modelId());
            AdminService.Result saved = ArcadiaDungeon.content().saveEnemy(server, SOLDIER, enemy(id), "test");
            helper.assertTrue(saved.message().isEmpty(), "attribution refusée : " + saved.message());
            helper.assertTrue(ArcadiaDungeon.enemies().get(SOLDIER).orElseThrow().model().equals(id), "non appliquée");
            helper.assertTrue(CustomModels.users(id).equals(List.of(SOLDIER)), "porteurs : " + CustomModels.users(id));
            EnemyEntity dressed = spawn(helper);
            helper.assertTrue(dressed.modelId().equals(id), "nouvel ennemi pas habillé : " + dressed.modelId());
            // Un modèle par défaut s'attribue aussi (un soldat sous les traits d'un autre).
            helper.assertTrue(ArcadiaDungeon.content().saveEnemy(server, SOLDIER, enemy("peaks_squire"), "test")
                    .message().isEmpty(), "modèle par défaut refusé");
            helper.assertTrue(ArcadiaDungeon.content().saveEnemy(server, SOLDIER, enemy(id), "test").message()
                    .isEmpty(), "seconde attribution");
            // Suppression refusée tant qu'un ennemi le porte : réseau et commande passent par la même règle.
            service.onUpload(editor, ModelUpload.reset(id));
            ModelResult refused = last(editor, ModelResult.class);
            helper.assertTrue(refused != null && !refused.ok() && refused.problem().startsWith("model_in_use|"),
                    "suppression d'un modèle porté : " + refused);
            helper.assertTrue(ModelStore.get(id) != null, "modèle porté supprimé");
            helper.assertTrue(!CustomModels.deleteProblem(id).isEmpty() && CustomModels.deleteProblem("chest_boss")
                    .isEmpty(), "règle de suppression");
            // L'ennemi rendu à son origine : repli sur son modèle, suppression permise.
            ArcadiaDungeon.content().restore(server, Kind.ENEMY, SOLDIER, "test");
            helper.assertTrue(spawn(helper).modelId().isEmpty(), "ennemi encore habillé après le retour à l'origine");
            helper.runAfterDelay(3, () -> {
                service.onUpload(editor, ModelUpload.reset(id));
                ModelResult deleted = last(editor, ModelResult.class);
                helper.assertTrue(deleted != null && deleted.ok() && deleted.reset() && ModelStore.get(id) == null,
                        "suppression refusée : " + deleted);
                helper.succeed();
            });
        } catch (RuntimeException | AssertionError e) {
            ArcadiaDungeon.content().restore(server, Kind.ENEMY, SOLDIER, "test");
            cleanup(server, service, id);
            throw e;
        }
    }

    /** Synchro à la connexion, fichiers du monde relus, export puis import à l'identique. */
    @GameTest(template = "empty", batch = "models_custom_files", timeoutTicks = 300)
    public static void loginFilesAndExportKeepCustomModels(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelService service = service();
        String id = "gt_garde";
        service.reset(server, "test", id);
        ModelDefinition model = ModelTemplates.create(ModelTemplates.Kind.QUADRUPED, 64, 64);
        byte[] json = ModelJson.bytes(model, "Bête");
        byte[] png = png(ModelTemplates.fill(model), 64, 64);
        byte[] clip = ("{\"schema_version\": 1, \"model\": \"" + id + "\", \"length\": 20, \"end\": \"loop\","
                + " \"layers\": []}").getBytes(java.nio.charset.StandardCharsets.UTF_8);
        // Un clip ne se publie pas pour un modèle personnalisé qui n'existe pas encore.
        helper.assertTrue(!service.anims().publish(server, "test", id, "salut", clip).isEmpty(),
                "clip accepté pour un modèle personnalisé absent");
        helper.assertTrue(service.publish(server, "test", id, json, png).isEmpty(), "publication refusée");
        helper.assertTrue(service.anims().publish(server, "test", id, "salut", clip).isEmpty(),
                "clip d'un état libre refusé");
        ServerPlayer late = player(helper, false);
        service.connect(late);
        Path dir = server.getWorldPath(LevelResource.ROOT).resolve("gametest-models").resolve("custom-"
                + System.nanoTime());
        try {
            DeferredFiles.flush();
            Path world = ModelStore.dir(server);
            helper.assertTrue(Arrays.equals(Files.readAllBytes(world.resolve(id + ".json")), json), "fichier du monde");
            helper.assertTrue(CustomModels.ids(world).contains(id) && CustomModels.ids(world).contains("chest_boss"),
                    "relecture : identifiant personnalisé oublié");
            Files.writeString(world.resolve("Pas-Un-Modele.json"), "{}");
            helper.assertTrue(!CustomModels.ids(world).contains("Pas-Un-Modele"), "fichier au nom interdit relu");
            Files.delete(world.resolve("Pas-Un-Modele.json"));
            DatapackExport.Plan plan = DatapackExport.collect(server, "gt_custom", DatapackExport.DEFAULT_NAMESPACE,
                    DatapackExport.Category.MODELS, "test");
            helper.assertTrue(plan.files().containsKey("data/arcadia_dungeon/arcadia_models/" + id + ".json")
                    && plan.files().containsKey("data/arcadia_dungeon/arcadia_models/" + id + ".png"),
                    "absent du plan d'export");
            DatapackExport.Written written = DatapackWriter.write(plan, dir.resolve("datapacks"),
                    dir.resolve("exports"), dir.resolve("work"));
            helper.assertTrue(plan.files().containsKey("data/arcadia_dungeon/arcadia_models/" + id
                    + "/anim/salut.json"), "clip absent du plan d'export");
            helper.assertTrue(service.reset(server, "test", id), "suppression avant import");
            helper.assertTrue(com.arcadia.dungeon.model.AnimStore.of(id).isEmpty(),
                    "clips gardés après la suppression de leur modèle");
            DatapackImport.Result result = DatapackImport.apply(server, DatapackImport.read(written.zip()), "test");
            helper.assertTrue(result.refused() == 0, "import refusé : " + result.summary());
            ModelStore.Entry entry = ModelStore.get(id);
            helper.assertTrue(entry != null && Arrays.equals(entry.json(), json) && Arrays.equals(entry.png(), png),
                    "différent après import");
            helper.assertTrue(com.arcadia.dungeon.model.AnimStore.of(id).size() == 1, "clip pas revenu à l'import");
        } catch (IOException e) {
            throw new AssertionError(e.getMessage(), e);
        }
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(received(late, id), "joueur connecté après : modèle personnalisé pas reçu");
            service.disconnect(late);
            cleanup(server, service, id);
            helper.succeed();
        });
    }

    /** Mannequin : posé, inoffensif, habillé ; refus ; retiré à la demande (et donc à la déconnexion). */
    @GameTest(template = "empty", batch = "models_custom_dummy", timeoutTicks = 200)
    public static void dummyWearsTheModelAndIsRemoved(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelService service = service();
        ModelDummies dummies = ModelSetup.dummies();
        String id = "gt_mannequin";
        service.reset(server, "test", id);
        ServerPlayer player = player(helper, true);
        BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        helper.assertTrue(!dummies.spawn(player, id, "").isEmpty(), "mannequin d'un modèle pas publié");
        helper.assertTrue(!dummies.spawn(player, "Pas Bon", "").isEmpty(), "mannequin d'un identifiant invalide");
        ModelDefinition model = ModelTemplates.create(ModelTemplates.Kind.HUMANOID, 64, 64);
        helper.assertTrue(service.publish(server, "test", id, ModelJson.bytes(model),
                png(ModelTemplates.fill(model), 64, 64)).isEmpty(), "publication refusée");
        helper.assertTrue(!dummies.spawn(player, id, "Pas Un Etat").isEmpty(), "état invalide accepté");
        String problem = dummies.spawn(player, id, "salut");
        helper.assertTrue(problem.isEmpty(), "mannequin refusé : " + problem);
        helper.assertTrue(dummies.spawn(player, "peaks_hound", "").isEmpty(), "mannequin d'un modèle par défaut");
        List<EnemyEntity> found = new java.util.ArrayList<>();
        for (Entity entity : helper.getLevel().getAllEntities()) {
            if (entity instanceof EnemyEntity enemy && dummies.isDummy(entity.getUUID())) {
                found.add(enemy);
            }
        }
        helper.assertTrue(found.size() == 2 && dummies.count(player.getUUID()) == 2, "mannequins : " + found.size());
        for (EnemyEntity dummy : found) {
            helper.assertTrue(dummy.isNoAi() && dummy.isInvulnerable() && dummy.isSilent(), "mannequin pas inoffensif");
            helper.assertTrue(dummy.modelId().equals(id) && dummy.clipState().equals("salut")
                    || dummy.modelId().isEmpty() && dummy.getType().toShortString().equals("peaks_hound"),
                    "mannequin mal habillé : " + dummy.modelId() + " " + dummy.getType().toShortString());
        }
        for (int i = 2; i < ModelDummies.MAX_PER_PLAYER; i++) {
            helper.assertTrue(dummies.spawn(player, id, "").isEmpty(), "mannequin " + i);
        }
        helper.assertTrue(!dummies.spawn(player, id, "").isEmpty(), "plafond de mannequins dépassé");
        helper.runAfterDelay(25, () -> {
            helper.assertTrue(found.get(0).isAlive(), "mannequin retiré trop tôt");
            helper.assertTrue(dummies.clear(server, player.getUUID()) == ModelDummies.MAX_PER_PLAYER, "retrait");
            helper.assertTrue(found.stream().noneMatch(Entity::isAlive) && dummies.count(player.getUUID()) == 0
                    && !dummies.isDummy(found.get(0).getUUID()), "mannequin encore là");
            cleanup(server, service, id);
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------- outils

    private static ModelService service() {
        ModelService service = ModelSetup.service();
        service.sender((player, payload) ->
                SENT.computeIfAbsent(player.getUUID(), id -> new CopyOnWriteArrayList<>()).add(payload));
        service.mayEdit(player -> EDITORS.contains(player.getUUID()));
        return service;
    }

    private static ServerPlayer player(GameTestHelper helper, boolean editor) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "cm_" + NAMES.incrementAndGet()));
        if (editor) {
            EDITORS.add(player.getUUID());
        }
        return player;
    }

    private static void cleanup(MinecraftServer server, ModelService service, String id) {
        service.reset(server, "test", id);
        DeferredFiles.flush();
    }

    private static <T> T last(ServerPlayer player, Class<T> type) {
        List<CustomPacketPayload> sent = SENT.getOrDefault(player.getUUID(), List.of());
        for (int i = sent.size() - 1; i >= 0; i--) {
            if (type.isInstance(sent.get(i))) {
                return type.cast(sent.get(i));
            }
        }
        return null;
    }

    /** Vrai si le joueur a reçu tous les morceaux de la dernière version du modèle. */
    private static boolean received(ServerPlayer player, String id) {
        int got = 0;
        int total = -1;
        for (CustomPacketPayload payload : SENT.getOrDefault(player.getUUID(), List.of())) {
            if (payload instanceof ModelChunk chunk && chunk.id().equals(id)) {
                if (chunk.index() == 0) {
                    got = 0;
                    total = chunk.total();
                }
                got++;
            }
        }
        return total > 0 && got == total;
    }

    /** Réglage du soldat, habillé du modèle {@code model}. */
    private static String enemy(String model) {
        JsonObject json = EnemyWriter.json(ArcadiaDungeon.enemies().base(SOLDIER).orElseThrow());
        json.addProperty("model", model);
        return json.toString();
    }

    private static EnemyEntity spawn(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        EnemyEntity enemy = (EnemyEntity) net.minecraft.world.entity.EntityType.byString(SOLDIER).orElseThrow()
                .create(level);
        BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        enemy.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        EventHooks.finalizeMobSpawn(enemy, level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
        return enemy;
    }

    /** PNG ARVB 8 bits minimal (sans filtre), pour une texture créée dans le test. */
    static byte[] png(int[] argb, int width, int height) {
        byte[] raw = new byte[height * (1 + width * 4)];
        int at = 0;
        for (int y = 0; y < height; y++) {
            raw[at++] = 0;
            for (int x = 0; x < width; x++) {
                int p = argb[y * width + x];
                raw[at++] = (byte) (p >> 16);
                raw[at++] = (byte) (p >> 8);
                raw[at++] = (byte) p;
                raw[at++] = (byte) (p >>> 24);
            }
        }
        Deflater deflater = new Deflater();
        deflater.setInput(raw);
        deflater.finish();
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        while (!deflater.finished()) {
            packed.write(buffer, 0, deflater.deflate(buffer));
        }
        deflater.end();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
        chunk(out, "IHDR", ByteBuffer.allocate(13).putInt(width).putInt(height).put((byte) 8).put((byte) 6)
                .put((byte) 0).put((byte) 0).put((byte) 0).array());
        chunk(out, "IDAT", packed.toByteArray());
        chunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void chunk(ByteArrayOutputStream out, String type, byte[] data) {
        byte[] name = type.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        CRC32 crc = new CRC32();
        crc.update(name);
        crc.update(data);
        out.writeBytes(ByteBuffer.allocate(4).putInt(data.length).array());
        out.writeBytes(name);
        out.writeBytes(data);
        out.writeBytes(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
    }
}
