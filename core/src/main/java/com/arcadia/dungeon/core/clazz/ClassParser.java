package com.arcadia.dungeon.core.clazz;

import com.arcadia.dungeon.core.json.JsonFields;
import com.arcadia.dungeon.core.json.Ticks;

import com.arcadia.dungeon.core.model.Problem;
import java.util.Optional;

/** Lit le JSON d'une classe. Toute erreur devient une {@code DataException} explicite. */
public final class ClassParser {

    private static final int SCHEMA_VERSION = 1;

    private ClassParser() {}

    /** @param id identifiant complet donné par le chemin du fichier */
    public static ClassDefinition parse(String id, String json) {
        return JsonFields.document(json, SCHEMA_VERSION, root -> new ClassDefinition(
                id,
                root.string("name"),
                root.string("description"),
                root.object("stats", ClassParser::stats),
                root.objects("kit", ClassParser::entry),
                root.object("passive", ClassParser::passive),
                root.objects("skills", ClassParser::skill),
                root.has("basic_attack")
                        ? Optional.of(root.object("basic_attack", ClassParser::basicAttack))
                        : Optional.empty()));
    }

    private static ClassStats stats(JsonFields o) {
        return new ClassStats(o.number("health"), o.number("energy"), o.number("energy_regen"),
                o.number("health_per_level"), o.number("energy_per_level"));
    }

    private static KitEntry entry(JsonFields o) {
        return new KitEntry(o.string("item"), o.integer("count"), ItemSlot.parse(o.string("slot")));
    }

    private static PassiveDefinition passive(JsonFields o) {
        String id = o.string("effect");
        PassiveEffect effect = PassiveEffect.byId(id)
                .orElseThrow(() -> o.error("effect", Problem.of("class_passive_unknown", id)));
        return new PassiveDefinition(effect, o.numbers("params"));
    }

    private static BasicAttack basicAttack(JsonFields o) {
        String id = o.string("style");
        AttackStyle style = AttackStyle.byId(id)
                .orElseThrow(() -> o.error("style", Problem.of("class_attack_unknown", id)));
        return new BasicAttack(style, o.numbers("params"));
    }

    /** Une compétence ({@code effect}, {@code cost}, {@code cooldown_seconds}, {@code params}) ; sert aussi aux talents. */
    public static SkillDefinition skill(JsonFields o) {
        String id = o.string("effect");
        SkillEffect effect = SkillEffect.byId(id)
                .orElseThrow(() -> o.error("effect", Problem.of("class_skill_unknown", id)));
        return new SkillDefinition(effect, o.number("cost"),
                Ticks.fromSeconds(o.number("cooldown_seconds"), "cooldown_seconds"), o.numbers("params"));
    }
}
