package com.arcadia.dungeon.core.gear;

import com.arcadia.dungeon.core.generation.SeededRandom;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * Tirage des entrées d'une table de coffre ({@link ChestTable}), entièrement déterminé par la graine, et simulateur
 * (« ouvrir N fois ») du menu d'administration. Les pièces de la source {@code chest} du donjon et les objets du
 * marqueur ne sont pas tirés ici : le serveur les tire comme avant les tables, avec leurs propres graines.
 */
public final class ChestTableRoller {

    /** Ouvertures simulées au plus par demande. */
    public static final int MAX_SIMULATIONS = 500;
    /** Objets différents gardés au plus dans une distribution (les plus fréquents). */
    public static final int MAX_DISTINCT = 24;

    private ChestTableRoller() {}

    /** Un objet tiré : identifiant et quantité. */
    public record ItemDrop(String item, int count) {}

    /** Ce que donnent les entrées d'une table pour une ouverture. */
    public record Roll(List<GearPiece> pieces, List<ItemDrop> items) {}

    /**
     * Tire les entrées (pièces et objets) pour une ouverture.
     *
     * @param bases      modèles de pièces connus ; une entrée inconnue est écartée
     * @param slotBases  modèles d'un emplacement (triés), pour les entrées {@link ChestTable.Kind#SLOT}
     * @param classId    classe de qui ouvre (arme de classe)
     * @param classLevel niveau de cette classe (niveau d'objet)
     */
    public static Roll roll(ChestTable table, ChestTable.Context context, long seed,
                            Function<String, Optional<GearBase>> bases, Function<GearSlot, List<GearBase>> slotBases,
                            String classId, int classLevel) {
        if (table.rollsMax() <= 0 || table.entries().isEmpty()) {
            return new Roll(List.of(), List.of());
        }
        SeededRandom random = SeededRandom.stream(seed, "chest_table", 0);
        List<ChestTable.Entry> open = new ArrayList<>();
        for (ChestTable.Entry entry : table.entries()) {
            if (entry.when().test(context)) {
                open.add(entry);
            }
        }
        int rolls = table.rollsMin() + random.nextInt(table.rollsMax() - table.rollsMin() + 1);
        List<GearPiece> pieces = new ArrayList<>();
        List<ItemDrop> items = new ArrayList<>();
        if (open.isEmpty()) {
            return new Roll(List.of(), List.of());
        }
        int itemLevel = Math.max(1, Math.min(GearPiece.MAX_ITEM_LEVEL, classLevel + table.itemLevelBonus()));
        for (int i = 0; i < rolls; i++) {
            ChestTable.Entry entry = open.get(pick(random, open));
            int count = entry.count().min() + random.nextInt(entry.count().max() - entry.count().min() + 1);
            if (entry.kind() == ChestTable.Kind.ITEM) {
                items.add(new ItemDrop(entry.target(), count));
                continue;
            }
            for (int n = 0; n < count; n++) {
                GearBase base = base(entry, bases, slotBases, random);
                Rarity rarity = rarity(random, table, entry.rarity());
                long pieceSeed = random.nextLong();
                if (base != null) {
                    pieces.add(GearRoller.forge(base, rarity, itemLevel, classId, pieceSeed));
                }
            }
        }
        return new Roll(List.copyOf(pieces), List.copyOf(items));
    }

    private static GearBase base(ChestTable.Entry entry, Function<String, Optional<GearBase>> bases,
                                 Function<GearSlot, List<GearBase>> slotBases, SeededRandom random) {
        if (entry.kind() == ChestTable.Kind.GEAR) {
            return bases.apply(entry.target()).orElse(null);
        }
        GearSlot slot = GearSlot.byId(entry.target());
        List<GearBase> pool = slot == null ? List.of() : slotBases.apply(slot);
        int index = random.nextInt(Math.max(1, pool.size()));
        return pool.isEmpty() ? null : pool.get(index);
    }

