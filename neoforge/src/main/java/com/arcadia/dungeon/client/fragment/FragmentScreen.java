package com.arcadia.dungeon.client.fragment;

import com.arcadia.dungeon.client.ui.Anim;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiSounds;
import com.arcadia.dungeon.net.FragmentState;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/**
 * Lecture d'un fragment de récit : une tablette de roche sombre veinée d'ambre, titre gravé, texte qui se dévoile ligne
 * à ligne, rang dans le récit du donjon (« fragment 3 / 8 ») et expérience gagnée à la première lecture. Clic, Entrée
 * ou Échap ferment ; ouvert depuis le codex, on y revient.
 */
public final class FragmentScreen extends Screen {

    static final int AMBER = 0xFFFFB347;
    private static final int STONE = 0xF2141518;
    private static final int STONE_2 = 0xF21D1B1A;
    private static final int PANEL_W = 320;
    private static final int PAD = 16;
    private static final int LINE = 11;
    /** Millisecondes entre deux lignes dévoilées. */
    private static final int LINE_MS = 140;

    private final FragmentState.Entry entry;
    private final int xp;
    private final Screen back;
    private final long openedAt = Anim.now();
    private Component title;
    private Component header;
    private Component reward;
    private List<FormattedCharSequence> lines = List.of();
    private int panelW;

    public FragmentScreen(FragmentState.Entry entry, int xp, Screen back) {
        super(Component.translatable(entry.title()));
        this.entry = entry;
        this.xp = xp;
        this.back = back;
    }

    @Override
    protected void init() {
        panelW = Math.min(PANEL_W, width - 32);
        FragmentState state = FragmentClient.state();
        int total = Math.max(entry.order(), state.total(entry.dungeon()));
        header = Component.translatable("arcadia_dungeon.fragment.header", entry.order(), total,
                FragmentClient.dungeonName(entry.dungeon()));
        title = Component.translatable(entry.title());
        lines = font.split(Component.translatable(entry.text()), panelW - PAD * 2);
        reward = xp > 0 ? Component.translatable("arcadia_dungeon.fragment.reward", xp)
                : Component.translatable("arcadia_dungeon.fragment.reread");
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float open = Anim.easeOut(Anim.progress(openedAt, Theme.SLOW * 2));
        Draw.backdrop(g, width, height, 0.7f + 0.25f * open);
        int textH = lines.size() * LINE;
        int panelH = PAD + 10 + 6 + 16 + 12 + textH + 14 + 10 + PAD;
        int px = (width - panelW) / 2;
        int py = (height - panelH) / 2 + Math.round((1 - open) * 8);
        long now = Anim.now();
        float pulse = 0.5f + 0.5f * (float) Math.sin(now / 520.0);

        // Tablette : roche sombre en dégradé, filon ambré qui respire en haut et en bas, coins de bronze.
        g.fillGradient(px, py, px + panelW, py + panelH, Theme.alpha(STONE_2, open), Theme.alpha(STONE, open));
        g.renderOutline(px, py, panelW, panelH, Theme.alpha(Theme.COPPER_DIM, open));
        g.renderOutline(px + 3, py + 3, panelW - 6, panelH - 6, Theme.alpha(0x30C8874A, open));
        Draw.corners(g, px, py, panelW, panelH, Theme.alpha(Theme.COPPER, open));
        vein(g, px + 8, py + 1, panelW - 16, Theme.alpha(AMBER, (0.45f + 0.35f * pulse) * open));
        vein(g, px + 8, py + panelH - 2, panelW - 16, Theme.alpha(AMBER, (0.3f + 0.25f * pulse) * open));
        g.fillGradient(px + 1, py + 2, px + panelW - 1, py + 40, Theme.alpha(AMBER, 0.10f * open), 0);

        int cx = px + panelW / 2;
        int y = py + PAD;
        Draw.centered(g, font, header, cx, y, panelW - PAD * 2, Theme.alpha(Theme.COPPER, open));
        y += 10 + 6;
        // Titre gravé, agrandi d'une moitié, entre deux losanges ambrés.
        float scale = font.width(title) * 1.5f <= panelW - PAD * 2 - 24 ? 1.5f : 1f;
        int tw = Math.round(font.width(title) * scale);
        g.pose().pushPose();
        g.pose().translate(cx - tw / 2f, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, title, 0, 0, Theme.alpha(Theme.WARM, open), true);
        g.pose().popPose();
        int my = y + Math.round(4 * scale);
        Draw.diamond(g, cx - tw / 2 - 10, my, 3, Theme.alpha(AMBER, open), true);
        Draw.diamond(g, cx + tw / 2 + 9, my, 3, Theme.alpha(AMBER, open), true);
        y += 16;
        Draw.hairline(g, px + PAD, y, panelW - PAD * 2, Theme.alpha(Theme.COPPER_DIM, open));
        y += 12;
        long since = now - openedAt;
        for (int i = 0; i < lines.size(); i++) {
            float shown = Anim.clamp((since - 120 - i * LINE_MS) / 260f);
            if (shown <= 0) {
                break;
            }
            FormattedCharSequence line = lines.get(i);
            g.drawString(font, line, px + PAD, y + i * LINE + Math.round((1 - shown) * 3),
                    Theme.alpha(Theme.TEXT, shown * open), false);
        }
        y += textH + 14;
        Draw.hairline(g, px + PAD, y - 6, panelW - PAD * 2, Theme.alpha(Theme.COPPER_FAINT, open));
        float last = Anim.clamp((since - 120 - lines.size() * LINE_MS) / 300f);
        if (xp > 0) {
            Draw.diamond(g, px + PAD + 3, y + 4, 3, Theme.alpha(Theme.HEAL, last), true);
            g.drawString(font, reward, px + PAD + 10, y, Theme.alpha(Theme.HEAL, last), false);
        } else {
            g.drawString(font, reward, px + PAD, y, Theme.alpha(Theme.TEXT_FAINT, last), false);
        }
        Draw.centered(g, font, Component.translatable("arcadia_dungeon.fragment.close"), cx, py + panelH + 8, panelW,
                Theme.alpha(Theme.TEXT_FAINT, last));
        super.render(g, mouseX, mouseY, partialTick);
    }

    /** Filon ambré : trait lumineux qui s'estompe aux bouts, doublé d'un halo d'un pixel. */
    private static void vein(GuiGraphics g, int x, int y, int w, int color) {
        Draw.hairline(g, x, y, w, color);
        Draw.hairline(g, x + w / 6, y + 1, w * 2 / 3, Theme.alpha(color, ((color >>> 24) / 255f) * 0.4f));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Fond dessiné par render (voile d'encre) : pas de flou vanilla.
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        onClose();
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == 257 || key == 335 || key == 32) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void onClose() {
        UiSounds.page();
        if (minecraft != null) {
            minecraft.setScreen(back);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    public FragmentState.Entry entry() {
        return entry;
    }
}
