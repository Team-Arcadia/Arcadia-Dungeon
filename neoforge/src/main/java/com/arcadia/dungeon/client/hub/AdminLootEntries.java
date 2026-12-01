package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.client.ui.UiSounds;
import com.arcadia.dungeon.core.gear.ChestStyle;
import com.arcadia.dungeon.core.gear.ChestTable;
import com.arcadia.dungeon.core.gear.GearSlot;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.net.LootAdminState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Onglet Entrées de l'écran Butin : liste des entrées de la table (ajouter, retirer), fiche de l'entrée choisie :
 * genre (objet, pièce, emplacement), cible (objet cherché par son nom ou pris en main, modèle de pièce, emplacement),
 * poids, quantité, raretés des pièces, conditions (profondeur de salle, joueurs, allures du coffre).
 */
public final class AdminLootEntries {

    private static final int LIST_W = 124;
    private static final int RESULT_ROW = 17;
    private static final int RESULTS = 4;

    private final AdminLootView view;
    private final AdminList list = new AdminList();
    private final List<ResourceLocation> results = new ArrayList<>();
    private String query = "";
    private String searched;
    private int selected;
    private int resultsX;
    private int resultsY;
    private int resultsW;
    private int x;
    private int y;
    private int w;
    private int h;

    AdminLootEntries(AdminLootView view) {
        this.view = view;
    }

    /** Autre table : première entrée choisie, recherche vidée. */
    void reset() {
        selected = 0;
        query = "";
        searched = null;
    }

    private AdminLootDraft.Entry entry() {
        List<AdminLootDraft.Entry> entries = view.draft().entries;
        if (entries.isEmpty()) {
            return null;
        }
        selected = Math.max(0, Math.min(selected, entries.size() - 1));
        return entries.get(selected);
    }

    /** Ajoute une entrée (bouton, auto-test). */
    public void add() {
        List<AdminLootDraft.Entry> entries = view.draft().entries;
        if (entries.size() < ChestTable.MAX_ENTRIES) {
            AdminLootDraft.Entry fresh = new AdminLootDraft.Entry();
            entries.add(fresh);
            selected = entries.size() - 1;
            AdminLootDraft d = view.draft();
            if ("0".equals(d.rollsMax.strip())) {
                // Une table sans tirage ne donnerait jamais ses entrées.
                d.rollsMin = "1";
                d.rollsMax = "1";
            }
        }
        view.relayout();
    }

    /** Cible de l'entrée choisie (auto-test, recherche, objet en main). */
    public void target(ChestTable.Kind kind, String target) {
        AdminLootDraft.Entry e = entry();
        if (e != null) {
            e.kind = kind;
            e.target = target;
        }
        view.relayout();
    }

