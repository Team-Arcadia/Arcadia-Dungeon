package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.model.ModelService;
import com.arcadia.dungeon.model.ModelStore;
import com.arcadia.dungeon.core.sync.SyncManifest;
import com.arcadia.dungeon.core.sync.SyncPack;
import com.arcadia.dungeon.net.AnimSync;
import com.arcadia.dungeon.net.ModelChunk;
import com.arcadia.dungeon.net.ModelManifest;
import com.arcadia.dungeon.net.ModelWant;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.arcadia.dungeon.gametest.ModelTestKit.SENT;
import static com.arcadia.dungeon.gametest.ModelTestKit.bytes;
import static com.arcadia.dungeon.gametest.ModelTestKit.cleanup;
import static com.arcadia.dungeon.gametest.ModelTestKit.json;
import static com.arcadia.dungeon.gametest.ModelTestKit.last;
import static com.arcadia.dungeon.gametest.ModelTestKit.padded;
import static com.arcadia.dungeon.gametest.ModelTestKit.player;
import static com.arcadia.dungeon.gametest.ModelTestKit.png;
import static com.arcadia.dungeon.gametest.ModelTestKit.received;
import static com.arcadia.dungeon.gametest.ModelTestKit.service;

/**
 * Synchronisation des modèles à la connexion : envoi étalé de tout ce qui est publié, puis manifeste et demandes du
 * client, qui ne reçoit que ce qui lui manque. Mêmes espace et lots que {@link ModelGameTests}.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_models")
@PrefixGameTestTemplate(false)
public final class ModelSyncGameTests {

    private ModelSyncGameTests() {}

    // ---------------------------------------------------------------- connexion

    /** À la connexion : tous les modèles du monde, étalés (deux morceaux par tick au plus), recollés à l'identique. */
    @GameTest(template = "empty", batch = "models_login", timeoutTicks = 300)
    public static void loginGetsEveryModelSpread(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelService service = service();
        String[] ids = {"merchant", "class_master", "sanctum_regent"};
        Map<String, byte[]> jsons = new HashMap<>();
        for (String id : ids) {
            service.reset(server, "test", id);
            jsons.put(id, padded(json(id), 400_000));
            helper.assertTrue(service.publish(server, "test", id, jsons.get(id), png(id)).isEmpty(), id + " refusé");
        }
        ServerPlayer late = player(helper, false);
        service.connect(late);
        int pending = service.pending(late.getUUID());
        helper.assertTrue(pending >= 9, "morceaux en file à la connexion : " + pending);
        helper.runAfterDelay(2, () -> {
            int sent = SENT.getOrDefault(late.getUUID(), List.of()).size();
            helper.assertTrue(sent > 0 && sent <= ModelService.CHUNKS_PER_TICK * 3,
                    "envoi non étalé : " + sent + " morceaux en deux ticks");
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(service.pending(late.getUUID()) == 0, "file pas encore vidée");
            for (String id : ids) {
                byte[][] seen = received(late, id);
                helper.assertTrue(seen != null, id + " pas reçu");
                helper.assertTrue(Arrays.equals(seen[0], jsons.get(id)) && Arrays.equals(seen[1], png(id)),
                        id + " recollé différent");
            }
            for (String id : ids) {
                cleanup(server, service, id);
            }
            service.disconnect(late);
        });
    }

    // ---------------------------------------------------------------- manifeste

    /**
     * Synchronisation par manifeste : une connexion ne reçoit que le manifeste (empreintes SHA-256) ; un client au
     * cache vide demande tout et le reçoit compressé ; un second client qui a déjà tout ne demande rien et rien ne
     * lui est envoyé ; après le changement d'un seul modèle, seul celui-là est redemandé et renvoyé.
     */
    @GameTest(template = "empty", batch = "models_manifest", timeoutTicks = 400)
    public static void manifestSyncIsIncremental(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ModelService service = service();
        String a = "merchant";
        String b = "class_master";
        String state = "gt_manifest";
        service.reset(server, "test", a);
        service.reset(server, "test", b);
        byte[] jsonA = padded(json(a), 120_000);
        byte[] jsonB = padded(json(b), 60_000);
        helper.assertTrue(service.publish(server, "test", a, jsonA, png(a)).isEmpty(), a + " refusé");
        helper.assertTrue(service.publish(server, "test", b, jsonB, png(b)).isEmpty(), b + " refusé");
        byte[] clip = bytes("{\"schema_version\": 1, \"model\": \"" + a + "\", \"length\": 20, \"end\": \"loop\","
                + " \"layers\": []}");
        String clipProblem = service.anims().publish(server, "test", a, state, clip);
        helper.assertTrue(clipProblem.isEmpty(), "clip refusé : " + clipProblem);
        String clipKey = SyncManifest.clipKey(a, state);

        // 1. Première connexion : le manifeste, et rien d'autre tant que le client ne demande rien.
        ServerPlayer first = player(helper, false);
        service.login(first);
        Map<String, SyncManifest.Item> manifest = manifest(first);
        helper.assertTrue(manifest.containsKey(a) && manifest.containsKey(b) && manifest.containsKey(clipKey),
                "manifeste incomplet : " + manifest.keySet());
        helper.assertTrue(manifest.get(a).sha().equals(SyncPack.hex(SyncPack.modelSha(jsonA, png(a)))),
                "empreinte de " + a + " différente du SHA-256 du conteneur");
        helper.assertTrue(manifest.get(clipKey).sha().equals(SyncPack.hex(SyncPack.sha(clip))),
                "empreinte du clip différente du SHA-256 de son JSON");
        helper.assertTrue(manifest.get(a).size() == jsonA.length + png(a).length, "taille annoncée fausse");
        helper.assertTrue(service.pending(first.getUUID()) == 0 && service.anims().pending(first.getUUID()) == 0,
                "contenus mis en file sans demande");
        ServerPlayer second = player(helper, false);
        ServerPlayer third = player(helper, false);
        int[] step = {0};
        int[] mark = {0};
        helper.onEachTick(() -> {
            long now = helper.getTick();
            if (step[0] == 0 && now >= 4) {
                helper.assertTrue(count(first, ModelChunk.class) == 0 && count(first, AnimSync.class) == 0,
                        "morceaux envoyés avant toute demande");
                // Cache vide : tout est demandé, plus une clé inconnue (ignorée).
                service.onWant(first, new ModelWant(List.of(a, b, clipKey, "inconnu_gt", "inconnu_gt/idle")));
                helper.assertTrue(service.pending(first.getUUID()) > 0, "demande sans effet");
                step[0] = 1;
            } else if (step[0] == 1 && service.pending(first.getUUID()) == 0
                    && service.anims().pending(first.getUUID()) == 0) {
                byte[][] gotA = received(first, a);
                byte[][] gotB = received(first, b);
                helper.assertTrue(gotA != null && Arrays.equals(gotA[0], jsonA) && Arrays.equals(gotA[1], png(a)),
                        a + " recollé différent");
                helper.assertTrue(gotB != null && Arrays.equals(gotB[0], jsonB) && Arrays.equals(gotB[1], png(b)),
                        b + " recollé différent");
                ModelChunk sample = last(first, ModelChunk.class);
                helper.assertTrue(sample.rawLength() > 0, "envoi non compressé");
                int raw = ModelChunk.count(jsonA, png(a)) + ModelChunk.count(jsonB, png(b));
                helper.assertTrue(count(first, ModelChunk.class) < raw, "compression sans gain : "
                        + count(first, ModelChunk.class) + " morceaux pour " + raw + " sans compression");
                AnimSync clipChunk = last(first, AnimSync.class);
                helper.assertTrue(clipChunk != null && clipChunk.state().equals(state), "clip demandé pas reçu");
                // 2. Second client, même cache : il a déjà tout, il ne demande rien.
                service.login(second);
                helper.assertTrue(SyncManifest.missing(List.copyOf(manifest(second).values()), have(manifest))
                        .isEmpty(), "le second manifeste diffère sans changement");
                mark[0] = (int) now;
                step[0] = 2;
            } else if (step[0] == 2 && now >= mark[0] + 6) {
                helper.assertTrue(count(second, ModelChunk.class) == 0 && count(second, AnimSync.class) == 0,
                        "second login : " + count(second, ModelChunk.class) + " morceaux renvoyés");
                // 3. Un seul modèle change : seul lui diffère dans le manifeste suivant.
                byte[] changed = padded(json(b), 61_000);
                helper.assertTrue(service.publish(server, "test", b, changed, png(b)).isEmpty(), "republication");
                service.login(third);
                List<SyncManifest.Item> missing = SyncManifest.missing(List.copyOf(manifest(third).values()),
                        have(manifest));
                helper.assertTrue(missing.size() == 1 && missing.get(0).key().equals(b),
                        "attendu : " + b + " seul, obtenu : " + missing);
                service.onWant(third, new ModelWant(List.of(b)));
                step[0] = 3;
            } else if (step[0] == 3 && service.pending(third.getUUID()) == 0) {
                byte[][] got = received(third, b);
                helper.assertTrue(got != null && Arrays.equals(got[0], padded(json(b), 61_000)),
                        "modèle changé pas reçu");
                helper.assertTrue(received(third, a) == null && count(third, AnimSync.class) == 0,
                        "contenu inchangé renvoyé");
                // 4. Limiteur : au-delà de l'avance, les demandes du même tick sont ignorées.
                for (int i = 0; i < SyncManifest.MAX_PAGES + 4; i++) {
                    service.onWant(third, new ModelWant(List.of(a)));
                }
                helper.assertTrue(service.pending(third.getUUID()) == ModelStore.get(a).chunkCount(),
                        "une clé redemandée s'empile : " + service.pending(third.getUUID()));
                service.disconnect(first);
                service.disconnect(second);
                service.disconnect(third);
                service.anims().reset(server, "test", a, state);
                cleanup(server, service, a);
                cleanup(server, service, b);
                step[0] = 4;
                helper.succeed();
            }
        });
    }

    /** Manifeste reçu par ce joueur (toutes ses pages) : clé → entrée. */
    static Map<String, SyncManifest.Item> manifest(ServerPlayer player) {
        Map<String, SyncManifest.Item> out = new HashMap<>();
        for (CustomPacketPayload payload : SENT.getOrDefault(player.getUUID(), List.of())) {
            if (payload instanceof ModelManifest page) {
                for (SyncManifest.Item item : page.items()) {
                    out.put(item.key(), item);
                }
            }
        }
        return out;
    }

    /** Ce qu'un client garderait après avoir tout reçu : clé → empreinte. */
    static Map<String, String> have(Map<String, SyncManifest.Item> manifest) {
        Map<String, String> out = new HashMap<>();
        manifest.forEach((key, item) -> out.put(key, item.sha()));
        return out;
    }

    static int count(ServerPlayer player, Class<?> type) {
        int n = 0;
        for (CustomPacketPayload payload : SENT.getOrDefault(player.getUUID(), List.of())) {
            if (type.isInstance(payload)) {
                n++;
            }
        }
        return n;
    }
}
