package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ui.Anim;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.net.HubAction;
import com.arcadia.dungeon.net.HubState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Classes : une carte par classe (emblème, niveau, description, statistiques, aperçu des compétences),
 * bouton de sélection teinté de sa couleur. Plus de cartes que de place : pages avec flèches.
 */
final class ClassesPage extends HubPage {

    private static final int GAP = 8;
    private static final int MIN_CARD = 120;
    private static final int PAD = 6;

    private int page;
    private int perPage = 1;
    private int cardW;
    private int cardH;
    private Anim.Smooth[] hover = new Anim.Smooth[0];

    ClassesPage(HubScreen screen) {
        super(screen);
    }

    @Override
    void init(HubState state) {
        List<HubState.ClassEntry> classes = state.classes();
        int count = classes.size();
        if (count == 0) {
            return;
        }
        perPage = Math.max(1, Math.min(count, Math.min(4, (w + GAP) / (MIN_CARD + GAP))));
        int pages = (count + perPage - 1) / perPage;
        page = Math.min(page, pages - 1);
        boolean paged = pages > 1;
        int arrows = paged ? 22 : 0;
        int shown = Math.min(perPage, count - page * perPage);
        cardW = Math.min(200, (w - arrows * 2 - GAP * (perPage - 1)) / perPage);
        cardH = Math.min(h, 260);
        if (hover.length != count) {
            hover = new Anim.Smooth[count];
            for (int i = 0; i < count; i++) {
                hover[i] = new Anim.Smooth(Theme.FAST);
            }
        }
        int rowW = shown * cardW + (shown - 1) * GAP;
        int left = x + (w - rowW) / 2;
        int top = y + (h - cardH) / 2;
        for (int i = 0; i < shown; i++) {
            HubState.ClassEntry entry = classes.get(page * perPage + i);
            int cx = left + i * (cardW + GAP);
            boolean active = entry.id().equals(state.selectedClass());
            int color = Theme.classColor(entry.id());
            Component label = Component.translatable(active ? "arcadia_dungeon.hub.class.active"
                    : "arcadia_dungeon.hub.class.select");
            screen.add(new UiButton(cx + PAD, top + cardH - PAD - Theme.BUTTON, cardW - PAD * 2, Theme.BUTTON, label,
                    () -> HubScreen.send(new HubAction(HubAction.SELECT_CLASS, entry.id(), "")))
                    .style(UiButton.Style.PRIMARY).accent(color).selected(active)
                    .tooltipText(Component.translatable(entry.descriptionKey())));
        }
        if (paged) {
            int ay = y + h / 2 - 10;
            screen.add(new UiButton(x, ay, 18, 20, Component.translatable("arcadia_dungeon.hub.prev"), () -> {
                page = (page + pages - 1) % pages;
                screen.relayout();
            }));
            screen.add(new UiButton(x + w - 18, ay, 18, 20, Component.translatable("arcadia_dungeon.hub.next"), () -> {
                page = (page + 1) % pages;
                screen.relayout();
            }));
        }
    }

    @Override
    void render(GuiGraphics g, HubState state, int mouseX, int mouseY, float partialTick) {
        Font font = font();
        List<HubState.ClassEntry> classes = state.classes();
        if (classes.isEmpty()) {
            Draw.centered(g, font, Component.translatable("arcadia_dungeon.hub.no_classes"), x + w / 2, y + h / 2,
                    w, Theme.TEXT_DIM);
            return;
        }
        int count = classes.size();
        int shown = Math.min(perPage, count - page * perPage);
        int rowW = shown * cardW + (shown - 1) * GAP;
        int left = x + (w - rowW) / 2;
        int top = y + (h - cardH) / 2;
        for (int i = 0; i < shown; i++) {
            int index = page * perPage + i;
            if (index >= hover.length) {
                break;
            }
            HubState.ClassEntry entry = classes.get(index);
            int cx = left + i * (cardW + GAP);
            boolean over = mouseX >= cx && mouseX < cx + cardW && mouseY >= top && mouseY < top + cardH;
            card(g, font, entry, entry.id().equals(state.selectedClass()), cx, top, hover[index].update(over ? 1 : 0));
        }
        int pages = (count + perPage - 1) / perPage;
        if (pages > 1) {
            Draw.centered(g, font, Component.translatable("arcadia_dungeon.hub.page", page + 1, pages), x + w / 2,
                    top + cardH + 3, w, Theme.TEXT_FAINT);
        }
    }

