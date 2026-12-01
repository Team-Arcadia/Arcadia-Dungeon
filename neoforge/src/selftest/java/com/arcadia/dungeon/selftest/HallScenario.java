package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.sanctuary.HallFrame;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import com.arcadia.dungeon.core.sanctuary.SanctuaryLayout;
import com.arcadia.dungeon.sanctuary.SanctuaryNpc;
import com.arcadia.dungeon.sanctuary.SanctuaryStore;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.function.Consumer;

/**
 * Habillage du lieu central en captures (interface masquée) : vues d'ensemble aux mêmes places que les anciennes
 * captures du lieu ({@code lieu-entree}, {@code lieu-vue} : avant/après), vue en diagonale, chacun des trois stands,
 * gros plans de l'astrolabe, d'un pan de machinerie et du cercle de talents, accueil d'un personnage quand on
 * s'approche. Filtre : {@code -Pselftest=hall}.
 */
final class HallScenario {

    private static final int FEET_X = -80;
    private static final int FEET_Z = -40;

    private static BlockPos origin;
    private static SanctuaryLayout layout;

    private HallScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("hall");
        s.act("lieu central posé, de jour, spectateur, interface masquée", () -> {
                    Scenarios.cmd("time set 6000");
                    Scenarios.cmd("weather clear");
                    Scenarios.mc().options.hideGui = true;
                    onPlayer(HallScenario::prepare);
                })
                .check("lieu posé", () -> origin != null ? null : "pose refusée")
                .act("à l'entrée", () -> {
                    SanctuaryLayout.Point a = layout.arrival();
                    at(a.x(), a.y() + 0.1, a.z() - 0.5, 180, 4);
                })
                .waitTicks(100)
                // Après une longue session, les chunks du lieu peuvent arriver après les 100 ticks.
                .until("chunks du lieu reçus par le client", 400,
                        () -> !Scenarios.mc().level.getBlockState(origin.offset(16, 0, 22)).isAir())
                .check("repère du lieu retrouvé côté client", () -> HallFrame.here() ? null : "lieu non reconnu")
                .check("dallage posé (vu du client)", () -> {
                    var state = Scenarios.mc().level.getBlockState(origin.offset(16, 0, 22));
                    var under = Scenarios.mc().level.getBlockState(origin.offset(16, -1, 22));
                    return state.isAir() || !state.canOcclude() ? "dallage : " + state + " dessous " + under : null;
                })
                .shot("hall-entree")
                .act("vue haute au-dessus de l'entrée", () -> look(16.5, 6.0, 25.5, 16.5, 1.0, 6.5))
                .waitTicks(30)
                .shot("hall-vue")
                .act("vue en diagonale depuis l'angle sud-ouest", () -> look(5.5, 3.5, 21.5, 24.0, 5.0, 9.0))
                .waitTicks(30)
                .shot("hall-diagonale")
                .then(sc -> stand(sc, NpcRole.DUNGEON_MASTER, 6.5, 2.6, 4.6, "hall-maitre-donjons"))
                .then(sc -> stand(sc, NpcRole.CLASS_MASTER, 6.5, 2.4, 3.0, "hall-maitre-classes"))
                .then(sc -> stand(sc, NpcRole.MERCHANT, 4.6, 2.2, 2.4, "hall-marchand"))
                .act("astrolabe de près", () -> look(16.5, 3.4, 22.5, 16.5, 6.2, 16.5))
                .waitTicks(30)
                .shot("hall-astrolabe")
                .act("pan de machinerie nord-est", () -> look(19.5, 2.2, 13.5, 25.9, 6.0, 7.1))
                .waitTicks(10)
                .until("bouffée de vapeur de la conduite est", 200,
                        () -> com.arcadia.dungeon.client.sanctuary.HallClient.steamAge(1) == 16)
                .shot("hall-engrenages")
                .act("cercle de talents vu d'en haut", () -> look(20.5, 4.5, 16.5, 23.3, 1.0, 16.5))
                .waitTicks(30)
                .shot("hall-talents")
                .act("loin des personnages", () -> look(16.5, 1.0, 22.5, 16.5, 2.0, 10.5))
                .waitTicks(30)
                .act("on s'approche du marchand", () -> look(7.2, 1.0, 16.5, 3.5, 2.6, 16.5))
                .waitTicks(10)
                .shot("hall-accueil")
                .act("retour : personnages retirés, créatif, interface", () -> {
                    Scenarios.mc().options.hideGui = false;
                    onPlayer(HallScenario::restore);
                }).always();
        return s;
    }

    private static void prepare(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        layout = ArcadiaDungeon.sanctuary().layout().orElseThrow();
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, FEET_X, FEET_Z);
        BlockPos at = ArcadiaDungeon.sanctuary().originFor(new BlockPos(FEET_X, y, FEET_Z)).orElseThrow();
        origin = ArcadiaDungeon.sanctuary().place(level, at).ok() ? at : null;
        player.setGameMode(GameType.SPECTATOR);
    }

    private static void restore(ServerPlayer player) {
        SanctuaryStore.Site site = SanctuaryStore.get(player.server).site();
        if (site != null) {
            player.serverLevel().getEntitiesOfClass(SanctuaryNpc.class, AABB.of(site.bounds()).inflate(2))
                    .forEach(SanctuaryNpc::discard);
            SanctuaryStore.get(player.server).set(null);
        }
        player.setGameMode(GameType.CREATIVE);
        BlockPos spawn = player.serverLevel().getSharedSpawnPos();
        player.teleportTo(player.serverLevel(), spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5, 0, 0);
    }

    /** Caméra devant le stand, à {@code back} blocs du personnage, décalée de côté, tournée vers lui. */
    private static void stand(Scenario s, NpcRole role, double back, double side, double height, String shot) {
        s.act("stand " + role.id(), () -> {
                    SanctuaryLayout.Point p = layout.npcs().stream().filter(n -> n.role() == role).findFirst()
                            .orElseThrow().at();
                    double fx = -Mth.sin(p.yaw() * Mth.DEG_TO_RAD);
                    double fz = Mth.cos(p.yaw() * Mth.DEG_TO_RAD);
                    look(p.x() + fx * back + fz * side, p.y() + height - 1.62, p.z() + fz * back - fx * side,
                            p.x(), p.y() + 2.2, p.z());
                })
                .waitTicks(30)
                .shot(shot);
    }

    private static void at(double x, double y, double z, float yaw, float pitch) {
        onPlayer(p -> p.teleportTo(p.serverLevel(), origin.getX() + x, origin.getY() + y, origin.getZ() + z, yaw,
                pitch));
    }

    /** Joueur (spectateur) aux pieds en (x, y, z) du lieu, œil tourné vers la cible (repère du lieu). */
    private static void look(double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x;
        double dy = ty - (y + 1.62);
        double dz = tz - z;
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90F;
        float pitch = (float) -(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG);
        at(x, y, z, yaw, pitch);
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
