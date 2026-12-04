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

    /** Équipement de donjon du joueur. */
    default void gearState(GearState state) {}

    /** Talents de la classe choisie. */
    default void talentState(TalentState state) {}

    /** Boutique du marchand (lieu central). */
    default void shopState(ShopState state) {}

    /** Dialogue avec un personnage (nœud, fin) ou scène d'intro de boss. */
    default void dialogueState(DialogueState state) {}

    /** Journal de quêtes, avec une notification éventuelle. */
    default void questState(QuestState state) {}

    /** Menu d'administration des quêtes et dialogues (opérateurs). */
    default void adminState(AdminState state) {}

    /** Sections Ennemis et Donjons du menu d'administration (opérateurs). */
    default void contentState(ContentState state) {}

    /** État de l'éditeur de salles (opérateurs). */
    default void editorState(EditorState state) {}

    /** Écran Butin du menu d'administration (opérateurs). */
    default void lootAdminState(LootAdminState state) {}

    /** Réponse courte d'un écran d'administration (refus, simulation) : seul le dernier état reçu change. */
    default void adminReply(AdminReply reply) {}

    /** Butin d'un coffre de donjon (ouverture, puis après chaque prise). */
    default void chestLoot(ChestLootState state) {}

    /** Étape du voyage dans la brume (cinématique du sceptre). */
    default void mistScene(MistScene scene) {}

    /** Morceau d'un modèle publié par le serveur (ou son retrait). */
    default void modelChunk(ModelChunk chunk) {}

    /** Page du manifeste des modèles et clips publiés. */
    default void modelManifest(ModelManifest manifest) {}

    /** Morceau d'un clip d'animation publié par le serveur (ou son retrait). */
    default void animSync(AnimSync chunk) {}

    /** Morceau d'un effet en données publié (ou son retrait). */
    default void fxSync(FxSync chunk) {}

    /** Réponse à la publication ou au retrait d'un effet. */
    default void fxResult(FxResult result) {}

    /** Réponse du serveur à une publication de modèle. */
    default void modelResult(ModelResult result) {}

    /** Versions précédentes d'un modèle (Atelier, staff). */
    default void modelHistory(ModelHistoryList list) {}

    /** Ouverture de l'Atelier de modèles demandée par la commande. */
    default void atelierOpen(String id) {}

    /** Message d'éditeur ignoré par une garde (trop tôt, permission, trop gros, invalide). */
    default void guardNotice(GuardNotice notice) {}

    /** Résultat structuré d'une commande du mod (clé de traduction et arguments). */
    default void commandResult(CommandResult result) {}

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
