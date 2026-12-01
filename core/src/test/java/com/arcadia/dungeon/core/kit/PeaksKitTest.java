package com.arcadia.dungeon.core.kit;

import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le kit à actes « peaks » (tools/kit/generate_peaks_kit.py) : pour chaque seed, le plan s'assemble, les cinq actes se
 * suivent dans l'ordre sur le chemin du boss avec leur pièce signature, on se repose avant le capitaine et avant le
 * boss, on monte, chaque cul-de-sac récompense, aucun raccord interdit, pas deux variantes de suite sans y être
 * forcé ; sur l'ensemble, toutes les pièces servent et les fragments 1 à 5 sont toujours là.
 */
class PeaksKitTest {

    private static final int SEEDS = 400;

    private static Kit kit() throws IOException {
        Path file = Path.of(System.getProperty("arcadia.testData"), "dungeon_kit", "peaks.json");
        return KitParser.parse(Files.readString(file));
    }

    @Test
    void everySeedFollowsTheActs() throws IOException {
        Kit kit = kit();
        ActRules rules = kit.acts();
        assertEquals(5, rules.acts().size());
        Set<String> used = new HashSet<>();
        for (long seed = 0; seed < SEEDS; seed++) {
            String where = "seed " + seed;
            Layout layout = DungeonAssembler.assemble(kit, seed);
            List<PlacedPiece> pieces = layout.pieces();
            assertTrue(pieces.size() >= kit.settings().minPieces() && pieces.size() <= kit.settings().maxPieces(),
                    where + " : " + pieces.size() + " pièces");
            List<Integer> path = path(layout);
            assertEquals(0, (int) path.getFirst(), where + " : le chemin part du départ");

            // Actes dans l'ordre, tous présents, chacun avec sa signature.
            int previous = 0;
            Set<Integer> seen = new HashSet<>();
            for (int index : path) {
                int act = layout.actOf(index);
                assertTrue(act >= previous, where + " : acte " + act + " après l'acte " + previous);
                previous = act;
                seen.add(act);
            }
            assertEquals(5, seen.size(), where + " : actes présents " + seen);
            for (int a = 0; a < 5; a++) {
                final int act = a;
                assertTrue(path.stream().anyMatch(i -> layout.actOf(i) == act
                                && pieces.get(i).definition().act().slot().equals(ActInfo.SIGNATURE)),
                        where + " : acte " + a + " sans signature sur le chemin");
            }

            // Repos avant le boss et avant le capitaine.
            int bossIndex = path.getLast();
            assertEquals(PieceRole.REST, pieces.get(path.get(path.size() - 2)).definition().role(), where);
            for (int k = 1; k < path.size(); k++) {
                if (pieces.get(path.get(k)).definition().id().equals("captain_hall")) {
                    assertEquals(PieceRole.REST, pieces.get(path.get(k - 1)).definition().role(),
                            where + " : pas de repos avant le capitaine");
                }
            }

            // Montée.
            PlacedPiece start = layout.start();
            assertTrue(layout.boss().origin().y() >= start.origin().y() + 5, where + " : le boss n'est pas assez haut");
            int lastLevel = start.origin().y();
            int lastAct = 0;
            for (int k = 1; k < path.size(); k++) {
                int act = layout.actOf(path.get(k));
                if (act != lastAct) {
                    int level = entryLevel(pieces.get(path.get(k)), pieces.get(path.get(k - 1)));
                    assertTrue(level >= lastLevel, where + " : l'acte " + act + " entre au niveau " + level
                            + ", sous l'acte précédent (" + lastLevel + ")");
                    lastLevel = level;
                    lastAct = act;
                }
            }

            // Culs-de-sac récompensés, raccords permis.
            Set<Integer> parents = new HashSet<>();
            pieces.forEach(p -> parents.add(p.parent()));
            for (int i = 0; i < pieces.size(); i++) {
                PieceDefinition def = pieces.get(i).definition();
                if (!parents.contains(i) && i != bossIndex) {
                    // Un fragment seul ne compte pas : il ne récompense qu'une fois par joueur.
                    assertTrue(def.hasMarker(MarkerType.CHEST),
                            where + " : cul-de-sac " + def.id() + " sans coffre");
                }
                int parent = pieces.get(i).parent();
                if (parent >= 0) {
                    String from = pieces.get(parent).definition().act().style();
                    assertTrue(!rules.forbidden(from, def.act().style()),
                            where + " : raccord interdit " + from + " -> " + def.act().style());
                }
            }

            // Pas deux variantes d'une même pièce à la suite, sauf si l'étape n'offrait rien d'autre.
            for (int k = 1; k < path.size(); k++) {
                PieceDefinition a = pieces.get(path.get(k - 1)).definition();
                PieceDefinition b = pieces.get(path.get(k)).definition();
                if (a.group().equals(b.group())) {
                    assertTrue(forced(kit, layout, path.get(k), a, b),
                            where + " : " + a.id() + " puis " + b.id() + " sans y être forcé");
                }
            }

            // Fragments 1 à 5 toujours présents.
            Set<String> fragments = new HashSet<>();
            for (PlacedPiece piece : pieces) {
                for (Marker marker : piece.definition().markers()) {
                    if (marker.type() == MarkerType.FRAGMENT) {
                        fragments.add(marker.params().text("fragment"));
                    }
                }
                used.add(piece.definition().id());
            }
            for (int n = 1; n <= 5; n++) {
                assertTrue(fragments.contains("arcadia_dungeon:peaks_fragment_" + n), where + " : fragment " + n);
            }
        }
        Set<String> all = new HashSet<>();
        kit.pieces().forEach(piece -> all.add(piece.id()));
        all.removeAll(used);
        assertTrue(all.isEmpty(), "pièces jamais tirées en " + SEEDS + " seeds : " + all);
    }

