package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.Keys;
import com.arcadia.dungeon.client.ui.Anim;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.net.HubState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Personnage : fiche de la classe active (portrait, niveau et expérience, statistiques, description)
 * et ses compétences avec description, coût et recharge. Écran étroit : tout en une colonne qui défile.
 */
final class CharacterPage extends HubPage {

    private static final int PAD = 6;
    private final Anim.Smooth xpBar = new Anim.Smooth(400);
    private final Anim.Smooth scrollSmooth = new Anim.Smooth(Theme.FAST);
    private float scroll;
    private int scrollMax;
    private boolean narrow;
    private int leftW;

    CharacterPage(HubScreen screen) {
        super(screen);
    }

    static HubState.ClassEntry active(HubState state) {
        return state.classes().stream().filter(c -> c.id().equals(state.selectedClass())).findFirst().orElse(null);
    }

    @Override
    void init(HubState state) {
        narrow = w < 330;
        leftW = narrow ? w : Math.max(140, Math.min(230, w * 38 / 100));
        if (active(state) == null) {
            int bw = Math.min(160, w - 20);
            screen.add(new UiButton(x + (w - bw) / 2, y + h / 2 + 8, bw, Theme.BUTTON,
                    Component.translatable("arcadia_dungeon.hub.character.go_classes"),
                    () -> screen.select(HubScreen.CLASSES)).style(UiButton.Style.PRIMARY));
        }
    }

    @Override
    void render(GuiGraphics g, HubState state, int mouseX, int mouseY, float partialTick) {
        Font font = font();
        HubState.ClassEntry entry = active(state);
        if (entry == null) {
            Draw.glass(g, x + w / 2 - 120, y + h / 2 - 30, 240, 64);
            Draw.centered(g, font, Component.translatable("arcadia_dungeon.hub.character.none"), x + w / 2,
                    y + h / 2 - 18, 230, Theme.TEXT);
            Draw.centered(g, font, Component.translatable("arcadia_dungeon.hub.choose_class"), x + w / 2,
                    y + h / 2 - 6, 230, Theme.TEXT_DIM);
            return;
        }
        int color = Theme.classColor(entry.id());
        float offset = scrollSmooth.update(scroll);
        if (narrow) {
            g.enableScissor(x, y, x + w, y + h);
            int top = y - Math.round(offset);
            int profileH = profileHeight(font, entry, leftW);
            renderProfile(g, font, entry, color, x, top, leftW, profileH);
            int skillsH = renderSkills(g, font, entry, color, x, top + profileH + PAD, w);
            g.disableScissor();
            scrollMax = Math.max(0, profileH + PAD + skillsH - h);
        } else {
            renderProfile(g, font, entry, color, x, y, leftW, h);
            int sx = x + leftW + PAD * 2;
            int sw = w - leftW - PAD * 2;
            g.enableScissor(sx, y, sx + sw, y + h);
            int skillsH = renderSkills(g, font, entry, color, sx, y - Math.round(offset), sw);
            g.disableScissor();
            scrollMax = Math.max(0, skillsH - h);
        }
        scroll = Math.min(scroll, scrollMax);
    }

    private int portraitSize(int pw) {
        return pw >= 170 ? 48 : 34;
    }

    private int profileHeight(Font font, HubState.ClassEntry entry, int pw) {
        int inner = pw - PAD * 2;
        return PAD + portraitSize(pw) + 6 + 8 + Theme.LINE + 6 + Theme.LINE * 2 + 6
                + Draw.wrappedHeight(font, Component.translatable(entry.descriptionKey()), inner) + PAD;
    }

