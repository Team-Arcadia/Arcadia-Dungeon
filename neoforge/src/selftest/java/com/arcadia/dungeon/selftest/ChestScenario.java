package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.chest.ChestClient;
import com.arcadia.dungeon.core.gear.ChestStyle;
import com.arcadia.dungeon.marker.ChestReveal;
import com.arcadia.dungeon.net.SkillFx;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;
import java.util.function.Consumer;

/**
 * Coffres de donjon en captures ({@code -Pselftest=chests}) : cinq coffres vanilla posés sur une dalle de nuit, chacun
 * déclaré au client avec son allure par le même message que le serveur ({@link ChestReveal#FX}, passé par
 * {@link ClientState#skillFx}). Vue d'ensemble fermée, puis pour chaque coffre : fermé de près, serrure qui se
 * déverrouille, couvercle qui s'ouvre avec la lumière, ouvert avec ses effets ; l'ensemble ouvert ; enfin le bloc du
 * mod et son écran de butin ({@link ChestLootScenario}).
 */
final class ChestScenario {

    private static final int X = 400;
    private static final int Z = 64;
    private static final int SIZE = 18;
    private static final int ROW = Z + 9;
    private static int floorY;

    private ChestScenario() {}

    private static BlockPos chest(ChestStyle style) {
        return new BlockPos(X + 2 + style.ordinal() * 3, floorY + 1, ROW);
    }

    static Scenario build() {
        Scenario s = new Scenario("chests");
        s.act("dalle de nuit des coffres", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.cmd("time set 18000");
                    Scenarios.server(server -> {
                        stage(server.overworld());
                        return null;
                    });
                    onPlayer(p -> {
                        p.setGameMode(GameType.CREATIVE);
                        overview(p);
                    });
                    Scenarios.mc().options.setCameraType(CameraType.FIRST_PERSON);
                    Scenarios.mc().options.hideGui = true;
                })
                .until("joueur sur la dalle", 200, () -> Math.abs(Scenarios.mc().player.getZ() - ROW) < 14)
                .waitTicks(20)
                .act("coffres déclarés au client (fermés)", () -> {
                    for (ChestStyle style : ChestStyle.values()) {
                        send(style, false);
                    }
                })
                .waitTicks(10)
                .expect("cinq coffres connus du client", () -> known() == 5, () -> "coffres connus " + known())
                .shot("coffres-fermes");
        for (ChestStyle style : ChestStyle.values()) {
            String name = "coffre-" + style.id();
            s.act("caméra " + style.id(), () -> onPlayer(p -> close(p, style)))
                    .waitTicks(15)
                    .shot(name + "-1-ferme")
                    .act("ouverture " + style.id(), () -> send(style, true))
                    .waitTicks(5)
                    .shot(name + "-2-serrure")
                    .waitTicks(10)
                    .shot(name + "-3-ouverture")
                    .waitTicks(style.tier() >= ChestStyle.LEGENDARY.tier() ? 4 : 10)
                    .shot(name + "-4-effets")
                    .then(part -> Angles.around(part, name, () -> {
                        BlockPos at = chest(style);
                        return new Vec3(at.getX() + 0.5, at.getY() + 0.9, at.getZ() + 0.5);
                    }, 0.9, 4))
                    .waitTicks(60)
                    .shot(name + "-5-ouvert");
        }
        s.act("vue d'ensemble ouverte", () -> onPlayer(ChestScenario::overview))
                .waitTicks(15)
                .shot("coffres-ouverts")
                .then(part -> ChestLootScenario.add(part, () -> new BlockPos(X + 8, floorY + 1, ROW + 5),
                        ChestScenario::onPlayer))
                .act("retour : jour, interface", () -> {
                    Scenarios.mc().options.hideGui = false;
                    Scenarios.cmd("time set 6000");
                }).always();
        return s;
    }

    private static int known() {
        int n = 0;
        for (ChestStyle style : ChestStyle.values()) {
            BlockPos pos = chest(style);
            if (ChestClient.knows(pos)) {
                n++;
            }
        }
        return n;
    }

    /** Le message que le serveur envoie (entrée en donjon : fermé ; première ouverture : ouvert, heure de jeu). */
    private static void send(ChestStyle style, boolean opened) {
        BlockPos pos = chest(style);
        long now = Scenarios.mc().level.getGameTime();
        ClientState.INSTANCE.skillFx(new SkillFx(ChestReveal.FX, style.ordinal() + (opened ? ChestReveal.OPENED : 0),
                pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, Direction.SOUTH.toYRot(), pos.asLong(),
                new UUID(0L, 0L), now));
    }

    private static void overview(ServerPlayer p) {
        look(p, X + 8.5, floorY + 3.2, ROW + 6.0, X + 8.5, floorY + 1.3, ROW + 0.5);
    }

    private static void close(ServerPlayer p, ChestStyle style) {
        BlockPos at = chest(style);
        boolean big = style.tier() >= ChestStyle.LEGENDARY.tier();
        boolean boss = style == ChestStyle.BOSS;
        double back = boss ? 2.6 : big ? 2.1 : 1.8;
        look(p, at.getX() + 0.5 + back * 0.45, floorY + (boss ? 1.5 : 1.15), at.getZ() + 0.5 + back,
                at.getX() + 0.5, floorY + 1.4 + (boss ? 0.6 : 0.35), at.getZ() + 0.5);
    }

    private static void look(ServerPlayer p, double cx, double cy, double cz, double lx, double ly, double lz) {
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
                for (int y = 1; y < 16; y++) {
                    level.setBlock(new BlockPos(X + x, floorY + y, Z + z), Blocks.AIR.defaultBlockState(), 2);
                }
                if (!edge && x % 5 == 2 && z % 5 == 2) {
                    level.setBlock(new BlockPos(X + x, floorY + 5, Z + z),
                            Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 9), 2);
                }
            }
        }
        for (ChestStyle style : ChestStyle.values()) {
            level.setBlock(chest(style), Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH), 2);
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
