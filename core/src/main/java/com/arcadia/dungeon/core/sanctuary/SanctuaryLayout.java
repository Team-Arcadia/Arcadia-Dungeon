package com.arcadia.dungeon.core.sanctuary;

import com.arcadia.dungeon.core.json.Identifiers;
import com.arcadia.dungeon.core.json.JsonFields;
import com.arcadia.dungeon.core.model.Problem;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Plan du lieu central ({@code dungeon_sanctuary/<id>.json}, écrit par {@code tools/sanctuary/generate_sanctuary.py}) :
 * structure à poser, taille, point d'arrivée et place des personnages. Coordonnées relatives à l'origine de la
 * structure (coin nord-ouest du bas).
 *
 * @param yaw orientation, en degrés Minecraft (0 : sud, 180 : nord)
 */
public record SanctuaryLayout(String id, String structure, int[] size, Point arrival, List<Npc> npcs) {

    private static final int SCHEMA_VERSION = 1;
    private static final int MAX_SIZE = 96;

    /** Un point et une orientation. */
    public record Point(double x, double y, double z, float yaw) {}

    /** Un personnage et sa place. */
    public record Npc(NpcRole role, Point at) {}

    public SanctuaryLayout {
        size = size.clone();
        npcs = List.copyOf(npcs);
    }

    @Override
    public int[] size() {
        return size.clone();
    }

    /** Vrai si le point (relatif) est dans la structure. */
    public boolean contains(double x, double y, double z) {
        return x >= 0 && y >= 0 && z >= 0 && x < size[0] && y < size[1] && z < size[2];
    }

    public static SanctuaryLayout parse(String id, String json) {
        return JsonFields.document(json, SCHEMA_VERSION, root -> {
            String structure = root.string("structure");
            if (!Identifiers.isNamespaced(structure)) {
                throw root.error("structure", Problem.of("sanctuary_id_expected", structure));
            }
            int[] size = root.object("size", o -> new int[] {side(o, "x"), side(o, "y"), side(o, "z")});
            Point arrival = root.object("arrival", o -> point(o, size));
            Set<NpcRole> seen = EnumSet.noneOf(NpcRole.class);
            List<Npc> npcs = root.objects("npcs", o -> {
                NpcRole role = NpcRole.byId(o.string("role"));
                if (role == null) {
                    throw o.error("role", Problem.of("sanctuary_role_unknown"));
                }
                if (!seen.add(role)) {
                    throw o.error("role", Problem.of("sanctuary_role_duplicate", role.id()));
                }
                return new Npc(role, point(o, size));
            });
            return new SanctuaryLayout(id, structure, size, arrival, npcs);
        });
    }

    private static int side(JsonFields o, String name) {
        int value = o.integer(name);
        if (value < 1 || value > MAX_SIZE) {
            throw o.error(name, Problem.of("sanctuary_side_range", MAX_SIZE, value));
        }
        return value;
    }

    private static Point point(JsonFields o, int[] size) {
        double x = o.number("x");
        double y = o.number("y");
        double z = o.number("z");
        double yaw = o.number("yaw");
        if (x < 0 || y < 0 || z < 0 || x >= size[0] || y >= size[1] || z >= size[2]) {
            throw o.error("x", Problem.of("sanctuary_point_outside"));
        }
        if (yaw < -360 || yaw > 360) {
            throw o.error("yaw", Problem.of("sanctuary_yaw_range"));
        }
        return new Point(x, y, z, (float) yaw);
    }
}
