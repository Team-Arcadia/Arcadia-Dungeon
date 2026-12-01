package com.arcadia.dungeon.core.dungeon;

import com.arcadia.dungeon.core.json.JsonFields;
import com.arcadia.dungeon.core.json.Ticks;

/**
 * Lit le JSON d'un donjon. Toute erreur devient une {@code DataException} explicite. Facultatifs : {@code difficulty}
 * (1, 1, 1), {@code rooms} (ceux du kit), {@code enabled} (vrai) et {@code atmosphere} (aucun : rendu habituel ;
 * dans le bloc, tout est facultatif sauf {@code sky}).
 */
public final class DungeonParser {

    private static final int SCHEMA_VERSION = 1;

    private DungeonParser() {}

    /** @param id identifiant complet donné par le chemin du fichier */
    public static DungeonDefinition parse(String id, String json) {
        return JsonFields.document(json, SCHEMA_VERSION, root -> new DungeonDefinition(
                id,
                root.string("name"),
                root.string("description"),
                root.string("kit"),
                root.object("players", o -> new PlayerRange(o.integer("min"), o.integer("max"))),
                root.integer("lives"),
                Ticks.fromSeconds(root.number("respawn_delay_seconds"), "respawn_delay_seconds"),
                Ticks.fromSeconds(root.number("max_duration_seconds"), "max_duration_seconds"),
                root.strings("blocked_commands"),
                root.objects("mob_groups", o -> new MobGroup(
                        o.string("entity"), o.integer("count"), o.integer("weight"))),
                root.object("per_extra_player", DungeonParser::scaling),
                root.object("per_depth", DungeonParser::scaling),
                root.object("boss", DungeonParser::boss),
                root.object("rewards", DungeonParser::rewards),
                root.has("difficulty") ? root.object("difficulty", o -> new Difficulty(
                        o.number("health"), o.number("damage"), o.number("loot"))) : Difficulty.NORMAL,
                root.has("rooms") ? root.object("rooms", o -> new RoomLimits(
                        o.integer("min"), o.integer("max"), o.integer("boss_depth"))) : RoomLimits.KIT,
                !root.has("enabled") || root.bool("enabled"),
                root.has("atmosphere") ? root.object("atmosphere", DungeonParser::atmosphere) : Atmosphere.NONE));
    }

    private static Atmosphere atmosphere(JsonFields o) {
        String sky = o.string("sky");
        return new Atmosphere(sky,
                o.has("fog_color") ? Atmosphere.color(o.string("fog_color")) : 0x8A95A8,
                o.has("fog_start") ? o.number("fog_start") : 24,
                o.has("fog_end") ? o.number("fog_end") : 160,
                o.has("sky_top") ? Atmosphere.color(o.string("sky_top")) : 0x1B2236,
                o.has("sky_horizon") ? Atmosphere.color(o.string("sky_horizon")) : 0xC98A5A,
                o.has("ambient_particles") ? o.string("ambient_particles") : Atmosphere.PARTICLES_NONE,
                o.has("altitude_fog") && o.bool("altitude_fog"));
    }

    private static Scaling scaling(JsonFields o) {
        return new Scaling(o.number("count"), o.number("health"), o.number("damage"));
    }

    private static BossDefinition boss(JsonFields o) {
        return new BossDefinition(o.string("entity"), o.string("name"), o.number("health"),
                o.number("damage"), o.number("scale"),
                o.object("phase_two", p -> new PhaseTwo(
                        p.number("health_threshold"),
                        p.objects("effects", e -> new EffectSpec(e.string("effect"), e.integer("amplifier"))),
                        p.objects("reinforcements", r -> new Reinforcement(
                                r.string("entity"), r.integer("count"))))));
    }

    private static RewardDefinition rewards(JsonFields o) {
        return new RewardDefinition(o.integer("xp_per_room"), o.integer("xp_boss"), o.integer("xp_victory"),
                o.number("defeat_xp_fraction"),
                o.objects("items", i -> new ItemReward(i.string("item"), i.integer("count"))));
    }
}
