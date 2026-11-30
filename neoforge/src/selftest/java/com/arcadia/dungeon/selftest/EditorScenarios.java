package com.arcadia.dungeon.selftest;

import static com.arcadia.dungeon.selftest.Scenarios.*;

import com.arcadia.dungeon.editor.EditorAnswer;
import com.arcadia.dungeon.integration.arcadiabuild.ArcadiaBuildIntegration;
import com.arcadia.dungeon.integration.arcadiabuild.DungeonEditorMode;
import com.google.gson.JsonObject;
import fr.arcadia.build.api.Editor;
import fr.arcadia.build.api.EditorModes;
import fr.arcadia.build.api.Toolbars;
import fr.arcadia.build.api.WindowRegistry;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

/**
 * Scénarios de l'éditeur de donjon (suite de {@link Scenarios}) : bascule du mode par le menu, pose et retrait
 * de marqueurs par les outils, changement de pièce et garde des modifications non enregistrées, enregistrement
 * dans le datapack du monde, sortie du mode. Les aides communes sont celles de {@link Scenarios}.
 */
final class EditorScenarios {

    private EditorScenarios() {}

    // ---------------------------------------------------------------- 1. entrée dans le mode

    private static final ResourceLocation MARKER_WINDOW = ResourceLocation.fromNamespaceAndPath("arcadia_dungeon", "editor_marker_window");

    static Scenario mode() {
        Scenario s = new Scenario("mode");
        s.check("mode enregistré et listé dans Éditeur > Mode", () -> {
                    var mode = EditorModes.get(DungeonEditorMode.ID).orElse(null);
                    if (mode == null) {
                        return "mode absent";
                    }
                    return mode.inMenu() && mode.hasBar() && mode.toolbar() != null ? null : "inMenu/hasBar/toolbar faux";
                })
                .act("ouvrir l'éditeur d'ArcadiaBuild", Editor::open)
                .until("éditeur ouvert", 60, Editor::isOpen)
                .waitTicks(30)
                .act("profil de barre d'outils du joueur", () -> profileBefore = Toolbars.activeProfile())
                .expect("profil du joueur affiché", () -> !Toolbars.modeLayoutActive(), () -> "profil du mode déjà là")
                .shot("editeur-normal")
                .act("Éditeur > Mode > Éditeur de donjon (ce qu'appelle l'entrée du menu)", () -> {
                    SelfTest.note("le menu Éditeur > Mode n'est pas cliqué : l'auto-test appelle EditorMode.onMenuEnter / onMenuExit, ce qu'appelle l'entrée du menu");
                    EditorModes.get(DungeonEditorMode.ID).orElseThrow().onMenuEnter();
                })
                .expect("mode actif tout de suite", Scenarios::inMode, () -> "mode inactif")
                .until("session ouverte sur la pièce par défaut", 400, Scenarios::sessionOpen)
                .check("session côté serveur : première pièce du kit par défaut", () -> {
                    Seen seen = serverSession();
                    return seen != null && seen.piece().equals(PIECES.get(0)) ? null : "serveur : " + seen;
                })
                .then(x -> arrived(x, "arrivée dans l'atelier"))
                .check("profil « Éditeur de donjon » posé sur la barre d'outils", () -> {
                    String name = I18n.get("arcadia_dungeon.editor.toolbar.profile");
                    List<String> tools = Toolbars.tools();
                    List<String> need = List.of(ArcadiaBuildIntegration.MARKER.toString(), ArcadiaBuildIntegration.LINK.toString(),
                            ArcadiaBuildIntegration.REMOVE.toString(), ArcadiaBuildIntegration.MOVE.toString(),
                            "arcadiabuild:box_select", "arcadiabuild:floodfill", "arcadiabuild:erase", "arcadiabuild:clone");
                    if (!Toolbars.modeLayoutActive() || !Toolbars.activeProfile().equals(name)) {
                        return "profil actif " + Toolbars.activeProfile();
                    }
                    if (!tools.containsAll(need)) {
                        return "outils " + tools;
                    }
                    return tools.contains("arcadiabuild:smooth") ? "outil de sculpture présent : " + tools : null;
                })
                .check("icônes des outils du donjon résolues (pas l'engrenage de repli)", () -> {
                    List<String> missing = new java.util.ArrayList<>();
                    for (ResourceLocation id : List.of(ArcadiaBuildIntegration.MARKER, ArcadiaBuildIntegration.LINK,
                            ArcadiaBuildIntegration.REMOVE, ArcadiaBuildIntegration.MOVE)) {
                        if (!Toolbars.hasIcon(id)) {
                            missing.add(id.toString());
                        }
                    }
                    return missing.isEmpty() ? null : "sans icône : " + missing;
                })
                .act("joueur au-dessus du milieu de la pièce", Scenarios::standInPiece)
                .waitTicks(40)
                .act("outil de départ : ArcadiaBuild garde le dernier outil utilisé, on part d'un autre que Marqueur", () ->
                        Editor.selectTool(ResourceLocation.parse("arcadiabuild:box_select")))
                .waitTicks(10)
                .expect("fenêtre Marqueur fermée sans l'outil Marqueur", () -> !WindowRegistry.isOpen(MARKER_WINDOW),
                        () -> "fenêtre ouverte, outil actif " + Editor.activeTool())
                .shot("mode-donjon")
                .act("activer l'outil Marqueur (comme un clic dans la barre)", () -> {
                    Scenarios.pickMarker();
                })
                .until("fenêtre Marqueur ouverte avec l'outil Marqueur", 40, () -> WindowRegistry.isOpen(MARKER_WINDOW))
                .waitTicks(20)
                .shot("fenetre-marqueur")
                .act("changer d'outil : sélection de boîte", () -> {
                    if (!Editor.selectTool(ResourceLocation.parse("arcadiabuild:box_select"))) {
                        throw new IllegalStateException("outil de sélection refusé, actif : " + Editor.activeTool());
                    }
                })
                .until("fenêtre Marqueur fermée après changement d'outil", 40, () -> !WindowRegistry.isOpen(MARKER_WINDOW))
                .waitTicks(10);
        return s;
    }

