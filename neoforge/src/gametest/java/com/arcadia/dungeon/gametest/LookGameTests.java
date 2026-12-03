package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.admin.AdminService;
import com.arcadia.dungeon.admin.ContentService;
import com.arcadia.dungeon.admin.AdminService.Answer;
import com.arcadia.dungeon.core.admin.ContentOverrides.Kind;
import com.arcadia.dungeon.archive.DeferredFiles;
import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.AnimJson;
import com.arcadia.dungeon.core.enemy.EnemyWriter;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelJson;
import com.arcadia.dungeon.core.model.ModelTemplates;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import com.arcadia.dungeon.entity.ModEntities;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.model.AnimService;
import com.arcadia.dungeon.model.CustomModels;
import com.arcadia.dungeon.model.ModelDummies;
import com.arcadia.dungeon.model.ModelService;
import com.arcadia.dungeon.model.ModelSetup;
import com.arcadia.dungeon.model.ModelStore;
import com.arcadia.dungeon.net.ContentAction;
import com.arcadia.dungeon.net.ContentState;
import com.arcadia.dungeon.sanctuary.NpcLooks;
import com.arcadia.dungeon.sanctuary.SanctuaryNpc;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobSpawnType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Allures : modèle, échelle et boîte de collision d'un personnage du Sanctuaire et d'un ennemi (bornes, permission,
 * synchro des dimensions, suppression refusée tant que le modèle est porté), liste blanche des événements de clip,
 * état joué par les mannequins.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_models")
@PrefixGameTestTemplate(false)
public final class LookGameTests {

    private static final String SOLDIER = "arcadia_dungeon:sanctum_soldier";
    private static final AtomicInteger NAMES = new AtomicInteger();
    private static final Set<UUID> STAFF = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, List<CustomPacketPayload>> SENT = new ConcurrentHashMap<>();

    private LookGameTests() {}

    /** Personnage : refus (rôle, modèle absent, bornes, permission), allure portée et synchronisée, retour à l'origine. */
    @GameTest(template = "empty", batch = "models_look_npc", timeoutTicks = 200)
    public static void aCharacterWearsACustomModel(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelService service = ModelSetup.service();
        ContentService content = ArcadiaDungeon.content();
        String id = "gt_allure";
        String role = NpcRole.MERCHANT.id();
        NpcLooks.restore(role, "test");
        service.reset(server, "test", id);
        ServerPlayer staff = player(helper, true);
        ServerPlayer stranger = player(helper, false);
        try {
            String look = look(id, 1.5, 0.8, 2.2);
            helper.assertTrue(content.onAction(stranger, new ContentAction(ContentAction.SAVE_NPC, role, look))
                    == Answer.DENIED, "allure réglée sans permission");
            helper.assertTrue(NpcLooks.save(role, look, "test").startsWith("look_model_missing|"), "modèle absent accepté");
            ModelDefinition model = ModelTemplates.create(ModelTemplates.Kind.HUMANOID, 64, 64);
            helper.assertTrue(service.publish(server, "test", id, ModelJson.bytes(model),
                    CustomModelGameTests.png(ModelTemplates.fill(model), 64, 64)).isEmpty(), "publication");
            helper.assertTrue(!NpcLooks.save("blacksmith", look, "test").isEmpty(), "rôle inconnu accepté");
            helper.assertTrue(!NpcLooks.save(role, look(id, 40, 0, 0), "test").isEmpty(), "échelle hors bornes");
            helper.assertTrue(!NpcLooks.save(role, look(id, 1, 0.01, 0), "test").isEmpty(), "boîte hors bornes");
            helper.assertTrue(!NpcLooks.save(role, look("", 2, 0, 0), "test").isEmpty(), "échelle sans modèle");
            helper.assertTrue(!NpcLooks.save(role, "x".repeat(4000), "test").isEmpty(), "document démesuré");
            helper.assertTrue(!NpcLooks.overridden(NpcRole.MERCHANT), "un refus a écrit l'allure");

            SanctuaryNpc npc = ModEntities.npc(NpcRole.MERCHANT).create(helper.getLevel());
            BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
            npc.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            npc.setNoAi(true);
            helper.getLevel().addFreshEntity(npc);
            float plainWidth = npc.getBbWidth();
            helper.assertTrue(content.onAction(staff, new ContentAction(ContentAction.SAVE_NPC, role, look))
                    == Answer.OK, "allure refusée au staff");
            ContentState state = AdminReplies.content(SENT.getOrDefault(staff.getUUID(), List.of()));
            helper.assertTrue(state != null && state.npcs().size() == NpcRole.values().length
                    && state.npcs().stream().anyMatch(e -> e.id().equals(role) && e.json().contains(id)),
                    "état renvoyé sans l'allure : " + state);
            helper.assertTrue(CustomModels.users(id).contains(role), "porteurs : " + CustomModels.users(id));
            helper.assertTrue(!CustomModels.deleteProblem(id).isEmpty(), "modèle porté par un personnage supprimable");
            helper.runAfterDelay(5, () -> {
                // Aucun joueur réel à portée : le monde de test ne fait pas vivre l'entité, on la fait vivre ici.
                npc.aiStep();
                helper.assertTrue(npc.modelId().equals(id), "personnage pas habillé : " + npc.modelId() + " vivant=" + npc.isAlive()
                        + " ticks=" + npc.tickCount + " rev=" + NpcLooks.revision() + " look=" + NpcLooks.get(NpcRole.MERCHANT));
                helper.assertTrue(Math.abs(npc.boxWidth() - 0.8f) < 1e-4 && Math.abs(npc.boxHeight() - 2.2f) < 1e-4,
                        "boîte : " + npc.boxWidth() + " × " + npc.boxHeight());
                helper.assertTrue(Math.abs(npc.getScale() - 1.5f) < 1e-4, "échelle : " + npc.getScale());
                helper.assertTrue(Math.abs(npc.getBbWidth() - 1.2f) < 1e-3 && Math.abs(npc.getBbHeight() - 3.3f) < 1e-3,
                        "dimensions : " + npc.getBbWidth() + " × " + npc.getBbHeight());
                helper.assertTrue(content.onAction(staff, ContentAction.on(ContentAction.RESTORE_NPC, role))
                        == Answer.OK, "retour à l'origine refusé");
                helper.runAfterDelay(5, () -> {
                    npc.aiStep();
                    helper.assertTrue(npc.modelId().isEmpty() && Math.abs(npc.getBbWidth() - plainWidth) < 1e-3
                            && Math.abs(npc.getScale() - 1f) < 1e-4, "personnage encore habillé : " + npc.modelId()
                            + " " + npc.getBbWidth());
                    helper.assertTrue(CustomModels.deleteProblem(id).isEmpty(), "modèle encore tenu");
                    npc.discard();
                    cleanup(server, service, id);
                    helper.succeed();
                });
            });
        } catch (RuntimeException | AssertionError e) {
            NpcLooks.restore(role, "test");
            cleanup(server, service, id);
            throw e;
        }
    }

