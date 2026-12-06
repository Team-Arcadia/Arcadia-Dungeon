package com.arcadia.dungeon.core.fx;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Un effet visuel en données : des calques sur une ligne de temps de {@code length} ticks, jouée une fois ou en
 * boucle pendant {@code life} ticks. Couleur fixe par calque, ou teintée par la classe du lanceur ({@code caster}).
 * Les motifs peints sont des PNG gardés tels quels. Immuable ; lu par {@link FxEffectJson}, borné par
 * {@link FxEffectLimits}.
 *
 * @param label  nom affiché, éventuellement vide
 * @param length durée de la ligne de temps, en ticks
 * @param loop   vrai : la ligne de temps se rejoue jusqu'à la fin de {@code life}
 * @param life   durée de vie de l'effet en jeu ({@code length} sans boucle)
 * @param seed   graine de l'effet, mêlée à celle de chaque partie jouée
 * @param caster vrai : la couleur des calques suit la classe du lanceur (sauf calque à couleur fixe)
 * @param motifs PNG des motifs peints
 * @param layers calques, dessinés dans l'ordre
 * @param fitTime vrai : la ligne de temps s'étire sur la durée de l'action quand le jeu la fournit (repli : telle
 *                quelle), voir {@link #stretch}
 */
public record FxEffect(String label, int length, boolean loop, int life, int seed, boolean caster,
                       List<byte[]> motifs, List<FxLayer> layers, boolean fitTime) {

    /** Étirement le plus fort et le plus faible de la ligne de temps par la durée du contexte. */
    public static final float MIN_STRETCH = 0.25f;
    public static final float MAX_STRETCH = 4;

    public FxEffect {
        label = label == null ? "" : label;
        motifs = List.copyOf(motifs);
        layers = List.copyOf(layers);
    }

    public FxEffect(String label, int length, boolean loop, int life, int seed, boolean caster, List<byte[]> motifs,
                    List<FxLayer> layers) {
        this(label, length, loop, life, seed, caster, motifs, layers, false);
    }

    /**
     * Étirement de la ligne de temps pour une durée d'action de {@code duration} ticks (0 : inconnue) : 1 sans
     * {@link #fitTime} ni durée, sinon {@code duration / length}, borné, et la vie étirée reste dans
     * {@link FxEffectLimits#MAX_TICKS}.
     */
    public float stretch(int duration) {
        if (!fitTime || duration <= 0) {
            return 1;
        }
        float s = Math.max(MIN_STRETCH, Math.min(MAX_STRETCH, duration / (float) length));
        return Math.min(s, FxEffectLimits.MAX_TICKS / (float) life);
    }

    /**
     * Vrai si un exemplaire commence entre deux échantillons de la ligne de temps : {@code start} dans
     * {@code ]prevT, t]}. Avec une ligne comprimée sur une action courte, l'échantillon saute des ticks : un calque
     * de quelques ticks ne doit pas être manqué pour autant. Un exemplaire vide ({@code span <= 0}) n'est jamais franchi.
     */
    public static boolean crossed(float prevT, float t, float start, int span) {
        return span > 0 && start > prevT && start <= t;
    }

    /** Quads par image au plus (tous les exemplaires de tous les calques). */
    public int cost() {
        int total = 0;
        for (FxLayer layer : layers) {
            total += layer.cost() * layer.repeat;
        }
        return total;
    }

    /** Particules vivantes au plus. */
    public int particles() {
        int total = 0;
        for (FxLayer layer : layers) {
            total += layer.particles();
        }
        return total;
    }

    /** Temps de la ligne de temps à l'âge donné (boucle comprise). */
    public float timeAt(float age) {
        return loop ? age % length : age;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof FxEffect other) || length != other.length || loop != other.loop || life != other.life
                || seed != other.seed || caster != other.caster || fitTime != other.fitTime || !label.equals(other.label)
                || !layers.equals(other.layers) || motifs.size() != other.motifs.size()) {
            return false;
        }
        for (int i = 0; i < motifs.size(); i++) {
            if (!Arrays.equals(motifs.get(i), other.motifs.get(i))) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int hashCode() {
        return Objects.hash(label, length, loop, life, seed, caster, layers);
    }
}
