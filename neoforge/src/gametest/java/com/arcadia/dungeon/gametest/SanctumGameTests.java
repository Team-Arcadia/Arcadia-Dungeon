package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.PieceDefinition;
import com.arcadia.dungeon.core.kit.marker.Facing;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.marker.MarkerContext;
import com.arcadia.dungeon.marker.MarkerRuntime;
import com.arcadia.dungeon.world.InstanceMarkers;
import com.arcadia.dungeon.world.InstanceSlots;
import com.arcadia.dungeon.world.PreparedDungeon;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.LeverBlock;
import com.arcadia.dungeon.block.DungeonChestBlock;
import com.arcadia.dungeon.marker.ChestMarker;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Le kit « sanctum » et son donjon : chargés, proposés, assemblés, construits ; marqueurs justes dans le monde. */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SanctumGameTests {

    private static final ResourceLocation KIT = ArcadiaDungeon.id("sanctum");
    private static final int SEEDS = 12;
    private static final BlockPos FAR_AWAY = new BlockPos(1_000_000, 64, -1_000_000);

    private SanctumGameTests() {}

    /** Le kit est valide (un kit fautif est ignoré au chargement) et le donjon qui l'utilise est proposé. */
    @GameTest(template = "empty")
    public static void sanctumKitAndDungeonAreLoaded(GameTestHelper helper) {
        Kit kit = kit(helper);
        helper.assertTrue(kit.pieces().size() >= 20, "kit incomplet : " + kit.pieces().size() + " pièces");
        DungeonDefinition dungeon = ArcadiaDungeon.dungeons().get(KIT).orElse(null);
        helper.assertTrue(dungeon != null, "donjon sanctum absent");
        helper.assertTrue(dungeon.kit().equals(KIT.toString()), "le donjon sanctum n'utilise pas son kit");
        helper.assertTrue(ArcadiaDungeon.runs().dungeons().get(KIT).isPresent(), "donjon sanctum absent du hub");
        helper.assertTrue(ArcadiaDungeon.dungeons().get(ArcadiaDungeon.id("test")).isPresent(), "donjon test perdu");
        helper.succeed();
    }

    /** Chaque pièce, seule et dans les quatre rotations : structure à la taille du manifeste, marqueurs sur leurs blocs. */
    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void sanctumPiecesLoadWithValidMarkers(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Kit kit = kit(helper);
        int index = 0;
        int checked = 0;
        for (PieceDefinition piece : kit.pieces()) {
            StructureTemplate template = level.getStructureManager()
                    .get(ResourceLocation.parse(piece.structure())).orElse(null);
            helper.assertTrue(template != null, "structure absente : " + piece.structure());
            for (int rotation = 0; rotation < 4; rotation++) {
                Layout layout = new Layout(1, 0, List.of(new PlacedPiece(piece, rotation, Cell.ZERO, 0, -1)));
                PreparedDungeon dungeon = PreparedDungeon.prepare(level.getServer().getStructureManager(), layout);
                BlockPos origin = FAR_AWAY.offset(64 * index++, 0, -4096);
                dungeon.place(level, origin, 0);
                BoundingBox bounds = dungeon.pieceBounds(origin, 0);
                for (InstanceMarkers.Placed placed : InstanceMarkers.of(layout, origin).all()) {
                    checkMarker(helper, level, bounds, piece.id() + " r" + rotation + " " + placed.id(), placed);
                    checked++;
                }
            }
        }
        helper.assertTrue(checked > 4 * 40, "marqueurs vérifiés : " + checked);
        helper.succeed();
    }

    /** Plusieurs seeds : tout est relié à pied depuis le départ, rien ne donne sur le vide, les coffres sont là. */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void sanctumDungeonsAreWalkableAndSealed(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Kit kit = kit(helper);
        Set<Integer> rotations = new HashSet<>();
        for (long seed = 1; seed <= SEEDS; seed++) {
            Layout layout = DungeonAssembler.assemble(kit, seed);
            PreparedDungeon dungeon = PreparedDungeon.prepare(level.getServer().getStructureManager(), layout);
            BlockPos origin = FAR_AWAY.offset((int) seed * InstanceSlots.SPACING, 0, 0);
            for (int i = 0; i < dungeon.size(); i++) {
                dungeon.place(level, origin, i);
                rotations.add(layout.pieces().get(i).rotation());
            }
            DungeonGameTests.checkWalkable(helper, level, dungeon, origin);
            DungeonGameTests.checkSealed(helper, level, dungeon, origin);
            DungeonGameTests.checkChests(helper, level, layout, origin);
        }
        helper.assertTrue(rotations.size() == 4, "les quatre rotations n'ont pas toutes été testées");
        helper.succeed();
    }

    /** Les mécanismes d'un donjon avec caveau et salle des fosses démarrent : coffres remplis, leviers en place. */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void sanctumMechanismsStart(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Kit kit = kit(helper);
        Layout layout = null;
        for (long seed = 1; seed < 500 && layout == null; seed++) {
            Layout candidate = DungeonAssembler.assemble(kit, seed);
            Set<String> ids = new HashSet<>();
            candidate.pieces().forEach(p -> ids.add(p.definition().id()));
            if (ids.containsAll(List.of("vault", "pit_hall", "arrow_gallery"))) {
                layout = candidate;
            }
        }
        helper.assertTrue(layout != null, "aucune seed avec caveau, fosses et flèches");
        PreparedDungeon dungeon = PreparedDungeon.prepare(level.getServer().getStructureManager(), layout);
        BlockPos origin = FAR_AWAY.offset(0, 0, 4096);
        for (int i = 0; i < dungeon.size(); i++) {
            dungeon.place(level, origin, i);
        }
        List<InstanceMarkers.Placed> markers = InstanceMarkers.of(layout, origin).all();
        MarkerRuntime runtime = new MarkerRuntime(
                new MarkerContext(level, List.of(), layout.seed(), MarkerContext.WaveSink.NONE), markers);
        runtime.start();
        for (int tick = 0; tick < MarkerRuntime.SCAN * 4; tick++) {
            runtime.tick();
        }
        int chests = 0;
        for (InstanceMarkers.Placed placed : markers) {
            if (placed.type() == MarkerType.CHEST) {
                helper.assertTrue(level.getBlockState(placed.min()).getBlock() instanceof DungeonChestBlock,
                        "coffre non converti : " + placed.id());
                ChestMarker marker = runtime.chestAt(placed.min());
                helper.assertTrue(marker != null && marker.isFilled()
                        && !marker.rollItems(level, layout.seed(), null).isEmpty(), "coffre vide : " + placed.id());
                chests++;
            }
            if (placed.type() == MarkerType.LEVER) {
                helper.assertTrue(runtime.hasLeverAt(placed.min()), "levier non suivi : " + placed.id());
            }
        }
        helper.assertTrue(chests > 0, "aucun coffre");
        runtime.close();
        helper.succeed();
    }

    private static Kit kit(GameTestHelper helper) {
        Kit kit = ArcadiaDungeon.kits().get(KIT).orElse(null);
        helper.assertTrue(kit != null, "kit sanctum non chargé (invalide ?)");
        return kit;
    }

    private static void checkMarker(GameTestHelper helper, ServerLevel level, BoundingBox bounds, String where,
                                    InstanceMarkers.Placed placed) {
        helper.assertTrue(bounds.isInside(placed.min()) && bounds.isInside(placed.max()), where + " : hors de la pièce");
        BlockState state = level.getBlockState(placed.min());
        Facing facing = placed.marker().facing();
        switch (placed.type()) {
            case LEVER -> helper.assertTrue(state.getBlock() instanceof LeverBlock
                    && state.getValue(LeverBlock.FACING) == direction(facing), where + " : " + state);
            case CHEST -> helper.assertTrue(state.getBlock() instanceof ChestBlock
                    && state.getValue(ChestBlock.FACING) == direction(facing), where + " : " + state);
            case ARROW_TRAP -> {
                helper.assertTrue(state.getBlock() instanceof DispenserBlock
                        && state.getValue(DispenserBlock.FACING) == direction(facing), where + " : " + state);
                helper.assertTrue(level.getBlockState(placed.min().offset(facing.dx(), facing.dy(), facing.dz())).isAir(),
                        where + " : tire dans un mur");
            }
            case FIRE_JET -> helper.assertTrue(
                    level.getBlockState(placed.min().offset(facing.dx(), facing.dy(), facing.dz())).isAir(),
                    where + " : flammes dans un mur");
            // Noyau d'un piège : dans l'air, posé sur un sol (on peut le frapper).
            case TRAP -> helper.assertTrue(state.getCollisionShape(level, placed.min()).isEmpty()
                    && !level.getBlockState(placed.min().below()).isAir(), where + " : noyau mal placé " + state);
            case HIDDEN_DOOR, PIT -> {
                for (BlockPos pos : BlockPos.betweenClosed(placed.min(), placed.max())) {
                    helper.assertTrue(!level.getBlockState(pos).isAir(), where + " : bloc vide en " + pos.toShortString());
                }
            }
            case MOB_SPAWN, BOSS_SPAWN, REST_POINT, WAVE_TRIGGER -> helper.assertTrue(
                    DungeonGameTests.standable(level, placed.min()), where + " : on ne peut pas s'y tenir");
            default -> { }
        }
    }

    private static Direction direction(Facing facing) {
        return Direction.valueOf(facing.name());
    }
}
