package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.core.gear.ChestStyle;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.net.LootAdminAction;
import com.arcadia.dungeon.net.LootAdminState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * Onglet Simulateur de l'écran Butin : allure du coffre, profondeur de sa salle, joueurs, donjon (pièces de sa source
 * {@code chest} si la table les demande), nombre d'ouvertures ; « Ouvrir N fois » envoie le brouillon (enregistré ou
 * non) au serveur, qui tire et renvoie la distribution : pièces par rareté, objets les plus fréquents, rouages
 * (minimum, moyenne, maximum), expérience moyenne, coffres vides. Les objets du marqueur ne sont pas simulés.
 */
public final class AdminLootSim {

    private static final int BAR_ROW = 13;
    private static final int OBJECT_ROW = 17;

    private final AdminLootView view;
    private int style = ChestStyle.EPIC.ordinal();
    private String depth = "3";
    private String players = "1";
    private String count = "100";
    private int dungeon;
    private int x;
    private int y;
    private int w;
    private int h;
    private int resultsY;

    AdminLootSim(AdminLootView view) {
        this.view = view;
    }

    private List<String> dungeons() {
        LootAdminState state = view.state();
        List<String> out = new ArrayList<>();
        out.add("");
        if (state != null) {
            out.addAll(state.dungeons());
        }
        return out;
    }

    /** Ouvre le coffre {@code count} fois côté serveur (bouton, auto-test). */
    public void run() {
        List<String> dungeons = dungeons();
        String chosen = dungeons.get(Math.max(0, Math.min(dungeon, dungeons.size() - 1)));
        AdminLootDraft d = view.draft();
        String id = d.id.isBlank() ? "arcadia_dungeon:brouillon" : d.id;
        AdminLootView.send(new LootAdminAction(LootAdminAction.SIMULATE, id, d.json(), chosen, style, number(depth),
                number(players), number(count)));
    }

    /** Donjon simulé par son identifiant (auto-test) ; inconnu : aucun. */
    public void dungeon(String id) {
        dungeon = Math.max(0, dungeons().indexOf(id));
    }

