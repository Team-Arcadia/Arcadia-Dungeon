package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.net.AdminState;
import com.arcadia.dungeon.net.CheatAction;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Section Triche : joueur visé à gauche (soi en tête), triches à droite, une ligne par sujet : classe, niveau et
 * expérience, rouages, talents, équipement, quêtes, soin. Le serveur juge chaque valeur ; sa réponse s'affiche en
 * haut à droite. Textes refaits à la réception d'un état, jamais à chaque image.
 */
public final class AdminCheatView extends AdminView {

    private static final int PAD = 6;
    private static final int LINE = 26;
    private static final int LABEL_W = 70;
    private static final Rarity[] RARITIES = Rarity.values();

    private final AdminList list = new AdminList();
    private final List<String> targets = new ArrayList<>();
    private final Component[] labels = {
            Component.translatable("arcadia_dungeon.admin.cheat.class"),
            Component.translatable("arcadia_dungeon.admin.cheat.level"),
            Component.translatable("arcadia_dungeon.admin.cheat.coins"),
            Component.translatable("arcadia_dungeon.admin.cheat.talents"),
            Component.translatable("arcadia_dungeon.admin.cheat.gear"),
            Component.translatable("arcadia_dungeon.admin.cheat.quests"),
            Component.translatable("arcadia_dungeon.admin.cheat.care")};
    private AdminState prepared;
    private Component title = Component.empty();
    private Component summary = Component.empty();
    private String chosenClass = "";
    private String shownTarget = "";
    private String level = "10";
    private String xp = "500";
    private String coins = "100";
    private String points = "5";
    private int gear;
    private int rarity = RARITIES.length - 1;
    private int armed = -1;
    private int leftW;

    AdminCheatView(AdminPage page) {
        super(page);
    }

    private void prepare(AdminState state) {
        prepared = state;
        AdminState.CheatView cheat = state.cheat();
        targets.clear();
        List<AdminList.Row> rows = new ArrayList<>();
        int index = 0;
        targets.add("");
        rows.add(new AdminList.Row(Component.translatable("arcadia_dungeon.admin.cheat.me"), null, Theme.WARM));
        String self = selfId();
        for (AdminState.PlayerRef player : state.players()) {
            if (player.id().equals(self)) {
                continue;
            }
            targets.add(player.id());
            rows.add(new AdminList.Row(Component.literal(player.name()), null, Theme.COPPER));
            if (player.id().equals(cheat.id())) {
                index = targets.size() - 1;
            }
        }
        list.set(rows);
        list.select(index);
        if (!cheat.id().equals(shownTarget)) {
            shownTarget = cheat.id();
            chosenClass = cheat.classId();
            armed = -1;
        }
        if (chosenClass.isEmpty() && !cheat.classes().isEmpty()) {
            chosenClass = cheat.classes().get(0).id();
        }
        gear = Math.max(0, Math.min(gear, cheat.gear().size() - 1));
        title = Component.literal(cheat.name());
        Component className = cheat.classId().isEmpty() ? Component.translatable("arcadia_dungeon.admin.cheat.no_class")
                : className(cheat.classId());
        summary = Component.translatable("arcadia_dungeon.admin.cheat.summary", className, cheat.level(), cheat.xp(),
                cheat.coins(), cheat.bonus());
    }

    private static String selfId() {
        net.minecraft.client.player.LocalPlayer self = net.minecraft.client.Minecraft.getInstance().player;
        return self == null ? "" : self.getUUID().toString();
    }

    private static Component className(String id) {
        return Component.translatable("arcadia_dungeon.class." + id.substring(id.indexOf(':') + 1) + ".name");
    }

    private String target() {
        int index = list.selected();
        return index > 0 && index < targets.size() ? targets.get(index) : "";
    }

    /** Envoie une triche pour le joueur visé (boutons, auto-test). */
    public void cheat(int kind, String arg, int amount) {
        armed = -1;
        HubScreen.send(new CheatAction(kind, target(), chosenClass, arg, amount));
    }

    /** Vise un joueur ({@code ""} : soi) ; auto-test et clic. */
    public void aim(String playerId) {
        HubScreen.send(CheatAction.of(CheatAction.TARGET, playerId, 0));
    }

    private static int number(String text) {
        try {
            return Integer.parseInt(text.strip());
        } catch (NumberFormatException e) {
            // Le serveur refuse la valeur et le dit.
            return -1;
        }
    }

