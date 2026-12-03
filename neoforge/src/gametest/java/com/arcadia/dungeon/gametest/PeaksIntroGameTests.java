package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.CombatTracker;
import com.arcadia.dungeon.core.fx.BossTimelines;
import com.arcadia.dungeon.dialogue.DialogueStore;
import com.arcadia.dungeon.entity.enemy.PeaksChampionEntity;
import com.arcadia.dungeon.net.DialogueState;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.run.RunSite;
import com.arcadia.dungeon.world.InstanceSlots;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Introduction mise en scène du champion des cimes, en partie (donjon {@code arcadia_dungeon:peaks}) : annoncée une
 * seule fois, à la place de l'apparition commune ; pendant elle le boss est figé, sans geste et invulnérable, les
 * joueurs ne prennent aucun dégât et la barre est cachée ; à la fin il redevient actif et vulnérable ; un joueur qui
 * arrive ensuite dans l'arène ne la relance pas ; la préférence « aller droit au but » la réduit à 2 s, sans dialogue.
 * Espace {@code arcadia_dungeon_peaks} ({@code -Pgametests=peaks}).
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_peaks")
@PrefixGameTestTemplate(false)
public final class PeaksIntroGameTests {

    private static final String DUNGEON = "arcadia_dungeon:peaks";
    private static final String SCENE = "arcadia_dungeon:boss/peaks";
    private static final BlockPos BASE = new BlockPos(-1_000_000, 64, 1_000_000 + 192 * InstanceSlots.SPACING);
    private static final AtomicInteger NAMES = new AtomicInteger();

    private PeaksIntroGameTests() {}