    // ---------------------------------------------------------------- 2. marqueurs par les outils

    static Scenario markers() {
        Scenario s = new Scenario("markers");
        s.then(x -> placeRest(x, "pose"))
                .check("serveur : marqueur posé, pièce non enregistrée", () -> {
                    Seen seen = serverSession();
                    return seen != null && seen.dirty() && seen.markers().stream().anyMatch(m -> m.startsWith(TYPE)) ? null : "serveur : " + seen;
                })
                .act("aucun marqueur choisi, vue plongeante sur le marqueur", () -> {
                    DungeonEditorMode.deselect();
                    // caméra de l'éditeur (classe interne d'ArcadiaBuild, auto-test seulement) : le marqueur est au sol
                    Vec3 at = Vec3.atCenterOf(floor());
                    fr.arcadia.build.client.input.EditorCamera.setView(at.add(0, 5, -5), 0, 42);
                })
                .waitTicks(10)
                .shot("marqueur-pose")
                .act("clic de l'outil Supprimer marqueur sur le même bloc", () -> {
                    if (!use(ArcadiaBuildIntegration.REMOVE, floor())) {
                        throw new IllegalStateException("l'outil n'a pas pris le clic");
                    }
                })
                .until("marqueur retiré", 100, () -> Scenarios.markers(TYPE) == 0)
                .check("serveur : plus de repos", () -> {
                    Seen seen = serverSession();
                    return seen != null && seen.markers().stream().noneMatch(m -> m.startsWith(TYPE)) ? null : "serveur : " + seen;
                });
        return s;
    }

    // ---------------------------------------------------------------- 3. choix de pièce et garde

    static Scenario pieces() {
        Scenario s = new Scenario("pieces");
        s.then(x -> placeRest(x, "modification"))
                .act("aucun marqueur choisi", DungeonEditorMode::deselect)
                .until("fenêtre Marqueur fermée sans outil Marqueur ni marqueur choisi", 40, () -> !WindowRegistry.isOpen(MARKER_WINDOW))
                .waitTicks(25)
                .act("choix d'une autre pièce dans la barre", () -> DungeonEditorMode.choose(KIT.toString(), PIECES.get(1)))
                .expect("question posée (changement de pièce)", () -> DungeonEditorMode.pending() != null
                        && !DungeonEditorMode.pending().close(), () -> "question " + DungeonEditorMode.pending())
                .waitTicks(10)
                .check("serveur : la pièce n'a pas changé", () -> {
                    Seen seen = serverSession();
                    return seen != null && seen.piece().equals(PIECES.get(0)) && seen.dirty() ? null : "serveur : " + seen;
                })
                .shot("question-modifications")
                .act("Annuler", () -> DungeonEditorMode.resolve(DungeonEditorMode.Choice.CANCEL))
                .expect("question retirée, pièce gardée", () -> DungeonEditorMode.pending() == null
                        && PIECES.get(0).equals(piece()) && dirty(), () -> "question " + DungeonEditorMode.pending() + ", pièce " + piece())
                .act("choix de la deuxième pièce", () -> DungeonEditorMode.choose(KIT.toString(), PIECES.get(1)))
                .act("Abandonner", () -> DungeonEditorMode.resolve(DungeonEditorMode.Choice.DISCARD))
                .until("deuxième pièce ouverte", 400, () -> PIECES.get(1).equals(piece()))
                .check("serveur : session sur la deuxième pièce, propre", () -> {
                    Seen seen = serverSession();
                    return seen != null && seen.piece().equals(PIECES.get(1)) && !seen.dirty() ? null : "serveur : " + seen;
                })
                .check("modification abandonnée : rien d'enregistré", () -> savedManifest() == null && kitVersion() == versionBefore
                        ? null : "manifeste écrit ou version " + kitVersion())
                .then(x -> arrived(x, "deuxième pièce"))
                .act("joueur au-dessus du milieu de la pièce", Scenarios::standInPiece)
                .waitTicks(10)
                .then(x -> placeRest(x, "modification de la deuxième pièce"))
                .waitTicks(25)
                .act("choix de la troisième pièce", () -> DungeonEditorMode.choose(KIT.toString(), PIECES.get(2)))
                .act("Enregistrer puis continuer", () -> DungeonEditorMode.resolve(DungeonEditorMode.Choice.SAVE))
                .until("troisième pièce ouverte après l'enregistrement", 400, () -> PIECES.get(2).equals(piece()))
                .check("deuxième pièce enregistrée dans le datapack du monde, version + 1", () -> {
                    JsonObject manifest = savedManifest();
                    if (manifest == null) {
                        return "aucun manifeste dans le datapack";
                    }
                    int version = manifest.get("version").getAsInt();
                    List<String> types = savedMarkers(manifest, PIECES.get(1));
                    return version == versionBefore + 1 && types.contains(TYPE) && kitVersion() == version ? null
                            : "version " + version + " (avant " + versionBefore + "), marqueurs " + types;
                })
                .then(x -> arrived(x, "troisième pièce"))
                .act("joueur au-dessus du milieu de la pièce", Scenarios::standInPiece)
                .waitTicks(30)
                .shot("piece-changee");
        return s;
    }

