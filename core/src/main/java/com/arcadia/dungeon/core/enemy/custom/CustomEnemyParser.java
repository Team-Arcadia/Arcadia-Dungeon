package com.arcadia.dungeon.core.enemy.custom;

import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.json.JsonFields;
import com.arcadia.dungeon.core.model.BodyShape;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.model.Problem;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Lit le JSON d'un ennemi générique ({@code dungeon_custom_enemy}). Toute valeur hors bornes devient une
 * {@code DataException} explicite ; les statistiques ont les bornes d'{@code EnemyParser}. Le plafond de taille, l'ordre
 * des seuils et les renforts sont vérifiés ici aussi ({@link CustomEnemyValidator}) ; le contenu publié (modèle,
 * actions, renforts existants) est jugé par le serveur.
 *
 * <p>Facultatifs : {@code xp} (0), {@code loot_chance} (1), {@code scale}/{@code box_width}/{@code box_height},
 * {@code movement} (corps à corps, garde [0, 2], rotation 10°/tick), {@code boss} ; par attaque {@code action}
 * (vide : coup au contact), {@code radius} (1,5), {@code damage} (1), {@code weight} (1), {@code phases} (toutes),
 * {@code needs_sight} (faux), {@code clip} ({@code attack_<id>}) ; par phase {@code clip}, {@code clip_ticks} (0),
 * {@code invulnerable_ticks} (0), {@code reinforcements}, {@code speed_factor} (1).
 */
public final class CustomEnemyParser {

    private CustomEnemyParser() {}

    /** @param id identifiant complet donné par le chemin du fichier */
    public static CustomEnemyDefinition parse(String id, String json) {
        return JsonFields.document(json, CustomEnemyDefinition.SCHEMA_VERSION, root -> {
            String name = root.string("name");
            if (name.isBlank() || name.length() > CustomEnemyDefinition.MAX_NAME
                    || !name.equals(ModelLimits.cleanLabel(name))) {
                throw root.error("name", Problem.of("custom_enemy_name", CustomEnemyDefinition.MAX_NAME));
            }
            String model = root.string("model");
            if (!ModelLimits.usable(model)) {
                throw root.error("model", Problem.of("enemy_model_invalid", model));
            }
            BodyShape body = BodyShape.read(root, model);
            String size = CustomEnemyValidator.sizeProblem(body);
            if (size != null) {
                throw root.error(size.startsWith("custom_enemy_width") ? "box_width" : "box_height", size);
            }
            double health = bounded(root, "health", 1, 4096);
            double damage = bounded(root, "damage", 0, 256);
            double armor = bounded(root, "armor", 0, 30);
            double speed = bounded(root, "speed", 0.05, 1);
            double knockback = bounded(root, "knockback_resistance", 0, 1);
            double follow = bounded(root, "follow_range", 4, 64);
            int xp = root.has("xp") ? ticks(root, "xp", 0, EnemyDefinition.MAX_XP) : 0;
            double loot = root.has("loot_chance") ? bounded(root, "loot_chance", 0, 1) : 1;
            CustomEnemyDefinition.Movement movement = root.has("movement")
                    ? root.object("movement", CustomEnemyParser::movement) : CustomEnemyDefinition.Movement.DEFAULT;
            CustomEnemyDefinition.Boss boss = root.has("boss") ? root.object("boss", CustomEnemyParser::boss) : null;
            int phaseCount = boss == null ? 1 : 1 + boss.phases().size();
            List<CustomEnemyDefinition.Attack> attacks = root.objects("attacks", o -> attack(o, phaseCount));
            if (attacks.isEmpty() || attacks.size() > CustomEnemyDefinition.MAX_ATTACKS) {
                throw root.error("attacks", Problem.of("custom_enemy_attack_count", 1,
                        CustomEnemyDefinition.MAX_ATTACKS, attacks.size()));
            }
            Set<String> names = new HashSet<>();
            for (CustomEnemyDefinition.Attack attack : attacks) {
                if (!names.add(attack.id())) {
                    throw root.error("attacks", Problem.of("enemy_attack_duplicate", attack.id()));
                }
            }
            return new CustomEnemyDefinition(id, name, model, body, health, damage, armor, speed, knockback, follow,
                    xp, loot, movement, attacks, boss);
        });
    }

