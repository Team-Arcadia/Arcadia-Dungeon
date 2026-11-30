package com.arcadia.dungeon.client.dialogue;

import com.arcadia.dungeon.client.ui.Anim;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiSounds;
import com.arcadia.dungeon.core.dialogue.Expression;
import com.arcadia.dungeon.net.DialogueReply;
import com.arcadia.dungeon.net.DialogueState;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Dialogue avec un personnage : boîte en bas de l'écran (le monde reste visible, sans pause), répliques écrites
 * lettre par lettre ; clic, Espace ou Entrée accélèrent puis passent ; les choix (2 à 4) apparaissent au-dessus de la
 * boîte, à droite, et se prennent au clavier (1 à 4, flèches, Entrée) ou à la souris. Échap quitte. Case « aller droit
 * au but » en bas de la boîte. Le serveur juge chaque réponse.
 */
public final class DialogueScreen extends Screen {

    private static final int CHOICE_H = 17;
    private static final int OPEN_MS = 220;

    private DialogueState state;
    private final Typewriter text = new Typewriter();
    private final List<Component> choices = new ArrayList<>();
    private int line;
    private int selected;
    private long openedAt;
    private long choicesAt;
    private DialogueBox.Layout layout;
    private int lastMouseX = -1;
    private int lastMouseY = -1;

    DialogueScreen(DialogueState state) {
        super(Component.empty());
        this.state = state;
        openedAt = Anim.now();
    }

    @Override
    protected void init() {
        layout = DialogueBox.Layout.of(width, height);
        if (choices.isEmpty() && text.lines().isEmpty()) {
            load(state);
        } else {
            startLine();
        }
    }

    /** Nouveau nœud reçu : première réplique, choix préparés. */
    void load(DialogueState next) {
        state = next;
        line = 0;
        selected = 0;
        choicesAt = 0;
        choices.clear();
        for (DialogueState.Choice choice : next.choices()) {
            choices.add(DialogueClient.text(choice.text(), choice.fallback()));
        }
        if (layout != null) {
            startLine();
        }
    }

    private void startLine() {
        if (state.lines().isEmpty()) {
            return;
        }
        DialogueState.Line current = state.lines().get(Math.min(line, state.lines().size() - 1));
        text.start(font, DialogueClient.text(current.text(), current.fallback()), layout.textW(), state.voice(),
                Anim.now());
    }

    private boolean lastLine() {
        return line >= state.lines().size() - 1;
    }

    private boolean showingChoices() {
        return lastLine() && text.done() && !choices.isEmpty();
    }

