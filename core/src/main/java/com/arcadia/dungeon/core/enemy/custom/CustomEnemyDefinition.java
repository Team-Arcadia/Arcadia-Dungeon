package com.arcadia.dungeon.core.enemy.custom;

import com.arcadia.dungeon.core.model.BodyShape;

import java.util.List;
import java.util.Optional;

/**
 * Ennemi générique entièrement en données, lu dans {@code data/<ns>/dungeon_custom_enemy/<id>.json} : il porte un
 * modèle de l'Atelier, ses statistiques, son déplacement, ses attaques (chacune liée ou non à une action composée) et,
 * s'il est un boss, ses phases. Aucune géométrie ni pose Java : tout vient des données.
 *
 * @param id          identifiant complet donné par le chemin du fichier ({@code arcadia_dungeon:astral_colossus})
 * @param name        nom affiché
 * @param model       identifiant du modèle publié qui l'habille (obligatoire)
 * @param body        échelle et boîte de collision ; hauteur × échelle ≤ {@link #MAX_HEIGHT}, largeur × échelle ≤
 *                    {@link #MAX_WIDTH}
 * @param damage      dégâts de base ; ceux d'une action liée sont ceux de ses formes de coup multipliés par cette valeur
 * @param xp          orbes d'expérience lâchés à la mort sous les coups d'un joueur
 * @param lootChance  chance qu'un ennemi vaincu en partie fasse tirer son butin (0 à 1)
 * @param boss        phases et barre du boss ; {@code null} : ennemi ordinaire
 */
