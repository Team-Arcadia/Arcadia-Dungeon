package com.arcadia.dungeon.client.mist;

import com.arcadia.dungeon.client.fx.FxConfig;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Couches d'écran du voyage : voile de charge, brume qui monte par vagues depuis le bas et couvre tout, fondu au noir
 * de fin de vol, bandes de cinéma. Dessiné au-dessus de toute l'interface, et aussi par-dessus l'écran de chargement
 * du changement de dimension (la téléportation ne se voit jamais). Aplats seulement : rien d'alloué.
 */
final class MistOverlay {

    static final int PEARL = 0xD8D9DE;
    private static final int COLUMN = 6;

    private MistOverlay() {}

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        draw(g, delta.getGameTimeDeltaPartialTick(false), minecraft.level == null ? 0 : minecraft.level.getGameTime(),
                false);
    }

    /** {@code loading} : écran de chargement du changement de niveau, couvert en entier. */
    static void draw(GuiGraphics g, float partial, long time, boolean loading) {
        int w = g.guiWidth();
        int h = g.guiHeight();
        float charge = MistCharge.amount(partial);
        if (charge > 0 && !MistCinematic.active()) {
            vignette(g, w, h, charge);
        }
        // Brume de la porte de la clé quand la caméra en traverse le fond (KeyDoor).
        if (KeyDoor.fog > 0.004f && !loading) {
            g.fill(0, 0, w, h, alpha(KeyDoor.fog) | 0x182246);
        }
        KeyDoor.fog = 0;
        float flash = loading ? 0 : flash(partial);
        if (flash > 0.004f) {
            g.fill(0, 0, w, h, alpha(flash) | 0xF4F6FF);
        }
        if (!MistCinematic.active() && !loading) {
            return;
        }
        float cover = loading ? 1 : MistCinematic.cover(partial);
        if (cover > 0.001f) {
            mist(g, w, h, cover, time + partial);
        }
        float dark = MistCinematic.dark(partial);
        if (dark > 0.001f) {
            int color = FxConfig.reducedFlashes() ? 0x0A0B10 : 0x07080C;
            g.fill(0, 0, w, h, alpha(dark) | color);
        }
        float bars = loading ? 1 : MistCinematic.letterbox(partial);
        if (bars > 0.001f) {
            int bar = Math.round(h * 0.115f * bars);
            g.fill(0, 0, w, bar, 0xFF000000);
            g.fill(0, h - bar, w, h, 0xFF000000);
        }
    }

    /** Éclat du geste du porteur : bref au verrouillage des couronnes, fort quand le sceptre touche le sol. */
    private static float flash(float partial) {
        int slot = MistGesture.localSlot();
        if (slot < 0) {
            return 0;
        }
        float f = 0;
        if (MistGesture.phase(slot) == MistGesture.RELEASE) {
            float age = MistGesture.age(slot, partial) - MistGesture.IMPACT;
            f = age >= 0 && age < 8 ? 0.18f * (1 - age / 8) : 0;
        } else if (MistGesture.phase(slot) == MistGesture.CHARGE) {
            float held = MistGesture.held(slot, partial);
            f = held > 0 && held < 6 ? 0.14f * (1 - held / 6) : 0;
        }
        return f * (FxConfig.reducedFlashes() ? 0.2f : 1) * Math.max(0.35f, FxConfig.spellCinematics());
    }

    /** Voile de charge : bords qui se referment, gris nacré. */
    private static void vignette(GuiGraphics g, int w, int h, float amount) {
        int edge = Math.round(Math.min(w, h) * (0.12f + 0.22f * amount));
        int a = alpha(0.55f * amount);
        g.fillGradient(0, 0, w, edge, a | 0x20222A, 0x00000000);
        g.fillGradient(0, h - edge, w, h, 0x00000000, a | 0x20222A);
        g.fill(0, 0, w, h, alpha(0.10f * amount) | PEARL);
    }

    /**
     * Brume : front ondulé qui monte du bas (deux houles qui ne se répètent pas), dégradé au-dessus du front, aplat
     * nacré en dessous, puis voile complet quand {@code cover} approche de 1.
     */
    private static void mist(GuiGraphics g, int w, int h, float cover, float time) {
        float front = h * (1.15f - cover * 1.45f);
        int band = Math.max(40, h / 4);
        for (int x = 0; x < w; x += COLUMN) {
            float wave = (float) (Math.sin(x * 0.021 + time * 0.045) * 14 + Math.sin(x * 0.0067 - time * 0.028) * 26
                    + Math.sin(x * 0.053 + time * 0.09) * 5);
            int y = Math.round(front + wave);
            if (y < h) {
                g.fillGradient(x, Math.max(0, y - band), x + COLUMN, Math.max(0, y), 0x00000000 | PEARL,
                        alpha(0.85f) | PEARL);
                g.fill(x, Math.max(0, y), x + COLUMN, h, alpha(0.92f) | PEARL);
            }
        }
        float veil = MistCinematic.smooth((cover - 0.55f) / 0.4f);
        if (veil > 0) {
            g.fill(0, 0, w, h, alpha(veil) | PEARL);
        }
    }

    private static int alpha(float a) {
        return Math.round(Math.max(0, Math.min(1, a)) * 255) << 24;
    }
}
