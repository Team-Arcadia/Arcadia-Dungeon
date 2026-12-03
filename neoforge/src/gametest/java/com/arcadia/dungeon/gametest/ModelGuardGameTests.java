package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.model.AnimStore;
import com.arcadia.dungeon.model.ModelService;
import com.arcadia.dungeon.model.ModelStore;
import com.arcadia.dungeon.model.Problems;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.function.Consumer;

import static com.arcadia.dungeon.gametest.ModelTestKit.bytes;
import static com.arcadia.dungeon.gametest.ModelTestKit.cleanup;
import static com.arcadia.dungeon.gametest.ModelTestKit.json;
import static com.arcadia.dungeon.gametest.ModelTestKit.png;
import static com.arcadia.dungeon.gametest.ModelTestKit.service;

/**
 * Gardes du serveur sur les modèles publiés (audit Atelier, passe 4), espace {@code -Pgametests=models} : un modèle
 * de coffre sans {@code root}, {@code coin} ou {@code fly_gear} à leur place est refusé (le rendu des clients les
 * cherche par leur nom), un PNG à l'en-tête juste mais au corps tronqué ou corrompu est refusé, et les refus partent
 * en codes traduisibles, jamais en phrases.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_models")
@PrefixGameTestTemplate(false)
public final class ModelGuardGameTests {

    private ModelGuardGameTests() {}

    /** Le JSON par défaut d'un modèle, après une retouche de sa liste d'os. */
    private static byte[] edited(String id, Consumer<JsonArray> change) {
        JsonObject root = JsonParser.parseString(new String(json(id), StandardCharsets.UTF_8)).getAsJsonObject();
        change.accept(root.getAsJsonArray("bones"));
        return bytes(root.toString());
    }

    private static void removeBone(JsonArray bones, String name) {
        for (int i = bones.size() - 1; i >= 0; i--) {
            JsonObject bone = bones.get(i).getAsJsonObject();
            String own = bone.get("name").getAsString();
            String parent = bone.has("parent") ? bone.get("parent").getAsString() : "";
            // L'os et ses enfants directs (fly_gear porte fly_gear_diag).
            if (own.equals(name) || parent.equals(name)) {
                bones.remove(i);
            }
        }
    }

    private static void moveBone(JsonArray bones, String name, String parent) {
        for (int i = 0; i < bones.size(); i++) {
            JsonObject bone = bones.get(i).getAsJsonObject();
            if (bone.get("name").getAsString().equals(name)) {
                bone.addProperty("parent", parent);
            }
        }
    }

    /**
     * {@code chest_legendary} publié sans {@code coin}, sans {@code fly_gear}, ou avec {@code coin} sous
     * {@code lid} : refusé avec le code {@code chest_bone} et le nom de l'os, rien n'est gardé. Le modèle par défaut
     * passe, et la règle ne vaut que pour les coffres.
     */
    @GameTest(template = "empty", batch = "models_guard_chest", timeoutTicks = 100)
    public static void chestWithoutItsFlyingBonesIsRefused(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelService service = service();
        String id = "chest_legendary";
        service.reset(server, "test", id);
        byte[] png = png(id);
        try {
            for (String chest : ModelLimits.IDS) {
                if (chest.startsWith("chest_")) {
                    ModelStore.Checked whole = ModelStore.check(chest, json(chest), png(chest));
                    helper.assertTrue(whole.ok(), "modèle par défaut refusé : " + chest + " : " + whole.problem());
                }
            }
            String noCoin = service.publish(server, "test", id, edited(id, bones -> removeBone(bones, "coin")), png);
            helper.assertTrue(noCoin.equals(Problem.of("chest_bone", "coin")), "sans coin : « " + noCoin + " »");
            String noGear = service.publish(server, "test", id, edited(id, bones -> removeBone(bones, "fly_gear")),
                    png);
            helper.assertTrue(noGear.equals(Problem.of("chest_bone", "fly_gear")), "sans fly_gear : « " + noGear + " »");
            String moved = service.publish(server, "test", id, edited(id, bones -> moveBone(bones, "coin", "lid")),
                    png);
            helper.assertTrue(moved.equals(Problem.of("chest_bone", "coin")), "coin sous lid : « " + moved + " »");
            String nested = service.publish(server, "test", id, edited(id, bones -> {
                JsonObject top = new JsonObject();
                top.addProperty("name", "socle");
                top.addProperty("parent", "");
                // Un parent doit être déclaré avant ses enfants : le socle passe en tête de liste.
                bones.asList().add(0, top);
                moveBone(bones, "root", "socle");
            }), png);
            helper.assertTrue(nested.equals(Problem.of("chest_bone", "root")), "root sous un autre os : « " + nested
                    + " »");
            helper.assertTrue(ModelStore.get(id) == null, "un coffre refusé a été gardé");
            // Le refus se traduit chez celui qui le lit.
            helper.assertTrue(Problems.component(noCoin).getContents() instanceof TranslatableContents shown
                    && shown.getKey().equals(Problems.KEY + "chest_bone"), "refus pas traduisible : " + noCoin);
            // Un autre type de modèle n'a pas à porter ces os.
            String soldier = "sanctum_soldier";
            helper.assertTrue(ModelStore.check(soldier, json(soldier), png(soldier)).ok(), "soldat refusé");
            // Entier, le coffre se publie.
            String whole = service.publish(server, "test", id, json(id), png);
            helper.assertTrue(whole.isEmpty() && ModelStore.get(id) != null, "coffre entier refusé : " + whole);
        } finally {
            cleanup(server, service, id);
        }
        helper.succeed();
    }

    /**
     * PNG dont l'en-tête annonce les bonnes dimensions mais dont le corps est tronqué ou abîmé : refusé avant d'être
     * gardé, archivé ou diffusé. Le même PNG intact passe.
     */
    @GameTest(template = "empty", batch = "models_guard_png", timeoutTicks = 100)
    public static void pngWithBrokenBodyIsRefused(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelService service = service();
        String id = "peaks_hound";
        service.reset(server, "test", id);
        byte[] json = json(id);
        byte[] png = png(id);
        try {
            helper.assertTrue(ModelLimits.pngSound(png), "texture livrée jugée illisible");
            byte[] cut = Arrays.copyOf(png, Math.max(64, png.length / 2));
            helper.assertTrue(ModelLimits.pngSize(cut) != null, "en-tête du PNG tronqué illisible : le test ne prouve rien");
            byte[] flipped = png.clone();
            for (int i = png.length / 2; i < png.length / 2 + 16; i++) {
                flipped[i] ^= 0x5A;
            }
            helper.assertTrue(ModelLimits.pngSize(flipped) != null, "en-tête du PNG abîmé illisible");
            byte[] headerOnly = Arrays.copyOf(png, 33);
            for (byte[] broken : new byte[][] {cut, flipped, headerOnly}) {
                String problem = service.publish(server, "test", id, json, broken);
                helper.assertTrue(problem.startsWith("png_unreadable"), "PNG abîmé : « " + problem + " »");
                helper.assertTrue(ModelStore.get(id) == null, "modèle au PNG abîmé gardé");
            }
            String good = service.publish(server, "test", id, json, png);
            helper.assertTrue(good.isEmpty() && ModelStore.get(id) != null, "PNG intact refusé : " + good);
        } finally {
            cleanup(server, service, id);
        }
        helper.succeed();
    }

    /**
     * Les analyseurs donnent des refus codés, envoyés tels quels, et celui d'un clip est enveloppé par
     * {@code in_clip} : le client les traduit.
     */
    @GameTest(template = "empty", batch = "models_guard_codes", timeoutTicks = 100)
    public static void parserRefusalsTravelAsCodes(GameTestHelper helper) {
        String id = "peaks_hound";
        String text = new String(json(id), StandardCharsets.UTF_8);
        ModelStore.Checked bad = ModelStore.check(id, bytes(text.replace("\"name\": \"body\"", "\"name\": \"BODY\"")),
                png(id));
        helper.assertTrue(!bad.ok() && bad.problem().startsWith("bone_name_invalid" + Problem.SEPARATOR),
                "modèle invalide : « " + bad.problem() + " »");
        helper.assertTrue(bad.problem().length() <= com.arcadia.dungeon.net.ModelResult.MAX_PROBLEM,
                "refus plus long qu'une réponse : " + bad.problem().length());
        Component shown = Problems.component(bad.problem());
        helper.assertTrue(shown.getContents() instanceof TranslatableContents model
                && model.getKey().equals(Problems.KEY + "bone_name_invalid") && model.getArgs().length == 1,
                "refus de modèle pas traduisible : " + shown);
        String clip = AnimStore.check(id, "idle", bytes("{\"schema_version\": 1, \"oups\": [}"));
        helper.assertTrue(clip.equals("clip_json_unreadable"), "clip invalide : « " + clip + " »");
        // Enveloppe du clip : le code du refus reste reconnu.
        String wrapped = Problem.inClip("idle", Problem.of("clips_full", 24));
        Component inClip = Problems.component(wrapped);
        helper.assertTrue(inClip.getContents() instanceof TranslatableContents outer
                && outer.getKey().equals(Problems.KEY + Problem.IN_CLIP) && outer.getArgs().length == 2
                && outer.getArgs()[1] instanceof Component inner
                && inner.getContents() instanceof TranslatableContents innerText
                && innerText.getKey().equals(Problems.KEY + "clips_full"), "refus de clip pas traduisible : " + wrapped);
        Component detailed = Problems.component(Problem.inClip("idle", clip));
        helper.assertTrue(detailed.getContents() instanceof TranslatableContents outer
                && outer.getArgs()[1] instanceof Component inner
                && inner.getContents() instanceof TranslatableContents innerText
                && innerText.getKey().equals(Problems.KEY + "clip_json_unreadable"), "refus d'analyse pas reconnu");
        helper.succeed();
    }
}
