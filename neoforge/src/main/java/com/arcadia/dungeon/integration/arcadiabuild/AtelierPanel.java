package com.arcadia.dungeon.integration.arcadiabuild;

import com.arcadia.dungeon.client.atelier.AtelierClient;
import com.arcadia.dungeon.client.atelier.AtelierInGame;
import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.core.model.ModelDefinition;
import fr.arcadia.build.api.ImGuiOptions;
import fr.arcadia.build.api.ToolActions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Panneau de l'Atelier de modèles dans ArcadiaBuild, commun aux options de l'outil et à la fenêtre du menu
 * Fenêtre &gt; Outils : recherche, choix d'un modèle (état et mesures sous la liste), « Ouvrir dans l'Atelier » et
 * « Tous les modèles ». La façade d'ArcadiaBuild ne donne ni couleur ni dessin libre : l'allure est la sienne, seuls
 * l'ordre, les groupes et la longueur des libellés suivent la charte de l'Atelier.
 * L'ouverture est demandée au serveur ({@link ToolActions}, puis permission {@code arcadia_dungeon.models.edit}) ;
 * sa réponse ouvre l'écran. Les méthodes publiques sont aussi appelées par l'auto-test client.
 */
public final class AtelierPanel {

    /** États relus au plus toutes les deux secondes (un brouillon est un fichier). */
    private static final long REOPEN_MS = 1000;
    private static long seenAt;
    private static int builtDrafts = -1;
    private static int builtCount = -1;
    private static final String K = "arcadia_dungeon.atelier.";

    private static final String[] IN_GAME = {"spawn", "playat", "stop", "despawn"};

    private static String chosenId = "";
    private static String filter = "";
    private static String builtFilter = "";
    private static List<String> ids = List.of();
    /** Modèles retenus par la recherche, leur nom dans la liste déroulante et leur état. */
    private static List<String> shown = List.of();
    private static List<String> names = List.of();
    private static List<String> states = List.of();
    private static long builtAt;

    private AtelierPanel() {}

    /**
     * Même ordre que l'écran d'accueil de l'Atelier : recherche, modèle, son état et ses mesures sur une ligne à
     * part (le nom de la liste reste court), puis l'action principale et « Tous les modèles ».
     */
    static void render(ImGuiOptions ui) {
        ui.section(K + "build.group");
        ui.label(K + "build.lead");
        refresh();
        if (!ids.isEmpty()) {
            filter = ui.inputText(K + "search", filter, 32);
            refresh();
            if (shown.isEmpty()) {
                ui.label(K + "empty");
            } else {
                int index = shown.indexOf(chosenId);
                if (index < 0) {
                    // Le modèle choisi ne passe plus la recherche : le premier retenu le remplace.
                    index = 0;
                }
                index = Math.max(0, Math.min(ui.comboRaw(K + "build.model", index, names), shown.size() - 1));
                chosenId = shown.get(index);
                ui.text(states.get(index));
                ModelDefinition model = ModelLibrary.definition(chosenId);
                if (model != null) {
                    ui.text(I18n.get(K + "counts", model.bones().size(), model.cubeCount(), model.textureWidth(),
                            model.textureHeight()));
                }
                if (ui.button(K + "open")) {
                    openChosen();
                }
                inGame(ui);
            }
        }
        ui.endSection();
        ui.separator();
        if (ui.smallButton(K + "build.list")) {
            open("");
        }
    }

    /**
     * Actions en jeu, écran fermé : mannequin du modèle choisi, dernier état joué depuis l'Atelier rejoué sur la
     * cible regardée, arrêt, retrait des mannequins. Le résultat structuré du serveur s'affiche dessous.
     */
    private static void inGame(ImGuiOptions ui) {
        if (!AtelierInGame.allowed()) {
            return;
        }
        ui.separator();
        ui.text(I18n.get(K + "build.ingame", AtelierInGame.lastState().isEmpty() ? "idle"
                : AtelierInGame.lastState()));
        for (String action : IN_GAME) {
            if (ui.smallButton(K + "ingame." + action)) {
                AtelierInGame.fromPanel(action, chosenId);
            }
        }
        String last = AtelierInGame.lastText();
        if (!last.isEmpty()) {
            ui.text(last);
        }
    }

    private static void refresh() {
        long now = System.currentTimeMillis();
        // Relu à l'ouverture du panneau, quand un brouillon est écrit ou retiré, ou quand la liste change : jamais
        // de test de fichier à chaque image.
        boolean reopened = now - seenAt > REOPEN_MS;
        seenAt = now;
        int drafts = AtelierClient.draftChanges();
        int count = ModelLibrary.generation();
        if (!reopened && drafts == builtDrafts && count == builtCount && filter.equals(builtFilter)) {
            return;
        }
        List<String> all = ModelLibrary.ids();
        builtDrafts = drafts;
        builtCount = count;
        builtAt = now;
        builtFilter = filter;
        String wanted = filter.toLowerCase(Locale.ROOT).strip();
        List<String> kept = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        List<String> marks = new ArrayList<>();
        for (String id : all) {
            if (!wanted.isEmpty() && !id.contains(wanted)) {
                continue;
            }
            boolean draft = AtelierClient.hasDraft(id);
            String state = draft ? "draft" : ModelLibrary.overridden(id) ? "changed" : "default";
            kept.add(id);
            // Nom court dans la liste : l'état est écrit en entier sous elle, un astérisque signale un brouillon.
            labels.add(draft ? id + " *" : id);
            marks.add(I18n.get(K + "state." + state));
        }
        ids = List.copyOf(all);
        shown = kept;
        names = labels;
        states = marks;
    }

    /** Modèle choisi dans le panneau (le premier au départ), vide s'il n'y en a aucun. */
    public static String chosen() {
        refresh();
        return ids.isEmpty() ? "" : ids.contains(chosenId) ? chosenId : ids.get(0);
    }

    /** Choisit un modèle dans le panneau ; faux s'il est inconnu. */
    public static boolean choose(String id) {
        refresh();
        boolean known = ids.contains(id);
        if (known) {
            chosenId = id;
            if (!shown.contains(id)) {
                // Choix imposé hors de la recherche en cours : elle est effacée pour qu'il reste affiché.
                filter = "";
            }
        }
        return known;
    }

    /** Demande l'ouverture du modèle choisi (bouton du panneau, clic de l'outil). */
    public static boolean openChosen() {
        String id = chosen();
        return !id.isEmpty() && open(id);
    }

    /** Demande au serveur d'ouvrir l'Atelier : un modèle, ou la liste si l'identifiant est vide. */
    public static boolean open(String id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return false;
        }
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        return ToolActions.send(ArcadiaBuildIntegration.ATELIER, mc.player.blockPosition(), tag);
    }
}