    // ---------------------------------------------------------------- rendu

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Pas de flou : le monde reste visible ; le bas de l'écran s'assombrit sous la boîte.
        g.fillGradient(0, height * 2 / 3, width, height, 0x00000000, 0x90000000);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        long now = Anim.now();
        text.update(now);
        float open = Anim.easeOut(Anim.progress(openedAt, OPEN_MS));
        DialogueState.Line current = state.lines().isEmpty() ? null
                : state.lines().get(Math.min(line, state.lines().size() - 1));
        Expression expression = current == null ? Expression.NEUTRAL : Expression.byOrdinal(current.expression());
        Component name = Component.translatable(state.name());
        boolean more = !lastLine() || choices.isEmpty();
        DialogueBox.render(g, font, layout, state.speaker(), name, expression, text, now, open, more);
        if (showingChoices()) {
            if (choicesAt == 0) {
                choicesAt = now;
            }
            if (mouseX != lastMouseX || mouseY != lastMouseY) {
                int hover = choiceAt(mouseX, mouseY);
                if (hover >= 0 && hover != selected) {
                    selected = hover;
                    UiSounds.tick(1.6f);
                }
            }
            renderChoices(g, now);
        }
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        renderFooter(g, mouseX, mouseY, open);
    }

    /** Rectangle du choix {@code i} : x, y, largeur. */
    private int[] choiceBox(int i) {
        int w = 0;
        for (Component choice : choices) {
            w = Math.max(w, font.width(choice));
        }
        w = Math.min(layout.w() - 40, w + 34);
        int x = layout.x() + layout.w() - w - 6;
        int y = layout.y() - 10 - (choices.size() - i) * (CHOICE_H + 3);
        return new int[] {x, y, w};
    }

    private int choiceAt(double mx, double my) {
        if (!showingChoices()) {
            return -1;
        }
        for (int i = 0; i < choices.size(); i++) {
            int[] b = choiceBox(i);
            if (mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + CHOICE_H) {
                return i;
            }
        }
        return -1;
    }

    private void renderChoices(GuiGraphics g, long now) {
        int accent = Portraits.color(state.speaker());
        for (int i = 0; i < choices.size(); i++) {
            // entrée en cascade
            float k = Anim.easeOutBack(Anim.progress(choicesAt + i * 45L, 200));
            if (k <= 0.01f) {
                continue;
            }
            int[] b = choiceBox(i);
            int x = b[0] + Math.round((1 - k) * 18);
            int y = b[1];
            int w = b[2];
            boolean on = i == selected;
            float a = Math.min(1, k);
            g.fillGradient(x, y, x + w, y + CHOICE_H, Theme.alpha(on ? 0xF0262A30 : 0xE60E131D, a),
                    Theme.alpha(on ? 0xF0161A22 : 0xE6080B12, a));
            if (on) {
                Draw.fillGradientH(g, x + 1, y + 1, x + w / 2, y + CHOICE_H - 1, Theme.alpha(accent, 0.22f * a), 0);
            }
            g.renderOutline(x, y, w, CHOICE_H, Theme.alpha(on ? DialogueBox.BRASS : DialogueBox.BRASS_DARK, a));
            // gemme numérotée
            int gx = x + 9;
            int gy = y + CHOICE_H / 2;
            Draw.diamond(g, gx, gy, 6, Theme.alpha(on ? DialogueBox.BRASS : DialogueBox.BRASS_DARK, a), true);
            Draw.diamond(g, gx, gy, 5, Theme.alpha(0xFF0B0E16, a), true);
            String key = String.valueOf(i + 1);
            g.drawString(font, key, gx - font.width(key) / 2 + 1, gy - 3,
                    Theme.alpha(on ? DialogueBox.CRYSTAL_LIGHT : Theme.TEXT_DIM, a), false);
            int tx = x + 20;
            if (on) {
                tx += Math.round(2 * (float) Math.abs(Math.sin(now / 260.0)));
            }
            Draw.line(g, font, choices.get(i), tx, y + 5, w - 26, Theme.alpha(on ? Theme.WARM : Theme.TEXT, a));
        }
    }

    /** Aide et case « aller droit au but » sous le texte. */
    private void renderFooter(GuiGraphics g, int mouseX, int mouseY, float open) {
        int y = layout.y() + layout.h() - 13;
        Component hint = Component.translatable(showingChoices() ? "arcadia_dungeon.dialogue.keys"
                : "arcadia_dungeon.dialogue.skip");
        int[] box = directBox();
        int a = Math.round(open * 255);
        if (a < 10) {
            return;
        }
        Draw.line(g, font, hint, layout.textX(), y, box[0] - layout.textX() - 8, Theme.alpha(Theme.TEXT_FAINT, open));
        boolean hover = mouseX >= box[0] && mouseX < box[0] + box[2] && mouseY >= box[1] - 2 && mouseY < box[1] + 10;
        int c = hover ? Theme.WARM : Theme.TEXT_DIM;
        g.renderOutline(box[0], box[1], 8, 8, Theme.alpha(hover ? DialogueBox.BRASS : DialogueBox.BRASS_DARK, open));
        if (DialogueClient.direct()) {
            g.fill(box[0] + 2, box[1] + 2, box[0] + 6, box[1] + 6, Theme.alpha(DialogueBox.CRYSTAL, open));
        }
        g.drawString(font, Component.translatable("arcadia_dungeon.dialogue.direct"), box[0] + 11, box[1],
                Theme.alpha(c, open), false);
        if (hover) {
            g.renderTooltip(font, font.split(Component.translatable("arcadia_dungeon.dialogue.direct.hint"), 200),
                    mouseX, mouseY);
        }
    }

    /** Case à cocher : x, y, largeur avec son texte. */
    private int[] directBox() {
        Component label = Component.translatable("arcadia_dungeon.dialogue.direct");
        int w = 11 + font.width(label);
        return new int[] {layout.x() + layout.w() - w - 24, layout.y() + layout.h() - 13, w};
    }

    // ---------------------------------------------------------------- entrées

    /** Accélère, passe à la réplique suivante, valide le choix, ou demande la suite au serveur. */
    private void advance() {
        if (!text.done()) {
            text.finish();
            return;
        }
        if (!lastLine()) {
            line++;
            startLine();
            UiSounds.click(1.5f);
            return;
        }
        if (!choices.isEmpty()) {
            choose(selected);
            return;
        }
        if (DialogueClient.reply(state.more() ? DialogueReply.NEXT : DialogueReply.CLOSE, 0)) {
            UiSounds.click(1.3f);
            if (!state.more()) {
                onCloseQuiet();
            }
        }
    }

    private void choose(int index) {
        if (index >= 0 && index < choices.size() && showingChoices() && DialogueClient.reply(DialogueReply.CHOOSE,
                index)) {
            selected = index;
            UiSounds.click(1.0f);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }
        int[] box = directBox();
        if (mouseX >= box[0] && mouseX < box[0] + box[2] && mouseY >= box[1] - 2 && mouseY < box[1] + 10) {
            DialogueClient.direct(!DialogueClient.direct());
            UiSounds.click(1.2f);
            return true;
        }
        int choice = choiceAt(mouseX, mouseY);
        if (choice >= 0) {
            choose(choice);
            return true;
        }
        if (!showingChoices()) {
            advance();
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER
                || key == GLFW.GLFW_KEY_E) {
            advance();
            return true;
        }
        if (showingChoices()) {
            if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_4) {
                choose(key - GLFW.GLFW_KEY_1);
                return true;
            }
            int step = key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_W ? -1
                    : key == GLFW.GLFW_KEY_DOWN || key == GLFW.GLFW_KEY_S ? 1 : 0;
            if (step != 0) {
                selected = Math.floorMod(selected + step, choices.size());
                UiSounds.tick(1.6f);
                return true;
            }
        }
        return super.keyPressed(key, scan, modifiers);
    }

    /** Échap : le serveur ferme le dialogue (il est retenu comme vu). */
    @Override
    public void onClose() {
        DialogueClient.reply(DialogueReply.CLOSE, 0);
        onCloseQuiet();
    }

    private void onCloseQuiet() {
        if (minecraft != null) {
            minecraft.setScreen(null);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---------------------------------------------------------------- auto-test

    /** Réplique affichée, choix sélectionné (auto-test). */
    public int line() {
        return line;
    }

    public int choiceCount() {
        return choices.size();
    }

    public String speaker() {
        return state.speaker();
    }

    /** Son de voix de la réplique, vide : muet (auto-test). */
    public String voiceSound() {
        return text.voice() == null ? "" : text.voice().toString();
    }

    /** Termine l'écriture et va à la dernière réplique (auto-test : choix visibles). */
    public void skipToChoices() {
        line = Math.max(0, state.lines().size() - 1);
        startLine();
        text.finish();
    }

    /** Écrit la réplique en cours jusqu'à la moitié (auto-test : capture pendant l'écriture). */
    public void finishTyping() {
        text.finish();
    }

    public void select(int index) {
        selected = Math.max(0, Math.min(choices.size() - 1, index));
    }

    /** Passe une étape comme un clic (auto-test). */
    public void click() {
        advance();
    }
}