    /** Rareté selon les poids de la table, restreinte aux bornes de l'entrée ; poids nuls : au hasard dans les bornes. */
    static Rarity rarity(SeededRandom random, ChestTable table, ChestTable.Range bounds) {
        double total = 0;
        for (int r = bounds.min(); r <= bounds.max(); r++) {
            total += table.rarityWeight(Rarity.byOrdinal(r));
        }
        double roll = unit(random);
        if (total <= 0) {
            return Rarity.byOrdinal(bounds.min() + (int) (roll * (bounds.max() - bounds.min() + 1)));
        }
        double target = roll * total;
        for (int r = bounds.min(); r <= bounds.max(); r++) {
            target -= table.rarityWeight(Rarity.byOrdinal(r));
            if (target < 0) {
                return Rarity.byOrdinal(r);
            }
        }
        for (int r = bounds.max(); r >= bounds.min(); r--) {
            if (table.rarityWeight(Rarity.byOrdinal(r)) > 0) {
                return Rarity.byOrdinal(r);
            }
        }
        return Rarity.byOrdinal(bounds.min());
    }

    private static int pick(SeededRandom random, List<ChestTable.Entry> entries) {
        double total = 0;
        for (ChestTable.Entry entry : entries) {
            total += entry.weight();
        }
        double target = unit(random) * total;
        for (int i = 0; i < entries.size(); i++) {
            target -= entries.get(i).weight();
            if (target < 0) {
                return i;
            }
        }
        return entries.size() - 1;
    }

    private static double unit(SeededRandom random) {
        return (random.nextLong() >>> 11) * 0x1.0p-53;
    }

    // ---------------------------------------------------------------- simulateur

    /**
     * Distribution de {@code opened} ouvertures simulées.
     *
     * @param rarities pièces par rareté (ordre de {@link Rarity})
     * @param objects  objets tirés : identifiant (objet, ou modèle de pièce) vers quantité totale, les plus fréquents
     * @param empty    ouvertures sans pièce ni objet
     */
    public record Distribution(int opened, int[] rarities, Map<String, Integer> objects, int coinsMin, int coinsMax,
                               long coinsTotal, long xpTotal, int empty) {}

    /**
     * Ouvre {@code count} fois un coffre de cette table (borné à {@value #MAX_SIMULATIONS}) : pièces du donjon si la
     * table les demande ({@code dungeonChest}, peut être {@code null}), entrées, rouages et expérience. Les objets du
     * marqueur ne sont pas simulés (ils dépendent du coffre posé).
     */
    public static Distribution simulate(ChestTable table, LootTable dungeonChest, ChestTable.Context context,
                                        int count, long seed, Function<String, Optional<GearBase>> bases,
                                        Function<GearSlot, List<GearBase>> slotBases, String classId, int classLevel) {
        int opened = Math.max(1, Math.min(MAX_SIMULATIONS, count));
        int[] rarities = new int[Rarity.values().length];
        Map<String, Integer> objects = new TreeMap<>();
        int coinsMin = Integer.MAX_VALUE;
        int coinsMax = 0;
        long coinsTotal = 0;
        long xpTotal = 0;
        int empty = 0;
        SeededRandom seeds = SeededRandom.stream(seed, "chest_simulation", 0);
        for (int i = 0; i < opened; i++) {
            long one = seeds.nextLong();
            List<GearPiece> pieces = new ArrayList<>();
            if (table.dungeonGear() && dungeonChest != null) {
                pieces.addAll(GearRoller.roll(dungeonChest, bases, one, classId, classLevel));
            }
            Roll roll = roll(table, context, one ^ 0x5DEECE66DL, bases, slotBases, classId, classLevel);
            pieces.addAll(roll.pieces());
            for (GearPiece piece : pieces) {
                rarities[piece.rarity().ordinal()]++;
                objects.merge(piece.baseId(), 1, Integer::sum);
            }
            for (ItemDrop item : roll.items()) {
                objects.merge(item.item(), item.count(), Integer::sum);
            }
            if (pieces.isEmpty() && roll.items().isEmpty()) {
                empty++;
            }
            int coins = table.coins(context.style(), seeds.nextLong());
            coinsMin = Math.min(coinsMin, coins);
            coinsMax = Math.max(coinsMax, coins);
            coinsTotal += coins;
            xpTotal += table.xp(context.style());
        }
        return new Distribution(opened, rarities, top(objects), coinsMin, coinsMax, coinsTotal, xpTotal, empty);
    }

    private static Map<String, Integer> top(Map<String, Integer> objects) {
        if (objects.size() <= MAX_DISTINCT) {
            return objects;
        }
        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(objects.entrySet());
        sorted.sort(Map.Entry.<String, Integer>comparingByValue().reversed());
        Map<String, Integer> kept = new TreeMap<>();
        for (Map.Entry<String, Integer> entry : sorted.subList(0, MAX_DISTINCT)) {
            kept.put(entry.getKey(), entry.getValue());
        }
        return kept;
    }
}
