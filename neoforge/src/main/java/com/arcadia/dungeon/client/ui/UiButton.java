package com.arcadia.dungeon.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;

/**
 * Bouton de la DA : verre fumé, filet cuivré qui se réchauffe au survol (150 ms), éclat bref au clic.
 * Styles : normal, principal (teinté d'une couleur d'accent), onglet (soulignement qui s'étend).
 */
public class UiButton extends AbstractButton {

    public enum Style { NORMAL, PRIMARY, TAB }

    private final Runnable action;
    private Style style = Style.NORMAL;
    private int accent = Theme.WARM;
    private boolean selected;
    private Component tooltipText;
    private final Anim.Smooth hover = new Anim.Smooth(Theme.FAST);
    private final Anim.Smooth select = new Anim.Smooth(Theme.NORMAL);
    private long pressedAt = -10_000;

    public UiButton(int x, int y, int width, int height, Component message, Runnable action) {
        super(x, y, width, height, message);
        this.action = action;
    }

    public UiButton style(Style value) {
        style = value;
        return this;
    }

    public UiButton accent(int color) {
        accent = color;
        return this;
    }

    public UiButton selected(boolean value) {
        selected = value;
        select.snap(value ? 1 : 0);
        return this;
    }

    public UiButton enabled(boolean value) {
        active = value;
        return this;
    }

    /** Infobulle affichée par l'écran au survol (voir {@link Tooltip}). */
    public UiButton tooltipText(Component text) {
        tooltipText = text;
        return this;
    }

    public Component tooltipText() {
        return tooltipText;
    }

    public boolean isSelected() {
        return selected;
    }

    @Override
    public void onPress() {
        pressedAt = Anim.now();
        action.run();
    }

    @Override
    public void playDownSound(SoundManager sounds) {
        UiSounds.click(style == Style.TAB ? 1.25f : 1.0f);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float h = hover.update(active && isHoveredOrFocused() ? 1 : 0);
        float s = select.update(selected ? 1 : 0);
        float press = 1 - Anim.easeOut(Anim.progress(pressedAt, Theme.FAST));
        Font font = Minecraft.getInstance().font;
        int x = getX();
        int y = getY();
        if (style == Style.TAB) {
            renderTab(g, font, x, y, h, s, press);
            return;
        }
        int base = style == Style.PRIMARY && active ? Theme.mix(Theme.GLASS_HI, Theme.alpha(accent, 0.85f), 0.18f)
                : Theme.GLASS;
        int fill = Theme.mix(base, Theme.GLASS_HI, h * 0.8f);
        if (s > 0) {
            fill = Theme.mix(fill, Theme.alpha(accent, 0.9f), 0.22f * s);
        }
        if (press > 0) {
            fill = Theme.mix(fill, Theme.alpha(accent, 0.9f), 0.35f * press);
        }
        int border = !active ? Theme.alpha(Theme.COPPER, 0.25f)
                : Theme.mix(style == Style.PRIMARY || s > 0.5f ? Theme.alpha(accent, 0.8f) : Theme.COPPER_DIM,
                accent, h);
        Draw.glass(g, x, y, width, height, fill, border);
        if (s > 0) {
            int bar = Math.round((width - 4) * Anim.easeOut(s));
            g.fill(x + (width - bar) / 2, y + height - 2, x + (width + bar) / 2, y + height - 1, accent);
        }
        int color = !active ? Theme.TEXT_FAINT : Theme.mix(selected ? accent : Theme.TEXT, Theme.WARM, h * 0.6f);
        Draw.centered(g, font, getMessage(), x + width / 2, y + (height - font.lineHeight) / 2 + 1, width - 6, color);
    }

    private void renderTab(GuiGraphics g, Font font, int x, int y, float h, float s, float press) {
        if (h > 0 || s > 0) {
            g.fillGradient(x, y, x + width, y + height, 0,
                    Theme.alpha(accent, 0.10f * Math.max(h, s) + 0.08f * press));
        }
        int color = !active ? Theme.TEXT_FAINT : Theme.mix(Theme.mix(Theme.TEXT_DIM, Theme.TEXT, h), accent, s);
        Draw.centered(g, font, getMessage(), x + width / 2, y + (height - font.lineHeight) / 2 + 1, width - 4, color);
        int full = width - 6;
        int bar = Math.round(full * Anim.easeOut(s));
        if (bar > 0) {
            g.fill(x + (width - bar) / 2, y + height - 2, x + (width + bar) / 2, y + height - 1, accent);
        } else if (h > 0) {
            int hb = Math.round(full * 0.4f * h);
            g.fill(x + (width - hb) / 2, y + height - 2, x + (width + hb) / 2, y + height - 1,
                    Theme.alpha(Theme.COPPER, h));
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
