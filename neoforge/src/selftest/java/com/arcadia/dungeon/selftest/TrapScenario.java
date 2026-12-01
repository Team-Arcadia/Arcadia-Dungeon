package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.trap.TrapClient;
import com.arcadia.dungeon.core.kit.marker.Facing;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.arcadia.dungeon.editor.EditorService;
import com.arcadia.dungeon.integration.arcadiabuild.ArcadiaBuildIntegration;
import com.arcadia.dungeon.integration.arcadiabuild.DungeonEditorMode;
import com.arcadia.dungeon.marker.TrapPreviews;
import fr.arcadia.build.api.Editor;
import fr.arcadia.build.api.EditorModes;
import fr.arcadia.build.api.WindowRegistry;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/**
 * Pièges en captures ({@code -Pselftest=traps}) : d'abord dans l'éditeur de donjon (fenêtre Marqueur sur le type
 * {@code trap}, piège posé à l'outil Marqueur puis essayé sur place), puis chaque piège sur une dalle de nuit,
 * posé par {@link TrapPreviews#spawnAt} (sans dégâts) et vu d'une caméra en vol : une capture au télégraphe, une
 * au coup.
 */
final class TrapScenario {

    private static final ResourceLocation MARKER_WINDOW = ArcadiaDungeon.id("editor_marker_window");
    private static final int X = 320;
    private static final int Z = 64;
    private static final int SIZE = 16;
    /** Noyau du piège sur la dalle. */
    private static final int TX = X + 8;
    private static final int TZ = Z + 9;
    private static int floorY;

