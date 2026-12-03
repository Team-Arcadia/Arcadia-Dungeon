package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.archive.DatapackImport;
import com.arcadia.dungeon.archive.DeferredFiles;
import com.arcadia.dungeon.archive.ImportChecks;
import com.arcadia.dungeon.model.AnimStore;
import com.arcadia.dungeon.model.ModelService;
import com.arcadia.dungeon.model.ModelSetup;
import com.arcadia.dungeon.model.ModelStore;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Import d'un pack en jeu : les modèles et les clips sont vérifiés hors du thread serveur, puis rangés sur le thread
 * serveur ; le bilan n'arrive qu'à la fin.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_models")
@PrefixGameTestTemplate(false)
public final class ImportCheckGameTests {

    private static final String BASE = "data/arcadia_dungeon/arcadia_models/";
    private static final String MODEL = "chest_boss";
    private static final String BROKEN = "chest_common";
    private static final String STATE = "gt_async";

    /**
     * Un pack avec un modèle, un clip et un modèle invalide : rien n'est appliqué pendant l'appel (la vérification
     * part ailleurs), puis le modèle et le clip sont en place, le modèle invalide est refusé et compté.
     */
    @GameTest(template = "empty", batch = "models_import_async", timeoutTicks = 400)
    public static void packCheckedOffThreadThenApplied(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelService service = ModelSetup.service();
        service.sender((player, payload) -> { });
        clean(server, service);
        byte[] json = resource("/assets/arcadia_dungeon/arcadia_models/" + MODEL + ".json");
        byte[] png = resource("/assets/arcadia_dungeon/textures/entity/chest/boss.png");
        byte[] clip = ("{\"schema_version\": 1, \"model\": \"" + MODEL + "\", \"length\": 20, \"end\": \"loop\","
                + " \"layers\": []}").getBytes(StandardCharsets.UTF_8);
        Map<String, String> files = new TreeMap<>();
        files.put(BASE + MODEL + ".json", new String(json, StandardCharsets.UTF_8));
        files.put(BASE + MODEL + ".png", Base64.getEncoder().encodeToString(png));
        files.put(BASE + MODEL + "/anim/" + STATE + ".json", new String(clip, StandardCharsets.UTF_8));
        files.put(BASE + BROKEN + ".json", "{}");
        files.put(BASE + BROKEN + ".png", Base64.getEncoder().encodeToString(png));

        // La vérification seule ne touche à rien : elle peut tourner sur n'importe quel thread.
        ImportChecks checks = ImportChecks.of(files);
        helper.assertTrue(checks.model(MODEL) != null && checks.model(MODEL).checked().ok(), "modèle bon refusé");
        helper.assertTrue(checks.model(BROKEN) != null && !checks.model(BROKEN).checked().ok(), "modèle vide accepté");
        helper.assertTrue(checks.clip(MODEL + "/anim/" + STATE) != null
                && checks.clip(MODEL + "/anim/" + STATE).problem().isEmpty(), "clip bon refusé");
        helper.assertTrue(ModelStore.get(MODEL) == null, "la vérification a publié");

        AtomicReference<DatapackImport.Result> done = new AtomicReference<>();
        Thread serverThread = Thread.currentThread();
        AtomicReference<Thread> answered = new AtomicReference<>();
        DatapackImport.applySpread(server, files, "test", "gt_async", result -> {
            answered.set(Thread.currentThread());
            done.set(result);
        });
        helper.assertTrue(done.get() == null && ModelStore.get(MODEL) == null && AnimStore.get(MODEL, STATE) == null,
                "import appliqué pendant l'appel : la vérification n'est pas partie hors du thread serveur");
        helper.succeedWhen(() -> {
            DatapackImport.Result result = done.get();
            helper.assertTrue(result != null, "import pas encore fini");
            try {
                helper.assertTrue(answered.get() == serverThread, "bilan rendu hors du thread serveur");
                helper.assertTrue(result.applied() == 2 && result.refused() == 1, "bilan : " + result.summary());
                ModelStore.Entry model = ModelStore.get(MODEL);
                helper.assertTrue(model != null && Arrays.equals(model.json(), json) && Arrays.equals(model.png(), png),
                        "modèle absent ou différent après import");
                AnimStore.Entry entry = AnimStore.get(MODEL, STATE);
                helper.assertTrue(entry != null && Arrays.equals(entry.json(), clip), "clip absent ou différent");
                helper.assertTrue(ModelStore.get(BROKEN) == null, "modèle invalide importé");
            } finally {
                clean(server, service);
            }
        });
    }

    private static void clean(MinecraftServer server, ModelService service) {
        service.anims().resetAll(server, "test", MODEL);
        service.reset(server, "test", MODEL);
        service.reset(server, "test", BROKEN);
        DeferredFiles.flush();
    }

    private static byte[] resource(String path) {
        try (InputStream in = ImportCheckGameTests.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new AssertionError("ressource absente : " + path);
            }
            return in.readAllBytes();
        } catch (IOException e) {
            throw new AssertionError(e.getMessage(), e);
        }
    }
}
