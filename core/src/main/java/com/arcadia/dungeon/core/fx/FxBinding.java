package com.arcadia.dungeon.core.fx;

/**
 * Une liaison : l'effet en données {@code fx} est joué quand le crochet {@code hook} se produit (grammaire dans
 * {@link FxBindings}). {@code replace} : l'effet codé du crochet n'est pas joué (crochets {@code effect:} seulement,
 * et seulement si l'effet en données est connu du client : sinon l'effet codé revient). {@code at} : point d'attache
 * ({@code target}, {@code feet}, {@code head}, {@code weapon}, {@code bone:<os>}). {@code follow} : l'effet suit son
 * porteur au lieu de rester où il est né.
 * <p>Crochets {@code boss:} seulement : {@code state} est un état de clip que le <b>serveur</b> fait jouer au boss
 * pendant {@code stateTicks} (1 à {@value #MAX_STATE_TICKS}), synchronisé pour tous ; {@code freezeTicks} (0 à
 * {@value #MAX_STATE_TICKS}) l'empêche d'attaquer pendant ce temps. Une liaison {@code boss:} avec un état peut se
 * passer d'effet ({@code fx} vide). Sans état, la liaison reste purement visuelle.
 */
public record FxBinding(String hook, String fx, boolean replace, String at, boolean follow, String state,
                        int stateTicks, int freezeTicks) {

    public static final int MAX_STATE_TICKS = 200;
    public static final int DEFAULT_STATE_TICKS = 40;

    public FxBinding {
        hook = hook == null ? "" : hook;
        fx = fx == null ? "" : fx;
        at = at == null || at.isEmpty() ? FxBindings.TARGET : at;
        state = state == null ? "" : state;
    }

    public FxBinding(String hook, String fx, boolean replace, String at, boolean follow) {
        this(hook, fx, replace, at, follow, "", 0, 0);
    }

    /** Vrai si la liaison fait jouer un état au boss (résolue par le serveur). */
    public boolean hasState() {
        return !state.isEmpty();
    }

    /** Vrai si la liaison joue un effet en données (client). */
    public boolean hasFx() {
        return !fx.isEmpty();
    }

    /** Refus de cette liaison (crochet, effet, mode, point d'attache), ou chaîne vide. */
    public String problem() {
        String hookProblem = FxBindings.hookProblem(hook);
        if (!hookProblem.isEmpty()) {
            return hookProblem;
        }
        boolean boss = FxBindings.BOSS.equals(FxBindings.kindOf(hook));
        if (hasState() || stateTicks != 0 || freezeTicks != 0) {
            if (!boss) {
                return com.arcadia.dungeon.core.model.Problem.of("fx_bind_state", hook);
            }
            if (!com.arcadia.dungeon.core.anim.AnimJson.validState(state) || stateTicks < 1
                    || stateTicks > MAX_STATE_TICKS || freezeTicks < 0 || freezeTicks > MAX_STATE_TICKS) {
                return com.arcadia.dungeon.core.model.Problem.of("fx_bind_state", hook);
            }
        }
        if (boss && fx.isEmpty() && hasState()) {
            return replace ? com.arcadia.dungeon.core.model.Problem.of("fx_bind_replace", hook)
                    : FxBindings.anchorProblem(at);
        }
        if (!FxEffectLimits.validId(fx)) {
            return com.arcadia.dungeon.core.model.Problem.of("fx_id", FxEffectLimits.MAX_ID);
        }
        if (replace && !hook.startsWith(FxBindings.EFFECT + ":") && !boss) {
            return com.arcadia.dungeon.core.model.Problem.of("fx_bind_replace", hook);
        }
        return FxBindings.anchorProblem(at);
    }
}
