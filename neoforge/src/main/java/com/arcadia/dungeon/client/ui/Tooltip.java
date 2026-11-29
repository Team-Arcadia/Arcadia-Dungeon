package com.arcadia.dungeon.client.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/**
 * Infobulle de la DA, apparaît en fondu (150 ms) après un court survol. Un écran la demande pendant son
 * rendu ({@link #offer}) et la dessine en dernier ({@link #render}).
 */
public final class Tooltip {

    private static final int DELAY_MS = 250;
    private static final int MAX_W = 180;

    private Component pending;
    private Object pendingOwner;
    private Object owner;
    private long since;
    private Component text;
    private List<FormattedCharSequence> lines = List.of();

    /** À appeler à chaque image pour l'élément survolé ; {@code owner} identifie l'élément. */
    public void offer(Object owner, Component text) {
        if (text != null) {
            pending = text;
            pendingOwner = owner;
        }
    }

    /** Infobulle d'un widget de la DA survolé, s'il en porte une. */
    public void offerWidget(GuiEventListener widget, double mouseX, double mouseY) {
        if (!widget.isMouseOver(mouseX, mouseY)) {
            return;
        }
        Component tip = widget instanceof UiButton b ? b.tooltipText()
                : widget instanceof UiToggle t ? t.tooltipText()
                : widget instanceof UiSlider s ? s.tooltipText() : null;
        offer(widget, tip);
    }

    public void render(GuiGraphics g, Font font, int mouseX, int mouseY, int screenW, int screenH) {
        if (pendingOwner != owner) {
            owner = pendingOwner;
            since = Anim.now();
        }
        Component current = pending;
        pending = null;
        pendingOwner = null;
        if (current == null) {
            owner = null;
            return;
        }
        if (current != text) {
            text = current;
            lines = font.split(current, Math.min(MAX_W, screenW - 16));
        }
        float t = Anim.progress(since + DELAY_MS, Theme.FAST);
        if (t <= 0 || lines.isEmpty()) {
            return;
        }
        float a = Anim.easeOut(t);
        int w = 0;
        for (FormattedCharSequence line : lines) {
            w = Math.max(w, font.width(line));
        }
        w += 10;
        int h = lines.size() * Theme.LINE + 8;
        int x = mouseX + 10;
        int y = mouseY + 10;
        if (x + w > screenW - 4) {
            x = Math.max(4, mouseX - w - 6);
        }
        if (y + h > screenH - 4) {
            y = Math.max(4, screenH - h - 4);
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        Draw.glass(g, x, y, w, h, Theme.alpha(Theme.GLASS_HI, 0.97f * a), Theme.alpha(Theme.COPPER, a));
        int ty = y + 5;
        for (FormattedCharSequence line : lines) {
            g.drawString(font, line, x + 5, ty, Theme.alpha(Theme.TEXT, Math.max(0.1f, a)), false);
            ty += Theme.LINE;
        }
        g.pose().popPose();
    }
}
