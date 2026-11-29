package com.arcadia.dungeon.core.kit.marker;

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
                problems.add(piece + " : identifiant de marqueur en double « " + marker.id() + " »");
            }
        }
        Set<String> targeted = new HashSet<>();
        for (Marker marker : markers) {
            String where = piece + ", marqueur " + marker.id();
            if (!inside(marker, width, height, depth)) {
                problems.add(where + " : position hors de la pièce (" + width + " x " + height + " x " + depth
                        + " blocs, coordonnées de 0 à taille - 1)");
            }
            if (marker.type().movesBlocks() && marker.volume() > MarkerType.MAX_MOVING_BLOCKS) {
                problems.add(where + " : zone de " + marker.volume() + " blocs, au plus "
                        + MarkerType.MAX_MOVING_BLOCKS);
            }
            if (marker.type().needsLinks() && marker.links().isEmpty()) {
                problems.add(where + " : " + marker.type().id() + " sans lien ne déclenche rien");
            }
            for (String link : marker.links()) {
                Marker target = byId.get(link);
                if (link.equals(marker.id())) {
                    problems.add(where + " : un marqueur ne peut pas se lier à lui-même");
                } else if (target == null) {
                    problems.add(where + " : lien cassé vers « " + link + " » (aucun marqueur de ce nom dans la pièce)");
                } else if (!marker.type().canLink(target.type())) {
                    problems.add(where + " : " + marker.type().id() + " ne peut pas se lier à " + target.type().id()
                            + " (« " + link + " »)");
                } else {
                    targeted.add(link);
                    if (marker.type() == MarkerType.TRIGGER_ZONE && target.type().isTrap()
                            && !"linked".equals(target.params().text("trigger"))) {
                        problems.add(where + " : le piège « " + link + " » doit avoir trigger: linked pour être déclenché");
                    }
                }
            }
            checkParams(marker, where, problems);
        }
        for (Marker marker : markers) {
            boolean waitsForTrigger = marker.type() == MarkerType.WAVE_TRIGGER
                    || marker.type().isTrap() && "linked".equals(marker.params().text("trigger"));
            if (waitsForTrigger && !targetedByZone(marker, markers)) {
                problems.add(piece + ", marqueur " + marker.id() + " : aucune trigger_zone ne le déclenche");
            }
        }
        return problems;
    }

    private static void checkParams(Marker marker, String where, List<String> problems) {
        MarkerParams params = marker.params();
        switch (marker.type()) {
            case CHEST -> {
                if (params.has("loot_table") == params.has("items")) {
                    problems.add(where + " : un coffre demande loot_table ou items, pas les deux ni aucun");
                }
            }
            case ARROW_TRAP, FIRE_JET -> {
                if ("linked".equals(params.text("trigger")) && params.isExplicit("interval_seconds")) {
                    problems.add(where + " : interval_seconds ne sert qu'avec trigger: cyclic");
                }
            }
            case SPIKE_TRAP -> {
                if ("linked".equals(params.text("trigger")) && params.isExplicit("interval_seconds")) {
                    problems.add(where + " : interval_seconds ne sert qu'avec trigger: cyclic ou step");
                }
            }
            case TRIGGER_ZONE -> {
                if (params.bool("once") && params.isExplicit("cooldown_seconds")) {
                    problems.add(where + " : cooldown_seconds ne sert qu'avec once: false");
                }
            }
            default -> { }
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

    private static boolean inside(Marker marker, int width, int height, int depth) {
        return marker.min().x() >= 0 && marker.min().y() >= 0 && marker.min().z() >= 0
                && marker.max().x() < width && marker.max().y() < height && marker.max().z() < depth;
    }
}
