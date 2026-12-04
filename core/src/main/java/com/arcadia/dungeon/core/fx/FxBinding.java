package com.arcadia.dungeon.core.fx;

/**
 * Une liaison : l'effet en données {@code fx} est joué quand le crochet {@code hook} se produit (grammaire dans
 * {@link FxBindings}). {@code replace} : l'effet codé du crochet n'est pas joué (crochets {@code effect:} seulement,
 * et seulement si l'effet en données est connu du client : sinon l'effet codé revient). {@code at} : point d'attache
 * ({@code target}, {@code feet}, {@code head}, {@code weapon}, {@code bone:<os>}). {@code follow} : l'effet suit son
 * porteur au lieu de rester où il est né. Purement visuel : aucune règle de jeu n'en dépend.
 */
public record FxBinding(String hook, String fx, boolean replace, String at, boolean follow) {

    public FxBinding {
        hook = hook == null ? "" : hook;
        fx = fx == null ? "" : fx;
        at = at == null || at.isEmpty() ? FxBindings.TARGET : at;
    }

    /** Refus de cette liaison (crochet, effet, mode, point d'attache), ou chaîne vide. */
    public String problem() {
        String hookProblem = FxBindings.hookProblem(hook);
        if (!hookProblem.isEmpty()) {
            return hookProblem;
        }
        if (!FxEffectLimits.validId(fx)) {
            return com.arcadia.dungeon.core.model.Problem.of("fx_id", FxEffectLimits.MAX_ID);
        }
        if (replace && !hook.startsWith(FxBindings.EFFECT + ":")) {
            return com.arcadia.dungeon.core.model.Problem.of("fx_bind_replace", hook);
        }
        return FxBindings.anchorProblem(at);
    }
}
