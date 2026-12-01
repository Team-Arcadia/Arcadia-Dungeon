package com.arcadia.dungeon.core.gear;

import java.util.Locale;

/**
 * Allure d'un coffre de donjon (purement visuelle : la rareté des pièces reste tirée à l'ouverture, par joueur) :
 * commun (bois et fer), rare (laiton et cristal bleu), épique (acier sombre et cristal violet), légendaire (or massif,
 * engrenages et cristal), boss (coffre plus grand de la salle du boss). Choisie par le paramètre {@code style} du
 * marqueur {@code chest} ou, en {@code auto}, tirée selon la seed de la partie, la position et la profondeur de la
 * salle (plus belle en profondeur ; boss dans la salle du boss).
 */
public enum ChestStyle {
    COMMON(0xFFE8D2A8),
    RARE(0xFF5FA8FF),
    EPIC(0xFFC07CFF),
    LEGENDARY(0xFFFFC24A),
    BOSS(0xFFFFB347);

    /** Valeur du paramètre {@code style} qui laisse le jeu choisir. */
    public static final String AUTO = "auto";

    private static final ChestStyle[] VALUES = values();

    private final int color;

    ChestStyle(int color) {
        this.color = color;
    }

    /** Couleur ARGB opaque de la lueur et des effets d'ouverture. */
    public int color() {
        return color;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Rang d'éclat des effets : 0 commun à 3 légendaire, 4 boss. */
    public int tier() {
        return ordinal();
    }

    public static ChestStyle byId(String id) {
        for (ChestStyle style : VALUES) {
            if (style.id().equals(id)) {
                return style;
            }
        }
        return null;
    }

    public static ChestStyle byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : null;
    }

    /**
     * Allure d'un coffre : celle demandée par le marqueur, sinon tirée.
     *
     * @param wanted   valeur du paramètre {@code style} ({@code null} ou {@code auto} : tirage)
     * @param seed     seed de la partie
     * @param position position du coffre ({@code BlockPos.asLong})
     * @param depth    profondeur de la salle (0 à l'entrée)
     * @param bossRoom vrai dans la salle du boss
     */
    public static ChestStyle choose(String wanted, long seed, long position, int depth, boolean bossRoom) {
        ChestStyle asked = wanted == null ? null : byId(wanted);
        if (asked != null) {
            return asked;
        }
        if (bossRoom) {
            return BOSS;
        }
        double roll = unit(seed * 0x9E3779B97F4A7C15L ^ position * 0xC2B2AE3D27D4EB4FL);
        double bonus = Math.min(0.24, Math.max(0, depth) * 0.03);
        if (roll > 0.97 - bonus * 0.25) {
            return LEGENDARY;
        }
        if (roll > 0.87 - bonus * 0.6) {
            return EPIC;
        }
        if (roll > 0.58 - bonus) {
            return RARE;
        }
        return COMMON;
    }

    /** Nombre de 0 à 1 tiré d'une graine (mélange de SplitMix64), stable d'une version de Java à l'autre. */
    private static double unit(long value) {
        long z = value + 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        z = z ^ (z >>> 31);
        return (z >>> 11) * 0x1.0p-53;
    }
}
