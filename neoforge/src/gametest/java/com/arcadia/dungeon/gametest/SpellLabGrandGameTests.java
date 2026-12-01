package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.fxlab.LabSpell;
import com.arcadia.dungeon.fxlab.SpellLab;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Grands sorts du banc d'essai : porte des chaînes qui immobilise sa zone, cœur de machine qui aspire puis explose,
 * arche d'engrenages qui ne touche que sa zone, flèche de cristal qui tire sur les créatures à portée,
 * marteau-pilon qui écrase le centre sans toucher au terrain ; rien ne reste programmé après les sorts.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SpellLabGrandGameTests {

    private static final int TIMEOUT = 400;

    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "spelllab")
    public static void chainGateHoldsItsZone(GameTestHelper helper) {
        SpellLabGameTests.Area area = SpellLabGameTests.area(helper);
        Husk inside = area.dummy(3, 1);
        Husk outside = area.dummy(LabSpell.GATE_RADIUS + 3, 0);
        helper.startSequence()
                .thenWaitUntil(area::ready)
                .thenExecute(() -> SpellLab.cast(area.level, null, LabSpell.CHAIN_GATE, area.at(0, -6), 0, area.at(0, 0), null))
                .thenIdle(LabSpell.CHAIN_GATE.hitTick + 2)
                .thenExecute(() -> {
                    helper.assertTrue(inside.getHealth() < SpellLab.DUMMY_HEALTH, "zone : pas de dégâts");
                    helper.assertTrue(SpellLab.held(inside), "zone : pas immobilisée");
                    helper.assertFalse(SpellLab.held(outside), "hors zone immobilisée");
                    helper.assertTrue(outside.getHealth() == SpellLab.DUMMY_HEALTH, "hors zone touchée");
                })
                .thenIdle(LabSpell.GATE_HOLD)
                .thenExecute(() -> helper.assertFalse(SpellLab.held(inside), "jamais relâchée"))
                .thenExecute(area::close)
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "spelllab")
    public static void engineHeartPullsThenBlasts(GameTestHelper helper) {
        SpellLabGameTests.Area area = SpellLabGameTests.area(helper);
        Husk husk = area.dummy(6, 0);
        Vec3 center = area.at(0, 0);
        double start = husk.position().distanceTo(center);
        int mid = LabSpell.ENGINE_HEART.at(16);
        helper.startSequence()
                .thenWaitUntil(area::ready)
                .thenExecute(() -> SpellLab.cast(area.level, null, LabSpell.ENGINE_HEART, area.at(0, -6), 0, center, null))
                .thenIdle(mid)
                .thenExecute(() -> helper.assertTrue(husk.position().distanceTo(center) < start - 1,
                        "pas aspirée : " + husk.position().distanceTo(center)))
                .thenIdle(LabSpell.ENGINE_HEART.hitTick - mid + 2)
                .thenExecute(() -> helper.assertTrue(husk.getHealth() <= SpellLab.DUMMY_HEALTH - 5,
                        "explosion : " + husk.getHealth()))
                .thenExecute(area::close)
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "spelllab")
    public static void gearArchRainsOnlyOnItsZone(GameTestHelper helper) {
        SpellLabGameTests.Area area = SpellLabGameTests.area(helper);
        Husk inside = area.dummy(1, 2);
        Husk outside = area.dummy(LabSpell.ARCH_RADIUS + 3, 0);
        helper.startSequence()
                .thenWaitUntil(area::ready)
                .thenExecute(() -> SpellLab.cast(area.level, null, LabSpell.GEAR_ARCH, area.at(0, -6), 0, area.at(0, 0), null))
                .thenIdle(LabSpell.GEAR_ARCH.at(LabSpell.ARCH_LAST) + 2)
                .thenExecute(() -> {
                    helper.assertTrue(inside.getHealth() <= SpellLab.DUMMY_HEALTH - 6, "zone : " + inside.getHealth());
                    helper.assertTrue(outside.getHealth() == SpellLab.DUMMY_HEALTH, "hors zone touchée");
                })
                .thenExecute(area::close)
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "spelllab")
    public static void crystalSpireShootsCreaturesInRange(GameTestHelper helper) {
        SpellLabGameTests.Area area = SpellLabGameTests.area(helper);
        Husk a = area.dummy(4, 0);
        Husk b = area.dummy(-3, 5);
        Husk far = area.dummy(LabSpell.SPIRE_RANGE + 2, 0);
        helper.startSequence()
                .thenWaitUntil(area::ready)
                .thenExecute(() -> SpellLab.cast(area.level, null, LabSpell.CRYSTAL_SPIRE, area.at(0, -6), 0, area.at(0, 0), null))
                .thenIdle(LabSpell.CRYSTAL_SPIRE.hitTick + LabSpell.SPIRE_SHOTS * LabSpell.SPIRE_STEP + 2)
                .thenExecute(() -> {
                    helper.assertTrue(a.getHealth() <= SpellLab.DUMMY_HEALTH - 5, "a : " + a.getHealth());
                    helper.assertTrue(b.getHealth() <= SpellLab.DUMMY_HEALTH - 5, "b : " + b.getHealth());
                    helper.assertTrue(far.getHealth() == SpellLab.DUMMY_HEALTH, "hors de portée touchée");
                })
                .thenExecute(area::close)
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "spelllab")
    public static void skyHammerCrushesAndLeavesTerrain(GameTestHelper helper) {
        SpellLabGameTests.Area area = SpellLabGameTests.area(helper);
        Husk center = area.dummy(0.5, 0);
        Husk edge = area.dummy(4, 0);
        helper.startSequence()
                .thenWaitUntil(area::ready)
                .thenExecute(() -> SpellLab.cast(area.level, null, LabSpell.SKY_HAMMER, area.at(0, -6), 0, area.at(0, 0), null))
                .thenIdle(LabSpell.SKY_HAMMER.hitTick + 2)
                .thenExecute(() -> {
                    helper.assertTrue(center.getHealth() <= SpellLab.DUMMY_HEALTH - 11, "centre : "
                            + center.getHealth());
                    helper.assertTrue(edge.getHealth() <= SpellLab.DUMMY_HEALTH - 6, "bord : " + edge.getHealth());
                    for (int x = -6; x <= 6; x++) {
                        helper.assertTrue(area.level.getBlockState(area.base.offset(x, -1, 0)).is(Blocks.STONE),
                                "terrain modifié en " + x);
                    }
                })
                .thenExecute(area::close)
                .thenSucceed();
    }

    /** Après les grands sorts, plus aucun coup programmé ni immobilisation (seul test de son lot). */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "spelllab_clean")
    public static void grandSpellsLeaveNothingPending(GameTestHelper helper) {
        SpellLabGameTests.Area area = SpellLabGameTests.area(helper);
        area.dummy(2, 0);
        area.dummy(-2, 3);
        int longest = 0;
        for (LabSpell spell : new LabSpell[] {LabSpell.CHAIN_GATE, LabSpell.ENGINE_HEART, LabSpell.GEAR_ARCH,
                LabSpell.CRYSTAL_SPIRE, LabSpell.SKY_HAMMER}) {
            SpellLab.cast(area.level, null, spell, area.at(0, -6), 0, area.at(0, 0), null);
            longest = Math.max(longest, spell.fxTicks);
        }
        helper.startSequence()
                .thenIdle(longest + 4)
                .thenExecute(() -> helper.assertTrue(SpellLab.pending() == 0, "en attente : " + SpellLab.pending()))
                .thenExecute(area::close)
                .thenSucceed();
    }
}
