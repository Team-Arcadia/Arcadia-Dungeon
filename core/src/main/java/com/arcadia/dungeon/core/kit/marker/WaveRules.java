package com.arcadia.dungeon.core.kit.marker;

import com.arcadia.dungeon.core.spawn.WavePlan;

import java.util.List;

/**
 * Règles propres aux marqueurs {@code wave_trigger} : un déclencheur qui attend quelqu'un est visé, aucun paramètre
 * écrit sans servir (mode, entrées, zone), une vague tient dans {@value WavePlan#MAX_PER_WAVE} mobs, et le mode
 * vagues a une condition pour passer à la suivante.
 */
final class WaveRules {

    /** Paramètres du seul mode vagues. */
    private static final List<String> WAVES_ONLY = List.of("waves", "wave_delay_seconds", "next_at_percent");
    /** Paramètres du seul mode continu. */
    private static final List<String> CONTINUOUS_ONLY = List.of("interval_seconds", "max_alive", "duration_seconds",
            "total");

    private WaveRules() {}

    static void check(String piece, Marker marker, List<Marker> markers, List<String> problems) {
        String where = piece + ", marqueur " + marker.id();
        MarkerParams p = marker.params();
        WavePlan plan = WavePlan.of(p);
        switch (plan.start()) {
            case LINKED -> {
                if (!targeted(marker, markers, null)) {
                    problems.add(where + " : aucune trigger_zone ne le déclenche (ni lien d'un piège, d'un levier"
                            + " ou d'une autre vague)");
                }
            }
            case LEVER -> {
                if (!targeted(marker, markers, MarkerType.LEVER)) {
                    problems.add(where + " : aucun levier ne le déclenche (trigger: lever)");
                }
            }
            default -> { }
        }
        if (!p.spawns("entries").isEmpty()) {
            for (String unused : List.of("group", "count")) {
                if (p.isExplicit(unused)) {
                    problems.add(where + " : " + unused + " ne sert pas avec entries (chaque entrée a son type et son"
                            + " nombre)");
                }
            }
        }
        unused(where, p, plan.mode() != WavePlan.Mode.WAVES, WAVES_ONLY, "mode: waves", problems);
        unused(where, p, plan.mode() != WavePlan.Mode.CONTINUOUS, CONTINUOUS_ONLY, "mode: continuous", problems);
        if (p.isExplicit("radius") && (marker.isBox() || linksSpawns(marker, markers))) {
            problems.add(where + " : radius ne sert que sur un point sans mob_spawn lié (la zone ou les points"
                    + " priment)");
        }
        if (plan.mode() == WavePlan.Mode.WAVES && p.integer("next_at_percent") == 0
                && p.ticks("wave_delay_seconds") == 0) {
            problems.add(where + " : next_at_percent et wave_delay_seconds à 0 : rien ne lance la vague suivante");
        }
        int size = 0;
        for (ParamSpec.SpawnEntry entry : plan.entries()) {
            size += entry.count();
        }
        if (size > WavePlan.MAX_PER_WAVE) {
            problems.add(where + " : " + size + " mobs par vague, au plus " + WavePlan.MAX_PER_WAVE);
        }
    }

    private static void unused(String where, MarkerParams p, boolean idle, List<String> names, String needed,
                               List<String> problems) {
        if (!idle) {
            return;
        }
        for (String name : names) {
            if (p.isExplicit(name)) {
                problems.add(where + " : " + name + " ne sert qu'avec " + needed);
            }
        }
    }

    /** Visé par un marqueur ({@code type} nul : de n'importe quel type). */
    private static boolean targeted(Marker target, List<Marker> markers, MarkerType type) {
        for (Marker marker : markers) {
            if ((type == null || marker.type() == type) && marker.links().contains(target.id())) {
                return true;
            }
        }
        return false;
    }

    private static boolean linksSpawns(Marker marker, List<Marker> markers) {
        for (Marker other : markers) {
            if (other.type() == MarkerType.MOB_SPAWN && marker.links().contains(other.id())) {
                return true;
            }
        }
        return false;
    }
}
