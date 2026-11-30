package com.arcadia.dungeon.client.shop;

import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.gear.GearText;
import com.arcadia.dungeon.client.gear.GearUi;
import com.arcadia.dungeon.client.ui.Anim;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.Tooltip;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.client.ui.UiSounds;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.net.GearAction;
import com.arcadia.dungeon.net.GearState;
import com.arcadia.dungeon.net.ShopAction;
import com.arcadia.dungeon.net.ShopState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Écran du marchand (ouvert par le personnage) : vitrine à gauche (la pièce exacte que l'achat donne, son prix), sac au
 * milieu (prix de rachat), fiche de la pièce choisie à droite, comparée à la pièce portée, avec Acheter ou Vendre.
 * Le serveur juge tout ; l'écran n'envoie que des demandes et se refait à chaque état reçu.
 */
public final class MerchantScreen extends Screen {

    private static final int PAD = 6;
    private static final int GAP = 3;
    private static final int HEADER = 22;
    private static final int ROW = GearUi.CELL + 4;
    private static final int POLL_TICKS = 20;
    private static final Comparator<GearPiece> ORDER = Comparator.comparing((GearPiece piece) -> !piece.fresh())
            .thenComparing(piece -> -piece.rarity().ordinal())
            .thenComparing(piece -> -piece.itemLevel())
            .thenComparing(GearPiece::id);

    private final Tooltip tooltip = new Tooltip();
    private final List<GearPiece> bag = new ArrayList<>();
    private ShopState shownShop;
    private GearState shownGear;
    /** Offre choisie (-1 : aucune) ou pièce du sac choisie (0 : aucune) ; l'une exclut l'autre. */
    private int offer = -1;
    private int piece;
    private long openedAt;
    private long boughtAt = -10_000;
    private int age;
    private int shownBalance = -1;
    private int balanceFrom;
    private long balanceAt;
    // Mise en page (refaite à chaque init).
    private int margin;
    private int top;
    private int listX;
    private int listW;
    private int bagX;
    private int bagW;
    private int detailX;
    private int detailW;
    private int bottom;
    private int columns;

    public MerchantScreen() {
        super(Component.translatable("arcadia_dungeon.shop.title"));
    }

    private static ShopState shop() {
        return ClientState.INSTANCE.shop();
    }

    private static GearState gear() {
        return ClientState.INSTANCE.gear();
    }

    @Override
    protected void init() {
        if (openedAt == 0) {
            openedAt = Anim.now();
            send(ShopAction.request());
            send(GearAction.of(GearAction.REQUEST));
        }
        shownShop = shop();
        shownGear = gear();
        margin = Math.max(6, Math.min(16, width / 60));
        top = margin + HEADER + 8;
        bottom = height - margin - 14;
        int inner = width - margin * 2;
        detailW = Math.max(150, Math.min(200, inner * 32 / 100));
        listW = Math.max(150, Math.min(230, inner * 34 / 100));
        listX = margin;
        bagX = listX + listW + PAD * 2;
        detailX = width - margin - detailW;
        bagW = detailX - PAD * 2 - bagX;
        columns = Math.max(1, (bagW - 4) / (GearUi.CELL + GAP));
        sortBag();
        ShopState shop = shownShop;
        GearState gear = shownGear;
        if (shop == null || gear == null) {
            return;
        }
        ShopState.Offer chosen = offer(shop, offer);
        GearPiece owned = gear.piece(piece);
        if (chosen == null) {
            offer = -1;
        }
        if (owned == null) {
            piece = 0;
        }
        GearPiece shown = chosen != null ? chosen.piece() : owned;
        if (shown == null) {
            return;
        }
        int cardH = GearUi.cardHeight(font, shown, gear.worn(shown.slot()), gear.classId(), detailW);
        int by = Math.min(bottom - Theme.BUTTON - 12, top + 16 + cardH + PAD);
        if (chosen != null) {
            boolean affordable = shop.balance() >= chosen.price();
            addRenderableWidget(new UiButton(detailX, by, detailW, Theme.BUTTON,
                    Component.translatable("arcadia_dungeon.shop.buy", chosen.price()), () -> {
                send(new ShopAction(ShopAction.BUY, chosen.index(), shop.stamp()));
                boughtAt = Anim.now();
                UiSounds.click(1.2f);
            }).style(UiButton.Style.PRIMARY).accent(GearText.color(chosen.piece()))
                    .enabled(shop.trading() && affordable)
                    .tooltipText(affordable ? null : Component.translatable("arcadia_dungeon.shop.answer.funds")));
        } else {
            boolean worn = gear.isWorn(owned.id());
            int price = shop.sellPrice(owned.id());
            addRenderableWidget(new UiButton(detailX, by, detailW, Theme.BUTTON,
                    Component.translatable("arcadia_dungeon.shop.sell", Math.max(0, price)), () -> {
                send(new ShopAction(ShopAction.SELL, owned.id(), shop.stamp()));
                piece = 0;
                UiSounds.click(0.9f);
            }).accent(Theme.WARM).enabled(shop.trading() && !worn && price >= 0)
                    .tooltipText(worn ? Component.translatable("arcadia_dungeon.shop.answer.worn") : null));
        }
    }

    private void sortBag() {
        bag.clear();
        if (shownGear != null) {
            bag.addAll(shownGear.pieces());
            bag.sort(ORDER);
        }
    }

    private static ShopState.Offer offer(ShopState shop, int index) {
        if (shop == null) {
            return null;
        }
        for (ShopState.Offer entry : shop.offers()) {
            if (entry.index() == index) {
                return entry;
            }
        }
        return null;
    }

    /** Nouvel état reçu (boutique ou équipement) : les widgets sont refaits s'il a changé. */
    public void refresh() {
        if (!Objects.equals(shownShop, shop()) || !Objects.equals(shownGear, gear())) {
            rebuildWidgets();
        }
    }

    /** Choisit une offre (auto-test). */
    public void selectOffer(int index) {
        offer = index;
        piece = 0;
        rebuildWidgets();
    }

    /** Choisit une pièce du sac (auto-test). */
    public void selectPiece(int id) {
        piece = id;
        offer = -1;
        rebuildWidgets();
    }

    @Override
    public void tick() {
        age++;
        if (age % POLL_TICKS == 0) {
            // Distance au marchand et partie : le serveur dit si l'on peut encore commercer.
            send(ShopAction.request());
        }
    }

    // ---------------------------------------------------------------- rendu

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float open = Anim.easeOut(Anim.progress(openedAt, Theme.SLOW));
        Draw.backdrop(g, width, height, 0.72f + 0.2f * open);
        ShopState shop = shownShop;
        GearState gear = shownGear;
        renderHeader(g, shop);
        if (shop == null || gear == null) {
            Draw.centered(g, font, Component.translatable("arcadia_dungeon.hub.loading"), width / 2, height / 2 - 4,
                    width, Theme.TEXT_DIM);
            super.render(g, mouseX, mouseY, partialTick);
            return;
        }
        GearPiece hovered = renderOffers(g, shop, gear, mouseX, mouseY);
        GearPiece bagHover = renderBag(g, shop, gear, mouseX, mouseY);
        renderDetail(g, shop, gear);
        super.render(g, mouseX, mouseY, partialTick);
        if (!shop.trading()) {
            Draw.line(g, font, Component.translatable("arcadia_dungeon.shop.closed"), detailX, bottom - 9, detailW,
                    Theme.DANGER);
        }
        float veil = 1 - open;
        if (veil > 0.01f) {
            g.fill(0, top, width, bottom, Theme.alpha(Theme.INK, veil * 0.85f));
        }
        Draw.line(g, font, Component.translatable("arcadia_dungeon.shop.hint"), margin, height - margin - 8,
                width - margin * 2, Theme.TEXT_FAINT);
        GearPiece floating = bagHover != null ? bagHover : hovered;
        if (floating != null) {
            floatingCard(g, gear, floating, mouseX, mouseY);
        }
        for (GuiEventListener child : children()) {
            tooltip.offerWidget(child, mouseX, mouseY);
        }
        tooltip.render(g, font, mouseX, mouseY, width, height);
    }

    private void renderHeader(GuiGraphics g, ShopState shop) {
        int y = margin;
        Draw.emblem(g, null, margin, y + 5, 1, Theme.COPPER);
        g.drawString(font, title, margin + Draw.EMBLEM + 6, y + 8, Theme.WARM, true);
        if (shop != null) {
            int balance = animatedBalance(shop.balance());
            Component text = Component.translatable("arcadia_dungeon.shop.balance", balance);
            int right = width - margin;
            int tw = font.width(text);
            float flash = 1 - Anim.easeOut(Anim.progress(balanceAt, 600));
            int color = Theme.mix(Theme.WARM, 0xFFFFFFFF, flash * 0.6f);
            Draw.glass(g, right - tw - 26, y + 2, tw + 26, HEADER - 4);
            cog(g, right - tw - 14, y + 2 + (HEADER - 4) / 2, Theme.alpha(Theme.COPPER, 0.9f + 0.1f * flash));
            g.drawString(font, text, right - tw - 5, y + 8, color, true);
        }
        Draw.hairline(g, margin, y + HEADER + 1, width - margin * 2, Theme.COPPER_DIM);
    }

    /** Petit rouage : losange plein et dents, rien d'importé. */
    private static void cog(GuiGraphics g, int cx, int cy, int color) {
        Draw.diamond(g, cx, cy, 4, color, true);
        g.fill(cx - 1, cy - 6, cx + 1, cy + 6, color);
        g.fill(cx - 6, cy - 1, cx + 6, cy + 1, color);
        g.fill(cx - 1, cy - 1, cx + 1, cy + 1, Theme.INK);
    }

    /** Le solde compte jusqu'à sa nouvelle valeur en 400 ms. */
    private int animatedBalance(int target) {
        if (shownBalance < 0) {
            shownBalance = target;
            balanceFrom = target;
        }
        if (target != shownBalance) {
            balanceFrom = shownBalance;
            shownBalance = target;
            balanceAt = Anim.now();
        }
        float t = Anim.easeOut(Anim.progress(balanceAt, 400));
        return Math.round(balanceFrom + (shownBalance - balanceFrom) * t);
    }

    private GearPiece renderOffers(GuiGraphics g, ShopState shop, GearState gear, int mx, int my) {
        g.drawString(font, Component.translatable("arcadia_dungeon.shop.offers"), listX, top + 2, Theme.WARM, false);
        Draw.hairline(g, listX, top + 13, listW, Theme.COPPER_DIM);
        if (shop.offers().isEmpty()) {
            Draw.wrapped(g, font, Component.translatable("arcadia_dungeon.shop.no_offer"), listX + 4, top + 22,
                    listW - 8, Theme.TEXT_DIM, bottom);
            return null;
        }
        GearPiece hovered = null;
        long since = Anim.now() - openedAt;
        int y = top + 17;
        for (int i = 0; i < shop.offers().size() && y + ROW <= bottom; i++) {
            ShopState.Offer entry = shop.offers().get(i);
            boolean over = inside(mx, my, listX, y, listW, ROW - 2);
            boolean chosen = entry.index() == offer;
            float in = Anim.easeOut(Anim.clamp((since - i * 40L) / (float) Theme.NORMAL));
            int slide = Math.round((1 - in) * 12);
            int color = GearText.color(entry.piece());
            g.fill(listX + slide, y, listX + listW, y + ROW - 2, Theme.alpha(chosen ? color : Theme.INK_2,
                    chosen ? 0.16f : over ? 0.75f : 0.55f));
            if (chosen) {
                g.fill(listX + slide, y, listX + slide + 2, y + ROW - 2, color);
            }
            GearUi.cell(g, entry.piece(), listX + slide + 3, y + 1, GearUi.CELL, over, chosen, false, in);
            int tx = listX + slide + GearUi.CELL + 8;
            int tw = listW - GearUi.CELL - 12 - 40;
            Draw.line(g, font, GearText.name(entry.piece()), tx, y + 3, tw, color);
            Draw.line(g, font, Component.translatable("arcadia_dungeon.shop.line", GearText.rarity(entry.piece().rarity()),
                    entry.piece().itemLevel()), tx, y + 13, tw, Theme.TEXT_DIM);
            boolean affordable = shop.balance() >= entry.price();
            Draw.right(g, font, Component.literal(Integer.toString(entry.price())), listX + listW - 14, y + 8,
                    affordable ? Theme.WARM : Theme.DANGER);
            cog(g, listX + listW - 7, y + 12, Theme.alpha(Theme.COPPER, affordable ? 0.9f : 0.4f));
            if (over) {
                hovered = entry.piece();
            }
            y += ROW;
        }
        float bought = 1 - Anim.easeOut(Anim.progress(boughtAt, 500));
        if (bought > 0.01f) {
            g.fill(listX, top + 15, listX + listW, top + 16, Theme.alpha(Theme.WARM, bought));
        }
        return hovered;
    }

    private GearPiece renderBag(GuiGraphics g, ShopState shop, GearState gear, int mx, int my) {
        g.drawString(font, Component.translatable("arcadia_dungeon.shop.bag", gear.pieces().size(), gear.capacity()),
                bagX, top + 2, Theme.WARM, false);
        Draw.hairline(g, bagX, top + 13, bagW, Theme.COPPER_DIM);
        if (bag.isEmpty()) {
            Draw.wrapped(g, font, Component.translatable("arcadia_dungeon.hub.gear.empty_bag"), bagX + 4, top + 22,
                    bagW - 8, Theme.TEXT_DIM, bottom);
            return null;
        }
        int step = GearUi.CELL + GAP;
        long since = Anim.now() - openedAt;
        GearPiece hovered = null;
        for (int i = 0; i < bag.size(); i++) {
            int cx = bagX + 2 + (i % columns) * step;
            int cy = top + 18 + (i / columns) * step;
            if (cy + GearUi.CELL > bottom) {
                break;
            }
            GearPiece entry = bag.get(i);
            boolean over = inside(mx, my, cx, cy, GearUi.CELL, GearUi.CELL);
            float pop = Anim.easeOutBack(Anim.clamp((since - i * 14L) / (float) Theme.NORMAL));
            if (pop > 0.02f) {
                GearUi.cell(g, entry, cx, cy, GearUi.CELL, over, entry.id() == piece, gear.isWorn(entry.id()), pop);
            }
            if (over) {
                hovered = entry;
                int price = shop.sellPrice(entry.id());
                tooltip.offer(entry, Component.translatable("arcadia_dungeon.shop.sell_price", Math.max(0, price)));
            }
        }
        return hovered;
    }

    private void renderDetail(GuiGraphics g, ShopState shop, GearState gear) {
        g.drawString(font, Component.translatable("arcadia_dungeon.hub.gear.detail"), detailX, top + 2, Theme.WARM,
                false);
        Draw.hairline(g, detailX, top + 13, detailW, Theme.COPPER_DIM);
        ShopState.Offer chosen = offer(shop, offer);
        GearPiece shown = chosen != null ? chosen.piece() : gear.piece(piece);
        if (shown == null) {
            Draw.glass(g, detailX, top + 16, detailW, 52);
            Draw.wrapped(g, font, Component.translatable("arcadia_dungeon.shop.pick"), detailX + PAD, top + 23,
                    detailW - PAD * 2, Theme.TEXT_DIM, top + 66);
            return;
        }
        GearUi.card(g, font, shown, gear.worn(shown.slot()), gear.classId(), detailX, top + 16, detailW, 1);
    }

    private void floatingCard(GuiGraphics g, GearState gear, GearPiece shown, int mx, int my) {
        if ((offer >= 0 && offer(shownShop, offer) != null && offer(shownShop, offer).piece() == shown)
                || shown.id() == piece && piece != 0) {
            return;
        }
        int cw = Math.min(180, width - 8);
        int ch = GearUi.cardHeight(font, shown, gear.worn(shown.slot()), gear.classId(), cw);
        int cx = mx + 12;
        int cy = my + 8;
        if (cx + cw > width - 4) {
            cx = Math.max(4, mx - cw - 8);
        }
        if (cy + ch > height - 4) {
            cy = Math.max(4, height - ch - 4);
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        GearUi.card(g, font, shown, gear.worn(shown.slot()), gear.classId(), cx, cy, cw, 1);
        g.pose().popPose();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}

    // ---------------------------------------------------------------- souris

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) {
            return true;
        }
        ShopState shop = shownShop;
        if (button != 0 || shop == null || shownGear == null) {
            return false;
        }
        int y = top + 17;
        for (ShopState.Offer entry : shop.offers()) {
            if (y + ROW > bottom) {
                break;
            }
            if (inside(mx, my, listX, y, listW, ROW - 2)) {
                UiSounds.click(1.05f);
                selectOffer(entry.index());
                return true;
            }
            y += ROW;
        }
        int step = GearUi.CELL + GAP;
        for (int i = 0; i < bag.size(); i++) {
            int cx = bagX + 2 + (i % columns) * step;
            int cy = top + 18 + (i / columns) * step;
            if (inside(mx, my, cx, cy, GearUi.CELL, GearUi.CELL)) {
                UiSounds.click(0.95f);
                selectPiece(bag.get(i).id());
                return true;
            }
        }
        return false;
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static void send(CustomPacketPayload payload) {
        PacketDistributor.sendToServer(payload);
    }
}
