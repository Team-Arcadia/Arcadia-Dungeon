package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.block.FragmentSteleBlock;
import com.arcadia.dungeon.block.FragmentSteleBlockEntity;
import com.arcadia.dungeon.client.fragment.FragmentClient;
import com.arcadia.dungeon.client.fragment.FragmentScreen;
import com.arcadia.dungeon.client.hub.HubScreen;
import com.arcadia.dungeon.fragment.FragmentSetup;
import com.arcadia.dungeon.fragment.FragmentStore;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.function.Consumer;

/**
 * Fragments de récit en captures ({@code -Pselftest=fragments}) : une stèle et un pupitre sur une dalle de roche, la
 * nuit ; non lus (lueur d'indice), écran de lecture après un clic (lecture par le serveur), lus (indice éteint), puis le
 * codex de l'onglet Quêtes du hub (2 / 8, les autres en « ??? ») et la relecture depuis le codex.
 */
final class FragmentScenario {

    private static final int X = 460;
    private static final int Z = 64;
    private static final int SIZE = 12;
    private static final String FIRST = "arcadia_dungeon:peaks_fragment_1";
    private static final String SECOND = "arcadia_dungeon:peaks_fragment_3";
    private static int floorY;

    private FragmentScenario() {}

    private static BlockPos stele() {
        return new BlockPos(X + 4, floorY + 1, Z + 5);
    }

    private static BlockPos lectern() {
        return new BlockPos(X + 7, floorY + 1, Z + 5);
    }