    /** Ennemi : échelle et boîte réservées à un modèle personnalisé, bornées, appliquées à l'apparition. */
    @GameTest(template = "empty", batch = "models_look_enemy", timeoutTicks = 200)
    public static void anEnemyTakesItsScaleAndBox(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelService service = ModelSetup.service();
        String id = "gt_carrure";
        service.reset(server, "test", id);
        try {
            ModelDefinition model = ModelTemplates.create(ModelTemplates.Kind.HUMANOID, 64, 64);
            helper.assertTrue(service.publish(server, "test", id, ModelJson.bytes(model),
                    CustomModelGameTests.png(ModelTemplates.fill(model), 64, 64)).isEmpty(), "publication");
            EnemyEntity plain = spawn(helper);
            helper.assertTrue(!ArcadiaDungeon.content().saveEnemy(server, SOLDIER, enemy("", 2, 0, 0), "test")
                    .message().isEmpty(), "échelle sans modèle personnalisé");
            helper.assertTrue(!ArcadiaDungeon.content().saveEnemy(server, SOLDIER, enemy("peaks_squire", 1, 1, 2),
                    "test").message().isEmpty(), "boîte avec un modèle par défaut");
            helper.assertTrue(!ArcadiaDungeon.content().saveEnemy(server, SOLDIER, enemy(id, 9, 0, 0), "test")
                    .message().isEmpty(), "échelle hors bornes");
            helper.assertTrue(!ArcadiaDungeon.content().saveEnemy(server, SOLDIER, enemy(id, 1, 0, 60), "test")
                    .message().isEmpty(), "boîte hors bornes");
            AdminService.Result saved = ArcadiaDungeon.content().saveEnemy(server, SOLDIER, enemy(id, 2, 1.0, 2.5),
                    "test");
            helper.assertTrue(saved.message().isEmpty(), "réglage refusé : " + saved.message());
            EnemyEntity big = spawn(helper);
            helper.assertTrue(big.modelId().equals(id) && Math.abs(big.getScale() - 2f) < 1e-4, "échelle : "
                    + big.getScale());
            helper.assertTrue(Math.abs(big.boxWidth() - 1f) < 1e-4 && Math.abs(big.boxHeight() - 2.5f) < 1e-4,
                    "boîte : " + big.boxWidth() + " × " + big.boxHeight());
            helper.assertTrue(Math.abs(big.getBbWidth() - 2f) < 1e-3 && Math.abs(big.getBbHeight() - 5f) < 1e-3,
                    "dimensions : " + big.getBbWidth() + " × " + big.getBbHeight());
            helper.assertTrue(Math.abs(plain.getScale() - 1f) < 1e-4 && plain.boxWidth() == 0f,
                    "ennemi déjà en place modifié");
            ArcadiaDungeon.content().restore(server, Kind.ENEMY, SOLDIER, "test");
            EnemyEntity after = spawn(helper);
            helper.assertTrue(after.modelId().isEmpty() && Math.abs(after.getBbWidth() - plain.getBbWidth()) < 1e-3,
                    "carrure gardée après le retour à l'origine");
            cleanup(server, service, id);
            helper.succeed();
        } catch (RuntimeException | AssertionError e) {
            ArcadiaDungeon.content().restore(server, Kind.ENEMY, SOLDIER, "test");
            cleanup(server, service, id);
            throw e;
        }
    }

