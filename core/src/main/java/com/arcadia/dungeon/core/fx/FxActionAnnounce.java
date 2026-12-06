package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.model.Problem;

import java.util.ArrayList;
import java.util.List;

/**
 * Annonce au sol tirée d'un moment de dégâts (lot FX4) : l'annonce livrée qui épouse la forme du coup
 * ({@link FxAnnounces#SHIPPED} : cercle, cône de 60, 90 ou 120°, ligne large ou fine), liée au coup (le jeu lui donne
 * alors son rayon ou sa portée, et la durée jusqu'au coup), placée au centre du cercle ou au lanceur, partie
 * {@value #LEAD} ticks avant la frappe au plus. {@link #sync} la crée ou la remet d'accord ; {@link #follow} la garde
 * d'accord quand le coup change (forme, ouverture, largeur, temps). Fonctions pures, testées
 * ({@code FxActionReadyTest}).
 */
public final class FxActionAnnounce {

    /** État de l'annonce d'un coup : aucune, d'accord, à remettre d'accord. */
    public static final String NONE = "none", SYNCED = "synced", STALE = "stale";
    /** Avance de l'annonce sur la frappe au plus, en ticks. */
    public static final int LEAD = 20;

    private FxActionAnnounce() {}

    /** Annonce livrée qui épouse le coup : ouverture ou largeur la plus proche. */
    public static String zone(FxAction.Hit h) {
        return switch (h.form()) {
            case CIRCLE -> "zone_circle";
            case CONE -> nearest(h.angle(), true);
            default -> nearest(h.width(), false);
        };
    }

    private static String nearest(float value, boolean cone) {
        String best = null;
        float gap = Float.MAX_VALUE;
        for (String name : FxAnnounces.SHIPPED) {
            float v = cone ? FxAnnounces.angle(name) : FxAnnounces.width(name);
            if (v > 0 && Math.abs(v - value) < gap) {
                gap = Math.abs(v - value);
                best = name;
            }
        }
        return best;
    }

    /** Point de départ de l'annonce : centre d'un cercle (qui peut être avancé), lanceur sinon. */
    public static String at(FxAction.Hit h) {
        return h.form() == FxAction.Form.CIRCLE ? FxAction.AT_HIT : FxAction.AT_CASTER;
    }

    /** Vrai si l'annonce livrée a exactement l'ouverture ou la largeur du coup (le rayon et la portée suivent). */
    public static boolean exact(FxAction.Hit h) {
        String zone = zone(h);
        return switch (h.form()) {
            case CIRCLE -> true;
            case CONE -> FxAnnounces.angle(zone) == h.angle();
            default -> FxAnnounces.width(zone) == h.width();
        };
    }

    /** Annonce liée à ce coup : la première faite d'une annonce livrée, sinon la première liée ; -1 : aucune. */
    public static int find(FxAction a, int hit) {
        int any = -1;
        for (int i = 0; i < a.announces().size(); i++) {
            FxAction.Cue c = a.announces().get(i);
            if (c.hit() != hit) {
                continue;
            }
            if (FxAnnounces.SHIPPED.contains(c.fx())) {
                return i;
            }
            if (any < 0) {
                any = i;
            }
        }
        return any;
    }

    /** {@link #NONE}, {@link #SYNCED} ou {@link #STALE} pour le coup {@code hit}. */
    public static String state(FxAction a, int hit) {
        if (hit < 0 || hit >= a.hits().size()) {
            return NONE;
        }
        int i = find(a, hit);
        if (i < 0) {
            return NONE;
        }
        FxAction.Hit h = a.hits().get(hit);
        FxAction.Cue c = a.announces().get(i);
        return c.fx().equals(zone(h)) && c.at().equals(at(h)) && c.t() < h.t() ? SYNCED : STALE;
    }

    /**
     * Crée l'annonce du coup {@code hit}, ou remet d'accord celle qui existe (effet, départ, temps gardé s'il précède
     * encore la frappe). Refus codé si la piste des annonces est pleine.
     */
    public static FxAction sync(FxAction a, int hit) {
        if (hit < 0 || hit >= a.hits().size()) {
            throw new IllegalArgumentException(Problem.of("fx_action_hit", 0));
        }
        FxAction.Hit h = a.hits().get(hit);
        int i = find(a, hit);
        int t = i >= 0 && a.announces().get(i).t() < h.t() ? a.announces().get(i).t() : Math.max(0, h.t() - LEAD);
        FxAction.Cue cue = new FxAction.Cue(t, zone(h), at(h), hit);
        List<FxAction.Cue> announces = new ArrayList<>(a.announces());
        if (i >= 0) {
            announces.set(i, cue);
        } else if (announces.size() >= FxAction.MAX_CUES) {
            throw new IllegalArgumentException(Problem.of("fx_action_many", FxActionEdit.ANNOUNCES,
                    FxAction.MAX_CUES));
        } else {
            announces.add(cue);
        }
        return new FxAction(a.label(), a.length(), a.anims(), a.effects(), a.sounds(), announces, a.hits(),
                a.binds());
    }

    /** Toutes les annonces des coups créées ou remises d'accord (piste pleine : celles qui tiennent). */
    public static FxAction syncAll(FxAction a) {
        FxAction out = a;
        for (int i = 0; i < a.hits().size(); i++) {
            try {
                out = sync(out, i);
            } catch (IllegalArgumentException full) {
                return out;
            }
        }
        return out;
    }

    /** Après un réglage du coup {@code hit} : une annonce qui était d'accord avant l'est encore après. */
    public static FxAction follow(FxAction before, FxAction after, int hit) {
        if (state(before, hit).equals(SYNCED) && state(after, hit).equals(STALE)) {
            return sync(after, hit);
        }
        return after;
    }
}
