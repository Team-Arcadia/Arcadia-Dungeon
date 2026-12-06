package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.core.enemy.custom.CustomEnemyDefinition;
import com.arcadia.dungeon.core.enemy.custom.CustomEnemyForm;
import com.arcadia.dungeon.net.AdminState;
import com.arcadia.dungeon.net.ContentAction;
import com.arcadia.dungeon.net.ContentState;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * Section Génériques : les ennemis définis en données ({@code dungeon_custom_enemy}, clé {@code custom:<id>}) créés,
 * retouchés et supprimés en jeu, sans fichier ni pilotage. Liste à gauche avec « Nouvel ennemi » ; à droite la fiche
 * (identifiant, nom, modèle publié, vie, dégâts, vitesse, échelle, boîte, mouvement), une ligne par attaque (action
 * composée, anticipation, portée, poids, phases, clip) et, pour un boss, une ligne par phase (seuil, clip,
 * invulnérabilité, renforts). Tout passe par {@link ContentAction} : mêmes droits (nœud {@code enemies.edit}), même
 * validation par le serveur que le pilotage.
 */
public final class AdminCustomEnemiesView extends AdminView {

    private static final int PAD = 6;
    private static final int STEP = 19;
    private static final int ROW = 17;

    private final AdminList list = new AdminList();
    private final List<ContentState.Entry> shown = new ArrayList<>();
    private ContentState prepared;
    private CustomEnemyForm form;
    /** Fiche pas encore envoyée : l'identifiant reste modifiable. */
    private boolean fresh;
    private boolean confirm;
    private int leftW;
    private int formX;
    private int formW;

    AdminCustomEnemiesView(AdminPage page) {
        super(page);
    }

    public CustomEnemyForm form() {
        return form;
    }

    /** Fiche neuve sur un modèle (bouton, Atelier, auto-test). */
    public void create(String model) {
        form = CustomEnemyForm.blank(model);
        form.id = model == null || model.isEmpty() ? "" : "arcadia_dungeon:" + model.replace(':', '_');
        fresh = true;
        confirm = false;
        list.select(-1);
        page.screen().relayout();
    }

    /** Choisit un ennemi de la liste (clic, auto-test). */
    public void select(String id) {
        for (int i = 0; i < shown.size(); i++) {
            if (shown.get(i).id().equals(id)) {
                CustomEnemyForm read = read(shown.get(i));
                if (read != null) {
                    form = read;
                    fresh = false;
                    confirm = false;
                    list.select(i);
                    list.reveal();
                    page.screen().relayout();
                }
                return;
            }
        }
    }

    public void refresh() {
        page.screen().relayout();
    }

    public void save() {
        if (form == null || form.id.isBlank()) {
            return;
        }
        String json = form.json().toString();
        if (json.length() <= ContentAction.MAX_CUSTOM_JSON) {
            HubScreen.send(new ContentAction(ContentAction.SAVE_CUSTOM, form.id.strip(), json));
        }
    }

    public void delete() {
        if (form != null && !fresh) {
            HubScreen.send(new ContentAction(ContentAction.DELETE_CUSTOM, form.id, ""));
        }
    }

    public void test() {
        if (form != null && !fresh) {
            HubScreen.send(new ContentAction(ContentAction.TEST_CUSTOM, form.id, ""));
        }
    }

    private static boolean asked;

    /**
     * Ennemis génériques connus de ce client (Atelier : liaisons, créateur). Sans état reçu, le demande une fois au
     * serveur (admins seulement) et rend une liste vide en attendant.
     */
    public static List<CustomEnemyForm> known() {
        ContentState state = ClientState.INSTANCE.content();
        if (state == null) {
            if (!asked) {
                asked = true;
                HubScreen.send(ContentAction.of(ContentAction.REQUEST));
            }
            return List.of();
        }
        List<CustomEnemyForm> out = new ArrayList<>();
        for (ContentState.Entry entry : state.customs()) {
            CustomEnemyForm read = read(entry);
            if (read != null && entry.source() != ContentState.SET_ASIDE) {
                out.add(read);
            }
        }
        return out;
    }