    private static CustomEnemyDefinition.Movement movement(JsonFields o) {
        String text = o.string("style");
        CustomEnemyDefinition.Style style = null;
        for (CustomEnemyDefinition.Style s : CustomEnemyDefinition.Style.values()) {
            if (s.id().equals(text)) {
                style = s;
            }
        }
        if (style == null) {
            throw o.error("style", Problem.of("custom_enemy_style", text));
        }
        double[] keep = pair(o, "keep", CustomEnemyDefinition.Movement.MAX_KEEP);
        boolean strafe = o.has("strafe") && o.bool("strafe");
        double turn = o.has("turn_speed") ? bounded(o, "turn_speed", CustomEnemyDefinition.Movement.MIN_TURN,
                CustomEnemyDefinition.Movement.MAX_TURN) : CustomEnemyDefinition.Movement.DEFAULT.turnSpeed();
        return new CustomEnemyDefinition.Movement(style, keep[0], keep[1], strafe, turn);
    }

    private static CustomEnemyDefinition.Attack attack(JsonFields o, int phaseCount) {
        String id = o.string("id");
        if (!ModelLimits.validName(id)) {
            throw o.error("id", Problem.of("custom_enemy_attack_id", id));
        }
        String action = "";
        if (o.has("action")) {
            action = o.string("action");
            if (!FxEffectLimits.validId(action)) {
                throw o.error("action", Problem.of("custom_enemy_action_invalid", action));
            }
        }
        int windup = ticks(o, "windup_ticks", EnemyAttack.MIN_WINDUP, EnemyAttack.MAX_TICKS);
        int recover = ticks(o, "recover_ticks", 0, EnemyAttack.MAX_TICKS);
        int cooldown = ticks(o, "cooldown_ticks", 0, EnemyAttack.MAX_TICKS);
        double[] range = pair(o, "range", EnemyAttack.MAX_RANGE);
        double radius = o.has("radius") ? bounded(o, "radius", 0.25, 16)
                : CustomEnemyDefinition.Attack.DEFAULT_RADIUS;
        double damage = o.has("damage") ? bounded(o, "damage", 0, 16) : CustomEnemyDefinition.Attack.DEFAULT_DAMAGE;
        int weight = o.has("weight") ? ticks(o, "weight", 1, CustomEnemyDefinition.MAX_WEIGHT) : 1;
        List<Integer> phases = new ArrayList<>();
        if (o.has("phases")) {
            for (double value : o.numberList("phases")) {
                int phase = (int) value;
                if (phase != value || phase < 1 || phase > phaseCount || phases.contains(phase)) {
                    throw o.error("phases", Problem.of("custom_enemy_attack_phase", id, value, phaseCount));
                }
                phases.add(phase);
            }
        }
        boolean sight = o.has("needs_sight") && o.bool("needs_sight");
        String clip = o.has("clip") ? clip(o, "clip") : "";
        return new CustomEnemyDefinition.Attack(id, action, windup, recover, cooldown, range[0], range[1], radius,
                damage, weight, phases, sight, clip);
    }

    private static CustomEnemyDefinition.Boss boss(JsonFields o) {
        String bar = o.has("bar") ? o.string("bar").toLowerCase(Locale.ROOT) : "red";
        if (!CustomEnemyDefinition.BARS.contains(bar)) {
            throw o.error("bar", Problem.of("custom_enemy_bar", bar));
        }
        String intro = o.has("intro_clip") ? clip(o, "intro_clip") : "";
        List<CustomEnemyDefinition.Phase> phases = o.has("phases")
                ? o.objects("phases", CustomEnemyParser::phase) : List.of();
        if (phases.size() > CustomEnemyDefinition.MAX_THRESHOLDS) {
            throw o.error("phases", Problem.of("custom_enemy_phase_count", CustomEnemyDefinition.MAX_THRESHOLDS,
                    phases.size()));
        }
        double previous = 1;
        int total = 0;
        for (CustomEnemyDefinition.Phase phase : phases) {
            String problem = CustomEnemyValidator.thresholdProblem(previous, phase.at());
            if (problem != null) {
                throw o.error("phases", problem);
            }
            previous = phase.at();
            total += phase.reinforcementCount();
        }
        if (total > CustomEnemyDefinition.MAX_REINFORCEMENTS) {
            throw o.error("phases", Problem.of("custom_enemy_reinforcements",
                    CustomEnemyDefinition.MAX_REINFORCEMENTS, total));
        }
        return new CustomEnemyDefinition.Boss(bar, intro, phases);
    }