    private void card(GuiGraphics g, Font font, HubState.ClassEntry entry, boolean active, int cx, int cy, float hov) {
        int color = Theme.classColor(entry.id());
        // La carte se soulève de 2 pixels au survol.
        int lift = Math.round(2 * Anim.easeOut(hov));
        int top = cy - lift;
        int border = active ? Theme.alpha(color, 0.9f) : Theme.mix(Theme.COPPER_DIM, Theme.alpha(color, 0.9f), hov);
        Draw.glass(g, cx, top, cardW, cardH + lift, Theme.mix(Theme.GLASS, Theme.GLASS_HI, hov), border);
        g.fillGradient(cx + 1, top + 1, cx + cardW - 1, top + 56, Theme.alpha(color, 0.22f + 0.1f * hov), 0);
        int inner = cardW - PAD * 2;
        int size = 40;
        Draw.portrait(g, entry.id(), cx + (cardW - size) / 2, top + PAD + 2, size, color);
        int ty = top + PAD + size + 8;
        Draw.centered(g, font, Component.translatable(entry.nameKey()), cx + cardW / 2, ty, inner, color);
        ty += Theme.LINE + 1;
        Draw.centered(g, font, Component.translatable("arcadia_dungeon.hub.class.level", entry.level()), cx + cardW / 2,
                ty, inner, Theme.TEXT_DIM);
        ty += Theme.LINE + 4;
        Draw.hairline(g, cx + PAD, ty - 2, inner, Theme.COPPER_FAINT);
        int bottom = top + lift + cardH - PAD - Theme.BUTTON - 4;
        ty = statRow(g, font, cx + PAD, ty + 2, inner, Component.translatable("arcadia_dungeon.hub.stat.health"),
                entry.health(), Theme.HEAL, bottom);
        ty = statRow(g, font, cx + PAD, ty, inner, Component.translatable("arcadia_dungeon.hub.stat.energy"),
                entry.energy(), color, bottom);
        ty += 4;
        // Aperçu : compétences et passif, une ligne chacun.
        for (HubState.SkillEntry skill : entry.skills()) {
            if (ty + Theme.LINE > bottom) {
                return;
            }
            Draw.diamond(g, cx + PAD + 2, ty + 3, 2, color, false);
            Draw.line(g, font, Component.translatable(skill.nameKey()), cx + PAD + 8, ty, inner - 8, Theme.TEXT);
            ty += Theme.LINE;
        }
        if (ty + Theme.LINE <= bottom) {
            Draw.diamond(g, cx + PAD + 2, ty + 3, 2, Theme.TEXT_DIM, true);
            Draw.line(g, font, Component.translatable(entry.passive().nameKey()), cx + PAD + 8, ty, inner - 8,
                    Theme.TEXT_DIM);
            ty += Theme.LINE + 4;
        }
        Draw.wrapped(g, font, Component.translatable(entry.descriptionKey()), cx + PAD, ty, inner, Theme.TEXT_FAINT,
                bottom);
    }

    private static int statRow(GuiGraphics g, Font font, int x, int y, int w, Component label, int value, int color,
                               int bottom) {
        if (y + Theme.LINE > bottom) {
            return y;
        }
        Draw.line(g, font, label, x, y, w - 30, Theme.TEXT_DIM);
        Draw.right(g, font, Component.literal(Integer.toString(value)), x + w, y, color);
        return y + Theme.LINE;
    }
}
