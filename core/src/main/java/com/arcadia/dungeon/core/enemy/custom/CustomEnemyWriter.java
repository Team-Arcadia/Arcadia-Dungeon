package com.arcadia.dungeon.core.enemy.custom;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/** Écrit un ennemi générique au format de {@code dungeon_custom_enemy}, relu à l'identique par {@link CustomEnemyParser}. */
public final class CustomEnemyWriter {

    private CustomEnemyWriter() {}

    public static JsonObject json(CustomEnemyDefinition d) {
        JsonObject root = new JsonObject();
        root.addProperty("schema_version", CustomEnemyDefinition.SCHEMA_VERSION);
        root.addProperty("name", d.name());
        root.addProperty("model", d.model());
        d.body().write(root);
        root.addProperty("health", d.health());
        root.addProperty("damage", d.damage());
        root.addProperty("armor", d.armor());
        root.addProperty("speed", d.speed());
        root.addProperty("knockback_resistance", d.knockback());
        root.addProperty("follow_range", d.followRange());
        root.addProperty("xp", d.xp());
        root.addProperty("loot_chance", d.lootChance());

        CustomEnemyDefinition.Movement m = d.movement();
        JsonObject movement = new JsonObject();
        movement.addProperty("style", m.style().id());
        movement.add("keep", pair(m.keepMin(), m.keepMax()));
        movement.addProperty("strafe", m.strafe());
        movement.addProperty("turn_speed", m.turnSpeed());
        root.add("movement", movement);

        JsonArray attacks = new JsonArray();
        for (CustomEnemyDefinition.Attack a : d.attacks()) {
            JsonObject o = new JsonObject();
            o.addProperty("id", a.id());
            if (a.hasAction()) {
                o.addProperty("action", a.action());
            }
            o.addProperty("windup_ticks", a.windupTicks());
            o.addProperty("recover_ticks", a.recoverTicks());
            o.addProperty("cooldown_ticks", a.cooldownTicks());
            o.add("range", pair(a.rangeMin(), a.rangeMax()));
            o.addProperty("radius", a.radius());
            o.addProperty("damage", a.damage());
            o.addProperty("weight", a.weight());
            if (!a.phases().isEmpty()) {
                JsonArray phases = new JsonArray();
                a.phases().forEach(phases::add);
                o.add("phases", phases);
            }
            o.addProperty("needs_sight", a.needsSight());
            if (!a.clip().isEmpty()) {
                o.addProperty("clip", a.clip());
            }
            attacks.add(o);
        }
        root.add("attacks", attacks);

        if (d.boss() != null) {
            JsonObject boss = new JsonObject();
            boss.addProperty("bar", d.boss().bar());
            if (!d.boss().introClip().isEmpty()) {
                boss.addProperty("intro_clip", d.boss().introClip());
            }
            JsonArray phases = new JsonArray();
            for (CustomEnemyDefinition.Phase p : d.boss().phases()) {
                JsonObject o = new JsonObject();
                o.addProperty("at", p.at());
                if (!p.clip().isEmpty()) {
                    o.addProperty("clip", p.clip());
                }
                o.addProperty("clip_ticks", p.clipTicks());
                o.addProperty("invulnerable_ticks", p.invulnerableTicks());
                JsonArray reinforcements = new JsonArray();
                for (CustomEnemyDefinition.Reinforcement r : p.reinforcements()) {
                    JsonObject ro = new JsonObject();
                    ro.addProperty("entity", r.entity());
                    ro.addProperty("count", r.count());
                    reinforcements.add(ro);
                }
                o.add("reinforcements", reinforcements);
                o.addProperty("speed_factor", p.speedFactor());
                phases.add(o);
            }
            boss.add("phases", phases);
            root.add("boss", boss);
        }
        return root;
    }

    public static String write(CustomEnemyDefinition d) {
        return json(d).toString();
    }

    private static JsonArray pair(double low, double high) {
        JsonArray array = new JsonArray();
        array.add(low);
        array.add(high);
        return array;
    }
}
