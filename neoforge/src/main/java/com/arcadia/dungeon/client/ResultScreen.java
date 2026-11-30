package com.arcadia.dungeon.client;

import com.arcadia.dungeon.client.gear.GearUi;
import com.arcadia.dungeon.client.hub.HubScreen;
import com.arcadia.dungeon.client.ui.Anim;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.client.ui.UiSounds;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.run.Outcome;
import com.arcadia.dungeon.net.GearState;
import com.arcadia.dungeon.net.HubAction;
import com.arcadia.dungeon.net.RunResultPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Fin de partie animée : titre qui tombe en place, lignes qui apparaissent l'une après l'autre (chrono,
 * record, salles), expérience qui monte, niveau gagné, objets un par un, puis le butin d'équipement pièce par pièce
 * (fiche au survol, comparée à la pièce portée) ; Rejouer ou Retour au hub.
 * Échap ferme. La séquence dure quelques secondes ; un clic n'importe où l'achève aussitôt.
 */
public final class ResultScreen extends Screen {

    private static final int PAD = 10;
    private static final int ROWS_AT = 300;
    private static final int ROW_STEP = 120;
    private static final int XP_AT = 750;
    private static final int ITEM_STEP = 80;
    private static final int LOOT_STEP = 140;

    private final RunResultPayload result;
    private final List<ItemStack> items = new ArrayList<>();
    private final List<GearPiece> loot;
    private int lootRevealed;
    private final Outcome outcome;
    private final int xpDuration;
    private long openedAt;
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private boolean soundOpen;
    private boolean soundLevel;
    private int lastXpTick;