    @Test
    void sameSeedSameDungeon() throws IOException {
        Kit kit = kit();
        for (long seed = 0; seed < SEEDS; seed++) {
            assertEquals(DungeonAssembler.assemble(kit, seed).describe(), DungeonAssembler.assemble(kit(), seed).describe(),
                    "seed " + seed);
        }
    }

    /** Index des pièces du départ au boss, en remontant les parents. */
    private static List<Integer> path(Layout layout) {
        int boss = layout.pieces().indexOf(layout.boss());
        List<Integer> path = new ArrayList<>();
        for (int i = boss; i >= 0; i = layout.pieces().get(i).parent()) {
            path.add(i);
        }
        Collections.reverse(path);
        return path;
    }

    /** Niveau (y en cellules) de la porte par laquelle on entre dans {@code piece} depuis {@code parent}. */
    private static int entryLevel(PlacedPiece piece, PlacedPiece parent) {
        List<Cell> parentCells = parent.footprint();
        for (var exit : piece.worldExits()) {
            if (parentCells.contains(exit.cell().neighbor(exit.side()))) {
                return exit.cell().y();
            }
        }
        throw new AssertionError(piece.definition().id() + " n'est pas relié à " + parent.definition().id());
    }

    /** Vrai si toutes les autres pièces de l'étape étaient des reprises, interdites ou épuisées à ce moment. */
    private static boolean forced(Kit kit, Layout layout, int index, PieceDefinition a, PieceDefinition b) {
        for (PieceDefinition c : kit.pieces()) {
            if (!c.act().act().equals(b.act().act()) || !c.act().slot().equals(b.act().slot())) {
                continue;
            }
            boolean repeat = c.group().equals(a.group())
                    || (a.role() == PieceRole.TRAP && c.role() == PieceRole.TRAP)
                    || (a.role() == PieceRole.REST && c.role() == PieceRole.REST);
            boolean forbidden = kit.acts().forbidden(a.act().style(), c.act().style());
            long placed = layout.pieces().subList(0, index).stream()
                    .filter(p -> p.definition().id().equals(c.id())).count();
            boolean exhausted = c.maxCount() > 0 && placed >= c.maxCount();
            if (!repeat && !forbidden && !exhausted) {
                return false;
            }
        }
        return true;
    }
}
