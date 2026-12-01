package com.arcadia.dungeon.core.generation;

import com.arcadia.dungeon.core.TestKits;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.KitParser;
import com.arcadia.dungeon.core.kit.PieceDefinition;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.core.kit.marker.MarkerValidator;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.arcadia.dungeon.core.trap.TrapPool;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tirage des pièges selon la seed ({@link TrapDraw}), sur tous les kits livrés. */
class TrapDrawTest {

    private static final int SEEDS = 400;

    private static List<Kit> kits() throws IOException {
        Path sanctum = Path.of(System.getProperty("arcadia.testData"), "dungeon_kit", "sanctum.json");
        return List.of(TestKits.bundled(), KitParser.parse(Files.readString(sanctum)));
    }

    @Test
    void everyKitDrawsValidCustomTrapsOnManySeeds() throws IOException {
        for (Kit kit : kits()) {
            Set<TrapKind> seen = EnumSet.noneOf(TrapKind.class);
            for (long seed = 0; seed < SEEDS; seed++) {
                Layout layout = DungeonAssembler.assemble(kit, seed);
                for (int room = 0; room < layout.pieces().size(); room++) {
                    PlacedPiece piece = layout.pieces().get(room);
                    PieceDefinition def = piece.definition();
                    List<Marker> local = TrapDraw.draw(def.markers(), seed, room, piece.depth(),
                            TrapDraw.trapFree(def.kind(), def.role()));
                    List<String> problems = MarkerValidator.problems(def.id(), local,
                            def.widthBlocks(), def.heightBlocks(), def.depthBlocks());
                    assertTrue(problems.isEmpty(), "seed " + seed + " " + def.id() + " : " + problems);
                    for (Marker marker : local) {
                        if (marker.type() == MarkerType.TRAP) {
                            TrapKind kind = TrapKind.parse(marker.params().text("kind"));
                            TrapPool pool = TrapPool.parse(marker.params().text("pool"));
                            assertTrue(pool == TrapPool.NONE
                                    || pool.entries().stream().anyMatch(e -> e.kind() == kind),
                                    def.id() + " : " + kind + " hors de la famille " + pool);
                            seen.add(kind);
                        }
                    }
                }
            }
            assertFalse(seen.isEmpty(), "aucun piège du mod tiré");
            // Le kit sanctum offre toutes les familles : les dix pièges doivent sortir (l'éboulement est propre aux Cimes).
            if (kit.pieces().stream().anyMatch(p -> p.id().equals("pit_hall"))) {
                assertEquals(EnumSet.complementOf(EnumSet.of(TrapKind.ROCKFALL)), seen, "pièges tirés dans le sanctum");
            } else {
                assertTrue(seen.size() >= 6, "pièges tirés dans le kit de test : " + seen);
            }
        }
    }

    @Test
    void sameSeedSameTraps() throws IOException {
        for (Kit kit : kits()) {
            for (long seed = 0; seed < 100; seed++) {
                assertEquals(describe(DungeonAssembler.assemble(kit, seed)),
                        describe(DungeonAssembler.assemble(kit, seed)), "seed " + seed);
            }
        }
    }

    @Test
    void seedsVaryTheTraps() throws IOException {
        for (Kit kit : kits()) {
            Set<String> all = new java.util.HashSet<>();
            for (long seed = 0; seed < 100; seed++) {
                all.add(describe(DungeonAssembler.assemble(kit, seed)));
            }
            assertTrue(all.size() > 90, "tirages distincts : " + all.size());
        }
    }

    @Test
    void neverInStartBossOrRestRooms() throws IOException {
        for (Kit kit : kits()) {
            for (long seed = 0; seed < SEEDS; seed++) {
                Layout layout = DungeonAssembler.assemble(kit, seed);
                for (int room = 0; room < layout.pieces().size(); room++) {
                    PieceDefinition def = layout.pieces().get(room).definition();
                    if (TrapDraw.trapFree(def.kind(), def.role()) || room == 0) {
                        assertTrue(TrapDraw.markers(layout, room).stream().noneMatch(m -> m.type().isTrap()),
                                "seed " + seed + " : piège dans " + def.id());
                    }
                }
            }
        }
    }

    @Test
    void freePiecesLoseEveryTrapAndTheirLinks() {
        Kit kit = TestKits.bundled();
        List<Marker> markers = kit.piece("trap_room").markers();
        assertTrue(TrapDraw.draw(markers, 1, 3, 2, true).stream().noneMatch(m -> m.type().isTrap()));
    }

    @Test
    void densityRisesWithDepth() throws IOException {
        Kit kit = TestKits.bundled();
        Marker slot = kit.piece("pillar_room").markers().stream()
                .filter(m -> m.id().equals("floor_trap")).findFirst().orElseThrow();
        int shallow = 0;
        int deep = 0;
        for (long seed = 0; seed < 4000; seed++) {
            shallow += kept(slot, seed, 1);
            deep += kept(slot, seed, 8);
        }
        assertTrue(deep > shallow * 1.5, "profondeur 1 : " + shallow + ", profondeur 8 : " + deep);
        assertEquals(0.3 + 8 * TrapDraw.CHANCE_PER_DEPTH, TrapDraw.chanceAt(0.3, 8), 1e-9);
        assertEquals(1, TrapDraw.chanceAt(0.9, 30), 1e-9);
    }

    private static int kept(Marker slot, long seed, int depth) {
        return TrapDraw.draw(List.of(slot), seed, 4, depth, false).isEmpty() ? 0 : 1;
    }

    private static String describe(Layout layout) {
        StringBuilder out = new StringBuilder();
        for (int room = 0; room < layout.pieces().size(); room++) {
            for (Marker marker : TrapDraw.markers(layout, room)) {
                if (marker.type() == MarkerType.TRAP) {
                    out.append(room).append(marker.id()).append('=').append(marker.params().text("kind")).append(';');
                }
            }
        }
        return out.toString();
    }
}