    private static int number(String text) {
        try {
            return Integer.parseInt(text.strip());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    void init(int x, int y, int w, int h) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        int lw = 64;
        int cy = y;
        view.addLabel(Component.translatable("arcadia_dungeon.admin.loot.sim.style"), x, cy, lw, Theme.TEXT_DIM);
        int bx = x + lw;
        for (ChestStyle s : ChestStyle.values()) {
            Component label = Component.translatable("arcadia_dungeon.admin.loot.style." + s.id());
            int bw = view.page().font().width(label) + 10;
            int index = s.ordinal();
            view.page().screen().add(new UiButton(bx, cy, bw, Theme.BUTTON, label, () -> {
                style = index;
                view.relayout();
            }).selected(style == index).accent(0xFF000000 | s.color()));
            bx += bw + 2;
        }
        cy += AdminLootView.LINE;
        view.addLabel(Component.translatable("arcadia_dungeon.admin.loot.depth"), x, cy, lw, Theme.TEXT_DIM);
        view.box(x + lw, cy, 30, depth, 2, Component.literal("0"), value -> depth = value);
        view.addLabel(Component.translatable("arcadia_dungeon.admin.loot.players"), x + lw + 40, cy, 56,
                Theme.TEXT_DIM);
        view.box(x + lw + 98, cy, 30, players, 2, Component.literal("1"), value -> players = value);
        view.addLabel(Component.translatable("arcadia_dungeon.admin.loot.sim.count"), x + lw + 138, cy, 66,
                Theme.TEXT_DIM);
        view.box(x + lw + 206, cy, 36, count, 3, Component.literal("100"), value -> count = value);
        cy += AdminLootView.LINE;
        List<String> dungeons = dungeons();
        dungeon = Math.max(0, Math.min(dungeon, dungeons.size() - 1));
        String current = dungeons.get(dungeon);
        view.addLabel(Component.translatable("arcadia_dungeon.admin.loot.sim.dungeon"), x, cy, lw, Theme.TEXT_DIM);
        view.page().screen().add(new UiButton(x + lw, cy, 120, Theme.BUTTON, current.isEmpty()
                ? Component.translatable("arcadia_dungeon.admin.loot.sim.no_dungeon")
                : Component.literal(AdminLootView.shortId(current)), () -> {
            dungeon = (dungeon + 1) % dungeons.size();
            view.relayout();
        }).tooltipText(Component.translatable("arcadia_dungeon.admin.loot.sim.dungeon.tip")));
        Component open = Component.translatable("arcadia_dungeon.admin.loot.sim.run", count.strip());
        view.page().screen().add(new UiButton(x + lw + 126, cy, view.page().font().width(open) + 20, Theme.BUTTON,
                open, this::run).style(UiButton.Style.PRIMARY).accent(Theme.WARM));
        resultsY = cy + AdminLootView.LINE + 4;
    }

    void render(GuiGraphics g, int mouseX, int mouseY) {
        Font font = view.page().font();
        LootAdminState state = view.state();
        LootAdminState.Simulation sim = state == null ? null : state.simulation();
        int top = resultsY;
        Draw.hairline(g, x, top - 3, w, Theme.COPPER_FAINT);
        if (sim == null) {
            Draw.line(g, font, Component.translatable("arcadia_dungeon.admin.loot.sim.none"), x, top + 6, w,
                    Theme.TEXT_DIM);
            return;
        }
        ChestStyle simStyle = ChestStyle.values()[Math.max(0, Math.min(ChestStyle.values().length - 1, sim.style()))];
        Component title = Component.translatable("arcadia_dungeon.admin.loot.sim.title", sim.opened(),
                AdminLootView.shortId(sim.table()), Component.translatable("arcadia_dungeon.admin.loot.style."
                        + simStyle.id()), sim.depth(), sim.players());
        Draw.line(g, font, title, x, top, w, Theme.WARM);
        top += 13;
        int barW = Math.max(40, w / 2 - 64 - 70);
        int pieces = Math.max(1, sim.pieces());
        for (Rarity rarity : Rarity.values()) {
            int n = sim.rarities().get(rarity.ordinal());
            int ry = top + rarity.ordinal() * BAR_ROW;
            int color = 0xFF000000 | rarity.color();
            Draw.line(g, font, Component.translatable("arcadia_dungeon.gear.rarity." + rarity.id()), x, ry + 2, 62,
                    color);
            g.fill(x + 64, ry + 2, x + 64 + barW, ry + BAR_ROW - 3, Theme.TRACK);
            g.fill(x + 64, ry + 2, x + 64 + (int) ((long) barW * n / pieces), ry + BAR_ROW - 3, color);
            Draw.line(g, font, Component.literal(n + " (" + percent(n, pieces) + ")"), x + 68 + barW, ry + 2, 60,
                    Theme.TEXT_DIM);
        }
        int sy = top + Rarity.values().length * BAR_ROW + 4;
        double avg = sim.opened() == 0 ? 0 : (double) sim.coinsTotal() / sim.opened();
        Draw.line(g, font, Component.translatable("arcadia_dungeon.admin.loot.sim.coins", sim.coinsMin(),
                String.format(java.util.Locale.ROOT, "%.1f", avg), sim.coinsMax()), x, sy, w / 2, Theme.WARM);
        Draw.line(g, font, Component.translatable("arcadia_dungeon.admin.loot.sim.xp",
                String.format(java.util.Locale.ROOT, "%.1f", sim.opened() == 0 ? 0.0
                        : (double) sim.xpTotal() / sim.opened())), x, sy + 11, w / 2, Theme.TEXT_DIM);
        Draw.line(g, font, Component.translatable("arcadia_dungeon.admin.loot.sim.empty", sim.empty(),
                percent(sim.empty(), Math.max(1, sim.opened())), sim.pieces()), x, sy + 22, w / 2, Theme.TEXT_DIM);
        // Objets les plus fréquents, à droite.
        int ox = x + w / 2 + 6;
        int ow = w - w / 2 - 6;
        List<LootAdminState.Count> objects = new ArrayList<>(sim.objects());
        objects.sort((a, b) -> Integer.compare(b.count(), a.count()));
        int rows = Math.max(1, (y + h - top) / OBJECT_ROW);
        for (int i = 0; i < objects.size() && i < rows; i++) {
            LootAdminState.Count c = objects.get(i);
            int oy = top + i * OBJECT_ROW;
            ResourceLocation id = ResourceLocation.tryParse(c.id());
            boolean item = id != null && BuiltInRegistries.ITEM.containsKey(id)
                    && BuiltInRegistries.ITEM.get(id) != Items.AIR;
            Component name;
            if (item) {
                g.renderItem(new ItemStack(BuiltInRegistries.ITEM.get(id)), ox, oy);
                name = BuiltInRegistries.ITEM.get(id).getDescription();
            } else {
                Draw.diamond(g, ox + 8, oy + 8, 4, Theme.WARM, true);
                name = AdminLootEntries.gearName(c.id());
            }
            Draw.line(g, font, name, ox + 20, oy + 4, ow - 70, Theme.TEXT);
            Draw.right(g, font, Component.literal("×" + c.count()), ox + ow - 2, oy + 4, Theme.WARM);
        }
    }

    private static String percent(int n, int total) {
        return String.format(java.util.Locale.ROOT, "%.0f %%", 100.0 * n / total);
    }
}
