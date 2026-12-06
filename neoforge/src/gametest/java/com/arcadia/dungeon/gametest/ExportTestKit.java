package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.admin.AdminService;
import com.arcadia.dungeon.archive.ArchiveSetup;
import com.arcadia.dungeon.core.admin.ContentOverrides;
import com.arcadia.dungeon.core.archive.HistoryEntry;
import com.arcadia.dungeon.core.archive.HistoryLog;
import com.arcadia.dungeon.core.creator.CreatedDungeon;
import com.arcadia.dungeon.core.creator.CreatorSpec;
import com.arcadia.dungeon.core.dungeon.DungeonWriter;
import com.arcadia.dungeon.core.enemy.EnemyWriter;
import com.arcadia.dungeon.core.gear.ChestTableJson;
import com.arcadia.dungeon.core.quest.QuestDefinition;
import com.arcadia.dungeon.core.quest.QuestWriter;
import com.arcadia.dungeon.creator.CreatorSetup;
import com.arcadia.dungeon.data.DataRegistry;
import com.arcadia.dungeon.net.ArchiveState;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

/**
 * Aides des GameTests de l'export : changements d'essai et leur retrait, instantanés des registres, rechargement
 * d'un pack seul, lecture des fichiers d'un pack, joueurs factices et réponses reçues.
 */
public final class ExportTestKit {

    private ExportTestKit() {}

    static final String SOLDIER = "arcadia_dungeon:sanctum_soldier";

    static final String SANCTUM = "arcadia_dungeon:sanctum";

    static final String MERCHANT = "arcadia_dungeon:merchant";

    static final String NEW_QUEST = "arcadia_dungeon:export_test_quest";

    static final String REMOVED_QUEST = "arcadia_dungeon:swift_run";

    static final String NEW_TABLE = "arcadia_dungeon:export_test_table";

    static final String TREASURE = "arcadia_dungeon:treasure";

    static final String CREATED = CreatedDungeon.PREFIX + "export_test";
    /** Ennemi générique créé dans le monde (id absent du datapack). */
    static final String CUSTOM = "arcadia_dungeon:export_test_custom";

    static String customJson(int health) {
        return """
                { "schema_version": 1, "name": "Générique d'export", "model": "sanctum_soldier",
                  "health": %d, "damage": 4, "armor": 2, "speed": 0.25, "knockback_resistance": 0.2, "follow_range": 24,
                  "attacks": [ { "id": "hit", "windup_ticks": 10, "recover_ticks": 10, "cooldown_ticks": 40,
                    "range": [0, 3] } ] }
                """.formatted(health);
    }

    static void custom(MinecraftServer server, int health) {
        AdminService.Result result = ArcadiaDungeon.content().saveCustom(server, CUSTOM, customJson(health), "test");
        if (!result.ok()) {
            throw new AssertionError("ennemi générique : " + result.message());
        }
    }

    static final AtomicInteger NAMES = new AtomicInteger();

    static final Set<UUID> OPERATORS = ConcurrentHashMap.newKeySet();

    static final Map<UUID, List<CustomPacketPayload>> SENT = new ConcurrentHashMap<>();

    // ---------------------------------------------------------------- réglages du test

    static String firstDaily() {
        for (QuestDefinition quest : ArcadiaDungeon.quests().definitions().all()) {
            if (quest.daily() && !quest.id().equals(REMOVED_QUEST)) {
                return quest.id();
            }
        }
        throw new AssertionError("aucune quête du jour");
    }

    /** Un réglage du monde dans chaque catégorie, par les services du menu. */
    static void change(GameTestHelper helper, MinecraftServer server, String questModified) {
        AdminService admin = ArcadiaDungeon.admin();
        QuestDefinition daily = ArcadiaDungeon.quests().definitions().base(questModified).orElseThrow();
        JsonObject modified = QuestWriter.json(daily);
        modified.addProperty("weight", daily.weight() + 3);
        ok(helper, admin.saveQuest(server, questModified, modified.toString(), "test"), "quête modifiée");
        ok(helper, admin.saveQuest(server, NEW_QUEST, QuestWriter.write(daily), "test"), "quête ajoutée");
        ok(helper, admin.deleteQuest(server, REMOVED_QUEST, "test"), "quête retirée");
        ok(helper, admin.setLine(server, MERCHANT, "hello", 0, "Bonjour depuis l'export", "test"), "réplique");
        String table = ChestTableJson.write(ArcadiaDungeon.lootAdmin().tables().registry().base(TREASURE)
                .orElseThrow());
        helper.assertTrue(ArcadiaDungeon.lootAdmin().setTable(server, NEW_TABLE, table, false, "test") == null,
                "table ajoutée");
        helper.assertTrue(ArcadiaDungeon.lootAdmin().setTable(server, TREASURE, null, true, "test") == null,
                "table retirée");
        enemy(server, 77);
        custom(server, 55);
        dungeon(server, 5);
        String refused = CreatorSetup.service().setCreated(server, CREATED, new CreatedDungeon(CREATED, "Export test",
                SANCTUM, CreatorSpec.of(SANCTUM, 42)), "test", "save");
        helper.assertTrue(refused == null, "donjon créé : " + refused);
    }

