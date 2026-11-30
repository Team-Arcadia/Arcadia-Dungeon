package com.arcadia.dungeon.client.dialogue;

import com.arcadia.dungeon.net.DialogueReply;
import com.arcadia.dungeon.net.DialogueState;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Côté client des dialogues : ouvre l'écran à la réception d'un nœud, le ferme à la fin, lance les scènes de boss ;
 * envoie les réponses, une à la fois (on attend la réponse du serveur, une seconde au plus).
 */
public final class DialogueClient {

    private static final long RESEND_MS = 1000;
    private static int session = -1;
    private static boolean waiting;
    private static long sentAt;
    private static boolean direct;

    private DialogueClient() {}

    public static void register() {
        DialogueOverlay.register();
    }

    public static void receive(DialogueState state) {
        Minecraft minecraft = Minecraft.getInstance();
        switch (state.mode()) {
            case DialogueState.CLOSE -> {
                waiting = false;
                session = -1;
                if (minecraft.screen instanceof DialogueScreen) {
                    minecraft.setScreen(null);
                }
            }
            case DialogueState.TALK -> {
                waiting = false;
                session = state.session();
                direct = state.direct();
                if (minecraft.screen instanceof DialogueScreen screen) {
                    screen.load(state);
                } else {
                    minecraft.setScreen(new DialogueScreen(state));
                }
            }
            case DialogueState.SCENE -> DialogueOverlay.play(state);
            default -> {}
        }
    }

    /** Réponse au nœud affiché ; ignorée tant que la précédente attend (sauf fermeture). */
    static boolean reply(int action, int index) {
        long now = System.currentTimeMillis();
        if (session < 0 || action != DialogueReply.CLOSE && waiting && now - sentAt < RESEND_MS) {
            return false;
        }
        waiting = action != DialogueReply.CLOSE;
        sentAt = now;
        PacketDistributor.sendToServer(new DialogueReply(action, index, session));
        if (action == DialogueReply.CLOSE) {
            session = -1;
        }
        return true;
    }

    static boolean waiting() {
        return waiting && System.currentTimeMillis() - sentAt < RESEND_MS;
    }

    public static boolean direct() {
        return direct;
    }

    public static void direct(boolean value) {
        direct = value;
        PacketDistributor.sendToServer(new DialogueReply(DialogueReply.DIRECT, value ? 1 : 0, 0));
    }

    /** Texte d'une clé, avec le repli du serveur. */
    static Component text(String key, String fallback) {
        return fallback.isEmpty() ? Component.translatable(key) : Component.translatableWithFallback(key, fallback);
    }

    public static void clear() {
        session = -1;
        waiting = false;
        DialogueOverlay.stop();
    }
}
