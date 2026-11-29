package com.arcadia.dungeon.core.generation;

import com.arcadia.dungeon.core.TestKits;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.kit.Exit;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.PieceKind;
import com.arcadia.dungeon.core.kit.PieceRole;
import com.arcadia.dungeon.core.kit.marker.Marker;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DungeonAssemblerTest {

    private static final int SEEDS = 3000;

    private final Kit kit = TestKits.bundled();

    @Test
    void everySeedGivesAValidDungeon() {
        for (long seed = 0; seed < SEEDS; seed++) {
            assertValid(DungeonAssembler.assemble(kit, seed));
        }
    }

    @Test
    void extremeSeedsAreValid() {
        for (long seed : new long[] {Long.MIN_VALUE, -1L, Long.MAX_VALUE, Seeds.parse("arcadia")}) {
            assertValid(DungeonAssembler.assemble(kit, seed));
        }
    }

    @Test
    void sameSeedGivesTheSameDungeon() {
        for (long seed = 0; seed < 200; seed++) {
            assertEquals(DungeonAssembler.assemble(kit, seed).describe(),
                    DungeonAssembler.assemble(TestKits.bundled(), seed).describe());
        }
    }

    @Test
    void seedsGiveVariedDungeons() {
        Set<String> plans = new HashSet<>();
        boolean usesAnotherLevel = false;
        for (long seed = 0; seed < 500; seed++) {
            Layout layout = DungeonAssembler.assemble(kit, seed);
            plans.add(layout.describe());
            usesAnotherLevel |= layout.pieces().stream().anyMatch(p -> p.origin().y() != 0);
        }
        assertTrue(plans.size() > 490, "plans distincts : " + plans.size());
        assertTrue(usesAnotherLevel, "aucun donjon n'utilise les étages");
    }

    /** Si ce test échoue, l'assembleur ou le kit a changé : augmenter ALGORITHM_VERSION ou version. */
    @Test
    void goldenPlansDoNotDrift() {
        StringBuilder all = new StringBuilder();
        for (long seed = 1; seed <= 20; seed++) {
            all.append(DungeonAssembler.assemble(kit, seed).describe()).append('\n');
        }
        assertEquals(GOLDEN, Integer.toHexString(all.toString().hashCode()));
    }

    private static final String GOLDEN = "bdb19159";

    /**
     * Témoin des marqueurs : positions, zones, orientations et liens dans le repère du donjon. S'il
     * échoue, le kit ou la rotation des marqueurs a changé : augmenter la version du kit.
     */
    @Test
    void goldenMarkersDoNotDrift() {
        assertEquals(KIT_VERSION, kit.version(), "version du kit");
        StringBuilder all = new StringBuilder();
        for (long seed = 1; seed <= 20; seed++) {
            for (PlacedPiece piece : DungeonAssembler.assemble(kit, seed).pieces()) {
                for (Marker marker : piece.markers()) {
                    all.append(marker.id()).append(':').append(marker.type()).append(marker.min()).append(marker.max())
                            .append(marker.facing()).append(marker.links()).append(';');
                }
            }
            all.append('\n');
        }
        assertEquals(GOLDEN_MARKERS, Integer.toHexString(all.toString().hashCode()));
    }

    private static final int KIT_VERSION = 2;
    private static final String GOLDEN_MARKERS = "80d0b48f";

    @Test
    void impossibleLimitsFailLoudly() {
        // Le boss ne peut pas être à 20 portes du départ dans un seul étage de rayon 2.
        Kit impossible = new Kit(1, new GenerationSettings(23, 24, 20, 0, 0, 2), kit.pieces());
        assertThrows(GenerationException.class, () -> DungeonAssembler.assemble(impossible, 7));
    }

    private void assertValid(Layout layout) {
        String context = "seed " + layout.seed();
        GenerationSettings settings = kit.settings();
        List<PlacedPiece> pieces = layout.pieces();
        assertTrue(pieces.size() >= settings.minPieces() && pieces.size() <= settings.maxPieces(),
                context + " : " + pieces.size() + " pièces");

        Map<Cell, Integer> occupancy = new HashMap<>();
        Map<Exit, Integer> exits = new HashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        for (int i = 0; i < pieces.size(); i++) {
            PlacedPiece piece = pieces.get(i);
            counts.merge(piece.definition().id(), 1, Integer::sum);
            for (Cell cell : piece.footprint()) {
                assertTrue(occupancy.put(cell, i) == null, context + " : chevauchement en " + cell);
                assertTrue(cell.y() >= settings.minLevel() && cell.y() <= settings.maxLevel(), context);
                assertTrue(Math.abs(cell.x()) <= settings.maxRadius()
                        && Math.abs(cell.z()) <= settings.maxRadius(), context);
            }
            for (Exit exit : piece.worldExits()) {
                exits.put(exit, i);
            }
        }
        counts.forEach((id, count) -> {
            int max = kit.piece(id).maxCount();
            assertTrue(max == 0 || count <= max, context + " : trop de " + id);
        });

        // Toute porte donne sur la porte d'en face.
        Map<Integer, Set<Integer>> graph = new HashMap<>();
        exits.forEach((exit, owner) -> {
            Integer other = exits.get(new Exit(exit.side().opposite(), exit.cell().neighbor(exit.side())));
            assertNotNull(other, context + " : porte sans voisine " + exit);
            graph.computeIfAbsent(owner, k -> new HashSet<>()).add(other);
        });

        // Tout est relié, en arbre.
        Set<Integer> reached = new HashSet<>(Set.of(0));
        Deque<Integer> queue = new ArrayDeque<>(reached);
        while (!queue.isEmpty()) {
            for (int next : graph.get(queue.pop())) {
                if (reached.add(next)) {
                    queue.add(next);
                }
            }
        }
        assertEquals(pieces.size(), reached.size(), context + " : pièces inaccessibles");
        int links = graph.values().stream().mapToInt(Set::size).sum() / 2;
        assertEquals(pieces.size() - 1, links, context + " : le plan doit être un arbre");

        assertEquals(PieceKind.START, layout.start().definition().kind(), context);
        assertEquals(1, pieces.stream().filter(p -> p.definition().kind() == PieceKind.BOSS).count(), context);
        PlacedPiece boss = layout.boss();
        assertTrue(boss.depth() >= settings.minBossDepth(), context + " : boss à " + boss.depth());
        assertEquals(PieceKind.ANTECHAMBER, pieces.get(boss.parent()).definition().kind(), context);
        for (PlacedPiece piece : pieces) {
            if (piece.parent() >= 0 && piece.definition().role() == PieceRole.REST) {
                assertTrue(pieces.get(piece.parent()).definition().role() != PieceRole.REST,
                        context + " : deux salles de repos de suite");
            }
        }
    }
}