public record CustomEnemyDefinition(String id, String name, String model, BodyShape body, double health,
                                    double damage, double armor, double speed, double knockback, double followRange,
                                    int xp, double lootChance, Movement movement, List<Attack> attacks, Boss boss) {

    public static final int SCHEMA_VERSION = 1;
    /** Préfixe de la clé d'ennemi d'un générique ({@code custom:<id>}), partout où un id d'entité est attendu. */
    public static final String KEY_PREFIX = "custom:";
    /** Plafond effectif de hauteur d'un générique, en blocs (boîte × échelle). */
    public static final double MAX_HEIGHT = 12;
    /** Plafond effectif de largeur d'un générique, en blocs (boîte × échelle). */
    public static final double MAX_WIDTH = 6;
    public static final int MAX_ATTACKS = 12;
    public static final int MAX_WEIGHT = 100;
    public static final int MAX_THRESHOLDS = 4;
    public static final int MAX_PHASE_REINFORCEMENTS = 8;
    public static final int MAX_REINFORCEMENTS = 24;
    public static final int MAX_NAME = 48;
    /** Couleurs de barre de boss permises (celles du jeu). */
    public static final List<String> BARS = List.of("pink", "blue", "red", "green", "yellow", "purple", "white");

    public CustomEnemyDefinition {
        attacks = List.copyOf(attacks);
        body = body == null ? BodyShape.NONE : body;
        movement = movement == null ? Movement.DEFAULT : movement;
    }

    /** Clé d'ennemi de ce générique ({@code custom:<id>}). */
    public String key() {
        return KEY_PREFIX + id;
    }

    public boolean isBoss() {
        return boss != null;
    }

    /** Nombre de phases : 1 plus le nombre de seuils du boss. */
    public int phaseCount() {
        return boss == null ? 1 : 1 + boss.phases().size();
    }

    public Optional<Attack> attack(String attackId) {
        for (Attack attack : attacks) {
            if (attack.id().equals(attackId)) {
                return Optional.of(attack);
            }
        }
        return Optional.empty();
    }

    /** Hauteur effective en blocs (boîte × échelle), 0 si la boîte est celle du type. */
    public double effectiveHeight() {
        return body.height() * body.scale();
    }

    /** Largeur effective en blocs (boîte × échelle), 0 si la boîte est celle du type. */
    public double effectiveWidth() {
        return body.width() * body.scale();
    }

    /** Manière de tenir la distance avec la cible. */
    public enum Style {
        /** Avance jusqu'à {@code keep.max}. */
        MELEE,
        /** Garde {@code [keep.min, keep.max]}, recule sous {@code keep.min}. */
        RANGED,
        /** Distance donnée par l'attaque la plus lourde parmi celles qui seront prêtes. */
        MIXED;

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * @param keepMin   distance sous laquelle un tireur recule, en blocs
     * @param keepMax   distance jusqu'à laquelle il avance, en blocs
     * @param strafe    vrai : le tireur se déplace de côté en gardant sa distance
     * @param turnSpeed rotation maximale du corps, en degrés par tick
     */
    public record Movement(Style style, double keepMin, double keepMax, boolean strafe, double turnSpeed) {
        public static final double MAX_KEEP = 48;
        public static final double MIN_TURN = 1;
        public static final double MAX_TURN = 180;
        public static final Movement DEFAULT = new Movement(Style.MELEE, 0, 2, false, 10);
    }

    /**
     * Une attaque : anticipation, coup, reprise, puis recharge. Liée à une action composée, celle-ci démarre au coup
     * et porte formes, effets et dégâts ; sans action, c'est un coup au contact générique ({@code radius},
     * {@code damage}).
     *
     * @param action   identifiant de l'action composée publiée ; vide : coup au contact générique
     * @param rangeMin distance minimale à la cible pour la tenter, en blocs
     * @param rangeMax distance maximale à la cible pour la tenter, en blocs
     * @param radius   rayon du coup au contact générique, en blocs
     * @param damage   multiplicateur des dégâts de l'ennemi pour le coup au contact générique
     * @param weight   poids au tirage parmi les attaques prêtes (1 à {@value CustomEnemyDefinition#MAX_WEIGHT})
     * @param phases   phases où elle est permise (1 = la première) ; vide : toutes
     * @param clip     état animé joué pendant l'attaque ; vide : {@code attack_<id>}
     */
    public record Attack(String id, String action, int windupTicks, int recoverTicks, int cooldownTicks,
                         double rangeMin, double rangeMax, double radius, double damage, int weight,
                         List<Integer> phases, boolean needsSight, String clip) {

        public static final double DEFAULT_RADIUS = 1.5;
        public static final double DEFAULT_DAMAGE = 1;

        public Attack {
            action = action == null ? "" : action;
            clip = clip == null ? "" : clip;
            phases = List.copyOf(phases);
        }

        public boolean hasAction() {
            return !action.isEmpty();
        }

        /** Clip joué : celui donné, sinon {@code attack_<id>}. */
        public String clipOrDefault() {
            return clip.isEmpty() ? "attack_" + id : clip;
        }

        /** Vrai si l'attaque est permise dans la phase {@code phase} (1 = la première). */
        public boolean inPhase(int phase) {
            return phases.isEmpty() || phases.contains(phase);
        }
    }

    /**
     * @param bar       couleur de la barre de boss ({@link CustomEnemyDefinition#BARS})
     * @param introClip état animé de l'entrée en scène ; vide : aucune
     * @param phases    seuils de passage, en ordre décroissant de vie
     */
    public record Boss(String bar, String introClip, List<Phase> phases) {
        public Boss {
            introClip = introClip == null ? "" : introClip;
            phases = List.copyOf(phases);
        }

        /** Renforts appelés sur tout le combat. */
        public int totalReinforcements() {
            int total = 0;
            for (Phase phase : phases) {
                total += phase.reinforcementCount();
            }
            return total;
        }
    }

    /**
     * Passage de phase, quand la vie tombe sous {@code at} (fraction de la vie maximale, dans ]0, 1[).
     *
     * @param clip              état animé joué au passage ; vide : aucun
     * @param clipTicks         durée du clip, en ticks
     * @param invulnerableTicks invulnérabilité au passage, en ticks
     * @param speedFactor       multiplicateur de vitesse à partir de cette phase
     */
    public record Phase(double at, String clip, int clipTicks, int invulnerableTicks,
                        List<Reinforcement> reinforcements, double speedFactor) {
        public static final int MAX_TICKS = 400;
        /** Durée d'un clip de phase posé sans {@code clip_ticks} (formulaire du hub). */
        public static final int DEFAULT_CLIP_TICKS = 40;
        public static final double MIN_SPEED = 0.25;
        public static final double MAX_SPEED = 4;

        public Phase {
            clip = clip == null ? "" : clip;
            reinforcements = List.copyOf(reinforcements);
        }

        public int reinforcementCount() {
            int total = 0;
            for (Reinforcement r : reinforcements) {
                total += r.count();
            }
            return total;
        }
    }

    /**
     * @param entity clé d'ennemi : id d'entité ({@code arcadia_dungeon:sanctum_soldier}) ou {@code custom:<id>}
     */
    public record Reinforcement(String entity, int count) {}
}