    private TrapScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("traps");
        editor(s);
        s.act("dalle de nuit des pièges", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.cmd("time set 18000");
                    Scenarios.server(server -> {
                        stage(server.overworld());
                        return null;
                    });
                    onPlayer(p -> {
                        TrapPreviews.stop(p.getUUID());
                        p.setGameMode(GameType.CREATIVE);
                        camera(p, TrapKind.CHAIN_SNARE);
                    });
                    Scenarios.mc().options.setCameraType(CameraType.FIRST_PERSON);
                    Scenarios.mc().options.hideGui = true;
                })
                .until("joueur sur la dalle", 200, () -> Math.abs(Scenarios.mc().player.getX() - TX) < 12
                        && Math.abs(Scenarios.mc().player.getZ() - TZ) < 14)
                .waitTicks(30);
        trap(s, TrapKind.CHAIN_SNARE, Facing.NORTH, 12);
        trap(s, TrapKind.PENDULUM, Facing.EAST, 10);
        trap(s, TrapKind.PISTON_WALL, Facing.SOUTH, 4);
        trap(s, TrapKind.COLLAPSE_RIFT, Facing.NORTH, 24);
        trap(s, TrapKind.STEAM_VENTS, Facing.SOUTH, 12);
        trap(s, TrapKind.TESLA_COILS, Facing.EAST, 12);
        trap(s, TrapKind.GEAR_GRINDER, Facing.NORTH, 22);
        trap(s, TrapKind.BOLT_RAIN, Facing.NORTH, 20);
        trap(s, TrapKind.CRYSTAL_TURRET, Facing.SOUTH, 13);
        trap(s, TrapKind.SAW_RAIL, Facing.EAST, 14);
        s.act("retour : jour, interface", () -> {
            Scenarios.mc().options.hideGui = false;
            Scenarios.cmd("time set 6000");
            onPlayer(p -> TrapPreviews.stop(p.getUUID()));
        }).always();
        return s;
    }

    /** Fenêtre Marqueur sur le type piège, pose à l'outil, essai sur place depuis l'atelier. */
    private static void editor(Scenario s) {
        // Indépendant de l'ordre : le scénario entre seul dans le mode (il ne tire plus « mode », dont la session dans la
        // dimension de l'éditeur cassait sanctum, enemies et hunter joués avant lui). Un mode hérité hors de l'atelier
        // (joueur téléporté ailleurs par un scénario précédent) est quitté puis rouvert proprement.
        s.act("mode hérité hors de l'atelier : sortie du mode", () -> {
                    if (Scenarios.inMode() && !atelier()) {
                        EditorModes.get(DungeonEditorMode.ID).orElseThrow().onMenuExit();
                    }
                })
                .until("mode quitté ou atelier en place", 400, () -> atelier() || !Scenarios.inMode() && !Scenarios.sessionOpen())
                .waitTicks(10)
                .act("entrer dans le mode Éditeur de donjon s'il ne l'est pas", () -> {
                    if (!Scenarios.inMode()) {
                        EditorModes.get(DungeonEditorMode.ID).orElseThrow().onMenuEnter();
                    }
                });
        Scenarios.arrived(s, "atelier des pièges");
        s.act("type « trap » dans la fenêtre Marqueur", () -> {
                    if (!DungeonEditorMode.draftType("trap")) {
                        throw new IllegalStateException("type trap absent de l'éditeur");
                    }
                    Editor.selectTool(ResourceLocation.parse("arcadiabuild:box_select"));
                })
                .waitTicks(5)
                .act("outil Marqueur (transition réelle : la fenêtre s'ouvre au changement)", Scenarios::pickMarker)
                .until("fenêtre Marqueur ouverte", 60, () -> WindowRegistry.isOpen(MARKER_WINDOW))
                .waitTicks(20)
                .shot("pieges-editeur-fenetre")
                .act("pièges déjà dans la pièce rouverte (ceux d'une suite précédente restent)", () -> {
                    TRAPS_BEFORE.clear();
                    TRAPS_BEFORE.addAll(trapIds());
                })
                .act("pose du piège à l'outil Marqueur", () -> {
                    if (!Scenarios.use(ArcadiaBuildIntegration.MARKER, Scenarios.floor())) {
                        throw new IllegalStateException("l'outil n'a pas pris le clic");
                    }
                })
                .until("piège reçu du serveur", 100, () -> placed() != null)
                .act("essai du piège depuis l'éditeur, vue plongeante", () -> {
                    Vec3 at = Vec3.atCenterOf(Scenarios.floor());
                    fr.arcadia.build.client.input.EditorCamera.setView(at.add(0, 4.5, -4.5), 0, 40);
                    CompoundTag tag = new CompoundTag();
                    tag.putString("id", placed());
                    onPlayer(p -> ArcadiaDungeon.editor().onToolUse(p, EditorService.OP_TRAP_TEST, p.blockPosition(), tag));
                })
                .until("noyau d'essai reçu", 80, () -> TrapClient.tracked() > 0)
                .waitTicks(16)
                .shot("pieges-editeur-essai")
                .waitTicks(20)
                .shot("pieges-editeur-coup")
                .act("retrait du piège posé (aucun marqueur choisi, comme au scénario des marqueurs)", () -> {
                    DungeonEditorMode.deselect();
                    if (!Scenarios.use(ArcadiaBuildIntegration.REMOVE, Scenarios.floor())) {
                        throw new IllegalStateException("l'outil n'a pas pris le clic");
                    }
                })
                // Dans la suite complète, la pièce rouverte garde des marqueurs d'avant (autres scénarios, runs passés) : le
                // compte « aucun piège » n'y est jamais vrai et un autre marqueur peut occuper le bloc visé. On suit donc le
                // piège posé ici par son id ; s'il reste, il est retiré par le traitement serveur de l'outil (OP_REMOVE).
                .waitTicks(20)
                .act("retrait du piège par son id s'il est encore là", () -> {
                    String id = placed();
                    if (id != null) {
                        SelfTest.note("piège " + id + " encore là après le clic (pièges d'avant " + TRAPS_BEFORE + ") : retiré par son id");
                        CompoundTag tag = new CompoundTag();
                        tag.putString("id", id);
                        onPlayer(p -> ArcadiaDungeon.editor().onToolUse(p, EditorService.OP_REMOVE, Scenarios.floor(), tag));
                    }
                })
                .until("piège retiré", 100, () -> placed() == null)
                .waitTicks(5);
    }

    private static final java.util.Set<String> TRAPS_BEFORE = new java.util.HashSet<>();

    private static java.util.List<String> trapIds() {
        return com.arcadia.dungeon.client.editor.EditorClientState.markers().stream()
                .filter(m -> m.type().id().equals("trap")).map(m -> m.id()).toList();
    }

    /** Piège posé par ce scénario (absent avant la pose), {@code null} s'il n'y en a pas. */
    private static String placed() {
        return trapIds().stream().filter(id -> !TRAPS_BEFORE.contains(id)).findFirst().orElse(null);
    }

    /** Mode actif, session ouverte et joueur dans la dimension de l'éditeur. */
    private static boolean atelier() {
        return Scenarios.inMode() && Scenarios.sessionOpen() && Scenarios.mc().level != null
                && Scenarios.mc().level.dimension() == com.arcadia.dungeon.world.DungeonDimension.KEY;
    }

    private static void trap(Scenario s, TrapKind kind, Facing facing, int peak) {
        String name = kind.id().replace('_', '-');
        int telegraph = kind.minTelegraph() + 1;
        s.act("piège " + kind.id(), () -> onPlayer(p -> {
                    camera(p, kind);
                    BlockPos at = new BlockPos(TX, floorY + 1, TZ);
                    if (!TrapPreviews.spawnAt(p, kind, at, facing, 6)) {
                        throw new IllegalStateException("essai refusé : " + kind.id());
                    }
                }))
                .until("noyau reçu " + kind.id(), 60, () -> TrapClient.tracked() > 0)
                .waitTicks(Math.max(1, telegraph * 7 / 10))
                .act("messages effacés", TrapScenario::quiet)
                .shot("piege-" + name + "-1-telegraphe")
                .then(part -> Angles.around(part, "piege-" + name, () -> new Vec3(TX + 0.5, floorY + 1.3, TZ + 0.5),
                        0.3, 7))
                .waitTicks(Math.max(1, telegraph - telegraph * 7 / 10 + peak - Angles.TICKS))
                .shot("piege-" + name + "-2-coup")
                .until("essai fini " + kind.id(), 400, () -> TrapClient.tracked() == 0)
                .waitTicks(10);
    }

    private static void quiet() {
        Scenarios.mc().gui.setOverlayMessage(net.minecraft.network.chat.Component.empty(), false);
        Scenarios.mc().gui.getChat().clearMessages(false);
    }

    /** Caméra en vol, en biais et au-dessus du piège ; plus loin pour les pièges hauts ou longs. */
    private static void camera(ServerPlayer p, TrapKind kind) {
        boolean far = kind == TrapKind.PENDULUM || kind == TrapKind.BOLT_RAIN || kind == TrapKind.TESLA_COILS
                || kind == TrapKind.SAW_RAIL || kind == TrapKind.STEAM_VENTS || kind == TrapKind.CRYSTAL_TURRET;
        double cx = TX + 0.5 - (far ? 5.5 : 3.5);
        double cz = TZ + 0.5 + (far ? 7.5 : 5.0);
        double cy = floorY + 1 + (far ? 3.6 : 2.6);
        double lx = TX + 0.5 + (kind.shape() == TrapKind.Shape.LINE ? 1.5 : 0);
        double lz = TZ + 0.5 - (kind == TrapKind.STEAM_VENTS || kind == TrapKind.PISTON_WALL ? -1.5 : 0);
        double ly = floorY + 1 + (kind == TrapKind.BOLT_RAIN || kind == TrapKind.PENDULUM ? 1.6 : 0.6);
        double dx = lx - cx;
        double dz = lz - cz;
        double dy = ly - (cy + p.getEyeHeight());
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        p.teleportTo(p.server.overworld(), cx, cy, cz, yaw, pitch);
    }

    private static void stage(ServerLevel level) {
        for (int cx = (X - 2) >> 4; cx <= (X + SIZE + 2) >> 4; cx++) {
            for (int cz = (Z - 2) >> 4; cz <= (Z + SIZE + 2) >> 4; cz++) {
                level.getChunk(cx, cz);
            }
        }
        floorY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, X, Z) - 1;
        for (int x = -1; x <= SIZE; x++) {
            for (int z = -1; z <= SIZE; z++) {
                boolean edge = x < 0 || z < 0 || x >= SIZE || z >= SIZE;
                var block = edge ? Blocks.OXIDIZED_CUT_COPPER : (x + z) % 2 == 0 ? Blocks.POLISHED_DEEPSLATE
                        : Blocks.DEEPSLATE_TILES;
                level.setBlock(new BlockPos(X + x, floorY, Z + z), block.defaultBlockState(), 2);
                for (int y = 1; y < 10; y++) {
                    level.setBlock(new BlockPos(X + x, floorY + y, Z + z), Blocks.AIR.defaultBlockState(), 2);
                }
                if (!edge && x % 5 == 2 && z % 5 == 2) {
                    level.setBlock(new BlockPos(X + x, floorY + 4, Z + z),
                            Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 11), 2);
                }
            }
        }
    }

    private static void onPlayer(Consumer<ServerPlayer> action) {
        var id = Scenarios.mc().player.getUUID();
        Scenarios.server(srv -> {
            ServerPlayer p = srv.getPlayerList().getPlayer(id);
            if (p != null) {
                action.accept(p);
            }
            return null;
        });
    }
}
