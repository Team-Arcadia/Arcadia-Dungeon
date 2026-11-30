package com.arcadia.dungeon.fxlab;

import com.arcadia.dungeon.ArcadiaDungeon;

import java.util.Locale;
import java.util.Optional;

/**
 * Sorts du banc d'essai (opérateurs seulement, hors du jeu normal) : chacun mêle un élément magique (portail, faille,
 * cercle de cristal) et un élément mécanique concret (chaînes, pistons, engrenages, mâchoire, boulons). Les temps
 * sont partagés par le serveur (coups) et le client (dessin). Voir docs/BANC-SORTS.md. Pour retirer le banc :
 * supprimer les paquets {@code fxlab} et {@code client.fxlab} et leurs deux lignes d'enregistrement.
 *
 * Chaque sort commence par une charge de {@code charge} ticks (montée en tension visible et sonore), puis la
 * relâche ; les temps des sorts sont comptés depuis la relâche, sauf {@link #fxTicks} et {@link #hitTick} qui
 * comptent depuis le lancement.
 */
public enum LabSpell {
    // charge, effet après la relâche, coup après la relâche, cible
    CHAIN_PORTAL(22, 80, 14, true),
    SPRING_JAW(16, 50, 12, true),
    GRAPPLE(12, 32, 8, true),
    PISTON_RIFT(18, 50, 6, false),
    PUNCH_RING(20, 40, 7, false),
    GEAR_GRINDER(14, 90, 14, false),
    BOLT_RAIN(20, 60, 12, false),
    SHOCK_ANVIL(22, 50, 14, false),
    TESLA_CHAIN(16, 34, 4, true),
    STEAM_GEYSER(18, 60, 10, false),
    // sorts d'essai « grand format » : longue charge, mise en scène, blocs du terrain soulevés
    CHAIN_GATE(34, 90, 8, false),
    ENGINE_HEART(30, 80, 34, false),
    GEAR_ARCH(30, 96, 14, false),
    CRYSTAL_SPIRE(20, 110, 20, false),
    SKY_HAMMER(36, 70, 12, false);

    /** Porte des chaînes : rayon de saisie, immobilisation, dégâts. */
    public static final float GATE_RADIUS = 6;
    public static final int GATE_HOLD = 50;
    /** Cœur de machine : rayon d'aspiration (de la relâche au coup), rayon et dégâts de l'explosion. */
    public static final float HEART_PULL = 9;
    public static final float HEART_BLAST = 6;
    public static final float HEART_HEIGHT = 2.6f;
    /** Arche d'engrenages : pieux qui tombent du coup jusqu'au tick {@link #ARCH_LAST} après la relâche. */
    public static final float ARCH_RADIUS = 5;
    public static final float ARCH_HEIGHT = 15;
    public static final int ARCH_STAKES = 40;
    public static final int ARCH_LAST = 64;
    public static final int ARCH_HIT_STEP = 6;
    /** Flèche de cristal : portée et nombre de tirs, un tous les {@link #SPIRE_STEP} ticks. */
    public static final float SPIRE_RANGE = 10;
    public static final int SPIRE_SHOTS = 8;
    public static final int SPIRE_STEP = 8;
    public static final float SPIRE_HEIGHT = 5.5f;
    /** Marteau-pilon céleste : hauteur de départ de la tête, rayon de l'impact. */
    public static final float HAMMER_HEIGHT = 22;
    public static final float HAMMER_RADIUS = 6;

    /** Pistons de la faille, un tous les {@link #PISTON_STEP} ticks, espacés de {@link #PISTON_SPACING} blocs. */
    public static final int PISTONS = 6;
    public static final int PISTON_STEP = 3;
    public static final float PISTON_SPACING = 1.3f;
    public static final float PISTON_FIRST = 1.6f;
    /** Rayon de la couronne de poinçons autour du lanceur. */
    public static final float RING_RADIUS = 2.6f;
    public static final int RING_SPIKES = 10;
    /** Zone des engrenages, de la pluie de boulons et de l'enclume. */
    public static final float ZONE_RADIUS = 3;
    /** Bonds de l'arc en chaîne, un tous les {@link #TESLA_STEP} ticks. */
    public static final int TESLA_HOPS = 4;
    public static final int TESLA_STEP = 4;
    public static final float TESLA_RANGE = 6;
    /** Chute des boulons : premier, dernier et pas des coups. */
    public static final int BOLT_LAST = 44;
    public static final int BOLT_HIT_STEP = 5;
    /** Fin de l'immobilisation des chaînes et de la mâchoire. */
    public static final int CHAIN_RELEASE = 70;
    public static final int JAW_RELEASE = 44;

    /** Durée de la charge avant la relâche. */
    public final int charge;
    /** Durée de l'effet visuel, charge comprise (sans la trace laissée au sol). */
    public final int fxTicks;
    /** Tick du coup (ou du premier coup), charge comprise. */
    public final int hitTick;
    /** Une créature visée est nécessaire. */
    public final boolean target;

    LabSpell(int charge, int act, int hit, boolean target) {
        this.charge = charge;
        this.fxTicks = charge + act;
        this.hitTick = charge + hit;
        this.target = target;
    }

    /** Tick depuis le lancement d'un instant compté depuis la relâche. */
    public int at(int afterRelease) {
        return charge + afterRelease;
    }

    /** Identifiant de commande : {@code chain_portal}. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Identifiant d'effet : {@code arcadia_dungeon:lab_chain_portal}. */
    public String effectId() {
        return ArcadiaDungeon.MOD_ID + ":lab_" + id();
    }

    public String nameKey() {
        return "arcadia_dungeon.spelltest." + id() + ".name";
    }

    public String descKey() {
        return "arcadia_dungeon.spelltest." + id() + ".desc";
    }

    public static Optional<LabSpell> byId(String id) {
        for (LabSpell spell : values()) {
            if (spell.id().equals(id)) {
                return Optional.of(spell);
            }
        }
        return Optional.empty();
    }
}