    private static ServerPlayer player(GameTestHelper helper, RunManager runs) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ad_pi" + NAMES.incrementAndGet()));
        runs.trackPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        helper.assertTrue(runs.selectClass(player, "arcadia_dungeon:guardian").ok(), "classe refusée");
        return player;
    }

    private static RunManager runs(GameTestHelper helper) {
        CombatSupport.hook();
        RunManager runs = ArcadiaDungeon.runs();
        runs.useSite(RunSite.fixed(helper.getLevel(), BASE));
        runs.setCountdownTicks(0);
        return runs;
    }

    private static void toArena(RunManager runs, CombatTracker combat, RunInstance run, ServerPlayer player) {
        BlockPos spawn = combat.bossRoom(run).spawn();
        runs.teleport(player, run.level().orElseThrow(), spawn.getX() + 2.5, spawn.getY(), spawn.getZ() + 2.5, 0, 0);
    }

    /** Dégât entrant passé par l'événement NeoForge (un FakePlayer n'en prend jamais) : vrai s'il est annulé. */
    private static boolean damageCancelled(ServerPlayer player) {
        LivingIncomingDamageEvent event = new LivingIncomingDamageEvent(player,
                new DamageContainer(player.damageSources().generic(), 6));
        return NeoForge.EVENT_BUS.post(event).isCanceled();
    }

    private static long count(RunInstance run, String event) {
        return CombatSupport.bossFx(run).stream().filter(event::equals).count();
    }

    /**
     * Deux joueurs : l'intro part une fois quand le premier entre dans l'arène ; boss figé, sans geste, invulnérable,
     * joueurs protégés, barre cachée pendant toute la grâce (mise en scène puis dialogue) ; le second entre dans
     * l'arène pendant puis après : rien n'est rejoué ; à la fin le boss est actif et vulnérable.
     */
    @GameTest(template = "empty", timeoutTicks = 14400, batch = "peaks_intro_full")
    public static void championIntroPlaysOnceAndFreezesTheFight(GameTestHelper helper) {
        RunManager runs = runs(helper);
        CombatTracker combat = ArcadiaDungeon.combat();
        ServerPlayer host = player(helper, runs);
        ServerPlayer late = player(helper, runs);
        DialogueStore.get(host.server).direct(host.getUUID(), false);
        DialogueStore.get(host.server).direct(late.getUUID(), false);
        helper.assertTrue(runs.create(host, DUNGEON, 42).ok(), "création refusée");
        helper.assertTrue(runs.join(late, host.getUUID()).ok(), "second joueur refusé");
        runs.toggleReady(late);
        helper.assertTrue(runs.start(host).ok(), "lancement refusé");
        AtomicReference<RunInstance> instance = new AtomicReference<>();
        AtomicReference<PeaksChampionEntity> boss = new AtomicReference<>();
        AtomicLong startedAt = new AtomicLong();
        AtomicInteger grace = new AtomicInteger();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(host) && runs.isInside(late), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    instance.set(runs.runOf(host.getUUID()).orElseThrow());
                    toArena(runs, combat, instance.get(), host);
                })
                .thenWaitUntil(() -> helper.assertTrue(combat.boss(instance.get()).isPresent(), "boss absent"))
                .thenExecute(() -> {
                    RunInstance run = instance.get();
                    Mob mob = combat.boss(run).orElseThrow();
                    helper.assertTrue(mob instanceof PeaksChampionEntity, "boss : " + mob.getType());
                    boss.set((PeaksChampionEntity) mob);
                    startedAt.set(helper.getTick());
                    grace.set(combat.introTicksLeft(run));
                    int scene = 3 * DialogueState.SCENE_LINE_TICKS;
                    helper.assertTrue(grace.get() > BossTimelines.STAGED_TICKS - CombatTracker.INTERVAL * 2
                                    && grace.get() <= BossTimelines.STAGED_TICKS + scene,
                            "grâce de l'intro : " + grace.get());
                    helper.assertTrue(count(run, BossTimelines.INTRO_STAGED) == 1 && count(run, BossTimelines.SPAWN) == 0
                            && count(run, BossTimelines.INTRO_BRIEF) == 0, "annonces : " + CombatSupport.bossFx(run));
                    helper.assertTrue(DialogueStore.get(host.server).visited(host.getUUID(), SCENE)
                            && DialogueStore.get(host.server).visited(late.getUUID(), SCENE), "dialogue d'intro non joué");
                    helper.assertTrue(mob.isNoAi() && mob.isInvulnerable(), "boss ni figé ni invulnérable");
                    helper.assertTrue(boss.get().introProgress(0) >= 0 && boss.get().move() == 0, "pose d'entrée absente");
                    float health = mob.getHealth();
                    helper.assertTrue(!mob.hurt(mob.damageSources().playerAttack(host), 40) && mob.getHealth() == health,
                            "boss blessé pendant l'intro");
                    helper.assertTrue(combat.shielded(host) && combat.shielded(late), "joueurs non protégés");
                    helper.assertTrue(damageCancelled(host) && damageCancelled(late), "dégât non annulé pendant l'intro");
                    helper.assertTrue(!combat.bossBar(run).orElseThrow().isVisible(), "barre visible pendant l'intro");
                    // Le retardataire entre dans l'arène pendant l'intro : rien n'est relancé pour lui.
                    toArena(runs, combat, run, late);
                    combat.playerRespawned(run, late);
                })
                .thenIdle(BossTimelines.STAGED_TICKS / 2)
                .thenExecute(() -> {
                    RunInstance run = instance.get();
                    PeaksChampionEntity champion = boss.get();
                    helper.assertTrue(champion.isNoAi() && champion.isInvulnerable() && champion.move() == 0
                            && !champion.busy(), "boss actif au milieu de l'intro");
                    float progress = champion.introProgress(0);
                    helper.assertTrue(progress > 0.4F && progress < 0.65F, "avancement de l'entrée : " + progress);
                    helper.assertTrue(damageCancelled(host) && damageCancelled(late), "protection tombée en cours d'intro");
                    helper.assertTrue(host.getHealth() == host.getMaxHealth() && late.getHealth() == late.getMaxHealth(),
                            "joueur blessé pendant l'intro");
                    helper.assertTrue(count(run, BossTimelines.INTRO_STAGED) == 1, "intro rejouée : " + CombatSupport.bossFx(run));
                    helper.assertTrue(combat.introTicksLeft(run) < grace.get(), "grâce relancée par le retardataire");
                })
                .thenWaitUntil(() -> helper.assertTrue(!boss.get().isNoAi(), "boss encore figé"))
                .thenExecute(() -> {
                    RunInstance run = instance.get();
                    PeaksChampionEntity champion = boss.get();
                    long elapsed = helper.getTick() - startedAt.get();
                    helper.assertTrue(elapsed >= grace.get() - CombatTracker.INTERVAL && elapsed <= grace.get() + 20,
                            "durée de l'intro : " + elapsed + " ticks pour " + grace.get());
                    helper.assertTrue(!champion.isInvulnerable() && champion.introProgress(0) < 0, "boss resté intouchable");
                    helper.assertTrue(combat.introTicksLeft(run) == 0, "grâce non finie");
                    helper.assertTrue(combat.bossBar(run).orElseThrow().isVisible(), "barre restée cachée");
                    ArcadiaDungeon.LOGGER.info("[peaks] intro du champion : grâce {} ticks, finie en {} ticks", grace.get(),
                            elapsed);
                })
                .thenIdle(CombatTracker.INTERVAL * 3)
                .thenExecute(() -> {
                    RunInstance run = instance.get();
                    PeaksChampionEntity champion = boss.get();
                    helper.assertTrue(!combat.shielded(host) && !combat.shielded(late), "joueurs encore protégés");
                    float health = champion.getHealth();
                    helper.assertTrue(champion.hurt(champion.damageSources().playerAttack(host), 8)
                            && champion.getHealth() < health, "boss intouchable après l'intro");
                    // Retardataire après l'intro : nouvelle entrée, rien n'est rejoué.
                    combat.playerRespawned(run, late);
                    toArena(runs, combat, run, late);
                })
                .thenIdle(CombatTracker.INTERVAL * 3)
                .thenExecute(() -> {
                    RunInstance run = instance.get();
                    helper.assertTrue(count(run, BossTimelines.INTRO_STAGED) == 1 && count(run, BossTimelines.INTRO_BRIEF) == 0
                            && count(run, BossTimelines.SPAWN) == 0, "intro rejouée : " + CombatSupport.bossFx(run));
                    helper.assertTrue(combat.introTicksLeft(run) == 0 && !boss.get().isNoAi() && boss.get().introProgress(0) < 0,
                            "boss refigé par le retardataire");
                    runs.stop(host.getUUID());
                    runs.stop(late.getUUID());
                })
                .thenSucceed();
    }

    /** « Aller droit au but » : version courte annoncée, sans dialogue, boss actif après 2 s environ. */
    @GameTest(template = "empty", timeoutTicks = 14400, batch = "peaks_intro_brief")
    public static void directPreferenceShortensTheIntro(GameTestHelper helper) {
        RunManager runs = runs(helper);
        CombatTracker combat = ArcadiaDungeon.combat();
        ServerPlayer player = player(helper, runs);
        DialogueStore.get(player.server).direct(player.getUUID(), true);
        helper.assertTrue(runs.create(player, DUNGEON, 42).ok(), "création refusée");
        helper.assertTrue(runs.start(player).ok(), "lancement refusé");
        AtomicReference<RunInstance> instance = new AtomicReference<>();
        AtomicReference<Mob> boss = new AtomicReference<>();
        AtomicLong startedAt = new AtomicLong();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(player), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    instance.set(runs.runOf(player.getUUID()).orElseThrow());
                    toArena(runs, combat, instance.get(), player);
                })
                .thenWaitUntil(() -> helper.assertTrue(combat.boss(instance.get()).isPresent(), "boss absent"))
                .thenExecute(() -> {
                    RunInstance run = instance.get();
                    boss.set(combat.boss(run).orElseThrow());
                    startedAt.set(helper.getTick());
                    int grace = combat.introTicksLeft(run);
                    helper.assertTrue(grace > 0 && grace <= BossTimelines.BRIEF_TICKS, "grâce courte : " + grace);
                    helper.assertTrue(CombatSupport.bossFx(run).equals(List.of(BossTimelines.INTRO_BRIEF)),
                            "annonces : " + CombatSupport.bossFx(run));
                    helper.assertTrue(!DialogueStore.get(player.server).visited(player.getUUID(), SCENE),
                            "dialogue joué malgré « droit au but »");
                    helper.assertTrue(boss.get().isNoAi() && boss.get().isInvulnerable() && combat.shielded(player)
                            && damageCancelled(player), "intro courte sans protection");
                })
                .thenWaitUntil(() -> helper.assertTrue(!boss.get().isNoAi(), "boss encore figé"))
                .thenExecute(() -> {
                    long elapsed = helper.getTick() - startedAt.get();
                    helper.assertTrue(elapsed <= BossTimelines.BRIEF_TICKS + 20 && elapsed < BossTimelines.STAGED_TICKS / 2,
                            "intro courte trop longue : " + elapsed + " ticks");
                    helper.assertTrue(!boss.get().isInvulnerable(), "boss resté intouchable");
                    ArcadiaDungeon.LOGGER.info("[peaks] intro courte du champion : finie en {} ticks", elapsed);
                    DialogueStore.get(player.server).direct(player.getUUID(), false);
                    runs.stop(player.getUUID());
                })
                .thenSucceed();
    }
}
