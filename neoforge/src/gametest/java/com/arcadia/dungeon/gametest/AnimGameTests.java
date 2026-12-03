package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.archive.DatapackExport;
import com.arcadia.dungeon.archive.DatapackImport;
import com.arcadia.dungeon.archive.DatapackWriter;
import com.arcadia.dungeon.archive.DeferredFiles;
import com.arcadia.dungeon.core.anim.AnimJson;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.model.AnimService;
import com.arcadia.dungeon.model.AnimStore;
import com.arcadia.dungeon.model.ModelService;
import com.arcadia.dungeon.model.ModelSetup;
import com.arcadia.dungeon.model.ModelStore;
import com.arcadia.dungeon.net.AnimSync;
import com.arcadia.dungeon.net.AnimUpload;
import com.arcadia.dungeon.net.ModelResult;
import com.arcadia.dungeon.net.Network;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.arcadia.dungeon.gametest.AnimTestKit.SENT;
import static com.arcadia.dungeon.gametest.AnimTestKit.bytes;
import static com.arcadia.dungeon.gametest.AnimTestKit.cleanup;
import static com.arcadia.dungeon.gametest.AnimTestKit.clip;
import static com.arcadia.dungeon.gametest.AnimTestKit.count;
import static com.arcadia.dungeon.gametest.AnimTestKit.decodes;
import static com.arcadia.dungeon.gametest.AnimTestKit.last;
import static com.arcadia.dungeon.gametest.AnimTestKit.padded;
import static com.arcadia.dungeon.gametest.AnimTestKit.player;
import static com.arcadia.dungeon.gametest.AnimTestKit.received;
import static com.arcadia.dungeon.gametest.AnimTestKit.sent;
import static com.arcadia.dungeon.gametest.AnimTestKit.service;

