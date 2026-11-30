package com.arcadia.dungeon.core.fx;

import static com.arcadia.dungeon.core.fx.PoseClip.IN_CUBIC;
import static com.arcadia.dungeon.core.fx.PoseClip.IN_OUT_SINE;
import static com.arcadia.dungeon.core.fx.PoseClip.LINEAR;
import static com.arcadia.dungeon.core.fx.PoseClip.OUT_BACK;
import static com.arcadia.dungeon.core.fx.PoseClip.OUT_CUBIC;
import static com.arcadia.dungeon.core.fx.PoseClip.OUT_EXPO;

/**
 * Les poses du joueur : enchaînements des armes (marteau du Gardien, clé de l'Ingénieur), sort de base du bâton,
 * incantations et gestes des six compétences, garde du rempart. Chaque coup suit trois temps : anticipation
 * courte (2 à 5 ticks, l'attaque vanilla part au clic), frappe sur une courbe rapide, retour en douceur.
 */
public final class PoseClips {

    /** Marteau : frappe horizontale de droite à gauche. */
    public static final PoseClip HAMMER_SWING = PoseClip.builder()
            .key(0, LINEAR)
            .key(3, OUT_CUBIC).main(-1.35f, 0.95f, 0.25f).body(0.4f).hand(0.12f, 0.06f, 0.05f, 10, -35, -65)
            .key(5, OUT_EXPO).strike().main(-1.45f, -0.85f, -0.1f).body(-0.45f).hand(-0.38f, -0.04f, -0.12f, -5, 45, 75)
            .key(8, OUT_CUBIC).main(-1.35f, -1.0f, -0.15f).body(-0.5f).hand(-0.42f, -0.08f, -0.1f, -10, 50, 85)
            .key(16, IN_OUT_SINE).rest()
            .build();
    /** Marteau : revers de gauche à droite. */
    public static final PoseClip HAMMER_BACKHAND = PoseClip.builder()
            .key(0, LINEAR)
            .key(3, OUT_CUBIC).main(-1.4f, -0.95f, -0.2f).body(-0.45f).hand(-0.3f, 0.05f, 0, 10, 35, 70)
            .key(5, OUT_EXPO).strike().main(-1.4f, 0.9f, 0.35f).body(0.4f).hand(0.25f, -0.04f, -0.1f, -5, -45, -75)
            .key(8, OUT_CUBIC).main(-1.3f, 1.05f, 0.4f).body(0.45f).hand(0.3f, -0.08f, -0.08f, -10, -50, -85)
            .key(16, IN_OUT_SINE).rest()
            .build();
    /** Marteau : coup vertical écrasant à deux mains (dernier coup). */
    public static final PoseClip HAMMER_SLAM = PoseClip.builder().twoHanded().blend(1.5f, 6)
            .key(0, LINEAR)
            .key(5, OUT_CUBIC).main(-2.95f, -0.3f, 0).off(-2.95f, 0.45f, 0).body(0.1f).hand(0, 0.28f, 0.12f, 55, 0, 0)
            .key(7, IN_CUBIC).strike().main(-0.85f, -0.35f, 0).off(-0.85f, 0.5f, 0).body(0)
            .hand(-0.05f, -0.28f, -0.3f, -95, 5, 0)
            .key(11, OUT_CUBIC).main(-0.75f, -0.35f, 0).off(-0.8f, 0.5f, 0).hand(-0.05f, -0.32f, -0.3f, -100, 5, 0)
            .key(22, IN_OUT_SINE).rest()
            .build();

