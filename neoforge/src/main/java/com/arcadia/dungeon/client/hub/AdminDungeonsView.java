package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.net.ContentAction;
import com.arcadia.dungeon.net.ContentState;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.math.BigDecimal;
import java.util.List;

/**
 * Section Donjons : donjons du datapack à gauche ; à droite, nom affiché (clé de traduction ou texte libre), kit,
 * activé ou non, joueurs, vies, durée maximale en minutes, nombre de salles et profondeur du boss (vides : ceux du
 * kit), difficulté (vie, dégâts, butin), boss (entité, vie, dégâts, taille), expérience et objets de fin.
 */
public final class AdminDungeonsView extends AdminContentView {

    private static final String MINUTES = "#minutes";
    private static final String ITEMS = "#items";
    private static final String[] ROOMS = {"rooms.min", "rooms.max", "rooms.boss_depth"};
    private static final int LABEL = 58;

    /** Champs à trois colonnes, rangée par rangée : chemin (null : vide), libellé, indice des bornes. */
    private static final String[][][] GRID = {
            {{"kit", "kit", ""}, {"enabled", "enabled", ""}, {"lives", "lives", "1-99"}},
            {{"players.min", "players_min", "1-4"}, {"players.max", "players_max", "1-4"},
                    {MINUTES, "minutes", "min"}},
            {{"rooms.min", "rooms_min", "kit"}, {"rooms.max", "rooms_max", "kit"},
                    {"rooms.boss_depth", "boss_depth", "kit"}},
            {{"difficulty.health", "diff_health", "0.1-10"}, {"difficulty.damage", "diff_damage", "0.1-10"},
                    {"difficulty.loot", "diff_loot", "0.1-10"}},
            {{"boss.entity", "boss", ""}, {"boss.health", "boss_health", "1-1024"},
                    {"boss.damage", "boss_damage", "0-2048"}},
            {{"boss.scale", "boss_scale", "0.0625-16"}, {"rewards.xp_per_room", "xp_room", "0-100000"},
                    {"rewards.xp_boss", "xp_boss", "0-100000"}},
            {{"rewards.xp_victory", "xp_victory", "0-100000"}, null, null}};

    AdminDungeonsView(AdminPage page) {
        super(page);
    }

    @Override
    List<ContentState.Entry> entries(ContentState state) {
        return state.dungeons();
    }

    @Override
    Component name(AdminContentDraft d) {
        String name = d.get("name").strip();
        return Component.translatable(name.isEmpty() ? d.id : name);
    }

    @Override
    String listKey() {
        return "arcadia_dungeon.admin.content.dungeons";
    }

    @Override
    int saveAction() {
        return ContentAction.SAVE_DUNGEON;
    }

    @Override
    int restoreAction() {
        return ContentAction.RESTORE_DUNGEON;
    }

    private int columnWidth() {
        return (formW - PAD * 4) / 3;
    }

    @Override
    void initForm(ContentState state, AdminContentDraft d) {
        HubScreen screen = page.screen();
        int cw = columnWidth();
        int ry = y + 20;
        box(formX + PAD + LABEL, ry, formW - PAD * 2 - LABEL, d.get("name"), 128,
                Component.translatable("arcadia_dungeon.admin.text_hint"), v -> d.set("name", v));
        for (String[][] row : GRID) {
            ry += STEP;
            for (int c = 0; c < row.length; c++) {
                String[] cell = row[c];
                if (cell == null) {
                    continue;
                }
                int bx = formX + PAD + c * (cw + PAD) + LABEL;
                int bw = cw - LABEL;
                String path = cell[0];
                switch (path) {
                    case "kit", "boss.entity" -> {
                        List<String> values = path.equals("kit") ? state.kits() : state.bosses();
                        String current = d.get(path);
                        screen.add(new UiButton(bx, ry, bw, 16, Component.literal(shortId(current)), () -> {
                            d.set(path, next(values, d.get(path)));
                            screen.relayout();
                        }).tooltipText(Component.literal(current)));
                    }
                    case "enabled" -> {
                        boolean on = d.bool(path);
                        screen.add(new UiButton(bx, ry, bw, 16, Component.translatable(on
                                ? "arcadia_dungeon.admin.yes" : "arcadia_dungeon.admin.no"), () -> {
                            d.toggle(path);
                            screen.relayout();
                        }).accent(on ? Theme.HEAL : Theme.DANGER).selected(on));
                    }
                    case MINUTES -> box(bx, ry, bw, minutes(d), 6, Component.literal(cell[2]),
                            v -> d.set(MINUTES, v));
                    default -> box(bx, ry, bw, d.get(path), 8, Component.literal(cell[2]), v -> d.set(path, v));
                }
            }
        }
        ry += STEP;
        box(formX + PAD + LABEL, ry, formW - PAD * 2 - LABEL, items(d), 300,
                Component.translatable("arcadia_dungeon.admin.items_hint"), v -> d.set(ITEMS, v));
    }

