package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.entity.enemy.HazardEntity;
import com.arcadia.dungeon.entity.enemy.ModEnemies;
import com.arcadia.dungeon.entity.enemy.PeaksChampionEntity;
import com.arcadia.dungeon.gametest.EnemyGameTests.Bench;
import com.arcadia.dungeon.gametest.EnemyGameTests.Ref;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.arcadia.dungeon.gametest.PeaksGameTests.hazards;
import static com.arcadia.dungeon.gametest.PeaksGameTests.rocks;

/**
 * Champion des cimes : phases (seuils, choix de l'IA par phase), duel annoncé, piliers (annoncés, posés en vrais
 * blocs, abri contre l'onde de choc, brisés ensuite, retirés à sa mort et à son retrait), éboulement (palier annoncé,
 * rayon sûr borné, rochers sur qui reste dehors), épée plantée et fenêtre de contre-attaque. Espace
 * {@code arcadia_dungeon_peaks} ({@code -Pgametests=peaks}).
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_peaks")
@PrefixGameTestTemplate(false)
public final class PeaksBossGameTests {

    private PeaksBossGameTests() {}

    private static int windup(String attack) {
        return PeaksChampionEntity.DEFAULTS.attack(attack).orElseThrow().windupTicks();
    }

    /** Blocs de pilier présents dans le banc. */
    private static int pillarBlocks(Bench b) {
        int count = 0;
        for (BlockPos pos : BlockPos.betweenClosed(b.at(0, 1, 0), b.at(23, 5, 23))) {
            var state = b.level.getBlockState(pos);
            if (state.is(Blocks.POLISHED_BASALT) || state.is(Blocks.CHISELED_TUFF)) {
                count++;
            }
        }
        return count;
    }

    private static BlockPos pillarTop(Bench b) {
        for (BlockPos pos : BlockPos.betweenClosed(b.at(0, 1, 0), b.at(23, 5, 23))) {
            if (b.level.getBlockState(pos).is(Blocks.CHISELED_TUFF)) {
                return pos.immutable();
            }
        }
        return null;
    }

    /** Trois phases aux seuils de vie (hors partie), et l'IA change de répertoire avec elles. */
    @GameTest(template = "empty", batch = "peaks_boss")
    public static void championGoesThroughThreePhases(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<PeaksChampionEntity> boss = new Ref<>();
        Ref<MarkerGameTests.Victim> v = new Ref<>();
        b.ready()
                .thenExecute(() -> {
                    boss.set(b.spawn(ModEnemies.PEAKS_CHAMPION.get(), 12, 12));
                    v.set(b.victim(12, 15));
                    helper.assertTrue(boss.get().phase() == 1 && !boss.get().inPhaseTwo(), "phase de départ");
                    helper.assertTrue(boss.get().decide(v.get()) == PeaksChampionEntity.SWEEP, "duel : pas de moulinet");
                    boss.get().cooldown(PeaksChampionEntity.SWEEP, 400);
                    helper.assertTrue(boss.get().decide(v.get()) == PeaksChampionEntity.CLEAVE, "duel : pas de taille");
                    boss.get().setNoAi(true);
                    boss.get().setHealth(boss.get().getMaxHealth() * 0.6F);
                    boss.get().setNoAi(false);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(boss.get().phase() == 2 && boss.get().inPhaseTwo(), "phase 2 absente à 60 %");
                    helper.assertTrue(boss.get().safeRadius() == 0, "éboulement dès la phase 2");
                    boss.get().setHealth(boss.get().getMaxHealth() * 0.3F);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(boss.get().phase() == 3, "phase 3 absente à 30 %");
                    helper.assertTrue(boss.get().safeRadius() > 0, "arène non refermée en phase 3");
                })
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Duel : moulinet annoncé par un disque, aucun dégât avant la fin de l'anticipation, puis recharge. */
    @GameTest(template = "empty", batch = "peaks_boss")
    public static void championDuelIsTelegraphed(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<PeaksChampionEntity> boss = new Ref<>();
        Ref<MarkerGameTests.Victim> v = new Ref<>();
        b.ready()
                .thenExecute(() -> {
                    boss.set(b.spawn(ModEnemies.PEAKS_CHAMPION.get(), 12, 12));
                    v.set(b.victim(12, 15));
                    boss.get().begin(PeaksChampionEntity.SWEEP, v.get());
                })
                .thenIdle(windup("sweep") - 2)
                .thenExecute(() -> {
                    helper.assertTrue(v.get().taken == 0, "moulinet avant la fin de l'alerte");
                    helper.assertTrue(hazards(b, HazardEntity.CIRCLE, HazardEntity.DANGER) == 1, "moulinet sans disque");
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    helper.assertTrue(v.get().taken > 0, "moulinet sans dégât");
                    helper.assertTrue(boss.get().cooldownLeft(PeaksChampionEntity.SWEEP) > 0, "pas de recharge");
                })
                .thenExecute(b::close)
                .thenSucceed();
    }

    /**
     * Piliers et onde de choc : cercles annoncés et aucun bloc avant le geste, puis de vrais blocs ; l'onde frappe
     * qui est à découvert et épargne qui se tient derrière un pilier ; les piliers éclatent ensuite sans rien laisser.
     */
    @GameTest(template = "empty", batch = "peaks_boss", timeoutTicks = 400)
    public static void pillarsRiseShelterAndShatter(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<PeaksChampionEntity> boss = new Ref<>();
        Ref<MarkerGameTests.Victim> open = new Ref<>();
        Ref<MarkerGameTests.Victim> hidden = new Ref<>();
        b.ready()
                .thenExecute(() -> {
                    boss.set(b.spawn(ModEnemies.PEAKS_CHAMPION.get(), 12, 12));
                    boss.get().enterPhaseTwo();
                    boss.get().begin(PeaksChampionEntity.PILLARS, null);
                })
                .thenIdle(windup("pillars") - 3)
                .thenExecute(() -> {
                    helper.assertTrue(hazards(b, HazardEntity.CIRCLE, HazardEntity.RISE) >= 3, "piliers sans annonce");
                    helper.assertTrue(pillarBlocks(b) == 0 && !boss.get().pillarsStanding(), "piliers avant le geste");
                })
                .thenWaitUntil(() -> helper.assertTrue(boss.get().pillarBlocks() >= 9 && !boss.get().busy(),
                        "piliers non posés : " + boss.get().pillarBlocks()))
                .thenExecute(() -> {
                    helper.assertTrue(boss.get().pillarsStanding(), "piliers non comptés");
                    helper.assertTrue(pillarBlocks(b) == boss.get().pillarBlocks(), "blocs posés mal comptés");
                    BlockPos top = pillarTop(b);
                    helper.assertTrue(top != null, "aucun pilier trouvé");
                    // Derrière le pilier, dans l'axe du boss ; et un autre joueur à découvert, du côté opposé.
                    double dx = top.getX() + 0.5 - boss.get().getX();
                    double dz = top.getZ() + 0.5 - boss.get().getZ();
                    double length = Math.sqrt(dx * dx + dz * dz);
                    hidden.set(b.victim(2, 2));
                    hidden.get().moveTo(top.getX() + 0.5 + dx / length * 1.3, boss.get().getY(),
                            top.getZ() + 0.5 + dz / length * 1.3, 0, 0);
                    open.set(b.victim(2, 2));
                    open.get().moveTo(boss.get().getX() - dx / length * 3, boss.get().getY(),
                            boss.get().getZ() - dz / length * 3, 0, 0);
                    boss.get().setNoAi(true);
                    boss.get().setNoAi(false);
                    boss.get().begin(PeaksChampionEntity.SHOCKWAVE, null);
                })
                .thenIdle(windup("shockwave") - 3)
                .thenExecute(() -> {
                    helper.assertTrue(open.get().taken == 0, "onde avant la fin de l'alerte");
                    helper.assertTrue(hazards(b, HazardEntity.CIRCLE, HazardEntity.DANGER) >= 1, "onde sans disque");
                })
                .thenIdle(6)
                .thenExecute(() -> {
                    helper.assertTrue(open.get().taken > 0, "onde sans dégât à découvert");
                    helper.assertTrue(hidden.get().taken == 0, "onde subie derrière un pilier");
                })
                .thenWaitUntil(() -> helper.assertTrue(!boss.get().pillarsStanding() && pillarBlocks(b) == 0,
                        "piliers restés après l'onde : " + pillarBlocks(b)))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Nettoyage : piliers debout, puis boss retiré sans mourir : tous les blocs posés disparaissent. */
    @GameTest(template = "empty", batch = "peaks_boss", timeoutTicks = 300)
    public static void pillarsAreRemovedWithTheBoss(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<PeaksChampionEntity> boss = new Ref<>();
        b.ready()
                .thenExecute(() -> {
                    boss.set(b.spawn(ModEnemies.PEAKS_CHAMPION.get(), 12, 12));
                    boss.get().enterPhaseTwo();
                    boss.get().begin(PeaksChampionEntity.PILLARS, null);
                })
                .thenWaitUntil(() -> helper.assertTrue(pillarBlocks(b) >= 9, "piliers non posés"))
                .thenExecute(() -> boss.get().discard())
                .thenWaitUntil(() -> helper.assertTrue(pillarBlocks(b) == 0, "piliers restés après le retrait du boss"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Mort en phase 2 : les piliers tombent, la limite de l'éboulement s'éteint, aucune zone ne reste. */
    @GameTest(template = "empty", batch = "peaks_boss", timeoutTicks = 400)
    public static void deathCleansTheArena(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<PeaksChampionEntity> boss = new Ref<>();
        b.ready()
                .thenExecute(() -> {
                    boss.set(b.spawn(ModEnemies.PEAKS_CHAMPION.get(), 12, 12));
                    boss.get().enterPhaseTwo();
                    boss.get().begin(PeaksChampionEntity.PILLARS, null);
                })
                .thenWaitUntil(() -> helper.assertTrue(pillarBlocks(b) >= 9, "piliers non posés"))
                .thenExecute(() -> {
                    boss.get().enterPhaseThree();
                    helper.assertTrue(!boss.get().pillarsStanding(), "piliers gardés en phase 3");
                    boss.get().collapseNow();
                    helper.assertTrue(boss.get().safeRadius() > 0, "pas de limite");
                    boss.get().kill();
                    helper.assertTrue(boss.get().safeRadius() == 0, "limite gardée après sa mort");
                })
                .thenWaitUntil(() -> helper.assertTrue(boss.get().isRemoved() && pillarBlocks(b) == 0
                        && b.hazards().isEmpty() && rocks(b) == 0, "arène non nettoyée"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /**
     * Éboulement : chaque palier resserre le rayon sûr sans passer sous le minimum, annonce ses rochers, et qui reste
     * dehors reçoit un rocher annoncé (aucun dégât avant la fin de l'alerte) ; qui est au centre n'a rien.
     */
    @GameTest(template = "empty", batch = "peaks_boss", timeoutTicks = 300)
    public static void collapseShrinksTheArenaWithWarning(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<PeaksChampionEntity> boss = new Ref<>();
        Ref<MarkerGameTests.Victim> outside = new Ref<>();
        Ref<MarkerGameTests.Victim> inside = new Ref<>();
        float[] radius = new float[1];
        int warn = windup("collapse");
        b.ready()
                .thenExecute(() -> {
                    boss.set(b.spawn(ModEnemies.PEAKS_CHAMPION.get(), 12, 12));
                    boss.get().setNoAi(true);
                    outside.set(b.victim(22, 22));
                    inside.set(b.victim(12, 9));
                    boss.get().enterPhaseThree();
                    radius[0] = boss.get().safeRadius();
                    boss.get().collapseNow();
                    helper.assertTrue(boss.get().safeRadius() < radius[0], "rayon sûr inchangé");
                    helper.assertTrue(hazards(b, HazardEntity.CIRCLE, HazardEntity.ROCK) >= 5, "palier sans rochers annoncés");
                    helper.assertTrue(rocks(b) >= 5, "rochers sans image");
                })
                .thenIdle(warn - 4)
                .thenExecute(() -> helper.assertTrue(outside.get().taken == 0, "rocher avant la fin de l'alerte"))
                .thenIdle(8)
                .thenExecute(() -> {
                    helper.assertTrue(outside.get().taken > 0, "dehors sans danger");
                    helper.assertTrue(inside.get().taken == 0, "centre de l'arène touché");
                    for (int i = 0; i < 12; i++) {
                        boss.get().collapseNow();
                    }
                    double min = boss.get().attack(PeaksChampionEntity.COLLAPSE).range();
                    helper.assertTrue(Math.abs(boss.get().safeRadius() - min) < 0.01, "rayon sûr sous le minimum : "
                            + boss.get().safeRadius());
                    helper.assertTrue(b.hazards().size() <= 200, "trop de zones : " + b.hazards().size());
                })
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Épée plantée : rocher annoncé sous le joueur, puis fenêtre où le boss encaisse davantage. */
    @GameTest(template = "empty", batch = "peaks_boss", timeoutTicks = 300)
    public static void plungeOpensACounterWindow(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<PeaksChampionEntity> boss = new Ref<>();
        Ref<MarkerGameTests.Victim> v = new Ref<>();
        float[] lost = new float[2];
        b.ready()
                .thenExecute(() -> {
                    boss.set(b.spawn(ModEnemies.PEAKS_CHAMPION.get(), 12, 12));
                    v.set(b.victim(12, 20));
                    float before = boss.get().getHealth();
                    boss.get().hurt(b.level.damageSources().playerAttack(v.get()), 20);
                    lost[0] = before - boss.get().getHealth();
                    helper.assertTrue(!boss.get().exposed(), "ouvert sans raison");
                })
                .thenIdle(30)
                .thenExecute(() -> {
                    // Ce qu'il a pu lancer de lui-même entre-temps ne compte pas : on repart de zéro.
                    b.hazards().forEach(net.minecraft.world.entity.Entity::discard);
                    boss.get().begin(PeaksChampionEntity.PLUNGE, v.get());
                    v.get().taken = 0;
                })
                .thenIdle(windup("plunge") - 3)
                .thenExecute(() -> {
                    helper.assertTrue(v.get().taken == 0, "rocher avant la fin de l'alerte");
                    helper.assertTrue(hazards(b, HazardEntity.CIRCLE, HazardEntity.ROCK) >= 1, "pas de rocher annoncé");
                    helper.assertTrue(!boss.get().exposed(), "ouvert pendant l'anticipation");
                })
                .thenIdle(8)
                .thenExecute(() -> {
                    helper.assertTrue(v.get().taken > 0, "rocher sans dégât");
                    helper.assertTrue(boss.get().exposed(), "pas de fenêtre après l'épée plantée");
                    float before = boss.get().getHealth();
                    boss.get().hurt(b.level.damageSources().playerAttack(v.get()), 20);
                    lost[1] = before - boss.get().getHealth();
                    helper.assertTrue(lost[1] > lost[0] * 1.3F, "fenêtre sans bonus : " + lost[0] + " puis " + lost[1]);
                })
                .thenExecute(b::close)
                .thenSucceed();
    }
}
