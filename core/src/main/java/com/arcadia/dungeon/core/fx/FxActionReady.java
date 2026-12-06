package com.arcadia.dungeon.core.fx;

import java.util.List;

/**
 * Attaques prêtes à modifier du compositeur (lot FX4) : frappe au sol, souffle en cône, salve de projectiles, estoc en
 * ligne et pluie d'éclairs qui avance. Chacune joue une animation du lanceur, une annonce au sol de la forme exacte de
 * son coup (créée comme le fait {@link FxActionAnnounce}), des effets livrés ({@link FxReadyEffects},
 * {@link FxAnnounces#SHIPPED}, {@code storm_pillar}) et des sons du mod, donc connus de tout serveur. Noms neutres.
 * Fonctions pures, testées ({@code FxActionReadyTest}).
 */
public final class FxActionReady {

    /** Attaques prêtes, dans l'ordre du menu. */
    public static final List<String> NAMES = List.of("ground_slam", "cone_breath", "bolt_volley", "line_thrust",
            "bolt_rain", "cross");

    private static final String S = "arcadia_dungeon:";

    private FxActionReady() {}

    /** Attaque prête {@code name}, {@code null} si elle n'est pas d'ici. */
    public static FxAction of(String name, String label) {
        String l = label == null ? "" : label;
        return switch (name) {
            case "ground_slam" -> new FxAction(l, 34, List.of(anim(0, "attack1")),
                    List.of(cue(18, "ready_quake", FxAction.AT_HIT, 0)),
                    List.of(sound(0, "telegraph", 0.8f, 1), sound(18, "guardian_slam", 1, 0.9f),
                            sound(19, "peaks.rock_impact", 0.8f, 1)),
                    List.of(cue(0, "zone_circle", FxAction.AT_HIT, 0)),
                    List.of(hit(18, FxAction.Form.CIRCLE, 3.5f, 1, 60, 2, 7, 0.9f, 1)), List.of());
            case "cone_breath" -> new FxAction(l, 40, List.of(anim(0, "attack2")),
                    List.of(cue(14, "ready_breath", FxAction.AT_CASTER, 0)),
                    List.of(sound(0, "mist.charge", 0.7f, 1.2f), sound(14, "staff_release", 1, 0.7f),
                            sound(20, "mist.release", 0.6f, 0.8f)),
                    List.of(cue(0, "zone_cone", FxAction.AT_CASTER, 0)),
                    List.of(hit(14, FxAction.Form.CONE, 6, 1, 60, 0, 3, 0.3f, 1),
                            hit(20, FxAction.Form.CONE, 6, 1, 60, 0, 3, 0.3f, 1),
                            hit(26, FxAction.Form.CONE, 6, 1, 60, 0, 3, 0.6f, 1)), List.of());
            case "bolt_volley" -> new FxAction(l, 36, List.of(anim(0, "attack1")),
                    List.of(cue(12, "ready_bolt", FxAction.AT_CASTER, 0), cue(17, "ready_bolt", FxAction.AT_CASTER, 1),
                            cue(22, "ready_bolt", FxAction.AT_CASTER, 2)),
                    List.of(sound(0, "staff_charge", 0.7f, 1.3f), sound(12, "hunter_shot", 1, 1.1f),
                            sound(17, "hunter_shot", 1, 1), sound(22, "hunter_shot", 1, 1.2f)),
                    List.of(cue(0, "zone_line_thin", FxAction.AT_CASTER, 0)),
                    List.of(shot(12), shot(17), shot(22)), List.of());
            case "line_thrust" -> new FxAction(l, 30, List.of(anim(0, "attack1")),
                    List.of(cue(16, "ready_thrust", FxAction.AT_CASTER, 0)),
                    List.of(sound(0, "telegraph", 0.7f, 1.2f), sound(14, "sword_swing", 1, 0.8f),
                            sound(16, "peaks.champion_sword", 1, 1)),
                    List.of(cue(0, "zone_line", FxAction.AT_CASTER, 0)),
                    List.of(hit(16, FxAction.Form.LINE, 7, 2, 60, 0, 8, 1.4f, 1)), List.of());
            case "bolt_rain" -> new FxAction(l, 44, List.of(anim(0, "attack1")),
                    List.of(cue(20, "storm_pillar", FxAction.AT_HIT, 0), cue(26, "storm_pillar", FxAction.AT_HIT, 1),
                            cue(32, "storm_pillar", FxAction.AT_HIT, 2)),
                    List.of(sound(0, "mist.charge", 0.7f, 1), sound(20, "mage_impact", 1, 1),
                            sound(26, "mage_impact", 1, 0.9f), sound(32, "mage_impact", 1, 0.8f)),
                    List.of(cue(0, "zone_circle", FxAction.AT_HIT, 0), cue(6, "zone_circle", FxAction.AT_HIT, 1),
                            cue(12, "zone_circle", FxAction.AT_HIT, 2)),
                    List.of(hit(20, FxAction.Form.CIRCLE, 1.75f, 1, 60, 2.5f, 5, 0.4f, 1),
                            hit(26, FxAction.Form.CIRCLE, 1.75f, 1, 60, 5, 5, 0.4f, 1),
                            hit(32, FxAction.Form.CIRCLE, 1.75f, 1, 60, 7.5f, 5, 0.4f, 1)), List.of());
            case "cross" -> new FxAction(l, 34, List.of(anim(0, "attack2")),
                    List.of(cue(18, "ready_thrust", FxAction.AT_CASTER, 0),
                            cue(18, "ready_thrust", FxAction.AT_CASTER, 1),
                            cue(18, "ready_thrust", FxAction.AT_CASTER, 2),
                            cue(18, "ready_thrust", FxAction.AT_CASTER, 3)),
                    List.of(sound(0, "telegraph", 0.8f, 1), sound(18, "sword_swing", 1, 0.9f)),
                    List.of(cue(0, "zone_line", FxAction.AT_CASTER, 0), cue(0, "zone_line", FxAction.AT_CASTER, 1),
                            cue(0, "zone_line", FxAction.AT_CASTER, 2), cue(0, "zone_line", FxAction.AT_CASTER, 3)),
                    List.of(way(18, 0), way(18, 90), way(18, 180), way(18, -90)), List.of());
            default -> null;
        };
    }

    /** Branche d'une croix : ligne tournée de {@code yaw} degrés autour du lanceur (quatre branches à 90 degrés). */
    private static FxAction.Hit way(int t, float yaw) {
        return new FxAction.Hit(t, FxAction.Form.LINE, 7, 2, 60, 0, 6, false, 1, 1, yaw, false);
    }

    private static FxAction.Anim anim(int t, String state) {
        return new FxAction.Anim(t, state);
    }

    private static FxAction.Cue cue(int t, String fx, String at, int hit) {
        return new FxAction.Cue(t, fx, at, hit);
    }

    private static FxAction.Sound sound(int t, String id, float volume, float pitch) {
        return new FxAction.Sound(t, S + id, volume, pitch);
    }

    private static FxAction.Hit hit(int t, FxAction.Form form, float range, float width, float angle, float offset,
                                    float amount, float knock, float speed) {
        return new FxAction.Hit(t, form, range, width, angle, offset, amount, false, knock, speed);
    }

    private static FxAction.Hit shot(int t) {
        return hit(t, FxAction.Form.PROJECTILE, 12, 0.6f, 60, 0, 3, 0.2f, 1.2f);
    }
}
