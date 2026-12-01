package com.arcadia.dungeon.client.creator;

import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.client.ui.UiSounds;
import com.arcadia.dungeon.client.ui.UiToggle;
import com.arcadia.dungeon.core.creator.CreatedDungeon;
import com.arcadia.dungeon.core.creator.CreatorSpec;
import com.arcadia.dungeon.creator.CreatorAction;
import com.arcadia.dungeon.creator.CreatorPlan;
import com.arcadia.dungeon.net.Wire;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.Util;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * Écran du Créateur : réglages à gauche (kit, mode, seed, limites, départ, boss, modèle, enregistrement), plan vu de
 * dessus au centre, pièces posables à la porte choisie à droite en assemblage manuel. Partie test et retour en haut.
 */
public final class CreatorScreen extends Screen {

    private static final int PAD = 6;
    private static final int LEFT = 172;
    private static final int RIGHT = 128;
    private static final int ROW = 14;
    private static final int BTN = 12;
    private static final int TOP = 22;
    /** Début des valeurs, après le libellé le plus long. */
    private static final int VALUE_X = 60;

    private final PlanView map = new PlanView();
    private final List<Row> rows = new ArrayList<>();
    private EditBox seedBox;
    private EditBox nameBox;
    private UiButton testButton;
    private UiButton backButton;
    private UiButton saveButton;
    private UiButton deleteButton;
    private UiButton levelButton;
    private UiButton undoButton;
    private UiButton clearButton;
    private final UiButton[] modes = new UiButton[3];
    private int savedIndex;
    private int choicesVersion = -1;
    private Component[] choiceText = new Component[0];
    private int choiceScroll;

    private static final Component SEED_LABEL = Component.translatable("arcadia_dungeon.creator.field.seed");
    private static final Component NAME_LABEL = Component.translatable("arcadia_dungeon.creator.field.name");
    private Component status = Component.empty();
    private int statusColor = Theme.TEXT_DIM;

    /** Ligne « libellé : valeur » réglée par deux boutons ; la valeur affichée est refaite au tick si elle change. */
    private static final class Row {
        final Component label;
        final int y;
        final java.util.function.Supplier<String> value;
        String last = "";
        Component shown = Component.empty();

        Row(Component label, int y, java.util.function.Supplier<String> value) {
            this.label = label;
            this.y = y;
            this.value = value;
        }
    }

    public CreatorScreen() {
        super(Component.translatable("arcadia_dungeon.creator.title"));
    }

