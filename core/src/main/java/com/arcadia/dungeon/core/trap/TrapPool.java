package com.arcadia.dungeon.core.trap;

import java.util.List;
import java.util.Locale;

/**
 * Famille de pièges qu'un emplacement accepte (paramètre {@code pool} du marqueur {@code trap}) : le
 * type posé est tiré à la génération, selon la seed, parmi les pièges compatibles avec la géométrie de
 * l'emplacement. {@link #NONE} garde le {@code kind} écrit. Voir docs/PIEGES.md.
 */
public enum TrapPool {
    /** Le type écrit dans {@code kind}. */
    NONE(List.of()),
    /** Couloir : pièges en ligne le long du passage, toujours franchissables en rythme. */
    CORRIDOR(List.of(
            new Entry(TrapKind.PENDULUM, 3), new Entry(TrapKind.SAW_RAIL, 3),
            new Entry(TrapKind.STEAM_VENTS, 3), new Entry(TrapKind.PISTON_WALL, 2))),
    /** Salle : pièges de zone posés sur une partie du sol, plus les bobines. */
    ROOM(List.of(
            new Entry(TrapKind.CHAIN_SNARE, 3), new Entry(TrapKind.GEAR_GRINDER, 3),
            new Entry(TrapKind.COLLAPSE_RIFT, 2), new Entry(TrapKind.TESLA_COILS, 2))),
    /** Grande salle : tourelle et pluie de boulons, plus quelques pièges de zone. */
    HALL(List.of(
            new Entry(TrapKind.CRYSTAL_TURRET, 3), new Entry(TrapKind.BOLT_RAIN, 3),
            new Entry(TrapKind.GEAR_GRINDER, 1), new Entry(TrapKind.CHAIN_SNARE, 1)));

    /** Un piège possible et son poids relatif. */
    public record Entry(TrapKind kind, int weight) {}

    private final List<Entry> entries;
    private final int total;

    TrapPool(List<Entry> entries) {
        this.entries = entries;
        this.total = entries.stream().mapToInt(Entry::weight).sum();
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public List<Entry> entries() {
        return entries;
    }

    /** Vrai si la famille demande une zone ({@code box}) : ses pièges couvrent une partie du sol. */
    public boolean needsBox() {
        return this == ROOM || this == HALL;
    }

    /** @param roll entier uniforme dans [0, {@link #totalWeight()}) */
    public TrapKind pick(int roll) {
        int left = roll;
        for (Entry entry : entries) {
            left -= entry.weight();
            if (left < 0) {
                return entry.kind();
            }
        }
        throw new IllegalStateException("famille vide : " + id());
    }

    public int totalWeight() {
        return total;
    }

    public static String[] ids() {
        TrapPool[] values = values();
        String[] ids = new String[values.length];
        for (int i = 0; i < values.length; i++) {
            ids[i] = values[i].id();
        }
        return ids;
    }

    /** @return {@link #NONE} si l'identifiant est absent ou inconnu */
    public static TrapPool parse(String id) {
        for (TrapPool pool : values()) {
            if (pool.id().equals(id)) {
                return pool;
            }
        }
        return NONE;
    }
}
