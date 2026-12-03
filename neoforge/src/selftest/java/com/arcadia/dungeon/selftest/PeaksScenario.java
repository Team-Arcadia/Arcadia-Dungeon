package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.dialogue.DialogueClient;
import com.arcadia.dungeon.client.dialogue.DialogueOverlay;
import com.arcadia.dungeon.client.dialogue.Portraits;
import com.arcadia.dungeon.client.fx.BossIntro;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.core.dialogue.DialogueVoice;
import com.arcadia.dungeon.core.dialogue.Expression;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.core.fx.BossTimelines;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.entity.enemy.HazardEntity;
import com.arcadia.dungeon.entity.enemy.ModEnemies;
import com.arcadia.dungeon.entity.enemy.PeaksBannerEntity;
import com.arcadia.dungeon.entity.enemy.PeaksBulwarkEntity;
import com.arcadia.dungeon.entity.enemy.PeaksCaptainEntity;
import com.arcadia.dungeon.entity.enemy.PeaksChampionEntity;
import com.arcadia.dungeon.entity.enemy.PeaksGolemEntity;
import com.arcadia.dungeon.entity.enemy.PeaksHoundEntity;
import com.arcadia.dungeon.entity.enemy.PeaksPikemanEntity;
import com.arcadia.dungeon.entity.enemy.PeaksRockEntity;
import com.arcadia.dungeon.entity.enemy.PeaksSquireEntity;
import com.arcadia.dungeon.net.DialogueState;
import com.arcadia.dungeon.net.SkillFx;
import com.arcadia.dungeon.world.WorldWork;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static com.arcadia.dungeon.selftest.EnemyScenario.at;
import static com.arcadia.dungeon.selftest.EnemyScenario.z;

/**
 * Ennemis des Cimes en captures : alignement au repos, puis pour chaque geste de chaque ennemi une image pendant
 * l'anticipation (pose et alerte au sol) et une au coup ; bannière du capitaine plantée puis abattue ; boss dans ses
 * trois phases (piliers posés, onde, piliers brisés, éboulement, épée plantée) et sa mort. Scène de roche sombre
 * éclairée d'ambre. Vues rasante, de côté et de dessus pour les effets nouveaux (rocher, rempart, roche qui surgit,
 * limite de l'éboulement). Filtre : {@code -Pselftest=peaks}.
 */
final class PeaksScenario {

    private static final double CX = 14;
    private static final double CZ = 15;
    private static UUID current;
    private static double fovBefore;

