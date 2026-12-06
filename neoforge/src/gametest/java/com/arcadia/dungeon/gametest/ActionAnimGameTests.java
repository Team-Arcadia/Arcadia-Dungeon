package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.fx.FxActionJson;
import com.arcadia.dungeon.core.fx.FxActionReady;
import com.arcadia.dungeon.entity.enemy.ModEnemies;
import com.arcadia.dungeon.entity.enemy.SoldierEntity;
import com.arcadia.dungeon.skill.ActionRunner;
import com.arcadia.dungeon.skill.ActionTrials;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.arcadia.dungeon.gametest.AnimTestKit.bytes;
import static com.arcadia.dungeon.gametest.AnimTestKit.player;

/**
 * Lot FX4 : piste d'animation des actions composées jouée par le serveur (geste codé d'un ennemi, état forcé, rendus
 * à la fin), essai depuis le mannequin de l'Atelier regardé, attaques prêtes acceptées par le serveur. Rien n'est
 * publié (aucune liaison globale) : lot à part {@code actions_anim}. Espace {@code -Pgametests=actions}.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_actions")
@PrefixGameTestTemplate(false)
public final class ActionAnimGameTests {

    private ActionAnimGameTests() {}

    private static final String ANIMS = "{\"schema_version\": 1, \"length\": 12, \"anims\": [{\"t\": 0, \"state\":"
            + " \"attack_1\"}, {\"t\": 6, \"state\": \"cast\"}]}";

    /** Geste codé posé au début, état nommé forcé ensuite, puis tout rendu à la fin de l'action. */
    @GameTest(template = "empty", batch = "actions_anim", timeoutTicks = 300)
    public static void animTrackPlaysOnTheEnemyThenRestores(GameTestHelper helper) {
        EnemyGameTests.Bench bench = new EnemyGameTests.Bench(helper);
        AnimTestKit.service();
        EnemyGameTests.Ref<SoldierEntity> soldier = new EnemyGameTests.Ref<>();
        EnemyGameTests.Ref<ServerPlayer> editor = new EnemyGameTests.Ref<>();
        bench.ready().thenExecute(() -> {
            soldier.set(bench.spawn(ModEnemies.SOLDIER.get(), 6, 6));
            soldier.get().setNoAi(true);
            editor.set(player(helper, true));
            helper.assertTrue(ActionTrials.play(editor.get(), bytes(ANIMS), soldier.get()).isEmpty(),
                    "essai refusé");
        }).thenIdle(3).thenExecute(() -> {
            helper.assertTrue(soldier.get().move() == 1, "geste codé absent : " + soldier.get().move());
            helper.assertTrue(soldier.get().clipState().isEmpty(), "état forcé trop tôt");
        }).thenIdle(5).thenExecute(() -> {
            helper.assertTrue(soldier.get().clipState().equals("cast"), "état non forcé : "
                    + soldier.get().clipState());
        }).thenWaitUntil(() -> helper.assertTrue(ActionRunner.live() == 0, "action en cours"))
                .thenExecute(() -> {
                    helper.assertTrue(soldier.get().move() == 0, "geste resté : " + soldier.get().move());
                    helper.assertTrue(soldier.get().clipState().isEmpty(), "état resté : " + soldier.get().clipState());
                }).thenExecute(bench::close).thenSucceed();
    }

    /** L'essai part du mannequin regardé (tourné vers le joueur), jamais d'un vrai ennemi regardé. */
    @GameTest(template = "empty", batch = "actions_anim", timeoutTicks = 300)
    public static void tryStartsFromTheLookedDummyOnly(GameTestHelper helper) {
        EnemyGameTests.Bench bench = new EnemyGameTests.Bench(helper);
        AnimTestKit.service();
        bench.ready().thenExecute(() -> {
            SoldierEntity real = bench.spawn(ModEnemies.SOLDIER.get(), 6, 10);
            real.setNoAi(true);
            ServerPlayer editor = player(helper, true);
            BlockPos at = bench.at(6, 1, 4);
            editor.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            editor.setYHeadRot(0);
            helper.assertTrue(ActionTrials.caster(editor) == editor, "un vrai ennemi sert de lanceur");
            real.dummy(true);
            helper.assertTrue(ActionTrials.caster(editor) == real, "mannequin regardé ignoré");
            helper.assertTrue(Math.abs(net.minecraft.util.Mth.wrapDegrees(real.getYRot() - 180)) < 1,
                    "mannequin non tourné vers le joueur : " + real.getYRot());
            // Lanceur désigné par id (lot L11) : accepté pour un mannequin proche, même sans le regarder.
            String id = real.getUUID().toString();
            editor.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 90, 0);
            editor.setYHeadRot(90);
            helper.assertTrue(ActionTrials.caster(editor, id) == real, "id de mannequin refusé");
            helper.assertTrue(ActionTrials.caster(editor, "nearest_dummy") == real, "mannequin le plus proche");
            helper.assertTrue(ActionTrials.caster(editor, "") == editor, "sans désignation : le joueur ne regarde rien");
            helper.assertTrue(ActionTrials.caster(editor, "pas_un_uuid") == null, "texte quelconque accepté");
            helper.assertTrue(ActionTrials.caster(editor, editor.getUUID().toString()) == null, "joueur accepté");
            // Refusé : ce n'est pas un mannequin.
            real.dummy(false);
            helper.assertTrue(ActionTrials.caster(editor, id) == null, "vrai ennemi accepté par id");
            helper.assertTrue(ActionTrials.caster(editor, "nearest_dummy") == null, "aucun mannequin : lanceur rendu");
            // Refusé : trop loin (plus de 24 blocs).
            real.dummy(true);
            editor.moveTo(at.getX() + 40.5, at.getY(), at.getZ() + 0.5, 90, 0);
            helper.assertTrue(ActionTrials.caster(editor, id) == null, "mannequin à 40 blocs accepté");
            helper.assertTrue(ActionTrials.caster(editor, "nearest_dummy") == null, "mannequin lointain accepté");
            real.dummy(false);
        }).thenExecute(bench::close).thenSucceed();
    }

    /** Les attaques prêtes passent la relecture du serveur (effets livrés, sons du mod) et jouent leurs coups. */
    @GameTest(template = "empty", batch = "actions_anim", timeoutTicks = 400)
    public static void readyAttacksAreAcceptedByTheServer(GameTestHelper helper) {
        EnemyGameTests.Bench bench = new EnemyGameTests.Bench(helper);
        AnimTestKit.service();
        int[] index = {0};
        bench.ready().thenExecute(() -> {
            for (String name : FxActionReady.NAMES) {
                // Un lanceur par attaque (une action par lanceur), tourné vers le bord du banc.
                ServerPlayer editor = player(helper, true);
                BlockPos at = bench.at(2 + 4 * index[0], 1, 2);
                editor.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180, 0);
                String problem = ActionTrials.play(editor, FxActionJson.write(FxActionReady.of(name, name)));
                helper.assertTrue(problem.isEmpty(), name + " refusée : " + problem);
                index[0]++;
            }
            helper.assertTrue(index[0] == FxActionReady.NAMES.size(), "attaques manquantes");
        }).thenWaitUntil(() -> helper.assertTrue(ActionRunner.live() == 0, "action en cours"))
                .thenExecute(bench::close).thenSucceed();
    }
}
