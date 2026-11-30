package com.arcadia.dungeon.core.gear;

import com.arcadia.dungeon.core.generation.SeededRandom;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/**
 * Tirage du butin, entièrement déterminé par la graine : même table, même graine, même classe et même niveau donnent
 * les mêmes pièces, sur toutes les versions de Java. Chaque joueur a son propre butin (graine propre).
 */
public final class GearRoller {

    /** Une valeur tirée vaut entre 70 et 100 % du maximum de son niveau. */
    private static final double LOW_ROLL = 0.7;
    /** Gain du maximum par niveau d'objet au-delà du premier. */
    private static final double PER_LEVEL = 0.12;

    private GearRoller() {}

    /**
     * Graine d'un butin : partie, source, numéro (ennemi vaincu, position du coffre), joueur.
     */
    public static long seed(long runSeed, LootSource source, long index, UUID player) {
        return seed(runSeed, 0, source, index, player);
    }

    /**
     * Graine salée par le numéro de tirage du joueur (une valeur par partie où il a trouvé du butin) : rejouer la même
     * seed ne redonne pas les mêmes pièces. Le tirage 0 donne la graine de {@link #seed(long, LootSource, long, UUID)}.
     */
    public static long seed(long runSeed, long draw, LootSource source, long index, UUID player) {
        runSeed ^= draw * 0x9E3779B97F4A7C15L;
        long who = player.getMostSignificantBits() * 31 + player.getLeastSignificantBits();
        return SeededRandom.stream(runSeed ^ who, "loot:" + source.id(), (int) (index ^ (index >>> 32))).nextLong()
                ^ index;
    }

    /**
     * @param bases      modèles de pièces connus ; une entrée inconnue est écartée
     * @param classId    classe de qui reçoit le butin (arme de classe)
     * @param classLevel niveau de cette classe (niveau d'objet)
     */
    public static List<GearPiece> roll(LootTable table, Function<String, Optional<GearBase>> bases, long seed,
                                       String classId, int classLevel) {
        SeededRandom random = SeededRandom.stream(seed, "gear", 0);
        if (unit(random) >= table.chance()) {
            return List.of();
        }
        List<GearBase> known = new ArrayList<>();
        List<Double> weights = new ArrayList<>();
        for (LootTable.Entry entry : table.entries()) {
            Optional<GearBase> base = bases.apply(entry.gear());
            if (base.isPresent()) {
                known.add(base.get());
                weights.add(entry.weight());
            }
        }
        if (known.isEmpty()) {
            return List.of();
        }
        int itemLevel = Math.max(1, Math.min(GearPiece.MAX_ITEM_LEVEL, classLevel + table.itemLevelBonus()));
        List<GearPiece> pieces = new ArrayList<>(table.rolls());
        for (int i = 0; i < table.rolls(); i++) {
            GearBase base = known.get(pick(random, weights));
            pieces.add(piece(base, rarity(random, table), itemLevel, classId, random));
        }
        return List.copyOf(pieces);
    }

    /** Une pièce d'un modèle et d'une rareté choisis (menu d'administration), statistiques tirées par seed. */
    public static GearPiece forge(GearBase base, Rarity rarity, int itemLevel, String classId, long seed) {
        int level = Math.max(1, Math.min(GearPiece.MAX_ITEM_LEVEL, itemLevel));
        return piece(base, rarity, level, classId, SeededRandom.stream(seed, "forge", 0));
    }

    private static GearPiece piece(GearBase base, Rarity rarity, int itemLevel, String classId, SeededRandom random) {
        List<GearStat> pool = new ArrayList<>(base.stats().subList(1, base.stats().size()));
        List<StatRoll> stats = new ArrayList<>();
        stats.add(new StatRoll(base.primary(), value(base.primary(), rarity, itemLevel, random)));
        while (stats.size() < rarity.statCount() && !pool.isEmpty()) {
            GearStat stat = pool.remove(random.nextInt(pool.size()));
            stats.add(new StatRoll(stat, value(stat, rarity, itemLevel, random)));
        }
        GearSpecial special = null;
        int specialValue = 0;
        if (rarity.hasSpecial()) {
            special = GearSpecial.byOrdinal(random.nextInt(GearSpecial.count()));
            specialValue = special.value(rarity);
        }
        String owner = base.classBound() ? classId : "";
        String nameKey = base.classBound() ? base.nameKey() + "." + path(classId) : base.nameKey();
        return new GearPiece(0, base.id(), nameKey, base.slot(), owner, rarity, itemLevel, stats, special,
                specialValue, true);
    }

    static int value(GearStat stat, Rarity rarity, int itemLevel, SeededRandom random) {
        double max = stat.base() * (1 + PER_LEVEL * (itemLevel - 1)) * rarity.power();
        return Math.max(1, (int) Math.round(max * (LOW_ROLL + (1 - LOW_ROLL) * unit(random))));
    }

    private static Rarity rarity(SeededRandom random, LootTable table) {
        Rarity[] all = Rarity.values();
        double total = 0;
        for (Rarity rarity : all) {
            total += table.rarityWeight(rarity);
        }
        double target = unit(random) * total;
        for (Rarity rarity : all) {
            target -= table.rarityWeight(rarity);
            if (target < 0) {
                return rarity;
            }
        }
        // Arrondi : la dernière rareté de poids positif.
        for (int i = all.length - 1; i >= 0; i--) {
            if (table.rarityWeight(all[i]) > 0) {
                return all[i];
            }
        }
        return Rarity.COMMON;
    }

    private static int pick(SeededRandom random, List<Double> weights) {
        double total = 0;
        for (double weight : weights) {
            total += weight;
        }
        double target = unit(random) * total;
        for (int i = 0; i < weights.size(); i++) {
            target -= weights.get(i);
            if (target < 0) {
                return i;
            }
        }
        return weights.size() - 1;
    }

    /** Nombre uniforme dans [0, 1). */
    private static double unit(SeededRandom random) {
        return (random.nextLong() >>> 11) * 0x1.0p-53;
    }

    private static String path(String id) {
        int colon = id.indexOf(':');
        return colon < 0 ? id : id.substring(colon + 1);
    }
}
