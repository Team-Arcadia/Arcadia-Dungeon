package com.arcadia.dungeon.core.fx;

/**
 * « Faire tourner » un calque : pose deux clés de rotation (0 puis {@code tours × 360°}, linéaire) sur la durée du
 * calque, et allonge l'effet et le calque s'ils sont trop courts pour qu'un tour se voie. Fonctions pures.
 */
public final class FxSpin {

    /** Durée minimale d'un calque qui tourne, en ticks (une seconde). */
    public static final int MIN_SPAN = 20;
    public static final float MAX_TURNS = 8;

    private FxSpin() {
    }

    /** Vrai si la durée du calque ne permet aucune animation (une seule image). */
    public static boolean frozen(FxEffect e, int index) {
        return index < 0 || index >= e.layers().size() || e.layers().get(index).span() < 2;
    }

    /**
     * Effet où le calque {@code index} tourne de {@code turns} tours (négatif : sens inverse des aiguilles) sur sa
     * durée ; 0 retire la rotation animée. Effet inchangé si l'index est hors de la liste.
     */
    public static FxEffect spin(FxEffect e, int index, float turns) {
        if (index < 0 || index >= e.layers().size() || !Float.isFinite(turns)) {
            return e;
        }
        float t = Math.max(-MAX_TURNS, Math.min(MAX_TURNS, turns));
        FxLayer l = e.layers().get(index);
        if (t == 0) {
            return FxEdit.setLayer(e, index, FxEdit.track(l, FxProp.ROTATION, FxTrack.constant(0)));
        }
        if (l.span() < MIN_SPAN) {
            int end = Math.min(FxEffectLimits.MAX_TICKS, l.start + MIN_SPAN);
            if (end > e.length()) {
                e = FxEdit.length(e, end);
            }
            l = FxEdit.timing(e.layers().get(index), e.length(), l.start, end, l.repeat, l.every);
        }
        int span = l.span();
        FxTrack keys = new FxTrack(new float[] {0, span}, new float[] {0, t * 360},
                new FxEase[] {FxEase.LINEAR, FxEase.LINEAR});
        return FxEdit.setLayer(e, index, FxEdit.track(l, FxProp.ROTATION, keys));
    }
}
