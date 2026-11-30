package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.gear.GearText;
import com.arcadia.dungeon.client.gear.GearUi;
import com.arcadia.dungeon.client.ui.Anim;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.client.ui.UiSounds;
import com.arcadia.dungeon.core.gear.GearBonuses;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.GearSlot;
import com.arcadia.dungeon.core.gear.GearSpecial;
import com.arcadia.dungeon.core.gear.GearStat;
import com.arcadia.dungeon.net.GearAction;
import com.arcadia.dungeon.net.GearState;
import com.arcadia.dungeon.net.HubState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Équipement de donjon : pièces portées (une case par emplacement) et bonus qu'elles donnent en donjon, sac en grille
 * (nouvelles pièces d'abord, puis par rareté), fiche de la pièce choisie comparée à la pièce portée, actions
 * porter, retirer, jeter (confirmation). Survol : fiche flottante. Rien ne change en partie (le serveur refuse aussi).
 */
final class EquipmentPage extends HubPage {

    private static final int PAD = 6;
    private static final int GAP = 3;
    private static final Comparator<GearPiece> ORDER = Comparator.comparing((GearPiece piece) -> !piece.fresh())
            .thenComparing(piece -> -piece.rarity().ordinal())
            .thenComparing(piece -> -piece.itemLevel())
            .thenComparing(GearPiece::id);

    private final Anim.Smooth scrollSmooth = new Anim.Smooth(Theme.FAST);
    private final List<GearPiece> sorted = new ArrayList<>();
    private GearState sortedFrom;
    /** Bonus portés de l'état affiché, calculés à son arrivée (pas à chaque image). */
    private GearBonuses totals = GearBonuses.NONE;
    private int selected;
    private int confirmDiscard;
    private float scroll;
    private int scrollMax;
    private long openedAt;
    private boolean requested;
    // Mise en page (refaite à chaque init).
    private boolean wide;
    private int leftW;
    private int detailW;
    private int bagX;
    private int bagY;
    private int bagW;
    private int bagH;
    private int columns;

    EquipmentPage(HubScreen screen) {
        super(screen);
    }

    private static GearState gear() {
        return ClientState.INSTANCE.gear();
    }

    @Override
    void init(HubState state) {
        if (!requested) {
            requested = true;
            openedAt = Anim.now();
            HubScreen.send(GearAction.of(GearAction.REQUEST));
        }
        wide = w >= 460;
        detailW = Math.max(150, Math.min(200, w * 36 / 100));
        leftW = wide ? Math.max(130, Math.min(170, w * 28 / 100)) : 0;
        bagX = x + leftW + (wide ? PAD * 2 : 0);
        bagW = w - leftW - (wide ? PAD * 2 : 0) - detailW - PAD * 2;
        bagY = y + 16 + (wide ? 0 : GearUi.CELL + 18);
        bagH = y + h - bagY;
        columns = Math.max(1, (bagW - 8) / (GearUi.CELL + GAP));
        GearState gear = gear();
        if (gear == null) {
            return;
        }
        GearPiece piece = gear.piece(selected);
        if (piece == null) {
            selected = 0;
            return;
        }
        int dx = x + w - detailW;
        int cardH = GearUi.cardHeight(font(), piece, gear.worn(piece.slot()), gear.classId(), detailW);
        int by = Math.min(y + h - Theme.BUTTON, y + 16 + cardH + PAD);
        int half = (detailW - 4) / 2;
        boolean worn = gear.isWorn(piece.id());
        screen.add(new UiButton(dx, by, half, Theme.BUTTON, Component.translatable(worn
                ? "arcadia_dungeon.hub.gear.unequip" : "arcadia_dungeon.hub.gear.equip"), () -> {
            HubScreen.send(worn ? new GearAction(GearAction.UNEQUIP, 0, piece.slot().ordinal())
                    : new GearAction(GearAction.EQUIP, piece.id(), 0));
            UiSounds.click(worn ? 0.9f : 1.15f);
        }).style(UiButton.Style.PRIMARY).accent(GearText.color(piece)).enabled(gear.editable()));
        boolean confirming = confirmDiscard == piece.id();
        screen.add(new UiButton(dx + half + 4, by, detailW - half - 4, Theme.BUTTON, Component.translatable(confirming
                ? "arcadia_dungeon.hub.gear.confirm" : "arcadia_dungeon.hub.gear.discard"), () -> {
            if (confirmDiscard == piece.id()) {
                HubScreen.send(new GearAction(GearAction.DISCARD, piece.id(), 0));
                confirmDiscard = 0;
                selected = 0;
            } else {
                confirmDiscard = piece.id();
            }
            screen.relayout();
        }).accent(Theme.DANGER).enabled(gear.editable() && !worn)
                .tooltipText(worn ? Component.translatable("arcadia_dungeon.gear.answer.worn") : null));
    }

    @Override
    void render(GuiGraphics g, HubState state, int mouseX, int mouseY, float partialTick) {
        Font font = font();
        GearState gear = gear();
        if (gear == null) {
            Draw.centered(g, font, Component.translatable("arcadia_dungeon.hub.loading"), x + w / 2, y + h / 2,
                    w, Theme.TEXT_DIM);
            return;
        }
        if (gear != sortedFrom) {
            sortedFrom = gear;
            sorted.clear();
            sorted.addAll(gear.pieces());
            sorted.sort(ORDER);
            List<GearPiece> worn = new ArrayList<>(GearSlot.count());
            for (GearSlot slot : GearSlot.values()) {
                GearPiece piece = gear.worn(slot);
                if (piece != null) {
                    worn.add(piece);
                }
            }
            totals = GearBonuses.of(worn, gear.classId());
        }
        GearPiece hovered = null;
        if (wide) {
            hovered = renderWorn(g, font, gear, x, y, leftW, mouseX, mouseY);
        } else {
            hovered = renderWornRow(g, font, gear, x, y, mouseX, mouseY);
        }
        GearPiece bagHover = renderBag(g, font, gear, mouseX, mouseY);
        hovered = bagHover != null ? bagHover : hovered;
        renderDetail(g, font, gear);
        if (!gear.editable()) {
            Draw.line(g, font, Component.translatable("arcadia_dungeon.hub.gear.in_run"), bagX, y + h - 9, bagW,
                    Theme.DANGER);
        }
        if (hovered != null && hovered.id() != selected) {
            floatingCard(g, font, gear, hovered, mouseX, mouseY);
        }
    }

    // ---------------------------------------------------------------- pièces portées

    private GearPiece renderWorn(GuiGraphics g, Font font, GearState gear, int px, int py, int pw, int mx, int my) {
        g.drawString(font, Component.translatable("arcadia_dungeon.hub.gear.worn"), px, py + 2, Theme.WARM, false);
        Draw.hairline(g, px, py + 13, pw, Theme.COPPER_DIM);
        int cy = py + 18;
        GearPiece hovered = null;
        for (GearSlot slot : GearSlot.values()) {
            GearPiece piece = gear.worn(slot);
            boolean over = inside(mx, my, px, cy, pw, GearUi.CELL);
            if (over) {
                g.fill(px, cy, px + pw, cy + GearUi.CELL, Theme.alpha(Theme.COPPER, 0.08f));
                if (piece == null) {
                    screen.tooltip().offer(slot, GearUi.emptySlot(slot));
                } else {
                    hovered = piece;
                }
            }
            GearUi.cell(g, piece, px, cy, GearUi.CELL, over, piece != null && piece.id() == selected, false, 1);
            int tx = px + GearUi.CELL + 5;
            int tw = pw - GearUi.CELL - 5;
            if (piece == null) {
                Draw.line(g, font, GearText.slot(slot), tx, cy + 7, tw, Theme.TEXT_FAINT);
            } else {
                Draw.line(g, font, GearText.name(piece), tx, cy + 2, tw, GearText.color(piece));
                Draw.line(g, font, GearText.slot(slot), tx, cy + 12, tw, Theme.TEXT_DIM);
            }
            cy += GearUi.CELL + 4;
        }
        cy += 6;
        renderTotals(g, font, gear, px, cy, pw, py + h);
        return hovered;
    }

    private GearPiece renderWornRow(GuiGraphics g, Font font, GearState gear, int px, int py, int mx, int my) {
        g.drawString(font, Component.translatable("arcadia_dungeon.hub.gear.worn"), px, py + 2, Theme.WARM, false);
        GearPiece hovered = null;
        int cx = px;
        int cy = py + 14;
        for (GearSlot slot : GearSlot.values()) {
            GearPiece piece = gear.worn(slot);
            boolean over = inside(mx, my, cx, cy, GearUi.CELL, GearUi.CELL);
            if (over) {
                if (piece == null) {
                    screen.tooltip().offer(slot, GearUi.emptySlot(slot));
                } else {
                    hovered = piece;
                }
            }
            GearUi.cell(g, piece, cx, cy, GearUi.CELL, over, piece != null && piece.id() == selected, false, 1);
            cx += GearUi.CELL + GAP;
        }
        return hovered;
    }

    /** Bonus des pièces portées qui servent à la classe choisie, tels qu'ils s'appliqueront en donjon. */
    private void renderTotals(GuiGraphics g, Font font, GearState gear, int px, int py, int pw, int maxY) {
        GearBonuses bonuses = totals;
        int lines = 0;
        for (GearStat stat : GearStat.values()) {
            lines += bonuses.get(stat) > 0 ? 1 : 0;
        }
        for (GearSpecial special : GearSpecial.values()) {
            lines += bonuses.get(special) > 0 ? 1 : 0;
        }
        int ph = 18 + Math.max(1, lines) * Theme.LINE + 4 + Theme.LINE * 2 + 2;
        ph = Math.min(ph, maxY - py);
        if (ph < 30) {
            return;
        }
        Draw.glass(g, px, py, pw, ph);
        int cx = px + PAD;
        int cy = py + 5;
        int inner = pw - PAD * 2;
        Draw.line(g, font, Component.translatable("arcadia_dungeon.hub.gear.totals"), cx, cy, inner, Theme.WARM);
        cy += 13;
        if (lines == 0) {
            Draw.line(g, font, Component.translatable("arcadia_dungeon.hub.gear.no_bonus"), cx, cy, inner,
                    Theme.TEXT_FAINT);
            cy += Theme.LINE;
        }
        for (GearStat stat : GearStat.values()) {
            int value = bonuses.get(stat);
            if (value > 0 && cy + 8 < py + ph) {
                Draw.line(g, font, GearText.statName(stat), cx, cy, inner - 30, Theme.TEXT);
                Draw.right(g, font, Component.literal(GearText.value(stat, value)), cx + inner, cy, Theme.WARM);
                cy += Theme.LINE;
            }
        }
        for (GearSpecial special : GearSpecial.values()) {
            int value = bonuses.get(special);
            if (value > 0 && cy + 8 < py + ph) {
                Draw.line(g, font, GearText.specialName(special), cx, cy, inner - 30, Theme.WARM);
                Draw.right(g, font, Component.literal(GearText.value(special, value)), cx + inner, cy, Theme.WARM);
                cy += Theme.LINE;
            }
        }
        cy += 4;
        Draw.wrapped(g, font, Component.translatable("arcadia_dungeon.hub.gear.dungeon_only"), cx, cy, inner,
                Theme.TEXT_FAINT, py + ph);
    }

    // ---------------------------------------------------------------- sac

    private GearPiece renderBag(GuiGraphics g, Font font, GearState gear, int mx, int my) {
        g.drawString(font, Component.translatable("arcadia_dungeon.hub.gear.bag", gear.pieces().size(),
                gear.capacity()), bagX, bagY - 14, Theme.WARM, false);
        Draw.hairline(g, bagX, bagY - 3, bagW, Theme.COPPER_DIM);
        if (sorted.isEmpty()) {
            Draw.wrapped(g, font, Component.translatable("arcadia_dungeon.hub.gear.empty_bag"), bagX + 4, bagY + 8,
                    bagW - 8, Theme.TEXT_DIM, bagY + bagH);
            return null;
        }
        int step = GearUi.CELL + GAP;
        int rows = (sorted.size() + columns - 1) / columns;
        scrollMax = Math.max(0, rows * step - bagH + 4);
        scroll = Math.min(scroll, scrollMax);
        int offset = Math.round(scrollSmooth.update(scroll));
        g.enableScissor(bagX, bagY, bagX + bagW, bagY + bagH);
        GearPiece hovered = null;
        long age = Anim.now() - openedAt;
        boolean inBag = inside(mx, my, bagX, bagY, bagW, bagH);
        for (int i = 0; i < sorted.size(); i++) {
            int cx = bagX + 2 + (i % columns) * step;
            int cy = bagY + 2 + (i / columns) * step - offset;
            if (cy + step < bagY || cy > bagY + bagH) {
                continue;
            }
            GearPiece piece = sorted.get(i);
            boolean over = inBag && inside(mx, my, cx, cy, GearUi.CELL, GearUi.CELL);
            hovered = over ? piece : hovered;
            float pop = Anim.easeOutBack(Anim.clamp((age - i * 18L) / (float) Theme.NORMAL));
            if (pop > 0.02f) {
                GearUi.cell(g, piece, cx, cy, GearUi.CELL, over, piece.id() == selected, gear.isWorn(piece.id()), pop);
            }
        }
        g.disableScissor();
        return hovered;
    }

    // ---------------------------------------------------------------- fiche

    private void renderDetail(GuiGraphics g, Font font, GearState gear) {
        int dx = x + w - detailW;
        GearPiece piece = gear.piece(selected);
        g.drawString(font, Component.translatable("arcadia_dungeon.hub.gear.detail"), dx, y + 2, Theme.WARM, false);
        Draw.hairline(g, dx, y + 13, detailW, Theme.COPPER_DIM);
        if (piece == null) {
            Draw.glass(g, dx, y + 16, detailW, 40);
            Draw.wrapped(g, font, Component.translatable("arcadia_dungeon.hub.gear.pick"), dx + PAD, y + 23,
                    detailW - PAD * 2, Theme.TEXT_DIM, y + 54);
            return;
        }
        GearUi.card(g, font, piece, gear.worn(piece.slot()), gear.classId(), dx, y + 16, detailW, 1);
    }

    private void floatingCard(GuiGraphics g, Font font, GearState gear, GearPiece piece, int mx, int my) {
        int cw = Math.min(180, screen.width - 8);
        int ch = GearUi.cardHeight(font, piece, gear.worn(piece.slot()), gear.classId(), cw);
        int cx = mx + 12;
        int cy = my + 8;
        if (cx + cw > screen.width - 4) {
            cx = Math.max(4, mx - cw - 8);
        }
        if (cy + ch > screen.height - 4) {
            cy = Math.max(4, screen.height - ch - 4);
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        GearUi.card(g, font, piece, gear.worn(piece.slot()), gear.classId(), cx, cy, cw, 1);
        g.pose().popPose();
    }

    // ---------------------------------------------------------------- souris

    /** Clic sur une case : la pièce devient la pièce choisie ; second clic (ou Maj) : la porter ou la retirer. */
    boolean mouseClicked(double mx, double my) {
        GearState gear = gear();
        if (gear == null) {
            return false;
        }
        GearPiece clicked = null;
        if (wide) {
            int cy = y + 18;
            for (GearSlot slot : GearSlot.values()) {
                if (inside(mx, my, x, cy, leftW, GearUi.CELL)) {
                    clicked = gear.worn(slot);
                }
                cy += GearUi.CELL + 4;
            }
        } else {
            int cx = x;
            for (GearSlot slot : GearSlot.values()) {
                if (inside(mx, my, cx, y + 14, GearUi.CELL, GearUi.CELL)) {
                    clicked = gear.worn(slot);
                }
                cx += GearUi.CELL + GAP;
            }
        }
        if (inside(mx, my, bagX, bagY, bagW, bagH)) {
            int step = GearUi.CELL + GAP;
            int col = (int) ((mx - bagX - 2) / step);
            int row = (int) ((my - bagY - 2 + Math.round(scrollSmooth.value())) / step);
            int index = row * columns + col;
            if (col >= 0 && col < columns && index >= 0 && index < sorted.size()) {
                clicked = sorted.get(index);
            }
        }
        if (clicked == null) {
            return false;
        }
        if ((clicked.id() == selected || HubScreen.hasShiftDown()) && gear.editable()) {
            boolean worn = gear.isWorn(clicked.id());
            HubScreen.send(worn ? new GearAction(GearAction.UNEQUIP, 0, clicked.slot().ordinal())
                    : new GearAction(GearAction.EQUIP, clicked.id(), 0));
        }
        UiSounds.click(1.1f);
        selected = clicked.id();
        confirmDiscard = 0;
        screen.relayout();
        return true;
    }

    /** Sélection forcée (auto-test). */
    void select(int id) {
        selected = id;
        confirmDiscard = 0;
    }

    @Override
    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (scrollMax <= 0 || !inside(mouseX, mouseY, bagX, bagY, bagW, bagH)) {
            return false;
        }
        scroll = (float) Math.max(0, Math.min(scrollMax, scroll - amount * 16));
        return true;
    }

    @Override
    void closed() {
        GearState gear = gear();
        if (gear != null && gear.pieces().stream().anyMatch(GearPiece::fresh)) {
            HubScreen.send(GearAction.of(GearAction.SEEN));
        }
        requested = false;
        confirmDiscard = 0;
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
