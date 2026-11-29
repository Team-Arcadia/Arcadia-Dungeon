package com.arcadia.dungeon.core.kit;

import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le kit « sanctum » (tools/kit/generate_sanctum_kit.py) se lit, s'assemble pour toute seed et sert toutes ses pièces. */
class SanctumKitTest {

    private static final int SEEDS = 1000;

    private static Kit kit() throws IOException {
        Path file = Path.of(System.getProperty("arcadia.testData"), "dungeon_kit", "sanctum.json");
        return KitParser.parse(Files.readString(file));
    }

    @Test
    void everySeedAssemblesWithTheBossBehindTheAntechamber() throws IOException {
        Kit kit = kit();
        Set<String> used = new HashSet<>();
        for (long seed = 0; seed < SEEDS; seed++) {
            Layout layout = DungeonAssembler.assemble(kit, seed);
            int size = layout.pieces().size();
            assertTrue(size >= kit.settings().minPieces() && size <= kit.settings().maxPieces(), "seed " + seed);
            PlacedPiece boss = layout.boss();
            assertTrue(boss.depth() >= kit.settings().minBossDepth(), "seed " + seed + " : boss trop près");
            assertEquals(PieceKind.ANTECHAMBER, layout.pieces().get(boss.parent()).definition().kind(), "seed " + seed);
            layout.pieces().forEach(piece -> used.add(piece.definition().id()));
        }
        Set<String> all = new HashSet<>();
        kit.pieces().forEach(piece -> all.add(piece.id()));
        all.removeAll(used);
        assertTrue(all.isEmpty(), "pièces jamais tirées en " + SEEDS + " seeds : " + all);
    }

    @Test
    void sameSeedSameDungeon() throws IOException {
        for (long seed = 0; seed < 100; seed++) {
            assertEquals(DungeonAssembler.assemble(kit(), seed).describe(), DungeonAssembler.assemble(kit(), seed).describe());
        }
    }

    @Test
    void piecesCarryTypedMarkers() throws IOException {
        Kit kit = kit();
        assertTrue(kit.pieces().stream().anyMatch(p -> p.hasMarker(MarkerType.HIDDEN_DOOR) && p.hasMarker(MarkerType.LEVER)));
        assertTrue(kit.pieces().stream().anyMatch(p -> p.hasMarker(MarkerType.BOSS_SPAWN) && p.kind() == PieceKind.BOSS));
        for (MarkerType type : new MarkerType[] {MarkerType.MOB_SPAWN, MarkerType.CHEST, MarkerType.REST_POINT,
                MarkerType.ARROW_TRAP, MarkerType.SPIKE_TRAP, MarkerType.FIRE_JET, MarkerType.PIT,
                MarkerType.TRIGGER_ZONE, MarkerType.WAVE_TRIGGER}) {
            assertTrue(kit.pieces().stream().anyMatch(p -> p.hasMarker(type)), "aucun marqueur " + type.id());
        }
    }
}