    private void renderProfile(GuiGraphics g, Font font, HubState.ClassEntry entry, int color, int px, int py,
                               int pw, int ph) {
        Draw.glass(g, px, py, pw, ph);
        g.fillGradient(px + 1, py + 1, px + pw - 1, py + Math.min(ph - 1, 40), Theme.alpha(color, 0.18f), 0);
        int inner = pw - PAD * 2;
        int cx = px + PAD;
        int cy = py + PAD;
        int size = portraitSize(pw);
        Draw.portrait(g, entry.id(), cx, cy, size, color);
        int tx = cx + size + 6;
        int tw = px + pw - PAD - tx;
        Draw.lineShadow(g, font, Component.translatable(entry.nameKey()), tx, cy + 2, tw, color);
        Draw.line(g, font, Component.translatable("arcadia_dungeon.hub.level", entry.level()), tx, cy + 14, tw,
                Theme.TEXT);
        cy += size + 6;
        float progress = entry.xpForNextLevel() == 0 ? 1 : entry.xpIntoLevel() / (float) entry.xpForNextLevel();
        Draw.gauge(g, cx, cy, inner, 7, xpBar.update(progress), Theme.WARM);
        cy += 9;
        Component xp = entry.xpForNextLevel() == 0 ? Component.translatable("arcadia_dungeon.hub.xp_max")
                : Component.translatable("arcadia_dungeon.hub.xp", entry.xpIntoLevel(), entry.xpForNextLevel());
        Draw.line(g, font, xp, cx, cy, inner, Theme.TEXT_DIM);
        cy += Theme.LINE + 6;
        stat(g, font, cx, cy, inner, Component.translatable("arcadia_dungeon.hub.stat.health"), entry.health(),
                Theme.HEAL);
        cy += Theme.LINE;
        stat(g, font, cx, cy, inner, Component.translatable("arcadia_dungeon.hub.stat.energy"), entry.energy(), color);
        cy += Theme.LINE;
        HubState state = state();
        stat(g, font, cx, cy, inner, Component.translatable("arcadia_dungeon.hub.stat.coins"),
                state == null ? 0 : state.coins(), Theme.COPPER);
        cy += Theme.LINE + 6;
        Draw.hairline(g, cx, cy - 4, inner, Theme.COPPER_FAINT);
        Draw.wrapped(g, font, Component.translatable(entry.descriptionKey()), cx, cy, inner, Theme.TEXT_DIM,
                py + ph - 2);
    }

    private static void stat(GuiGraphics g, Font font, int x, int y, int w, Component label, int value, int color) {
        Draw.diamond(g, x + 3, y + 3, 3, color, true);
        Draw.line(g, font, label, x + 10, y, w - 40, Theme.TEXT);
        Draw.right(g, font, Component.literal(Integer.toString(value)), x + w, y, Theme.WARM);
    }

    /** @return hauteur totale */
    private int renderSkills(GuiGraphics g, Font font, HubState.ClassEntry entry, int color, int sx, int sy, int sw) {
        int top = sy;
        g.drawString(font, Component.translatable("arcadia_dungeon.hub.skills"), sx, sy + 2, Theme.WARM, false);
        Draw.hairline(g, sx, sy + 13, sw, Theme.COPPER_DIM);
        sy += 18;
        for (int slot = 0; slot < entry.skills().size(); slot++) {
            HubState.SkillEntry skill = entry.skills().get(slot);
            sy += skillCard(g, font, skill, Keys.skill(slot).getTranslatedKeyMessage(), color, sx, sy, sw, false) + 4;
        }
        sy += skillCard(g, font, entry.passive(), Component.translatable("arcadia_dungeon.hub.skill.passive_tag"),
                color, sx, sy, sw, true);
        return sy - top;
    }

    private static int skillCard(GuiGraphics g, Font font, HubState.SkillEntry skill, Component badge, int color,
                                 int x, int y, int w, boolean passive) {
        Component description = Component.translatable(skill.descriptionKey());
        int inner = w - PAD * 2;
        int height = PAD + 12 + 4 + Draw.wrappedHeight(font, description, inner) + PAD - 2;
        Draw.glass(g, x, y, w, height);
        g.fill(x + 1, y + 1, x + 3, y + height - 1, Theme.alpha(color, passive ? 0.5f : 0.9f));
        int bx = x + PAD;
        int by = y + PAD;
        int badgeW = Math.min(inner / 2, font.width(badge) + 8);
        g.fill(bx, by, bx + badgeW, by + 12, Theme.alpha(color, 0.18f));
        g.renderOutline(bx, by, badgeW, 12, Theme.alpha(color, 0.8f));
        Draw.centered(g, font, badge, bx + badgeW / 2, by + 2, badgeW - 4, color);
        int nameX = bx + badgeW + 6;
        int rightW = 0;
        if (!passive) {
            Component cost = Component.translatable("arcadia_dungeon.hub.skill.cost", skill.cost());
            Component cooldown = Component.translatable("arcadia_dungeon.hub.skill.cooldown",
                    String.format("%.1f", skill.cooldownTicks() / 20.0));
            int cdW = font.width(cooldown);
            int costW = font.width(cost);
            rightW = cdW + costW + 10;
            if (rightW < inner - badgeW - 40) {
                Draw.right(g, font, cooldown, x + w - PAD, by + 2, Theme.TEXT_DIM);
                Draw.right(g, font, cost, x + w - PAD - cdW - 10, by + 2, color);
            } else {
                rightW = 0;
            }
        }
        Draw.line(g, font, Component.translatable(skill.nameKey()), nameX, by + 2,
                x + w - PAD - nameX - rightW - 4, Theme.TEXT);
        Draw.wrapped(g, font, description, bx, by + 16, inner, Theme.TEXT_DIM, y + height);
        return height;
    }

    @Override
    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (scrollMax <= 0) {
            return false;
        }
        scroll = (float) Math.max(0, Math.min(scrollMax, scroll - amount * 16));
        return true;
    }
}
