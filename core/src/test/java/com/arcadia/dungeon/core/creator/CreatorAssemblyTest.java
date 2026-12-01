package com.arcadia.dungeon.core.creator;

import com.arcadia.dungeon.core.TestKits;
import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.generation.GenerationException;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.PieceKind;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Créateur : plan par seed identique au vrai assembleur, limites et pièces imposées, assemblage manuel. */
class CreatorAssemblyTest {

    private static final Kit KIT = TestKits.bundled();

    @Test
    void seedWithoutSettingsIsTheRealGeneration() {
        for (long seed = 0; seed < 40; seed++) {
            Layout expected = DungeonAssembler.assemble(KIT, seed);
            Layout actual = CreatorAssembly.layout(KIT, CreatorSpec.of("k", seed), 999);
            assertEquals(expected.describe(), actual.describe(), "seed " + seed);
        }
    }

    @Test
    void randomModeUsesTheRunSeed() {
        CreatorSpec spec = new CreatorSpec("k", CreatorSpec.Mode.RANDOM, 1, 0, 0, 0, "", "", List.of());
        assertEquals(DungeonAssembler.assemble(KIT, 77).describe(), CreatorAssembly.layout(KIT, spec, 77).describe());
    }

    @Test
    void limitsAndImposedBossAreKept() {
        String boss = KIT.pieces().stream().filter(p -> p.kind() == PieceKind.BOSS).reduce((a, b) -> b)
                .orElseThrow().id();
        CreatorSpec spec = new CreatorSpec("k", CreatorSpec.Mode.SEED, 5, 6, 12, 3, "", boss, List.of());
        Layout layout = CreatorAssembly.layout(KIT, spec, 0);
        assertTrue(layout.pieces().size() >= 6 && layout.pieces().size() <= 12, "pièces : " + layout.pieces().size());
        assertEquals(boss, layout.boss().definition().id());
        assertTrue(layout.boss().depth() >= 3);
    }

    @Test
    void badSettingsAreRefused() {
        CreatorSpec spec = new CreatorSpec("k", CreatorSpec.Mode.SEED, 5, 9, 4, 3, "", "", List.of());
        assertThrows(GenerationException.class, () -> CreatorAssembly.layout(KIT, spec, 0));
        CreatorSpec unknown = new CreatorSpec("k", CreatorSpec.Mode.SEED, 5, 0, 0, 0, "nope", "", List.of());
        assertFalse(unknown.problems(KIT).isEmpty());
    }

    @Test
    void manualAssemblyFollowsCandidatesToTheBoss() {
        CreatorSpec spec = manualToBoss();
        Layout layout = CreatorAssembly.layout(KIT, spec, 0);
        assertEquals(PieceKind.START, layout.start().definition().kind());
        assertEquals(PieceKind.ANTECHAMBER, layout.pieces().get(layout.boss().parent()).definition().kind());
        // Toutes les portes sont fermées : chaque sortie donne sur une pièce.
        for (PlacedPiece piece : layout.pieces()) {
            piece.worldExits().forEach(exit -> assertTrue(layout.pieces().stream().anyMatch(other ->
                    other.footprint().contains(exit.cell().neighbor(exit.side()))), "porte ouverte"));
        }
        assertEquals(layout.describe(), CreatorAssembly.layout(KIT, spec, 0).describe(), "déterministe");
    }

    @Test
    void manualAssemblyRefusesBadSteps() {
        CreatorSpec base = manualToBoss();
        List<CreatorSpec.Step> steps = new ArrayList<>(base.steps());
        CreatorSpec.Step first = steps.getFirst();
        // même porte prise deux fois
        steps.add(1, first);
        assertThrows(GenerationException.class, () -> CreatorAssembly.layout(KIT, base.withSteps(steps), 0));
        // pièce inconnue
        List<CreatorSpec.Step> unknown = List.of(new CreatorSpec.Step(0, first.exit(), "nope", 0, 0));
        assertThrows(GenerationException.class, () -> CreatorAssembly.layout(KIT, base.withSteps(unknown), 0));
        // sans boss
        assertThrows(GenerationException.class, () -> CreatorAssembly.layout(KIT, base.withSteps(List.of()), 0));
    }

    @Test
    void savedDungeonRoundTrips() {
        CreatedDungeon dungeon = new CreatedDungeon(CreatedDungeon.idFor("Crypte d'été"), "Crypte d'été",
                "arcadia_dungeon:test", manualToBoss());
        assertEquals("arcadia_dungeon:created/crypte_d_ete", dungeon.id());
        assertEquals(dungeon, CreatedDungeon.fromJson(dungeon.toJson()));
        assertTrue(CreatedDungeon.nameProblem("   ") != null);
        assertTrue(CreatedDungeon.nameProblem("Bon nom") == null);
    }

    /**
     * Assemblage manuel construit comme le ferait un joueur : à chaque pas, la première porte ouverte reçoit le premier
     * candidat, en préférant l'antichambre puis le boss dès qu'ils sont permis.
     */
    static CreatorSpec manualToBoss() {
        CreatorSpec spec = new CreatorSpec("k", CreatorSpec.Mode.MANUAL, 3, 0, 0, 0, "", "", List.of());
        for (int guard = 0; guard < 20; guard++) {
            ManualAssembler.State state = ManualAssembler.replay(KIT, spec);
            assertTrue(state.problem().isEmpty(), state.problem());
            if (state.bossPlaced()) {
                return spec;
            }
            ManualAssembler.Door door = null;
            ManualAssembler.Candidate chosen = null;
            for (ManualAssembler.Door d : state.doors()) {
                for (ManualAssembler.Candidate c : ManualAssembler.candidates(KIT, state, d, "")) {
                    PieceKind kind = KIT.piece(c.piece()).kind();
                    int rank = kind == PieceKind.BOSS ? 0 : kind == PieceKind.ANTECHAMBER ? 1
                            : kind == PieceKind.DEAD_END ? 3 : 2;
                    int best = chosen == null ? 9 : rankOf(chosen);
                    if (rank < best) {
                        chosen = c;
                        door = d;
                    }
                }
            }
            assertTrue(chosen != null, "aucun candidat");
            List<CreatorSpec.Step> steps = new ArrayList<>(spec.steps());
            steps.add(new CreatorSpec.Step(door.piece(), door.exit(), chosen.piece(), chosen.rotation(), chosen.entry()));
            spec = spec.withSteps(steps);
        }
        throw new AssertionError("boss jamais atteint");
    }

    private static int rankOf(ManualAssembler.Candidate c) {
        PieceKind kind = KIT.piece(c.piece()).kind();
        return kind == PieceKind.BOSS ? 0 : kind == PieceKind.ANTECHAMBER ? 1 : kind == PieceKind.DEAD_END ? 3 : 2;
    }
}
