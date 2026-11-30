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
    // Fracture (Gardien, débloquée par talent) : marteau levé, coup au sol, failles qui s'éteignent.
    public static final int SLAM_CAST = 8;
    public static final int SLAM_HIT = 2;
    public static final int SLAM_CRACK = 10;
    public static final int SLAM_IMPACT = 40;
    // Chute d'astre (Mage, débloquée par talent) : sceau levé ; cible marquée et astre qui tombe ; éclat.
    public static final int METEOR_CAST = 14;
    /** Ticks entre le lancer et l'impact : règle serveur (dégâts) et dessin de la chute. */
    public static final int METEOR_FALL = 16;
    public static final int METEOR_BLAST = 10;
    public static final int METEOR_IMPACT = 46;
    // Surcadençage (Ingénieur, débloqué par talent) : engrenages qui s'emballent ; aura pendant la durée par défaut.
    public static final int OVERCLOCK_SPIN = 6;
    public static final int OVERCLOCK_BURST = 12;
    public static final int OVERCLOCK = 160;
    // Missile arcanique (sort de base du bâton) : vol à vitesse fixe (règle serveur et dessin), éclat à l'arrivée.
    /** Vitesse du missile en blocs par tick. */
    public static final float MISSILE_SPEED = 1.6f;
    /** Le missile vole au plus ce nombre de ticks (portée de 64 blocs au plus). */
    public static final int MISSILE_MAX_FLIGHT = 40;
    public static final int MISSILE_BURST = 14;
    /** Tir chargé : clic droit maintenu au moins ce nombre de ticks (règle serveur et jauge du viseur). */
    public static final int MISSILE_CHARGE = 20;
    /** En dessous de ce nombre de ticks maintenus, la jauge du viseur reste cachée (simple clic). */
    public static final int MISSILE_CHARGE_SHOWN = 4;
    public static final int CHARGED_MISSILE_BURST = 22;
    // Pluie de flèches (Chasseur) : arc levé ; flèches qui tombent sur la zone, entrave qui reste.
    public static final int VOLLEY_CAST = 10;
    public static final int VOLLEY_RAIN = 12;
    public static final int VOLLEY_IMPACT = 60;
    // Bond du familier (Chasseur) : appel ; saut du familier vers la cible, morsure, entrave.
    public static final int POUNCE_CAST = 10;
    public static final int POUNCE_LEAP = 6;
    public static final int POUNCE_IMPACT = 36;
    // Marque du chasseur (débloquée par talent) : visée ; sceau au-dessus de la cible pendant la durée par défaut.
    public static final int MARK_CAST = 10;
    public static final int MARK_DRAW = 6;
    public static final int MARK = 160;
    // Flèches de l'arc (attaque de base) : même vol que le missile, éclat plus sec.
    public static final int ARROW_BURST = 10;
    public static final int CHARGED_ARROW_BURST = 18;
    // Familier : apparition (cercle et assemblage), morsure, chute (éclats et pièces).
    public static final int FAMILIAR_SUMMON = 30;
    public static final int FAMILIAR_BITE = 10;
    public static final int FAMILIAR_DOWN = 30;
    // Coups des armes : étincelles calées sur la frappe de la pose.
    public static final int COMBO_SPARKS = 18;
    // Commun
    public static final int FADE = 6;

    /** Couleur du Chasseur (RGB). */
    public static final int HUNTER = 0xFF7A6B;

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
            case "charged_missile" -> phase == 0 ? MISSILE_MAX_FLIGHT : CHARGED_MISSILE_BURST;
            case "slam" -> phase == 0 ? SLAM_CAST : SLAM_IMPACT;
            case "meteor" -> phase == 0 ? METEOR_CAST : phase == 1 ? METEOR_FALL + 4 : METEOR_IMPACT;
            case "overclock" -> phase == 0 ? OVERCLOCK : OVERCLOCK_BURST;
            case "combo_hammer", "combo_wrench" -> COMBO_SPARKS;
            case "volley" -> phase == 0 ? VOLLEY_CAST : VOLLEY_IMPACT;
            case "pounce" -> phase == 0 ? POUNCE_CAST : POUNCE_IMPACT;
            case "mark" -> phase == 0 ? MARK_CAST : MARK;
            case "hunter_arrow" -> phase == 0 ? MISSILE_MAX_FLIGHT : ARROW_BURST;
            case "charged_arrow" -> phase == 0 ? MISSILE_MAX_FLIGHT : CHARGED_ARROW_BURST;
            case "familiar_summon" -> FAMILIAR_SUMMON;
            case "familiar_bite" -> FAMILIAR_BITE;
            case "familiar_down" -> FAMILIAR_DOWN;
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
            case "slam" -> phase == 0 ? 3 : 1;
            case "meteor" -> phase == 0 ? 4 : phase == 1 ? METEOR_FALL - 4 : 1;
            case "overclock" -> phase == 0 ? OVERCLOCK_SPIN : 1;
            case "volley" -> phase == 0 ? 4 : VOLLEY_RAIN - 4;
            case "pounce" -> phase == 0 ? 4 : 1;
            case "mark" -> phase == 0 ? 4 : MARK_DRAW;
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
            case "slam" -> phase == 0 ? 6 : SLAM_HIT + SLAM_CRACK;
            case "meteor" -> phase == 0 ? 10 : phase == 1 ? METEOR_FALL : METEOR_BLAST;
            case "overclock" -> phase == 0 ? OVERCLOCK_BURST : 6;
            case "volley" -> phase == 0 ? 7 : VOLLEY_RAIN + 4;
            case "pounce" -> phase == 0 ? 7 : POUNCE_LEAP + 2;
            case "mark" -> phase == 0 ? 7 : MARK_DRAW + 6;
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

    /** Couleur signature (RGB) du porteur d'un effet : Gardien, Mage, Ingénieur ou Chasseur. */
    public static int classColor(String effect) {
        return switch (effect) {
            case "charge", "ward", "combo_hammer", "slam" -> 0xF2B544;
            case "bolt", "healing_circle", "arcane_missile", "charged_missile", "meteor" -> 0x6FA8FF;
            case "turret", "slow_bomb", "combo_wrench", "overclock" -> 0x5CF2B0;
            case "volley", "pounce", "mark", "hunter_arrow", "charged_arrow", "familiar_summon", "familiar_bite",
                 "familiar_down" -> HUNTER;
            default -> 0xFFFFFF;
        };
    }
}