    private PeaksScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("peaks");
        s.act("difficulté normale, spectateur, interface masquée, scène de roche", () -> {
            var o = Scenarios.mc().options;
            fovBefore = o.fov().get();
            o.fov().set(50);
            o.hideGui = true;
            EnemyScenario.server(level -> {
                level.getServer().setDifficulty(Difficulty.NORMAL, true);
                EnemyScenario.stage(level);
                rockStage(level);
                clear(level);
                return null;
            });
            EnemyScenario.onPlayer(p -> p.setGameMode(GameType.SPECTATOR));
        });
        // -Pselftest=peaks,champion : le boss seul (tenue de l'épée, coups, mort), pour le régler vite.
        if (!System.getProperty("arcadia_dungeon.selftest", "").contains("champion")) {
            lineup(s);
            enemy(s, ModEnemies.PEAKS_SQUIRE.get(), 5.5, 1.2);
            move(s, "ecuyer-taille", PeaksSquireEntity.DEFAULTS, PeaksSquireEntity.SLASH, CX, 12, 2, false);
            move(s, "ecuyer-fauchage", PeaksSquireEntity.DEFAULTS, PeaksSquireEntity.CLEAVE, CX, 12, 2, false);
            move(s, "ecuyer-fente", PeaksSquireEntity.DEFAULTS, PeaksSquireEntity.LUNGE, CX, 9, 4, false);
            enemy(s, ModEnemies.PEAKS_BULWARK.get(), 6, 1.3);
            move(s, "pavois-poussee", PeaksBulwarkEntity.DEFAULTS, PeaksBulwarkEntity.SHOVE, CX, 12, 2, false);
            move(s, "pavois-fracas", PeaksBulwarkEntity.DEFAULTS, PeaksBulwarkEntity.QUAKE, CX, 12, 2, false);
            move(s, "pavois-rempart", PeaksBulwarkEntity.DEFAULTS, PeaksBulwarkEntity.WARD, CX, 12, 12, true);
            enemy(s, ModEnemies.PEAKS_PIKEMAN.get(), 7, 1.4);
            move(s, "piquier-estoc", PeaksPikemanEntity.DEFAULTS, PeaksPikemanEntity.THRUST, CX, 10, 2, false);
            move(s, "piquier-balayage", PeaksPikemanEntity.DEFAULTS, PeaksPikemanEntity.SWEEP, CX, 12, 2, false);
            move(s, "piquier-repli", PeaksPikemanEntity.DEFAULTS, PeaksPikemanEntity.BACKSTEP, CX, 12,
                    PeaksPikemanEntity.REPLY_WARN + 2, false);
            enemy(s, ModEnemies.PEAKS_HOUND.get(), 5, 0.6);
            move(s, "molosse-morsure", PeaksHoundEntity.DEFAULTS, PeaksHoundEntity.BITE, CX, 12, 2, false);
            move(s, "molosse-bond", PeaksHoundEntity.DEFAULTS, PeaksHoundEntity.POUNCE, CX, 8, 4, false);
            move(s, "molosse-traversee", PeaksHoundEntity.DEFAULTS, PeaksHoundEntity.DART, CX, 11, 3, false);
            enemy(s, ModEnemies.PEAKS_GOLEM.get(), 9, 2.2);
            move(s, "golem-lancer", PeaksGolemEntity.DEFAULTS, PeaksGolemEntity.HURL, CX, 6, 7, true);
            move(s, "golem-pluie", PeaksGolemEntity.DEFAULTS, PeaksGolemEntity.BARRAGE, CX, 6, PeaksGolemEntity.FLIGHT + 2,
                    false);
            move(s, "golem-seisme", PeaksGolemEntity.DEFAULTS, PeaksGolemEntity.QUAKE, CX, 12, 2, false);
            captain(s);
            intro(s);
        }
        champion(s);
        s.act("retour : scène vidée, paisible, créatif, interface", () -> {
            var o = Scenarios.mc().options;
            o.hideGui = false;
            o.fov().set((int) Math.round(fovBefore));
            EnemyScenario.server(level -> {
                clear(level);
                WorldWork.finishNowForTest();
                level.getServer().setDifficulty(Difficulty.PEACEFUL, true);
                return null;
            });
            EnemyScenario.onPlayer(p -> {
                p.setGameMode(GameType.CREATIVE);
                BlockPos spawn = p.serverLevel().getSharedSpawnPos();
                p.teleportTo(p.serverLevel(), spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5, 0, 0);
            });
        }).always();
        return s;
    }

    // ---------------------------------------------------------------- parties du scénario

    private static void lineup(Scenario s) {
        s.act("alignement des Cimes", () -> EnemyScenario.server(level -> {
            clear(level);
            EnemyScenario.spawn(level, ModEnemies.PEAKS_HOUND.get(), 5, 13).setNoAi(true);
            EnemyScenario.spawn(level, ModEnemies.PEAKS_SQUIRE.get(), 8, 14).setNoAi(true);
            EnemyScenario.spawn(level, ModEnemies.PEAKS_PIKEMAN.get(), 10.5, 15).setNoAi(true);
            EnemyScenario.spawn(level, ModEnemies.PEAKS_CHAMPION.get(), 14, 17.5).setNoAi(true);
            EnemyScenario.spawn(level, ModEnemies.PEAKS_CAPTAIN.get(), 17.5, 15).setNoAi(true);
            EnemyScenario.spawn(level, ModEnemies.PEAKS_BULWARK.get(), 20, 14).setNoAi(true);
            EnemyScenario.spawn(level, ModEnemies.PEAKS_GOLEM.get(), 23.5, 14.5).setNoAi(true);
            return null;
        }));
        EnemyScenario.camera(s, CX, 2.0, CZ - 11.5, CX, 1.6, CZ);
        s.waitTicks(20).shot("cimes-alignement");
        EnemyScenario.camera(s, CX + 9, 1.5, CZ - 8, CX + 2, 1.6, CZ);
        s.shot("cimes-alignement-biais");
    }

    private static void captain(Scenario s) {
        EnemyDefinition d = PeaksCaptainEntity.DEFAULTS;
        enemy(s, ModEnemies.PEAKS_CAPTAIN.get(), 7.5, 1.6);
        s.shot("capitaine-repos");
        move(s, "capitaine-banniere", d, PeaksCaptainEntity.PLANT, CX, 12, 6, true);
        s.act("deux écuyers figés près de la bannière", () -> EnemyScenario.server(level -> {
            EnemyScenario.spawn(level, ModEnemies.PEAKS_SQUIRE.get(), CX + 3, CZ - 1).setNoAi(true);
            EnemyScenario.spawn(level, ModEnemies.PEAKS_SQUIRE.get(), CX - 3, CZ).setNoAi(true);
            return null;
        }));
        s.until("battement de la bannière", 200, () -> EnemyScenario.server(level ->
                level.getEntitiesOfClass(HazardEntity.class, EnemyScenario.area()).stream()
                        .anyMatch(h -> h.style() == HazardEntity.WARD && h.tickCount >= 6)))
                .shot("capitaine-banniere-battement");
        move(s, "capitaine-taille", d, PeaksCaptainEntity.CLEAVE, CX, 12, 2, false);
        move(s, "capitaine-charge", d, PeaksCaptainEntity.CHARGE, CX, 7, 5, false);
        move(s, "capitaine-ralliement", d, PeaksCaptainEntity.RALLY, CX, 12, 4, false);
        s.act("retour au centre", PeaksScenario::recenter).waitTicks(10)
                .act("bannière abattue", () -> EnemyScenario.server(level -> {
                    for (PeaksBannerEntity banner : level.getEntitiesOfClass(PeaksBannerEntity.class,
                            EnemyScenario.area())) {
                        banner.kill();
                    }
                    return null;
                }))
                .waitTicks(14)
                .check("capitaine chancelant", () -> EnemyScenario.server(level -> level.getEntity(current)
                        instanceof PeaksCaptainEntity c && c.staggered() && !c.bannerUp()) ? null : "pas de chancellement")
                .shot("capitaine-chancelle")
                .waitTicks(60);
    }

    /**
     * Introduction mise en scène du champion, comme en partie : il joue son entrée (figé), le client reçoit l'annonce
     * et la scène de dialogue. Images : départ au sol, montée, arrachage, épée libre, rugissement avec le titre, retour
     * vers le joueur, boîte de dialogue avec sa vignette ; puis la version courte (« droit au but »).
     */
    private static void intro(Scenario s) {
        s.act("champion posé pour son entrée, interface visible", () -> {
            spawn(ModEnemies.PEAKS_CHAMPION.get());
            current(e -> {
                e.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE).setBaseValue(1.4);
                e.setNoAi(true);
            });
            Scenarios.mc().options.hideGui = false;
        });
        EnemyScenario.camera(s, CX - 2, 0, CZ - 11, CX, 2.9, CZ);
        s.check("vignette du champion et du capitaine déclarées", () -> Portraits.has("champion") && Portraits.has("captain")
                        ? null : "planche de portrait absente")
                .act("entrée lancée : annonce et scène de dialogue", () -> playIntro(false))
                .until("caméra libre partie", 40, () -> BossIntro.staging() && BossIntro.age() >= 12)
                .check("mise en scène de 8 s, dialogue retenu", () -> BossIntro.stagedTicks() == BossTimelines.STAGED_TICKS
                        && DialogueOverlay.speaker().equals("champion") && !DialogueOverlay.shown() ? null
                        : "caméra " + BossIntro.stagedTicks() + ", scène « " + DialogueOverlay.speaker() + " » montrée "
                        + DialogueOverlay.shown())
                .check("pose d'entrée portée au client", () -> {
                    for (var e : Scenarios.mc().level.entitiesForRendering()) {
                        if (e.getUUID().equals(current) && e instanceof PeaksChampionEntity c) {
                            return c.introProgress(0) >= 0 ? null : "entrée non jouée";
                        }
                    }
                    return "champion absent";
                })
                .shot("intro-depart-sol")
                .until("montée le long de lui", 80, () -> BossIntro.age() >= 46)
                .shot("intro-montee")
                .until("il force sur l'épée", 80, () -> BossIntro.age() >= 76)
                .shot("intro-arrachage")
                .until("épée arrachée", 80, () -> BossIntro.age() >= 88)
                .shot("intro-epee-libre")
                .until("rugissement", 80, () -> BossIntro.age() >= 126)
                .shot("intro-rugissement")
                .until("retour vers le joueur", 80, () -> BossIntro.age() >= 150 || !BossIntro.staging())
                .shot("intro-retour")
                .until("dialogue ouvert après la mise en scène", 120, () -> DialogueOverlay.shown())
                .check("la caméra libre est finie, l'intro continue pour le dialogue", () -> !BossIntro.staging()
                        && BossIntro.active() ? null : "caméra libre " + BossIntro.staging() + ", intro " + BossIntro.active())
                .act("réplique écrite", DialogueOverlay::finishTyping)
                .waitTicks(6)
                .shot("intro-dialogue")
                .act("dernière réplique (colère)", () -> {
                    DialogueOverlay.click();
                    DialogueOverlay.click();
                    DialogueOverlay.click();
                    DialogueOverlay.finishTyping();
                })
                .waitTicks(6)
                .shot("intro-dialogue-colere")
                .until("intro finie", 400, () -> !BossIntro.active() && !DialogueOverlay.active())
                .waitTicks(20)
                .act("version courte (droit au but)", () -> playIntro(true))
                .until("caméra courte partie", 40, () -> BossIntro.staging() && BossIntro.age() >= 18)
                .check("version courte de 2 s, sans dialogue", () -> BossIntro.stagedTicks() == BossTimelines.BRIEF_TICKS
                        && !DialogueOverlay.active() ? null : "caméra " + BossIntro.stagedTicks())
                .shot("intro-courte")
                .until("intro courte finie", 120, () -> !BossIntro.active())
                .act("la touche des dialogues passe la mise en scène", () -> playIntro(false))
                .until("caméra libre repartie", 40, () -> BossIntro.staging() && BossIntro.age() >= 10)
                .act("passée", BossIntro::skipStaged)
                .waitTicks(4)
                .check("caméra rendue, dialogue ouvert", () -> !BossIntro.staging() && DialogueOverlay.shown() ? null
                        : "caméra libre " + BossIntro.staging() + ", dialogue " + DialogueOverlay.shown())
                .act("fin : intro arrêtée, interface masquée", () -> {
                    BossIntro.stop();
                    DialogueOverlay.stop();
                    Scenarios.mc().options.hideGui = true;
                })
                .waitTicks(10);
    }

    /** Joue l'entrée côté serveur (pose) et l'annonce côté client, comme le combat d'une partie. */
    private static void playIntro(boolean brief) {
        double[] at = new double[4];
        long time = EnemyScenario.server(level -> {
            if (current != null && level.getEntity(current) instanceof PeaksChampionEntity c) {
                c.intro(c.introTicks(brief));
                at[0] = c.getX();
                at[1] = c.getY();
                at[2] = c.getZ();
                at[3] = c.getYRot();
            }
            return level.getGameTime();
        });
        FxEngine.receive(new SkillFx("arcadia_dungeon:" + (brief ? BossTimelines.INTRO_BRIEF : BossTimelines.INTRO_STAGED),
                SkillFx.CAST, at[0], at[1], at[2], (float) at[3], 7L, current, time));
        if (!brief) {
            DialogueClient.receive(new DialogueState(1, DialogueState.SCENE, "champion",
                    "entity.arcadia_dungeon.peaks_champion", new DialogueVoice("boss", 0.7f), List.of(
                    new DialogueState.Line(Expression.SERIOUS.ordinal(), "arcadia_dungeon.dialogue.boss_peaks.first.0", ""),
                    new DialogueState.Line(Expression.NEUTRAL.ordinal(), "arcadia_dungeon.dialogue.boss_peaks.first.1", ""),
                    new DialogueState.Line(Expression.ANGRY.ordinal(), "arcadia_dungeon.dialogue.boss_peaks.first.2", "")),
                    List.of(), false, false));
        }
    }

    private static void champion(Scenario s) {
        EnemyDefinition d = PeaksChampionEntity.DEFAULTS;
        s.act("champion posé, à la taille d'un boss de donjon", () -> {
            spawn(ModEnemies.PEAKS_CHAMPION.get());
            current(e -> e.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE).setBaseValue(1.4));
        });
        // Tenue de l'épée au repos sous quatre angles : il la traîne derrière lui, pointe au sol, d'une main.
        hold(s, "tenue-repos-profil", CX + 10, 1.2, CZ + 1.5);
        hold(s, "tenue-repos-dos", CX + 3.5, 1.8, CZ + 11);
        hold(s, "tenue-repos-trois-quarts", CX + 7.5, 1.4, CZ - 7.5);
        hold(s, "tenue-repos-face", CX, 1.2, CZ - 10);
        EnemyScenario.camera(s, CX + 6.5, 1.2, CZ - 9, CX, 2.9, CZ - 1);
        s.act("retour au centre", PeaksScenario::recenter).waitTicks(6).shot("champion-repos");
        move(s, "champion-taille", d, PeaksChampionEntity.CLEAVE, CX, 12, 2, false);
        move(s, "champion-moulinet", d, PeaksChampionEntity.SWEEP, CX, 12, 2, false);
        move(s, "champion-fente", d, PeaksChampionEntity.LUNGE, CX, 6, 5, false);
        s.act("phase 2", () -> champion(PeaksChampionEntity::enterPhaseTwo));
        s.act("retour au centre", PeaksScenario::recenter).waitTicks(12).shot("tenue-garde-phase2");
        EnemyScenario.camera(s, CX - 9, 5.0, CZ - 14, CX, 1.5, CZ);
        move(s, "champion-piliers", d, PeaksChampionEntity.PILLARS, CX, 12, 10, true);
        s.check("piliers posés", () -> EnemyScenario.server(level -> level.getEntity(current)
                instanceof PeaksChampionEntity c && c.pillarBlocks() >= 6) ? null : "piliers absents");
        move(s, "champion-onde", d, PeaksChampionEntity.SHOCKWAVE, CX, 12, 3, false);
        s.check("piliers brisés", () -> EnemyScenario.server(level -> level.getEntity(current)
                instanceof PeaksChampionEntity c && !c.pillarsStanding()) ? null : "piliers restés");
        s.act("phase 3 : premier palier", () -> champion(c -> {
            c.setNoAi(false);
            c.enterPhaseThree();
            c.collapseNow();
        })).waitTicks(22).shot("champion-eboulement-chute")
                .then(part -> Angles.around(part, "champion-eboulement", () -> new Vec3(at(CX) + 0.5,
                        EnemyScenario.floorY + 1.5, z(CZ) + 0.5), 0.5, 16))
                .act("deuxième palier", () -> champion(PeaksChampionEntity::collapseNow))
                .waitTicks(34).shot("champion-eboulement-limite");
        move(s, "champion-epee-plantee", d, PeaksChampionEntity.PLUNGE, CX, 12, 14, false);
        EnemyScenario.camera(s, CX - 5.5, 1.0, CZ - 7.5, CX, 2.2, CZ - 1);
        s.act("retour au centre", PeaksScenario::recenter).waitTicks(10)
                .waitTicks(4).shot("tenue-garde-phase3")
                // Mort mise en scène : il vacille, plante l'épée, tombe à genoux, s'éteint, se fissure, s'effrite ;
                // l'épée reste seule (temps de PeaksChampionEntity.DEATH_*).
                .act("mort du champion", () -> champion(Entity::kill))
                .waitTicks(8).shot("mort-1-vacille")
                .waitTicks(11).shot("mort-2-epee-plantee")
                .waitTicks(11).shot("mort-3-a-genoux")
                .waitTicks(9).shot("mort-4-filons-eteints")
                .waitTicks(9).shot("mort-5-s-effrite")
                .waitTicks(8).shot("mort-6-buste")
                .waitTicks(8).shot("mort-7-jambes")
                .waitTicks(12).shot("mort-8-epee-seule")
                .waitTicks(24).shot("mort-9-derniere-lueur")
                .waitTicks(PeaksChampionEntity.DEATH_TICKS - 100 + 20)
                .check("arène propre après sa mort", () -> EnemyScenario.server(level -> {
                    WorldWork.finishNowForTest();
                    for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(at(0), EnemyScenario.floorY + 1,
                            z(0)), BlockPos.containing(at(27), EnemyScenario.floorY + 4, z(27)))) {
                        if (!level.getBlockState(pos).isAir()) {
                            return "bloc resté en " + pos.toShortString();
                        }
                    }
                    return null;
                }));
    }

    // ---------------------------------------------------------------- briques

    /** Pose l'ennemi au centre (scène vidée) et place la caméra de trois quarts, à {@code distance} blocs devant lui. */
    private static void enemy(Scenario s, EntityType<? extends EnemyEntity> type, double distance, double height) {
        s.act("ennemi posé : " + EntityType.getKey(type).getPath(), () -> spawn(type));
        EnemyScenario.camera(s, CX - distance * 0.6, height, CZ - distance * 0.8, CX, height + 0.2, CZ - 0.5);
        s.check("ennemi présent côté client", () -> {
            for (var e : Scenarios.mc().level.entitiesForRendering()) {
                if (e.getUUID().equals(current)) {
                    return null;
                }
            }
            return "ennemi absent du client";
        });
    }

    /**
     * Lance le geste vers le point (x, z) de la scène, capture l'anticipation aux deux tiers, puis le coup
     * {@code after} ticks après la fin de l'anticipation ; {@code angles} ajoute les trois vues de contrôle du volume.
     */
    private static void move(Scenario s, String name, EnemyDefinition defaults, int slot, double x, double z, int after,
                             boolean angles) {
        int w = defaults.attacks().get(slot - 1).windupTicks();
        s.act("retour au centre", PeaksScenario::recenter)
                .waitTicks(12)
                .act(name + " : lancé", () -> current(e -> {
                    e.cooldown(slot, 0);
                    e.beginAt(slot, null, at(x), EnemyScenario.floorY + 1, z(z));
                }))
                .waitTicks(1);
        s.waitTicks(Math.max(2, w * 2 / 3 - 1))
                .check(name + " : geste porté au client", () -> {
                    for (var e : Scenarios.mc().level.entitiesForRendering()) {
                        if (e.getUUID().equals(current) && e instanceof EnemyEntity enemy) {
                            return enemy.move() == slot ? null : "geste " + enemy.move();
                        }
                    }
                    return "ennemi absent";
                })
                .shot(name + "-anticipation");
        s.waitTicks(Math.max(1, w - w * 2 / 3 + after)).shot(name + "-coup");
        if (angles) {
            // Vues de contrôle du volume, prises juste après le coup (la zone est alors pleine).
            s.then(part -> Angles.around(part, name, () -> new Vec3(at(x) + 0.5, EnemyScenario.floorY + 1.3,
                    z(z) + 0.5), 0.3, 8));
        }
        s.waitTicks(50);
    }

    /** Vue de contrôle de la tenue : caméra posée autour du boss recentré, qui regarde son buste. */
    private static void hold(Scenario s, String name, double x, double y, double z) {
        EnemyScenario.camera(s, x, y, z, CX, 2.6, CZ);
        s.act("retour au centre", PeaksScenario::recenter).waitTicks(6).shot(name);
    }

    private static void spawn(EntityType<? extends EnemyEntity> type) {
        EnemyScenario.server(level -> {
            clear(level);
            EnemyEntity enemy = EnemyScenario.spawn(level, type, CX, CZ);
            enemy.setNoAi(false);
            current = enemy.getUUID();
            return null;
        });
    }

    /** L'ennemi revient au centre, face à la caméra. */
    private static void recenter() {
        current(e -> {
            e.moveTo(at(CX) + 0.5, EnemyScenario.floorY + 1, z(CZ) + 0.5, 180, 0);
            e.setYHeadRot(180);
            e.yBodyRot = 180;
            e.setDeltaMovement(0, 0, 0);
        });
    }

    private static void current(Consumer<EnemyEntity> action) {
        EnemyScenario.server((ServerLevel level) -> {
            if (current != null && level.getEntity(current) instanceof EnemyEntity e && e.isAlive()) {
                action.accept(e);
            }
            return null;
        });
    }

    private static void champion(Consumer<PeaksChampionEntity> action) {
        current(e -> {
            if (e instanceof PeaksChampionEntity c) {
                action.accept(c);
            }
        });
    }

    private static void clear(ServerLevel level) {
        EnemyScenario.clear(level);
        for (PeaksRockEntity rock : level.getEntitiesOfClass(PeaksRockEntity.class, EnemyScenario.area())) {
            rock.discard();
        }
    }

    /** Rhabille la scène des ennemis : dalles d'ardoise et de tuf, filets de basalte, lumière d'ambre aux bords. */
    private static void rockStage(ServerLevel level) {
        int y = EnemyScenario.floorY;
        for (int x = -2; x < 30; x++) {
            for (int zz = -2; zz < 30; zz++) {
                BlockPos pos = BlockPos.containing(at(x), y, z(zz));
                boolean edge = x < 0 || zz < 0 || x >= 28 || zz >= 28;
                boolean line = x % 7 == 0 || zz % 7 == 0;
                BlockState state = edge ? Blocks.POLISHED_BASALT.defaultBlockState()
                        : line ? Blocks.CHISELED_TUFF_BRICKS.defaultBlockState()
                        : (x * 3 + zz * 5) % 4 == 0 ? Blocks.TUFF_BRICKS.defaultBlockState()
                        : (x + zz) % 2 == 0 ? Blocks.POLISHED_DEEPSLATE.defaultBlockState()
                        : Blocks.DEEPSLATE_TILES.defaultBlockState();
                level.setBlock(pos, state, 2);
                BlockPos above = pos.above();
                if (level.getBlockState(above).is(Blocks.COPPER_BULB)) {
                    level.setBlock(above, Blocks.OCHRE_FROGLIGHT.defaultBlockState(), 2);
                }
            }
        }
    }
}
