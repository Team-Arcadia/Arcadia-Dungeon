package com.arcadia.dungeon.core.fx;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FxActionEditTest {

    private static void valid(FxAction a) {
        String problem = FxActionJson.check(FxActionJson.write(a));
        assertTrue(problem.isEmpty(), problem);
        assertEquals(a, FxActionJson.parse(FxActionJson.write(a)));
    }

    @Test
    void templatesAreValidAndUseShippedEffects() {
        for (String name : FxActionEdit.TEMPLATES) {
            FxAction a = FxActionEdit.template(name, "Essai");
            valid(a);
            for (String fx : FxActionJson.effects(a)) {
                assertTrue(FxEffectLimits.BUILTIN.contains(fx), name + " : " + fx);
            }
        }
        assertEquals(FxAction.Form.CONE, FxActionEdit.template("slash", "").hits().get(0).form());
        assertEquals(FxAction.Form.PROJECTILE, FxActionEdit.template("shot", "").hits().get(0).form());
        assertTrue(FxActionEdit.template("nope", "").hits().isEmpty());
    }

    @Test
    void addEveryTrackUntilFull() {
        FxAction a = FxActionEdit.template("empty", "");
        for (String track : FxActionEdit.TRACKS) {
            for (int i = 0; i < FxActionEdit.max(track); i++) {
                a = FxActionEdit.add(a, track, 50);
            }
            String t = track;
            FxAction full = a;
            assertThrows(IllegalArgumentException.class, () -> FxActionEdit.add(full, t, 0));
            assertEquals(19, FxActionEdit.time(a, track, 0), "temps ramené dans la durée");
        }
        valid(a);
        assertThrows(IllegalArgumentException.class, () -> FxActionEdit.add(FxActionEdit.template("empty", ""),
                "binds", 0));
    }

    @Test
    void removingAHitUnlinksCues() {
        FxAction a = FxActionEdit.template("slam", "");
        a = FxActionEdit.add(a, FxActionEdit.HITS, 20);
        a = FxActionEdit.set(a, FxActionEdit.EFFECTS, 0, "hit", "1");
        a = FxActionEdit.remove(a, FxActionEdit.HITS, 0);
        valid(a);
        assertEquals(0, a.effects().get(0).hit(), "indice décalé");
        assertEquals(-1, a.announces().get(0).hit(), "annonce déliée");
        assertEquals(FxAction.AT_CASTER, a.announces().get(0).at());
        assertSame(a, FxActionEdit.remove(a, FxActionEdit.HITS, 9));
    }

    @Test
    void numbersAreClampedAndProjectilesStayFastEnough() {
        FxAction a = FxActionEdit.template("shot", "");
        a = FxActionEdit.set(a, FxActionEdit.HITS, 0, "range", "999");
        assertEquals(FxAction.MAX_RANGE, a.hits().get(0).range());
        a = FxActionEdit.set(a, FxActionEdit.HITS, 0, "speed", "0");
        assertTrue(a.hits().get(0).flight() <= FxAction.MAX_FLIGHT, "vol borné");
        a = FxActionEdit.set(a, FxActionEdit.HITS, 0, "amount", "-3");
        assertEquals(0, a.hits().get(0).amount());
        a = FxActionEdit.set(a, FxActionEdit.HITS, 0, "t", "500");
        assertEquals(a.length() - 1, a.hits().get(0).t());
        a = FxActionEdit.set(a, FxActionEdit.HITS, 0, "form", "cone");
        a = FxActionEdit.set(a, FxActionEdit.HITS, 0, "scale", "attack");
        assertTrue(a.hits().get(0).scaled());
        a = FxActionEdit.set(a, FxActionEdit.SOUNDS, 0, "pitch", "9");
        assertEquals(2, a.sounds().get(0).pitch());
        a = FxActionEdit.length(a, 5);
        valid(a);
        assertEquals(4, a.hits().get(0).t());
    }

    @Test
    void badTextIsRefused() {
        FxAction a = FxActionEdit.template("slash", "");
        String[][] bad = {{"hits", "form", "square"}, {"hits", "range", "NaN"}, {"hits", "range", "abc"},
                {"hits", "scale", "big"}, {"anims", "state", "Attack-1"}, {"effects", "fx", "../x"},
                {"effects", "at", "sky"}, {"sounds", "sound", "minecraft:x"}, {"hits", "nope", "1"}};
        for (String[] b : bad) {
            assertThrows(IllegalArgumentException.class, () -> FxActionEdit.set(a, b[0], 0, b[1], b[2]),
                    String.join(" ", b));
        }
        assertThrows(IllegalArgumentException.class, () -> FxActionEdit.set(a, "hits", 3, "t", "1"));
        FxAction noHit = FxActionEdit.add(FxActionEdit.template("empty", ""), FxActionEdit.EFFECTS, 0);
        assertThrows(IllegalArgumentException.class, () -> FxActionEdit.set(noHit, FxActionEdit.EFFECTS, 0, "at",
                "hit"));
    }

    @Test
    void bindsAddChangeAndRemove() {
        FxAction a = FxActionEdit.template("slash", "");
        a = FxActionEdit.bind(a, "skill:bolt", false);
        a = FxActionEdit.bind(a, "skill:bolt", true);
        assertEquals(1, a.binds().size());
        assertTrue(a.binds().get(0).replace());
        a = FxActionEdit.bind(a, FxAction.enemyHook("arcadia_dungeon:soldier", "strike"), false);
        valid(a);
        FxAction b = a;
        assertThrows(IllegalArgumentException.class, () -> FxActionEdit.bind(b, "skill:Bolt", false));
        a = FxActionEdit.remove(a, "binds", 0);
        assertEquals(1, a.binds().size());
        a = FxActionEdit.label(FxActionEdit.length(a, 400), "  x ".repeat(40));
        assertEquals(FxAction.MAX_LENGTH, a.length());
        valid(a);
    }
}
