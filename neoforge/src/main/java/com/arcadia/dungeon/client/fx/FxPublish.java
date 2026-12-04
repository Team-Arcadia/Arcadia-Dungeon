package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.net.FxResult;
import com.arcadia.dungeon.net.FxUpload;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayDeque;
import java.util.function.Consumer;

/**
 * Publication d'effets en données depuis ce client (staff) : les morceaux partent un tous les deux ticks, une
 * publication du même effet encore en attente est remplacée ; la réponse du serveur ({@link FxResult}) arrive par
 * {@link #onResult}, son refus traduit dans la langue de ce client. Le serveur juge la permission. Thread client.
 */
public final class FxPublish {

    private static final ArrayDeque<FxUpload> OUTGOING = new ArrayDeque<>();
    private static int pause;
    private static FxResult last;
    private static Consumer<FxResult> listener;

    private FxPublish() {}

    public static void publish(String id, byte[] json) {
        OUTGOING.removeIf(upload -> upload.id().equals(id));
        OUTGOING.addAll(FxUpload.split(id, json));
    }

    /** Demande le retrait de l'effet publié (l'effet livré revient s'il existe). */
    public static void reset(String id) {
        OUTGOING.removeIf(upload -> upload.id().equals(id));
        OUTGOING.add(FxUpload.reset(id));
    }

    public static boolean sending() {
        return !OUTGOING.isEmpty();
    }

    public static FxResult lastResult() {
        return last;
    }

    /** Écran ou outil qui veut les réponses ({@code null} pour se retirer). */
    public static void onResult(Consumer<FxResult> value) {
        listener = value;
    }

    public static void result(FxResult received) {
        last = received.ok() ? received : new FxResult(received.id(), received.reset(),
                com.arcadia.dungeon.model.Problems.text(received.problem()));
        if (listener != null) {
            listener.accept(last);
        }
    }

    static void tick() {
        if (!OUTGOING.isEmpty() && --pause <= 0 && Minecraft.getInstance().getConnection() != null) {
            PacketDistributor.sendToServer(OUTGOING.poll());
            pause = 2;
        }
    }

    static void clear() {
        OUTGOING.clear();
        last = null;
    }
}
