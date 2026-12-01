package com.arcadia.dungeon.core.gear;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Table de butin d'un coffre de donjon ({@code dungeon_chest_loot/<id>.json}, ou configuration du monde), choisie par
 * le paramètre {@code loot} du marqueur {@code chest} ({@link #DEFAULT_ID} sans lui).
 *
 * @param dungeonGear    tire aussi la source {@code chest} du butin du donjon ({@code dungeon_loot}), comme avant
 * @param markerItems    donne aussi les objets du marqueur ({@code loot_table} vanilla ou {@code items})
 * @param rollsMin       tirages d'entrées au moins (0 : peut-être aucun)
 * @param rollsMax       tirages d'entrées au plus
 * @param itemLevelBonus ajouté au niveau de classe pour les pièces des entrées
 * @param rarityWeights  poids des raretés des pièces des entrées, avant les bornes de chaque entrée
 * @param coins          rouages par allure de coffre (ordre de {@link ChestStyle})
 * @param xp             expérience de classe par allure de coffre
 */
public record ChestTable(String id, boolean dungeonGear, boolean markerItems, int rollsMin, int rollsMax,
                         int itemLevelBonus, Map<Rarity, Double> rarityWeights, List<Range> coins, List<Integer> xp,
                         List<Entry> entries) {

    /** Table des coffres sans paramètre {@code loot} : le comportement d'avant les tables. */
    public static final String DEFAULT_ID = "arcadia_dungeon:default";
    public static final int MAX_ENTRIES = 32;
    public static final int MAX_ROLLS = 8;
    public static final int MAX_COUNT = 64;
    public static final int MAX_WEIGHT = 1000;
    public static final int MAX_DEPTH = 64;
    public static final int MAX_PLAYERS = 16;
    public static final int MAX_COINS = 100_000;
    public static final int MAX_XP = 10_000;
    /** Rouages et expérience d'avant les tables, par allure (commun, rare, épique, légendaire, boss). */
    public static final List<Range> DEFAULT_COINS = List.of(new Range(3, 7), new Range(6, 11), new Range(10, 17),
            new Range(16, 26), new Range(24, 38));
    public static final List<Integer> DEFAULT_XP = List.of(6, 10, 16, 24, 36);
    /** Poids des raretés par défaut des entrées (ceux d'un ennemi de sanctuaire). */
    public static final Map<Rarity, Double> DEFAULT_RARITY = Map.of(Rarity.COMMON, 58.0, Rarity.UNCOMMON, 28.0,
            Rarity.RARE, 10.0, Rarity.EPIC, 3.5, Rarity.LEGENDARY, 0.5);

    /** Bornes entières incluses. */
    public record Range(int min, int max) {
        public Range {
            if (max < min) {
                throw new IllegalArgumentException("max < min : " + min + ".." + max);
            }
        }

        public boolean contains(int value) {
            return value >= min && value <= max;
        }
    }

    /** Ce que donne une entrée : un objet (du mod ou vanilla), un modèle de pièce, une pièce d'un emplacement. */
    public enum Kind {
        ITEM, GEAR, SLOT;

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * Conditions d'une entrée (toutes vraies pour qu'elle soit tirée).
     *
     * @param depth   profondeur de la salle du coffre
     * @param styles  allures admises, masque de bits sur l'ordre de {@link ChestStyle} ; 0 : toutes
     * @param players joueurs de la partie
     */
    public record Condition(Range depth, int styles, Range players) {
        public static final Condition ALWAYS = new Condition(new Range(0, MAX_DEPTH), 0, new Range(1, MAX_PLAYERS));

        public boolean test(Context context) {
            return depth.contains(context.depth()) && players.contains(context.players())
                    && (styles == 0 || (styles & (1 << context.style().ordinal())) != 0);
        }

        public boolean always() {
            return equals(ALWAYS);
        }
    }

    /**
     * Une entrée de la table.
     *
     * @param target identifiant de l'objet ({@link Kind#ITEM}) ou du modèle de pièce ({@link Kind#GEAR}), ou
     *               emplacement ({@link Kind#SLOT} : {@code weapon}, {@code armor}, {@code charm}, {@code ring})
     * @param count  quantité (piles d'objets, ou nombre de pièces)
     * @param rarity bornes de la rareté des pièces (ordre de {@link Rarity})
     */
    public record Entry(Kind kind, String target, double weight, Range count, Range rarity, Condition when) {}

    /** Où s'ouvre le coffre : profondeur de sa salle, allure, joueurs de la partie. */
    public record Context(int depth, ChestStyle style, int players) {}

    public ChestTable {
        rarityWeights = rarityWeights.isEmpty() ? Map.of() : new EnumMap<>(rarityWeights);
        coins = List.copyOf(coins);
        xp = List.copyOf(xp);
        entries = List.copyOf(entries);
        if (coins.size() != ChestStyle.values().length || xp.size() != ChestStyle.values().length) {
            throw new IllegalArgumentException("une valeur par allure de coffre");
        }
    }

    /** Table qui reproduit le butin d'avant les tables : pièces du donjon, objets du marqueur, rouages et XP fixes. */
    public static ChestTable legacy(String id) {
        return new ChestTable(id, true, true, 0, 0, 0, DEFAULT_RARITY, DEFAULT_COINS, DEFAULT_XP, List.of());
    }

    public double rarityWeight(Rarity rarity) {
        return rarityWeights.getOrDefault(rarity, 0.0);
    }

    /**
     * Rouages d'un coffre de cette allure : minimum plus {@code hash} modulo l'étendue (même calcul qu'avant les
     * tables, pour la table par défaut).
     */
    public int coins(ChestStyle style, long hash) {
        Range range = coins.get(style.ordinal());
        return range.min() + (int) Math.floorMod(hash, (long) range.max() - range.min() + 1);
    }

    public int xp(ChestStyle style) {
        return xp.get(style.ordinal());
    }
}
