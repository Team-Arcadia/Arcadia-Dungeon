package com.arcadia.dungeon.core.trap;

import java.util.Locale;

/**
 * Pièges « magie et mécanique » du marqueur {@code trap} : forme de la zone dangereuse, télégraphe minimal, durée
 * du coup, dégâts de base et recharge par défaut. Données seules, sans Minecraft. Voir docs/PIEGES.md.
 */
public enum TrapKind {
    /** Portail au sol d'où jaillissent des chaînes qui immobilisent. */
    CHAIN_SNARE(Shape.ZONE, 24, 60, 2, 0, 100, 0x8C6BFF, 0xC9D2E0),
    /** Lame pendulaire mécanique qui balaie le passage d'un côté à l'autre. */
    PENDULUM(Shape.LINE, 20, 40, 6, 20, 60, 0xFFB347, 0xD8DEE8),
    /** Piston mural qui repousse violemment tout ce qui est devant lui. */
    PISTON_WALL(Shape.LINE, 22, 12, 3, 0, 80, 0xFF8A3D, 0xB87333),
    /** Dalles qui se fendent et tombent, révélant une faille arcanique. */
    COLLAPSE_RIFT(Shape.ZONE, 30, 60, 2, 10, 160, 0xA05CFF, 0x5E3A8C),
    /** Bouches de vapeur brûlante qui crachent l'une après l'autre. */
    STEAM_VENTS(Shape.LINE, 20, 0, 3, 0, 80, 0xFFE2B0, 0xFF7A3D),
    /** Arc électrique entre deux bobines de laiton. */
    TESLA_COILS(Shape.LINE, 24, 40, 4, 10, 100, 0x7FD8FF, 0xE8F6FF),
    /** Engrenages qui sortent du sol et broient. */
    GEAR_GRINDER(Shape.ZONE, 24, 60, 1.5, 8, 100, 0xFFC857, 0xB87333),
    /** Faille au plafond qui fait pleuvoir des boulons chauffés au rouge. */
    BOLT_RAIN(Shape.ZONE, 26, 40, 1.5, 5, 120, 0xFF5A36, 0xFFB347),
    /** Tourelle de cristal qui sort du sol, vise puis tire. */
    CRYSTAL_TURRET(Shape.POINT, 30, 60, 3, 0, 140, 0xD07CFF, 0x7FD8FF),
    /** Scie circulaire qui court sur un rail, aller et retour. */
    SAW_RAIL(Shape.LINE, 20, 0, 5, 0, 60, 0xFFD27F, 0xD8DEE8),
    /** Chute de rochers du plafond : poussière et ombres au sol, puis les blocs s'écrasent (donjon des Cimes). */
    ROCKFALL(Shape.ZONE, 34, 30, 5, 0, 140, 0xE8A23A, 0x8A8F98);

    /** Zone dangereuse : boîte du marqueur, ligne devant le noyau ou portée autour de lui. */
    public enum Shape { ZONE, LINE, POINT }

    /** Part de la vie maximale qu'un seul coup de piège ne dépasse jamais. */
    public static final double MAX_HIT_SHARE = 0.45;
    /** Tirs de la tourelle de cristal par déclenchement, et ticks entre deux tirs. */
    public static final int TURRET_SHOTS = 4;
    public static final int TURRET_PERIOD = 14;
    /** Ticks par bloc de la scie (un sens) et des bouches de vapeur (décalage d'une bouche à la suivante). */
    public static final int SAW_TICKS_PER_BLOCK = 3;
    public static final int VENT_STEP = 4;
    public static final int VENT_BURST = 10;

    private final Shape shape;
    private final int telegraph;
    private final int active;
    private final double damage;
    private final int hitEvery;
    private final int cooldown;
    private final int main;
    private final int accent;

    TrapKind(Shape shape, int telegraph, int active, double damage, int hitEvery, int cooldown, int main, int accent) {
        this.shape = shape;
        this.telegraph = telegraph;
        this.active = active;
        this.damage = damage;
        this.hitEvery = hitEvery;
        this.cooldown = cooldown;
        this.main = main;
        this.accent = accent;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Shape shape() {
        return shape;
    }

    /** Télégraphe minimal (ticks) : aucun réglage ne le raccourcit. */
    public int minTelegraph() {
        return telegraph;
    }

    /** Télégraphe effectif : le réglage, jamais sous le minimum du piège. */
    public int telegraph(int requested) {
        return Math.max(telegraph, requested);
    }

    /** Durée du coup (ticks) pour une longueur de piège donnée. */
    public int activeTicks(int length) {
        int n = Math.max(1, length);
        return switch (this) {
            case STEAM_VENTS -> (n - 1) * VENT_STEP + VENT_BURST;
            case SAW_RAIL -> 2 * n * SAW_TICKS_PER_BLOCK;
            default -> active;
        };
    }

    /** Dégâts de base d'un coup. */
    public double damage() {
        return damage;
    }

    /** Ticks entre deux coups au même joueur pendant un déclenchement ; 0 : un coup par déclenchement. */
    public int hitEvery() {
        return hitEvery;
    }

    /** Recharge par défaut (ticks) après la fin du coup. */
    public int defaultCooldown() {
        return cooldown;
    }

    public int mainColor() {
        return main;
    }

    public int accentColor() {
        return accent;
    }

    /**
     * Dégâts d'un coup : base x puissance du marqueur x multiplicateur de profondeur du donjon, bornés à
     * {@link #MAX_HIT_SHARE} de la vie maximale de la victime (jamais de mort d'un seul coup en pleine vie).
     */
    public double hit(double power, double depthMultiplier, double maxHealth) {
        double raw = damage * Math.max(0, power) * Math.max(0.1, depthMultiplier);
        return Math.min(raw, maxHealth * MAX_HIT_SHARE);
    }

    public static String[] ids() {
        TrapKind[] values = values();
        String[] ids = new String[values.length];
        for (int i = 0; i < values.length; i++) {
            ids[i] = values[i].id();
        }
        return ids;
    }

    /** @return {@code null} si l'identifiant est inconnu */
    public static TrapKind parse(String id) {
        for (TrapKind kind : values()) {
            if (kind.id().equals(id)) {
                return kind;
            }
        }
        return null;
    }

    /** Par indice (données d'entité) ; hors bornes : le premier. */
    public static TrapKind byIndex(int index) {
        TrapKind[] values = values();
        return index >= 0 && index < values.length ? values[index] : values[0];
    }
}
