package com.arcadia.dungeon.core.enemy.custom;

import com.arcadia.dungeon.core.model.BodyShape;
import com.arcadia.dungeon.core.model.Problem;

import java.util.ArrayList;
import java.util.List;

/**
 * Règles d'un ennemi générique qui dépassent un champ seul : plafond de taille, ordre des seuils, phases des attaques,
 * renforts, et ce que seul le serveur peut juger (modèle et actions publiés, renforts existants et non boss).
 * {@link CustomEnemyParser} applique les règles internes à la lecture ; {@link #problems} les reprend toutes, plus
 * celles du contenu, pour une définition venue d'ailleurs (édition en jeu, MCP, démarrage du serveur).
 */
public final class CustomEnemyValidator {

    private CustomEnemyValidator() {}

    /** Ce qu'un ennemi est pour le serveur, vu par sa clé. */
    public enum EnemyKind {
        /** Ennemi ordinaire (codé ou générique sans phases de boss). */
        ENEMY,
        /** Boss : interdit comme renfort (pas de boucle de renforts). */
        BOSS
    }

    /** Contenu publié, fourni par le serveur. */
    public interface Content {
        boolean modelPublished(String model);

        boolean actionPublished(String action);

        /** @return nature de l'ennemi de clé {@code key} ({@code custom:<id>} ou id d'entité), {@code null} s'il n'existe pas */
        EnemyKind enemy(String key);
    }

    /** @return raison du refus si le corps dépasse le plafond effectif des génériques, {@code null} sinon */
    public static String sizeProblem(BodyShape body) {
        double height = body.height() * body.scale();
        if (height > CustomEnemyDefinition.MAX_HEIGHT) {
            return Problem.of("custom_enemy_height", CustomEnemyDefinition.MAX_HEIGHT, height);
        }
        double width = body.width() * body.scale();
        if (width > CustomEnemyDefinition.MAX_WIDTH) {
            return Problem.of("custom_enemy_width", CustomEnemyDefinition.MAX_WIDTH, width);
        }
        return null;
    }

    /**
     * @param previous seuil précédent (1 pour le premier)
     * @return raison du refus si le seuil {@code at} n'est pas dans ]0, 1[ ou ne descend pas, {@code null} sinon
     */
    public static String thresholdProblem(double previous, double at) {
        if (!(at > 0 && at < 1)) {
            return Problem.of("custom_enemy_threshold", at);
        }
        if (at >= previous) {
            return Problem.of("custom_enemy_phase_order", previous, at);
        }
        return null;
    }

    /** Clé d'ennemi bien formée : {@code ns:chemin} ou {@code custom:ns:chemin}. */
    public static boolean validKey(String key) {
        if (key == null || key.isEmpty() || key.length() > 96) {
            return false;
        }
        String id = key.startsWith(CustomEnemyDefinition.KEY_PREFIX)
                ? key.substring(CustomEnemyDefinition.KEY_PREFIX.length()) : key;
        int colon = id.indexOf(':');
        if (colon <= 0 || colon == id.length() - 1) {
            return false;
        }
        String ns = id.substring(0, colon);
        String path = id.substring(colon + 1);
        for (int i = 0; i < ns.length(); i++) {
            char c = ns.charAt(i);
            if (!(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '-' || c == '.')) {
                return false;
            }
        }
        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            if (!(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '-' || c == '.' || c == '/')) {
                return false;
            }
        }
        return true;
    }

    /** Règles internes (sans le contenu publié). Liste vide : définition saine. */
    public static List<String> problems(CustomEnemyDefinition d) {
        List<String> out = new ArrayList<>();
        String size = sizeProblem(d.body());
        if (size != null) {
            out.add(size);
        }
        int count = d.attacks().size();
        if (count < 1 || count > CustomEnemyDefinition.MAX_ATTACKS) {
            out.add(Problem.of("custom_enemy_attack_count", 1, CustomEnemyDefinition.MAX_ATTACKS, count));
        }
        int phases = d.phaseCount();
        for (CustomEnemyDefinition.Attack attack : d.attacks()) {
            for (int phase : attack.phases()) {
                if (phase < 1 || phase > phases) {
                    out.add(Problem.of("custom_enemy_attack_phase", attack.id(), phase, phases));
                }
            }
        }
        if (d.boss() != null) {
            List<CustomEnemyDefinition.Phase> list = d.boss().phases();
            if (list.size() > CustomEnemyDefinition.MAX_THRESHOLDS) {
                out.add(Problem.of("custom_enemy_phase_count", CustomEnemyDefinition.MAX_THRESHOLDS, list.size()));
            }
            double previous = 1;
            for (CustomEnemyDefinition.Phase phase : list) {
                String problem = thresholdProblem(previous, phase.at());
                if (problem != null) {
                    out.add(problem);
                }
                previous = phase.at();
                if (phase.reinforcementCount() > CustomEnemyDefinition.MAX_PHASE_REINFORCEMENTS) {
                    out.add(Problem.of("custom_enemy_phase_reinforcements",
                            CustomEnemyDefinition.MAX_PHASE_REINFORCEMENTS, phase.reinforcementCount()));
                }
            }
            int total = d.boss().totalReinforcements();
            if (total > CustomEnemyDefinition.MAX_REINFORCEMENTS) {
                out.add(Problem.of("custom_enemy_reinforcements", CustomEnemyDefinition.MAX_REINFORCEMENTS, total));
            }
        }
        return out;
    }

    /**
     * Toutes les règles, contenu publié compris : modèle et actions publiés, renforts existants, ni boss ni le
     * générique lui-même. Liste vide : définition acceptable.
     */
    public static List<String> problems(CustomEnemyDefinition d, Content content) {
        List<String> out = problems(d);
        if (!content.modelPublished(d.model())) {
            out.add(Problem.of("custom_enemy_model_missing", d.model()));
        }
        for (CustomEnemyDefinition.Attack attack : d.attacks()) {
            if (attack.hasAction() && !content.actionPublished(attack.action())) {
                out.add(Problem.of("custom_enemy_action_missing", attack.id(), attack.action()));
            }
        }
        if (d.boss() != null) {
            for (CustomEnemyDefinition.Phase phase : d.boss().phases()) {
                for (CustomEnemyDefinition.Reinforcement r : phase.reinforcements()) {
                    if (r.entity().equals(d.key())) {
                        out.add(Problem.of("custom_enemy_entity_boss", r.entity()));
                        continue;
                    }
                    EnemyKind kind = content.enemy(r.entity());
                    if (kind == null) {
                        out.add(Problem.of("custom_enemy_entity_missing", r.entity()));
                    } else if (kind == EnemyKind.BOSS) {
                        out.add(Problem.of("custom_enemy_entity_boss", r.entity()));
                    }
                }
            }
        }
        return out;
    }
}