    /** Clé : coup en tournant la clé. */
    public static final PoseClip WRENCH_TWIST = PoseClip.builder()
            .key(0, LINEAR)
            .key(2, OUT_CUBIC).main(-1.2f, 0.45f, 0.1f).body(0.25f).hand(0.08f, 0.02f, 0.06f, 5, -20, -50)
            .key(4, OUT_EXPO).strike().main(-1.6f, -0.45f, -0.1f).body(-0.3f).hand(-0.22f, 0, -0.18f, -10, 30, 110)
            .key(6, OUT_CUBIC).main(-1.5f, -0.55f, -0.1f).hand(-0.25f, -0.02f, -0.15f, -10, 35, 140)
            .key(12, IN_OUT_SINE).rest()
            .build();
    /** Clé : tour inverse. */
    public static final PoseClip WRENCH_RETURN = PoseClip.builder()
            .key(0, LINEAR)
            .key(2, OUT_CUBIC).main(-1.25f, -0.5f, -0.1f).body(-0.3f).hand(-0.2f, 0.03f, 0.04f, 5, 20, 60)
            .key(4, OUT_EXPO).strike().main(-1.55f, 0.4f, 0.2f).body(0.25f).hand(0.15f, 0, -0.15f, -10, -30, -110)
            .key(6, OUT_CUBIC).main(-1.45f, 0.5f, 0.25f).body(0.3f).hand(0.18f, -0.02f, -0.12f, -10, -35, -140)
            .key(12, IN_OUT_SINE).rest()
            .build();
    /** Clé : estoc (dernier coup). */
    public static final PoseClip WRENCH_THRUST = PoseClip.builder()
            .key(0, LINEAR)
            .key(2, OUT_CUBIC).main(-1.25f, 0.25f, 0).body(0.4f).hand(0.05f, -0.02f, 0.22f, -55, 0, 0)
            .key(4, OUT_EXPO).strike().main(-1.65f, -0.05f, 0).body(-0.35f).hand(-0.05f, 0.06f, -0.5f, -75, 0, 0)
            .key(7, OUT_CUBIC).hand(-0.05f, 0.05f, -0.48f, -72, 0, 0)
            .key(14, IN_OUT_SINE).rest()
            .build();

    /** Bâton : missile arcanique, bâton pointé d'un coup sec. */
    public static final PoseClip STAFF_MISSILE = PoseClip.builder()
            .key(0, LINEAR)
            .key(2, OUT_EXPO).strike().main(-1.65f, -0.1f, 0).hand(-0.02f, 0.06f, -0.22f, -35, 0, 0)
            .key(5, OUT_CUBIC).main(-1.55f, -0.1f, 0).hand(-0.02f, 0.05f, -0.18f, -30, 0, 0)
            .key(12, IN_OUT_SINE).rest()
            .build();
    /** Trait : bâton levé puis pointé, main libre en appui. */
    public static final PoseClip BOLT = PoseClip.builder().twoHanded()
            .key(0, LINEAR)
            .key(2, OUT_CUBIC).main(-2.5f, 0.1f, 0.1f).off(-1.0f, 0.3f, 0).hand(0, 0.2f, 0.1f, 30, 0, 0)
            .key(4, OUT_BACK).strike().main(-1.65f, -0.05f, 0).off(-0.7f, 0.4f, 0).hand(-0.02f, 0.06f, -0.25f, -40, 0, 0)
            .key(9, OUT_CUBIC).main(-1.6f, -0.05f, 0).off(-0.6f, 0.35f, 0).hand(-0.02f, 0.05f, -0.22f, -35, 0, 0)
            .key(18, IN_OUT_SINE).rest()
            .build();
    /** Cercle de soin : bâton levé haut, l'autre main ouverte vers le ciel. */
    public static final PoseClip HEALING_CIRCLE = PoseClip.builder().twoHanded().blend(2, 8)
            .key(0, LINEAR)
            .key(4, OUT_CUBIC).main(-2.9f, -0.15f, 0.15f).off(-2.5f, 0.35f, -0.2f).hand(0, 0.3f, 0.05f, 25, 0, 0)
            .key(8, OUT_BACK).strike().main(-3.05f, -0.1f, 0.1f).off(-2.7f, 0.3f, -0.3f).hand(0, 0.34f, 0.05f, 30, 0, 0)
            .key(24, LINEAR)
            .key(34, IN_OUT_SINE).rest()
            .build();
    /** Charge : marteau bas, rempart en avant, buste tourné. */
    public static final PoseClip CHARGE = PoseClip.builder().twoHanded()
            .key(0, LINEAR)
            .key(2, OUT_CUBIC).strike().main(-0.9f, 0.35f, 0.2f).off(-1.35f, 0.5f, 0).body(-0.25f)
            .hand(0.05f, -0.05f, -0.1f, -20, 0, -10)
            .key(12, LINEAR)
            .key(16, IN_OUT_SINE).rest()
            .build();
    /** Rempart (compétence) : marteau brandi, rempart en avant. */
    public static final PoseClip WARD = PoseClip.builder().twoHanded()
            .key(0, LINEAR)
            .key(3, OUT_CUBIC).main(-2.9f, 0.2f, 0.2f).off(-1.5f, 0.55f, 0).hand(0, 0.25f, 0.05f, 30, 0, -10)
            .key(6, OUT_BACK).strike().main(-3.1f, 0.1f, 0.15f).off(-1.55f, 0.6f, 0).hand(0, 0.3f, 0.05f, 35, 0, -10)
            .key(14, LINEAR)
            .key(22, IN_OUT_SINE).rest()
            .build();
    /** Tourelle : les deux mains posent l'appareil devant soi. */
    public static final PoseClip TURRET = PoseClip.builder().twoHanded()
            .key(0, LINEAR)
            .key(3, OUT_CUBIC).main(-0.9f, -0.1f, 0).off(-0.9f, 0.1f, 0).hand(0, -0.15f, -0.1f, -40, 0, 0)
            .key(6, OUT_BACK).strike().main(-0.75f, -0.2f, 0).off(-0.75f, 0.2f, 0).hand(0, -0.2f, -0.15f, -55, 0, 0)
            .key(10, LINEAR)
            .key(18, IN_OUT_SINE).rest()
            .build();
    /** Bombe : armée par-dessus l'épaule puis lancée. */
    public static final PoseClip SLOW_BOMB = PoseClip.builder().twoHanded()
            .key(0, LINEAR)
            .key(3, OUT_CUBIC).main(-2.7f, 0.55f, 0.3f).off(-0.6f, 0.2f, 0).body(0.45f).hand(0.1f, 0.2f, 0.2f, 40, -10, -20)
            .key(5, OUT_EXPO).strike().main(-1.3f, -0.35f, -0.1f).off(-0.3f, 0.1f, 0).body(-0.35f)
            .hand(-0.1f, -0.05f, -0.25f, -50, 10, 10)
            .key(8, OUT_CUBIC)
            .key(16, IN_OUT_SINE).rest()
            .build();

