package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.admin.AdminService;
import com.arcadia.dungeon.archive.ArchiveService;
import com.arcadia.dungeon.archive.ArchiveSetup;
import com.arcadia.dungeon.archive.ChangeLog;
import com.arcadia.dungeon.archive.DatapackExport;
import com.arcadia.dungeon.archive.DatapackImport;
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
import com.arcadia.dungeon.net.ArchiveAction;
import com.arcadia.dungeon.net.ArchiveState;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.io.OutputStream;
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
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Export en datapack et historique : aller-retour (le pack exporté, rechargé seul, surcouches vidées, redonne
 * exactement le même contenu : quêtes, retraits, répliques, butin, ennemis, donjons, donjons créés), import comme
 * surcouche, noms et archives malveillants refusés, non-opérateur refusé, historique gardé, annulation sûre et refusée
 * si l'élément a changé depuis, rotation, paquets bornés. Espace {@code -Pgametests=export}.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_export")
@PrefixGameTestTemplate(false)
public final class ExportGameTests {

    private static final String SOLDIER = "arcadia_dungeon:sanctum_soldier";
    private static final String SANCTUM = "arcadia_dungeon:sanctum";
    private static final String MERCHANT = "arcadia_dungeon:merchant";
    private static final String NEW_QUEST = "arcadia_dungeon:export_test_quest";
    private static final String REMOVED_QUEST = "arcadia_dungeon:swift_run";
    private static final String NEW_TABLE = "arcadia_dungeon:export_test_table";
    private static final String TREASURE = "arcadia_dungeon:treasure";
    private static final String CREATED = CreatedDungeon.PREFIX + "export_test";
    private static final AtomicInteger NAMES = new AtomicInteger();
    private static final Set<UUID> OPERATORS = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, List<CustomPacketPayload>> SENT = new ConcurrentHashMap<>();

    private ExportGameTests() {}

    // ---------------------------------------------------------------- aller-retour

    /**
     * Réglages du monde dans chaque catégorie, export, surcouches vidées, registres relus avec les packs d'origine plus
     * le pack exporté seulement : chaque registre redonne les mêmes définitions. Puis import du pack comme surcouche :
     * même contenu encore. Tout est remis à la fin.
     */
    @GameTest(template = "empty", batch = "export_roundtrip", timeoutTicks = 400)
    public static void exportedPackReloadedAloneGivesSameContent(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        String questModified = firstDaily();
        Path dir = testDir(server, "roundtrip");
        try {
            change(helper, server, questModified);
            Map<String, Map<ResourceLocation, ?>> before = snapshots();
            helper.assertTrue(before.get("dungeon_created").containsKey(ResourceLocation.parse(CREATED)),
                    "donjon créé absent avant l'export");

            DatapackExport.Plan plan = DatapackExport.collect(server, "gt_roundtrip", DatapackExport.DEFAULT_NAMESPACE,
                    DatapackExport.Category.ALL, "test");
            helper.assertTrue(plan.notes().isEmpty(), "notes : " + plan.notes());
            DatapackExport.Written written = DatapackExport.write(plan, dir.resolve("datapacks"),
                    dir.resolve("exports"), dir.resolve("work"));
            helper.assertTrue(Files.isRegularFile(written.folder().resolve("pack.mcmeta")), "pack.mcmeta absent");
            helper.assertTrue(Files.isRegularFile(written.zip()), "archive absente");
            JsonObject meta = JsonParser.parseString(Files.readString(written.folder().resolve("pack.mcmeta")))
                    .getAsJsonObject().getAsJsonObject("pack");
            helper.assertTrue(meta.get("pack_format").getAsInt() == 48, "pack_format " + meta.get("pack_format"));
            for (String expected : List.of("data/arcadia_dungeon/dungeon_quest/export_test_quest.json",
                    "data/arcadia_dungeon/dungeon_enemy/sanctum_soldier.json", "data/arcadia_dungeon/dungeon/sanctum.json",
                    "data/arcadia_dungeon/dungeon_chest_loot/export_test_table.json",
                    "data/arcadia_dungeon/dungeon_dialogue/merchant.json",
                    "data/arcadia_dungeon/dungeon_created/export_test.json",
                    "data/arcadia_dungeon/dungeon_removed/gt_roundtrip.json")) {
                helper.assertTrue(Files.isRegularFile(written.folder().resolve(expected)), "absent : " + expected);
            }

            // Surcouches vidées, pack exporté relu seul (avec les packs d'origine).
            stopOverlays(server);
            reload(server, null);
            helper.assertTrue(!snapshots().equals(before), "surcouches non vidées : la comparaison ne prouverait rien");
            reload(server, written.folder());
            compare(helper, before, snapshots(), "pack relu seul");

            // Import comme surcouche : packs d'origine seuls, réglages du monde reconstruits depuis le pack.
            reload(server, null);
            Map<String, String> files = DatapackImport.read(written.folder());
            int historyBefore = ArchiveSetup.service().history().size();
            DatapackImport.Result result = DatapackImport.apply(server, files, "test_import");
            helper.assertTrue(result.refused() == 0, "import : " + result.summary());
            compare(helper, before, snapshots(), "pack importé");
            HistoryLog log = ArchiveSetup.service().history();
            // Une seule entrée groupée par import, aucune entrée par élément.
            List<HistoryEntry> added = log == null ? List.of() : log.all().subList(historyBefore, log.size());
            helper.assertTrue(added.size() == 1 && added.get(0).kind().equals(ChangeLog.IMPORT)
                    && added.get(0).author().equals("test_import"), "import non gardé en une entrée : "
                    + added.stream().map(e -> e.kind() + "/" + e.target()).toList());

            // Zip : mêmes fichiers.
            Map<String, String> zipped = DatapackImport.read(written.zip());
            helper.assertTrue(zipped.equals(files), "archive différente du dossier");
        } catch (IOException e) {
            throw new AssertionError("export : " + e.getMessage(), e);
        } finally {
            reload(server, null);
            restartOverlays(server);
            undoChanges(server, questModified);
        }
        helper.succeed();
    }