    static void enemy(MinecraftServer server, int health) {
        JsonObject json = EnemyWriter.json(ArcadiaDungeon.enemies().base(SOLDIER).orElseThrow());
        json.addProperty("health", health);
        AdminService.Result result = ArcadiaDungeon.content().saveEnemy(server, SOLDIER, json.toString(), "test");
        if (!result.ok()) {
            throw new AssertionError("ennemi : " + result.message());
        }
    }

    static void dungeon(MinecraftServer server, int lives) {
        JsonObject json = DungeonWriter.json(ArcadiaDungeon.dungeons().base(SANCTUM).orElseThrow());
        json.addProperty("lives", lives);
        AdminService.Result result = ArcadiaDungeon.content().saveDungeon(server, SANCTUM, json.toString(), "test");
        if (!result.ok()) {
            throw new AssertionError("donjon : " + result.message());
        }
    }

    static void ok(GameTestHelper helper, AdminService.Result result, String what) {
        helper.assertTrue(result.ok(), what + " : " + result.message());
    }

    static void undoChanges(MinecraftServer server, String questModified) {
        AdminService admin = ArcadiaDungeon.admin();
        admin.restoreQuest(server, questModified, "test");
        admin.deleteQuest(server, NEW_QUEST, "test");
        admin.restoreQuest(server, REMOVED_QUEST, "test");
        admin.setLine(server, MERCHANT, "hello", 0, "", "test");
        ArcadiaDungeon.lootAdmin().setTable(server, NEW_TABLE, null, false, "test");
        ArcadiaDungeon.lootAdmin().setTable(server, TREASURE, null, false, "test");
        ArcadiaDungeon.content().restore(server, ContentOverrides.Kind.ENEMY, SOLDIER, "test");
        ArcadiaDungeon.content().restore(server, ContentOverrides.Kind.CUSTOM_ENEMY, CUSTOM, "test");
        ArcadiaDungeon.content().restore(server, ContentOverrides.Kind.DUNGEON, SANCTUM, "test");
        CreatorSetup.service().setCreated(server, CREATED, null, "test", "delete");
    }

    /** Registres comparés, par dossier. */
    static List<DataRegistry<?>> registries() {
        return List.of(ArcadiaDungeon.quests().definitions(), ArcadiaDungeon.dialogues().trees(),
                ArcadiaDungeon.lootAdmin().tables().registry(), ArcadiaDungeon.enemies(), ArcadiaDungeon.customEnemies(),
                ArcadiaDungeon.dungeons());
    }

    static Map<String, Map<ResourceLocation, ?>> snapshots() {
        Map<String, Map<ResourceLocation, ?>> out = new LinkedHashMap<>();
        for (DataRegistry<?> registry : registries()) {
            out.put(registry.folder(), registry.snapshot());
        }
        Map<ResourceLocation, Object> created = new LinkedHashMap<>();
        ArcadiaDungeon.dungeons().snapshot().forEach((id, d) -> {
            if (id.getPath().startsWith("created/")) {
                created.put(id, d);
            }
        });
        out.put("dungeon_created", created);
        return out;
    }

