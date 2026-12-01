package com.arcadia.dungeon.core.dungeon;

import com.arcadia.dungeon.core.json.Ticks;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/** Écrit un donjon au format de {@code dungeon}, relu à l'identique par {@link DungeonParser}. */
public final class DungeonWriter {

    private DungeonWriter() {}

    public static JsonObject json(DungeonDefinition d) {
        JsonObject root = new JsonObject();
        root.addProperty("schema_version", 1);
        root.addProperty("name", d.nameKey());
        root.addProperty("description", d.descriptionKey());
        root.addProperty("kit", d.kit());
        root.addProperty("enabled", d.enabled());
        JsonObject players = new JsonObject();
        players.addProperty("min", d.players().min());
        players.addProperty("max", d.players().max());
        root.add("players", players);
        root.addProperty("lives", d.lives());
        root.addProperty("respawn_delay_seconds", seconds(d.respawnDelayTicks()));
        root.addProperty("max_duration_seconds", seconds(d.maxDurationTicks()));
        JsonArray commands = new JsonArray();
        d.blockedCommands().forEach(commands::add);
        root.add("blocked_commands", commands);
        JsonArray groups = new JsonArray();
        for (MobGroup g : d.mobGroups()) {
            JsonObject o = new JsonObject();
            o.addProperty("entity", g.entity());
            o.addProperty("count", g.count());
            o.addProperty("weight", g.weight());
            groups.add(o);
        }
        root.add("mob_groups", groups);
        root.add("per_extra_player", scaling(d.perExtraPlayer()));
        root.add("per_depth", scaling(d.perDepth()));
        root.add("boss", boss(d.boss()));
        root.add("rewards", rewards(d.rewards()));
        JsonObject difficulty = new JsonObject();
        difficulty.addProperty("health", d.difficulty().health());
        difficulty.addProperty("damage", d.difficulty().damage());
        difficulty.addProperty("loot", d.difficulty().loot());
        root.add("difficulty", difficulty);
        if (!d.rooms().isKit()) {
            JsonObject rooms = new JsonObject();
            rooms.addProperty("min", d.rooms().minPieces());
            rooms.addProperty("max", d.rooms().maxPieces());
            rooms.addProperty("boss_depth", d.rooms().minBossDepth());
            root.add("rooms", rooms);
        }
        if (!d.atmosphere().isNone()) {
            Atmosphere a = d.atmosphere();
            JsonObject atmosphere = new JsonObject();
            atmosphere.addProperty("sky", a.sky());
            atmosphere.addProperty("fog_color", Atmosphere.hex(a.fogColor()));
            atmosphere.addProperty("fog_start", a.fogStart());
            atmosphere.addProperty("fog_end", a.fogEnd());
            atmosphere.addProperty("sky_top", Atmosphere.hex(a.skyTop()));
            atmosphere.addProperty("sky_horizon", Atmosphere.hex(a.skyHorizon()));
            atmosphere.addProperty("ambient_particles", a.ambientParticles());
            atmosphere.addProperty("altitude_fog", a.altitudeFog());
            root.add("atmosphere", atmosphere);
        }
        return root;
    }

    public static String write(DungeonDefinition d) {
        return json(d).toString();
    }

    private static double seconds(int ticks) {
        return ticks / (double) Ticks.PER_SECOND;
    }

    private static JsonObject scaling(Scaling s) {
        JsonObject o = new JsonObject();
        o.addProperty("count", s.count());
        o.addProperty("health", s.health());
        o.addProperty("damage", s.damage());
        return o;
    }

    private static JsonObject boss(BossDefinition b) {
        JsonObject o = new JsonObject();
        o.addProperty("entity", b.entity());
        o.addProperty("name", b.nameKey());
        o.addProperty("health", b.health());
        o.addProperty("damage", b.damage());
        o.addProperty("scale", b.scale());
        JsonObject phase = new JsonObject();
        phase.addProperty("health_threshold", b.phaseTwo().healthThreshold());
        JsonArray effects = new JsonArray();
        for (EffectSpec e : b.phaseTwo().effects()) {
            JsonObject eo = new JsonObject();
            eo.addProperty("effect", e.effect());
            eo.addProperty("amplifier", e.amplifier());
            effects.add(eo);
        }
        phase.add("effects", effects);
        JsonArray reinforcements = new JsonArray();
        for (Reinforcement r : b.phaseTwo().reinforcements()) {
            JsonObject ro = new JsonObject();
            ro.addProperty("entity", r.entity());
            ro.addProperty("count", r.count());
            reinforcements.add(ro);
        }
        phase.add("reinforcements", reinforcements);
        o.add("phase_two", phase);
        return o;
    }

    private static JsonObject rewards(RewardDefinition r) {
        JsonObject o = new JsonObject();
        o.addProperty("xp_per_room", r.xpPerRoom());
        o.addProperty("xp_boss", r.xpBoss());
        o.addProperty("xp_victory", r.xpVictory());
        o.addProperty("defeat_xp_fraction", r.defeatXpFraction());
        JsonArray items = new JsonArray();
        for (ItemReward item : r.items()) {
            JsonObject io = new JsonObject();
            io.addProperty("item", item.item());
            io.addProperty("count", item.count());
            items.add(io);
        }
        o.add("items", items);
        return o;
    }
}