    /** Garde du rempart levé (tenue tant que le joueur bloque) : rempart en travers, marteau armé derrière. */
    private static final float[] GUARD = guard();
    private static final float[] STAFF_CHARGE = staffCharge();

    private static final PoseClip[] HAMMER = {HAMMER_SWING, HAMMER_BACKHAND, HAMMER_SLAM};
    private static final PoseClip[] WRENCH = {WRENCH_TWIST, WRENCH_RETURN, WRENCH_THRUST};

    private PoseClips() {}

    /** Valeur d'un canal de la garde (canaux de {@link PoseClip}). */
    public static float guard(int channel) {
        return GUARD[channel];
    }

    /** Pose tenue pendant la charge du bâton : bâton pointé devant, main libre posée sur la hampe. */
    public static float staffCharge(int channel) {
        return STAFF_CHARGE[channel];
    }

    /**
     * Pose du coup de rang {@code step} d'une série de {@code hits} : le dernier coup est toujours le coup final
     * de l'arme, les autres alternent. {@code null} si l'arme n'a pas d'enchaînement.
     */
    public static PoseClip combo(String weapon, int step, int hits) {
        PoseClip[] clips = switch (weapon) {
            case "hammer" -> HAMMER;
            case "wrench" -> WRENCH;
            default -> null;
        };
        if (clips == null || step < 0) {
            return null;
        }
        if (hits > 1 && step >= hits - 1) {
            return clips[2];
        }
        return clips[step % 2];
    }

    /** Pose d'une compétence ou du sort de base (id court : bolt, charge...), {@code null} si aucune. */
    public static PoseClip skill(String effect) {
        return switch (effect) {
            case "charge" -> CHARGE;
            case "ward" -> WARD;
            case "bolt" -> BOLT;
            case "healing_circle" -> HEALING_CIRCLE;
            case "turret" -> TURRET;
            case "slow_bomb" -> SLOW_BOMB;
            case "arcane_missile", "charged_missile" -> STAFF_MISSILE;
            case "slam" -> HAMMER_SLAM;
            case "meteor" -> HEALING_CIRCLE;
            case "overclock" -> TURRET;
            default -> null;
        };
    }

    private static float[] staffCharge() {
        float[] pose = new float[PoseClip.CHANNELS];
        pose[PoseClip.MAIN_X] = -1.6f;
        pose[PoseClip.MAIN_Y] = -0.1f;
        pose[PoseClip.OFF_X] = -1.25f;
        pose[PoseClip.OFF_Y] = 0.55f;
        return pose;
    }

    private static float[] guard() {
        float[] pose = new float[PoseClip.CHANNELS];
        pose[PoseClip.MAIN_X] = -2.05f;
        pose[PoseClip.MAIN_Y] = 0.25f;
        pose[PoseClip.MAIN_Z] = 0.3f;
        pose[PoseClip.OFF_X] = -1.45f;
        pose[PoseClip.OFF_Y] = 0.75f;
        pose[PoseClip.OFF_Z] = -0.05f;
        return pose;
    }
}
