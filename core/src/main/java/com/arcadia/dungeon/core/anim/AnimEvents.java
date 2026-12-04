package com.arcadia.dungeon.core.anim;

import com.arcadia.dungeon.core.model.Problem;
import java.util.List;
import java.util.Set;

/**
 * Liste blanche des événements de clip. Un clip ne peut déclencher que : un son de l'espace du mod, un effet visuel
 * de cette liste fermée, une secousse de caméra d'une des trois forces, ou un repère (sans effet). Vérifié à la
 * lecture du clip, donc par le serveur à la publication et par chaque client à la réception.
 */
public final class AnimEvents {

    public static final String SOUND = "sound";
    public static final String FX = "fx";
    public static final String SHAKE = "shake";
    public static final String MARKER = "marker";
    public static final List<String> TYPES = List.of(SOUND, FX, SHAKE, MARKER);

    /** Seul espace de noms permis pour un son. */
    public static final String SOUND_SPACE = "arcadia_dungeon";
    /** Effets visuels permis (joués par le client autour de l'entité, sans aucune logique de jeu). */
    public static final List<String> FX_IDS = List.of("flash", "shockwave", "sparks", "smoke", "glow");
    /**
     * Effet en données joué par un clip : {@code fx:<id>} ou {@code fx:<id>@<attache>} (attaches de
     * {@link com.arcadia.dungeon.core.fx.FxBindings} ; pieds par défaut). L'effet est publié ou livré ; inconnu d'un
     * client, il n'y joue rien.
     */
    public static final String DATA_FX = "fx:";
    /** Forces de secousse permises. */
    public static final List<String> SHAKE_IDS = List.of("light", "medium", "strong");
    /** Écart minimal, en ticks, entre deux sons d'une même entité. */
    public static final int SOUND_GAP = 10;
    /** Écart minimal, en ticks, entre deux effets visuels de même nom d'une même source (hors éclair). */
    public static final int FX_GAP = 10;
    /** Écart minimal, en ticks, entre deux secousses d'une même source. */
    public static final int SHAKE_GAP = 10;
    /** Écart minimal, en ticks, entre deux éclairs d'une même source. */
    public static final int FLASH_GAP = 20;
    /** Écart minimal, en ticks, entre deux éclairs venus des clips, toutes sources confondues (un par seconde). */
    public static final int FLASH_GLOBAL_GAP = 20;
    /** Période minimale, en ticks, d'une boucle qui rejoue un éclair ou une secousse. */
    public static final int MIN_LOOP_FOR_FLASH = 20;
    public static final String FLASH = "flash";

    private static final Set<String> TYPE_SET = Set.copyOf(TYPES);

    private AnimEvents() {}

    public static boolean type(String type) {
        return TYPE_SET.contains(type);
    }

    /** Identifiants proposés par l'éditeur pour un type (vide : texte libre ou aucun). */
    public static List<String> choices(String type) {
        return FX.equals(type) ? FX_IDS : SHAKE.equals(type) ? SHAKE_IDS : List.of();
    }

    /** Événement d'effet en données bien formé : {@code fx:<id>[@<attache>]}. */
    public static boolean dataFx(String id) {
        if (id == null || !id.startsWith(DATA_FX)) {
            return false;
        }
        String body = id.substring(DATA_FX.length());
        int at = body.indexOf('@');
        String effect = at < 0 ? body : body.substring(0, at);
        return com.arcadia.dungeon.core.fx.FxEffectLimits.validId(effect)
                && (at < 0 || com.arcadia.dungeon.core.fx.FxBindings.anchorProblem(body.substring(at + 1)).isEmpty());
    }

    /** Son permis : {@code arcadia_dungeon:chemin} en {@code [a-z0-9_./]}, 80 caractères au plus. */
    public static boolean sound(String id) {
        String prefix = SOUND_SPACE + ":";
        if (id == null || !id.startsWith(prefix) || id.length() > 80 || id.length() == prefix.length()) {
            return false;
        }
        for (int i = prefix.length(); i < id.length(); i++) {
            char c = id.charAt(i);
            if (!(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '.' || c == '/')) {
                return false;
            }
        }
        return true;
    }

    /** @return raison du refus, {@code null} si l'événement est permis */
    public static String problem(String type, String id) {
        if (!type(type)) {
            return Problem.of("event_type_unknown", type);
        }
        if (id == null || id.length() > 96) {
            return Problem.of("event_id_long");
        }
        return switch (type) {
            case SOUND -> sound(id) ? null : Problem.of("event_sound_refused", SOUND_SPACE, id);
            case FX -> FX_IDS.contains(id) || dataFx(id) ? null
                    : Problem.of("event_fx_refused", FX_IDS + " fx:<id>[@<attache>]", id);
            case SHAKE -> SHAKE_IDS.contains(id) ? null : Problem.of("event_shake_refused", SHAKE_IDS, id);
            default -> null;
        };
    }

    /** Écart minimal, en ticks, entre deux événements de ce type et de ce nom pour une même source (0 : aucun). */
    public static int gap(String type, String id) {
        if (SOUND.equals(type)) {
            return SOUND_GAP;
        }
        if (SHAKE.equals(type)) {
            return SHAKE_GAP;
        }
        if (FX.equals(type)) {
            return FLASH.equals(id) ? FLASH_GAP : FX_GAP;
        }
        return 0;
    }

    /**
     * Vrai si un événement peut être joué au tick {@code now}, le précédent ayant été joué au tick {@code last} :
     * l'écart est atteint, ou l'horloge est repartie en arrière (changement de monde).
     */
    public static boolean due(long now, long last, int gap) {
        return now < last || now - last >= gap;
    }

    /** Vrai pour un événement qui ne doit pas se rejouer en boucle rapide : éclair plein écran ou secousse. */
    public static boolean harsh(String type, String id) {
        return SHAKE.equals(type) || FX.equals(type) && FLASH.equals(id);
    }

    /** Force d'une secousse (trauma 0 à 1). */
    public static float shake(String id) {
        return "strong".equals(id) ? 0.6F : "medium".equals(id) ? 0.35F : 0.15F;
    }
}
