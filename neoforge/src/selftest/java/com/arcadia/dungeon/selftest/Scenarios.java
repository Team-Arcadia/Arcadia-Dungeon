package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.editor.EditorClientState;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.editor.EditorAnswer;
import com.arcadia.dungeon.editor.EditorService;
import com.arcadia.dungeon.editor.EditorSession;
import com.arcadia.dungeon.editor.KitPack;
import com.arcadia.dungeon.integration.arcadiabuild.ArcadiaBuildIntegration;
import com.arcadia.dungeon.integration.arcadiabuild.DungeonEditorMode;
import com.arcadia.dungeon.net.EditorState;
import com.arcadia.dungeon.world.DungeonDimension;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.arcadia.build.api.Editor;
import fr.arcadia.build.api.EditorModes;
import fr.arcadia.build.api.Selection;
import fr.arcadia.build.api.Tool;
import fr.arcadia.build.api.ToolAction;
import fr.arcadia.build.api.ToolContext;
import fr.arcadia.build.api.ToolRegistry;
import fr.arcadia.build.api.Toolbars;
import fr.arcadia.build.api.WindowRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

/**
 * Scénarios de l'éditeur de donjon : bascule du mode par le menu, profil de barre d'outils posé puis rendu, pose et
 * retrait de marqueurs par les outils, changement de pièce par le choix de la barre (session changée côté serveur), garde
 * des modifications non enregistrées (annuler, abandonner, enregistrer), enregistrement dans le datapack du monde.
 * {@code world} tourne toujours ; les autres se filtrent avec {@code -Pselftest=mode,markers}.
 */
final class Scenarios {

    static final String WORLD = "dungeon-selftest";
    static final long SEED = 20261129L;
    static final ResourceLocation KIT = EditorService.DEFAULT_KIT;
    static final String TYPE = "rest_point";

    /** Profil de barre d'outils du joueur avant le mode. */
    private static String profileBefore;
    private static int versionBefore;
    private static final List<String> PIECES = new ArrayList<>();

    private Scenarios() {}

    static List<Scenario> build(String filter) {
        List<Scenario> all = new ArrayList<>(List.of(world(), mode(), markers(), pieces(), save(), leave(),
                SanctumScenario.build()));
        if (filter.equals("all") || filter.equals("true")) {
            return all;
        }
        List<String> want = Arrays.stream(filter.split(",")).map(String::trim).toList();
        // le monde sert à tous ; l'entrée dans le mode, aux scénarios de l'éditeur (la visite du sanctum s'en passe)
        boolean editor = want.stream().anyMatch(w -> !w.equals("sanctum"));
        all.removeIf(s -> !s.name.equals("world") && !(s.name.equals("mode") && editor) && !want.contains(s.name));
        return all;
    }

    static Minecraft mc() {
        return Minecraft.getInstance();
    }