    @Override
    protected void init() {
        rows.clear();
        int x = PAD + 4;
        int w = LEFT - 8;
        int y = TOP + 6;
        row(x, w, y, "kit", () -> CreatorClient.kit, d -> CreatorClient.kit = cycle(kits(), CreatorClient.kit, d, false));
        y += ROW;
        String[] modeKeys = {"seed", "random", "manual"};
        for (int i = 0; i < 3; i++) {
            int index = i;
            modes[i] = addRenderableWidget(new UiButton(x + i * (w / 3), y, w / 3 - 2, BTN,
                    Component.translatable("arcadia_dungeon.creator.mode." + modeKeys[i]), () -> {
                CreatorClient.mode = CreatorSpec.Mode.of(index);
                CreatorClient.door = -1;
                CreatorClient.changed();
            }).style(UiButton.Style.TAB));
        }
        y += ROW;
        seedBox = new EditBox(font, x + 34, y + 1, w - 34 - 30, BTN - 2, Component.translatable("arcadia_dungeon.creator.seed"));
        seedBox.setMaxLength(Wire.MAX_SEED);
        seedBox.setValue(CreatorClient.seedText);
        seedBox.setTextColor(Theme.TEXT);
        seedBox.setResponder(CreatorClient::setSeedText);
        addRenderableWidget(seedBox);
        addRenderableWidget(new UiButton(x + w - 28, y, 28, BTN, Component.translatable("arcadia_dungeon.creator.dice"),
                () -> {
                    String text = Long.toString(new java.util.Random().nextLong() & 0xFFFFFFFFL);
                    seedBox.setValue(text);
                    UiSounds.tick(1.2f);
                }).tooltipText(Component.translatable("arcadia_dungeon.creator.dice_tip")));
        y += ROW;
        row(x, w, y, "min", () -> count(CreatorClient.minPieces), d -> CreatorClient.minPieces = clamp(CreatorClient.minPieces + d, 0, 200));
        y += ROW;
        row(x, w, y, "max", () -> count(CreatorClient.maxPieces), d -> CreatorClient.maxPieces = clamp(CreatorClient.maxPieces + d, 0, 200));
        y += ROW;
        row(x, w, y, "depth", () -> count(CreatorClient.bossDepth), d -> CreatorClient.bossDepth = clamp(CreatorClient.bossDepth + d, 0, 199));
        y += ROW;
        row(x, w, y, "start", () -> piece(CreatorClient.startPiece),
                d -> CreatorClient.startPiece = cycle(pieces(0), CreatorClient.startPiece, d, true));
        y += ROW;
        row(x, w, y, "boss", () -> piece(CreatorClient.bossPiece),
                d -> CreatorClient.bossPiece = cycle(pieces(6), CreatorClient.bossPiece, d, true));
        y += ROW;
        row(x, w, y, "template", () -> CreatorClient.template,
                d -> CreatorClient.template = cycle(templates(), CreatorClient.template, d, false));
        y += ROW + 6;
        nameBox = new EditBox(font, x + 34, y + 1, w - 34, BTN - 2, Component.translatable("arcadia_dungeon.creator.name"));
        nameBox.setMaxLength(CreatedDungeon.MAX_NAME);
        nameBox.setValue(CreatorClient.name);
        nameBox.setTextColor(Theme.TEXT);
        nameBox.setHint(Component.translatable("arcadia_dungeon.creator.name_hint").withColor(Theme.TEXT_FAINT));
        nameBox.setResponder(text -> CreatorClient.name = text);
        addRenderableWidget(nameBox);
        y += ROW;
        saveButton = addRenderableWidget(new UiButton(x, y, w / 2 - 1, BTN,
                Component.translatable("arcadia_dungeon.creator.save"), () -> CreatorClient.send(CreatorAction.SAVE))
                .style(UiButton.Style.PRIMARY));
        deleteButton = addRenderableWidget(new UiButton(x + w / 2 + 1, y, w / 2 - 1, BTN,
                Component.translatable("arcadia_dungeon.creator.delete"), () -> CreatorClient.send(CreatorAction.DELETE)));
        y += ROW;
        row(x, w - 44, y, "saved", this::savedName, d -> savedIndex += d);
        addRenderableWidget(new UiButton(x + w - 42, y, 42, BTN, Component.translatable("arcadia_dungeon.creator.load"),
                this::loadSaved));

        int mapX = LEFT + PAD * 2;
        int rightW = width - mapX - PAD;
        testButton = addRenderableWidget(new UiButton(mapX, 4, 92, BTN + 2,
                Component.translatable("arcadia_dungeon.creator.test"), () -> CreatorClient.send(CreatorAction.TEST))
                .style(UiButton.Style.PRIMARY).tooltipText(Component.translatable("arcadia_dungeon.creator.test_tip")));
        addRenderableWidget(new UiToggle(mapX + 96, 4, 118, BTN + 2,
                Component.translatable("arcadia_dungeon.creator.nearby"),
                Component.translatable("arcadia_dungeon.creator.nearby_tip"), CreatorClient.nearby,
                value -> CreatorClient.nearby = value));
        backButton = addRenderableWidget(new UiButton(mapX + 218, 4, 112, BTN + 2,
                Component.translatable("arcadia_dungeon.creator.back"), () -> CreatorClient.send(CreatorAction.BACK)));
        levelButton = addRenderableWidget(new UiButton(width - PAD - 84, 4, 84, BTN + 2, Component.empty(),
                map::cycleLevel));
        if (rightW < 420) {
            levelButton.setX(mapX + 334);
        }
        layoutMap();
        int rx = width - PAD - RIGHT + 4;
        undoButton = addRenderableWidget(new UiButton(rx, TOP + 6, RIGHT / 2 - 6, BTN,
                Component.translatable("arcadia_dungeon.creator.undo"), CreatorClient::undo));
        clearButton = addRenderableWidget(new UiButton(rx + RIGHT / 2 - 4, TOP + 6, RIGHT / 2 - 6, BTN,
                Component.translatable("arcadia_dungeon.creator.clear"), () -> {
            CreatorClient.STEPS.clear();
            CreatorClient.door = -1;
            CreatorClient.changed();
        }));
    }

    private void layoutMap() {
        int mapX = LEFT + PAD * 2;
        int mapW = width - mapX - PAD - (manual() ? RIGHT + PAD : 0);
        map.bounds(mapX, TOP + 4, mapW, height - TOP - 4 - PAD - 14);
    }

