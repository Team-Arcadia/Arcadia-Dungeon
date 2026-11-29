package com.arcadia.dungeon.client.ui;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;

/** Interrupteur : libellé à gauche, curseur qui glisse en 150 ms à droite. */
public final class UiToggle extends AbstractButton {

    private final BooleanConsumer onChange;
    private final Component tooltipText;
    private boolean value;
    private final Anim.Smooth knob = new Anim.Smooth(Theme.FAST);
    private final Anim.Smooth hover = new Anim.Smooth(Theme.FAST);

    public UiToggle(int x, int y, int width, int height, Component label, Component tooltipText, boolean value,
                    BooleanConsumer onChange) {
        super(x, y, width, height, label);
        this.value = value;
        this.tooltipText = tooltipText;
        this.onChange = onChange;
        knob.snap(value ? 1 : 0);
    }

    public Component tooltipText() {
        return tooltipText;
    }

    @Override
    public void onPress() {
        value = !value;
        onChange.accept(value);
    }

    @Override
    public void playDownSound(SoundManager sounds) {
        UiSounds.click(value ? 0.9f : 1.1f);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Font font = Minecraft.getInstance().font;
        float h = hover.update(isHoveredOrFocused() ? 1 : 0);
        float k = Anim.easeInOut(knob.update(value ? 1 : 0));
        int x = getX();
        int y = getY();
        Draw.glass(g, x, y, width, height, Theme.mix(Theme.GLASS, Theme.GLASS_HI, h),
                Theme.mix(Theme.COPPER_DIM, Theme.WARM, h));
        int sw = 22;
        int sh = 8;
        int sx = x + width - sw - 6;
        int sy = y + (height - sh) / 2;
        g.fill(sx, sy, sx + sw, sy + sh, Theme.TRACK);
        int lit = Math.round((sw - 2) * k);
        if (lit > 0) {
            g.fill(sx + 1, sy + 1, sx + 1 + lit, sy + sh - 1, Theme.alpha(Theme.WARM, 0.75f));
        }
        g.renderOutline(sx, sy, sw, sh, Theme.COPPER_DIM);
        int kx = sx + Math.round((sw - sh) * k);
        g.fill(kx, sy - 1, kx + sh, sy + sh + 1, Theme.mix(Theme.TEXT_DIM, Theme.TEXT, k));
        Component state = Component.translatable(value ? "arcadia_dungeon.options.on" : "arcadia_dungeon.options.off");
        int stateW = font.width(state);
        Draw.line(g, font, getMessage(), x + 6, y + (height - 8) / 2, width - sw - stateW - 22,
                Theme.mix(Theme.TEXT, Theme.WARM, h * 0.5f));
        g.drawString(font, state, sx - stateW - 5, y + (height - 8) / 2, value ? Theme.WARM : Theme.TEXT_DIM, false);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
