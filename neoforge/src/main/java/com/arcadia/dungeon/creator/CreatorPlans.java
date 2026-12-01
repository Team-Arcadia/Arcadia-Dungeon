package com.arcadia.dungeon.creator;

import com.arcadia.dungeon.core.creator.CreatorAssembly;
import com.arcadia.dungeon.core.creator.CreatorSpec;
import com.arcadia.dungeon.core.creator.ManualAssembler;
import com.arcadia.dungeon.core.generation.GenerationException;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.grid.Grid;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.PieceDefinition;
import com.arcadia.dungeon.core.kit.Points;
import com.arcadia.dungeon.core.kit.marker.Marker;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Plan vu de dessus d'un réglage du Créateur : pièces posées, portes ouvertes de l'assemblage manuel, candidats de la
 * porte choisie et icônes des marqueurs. Le plan d'une seed est celui de {@link CreatorAssembly}, donc de la partie.
 */
final class CreatorPlans {

    /** Partie commune du plan, sans l'état propre au joueur (kits, donjons créés, réponse). */
    record Plan(List<CreatorPlan.PieceInfo> pieces, boolean valid, long seed, List<CreatorPlan.Room> rooms,
                List<CreatorPlan.Door> doors, int door, List<CreatorPlan.Choice> choices,
                List<CreatorPlan.Icon> icons, String problem) {}

    private CreatorPlans() {}

    /** Derniers plans calculés : un aperçu identique (même kit, mêmes réglages, même porte) n'est pas regénéré. */
    private record Key(Kit kit, CreatorSpec spec, int door) {}

    private static final int CACHE = 16;
    private static final Map<Key, Plan> PLANS = new java.util.LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, Plan> eldest) {
            return size() > CACHE;
        }
    };

    static Plan plan(Kit kit, CreatorSpec spec, int door) {
        Key key = new Key(kit, spec, door);
        synchronized (PLANS) {
            Plan known = PLANS.get(key);
            if (known != null) {
                return known;
            }
        }
        Plan plan = compute(kit, spec, door);
        synchronized (PLANS) {
            PLANS.put(key, plan);
        }
        return plan;
    }

    static void clearCache() {
        synchronized (PLANS) {
            PLANS.clear();
        }
    }

    private static Plan compute(Kit kit, CreatorSpec spec, int door) {
        List<CreatorPlan.PieceInfo> pieces = new ArrayList<>();
        Map<String, Integer> index = new HashMap<>();
        for (PieceDefinition piece : kit.pieces()) {
            if (pieces.size() < 64) {
                index.put(piece.id(), pieces.size());
                pieces.add(new CreatorPlan.PieceInfo(piece.id(), piece.kind().ordinal()));
            }
        }
        List<String> problems = spec.problems(kit);
        if (!problems.isEmpty()) {
            return new Plan(pieces, false, spec.seed(), List.of(), List.of(), -1, List.of(), List.of(),
                    String.join(" ; ", problems));
        }
        if (spec.mode() != CreatorSpec.Mode.MANUAL) {
            try {
                Layout layout = CreatorAssembly.layout(kit, spec, spec.seed());
                return new Plan(pieces, true, layout.seed(), rooms(layout.pieces(), index), List.of(), -1, List.of(),
                        icons(layout.pieces()), "");
            } catch (GenerationException e) {
                return new Plan(pieces, false, spec.seed(), List.of(), List.of(), -1, List.of(), List.of(),
                        e.getMessage());
            }
        }
        ManualAssembler.State state = ManualAssembler.replay(kit, spec);
        List<CreatorPlan.Door> doors = new ArrayList<>();
        for (ManualAssembler.Door d : state.doors()) {
            if (doors.size() >= CreatorPlan.MAX_ROOMS) {
                break;
            }
            Cell t = d.target();
            doors.add(new CreatorPlan.Door(d.piece(), d.exit(), t.x(), t.y(), t.z(), d.side().ordinal()));
        }
        List<CreatorPlan.Choice> choices = new ArrayList<>();
        int chosen = door >= 0 && door < state.doors().size() ? door : -1;
        if (chosen >= 0) {
            for (ManualAssembler.Candidate c : ManualAssembler.candidates(kit, state, state.doors().get(chosen),
                    spec.bossPiece())) {
                Integer piece = index.get(c.piece());
                if (piece != null && choices.size() < CreatorPlan.MAX_ROOMS) {
                    choices.add(new CreatorPlan.Choice(piece, c.rotation(), c.entry()));
                }
            }
        }
        String problem = state.problem();
        if (problem.isEmpty() && !state.bossPlaced()) {
            problem = "arcadia_dungeon.creator.need_boss";
        }
        return new Plan(pieces, problem.isEmpty(), spec.seed(), rooms(state.placed(), index), doors, chosen, choices,
                icons(state.placed()), problem);
    }

    private static List<CreatorPlan.Room> rooms(List<PlacedPiece> placed, Map<String, Integer> index) {
        List<CreatorPlan.Room> rooms = new ArrayList<>();
        for (PlacedPiece p : placed) {
            if (rooms.size() >= CreatorPlan.MAX_ROOMS) {
                break;
            }
            Cell size = Grid.rotateSize(p.definition().size(), p.rotation());
            rooms.add(new CreatorPlan.Room(index.getOrDefault(p.definition().id(), -1), p.rotation(), p.origin().x(),
                    p.origin().y(), p.origin().z(), size.x(), size.y(), size.z(), p.depth(), p.parent()));
        }
        return rooms;
    }

    /** Icônes des marqueurs (schéma 2) et des points nommés (schéma 1), en blocs relatifs à l'origine du donjon. */
    static List<CreatorPlan.Icon> icons(List<PlacedPiece> placed) {
        List<CreatorPlan.Icon> icons = new ArrayList<>();
        for (PlacedPiece p : placed) {
            points(icons, p, Points.PLAYER_SPAWNS, CreatorPlan.ICON_START, 1);
            points(icons, p, Points.WAVE_SPAWNS, CreatorPlan.ICON_ENEMY, 4);
            points(icons, p, Points.BOSS_SPAWNS, CreatorPlan.ICON_BOSS, 1);
            points(icons, p, Points.CHESTS, CreatorPlan.ICON_CHEST, 8);
            for (Marker marker : p.markers()) {
                int type = type(marker);
                if (type >= 0 && icons.size() < CreatorPlan.MAX_ICONS) {
                    BlockPoint at = marker.min();
                    icons.add(new CreatorPlan.Icon(type, at.x(), at.y(), at.z()));
                }
            }
        }
        return icons;
    }

    private static void points(List<CreatorPlan.Icon> icons, PlacedPiece piece, String name, int type, int max) {
        List<BlockPoint> points = piece.points(name);
        for (int i = 0; i < points.size() && i < max && icons.size() < CreatorPlan.MAX_ICONS; i++) {
            BlockPoint at = points.get(i);
            icons.add(new CreatorPlan.Icon(type, at.x(), at.y(), at.z()));
        }
    }

    private static int type(Marker marker) {
        return switch (marker.type()) {
            case MOB_SPAWN, WAVE_TRIGGER -> CreatorPlan.ICON_ENEMY;
            case BOSS_SPAWN -> CreatorPlan.ICON_BOSS;
            case CHEST -> CreatorPlan.ICON_CHEST;
            case REST_POINT -> CreatorPlan.ICON_REST;
            case ARROW_TRAP, SPIKE_TRAP, FIRE_JET, PIT, TRAP -> CreatorPlan.ICON_TRAP;
            default -> -1;
        };
    }
}
