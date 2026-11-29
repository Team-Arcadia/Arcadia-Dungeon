package com.arcadia.dungeon.core.fx;

/**
 * Durées (ticks) et rythme des effets visuels de compétences, partagés client et tests. Chaque effet suit trois
 * temps : anticipation (l'énergie se rassemble, le cercle se trace), impact (le coup), rémanence (ce qui reste
 * et s'éteint). Les durées longues suivent les valeurs par défaut des classes (ward 8 s, tourelle 15 s,
 * entrave 5 s) : purement visuel, aucune règle de jeu n'en dépend.
 */
public final class SkillTimelines {

    /** Temps d'une timeline. */
    public static final int ANTICIPATION = 0;
    public static final int IMPACT = 1;
    public static final int REMANENCE = 2;

    // Charge (Gardien) : lancer = prise d'élan puis course ; impact = arrivée.
    public static final int CHARGE_WINDUP = 3;
    public static final int CHARGE_DASH = 12;
    public static final int CHARGE_CAST = 22;
    public static final int CHARGE_HIT = 3;
    public static final int CHARGE_SHOCK = 12;
    public static final int CHARGE_IMPACT = 34;
    // Rempart (Gardien)
    public static final int WARD_DRAW = 6;
    public static final int WARD_POP = 11;
    public static final int WARD = 160;
    /** Le rempart se brise en éclats à partir de ce tick. */
    public static final int WARD_BREAK = 148;
    // Trait arcanique (Mage) : sceau devant la main, vol, éclat, rémanence.
    public static final int BOLT_SIGIL = 10;
    public static final int BOLT_FLIGHT = 4;
    public static final int BOLT_BURST = 8;
    public static final int BOLT_IMPACT = 24;
    // Cercle de soin (Mage)
    public static final int HEAL_DRAW = 8;
    public static final int HEAL_BLOOM = 15;
    public static final int HEAL = 60;
    // Tourelle (Ingénieur) : déploiement, mise sous tension, présence ; tir.
    public static final int TURRET_DEPLOY = 6;
    public static final int TURRET_SPAWN = 11;
    public static final int TURRET = 300;
    public static final int TURRET_ZAP = 3;
    public static final int TURRET_SHOT = 12;
    // Bombe entravante (Ingénieur) : vol, explosion, champ qui persiste.
    public static final int BOMB_CAST = 8;
    public static final int BOMB_FLIGHT = 8;
    public static final int BOMB_BLAST = 10;
    public static final int BOMB_RING = 100;
    // Missile arcanique (sort de base du bâton) : vol à vitesse fixe (règle serveur et dessin), éclat à l'arrivée.
    /** Vitesse du missile en blocs par tick. */
    public static final float MISSILE_SPEED = 1.6f;
    /** Le missile vole au plus ce nombre de ticks (portée de 64 blocs au plus). */
    public static final int MISSILE_MAX_FLIGHT = 40;
    public static final int MISSILE_BURST = 14;
    // Coups des armes : étincelles calées sur la frappe de la pose.
    public static final int COMBO_SPARKS = 18;
    // Commun
    public static final int FADE = 6;

    private SkillTimelines() {}

    /** Durée totale d'un effet {@code effect} (id court : charge, ward...) pour la phase donnée (0 lancer, 1 impact). */
    public static int duration(String effect, int phase) {
        return switch (effect) {
            case "charge" -> phase == 0 ? CHARGE_CAST : CHARGE_IMPACT;
            case "ward" -> WARD;
            case "bolt" -> phase == 0 ? BOLT_SIGIL : BOLT_FLIGHT + BOLT_IMPACT;
            case "healing_circle" -> HEAL;
            case "turret" -> phase == 0 ? TURRET : TURRET_SHOT;
            case "slow_bomb" -> phase == 0 ? BOMB_CAST : BOMB_FLIGHT + BOMB_RING;
            case "arcane_missile" -> phase == 0 ? MISSILE_MAX_FLIGHT : MISSILE_BURST;
            case "combo_hammer", "combo_wrench" -> COMBO_SPARKS;
            default -> 0;
        };
    }

    /** Tick où l'anticipation laisse place à l'impact. */
    public static int impactStart(String effect, int phase) {
        return switch (effect) {
            case "charge" -> phase == 0 ? CHARGE_WINDUP : 1;
            case "ward" -> WARD_DRAW;
            case "bolt" -> phase == 0 ? 3 : BOLT_FLIGHT;
            case "healing_circle" -> HEAL_DRAW;
            case "turret" -> phase == 0 ? TURRET_DEPLOY : 1;
            case "slow_bomb" -> phase == 0 ? 2 : BOMB_FLIGHT;
            default -> 0;
        };
    }

    /** Tick où l'impact laisse place à la rémanence. */
    public static int remanenceStart(String effect, int phase) {
        return switch (effect) {
            case "charge" -> phase == 0 ? CHARGE_DASH : CHARGE_SHOCK;
            case "ward" -> WARD_POP;
            case "bolt" -> phase == 0 ? 6 : BOLT_FLIGHT + BOLT_BURST;
            case "healing_circle" -> HEAL_BLOOM;
            case "turret" -> phase == 0 ? TURRET_SPAWN : TURRET_ZAP + 1;
            case "slow_bomb" -> phase == 0 ? 5 : BOMB_FLIGHT + BOMB_BLAST;
            default -> 0;
        };
    }

    /** Temps de la timeline à cet âge : {@link #ANTICIPATION}, {@link #IMPACT} ou {@link #REMANENCE}. */
    public static int beat(String effect, int phase, float age) {
        if (age < impactStart(effect, phase)) {
            return ANTICIPATION;
        }
        return age < remanenceStart(effect, phase) ? IMPACT : REMANENCE;
    }

    /** Couleur signature (RGB) du porteur d'un effet : Gardien, Mage ou Ingénieur. */
    public static int classColor(String effect) {
        return switch (effect) {
            case "charge", "ward", "combo_hammer" -> 0xF2B544;
            case "bolt", "healing_circle", "arcane_missile" -> 0x6FA8FF;
            case "turret", "slow_bomb", "combo_wrench" -> 0x5CF2B0;
            default -> 0xFFFFFF;
        };
    }
}
