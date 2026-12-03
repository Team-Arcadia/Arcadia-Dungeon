package com.arcadia.dungeon.core.clazz;

import com.arcadia.dungeon.core.json.DataException;

import com.arcadia.dungeon.core.model.Problem;
import java.util.Locale;

/**
 * Emplacement d'un objet de kit : {@code hotbar.0} à {@code hotbar.8}, {@code inventory.0} à
 * {@code inventory.26}, {@code head}, {@code chest}, {@code legs}, {@code feet}, {@code offhand}.
 */
public record ItemSlot(Area area, int index) {

    /** Zones de l'inventaire d'un joueur, avec leur premier numéro d'emplacement dans Minecraft. */
    public enum Area {
        HOTBAR(0, 9),
        INVENTORY(9, 27),
        FEET(36, 1),
        LEGS(37, 1),
        CHEST(38, 1),
        HEAD(39, 1),
        OFFHAND(40, 1);

        private final int first;
        private final int size;

        Area(int first, int size) {
            this.first = first;
            this.size = size;
        }

        private String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public ItemSlot {
        if (index < 0 || index >= area.size) {
            throw new DataException(Problem.of("class_slot_out_of_range", area.id() + "." + index));
        }
    }

    public static ItemSlot parse(String text) {
        int dot = text.indexOf('.');
        String name = dot < 0 ? text : text.substring(0, dot);
        for (Area area : Area.values()) {
            // Seules les zones à plusieurs cases portent un numéro.
            if (area.id().equals(name) && (area.size > 1) == (dot >= 0)) {
                if (dot < 0) {
                    return new ItemSlot(area, 0);
                }
                String number = text.substring(dot + 1);
                if (number.matches("[0-9]{1,2}")) {
                    return new ItemSlot(area, Integer.parseInt(number));
                }
            }
        }
        throw new DataException(Problem.of("class_slot_unknown", text));
    }

    /** Numéro à passer à l'inventaire d'un joueur ({@code Inventory#setItem}). */
    public int containerIndex() {
        return area.first + index;
    }
}