    void init(int x, int y, int w, int h) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        AdminLootDraft d = view.draft();
        List<AdminList.Row> rows = new ArrayList<>();
        for (AdminLootDraft.Entry e : d.entries) {
            rows.add(new AdminList.Row(Component.literal(describe(e)), Component.translatable("arcadia_dungeon.admin.loot.weight_tag", e.weight.strip()),
                    e.kind == ChestTable.Kind.ITEM ? Theme.COPPER : Theme.WARM));
        }
        list.set(rows);
        AdminLootDraft.Entry e = entry();
        list.select(e == null ? -1 : selected);
        int by = y + h - Theme.BUTTON;
        int half = (LIST_W - 3) / 2;
        view.page().screen().add(new UiButton(x, by, half, Theme.BUTTON,
                Component.translatable("arcadia_dungeon.admin.loot.entry.add"), this::add).accent(Theme.HEAL)
                .enabled(d.entries.size() < ChestTable.MAX_ENTRIES));
        view.page().screen().add(new UiButton(x + half + 3, by, half, Theme.BUTTON,
                Component.translatable("arcadia_dungeon.admin.loot.entry.remove"), () -> {
            if (entry() != null) {
                d.entries.remove(selected);
                selected = Math.max(0, selected - 1);
            }
            view.relayout();
        }).accent(Theme.DANGER).enabled(e != null));
        if (e != null) {
            sheet(e, x + LIST_W + 8, y, w - LIST_W - 8);
        }
    }

    private static String describe(AdminLootDraft.Entry e) {
        String target = AdminLootView.shortId(e.target);
        String count = e.countMin.equals(e.countMax) ? e.countMin : e.countMin + "-" + e.countMax;
        return switch (e.kind) {
            case SLOT -> "[" + target + "] ×" + count;
            case GEAR -> "<" + target + "> ×" + count;
            default -> target + " ×" + count;
        };
    }

    /** Fiche de l'entrée choisie. */
    private void sheet(AdminLootDraft.Entry e, int cx, int cy, int cw) {
        int bx = cx;
        for (ChestTable.Kind kind : ChestTable.Kind.values()) {
            Component label = Component.translatable("arcadia_dungeon.admin.loot.kind." + kind.id());
            int bw = view.page().font().width(label) + 14;
            view.page().screen().add(new UiButton(bx, cy, bw, Theme.BUTTON, label, () -> {
                if (e.kind != kind) {
                    target(kind, defaultTarget(kind));
                }
            }).selected(e.kind == kind).accent(Theme.WARM));
            bx += bw + 3;
        }
        cy += AdminLootView.LINE;
        int lw = 64;
        switch (e.kind) {
            case ITEM -> {
                view.addLabel(Component.translatable("arcadia_dungeon.admin.loot.search"), cx, cy, lw, Theme.TEXT_DIM);
                view.box(cx + lw, cy, Math.max(60, cw - lw - 70), query, 40,
                        Component.translatable("arcadia_dungeon.admin.loot.search_hint"), value -> query = value);
                view.button(cx + cw - 64, cy, "arcadia_dungeon.admin.loot.held", this::takeHeld, Theme.COPPER);
                cy += AdminLootView.LINE;
                search();
                resultsX = cx + lw;
                resultsY = cy;
                resultsW = cw - lw;
                cy += RESULT_ROW * RESULTS + 4;
            }
            case GEAR -> {
                List<LootAdminState.GearRef> gear = gear();
                int index = indexOf(gear, e.target);
                view.addLabel(Component.translatable("arcadia_dungeon.admin.loot.piece"), cx, cy, lw, Theme.TEXT_DIM);
                Component name = gearName(e.target);
                view.page().screen().add(new UiButton(cx + lw, cy, Math.min(180, cw - lw), Theme.BUTTON, name, () -> {
                    if (!gear.isEmpty()) {
                        target(ChestTable.Kind.GEAR, gear.get((index + 1) % gear.size()).id());
                    }
                }).tooltipText(Component.translatable("arcadia_dungeon.admin.cheat.next_gear")));
                cy += AdminLootView.LINE;
            }
            case SLOT -> {
                view.addLabel(Component.translatable("arcadia_dungeon.admin.loot.slot"), cx, cy, lw, Theme.TEXT_DIM);
                int sx = cx + lw;
                for (GearSlot slot : GearSlot.values()) {
                    Component label = Component.translatable("arcadia_dungeon.gear.slot." + slot.id());
                    int bw = view.page().font().width(label) + 12;
                    view.page().screen().add(new UiButton(sx, cy, bw, Theme.BUTTON, label,
                            () -> target(ChestTable.Kind.SLOT, slot.id())).selected(slot.id().equals(e.target))
                            .accent(Theme.WARM));
                    sx += bw + 3;
                }
                cy += AdminLootView.LINE;
            }
        }
        view.addLabel(Component.translatable("arcadia_dungeon.admin.loot.weight"), cx, cy, lw, Theme.TEXT_DIM);
        view.box(cx + lw, cy, 40, e.weight, 7, Component.literal("1"), value -> e.weight = value);
        view.addLabel(Component.translatable("arcadia_dungeon.admin.loot.count"), cx + lw + 48, cy, 60,
                Theme.TEXT_DIM);
        view.box(cx + lw + 110, cy, 30, e.countMin, 2, Component.literal("1"), value -> e.countMin = value);
        view.box(cx + lw + 144, cy, 30, e.countMax, 2, Component.literal("1"), value -> e.countMax = value);
        cy += AdminLootView.LINE;
        if (e.kind != ChestTable.Kind.ITEM) {
            view.addLabel(Component.translatable("arcadia_dungeon.admin.loot.rarity_bounds"), cx, cy, lw,
                    Theme.TEXT_DIM);
            rarityButton(cx + lw, cy, e.rarityMin, value -> {
                e.rarityMin = value;
                e.rarityMax = Math.max(e.rarityMax, value);
            });
            rarityButton(cx + lw + 86, cy, e.rarityMax, value -> {
                e.rarityMax = value;
                e.rarityMin = Math.min(e.rarityMin, value);
            });
            cy += AdminLootView.LINE;
        }
        view.addLabel(Component.translatable("arcadia_dungeon.admin.loot.depth"), cx, cy, lw, Theme.TEXT_DIM);
        view.box(cx + lw, cy, 30, e.depthMin, 2, Component.literal("0"), value -> e.depthMin = value);
        view.box(cx + lw + 34, cy, 30, e.depthMax, 2, Component.literal("64"), value -> e.depthMax = value);
        view.addLabel(Component.translatable("arcadia_dungeon.admin.loot.players"), cx + lw + 74, cy, 60,
                Theme.TEXT_DIM);
        view.box(cx + lw + 136, cy, 30, e.playersMin, 2, Component.literal("1"), value -> e.playersMin = value);
        view.box(cx + lw + 170, cy, 30, e.playersMax, 2, Component.literal("16"), value -> e.playersMax = value);
        cy += AdminLootView.LINE;
        view.addLabel(Component.translatable("arcadia_dungeon.admin.loot.styles"), cx, cy, lw, Theme.TEXT_DIM);
        int sx = cx + lw;
        for (ChestStyle style : ChestStyle.values()) {
            int bit = 1 << style.ordinal();
            Component label = Component.translatable("arcadia_dungeon.admin.loot.style." + style.id());
            int bw = view.page().font().width(label) + 10;
            view.page().screen().add(new UiButton(sx, cy, bw, Theme.BUTTON, label, () -> {
                e.styles ^= bit;
                view.relayout();
            }).selected((e.styles & bit) != 0).accent(0xFF000000 | style.color())
                    .tooltipText(Component.translatable("arcadia_dungeon.admin.loot.styles.tip")));
            sx += bw + 2;
        }
    }

    private void rarityButton(int bx, int by, int value, java.util.function.IntConsumer set) {
        Rarity rarity = Rarity.byOrdinal(value);
        Component label = Component.translatable("arcadia_dungeon.gear.rarity." + rarity.id());
        view.page().screen().add(new UiButton(bx, by, 82, Theme.BUTTON, label, () -> {
            set.accept((value + 1) % Rarity.values().length);
            view.relayout();
        }).accent(0xFF000000 | rarity.color()).tooltipText(Component.translatable("arcadia_dungeon.admin.loot.next")));
    }

    private List<LootAdminState.GearRef> gear() {
        LootAdminState state = view.state();
        return state == null ? List.of() : state.gear();
    }

    private static int indexOf(List<LootAdminState.GearRef> gear, String id) {
        for (int i = 0; i < gear.size(); i++) {
            if (gear.get(i).id().equals(id)) {
                return i;
            }
        }
        return -1;
    }

    private String defaultTarget(ChestTable.Kind kind) {
        return switch (kind) {
            case GEAR -> gear().isEmpty() ? "arcadia_dungeon:focus_ring" : gear().get(0).id();
            case SLOT -> GearSlot.RING.id();
            default -> "minecraft:bread";
        };
    }

    static Component gearName(String id) {
        return Component.translatableWithFallback("arcadia_dungeon.gear." + AdminLootView.shortId(id), id);
    }

    /** Prend l'objet tenu en main comme cible (bouton « En main »). */
    public void takeHeld() {
        var player = Minecraft.getInstance().player;
        ItemStack held = player == null ? ItemStack.EMPTY : player.getMainHandItem();
        if (held.isEmpty()) {
            UiSounds.click(0.6f);
            return;
        }
        target(ChestTable.Kind.ITEM, BuiltInRegistries.ITEM.getKey(held.getItem()).toString());
    }

    /** Objets dont l'identifiant ou le nom contient la recherche (4 au plus). */
    private void search() {
        String q = query.strip().toLowerCase(Locale.ROOT);
        if (q.equals(searched)) {
            return;
        }
        searched = q;
        results.clear();
        if (q.isEmpty()) {
            return;
        }
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item == Items.AIR) {
                continue;
            }
            if (id.toString().contains(q) || item.getDescription().getString().toLowerCase(Locale.ROOT).contains(q)) {
                results.add(id);
                if (results.size() >= RESULTS) {
                    break;
                }
            }
        }
    }

    /** Premier résultat de la recherche (auto-test). */
    public void search(String text) {
        query = text;
        searched = null;
        search();
        if (!results.isEmpty()) {
            target(ChestTable.Kind.ITEM, results.get(0).toString());
        }
    }

    void render(GuiGraphics g, int mouseX, int mouseY) {
        Font font = view.page().font();
        list.render(g, font, x, y, LIST_W - 4, h - Theme.BUTTON - 4, mouseX, mouseY);
        AdminLootDraft.Entry e = entry();
        if (e == null) {
            Draw.line(g, font, Component.translatable("arcadia_dungeon.admin.loot.no_entry"), x + LIST_W + 8, y + 30,
                    w - LIST_W - 8, Theme.TEXT_DIM);
            return;
        }
        if (e.kind == ChestTable.Kind.ITEM) {
            search();
            int rx = resultsX;
            int ry = resultsY;
            ResourceLocation current = ResourceLocation.tryParse(e.target);
            // Cible actuelle à droite de la recherche.
            Item item = current == null ? Items.AIR : BuiltInRegistries.ITEM.get(current);
            for (int i = 0; i < results.size(); i++) {
                ResourceLocation id = results.get(i);
                int top = ry + i * RESULT_ROW;
                boolean hover = mouseX >= rx && mouseX < rx + resultsW && mouseY >= top && mouseY < top + RESULT_ROW;
                boolean chosen = id.equals(current);
                if (chosen || hover) {
                    g.fill(rx, top, rx + resultsW, top + RESULT_ROW - 1, Theme.alpha(chosen ? Theme.WARM
                            : Theme.GLASS_HI, chosen ? 0.2f : 0.9f));
                }
                g.renderItem(new ItemStack(BuiltInRegistries.ITEM.get(id)), rx + 1, top);
                Draw.line(g, font, Component.literal(id.toString()), rx + 20, top + 4, resultsW - 22,
                        chosen ? Theme.WARM : Theme.TEXT_DIM);
            }
            if (results.isEmpty()) {
                if (item != Items.AIR) {
                    g.renderItem(new ItemStack(item), rx + 1, ry);
                }
                Draw.line(g, font, Component.literal(e.target), rx + 20, ry + 4, resultsW - 22,
                        item == Items.AIR ? Theme.DANGER : Theme.WARM);
            }
        }
    }

    boolean mouseClicked(double mouseX, double mouseY) {
        int index = list.click(mouseX, mouseY);
        if (index >= 0) {
            selected = index;
            query = "";
            searched = null;
            view.relayout();
            return true;
        }
        AdminLootDraft.Entry e = entry();
        if (e != null && e.kind == ChestTable.Kind.ITEM && mouseX >= resultsX && mouseX < resultsX + resultsW
                && mouseY >= resultsY) {
            int row = (int) ((mouseY - resultsY) / RESULT_ROW);
            if (row >= 0 && row < results.size()) {
                UiSounds.click(1.2f);
                target(ChestTable.Kind.ITEM, results.get(row).toString());
                return true;
            }
        }
        return false;
    }

    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return list.scroll(mouseX, mouseY, amount);
    }

    public int selected() {
        return selected;
    }
}
