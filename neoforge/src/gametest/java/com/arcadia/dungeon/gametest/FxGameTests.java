package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.archive.DeferredFiles;
import com.arcadia.dungeon.core.fx.FxEffect;
import com.arcadia.dungeon.core.fx.FxEffectJson;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.model.FxService;
import com.arcadia.dungeon.model.FxStore;
import com.arcadia.dungeon.model.ModelService;
import com.arcadia.dungeon.model.ModelSetup;
import com.arcadia.dungeon.net.AnimSync;
import com.arcadia.dungeon.net.FxResult;
import com.arcadia.dungeon.net.FxSync;
import com.arcadia.dungeon.net.FxUpload;
import com.arcadia.dungeon.net.ModelManifest;
import com.arcadia.dungeon.net.ModelWant;
import com.arcadia.dungeon.net.SkillFx;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static com.arcadia.dungeon.gametest.AnimTestKit.SENT;
import static com.arcadia.dungeon.gametest.AnimTestKit.bytes;
import static com.arcadia.dungeon.gametest.AnimTestKit.count;
import static com.arcadia.dungeon.gametest.AnimTestKit.last;
import static com.arcadia.dungeon.gametest.AnimTestKit.player;

/**
 * Effets en données côté serveur : publication en morceaux vérifiée, gardée, écrite et diffusée, effets hostiles et
 * joueurs sans permission refusés, retrait avec version archivée, manifeste et demande d'un client, lecture d'un
 * effet autour d'un joueur teintée par sa classe. Espace {@code -Pgametests=fx}. Chaque test a son lot et retire ce
 * qu'il a publié.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_fx")
@PrefixGameTestTemplate(false)
public final class FxGameTests {

    private FxGameTests() {}

    private static FxService service() {
        AnimTestKit.service();
        return ModelSetup.service().fx();
    }

    /** Effet d'essai valide : un anneau, des runes, une onde. {@code pad} : longueur visée en octets (libellé long). */
    private static byte[] effect(int pad) {
        String layers = "[{\"type\": \"ring\", \"keys\": {\"size\": [{\"t\": 0, \"v\": 1}, {\"t\": 10, \"v\": 3}]}},"
                + " {\"type\": \"runes\", \"count\": 8}, {\"type\": \"wave\", \"start\": 5}]";
        String base = "{\"schema_version\": 1, \"length\": 30, \"layers\": " + layers + "}";
        if (pad <= base.length()) {
            return bytes(base);
        }
        // Remplissage : espaces après l'objet, permis par le JSON.
        return bytes(base + " ".repeat(pad - base.length()));
    }

    /** Ce que le client aurait après les morceaux reçus : le JSON de l'effet, ou {@code null} (absent, retiré). */
    private static byte[] received(ServerPlayer player, String id) {
        AnimSync.Assembly assembly = null;
        byte[] current = null;
        for (CustomPacketPayload payload : SENT.getOrDefault(player.getUUID(), List.of())) {
            if (!(payload instanceof FxSync chunk) || !chunk.id().equals(id)) {
                continue;
            }
            if (chunk.total() == 0) {
                current = null;
                assembly = null;
                continue;
            }
            if (assembly == null || chunk.index() == 0) {
                assembly = new AnimSync.Assembly(chunk.total(), chunk.rawLength());
            }
            if (assembly.add(chunk.index(), chunk.data()) && assembly.complete()) {
                current = assembly.finish();
                assembly = null;
            }
        }
        return current;
    }

    /**
     * Un éditeur publie un effet en trois morceaux : vérifié hors du thread serveur, gardé, écrit dans le monde,
     * réponse « accepté », et un autre joueur recolle les mêmes octets.
     */
    @GameTest(template = "empty", batch = "fx_publish", timeoutTicks = 200)
    public static void effectPublishedInChunksReachesEveryone(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        FxService fx = service();
        String id = "gt_fx_publish";
        fx.reset(server, "test", id);
        ServerPlayer editor = player(helper, true);
        ServerPlayer watcher = player(helper, false);
        ModelSetup.service().connect(watcher);
        byte[] json = effect(70_000);
        List<FxUpload> chunks = FxUpload.split(id, json);
        helper.assertTrue(chunks.size() == 3, "morceaux attendus : 3, obtenus : " + chunks.size());
        for (int i = 0; i < chunks.size(); i++) {
            FxUpload chunk = chunks.get(i);
            helper.runAfterDelay(1 + 2L * i, () -> fx.onUpload(editor, chunk));
        }
        helper.succeedWhen(() -> {
            FxStore.Entry entry = FxStore.get(id);
            helper.assertTrue(entry != null, "effet pas encore gardé");
            helper.assertTrue(Arrays.equals(entry.json(), json), "octets gardés différents");
            FxResult result = last(editor, FxResult.class);
            helper.assertTrue(result != null && result.ok() && result.id().equals(id), "réponse : " + result);
            byte[] seen = received(watcher, id);
            helper.assertTrue(seen != null && Arrays.equals(seen, json), "l'autre joueur n'a pas le même effet");
            FxEffectJson.parse(seen);
            DeferredFiles.flush();
            try {
                Path file = FxStore.dir(server).resolve(id + ".json");
                helper.assertTrue(Arrays.equals(Files.readAllBytes(file), json), "fichier du monde différent");
            } catch (IOException e) {
                throw new AssertionError("fichier de l'effet absent", e);
            }
            fx.reset(server, "test", id);
            DeferredFiles.flush();
            ModelSetup.service().disconnect(watcher);
        });
    }

    /** Effets hostiles, identifiant invalide, joueur sans permission : refusés, rien n'est gardé. */
    @GameTest(template = "empty", batch = "fx_refused", timeoutTicks = 200)
    public static void hostileEffectsAndStrangersAreRefused(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        FxService fx = service();
        String id = "gt_fx_refused";
        fx.reset(server, "test", id);
        List<byte[]> hostile = List.of(bytes("{"), bytes("[".repeat(100_000)), new byte[0],
                bytes("{\"schema_version\": 1, \"length\": 99999, \"layers\": []}"),
                bytes("{\"schema_version\": 1, \"length\": 20, \"layers\": [{\"type\": \"sound\","
                        + " \"sound\": \"minecraft:entity.wither.spawn\"}]}"),
                bytes("{\"schema_version\": 1, \"length\": 20, \"layers\": [{\"type\": \"ring\", \"segments\": 128,"
                        + " \"repeat\": 16, \"every\": 1}, {\"type\": \"ring\", \"segments\": 128, \"repeat\": 16,"
                        + " \"every\": 1}]}"),
                effect(FxEffectLimits.MAX_JSON_BYTES + 1));
        for (byte[] json : hostile) {
            String problem = fx.publish(server, "test", id, json);
            helper.assertTrue(!problem.isEmpty() && problem.length() < 4096, "accepté à tort : " + problem);
        }
        helper.assertTrue(!fx.publish(server, "test", "Bad Id", effect(0)).isEmpty(), "identifiant invalide accepté");
        helper.assertTrue(!fx.publish(server, "test", "con", effect(0)).isEmpty(), "nom réservé accepté");
        ServerPlayer stranger = player(helper, false);
        for (FxUpload chunk : FxUpload.split(id, effect(0))) {
            fx.onUpload(stranger, chunk);
        }
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(FxStore.get(id) == null, "effet gardé malgré les refus");
            helper.assertTrue(last(stranger, FxResult.class) == null, "réponse envoyée à un joueur sans permission");
            helper.succeed();
        });
    }

    /** Retrait : l'effet quitte la mémoire et le disque, sa version part dans l'historique, le retrait est diffusé. */
    @GameTest(template = "empty", batch = "fx_reset", timeoutTicks = 200)
    public static void resetArchivesAndBroadcasts(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        FxService fx = service();
        String id = "gt_fx_reset";
        fx.reset(server, "test", id);
        ServerPlayer watcher = player(helper, false);
        ModelSetup.service().connect(watcher);
        helper.assertTrue(fx.publish(server, "test", id, effect(0)).isEmpty(), "publication refusée");
        helper.assertTrue(fx.reset(server, "test", id), "retrait refusé");
        helper.assertTrue(!fx.reset(server, "test", id), "second retrait accepté");
        helper.succeedWhen(() -> {
            helper.assertTrue(fx.pending(watcher.getUUID()) == 0, "envois en attente");
            helper.assertTrue(received(watcher, id) == null, "l'autre joueur garde l'effet retiré");
            DeferredFiles.flush();
            Path dir = FxStore.dir(server);
            helper.assertTrue(!Files.exists(dir.resolve(id + ".json")), "fichier encore là");
            try {
                helper.assertTrue(count(dir.resolve("history").resolve(id)) >= 1, "pas de version archivée");
            } catch (IOException e) {
                throw new AssertionError(e);
            }
            ModelSetup.service().disconnect(watcher);
        });
    }

    /**
     * Manifeste : un effet publié y figure sous {@code fx/<id>} avec son empreinte ; un client qui le demande reçoit
     * ses morceaux ; une clé d'effet inconnue est ignorée.
     */
    @GameTest(template = "empty", batch = "fx_manifest", timeoutTicks = 200)
    public static void manifestListsEffectsAndWantSendsThem(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        FxService fx = service();
        ModelService models = ModelSetup.service();
        String id = "gt_fx_manifest";
        byte[] json = effect(0);
        helper.assertTrue(fx.publish(server, "test", id, json).isEmpty(), "publication refusée");
        ServerPlayer client = player(helper, false);
        models.login(client);
        boolean listed = false;
        for (CustomPacketPayload payload : SENT.getOrDefault(client.getUUID(), List.of())) {
            if (payload instanceof ModelManifest page) {
                listed |= page.items().stream().anyMatch(item -> item.key().equals(FxEffectLimits.key(id))
                        && item.size() == json.length && item.sha().length() == 64);
            }
        }
        helper.assertTrue(listed, "effet absent du manifeste");
        models.onWant(client, new ModelWant(List.of(FxEffectLimits.key(id), FxEffectLimits.key("gt_fx_absent"))));
        helper.succeedWhen(() -> {
            byte[] seen = received(client, id);
            helper.assertTrue(seen != null && Arrays.equals(seen, json), "effet demandé pas reçu");
            helper.assertTrue(received(client, "gt_fx_absent") == null, "effet inconnu envoyé");
            fx.reset(server, "test", id);
            DeferredFiles.flush();
            models.disconnect(client);
        });
    }

    /** Lecture : le lanceur et un voisin reçoivent {@code fx:<id>}, phase = code de classe ; les livrés sont connus. */
    @GameTest(template = "empty", batch = "fx_play", timeoutTicks = 100)
    public static void playSendsTheEffectTintedByClass(GameTestHelper helper) {
        FxService fx = service();
        ServerPlayer caster = player(helper, false);
        ServerPlayer near = player(helper, false);
        ModelSetup.service().connect(near);
        near.setPos(caster.getX() + 3, caster.getY(), caster.getZ());
        SENT.remove(caster.getUUID());
        SENT.remove(near.getUUID());
        int sent = fx.play(caster, "magic_circle", "arcadia_dungeon:mage");
        helper.assertTrue(sent >= 2, "destinataires : " + sent);
        for (ServerPlayer viewer : List.of(caster, near)) {
            SkillFx played = last(viewer, SkillFx.class);
            helper.assertTrue(played != null && played.effectId().equals("fx:magic_circle"),
                    "effet reçu : " + played);
            helper.assertTrue(played.phase() == FxEffectLimits.casterCode("arcadia_dungeon:mage"),
                    "phase : " + played.phase());
            helper.assertTrue(played.casterId().equals(caster.getUUID()), "lanceur");
        }
        for (String id : FxEffectLimits.BUILTIN) {
            helper.assertTrue(FxStore.known(id), "effet livré inconnu : " + id);
            try (var in = FxGameTests.class.getResourceAsStream("/assets/arcadia_dungeon/arcadia_fx/" + id
                    + ".json")) {
                helper.assertTrue(in != null, "fichier livré absent : " + id);
                FxEffect effect = FxEffectJson.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                helper.assertTrue(effect.life() > 0, "durée nulle : " + id);
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        }
        helper.assertTrue(!FxStore.known("gt_fx_nowhere"), "effet inconnu pris pour connu");
        ModelSetup.service().disconnect(near);
        helper.succeed();
    }
}
