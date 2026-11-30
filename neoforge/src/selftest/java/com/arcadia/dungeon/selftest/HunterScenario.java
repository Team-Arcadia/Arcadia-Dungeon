package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.client.fx.StaffChargeFx;
import com.arcadia.dungeon.client.hub.HubScreen;
import com.arcadia.dungeon.core.progression.Levels;
import com.arcadia.dungeon.core.progression.PlayerProgress;
import com.arcadia.dungeon.core.talent.TalentBuild;
import com.arcadia.dungeon.entity.FamiliarEntity;
import com.arcadia.dungeon.entity.ModEntities;
import com.arcadia.dungeon.item.ModItems;
import com.arcadia.dungeon.net.RunHud;
import com.arcadia.dungeon.net.SkillFx;
import com.arcadia.dungeon.net.TalentState;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.talent.TalentStore;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Chasseur en captures : arc en main et familier dans le HUD, arc tendu à la première personne puis de face avec le
 * familier, flèche chargée et pluie de flèches, morsure et bond du familier avec la marque sur la cible, chute du
 * familier, puis l'onglet Classes (quatre classes) et l'arbre du Chasseur. Le joueur n'est pas en partie : le serveur
 * refuse le tir, le familier est posé à la main ; seul le dessin est vérifié. Filtre : {@code -Pselftest=hunter}.
 */
final class HunterScenario {

    private static final String CLASS = "arcadia_dungeon:hunter";
    private static final int X = 240;
    private static final int Z = 64;
    private static final int SIZE = 16;
    private static final int LEVEL = 8;

    private static int floorY;
    private static PlayerProgress saved;
    private static ItemStack savedHand = ItemStack.EMPTY;
    private static FamiliarEntity pet;
    private static ArmorStand prey;