/**
 * Clips d'animation de l'atelier côté serveur : publication en morceaux validée, écrite et diffusée, clips hostiles
 * refusés, plafonds, permission et limiteur, retrait (retour au code), synchronisation étalée à la connexion, fichiers
 * du monde et versions précédentes, export puis import. Espace {@code -Pgametests=models}, comme les modèles. Chaque
 * test a son lot (ils partagent le magasin du serveur) et retire ce qu'il a publié.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_models")
@PrefixGameTestTemplate(false)
public final class AnimGameTests {

    private AnimGameTests() {}

    // ---------------------------------------------------------------- publication

    /**
     * Un éditeur publie un clip en trois morceaux (un tous les deux ticks) : vérifié hors du thread serveur, gardé,
     * écrit dans le dossier du monde, réponse « accepté », et un autre joueur reçoit les morceaux et retrouve les
     * octets publiés.
     */
    @GameTest(template = "empty", batch = "anims_publish", timeoutTicks = 200)
    public static void clipPublishedInChunksReachesEveryone(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        AnimService anims = service();
        String model = "peaks_squire";
        String state = "gt_publish";
        anims.resetAll(server, "test", model);
        ServerPlayer editor = player(helper, true);
        ServerPlayer watcher = player(helper, false);
        ModelSetup.service().connect(watcher);
        byte[] json = padded(clip(model), 70_000);
        List<AnimUpload> chunks = AnimUpload.split(model, state, json);
        helper.assertTrue(chunks.size() == 3, "morceaux attendus : 3, obtenus : " + chunks.size());
        for (int i = 0; i < chunks.size(); i++) {
            AnimUpload chunk = chunks.get(i);
            helper.assertTrue(chunk.data().length <= ModelLimits.MAX_CHUNK, "morceau trop gros");
            helper.assertTrue(decodes(chunk), "morceau valide non décodé");
            helper.runAfterDelay(1 + 2L * i, () -> anims.onUpload(editor, chunk));
        }
        helper.succeedWhen(() -> {
            AnimStore.Entry entry = AnimStore.get(model, state);
            helper.assertTrue(entry != null, "clip pas encore gardé");
            helper.assertTrue(Arrays.equals(entry.json(), json), "octets gardés différents des octets publiés");
            helper.assertTrue(entry.by().equals(editor.getGameProfile().getName()), "auteur : " + entry.by());
            ModelResult result = last(editor, ModelResult.class);
            helper.assertTrue(result != null && result.ok() && !result.reset() && result.id().equals(model),
                    "réponse à l'éditeur : " + result);
            byte[] seen = received(watcher, model, state);
            helper.assertTrue(seen != null, "l'autre joueur n'a pas encore tout reçu");
            helper.assertTrue(Arrays.equals(seen, json), "clip recollé chez l'autre joueur différent");
            AnimJson.parse(seen);
            DeferredFiles.flush();
            Path file = ModelStore.dir(server).resolve(model).resolve("anim").resolve(state + ".json");
            try {
                helper.assertTrue(Arrays.equals(Files.readAllBytes(file), json), "fichier du monde différent");
            } catch (IOException e) {
                throw new AssertionError("fichier du clip absent : " + file, e);
            }
            cleanup(server, anims, model);
            ModelSetup.service().disconnect(watcher);
        });
    }

    // ---------------------------------------------------------------- refus et plafonds

    /** Clips hostiles ou hors plafonds : chacun est refusé avec une raison, rien n'est gardé ni envoyé. */
    @GameTest(template = "empty", batch = "anims_refused", timeoutTicks = 200)
    public static void invalidClipsAreRefused(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        AnimService anims = service();
        String model = "peaks_hound";
        anims.resetAll(server, "test", model);
        ServerPlayer watcher = player(helper, false);
        ModelSetup.service().connect(watcher);
        byte[] good = clip(model);
        Map<String, byte[]> hostile = new LinkedHashMap<>();
        hostile.put("JSON illisible", bytes("{"));
        hostile.put("JSON imbriqué sans fin", bytes("[".repeat(100_000)));
        hostile.put("pas un objet", bytes("[]"));
        hostile.put("version inconnue", bytes("{\"schema_version\": 99, \"length\": 20}"));
        hostile.put("durée démesurée", bytes("{\"schema_version\": 1, \"length\": 999999999}"));
        hostile.put("JSON vide", new byte[0]);
        hostile.put("au-dessus du plafond", padded(good, AnimJson.MAX_JSON_BYTES + 1));
        for (Map.Entry<String, byte[]> entry : hostile.entrySet()) {
            String problem = anims.publish(server, "test", model, "gt_bad", entry.getValue());
            helper.assertTrue(!problem.isEmpty(), entry.getKey() + " : accepté à tort");
            helper.assertTrue(problem.length() < 4096, entry.getKey() + " : raison démesurée");
        }
        helper.assertTrue(anims.publish(server, "test", model, "gt_max", padded(good, AnimJson.MAX_JSON_BYTES))
                .isEmpty(), "clip au plafond refusé");
        helper.assertTrue(anims.reset(server, "test", model, "gt_max"), "retrait du clip au plafond");
        for (String state : List.of("../x", "..", "a/b", "a\\b", "Idle", "", "x".repeat(AnimJson.MAX_STATE_NAME + 1),
                "idle.json", "con:1")) {
            helper.assertTrue(!anims.publish(server, "test", model, state, good).isEmpty(),
                    "état dangereux accepté : " + state);
        }
        helper.assertTrue(!anims.publish(server, "test", "inconnu", "idle", good).isEmpty(), "modèle inconnu");
        helper.assertTrue(!anims.publish(server, "test", "../../evil", "idle", good).isEmpty(), "chemin");
        helper.assertTrue(AnimStore.of(model).isEmpty(), "un clip refusé a été gardé");
        // Au plus MAX_STATES clips par modèle : le suivant est refusé, un clip déjà publié se remplace toujours.
        for (int i = 0; i < AnimJson.MAX_STATES; i++) {
            helper.assertTrue(anims.publish(server, "test", model, "gt_s" + i, good).isEmpty(), "clip " + i + " refusé");
        }
        helper.assertTrue(!anims.publish(server, "test", model, "gt_de_trop", good).isEmpty(),
                "plus de " + AnimJson.MAX_STATES + " clips acceptés");
        helper.assertTrue(anims.publish(server, "test", model, "gt_s0", padded(good, good.length + 8)).isEmpty(),
                "remplacement refusé quand le modèle est plein");
        helper.assertTrue(AnimStore.of(model).size() == AnimJson.MAX_STATES, "clips gardés : "
                + AnimStore.of(model).size());
        helper.assertTrue(anims.resetAll(server, "test", model) == AnimJson.MAX_STATES, "retrait de tous les clips");
        // Les mêmes refus par le réseau : réponse avec la raison, rien de gardé, rien de diffusé.
        SENT.remove(watcher.getUUID());
        ServerPlayer editor = player(helper, true);
        ServerPlayer pather = player(helper, true);
        ServerPlayer stray = player(helper, true);
        helper.runAfterDelay(1, () -> {
            anims.onUpload(editor, AnimUpload.split(model, "gt_bad", bytes("{\"schema_version\": 1, \"length\": -5}"))
                    .get(0));
            anims.onUpload(pather, AnimUpload.split(model, "../x", good).get(0));
            anims.onUpload(stray, AnimUpload.split("inconnu", "idle", good).get(0));
        });
        helper.runAfterDelay(20, () -> {
            for (ServerPlayer each : List.of(editor, pather, stray)) {
                ModelResult result = last(each, ModelResult.class);
                helper.assertTrue(result != null && !result.ok(), "refus attendu par le réseau : " + result);
            }
            helper.assertTrue(AnimStore.of(model).isEmpty(), "un clip refusé par le réseau a été gardé");
            // Le témoin ne reçoit que les retraits des clips acceptés plus haut : aucun contenu, rien des clips refusés.
            for (CustomPacketPayload payload : SENT.getOrDefault(watcher.getUUID(), List.of())) {
                if (payload instanceof AnimSync chunk) {
                    helper.assertTrue(chunk.total() == 0 && chunk.model().equals(model)
                            && chunk.state().startsWith("gt_") && !chunk.state().equals("gt_bad"),
                            "un clip refusé a été diffusé : " + chunk.model() + "/" + chunk.state());
                }
            }
            DeferredFiles.flush();
            helper.assertTrue(!Files.exists(ModelStore.dir(server).resolve("x.json"))
                    && !Files.exists(ModelStore.dir(server).resolve(model).resolve("x.json")),
                    "un fichier a été écrit hors du dossier des clips");
            ModelSetup.service().disconnect(watcher);
            helper.succeed();
        });
    }

    /** Sans la permission : rien n'est gardé ni répondu. Trop de morceaux dans le même tick : l'envoi est abandonné, avec une réponse. */
    @GameTest(template = "empty", batch = "anims_guard", timeoutTicks = 200)
    public static void permissionAndLimiterGuardClipUploads(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        AnimService anims = service();
        String model = "peaks_golem";
        String state = "gt_guard";
        anims.resetAll(server, "test", model);
        byte[] json = padded(clip(model), 40_000);
        ServerPlayer stranger = player(helper, false);
        ServerPlayer hasty = player(helper, true);
        ServerPlayer owner = player(helper, true);
        List<AnimUpload> chunks = AnimUpload.split(model, state, json);
        helper.assertTrue(chunks.size() == 2, "morceaux attendus : 2, obtenus : " + chunks.size());
        // Un clip en place, que l'étranger voudra retirer.
        helper.assertTrue(anims.publish(server, "test", model, "gt_kept", clip(model)).isEmpty(), "clip témoin refusé");
        helper.runAfterDelay(1, () -> {
            anims.onUpload(stranger, chunks.get(0));
            // Plus de morceaux dans le même tick que l'avance du limiteur : le dernier est limité, l'envoi entier
            // est jeté et le publieur est prévenu.
            for (int i = 0; i < com.arcadia.dungeon.model.ModelService.UPLOAD_BURST; i++) {
                anims.onUpload(hasty, chunks.get(0));
            }
            anims.onUpload(hasty, chunks.get(1));
        });
        helper.runAfterDelay(3, () -> anims.onUpload(stranger, chunks.get(1)));
        // Retrait demandé sans permission : ignoré lui aussi.
        helper.runAfterDelay(5, () -> anims.onUpload(stranger, AnimUpload.reset(model, "gt_kept")));
        // Un morceau de suite sans début : ignoré.
        helper.runAfterDelay(7, () -> anims.onUpload(hasty, chunks.get(1)));
        // Le même envoi, un morceau tous les deux ticks, par un éditeur : accepté (la garde ne bloque pas le bon usage).
        helper.runAfterDelay(9, () -> anims.onUpload(owner, chunks.get(0)));
        helper.runAfterDelay(11, () -> anims.onUpload(owner, chunks.get(1)));
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(SENT.getOrDefault(stranger.getUUID(), List.of()).isEmpty(),
                    "réponse envoyée à un joueur sans permission");
            helper.assertTrue(AnimStore.get(model, "gt_kept") != null, "clip retiré sans permission");
            ModelResult dropped = last(hasty, ModelResult.class);
            helper.assertTrue(dropped != null && !dropped.ok(), "envoi limité sans réponse d'abandon : " + dropped);
            AnimStore.Entry entry = AnimStore.get(model, state);
            helper.assertTrue(entry != null && entry.by().equals(owner.getGameProfile().getName()),
                    "clip de l'éditeur absent, ou gardé pour un autre : " + (entry == null ? null : entry.by()));
            ModelResult accepted = last(owner, ModelResult.class);
            helper.assertTrue(accepted != null && accepted.ok(), "réponse à l'éditeur : " + accepted);
            // Bornes des paquets : nombre de morceaux, rang, taille et noms hors bornes ne se décodent pas.
            helper.assertTrue(AnimSync.MAX_CHUNKS == (AnimJson.MAX_JSON_BYTES + ModelLimits.MAX_CHUNK - 1)
                    / ModelLimits.MAX_CHUNK, "plafond de morceaux : " + AnimSync.MAX_CHUNKS);
            helper.assertTrue(!decodes(new AnimUpload(model, state, 0, AnimSync.MAX_CHUNKS + 1, new byte[10])),
                    "trop de morceaux décodés");
            helper.assertTrue(decodes(new AnimUpload(model, state, 0, AnimSync.MAX_CHUNKS, new byte[10])),
                    "nombre de morceaux au plafond refusé");
            helper.assertTrue(!decodes(new AnimUpload(model, state, 5, 2, new byte[10])), "rang hors bornes décodé");
            helper.assertTrue(!decodes(new AnimUpload(model, state, 1, 0, new byte[0])), "retrait au rang 1 décodé");
            helper.assertTrue(!decodes(new AnimUpload(model, state, 0, 1, new byte[ModelLimits.MAX_CHUNK + 1])),
                    "morceau trop gros décodé");
            helper.assertTrue(decodes(new AnimUpload(model, state, 0, 1, new byte[ModelLimits.MAX_CHUNK])),
                    "morceau au plafond refusé");
            helper.assertTrue(!decodes(new AnimUpload(model, "x".repeat(AnimJson.MAX_STATE_NAME + 1), 0, 1,
                    new byte[10])), "nom d'état trop long décodé");
            helper.assertTrue(!decodes(new AnimUpload("m".repeat(ModelLimits.MAX_NAME + 1), state, 0, 1,
                    new byte[10])), "nom de modèle trop long décodé");
            helper.assertTrue(Integer.parseInt(Network.VERSION) >= 24, "version du protocole : " + Network.VERSION);
            cleanup(server, anims, model);
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------- retrait

    /** Retrait d'un clip par le réseau : l'état revient au code chez tous, le fichier disparaît. */
    @GameTest(template = "empty", batch = "anims_reset", timeoutTicks = 200)
    public static void clipResetReturnsToCode(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        AnimService anims = service();
        String model = "sanctum_regent";
        String state = "gt_reset";
        anims.resetAll(server, "test", model);
        ServerPlayer editor = player(helper, true);
        ServerPlayer watcher = player(helper, false);
        ModelSetup.service().connect(watcher);
        byte[] json = clip(model);
        helper.assertTrue(anims.publish(server, "test", model, state, json).isEmpty(), "publication refusée");
        helper.assertTrue(anims.publish(server, "test", model, "gt_other", json).isEmpty(), "publication refusée");
        DeferredFiles.flush();
        Path file = ModelStore.dir(server).resolve(model).resolve("anim").resolve(state + ".json");
        helper.assertTrue(Files.isRegularFile(file), "fichier du clip absent avant le retrait");
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(Arrays.equals(received(watcher, model, state), json), "clip pas reçu avant le retrait");
            anims.onUpload(editor, AnimUpload.reset(model, state));
        });
        // Second retrait du même clip : refusé avec une raison (il n'est plus publié).
        helper.runAfterDelay(8, () -> anims.onUpload(editor, AnimUpload.reset(model, state)));
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(AnimStore.get(model, state) == null, "clip encore gardé après le retrait");
            helper.assertTrue(AnimStore.get(model, "gt_other") != null, "le retrait a emporté un autre clip");
            List<CustomPacketPayload> replies = SENT.getOrDefault(editor.getUUID(), List.of()).stream()
                    .filter(ModelResult.class::isInstance).toList();
            helper.assertTrue(replies.size() == 2, "réponses à l'éditeur : " + replies);
            ModelResult first = (ModelResult) replies.get(0);
            ModelResult second = (ModelResult) replies.get(1);
            helper.assertTrue(first.ok() && first.reset(), "premier retrait : " + first);
            helper.assertTrue(!second.ok() && second.reset(), "second retrait : " + second);
            helper.assertTrue(received(watcher, model, state) == null, "l'autre joueur garde le clip retiré");
            helper.assertTrue(Arrays.equals(received(watcher, model, "gt_other"), json), "autre clip perdu en route");
            DeferredFiles.flush();
            helper.assertTrue(!Files.exists(file), "fichier encore là après le retrait");
            // Retour complet d'un modèle au défaut : tous ses clips partent.
            helper.assertTrue(anims.resetAll(server, "test", model) == 1, "retrait des clips restants");
            helper.assertTrue(AnimStore.of(model).isEmpty(), "clips restants");
            cleanup(server, anims, model);
            ModelSetup.service().disconnect(watcher);
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------- connexion

    /** À la connexion : tous les clips du monde, deux morceaux par tick au plus. */
    @GameTest(template = "empty", batch = "anims_login", timeoutTicks = 300)
    public static void loginGetsEveryClipSpread(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        AnimService anims = service();
        String model = "peaks_champion";
        anims.resetAll(server, "test", model);
        int before = AnimStore.size();
        Map<String, byte[]> clips = new LinkedHashMap<>();
        for (int i = 0; i < 4; i++) {
            clips.put("gt_login" + i, padded(clip(model), 250_000 + i));
        }
        int expected = 0;
        for (Map.Entry<String, byte[]> entry : clips.entrySet()) {
            helper.assertTrue(anims.publish(server, "test", model, entry.getKey(), entry.getValue()).isEmpty(),
                    entry.getKey() + " refusé");
            expected += AnimStore.get(model, entry.getKey()).chunkCount();
        }
        helper.assertTrue(expected >= 8, "morceaux attendus : 8 au moins, obtenus : " + expected);
        helper.assertTrue(before == 0, "clips laissés par un autre test : " + before);
        ServerPlayer newcomer = player(helper, false);
        int total = expected;
        helper.runAfterDelay(2, () -> {
            ModelSetup.service().connect(newcomer);
            helper.assertTrue(anims.pending(newcomer.getUUID()) == total, "file à la connexion : "
                    + anims.pending(newcomer.getUUID()));
            helper.assertTrue(sent(newcomer, AnimSync.class) == 0, "morceaux envoyés d'un coup à la connexion");
        });
        int[] ticks = {0};
        int[] last = {0};
        helper.onEachTick(() -> {
            int now = sent(newcomer, AnimSync.class);
            helper.assertTrue(now - last[0] <= ModelService.CHUNKS_PER_TICK, "débit dépassé : " + (now - last[0])
                    + " morceaux dans le même tick");
            if (now > last[0]) {
                ticks[0]++;
            }
            last[0] = now;
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(sent(newcomer, AnimSync.class) == total, "morceaux reçus : "
                    + sent(newcomer, AnimSync.class) + " sur " + total);
            helper.assertTrue(ticks[0] >= total / ModelService.CHUNKS_PER_TICK, "envoi pas étalé : " + ticks[0]
                    + " ticks");
            for (Map.Entry<String, byte[]> entry : clips.entrySet()) {
                helper.assertTrue(Arrays.equals(received(newcomer, model, entry.getKey()), entry.getValue()),
                        entry.getKey() + " différent chez le nouveau venu");
            }
            cleanup(server, anims, model);
            ModelSetup.service().disconnect(newcomer);
        });
    }

    // ---------------------------------------------------------------- fichiers

    /** Fichiers du monde : écriture différée, version précédente gardée, relecture hors du thread serveur. */
    @GameTest(template = "empty", batch = "anims_files", timeoutTicks = 300)
    public static void clipFilesHistoryAndReload(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        AnimService anims = service();
        String model = "trap_pendulum";
        String state = "gt_files";
        anims.resetAll(server, "test", model);
        DeferredFiles.flush();
        Path folder = ModelStore.dir(server).resolve(model).resolve("anim");
        Path file = folder.resolve(state + ".json");
        byte[] first = clip(model);
        byte[] second = padded(first, first.length + 64);
        helper.assertTrue(anims.publish(server, "test", model, state, first).isEmpty(), "publication refusée");
        helper.assertTrue(DeferredFiles.pending(), "écriture non différée");
        DeferredFiles.flush();
        Path history = ModelStore.dir(server).resolve("history").resolve(model).resolve("anim").resolve(state);
        try {
            helper.assertTrue(Arrays.equals(Files.readAllBytes(file), first), "JSON du monde");
            long kept = count(history);
            helper.assertTrue(anims.publish(server, "test", model, state, second).isEmpty(), "republication");
            DeferredFiles.flush();
            helper.assertTrue(Arrays.equals(Files.readAllBytes(file), second), "JSON remplacé");
            long now = count(history);
            helper.assertTrue(now >= 1 && now <= ModelStore.HISTORY_KEPT + 1 && now >= Math.min(kept + 1,
                    ModelStore.HISTORY_KEPT), "versions précédentes : " + kept + " puis " + now);
            // Fichiers posés à la main : un clip valide est repris, un invalide et un au nom interdit sont ignorés.
            Files.write(folder.resolve("gt_by_hand.json"), first);
            Files.writeString(folder.resolve("gt_broken.json"), "{ pas un clip");
            Files.write(folder.resolve("Gt-Bad Name.json"), first);
        } catch (IOException e) {
            throw new AssertionError(e.getMessage(), e);
        }
        int[] reloaded = {-1};
        anims.reload(server, count -> reloaded[0] = count);
        helper.succeedWhen(() -> {
            helper.assertTrue(reloaded[0] >= 2, "relecture pas finie : " + reloaded[0]);
            AnimStore.Entry entry = AnimStore.get(model, state);
            helper.assertTrue(entry != null && Arrays.equals(entry.json(), second), "clip relu différent");
            helper.assertTrue(AnimStore.get(model, "gt_by_hand") != null, "clip posé à la main ignoré");
            helper.assertTrue(AnimStore.get(model, "gt_broken") == null, "fichier invalide repris");
            helper.assertTrue(AnimStore.of(model).size() == 2, "clips relus : " + AnimStore.of(model).size());
            helper.assertTrue(anims.resetAll(server, "test", model) == 2, "retrait refusé");
            DeferredFiles.flush();
            helper.assertTrue(!Files.exists(file) && !Files.exists(folder.resolve("gt_by_hand.json")),
                    "fichiers encore là après le retrait");
            try {
                Files.deleteIfExists(folder.resolve("gt_broken.json"));
                Files.deleteIfExists(folder.resolve("Gt-Bad Name.json"));
            } catch (IOException e) {
                throw new AssertionError(e.getMessage(), e);
            }
        });
    }

    // ---------------------------------------------------------------- export et import

    /** Catégorie « modèles » de l'export : les clips y sont, dossier et archive ; import = mêmes clips, mêmes octets. */
    @GameTest(template = "empty", batch = "anims_export", timeoutTicks = 300)
    public static void exportThenImportGivesTheSameClips(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        AnimService anims = service();
        String model = "chest_rare";
        String[] states = {"gt_open", "gt_idle"};
        anims.resetAll(server, "test", model);
        Map<String, byte[]> jsons = new HashMap<>();
        for (int i = 0; i < states.length; i++) {
            jsons.put(states[i], padded(clip(model), 300 + i));
            helper.assertTrue(anims.publish(server, "test", model, states[i], jsons.get(states[i])).isEmpty(),
                    states[i] + " refusé");
        }
        Path dir = server.getWorldPath(LevelResource.ROOT).resolve("gametest-models").resolve("anim-export-"
                + System.nanoTime());
        String base = "data/arcadia_dungeon/arcadia_models/" + model + "/anim/";
        try {
            DatapackExport.Plan plan = DatapackExport.collect(server, "gt_anims", DatapackExport.DEFAULT_NAMESPACE,
                    DatapackExport.Category.MODELS, "test");
            for (String state : states) {
                helper.assertTrue(Arrays.equals(plan.files().get(base + state + ".json"), jsons.get(state)),
                        state + " absent ou différent dans le plan d'export");
            }
            DatapackExport.Plan all = DatapackExport.collect(server, "gt_anims_all", DatapackExport.DEFAULT_NAMESPACE,
                    DatapackExport.Category.ALL, "test");
            helper.assertTrue(all.files().containsKey(base + "gt_open.json"), "clips absents de l'export complet");
            DatapackExport.Written written = DatapackWriter.write(plan, dir.resolve("datapacks"),
                    dir.resolve("exports"), dir.resolve("work"));
            for (Path source : List.of(written.folder(), written.zip())) {
                helper.assertTrue(anims.resetAll(server, "test", model) == states.length, "retrait avant import");
                Map<String, String> files = DatapackImport.read(source);
                DatapackImport.Result result = DatapackImport.apply(server, files, "test");
                helper.assertTrue(result.refused() == 0, "import refusé : " + result.summary());
                for (String state : states) {
                    AnimStore.Entry entry = AnimStore.get(model, state);
                    helper.assertTrue(entry != null, state + " absent après import de " + source.getFileName());
                    helper.assertTrue(Arrays.equals(entry.json(), jsons.get(state)), state + " différent après import");
                }
            }
            // Un pack dont un clip est invalide, un autre au nom d'état interdit, un pour un modèle inconnu :
            // refusés, comptés, rien de gardé ; le clip sain du même pack passe.
            anims.resetAll(server, "test", model);
            Map<String, String> broken = new HashMap<>(DatapackImport.read(written.folder()));
            broken.put(base + "gt_open.json", "{}");
            broken.put(base + "Gt-Bad.json", new String(jsons.get("gt_idle"), StandardCharsets.UTF_8));
            broken.put("data/arcadia_dungeon/arcadia_models/inconnu/anim/idle.json",
                    new String(jsons.get("gt_idle"), StandardCharsets.UTF_8));
            DatapackImport.Result refused = DatapackImport.apply(server, broken, "test");
            helper.assertTrue(refused.refused() == 3, "refus attendus : 3, obtenus : " + refused.summary());
            helper.assertTrue(AnimStore.of(model).size() == 1 && AnimStore.get(model, "gt_idle") != null,
                    "clips gardés après l'import abîmé : " + AnimStore.of(model).size());
        } catch (IOException e) {
            throw new AssertionError(e.getMessage(), e);
        } finally {
            cleanup(server, anims, model);
        }
        helper.succeed();
    }

}
