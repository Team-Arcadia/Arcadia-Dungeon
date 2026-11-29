package com.arcadia.dungeon.net;

/**
 * Où vont les messages reçus par le client. Le paquet {@code client} y branche son implémentation ;
 * le code commun ne nomme ainsi aucune classe cliente (serveur dédié sans risque).
 */
public interface ClientSink {

    ClientSink NONE = new ClientSink() {};

    default void hubState(HubState state) {}

    default void runHud(RunHud hud) {}

    default void runResult(RunResultPayload result) {}

    default void skillFx(SkillFx fx) {}

    /** État de l'éditeur de salles (opérateurs). */
    default void editorState(EditorState state) {}

    static ClientSink get() {
        return Holder.sink;
    }

    static void set(ClientSink sink) {
        Holder.sink = sink;
    }

    final class Holder {
        private static volatile ClientSink sink = NONE;

        private Holder() {}
    }
}
