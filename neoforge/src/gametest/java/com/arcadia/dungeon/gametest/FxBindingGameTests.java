package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.archive.DeferredFiles;
import com.arcadia.dungeon.core.fx.FxBindings;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.model.AnimStore;
import com.arcadia.dungeon.model.FxService;
import com.arcadia.dungeon.model.FxStore;
import com.arcadia.dungeon.model.ModelService;
import com.arcadia.dungeon.model.ModelSetup;
import com.arcadia.dungeon.net.FxResult;
import com.arcadia.dungeon.net.FxSync;
import com.arcadia.dungeon.net.FxUpload;
import com.arcadia.dungeon.net.ModelManifest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static com.arcadia.dungeon.gametest.AnimTestKit.SENT;
import static com.arcadia.dungeon.gametest.AnimTestKit.bytes;
import static com.arcadia.dungeon.gametest.AnimTestKit.count;
import static com.arcadia.dungeon.gametest.AnimTestKit.last;
import static com.arcadia.dungeon.gametest.AnimTestKit.player;

/**
 * Liaisons d'effets côté serveur : la table ({@value FxEffectLimits#BINDINGS}) se publie comme un effet (morceaux,
 * permission, vérification, fichier, historique, diffusion, manifeste), une table invalide est refusée, elle n'est
 * jamais jouable comme effet, et un clip qui joue {@code fx:<id>} passe la liste blanche. Espace
 * {@code -Pgametests=fx}.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_fx")
@PrefixGameTestTemplate(false)
public final class FxBindingGameTests {

    private static final String ID = FxEffectLimits.BINDINGS;

    private FxBindingGameTests() {}

    private static FxService service() {
        AnimTestKit.service();
        return ModelSetup.service().fx();
    }

    private static byte[] table(String hook) {
        return bytes("{\"schema_version\": 1, \"bindings\": [{\"hook\": \"" + hook + "\", \"fx\": \"magic_circle\","
                + " \"mode\": \"replace\", \"at\": \"feet\"}, {\"hook\": \"trap:pendulum@active\", \"fx\":"
                + " \"rune_burst\", \"at\": \"bone:blade\"}]}");
    }

    /**
     * Un éditeur publie la table par les paquets d'effet : gardée, écrite, réponse « acceptée », reçue par un autre
     * joueur, listée au manifeste ; republiée, l'ancienne part dans l'historique.
     */
    @GameTest(template = "empty", batch = "fx_bind_publish", timeoutTicks = 200)
    public static void bindingsPublishLikeAnEffect(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        FxService fx = service();
        ModelService models = ModelSetup.service();
        fx.reset(server, "test", ID);
        ServerPlayer editor = player(helper, true);
        ServerPlayer watcher = player(helper, false);
        models.connect(watcher);
        byte[] first = table("effect:arcadia_dungeon:bolt@1");
        for (FxUpload chunk : FxUpload.split(ID, first)) {
            fx.onUpload(editor, chunk);
        }
        helper.succeedWhen(() -> {
            FxStore.Entry entry = FxStore.get(ID);
            helper.assertTrue(entry != null, "table pas encore gardée");
            FxResult result = last(editor, FxResult.class);
            helper.assertTrue(result != null && result.ok() && result.id().equals(ID), "réponse : " + result);
            helper.assertTrue(SENT.getOrDefault(watcher.getUUID(), List.of()).stream().anyMatch(p ->
                    p instanceof FxSync sync && sync.id().equals(ID) && sync.total() > 0), "table pas diffusée");
            helper.assertTrue(!FxStore.known(ID), "la table passe pour un effet jouable");
            helper.assertTrue(fx.publish(server, "test", ID, table("effect:arcadia_dungeon:meteor")).isEmpty(),
                    "republication refusée");
            ServerPlayer late = player(helper, false);
            models.login(late);
            boolean listed = false;
            for (CustomPacketPayload payload : SENT.getOrDefault(late.getUUID(), List.of())) {
                if (payload instanceof ModelManifest page) {
                    listed |= page.items().stream().anyMatch(item -> item.key().equals(FxEffectLimits.key(ID)));
                }
            }
            helper.assertTrue(listed, "table absente du manifeste");
            DeferredFiles.flush();
            Path dir = FxStore.dir(server);
            try {
                helper.assertTrue(Files.exists(dir.resolve(ID + ".json")), "fichier de la table absent");
                helper.assertTrue(count(dir.resolve("history").resolve(ID)) >= 1, "pas de version archivée");
            } catch (IOException e) {
                throw new AssertionError(e);
            }
            fx.reset(server, "test", ID);
            DeferredFiles.flush();
            models.disconnect(watcher);
            models.disconnect(late);
        });
    }

    /** Tables invalides ou hostiles, joueur sans permission, effet nommé comme la table : refusés. */
    @GameTest(template = "empty", batch = "fx_bind_refused", timeoutTicks = 100)
    public static void badBindingsAreRefused(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        FxService fx = service();
        fx.reset(server, "test", ID);
        List<byte[]> bad = List.of(table("entity:arcadia_dungeon:familiar"), table("world:everything"),
                table("effect:fx:magic_circle"), bytes("{\"schema_version\": 1, \"bindings\": [{\"hook\":"
                        + " \"decor:embers\", \"fx\": \"a\", \"at\": \"../../x\"}]}"), bytes("{"),
                bytes("[".repeat(100_000)), new byte[0]);
        for (byte[] json : bad) {
            String problem = fx.publish(server, "test", ID, json);
            helper.assertTrue(!problem.isEmpty() && problem.length() < 4096, "accepté à tort : " + problem);
        }
        // Un effet ordinaire sous le nom réservé est lu comme une table : refusé.
        helper.assertTrue(!fx.publish(server, "test", ID, bytes("{\"schema_version\": 1, \"length\": 20,"
                + " \"layers\": [{\"type\": \"ring\"}]}")).isEmpty(), "effet accepté sous le nom de la table");
        ServerPlayer stranger = player(helper, false);
        for (FxUpload chunk : FxUpload.split(ID, table("effect:arcadia_dungeon:bolt"))) {
            fx.onUpload(stranger, chunk);
        }
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(FxStore.get(ID) == null, "table gardée malgré les refus");
            helper.assertTrue(last(stranger, FxResult.class) == null, "réponse envoyée à un joueur sans permission");
            helper.succeed();
        });
    }

    /** Un clip peut jouer un effet en données ({@code fx:<id>[@attache]}) ; un événement mal formé est refusé. */
    @GameTest(template = "empty", batch = "fx_bind_clip", timeoutTicks = 20)
    public static void clipsMayPlayDataEffects(GameTestHelper helper) {
        String model = "sanctum_soldier";
        helper.assertTrue(AnimStore.check(model, "attack", clip(model, "fx:magic_circle@weapon")).isEmpty(),
                "clip avec fx:<id> refusé");
        helper.assertTrue(AnimStore.check(model, "attack", clip(model, "fx:rune_burst@bone:right_arm")).isEmpty(),
                "clip avec os refusé");
        for (String bad : new String[] {"fx:../evil", "fx:magic_circle@elbow", "fx:" + FxEffectLimits.BINDINGS}) {
            helper.assertTrue(!AnimStore.check(model, "attack", clip(model, bad)).isEmpty(), "accepté : " + bad);
        }
        helper.assertTrue(FxBindings.hookProblem("effect:arcadia_dungeon:boss_spawn").isEmpty(), "crochet de boss");
        helper.succeed();
    }

    /**
     * Liaison {@code boss:} avec état : en phase 2 du régent, le serveur lui fait jouer {@code roar} (clé de crochet
     * {@code boss:arcadia_dungeon:sanctum_regent@phase2}), puis l'état redevient vide après {@code state_ticks}. Un
     * autre boss n'est pas touché.
     */
    @GameTest(template = "empty", batch = "fx_bind_boss", timeoutTicks = 100)
    public static void phaseBindingPlaysAState(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        FxService fx = service();
        fx.reset(server, "test", ID);
        String hook = FxBindings.bossHook("arcadia_dungeon:sanctum_regent",
                FxBindings.bossEvent(com.arcadia.dungeon.core.fx.BossTimelines.PHASE_TWO));
        helper.assertTrue(hook.equals("boss:arcadia_dungeon:sanctum_regent@phase2"), "clé : " + hook);
        String problem = fx.publish(server, "test", ID, bytes("{\"schema_version\": 1, \"bindings\": [{\"hook\": \""
                + hook + "\", \"fx\": \"rune_burst\", \"state\": \"roar\", \"state_ticks\": 20,"
                + " \"freeze_ticks\": 20}]}"));
        helper.assertTrue(problem.isEmpty(), "table refusée : " + problem);
        com.arcadia.dungeon.entity.enemy.EnemyEntity regent = (com.arcadia.dungeon.entity.enemy.EnemyEntity)
                helper.spawn(com.arcadia.dungeon.entity.enemy.ModEnemies.REGENT.get(), new net.minecraft.core.BlockPos(1, 2, 1));
        String played = com.arcadia.dungeon.combat.BossBindings.fire(regent, "phase2");
        helper.assertTrue(played.equals("roar") && regent.clipState().equals("roar"), "état : " + regent.clipState());
        helper.assertTrue(regent.isNoAi(), "boss pas figé pendant le rugissement");
        helper.assertTrue(com.arcadia.dungeon.combat.BossBindings.fire(regent, "death").isEmpty(),
                "moment sans liaison joué");
        helper.runAfterDelay(25, () -> {
            helper.assertTrue(regent.clipState().isEmpty(), "état resté : " + regent.clipState());
            helper.assertTrue(!regent.isNoAi(), "boss resté figé");
            fx.reset(server, "test", ID);
            DeferredFiles.flush();
            helper.succeed();
        });
    }

    private static byte[] clip(String model, String event) {
        return bytes("{\"schema_version\": 1, \"model\": \"" + model + "\", \"length\": 20, \"end\": \"loop\","
                + " \"layers\": [], \"events\": [{\"at\": 5, \"type\": \"fx\", \"id\": \"" + event + "\"}]}");
    }
}
