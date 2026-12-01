package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.fxlab.LabSpell;
import com.arcadia.dungeon.fxlab.SpellLab;
import com.arcadia.dungeon.fxlab.SpellLabCommand;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Banc d'essai de sorts (opérateurs) : chaînes qui immobilisent, faille à pistons qui projette, arc en chaîne limité
 * à quatre bonds, grappin qui ramène, engrenages qui ne touchent que leur zone, commande refusée aux non-opérateurs.
 * Chaque test bâtit sa dalle loin des autres, chunks forcés le temps du test.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SpellLabGameTests {

    private static final int TIMEOUT = 400;
    private static final AtomicInteger AREAS = new AtomicInteger();

    /** Chaînes du portail : la cible prend le coup puis ne bouge plus jusqu'à la fin, puis est relâchée. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "spelllab")
    public static void chainPortalRootsTarget(GameTestHelper helper) {
        Area area = area(helper);
        Husk husk = area.dummy(0, 0);
        Vec3 anchor = husk.position();
        helper.startSequence()
                .thenWaitUntil(area::ready)
                .thenExecute(() -> SpellLab.cast(area.level, null, LabSpell.CHAIN_PORTAL, area.at(0, -6), 0, anchor, husk))
                .thenIdle(LabSpell.CHAIN_PORTAL.hitTick + 2)
                .thenExecute(() -> {
                    helper.assertTrue(husk.getHealth() < SpellLab.DUMMY_HEALTH, "pas de coup : " + husk.getHealth());
                    helper.assertTrue(SpellLab.held(husk), "cible non immobilisée");
                })
                .thenExecuteFor(20, () -> husk.setDeltaMovement(0.6, 0, 0.6))
                .thenExecute(() -> helper.assertTrue(husk.position().distanceTo(anchor) < 0.3,
                        "la cible a bougé : " + husk.position().distanceTo(anchor)))
                .thenIdle(LabSpell.CHAIN_RELEASE)
                .thenExecute(() -> helper.assertFalse(SpellLab.held(husk), "cible jamais relâchée"))
                .thenExecute(area::close)
                .thenSucceed();
    }

    /** Faille à pistons : la créature sur la ligne est projetée en l'air, celle à côté n'est pas touchée. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "spelllab")
    public static void pistonRiftLaunchesAlongLine(GameTestHelper helper) {
        Area area = area(helper);
        float d = LabSpell.PISTON_FIRST + 2 * LabSpell.PISTON_SPACING;
        Husk onLine = area.dummy(0, d);
        Husk aside = area.dummy(4, d);
        double startY = onLine.getY();
        AtomicInteger peak = new AtomicInteger();
        helper.startSequence()
                .thenWaitUntil(area::ready)
                .thenExecute(() -> SpellLab.cast(area.level, null, LabSpell.PISTON_RIFT, area.at(0, 0), 0, area.at(0, 0), null))
                .thenIdle(LabSpell.PISTON_RIFT.hitTick + 2 * LabSpell.PISTON_STEP + 1)
                .thenExecuteFor(6, () -> peak.set(Math.max(peak.get(), (int) ((onLine.getY() - startY) * 100))))
                .thenExecute(() -> {
                    helper.assertTrue(peak.get() > 50, "pas projetée : " + peak.get() / 100.0);
                    helper.assertTrue(onLine.getHealth() < SpellLab.DUMMY_HEALTH, "pas de coup");
                    helper.assertTrue(aside.getHealth() == SpellLab.DUMMY_HEALTH, "voisine touchée");
                })
                .thenExecute(area::close)
                .thenSucceed();
    }

    /** Arc en chaîne : quatre bonds au plus parmi cinq créatures proches. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "spelllab")
    public static void teslaChainHopsFourTargets(GameTestHelper helper) {
        Area area = area(helper);
        List<Husk> line = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            line.add(area.dummy(i * 3, 0));
        }
        // les bonds cherchent leurs cibles au lancer : attendre que le niveau voie les mannequins (chunks forcés)
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(area.level.getEntitiesOfClass(Husk.class,
                        new AABB(line.get(0).position(), line.get(4).position()).inflate(3)).size() == 5,
                        "mannequins pas encore visibles"))
                .thenExecute(() -> SpellLab.cast(area.level, null, LabSpell.TESLA_CHAIN, area.at(-4, 0), 0,
                        line.get(0).position(), line.get(0)))
                .thenIdle(LabSpell.TESLA_CHAIN.hitTick + LabSpell.TESLA_HOPS * LabSpell.TESLA_STEP + 2)
                .thenExecute(() -> {
                    int hit = 0;
                    for (Husk h : line) {
                        hit += h.getHealth() < SpellLab.DUMMY_HEALTH ? 1 : 0;
                    }
                    helper.assertTrue(hit == LabSpell.TESLA_HOPS, "bonds : " + hit);
                })
                .thenExecute(area::close)
                .thenSucceed();
    }

    /** Grappin : la cible est ramenée vers le lanceur. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "spelllab")
    public static void grapplePullsTargetBack(GameTestHelper helper) {
        Area area = area(helper);
        Husk husk = area.dummy(0, 9);
        Vec3 origin = area.at(0, 0);
        double before = husk.position().distanceTo(origin);
        helper.startSequence()
                .thenWaitUntil(area::ready)
                .thenExecute(() -> SpellLab.cast(area.level, null, LabSpell.GRAPPLE, origin, 0, husk.position(), husk))
                .thenIdle(LabSpell.GRAPPLE.hitTick + 6)
                .thenExecute(() -> helper.assertTrue(husk.position().distanceTo(origin) < before - 1.5,
                        "pas ramenée : " + before + " -> " + husk.position().distanceTo(origin)))
                .thenExecute(area::close)
                .thenSucceed();
    }

    /** Broyeur d'engrenages : dégâts et ralentissement dans la zone, rien au-dehors. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "spelllab")
    public static void gearGrinderHitsOnlyItsZone(GameTestHelper helper) {
        Area area = area(helper);
        Husk inside = area.dummy(1, 1);
        Husk outside = area.dummy(LabSpell.ZONE_RADIUS + 3, 0);
        helper.startSequence()
                .thenWaitUntil(area::ready)
                .thenExecute(() -> SpellLab.cast(area.level, null, LabSpell.GEAR_GRINDER, area.at(0, -5), 0, area.at(0, 0), null))
                .thenIdle(LabSpell.GEAR_GRINDER.hitTick + 22)
                .thenExecute(() -> {
                    helper.assertTrue(inside.getHealth() <= SpellLab.DUMMY_HEALTH - 2, "zone : " + inside.getHealth());
                    helper.assertTrue(inside.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "pas ralentie");
                    helper.assertTrue(outside.getHealth() == SpellLab.DUMMY_HEALTH, "hors zone touchée");
                })
                .thenExecute(area::close)
                .thenSucceed();
    }

    /** Identifiants uniques, effets préfixés, commande réservée aux opérateurs. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "spelllab")
    public static void spellIdsAndOperatorOnlyCommand(GameTestHelper helper) {
        Set<String> effects = new HashSet<>();
        for (LabSpell spell : LabSpell.values()) {
            helper.assertTrue(LabSpell.byId(spell.id()).orElseThrow() == spell, "id : " + spell.id());
            helper.assertTrue(effects.add(spell.effectId()), "effet en double : " + spell.effectId());
            helper.assertTrue(spell.effectId().startsWith(ArcadiaDungeon.MOD_ID + ":lab_"), spell.effectId());
            helper.assertTrue(spell.fxTicks > spell.hitTick, "coup après l'effet : " + spell.id());
            helper.assertTrue(spell.charge > 0 && spell.hitTick >= spell.charge, "coup avant la relâche : "
                    + spell.id());
        }
        helper.assertTrue(LabSpell.byId("nope").isEmpty(), "id inconnu accepté");
        helper.assertTrue(LabSpell.values().length >= 14, "trop peu de sorts");
        CommandNode<CommandSourceStack> node = helper.getLevel().getServer().getCommands().getDispatcher().getRoot()
                .getChild(ArcadiaDungeon.MOD_ID).getChild("spelltest");
        helper.assertTrue(node != null, "commande absente");
        CommandSourceStack source = helper.getLevel().getServer().createCommandSourceStack();
        helper.assertFalse(node.canUse(source.withPermission(0)), "commande ouverte à tous");
        helper.assertTrue(node.canUse(source.withPermission(SpellLabCommand.PERMISSION)), "opérateur refusé");
        helper.succeed();
    }

    // ---------------------------------------------------------------- dalle

    static Area area(GameTestHelper helper) {
        int n = AREAS.incrementAndGet();
        return new Area(helper.getLevel(), new BlockPos(3_000_000 + n * 64, 100, 3_000_000));
    }

    static final class Area {
        private static final int HALF = 14;
        final ServerLevel level;
        final BlockPos base;
        final List<Husk> husks = new ArrayList<>();

        Area(ServerLevel level, BlockPos base) {
            this.level = level;
            this.base = base;
            force(true);
            for (int x = -HALF; x <= HALF; x++) {
                for (int z = -HALF; z <= HALF; z++) {
                    level.setBlock(base.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
                    for (int y = 0; y < 6; y++) {
                        level.setBlock(base.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
        }

        Vec3 at(double x, double z) {
            return new Vec3(base.getX() + 0.5 + x, base.getY(), base.getZ() + 0.5 + z);
        }

        Husk dummy(double x, double z) {
            Husk husk = SpellLab.spawnDummy(level, at(x, z), 0);
            husks.add(husk);
            return husk;
        }

        /**
         * Lève une erreur tant qu'un mannequin n'est pas visible du niveau ou que son chunk n'est pas encore animé : le
         * chargement des chunks forcés est asynchrone, un sort lancé trop tôt pousserait un mannequin immobile.
         */
        void ready() {
            for (Husk husk : husks) {
                if (level.getEntity(husk.getUUID()) != husk || !level.isPositionEntityTicking(husk.blockPosition())) {
                    throw new net.minecraft.gametest.framework.GameTestAssertException("mannequins pas encore animés");
                }
            }
        }

        void close() {
            for (Husk husk : husks) {
                husk.discard();
            }
            force(false);
        }

        private void force(boolean forced) {
            for (int cx = (base.getX() - HALF) >> 4; cx <= (base.getX() + HALF) >> 4; cx++) {
                for (int cz = (base.getZ() - HALF) >> 4; cz <= (base.getZ() + HALF) >> 4; cz++) {
                    level.setChunkForced(cx, cz, forced);
                }
            }
        }
    }
}
