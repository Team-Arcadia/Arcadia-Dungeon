package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.archive.DatapackExport;
import com.arcadia.dungeon.archive.DatapackImport;
import com.arcadia.dungeon.archive.DatapackWriter;
import com.arcadia.dungeon.archive.DeferredFiles;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelJson;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.model.ModelService;
import com.arcadia.dungeon.model.ModelStore;
import com.arcadia.dungeon.net.ModelChunk;
import com.arcadia.dungeon.net.ModelResult;
import com.arcadia.dungeon.net.ModelUpload;
import com.arcadia.dungeon.net.Network;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static com.arcadia.dungeon.gametest.ModelTestKit.SENT;
import static com.arcadia.dungeon.gametest.ModelTestKit.bytes;
import static com.arcadia.dungeon.gametest.ModelTestKit.cleanup;
import static com.arcadia.dungeon.gametest.ModelTestKit.decodes;
import static com.arcadia.dungeon.gametest.ModelTestKit.giantHeader;
import static com.arcadia.dungeon.gametest.ModelTestKit.json;
import static com.arcadia.dungeon.gametest.ModelTestKit.last;
import static com.arcadia.dungeon.gametest.ModelTestKit.padded;
import static com.arcadia.dungeon.gametest.ModelTestKit.player;
import static com.arcadia.dungeon.gametest.ModelTestKit.png;
import static com.arcadia.dungeon.gametest.ModelTestKit.received;
import static com.arcadia.dungeon.gametest.ModelTestKit.service;
import static com.arcadia.dungeon.gametest.ModelTestKit.tooManyBones;

