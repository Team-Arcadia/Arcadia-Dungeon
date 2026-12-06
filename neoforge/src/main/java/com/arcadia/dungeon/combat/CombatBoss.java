package com.arcadia.dungeon.combat;

import com.arcadia.dungeon.core.dungeon.BossDefinition;
import com.arcadia.dungeon.core.dungeon.EffectSpec;
import com.arcadia.dungeon.core.dungeon.Reinforcement;
import com.arcadia.dungeon.core.fx.BossTimelines;
import com.arcadia.dungeon.core.fx.FxBindings;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.ArrayList;
import java.util.List;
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
            if (!(state.boss.mob() instanceof ArcadiaBoss own && own.firesOwnPhases())) {
                BossBindings.fire(state.boss.mob(), FxBindings.bossEvent(BossTimelines.PHASE_TWO));
            }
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
        if (boss instanceof ArcadiaBoss own && own.threshold(2) > 0) {
            ownPhases(run, boss, own);
        } else if (!run.run().bossInPhaseTwo()
                && run.definition().boss().phaseTwo().isReached(boss.getHealth(), boss.getMaxHealth())) {
            run.startBossPhaseTwo();
        }
        if (state.bossGraceTicks > 0) {
            // Grâce d'intro : le boss ne bouge ni ne frappe tant que les clients le présentent.
            state.bossGraceTicks -= CombatTracker.INTERVAL;
            if (state.bossGraceTicks > 0) {
                if (state.bossStaged) {
                    protect(state, level);
                }
                return;
            }
            boss.setNoAi(false);
            if (state.bossStaged) {
                // Fin de l'introduction mise en scène : le combat commence, la barre revient.
                state.bossStaged = false;
                boss.setInvulnerable(false);
                state.bossBar.setVisible(true);
            }
        }
        telegraph(state, boss);
    }

    /**
     * Boss à seuils propres (ennemi générique) : ses seuils remplacent celui du donjon. La phase 2 passe par le chemin
     * de la partie ({@link #phaseTwo} : barre, effets et renforts du donjon, HUD), les suivantes par le boss seul ;
     * chaque phase appelle ses renforts (sans butin) et joue son passage. Les phases ne reculent pas.
     */
    private void ownPhases(RunInstance run, Mob boss, ArcadiaBoss own) {
        double fraction = boss.getHealth() / Math.max(1e-4, boss.getMaxHealth());
        int reached = own.phase();
        while (reached < own.phaseCount() && own.threshold(reached + 1) > 0 && fraction <= own.threshold(reached + 1)) {
            reached++;
        }
        if (reached >= 2 && !run.run().bossInPhaseTwo()) {
            run.startBossPhaseTwo();
        }
        if (reached > own.phase()) {
            own.enterPhase(reached);
        }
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
            // L'échelle du donjon se multiplie à celle du réglage de l'ennemi (posée à sa préparation), elle ne l'écrase pas ;
            // l'attribut du jeu borne le produit (16 au plus).
            var scale = boss.getAttribute(Attributes.SCALE);
            MobSpawner.set(boss, Attributes.SCALE, definition.scale() * (scale == null ? 1.0 : scale.getBaseValue()));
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
        boolean staged = !state.bossAnnounced && boss instanceof ArcadiaBoss own && own.introTicks(false) > 0;
        if (staged) {
            stageIntro(state, level, boss, (ArcadiaBoss) boss);
        } else if (!state.bossAnnounced) {
            // Dialogue d'intro joué chez les joueurs : le boss attend la fin de la scène.
            state.bossGraceTicks = BossTimelines.INTRO_TICKS + tracker.bossIntro(state);
        }
        if (state.bossGraceTicks > 0) {
            boss.setNoAi(true);
            // Un boss remis pendant son introduction reste intouchable jusqu'à la fin.
            boss.setInvulnerable(state.bossStaged);
        }
        if (!state.bossAnnounced) {
            state.bossAnnounced = true;
            state.bossTelegraphCooldown = BossTimelines.TELEGRAPH_COOLDOWN;
            if (!staged) {
                tracker.bossFx(state, BossTimelines.SPAWN, boss);
                BossBindings.fire(boss, FxBindings.bossEvent(BossTimelines.SPAWN));
            }
        }
        if (state.bossBar != null) {
            state.bossBar.setProgress(state.bossHealthFraction);
        }
        CombatLog.info(run, "boss", "entity", definition.entity(), "health", boss.getMaxHealth());
    }

    /**
     * Introduction mise en scène (une seule fois par partie, à la première apparition) : le boss fait face au joueur
     * le plus proche et joue son entrée, figé et invulnérable ; les joueurs sont protégés et la barre cachée jusqu'à
     * la fin de la grâce. Les joueurs « droit au but » reçoivent la version courte, sans dialogue ; s'ils le sont
     * tous, le boss joue lui aussi la version courte. Le dialogue suit la mise en scène chez les autres. Un joueur
     * arrivé après ce moment ne reçoit rien : il voit seulement le boss finir son entrée.
     */
    private void stageIntro(CombatState state, ServerLevel level, Mob boss, ArcadiaBoss own) {
        List<ServerPlayer> full = new ArrayList<>();
        List<ServerPlayer> brief = new ArrayList<>();
        ServerPlayer nearest = null;
        for (ServerPlayer player : state.players) {
            (tracker.direct(player) ? brief : full).add(player);
            if (player.level() == level && (nearest == null || player.distanceToSqr(boss) < nearest.distanceToSqr(boss))) {
                nearest = player;
            }
        }
        if (nearest != null && nearest.distanceToSqr(boss) > 1) {
            float yaw = (float) (Mth.atan2(nearest.getZ() - boss.getZ(), nearest.getX() - boss.getX()) * Mth.RAD_TO_DEG) - 90;
            boss.setYRot(yaw);
            boss.yRotO = yaw;
            boss.setYBodyRot(yaw);
            boss.setYHeadRot(yaw);
        }
        int ticks = own.introTicks(full.isEmpty());
        own.intro(ticks);
        state.bossStaged = true;
        state.bossBar.setVisible(false);
        if (!full.isEmpty()) {
            tracker.fx().bossFx(state.run, full, BossTimelines.INTRO_STAGED, boss.getX(), boss.getY(), boss.getZ(),
                    boss.getYRot(), boss.getUUID());
        }
        if (!brief.isEmpty()) {
            tracker.fx().bossFx(state.run, brief, BossTimelines.INTRO_BRIEF, boss.getX(), boss.getY(), boss.getZ(),
                    boss.getYRot(), boss.getUUID());
        }
        state.bossGraceTicks = ticks + (full.isEmpty() ? 0 : tracker.bossIntro(state, full));
        protect(state, level);
        CombatLog.info(state.run, "boss_intro", "ticks", state.bossGraceTicks, "brief", brief.size(), "full", full.size());
    }

    /** Protection des joueurs de la partie jusqu'au prochain examen (renouvelée tant que dure l'introduction). */
    private void protect(CombatState state, ServerLevel level) {
        long until = level.getGameTime() + CombatTracker.INTERVAL * 2L;
        for (int i = 0; i < state.players.size(); i++) {
            tracker.shield(state.players.get(i), until);
        }
    }

    private static void applyPhaseTwo(RunInstance run, Mob boss) {
        for (EffectSpec spec : run.definition().boss().phaseTwo().effects()) {
            Optional<Holder.Reference<MobEffect>> effect =
                    BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.parse(spec.effect()));
            effect.ifPresent(holder -> boss.addEffect(
                    new MobEffectInstance(holder, MobEffectInstance.INFINITE_DURATION, spec.amplifier())));
        }
    }

    // ---------------------------------------------------------------- débogage (command.DebugCommand)

    /** Rejoue l'introduction du boss en place : mise en scène du boss du mod, sinon apparition commune. */
    boolean replayIntro(CombatState state) {
        ServerLevel level = state.run.level().orElse(null);
        if (level == null || state.boss == null || state.boss.mob().isRemoved() || state.bossBar == null) {
            return false;
        }
        Mob boss = state.boss.mob();
        if (boss instanceof ArcadiaBoss own && own.introTicks(false) > 0) {
            stageIntro(state, level, boss, own);
        } else {
            state.bossGraceTicks = BossTimelines.INTRO_TICKS + tracker.bossIntro(state);
            tracker.bossFx(state, BossTimelines.SPAWN, boss);
            BossBindings.fire(boss, FxBindings.bossEvent(BossTimelines.SPAWN));
        }
        boss.setNoAi(true);
        boss.setInvulnerable(state.bossStaged);
        return true;
    }

    /** Phase du boss en place (1 à {@link #phases}), 0 sans boss. */
    int phase(CombatState state) {
        if (state.boss == null) {
            return 0;
        }
        return state.boss.mob() instanceof ArcadiaBoss own ? own.phase() : state.run.run().bossInPhaseTwo() ? 2 : 1;
    }

    /** Nombre de phases du boss en place, 0 sans boss. */
    int phases(CombatState state) {
        if (state.boss == null) {
            return 0;
        }
        return state.boss.mob() instanceof ArcadiaBoss own ? own.phaseCount() : 2;
    }

    /** Force une phase plus lointaine, par le chemin de la partie pour la phase 2 (renforts, effets, HUD). */
    boolean forcePhase(CombatState state, int phase) {
        if (state.boss == null || state.boss.mob().isRemoved() || phase < phase(state) || phase > phases(state)) {
            return false;
        }
        if (phase >= 2) {
            state.run.startBossPhaseTwo();
        }
        if (state.boss != null && state.boss.mob() instanceof ArcadiaBoss own) {
            own.enterPhase(phase);
        }
        return true;
    }

    /** Tue le boss en place : la suite (victoire, butin) passe par l'examen habituel. */
    boolean kill(CombatState state) {
        if (state.boss == null || state.boss.mob().isRemoved()) {
            return false;
        }
        Mob boss = state.boss.mob();
        boss.setInvulnerable(false);
        boss.kill();
        return true;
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
            BossBindings.fire(state.boss.mob(), FxBindings.bossEvent(BossTimelines.DEATH));
        }
        state.run.defeatBoss();
    }
}
