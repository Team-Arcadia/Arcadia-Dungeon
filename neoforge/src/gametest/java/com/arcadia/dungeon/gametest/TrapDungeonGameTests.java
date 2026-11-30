package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.TrapDraw;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.PieceDefinition;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.arcadia.dungeon.core.trap.TrapPool;
import com.arcadia.dungeon.marker.ArcaneTrap;
import com.arcadia.dungeon.marker.MarkerContext;
import com.arcadia.dungeon.marker.MarkerRuntime;
import com.arcadia.dungeon.world.InstanceMarkers;
import com.arcadia.dungeon.world.InstanceSlots;
import com.arcadia.dungeon.world.PreparedDungeon;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Pièges tirés selon la seed dans les donjons générés (docs/PIEGES.md, {@link TrapDraw}) : chaque kit livré en pose
 * de valides sur plusieurs seeds, le même tirage pour la même seed, rien en salle de départ ou de boss, et le chemin
 * reste franchissable après que tous les pièges ont frappé.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TrapDungeonGameTests {

    private static final List<ResourceLocation> KITS = List.of(ArcadiaDungeon.id("sanctum"), ArcadiaDungeon.id("test"));
    private static final int SEEDS = 6;
    private static final BlockPos FAR_AWAY = new BlockPos(-1_000_000, 64, 1_500_000);

    private TrapDungeonGameTests() {}

    /** Chaque kit, plusieurs seeds : pièges valides, de leur famille, jamais au départ ni chez le boss. */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void everyKitPlacesValidGeneratedTraps(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        int slot = 0;
        for (ResourceLocation id : KITS) {
            Kit kit = kit(helper, id);
            Set<TrapKind> kinds = EnumSet.noneOf(TrapKind.class);
            for (long seed = 1; seed <= SEEDS; seed++) {
                Layout layout = DungeonAssembler.assemble(kit, seed);
                BlockPos origin = FAR_AWAY.offset(slot++ * InstanceSlots.SPACING, 0, 0);
                List<ArcaneTrap> traps = build(helper, level, layout, origin, kinds);
                helper.assertTrue(!traps.isEmpty() || id.getPath().equals("test"),
                        id + " seed " + seed + " : aucun piège posé");
            }
            helper.assertTrue(kinds.size() >= (id.getPath().equals("sanctum") ? 6 : 2),
                    id + " : trop peu de pièges différents " + kinds);
        }
        helper.succeed();
    }

    /** La même seed donne les mêmes pièges, dans le monde aussi. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void generatedTrapsAreDeterministic(GameTestHelper helper) {
        for (ResourceLocation id : KITS) {
            Kit kit = kit(helper, id);
            for (long seed = 1; seed <= 20; seed++) {
                Layout layout = DungeonAssembler.assemble(kit, seed);
                String a = describe(InstanceMarkers.of(layout, BlockPos.ZERO));
                String b = describe(InstanceMarkers.of(DungeonAssembler.assemble(kit, seed), BlockPos.ZERO));
                helper.assertTrue(a.equals(b), id + " seed " + seed + " : tirage différent");
            }
        }
        helper.succeed();
    }

    /** Tous les pièges frappent (télégraphe d'abord) ; ensuite le donjon est toujours relié à pied. */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void pathStaysWalkableAfterEveryTrapFires(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        int slot = 40;
        for (ResourceLocation id : KITS) {
            Kit kit = kit(helper, id);
            for (long seed = 2; seed <= 4; seed++) {
                Layout layout = DungeonAssembler.assemble(kit, seed);
                BlockPos origin = FAR_AWAY.offset(slot++ * InstanceSlots.SPACING, 0, 0);
                PreparedDungeon dungeon = PreparedDungeon.prepare(level.getServer().getStructureManager(), layout);
                for (int i = 0; i < dungeon.size(); i++) {
                    dungeon.place(level, origin, i);
                }
                List<InstanceMarkers.Placed> markers = InstanceMarkers.of(layout, origin).all();
                MarkerRuntime runtime = new MarkerRuntime(
                        new MarkerContext(level, List.of(), layout.seed(), MarkerContext.WaveSink.NONE), markers);
                runtime.start();
                for (InstanceMarkers.Placed placed : markers) {
                    if (placed.type() == MarkerType.TRAP) {
                        runtime.force(placed.room(), placed.id());
                    }
                }
                for (int tick = 0; tick < 200; tick++) {
                    runtime.tick();
                }
                for (ArcaneTrap trap : runtime.traps()) {
                    helper.assertTrue(trap.fired() > 0, id + " seed " + seed + " : un " + trap.kind().id() + " n'a pas frappé");
                    helper.assertTrue(trap.telegraphTicks() >= trap.kind().minTelegraph(),
                            id + " : télégraphe trop court pour " + trap.kind().id());
                }
                runtime.close();
                DungeonGameTests.checkWalkable(helper, level, dungeon, origin);
            }
        }
        helper.succeed();
    }

    private static List<ArcaneTrap> build(GameTestHelper helper, ServerLevel level, Layout layout, BlockPos origin,
                                          Set<TrapKind> kinds) {
        PreparedDungeon dungeon = PreparedDungeon.prepare(level.getServer().getStructureManager(), layout);
        for (int i = 0; i < dungeon.size(); i++) {
            dungeon.place(level, origin, i);
        }
        InstanceMarkers instance = InstanceMarkers.of(layout, origin);
        for (InstanceMarkers.Placed placed : instance.all()) {
            if (!placed.type().isTrap()) {
                continue;
            }
            PieceDefinition piece = layout.pieces().get(placed.room()).definition();
            helper.assertTrue(placed.room() != 0 && !TrapDraw.trapFree(piece.kind(), piece.role()),
                    "seed " + layout.seed() + " : piège " + placed.id() + " dans " + piece.id());
            if (placed.type() == MarkerType.TRAP) {
                TrapKind kind = TrapKind.parse(placed.marker().params().text("kind"));
                TrapPool pool = TrapPool.parse(placed.marker().params().text("pool"));
                helper.assertTrue(pool == TrapPool.NONE || pool.entries().stream().anyMatch(e -> e.kind() == kind),
                        piece.id() + " : " + kind + " hors de la famille " + pool.id());
                // Noyau dans l'air, sur un sol.
                helper.assertTrue(level.getBlockState(placed.min()).getCollisionShape(level, placed.min()).isEmpty()
                        && !level.getBlockState(placed.min().below()).isAir(), piece.id() + " : noyau mal placé");
            }
        }
        MarkerRuntime runtime = new MarkerRuntime(
                new MarkerContext(level, List.of(), layout.seed(), MarkerContext.WaveSink.NONE), instance.all());
        runtime.start();
        List<ArcaneTrap> traps = new ArrayList<>(runtime.traps());
        for (ArcaneTrap trap : traps) {
            helper.assertTrue(trap.core() != null, "noyau absent pour " + trap.kind().id());
            kinds.add(trap.kind());
        }
        runtime.close();
        return traps;
    }

    private static String describe(InstanceMarkers markers) {
        StringBuilder out = new StringBuilder();
        for (InstanceMarkers.Placed placed : markers.all()) {
            if (placed.type() == MarkerType.TRAP) {
                out.append(placed.room()).append(placed.id()).append('=')
                        .append(placed.marker().params().text("kind")).append(';');
            }
        }
        return out.toString();
    }

    private static Kit kit(GameTestHelper helper, ResourceLocation id) {
        Kit kit = ArcadiaDungeon.kits().get(id).orElse(null);
        helper.assertTrue(kit != null, "kit " + id + " non chargé (invalide ?)");
        return kit;
    }
}
