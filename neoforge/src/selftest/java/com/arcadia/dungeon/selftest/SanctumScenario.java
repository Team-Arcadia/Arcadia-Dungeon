package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.grid.Grid;
import com.arcadia.dungeon.core.kit.Exit;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.world.DungeonDimension;
import com.arcadia.dungeon.world.InstanceMarkers;
import com.arcadia.dungeon.world.InstanceSlots;
import com.arcadia.dungeon.world.PreparedDungeon;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Visite du kit « sanctum » : un donjon d'une seed fixe est construit dans la dimension des donjons, puis le joueur
 * (spectateur, interface masquée) se place à l'entrée de chaque pièce remarquable et la regarde ; une capture par pièce.
 * Le monde de départ vient du scénario {@code world}. Filtre : {@code -Pselftest=sanctum}.
 */
final class SanctumScenario {

    static final ResourceLocation KIT = ArcadiaDungeon.id("sanctum");
    /** Pièces à montrer, dans l'ordre des captures (une seule fois chacune). */
    private static final List<String> TOUR = List.of("entrance", "hall_pillars", "lava_bridges", "flooded_hall",
            "gallery", "engine_hall", "arrow_gallery", "pit_hall", "vault", "fountain", "antechamber", "arena");
    private static final List<String> REQUIRED = List.of("vault", "pit_hall", "fountain", "arrow_gallery",
            "lava_bridges", "flooded_hall");

    private static final AtomicReference<Layout> LAYOUT = new AtomicReference<>();
    private static final AtomicReference<BlockPos> ORIGIN = new AtomicReference<>();
    private static final AtomicBoolean BUILT = new AtomicBoolean();
    private static final AtomicReference<String> FAILED = new AtomicReference<>();
    private static double fovBefore;
    private static double gammaBefore;