    private static CustomEnemyForm read(ContentState.Entry entry) {
        try {
            JsonElement root = JsonParser.parseString(entry.json());
            return root instanceof JsonObject o ? CustomEnemyForm.of(entry.id(), o) : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private void prepare(ContentState state) {
        boolean saved = prepared != null && state.answer() == AdminState.SAVED;
        prepared = state;
        shown.clear();
        shown.addAll(state.customs());
        List<AdminList.Row> rows = new ArrayList<>();
        int index = -1;
        for (int i = 0; i < shown.size(); i++) {
            ContentState.Entry entry = shown.get(i);
            CustomEnemyForm read = read(entry);
            int accent = entry.source() == ContentState.SET_ASIDE ? Theme.DANGER
                    : entry.source() == ContentState.DATAPACK ? Theme.COPPER : Theme.WARM;
            rows.add(new AdminList.Row(Component.literal(read == null || read.name.isEmpty() ? entry.id() : read.name),
                    Component.literal(read != null && read.boss ? "boss" : ""), accent));
            if (form != null && entry.id().equals(form.id)) {
                index = i;
                // Enregistré : la fiche reprend la version du serveur.
                if (saved && read != null) {
                    form = read;
                    fresh = false;
                }
            }
        }
        if (form != null && !fresh && index < 0) {
            // Supprimé : plus rien de choisi.
            form = null;
        }
        list.set(rows);
        list.select(index);
        list.reveal();
    }

    @Override
    void init(AdminState ignored) {
        page.requestContent();
        ContentState state = ClientState.INSTANCE.content();
        if (state == null) {
            return;
        }
        if (state != prepared) {
            prepare(state);
        }
        leftW = Math.max(130, Math.min(170, w * 3 / 10));
        formX = x + leftW + 6;
        formW = w - leftW - 6;
        HubScreen screen = page.screen();
        screen.add(new UiButton(x + 3, y + h - 20, leftW - 6, 16,
                Component.translatable("arcadia_dungeon.admin.custom.new"), () -> create(""))
                .style(UiButton.Style.PRIMARY));
        CustomEnemyForm f = form;
        if (f == null) {
            return;
        }
        int lx = formX + PAD;
        int fw = formW - PAD * 2;
        // Identité.
        int third = fw / 3;
        // Identifiant : modifiable tant que la fiche n'a pas été envoyée.
        box(lx, y + 20, third - 4, f.id, 129, Component.translatable("arcadia_dungeon.admin.custom.id"),
                v -> f.id = v.strip()).setEditable(fresh);
        box(lx + third, y + 20, third - 4, f.name, CustomEnemyDefinition.MAX_NAME,
                Component.translatable("arcadia_dungeon.admin.custom.name"), v -> f.name = v);
        box(lx + third * 2, y + 20, third - 4, f.model, 64,
                Component.translatable("arcadia_dungeon.admin.custom.model"), v -> f.model = v);
        // Caractéristiques.
        String[] stats = {f.health, f.damage, f.speed, f.scale, f.width, f.height};
        String[] keys = {"health", "damage", "speed", "scale", "width", "height"};
        int cw = (fw - 120) / stats.length;
        for (int i = 0; i < stats.length; i++) {
            int index = i;
            box(lx + i * cw, y + 20 + STEP, cw - 3, stats[i], 8,
                    Component.translatable("arcadia_dungeon.admin.custom.stat." + keys[i]), v -> stat(f, index, v));
        }
        int sx = lx + stats.length * cw;
        screen.add(new UiButton(sx, y + 20 + STEP, 58, 16,
                Component.translatable("arcadia_dungeon.admin.custom.style." + f.style), () -> {
            f.nextStyle();
            screen.relayout();
        }).tooltipText(Component.translatable("arcadia_dungeon.admin.custom.style_tip")));
        screen.add(new UiButton(sx + 62, y + 20 + STEP, 58, 16,
                Component.translatable("arcadia_dungeon.admin.custom.boss"), () -> {
            f.boss = !f.boss;
            screen.relayout();
        }).accent(Theme.WARM).selected(f.boss));
        // Attaques.
        int top = attackTop();
        int[] cols = attackColumns(fw);
        for (int a = 0; a < f.attacks.size(); a++) {
            CustomEnemyForm.Attack at = f.attacks.get(a);
            int ry = top + 12 + a * ROW;
            String[] values = {at.id, at.action, at.windup, at.range, at.weight, at.phases, at.clip};
            int cx = lx;
            for (int c = 0; c < values.length; c++) {
                int column = c;
                box(cx, ry, cols[c] - 3, values[c], c == 1 ? 64 : 32, Component.empty(), v -> attack(at, column, v));
                cx += cols[c];
            }
            int index = a;
            screen.add(new UiButton(lx + fw - 16, ry, 16, 16, Component.literal("-"), () -> {
                f.attacks.remove(index);
                screen.relayout();
            }).accent(Theme.DANGER).enabled(f.attacks.size() > 1));
        }
        int addY = top + 12 + f.attacks.size() * ROW;
        screen.add(new UiButton(lx, addY, 90, 14, Component.translatable("arcadia_dungeon.admin.custom.add_attack"),
                () -> {
                    f.addAttack();
                    screen.relayout();
                }).enabled(f.attacks.size() < CustomEnemyDefinition.MAX_ATTACKS));
        // Phases du boss.
        if (f.boss) {
            int ptop = phaseTop(f);
            int pw = fw - 20;
            int[] pcols = {pw / 8, pw * 2 / 8, pw / 8, pw * 4 / 8};
            for (int p = 0; p < f.phases.size(); p++) {
                CustomEnemyForm.Phase ph = f.phases.get(p);
                int ry = ptop + 12 + p * ROW;
                String[] values = {ph.at, ph.clip, ph.invulnerable, ph.reinforcements};
                int cx = lx;
                for (int c = 0; c < values.length; c++) {
                    int column = c;
                    box(cx, ry, pcols[c] - 3, values[c], c == 3 ? 128 : 32, Component.empty(),
                            v -> phase(ph, column, v));
                    cx += pcols[c];
                }
                int index = p;
                screen.add(new UiButton(lx + fw - 16, ry, 16, 16, Component.literal("-"), () -> {
                    f.phases.remove(index);
                    screen.relayout();
                }).accent(Theme.DANGER));
            }
            screen.add(new UiButton(lx, ptop + 12 + f.phases.size() * ROW, 90, 14,
                    Component.translatable("arcadia_dungeon.admin.custom.add_phase"), () -> {
                f.addPhase();
                screen.relayout();
            }).enabled(f.phases.size() < CustomEnemyDefinition.MAX_THRESHOLDS));
        }
        // Actions.
        int by = y + h - PAD - 16;
        screen.add(new UiButton(lx, by, 100, 16, Component.translatable("arcadia_dungeon.admin.save"), this::save)
                .style(UiButton.Style.PRIMARY));
        if (!fresh) {
            boolean armed = confirm;
            screen.add(new UiButton(lx + 104, by, 90, 16, Component.translatable(armed
                    ? "arcadia_dungeon.admin.confirm" : "arcadia_dungeon.admin.custom.delete"), () -> {
                if (confirm) {
                    confirm = false;
                    delete();
                } else {
                    confirm = true;
                    screen.relayout();
                }
            }).accent(Theme.DANGER).selected(armed).tooltipText(Component.translatable(
                    "arcadia_dungeon.admin.custom.delete_tip")));
            screen.add(new UiButton(formX + formW - PAD - 128, by, 128, 16,
                    Component.translatable("arcadia_dungeon.admin.content.spawn"), this::test).accent(Theme.WARM)
                    .tooltipText(Component.translatable("arcadia_dungeon.admin.content.spawn_tip")));
        }
    }

    private static void stat(CustomEnemyForm f, int index, String v) {
        switch (index) {
            case 0 -> f.health = v;
            case 1 -> f.damage = v;
            case 2 -> f.speed = v;
            case 3 -> f.scale = v;
            case 4 -> f.width = v;
            default -> f.height = v;
        }
    }

    private static void attack(CustomEnemyForm.Attack a, int column, String v) {
        switch (column) {
            case 0 -> a.id = v;
            case 1 -> a.action = v;
            case 2 -> a.windup = v;
            case 3 -> a.range = v;
            case 4 -> a.weight = v;
            case 5 -> a.phases = v;
            default -> a.clip = v;
        }
    }

    private static void phase(CustomEnemyForm.Phase p, int column, String v) {
        switch (column) {
            case 0 -> p.at = v;
            case 1 -> p.clip = v;
            case 2 -> p.invulnerable = v;
            default -> p.reinforcements = v;
        }
    }

    private int attackTop() {
        return y + 20 + STEP * 2 + 8;
    }

    private int phaseTop(CustomEnemyForm f) {
        return attackTop() + 12 + f.attacks.size() * ROW + 20;
    }

    /** Largeurs : identifiant, action, anticipation, portée, poids, phases, clip ; la croix au bout. */
    private static int[] attackColumns(int fw) {
        int rest = fw - 20;
        return new int[]{rest * 3 / 20, rest * 5 / 20, rest * 2 / 20, rest * 2 / 20, rest * 2 / 20, rest * 2 / 20,
                rest * 4 / 20};
    }

    private static final String[] ATTACK_COLUMNS = {"id", "action", "windup", "range", "weight", "phases", "clip"};
    private static final String[] PHASE_COLUMNS = {"at", "clip", "invulnerable", "reinforcements"};

    @Override
    void render(GuiGraphics g, AdminState ignored, int mouseX, int mouseY) {
        var font = font();
        ContentState state = ClientState.INSTANCE.content();
        Draw.glass(g, x, y, leftW, h);
        if (state == null) {
            Draw.centered(g, font, Component.translatable("arcadia_dungeon.hub.loading"), x + w / 2, y + h / 2, w,
                    Theme.TEXT_DIM);
            return;
        }
        g.drawString(font, Component.translatable("arcadia_dungeon.admin.custom.list", shown.size()), x + PAD, y + 6,
                Theme.WARM, false);
        list.render(g, font, x + 3, y + 20, leftW - 10, h - 46, mouseX, mouseY);
        Draw.glass(g, formX, y, formW, h);
        CustomEnemyForm f = form;
        if (f == null) {
            Draw.centered(g, font, Component.translatable("arcadia_dungeon.admin.custom.empty"), formX + formW / 2,
                    y + h / 2, formW, Theme.TEXT_FAINT);
            return;
        }
        int lx = formX + PAD;
        int fw = formW - PAD * 2;
        Draw.line(g, font, Component.translatable(fresh ? "arcadia_dungeon.admin.custom.title_new"
                : "arcadia_dungeon.admin.custom.title", f.id), lx, y + 6, fw, Theme.WARM);
        fields(g);
        int top = attackTop();
        Draw.hairline(g, lx, top - 3, fw, Theme.COPPER_FAINT);
        int[] cols = attackColumns(fw);
        int cx = lx;
        for (int c = 0; c < ATTACK_COLUMNS.length; c++) {
            Draw.line(g, font, Component.translatable("arcadia_dungeon.admin.custom.col." + ATTACK_COLUMNS[c]), cx,
                    top, cols[c] - 2, Theme.TEXT_FAINT);
            cx += cols[c];
        }
        // Clips publiés pour ce modèle : ce qu'on peut taper dans les colonnes clip.
        TreeSet<String> clips = new TreeSet<>(com.arcadia.dungeon.client.anim.ClipLibrary.states(f.model.strip()));
        int addY = top + 12 + f.attacks.size() * ROW;
        Draw.line(g, font, Component.translatable("arcadia_dungeon.admin.custom.clips",
                clips.isEmpty() ? "-" : String.join(", ", clips)), lx + 96, addY + 3, fw - 96, Theme.TEXT_FAINT);
        if (f.boss) {
            int ptop = phaseTop(f);
            Draw.hairline(g, lx, ptop - 3, fw, Theme.COPPER_FAINT);
            int pw = fw - 20;
            int[] pcols = {pw / 8, pw * 2 / 8, pw / 8, pw * 4 / 8};
            cx = lx;
            for (int c = 0; c < PHASE_COLUMNS.length; c++) {
                Draw.line(g, font, Component.translatable("arcadia_dungeon.admin.custom.col." + PHASE_COLUMNS[c]), cx,
                        ptop, pcols[c] - 2, Theme.TEXT_FAINT);
                cx += pcols[c];
            }
        }
        Draw.line(g, font, Component.translatable("arcadia_dungeon.admin.custom.hint"), lx, y + h - PAD - 28, fw,
                Theme.TEXT_FAINT);
    }

    @Override
    boolean mouseClicked(double mouseX, double mouseY) {
        int index = list.click(mouseX, mouseY);
        if (index >= 0 && index < shown.size()) {
            select(shown.get(index).id());
            return true;
        }
        return false;
    }

    @Override
    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return list.scroll(mouseX, mouseY, amount);
    }
}
