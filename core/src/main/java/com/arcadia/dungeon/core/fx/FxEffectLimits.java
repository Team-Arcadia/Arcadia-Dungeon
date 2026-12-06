package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.anim.AnimEvents;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.model.Problem;

import java.util.List;

/**
 * Bornes des effets en données, communes au serveur (publication) et au client (réception, lecture) : identifiants,
 * tailles, budget de coût (quads par image et particules vivantes), écarts minimaux des effets d'écran, liste blanche
 * des sons. Un effet joué en jeu porte l'identifiant {@value #EFFECT_PREFIX}{@code <id>} ; dans le manifeste de
 * synchronisation, sa clé est {@value #KEY_PREFIX}{@code <id>}.
 */
public final class FxEffectLimits {

    public static final int SCHEMA_VERSION = 1;
    /** JSON d'un effet au plus, motifs compris (même plafond qu'un clip, mêmes morceaux réseau). */
    public static final int MAX_JSON_BYTES = 256 * 1024;
    public static final int MAX_ID = 32;
    public static final int MAX_LABEL = 48;
    /** Ligne de temps et durée de vie au plus, en ticks (celle du moteur d'effets). */
    public static final int MAX_TICKS = 600;
    public static final int MAX_LAYERS = 32;
    public static final int MAX_KEYS = 64;
    public static final int MAX_REPEAT = 16;
    public static final int MAX_MOTIFS = 4;
    /** Côté d'un motif peint au plus, en pixels ; il doit être une puissance de deux. */
    public static final int MAX_MOTIF_SIDE = 128;
    public static final int MIN_MOTIF_SIDE = 8;
    public static final int MAX_MOTIF_BYTES = 48 * 1024;
    public static final int MAX_TEXT = 48;
    /** Quads par image au plus pour tout l'effet (le moteur en dessine 8192 par image, tous effets confondus). */
    public static final int MAX_COST = 2048;
    public static final int MAX_PARTICLES = 512;
    public static final int MAX_SOUND_LAYERS = 8;
    /** Écart minimal entre deux exemplaires d'une secousse ou d'un éclair d'écran, et d'une boucle qui en porte. */
    public static final int MIN_SCREEN_GAP = 10;
    /** Force d'un éclair d'écran au plus. */
    public static final float MAX_FLASH = 0.8f;
    /** Force d'une secousse au plus. */
    public static final float MAX_SHAKE = 2;
    /** Force d'une déformation d'écran au plus (intensité x opacité). */
    public static final float MAX_DISTORT = 1;
    /** Taille d'un halo de lumière au plus, en blocs, après l'échelle du contexte. */
    public static final float MAX_LIGHT_SIZE = 12;
    /** Somme d'alpha des halos au plus, pour une instance et une image (plusieurs halos s'ajoutent en additif). */
    public static final float MAX_LIGHT_ALPHA = 1.5f;
    /** Calques de déformation au plus par effet (le client en montre 4 à la fois, tous effets confondus). */
    public static final int MAX_DISTORT_LAYERS = 4;
    /** Effets publiés au plus sur un serveur. */
    public static final int MAX_PUBLISHED = 128;

    /**
     * Identifiant réservé de la table des liaisons ({@link FxBindings}) : publiée, gardée et synchronisée comme un
     * effet, jamais jouée comme tel.
     */
    public static final String BINDINGS = "bindings";

    /**
     * Préfixe des actions composées ({@link FxAction}, lot FX3) : publiées, gardées et synchronisées comme des effets
     * sous {@code action.<nom>}, jamais jouées comme tels. Le point n'entre dans aucun nom d'effet : pas de conflit.
     */
    public static final String ACTION_PREFIX = "action.";

    /** Longueur au plus d'une entrée publiable (une action comprise), pour les paquets. */
    public static final int MAX_ENTRY = 32 + 7;

    public static final String EFFECT_PREFIX = "fx:";
    public static final String KEY_PREFIX = "fx/";

    /** Effets livrés avec le mod ({@code assets/arcadia_dungeon/arcadia_fx/<id>.json}). */
    public static final List<String> BUILTIN = List.of("magic_circle", "rune_burst", "storm_pillar", "class_aura",
            "zone_circle", "zone_cone", "zone_cone_90", "zone_cone_120", "zone_line", "zone_line_thin", "ready_quake",
            "ready_breath", "ready_bolt", "ready_thrust");

    /** Classes reconnues pour la teinte du lanceur, dans l'ordre de leur code (0 : aucune). */
    public static final List<String> CLASSES = List.of("guardian", "mage", "engineer", "hunter");

    private FxEffectLimits() {}

    /** Identifiant d'effet : {@code [a-z0-9_]}, 1 à {@value #MAX_ID} caractères, ni nom réservé. */
    public static boolean validId(String id) {
        return id != null && id.length() <= MAX_ID && ModelLimits.validName(id) && !id.equals("history")
                && !id.equals(BINDINGS) && !ModelLimits.reservedName(id);
    }

    /**
     * Nom d'effet tiré d'un nom de fichier quelconque : minuscules, tout caractère hors {@code [a-z0-9_]} devient
     * {@code _}, soulignés répétés ou en bord retirés, {@value #MAX_ID} caractères au plus ; {@code ""} si rien de
     * valide n'en sort (nom réservé compris). Jamais de séparateur de chemin.
     */
    public static String sanitizeId(String name) {
        if (name == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < name.length() && out.length() < MAX_ID * 2; i++) {
            char c = Character.toLowerCase(name.charAt(i));
            boolean ok = c >= 'a' && c <= 'z' || c >= '0' && c <= '9';
            if (ok) {
                out.append(c);
            } else if (out.length() > 0 && out.charAt(out.length() - 1) != '_') {
                out.append('_');
            }
        }
        String id = out.toString();
        if (id.length() > MAX_ID) {
            id = id.substring(0, MAX_ID);
        }
        while (id.endsWith("_")) {
            id = id.substring(0, id.length() - 1);
        }
        return validId(id) ? id : "";
    }