    // ---------------------------------------------------------------- 4. enregistrer

    static Scenario save() {
        Scenario s = new Scenario("save");
        s.act("joueur au-dessus du milieu de la pièce", Scenarios::standInPiece)
                .waitTicks(10)
                .then(x -> placeRest(x, "modification"))
                .act("aucun marqueur choisi", DungeonEditorMode::deselect)
                .waitTicks(25)
                .act("bouton Enregistrer de la barre", () -> DungeonEditorMode.save(false))
                .until("enregistrée", 200, () -> state() != null && EditorAnswer.SAVED.key().equals(state().answer()) && !dirty())
                .check("datapack du monde : la pièce et la version suivante", () -> {
                    JsonObject manifest = savedManifest();
                    String current = piece();
                    if (manifest == null || current == null) {
                        return "manifeste " + manifest + ", pièce " + current;
                    }
                    int version = manifest.get("version").getAsInt();
                    return version == kitVersion() && version == state().version() && savedMarkers(manifest, current).contains(TYPE)
                            ? null : "version " + version + ", kit " + kitVersion() + ", état " + state().version();
                })
                .waitTicks(10)
                .shot("enregistre");
        return s;
    }

    // ---------------------------------------------------------------- 5. sortie du mode

    static Scenario leave() {
        Scenario s = new Scenario("leave");
        s.waitTicks(25)
                .act("Éditeur > Mode > Normal (sortie du mode, pièce enregistrée)", () -> {
                    if (dirty()) {
                        throw new IllegalStateException("pièce non enregistrée en entrant dans ce scénario");
                    }
                    EditorModes.get(DungeonEditorMode.ID).orElseThrow().onMenuExit();
                })
                .until("session fermée et mode quitté", 400, () -> !sessionOpen() && !inMode())
                .until("joueur revenu dans le monde de départ", 400, () -> mc().level != null && mc().level.dimension() == Level.OVERWORLD)
                .check("serveur : plus de session", () -> serverSession() == null ? null : "session " + serverSession())
                .check("profil de barre d'outils d'avant rendu", () -> !Toolbars.modeLayoutActive()
                        && Toolbars.activeProfile().equals(profileBefore) ? null : "profil " + Toolbars.activeProfile() + " au lieu de " + profileBefore)
                .waitTicks(30)
                .act("éditeur ouvert", () -> {
                    if (!Editor.isOpen()) {
                        Editor.open();
                    }
                })
                .waitTicks(20)
                .shot("retour-normal")
                // Sortie avec des modifications : la question, puis abandon.
                .act("Éditeur > Mode > Éditeur de donjon : dernière pièce", () -> EditorModes.get(DungeonEditorMode.ID).orElseThrow().onMenuEnter())
                .then(x -> arrived(x, "retour dans l'atelier"))
                .check("dernière pièce rouverte", () -> PIECES.get(2).equals(piece()) ? null : "pièce " + piece())
                .act("joueur au-dessus du milieu de la pièce", Scenarios::standInPiece)
                .waitTicks(10)
                .then(x -> placeRest(x, "modification"))
                .waitTicks(25)
                .act("Éditeur > Mode > Normal avec des modifications", () -> EditorModes.get(DungeonEditorMode.ID).orElseThrow().onMenuExit())
                .expect("question posée (fermeture), mode gardé", () -> DungeonEditorMode.pending() != null
                        && DungeonEditorMode.pending().close() && inMode() && sessionOpen(), () -> "question " + DungeonEditorMode.pending())
                .act("Abandonner", () -> DungeonEditorMode.resolve(DungeonEditorMode.Choice.DISCARD))
                .until("session fermée et mode quitté", 400, () -> !sessionOpen() && !inMode())
                .check("profil d'avant rendu", () -> Toolbars.activeProfile().equals(profileBefore) ? null : "profil " + Toolbars.activeProfile())
                .act("nettoyage : éditeur fermé", Editor::close).always();
        return s;
    }
}
