package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.client.fx.StaffChargeFx;
import com.arcadia.dungeon.core.progression.PlayerProgress;
import com.arcadia.dungeon.item.ModItems;
import com.arcadia.dungeon.net.RunHud;
import com.arcadia.dungeon.net.SkillFx;
import com.arcadia.dungeon.profile.ProfileStore;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.List;
import java.util.function.Consumer;

/**
 * Tir chargé du bâton du Mage en captures : clic droit maintenu à la première personne (jauge autour du viseur à
 * moitié, puis pleine), charge vue de face à la troisième personne, puis le missile chargé en vol et son éclat au
 * sol. Le HUD de partie est simulé côté client (le joueur n'est pas en partie : le serveur refuse le tir, seul le
 * dessin est vérifié). Filtre : {@code -Pselftest=staff}.
 */
final class StaffScenario {

    private static final String CLASS = "arcadia_dungeon:mage";
    private static final int X = 176;
    private static final int Z = 64;
    private static final int SIZE = 16;

    private static int floorY;
    private static PlayerProgress saved;
    private static ItemStack savedHand = ItemStack.EMPTY;

    private StaffScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("staff");
        s.act("dalle de nuit, Mage, bâton en main", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.cmd("time set 18000");
                    Scenarios.server(server -> {
                        stage(server.overworld());
                        return null;
                    });
                    onPlayer(p -> {
                        saved = ProfileStore.get(p.server).get(p.getUUID());
                        ArcadiaDungeon.runs().selectClass(p, CLASS);
                        savedHand = p.getMainHandItem().copy();
                        p.getInventory().selected = 0;
                        p.getInventory().setItem(0, new ItemStack(ModItems.MAGE_STAFF.get()));
                        p.setGameMode(GameType.CREATIVE);
                        p.teleportTo(p.serverLevel(), X + SIZE / 2.0 + 0.5, floorY + 1, Z + 2.5, 0, 8);
                    });
                })
                .until("joueur arrivé", 200, () -> Scenarios.mc().player.distanceToSqr(X + SIZE / 2.0 + 0.5,
                        floorY + 1, Z + 2.5) < 0.5)
                .until("bâton en main", 100, () -> Scenarios.mc().player.getMainHandItem()
                        .is(ModItems.MAGE_STAFF.get()))
                .act("HUD de partie simulé", StaffScenario::fakeHud)
                .waitTicks(20)
                .act("clic droit maintenu", () -> {
                    fakeHud();
                    Scenarios.mc().options.keyUse.setDown(true);
                })
                .until("charge à moitié", 100, () -> StaffChargeFx.progress(Scenarios.mc().player, 0) >= 0.5f)
                .act("message de refus effacé", StaffScenario::quietOverlay)
                .check("jauge visible", () -> StaffChargeFx.progress(Scenarios.mc().player, 0) < 1 ? null
                        : "charge déjà pleine")
                .shot("baton-charge")
                .until("charge pleine", 100, () -> StaffChargeFx.progress(Scenarios.mc().player, 0) >= 1)
                .waitTicks(6)
                .act("HUD rafraîchi", () -> {
                    fakeHud();
                    quietOverlay();
                })
                .shot("baton-charge-pleine")
                .act("relâché, vue de face", () -> {
                    Scenarios.mc().options.keyUse.setDown(false);
                    Scenarios.mc().options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                })
                .waitTicks(5)
                .act("nouvelle charge", () -> Scenarios.mc().options.keyUse.setDown(true))
                .until("charge pleine de face", 100, () -> StaffChargeFx.progress(Scenarios.mc().player, 0) >= 1)
                .waitTicks(4)
                .act("messages effacés", () -> {
                    fakeHud();
                    quietOverlay();
                })
                .shot("baton-charge-face")
                .act("relâché, vue de dos, tir chargé et éclat", () -> {
                    Scenarios.mc().options.keyUse.setDown(false);
                    Scenarios.mc().options.setCameraType(CameraType.THIRD_PERSON_BACK);
                })
                .waitTicks(5)
                .act("missile chargé en vol, éclat au sol", () -> {
                    fakeHud();
                    quietOverlay();
                    var mc = Scenarios.mc();
                    long now = mc.level.getGameTime();
                    var me = mc.player.getUUID();
                    FxEngine.receive(new SkillFx(ArcadiaDungeon.MOD_ID + ":charged_missile", SkillFx.CAST,
                            X + 15.5, floorY + 1.8, Z + 9, 0, 41L, me, now - 4));
                    FxEngine.receive(new SkillFx(ArcadiaDungeon.MOD_ID + ":charged_missile", SkillFx.IMPACT,
                            X + 5.5, floorY + 1.4, Z + 12, 0, 42L, null, now - 4));
                    FxEngine.receive(new SkillFx(ArcadiaDungeon.MOD_ID + ":arcane_missile", SkillFx.IMPACT,
                            X + 2.5, floorY + 1.4, Z + 7, 0, 43L, null, now - 3));
                })
                .waitTicks(1)
                .check("effets actifs", () -> FxEngine.activeCount() >= 3 ? null
                        : "effets actifs : " + FxEngine.activeCount())
                .shot("baton-tir-charge")
                .act("retour : bâton rendu, classe, jour, première personne", () -> {
                    var mc = Scenarios.mc();
                    mc.options.keyUse.setDown(false);
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                    Scenarios.cmd("time set 6000");
                    onPlayer(p -> {
                        p.getInventory().setItem(0, savedHand);
                        if (saved != null) {
                            PlayerProgress before = saved;
                            ProfileStore.get(p.server).update(p.getUUID(), progress ->
                                    new PlayerProgress(before.selectedClass(), progress.classXp(), progress.records()));
                        }
                        BlockPos spawn = p.serverLevel().getSharedSpawnPos();
                        p.teleportTo(p.serverLevel(), spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5, 0, 0);
                    });
                }).always();
        return s;
    }

    /** HUD d'une partie de Mage (vies, chrono, salles, énergie, recharges, un allié), frais pour quelques ticks. */
    private static void fakeHud() {
        ClientState.INSTANCE.runHud(new RunHud(3, 3, 1260, 34_740, 2, 9, 118, 140,
                List.of("arcadia_dungeon.skill.bolt", "arcadia_dungeon.skill.healing_circle"), List.of(0, 140),
                List.of(30, 300), 0, List.of(new RunHud.Mate("Ilya", 15, 20, false)), "", -1, false));
    }

    /** Le serveur refuse le tir hors partie : son message n'a rien à faire sur la capture. */
    private static void quietOverlay() {
        Scenarios.mc().gui.setOverlayMessage(Component.empty(), false);
        Scenarios.mc().gui.getChat().clearMessages(false);
    }

    private static void stage(ServerLevel level) {
        // Chunks chargés d'abord : sinon la hauteur lue est celle du vide.
        for (int cx = (X - 1) >> 4; cx <= (X + SIZE) >> 4; cx++) {
            for (int cz = (Z - 6) >> 4; cz <= (Z + SIZE) >> 4; cz++) {
                level.getChunk(cx, cz);
            }
        }
        floorY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, X, Z) - 1;
        for (int x = -1; x <= SIZE; x++) {
            for (int z = -6; z <= SIZE; z++) {
                boolean edge = x < 0 || z < 0 || x >= SIZE || z >= SIZE;
                var block = edge ? Blocks.OXIDIZED_CUT_COPPER : (x + z) % 2 == 0 ? Blocks.POLISHED_DEEPSLATE
                        : Blocks.DEEPSLATE_TILES;
                level.setBlock(new BlockPos(X + x, floorY, Z + z), block.defaultBlockState(), 2);
                for (int y = 1; y < 10; y++) {
                    level.setBlock(new BlockPos(X + x, floorY + y, Z + z), Blocks.AIR.defaultBlockState(), 2);
                }
                if (!edge && x % 5 == 2 && z % 5 == 2) {
                    level.setBlock(new BlockPos(X + x, floorY + 2, Z + z),
                            Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 12), 2);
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
