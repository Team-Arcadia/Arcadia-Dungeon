package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.block.FragmentSteleBlock;
import com.arcadia.dungeon.block.FragmentSteleBlockEntity;
import com.arcadia.dungeon.client.decor.DecorClient;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.grid.Grid;
import com.arcadia.dungeon.core.kit.Exit;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.PieceDefinition;
import com.arcadia.dungeon.core.kit.marker.Facing;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.marker.DecorSync;
import com.arcadia.dungeon.world.DungeonDimension;
import com.arcadia.dungeon.world.InstanceMarkers;
import com.arcadia.dungeon.world.PreparedDungeon;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Le kit des Cimes en captures, pièce par pièce (mode « pièces ») : chaque pièce demandée est posée seule dans la
 * dimension des donjons, ses stèles de fragment posées, ses décors et l'atmosphère des Cimes envoyés au client par le
 * vrai chemin ({@link DecorSync}) ; puis 2 à 4 captures : {@code entree} (depuis la porte d'entrée, dans l'axe : ce que
 * voit le joueur), {@code haut} (vue d'ensemble près du plafond), {@code sortie} (du milieu vers la porte suivante) et,
 * pour les signatures, {@code detail} (la stèle ou le premier décor). Fichiers :
 * {@code run/selftest/selftest-shots/cimes-NN-<piece>-<vue>.png}.
 *
 * <p>Commande du mode pièces ({@code -PcimesPieces=all} : toutes les pièces du kit) :
 * {@code ./gradlew :neoforge:runSelfTest --offline -Pselftest=cimes -PcimesPieces=great_shaft,great_forge}
 * (propriété Gradle passée au client en propriété système {@code cimes.pieces} ; à défaut, variable d'environnement
 * {@code CIMES_PIECES}). Sans {@code cimesPieces} : visite complète ({@link CimesTour}).
 */
final class CimesScenario {

    static final ResourceLocation KIT = ArcadiaDungeon.id("peaks");
    private static final List<String> SIGNATURES = List.of("hall_of_colossi", "great_shaft", "great_forge",
            "cloud_ledge", "summit_arena");
    private static final int BX = 40000;
    private static final int BY = 64;
    private static final int BZ = 40000;
    private static final int SPACING = 160;

    private static final AtomicReference<Layout> LAYOUT = new AtomicReference<>();
    private static final AtomicReference<BlockPos> ORIGIN = new AtomicReference<>();
    private static double fovBefore;
    private static double gammaBefore;

    private CimesScenario() {}

    /** Pièces demandées : propriété {@code cimes.pieces}, sinon variable {@code CIMES_PIECES}, sinon toutes. */
    static List<String> wanted() {
        String raw = System.getProperty("cimes.pieces", "");
        if (raw.isBlank()) {
            raw = System.getenv().getOrDefault("CIMES_PIECES", "");
        }
        return raw.isBlank() ? List.of() : Arrays.stream(raw.split("[,;+ ]")).map(String::trim)
                .filter(x -> !x.isEmpty()).toList();
    }

    static Scenario build() {
        Scenario s = new Scenario("cimes");
        List<String> pieces = new ArrayList<>(wanted());
        boolean tour = pieces.isEmpty();
        if (pieces.size() == 1 && pieces.getFirst().equals("all")) {
            pieces.clear();
            pieces.addAll(allPieces());
        }
        s.act("spectateur, interface masquée", () -> {
            var o = Scenarios.mc().options;
            fovBefore = o.fov().get();
            gammaBefore = o.gamma().get();
            o.fov().set(80);
            o.gamma().set(0.5);
            o.hideGui = true;
            SelfTest.note("cimes : pièces " + pieces);
            SanctumScenarioAccess.onPlayer(p -> p.setGameMode(GameType.SPECTATOR));
        });
        if (tour) {
            CimesTour.build(s);
        }
        for (int i = 0; i < pieces.size(); i++) {
            int index = i;
            String id = pieces.get(i);
            s.act(id + " : pièce posée, stèles, décors et atmosphère", () -> place(id, index))
                    .waitTicks(5);
            shot(s, id, "entree", CimesScenario::entryView);
            shot(s, id, "haut", CimesScenario::overView);
            if (SIGNATURES.contains(id)) {
                shot(s, id, "detail", CimesScenario::detailView);
            }
            shot(s, id, "sortie", CimesScenario::exitView);
        }
        s.act("retour : créatif, monde de départ, interface", () -> {
                    var o = Scenarios.mc().options;
                    o.hideGui = false;
                    o.fov().set((int) Math.round(fovBefore));
                    o.gamma().set(gammaBefore);
                    SanctumScenarioAccess.onPlayer(p -> {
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

    private static List<String> allPieces() {
        try {
            Kit kit = ArcadiaDungeon.kits().get(KIT).orElse(null);
            if (kit != null) {
                return kit.pieces().stream().map(PieceDefinition::id).toList();
            }
        } catch (RuntimeException ignored) {
            // kits pas encore chargés au moment de construire la liste : on prend le plan du contrat
        }
        return List.of("gate", "threshold_passage", "threshold_passage_collapsed", "threshold_bend",
                "threshold_guardroom", "hall_of_colossi", "mine_gallery", "mine_gallery_collapsed",
                "mine_gallery_flooded", "mine_gallery_veins", "mine_bend", "mine_fork", "mine_cavern", "mine_crusher",
                "mine_incline", "great_shaft", "mine_cache", "mine_vein_alcove", "forge_passage",
                "forge_passage_embers", "armory", "barracks", "chasm_bridge", "great_forge", "heart_camp",
                "captain_hall", "heart_stairs", "heart_vault", "heart_reliquary", "ascent_stairs",
                "ascent_stairs_snow", "ledge_path", "ledge_path_snow", "ledge_bend", "wind_gap", "cloud_ledge",
                "eyrie", "ascent_cache", "summit_stairs", "summit_shrine", "summit_arena", "alcove_offering");
    }

    // ---------------------------------------------------------------- pose

    private static void place(String id, int index) {
        Scenarios.server(srv -> {
            Kit kit = ArcadiaDungeon.kits().get(KIT).orElseThrow(() -> new IllegalStateException("kit peaks absent"));
            PieceDefinition def = kit.piece(id);
            if (def == null) {
                throw new IllegalStateException("pièce inconnue du kit peaks : " + id);
            }
            Layout layout = new Layout(index, 0, List.of(new PlacedPiece(def, 0, new Cell(0, 0, 0), 0, -1)));
            BlockPos origin = new BlockPos(BX + index * SPACING, BY, BZ);
            ServerLevel level = srv.getLevel(DungeonDimension.KEY);
            PreparedDungeon prepared = PreparedDungeon.prepare(srv.getStructureManager(), layout);
            prepared.place(level, origin, 0);
            InstanceMarkers markers = InstanceMarkers.of(layout, origin);
            int steles = 0;
            for (InstanceMarkers.Placed placed : markers.all()) {
                if (placed.type() == MarkerType.FRAGMENT) {
                    String fragment = placed.marker().params().text("fragment");
                    FragmentSteleBlock.Style style = FragmentSteleBlock.Style.of(placed.marker().params().text("style"));
                    level.setBlock(placed.min(), FragmentSteleBlock.state(facing(placed.marker().facing()), style, true),
                            Block.UPDATE_CLIENTS);
                    if (level.getBlockEntity(placed.min()) instanceof FragmentSteleBlockEntity stele) {
                        stele.setFragment(fragment == null ? "" : fragment);
                    }
                    steles++;
                }
            }
            LAYOUT.set(layout);
            ORIGIN.set(origin);
            int decors = DecorSync.decors(markers).size();
            SelfTest.note("cimes : " + id + " posée en " + origin.toShortString() + ", " + markers.all().size()
                    + " marqueurs, " + decors + " décors, " + steles + " stèles");
            return null;
        });
    }

    private static Direction facing(Facing facing) {
        return facing == null ? Direction.NORTH : switch (facing) {
            case EAST -> Direction.EAST;
            case SOUTH -> Direction.SOUTH;
            case WEST -> Direction.WEST;
            default -> Direction.NORTH;
        };
    }

    /** Décors et atmosphère envoyés une fois le joueur dans la dimension (sinon le client les oublierait). */
    private static void sendDecor() {
        Layout layout = LAYOUT.get();
        BlockPos origin = ORIGIN.get();
        SanctumScenarioAccess.onPlayer(p -> DecorSync.send(p, origin.asLong(), DecorScenario.PEAKS,
                DecorSync.decors(InstanceMarkers.of(layout, origin))));
    }

    // ---------------------------------------------------------------- caméra

    private static void shot(Scenario s, String id, String view, java.util.function.Supplier<SanctumScenario.View> where) {
        String name = id + "-" + view;
        AtomicReference<SanctumScenario.View> at = new AtomicReference<>();
        s.act(name + " : caméra placée", () -> {
                    at.set(where.get());
                    SanctumScenario.View v = at.get();
                    SanctumScenarioAccess.onPlayer(p -> p.teleportTo(p.server.getLevel(DungeonDimension.KEY), v.x(),
                            v.y(), v.z(), v.yaw(), v.pitch()));
                })
                .until(name + " : caméra arrivée", 400, () -> {
                    SanctumScenario.View v = at.get();
                    return Scenarios.mc().level.dimension() == DungeonDimension.KEY
                            && Scenarios.mc().player.distanceToSqr(v.x(), v.y(), v.z()) < 0.25;
                })
                .act(name + " : décors et atmosphère", CimesScenario::sendDecor)
                .act(name + " : aucun écran ouvert", () -> Scenarios.mc().setScreen(null))
                .waitTicks(40)
                .check(name + " : atmosphère des Cimes", () -> DecorClient.atmosphere().equals(DecorScenario.PEAKS)
                        ? null : "atmosphère : " + DecorClient.atmosphere())
                .shot(name);
    }

    private static PlacedPiece piece() {
        return LAYOUT.get().pieces().getFirst();
    }

    private static double[] doorPoint(Exit exit, double inward) {
        BlockPos o = ORIGIN.get();
        int bx = o.getX() + exit.cell().x() * Grid.CELL;
        int by = o.getY() + exit.cell().y() * Grid.CELL;
        int bz = o.getZ() + exit.cell().z() * Grid.CELL;
        double x = bx + 8.0;
        double z = bz + 8.0;
        switch (exit.side()) {
            case NORTH -> z = bz + 0.5 + inward;
            case SOUTH -> z = bz + 15.5 - inward;
            case WEST -> x = bx + 0.5 + inward;
            case EAST -> x = bx + 15.5 - inward;
            default -> { }
        }
        return new double[] {x, by + 4, z};
    }

    private static double[] center() {
        PieceDefinition d = piece().definition();
        BlockPos o = ORIGIN.get();
        return new double[] {o.getX() + d.widthBlocks() / 2.0, o.getY() + 4, o.getZ() + d.depthBlocks() / 2.0};
    }

    /**
     * À 1,5 bloc dans la pièce depuis la porte d'entrée, pieds sur le sol (y + 1), vers la porte suivante (ou le
     * milieu). Pièce verticale (porte suivante à un autre étage) : vers le milieu de la cage, 7 blocs plus haut,
     * pour voir la montée au lieu du mur qu'on longe.
     */
    private static SanctumScenario.View entryView() {
        List<Exit> exits = piece().worldExits();
        double[] door = doorPoint(exits.getFirst(), 1.5);
        if (vertical()) {
            double[] c = center();
            return aim(door[0], door[1] + 1, door[2], c[0], door[1] + 8, c[2]);
        }
        double[] target = exits.size() > 1 ? doorPoint(exits.get(1), 0) : center();
        double ty = exits.size() > 1 ? target[1] + 2.5 : target[1] + 2;
        return aim(door[0], door[1] + 1, door[2], target[0], ty, target[2]);
    }

    /** Porte suivante à un autre étage que l'entrée (escaliers). */
    private static boolean vertical() {
        List<Exit> exits = piece().worldExits();
        return exits.size() > 1 && exits.get(1).cell().y() != exits.getFirst().cell().y();
    }

    /** Vue d'ensemble : au-dessus de la porte d'entrée, en hauteur, regard plongeant vers le fond de la pièce. */
    private static SanctumScenario.View overView() {
        PieceDefinition d = piece().definition();
        BlockPos o = ORIGIN.get();
        double[] in = doorPoint(piece().worldExits().getFirst(), 2.5);
        double[] c = center();
        double y = o.getY() + Math.max(6, d.heightBlocks() - 7);
        return aim(in[0], y, in[2], c[0] + (c[0] - in[0]) * 0.6, o.getY() + 3, c[2] + (c[2] - in[2]) * 0.6);
    }

    /** Du milieu de la pièce vers la porte suivante (la seule porte pour un cul-de-sac) ; escalier : voir exitView. */
    private static SanctumScenario.View exitView() {
        List<Exit> exits = piece().worldExits();
        double[] c = center();
        if (vertical()) {  // depuis la porte haute, vers la porte d'entrée : la cage qu'on vient de gravir
            double[] top = doorPoint(exits.get(1), 1.5);
            double[] in = doorPoint(exits.getFirst(), 0);
            return aim(top[0], top[1] + 1, top[2], in[0], top[1] - 4, in[2]);
        }
        double[] door = doorPoint(exits.size() > 1 ? exits.get(1) : exits.getFirst(), 0);
        double[] from = exits.size() > 1 ? c : doorPoint(exits.getFirst(), 6);
        if (exits.size() > 1 && piece().definition().widthBlocks() <= 16 && piece().definition().depthBlocks() <= 16) {
            from = doorPoint(exits.getFirst(), 5);
        }
        return aim(from[0], Math.max(from[1], door[1]) + 0.5, from[2], door[0], door[1] + 2.5, door[2]);
    }

    /** La stèle de la pièce de près, sinon le premier décor, sinon le milieu. */
    private static SanctumScenario.View detailView() {
        InstanceMarkers markers = InstanceMarkers.of(LAYOUT.get(), ORIGIN.get());
        BlockPos target = null;
        Direction stele = null;
        for (InstanceMarkers.Placed placed : markers.all()) {
            if (placed.type() == MarkerType.FRAGMENT) {
                target = placed.min();
                stele = facing(placed.marker().facing());
                break;
            }
            if (target == null && placed.type() == MarkerType.DECOR) {
                target = placed.min();
            }
        }
        double[] c = center();
        if (target == null) {
            return aim(c[0], c[1] + 2, c[2] + 3, c[0], c[1], c[2] - 6);
        }
        double dx = c[0] - target.getX();
        double dz = c[2] - target.getZ();
        if (stele != null) {
            dx = stele.getStepX();
            dz = stele.getStepZ();
        }
        double len = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
        double x = target.getX() + 0.5 + dx / len * 4;
        double z = target.getZ() + 0.5 + dz / len * 4;
        return aim(x, target.getY() + 0.5, z, target.getX() + 0.5, target.getY() + 1, target.getZ() + 0.5);
    }

    private static SanctumScenario.View aim(double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x;
        double dz = tz - z;
        double eye = y + 1.62;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.toDegrees(-Math.atan2(ty - eye, Math.sqrt(dx * dx + dz * dz)));
        return new SanctumScenario.View(piece().definition().id(), x, y, z, yaw, pitch);
    }

    /** Accès au joueur côté serveur (même aide que les autres scénarios). */
    private static final class SanctumScenarioAccess {
        static void onPlayer(java.util.function.Consumer<net.minecraft.server.level.ServerPlayer> action) {
            EnemyScenario.onPlayer(action);
        }
    }
}
