package com.arcadia.dungeon.core.anim;

import com.arcadia.dungeon.core.json.DataException;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sous-ensemble de Molang : évaluation, refus qui nomment l'expression, cuisson en clés à l'import Bedrock. */
class MolangTest {

    private static double value(String expression, double seconds) {
        return Molang.parse(expression).at(seconds);
    }

    @Test
    void constantsAndArithmetic() {
        assertEquals(3, value("3", 0), 1e-12);
        assertEquals(-2.5, value(" -2.5 ", 0), 1e-12);
        assertEquals(7, value("1 + 2 * 3", 0), 1e-12);
        assertEquals(9, value("(1 + 2) * 3", 0), 1e-12);
        assertEquals(-9, value("-(1 + 2) * 3", 0), 1e-12);
        assertEquals(0.5, value("1 / 2", 0), 1e-12);
        assertEquals(2, value("8 / 2 / 2", 0), 1e-12, "division associative à gauche");
        assertEquals(1, value("3 - 1 - 1", 0), 1e-12);
        assertEquals(1500, value("1.5e3", 0), 1e-9);
        assertEquals(Math.PI, value("Math.PI", 0), 1e-12, "la casse ne compte pas");
        assertFalse(Molang.parse("2 * (3 + math.pi)").timed());
    }

    @Test
    void timeAndFunctions() {
        Molang.Expr wave = Molang.parse("math.sin(q.anim_time*360)*10");
        assertTrue(wave.timed());
        assertEquals(0, wave.at(0), 1e-9);
        assertEquals(10, wave.at(0.25), 1e-9, "sinus en degrés");
        assertEquals(-10, wave.at(0.75), 1e-9);
        assertEquals(1, value("math.cos(query.anim_time * 180)", 2), 1e-9);
        assertEquals(4, value("math.abs(-4)", 0), 1e-12);
        assertEquals(3, value("math.sqrt(9)", 0), 1e-12);
        assertEquals(2, value("math.min(2, 5)", 0), 1e-12);
        assertEquals(5, value("math.max(2, 5)", 0), 1e-12);
        assertEquals(1, value("math.clamp(q.anim_time, 0, 1)", 3), 1e-12);
        assertEquals(15, value("math.lerp(10, 20, q.anim_time)", 0.5), 1e-12);
    }

    @Test
    void anythingElseIsRefusedAndNamed() {
        for (String bad : new String[] {"v.x", "q.life_time", "math.random(0, 1)", "math.sin()", "math.min(1)",
                "1 +", "(1 + 2", "2 ** 3", "q.anim_time > 1 ? 2 : 3", "v.x = 3; return v.x;", "", "1 2",
                "math.sin(1, 2)", "'texte'", "1 / 0", "java.lang.Runtime"}) {
            DataException refused = assertThrows(DataException.class, () -> Molang.parse(bad).at(0), bad);
            assertTrue(refused.getMessage().contains("|" + bad), refused.getMessage());
        }
        assertTrue(assertThrows(DataException.class, () -> Molang.parse("v.x")).getMessage().startsWith("molang_unknown_name|v.x|v.x"));
        assertTrue(assertThrows(DataException.class, () -> Molang.parse("math.tan(3)")).getMessage()
                .startsWith("molang_unknown_function|math.tan(3)|math.tan"));
        // Bornes : longueur, profondeur ; l'expression citée est tronquée.
        String longue = "1" + " + 1".repeat(100);
        String message = assertThrows(DataException.class, () -> Molang.parse(longue)).getMessage();
        assertTrue(message.contains("…") && message.length() < 140, message);
        String deep = "(".repeat(40) + "1" + ")".repeat(40);
        assertTrue(assertThrows(DataException.class, () -> Molang.parse(deep)).getMessage().startsWith("molang_too_deep|"));
        assertThrows(DataException.class, () -> Molang.parse("-".repeat(200) + "1"));
    }

    private static String file(String rotation, String length) {
        return "{\"format_version\": \"1.8.0\", \"animations\": {\"animation.x.wave\": {" + length
                + "\"bones\": {\"arm_r\": {\"rotation\": " + rotation + "}}}}}";
    }

    @Test
    void bedrockImportBakesExpressionsIntoKeys() {
        Map<String, AnimClip> clips = BedrockAnim.read(file("[\"math.sin(q.anim_time*360)*10\", \"(1 + 2) * 3\", 5]",
                "\"animation_length\": 1.0, "));
        AnimClip clip = clips.get("wave");
        assertEquals(20, clip.length);
        for (int tick = 0; tick <= 20; tick++) {
            assertEquals(Math.sin(Math.toRadians(tick / 20.0 * 360)) * 10, clip.eval("arm_r", 0, tick, 0),
                    BezierBake.DEFAULT_TOLERANCE + 1e-9, "tick " + tick);
            assertEquals(9, clip.eval("arm_r", 1, tick, 0), 1e-9);
            assertEquals(5, clip.eval("arm_r", 2, tick, 0), 1e-9);
        }
        // Réduction : un axe constant ne garde que ses deux extrémités, le sinus moins d'une clé par tick.
        assertEquals(2, clip.base().curve("arm_r", 1, false).keys().size());
        assertTrue(clip.base().curve("arm_r", 0, false).keys().size() <= 21);
        assertTrue(AnimJson.problems(clip).isEmpty(), AnimJson.problems(clip).toString());

        // Expression constante : une simple clé, comme un nombre.
        AnimClip fixed = BedrockAnim.read(file("[\"2 * 15\", \"-math.pi\", \"0\"]", "")).get("wave");
        assertEquals(30, fixed.eval("arm_r", 0, 0, 0), 1e-9);
        assertEquals(1, fixed.base().curve("arm_r", 0, false).keys().size());

        // Clés dont une valeur dépend du temps : interpolation entre les clés, évaluées au temps courant.
        AnimClip keyed = BedrockAnim.read(file("{\"0.0\": [0, 0, 0], \"1.0\": [\"q.anim_time * 40\", 0, 0]}", ""))
                .get("wave");
        assertEquals(10, keyed.eval("arm_r", 0, 10, 0), 0.06, "0,5 × (0,5 × 40)");
        assertEquals(40, keyed.eval("arm_r", 0, 20, 0), 1e-9);
    }

    @Test
    void bedrockImportRefusesWithTheExpressionInTheMessage() {
        for (String bad : new String[] {"v.x", "q.life_time", "math.random(0, 1)"}) {
            DataException refused = assertThrows(DataException.class,
                    () -> BedrockAnim.read(file("[\"" + bad + "\", 0, 0]", "\"animation_length\": 1.0, ")), bad);
            assertTrue(refused.getMessage().contains(bad), refused.getMessage());
            assertTrue(refused.getMessage().startsWith("molang_"),
                    refused.getMessage());
        }
        // Sans durée, une expression du temps seule ne peut pas être cuite.
        DataException noLength = assertThrows(DataException.class,
                () -> BedrockAnim.read(file("[\"q.anim_time * 90\", 0, 0]", "")));
        assertTrue(noLength.getMessage().contains("q.anim_time * 90"), noLength.getMessage());
        // La durée elle-même ne dépend pas du temps.
        assertThrows(DataException.class, () -> BedrockAnim.read(file("[0, 0, 0]",
                "\"animation_length\": \"q.anim_time\", ")));
    }
}
