package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.net.RunHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;

import java.util.function.Supplier;

/**
 * Barre de boss dans la DA (à la place de la barre vanilla du boss de la partie) : valeurs lissées au tick,
 * lues au rendu. Pilotée par {@link BossFxHandlers}, qui la branche sur les événements.
 */
final class BossBar {

    private static final int PHASE_ONE_COLOR = 0xFFE59A3A;
    private static final int PHASE_TWO_COLOR = FxColors.DANGER;
    private static final int COPPER = 0xFFB87333;

    private static Supplier<RunHud> hud = () -> null;
    // Valeurs lissées (mises à jour au tick, lues au rendu).
    private static float shown = 1;
    private static float trailing = 1;
    private static float trailingPrevious = 1;
    private static int phaseTwoAge = -1;

    private BossBar() {}

    static void init(Supplier<RunHud> runHud) {
        hud = runHud;
    }

    /** État du jeu courant, ou {@code null} hors partie. */
    static RunHud hud() {
        return hud.get();
    }

    /** La phase 2 commence : la couleur de la barre vire sur ~250 ms. */
    static void startPhaseTwo() {
        phaseTwoAge = 0;
    }

    static void reset() {
        phaseTwoAge = -1;
    }

    /** Le boss de la partie a sa barre maison : la barre vanilla du même nom n'est pas dessinée. */
    static void hideVanillaBar(CustomizeGuiOverlayEvent.BossEventProgress event) {
        RunHud h = hud();
        if (h != null && h.hasBoss() && event.getBossEvent().getName().getContents() instanceof TranslatableContents tc
                && tc.getKey().equals(h.bossNameKey())) {
            event.setCanceled(true);
        }
    }

    static void tick() {
        RunHud h = hud();
        if (h == null || !h.hasBoss()) {
            shown = trailing = trailingPrevious = 1;
            phaseTwoAge = -1;
            return;
        }
        float target = FxCurves.clamp(h.bossProgress());
        shown = target;
        trailingPrevious = trailing;
        // Le morceau perdu s'efface en ~250 ms.
        trailing = trailing < target ? target : trailing + (target - trailing) * 0.25f;
        if (phaseTwoAge >= 0 && phaseTwoAge < 100) {
            phaseTwoAge++;
        }
    }

    private static int mix(int a, int b, float t) {
        int ar = a >> 16 & 0xFF, ag = a >> 8 & 0xFF, ab = a & 0xFF;
        int br = b >> 16 & 0xFF, bg = b >> 8 & 0xFF, bb = b & 0xFF;
        return 0xFF000000 | Math.round(ar + (br - ar) * t) << 16 | Math.round(ag + (bg - ag) * t) << 8
                | Math.round(ab + (bb - ab) * t);
    }

    static void render(GuiGraphics graphics, DeltaTracker delta) {
        RunHud h = hud();
        Minecraft minecraft = Minecraft.getInstance();
        if (h == null || !h.hasBoss() || minecraft.options.hideGui || BossIntro.bossHeld()) {
            // Pas de barre tant que le boss joue son entrée (retardataires et caméra passée compris).
            return;
        }
        Font font = minecraft.font;
        float partial = delta.getGameTimeDeltaPartialTick(false);
        int w = Math.min(240, graphics.guiWidth() - 32);
        int x = (graphics.guiWidth() - w) / 2;
        int y = 14;
        int barH = 7;
        // Couleur : passage en phase 2 sur ~250 ms ; phase 2 déjà en cours (reconnexion) : directe.
        float phase = !h.bossPhaseTwo() ? 0
                : phaseTwoAge < 0 ? 1 : FxCurves.easeOutCubic(FxCurves.clamp((phaseTwoAge + partial) / 5f));
        int fill = mix(PHASE_ONE_COLOR, PHASE_TWO_COLOR, phase);
        // Verre fumé, filet cuivré.
        graphics.fill(x - 3, y - 3, x + w + 3, y + barH + 3, 0xCC0B0F17);
        graphics.fill(x - 3, y - 3, x + w + 3, y - 2, FxColors.withAlpha(COPPER, 0.8f));
        graphics.fill(x - 3, y + barH + 2, x + w + 3, y + barH + 3, FxColors.withAlpha(COPPER, 0.8f));
        graphics.fill(x, y, x + w, y + barH, 0xFF1A1F2B);
        float trail = trailingPrevious + (trailing - trailingPrevious) * partial;
        int trailW = Math.round(w * Math.max(trail, shown));
        int fillW = Math.round(w * shown);
        if (trailW > fillW) {
            graphics.fill(x + fillW, y, x + trailW, y + barH, 0xCCFFF2D8);
        }
        if (fillW > 0) {
            graphics.fillGradient(x, y, x + fillW, y + barH, fill, mix(fill, 0xFF000000, 0.35f));
            graphics.fill(x, y, x + fillW, y + 1, FxColors.withAlpha(0xFFFFFFFF, 0.35f));
        }
        for (int i = 1; i < 10; i++) {
            int tx = x + w * i / 10;
            graphics.fill(tx, y + barH - 2, tx + 1, y + barH, 0x80000000);
        }
        Component title = h.bossPhaseTwo()
                ? Component.translatable("arcadia_dungeon.hud.boss_phase_two", Component.translatable(h.bossNameKey()))
                : Component.translatable(h.bossNameKey());
        graphics.drawString(font, title, x + (w - font.width(title)) / 2, y - 12,
                h.bossPhaseTwo() ? mix(0xFFF2E6D0, PHASE_TWO_COLOR, phase) : 0xFFF2E6D0, true);
    }
}