    private HunterScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("hunter");
        s.act("dalle de nuit, Chasseur, arc en main, familier et proie", () -> {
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
                        p.getInventory().setItem(0, new ItemStack(ModItems.HUNTER_BOW.get()));
                        p.setGameMode(GameType.CREATIVE);
                        p.teleportTo(p.serverLevel(), X + 8.5, floorY + 1, Z + 2.5, 0, 6);
                        ServerLevel level = p.serverLevel();
                        pet = ModEntities.FAMILIAR.get().create(level);
                        pet.moveTo(X + 7.2, floorY + 1, Z + 4.4, 200, 0);
                        pet.setNoAi(true);
                        level.addFreshEntity(pet);
                        // Mannequin de cuivre (le monde de test est paisible : pas de monstre).
                        prey = EntityType.ARMOR_STAND.create(level);
                        prey.moveTo(X + 11, floorY + 1, Z + 10, 180, 0);
                        prey.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CHAINMAIL_HELMET));
                        prey.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.CHAINMAIL_CHESTPLATE));
                        prey.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.CHAINMAIL_LEGGINGS));
                        prey.setInvulnerable(true);
                        level.addFreshEntity(prey);
                    });
                })
                .until("joueur arrivé", 200, () -> Scenarios.mc().player.distanceToSqr(X + 8.5, floorY + 1, Z + 2.5) < 0.5)
                .until("arc en main", 100, () -> Scenarios.mc().player.getMainHandItem().is(ModItems.HUNTER_BOW.get()))
                .until("familier reçu par le client", 100, () -> !Scenarios.mc().level
                        .getEntitiesOfClass(FamiliarEntity.class, Scenarios.mc().player.getBoundingBox().inflate(8))
                        .isEmpty())
                .act("HUD de partie simulé", HunterScenario::fakeHud)
                .waitTicks(20)
                .act("messages effacés", HunterScenario::quiet)
                .shot("chasseur-hud")
                .act("arc tendu", () -> {
                    fakeHud();
                    Scenarios.mc().options.keyUse.setDown(true);
                })
                .until("arc pleinement tendu", 100, () -> StaffChargeFx.progress(Scenarios.mc().player, 0) >= 1)
                .waitTicks(4)
                .act("messages effacés", HunterScenario::quiet)
                .shot("chasseur-arc-tendu")
                .act("vue de face, arc toujours tendu", () -> {
                    Scenarios.mc().options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                    quiet();
                })
                .waitTicks(6)
                .act("messages effacés", HunterScenario::quiet)
                .shot("chasseur-arc-face")
                .act("relâché, vue de dos : flèche chargée, pluie de flèches", () -> {
                    var mc = Scenarios.mc();
                    mc.options.keyUse.setDown(false);
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                })
                .waitTicks(4)
                .act("effets des flèches", () -> {
                    quiet();
                    var mc = Scenarios.mc();
                    long now = mc.level.getGameTime();
                    var me = mc.player.getUUID();
                    FxEngine.receive(new SkillFx(ArcadiaDungeon.MOD_ID + ":charged_arrow", SkillFx.CAST,
                            X + 11, floorY + 1.5, Z + 10, 0, 61L, me, now - 3));
                    FxEngine.receive(new SkillFx(ArcadiaDungeon.MOD_ID + ":hunter_arrow", SkillFx.IMPACT,
                            X + 11.5, floorY + 1.4, Z + 9, 0, 62L, null, now - 2));
                    FxEngine.receive(new SkillFx(ArcadiaDungeon.MOD_ID + ":volley", SkillFx.IMPACT,
                            X + 4.5, floorY + 1, Z + 10, 0, 63L, null, now - 9));
                })
                .waitTicks(1)
                .check("effets actifs", () -> FxEngine.activeCount() >= 3 ? null : "effets : " + FxEngine.activeCount())
                .shot("chasseur-fleches")
                .act("familier sur la proie : bond, morsure, marque", () -> {
                    quiet();
                    Scenarios.server(server -> {
                        pet.teleportTo(X + 11, floorY + 1, Z + 8.9);
                        pet.setYRot(0);
                        pet.setYHeadRot(0);
                        pet.yBodyRot = 0;
                        pet.pounced();
                        return null;
                    });
                    var mc = Scenarios.mc();
                    long now = mc.level.getGameTime();
                    FxEngine.receive(new SkillFx(ArcadiaDungeon.MOD_ID + ":pounce", SkillFx.IMPACT,
                            X + 11, floorY + 2, Z + 10, 0, 71L, null, now - 2));
                    FxEngine.receive(new SkillFx(ArcadiaDungeon.MOD_ID + ":mark", SkillFx.IMPACT,
                            X + 11, floorY + 1 + 1.98, Z + 10, 0, 72L, null, now - 20));
                })
                .waitTicks(4)
                .act("morsure", () -> {
                    Scenarios.server(server -> {
                        pet.bit();
                        return null;
                    });
                    var mc = Scenarios.mc();
                    FxEngine.receive(new SkillFx(ArcadiaDungeon.MOD_ID + ":familiar_bite", SkillFx.IMPACT,
                            X + 11, floorY + 2, Z + 9.7, 0, 73L, null, mc.level.getGameTime() - 1));
                })
                .waitTicks(3)
                .act("messages effacés", HunterScenario::quiet)
                .shot("chasseur-bond-marque")
                .act("le familier tombe, un autre s'assemble", () -> {
                    Scenarios.server(server -> {
                        pet.setNoAi(false);
                        pet.hurt(pet.damageSources().generic(), 1000);
                        return null;
                    });
                    var mc = Scenarios.mc();
                    long now = mc.level.getGameTime();
                    FxEngine.receive(new SkillFx(ArcadiaDungeon.MOD_ID + ":familiar_down", SkillFx.CAST,
                            X + 11, floorY + 1, Z + 8.9, 0, 81L, null, now));
                    FxEngine.receive(new SkillFx(ArcadiaDungeon.MOD_ID + ":familiar_summon", SkillFx.CAST,
                            X + 4.5, floorY + 1, Z + 6, 0, 82L, null, now - 8));
                })
                .waitTicks(10)
                .act("messages effacés", HunterScenario::quiet)
                .shot("chasseur-chute")
                .act("hub ouvert sur les classes", () -> {
                    var mc = Scenarios.mc();
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                    ClientState.INSTANCE.runHud(null);
                    mc.setScreen(new HubScreen(HubScreen.CLASSES));
                })
                .until("onglet des classes ouvert", 100, () -> Scenarios.mc().screen instanceof HubScreen hub
                        && hub.tab() == HubScreen.CLASSES)
                .waitTicks(30)
                .shot("chasseur-classes")
                .act("talents du Chasseur appris", () -> onPlayer(HunterScenario::talents))
                .until("talents reçus par le client", 200, () -> {
                    TalentState talents = ClientState.INSTANCE.talents();
                    return talents != null && talents.hasTree() && talents.indexOf("hunters_mark") >= 0
                            && talents.rank(talents.indexOf("hunters_mark")) == 1;
                })
                .act("hub ouvert sur les talents", () -> Scenarios.mc().setScreen(new HubScreen(HubScreen.TALENTS)))
                .until("onglet des talents ouvert", 100, () -> Scenarios.mc().screen instanceof HubScreen hub
                        && hub.tab() == HubScreen.TALENTS)
                .waitTicks(30)
                .check("arbre du Chasseur", () -> ClientState.INSTANCE.talents().nodes().size() == 12 ? null
                        : "nœuds : " + ClientState.INSTANCE.talents().nodes().size())
                .shot("chasseur-talents")
                .act("retour : entités retirées, arc rendu, classe, jour", () -> {
                    var mc = Scenarios.mc();
                    mc.setScreen(null);
                    mc.options.keyUse.setDown(false);
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                    Scenarios.cmd("time set 6000");
                    onPlayer(p -> {
                        if (pet != null) {
                            pet.discard();
                        }
                        if (prey != null) {
                            prey.discard();
                        }
                        p.getInventory().setItem(0, savedHand);
                        TalentStore.get(p.server).put(p.getUUID(), CLASS, TalentBuild.EMPTY);
                        if (saved != null) {
                            PlayerProgress before = saved;
                            ProfileStore.get(p.server).update(p.getUUID(), progress ->
                                    new PlayerProgress(before.selectedClass(), before.classXp(), progress.records()));
                        }
                        BlockPos spawn = p.serverLevel().getSharedSpawnPos();
                        p.teleportTo(p.serverLevel(), spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5, 0, 0);
                    });
                }).always();
        return s;
    }

    private static void talents(ServerPlayer player) {
        ProfileStore.get(player.server).update(player.getUUID(), progress -> progress.addXp(CLASS,
                Math.max(0, Levels.threshold(LEVEL) - progress.xp(CLASS))));
        TalentStore.get(player.server).put(player.getUUID(), CLASS, new TalentBuild(Map.of("keen_eye", 2,
                "bonded_core", 2, "honed_fangs", 1, "fletching", 1, "hunters_mark", 1), List.of("mark", "pounce")));
        ArcadiaDungeon.net().sendTalents(player);
    }

    /** HUD d'une partie de Chasseur (énergie, recharges, familier blessé, un allié). */
    private static void fakeHud() {
        ClientState.INSTANCE.runHud(new RunHud(3, 3, 1260, 34_740, 2, 9, 96, 120,
                List.of("arcadia_dungeon.skill.volley", "arcadia_dungeon.skill.pounce"), List.of(0, 120),
                List.of(280, 200), 0, List.of(new RunHud.Mate("Ilya", 15, 20, false)), "", -1, false,
                new RunHud.Familiar(15, 24, 0, 400, false)));
    }

    private static void quiet() {
        fakeHud();
        Scenarios.mc().gui.setOverlayMessage(Component.empty(), false);
        Scenarios.mc().gui.getChat().clearMessages(false);
    }

    private static void stage(ServerLevel level) {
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
                            Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 13), 2);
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