    /** Autre espace de noms : identifiants renommés, ennemis et retraits laissés de côté avec une note. */
    @GameTest(template = "empty", batch = "export")
    public static void customNamespaceSharesWithoutOverwriting(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        try {
            enemy(server, 71);
            dungeon(server, 4);
            DatapackExport.Plan plan = DatapackExport.collect(server, "gt_share", "partage",
                    DatapackExport.Category.ALL, "test");
            helper.assertTrue(plan.files().containsKey("data/partage/dungeon/sanctum.json"), "donjon non renommé");
            helper.assertTrue(plan.files().containsKey("data/partage/dungeon_loot/sanctum.json"), "butin non suivi");
            helper.assertTrue(plan.files().keySet().stream().noneMatch(p -> p.startsWith("data/arcadia_dungeon/")),
                    "fichier sous arcadia_dungeon : " + plan.files().keySet());
            helper.assertTrue(plan.notes().stream().anyMatch(n -> n.contains("ennemis")), "note ennemis absente");
        } finally {
            ArcadiaDungeon.content().restore(server, ContentOverrides.Kind.ENEMY, SOLDIER, "test");
            ArcadiaDungeon.content().restore(server, ContentOverrides.Kind.DUNGEON, SANCTUM, "test");
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------- sécurité

    /** Noms de pack et espaces de noms dangereux refusés ; rien n'est écrit hors du dossier prévu. */
    @GameTest(template = "empty", batch = "export")
    public static void maliciousNamesAreRefused(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Path dir = testDir(server, "names");
        DatapackExport.useFolders(dir.resolve("datapacks"), dir.resolve("exports"));
        try {
            ArchiveService service = ArchiveSetup.service();
            for (String bad : List.of("../evil", "..", "a/b", "a\\b", "C:\\x", "CON", "nom espace", "x".repeat(60),
                    "arcadia_dungeon_kits", "", "%2e%2e")) {
                String refused = service.export(server, "test", bad, "", DatapackExport.Category.ALL, done -> {});
                helper.assertTrue(refused != null, "nom accepté : " + bad);
                helper.assertTrue(service.importPack(server, "test", bad, done -> {}) != null, "import accepté : " + bad);
            }
            for (String bad : List.of("minecraft", "../ns", "a:b", "A B")) {
                helper.assertTrue(service.export(server, "test", "ok", bad, DatapackExport.Category.ALL,
                        done -> {}) != null, "espace de noms accepté : " + bad);
            }
            helper.assertTrue(!Files.exists(dir.getParent().resolve("evil")), "écrit hors du dossier");
            // Archive malveillante : chemin qui remonte, refusée entière.
            Path zip = dir.resolve("evil.zip");
            Files.createDirectories(dir);
            try (OutputStream out = Files.newOutputStream(zip); ZipOutputStream z = new ZipOutputStream(out)) {
                z.putNextEntry(new ZipEntry("data/arcadia_dungeon/dungeon_quest/ok.json"));
                z.write("{}".getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
                z.putNextEntry(new ZipEntry("../../evil.json"));
                z.write("{}".getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
            boolean refused = false;
            try {
                DatapackImport.read(zip);
            } catch (IOException e) {
                refused = e.getMessage().contains("chemin refusé");
            }
            helper.assertTrue(refused, "archive malveillante acceptée");
            // Dossier existant qui n'est pas un export : jamais remplacé.
            Path foreign = dir.resolve("datapacks").resolve("etranger");
            Files.createDirectories(foreign);
            Files.writeString(foreign.resolve("pack.mcmeta"), "{}");
            DatapackExport.Plan plan = DatapackExport.collect(server, "etranger", DatapackExport.DEFAULT_NAMESPACE,
                    DatapackExport.Category.LOOT, "test");
            boolean kept = false;
            try {
                DatapackExport.write(plan, dir.resolve("datapacks"), dir.resolve("exports"), dir.resolve("work"));
            } catch (IOException e) {
                kept = true;
            }
            helper.assertTrue(kept && Files.readString(foreign.resolve("pack.mcmeta")).equals("{}"),
                    "pack étranger remplacé");
        } catch (IOException e) {
            throw new AssertionError(e.getMessage(), e);
        } finally {
            DatapackExport.useFolders(null, null);
        }
        helper.succeed();
    }

    /** Sans permission : rien n'est fait ni envoyé (export, import, page, annulation). */
    @GameTest(template = "empty", batch = "export")
    public static void nonOperatorIsRefused(GameTestHelper helper) {
        ServerPlayer player = player(helper, false);
        ArchiveService service = ArchiveSetup.service();
        for (ArchiveAction action : List.of(ArchiveAction.export("gt_denied", "", 0), ArchiveAction.importPack("x"),
                ArchiveAction.of(ArchiveAction.STATE), ArchiveAction.undo(1))) {
            helper.assertTrue(service.onAction(player, action) == null, "non-opérateur accepté : " + action.op());
        }
        helper.assertTrue(SENT.getOrDefault(player.getUUID(), List.of()).stream()
                .noneMatch(p -> p instanceof ArchiveState), "état envoyé à un non-opérateur");
        helper.assertTrue(!service.busy(), "export lancé");
        ServerPlayer op = player(helper, true);
        ArchiveState state = service.onAction(op, ArchiveAction.of(ArchiveAction.STATE));
        helper.assertTrue(state != null && state.answer() == ArchiveState.NONE, "opérateur refusé");
        helper.succeed();
    }

    /** Export lancé par le réseau : réponse « lancé », écrit hors du thread serveur, puis réponse « terminé ». */
    @GameTest(template = "empty", batch = "export_async", timeoutTicks = 400)
    public static void exportRunsOffThreadAndAnswers(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Path dir = testDir(server, "async");
        DatapackExport.useFolders(dir.resolve("datapacks"), dir.resolve("exports"));
        ServerPlayer op = player(helper, true);
        ArchiveState started = ArchiveSetup.service().onAction(op, ArchiveAction.export("gt_async", "", 1));
        helper.assertTrue(started != null && started.answer() == ArchiveState.STARTED, "non lancé : "
                + (started == null ? "" : started.message()));
        helper.succeedWhen(() -> {
            ArchiveState last = last(op);
            helper.assertTrue(last != null && last.answer() == ArchiveState.DONE, "pas encore terminé");
            helper.assertTrue(Files.isRegularFile(dir.resolve("datapacks/gt_async/pack.mcmeta")), "pack absent");
            helper.assertTrue(Files.isRegularFile(dir.resolve("exports/gt_async.zip")), "archive absente");
            helper.assertTrue(last.packs().contains("gt_async"), "pack non importable");
            DatapackExport.useFolders(null, null);
        });
    }

    // ---------------------------------------------------------------- historique

    /**
     * Modification gardée (qui, genre, avant / après) ; annulation qui remet l'état d'avant ; annulation refusée si
     * l'élément a été modifié depuis ; modification sans annulation (triche, export) refusée.
     */
    @GameTest(template = "empty", batch = "export")
    public static void historyRecordsAndUndoesSafely(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ArchiveService service = ArchiveSetup.service();
        HistoryLog log = service.history();
        helper.assertTrue(log != null, "historique non branché");
        try {
            enemy(server, 61);
            HistoryEntry first = latest(log, ChangeLog.ENEMY, SOLDIER);
            helper.assertTrue(first != null && first.author().equals("test") && first.undoable()
                    && first.before().isEmpty() && first.after().contains("61"), "modification non gardée : " + first);
            helper.assertTrue(service.undo(server, "test_undo", first.id()) == null, "annulation refusée");
            helper.assertTrue(!ArcadiaDungeon.content().store().current().has(ContentOverrides.Kind.ENEMY, SOLDIER),
                    "réglage toujours là");
            HistoryEntry undo = latest(log, ChangeLog.ENEMY, SOLDIER);
            helper.assertTrue(undo.action().equals("undo") && undo.undoOf() == first.id()
                    && undo.author().equals("test_undo"), "annulation non gardée : " + undo);
            helper.assertTrue(service.undo(server, "test_undo", first.id()) != null, "annulée deux fois");

            enemy(server, 62);
            HistoryEntry a = latest(log, ChangeLog.ENEMY, SOLDIER);
            enemy(server, 63);
            HistoryEntry b = latest(log, ChangeLog.ENEMY, SOLDIER);
            String refused = service.undo(server, "test_undo", a.id());
            helper.assertTrue(refused != null && refused.contains("modifié depuis"), "annulation non sûre : " + refused);
            helper.assertTrue(ArcadiaDungeon.enemies().get(SOLDIER).orElseThrow().health() == 63, "état changé");
            helper.assertTrue(service.undo(server, "test_undo", b.id()) == null, "annulation de la dernière refusée");
            helper.assertTrue(ArcadiaDungeon.enemies().get(SOLDIER).orElseThrow().health() == 62, "état d'avant non remis");

            ChangeLog.note(ChangeLog.CHEAT, "joueur", "level", "test", "", "10");
            HistoryEntry cheat = latest(log, ChangeLog.CHEAT, "joueur");
            helper.assertTrue(service.undo(server, "test", cheat.id()) != null, "triche annulée");

            // Page filtrée par genre et auteur, la plus récente d'abord.
            HistoryLog.Page page = log.page(ChangeLog.ENEMY, "test_undo", 0, ArchiveState.PER_PAGE);
            helper.assertTrue(!page.entries().isEmpty() && page.entries().stream().allMatch(e ->
                    e.kind().equals(ChangeLog.ENEMY) && e.author().equals("test_undo")), "filtre");
            // Relu depuis le fichier.
            com.arcadia.dungeon.archive.DeferredFiles.flush();
            HistoryLog reread = new HistoryLog(log.live().getParent(), ArchiveService.HISTORY, 1_000_000);
            reread.load();
            helper.assertTrue(reread.find(b.id()).map(e -> e.equals(b)).orElse(false), "absent du fichier");
        } catch (IOException e) {
            throw new AssertionError(e.getMessage(), e);
        } finally {
            ArcadiaDungeon.content().restore(server, ContentOverrides.Kind.ENEMY, SOLDIER, "test");
        }
        helper.succeed();
    }

    /** Rotation : le fichier courant plein devient {@code .1}, l'ancien {@code .1} est oublié ; relu à l'identique. */
    @GameTest(template = "empty", batch = "export")
    public static void historyRotates(GameTestHelper helper) {
        Path dir = testDir(helper.getLevel().getServer(), "rotation");
        try {
            HistoryLog log = new HistoryLog(dir, "h", 4);
            for (int i = 0; i < 11; i++) {
                log.append(i, "op", ChangeLog.LOOT, "t" + i, "save", "", "v" + i, true, 0);
            }
            helper.assertTrue(log.size() == 7, "entrées gardées : " + log.size());
            log.flush();
            helper.assertTrue(Files.readAllLines(log.live()).size() == 3, "fichier courant");
            helper.assertTrue(Files.readAllLines(log.old()).size() == 4, "fichier .1");
            helper.assertTrue(log.find(1).isEmpty() && log.find(5).isPresent(), "oubli des plus anciennes");
            HistoryLog reread = new HistoryLog(dir, "h", 4);
            reread.load();
            helper.assertTrue(reread.all().equals(log.all()), "relu différent");
        } catch (IOException e) {
            throw new AssertionError(e.getMessage(), e);
        }
        helper.succeed();
    }

    /** Paquets bornés : catégorie, page et annulation hors bornes refusées au décodage ; page de 12 lignes au plus. */
    @GameTest(template = "empty", batch = "export")
    public static void packetsAreBounded(GameTestHelper helper) {
        for (ArchiveAction bad : List.of(new ArchiveAction(ArchiveAction.EXPORT, "x", "", 99, "", "", 0, 0),
                new ArchiveAction(9, "", "", 0, "", "", 0, 0),
                new ArchiveAction(ArchiveAction.PAGE, "", "", 0, "", "", ArchiveAction.MAX_PAGE + 1, 0))) {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            ArchiveAction.CODEC.encode(buf, bad);
            boolean refused = false;
            try {
                ArchiveAction.CODEC.decode(buf);
            } catch (RuntimeException e) {
                refused = true;
            }
            helper.assertTrue(refused, "paquet hors bornes accepté");
        }
        FriendlyByteBuf name = new FriendlyByteBuf(Unpooled.buffer());
        name.writeVarInt(ArchiveAction.EXPORT);
        name.writeUtf("x".repeat(200));
        boolean refused = false;
        try {
            ArchiveAction.CODEC.decode(name);
        } catch (RuntimeException e) {
            refused = true;
        }
        helper.assertTrue(refused, "nom trop long accepté");
        List<ArchiveState.Row> rows = new ArrayList<>();
        for (int i = 0; i < ArchiveState.PER_PAGE + 1; i++) {
            rows.add(new ArchiveState.Row(i + 1, 0, "a", "k", "t", "save", "", "", false));
        }
        boolean tooLong = false;
        try {
            ArchiveState.CODEC.encode(new FriendlyByteBuf(Unpooled.buffer()), new ArchiveState(0, "", false,
                    List.of(), rows, 0, 1, 13, List.of(), List.of(), "", ""));
        } catch (RuntimeException e) {
            tooLong = true;
        }
        helper.assertTrue(tooLong, "page trop longue envoyée");
        ArchiveState ok = new ArchiveState(1, "m", true, List.of("p"), rows.subList(0, 2), 0, 1, 2, List.of("loot"),
                List.of("op"), "loot", "op");
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        ArchiveState.CODEC.encode(buf, ok);
        helper.assertTrue(ArchiveState.CODEC.decode(buf).equals(ok), "aller-retour du paquet");
        helper.succeed();
    }

    // ---------------------------------------------------------------- réglages du test

    private static String firstDaily() {
        for (QuestDefinition quest : ArcadiaDungeon.quests().definitions().all()) {
            if (quest.daily() && !quest.id().equals(REMOVED_QUEST)) {
                return quest.id();
            }
        }
        throw new AssertionError("aucune quête du jour");
    }

    /** Un réglage du monde dans chaque catégorie, par les services du menu. */
    private static void change(GameTestHelper helper, MinecraftServer server, String questModified) {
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
        dungeon(server, 5);
        String refused = CreatorSetup.service().setCreated(server, CREATED, new CreatedDungeon(CREATED, "Export test",
                SANCTUM, CreatorSpec.of(SANCTUM, 42)), "test", "save");
        helper.assertTrue(refused == null, "donjon créé : " + refused);
    }

    private static void enemy(MinecraftServer server, int health) {
        JsonObject json = EnemyWriter.json(ArcadiaDungeon.enemies().base(SOLDIER).orElseThrow());
        json.addProperty("health", health);
        AdminService.Result result = ArcadiaDungeon.content().saveEnemy(server, SOLDIER, json.toString(), "test");
        if (!result.ok()) {
            throw new AssertionError("ennemi : " + result.message());
        }
    }

    private static void dungeon(MinecraftServer server, int lives) {
        JsonObject json = DungeonWriter.json(ArcadiaDungeon.dungeons().base(SANCTUM).orElseThrow());
        json.addProperty("lives", lives);
        AdminService.Result result = ArcadiaDungeon.content().saveDungeon(server, SANCTUM, json.toString(), "test");
        if (!result.ok()) {
            throw new AssertionError("donjon : " + result.message());
        }
    }

    private static void ok(GameTestHelper helper, AdminService.Result result, String what) {
        helper.assertTrue(result.ok(), what + " : " + result.message());
    }

    private static void undoChanges(MinecraftServer server, String questModified) {
        AdminService admin = ArcadiaDungeon.admin();
        admin.restoreQuest(server, questModified, "test");
        admin.deleteQuest(server, NEW_QUEST, "test");
        admin.restoreQuest(server, REMOVED_QUEST, "test");
        admin.setLine(server, MERCHANT, "hello", 0, "", "test");
        ArcadiaDungeon.lootAdmin().setTable(server, NEW_TABLE, null, false, "test");
        ArcadiaDungeon.lootAdmin().setTable(server, TREASURE, null, false, "test");
        ArcadiaDungeon.content().restore(server, ContentOverrides.Kind.ENEMY, SOLDIER, "test");
        ArcadiaDungeon.content().restore(server, ContentOverrides.Kind.DUNGEON, SANCTUM, "test");
        CreatorSetup.service().setCreated(server, CREATED, null, "test", "delete");
    }

    /** Registres comparés, par dossier. */
    private static List<DataRegistry<?>> registries() {
        return List.of(ArcadiaDungeon.quests().definitions(), ArcadiaDungeon.dialogues().trees(),
                ArcadiaDungeon.lootAdmin().tables().registry(), ArcadiaDungeon.enemies(), ArcadiaDungeon.dungeons());
    }

    private static Map<String, Map<ResourceLocation, ?>> snapshots() {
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

    private static void compare(GameTestHelper helper, Map<String, Map<ResourceLocation, ?>> expected,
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

    private static void stopOverlays(MinecraftServer server) {
        ArcadiaDungeon.admin().stop();
        ArcadiaDungeon.content().stop(server);
        ArcadiaDungeon.lootAdmin().tables().clear();
        CreatorSetup.service().stop();
    }

    private static void restartOverlays(MinecraftServer server) {
        ArcadiaDungeon.admin().start(server);
        ArcadiaDungeon.lootAdmin().tables().load(server);
        ArcadiaDungeon.content().start(server);
        CreatorSetup.service().start(server);
    }

    /**
     * Relit les registres comme un rechargement des datapacks : packs chargés par le serveur, plus {@code pack}
     * (dossier d'un pack exporté, prioritaire) s'il est donné.
     */
    private static void reload(MinecraftServer server, Path pack) {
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

    private static Map<ResourceLocation, JsonElement> packFiles(Path pack, String folder) {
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

    private static Path testDir(MinecraftServer server, String name) {
        Path dir = server.getWorldPath(LevelResource.ROOT).resolve("gametest-export").resolve(name + "-"
                + NAMES.incrementAndGet());
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new AssertionError(e.getMessage(), e);
        }
        return dir;
    }

    private static HistoryEntry latest(HistoryLog log, String kind, String target) {
        List<HistoryEntry> all = log.all();
        for (int i = all.size() - 1; i >= 0; i--) {
            if (all.get(i).kind().equals(kind) && all.get(i).target().equals(target)) {
                return all.get(i);
            }
        }
        return null;
    }

    private static ServerPlayer player(GameTestHelper helper, boolean operator) {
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

    private static ArchiveState last(ServerPlayer player) {
        List<CustomPacketPayload> sent = SENT.getOrDefault(player.getUUID(), List.of());
        for (int i = sent.size() - 1; i >= 0; i--) {
            if (sent.get(i) instanceof ArchiveState state) {
                return state;
            }
        }
        return null;
    }
}