    @Override
    void renderForm(GuiGraphics g, ContentState state, AdminContentDraft d, int mouseX, int mouseY) {
        int cw = columnWidth();
        int ry = y + 20;
        label(g, Component.translatable("arcadia_dungeon.admin.content.field.name"), formX + PAD, ry, LABEL - 4);
        for (String[][] row : GRID) {
            ry += STEP;
            for (int c = 0; c < row.length; c++) {
                if (row[c] != null) {
                    label(g, Component.translatable("arcadia_dungeon.admin.content.field." + row[c][1]),
                            formX + PAD + c * (cw + PAD), ry, LABEL - 4);
                }
            }
        }
        ry += STEP;
        label(g, Component.translatable("arcadia_dungeon.admin.field.items"), formX + PAD, ry, LABEL - 4);
    }

    private static String shortId(String id) {
        return id.startsWith("arcadia_dungeon:") ? id.substring("arcadia_dungeon:".length()) : id;
    }

    private static String minutes(AdminContentDraft d) {
        if (d.has(MINUTES)) {
            return d.get(MINUTES);
        }
        try {
            BigDecimal seconds = new BigDecimal(d.get("max_duration_seconds"));
            return AdminContentDraft.number(seconds.divide(BigDecimal.valueOf(60), 2, java.math.RoundingMode.HALF_UP));
        } catch (NumberFormatException e) {
            return "";
        }
    }

    private static String items(AdminContentDraft d) {
        if (d.has(ITEMS)) {
            return d.get(ITEMS);
        }
        JsonElement items = AdminContentDraft.find(d.original(), "rewards.items");
        StringBuilder text = new StringBuilder();
        if (items instanceof JsonArray array) {
            for (JsonElement element : array) {
                if (element instanceof JsonObject item && item.has("item") && item.has("count")) {
                    if (!text.isEmpty()) {
                        text.append(", ");
                    }
                    text.append(item.get("item").getAsString()).append('*').append(item.get("count").getAsString());
                }
            }
        }
        return text.toString();
    }

    @Override
    String json(AdminContentDraft d) {
        JsonObject root = d.result();
        root.remove(MINUTES);
        root.remove(ITEMS);
        if (d.has(MINUTES)) {
            String text = d.get(MINUTES).strip().replace(',', '.');
            try {
                root.addProperty("max_duration_seconds", new BigDecimal(text).multiply(BigDecimal.valueOf(60)));
            } catch (NumberFormatException e) {
                root.addProperty("max_duration_seconds", text);
            }
        }
        if (d.has(ITEMS) && root.get("rewards") instanceof JsonObject rewards) {
            rewards.add("items", parseItems(d.get(ITEMS)));
        }
        // Salles toutes vides : celles du kit.
        boolean kit = true;
        for (String path : ROOMS) {
            kit &= d.has(path) ? d.get(path).isBlank() : AdminContentDraft.find(d.original(), path) == null;
        }
        if (kit) {
            root.remove("rooms");
        }
        return root.toString();
    }

    /** {@code minecraft:bread*4, minecraft:apple} ; un nombre illisible part en texte (refusé par le serveur). */
    private static JsonArray parseItems(String text) {
        JsonArray array = new JsonArray();
        for (String part : text.split(",")) {
            String entry = part.strip();
            if (entry.isEmpty()) {
                continue;
            }
            int star = entry.lastIndexOf('*');
            JsonObject item = new JsonObject();
            item.addProperty("item", (star < 0 ? entry : entry.substring(0, star)).strip());
            String count = star < 0 ? "1" : entry.substring(star + 1).strip();
            try {
                item.addProperty("count", Integer.parseInt(count));
            } catch (NumberFormatException e) {
                item.add("count", new JsonPrimitive(count));
            }
            array.add(item);
        }
        return array;
    }
}
