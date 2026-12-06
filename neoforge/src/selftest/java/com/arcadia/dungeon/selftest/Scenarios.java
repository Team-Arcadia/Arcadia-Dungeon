package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.editor.EditorClientState;
import com.arcadia.dungeon.core.kit.marker.Marker;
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
import fr.arcadia.build.api.Selection;
import fr.arcadia.build.api.Tool;
import fr.arcadia.build.api.ToolAction;
import fr.arcadia.build.api.ToolContext;
import fr.arcadia.build.api.ToolRegistry;
import net.minecraft.client.Minecraft;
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
    static String profileBefore;
    static int versionBefore;
    static final List<String> PIECES = new ArrayList<>();

    private Scenarios() {}

    static List<Scenario> build(String filter) {
        if (filter.equals("mcp_dedicated")) {
            // Essai contre un serveur dédié : pas de monde solo, le scénario se connecte lui-même.
            return new ArrayList<>(List.of(McpDedicatedScenario.build()));
        }
        List<Scenario> all = new ArrayList<>(List.of(world(), EditorScenarios.mode(), EditorScenarios.markers(), EditorScenarios.pieces(),
                EditorScenarios.save(), EditorScenarios.leave(),
                SanctumScenario.build(), EnemyScenario.build(), EnemyMovesScenario.build(), PeaksScenario.build(), GearScenario.build(),
                TalentScenario.build(), SanctuaryScenario.build(), StaffScenario.build(),
                DialogueScenario.build(), QuestScenario.build(), AdminScenario.build(), LootScenario.build(), HunterScenario.build(),
                SpellScenario.build(), TrapScenario.build(), TrapDungeonScenario.build(), MistScenario.build(),
                ScepterScenario.build(), FragmentScenario.build(),
                HallScenario.build(), ChestScenario.build(), VitrineScenario.build(), CreatorScenario.build(),
                ConfiguratorScenario.build(), SpawnWaveScenario.build(), ExportScenario.build(), DecorScenario.build(),
                RockfallScenario.build(), CimesScenario.build(), AtelierScenario.build(), AtelierE5LookScenario.build(), McpScenario.build(),
                FxScenario.build(), CustomEnemyScenario.build(), AdminCustomEnemyScenario.build()));
        if (filter.equals("all") || filter.equals("true")) {
            return all;
        }
        List<String> want = Arrays.stream(filter.split(",")).map(String::trim).toList();
        // le monde sert à tous ; l'entrée dans le mode, aux scénarios de l'éditeur (la visite du sanctum s'en passe)
        boolean editor = want.stream().anyMatch(w -> !w.equals("sanctum") && !w.equals("enemies") && !w.equals("enemymoves") && !w.equals("gear")
                && !w.equals("sanctuary") && !w.equals("staff") && !w.equals("dialogue") && !w.equals("quests")
                && !w.equals("hunter") && !w.equals("traps") && !w.equals("spells") && !w.equals("trapdungeon") && !w.equals("mist") && !w.equals("sceptre") && !w.equals("hall") && !w.equals("chests") && !w.equals("vitrine")
                && !w.equals("creator") && !w.equals("loot") && !w.equals("configurator") && !w.equals("spawnwaves")
                && !w.equals("export") && !w.equals("peaks") && !w.equals("champion") && !w.equals("decor") && !w.equals("rockfall") && !w.equals("fragments") && !w.equals("cimes") && !w.equals("atelier") && !w.equals("atelier5") && !w.equals("mcp") && !w.equals("fx") && !w.equals("customenemy") && !w.equals("admincustom"));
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
    /** Active l'outil Marqueur ; le mode l'a déjà actif à l'entrée (premier outil du profil), ce qui compte alors comme pris. */
    static void pickMarker() {
        if (ArcadiaBuildIntegration.MARKER.equals(Editor.activeTool())) {
            return;
        }
        if (!Editor.selectTool(ArcadiaBuildIntegration.MARKER)) {
            throw new IllegalStateException("outil Marqueur refusé, actif : " + Editor.activeTool());
        }
    }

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
            // run/selftest ou run/selftest-shaders (essai avec un mod de shaders)
            if (!saves.toString().replace('\\', '/').matches(".*run/selftest(-shaders)?/saves/.*")) {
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

}
