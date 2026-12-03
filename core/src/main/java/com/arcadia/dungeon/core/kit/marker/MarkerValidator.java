package com.arcadia.dungeon.core.kit.marker;

import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.core.trap.TrapPool;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Règles des marqueurs d'une pièce : identifiants uniques, positions dans la pièce, liens vers des
 * marqueurs existants et d'un type accepté, déclenchement cohérent, paramètres qui servent.
 */
public final class MarkerValidator {

    private MarkerValidator() {}

    /** @return les problèmes, vide si les marqueurs sont valides */
    public static List<String> problems(String piece, List<Marker> markers, int width, int height, int depth) {
        List<String> problems = new ArrayList<>();
        Map<String, Marker> byId = new HashMap<>();
        for (Marker marker : markers) {
            if (byId.putIfAbsent(marker.id(), marker) != null) {
                problems.add(piece + " : " + Problem.of("marker_duplicate_id", marker.id()));
            }
        }
        Set<String> targeted = new HashSet<>();
        for (Marker marker : markers) {
            String where = piece + "#" + marker.id();
            if (!inside(marker, width, height, depth)) {
                problems.add(where + " : " + Problem.of("marker_outside_piece", width,
                        height, depth));
            }
            if (marker.type().movesBlocks() && marker.volume() > MarkerType.MAX_MOVING_BLOCKS) {
                problems.add(where + " : " + Problem.of("marker_zone_too_big", marker.volume(),
                        MarkerType.MAX_MOVING_BLOCKS));
            }
            if (marker.type().needsLinks() && marker.links().isEmpty()) {
                problems.add(where + " : " + Problem.of("marker_needs_link", marker.type().id()));
            }
            for (String link : marker.links()) {
                Marker target = byId.get(link);
                if (link.equals(marker.id())) {
                    problems.add(where + " : " + Problem.of("marker_self_link"));
                } else if (target == null) {
                    problems.add(where + " : " + Problem.of("marker_link_broken", link));
                } else if (!marker.type().canLink(target.type())) {
                    problems.add(where + " : " + Problem.of("marker_link_forbidden", marker.type().id(),
                            target.type().id(), link));
                } else {
                    targeted.add(link);
                    if (marker.type() == MarkerType.TRIGGER_ZONE && target.type().isTrap()
                            && target.type() != MarkerType.TRAP && !"linked".equals(target.params().text("trigger"))) {
                        problems.add(where + " : " + Problem.of("marker_trap_needs_linked", link));
                    }
                }
            }
            checkParams(marker, where, problems);
        }
        for (Marker marker : markers) {
            if (marker.type() == MarkerType.WAVE_TRIGGER) {
                WaveRules.check(piece, marker, markers, problems);
            }
            boolean waitsForTrigger = marker.type().isTrap() && "linked".equals(marker.params().text("trigger"));
            if (marker.type() == MarkerType.TRAP) {
                // Un piège qui attend un lien ou un levier doit être visé par quelqu'un (zone, levier, autre piège).
                String trigger = marker.params().text("trigger");
                waitsForTrigger = false;
                if (("linked".equals(trigger) || "lever".equals(trigger)) && !targetedByAny(marker, markers)) {
                    problems.add(piece + "#" + marker.id() + " : " + Problem.of("marker_no_link_triggers"));
                }
                checkDraw(piece, marker, markers, problems);
            }
            if (waitsForTrigger && !targetedByZone(marker, markers)) {
                problems.add(piece + "#" + marker.id() + " : " + Problem.of("marker_no_trigger_zone"));
            }
        }
        return problems;
    }

    private static void checkParams(Marker marker, String where, List<String> problems) {
        MarkerParams params = marker.params();
        switch (marker.type()) {
            case CHEST -> {
                // Une table du mod (loot) suffit ; les objets vanilla restent facultatifs avec elle.
                if (params.has("loot_table") && params.has("items")
                        || !params.has("loot") && !params.has("loot_table") && !params.has("items")) {
                    problems.add(where + " : " + Problem.of("marker_chest_loot"));
                }
            }
            case ARROW_TRAP, FIRE_JET -> {
                if ("linked".equals(params.text("trigger")) && params.isExplicit("interval_seconds")) {
                    problems.add(where + " : " + Problem.of("marker_interval_cyclic"));
                }
            }
            case SPIKE_TRAP -> {
                if ("linked".equals(params.text("trigger")) && params.isExplicit("interval_seconds")) {
                    problems.add(where + " : " + Problem.of("marker_interval_cyclic_step"));
                }
            }
            case TRIGGER_ZONE -> {
                if (params.bool("once") && params.isExplicit("cooldown_seconds")) {
                    problems.add(where + " : " + Problem.of("marker_cooldown_once"));
                }
            }
            default -> { }
        }
    }

    /**
     * Emplacement tiré à la génération (docs/PIEGES.md) : une famille de salle couvre une zone ; un
     * emplacement facultatif ({@code chance} sous 1) peut disparaître, il ne porte donc aucun lien et
     * n'attend aucun déclencheur extérieur.
     */
    private static void checkDraw(String piece, Marker marker, List<Marker> markers, List<String> problems) {
        String where = piece + "#" + marker.id();
        TrapPool pool = TrapPool.parse(marker.params().text("pool"));
        if (pool.needsBox() && !marker.isBox()) {
            problems.add(where + " : " + Problem.of("marker_pool_needs_box", pool.id()));
        }
        if (pool != TrapPool.NONE && marker.params().integer("length") < 2) {
            problems.add(where + " : " + Problem.of("marker_pool_length"));
        }
        if (marker.params().number("chance") < 1) {
            String trigger = marker.params().text("trigger");
            if (!marker.links().isEmpty() || targetedByAny(marker, markers)
                    || "linked".equals(trigger) || "lever".equals(trigger)) {
                problems.add(where + " : " + Problem.of("marker_optional_trap_link"));
            }
        }
    }

    private static boolean targetedByZone(Marker target, List<Marker> markers) {
        for (Marker marker : markers) {
            if (marker.type() == MarkerType.TRIGGER_ZONE && marker.links().contains(target.id())) {
                return true;
            }
        }
        return false;
    }

    private static boolean targetedByAny(Marker target, List<Marker> markers) {
        for (Marker marker : markers) {
            if (marker.links().contains(target.id())) {
                return true;
            }
        }
        return false;
    }

    private static boolean inside(Marker marker, int width, int height, int depth) {
        return marker.min().x() >= 0 && marker.min().y() >= 0 && marker.min().z() >= 0
                && marker.max().x() < width && marker.max().y() < height && marker.max().z() < depth;
    }
}
