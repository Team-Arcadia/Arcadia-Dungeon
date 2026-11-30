package com.arcadia.dungeon.client.fxlab;

import com.arcadia.dungeon.client.fx.mesh.*;
import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.FxHandler;
import com.arcadia.dungeon.client.fx.FxInstance;
import com.arcadia.dungeon.fxlab.LabSpell;

/**
 * Un sort d'essai : charge, relâche et trace au sol communes ({@link LabCharge}, mise en scène {@link LabStage}),
 * puis la part propre au sort, comptée depuis la relâche : sons et particules ({@link #act}), part lumineuse
 * additive ({@link #glow}, moteur {@code client.fx}), part pleine ({@link #solids}). Toutes pures en fonction de
 * l'âge.
 */
abstract class LabFx implements FxHandler {

    /** Trace laissée au sol après l'effet (ticks). */
    static final int AFTER = 60;

    final LabSpell spell;
    /** Couleur principale et couleur de contraste. */
    final int main;
    final int accent;
    /** Rayon de la mise en scène (cercles, ondes) en blocs. */
    final float size;
    /** Blocs du terrain soulevés pendant la charge et projetés à la relâche (0 : aucun). */
    final int debris;
    /** Force de la mise en scène : 1 sort moyen, 2 grand sort (bandes de cinéma, cercle dans le ciel, ralenti). */
    final float power;

    LabFx(LabSpell spell, int main, int accent, float size, int debris, float power) {
        this.spell = spell;
        this.main = main;
        this.accent = accent;
        this.size = size;
        this.debris = debris;
        this.power = power;
    }

    /** Ticks de charge avant la part propre au sort pour cet effet (0 pour un effet secondaire envoyé plus tard). */
    int lead(FxInstance fx) {
        return spell.charge;
    }

    /** Cet effet porte la mise en scène commune (charge, relâche, trace) : le premier seulement. */
    boolean staged(FxInstance fx) {
        return fx.phase == 0;
    }

    /** Durée de la part propre au sort. */
    int actTicks(FxInstance fx) {
        return spell.fxTicks - spell.charge;
    }

    @Override
    public int durationTicks(FxInstance fx) {
        return lead(fx) + actTicks(fx) + (staged(fx) ? AFTER : 0);
    }

    @Override
    public void start(FxInstance fx, float distance) {
        fx.lod = distance < 24 ? 1 : distance < 48 ? 0.5f : 0.25f;
        LabClient.track(fx, this);
    }

    @Override
    public final void tick(FxInstance fx, int age) {
        if (staged(fx)) {
            LabCharge.tick(this, fx, age);
        }
        int t = age - lead(fx);
        if (t >= 0 && t <= actTicks(fx)) {
            act(fx, t);
        }
    }

    @Override
    public final void render(FxInstance fx, float age, FxDraw draw) {
        if (staged(fx)) {
            LabCharge.glow(this, fx, age, draw);
            if (age < lead(fx)) {
                preGlow(fx, age, draw);
            }
        }
        float t = age - lead(fx);
        if (t >= 0 && t <= actTicks(fx)) {
            glow(fx, t, draw);
        }
    }

    /** Part pleine, dessinée après les entités par {@link LabClient}. */
    final void drawSolids(FxInstance fx, float age, FxSolids s) {
        s.lightAt(fx.x, fx.y, fx.z);
        if (staged(fx)) {
            LabCharge.solids(this, fx, age, s);
            if (age < lead(fx)) {
                preSolids(fx, age, s);
            }
        }
        float t = age - lead(fx);
        if (t >= 0 && t <= actTicks(fx)) {
            s.lightAt(fx.x, fx.y, fx.z);
            solids(fx, t, s);
        }
    }

    /** Instant (depuis la relâche) où les blocs du terrain sont projetés. */
    float blastAt() {
        return 0;
    }

    /** Part lumineuse propre au sort pendant la charge ({@code age} depuis le lancement). */
    void preGlow(FxInstance fx, float age, FxDraw draw) {
    }

    /** Part pleine propre au sort pendant la charge. */
    void preSolids(FxInstance fx, float age, FxSolids s) {
    }

    /** Sons et particules propres au sort, {@code age} compté depuis la relâche. */
    abstract void act(FxInstance fx, int age);

    /** Part lumineuse (additive), depuis la relâche. */
    abstract void glow(FxInstance fx, float age, FxDraw draw);

    /** Part pleine, depuis la relâche. */
    abstract void solids(FxInstance fx, float age, FxSolids s);
}