    static void compare(GameTestHelper helper, Map<String, Map<ResourceLocation, ?>> expected,
                                Map<String, Map<ResourceLocation, ?>> actual, String when) {
        for (Map.Entry<String, Map<ResourceLocation, ?>> folder : expected.entrySet()) {
            Map<ResourceLocation, ?> want = folder.getValue();
            Map<ResourceLocation, ?> got = actual.get(folder.getKey());
            if (!want.keySet().equals(got.keySet())) {
                throw new AssertionError(when + " : " + folder.getKey() + " identifiants différents : attendu "
                        + want.keySet() + ", obtenu " + got.keySet());
            }
            for (ResourceLocation id : want.keySet()) {
                if (!Objects.equals(want.get(id), got.get(id))) {
                    throw new AssertionError(when + " : " + folder.getKey() + " " + id + " différent :\n attendu "
                            + want.get(id) + "\n obtenu  " + got.get(id));
                }
            }
        }
    }

    static void stopOverlays(MinecraftServer server) {
        ArcadiaDungeon.admin().stop();
        ArcadiaDungeon.content().stop(server);
        ArcadiaDungeon.lootAdmin().tables().clear();
        CreatorSetup.service().stop();
    }

    static void restartOverlays(MinecraftServer server) {
        ArcadiaDungeon.admin().start(server);
        ArcadiaDungeon.lootAdmin().tables().load(server);
        ArcadiaDungeon.content().start(server);
        CreatorSetup.service().start(server);
    }

    /**
     * Relit les registres comme un rechargement des datapacks : packs chargés par le serveur, plus {@code pack}
     * (dossier d'un pack exporté, prioritaire) s'il est donné.
     */
    static void reload(MinecraftServer server, Path pack) {
        List<DataRegistry<?>> all = new ArrayList<>(registries());
        all.add(ArchiveSetup.removals());
        all.add(CreatorSetup.packCreated());
        for (DataRegistry<?> registry : all) {
            Map<ResourceLocation, JsonElement> files = DataRegistry.scan(server.getResourceManager(), registry.folder());
            if (pack != null) {
                files.putAll(packFiles(pack, registry.folder()));
            }
            registry.load(files);
        }
    }

    static Map<ResourceLocation, JsonElement> packFiles(Path pack, String folder) {
        Map<ResourceLocation, JsonElement> files = new LinkedHashMap<>();
        Path data = pack.resolve("data");
        if (!Files.isDirectory(data)) {
            return files;
        }
        try (Stream<Path> namespaces = Files.list(data)) {
            for (Path ns : namespaces.toList()) {
                Path root = ns.resolve(folder);
                if (!Files.isDirectory(root)) {
                    continue;
                }
                try (Stream<Path> walk = Files.walk(root)) {
                    for (Path file : walk.filter(p -> p.toString().endsWith(".json")).toList()) {
                        String path = root.relativize(file).toString().replace('\\', '/');
                        path = path.substring(0, path.length() - ".json".length());
                        files.put(ResourceLocation.fromNamespaceAndPath(ns.getFileName().toString(), path),
                                JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)));
                    }
                }
            }
        } catch (IOException e) {
            throw new AssertionError("pack illisible : " + e.getMessage(), e);
        }
        return files;
    }

    static Path testDir(MinecraftServer server, String name) {
        Path dir = server.getWorldPath(LevelResource.ROOT).resolve("gametest-export").resolve(name + "-"
                + NAMES.incrementAndGet());
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new AssertionError(e.getMessage(), e);
        }
        return dir;
    }

    static HistoryEntry latest(HistoryLog log, String kind, String target) {
        List<HistoryEntry> all = log.all();
        for (int i = all.size() - 1; i >= 0; i--) {
            if (all.get(i).kind().equals(kind) && all.get(i).target().equals(target)) {
                return all.get(i);
            }
        }
        return null;
    }

    static ServerPlayer player(GameTestHelper helper, boolean operator) {
        ArcadiaDungeon.net().useSink((player, payload) ->
                SENT.computeIfAbsent(player.getUUID(), id -> new CopyOnWriteArrayList<>()).add(payload));
        ArcadiaDungeon.admin().mayAdmin(player -> OPERATORS.contains(player.getUUID())
                || player.hasPermissions(AdminService.PERMISSION));
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ex_" + NAMES.incrementAndGet()));
        if (operator) {
            OPERATORS.add(player.getUUID());
        }
        return player;
    }

    static ArchiveState last(ServerPlayer player) {
        List<CustomPacketPayload> sent = SENT.getOrDefault(player.getUUID(), List.of());
        for (int i = sent.size() - 1; i >= 0; i--) {
            if (sent.get(i) instanceof ArchiveState state) {
                return state;
            }
        }
        return null;
    }
}
