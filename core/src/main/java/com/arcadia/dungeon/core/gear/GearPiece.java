package com.arcadia.dungeon.core.gear;

import java.util.List;

/**
 * Une pièce d'équipement de donjon, gardée dans le profil du joueur (jamais un objet de l'inventaire vanilla).
 *
 * @param id           numéro dans le sac du joueur, 0 tant qu'elle n'y est pas
 * @param classId      classe à laquelle la pièce est liée, vide si elle sert à toutes
 * @param special      effet spécial, {@code null} sous « rare »
 * @param specialValue valeur de l'effet spécial, 0 sans effet
 * @param fresh        trouvée depuis la dernière visite de l'écran d'équipement
 */
public record GearPiece(int id, String baseId, String nameKey, GearSlot slot, String classId, Rarity rarity,
                        int itemLevel, List<StatRoll> stats, GearSpecial special, int specialValue, boolean fresh) {

    public static final int MAX_ITEM_LEVEL = 20;
    public static final int MAX_STATS = GearStat.values().length;

    public GearPiece {
        stats = List.copyOf(stats);
        classId = classId == null ? "" : classId;
        if (slot == null || rarity == null || itemLevel < 1 || itemLevel > MAX_ITEM_LEVEL || stats.isEmpty()
                || stats.size() > MAX_STATS || specialValue < 0 || (special == null && specialValue != 0)) {
            throw new IllegalArgumentException("Pièce invalide : " + baseId);
        }
    }

    public GearPiece withId(int value) {
        return new GearPiece(value, baseId, nameKey, slot, classId, rarity, itemLevel, stats, special, specialValue,
                fresh);
    }

    public GearPiece seen() {
        return fresh ? new GearPiece(id, baseId, nameKey, slot, classId, rarity, itemLevel, stats, special,
                specialValue, false) : this;
    }

    /** Vrai si la pièce sert à cette classe. */
    public boolean fits(String classId) {
        return this.classId.isEmpty() || this.classId.equals(classId);
    }

    public int value(GearStat stat) {
        for (StatRoll roll : stats) {
            if (roll.stat() == stat) {
                return roll.value();
            }
        }
        return 0;
    }
}