    /** Entrée publiable : un effet, la table des liaisons ({@value #BINDINGS}) ou une action. */
    public static boolean validEntry(String id) {
        return BINDINGS.equals(id) || validId(id) || isAction(id);
    }

    /** Vrai pour une entrée d'action valide : {@value #ACTION_PREFIX}{@code <nom d'effet valide>}. */
    public static boolean isAction(String id) {
        return id != null && id.startsWith(ACTION_PREFIX) && validId(id.substring(ACTION_PREFIX.length()));
    }

    /** Entrée d'une action de ce nom. */
    public static String action(String name) {
        return ACTION_PREFIX + name;
    }

    /** Identifiant joué en jeu pour un effet en données. */
    public static String effectId(String id) {
        return EFFECT_PREFIX + id;
    }

    /** Effet en données désigné par un identifiant joué, {@code null} si ce n'en est pas un. */
    public static String fromEffectId(String effectId) {
        if (effectId == null || !effectId.startsWith(EFFECT_PREFIX)) {
            return null;
        }
        String id = effectId.substring(EFFECT_PREFIX.length());
        return validId(id) ? id : null;
    }

    public static String key(String id) {
        return KEY_PREFIX + id;
    }

    /** Effet désigné par une clé de manifeste, {@code null} si ce n'en est pas une. */
    public static String fromKey(String key) {
        if (key == null || !key.startsWith(KEY_PREFIX)) {
            return null;
        }
        String id = key.substring(KEY_PREFIX.length());
        return validEntry(id) ? id : null;
    }

    /** Code de teinte d'une classe ({@code espace:classe}) : 1 à 4, 0 si inconnue. */
    public static int casterCode(String classId) {
        if (classId == null) {
            return 0;
        }
        String name = classId.substring(classId.indexOf(':') + 1);
        return CLASSES.indexOf(name) + 1;
    }

    /** Son permis : la liste blanche des événements de clip (espace du mod). */
    public static boolean sound(String id) {
        return AnimEvents.sound(id);
    }

    /** Taille d'un halo ramenée à {@link #MAX_LIGHT_SIZE}. */
    public static float lightSize(float size) {
        return Math.min(MAX_LIGHT_SIZE, size);
    }

    /**
     * Atténuation d'un halo vu de {@code distance} blocs : nulle au cœur, pleine à une taille de distance
     * ({@code clamp((distance - 0,5 taille) / (0,5 taille))}).
     */
    public static float lightFade(float distance, float size) {
        float half = size * 0.5f;
        return half <= 0 ? 1 : Math.max(0, Math.min(1, (distance - half) / half));
    }

    /** Signalement d'un halo plus grand que le plafond (il sera ramené à {@link #MAX_LIGHT_SIZE}), ou chaîne vide. */
    public static String lightWarning(FxEffect effect) {
        for (FxLayer layer : effect.layers()) {
            if (layer.type == FxLayerType.LIGHT && layer.peak(FxProp.SIZE) > MAX_LIGHT_SIZE) {
                return Problem.of("fx_light_big", MAX_LIGHT_SIZE);
            }
        }
        return "";
    }

    /**
     * Budget d'un effet lu : coût en quads, particules, sons, écarts des effets d'écran. Rend le refus, ou une
     * chaîne vide.
     */
    public static String budget(FxEffect effect) {
        int cost = effect.cost();
        if (cost > MAX_COST) {
            return Problem.of("fx_cost", cost, MAX_COST);
        }
        int particles = effect.particles();
        if (particles > MAX_PARTICLES) {
            return Problem.of("fx_particles", particles, MAX_PARTICLES);
        }
        int sounds = 0;
        int distorts = 0;
        for (FxLayer layer : effect.layers()) {
            if (layer.type == FxLayerType.SOUND) {
                sounds++;
            }
            if (layer.type == FxLayerType.DISTORT) {
                distorts++;
                if (!(layer.peak(FxProp.INTENSITY) <= MAX_DISTORT)) {
                    return Problem.of("fx_screen_strong", layer.type.json(), MAX_DISTORT);
                }
            }
            if (layer.type.kind == FxLayerType.Kind.SCREEN) {
                if (layer.repeat > 1 && layer.every < MIN_SCREEN_GAP
                        || effect.loop() && effect.length() < MIN_SCREEN_GAP) {
                    return Problem.of("fx_screen_gap", MIN_SCREEN_GAP);
                }
                float max = layer.type == FxLayerType.FLASH ? MAX_FLASH : MAX_SHAKE;
                if (layer.peak(FxProp.INTENSITY) > max) {
                    return Problem.of("fx_screen_strong", layer.type.json(), max);
                }
            }
        }
        if (sounds > MAX_SOUND_LAYERS) {
            return Problem.of("fx_sounds", MAX_SOUND_LAYERS);
        }
        if (distorts > MAX_DISTORT_LAYERS) {
            return Problem.of("fx_distorts", MAX_DISTORT_LAYERS);
        }
        return "";
    }
}