    private SanctumScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("sanctum");
        s.act("seed du kit sanctum avec caveau, fosses, flèches et repos", SanctumScenario::chooseLayout)
                .act("donjon construit dans la dimension des donjons", SanctumScenario::submit)
                .until("construction terminée", 1200, () -> BUILT.get() || FAILED.get() != null)
                .check("construction sans erreur", FAILED::get)
                .act("spectateur, interface masquée", () -> {
                    var o = Scenarios.mc().options;
                    fovBefore = o.fov().get();
                    gammaBefore = o.gamma().get();
                    o.fov().set(80);
                    o.gamma().set(0.5);
                    o.hideGui = true;
                    onPlayer(p -> p.setGameMode(GameType.SPECTATOR));
                });
        for (String id : TOUR) {
            s.then(x -> visit(x, id));
        }
        s.act("caveau ouvert (porte cachée retirée)", SanctumScenario::openVault)
                .then(x -> look(x, "tresor-ouvert", () -> vaultView()))
                .then(x -> look(x, "arene-trone", () -> arenaFromThrone()))
                .act("retour : créatif, monde de départ, interface", () -> {
                    var o = Scenarios.mc().options;
                    o.hideGui = false;
                    o.fov().set((int) Math.round(fovBefore));
                    o.gamma().set(gammaBefore);
                    onPlayer(p -> {
                        p.setGameMode(GameType.CREATIVE);
                        ServerLevel overworld = p.server.overworld();
                        BlockPos spawn = overworld.getSharedSpawnPos();
                        p.teleportTo(overworld, spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5, 0, 0);
                    });
                }).always()
                .until("joueur revenu dans le monde de départ", 400,
                        () -> Scenarios.mc().level != null && Scenarios.mc().level.dimension() == Level.OVERWORLD);
        return s;
    }

    // ---------------------------------------------------------------- construction

    private static void chooseLayout() {
        Layout chosen = Scenarios.server(srv -> {
            Kit kit = ArcadiaDungeon.kits().get(KIT).orElseThrow(() -> new IllegalStateException("kit sanctum absent"));
            // La première seed qui montre le plus de pièces de la visite (toujours la même pour un kit donné).
            Layout best = null;
            long shown = 0;
            for (long seed = 1; seed <= 3000 && shown < TOUR.size(); seed++) {
                Layout layout = DungeonAssembler.assemble(kit, seed);
                Set<String> ids = ids(layout);
                long count = ids.stream().filter(TOUR::contains).count();
                if (ids.containsAll(REQUIRED) && count > shown) {
                    best = layout;
                    shown = count;
                }
            }
            if (best == null) {
                throw new IllegalStateException("aucune seed ne montre les pièces demandées");
            }
            return best;
        });
        LAYOUT.set(chosen);
        SelfTest.note("sanctum : seed " + chosen.seed() + ", " + chosen.pieces().size() + " pièces, montrées "
                + TOUR.stream().filter(ids(chosen)::contains).toList());
    }

    private static Set<String> ids(Layout layout) {
        Set<String> ids = new HashSet<>();
        layout.pieces().forEach(p -> ids.add(p.definition().id()));
        return ids;
    }

    private static void submit() {
        BUILT.set(false);
        FAILED.set(null);
        Scenarios.server(srv -> {
            ServerLevel level = srv.getLevel(DungeonDimension.KEY);
            PreparedDungeon dungeon = PreparedDungeon.prepare(srv.getStructureManager(), LAYOUT.get());
            BlockPos origin = InstanceSlots.allocate(level);
            ORIGIN.set(origin);
            ArcadiaDungeon.builder().submit(level, dungeon, origin, () -> BUILT.set(true), FAILED::set);
            return null;
        });
    }

    private static void openVault() {
        Scenarios.server(srv -> {
            ServerLevel level = srv.getLevel(DungeonDimension.KEY);
            for (InstanceMarkers.Placed placed : InstanceMarkers.of(LAYOUT.get(), ORIGIN.get()).all()) {
                if (placed.type() == MarkerType.HIDDEN_DOOR) {
                    for (BlockPos pos : BlockPos.betweenClosed(placed.min(), placed.max())) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
            return null;
        });
    }

    // ---------------------------------------------------------------- caméra

    /** Position des pieds, lacet et tangage. */
    record View(String piece, double x, double y, double z, float yaw, float pitch) {}

    private static void visit(Scenario s, String id) {
        String name = switch (id) {
            case "entrance" -> "depart";
            case "arrow_gallery" -> "piege-fleches";
            case "pit_hall" -> "piege-fosses";
            case "vault" -> "tresor";
            case "fountain" -> "repos";
            case "antechamber" -> "antichambre";
            case "arena" -> "arene";
            default -> "combat-" + id;
        };
        look(s, name, () -> entryView(id));
    }

    private static void look(Scenario s, String name, java.util.function.Supplier<View> where) {
        AtomicReference<View> view = new AtomicReference<>();
        s.act(name + " : caméra placée", () -> {
                    view.set(where.get());
                    if (view.get() == null) {
                        SelfTest.note("sanctum : pas de « " + name + " » dans ce donjon");
                        return;
                    }
                    View v = view.get();
                    onPlayer(p -> p.teleportTo(p.server.getLevel(DungeonDimension.KEY), v.x(), v.y(), v.z(),
                            v.yaw(), v.pitch()));
                })
                .until(name + " : caméra arrivée", 400, () -> {
                    View v = view.get();
                    var player = Scenarios.mc().player;
                    return v == null || (Scenarios.mc().level.dimension() == DungeonDimension.KEY
                            && player.distanceToSqr(v.x(), v.y(), v.z()) < 0.25);
                })
                .act(name + " : aucun écran ouvert", () -> Scenarios.mc().setScreen(null))
                .waitTicks(60)
                .check(name + " : caméra dans la pièce visée", () -> {
                    View v = view.get();
                    if (v == null) {
                        return null;
                    }
                    var player = Scenarios.mc().player;
                    String at = pieceAt(player.blockPosition());
                    return at != null && at.equals(v.piece()) ? null
                            : "caméra en " + player.blockPosition().toShortString() + " dans " + at + " au lieu de " + v.piece();
                })
                .shot(name);
    }

    /** Pièce du plan qui contient ce bloc, {@code null} hors du donjon. */
    private static String pieceAt(BlockPos pos) {
        BlockPos origin = ORIGIN.get();
        Cell cell = new Cell(Math.floorDiv(pos.getX() - origin.getX(), Grid.CELL),
                Math.floorDiv(pos.getY() - origin.getY(), Grid.CELL),
                Math.floorDiv(pos.getZ() - origin.getZ(), Grid.CELL));
        for (PlacedPiece piece : LAYOUT.get().pieces()) {
            if (piece.footprint().contains(cell)) {
                return piece.definition().id();
            }
        }
        return null;
    }

    /** À deux blocs dans la pièce depuis sa porte d'entrée, à hauteur d'homme surélevée, vers le milieu. */
    private static View entryView(String id) {
        Layout layout = LAYOUT.get();
        BlockPos origin = ORIGIN.get();
        for (int i = 0; i < layout.pieces().size(); i++) {
            PlacedPiece piece = layout.pieces().get(i);
            if (!piece.definition().id().equals(id)) {
                continue;
            }
            Exit entry = entry(layout, piece);
            int bx = origin.getX() + entry.cell().x() * Grid.CELL;
            int by = origin.getY() + entry.cell().y() * Grid.CELL;
            int bz = origin.getZ() + entry.cell().z() * Grid.CELL;
            double x = bx + 8.0;
            double z = bz + 8.0;
            int ix = 0;
            int iz = 0;
            switch (entry.side()) {
                case NORTH -> { z = bz + 0.5; iz = 1; }
                case SOUTH -> { z = bz + 15.5; iz = -1; }
                case WEST -> { x = bx + 0.5; ix = 1; }
                case EAST -> { x = bx + 15.5; ix = -1; }
                default -> { }
            }
            x += ix * 1.5;
            z += iz * 1.5;
            double y = by + 4 + 2.2 + (piece.parent() < 0 ? 1.5 : 0);
            BoundingBox box = boxOf(origin, piece);
            double tx = (box.minX() + box.maxX() + 1) / 2.0;
            double tz = (box.minZ() + box.maxZ() + 1) / 2.0;
            double ty = by + 5.5;
            if (id.equals("arena")) {
                ty = by + 2.0;
            }
            return aim(id, x, y, z, tx, ty, tz);
        }
        return null;
    }

    /** La porte par laquelle on arrive : celle qui donne sur la pièce parente (le départ : sa première). */
    private static Exit entry(Layout layout, PlacedPiece piece) {
        if (piece.parent() < 0) {
            return piece.worldExits().getFirst();
        }
        List<Cell> parent = layout.pieces().get(piece.parent()).footprint();
        for (Exit exit : piece.worldExits()) {
            if (parent.contains(exit.cell().neighbor(exit.side()))) {
                return exit;
            }
        }
        return piece.worldExits().getFirst();
    }

    private static View vaultView() {
        Layout layout = LAYOUT.get();
        List<InstanceMarkers.Placed> markers = new ArrayList<>(InstanceMarkers.of(layout, ORIGIN.get()).all());
        BlockPos door = null;
        BlockPos chest = null;
        for (InstanceMarkers.Placed placed : markers) {
            if (placed.type() == MarkerType.HIDDEN_DOOR) {
                door = new BlockPos((placed.min().getX() + placed.max().getX()) / 2, placed.min().getY(),
                        (placed.min().getZ() + placed.max().getZ()) / 2);
            } else if (placed.type() == MarkerType.CHEST && placed.id().equals("vault_chest")) {
                chest = placed.min();
            }
        }
        if (door == null || chest == null) {
            return null;
        }
        double dx = Math.signum(door.getX() - chest.getX());
        double dz = Math.signum(door.getZ() - chest.getZ());
        double x = door.getX() + 0.5 + dx * 4;
        double z = door.getZ() + 0.5 + dz * 4;
        return aim("vault", x, door.getY() + 1.5, z, chest.getX() + 0.5, chest.getY() + 0.5, chest.getZ() + 0.5);
    }

    private static View arenaFromThrone() {
        Layout layout = LAYOUT.get();
        BlockPos origin = ORIGIN.get();
        PlacedPiece arena = layout.boss();
        InstanceMarkers markers = InstanceMarkers.of(layout, origin);
        int index = layout.pieces().indexOf(arena);
        BlockPos boss = markers.bossSpawn(index).orElse(null);
        if (boss == null) {
            return null;
        }
        Exit entry = entry(layout, arena);
        double doorX = origin.getX() + entry.cell().x() * Grid.CELL + 8.0;
        double doorZ = origin.getZ() + entry.cell().z() * Grid.CELL + 8.0;
        // Derrière le boss, à l'opposé de la porte, un peu en hauteur.
        double x = boss.getX() + 0.5 + (boss.getX() + 0.5 - doorX) * 0.55;
        double z = boss.getZ() + 0.5 + (boss.getZ() + 0.5 - doorZ) * 0.55;
        return aim("arena", x, boss.getY() + 4.5, z, doorX, boss.getY() + 2.5, doorZ);
    }

    private static BoundingBox boxOf(BlockPos origin, PlacedPiece piece) {
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (Cell cell : piece.footprint()) {
            minX = Math.min(minX, cell.x());
            minZ = Math.min(minZ, cell.z());
            maxX = Math.max(maxX, cell.x());
            maxZ = Math.max(maxZ, cell.z());
        }
        return new BoundingBox(origin.getX() + minX * Grid.CELL, 0, origin.getZ() + minZ * Grid.CELL,
                origin.getX() + (maxX + 1) * Grid.CELL - 1, 0, origin.getZ() + (maxZ + 1) * Grid.CELL - 1);
    }

    private static View aim(String piece, double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x;
        double dz = tz - z;
        double eye = y + 1.62;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.toDegrees(-Math.atan2(ty - eye, Math.sqrt(dx * dx + dz * dz)));
        return new View(piece, x, y, z, yaw, pitch);
    }

    private static void onPlayer(java.util.function.Consumer<ServerPlayer> action) {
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
