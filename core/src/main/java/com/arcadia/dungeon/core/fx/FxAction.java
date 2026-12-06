package com.arcadia.dungeon.core.fx;

import java.util.List;
import java.util.Locale;

/**
 * Action composée (lot FX3) : une ligne de temps en ticks qui joue l'animation du lanceur, des effets, des sons, des
 * annonces, et des moments de dégâts (cercle, cône, ligne, projectile). Publiée comme un effet sous l'identifiant
 * {@value FxEffectLimits#ACTION_PREFIX}{@code <nom>} ; le serveur la joue seul (cibles, dégâts) ; le client n'en voit
 * que les effets et les sons. Lecture et écriture : {@link FxActionJson}. Fonctions pures, sans état.
 *
 * @param label     nom affiché
 * @param length    durée de l'action en ticks
 * @param anims     états d'animation du lanceur posés au temps {@code t}
 * @param effects   effets joués au temps {@code t}
 * @param sounds    sons joués au temps {@code t}
 * @param announces annonces (effets de zone) jouées au temps {@code t}, étirées jusqu'au coup lié
 * @param hits      moments de dégâts
 * @param binds     liaisons à une attaque d'ennemi ou à une compétence (ajout ou remplacement)
 */
public record FxAction(String label, int length, List<Anim> anims, List<Cue> effects, List<Sound> sounds,
                       List<Cue> announces, List<Hit> hits, List<Bind> binds) {

    public static final int SCHEMA_VERSION = 1;
    public static final int MAX_LENGTH = 200;
    /** Entrées au plus par piste (animation, effets, sons, annonces). */
    public static final int MAX_CUES = 16;
    public static final int MAX_HITS = 8;
    public static final int MAX_BINDS = 4;
    public static final float MAX_RANGE = 16;
    public static final float MAX_WIDTH = 8;
    public static final float MAX_OFFSET = 8;
    /** Rotation propre d'un coup, en degrés (de -MAX_YAW à +MAX_YAW). */
    public static final float MAX_YAW = 180;
    public static final float MIN_ANGLE = 10;
    public static final float MAX_ANGLE = 360;
    /** Dégâts au plus d'un coup, en points de vie (multiplicateur au plus quand {@code scale} = {@code attack}). */
    public static final float MAX_AMOUNT = 40;
    public static final float MAX_KNOCK = 3;
    public static final float MIN_SPEED = 0.25f;
    public static final float MAX_SPEED = 3;
    /** Vol d'un projectile au plus, en ticks (portée / vitesse). */
    public static final int MAX_FLIGHT = 80;
    public static final int MAX_STATE = 32;
    public static final int MAX_HOOK = 96;

    public static final String AT_CASTER = "caster";
    public static final String AT_HIT = "hit";
    public static final List<String> ATS = List.of(AT_CASTER, AT_HIT);
    public static final String SKILL = "skill:";
    public static final String ENEMY = "enemy:";
    /** Préfixe de la clé d'un ennemi générique dans un crochet ({@code enemy:custom:<id>@<attaque>}). */
    public static final String CUSTOM = "custom:";

    /** Forme d'un moment de dégâts. */
    public enum Form {
        CIRCLE, CONE, LINE, PROJECTILE;

        public String json() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Form of(String json) {
            for (Form form : values()) {
                if (form.json().equals(json)) {
                    return form;
                }
            }
            return null;
        }
    }

    /** État d'animation du lanceur (nom d'état de clip, par exemple {@code attack_1}). */
    public record Anim(int t, String state) {}

    /**
     * Effet ou annonce : effet en données {@code fx} joué au lanceur ou au centre du coup {@code hit} (indice, -1 :
     * aucun) ; un coup lié donne au jeu son rayon ou sa portée, et à une annonce la durée jusqu'au coup.
     */
    public record Cue(int t, String fx, String at, int hit) {}

    public record Sound(int t, String sound, float volume, float pitch) {}

    /**
     * Moment de dégâts. {@code range} : rayon (cercle), portée (cône, ligne, projectile) ; {@code width} : largeur
     * (ligne, projectile) ; {@code angle} : ouverture du cône ; {@code offset} : centre avancé devant le lanceur
     * (cercle) ; {@code amount} : points de vie, ou multiplicateur de l'attaque du lanceur quand {@code scaled} (un
     * ennemi) ; {@code knock} : recul ; {@code speed} : blocs par tick d'un projectile ; {@code yaw} : rotation propre
     * de la forme autour du lanceur, en degrés (même sens qu'un lacet Minecraft, 0 : devant) ; {@code bothWays} : une
     * ligne s'étend aussi derrière le lanceur (le long de l'axe, dans les deux sens).
     */
    public record Hit(int t, Form form, float range, float width, float angle, float offset, float amount,
                      boolean scaled, float knock, float speed, float yaw, boolean bothWays) {

        /** Coup sans rotation ni double sens (le format des actions publiées avant le lot L6). */
        public Hit(int t, Form form, float range, float width, float angle, float offset, float amount, boolean scaled,
                   float knock, float speed) {
            this(t, form, range, width, angle, offset, amount, scaled, knock, speed, 0, false);
        }

        /** Lacet de la forme pour un lanceur tourné de {@code casterYaw}. */
        public float aim(float casterYaw) {
            return casterYaw + yaw;
        }

        /** Ticks de vol d'un projectile (1 pour les autres formes). */
        public int flight() {
            return form == Form.PROJECTILE ? (int) Math.ceil(range / speed) : 1;
        }

        /** Rayon du contexte d'effet (cercle seulement), en blocs. */
        public float contextRadius() {
            return form == Form.CIRCLE ? range : 0;
        }

        /** Portée du contexte d'effet (formes dirigées), en blocs. */
        public float contextRange() {
            return form == Form.CIRCLE ? 0 : range;
        }
    }

    /** Liaison : {@code skill:<effet de compétence>} ou {@code enemy:<espace:entité>@<attaque>}. */
    public record Bind(String hook, boolean replace) {}

    public FxAction {
        anims = List.copyOf(anims);
        effects = List.copyOf(effects);
        sounds = List.copyOf(sounds);
        announces = List.copyOf(announces);
        hits = List.copyOf(hits);
        binds = List.copyOf(binds);
    }

    /** Dernier tick où l'action fait encore quelque chose (vol des projectiles compris). */
    public int span() {
        int end = length;
        for (Hit hit : hits) {
            end = Math.max(end, hit.t() + hit.flight());
        }
        return end;
    }

    /** Crochet d'une compétence (identifiant d'effet de compétence, par exemple {@code bolt}). */
    public static String skillHook(String effect) {
        return SKILL + effect;
    }

    /** Crochet d'une attaque d'ennemi ({@code espace:entité}, identifiant d'attaque). */
    public static String enemyHook(String entity, String attack) {
        return ENEMY + entity + "@" + attack;
    }

    /** Vrai si le crochet a une forme reconnue. */
    public static boolean validHook(String hook) {
        if (hook == null || hook.length() > MAX_HOOK) {
            return false;
        }
        if (hook.startsWith(SKILL)) {
            return word(hook.substring(SKILL.length()), false);
        }
        if (hook.startsWith(ENEMY)) {
            String rest = hook.substring(ENEMY.length());
            // Ennemi générique : clé {@code custom:<espace>:<chemin>}, le reste a la même forme.
            if (rest.startsWith(CUSTOM)) {
                rest = rest.substring(CUSTOM.length());
            }
            int at = rest.indexOf('@');
            int colon = rest.indexOf(':');
            return at > 0 && colon > 0 && colon < at && word(rest.substring(0, colon), false)
                    && word(rest.substring(colon + 1, at), true) && word(rest.substring(at + 1), false);
        }
        return false;
    }

    /** {@code [a-z0-9_]+} (plus {@code /} et {@code .} pour un chemin d'entité). */
    static boolean word(String s, boolean path) {
        if (s.isEmpty() || s.length() > MAX_STATE * 2) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean ok = c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || path && (c == '/' || c == '.');
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- géométrie

    /** Avant d'un lacet Minecraft (degrés) : x. */
    public static double forwardX(float yaw) {
        return -Math.sin(Math.toRadians(yaw));
    }

    /** Avant d'un lacet Minecraft (degrés) : z. */
    public static double forwardZ(float yaw) {
        return Math.cos(Math.toRadians(yaw));
    }

    /**
     * Vrai si une cible de demi-largeur {@code half}, à ({@code dx}, {@code dy}, {@code dz}) des pieds du lanceur
     * tourné de {@code yaw}, est dans la forme (cercle, cône, ligne ; un projectile se teste en vol). Tranche verticale
     * de -1 à +3 blocs, comme les coups codés des ennemis.
     */
    public static boolean inside(Hit hit, double dx, double dy, double dz, float yaw, double half) {
        if (dy < -1 - half || dy > 3) {
            return false;
        }
        yaw = hit.aim(yaw);
        double fx = forwardX(yaw);
        double fz = forwardZ(yaw);
        switch (hit.form()) {
            case CIRCLE -> {
                double cx = dx - fx * hit.offset();
                double cz = dz - fz * hit.offset();
                double reach = hit.range() + half;
                return cx * cx + cz * cz <= reach * reach;
            }
            case CONE -> {
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist > hit.range() + half) {
                    return false;
                }
                if (dist <= half + 0.5 || hit.angle() >= MAX_ANGLE) {
                    return true;
                }
                double cos = (dx * fx + dz * fz) / dist;
                double spread = Math.toRadians(hit.angle() / 2) + Math.asin(Math.min(1, half / dist));
                return Math.acos(Math.max(-1, Math.min(1, cos))) <= spread;
            }
            case LINE -> {
                double along = dx * fx + dz * fz;
                double side = Math.abs(dx * fz - dz * fx);
                double back = hit.bothWays() ? -hit.range() - half : -0.5;
                return along >= back && along <= hit.range() + half && side <= hit.width() / 2 + half;
            }
            default -> {
                return false;
            }
        }
    }
}
