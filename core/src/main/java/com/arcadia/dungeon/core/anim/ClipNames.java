package com.arcadia.dungeon.core.anim;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * Noms d'états de clip des attaques d'un ennemi, en fonction pure (sans jeu). Une attaque se joue par son état
 * nommé {@code attack_<idAttaque>} (par exemple {@code attack_slam}) s'il a un clip, sinon par son état numéroté
 * {@code attack<N>} où N est le rang de l'attaque dans la classe de l'ennemi (à partir de 1).
 */
public final class ClipNames {

    public static final String ATTACK_PREFIX = "attack_";
    public static final String SLOT_PREFIX = "attack";

    private ClipNames() {}

    /** Ligne de la table « rang → attaque → état de clip » d'un ennemi. */
    public record Row(int slot, String attack, String state, String fallback) {}

    /** État numéroté du rang {@code slot} (1, 2…) : {@code attack1}, {@code attack2}… */
    public static String slotState(int slot) {
        return SLOT_PREFIX + slot;
    }

    /**
     * État nommé d'une attaque : {@code attack_<id>} ; vide si l'identifiant ne donne pas un nom d'état valide
     * (caractères hors {@code [a-z0-9_]} remplacés par {@code _}, 32 caractères au plus).
     */
    public static String attackState(String attackId) {
        if (attackId == null || attackId.isEmpty()) {
            return "";
        }
        StringBuilder id = new StringBuilder(ATTACK_PREFIX);
        for (char c : attackId.toLowerCase(Locale.ROOT).toCharArray()) {
            id.append(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' ? c : '_');
        }
        String state = id.toString();
        return AnimJson.validState(state) ? state : "";
    }

    /** Vrai si le nom est un état nommé d'attaque ({@code attack_} suivi d'un identifiant). */
    public static boolean isNamedAttack(String state) {
        return state != null && state.length() > ATTACK_PREFIX.length() && state.startsWith(ATTACK_PREFIX);
    }

    /** États à essayer, dans l'ordre, pour l'attaque de rang {@code slot} : le nommé (s'il est valide) puis le numéroté. */
    public static List<String> candidates(String attackId, int slot) {
        List<String> out = new ArrayList<>(2);
        String named = attackState(attackId);
        if (!named.isEmpty()) {
            out.add(named);
        }
        out.add(slotState(slot));
        return out;
    }

    /** Premier état à clip parmi {@link #candidates} ; {@code null} : aucun, le code joue. */
    public static String resolve(Predicate<String> hasClip, String attackId, int slot) {
        for (String state : candidates(attackId, slot)) {
            if (hasClip.test(state)) {
                return state;
            }
        }
        return null;
    }

    /**
     * Rang (à partir de 1) de l'attaque qu'un état nommé désigne dans {@code attacks} ; 0 si ce n'est pas un état
     * nommé d'une de ces attaques.
     */
    public static int slotOfNamed(String state, List<String> attacks) {
        if (!isNamedAttack(state)) {
            return 0;
        }
        for (int i = 0; i < attacks.size(); i++) {
            if (attackState(attacks.get(i)).equals(state)) {
                return i + 1;
            }
        }
        return 0;
    }

    /** Table complète d'un ennemi, dans l'ordre de ses attaques. */
    public static List<Row> table(List<String> attacks) {
        List<Row> out = new ArrayList<>(attacks.size());
        for (int i = 0; i < attacks.size(); i++) {
            out.add(new Row(i + 1, attacks.get(i), attackState(attacks.get(i)), slotState(i + 1)));
        }
        return out;
    }
}
