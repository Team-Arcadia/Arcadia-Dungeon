package com.arcadia.dungeon.combat;

import com.arcadia.dungeon.core.dungeon.BossDefinition;
import com.arcadia.dungeon.core.dungeon.EffectSpec;
import com.arcadia.dungeon.core.dungeon.Reinforcement;
import com.arcadia.dungeon.core.fx.BossTimelines;
import com.arcadia.dungeon.core.run.RunPhase;
import com.arcadia.dungeon.entity.enemy.ArcadiaBoss;
import com.arcadia.dungeon.run.RunInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.Optional;

/**
 * Boss d'une partie pour {@link CombatTracker} : apparition (retentée, remise si retiré sans mourir), barre,
 * grâce d'intro, seconde phase et renforts, alerte de proximité, victoire ou abandon. L'état est dans
 * {@link CombatState}.
 */
final class CombatBoss {

    private final CombatTracker tracker;

    CombatBoss(CombatTracker tracker) {
        this.tracker = tracker;
    }

    void started(CombatState state) {
        RunInstance run = state.run;
        BossDefinition boss = run.definition().boss();
        state.bossBar = new ServerBossEvent(Component.translatable(boss.nameKey()),
                BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
        state.players.forEach(state.bossBar::addPlayer);
        spawnBoss(state);
    }

    void phaseTwo(CombatState state) {
        RunInstance run = state.run;
        if (state.bossBar != null) {
            state.bossBar.setColor(BossEvent.BossBarColor.PURPLE);
        }
        if (state.boss != null) {
            applyPhaseTwo(run, state.boss.mob());
            tracker.bossFx(state, BossTimelines.PHASE_TWO, state.boss.mob());
            if (state.boss.mob() instanceof ArcadiaBoss boss) {
                boss.enterPhaseTwo();
            }
        }
        ServerLevel level = run.level().orElse(null);
        int players = run.run().playerCount();
        int spawned = 0;
        for (Reinforcement reinforcement : run.definition().boss().phaseTwo().reinforcements()) {
            int count = run.definition().mobCount(reinforcement.count(), players, 0);
            for (int i = 0; level != null && state.bossSpawn != null && i < count; i++) {
                BlockPos at = state.bossSpawn.offset(i % 3 - 1, 0, i / 3 % 3 - 1);
                double health = run.definition().healthMultiplier(players, 0);
                double damage = run.definition().damageMultiplier(players, 0);
                // Au-delà du budget d'apparitions du tick, les renforts suivent dans la file de la partie.
                if (!SpawnQueue.take(level)) {
                    state.queue.add(new SpawnQueue.Pending(reinforcement.entity(), at, CombatState.REINFORCEMENT,
                            health, damage));
                    spawned++;
                } else if (tracker.spawn(state, level, reinforcement.entity(), at, CombatState.REINFORCEMENT,
                        health, damage) != null) {
                    spawned++;
                }
            }
        }
        state.players.forEach(player -> player.sendSystemMessage(Component.translatable(
                "arcadia_dungeon.combat.phase_two", Component.translatable(run.definition().boss().nameKey()))));
        CombatLog.info(run, "boss_phase_two", "reinforcements", spawned);
    }

    void check(CombatState state, ServerLevel level) {
        RunInstance run = state.run;
        if (state.boss == null) {
            // Une apparition ratée est retentée : le boss ne doit jamais manquer.
            spawnBoss(state);
            return;
        }
        Mob boss = state.boss.mob();
        Entity live = level.getEntity(state.boss.id());
        if (live == null && !boss.isRemoved()) {
            // Ajouté au monde mais pas encore visible (section de chunk pas encore chargée pour les entités) : attendre,
            // ce n'est pas un boss retiré.
            return;
        }
        if (live == null || live.isRemoved()) {
            Entity.RemovalReason reason = boss.getRemovalReason();
            if (reason == Entity.RemovalReason.KILLED || boss.isDeadOrDying()) {
                defeat(state);
            } else {
                if (++state.bossReplacements > CombatTracker.BOSS_ATTEMPTS) {
                    CombatLog.error(run, "boss_lost", "reason", reason);
                    abort(state, "boss_lost");
                    return;
                }
                // Retiré sans mourir : le boss revient avec la vie qui lui restait.
                CombatLog.info(run, "boss_replaced", "reason", reason);
                state.boss = null;
                spawnBoss(state);
            }
            return;
        }
        if (boss.isDeadOrDying()) {
            defeat(state);
            return;
        }
        state.bossHealthFraction = Math.max(0, Math.min(1, boss.getHealth() / boss.getMaxHealth()));
        state.bossBar.setProgress(state.bossHealthFraction);
        if (!run.run().bossInPhaseTwo()
                && run.definition().boss().phaseTwo().isReached(boss.getHealth(), boss.getMaxHealth())) {
            run.startBossPhaseTwo();
        }
        if (state.bossGraceTicks > 0) {
            // Grâce d'intro : le boss ne bouge ni ne frappe tant que les clients le présentent.
            state.bossGraceTicks -= CombatTracker.INTERVAL;
            if (state.bossGraceTicks > 0) {
                return;
            }
            boss.setNoAi(false);
        }
        telegraph(state, boss);
    }

    /**
     * Alerte de proximité : la cible est à portée de corps à corps et l'alerte précédente est assez ancienne.
     * Le boss n'a pas d'attaque de zone et ses coups ne sont pas planifiés : ce cercle signale une zone de
     * danger (« le boss peut frapper ici »), il n'annonce pas l'instant exact d'un coup. Sans allocation.
     */
    private void telegraph(CombatState state, Mob boss) {
        if (boss instanceof ArcadiaBoss) {
            return; // il annonce lui-même ses coups
        }
        if (state.bossTelegraphCooldown > 0) {
            state.bossTelegraphCooldown -= CombatTracker.INTERVAL;
            return;
        }
        LivingEntity target = boss.getTarget();
        double range = BossTimelines.TELEGRAPH_RANGE * Math.max(1, boss.getScale());
        if (target == null || !target.isAlive() || target.level() != boss.level()
                || target.distanceToSqr(boss) > range * range) {
            return;
        }
        state.bossTelegraphCooldown = BossTimelines.TELEGRAPH_COOLDOWN;
        tracker.fx().bossFx(state.run, state.players, BossTimelines.TELEGRAPH, target.getX(), target.getY(), target.getZ(),
                boss.getYRot(), boss.getUUID());
    }

    private void spawnBoss(CombatState state) {
        RunInstance run = state.run;
        ServerLevel level = run.level().orElse(null);
        if (level == null || state.bossSpawn == null || run.phase() != RunPhase.ACTIVE) {
            if (run.phase() == RunPhase.ACTIVE) {
                CombatLog.error(run, "boss_spawn_failed", "reason", "no_marker");
                abort(state, "boss_lost");
            }
            return;
        }
        BossDefinition definition = run.definition().boss();
        Mob boss = MobSpawner.create(level, definition.entity(), state.bossSpawn, state.token);
        if (boss != null) {
            int players = run.run().playerCount();
            MobSpawner.set(boss, Attributes.MAX_HEALTH, run.definition().bossHealth(players));
            MobSpawner.set(boss, Attributes.ATTACK_DAMAGE, run.definition().bossDamage(players));
            MobSpawner.set(boss, Attributes.SCALE, definition.scale());
            boss.setHealth(Math.max(1, boss.getMaxHealth() * state.bossHealthFraction));
            boss.setCustomName(Component.translatable(definition.nameKey()));
            if (run.run().bossInPhaseTwo()) {
                applyPhaseTwo(run, boss);
            }
            if (boss instanceof ArcadiaBoss own) {
                own.arena(state.bossBox);
                if (run.run().bossInPhaseTwo()) {
                    own.enterPhaseTwo();
                }
            }
        }
        if (boss == null || !MobSpawner.add(level, boss)) {
            CombatLog.error(run, "boss_spawn_failed", "entity", definition.entity(), "attempt", state.bossFailures + 1);
            if (++state.bossFailures >= CombatTracker.BOSS_ATTEMPTS) {
                abort(state, "boss_lost");
            }
            return;
        }
        state.boss = new CombatState.Tracked(boss.getUUID(), CombatState.BOSS, boss);
        if (!state.bossAnnounced) {
            // Dialogue d'intro joué chez les joueurs : le boss attend la fin de la scène.
            state.bossGraceTicks = BossTimelines.INTRO_TICKS + tracker.bossIntro(state);
        }
        if (state.bossGraceTicks > 0) {
            boss.setNoAi(true);
        }
        if (!state.bossAnnounced) {
            state.bossAnnounced = true;
            state.bossTelegraphCooldown = BossTimelines.TELEGRAPH_COOLDOWN;
            tracker.bossFx(state, BossTimelines.SPAWN, boss);
        }
        if (state.bossBar != null) {
            state.bossBar.setProgress(state.bossHealthFraction);
        }
        CombatLog.info(run, "boss", "entity", definition.entity(), "health", boss.getMaxHealth());
    }

    private static void applyPhaseTwo(RunInstance run, Mob boss) {
        for (EffectSpec spec : run.definition().boss().phaseTwo().effects()) {
            Optional<Holder.Reference<MobEffect>> effect =
                    BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.parse(spec.effect()));
            effect.ifPresent(holder -> boss.addEffect(
                    new MobEffectInstance(holder, MobEffectInstance.INFINITE_DURATION, spec.amplifier())));
        }
    }

    /** Un boss qui ne peut pas venir ne donne jamais la victoire. */
    void abort(CombatState state, String cause) {
        state.players.forEach(player -> player.sendSystemMessage(
                Component.translatable("arcadia_dungeon.combat.aborted." + cause)));
        CombatLog.error(state.run, "aborted", "cause", cause);
        state.run.abort();
    }

    private void defeat(CombatState state) {
        CombatLog.info(state.run, "boss_defeated");
        if (state.boss != null) {
            tracker.bossFx(state, BossTimelines.DEATH, state.boss.mob());
        }
        state.run.defeatBoss();
    }
}