    /** Options déterministes (run/selftest seulement). */
    static void prepareOptions() {
        var o = mc().options;
        o.pauseOnLostFocus = false;
        o.onboardAccessibility = false;
        o.hideGui = false;
        o.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0);
        o.renderDistance().set(6);
        o.simulationDistance().set(6);
        o.guiScale().set(2);
        o.tutorialStep = TutorialSteps.NONE;
        mc().getTutorial().setStep(TutorialSteps.NONE);
        o.save();
        mc().resizeDisplay();
        // captures en français (le manuel les reprend)
        if (!"fr_fr".equals(o.languageCode)) {
            o.languageCode = "fr_fr";
            mc().getLanguageManager().setSelected("fr_fr");
            o.save();
            mc().reloadResourcePacks();
        }
    }

    // ---------------------------------------------------------------- aides

    /** Exécute sur le fil du serveur intégré et attend la réponse. */
    static <T> T server(Function<MinecraftServer, T> f) {
        MinecraftServer server = mc().getSingleplayerServer();
        if (server == null) {
            throw new IllegalStateException("pas de serveur intégré");
        }
        return server.submit(() -> f.apply(server)).join();
    }

    record Seen(String piece, boolean dirty, List<String> markers) {}

    /** Session du joueur vue par le serveur, {@code null} si aucune. */
    static Seen serverSession() {
        var id = mc().player.getUUID();
        return server(s -> ArcadiaDungeon.editor().session(id).map(Scenarios::seen).orElse(null));
    }

    private static Seen seen(EditorSession session) {
        return new Seen(session.piece().id(), session.dirty(), session.markers().stream().map(Marker::id).toList());
    }

    static EditorState state() {
        return EditorClientState.state();
    }

    static boolean sessionOpen() {
        return EditorClientState.active();
    }

    static String piece() {
        EditorState s = state();
        return s == null || !s.active() ? null : s.piece();
    }

    static boolean dirty() {
        EditorState s = state();
        return s != null && s.active() && s.dirty();
    }

    static boolean inMode() {
        return DungeonEditorMode.active();
    }

    static long markers(String type) {
        return EditorClientState.markers().stream().filter(m -> m.type().id().equals(type)).count();
    }

    static BlockPos origin() {
        return state().origin();
    }

    /** Bloc de sol au milieu de la pièce (en blocs du monde). */
    static BlockPos floor() {
        EditorState s = state();
        return s.origin().offset(s.sizeX() / 2, 4, s.sizeZ() / 2);
    }

    /** Un clic gauche de l'outil sur la face du dessus d'un bloc, comme le fait un clic dans la vue de l'éditeur. */
    static boolean use(ResourceLocation toolId, BlockPos block) {
        Tool tool = ToolRegistry.get(toolId).orElseThrow(() -> new IllegalStateException("outil absent : " + toolId));
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(block).add(0, 0.5, 0), Direction.UP, block, false);
        return tool.onUse(new ToolContext(mc().level, mc().player, hit, ToolAction.PRIMARY, 0, Selection.EMPTY));
    }

    /** Joueur posé au-dessus du milieu de la pièce (vise de près ; les outils vérifient la portée). */
    static void standInPiece() {
        BlockPos at = floor().above(3);
        var id = mc().player.getUUID();
        server(s -> {
            ServerPlayer p = s.getPlayerList().getPlayer(id);
            if (p != null) {
                p.teleportTo(p.serverLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 60);
            }
            return null;
        });
    }

    static JsonObject savedManifest() {
        return server(s -> {
            Path file = KitPack.manifest(ArcadiaDungeon.editor().packRoot(s), KIT);
            try {
                return Files.isRegularFile(file) ? JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject() : null;
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    static int kitVersion() {
        return server(s -> ArcadiaDungeon.kits().get(KIT).orElseThrow().version());
    }

    /** Marqueurs enregistrés d'une pièce dans le manifeste du datapack. */
    static List<String> savedMarkers(JsonObject manifest, String piece) {
        List<String> out = new ArrayList<>();
        for (JsonElement e : manifest.getAsJsonArray("pieces")) {
            JsonObject p = e.getAsJsonObject();
            if (p.get("id").getAsString().equals(piece) && p.has("markers")) {
                p.getAsJsonArray("markers").forEach(m -> out.add(m.getAsJsonObject().get("type").getAsString()));
            }
        }
        return out;
    }

    /** Mode actif, session ouverte, joueur arrivé et éditeur rouvert. */
    static void arrived(Scenario s, String what) {
        s.until(what + " : session ouverte et mode actif", 600, () -> sessionOpen() && inMode()
                        && mc().level != null && mc().level.dimension() == DungeonDimension.KEY)
                .waitTicks(30)
                .act("éditeur ouvert (s'il ne s'est pas rouvert seul)", () -> {
                    if (!Editor.isOpen()) {
                        SelfTest.note(what + " : l'éditeur ne s'est pas rouvert seul après la téléportation, ouvert par Editor.open()");
                        Editor.open();
                    }
                })
                .until(what + " : éditeur ouvert", 60, Editor::isOpen)
                .waitTicks(20);
    }

    /** Pose un repos au milieu de la pièce avec l'outil Marqueur, attend que le serveur l'ait. */
    static void placeRest(Scenario s, String what) {
        s.act(what + " : type « " + TYPE + " » dans l'outil Marqueur", () -> {
                    if (!DungeonEditorMode.draftType(TYPE)) {
                        throw new IllegalStateException("type inconnu " + TYPE);
                    }
                })
                .act(what + " : clic de l'outil Marqueur sur le sol", () -> {
                    if (!use(ArcadiaBuildIntegration.MARKER, floor())) {
                        throw new IllegalStateException("l'outil n'a pas pris le clic");
                    }
                })
                .until(what + " : marqueur reçu du serveur", 100, () -> markers(TYPE) > 0 && dirty())
                .waitTicks(4);
    }

    // ---------------------------------------------------------------- monde

    static Scenario world() {
        Scenario s = new Scenario("world");
        s.until("ressources chargées", 2400, () -> mc().getOverlay() == null && mc().screen != null)
                .act("monde plat créatif « " + WORLD + " »", Scenarios::createWorld)
                .until("monde chargé", 3000, () -> mc().level != null && mc().player != null && mc().screen == null)
                .act("midi, ni météo ni mobs", () -> {
                    cmd("time set 6000");
                    cmd("gamerule doDaylightCycle false");
                    cmd("gamerule doWeatherCycle false");
                    cmd("gamerule doMobSpawning false");
                })
                .waitTicks(40)
                .check("dimension des donjons chargée", () -> server(srv -> srv.getLevel(DungeonDimension.KEY) != null) ? null : "absente")
                .check("joueur opérateur", () -> mc().player.hasPermissions(2) ? null : "pas opérateur")
                .act("aucune dernière pièce mémorisée", DungeonEditorMode::forgetLast)
                .act("pièces du kit par défaut", () -> {
                    PIECES.clear();
                    PIECES.addAll(server(srv -> ArcadiaDungeon.kits().get(KIT).orElseThrow().pieces().stream().map(p -> p.id()).toList()));
                    versionBefore = kitVersion();
                })
                .check("au moins trois pièces", () -> PIECES.size() >= 3 ? null : "pièces " + PIECES);
        return s;
    }

    static void cmd(String command) {
        mc().player.connection.sendCommand(command);
    }

    private static void createWorld() {
        try {
            LevelStorageSource src = mc().getLevelSource();
            Path saves = mc().gameDirectory.toPath().toAbsolutePath().normalize().resolve("saves").resolve(WORLD);
            if (!saves.toString().replace('\\', '/').contains("run/selftest/saves/")) {
                throw new IllegalStateException("dossier inattendu " + saves);
            }
            if (src.levelExists(WORLD)) {
                try (LevelStorageSource.LevelStorageAccess a = src.createAccess(WORLD)) {
                    a.deleteLevel();
                }
            }
            GameRules rules = new GameRules();
            rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
            rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
            rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
            LevelSettings ls = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules,
                    WorldDataConfiguration.DEFAULT);
            WorldOptions wo = new WorldOptions(SEED, false, false);
            mc().createWorldOpenFlows().createFreshLevel(WORLD, ls, wo,
                    ra -> ra.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                            .createWorldDimensions(), mc().screen);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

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
                .expect("fenêtre Marqueur fermée à l'entrée du mode", () -> !WindowRegistry.isOpen(MARKER_WINDOW),
                        () -> "fenêtre ouverte")
                .shot("mode-donjon")
                .act("activer l'outil Marqueur (comme un clic dans la barre)", () -> {
                    if (!Editor.selectTool(ArcadiaBuildIntegration.MARKER)) {
                        throw new IllegalStateException("outil Marqueur refusé, actif : " + Editor.activeTool());
                    }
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
                .until("marqueur retiré", 100, () -> markers(TYPE) == 0)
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