    public ResultScreen(RunResultPayload result) {
        super(title(result));
        this.result = result;
        Outcome[] outcomes = Outcome.values();
        this.outcome = result.outcome() >= 0 && result.outcome() < outcomes.length ? outcomes[result.outcome()]
                : Outcome.ABANDON;
        this.xpDuration = Math.min(1400, 300 + Math.max(0, result.xp()) * 4);
        this.loot = result.loot();
        for (RunResultPayload.Item item : result.items()) {
            ResourceLocation id = ResourceLocation.tryParse(item.item());
            if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
                items.add(new ItemStack(BuiltInRegistries.ITEM.get(id), Math.max(1, item.count())));
            }
        }
    }

    private static Component title(RunResultPayload result) {
        Outcome[] outcomes = Outcome.values();
        Outcome outcome = result.outcome() >= 0 && result.outcome() < outcomes.length
                ? outcomes[result.outcome()] : Outcome.ABANDON;
        return switch (outcome) {
            case VICTORY -> Component.translatable("arcadia_dungeon.result.victory");
            case DEFEAT -> Component.translatable("arcadia_dungeon.result.defeat");
            case ABANDON -> Component.translatable("arcadia_dungeon.result.abandon");
        };
    }

    private int outcomeColor() {
        return switch (outcome) {
            case VICTORY -> Theme.WARM;
            case DEFEAT -> Theme.DANGER;
            case ABANDON -> Theme.TEXT_DIM;
        };
    }

    @Override
    protected void init() {
        if (openedAt == 0) {
            openedAt = Anim.now();
        }
        panelW = Math.min(width - 16, Math.max(220, Math.min(320, width / 2)));
        panelH = Math.min(height - 16, 56 + Theme.LINE * 3 + 8 + 34 + (items.isEmpty() ? 0 : 26)
                + (loot.isEmpty() ? 0 : lootHeight()) + Theme.BUTTON + PAD * 2);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        int gap = 6;
        int buttonW = (panelW - PAD * 2 - gap) / 2;
        int y = panelY + panelH - Theme.BUTTON - PAD;
        UiButton replay = new UiButton(panelX + PAD, y, buttonW, Theme.BUTTON,
                Component.translatable("arcadia_dungeon.result.replay"), () -> {
            HubScreen.send(new HubAction(HubAction.CREATE, result.dungeonId(), ""));
            minecraft.setScreen(new HubScreen(HubScreen.DUNGEONS));
        }).style(UiButton.Style.PRIMARY).accent(outcomeColor() == Theme.TEXT_DIM ? Theme.WARM : outcomeColor());
        addRenderableWidget(replay);
        addRenderableWidget(new UiButton(panelX + PAD + buttonW + gap, y, buttonW, Theme.BUTTON,
                Component.translatable("arcadia_dungeon.result.hub"), () -> minecraft.setScreen(new HubScreen())));
        setInitialFocus(replay);
    }

    private long elapsed() {
        return Anim.now() - openedAt;
    }

    private float at(int delayMs, int durationMs) {
        return Anim.progress(openedAt + delayMs, durationMs);
    }

    private boolean leveledUp() {
        return result.levelAfter() > result.levelBefore();
    }

    @Override
    public void tick() {
        long t = elapsed();
        if (!soundOpen) {
            soundOpen = true;
            if (outcome == Outcome.VICTORY) {
                UiSounds.victory();
            } else if (outcome == Outcome.DEFEAT) {
                UiSounds.defeat();
            }
        }
        // Petits tintements pendant la montée de l'expérience : au plus 8.
        if (t >= XP_AT && t < XP_AT + xpDuration && result.xp() > 0) {
            int step = (int) ((t - XP_AT) * 8 / xpDuration);
            if (step > lastXpTick) {
                lastXpTick = step;
                UiSounds.tick(0.9f + step * 0.06f);
            }
        }
        if (!soundLevel && leveledUp() && t >= XP_AT + xpDuration) {
            soundLevel = true;
            UiSounds.levelUp();
        }
        // Une note par pièce dévoilée, plus aiguë pour les plus rares.
        while (lootRevealed < loot.size() && t >= lootStart() + (long) lootRevealed * LOOT_STEP) {
            UiSounds.tick(0.8f + loot.get(lootRevealed).rarity().ordinal() * 0.15f);
            lootRevealed++;
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float open = Anim.easeOut(at(0, Theme.SLOW));
        Draw.backdrop(g, width, height, 0.55f * open);
        int color = outcomeColor();
        // Le panneau monte de 8 pixels en apparaissant.
        int lift = Math.round(8 * (1 - open));
        int px = panelX;
        int py = panelY + lift;
        Draw.glass(g, px, py, panelW, panelH, Theme.alpha(Theme.GLASS, open), Theme.alpha(Theme.COPPER_DIM, open));
        g.fillGradient(px + 1, py + 1, px + panelW - 1, py + 50, Theme.alpha(color, 0.2f * open), 0);
        int cx = px + panelW / 2;
        float titleT = at(60, Theme.SLOW);
        int scale = panelW >= 260 && font.width(title) * 3 <= panelW - PAD * 2 ? 3 : 2;
        int titleY = py + PAD + Math.round(-10 * (1 - Anim.easeOutBack(titleT)));
        Draw.big(g, font, title, cx, titleY, scale, color, Anim.easeOut(titleT));
        int y = py + PAD + 8 * scale + 6;
        int line = Math.round((panelW - PAD * 2) * Anim.easeOut(at(150, Theme.SLOW)));
        Draw.hairline(g, cx - line / 2, y, line, Theme.alpha(Theme.COPPER, 0.8f));
        y += 6;
        int x = px + PAD;
        int w = panelW - PAD * 2;
        Component dungeon = Component.translatable("arcadia_dungeon.result.dungeon",
                Component.translatable(result.dungeonNameKey()), result.seed());
        row(g, 0, dungeon, x, y, w, Theme.TEXT_DIM);
        y += Theme.LINE;
        row(g, 1, Component.translatable("arcadia_dungeon.result.duration", Draw.time(result.durationTicks())), x, y,
                w, Theme.TEXT);
        Component record;
        if (result.newRecord()) {
            record = Component.translatable("arcadia_dungeon.result.record_new");
        } else if (result.previousBest() >= 0) {
            record = Component.translatable("arcadia_dungeon.result.record_best", Draw.time(result.previousBest()));
        } else {
            record = Component.translatable("arcadia_dungeon.result.record_none");
        }
        float recordT = at(ROWS_AT + ROW_STEP, Theme.SLOW);
        if (recordT > 0) {
            int rw = font.width(record) + 8;
            int rx = x + w - rw;
            float pop = result.newRecord() ? Anim.easeOutBack(recordT) : Anim.easeOut(recordT);
            g.pose().pushPose();
            g.pose().translate(rx + rw / 2f, y + 4, 0);
            g.pose().scale(pop, pop, 1);
            int badge = result.newRecord() ? Theme.WARM : Theme.TEXT_FAINT;
            g.fill(-rw / 2, -6, rw - rw / 2, 6, Theme.alpha(badge, 0.15f));
            g.renderOutline(-rw / 2, -6, rw, 12, Theme.alpha(badge, 0.7f));
            g.drawString(font, record, -rw / 2 + 4, -4, result.newRecord() ? Theme.WARM : Theme.TEXT_DIM, false);
            g.pose().popPose();
        }
        y += Theme.LINE + 2;
        row(g, 2, Component.translatable("arcadia_dungeon.result.rooms", result.roomsCleared(), result.roomsTotal()),
                x, y, w, Theme.TEXT);
        y += Theme.LINE + 8;
        y = renderXp(g, x, y, w);
        if (!items.isEmpty()) {
            renderItems(g, x, y + 4, w);
            y += 26;
        }
        GearPiece hovered = loot.isEmpty() ? null : renderLoot(g, x, y + 4, w, mouseX, mouseY);
        super.render(g, mouseX, mouseY, partialTick);
        if (hovered != null) {
            lootCard(g, hovered, mouseX, mouseY);
        }
    }

    private void row(GuiGraphics g, int index, Component text, int x, int y, int w, int color) {
        float t = Anim.easeOut(at(ROWS_AT + index * ROW_STEP, Theme.NORMAL));
        if (t <= 0.02f) {
            return;
        }
        Draw.line(g, font, text, x + Math.round(-8 * (1 - t)), y, w, Theme.alpha(color, t));
    }

    private int renderXp(GuiGraphics g, int x, int y, int w) {
        float appear = Anim.easeOut(at(XP_AT - 150, Theme.NORMAL));
        if (appear <= 0.02f) {
            return y + 34;
        }
        Draw.glass(g, x, y, w, 30, Theme.alpha(Theme.GLASS_HI, appear), Theme.alpha(Theme.COPPER_FAINT, appear));
        float t = Anim.easeInOut(at(XP_AT, xpDuration));
        int xp = Math.round(Math.max(0, result.xp()) * t);
        Component className = result.classNameKey().isEmpty() ? Component.literal("?")
                : Component.translatable(result.classNameKey());
        Component xpText = Component.translatable("arcadia_dungeon.result.xp", xp, className);
        Draw.line(g, font, xpText, x + 5, y + 4, w - 10, Theme.alpha(Theme.WARM, appear));
        if (result.coins() > 0) {
            // Rouages gagnés, comptés en même temps que l'expérience.
            int cx = x + 5 + font.width(xpText) + 10;
            Component coins = Component.translatable("arcadia_dungeon.result.coins", Math.round(result.coins() * t));
            if (cx + font.width(coins) < x + w - 70) {
                Draw.diamond(g, cx - 5, y + 7, 2, Theme.alpha(Theme.COPPER, appear), true);
                g.drawString(font, coins, cx, y + 4, Theme.alpha(Theme.COPPER, appear), false);
            }
        }
        Draw.gauge(g, x + 5, y + 16, w - 10, 7, t, Theme.WARM);
        float level = at(XP_AT + xpDuration, Theme.SLOW);
        if (level > 0) {
            Component text = leveledUp()
                    ? Component.translatable("arcadia_dungeon.result.level_up", result.levelBefore(), result.levelAfter())
                    : Component.translatable("arcadia_dungeon.result.level", result.levelAfter());
            int tw = font.width(text) + 8;
            float pop = leveledUp() ? Anim.easeOutBack(level) : Anim.easeOut(level);
            g.pose().pushPose();
            g.pose().translate(x + w - 5 - tw / 2f, y + 8, 100);
            g.pose().scale(pop, pop, 1);
            int c = leveledUp() ? Theme.HEAL : Theme.TEXT_DIM;
            g.fill(-tw / 2, -6, tw - tw / 2, 6, Theme.alpha(Theme.INK, 0.9f));
            g.renderOutline(-tw / 2, -6, tw, 12, Theme.alpha(c, 0.8f));
            g.drawString(font, text, -tw / 2 + 4, -4, c, false);
            g.pose().popPose();
        }
        return y + 34;
    }

    private void renderItems(GuiGraphics g, int x, int y, int w) {
        int start = XP_AT + xpDuration + 150;
        if (elapsed() < start) {
            return;
        }
        Component label = Component.translatable("arcadia_dungeon.result.items");
        g.drawString(font, label, x, y + 5, Theme.TEXT_DIM, false);
        int itemX = x + font.width(label) + 6;
        for (int i = 0; i < items.size(); i++) {
            if (itemX + 16 > x + w || elapsed() < start + (long) i * ITEM_STEP) {
                break;
            }
            ItemStack stack = items.get(i);
            g.fill(itemX - 1, y - 1, itemX + 17, y + 17, Theme.alpha(Theme.INK, 0.6f));
            g.renderOutline(itemX - 1, y - 1, 18, 18, Theme.COPPER_FAINT);
            g.renderItem(stack, itemX, y);
            g.renderItemDecorations(font, stack, itemX, y);
            itemX += 20;
        }
    }

    private int lootColumns() {
        return Math.max(1, (panelW - PAD * 2) / (GearUi.CELL + 3));
    }

    private int lootHeight() {
        int rows = (loot.size() + lootColumns() - 1) / lootColumns();
        return 4 + Math.min(2, rows) * (GearUi.CELL + 3);
    }

    private long lootStart() {
        return XP_AT + xpDuration + 150 + (long) ITEM_STEP * items.size() + 200;
    }

    /** Butin d'équipement : chaque pièce apparaît à son tour, avec un éclat à la couleur de sa rareté. */
    private GearPiece renderLoot(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY) {
        long start = lootStart();
        if (elapsed() < start - 150) {
            return null;
        }
        g.drawString(font, Component.translatable("arcadia_dungeon.result.loot", loot.size()), x, y, Theme.WARM, false);
        int columns = lootColumns();
        int step = GearUi.CELL + 3;
        GearPiece hovered = null;
        for (int i = 0; i < loot.size() && i < columns * 2; i++) {
            float t = Anim.clamp((elapsed() - start - (long) i * LOOT_STEP) / (float) Theme.SLOW);
            if (t <= 0) {
                break;
            }
            GearPiece piece = loot.get(i);
            int cx = x + (i % columns) * step;
            int cy = y + 12 + (i / columns) * step;
            boolean over = mouseX >= cx && mouseX < cx + GearUi.CELL && mouseY >= cy && mouseY < cy + GearUi.CELL;
            hovered = over ? piece : hovered;
            if (t < 1) {
                // Éclat d'apparition : un carré de lumière qui s'ouvre et s'efface.
                int r = Math.round(4 + 10 * t);
                int c = Theme.alpha(piece.rarity().color(), 0.5f * (1 - t));
                g.fill(cx + GearUi.CELL / 2 - r, cy + GearUi.CELL / 2 - r, cx + GearUi.CELL / 2 + r,
                        cy + GearUi.CELL / 2 + r, c);
            }
            GearUi.cell(g, piece, cx, cy, GearUi.CELL, over, false, false, Anim.easeOutBack(t));
        }
        return hovered;
    }

    private void lootCard(GuiGraphics g, GearPiece piece, int mouseX, int mouseY) {
        GearState gear = ClientState.INSTANCE.gear();
        GearPiece worn = gear == null ? null : gear.worn(piece.slot());
        String classId = gear == null ? "" : gear.classId();
        int cw = Math.min(180, width - 8);
        int ch = GearUi.cardHeight(font, piece, worn, classId, cw);
        int cx = mouseX + 12 + cw > width - 4 ? Math.max(4, mouseX - cw - 8) : mouseX + 12;
        int cy = Math.max(4, Math.min(mouseY - ch / 2, height - ch - 4));
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        GearUi.card(g, font, piece, worn, classId, cx, cy, cw, 1);
        g.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        // Un clic hors des boutons achève l'animation.
        long skip = lootStart() + (long) LOOT_STEP * loot.size() + 400;
        if (elapsed() < skip) {
            openedAt = Anim.now() - skip;
            soundOpen = true;
            lastXpTick = 8;
            return true;
        }
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