    /** Événements de clip : un son hors du mod, un effet ou une secousse inconnus sont refusés à la publication. */
    @GameTest(template = "empty", batch = "models_look_events", timeoutTicks = 100)
    public static void clipEventsFollowTheAllowList(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        AnimService anims = ModelSetup.service().anims();
        String model = "peaks_squire";
        anims.resetAll(server, "test", model);
        try {
            helper.assertTrue(!anims.publish(server, "test", model, "gt_event", clip(model, "sound",
                    "minecraft:entity.wither.spawn")).isEmpty(), "son étranger publié");
            helper.assertTrue(!anims.publish(server, "test", model, "gt_event", clip(model, "fx", "explosion"))
                    .isEmpty(), "effet inconnu publié");
            helper.assertTrue(!anims.publish(server, "test", model, "gt_event", clip(model, "shake", "earthquake"))
                    .isEmpty(), "secousse inconnue publiée");
            helper.assertTrue(!anims.publish(server, "test", model, "gt_event", clip(model, "command", "say hi"))
                    .isEmpty(), "type d'événement inconnu publié");
            String ok = anims.publish(server, "test", model, "gt_event", clip(model, "sound",
                    "arcadia_dungeon:enemy.sword_swing"));
            helper.assertTrue(ok.isEmpty(), "son du mod refusé : " + ok);
            helper.assertTrue(anims.publish(server, "test", model, "gt_free_state", clip(model, "shake", "medium"))
                    .isEmpty(), "état libre refusé");
        } finally {
            anims.resetAll(server, "test", model);
            DeferredFiles.flush();
        }
        helper.succeed();
    }

    /** Aperçu par commande : un état joué par les mannequins du joueur, refusé sans mannequin. */
    @GameTest(template = "empty", batch = "models_look_play", timeoutTicks = 100)
    public static void dummiesPlayAState(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelDummies dummies = ModelSetup.dummies();
        ServerPlayer player = player(helper, true);
        BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        helper.assertTrue(dummies.play(server, player.getUUID(), "salut") == 0, "état joué sans mannequin");
        helper.assertTrue(dummies.spawn(player, "peaks_squire", "").isEmpty(), "mannequin refusé");
        helper.assertTrue(dummies.play(server, player.getUUID(), "gt_libre") == 1, "état pas joué");
        boolean seen = false;
        for (var entity : helper.getLevel().getAllEntities()) {
            if (entity instanceof EnemyEntity enemy && dummies.isDummy(entity.getUUID())
                    && enemy.clipState().equals("gt_libre")) {
                seen = true;
                helper.assertTrue(helper.getLevel().noCollision(enemy), "mannequin posé dans un bloc");
            }
        }
        helper.assertTrue(seen, "aucun mannequin dans l'état demandé");
        dummies.clear(server, player.getUUID());
        helper.succeed();
    }

    // ---------------------------------------------------------------- outils

    private static ServerPlayer player(GameTestHelper helper, boolean staff) {
        ArcadiaDungeon.net().useSink((player, payload) ->
                SENT.computeIfAbsent(player.getUUID(), id -> new CopyOnWriteArrayList<>()).add(payload));
        ArcadiaDungeon.admin().mayAdmin(player -> STAFF.contains(player.getUUID())
                || player.hasPermissions(AdminService.PERMISSION));
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "lk_" + NAMES.incrementAndGet()));
        if (staff) {
            STAFF.add(player.getUUID());
        }
        return player;
    }

    private static void cleanup(MinecraftServer server, ModelService service, String id) {
        service.reset(server, "test", id);
        DeferredFiles.flush();
    }

    private static String look(String model, double scale, double width, double height) {
        JsonObject json = new JsonObject();
        json.addProperty("schema_version", 1);
        json.addProperty("model", model);
        json.addProperty("scale", scale);
        json.addProperty("box_width", width);
        json.addProperty("box_height", height);
        return json.toString();
    }

    private static String enemy(String model, double scale, double width, double height) {
        JsonObject json = EnemyWriter.json(ArcadiaDungeon.enemies().base(SOLDIER).orElseThrow());
        json.addProperty("model", model);
        json.addProperty("scale", scale);
        json.addProperty("box_width", width);
        json.addProperty("box_height", height);
        return json.toString();
    }

    private static byte[] clip(String model, String type, String id) {
        AnimClip clip = new AnimClip();
        clip.model = model;
        clip.length = 20;
        clip.events.add(new AnimClip.Event(5, type, id, ""));
        return AnimJson.write(clip).getBytes(StandardCharsets.UTF_8);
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
}