    @Override
    void init(AdminState state) {
        if (state != prepared) {
            prepare(state);
        }
        AdminState.CheatView cheat = state.cheat();
        leftW = Math.max(110, Math.min(150, w / 5));
        int cx = x + leftW + 6 + PAD + LABEL_W;
        int right = x + w - PAD;
        int ry = y + 30;
        // Classe : choix de la classe visée, puis la rendre active.
        int bx = cx;
        for (AdminState.ClassLevel entry : cheat.classes()) {
            Component label = className(entry.id()).copy().append(" " + entry.level());
            int bw = font().width(label) + 12;
            String id = entry.id();
            page.screen().add(new UiButton(bx, ry, bw, Theme.BUTTON, label, () -> {
                chosenClass = id;
                page.screen().relayout();
            }).selected(id.equals(chosenClass)).accent(Theme.classColor(id)));
            bx += bw + 3;
        }
        button(Math.max(bx + 4, right - 96), ry, 96, "arcadia_dungeon.admin.cheat.make_active",
                () -> cheat(CheatAction.CLASS, "", 0), Theme.WARM);
        ry += LINE;
        box(cx, ry, 34, level, 2, Component.literal("1-20"), value -> level = value);
        button(cx + 37, ry, 80, "arcadia_dungeon.admin.cheat.set_level",
                () -> cheat(CheatAction.LEVEL_SET, "", number(level)), Theme.WARM);
        box(cx + 125, ry, 48, xp, 5, Component.literal("xp"), value -> xp = value);
        button(cx + 176, ry, 80, "arcadia_dungeon.admin.cheat.add_xp",
                () -> cheat(CheatAction.XP_ADD, "", number(xp)), Theme.WARM);
        ry += LINE;
        box(cx, ry, 60, coins, 7, Component.literal("0"), value -> coins = value);
        button(cx + 63, ry, 60, "arcadia_dungeon.admin.cheat.add",
                () -> cheat(CheatAction.COINS_ADD, "", number(coins)), Theme.WARM);
        button(cx + 126, ry, 60, "arcadia_dungeon.admin.cheat.take",
                () -> cheat(CheatAction.COINS_TAKE, "", number(coins)), Theme.WARM);
        button(cx + 189, ry, 60, "arcadia_dungeon.admin.cheat.set",
                () -> cheat(CheatAction.COINS_SET, "", number(coins)), Theme.WARM);
        ry += LINE;
        box(cx, ry, 34, points, 3, Component.literal("1"), value -> points = value);
        button(cx + 37, ry, 86, "arcadia_dungeon.admin.cheat.add_points",
                () -> cheat(CheatAction.TALENT_POINTS, "", number(points)), Theme.WARM);
        confirm(cx + 126, ry, 110, 0, "arcadia_dungeon.admin.cheat.reset_tree",
                () -> cheat(CheatAction.TALENT_RESET, "", 0));
        ry += LINE;
        gearRow(cheat, cx, ry);
        ry += LINE;
        button(cx, ry, 110, "arcadia_dungeon.admin.cheat.finish_quests",
                () -> cheat(CheatAction.QUESTS_COMPLETE, "", 0), Theme.HEAL);
        confirm(cx + 113, ry, 110, 1, "arcadia_dungeon.admin.cheat.reset_quests",
                () -> cheat(CheatAction.QUESTS_RESET, "", 0));
        ry += LINE;
        button(cx, ry, 160, "arcadia_dungeon.admin.cheat.heal", () -> cheat(CheatAction.HEAL, "", 0), Theme.HEAL);
    }

    private void gearRow(AdminState.CheatView cheat, int cx, int ry) {
        if (cheat.gear().isEmpty()) {
            return;
        }
        String base = cheat.gear().get(gear);
        Component name = Component.translatableWithFallback("arcadia_dungeon.gear." + base.substring(
                base.indexOf(':') + 1), base);
        page.screen().add(new UiButton(cx, ry, 104, Theme.BUTTON, name, () -> {
            gear = (gear + 1) % cheat.gear().size();
            page.screen().relayout();
        }).tooltipText(Component.translatable("arcadia_dungeon.admin.cheat.next_gear")));
        int bx = cx + 107;
        for (int i = 0; i < RARITIES.length; i++) {
            Rarity value = RARITIES[i];
            int index = i;
            Component label = Component.translatable("arcadia_dungeon.gear.rarity." + value.id());
            page.screen().add(new UiButton(bx, ry, 18, Theme.BUTTON,
                    Component.literal(label.getString().substring(0, 1)), () -> {
                rarity = index;
                page.screen().relayout();
            }).selected(i == rarity).accent(0xFF000000 | value.color()).tooltipText(label));
            bx += 20;
        }
        button(bx + 3, ry, 54, "arcadia_dungeon.admin.cheat.give",
                () -> cheat(CheatAction.GEAR, base, rarity), Theme.WARM);
    }

    private void button(int bx, int by, int bw, String key, Runnable action, int accent) {
        page.screen().add(new UiButton(bx, by, bw, Theme.BUTTON, Component.translatable(key), action).accent(accent));
    }

    /** Bouton à confirmer d'un second clic (réinitialisations). */
    private void confirm(int bx, int by, int bw, int id, String key, Runnable action) {
        page.screen().add(new UiButton(bx, by, bw, Theme.BUTTON, Component.translatable(armed == id
                ? "arcadia_dungeon.admin.confirm" : key), () -> {
            if (armed == id) {
                action.run();
            } else {
                armed = id;
                page.screen().relayout();
            }
        }).accent(Theme.DANGER).selected(armed == id));
    }

    @Override
    void render(GuiGraphics g, AdminState state, int mouseX, int mouseY) {
        Font font = font();
        Draw.glass(g, x, y, leftW, h);
        g.drawString(font, TARGET, x + PAD, y + 6, Theme.WARM, false);
        list.render(g, font, x + 3, y + 20, leftW - 10, h - 26, mouseX, mouseY);
        int rx = x + leftW + 6;
        int rw = w - leftW - 6;
        Draw.glass(g, rx, y, rw, h);
        g.drawString(font, title, rx + PAD, y + 6, Theme.WARM, false);
        Draw.line(g, font, summary, rx + PAD + font.width(title) + 10, y + 6, rw - PAD * 3 - font.width(title),
                Theme.TEXT_DIM);
        Draw.hairline(g, rx + PAD, y + 18, rw - PAD * 2, Theme.COPPER_DIM);
        fields(g);
        int ry = y + 30;
        for (Component label : labels) {
            label(g, label, rx + PAD, ry, LABEL_W - 4);
            ry += LINE;
        }
    }

    private static final Component TARGET = Component.translatable("arcadia_dungeon.admin.cheat.target");

    @Override
    boolean mouseClicked(double mouseX, double mouseY) {
        int index = list.click(mouseX, mouseY);
        if (index >= 0 && index < targets.size()) {
            list.select(index);
            aim(targets.get(index));
            return true;
        }
        return false;
    }

    @Override
    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return list.scroll(mouseX, mouseY, amount);
    }
}