/**
 * Modèles de l'atelier côté serveur : publication en morceaux validée et diffusée, modèles hostiles refusés,
 * plafonds, permission et limiteur, retour au défaut, synchronisation étalée à la connexion, fichiers du monde et
 * versions précédentes, export puis import. Espace {@code -Pgametests=models}. Chaque test a son lot (ils partagent
 * le magasin du serveur) et remet le magasin comme il l'a trouvé.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_models")
@PrefixGameTestTemplate(false)
public final class ModelGameTests {

    private ModelGameTests() {}

    // ---------------------------------------------------------------- publication

    /**
     * Un éditeur publie un modèle en trois morceaux (un par tick) : vérifié hors du thread serveur, gardé, réponse
     * « accepté », et un autre joueur reçoit les morceaux, les recolle et retrouve les octets publiés.
     */
    @GameTest(template = "empty", batch = "models_publish", timeoutTicks = 200)
    public static void publishInChunksReachesEveryone(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelService service = service();
        String id = "peaks_squire";
        service.reset(server, "test", id);
        ServerPlayer editor = player(helper, true);
        ServerPlayer watcher = player(helper, false);
        service.connect(watcher);
        byte[] json = padded(json(id), 70_000);
        byte[] png = png(id);
        List<ModelUpload> chunks = ModelUpload.split(id, json, png);
        helper.assertTrue(chunks.size() == 3, "morceaux attendus : 3, obtenus : " + chunks.size());
        for (ModelUpload chunk : chunks) {
            helper.assertTrue(chunk.data().length <= ModelLimits.MAX_CHUNK, "morceau trop gros");
        }
        for (int i = 0; i < chunks.size(); i++) {
            ModelUpload chunk = chunks.get(i);
            helper.runAfterDelay(1 + 2L * i, () -> service.onUpload(editor, chunk));
        }
        helper.succeedWhen(() -> {
            ModelStore.Entry entry = ModelStore.get(id);
            helper.assertTrue(entry != null, "modèle pas encore gardé");
            helper.assertTrue(Arrays.equals(entry.json(), json) && Arrays.equals(entry.png(), png),
                    "octets gardés différents des octets publiés");
            helper.assertTrue(entry.by().equals(editor.getGameProfile().getName()), "auteur : " + entry.by());
            ModelResult result = last(editor, ModelResult.class);
            helper.assertTrue(result != null && result.ok() && !result.reset(), "réponse à l'éditeur : " + result);
            byte[][] seen = received(watcher, id);
            helper.assertTrue(seen != null, "l'autre joueur n'a pas encore tout reçu");
            helper.assertTrue(Arrays.equals(seen[0], json) && Arrays.equals(seen[1], png),
                    "modèle recollé chez l'autre joueur différent");
            helper.assertTrue(ModelJson.parse(seen[0]).bones().size() == entry.bones(), "os du modèle recollé");
            cleanup(server, service, id);
            service.disconnect(watcher);
        });
    }

    // ---------------------------------------------------------------- refus et plafonds

    /** Modèles hostiles ou hors plafonds : chacun est refusé avec une raison, rien n'est gardé ni envoyé. */
    @GameTest(template = "empty", batch = "models_refused", timeoutTicks = 200)
    public static void invalidModelsAreRefused(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelService service = service();
        String id = "peaks_hound";
        service.reset(server, "test", id);
        ServerPlayer watcher = player(helper, false);
        service.connect(watcher);
        String good = new String(json(id), StandardCharsets.UTF_8);
        byte[] png = png(id);
        Map<String, byte[][]> hostile = new HashMap<>();
        hostile.put("JSON illisible", new byte[][] {"{".getBytes(StandardCharsets.UTF_8), png});
        hostile.put("JSON imbriqué sans fin", new byte[][] {"[".repeat(100_000).getBytes(StandardCharsets.UTF_8), png});
        hostile.put("nom d'os interdit", new byte[][] {bytes(good.replace("\"name\": \"body\"",
                "\"name\": \"../Body\"")), png});
        hostile.put("parent absent (cycle)", new byte[][] {bytes(good.replace("\"parent\": \"root\"",
                "\"parent\": \"nulle_part\"")), png});
        hostile.put("nombre infini", new byte[][] {bytes(good.replaceFirst("\"pivot\": \\[0, ",
                "\"pivot\": [1e999, ")), png});
        hostile.put("texture annoncée trop grande", new byte[][] {bytes(good.replace("\"width\": 128",
                "\"width\": 4096")), png});
        hostile.put("texture d'une autre taille", new byte[][] {bytes(good), png("sanctum_regent")});
        hostile.put("texture qui n'est pas un PNG", new byte[][] {bytes(good), new byte[512]});
        hostile.put("PNG à l'en-tête géant", new byte[][] {bytes(good), giantHeader(png)});
        hostile.put("JSON au-dessus du plafond", new byte[][] {padded(bytes(good), ModelLimits.MAX_JSON_BYTES + 1), png});
        hostile.put("PNG au-dessus du plafond", new byte[][] {bytes(good),
                Arrays.copyOf(png, ModelLimits.MAX_PNG_BYTES + 1)});
        hostile.put("JSON vide", new byte[][] {new byte[0], png});
        hostile.put("trop d'os", new byte[][] {bytes(tooManyBones()), png});
        for (Map.Entry<String, byte[][]> entry : hostile.entrySet()) {
            String problem = service.publish(server, "test", id, entry.getValue()[0], entry.getValue()[1]);
            helper.assertTrue(!problem.isEmpty(), entry.getKey() + " : accepté à tort");
            helper.assertTrue(problem.length() < 4096, entry.getKey() + " : raison démesurée");
        }
        helper.assertTrue(!service.publish(server, "test", "pas-un-id", bytes(good), png).isEmpty(), "identifiant inconnu");
        helper.assertTrue(!service.publish(server, "test", "../../evil", bytes(good), png).isEmpty(), "chemin");
        helper.assertTrue(ModelStore.get(id) == null, "un modèle refusé a été gardé");
        // Le même refus par le réseau : réponse avec la raison, rien de gardé, rien de diffusé.
        ServerPlayer editor = player(helper, true);
        byte[] bad = bytes(good.replace("\"name\": \"body\"", "\"name\": \"BODY\""));
        helper.runAfterDelay(1, () -> service.onUpload(editor, ModelUpload.split(id, bad, png).get(0)));
        // Tailles annoncées incohérentes : le JSON annoncé dépasse ce qui est envoyé.
        ServerPlayer liar = player(helper, true);
        helper.runAfterDelay(1, () -> service.onUpload(liar, new ModelUpload(id, 0, 1, 5000, 0, new byte[100])));
        helper.runAfterDelay(20, () -> {
            ModelResult result = last(editor, ModelResult.class);
            helper.assertTrue(result != null && !result.ok(), "refus attendu par le réseau : " + result);
            ModelResult lied = last(liar, ModelResult.class);
            helper.assertTrue(lied != null && !lied.ok(), "tailles incohérentes acceptées : " + lied);
            helper.assertTrue(ModelStore.get(id) == null, "un modèle refusé par le réseau a été gardé");
            helper.assertTrue(received(watcher, id) == null, "un modèle refusé a été diffusé");
            service.disconnect(watcher);
            helper.succeed();
        });
    }

    /** Sans la permission : rien n'est gardé ni répondu. Trop de morceaux dans le même tick : l'envoi est abandonné, avec une réponse. */
    @GameTest(template = "empty", batch = "models_guard", timeoutTicks = 200)
    public static void permissionAndLimiterGuardUploads(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelService service = service();
        String id = "peaks_golem";
        service.reset(server, "test", id);
        byte[] json = padded(json(id), 40_000);
        byte[] png = png(id);
        ServerPlayer stranger = player(helper, false);
        ServerPlayer hasty = player(helper, true);
        List<ModelUpload> chunks = ModelUpload.split(id, json, png);
        helper.assertTrue(chunks.size() == 2, "morceaux attendus : 2, obtenus : " + chunks.size());
        helper.runAfterDelay(1, () -> {
            service.onUpload(stranger, chunks.get(0));
            // Plus de morceaux dans le même tick que l'avance du limiteur : le dernier est limité, l'envoi entier
            // est jeté et le publieur est prévenu.
            for (int i = 0; i < ModelService.UPLOAD_BURST; i++) {
                service.onUpload(hasty, chunks.get(0));
            }
            service.onUpload(hasty, chunks.get(1));
        });
        helper.runAfterDelay(3, () -> service.onUpload(stranger, chunks.get(1)));
        // Retour au défaut demandé sans permission : ignoré lui aussi.
        helper.runAfterDelay(5, () -> service.onUpload(stranger, ModelUpload.reset(id)));
        // Un morceau de suite sans début : ignoré.
        helper.runAfterDelay(7, () -> service.onUpload(hasty, chunks.get(1)));
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(ModelStore.get(id) == null, "modèle gardé malgré la garde");
            helper.assertTrue(SENT.getOrDefault(stranger.getUUID(), List.of()).isEmpty(),
                    "réponse envoyée à un joueur sans permission");
            ModelResult dropped = last(hasty, ModelResult.class);
            helper.assertTrue(dropped != null && !dropped.ok(), "envoi limité sans réponse d'abandon : " + dropped);
            // Bornes des paquets : un nombre de morceaux ou une taille hors bornes ne se décode pas.
            helper.assertTrue(!decodes(new ModelUpload(id, 0, ModelLimits.MAX_CHUNKS + 1, 10, 0, new byte[10])),
                    "trop de morceaux décodés");
            helper.assertTrue(!decodes(new ModelUpload(id, 5, 2, 10, 0, new byte[10])), "rang hors bornes décodé");
            helper.assertTrue(!decodes(new ModelUpload(id, 0, 1, ModelLimits.MAX_JSON_BYTES + 1, 0, new byte[10])),
                    "JSON annoncé trop gros décodé");
            helper.assertTrue(!decodes(new ModelUpload(id, 0, 1, 10, 0, new byte[ModelLimits.MAX_CHUNK + 1])),
                    "morceau trop gros décodé");
            helper.assertTrue(decodes(new ModelUpload(id, 0, 1, 10, 0, new byte[ModelLimits.MAX_CHUNK])),
                    "morceau au plafond refusé");
            helper.assertTrue(Integer.parseInt(Network.VERSION) >= 22, "version du protocole : " + Network.VERSION);
            helper.succeed();
        });
    }

    /**
     * Ouverture de l'Atelier demandée par l'outil d'ArcadiaBuild : accordée à l'éditeur (un modèle connu, ou la liste),
     * refusée sans la permission, pour un identifiant inconnu, et quand les demandes se suivent de trop près.
     */
    @GameTest(template = "empty", batch = "models_atelier_open", timeoutTicks = 200)
    public static void atelierOpenAsksThePermission(GameTestHelper helper) {
        ModelService service = service();
        ServerPlayer stranger = player(helper, false);
        ServerPlayer editor = player(helper, true);
        ServerPlayer other = player(helper, true);
        ServerPlayer hasty = player(helper, true);
        helper.runAfterDelay(1, () -> {
            helper.assertTrue(!service.onAtelierOpen(stranger, "peaks_golem"), "ouverture sans permission");
            helper.assertTrue(service.onAtelierOpen(editor, "peaks_golem"), "ouverture refusée à l'éditeur");
            helper.assertTrue(!service.onAtelierOpen(other, "pas_un_modele"), "identifiant inconnu accepté");
            helper.assertTrue(service.onAtelierOpen(hasty, ""), "liste refusée à l'éditeur");
            helper.assertTrue(!service.onAtelierOpen(hasty, "peaks_golem"), "seconde demande dans le même tick acceptée");
        });
        helper.runAfterDelay(30, () -> {
            com.arcadia.dungeon.net.AtelierOpen open = last(editor, com.arcadia.dungeon.net.AtelierOpen.class);
            helper.assertTrue(open != null && open.id().equals("peaks_golem"), "réponse à l'éditeur : " + open);
            com.arcadia.dungeon.net.AtelierOpen listing = last(hasty, com.arcadia.dungeon.net.AtelierOpen.class);
            helper.assertTrue(listing != null && listing.id().isEmpty(), "réponse pour la liste : " + listing);
            helper.assertTrue(SENT.getOrDefault(hasty.getUUID(), List.of()).size() == 1, "demande limitée servie");
            helper.assertTrue(last(stranger, com.arcadia.dungeon.net.AtelierOpen.class) == null,
                    "réponse envoyée à un joueur sans permission");
            helper.assertTrue(last(other, com.arcadia.dungeon.net.AtelierOpen.class) == null,
                    "réponse pour un identifiant inconnu");
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------- retour au défaut

    /** Retour au défaut par un éditeur : magasin vidé, réponse, et les joueurs reçoivent le retrait. */
    @GameTest(template = "empty", batch = "models_reset", timeoutTicks = 200)
    public static void resetReturnsToDefault(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelService service = service();
        String id = "peaks_pikeman";
        service.reset(server, "test", id);
        ServerPlayer editor = player(helper, true);
        ServerPlayer watcher = player(helper, false);
        service.connect(watcher);
        helper.assertTrue(service.publish(server, "test", id, json(id), png(id)).isEmpty(), "publication refusée");
        helper.assertTrue(ModelStore.get(id) != null, "modèle absent après publication");
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(received(watcher, id) != null, "modèle pas reçu avant le retour au défaut");
            service.onUpload(editor, ModelUpload.reset(id));
            helper.assertTrue(ModelStore.get(id) == null, "modèle encore gardé après le retour au défaut");
            ModelResult result = last(editor, ModelResult.class);
            helper.assertTrue(result != null && result.ok() && result.reset(), "réponse au retour : " + result);
        });
        helper.runAfterDelay(8, () -> {
            // Un second retour : refus poli, rien à retirer.
            service.onUpload(editor, ModelUpload.reset(id));
            ModelResult again = last(editor, ModelResult.class);
            helper.assertTrue(again != null && !again.ok(), "second retour accepté : " + again);
        });
        helper.runAfterDelay(15, () -> {
            ModelChunk lastChunk = last(watcher, ModelChunk.class);
            helper.assertTrue(lastChunk != null && lastChunk.id().equals(id) && lastChunk.total() == 0,
                    "retrait non reçu : " + lastChunk);
            helper.assertTrue(received(watcher, id) == null, "le joueur garde le modèle après le retrait");
            service.disconnect(watcher);
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------- deux éditeurs, modèle vide

    /**
     * Deux éditeurs partis du modèle par défaut : le premier publie, le second (base périmée) est refusé avec le
     * drapeau de conflit et l'empreinte en place, puis passe en republiant sur cette empreinte. Un modèle sans aucun
     * cube est refusé : l'entité serait invisible.
     */
    @GameTest(template = "empty", batch = "models_conflict", timeoutTicks = 200)
    public static void staleBaseAndEmptyModelAreRefused(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelService service = service();
        String id = "trap_pendulum";
        service.reset(server, "test", id);
        ServerPlayer first = player(helper, true);
        ServerPlayer second = player(helper, true);
        byte[] json = json(id);
        byte[] png = png(id);
        byte[] other = padded(json, json.length + 16);
        helper.assertTrue(ModelUpload.split(id, json, png, 0).size() == 1, "un seul morceau attendu");
        helper.runAfterDelay(1, () -> service.onUpload(first, ModelUpload.split(id, json, png, 0).get(0)));
        helper.runAfterDelay(20, () -> {
            ModelResult accepted = last(first, ModelResult.class);
            helper.assertTrue(accepted != null && accepted.ok() && accepted.current() != 0
                    && accepted.current() == ModelStore.fingerprint(id), "première publication : " + accepted);
            // Le second part encore du modèle par défaut (base 0) : sa base est périmée.
            service.onUpload(second, ModelUpload.split(id, other, png, 0).get(0));
        });
        helper.runAfterDelay(40, () -> {
            ModelResult refused = last(second, ModelResult.class);
            helper.assertTrue(refused != null && !refused.ok() && refused.conflict()
                    && refused.current() == ModelStore.fingerprint(id), "conflit attendu : " + refused);
            helper.assertTrue(Arrays.equals(ModelStore.get(id).json(), json), "le travail du premier a été écrasé");
            service.onUpload(second, ModelUpload.split(id, other, png, refused.current()).get(0));
        });
        helper.runAfterDelay(60, () -> {
            ModelResult again = last(second, ModelResult.class);
            helper.assertTrue(again != null && again.ok(), "republication sur la bonne base : " + again);
            helper.assertTrue(Arrays.equals(ModelStore.get(id).json(), other), "seconde version absente");
            ModelDefinition model = ModelJson.parse(json);
            String empty = "{\"schema_version\": 1, \"texture\": {\"width\": " + model.textureWidth()
                    + ", \"height\": " + model.textureHeight() + "}, \"bones\": [{\"name\": \"root\","
                    + " \"parent\": \"\"}]}";
            String problem = service.publish(server, "test", id, bytes(empty), png);
            helper.assertTrue(!problem.isEmpty(), "modèle sans cube accepté");
            helper.assertTrue(Arrays.equals(ModelStore.get(id).json(), other), "le modèle vide a pris la place");
            cleanup(server, service, id);
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------- fichiers du monde

    /**
     * Fichiers écrits plus tard dans le dossier du monde, version précédente rangée dans l'historique des fichiers,
     * relecture du dossier hors du thread serveur (commande reload), fichier invalide ignoré, retrait = fichiers
     * supprimés.
     */
    @GameTest(template = "empty", batch = "models_files", timeoutTicks = 300)
    public static void worldFilesHistoryAndReload(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelService service = service();
        String id = "trap_pendulum";
        service.reset(server, "test", id);
        DeferredFiles.flush();
        Path dir = ModelStore.dir(server);
        byte[] first = json(id);
        byte[] second = padded(first, first.length + 64);
        helper.assertTrue(service.publish(server, "test", id, first, png(id)).isEmpty(), "publication refusée");
        helper.assertTrue(DeferredFiles.pending(), "écriture non différée");
        DeferredFiles.flush();
        try {
            helper.assertTrue(Arrays.equals(Files.readAllBytes(dir.resolve(id + ".json")), first), "JSON du monde");
            helper.assertTrue(Arrays.equals(Files.readAllBytes(dir.resolve(id + ".png")), png(id)), "PNG du monde");
            helper.assertTrue(service.publish(server, "test", id, second, png(id)).isEmpty(), "republication");
            DeferredFiles.flush();
            helper.assertTrue(Arrays.equals(Files.readAllBytes(dir.resolve(id + ".json")), second), "JSON remplacé");
            Path history = dir.resolve("history").resolve(id);
            long kept;
            try (Stream<Path> list = Files.list(history)) {
                kept = list.filter(p -> p.getFileName().toString().endsWith(".json")).count();
            }
            helper.assertTrue(kept >= 1 && kept <= ModelStore.HISTORY_KEPT + 1, "versions précédentes : " + kept);
            // Un fichier invalide posé à la main à côté : ignoré à la relecture, le reste est repris.
            Files.writeString(dir.resolve("trap_saw_rail.json"), "{ pas un modèle");
            Files.write(dir.resolve("trap_saw_rail.png"), png("trap_saw_rail"));
        } catch (IOException e) {
            throw new AssertionError(e.getMessage(), e);
        }
        int[] reloaded = {-1};
        service.reload(server, count -> reloaded[0] = count);
        helper.succeedWhen(() -> {
            helper.assertTrue(reloaded[0] >= 1, "relecture pas finie");
            ModelStore.Entry entry = ModelStore.get(id);
            helper.assertTrue(entry != null && Arrays.equals(entry.json(), second), "modèle relu différent");
            helper.assertTrue(ModelStore.get("trap_saw_rail") == null, "fichier invalide repris");
            helper.assertTrue(service.reset(server, "test", id), "retrait refusé");
            DeferredFiles.flush();
            helper.assertTrue(!Files.exists(dir.resolve(id + ".json")) && !Files.exists(dir.resolve(id + ".png")),
                    "fichiers encore là après le retour au défaut");
            try {
                Files.deleteIfExists(dir.resolve("trap_saw_rail.json"));
                Files.deleteIfExists(dir.resolve("trap_saw_rail.png"));
            } catch (IOException e) {
                throw new AssertionError(e.getMessage(), e);
            }
        });
    }

    // ---------------------------------------------------------------- export et import

    /** Catégorie « modèles » de l'export : dossier et archive ; import = mêmes modèles, mêmes octets. */
    @GameTest(template = "empty", batch = "models_export", timeoutTicks = 300)
    public static void exportThenImportGivesTheSameModels(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelService service = service();
        String[] ids = {"chest_common", "chest_boss"};
        Map<String, byte[]> jsons = new HashMap<>();
        for (String id : ids) {
            service.reset(server, "test", id);
            jsons.put(id, json(id));
            helper.assertTrue(service.publish(server, "test", id, jsons.get(id), png(id)).isEmpty(), id + " refusé");
        }
        Path dir = server.getWorldPath(LevelResource.ROOT).resolve("gametest-models").resolve("export-"
                + System.nanoTime());
        try {
            DatapackExport.Plan plan = DatapackExport.collect(server, "gt_models", DatapackExport.DEFAULT_NAMESPACE,
                    DatapackExport.Category.MODELS, "test");
            for (String id : ids) {
                helper.assertTrue(plan.files().containsKey("data/arcadia_dungeon/arcadia_models/" + id + ".json")
                        && plan.files().containsKey("data/arcadia_dungeon/arcadia_models/" + id + ".png"),
                        id + " absent du plan d'export");
            }
            helper.assertTrue(DatapackExport.Category.byWord("modèles") == DatapackExport.Category.MODELS,
                    "mot de commande « modèles »");
            DatapackExport.Plan all = DatapackExport.collect(server, "gt_models_all",
                    DatapackExport.DEFAULT_NAMESPACE, DatapackExport.Category.ALL, "test");
            helper.assertTrue(all.files().containsKey("data/arcadia_dungeon/arcadia_models/chest_boss.png"),
                    "modèles absents de l'export complet");
            DatapackExport.Written written = DatapackWriter.write(plan, dir.resolve("datapacks"),
                    dir.resolve("exports"), dir.resolve("work"));
            for (Path source : List.of(written.folder(), written.zip())) {
                for (String id : ids) {
                    helper.assertTrue(service.reset(server, "test", id), id + " : retrait avant import");
                }
                Map<String, String> files = DatapackImport.read(source);
                DatapackImport.Result result = DatapackImport.apply(server, files, "test");
                helper.assertTrue(result.refused() == 0, "import refusé : " + result.summary());
                for (String id : ids) {
                    ModelStore.Entry entry = ModelStore.get(id);
                    helper.assertTrue(entry != null, id + " absent après import de " + source.getFileName());
                    helper.assertTrue(Arrays.equals(entry.json(), jsons.get(id)) && Arrays.equals(entry.png(), png(id)),
                            id + " différent après import");
                }
            }
            // Un pack dont la texture manque ou dont le modèle est invalide : refusé, compté, rien de gardé.
            for (String id : ids) {
                service.reset(server, "test", id);
            }
            Map<String, String> broken = new HashMap<>(DatapackImport.read(written.folder()));
            broken.remove("data/arcadia_dungeon/arcadia_models/chest_common.png");
            broken.put("data/arcadia_dungeon/arcadia_models/chest_boss.json", "{}");
            DatapackImport.Result refused = DatapackImport.apply(server, broken, "test");
            helper.assertTrue(refused.refused() == 2, "refus attendus : 2, obtenus : " + refused.summary());
            helper.assertTrue(ModelStore.get("chest_common") == null && ModelStore.get("chest_boss") == null,
                    "modèle invalide importé");
        } catch (IOException e) {
            throw new AssertionError(e.getMessage(), e);
        } finally {
            for (String id : ids) {
                cleanup(server, service, id);
            }
        }
        helper.succeed();
    }

}
