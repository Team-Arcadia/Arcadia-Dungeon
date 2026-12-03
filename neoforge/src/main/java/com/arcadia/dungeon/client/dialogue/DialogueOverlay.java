package com.arcadia.dungeon.client.dialogue;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.fx.BossIntro;
import com.arcadia.dungeon.client.ui.Anim;
import com.arcadia.dungeon.core.dialogue.Expression;
import com.arcadia.dungeon.net.DialogueState;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/**
 * Scène sans choix jouée par-dessus le jeu (intro de boss, pendant la caméra d'intro qu'elle prolonge) : chaque
 * réplique s'écrit puis reste affichée, {@link DialogueState#SCENE_LINE_TICKS} ticks en tout ; clic gauche ou Espace
 * accélèrent puis passent à la suivante. La scène s'arrête seule à la fin, au changement de monde ou à la déconnexion.
 */
public final class DialogueOverlay {

    public static final ResourceLocation LAYER = ArcadiaDungeon.id("dialogue_scene");
    private static final long LINE_MS = DialogueState.SCENE_LINE_TICKS * 50L;
    private static final int FADE_MS = 220;

    private static final Typewriter TEXT = new Typewriter();
    private static DialogueState scene;
    private static int line;
    private static long lineAt;
    private static long startedAt;
    private static boolean pendingLine;

    private DialogueOverlay() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(DialogueOverlay::key);
        NeoForge.EVENT_BUS.addListener(DialogueOverlay::mouse);
    }

    /** Couche d'interface (enregistrée par le client du mod). */
    public static void registerLayer(RegisterGuiLayersEvent event) {
        event.registerAboveAll(LAYER, DialogueOverlay::render);
    }

    public static boolean active() {
        return scene != null;
    }

    /** Scène reçue mais retenue : la caméra libre de l'introduction du boss joue d'abord. */
    private static boolean held() {
        return BossIntro.staging();
    }

    static void play(DialogueState state) {
        if (state.lines().isEmpty()) {
            return;
        }
        scene = state;
        line = 0;
        startedAt = Anim.now();
        pendingLine = true;
        BossIntro.extend(state.lines().size() * DialogueState.SCENE_LINE_TICKS);
    }

    public static void stop() {
        scene = null;
    }

    private static void startLine(long now) {
        DialogueState.Line current = scene.lines().get(line);
        DialogueBox.Layout l = layout();
        TEXT.start(Minecraft.getInstance().font, DialogueClient.text(current.text(), current.fallback()), l.textW(),
                scene.voice(), now);
        TEXT.fitIn((int) (LINE_MS * 0.6));
        lineAt = now;
        pendingLine = false;
    }

    private static DialogueBox.Layout layout() {
        var window = Minecraft.getInstance().getWindow();
        return DialogueBox.Layout.of(window.getGuiScaledWidth(), window.getGuiScaledHeight());
    }

    /** Accélère la réplique en cours, ou passe à la suivante. */
    private static void advance() {
        if (scene == null || pendingLine) {
            return;
        }
        if (!TEXT.done()) {
            TEXT.finish();
        } else {
            next(Anim.now());
        }
    }

    private static void next(long now) {
        if (++line >= scene.lines().size()) {
            stop();
            return;
        }
        startLine(now);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        if (scene == null) {
            return;
        }
        if (minecraft.player == null || minecraft.level == null) {
            stop();
            return;
        }
        long now = Anim.now();
        if (held()) {
            // La boîte s'ouvrira à la fin de la mise en scène, première réplique à écrire.
            startedAt = now;
            line = 0;
            pendingLine = true;
            return;
        }
        if (pendingLine) {
            startLine(now);
        }
        TEXT.update(now);
        if (now - lineAt >= LINE_MS && TEXT.done()) {
            next(now);
            if (scene == null) {
                return;
            }
        }
        DialogueState.Line current = scene.lines().get(line);
        float open = Anim.easeOut(Anim.progress(startedAt, FADE_MS));
        boolean last = line == scene.lines().size() - 1;
        float close = last ? Math.min(1, Math.max(0, (LINE_MS - (now - lineAt)) / (float) FADE_MS)) : 1;
        DialogueBox.render(g, minecraft.font, layout(), scene.speaker(), Component.translatable(scene.name()),
                Expression.byOrdinal(current.expression()), TEXT, now, Math.min(open, close), !last);
    }

    private static void key(InputEvent.Key event) {
        if (held()) {
            // Même touche que pour une réplique : passe la mise en scène.
            if (event.getAction() == GLFW.GLFW_PRESS && Minecraft.getInstance().screen == null
                    && (event.getKey() == GLFW.GLFW_KEY_SPACE || event.getKey() == GLFW.GLFW_KEY_ENTER)) {
                BossIntro.skipStaged();
            }
            return;
        }
        if (scene != null && event.getAction() == GLFW.GLFW_PRESS && Minecraft.getInstance().screen == null
                && (event.getKey() == GLFW.GLFW_KEY_SPACE || event.getKey() == GLFW.GLFW_KEY_ENTER)) {
            advance();
        }
    }

    private static void mouse(InputEvent.MouseButton.Pre event) {
        if (held()) {
            if (event.getAction() == GLFW.GLFW_PRESS && event.getButton() == GLFW.GLFW_MOUSE_BUTTON_LEFT
                    && Minecraft.getInstance().screen == null) {
                BossIntro.skipStaged();
                event.setCanceled(true);
            }
            return;
        }
        if (scene != null && event.getAction() == GLFW.GLFW_PRESS && event.getButton() == GLFW.GLFW_MOUSE_BUTTON_LEFT
                && Minecraft.getInstance().screen == null) {
            advance();
            event.setCanceled(true);
        }
    }

    // ---------------------------------------------------------------- auto-test

    /** Réplique jouée (auto-test). */
    /** Son de voix de la scène, vide : muet (auto-test). */
    public static String voiceSound() {
        return TEXT.voice() == null ? "" : TEXT.voice().toString();
    }

    public static int line() {
        return line;
    }

    /** Personnage de la scène en cours, vide sans scène (auto-test). */
    public static String speaker() {
        return scene == null ? "" : scene.speaker();
    }

    /** Vrai si la boîte de la scène est à l'écran (pas retenue par une mise en scène) (auto-test). */
    public static boolean shown() {
        return scene != null && !held() && !pendingLine;
    }

    /** Termine l'écriture de la réplique en cours (auto-test). */
    public static void finishTyping() {
        if (scene != null && !pendingLine) {
            TEXT.finish();
        }
    }

    /** Passe à la réplique suivante comme un clic (auto-test). */
    public static void click() {
        advance();
    }
}