    static Scenario build() {
        Scenario s = new Scenario("fragments");
        s.act("dalle des stèles, codex vidé", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.cmd("time set 18000");
                    Scenarios.server(server -> {
                        stage(server.overworld());
                        return null;
                    });
                    onPlayer(p -> {
                        FragmentStore store = FragmentStore.get(p.server);
                        for (int i = 1; i <= 8; i++) {
                            store.remove(p.getUUID(), "arcadia_dungeon:peaks_fragment_" + i);
                        }
                        FragmentSetup.SERVICE.sync(p);
                        p.setGameMode(GameType.CREATIVE);
                        overview(p);
                    });
                    Scenarios.mc().options.setCameraType(CameraType.FIRST_PERSON);
                    Scenarios.mc().options.hideGui = true;
                })
                .until("joueur sur la dalle", 200, () -> Math.abs(Scenarios.mc().player.getZ() - (Z + 9)) < 6)
                .waitTicks(30)
                .expect("deux stèles connues du client", () -> known() == 2, () -> "stèles " + known())
                .expect("codex vide", () -> FragmentClient.state().entries().isEmpty()
                        && FragmentClient.state().total("arcadia_dungeon:peaks") == 8,
                        () -> "codex " + FragmentClient.state())
                .shot("steles-non-lues")
                .act("caméra stèle", () -> onPlayer(p -> close(p, stele())))
                .waitTicks(20)
                .shot("stele-non-lue")
                .act("caméra pupitre", () -> onPlayer(p -> close(p, lectern())))
                .waitTicks(20)
                .shot("pupitre-non-lu")
                .act("lecture de la stèle (serveur)", () -> {
                    onPlayer(p -> FragmentSetup.SERVICE.read(p, FIRST));
                })
                .until("écran de lecture", 100, () -> Scenarios.mc().screen instanceof FragmentScreen)
                .waitTicks(50)
                .shot("lecture-fragment-1")
                .act("lecture du pupitre", () -> onPlayer(p -> FragmentSetup.SERVICE.read(p, SECOND)))
                .until("second écran", 100, () -> Scenarios.mc().screen instanceof FragmentScreen screen
                        && screen.entry().id().equals(SECOND))
                .waitTicks(50)
                .shot("lecture-fragment-3")
                .act("fermeture", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.mc().options.hideGui = true;
                    onPlayer(FragmentScenario::overview);
                })
                .waitTicks(20)
                .expect("deux fragments découverts", () -> FragmentClient.state().entries().size() == 2,
                        () -> "codex " + FragmentClient.state().entries())
                .shot("steles-lues")
                .act("hub : onglet Quêtes", () -> {
                    Scenarios.mc().options.hideGui = false;
                    Scenarios.mc().setScreen(new HubScreen(HubScreen.QUESTS));
                })
                .until("onglet des quêtes", 100, () -> Scenarios.mc().screen instanceof HubScreen hub
                        && hub.tab() == HubScreen.QUESTS)
                .waitTicks(20)
                .act("clic sur Codex", () -> click(codexX(), codexY()))
                .waitTicks(15)
                .shot("codex-hub")
                .act("relecture depuis le codex", () -> click(cardX(), cardY()))
                .until("écran de relecture", 60, () -> Scenarios.mc().screen instanceof FragmentScreen)
                .waitTicks(50)
                .shot("codex-relecture")
                .act("retour : jour", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.mc().options.hideGui = false;
                    Scenarios.cmd("time set 6000");
                    // Retour au point de départ : le scénario suivant ne doit pas trouver le joueur à 500 blocs.
                    onPlayer(p -> {
                        BlockPos spawn = p.server.overworld().getSharedSpawnPos();
                        p.teleportTo(p.server.overworld(), spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5, 0, 0);
                    });
                }).always();
        return s;
    }

    // ---------------------------------------------------------------- coordonnées du hub (même calcul que l'écran)

    private static int margin() {
        return Math.max(6, Math.min(16, Scenarios.mc().getWindow().getGuiScaledWidth() / 60));
    }

    private static int contentY() {
        return margin() + 22 + 6;
    }

    private static int codexX() {
        var font = Scenarios.mc().font;
        return margin() + font.width(Component.translatable("arcadia_dungeon.hub.quests.title")) + 12 + 2 + 8;
    }

    private static int codexY() {
        return contentY() + 4;
    }

    private static int cardX() {
        return margin() + 40;
    }

    private static int cardY() {
        return contentY() + 14 + 4 + 18 + 10;
    }

    private static void click(int x, int y) {
        if (Scenarios.mc().screen != null) {
            Scenarios.mc().screen.mouseClicked(x, y, 0);
        }
    }

    // ---------------------------------------------------------------- monde

    private static int known() {
        int n = 0;
        for (BlockPos pos : new BlockPos[] {stele(), lectern()}) {
            if (FragmentSteleBlockEntity.CLIENT.containsKey(pos.asLong())) {
                n++;
            }
        }
        return n;
    }

    private static void overview(ServerPlayer p) {
        look(p, X + 5.5, floorY + 2.2, Z + 9.5, X + 6, floorY + 1.4, Z + 5.5);
    }

    private static void close(ServerPlayer p, BlockPos at) {
        look(p, at.getX() + 1.6, floorY + 1.0, at.getZ() + 2.6, at.getX() + 0.5, floorY + 1.6, at.getZ() + 0.5);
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
                var block = edge ? Blocks.POLISHED_BASALT : (x * 7 + z * 3) % 5 == 0 ? Blocks.TUFF_BRICKS
                        : Blocks.POLISHED_TUFF;
                level.setBlock(new BlockPos(X + x, floorY, Z + z), block.defaultBlockState(), 2);
                for (int y = 1; y < 12; y++) {
                    level.setBlock(new BlockPos(X + x, floorY + y, Z + z), Blocks.AIR.defaultBlockState(), 2);
                }
                if (!edge && x % 5 == 1 && z % 5 == 1) {
                    level.setBlock(new BlockPos(X + x, floorY + 5, Z + z),
                            Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 6), 2);
                }
            }
        }
        place(level, stele(), FragmentSteleBlock.Style.STELE, FIRST);
        place(level, lectern(), FragmentSteleBlock.Style.LECTERN, SECOND);
    }

    private static void place(ServerLevel level, BlockPos pos, FragmentSteleBlock.Style style, String id) {
        level.setBlock(pos, FragmentSteleBlock.state(Direction.SOUTH, style, true), 2);
        if (level.getBlockEntity(pos) instanceof FragmentSteleBlockEntity be) {
            be.setFragment(id);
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
