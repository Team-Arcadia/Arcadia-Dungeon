package com.arcadia.dungeon.core.enemy;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/** Écrit un ennemi au format de {@code dungeon_enemy}, relu à l'identique par {@link EnemyParser}. */
public final class EnemyWriter {

    private EnemyWriter() {}

    public static JsonObject json(EnemyDefinition d) {
        JsonObject root = new JsonObject();
        root.addProperty("schema_version", 1);
        root.addProperty("health", d.health());
        root.addProperty("damage", d.damage());
        root.addProperty("armor", d.armor());
        root.addProperty("speed", d.speed());
        root.addProperty("knockback_resistance", d.knockback());
        root.addProperty("follow_range", d.followRange());
        root.addProperty("xp", d.xp());
        root.addProperty("loot_chance", d.lootChance());
        if (!d.model().isEmpty()) {
            root.addProperty("model", d.model());
        }
        d.body().write(root);
        JsonArray attacks = new JsonArray();
        for (EnemyAttack a : d.attacks()) {
            JsonObject o = new JsonObject();
            o.addProperty("id", a.id());
            o.addProperty("enabled", a.enabled());
            o.addProperty("windup_ticks", a.windupTicks());
            o.addProperty("recover_ticks", a.recoverTicks());
            o.addProperty("cooldown_ticks", a.cooldownTicks());
            o.addProperty("range", a.range());
            o.addProperty("radius", a.radius());
            o.addProperty("damage", a.damage());
            attacks.add(o);
        }
        root.add("attacks", attacks);
        return root;
    }

    public static String write(EnemyDefinition d) {
        return json(d).toString();
    }
}
