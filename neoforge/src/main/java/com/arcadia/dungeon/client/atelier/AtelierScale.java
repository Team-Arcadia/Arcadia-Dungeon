package com.arcadia.dungeon.client.atelier;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;

/**
 * Échelle d'interface propre à l'Atelier : tant qu'un de ses écrans est ouvert, la fenêtre prend une échelle qui
 * laisse au moins 640 × 360 pixels d'interface (automatique, ou celle des réglages) ; l'échelle du jeu revient à la
 * fermeture.
 */
public final class AtelierScale {

    private AtelierScale() {}

    /** Plus grande échelle qui garde 640 × 360 pixels d'interface. */
    static int max(Window window) {
        return Math.max(1, Math.min(window.getWidth() / 640, window.getHeight() / 360));
    }

    /**
     * Échelle automatique : un pixel d'interface pour 540 pixels réels de haut, arrondi au-dessus (720p : 2,
     * 1080p : 2, 1440p : 3, 2160p : 4), sans jamais descendre sous 640 × 360 pixels d'interface. Le texte garde
     * ainsi au moins 14 pixels réels de haut à partir de 1280 × 720.
     */
    public static int auto(int width, int height) {
        int most = Math.max(1, Math.min(width / 640, height / 360));
        return Math.max(1, Math.min((height + 539) / 540, most));
    }

    /** Échelle voulue : celle des réglages si elle tient, sinon l'automatique. */
    static int wanted(Window window) {
        int chosen = AtelierPrefs.get().scale;
        return chosen > 0 ? Math.min(chosen, max(window)) : auto(window.getWidth(), window.getHeight());
    }

    static void apply(Minecraft mc) {
        Window window = mc.getWindow();
        int k = wanted(window);
        if (Math.round(window.getGuiScale()) != k) {
            window.setGuiScale(k);
        }
    }

    /** Rend à la fenêtre l'échelle des options du jeu. */
    static void restore(Minecraft mc) {
        mc.resizeDisplay();
    }
}
