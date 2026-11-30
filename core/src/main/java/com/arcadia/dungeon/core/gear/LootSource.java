package com.arcadia.dungeon.core.gear;

import java.util.Locale;

/** D'où vient un butin : un ennemi vaincu, un coffre ouvert, la victoire sur le boss. */
public enum LootSource {
    ENEMY, CHEST, BOSS;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
