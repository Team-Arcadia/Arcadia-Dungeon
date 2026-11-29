package com.arcadia.dungeon.client.ui;

import it.unimi.dsi.fastutil.doubles.DoubleConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

import java.util.function.DoubleFunction;

/** Curseur de 0 à 1 dans la DA ; souris (glisser) et clavier (flèches) comme le curseur vanilla. */
public final class UiSlider extends AbstractSliderButton {

    private final DoubleFunction<Component> label;
    private final DoubleConsumer onChange;
    private final Component tooltipText;
    private final Anim.Smooth hover = new Anim.Smooth(Theme.FAST);

    public UiSlider(int x, int y, int width, int height, double value, DoubleFunction<Component> label,
                    Component tooltipText, DoubleConsumer onChange) {
        super(x, y, width, height, label.apply(value), value);
        this.label = label;
        this.onChange = onChange;
        this.tooltipText = tooltipText;
    }

    public Component tooltipText() {
        return tooltipText;
    }

    @Override
    protected void updateMessage() {
        setMessage(label.apply(value));
    }

    @Override
    protected void applyValue() {
        onChange.accept(value);
    }

    @Override
    public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Font font = Minecraft.getInstance().font;
        float h = hover.update(isHoveredOrFocused() ? 1 : 0);
        int x = getX();
        int y = getY();
        Draw.glass(g, x, y, width, height, Theme.mix(Theme.GLASS, Theme.GLASS_HI, h),
                Theme.mix(Theme.COPPER_DIM, Theme.WARM, h));
        int trackW = Math.max(30, width * 2 / 5);
        int tx = x + width - trackW - 8;
        int ty = y + height / 2 - 1;
        g.fill(tx, ty, tx + trackW, ty + 3, Theme.TRACK);
        int lit = (int) Math.round(trackW * value);
        if (lit > 0) {
            g.fillGradient(tx, ty, tx + lit, ty + 3, Theme.WARM, Theme.COPPER);
        }
        int kx = tx + lit;
        g.fill(kx - 2, y + 3, kx + 2, y + height - 3, Theme.mix(Theme.TEXT_DIM, Theme.TEXT, h));
        g.renderOutline(kx - 2, y + 3, 4, height - 6, Theme.COPPER);
        Draw.line(g, font, getMessage(), x + 6, y + (height - 8) / 2, width - trackW - 20,
                Theme.mix(Theme.TEXT, Theme.WARM, h * 0.5f));
    }
}
