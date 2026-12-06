package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.archive.ArchiveService;
import com.arcadia.dungeon.archive.ArchiveSetup;
import com.arcadia.dungeon.archive.ChangeLog;
import com.arcadia.dungeon.archive.DatapackExport;
import com.arcadia.dungeon.archive.DatapackImport;
import com.arcadia.dungeon.archive.DatapackWriter;
import com.arcadia.dungeon.core.admin.ContentOverrides;
import com.arcadia.dungeon.core.archive.HistoryEntry;
import com.arcadia.dungeon.core.archive.HistoryLog;
import com.arcadia.dungeon.net.ArchiveAction;
import com.arcadia.dungeon.net.ArchiveState;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static com.arcadia.dungeon.gametest.ExportTestKit.CREATED;
import static com.arcadia.dungeon.gametest.ExportTestKit.SANCTUM;
import static com.arcadia.dungeon.gametest.ExportTestKit.SENT;
import static com.arcadia.dungeon.gametest.ExportTestKit.SOLDIER;
import static com.arcadia.dungeon.gametest.ExportTestKit.change;
import static com.arcadia.dungeon.gametest.ExportTestKit.compare;
import static com.arcadia.dungeon.gametest.ExportTestKit.dungeon;
import static com.arcadia.dungeon.gametest.ExportTestKit.enemy;
import static com.arcadia.dungeon.gametest.ExportTestKit.firstDaily;
import static com.arcadia.dungeon.gametest.ExportTestKit.last;
import static com.arcadia.dungeon.gametest.ExportTestKit.latest;
import static com.arcadia.dungeon.gametest.ExportTestKit.player;
import static com.arcadia.dungeon.gametest.ExportTestKit.reload;
import static com.arcadia.dungeon.gametest.ExportTestKit.restartOverlays;
import static com.arcadia.dungeon.gametest.ExportTestKit.snapshots;
import static com.arcadia.dungeon.gametest.ExportTestKit.stopOverlays;
import static com.arcadia.dungeon.gametest.ExportTestKit.testDir;
import static com.arcadia.dungeon.gametest.ExportTestKit.undoChanges;
import static com.arcadia.dungeon.gametest.ExportTestKit.CUSTOM;

/**
 * Export en datapack et historique : aller-retour (le pack exporté, rechargé seul, surcouches vidées, redonne
 * exactement le même contenu : quêtes, retraits, répliques, butin, ennemis, donjons, donjons créés), import comme
 * surcouche, noms et archives malveillants refusés, non-opérateur refusé, historique gardé, annulation sûre et refusée
 * si l'élément a changé depuis, rotation, paquets bornés. Espace {@code -Pgametests=export}.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_export")
@PrefixGameTestTemplate(false)
public final class ExportGameTests {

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
            DatapackExport.Written written = DatapackWriter.write(plan, dir.resolve("datapacks"),
                    dir.resolve("exports"), dir.resolve("work"));
            helper.assertTrue(Files.isRegularFile(written.folder().resolve("pack.mcmeta")), "pack.mcmeta absent");
            helper.assertTrue(Files.isRegularFile(written.zip()), "archive absente");
            JsonObject meta = JsonParser.parseString(Files.readString(written.folder().resolve("pack.mcmeta")))
                    .getAsJsonObject().getAsJsonObject("pack");
            helper.assertTrue(meta.get("pack_format").getAsInt() == 48, "pack_format " + meta.get("pack_format"));
            for (String expected : List.of("data/arcadia_dungeon/dungeon_quest/export_test_quest.json",
                    "data/arcadia_dungeon/dungeon_enemy/sanctum_soldier.json", "data/arcadia_dungeon/dungeon/sanctum.json",
                    "data/arcadia_dungeon/dungeon_custom_enemy/export_test_custom.json",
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
            helper.assertTrue(plan.notes().stream().anyMatch(n -> n.contains("export_enemies_custom")), "note ennemis absente");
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
                refused = e.getMessage().contains("import_path_refused");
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
                DatapackWriter.write(plan, dir.resolve("datapacks"), dir.resolve("exports"), dir.resolve("work"));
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
            helper.assertTrue(refused != null && refused.contains("undo_changed_since"), "annulation non sûre : " + refused);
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
    /**
     * Ennemi générique créé puis réglé : chaque modification est gardée avec l'état d'avant ; annuler le réglage rend
     * l'état précédent, annuler la création le retire du registre.
     */
    @GameTest(template = "empty", batch = "export")
    public static void customEnemyHistoryUndoes(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ArchiveService service = ArchiveSetup.service();
        HistoryLog log = service.history();
        helper.assertTrue(log != null, "historique non branché");
        String key = CUSTOM;
        try {
            ExportTestKit.custom(server, 41);
            HistoryEntry created = latest(log, ChangeLog.CUSTOM_ENEMY, key);
            helper.assertTrue(created != null && created.undoable() && created.before().isEmpty(),
                    "création non gardée : " + created);
            helper.assertTrue(ArcadiaDungeon.customEnemies().get(key).orElseThrow().health() == 41, "non appliqué");
            ExportTestKit.custom(server, 42);
            HistoryEntry changed = latest(log, ChangeLog.CUSTOM_ENEMY, key);
            helper.assertTrue(service.undo(server, "test_undo", changed.id()) == null, "annulation du réglage refusée");
            helper.assertTrue(ArcadiaDungeon.customEnemies().get(key).orElseThrow().health() == 41,
                    "réglage non annulé");
            ArcadiaDungeon.content().restore(server, ContentOverrides.Kind.CUSTOM_ENEMY, key, "test");
            HistoryEntry deleted = latest(log, ChangeLog.CUSTOM_ENEMY, key);
            helper.assertTrue(ArcadiaDungeon.customEnemies().get(key).isEmpty(), "non supprimé");
            helper.assertTrue(service.undo(server, "test_undo", deleted.id()) == null, "annulation de la suppression");
            helper.assertTrue(ArcadiaDungeon.customEnemies().get(key).orElseThrow().health() == 41, "non rendu");
        } finally {
            ArcadiaDungeon.content().restore(server, ContentOverrides.Kind.CUSTOM_ENEMY, key, "test");
        }
        helper.succeed();
    }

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

}
