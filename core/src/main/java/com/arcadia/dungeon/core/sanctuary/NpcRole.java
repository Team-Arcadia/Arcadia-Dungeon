package com.arcadia.dungeon.core.sanctuary;

import java.util.Locale;

/** Personnages du lieu central : ce que chacun ouvre. */
public enum NpcRole {
    /** Onglet Donjons du hub : lobbies, lancement. */
    DUNGEON_MASTER,
    /** Onglet Classes du hub (Talents à côté). */
    CLASS_MASTER,
    /** Écran du marchand : achat et vente de pièces contre des rouages. */
    MERCHANT;

    private static final NpcRole[] VALUES = values();

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static NpcRole byId(String id) {
        for (NpcRole role : VALUES) {
            if (role.id().equals(id)) {
                return role;
            }
        }
        return null;
    }

    public static NpcRole byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : null;
    }
}
