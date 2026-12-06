package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.anim.AnimEvents;
import com.arcadia.dungeon.core.json.DataException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Table des liaisons d'effets : crochets, attaches, refus, écriture relue, événements de clip {@code fx:<id>}. */
class FxBindingsTest {

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static String table(String bindings) {
        return "{\"schema_version\": 1, \"bindings\": [" + bindings + "]}";
    }

    @Test
    void hooksOfEveryKindAreRead() {
        FxBindings t = FxBindings.parse(bytes(table(
                "{\"hook\": \"effect:arcadia_dungeon:bolt@1\", \"fx\": \"rune_burst\", \"mode\": \"replace\"},"
                        + "{\"hook\": \"effect:arcadia_dungeon:boss_spawn\", \"fx\": \"storm_pillar\", \"at\": \"head\"},"
                        + "{\"hook\": \"entity:arcadia_dungeon:familiar\", \"fx\": \"class_aura\", \"at\": \"feet\","
                        + " \"follow\": true},"
                        + "{\"hook\": \"entity:arcadia_dungeon:sanctum_regent@death\", \"fx\": \"rune_burst\"},"
                        + "{\"hook\": \"trap:pendulum@active\", \"fx\": \"magic_circle\", \"at\": \"bone:blade\"},"
                        + "{\"hook\": \"trap:saw_rail\", \"fx\": \"magic_circle\"},"
                        + "{\"hook\": \"chest:legendary@open\", \"fx\": \"rune_burst\"},"
                        + "{\"hook\": \"chest:epic\", \"fx\": \"class_aura\"},"
                        + "{\"hook\": \"decor:embers\", \"fx\": \"class_aura\", \"at\": \"weapon\"},"
                        + "{\"hook\": \"boss:arcadia_dungeon:sanctum_regent@phase2\", \"fx\": \"rune_burst\"}")));
        assertEquals(10, t.all().size());
        for (String kind : FxBindings.KINDS) {
            assertTrue(t.uses(kind), kind);
        }
        assertTrue(t.forHook("effect:arcadia_dungeon:bolt@1").get(0).replace());
        assertEquals(FxBindings.TARGET, t.forHook("entity:arcadia_dungeon:sanctum_regent@death").get(0).at());
        assertEquals(3, t.usingEffect("class_aura").size());
        // Relu à l'identique.
        FxBindings again = FxBindings.parse(t.bytes());
        assertEquals(t.write(), again.write());
        assertEquals(t.all(), again.all());
    }

    @Test
    void badTablesAreRefused() {
        String[] bad = {
                "{\"hook\": \"entity:arcadia_dungeon:x\", \"fx\": \"a\", \"mode\": \"replace\"}",
                "{\"hook\": \"effect:fx:magic_circle\", \"fx\": \"a\"}",
                "{\"hook\": \"effect:arcadia_dungeon:bolt@16\", \"fx\": \"a\"}",
                "{\"hook\": \"effect:arcadia_dungeon:bolt@\", \"fx\": \"a\"}",
                "{\"hook\": \"trap:unknown\", \"fx\": \"a\"}",
                "{\"hook\": \"trap:pendulum@aura\", \"fx\": \"a\"}",
                "{\"hook\": \"chest:golden\", \"fx\": \"a\"}",
                "{\"hook\": \"world:everything\", \"fx\": \"a\"}",
                "{\"hook\": \"entity:Bad:Id\", \"fx\": \"a\"}",
                "{\"hook\": \"decor:embers\", \"fx\": \"Bad Id\"}",
                "{\"hook\": \"decor:embers\", \"fx\": \"bindings\"}",
                "{\"hook\": \"decor:embers\", \"fx\": \"a\", \"at\": \"bone:../x\"}",
                "{\"hook\": \"decor:embers\", \"fx\": \"a\", \"at\": \"elbow\"}",
                "{\"hook\": \"decor:embers\", \"fx\": \"a\", \"mode\": \"swap\"}",
                "{\"hook\": \"decor:embers\", \"fx\": \"a\", \"unknown\": 1}",
                "{\"hook\": \"decor:embers\", \"fx\": \"a\"}, {\"hook\": \"decor:embers\", \"fx\": \"a\"}",
        };
        for (String one : bad) {
            assertFalse(FxBindings.check(bytes(table(one))).isEmpty(), one);
        }
        StringBuilder full = new StringBuilder();
        for (int i = 0; i <= FxBindings.MAX_PER_HOOK; i++) {
            full.append(i == 0 ? "" : ",").append("{\"hook\": \"decor:mist\", \"fx\": \"e").append(i).append("\"}");
        }
        assertFalse(FxBindings.check(bytes(table(full.toString()))).isEmpty(), "trop sur un crochet");
        assertFalse(FxBindings.check(bytes("{\"schema_version\": 2, \"bindings\": []}")).isEmpty());
        assertFalse(FxBindings.check(bytes("[" .repeat(50_000))).isEmpty());
        assertFalse(FxBindings.check(new byte[FxEffectLimits.MAX_JSON_BYTES + 1]).isEmpty());
        assertTrue(FxBindings.check(bytes(table(""))).isEmpty(), "table vide permise");
    }

