package com.arcadia.dungeon.core.json;

import java.util.regex.Pattern;

/** Identifiants de ressources de Minecraft, vérifiés sans dépendre du jeu. */
public final class Identifiers {

    private static final Pattern NAMESPACED = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    private Identifiers() {}

    /** Vrai pour un identifiant complet, avec son espace de noms. */
    public static boolean isNamespaced(String value) {
        return value != null && NAMESPACED.matcher(value).matches();
    }
}
