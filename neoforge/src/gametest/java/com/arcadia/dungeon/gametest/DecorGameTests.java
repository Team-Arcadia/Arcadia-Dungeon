package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.kit.marker.Facing;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerParser;
import com.arcadia.dungeon.marker.DecorSync;
import com.arcadia.dungeon.marker.MarkerContext;
import com.arcadia.dungeon.marker.MarkerRuntime;
import com.arcadia.dungeon.net.DecorState;
import com.arcadia.dungeon.world.InstanceMarkers;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * Décors en volume (marqueurs {@code decor}) : tournés avec leur pièce puis listés pour les clients, liste bornée et
 * envoyée par morceaux, aucun mécanisme serveur pour eux ; donjons sans {@code atmosphere} inchangés. Espace
 * {@code arcadia_dungeon_peaks} ({@code -Pgametests=peaks}).
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_peaks")
@PrefixGameTestTemplate(false)
public final class DecorGameTests {

    private static final String MARKERS = "["
            + "{ \"id\": \"chaine\", \"type\": \"decor\", \"pos\": [2, 12, 3], \"params\": { \"kind\": \"chain\","
            + " \"length\": 7, \"variant\": 1 } },"
            + "{ \"id\": \"banniere\", \"type\": \"decor\", \"pos\": [5, 11, 1], \"facing\": \"south\","
            + " \"params\": { \"kind\": \"banner\", \"length\": 6, \"scale\": 1.5, \"variant\": 3 } },"
            + "{ \"id\": \"filon\", \"type\": \"decor\", \"box\": { \"min\": [1, 4, 1], \"max\": [1, 7, 6] },"
            + " \"facing\": \"east\", \"params\": { \"kind\": \"vein\" } },"
            + "{ \"id\": \"braises\", \"type\": \"decor\", \"box\": { \"min\": [6, 4, 6], \"max\": [9, 6, 9] },"
            + " \"params\": { \"kind\": \"embers\" } }"
            + "]";

    private DecorGameTests() {}

    private static List<InstanceMarkers.Placed> placed(int quarterTurns) {
        List<Marker> markers = MarkerParser.parse(JsonParser.parseString(MARKERS), "decor_test");
        List<InstanceMarkers.Placed> out = new ArrayList<>();
        for (Marker m : markers) {
            out.add(InstanceMarkers.Placed.of(0, m.rotate(16, 16, quarterTurns)));
        }
        return out;
    }

    private static int facing(Facing f) {
        return f == Facing.NORTH ? 0 : f == Facing.EAST ? 1 : f == Facing.WEST ? 3 : 2;
    }

    /** Les décors suivent la rotation de leur pièce (position, zone et côté visible) et gardent leurs réglages. */
    @GameTest(template = "empty", batch = "peaks")
    public static void decorsTurnWithTheirPiece(GameTestHelper helper) {
        for (int turn = 0; turn < 4; turn++) {
            List<InstanceMarkers.Placed> placed = placed(turn);
            List<DecorState.Decor> decors = DecorSync.decors(placed);
            helper.assertTrue(decors.size() == 4, "quatre décors attendus, " + decors.size());
            for (int k = 0; k < 4; k++) {
                Marker m = placed.get(k).marker();
                DecorState.Decor d = decors.get(k);
                helper.assertTrue(d.x0() == m.min().x() && d.y0() == m.min().y() && d.z0() == m.min().z()
                        && d.x1() == m.max().x() && d.z1() == m.max().z(), "position tournée : " + m.id());
                if (m.facing() != null) {
                    helper.assertTrue(d.facing() == facing(m.facing()), "côté tourné : " + m.id());
                }
            }
            DecorState.Decor banner = decors.get(1);
            helper.assertTrue(banner.kind() == 1 && banner.length() == 6 && banner.variant() == 3
                    && Math.abs(banner.scale() - 1.5f) < 1e-4, "réglages de la bannière");
            helper.assertTrue(decors.get(0).variant() == 1 && decors.get(0).length() == 7, "réglages de la chaîne");
        }
        // un quart de tour : le sud devient l'ouest (sens des aiguilles d'une montre vu de dessus)
        helper.assertTrue(DecorSync.decors(placed(1)).get(1).facing() == facing(Facing.SOUTH.rotate(1)),
                "bannière tournée d'un quart");
        helper.assertFalse(DecorSync.decors(placed(0)).get(1).x0() == DecorSync.decors(placed(1)).get(1).x0()
                && DecorSync.decors(placed(0)).get(1).z0() == DecorSync.decors(placed(1)).get(1).z0(),
                "la bannière a bougé avec la pièce");
        helper.succeed();
    }

    /** Liste bornée, envoyée par morceaux bornés (envoi réel vérifié par l'auto-test {@code decor}). */
    @GameTest(template = "empty", batch = "peaks")
    public static void decorListIsBoundedAndSentInParts(GameTestHelper helper) {
        List<InstanceMarkers.Placed> many = new ArrayList<>();
        List<InstanceMarkers.Placed> one = placed(0);
        for (int k = 0; k < 3000; k++) {
            many.add(one.get(k % one.size()));
        }
        List<DecorState.Decor> decors = DecorSync.decors(many);
        helper.assertTrue(decors.size() == DecorState.MAX_TOTAL, "liste non bornée : " + decors.size());
        helper.assertTrue(DecorSync.parts(decors.size()) == DecorState.MAX_TOTAL / DecorState.MAX_PART,
                "morceaux : " + DecorSync.parts(decors.size()));
        helper.assertTrue(DecorSync.parts(0) == 1 && DecorSync.parts(4) == 1 && DecorSync.parts(129) == 2,
                "morceaux des petites listes");
        helper.succeed();
    }

    /** Un décor n'est qu'une liste : le serveur ne crée aucun mécanisme pour lui. */
    @GameTest(template = "empty", batch = "peaks")
    public static void decorsCreateNoServerMechanism(GameTestHelper helper) {
        MarkerRuntime runtime = new MarkerRuntime(new MarkerContext(helper.getLevel(), new ArrayList<>(), 1L,
                MarkerContext.WaveSink.NONE), placed(0));
        runtime.start();
        helper.assertTrue(runtime.size() == 0, "mécanismes créés : " + runtime.size());
        runtime.tick();
        runtime.close();
        helper.succeed();
    }

    /** Les donjons livrés sans bloc {@code atmosphere} gardent le rendu habituel. */
    @GameTest(template = "empty", batch = "peaks")
    public static void dungeonsWithoutAtmosphereAreUnchanged(GameTestHelper helper) {
        for (String id : List.of("arcadia_dungeon:sanctum", "arcadia_dungeon:test")) {
            DungeonDefinition d = ArcadiaDungeon.dungeons().get(id).orElse(null);
            helper.assertTrue(d != null, "donjon absent : " + id);
            helper.assertTrue(d.atmosphere().isNone(), "atmosphère inattendue : " + id);
        }
        helper.succeed();
    }
}