    @Test
    void editingKeepsBoundsAndCanonicalHooks() {
        assertEquals("trap:pendulum", FxBindings.hook(FxBindings.TRAP, "pendulum", FxBindings.AURA));
        assertEquals("effect:arcadia_dungeon:bolt", FxBindings.effectHook("arcadia_dungeon:bolt", -1));
        assertEquals("effect:arcadia_dungeon:bolt@2", FxBindings.effectHook("arcadia_dungeon:bolt", 2));
        FxBindings t = FxBindings.EMPTY.with(new FxBinding("decor:mist", "a", false, "", false));
        assertEquals(FxBindings.TARGET, t.all().get(0).at());
        assertThrows(DataException.class, () -> t.with(new FxBinding("decor:mist", "a", false, "feet", false)));
        assertTrue(t.without(0).isEmpty());
        assertEquals(t, t.without(5));
    }

    @Test
    void bindingsEntryTravelsLikeAnEffectButIsNotOne() {
        assertFalse(FxEffectLimits.validId(FxEffectLimits.BINDINGS));
        assertTrue(FxEffectLimits.validEntry(FxEffectLimits.BINDINGS));
        assertEquals(FxEffectLimits.BINDINGS, FxEffectLimits.fromKey(FxEffectLimits.key(FxEffectLimits.BINDINGS)));
        assertNull(FxEffectLimits.fromEffectId("fx:bindings"));
    }

    @Test
    void clipEventsPlayDataEffects() {
        assertNull(AnimEvents.problem(AnimEvents.FX, "fx:magic_circle"));
        assertNull(AnimEvents.problem(AnimEvents.FX, "fx:magic_circle@head"));
        assertNull(AnimEvents.problem(AnimEvents.FX, "fx:magic_circle@bone:right_arm"));
        assertNull(AnimEvents.problem(AnimEvents.FX, "sparks"));
        for (String bad : new String[] {"fx:", "fx:Bad", "fx:a@elbow", "fx:a@bone:", "fx:bindings", "fx:../x",
                "magic_circle"}) {
            assertTrue(AnimEvents.problem(AnimEvents.FX, bad) != null, bad);
        }
    }

    @Test
    void bossHooksAreAcceptedAndRefused() {
        for (String ok : new String[] {"boss:arcadia_dungeon:sanctum_regent@phase2", "boss:arcadia_dungeon:colosse",
                "boss:arcadia_dungeon:x@spawn", "boss:arcadia_dungeon:x@death", "boss:arcadia_dungeon:x@phase0",
                "boss:arcadia_dungeon:x@phase15"}) {
            assertEquals("", FxBindings.hookProblem(ok), ok);
        }
        for (String bad : new String[] {"boss:arcadia_dungeon:x@2", "boss:arcadia_dungeon:x@phase16",
                "boss:arcadia_dungeon:x@phase", "boss:arcadia_dungeon:x@open", "boss:../x@spawn", "boss:",
                "boss:arcadia_dungeon:x@"}) {
            assertFalse(FxBindings.hookProblem(bad).isEmpty(), bad);
        }
        assertEquals("spawn", FxBindings.bossEvent("boss_spawn"));
        assertEquals("phase2", FxBindings.bossEvent("arcadia_dungeon:boss_phase_two"));
        assertEquals("death", FxBindings.bossEvent("boss_death"));
        assertEquals("", FxBindings.bossEvent("bolt"));
    }

    @Test
    void stateOnlyOnBossBindings() {
        FxBindings t = FxBindings.parse(bytes(table(
                "{\"hook\": \"boss:arcadia_dungeon:sanctum_regent@phase2\", \"state\": \"roar\","
                        + " \"state_ticks\": 30, \"freeze_ticks\": 30},"
                        + "{\"hook\": \"boss:arcadia_dungeon:sanctum_regent@spawn\", \"fx\": \"rune_burst\","
                        + " \"mode\": \"replace\", \"state\": \"intro\"}")));
        FxBinding roar = t.forHook("boss:arcadia_dungeon:sanctum_regent@phase2").get(0);
        assertEquals("roar", roar.state());
        assertEquals(30, roar.stateTicks());
        assertFalse(roar.hasFx());
        assertEquals(FxBinding.DEFAULT_STATE_TICKS,
                t.forHook("boss:arcadia_dungeon:sanctum_regent@spawn").get(0).stateTicks());
        assertEquals(t.all(), FxBindings.parse(t.bytes()).all());
        for (String bad : new String[] {
                "{\"hook\": \"entity:arcadia_dungeon:familiar\", \"fx\": \"a\", \"state\": \"roar\"}",
                "{\"hook\": \"boss:arcadia_dungeon:x@spawn\", \"state\": \"roar\", \"state_ticks\": 0}",
                "{\"hook\": \"boss:arcadia_dungeon:x@spawn\", \"state\": \"roar\", \"state_ticks\": 201}",
                "{\"hook\": \"boss:arcadia_dungeon:x@spawn\", \"state\": \"Bad State\"}",
                "{\"hook\": \"boss:arcadia_dungeon:x@spawn\", \"fx\": \"a\", \"freeze_ticks\": 5}",
                "{\"hook\": \"boss:arcadia_dungeon:x@spawn\"}"}) {
            assertThrows(DataException.class, () -> FxBindings.parse(bytes(table(bad))), bad);
        }
    }
}