    private void row(int x, int w, int y, String key, java.util.function.Supplier<String> value, IntConsumer step) {
        rows.add(new Row(Component.translatable("arcadia_dungeon.creator.field." + key), y, value));
        addRenderableWidget(new UiButton(x + w - 26, y, 12, BTN, Component.literal("<"), () -> {
            step.accept(-1);
            CreatorClient.changed();
        }));
        addRenderableWidget(new UiButton(x + w - 12, y, 12, BTN, Component.literal(">"), () -> {
            step.accept(1);
            CreatorClient.changed();
        }));
    }

    private boolean manual() {
        return CreatorClient.mode == CreatorSpec.Mode.MANUAL;
    }

    @Override
    public void tick() {
        CreatorPlan plan = CreatorClient.plan();
        for (int i = 0; i < 3; i++) {
            modes[i].selected(CreatorClient.mode.ordinal() == i);
        }
        boolean testing = plan != null && plan.testing();
        testButton.enabled(plan != null && plan.valid() && !testing);
        backButton.enabled(testing);
        saveButton.enabled(plan != null && plan.valid() && !CreatorClient.name.isBlank());
        deleteButton.enabled(plan != null && plan.saved().stream()
                .anyMatch(s -> s.id().equals(CreatedDungeon.idFor(CreatorClient.name))));
        levelButton.setMessage(map.levelText());
        undoButton.visible = manual();
        clearButton.visible = manual();
        if (!seedBox.getValue().equals(CreatorClient.seedText) && !seedBox.isFocused()) {
            seedBox.setValue(CreatorClient.seedText);
        }
        if (!nameBox.getValue().equals(CreatorClient.name) && !nameBox.isFocused()) {
            nameBox.setValue(CreatorClient.name);
        }
        for (Row row : rows) {
            String value = row.value.get();
            if (!value.equals(row.last)) {
                row.last = value;
                row.shown = Component.literal(value);
            }
        }
        if (plan != null) {
            status = plan.message().isEmpty()
                    ? Component.translatable("arcadia_dungeon.creator.status", plan.rooms().size(), plan.seed())
                    : CreatorClient.message(plan.message());
            statusColor = plan.answer() == CreatorPlan.REFUSED || !plan.valid() && !plan.message().isEmpty()
                    ? Theme.DANGER : plan.answer() == CreatorPlan.SAVED ? Theme.HEAL : Theme.TEXT_DIM;
        }
        layoutMap();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Draw.backdrop(g, width, height, 0.9f);
        CreatorPlan plan = CreatorClient.plan();
        Draw.glass(g, PAD, TOP, LEFT, height - TOP - PAD);
        g.drawString(font, title, PAD + 2, 8, Theme.WARM, false);
        int x = PAD + 4;
        for (Row row : rows) {
            g.drawString(font, row.label, x, row.y + 2, Theme.TEXT_DIM, false);
            Draw.line(g, font, row.shown, x + VALUE_X, row.y + 2, LEFT - VALUE_X - 8 - 30, Theme.TEXT);
        }
        g.drawString(font, SEED_LABEL, x, seedBox.getY() + 1, Theme.TEXT_DIM, false);
        g.drawString(font, NAME_LABEL, x, nameBox.getY() + 1, Theme.TEXT_DIM, false);
        Draw.hairline(g, x, nameBox.getY() - 5, LEFT - 8, Theme.COPPER_DIM);
        map.render(g, font, plan, mouseX, mouseY, Util.getMillis());
        Draw.line(g, font, status, LEFT + PAD * 2, height - PAD - 10, width - LEFT - PAD * 3, statusColor);
        if (manual()) {
            renderChoices(g, plan, mouseX, mouseY);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    private void renderChoices(GuiGraphics g, CreatorPlan plan, int mouseX, int mouseY) {
        int rx = width - PAD - RIGHT;
        Draw.glass(g, rx, TOP, RIGHT, height - TOP - PAD);
        int y = TOP + 6 + ROW + 2;
        if (plan == null || plan.door() < 0) {
            Draw.wrapped(g, font, Component.translatable("arcadia_dungeon.creator.pick_door"), rx + 4, y, RIGHT - 8,
                    Theme.TEXT_DIM, height - PAD);
            return;
        }
        if (choicesVersion != CreatorClient.version()) {
            choicesVersion = CreatorClient.version();
            choiceScroll = 0;
            choiceText = new Component[plan.choices().size()];
            for (int i = 0; i < choiceText.length; i++) {
                CreatorPlan.Choice c = plan.choices().get(i);
                choiceText[i] = Component.translatable("arcadia_dungeon.creator.choice",
                        plan.pieces().get(c.piece()).id(), c.rotation() * 90);
            }
        }
        if (choiceText.length == 0) {
            Draw.wrapped(g, font, Component.translatable("arcadia_dungeon.creator.no_choice"), rx + 4, y, RIGHT - 8,
                    Theme.DANGER, height - PAD);
            return;
        }
        int rowsShown = (height - PAD - y) / 12;
        for (int i = choiceScroll; i < choiceText.length && i - choiceScroll < rowsShown; i++) {
            int ry = y + (i - choiceScroll) * 12;
            boolean hover = mouseX >= rx + 2 && mouseX < rx + RIGHT - 2 && mouseY >= ry && mouseY < ry + 12;
            if (hover) {
                g.fill(rx + 2, ry, rx + RIGHT - 2, ry + 12, Theme.alpha(Theme.WARM, 0.18f));
            }
            Draw.line(g, font, choiceText[i], rx + 5, ry + 2, RIGHT - 10, hover ? Theme.WARM : Theme.TEXT);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) {
            return true;
        }
        CreatorPlan plan = CreatorClient.plan();
        if (plan == null || button != 0) {
            return false;
        }
        if (manual() && map.contains(mx, my)) {
            int door = map.doorAt(mx, my);
            if (door >= 0) {
                CreatorClient.door = door;
                UiSounds.click(1.1f);
                CreatorClient.changed();
                return true;
            }
        }
        int rx = width - PAD - RIGHT;
        int y = TOP + 6 + ROW + 2;
        if (manual() && plan.door() >= 0 && mx >= rx && mx < rx + RIGHT && my >= y) {
            int index = choiceScroll + (int) ((my - y) / 12);
            if (index >= 0 && index < plan.choices().size()) {
                UiSounds.click(1.2f);
                CreatorClient.addStep(plan.choices().get(index));
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (manual() && mx >= width - PAD - RIGHT) {
            choiceScroll = clamp(choiceScroll - (int) Math.signum(sy), 0, Math.max(0, choiceText.length - 1));
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---------------------------------------------------------------- choix de l'écran (aussi pour l'auto-test)

    /** Choisit une porte du plan (assemblage manuel). */
    public void pickDoor(int door) {
        CreatorClient.door = door;
        // Par la file des aperçus : envoyé dès que le serveur l'accepte (un clic juste après un aperçu serait perdu).
        CreatorClient.changed();
    }

    /** Pose le candidat {@code index} à la porte choisie. */
    public void pickChoice(int index) {
        CreatorPlan plan = CreatorClient.plan();
        if (plan != null && index >= 0 && index < plan.choices().size()) {
            CreatorClient.addStep(plan.choices().get(index));
        }
    }

    public void seed(String text) {
        seedBox.setValue(text);
    }

    private void loadSaved() {
        CreatorPlan plan = CreatorClient.plan();
        if (plan != null && !plan.saved().isEmpty()) {
            CreatorClient.name = plan.saved().get(Math.floorMod(savedIndex, plan.saved().size())).name();
            CreatorClient.send(CreatorAction.LOAD);
        }
    }

    private String savedName() {
        CreatorPlan plan = CreatorClient.plan();
        if (plan == null || plan.saved().isEmpty()) {
            return "-";
        }
        return plan.saved().get(Math.floorMod(savedIndex, plan.saved().size())).name();
    }

    private static List<String> kits() {
        CreatorPlan plan = CreatorClient.plan();
        return plan == null ? List.of() : plan.kits();
    }

    private static List<String> templates() {
        CreatorPlan plan = CreatorClient.plan();
        return plan == null ? List.of() : plan.templates();
    }

    /** Pièces du kit d'un type ({@code PieceKind.ordinal()}). */
    private static List<String> pieces(int kind) {
        CreatorPlan plan = CreatorClient.plan();
        List<String> out = new ArrayList<>();
        if (plan != null) {
            plan.pieces().stream().filter(p -> p.kind() == kind).forEach(p -> out.add(p.id()));
        }
        return out;
    }

    private static String cycle(List<String> values, String current, int step, boolean withKit) {
        List<String> all = new ArrayList<>();
        if (withKit) {
            all.add("");
        }
        all.addAll(values);
        if (all.isEmpty()) {
            return current;
        }
        int index = all.indexOf(current);
        return all.get(Math.floorMod(index + step, all.size()));
    }

    private static String count(int value) {
        return value == 0 ? Component.translatable("arcadia_dungeon.creator.kit_value").getString() : Integer.toString(value);
    }

    private static String piece(String id) {
        return id.isEmpty() ? Component.translatable("arcadia_dungeon.creator.kit_value").getString() : id;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