    private static CustomEnemyDefinition.Phase phase(JsonFields o) {
        double at = o.number("at");
        String threshold = CustomEnemyValidator.thresholdProblem(1, at);
        if (threshold != null) {
            throw o.error("at", threshold);
        }
        String clip = o.has("clip") ? clip(o, "clip") : "";
        // Clip posé sans durée (formulaire du hub) : durée par défaut, sinon il ne jouerait jamais (audit M-3).
        int clipTicks = o.has("clip_ticks") ? ticks(o, "clip_ticks", 0, CustomEnemyDefinition.Phase.MAX_TICKS)
                : clip.isEmpty() ? 0 : CustomEnemyDefinition.Phase.DEFAULT_CLIP_TICKS;
        int invulnerable = o.has("invulnerable_ticks")
                ? ticks(o, "invulnerable_ticks", 0, CustomEnemyDefinition.Phase.MAX_TICKS) : 0;
        List<CustomEnemyDefinition.Reinforcement> reinforcements = o.has("reinforcements")
                ? o.objects("reinforcements", CustomEnemyParser::reinforcement) : List.of();
        int count = 0;
        for (CustomEnemyDefinition.Reinforcement r : reinforcements) {
            count += r.count();
        }
        if (count > CustomEnemyDefinition.MAX_PHASE_REINFORCEMENTS) {
            throw o.error("reinforcements", Problem.of("custom_enemy_phase_reinforcements",
                    CustomEnemyDefinition.MAX_PHASE_REINFORCEMENTS, count));
        }
        double speed = o.has("speed_factor") ? bounded(o, "speed_factor", CustomEnemyDefinition.Phase.MIN_SPEED,
                CustomEnemyDefinition.Phase.MAX_SPEED) : 1;
        return new CustomEnemyDefinition.Phase(at, clip, clipTicks, invulnerable, reinforcements, speed);
    }

    private static CustomEnemyDefinition.Reinforcement reinforcement(JsonFields o) {
        String entity = o.string("entity");
        if (!CustomEnemyValidator.validKey(entity)) {
            throw o.error("entity", Problem.of("custom_enemy_entity_invalid", entity));
        }
        int count = ticks(o, "count", 1, CustomEnemyDefinition.MAX_PHASE_REINFORCEMENTS);
        return new CustomEnemyDefinition.Reinforcement(entity, count);
    }

    private static String clip(JsonFields o, String name) {
        String clip = o.string(name);
        if (!ModelLimits.validName(clip)) {
            throw o.error(name, Problem.of("custom_enemy_clip_invalid", clip));
        }
        return clip;
    }

    /** Couple {@code [min, max]} entre 0 et {@code max}, min ≤ max. */
    private static double[] pair(JsonFields o, String name, double max) {
        List<Double> values = o.numberList(name);
        if (values.size() != 2) {
            throw o.error(name, Problem.of("custom_enemy_pair", values.size()));
        }
        double low = values.get(0);
        double high = values.get(1);
        if (low < 0 || high > max || low > high) {
            throw o.error(name, Problem.of("custom_enemy_pair_range", 0, max, low, high));
        }
        return new double[] {low, high};
    }

    private static int ticks(JsonFields o, String name, int min, int max) {
        int value = o.integer(name);
        if (value < min || value > max) {
            throw o.error(name, Problem.of("json_range", min, max, value));
        }
        return value;
    }

    private static double bounded(JsonFields o, String name, double min, double max) {
        double value = o.number(name);
        if (value < min || value > max) {
            throw o.error(name, Problem.of("json_range", min, max, value));
        }
        return value;
    }
}
