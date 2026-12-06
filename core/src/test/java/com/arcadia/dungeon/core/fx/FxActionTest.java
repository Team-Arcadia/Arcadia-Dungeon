package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.json.DataException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FxActionTest {

    static final String FULL = """
            {"schema_version": 1, "label": "Coup", "length": 30,
             "anims": [{"t": 0, "state": "attack_1"}],
             "effects": [{"t": 10, "fx": "rune_burst", "at": "hit", "hit": 0}],
             "sounds": [{"t": 10, "sound": "arcadia_dungeon:skill.bolt", "volume": 0.8, "pitch": 1.2}],
             "announces": [{"t": 0, "fx": "magic_circle", "hit": 0}],
             "hits": [{"t": 10, "form": "circle", "range": 3, "offset": 2, "amount": 6, "knock": 0.5},
                      {"t": 20, "form": "projectile", "range": 12, "width": 0.5, "speed": 1.5, "scale": "attack"}],
             "binds": [{"hook": "enemy:arcadia_dungeon:soldier@strike", "mode": "replace"},
                       {"hook": "skill:bolt"}]}
            """;

    static byte[] b(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void readsAndWritesBack() {
        FxAction a = FxActionJson.parse(b(FULL));
        assertEquals(30, a.length());
        assertEquals(2, a.hits().size());
        assertEquals(FxAction.Form.PROJECTILE, a.hits().get(1).form());
        assertTrue(a.hits().get(1).scaled());
        assertEquals(8, a.hits().get(1).flight());
        assertEquals(30, a.span());
        assertTrue(a.binds().get(0).replace());
        assertFalse(a.binds().get(1).replace());
        assertEquals(List.of("rune_burst", "magic_circle"), List.copyOf(FxActionJson.effects(a)));
        FxAction again = FxActionJson.parse(FxActionJson.write(a));
        assertEquals(a, again);
    }

    @Test
    void refusesOutOfBounds() {
        String[] bad = {
            FULL.replace("\"length\": 30", "\"length\": 0"),
            FULL.replace("\"length\": 30", "\"length\": 999"),
            FULL.replace("\"range\": 3", "\"range\": 99"),
            FULL.replace("\"range\": 3", "\"range\": 1e400"),
            FULL.replace("\"amount\": 6", "\"amount\": -1"),
            FULL.replace("\"knock\": 0.5", "\"knock\": 30"),
            FULL.replace("\"form\": \"circle\"", "\"form\": \"square\""),
            FULL.replace("\"speed\": 1.5", "\"speed\": 0.1"),
            FULL.replace("\"t\": 20", "\"t\": 30"),
            FULL.replace("\"at\": \"hit\", \"hit\": 0", "\"at\": \"hit\", \"hit\": 5"),
            FULL.replace("arcadia_dungeon:skill.bolt", "minecraft:entity.wither.spawn"),
            FULL.replace("\"rune_burst\"", "\"../evil\""),
            FULL.replace("skill:bolt", "skill:Bolt"),
            FULL.replace("skill:bolt", "enemy:soldier"),
            FULL.replace("\"skill:bolt\"", "\"enemy:arcadia_dungeon:soldier@strike\""),
            FULL.replace("\"mode\": \"replace\"", "\"mode\": \"both\""),
            FULL.replace("\"state\": \"attack_1\"", "\"state\": \"Attack 1\""),
            FULL.replace("\"label\"", "\"extra\": 1, \"label\""),
            FULL.replace("\"schema_version\": 1", "\"schema_version\": 2"),
        };
        for (String json : bad) {
            assertThrows(DataException.class, () -> FxActionJson.parse(b(json)), json);
            assertFalse(FxActionJson.check(b(json)).isEmpty());
        }
        assertTrue(FxActionJson.check(b(FULL)).isEmpty());
        assertFalse(FxActionJson.check(new byte[0]).isEmpty());
        assertFalse(FxActionJson.check(b("[[[[[[")).isEmpty());
    }

    @Test
    void tooManyEntriesRefused() {
        StringBuilder hits = new StringBuilder();
        for (int i = 0; i <= FxAction.MAX_HITS; i++) {
            hits.append(i == 0 ? "" : ",").append("{\"t\": 1, \"form\": \"circle\"}");
        }
        String json = "{\"schema_version\": 1, \"length\": 10, \"hits\": [" + hits + "]}";
        assertTrue(FxActionJson.check(b(json)).startsWith("hits"), FxActionJson.check(b(json)));
    }

    @Test
    void hooksAndEntryIds() {
        assertTrue(FxAction.validHook("skill:healing_circle"));
        assertTrue(FxAction.validHook("enemy:arcadia_dungeon:peaks/champion@slam"));
        assertFalse(FxAction.validHook("enemy:arcadia_dungeon:soldier"));
        assertFalse(FxAction.validHook("trap:pendulum"));
        assertTrue(FxEffectLimits.isAction("action.slam"));
        assertTrue(FxEffectLimits.validEntry("action.slam"));
        assertFalse(FxEffectLimits.validId("action.slam"));
        assertFalse(FxEffectLimits.isAction("action."));
        assertFalse(FxEffectLimits.isAction("action.../x"));
        assertTrue(FxEffectLimits.action("x").length() <= FxEffectLimits.MAX_ENTRY);
        assertTrue(FxEffectLimits.action("a".repeat(FxEffectLimits.MAX_ID)).length() <= FxEffectLimits.MAX_ENTRY);
    }

    @Test
    void shapesMatchTheirDimensions() {
        FxAction.Hit circle = new FxAction.Hit(0, FxAction.Form.CIRCLE, 3, 1, 60, 2, 1, false, 0, 1);
        // Lacet 0 : avant = +z. Cercle de rayon 3 centré 2 blocs devant.
        assertTrue(FxAction.inside(circle, 0, 0, 4.9, 0, 0));
        assertFalse(FxAction.inside(circle, 0, 0, 5.2, 0, 0));
        assertFalse(FxAction.inside(circle, 0, 0, -1.2, 0, 0));
        assertFalse(FxAction.inside(circle, 0, 4, 2, 0, 0));
        FxAction.Hit cone = new FxAction.Hit(0, FxAction.Form.CONE, 6, 1, 60, 0, 1, false, 0, 1);
        assertTrue(FxAction.inside(cone, 0, 0, 5.5, 0, 0));
        assertTrue(FxAction.inside(cone, 2, 0, 5, 0, 0));
        assertFalse(FxAction.inside(cone, 5, 0, 2, 0, 0));
        assertFalse(FxAction.inside(cone, 0, 0, -3, 0, 0));
        assertFalse(FxAction.inside(cone, 0, 0, 6.5, 0, 0));
        // Lacet 90 : avant = -x.
        assertTrue(FxAction.inside(cone, -4, 0, 0, 90, 0));
        assertFalse(FxAction.inside(cone, 4, 0, 0, 90, 0));
        FxAction.Hit line = new FxAction.Hit(0, FxAction.Form.LINE, 8, 2, 60, 0, 1, false, 0, 1);
        assertTrue(FxAction.inside(line, 0.9, 0, 7.9, 0, 0));
        assertFalse(FxAction.inside(line, 1.2, 0, 4, 0, 0));
        assertTrue(FxAction.inside(line, 1.2, 0, 4, 0, 0.3));
        assertFalse(FxAction.inside(line, 0, 0, 8.6, 0, 0));
        FxAction.Hit projectile = new FxAction.Hit(0, FxAction.Form.PROJECTILE, 8, 1, 60, 0, 1, false, 0, 2);
        assertFalse(FxAction.inside(projectile, 0, 0, 1, 0, 0));
        assertEquals(4, projectile.flight());
        assertEquals(0, projectile.contextRadius());
        assertEquals(8, projectile.contextRange());
        assertEquals(3, circle.contextRadius());
    }

    @Test
    void rotatedLineHitsTheDiagonal() {
        // Lacet du lanceur 0 (avant = +z) : une ligne sans rotation ne touche pas la diagonale (3, 3).
        FxAction.Hit straight = new FxAction.Hit(0, FxAction.Form.LINE, 8, 2, 60, 0, 1, false, 0, 1);
        assertFalse(FxAction.inside(straight, 3, 0, 3, 0, 0));
        // Rotation de -45 degrés (même sens qu'un lacet Minecraft : positif = vers -x) : la branche suit (+x, +z).
        FxAction.Hit diagonal = new FxAction.Hit(0, FxAction.Form.LINE, 8, 2, 60, 0, 1, false, 0, 1, -45, false);
        assertTrue(FxAction.inside(diagonal, 3, 0, 3, 0, 0));
        assertFalse(FxAction.inside(diagonal, 3, 0, 0, 0, 0));
        assertFalse(FxAction.inside(diagonal, -3, 0, 3, 0, 0));
        // +45 : l'autre diagonale avant ; la rotation s'ajoute au lacet du lanceur (90 + -45 = 45).
        FxAction.Hit left = new FxAction.Hit(0, FxAction.Form.LINE, 8, 2, 60, 0, 1, false, 0, 1, 45, false);
        assertTrue(FxAction.inside(left, -3, 0, 3, 0, 0));
        assertTrue(FxAction.inside(diagonal, -3, 0, 3, 90, 0));
        // Une ligne simple ne touche rien derrière ; dans les deux sens, elle le touche.
        assertFalse(FxAction.inside(diagonal, -3, 0, -3, 0, 0));
        FxAction.Hit both = new FxAction.Hit(0, FxAction.Form.LINE, 8, 2, 60, 0, 1, false, 0, 1, -45, true);
        assertTrue(FxAction.inside(both, 3, 0, 3, 0, 0));
        assertTrue(FxAction.inside(both, -3, 0, -3, 0, 0));
        assertFalse(FxAction.inside(both, 3, 0, -3, 0, 0));
        assertFalse(FxAction.inside(both, -9, 0, -9, 0, 0));
    }

    @Test
    void yawAndBothWaysSurviveTheFileAndStayOptional() {
        FxAction a = FxActionEdit.template("cross", "");
        a = FxActionEdit.set(a, FxActionEdit.HITS, 1, "yaw", "-45");
        a = FxActionEdit.set(a, FxActionEdit.HITS, 1, "both_ways", "true");
        assertEquals(-45, a.hits().get(1).yaw());
        assertTrue(a.hits().get(1).bothWays());
        FxAction back = FxActionJson.parse(FxActionJson.write(a));
        assertEquals(a, back);
        // Rotation bornée à +-180 ; une action publiée sans ces champs se lit avec 0 et faux.
        a = FxActionEdit.set(a, FxActionEdit.HITS, 1, "yaw", "400");
        assertEquals(180, a.hits().get(1).yaw());
        String old = "{\"schema_version\":1,\"length\":10,\"hits\":[{\"t\":2,\"form\":\"line\"}]}";
        FxAction.Hit h = FxActionJson.parse(old.getBytes(java.nio.charset.StandardCharsets.UTF_8)).hits().get(0);
        assertEquals(0, h.yaw());
        assertFalse(h.bothWays());
    }
}
