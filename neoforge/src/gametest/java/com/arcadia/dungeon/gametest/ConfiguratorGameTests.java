package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.admin.AdminService;
import com.arcadia.dungeon.admin.AdminService.Answer;
import com.arcadia.dungeon.admin.ContentService;
import com.arcadia.dungeon.admin.ContentStore;
import com.arcadia.dungeon.combat.MobSpawner;
import com.arcadia.dungeon.core.admin.ContentOverrides;
import com.arcadia.dungeon.core.admin.ContentOverrides.Kind;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.dungeon.DungeonWriter;
import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.core.enemy.EnemyWriter;
import com.arcadia.dungeon.entity.enemy.EnemyBook;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.entity.enemy.EnemyKey;
import com.arcadia.dungeon.admin.AdminService.Result;
import com.arcadia.dungeon.net.AdminState;
import com.arcadia.dungeon.net.ContentAction;
import com.arcadia.dungeon.net.ContentState;
import com.arcadia.dungeon.run.RunAnswer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Configurateur des ennemis et des donjons (menu d'administration, sections Ennemis et Donjons) : non-opérateur refusé,
 * réglage appliqué aux parties suivantes et gardé dans le monde (relu au démarrage), retour à l'origine, valeurs hors
 * bornes et sous les minimums de sécurité refusées sans rien changer, attaque désactivée jamais lancée, donjon désactivé
 * ni proposé ni lancé, ennemi d'essai posé puis retiré, paquets bornés. Espace {@code -Pgametests=configurator}.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_configurator")
@PrefixGameTestTemplate(false)
public final class ConfiguratorGameTests {

    private static final String SOLDIER = "arcadia_dungeon:sanctum_soldier";
    private static final String COLOSSUS = "arcadia_dungeon:sanctum_colossus";
    private static final String SANCTUM = "arcadia_dungeon:sanctum";
    private static final AtomicInteger NAMES = new AtomicInteger();
    private static final Set<UUID> OPERATORS = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, List<CustomPacketPayload>> SENT = new ConcurrentHashMap<>();

    private ConfiguratorGameTests() {}

    /** Sans permission : rien d'écrit, aucun état envoyé, aucun ennemi posé. */
    @GameTest(template = "empty", batch = "configurator")
    public static void nonOperatorIsRefused(GameTestHelper helper) {
        ContentService content = ArcadiaDungeon.content();
        ServerPlayer player = player(helper, false);
        String json = enemy(SOLDIER, o -> o.addProperty("health", 77));
        helper.assertTrue(content.onAction(player, new ContentAction(ContentAction.SAVE_ENEMY, SOLDIER, json))
                == Answer.DENIED, "non-opérateur accepté");
        content.forget(player.server, player.getUUID());
        helper.assertTrue(content.onAction(player, ContentAction.of(ContentAction.REQUEST)) == Answer.DENIED, "état");
        content.forget(player.server, player.getUUID());
        helper.assertTrue(content.onAction(player, ContentAction.on(ContentAction.SPAWN_TEST, SOLDIER))
                == Answer.DENIED, "ennemi d'essai posé");
        helper.assertTrue(!content.store().current().has(Kind.ENEMY, SOLDIER), "réglage gardé");
        helper.assertTrue(ArcadiaDungeon.enemies().get(SOLDIER).orElseThrow().health() != 77, "réglage appliqué");
        helper.assertTrue(SENT.getOrDefault(player.getUUID(), List.of()).stream()
                .noneMatch(payload -> payload instanceof ContentState), "état envoyé à un non-opérateur");
        helper.succeed();
    }

    /**
     * Ennemi réglé par un opérateur : en vigueur pour les ennemis posés ensuite, gardé dans le fichier du monde et relu
     * au démarrage ; un ennemi d'une partie commencée avant garde les réglages figés de sa partie.
     */
    @GameTest(template = "empty", batch = "configurator", timeoutTicks = 200)
    public static void enemyChangeIsSavedAndAppliesToNextRuns(GameTestHelper helper) {
        ContentService content = ArcadiaDungeon.content();
        ServerPlayer op = player(helper, true);
        MinecraftServer server = op.server;
        double before = ArcadiaDungeon.enemies().get(SOLDIER).orElseThrow().health();
        UUID oldRun = UUID.randomUUID();
        EnemyBook.open(oldRun);
        try {
            String json = enemy(SOLDIER, o -> {
                o.addProperty("health", 99);
                o.addProperty("xp", 7);
            });
            helper.assertTrue(content.onAction(op, new ContentAction(ContentAction.SAVE_ENEMY, SOLDIER, json))
                    == Answer.OK, "réglage refusé : " + lastMessage(op));
            ContentState state = last(op);
            helper.assertTrue(state != null && state.answer() == AdminState.SAVED, "réponse");
            helper.assertTrue(state.enemies().stream().anyMatch(e -> e.id().equals(SOLDIER)
                    && e.source() == ContentState.OVERRIDDEN), "source absente de l'état");
            helper.assertTrue(ArcadiaDungeon.enemies().get(SOLDIER).orElseThrow().health() == 99, "non appliqué");
            helper.assertTrue(read(helper, server).enemies().get(SOLDIER).health() == 99, "absent du fichier");
            content.start(server);
            helper.assertTrue(ArcadiaDungeon.enemies().get(SOLDIER).orElseThrow().health() == 99, "perdu au démarrage");
            // Nouvel ennemi hors partie : nouveaux réglages.
            EnemyEntity fresh = spawn(helper, SOLDIER, null);
            helper.assertTrue(fresh.getMaxHealth() == 99, "nouvel ennemi : " + fresh.getMaxHealth());
            // Ennemi d'une partie commencée avant : réglages figés au début de sa partie.
            EnemyEntity old = spawn(helper, SOLDIER, oldRun);
            helper.assertTrue(old.getMaxHealth() == (float) before, "partie en cours changée : " + old.getMaxHealth());
            // Partie suivante : réglages en vigueur.
            UUID nextRun = UUID.randomUUID();
            EnemyBook.open(nextRun);
            EnemyEntity next = spawn(helper, SOLDIER, nextRun);
            EnemyBook.close(nextRun);
            helper.assertTrue(next.getMaxHealth() == 99, "partie suivante : " + next.getMaxHealth());
        } finally {
            EnemyBook.close(oldRun);
            content.restore(server, Kind.ENEMY, SOLDIER, "test");
        }
        helper.succeed();
    }

    /** Donjon réglé (nom, durée, difficulté, désactivé) puis rendu à son origine ; une partie créée avant le garde. */
    @GameTest(template = "empty", batch = "configurator", timeoutTicks = 200)
    public static void dungeonChangeThenBackToOrigin(GameTestHelper helper) {
        ContentService content = ArcadiaDungeon.content();
        ServerPlayer op = player(helper, true);
        MinecraftServer server = op.server;
        DungeonDefinition before = ArcadiaDungeon.dungeons().get(SANCTUM).orElseThrow();
        String json = dungeon(o -> {
            o.addProperty("name", "Sanctuaire de l'admin");
            o.addProperty("max_duration_seconds", 600);
            o.addProperty("enabled", false);
            JsonObject difficulty = o.getAsJsonObject("difficulty");
            difficulty.addProperty("health", 2);
            difficulty.addProperty("loot", 1.5);
        });
        try {
            helper.assertTrue(content.saveDungeon(server, SANCTUM, json, "test").ok(), "réglage refusé");
            DungeonDefinition after = ArcadiaDungeon.dungeons().get(SANCTUM).orElseThrow();
            helper.assertTrue(after.nameKey().equals("Sanctuaire de l'admin") && !after.enabled()
                    && after.maxDurationTicks() == 600 * 20, "non appliqué");
            helper.assertTrue(after.healthMultiplier(1, 0) == 2 * before.healthMultiplier(1, 0), "difficulté");
            helper.assertTrue(before.enabled() && before.healthMultiplier(1, 0) == 1, "partie déjà créée changée");
            helper.assertTrue(read(helper, server).dungeons().containsKey(SANCTUM), "absent du fichier");
            // Désactivé : ni proposé, ni lancé.
            helper.assertTrue(ArcadiaDungeon.runs().create(op, SANCTUM, 42) == RunAnswer.UNKNOWN_DUNGEON,
                    "donjon désactivé lancé");
            helper.assertTrue(com.arcadia.dungeon.net.HubStates.build(ArcadiaDungeon.runs(), op, false).dungeons()
                    .stream().noneMatch(d -> d.id().equals(SANCTUM)), "donjon désactivé proposé");
            helper.assertTrue(content.restore(server, Kind.DUNGEON, SANCTUM, "test").ok(), "retour refusé");
            helper.assertTrue(ArcadiaDungeon.dungeons().get(SANCTUM).orElseThrow().equals(before), "origine");
            helper.assertTrue(!read(helper, server).dungeons().containsKey(SANCTUM), "toujours dans le fichier");
            helper.assertTrue(!content.restore(server, Kind.DUNGEON, SANCTUM, "test").ok(), "rien à rendre");
        } finally {
            content.restore(server, Kind.DUNGEON, SANCTUM, "test");
        }
        helper.succeed();
    }

    /** Hors bornes, sous les minimums de sécurité, attaques changées, kit inconnu : refusés, rien ne change. */
    @GameTest(template = "empty", batch = "configurator", timeoutTicks = 200)
    public static void outOfBoundsAndUnsafeValuesAreRefused(GameTestHelper helper) {
        ContentService content = ArcadiaDungeon.content();
        MinecraftServer server = helper.getLevel().getServer();
        EnemyDefinition soldier = ArcadiaDungeon.enemies().get(SOLDIER).orElseThrow();
        DungeonDefinition sanctum = ArcadiaDungeon.dungeons().get(SANCTUM).orElseThrow();
        List<String> enemies = List.of(
                enemy(SOLDIER, o -> o.addProperty("health", 5000)),
                enemy(SOLDIER, o -> o.addProperty("loot_chance", 2)),
                enemy(SOLDIER, o -> o.addProperty("health", "beaucoup")),
                enemy(SOLDIER, o -> attack(o, "strike").addProperty("windup_ticks", EnemyAttack.MIN_WINDUP - 1)),
                enemy(SOLDIER, o -> attack(o, "combo").addProperty("recover_ticks",
                        EnemyAttack.COMBO_MIN_RECOVER - 1)),
                enemy(SOLDIER, o -> attack(o, "strike").addProperty("cooldown_ticks", EnemyAttack.MAX_TICKS + 1)),
                enemy(SOLDIER, o -> o.getAsJsonArray("attacks").remove(0)),
                enemy(SOLDIER, o -> o.addProperty("inconnu", 1)),
                "x".repeat(ContentAction.MAX_JSON + 1));
        for (String json : enemies) {
            helper.assertTrue(content.saveEnemy(server, SOLDIER, json, "test").answer() == Answer.INVALID,
                    "ennemi accepté : " + json);
        }
        helper.assertTrue(content.saveEnemy(server, COLOSSUS, enemy(COLOSSUS, o -> attack(o, "grab")
                .addProperty("recover_ticks", EnemyAttack.minRecover("grab") - 1)), "test").answer() == Answer.INVALID,
                "saisie coupée acceptée");
        helper.assertTrue(content.saveEnemy(server, "minecraft:zombie", enemy(SOLDIER, o -> {}), "test").answer()
                == Answer.INVALID, "ennemi hors du mod accepté");
        List<String> dungeons = List.of(
                dungeon(o -> o.getAsJsonObject("players").addProperty("max", 9)),
                dungeon(o -> o.getAsJsonObject("difficulty").addProperty("damage", 50)),
                dungeon(o -> o.addProperty("kit", "arcadia_dungeon:inconnu")),
                dungeon(o -> o.getAsJsonObject("boss").addProperty("entity", "minecraft:arrow")),
                dungeon(o -> o.add("rooms", rooms(3, 61, 2))),
                dungeon(o -> o.add("rooms", rooms(8, 6, 3))),
                dungeon(o -> o.getAsJsonObject("rewards").getAsJsonArray("items").get(0).getAsJsonObject()
                        .addProperty("count", 500)));
        for (String json : dungeons) {
            helper.assertTrue(content.saveDungeon(server, SANCTUM, json, "test").answer() == Answer.INVALID,
                    "donjon accepté : " + json);
        }
        helper.assertTrue(ArcadiaDungeon.enemies().get(SOLDIER).orElseThrow().equals(soldier), "ennemi changé");
        helper.assertTrue(ArcadiaDungeon.dungeons().get(SANCTUM).orElseThrow().equals(sanctum), "donjon changé");
        helper.assertTrue(!content.store().current().has(Kind.ENEMY, SOLDIER)
                && !content.store().current().has(Kind.DUNGEON, SANCTUM), "réglage gardé");
        // Le nombre de salles est essayé sur le kit avant d'être accepté.
        helper.assertTrue(content.saveDungeon(server, SANCTUM, dungeon(o -> o.add("rooms", rooms(8, 14, 3))),
                "test").ok(), "salles valides refusées");
        content.restore(server, Kind.DUNGEON, SANCTUM, "test");
        helper.succeed();
    }

    /** Attaques désactivées : l'IA ne les lance jamais ; réactivée, elle repart. */
    @GameTest(template = "empty", batch = "configurator", timeoutTicks = 200)
    public static void disabledAttackIsNeverChosen(GameTestHelper helper) {
        ContentService content = ArcadiaDungeon.content();
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer target = player(helper, false);
        target.setGameMode(GameType.SURVIVAL);
        try {
            helper.assertTrue(content.saveEnemy(server, SOLDIER, enemy(SOLDIER, o -> o.getAsJsonArray("attacks")
                    .forEach(a -> a.getAsJsonObject().addProperty("enabled", false))), "test").ok(), "refusé");
            EnemyEntity soldier = spawn(helper, SOLDIER, null);
            BlockPos at = soldier.blockPosition().north(2);
            target.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            soldier.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target.position());
            for (int i = 0; i < 20; i++) {
                helper.assertTrue(soldier.decide(target) == 0, "attaque désactivée choisie");
            }
            helper.assertTrue(content.saveEnemy(server, SOLDIER, enemy(SOLDIER, o -> {}), "test").ok(), "réactivée");
            helper.assertTrue(soldier.decide(target) != 0, "attaque réactivée jamais choisie");
        } finally {
            content.restore(server, Kind.ENEMY, SOLDIER, "test");
        }
        helper.succeed();
    }

    /** Ennemi d'essai : posé près de l'opérateur (marqué), compté, puis retiré à sa demande. */
    @GameTest(template = "empty", batch = "configurator", timeoutTicks = 200)
    public static void testEnemyIsSpawnedAndCleaned(GameTestHelper helper) {
        ContentService content = ArcadiaDungeon.content();
        ServerPlayer op = player(helper, true);
        BlockPos at = helper.absolutePos(new BlockPos(2, 2, 2));
        op.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        helper.startSequence()
                .thenExecute(() -> helper.assertTrue(content.onAction(op, ContentAction.on(ContentAction.SPAWN_TEST,
                        SOLDIER)) == Answer.OK, "refusé : " + lastMessage(op)))
                .thenExecute(() -> {
                    List<Entity> tests = tests(helper.getLevel(), op);
                    helper.assertTrue(tests.size() == 1, "ennemis d'essai : " + tests.size());
                    helper.assertTrue(content.isTest(tests.getFirst().getUUID()), "non suivi");
                    helper.assertTrue(last(op).tests() == 1, "compte de l'état");
                })
                .thenExecuteAfter(AdminService.ACTION_INTERVAL + 1, () -> helper.assertTrue(content.onAction(op,
                        ContentAction.on(ContentAction.SPAWN_TEST, "minecraft:zombie")) == Answer.INVALID,
                        "entité hors du mod posée"))
                .thenExecuteAfter(AdminService.ACTION_INTERVAL + 1, () -> helper.assertTrue(content.onAction(op,
                        ContentAction.of(ContentAction.CLEAR_TESTS)) == Answer.OK, "retrait refusé"))
                .thenExecute(() -> {
                    helper.assertTrue(tests(helper.getLevel(), op).isEmpty(), "ennemi d'essai resté");
                    helper.assertTrue(last(op).tests() == 0, "compte après retrait");
                })
                .thenSucceed();
    }

    /** Paquets : état relu à l'identique, JSON trop long et réponse inconnue refusés au décodage. */
    @GameTest(template = "empty", batch = "configurator")
    public static void packetsAreBounded(GameTestHelper helper) {
        ContentState state = new ContentState(AdminState.SAVED, "ok",
                List.of(new ContentState.Entry(SOLDIER, ContentState.OVERRIDDEN, enemy(SOLDIER, o -> {}))),
                List.of(new ContentState.Entry(SANCTUM, ContentState.DATAPACK, dungeon(o -> {}))),
                List.of("arcadia_dungeon:sanctum"), List.of(SOLDIER), 2);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        ContentState.CODEC.encode(buf, state);
        helper.assertTrue(ContentState.CODEC.decode(buf).equals(state), "état relu différent");
        FriendlyByteBuf bad = new FriendlyByteBuf(Unpooled.buffer());
        bad.writeVarInt(99);
        helper.assertTrue(fails(() -> ContentState.CODEC.decode(bad)), "réponse inconnue acceptée");
        FriendlyByteBuf longJson = new FriendlyByteBuf(Unpooled.buffer());
        longJson.writeVarInt(ContentAction.SAVE_ENEMY);
        longJson.writeUtf(SOLDIER);
        longJson.writeUtf("y".repeat(ContentAction.MAX_JSON + 10), ContentAction.MAX_JSON * 2);
        helper.assertTrue(fails(() -> ContentAction.CODEC.decode(longJson)), "JSON trop long accepté");
        helper.succeed();
    }

    // ---------------------------------------------------------------- ennemis génériques (lot L15)

    private static final String GENERIC = "arcadia_dungeon:gt_admin_generic";

    private static String generic(String name, int health) {
        return """
                { "schema_version": 1, "name": "%s", "model": "sanctum_soldier",
                  "health": %d, "damage": 4, "armor": 2, "speed": 0.25, "knockback_resistance": 0.2, "follow_range": 24,
                  "attacks": [ { "id": "hit", "windup_ticks": 10, "recover_ticks": 10, "cooldown_ticks": 40,
                    "range": [0, 3] } ] }
                """.formatted(name, health);
    }

    /**
     * Administrateur sans le nœud {@code enemies.edit} : création, suppression et essai refusés, rien d'écrit. Avec le
     * nœud : créé (id neuf), listé aux admins, puis supprimé.
     */
    @GameTest(template = "empty", batch = "configurator", timeoutTicks = 200)
    public static void customEnemyNeedsItsPermission(GameTestHelper helper) {
        ContentService content = ArcadiaDungeon.content();
        ServerPlayer op = player(helper, true);
        MinecraftServer server = op.server;
        try {
            content.mayEditEnemies(player -> false);
            helper.assertTrue(content.onAction(op, new ContentAction(ContentAction.SAVE_CUSTOM, GENERIC,
                    generic("Refusé", 50))) == Answer.DENIED, "sans permission : créé");
            helper.assertTrue(!content.store().current().has(Kind.CUSTOM_ENEMY, GENERIC), "réglage gardé");
            helper.assertTrue(ArcadiaDungeon.customEnemies().get(GENERIC).isEmpty(), "appliqué");
            content.forget(server, op.getUUID());
            helper.assertTrue(content.onAction(op, ContentAction.on(ContentAction.TEST_CUSTOM, GENERIC))
                    == Answer.DENIED, "sans permission : essai");
            content.forget(server, op.getUUID());
            content.mayEditEnemies(player -> true);
            helper.assertTrue(content.onAction(op, new ContentAction(ContentAction.SAVE_CUSTOM, GENERIC,
                    generic("Accepté", 50))) == Answer.OK, "avec permission : " + lastMessage(op));
            ContentState state = last(op);
            helper.assertTrue(state != null && state.customs().stream().anyMatch(e -> e.id().equals(GENERIC)
                    && e.source() == ContentState.CREATED), "absent de l'état admin");
            helper.assertTrue(state.bosses().contains("custom:" + GENERIC), "absent des boss possibles");
            helper.assertTrue(ArcadiaDungeon.customEnemies().get(GENERIC).orElseThrow().health() == 50, "non appliqué");
            content.forget(server, op.getUUID());
            helper.assertTrue(content.onAction(op, ContentAction.on(ContentAction.DELETE_CUSTOM, GENERIC))
                    == Answer.OK, "suppression refusée");
            helper.assertTrue(ArcadiaDungeon.customEnemies().get(GENERIC).isEmpty(), "non supprimé");
        } finally {
            content.mayEditEnemies(null);
            content.restore(server, Kind.CUSTOM_ENEMY, GENERIC, "test");
        }
        helper.succeed();
    }

    /** Audit M-4 : l'import d'un pack par un admin connecté sans {@code enemies.edit} n'écrit aucun générique. */
    @GameTest(template = "empty", batch = "configurator", timeoutTicks = 200)
    public static void customEnemyImportNeedsItsPermission(GameTestHelper helper) {
        ContentService content = ArcadiaDungeon.content();
        ServerPlayer op = player(helper, true);
        MinecraftServer server = op.server;
        String by = op.getGameProfile().getName();
        String path = "data/arcadia_dungeon/dungeon_custom_enemy/gt_admin_generic.json";
        content.authors((s, name) -> name.equals(by) ? op : null);
        try {
            content.mayEditEnemies(player -> false);
            helper.assertFalse(content.mayEditCustom(server, by), "auteur connecté sans le nœud accepté");
            com.arcadia.dungeon.archive.DatapackImport.Result refused = com.arcadia.dungeon.archive.DatapackImport
                    .apply(server, Map.of(path, generic("Importé", 50)), by);
            helper.assertTrue(refused.refused() == 1, "import sans permission : " + refused.summary());
            helper.assertTrue(ArcadiaDungeon.customEnemies().get(GENERIC).isEmpty(), "générique importé");
            content.mayEditEnemies(player -> true);
            helper.assertTrue(content.mayEditCustom(server, by) && content.mayEditCustom(server, "console_gt"),
                    "avec le nœud / hors ligne : refusé");
        } finally {
            content.authors(null);
            content.mayEditEnemies(null);
            content.restore(server, Kind.CUSTOM_ENEMY, GENERIC, "test");
        }
        helper.succeed();
    }

    /**
     * Redémarrage (audit H-1) : un donjon réglé dont le boss est un générique du monde reste appliqué après
     * {@code stop}/{@code start} (registres vidés comme à froid). Batch à part : l'arrêt vide toute la couche admin.
     */
    @GameTest(template = "empty", batch = "configurator_restart", timeoutTicks = 200)
    public static void dungeonWithWorldCustomBossSurvivesRestart(GameTestHelper helper) {
        ContentService content = ArcadiaDungeon.content();
        MinecraftServer server = helper.getLevel().getServer();
        String boss = "custom:" + GENERIC;
        try {
            helper.assertTrue(content.saveCustom(server, GENERIC, generic("Colosse", 120), "test").ok(),
                    "générique refusé");
            String json = dungeon(o -> o.getAsJsonObject("boss").addProperty("entity", boss));
            helper.assertTrue(content.saveDungeon(server, SANCTUM, json, "test").ok(), "boss générique refusé");
            content.stop(server);
            helper.assertTrue(ArcadiaDungeon.customEnemies().get(GENERIC).isEmpty(), "arrêt : générique resté");
            List<String> problems = content.start(server);
            helper.assertTrue(problems.isEmpty(), "problèmes au démarrage : " + problems);
            helper.assertTrue(ArcadiaDungeon.customEnemies().get(GENERIC).isPresent(), "générique perdu");
            helper.assertTrue(content.store().current().has(Kind.DUNGEON, SANCTUM), "donjon écarté");
            helper.assertTrue(ArcadiaDungeon.dungeons().get(SANCTUM).orElseThrow().boss().entity().equals(boss),
                    "boss du datapack revenu");
            // Audit M-5 : suppression refusée tant que le donjon le cite ; une partie ouverte avant garde sa copie.
            Result used = content.deleteCustom(server, GENERIC, "test");
            helper.assertTrue(!used.ok() && used.message().contains(SANCTUM), "suppression d'un boss cité : "
                    + used.message());
            UUID run = UUID.randomUUID();
            EnemyBook.open(run);
            try {
                helper.assertTrue(content.restore(server, Kind.DUNGEON, SANCTUM, "test").ok(), "donjon non rendu");
                helper.assertTrue(content.deleteCustom(server, GENERIC, "test").ok(), "suppression libre refusée");
                helper.assertTrue(EnemyKey.create(helper.getLevel(), boss) == null, "créé sans définition");
                Entity pinned = EnemyKey.create(helper.getLevel(), boss, run);
                helper.assertTrue(pinned instanceof com.arcadia.dungeon.entity.enemy.CustomEnemyEntity,
                        "partie ouverte : générique supprimé non recréé");
                pinned.discard();
            } finally {
                EnemyBook.close(run);
            }
        } finally {
            content.restore(server, Kind.DUNGEON, SANCTUM, "test");
            content.restore(server, Kind.CUSTOM_ENEMY, GENERIC, "test");
        }
        helper.succeed();
    }

    /** JSON hors bornes (trop long, valeurs, id, modèle absent, action non publiée) : refusé, rien ne change. */
    @GameTest(template = "empty", batch = "configurator", timeoutTicks = 200)
    public static void customEnemyOutOfBoundsIsRefused(GameTestHelper helper) {
        ContentService content = ArcadiaDungeon.content();
        MinecraftServer server = helper.getLevel().getServer();
        String ok = generic("Bornes", 50);
        List<String> refused = List.of(
                ok.replace("\"health\": 50", "\"health\": 999999"),
                ok.replace("\"windup_ticks\": 10", "\"windup_ticks\": 1"),
                ok.replace("\"range\": [0, 3]", "\"range\": [0, 99]"),
                ok.replace("sanctum_soldier", "modele_inexistant_gt"),
                ok.replace("\"id\": \"hit\",", "\"id\": \"hit\", \"action\": \"action_inexistante_gt\","),
                ok.replace("\"schema_version\": 1,", "\"schema_version\": 1, \"inconnu\": 1,"),
                ok + " ".repeat(ContentAction.MAX_CUSTOM_JSON));
        try {
            for (String json : refused) {
                helper.assertTrue(content.saveCustom(server, GENERIC, json, "test").answer() == Answer.INVALID,
                        "accepté : " + json.substring(0, Math.min(200, json.length())));
            }
            helper.assertTrue(content.saveCustom(server, "pas un id", ok, "test").answer() == Answer.INVALID,
                    "id invalide accepté");
            helper.assertTrue(!content.store().current().has(Kind.CUSTOM_ENEMY, GENERIC), "réglage gardé");
            // Plus long que la limite des autres genres, sous la sienne : accepté.
            String padded = ok + " ".repeat(ContentAction.MAX_JSON);
            helper.assertTrue(padded.length() > ContentAction.MAX_JSON && padded.length() < ContentAction.MAX_CUSTOM_JSON,
                    "taille d'essai");
            helper.assertTrue(content.saveCustom(server, GENERIC, padded, "test").ok(), "JSON long valide refusé");
            // Décodage : 8192 pour SAVE_CUSTOM seulement.
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            ContentAction.CODEC.encode(buf, new ContentAction(ContentAction.SAVE_CUSTOM, GENERIC, padded));
            helper.assertTrue(ContentAction.CODEC.decode(buf).json().equals(padded), "paquet long relu différent");
            FriendlyByteBuf other = new FriendlyByteBuf(Unpooled.buffer());
            other.writeVarInt(ContentAction.SAVE_DUNGEON);
            other.writeUtf(SANCTUM);
            other.writeUtf(padded, ContentAction.MAX_CUSTOM_JSON);
            helper.assertTrue(fails(() -> ContentAction.CODEC.decode(other)), "autre genre : JSON long accepté");
            FriendlyByteBuf tooLong = new FriendlyByteBuf(Unpooled.buffer());
            tooLong.writeVarInt(ContentAction.SAVE_CUSTOM);
            tooLong.writeUtf(GENERIC);
            tooLong.writeUtf("z".repeat(ContentAction.MAX_CUSTOM_JSON + 1), ContentAction.MAX_CUSTOM_JSON * 2);
            helper.assertTrue(fails(() -> ContentAction.CODEC.decode(tooLong)), "générique trop long accepté");
        } finally {
            content.restore(server, Kind.CUSTOM_ENEMY, GENERIC, "test");
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------- outils

    private static boolean fails(Runnable action) {
        try {
            action.run();
            return false;
        } catch (RuntimeException e) {
            return true;
        }
    }

    private static String enemy(String id, Consumer<JsonObject> edit) {
        JsonObject json = EnemyWriter.json(ArcadiaDungeon.enemies().base(id)
                .orElseGet(() -> ArcadiaDungeon.enemies().base(SOLDIER).orElseThrow()));
        edit.accept(json);
        return json.toString();
    }

    private static JsonObject attack(JsonObject enemy, String id) {
        for (JsonElement element : enemy.getAsJsonArray("attacks")) {
            if (element.getAsJsonObject().get("id").getAsString().equals(id)) {
                return element.getAsJsonObject();
            }
        }
        throw new AssertionError("attaque absente : " + id);
    }

    private static String dungeon(Consumer<JsonObject> edit) {
        JsonObject json = DungeonWriter.json(ArcadiaDungeon.dungeons().base(SANCTUM).orElseThrow());
        edit.accept(json);
        return json.toString();
    }

    private static JsonObject rooms(int min, int max, int depth) {
        JsonObject rooms = new JsonObject();
        rooms.addProperty("min", min);
        rooms.addProperty("max", max);
        rooms.addProperty("boss_depth", depth);
        return rooms;
    }

    /** Pose un ennemi comme le fait une partie : marqué avant sa préparation ({@code run} null : hors partie). */
    private static EnemyEntity spawn(GameTestHelper helper, String id, UUID run) {
        ServerLevel level = helper.getLevel();
        EnemyEntity enemy = (EnemyEntity) net.minecraft.world.entity.EntityType.byString(id).orElseThrow()
                .create(level);
        BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        enemy.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        if (run != null) {
            com.arcadia.dungeon.server.EntityMarks.markRun(enemy, run);
        }
        EventHooks.finalizeMobSpawn(enemy, level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
        enemy.setNoAi(false);
        level.addFreshEntity(enemy);
        return enemy;
    }

    private static List<Entity> tests(ServerLevel level, ServerPlayer op) {
        return level.getEntities((Entity) null, op.getBoundingBox().inflate(16),
                entity -> entity.getPersistentData().getBoolean(EnemyBook.TEST_TAG) && entity.isAlive());
    }

    private static ServerPlayer player(GameTestHelper helper, boolean operator) {
        ArcadiaDungeon.net().useSink((player, payload) ->
                SENT.computeIfAbsent(player.getUUID(), id -> new CopyOnWriteArrayList<>()).add(payload));
        ArcadiaDungeon.admin().mayAdmin(player -> OPERATORS.contains(player.getUUID())
                || player.hasPermissions(AdminService.PERMISSION));
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "cf_" + NAMES.incrementAndGet()));
        ArcadiaDungeon.runs().trackPlayer(player);
        if (operator) {
            OPERATORS.add(player.getUUID());
        }
        return player;
    }

    private static ContentState last(ServerPlayer player) {
        return AdminReplies.content(SENT.getOrDefault(player.getUUID(), List.of()));
    }

    private static String lastMessage(ServerPlayer player) {
        ContentState state = last(player);
        return state == null ? "(aucun état)" : state.message();
    }

    private static ContentOverrides read(GameTestHelper helper, MinecraftServer server) {
        try {
            com.arcadia.dungeon.archive.DeferredFiles.flush();
            ContentOverrides.Loaded loaded = ContentOverrides.parse(Files.readString(ContentStore.path(server),
                    StandardCharsets.UTF_8));
            helper.assertTrue(loaded.problems().isEmpty(), "fichier : " + loaded.problems());
            return loaded.overrides();
        } catch (java.io.IOException e) {
            throw new AssertionError("fichier du monde illisible : " + e.getMessage(), e);
        }
    }
}
