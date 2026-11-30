package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.client.hub.HubScreen;
import com.arcadia.dungeon.core.progression.Levels;
import com.arcadia.dungeon.core.progression.PlayerProgress;
import com.arcadia.dungeon.core.talent.TalentBuild;
import com.arcadia.dungeon.net.SkillFx;
import com.arcadia.dungeon.net.TalentAction;
import com.arcadia.dungeon.net.TalentState;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.talent.TalentStore;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Talents en captures : onglet Talents du hub (arbre du Mage à moitié appris, Chute d'astre débloquée et placée),
 * fiche de survol d'un nœud, puis les effets des trois compétences débloquées sur une dalle, de nuit : Fracture,
 * astre en chute sur sa cible marquée, surcadençage, puis l'éclat de l'astre. Le profil du joueur est rendu tel
 * qu'il était à la fin. Filtre : {@code -Pselftest=talents}.
 */
final class TalentScenario {

    private static final String CLASS = "arcadia_dungeon:mage";
    private static final int LEVEL = 14;
    private static final List<String> BOUGHT = List.of("insight", "insight", "insight", "mending", "mending",
            "potency", "potency", "sharpened", "thrift", "starfall", "cataclysm");
    private static final int X = 144;
    private static final int Z = 64;
    private static final int SIZE = 16;

    private static PlayerProgress saved;
    private static int floorY;

    private TalentScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("talents");
        s.act("classe Mage niveau " + LEVEL + ", talents appris, astre placé", () -> onPlayer(TalentScenario::prepare))
                .until("talents reçus par le client", 200, () -> {
                    TalentState talents = ClientState.INSTANCE.talents();
                    return talents != null && talents.hasTree() && talents.rank(talents.indexOf("starfall")) == 1;
                })
                .act("hub ouvert sur les talents", () -> Scenarios.mc().setScreen(new HubScreen(HubScreen.TALENTS)))
                .until("onglet des talents ouvert", 100, () -> Scenarios.mc().screen instanceof HubScreen hub
                        && hub.tab() == HubScreen.TALENTS)
                .waitTicks(30)
                .check("arbre et emplacements", () -> {
                    TalentState talents = ClientState.INSTANCE.talents();
                    if (talents.nodes().size() < 10) {
                        return "nœuds : " + talents.nodes().size();
                    }
                    return talents.slots().equals(List.of("bolt", "meteor")) && talents.points() == LEVEL - BOUGHT.size()
                            ? null : "emplacements " + talents.slots() + ", points " + talents.points();
                })
                .shot("talents")
                .act("survol d'un nœud", () -> hover("starfall"))
                .waitTicks(5)
                .shot("talents-survol")
                .act("survol d'un nœud verrouillé", () -> hover("comet_rain"))
                .waitTicks(5)
                .shot("talents-verrou")
                .act("dalle de nuit, spectateur, interface masquée", () -> {
                    hover(null);
                    Scenarios.mc().setScreen(null);
                    Scenarios.mc().options.hideGui = true;
                    Scenarios.cmd("time set 18000");
                    Scenarios.server(server -> {
                        stage(server.overworld());
                        return null;
                    });
                    onPlayer(p -> {
                        p.setGameMode(GameType.SPECTATOR);
                        p.teleportTo(p.serverLevel(), X + SIZE / 2.0 + 0.5, floorY + 3.2, Z + SIZE - 0.5, 180, 14);
                    });
                })
                .until("caméra arrivée", 200, () -> Scenarios.mc().player.distanceToSqr(X + SIZE / 2.0 + 0.5,
                        floorY + 3.2, Z + SIZE - 0.5) < 0.5)
                .act("aucun écran", () -> Scenarios.mc().setScreen(null))
                .waitTicks(30)
                .act("Fracture, astre en chute, surcadençage", () -> {
                    spawn("slam", SkillFx.IMPACT, X + 3.5, Z + 8, 4, 11L);
                    spawn("slam", SkillFx.CAST, X + 3.5, Z + 4, 5, 12L);
                    spawn("meteor", SkillFx.IMPACT, X + 8.5, Z + 6, 11, 21L, 90);
                    spawn("meteor", SkillFx.CAST, X + 8.5, Z + 11, 6, 22L);
                    spawn("overclock", SkillFx.CAST, X + 13.5, Z + 8, 30, 31L);
                })
                .waitTicks(1)
                .check("effets actifs", () -> FxEngine.activeCount() >= 5 ? null
                        : "effets actifs : " + FxEngine.activeCount())
                .shot("talents-effets")
                .act("éclat de l'astre, failles qui refroidissent", () -> {
                    spawn("meteor", SkillFx.END, X + 8.5, Z + 6, 3, 23L);
                    spawn("slam", SkillFx.IMPACT, X + 3.5, Z + 10, 14, 13L);
                })
                .waitTicks(1)
                .shot("talents-eclat")
                .act("retour : profil rendu, jour, créatif, interface", () -> {
                    Scenarios.mc().options.hideGui = false;
                    Scenarios.mc().setScreen(null);
                    Scenarios.cmd("time set 6000");
                    onPlayer(p -> {
                        restore(p);
                        p.setGameMode(GameType.CREATIVE);
                        BlockPos spawn = p.serverLevel().getSharedSpawnPos();
                        p.teleportTo(p.serverLevel(), spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5, 0, 0);
                    });
                }).always();
        return s;
    }

    /** Profil gardé pour le rendre à la fin ; classe, niveau et talents posés par le service, comme en jeu. */
    private static void prepare(ServerPlayer player) {
        ProfileStore profiles = ProfileStore.get(player.server);
        saved = profiles.get(player.getUUID());
        ArcadiaDungeon.runs().selectClass(player, CLASS);
        profiles.update(player.getUUID(), progress -> progress.addXp(CLASS,
                Math.max(0, Levels.threshold(LEVEL) - progress.xp(CLASS))));
        TalentStore.get(player.server).put(player.getUUID(), CLASS, TalentBuild.EMPTY);
        for (String node : BOUGHT) {
            ArcadiaDungeon.talents().act(player, new TalentAction(TalentAction.BUY, node, 0));
        }
        ArcadiaDungeon.talents().act(player, new TalentAction(TalentAction.ASSIGN, "meteor", 1));
        ArcadiaDungeon.net().sendTalents(player);
    }

    private static void restore(ServerPlayer player) {
        TalentStore.get(player.server).put(player.getUUID(), CLASS, TalentBuild.EMPTY);
        if (saved != null) {
            PlayerProgress before = saved;
            Map<String, Integer> xp = new HashMap<>(before.classXp());
            ProfileStore.get(player.server).update(player.getUUID(),
                    progress -> new PlayerProgress(before.selectedClass(), xp, progress.records()));
        }
        ArcadiaDungeon.net().sendTalents(player);
    }

    private static void hover(String node) {
        if (Scenarios.mc().screen instanceof HubScreen hub) {
            hub.hoverTalent(node);
        }
    }

    /** Effet joué localement, déjà âgé de {@code age} ticks (sans lanceur : il reste à son point). */
    private static void spawn(String effect, int phase, double x, double z, int age, long seed) {
        spawn(effect, phase, x, z, age, seed, 0);
    }

    private static void spawn(String effect, int phase, double x, double z, int age, long seed, float yaw) {
        var mc = Scenarios.mc();
        FxEngine.receive(new SkillFx(ArcadiaDungeon.MOD_ID + ":" + effect, phase, x, floorY + 1, z, yaw, seed, null,
                mc.level.getGameTime() - age));
    }

    private static void stage(ServerLevel level) {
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
                // Lumière invisible et douce : la dalle se devine, les effets restent la source vive.
                if (!edge && x % 5 == 2 && z % 5 == 2) {
                    level.setBlock(new BlockPos(X + x, floorY + 2, Z + z),
                            Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15), 2);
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
