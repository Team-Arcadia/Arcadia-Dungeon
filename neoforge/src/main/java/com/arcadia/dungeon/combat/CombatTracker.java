package com.arcadia.dungeon.combat;

import com.arcadia.dungeon.core.dungeon.BossDefinition;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.dungeon.EffectSpec;
import com.arcadia.dungeon.core.dungeon.MobGroup;
import com.arcadia.dungeon.core.dungeon.Reinforcement;
import com.arcadia.dungeon.core.fx.BossTimelines;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.kit.PieceKind;
import com.arcadia.dungeon.core.run.RunPhase;
import com.arcadia.dungeon.core.run.RunResult;
import com.arcadia.dungeon.core.run.RunRooms;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunListener;
import com.arcadia.dungeon.world.InstanceMarkers;
import com.arcadia.dungeon.world.PreparedDungeon;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Salles, vagues et boss des parties (F5, F6). Détecte l'entrée des joueurs dans les salles, fait
 * apparaître les vagues aux marqueurs {@code mob_spawn} (ou points {@code wave_spawns}) et le boss au
 * marqueur {@code boss_spawn} (ou point {@code boss_spawns}),
 * suit chaque mob par UUID et signale à la partie les salles vidées, la seconde phase et la mort du
 * boss.
 */
public final class CombatTracker implements RunListener {

    /** Ticks entre deux examens des joueurs et des mobs. */
    public static final int INTERVAL = 5;
    /** Tentatives d'apparition du boss avant de le tenir pour vaincu : la partie ne reste jamais bloquée. */
    static final int BOSS_ATTEMPTS = 3;

    private final Map<RunInstance, CombatState> states = new HashMap<>();
    private final Map<UUID, CombatState> byToken = new HashMap<>();
    private final List<Entity> leftovers = new ArrayList<>();
    private BossFxSink fx = BossFxSink.NONE;

    /** Effets visuels du boss ; {@code null} : aucun. */
    public void useFx(BossFxSink sink) {
        this.fx = sink == null ? BossFxSink.NONE : sink;
    }

    public BossFxSink fx() {
        return fx;
    }

    private void bossFx(CombatState state, String event, Entity at) {
        fx.bossFx(state.run, state.players, event, at.getX(), at.getY(), at.getZ(), at.getYRot(), at.getUUID());
    }

    // ---------------------------------------------------------------- cycle de vie

    @Override
    public void playerEntered(RunInstance run, ServerPlayer player) {
        CombatState state = state(run);
        if (!state.players.contains(player)) {
            state.players.add(player);
        }
        if (state.bossBar != null) {
            state.bossBar.addPlayer(player);
        }
    }

    @Override
    public void playerRespawned(RunInstance run, ServerPlayer player) {
        playerEntered(run, player);
    }

    @Override
    public void playerLeaving(RunInstance run, ServerPlayer player) {
        CombatState state = states.get(run);
        if (state != null) {
            state.players.remove(player);
            if (state.bossBar != null) {
                state.bossBar.removePlayer(player);
            }
        }
    }

    @Override
    public void started(RunInstance run) {
        CombatState state = state(run);
        PreparedDungeon dungeon = run.dungeon().orElseThrow();
        BlockPos origin = run.origin().orElseThrow();
        List<PlacedPiece> pieces = dungeon.layout().pieces();
        for (int i = 0; i < pieces.size(); i++) {
            PlacedPiece piece = pieces.get(i);
            if (piece.definition().kind() == PieceKind.BOSS) {
                Optional<BlockPos> spawn = run.markers().bossSpawn(i);
                if (state.bossRoom < 0 && spawn.isPresent()) {
                    state.bossRoom = i;
                    state.bossBox = dungeon.pieceBounds(origin, i);
                    state.bossSpawn = spawn.get();
                }
            }
        }
        List<Integer> rooms = RunRooms.combatRooms(dungeon.layout());
        state.combatRooms = rooms.stream().mapToInt(Integer::intValue).toArray();
        state.combatBoxes = new BoundingBox[state.combatRooms.length];
        for (int i = 0; i < state.combatRooms.length; i++) {
            state.combatBoxes[i] = dungeon.pieceBounds(origin, state.combatRooms[i]);
        }
        if (state.bossRoom < 0) {
            CombatLog.error(run, "no_boss_room");
        }
        CombatLog.info(run, "started", "rooms", state.combatRooms.length, "boss_room", state.bossRoom,
                "players", state.players.size());
    }

    @Override
    public void tick(RunInstance run) {
        CombatState state = states.get(run);
        if (state == null || ++state.ticks % INTERVAL != 0) {
            return;
        }
        ServerLevel level = run.level().orElse(null);
        if (level == null) {
            return;
        }
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            // Les monstres sont retirés par le jeu : les salles se videraient toutes seules.
            abort(state, "peaceful");
            return;
        }
        scanPlayers(state);
        if (run.phase() == RunPhase.ACTIVE) {
            checkMobs(state, level);
        }
        if (run.phase() == RunPhase.ACTIVE && run.run().bossStarted()) {
            checkBoss(state, level);
        }
    }

    @Override
    public void ended(RunInstance run, RunResult result) {
        CombatState state = states.remove(run);
        if (state == null) {
            return;
        }
        byToken.remove(state.token);
        int removed = 0;
        for (CombatState.Tracked tracked : state.mobs.values()) {
            removed += discard(tracked);
        }
        if (state.boss != null) {
            removed += discard(state.boss);
        }
        state.mobs.clear();
        state.alive.clear();
        state.boss = null;
        if (state.bossBar != null) {
            state.bossBar.removeAllPlayers();
            state.bossBar = null;
        }
        state.players.clear();
        CombatLog.info(run, "ended", "outcome", result.outcome(), "reason", result.reason(), "mobs_removed", removed);
    }

    // ---------------------------------------------------------------- salles

    @Override
    public void roomDiscovered(RunInstance run, int room) {
        CombatState state = state(run);
        ServerLevel level = run.level().orElse(null);
        DungeonDefinition definition = run.definition();
        PlacedPiece piece = run.dungeon().orElseThrow().layout().pieces().get(room);
        // Marqueurs mob_spawn de la salle, sinon ses points wave_spawns.
        List<InstanceMarkers.SpawnPoint> markers = run.markers().spawnPoints(room);
        MobGroup group = definition.mobGroup(run.run().seed(), room);
        int players = run.run().playerCount();
        int count = definition.mobCount(group.count(), players, piece.depth());
        double health = definition.healthMultiplier(players, piece.depth());
        double damage = definition.damageMultiplier(players, piece.depth());
        int spawned = 0;
        for (int i = 0; level != null && !markers.isEmpty() && i < count; i++) {
            InstanceMarkers.SpawnPoint point = markers.get(i % markers.size());
            String entity = point.entity() != null ? point.entity() : group.entity();
            if (spawn(state, level, entity, point.pos(), room, health, damage) != null) {
                spawned++;
            }
        }
        CombatLog.info(run, "wave", "room", room, "entity", group.entity(), "wanted", count, "spawned", spawned);
        if (spawned == 0) {
            // Rien n'a pu apparaître : la salle ne doit pas bloquer la partie.
            run.clearRoom(room);
        }
    }

    private void scanPlayers(CombatState state) {
        RunInstance run = state.run;
        for (int p = 0; p < state.players.size() && run.phase() == RunPhase.ACTIVE; p++) {
            ServerPlayer player = state.players.get(p);
            if (player.isSpectator() || player.isRemoved()) {
                continue;
            }
            BlockPos at = player.blockPosition();
            for (int i = 0; i < state.combatBoxes.length; i++) {
                if (state.combatBoxes[i].isInside(at) && !run.run().isRoomDiscovered(state.combatRooms[i])) {
                    run.enterRoom(player.getUUID(), state.combatRooms[i]);
                }
            }
            if (state.bossBox != null && !run.run().bossStarted() && state.bossBox.isInside(at)) {
                run.startBoss(player.getUUID());
            }
        }
    }

    private void checkMobs(CombatState state, ServerLevel level) {
        Iterator<CombatState.Tracked> it = state.mobs.values().iterator();
        while (it.hasNext()) {
            CombatState.Tracked tracked = it.next();
            if (isGone(level, tracked)) {
                it.remove();
                if (tracked.room() >= 0) {
                    state.alive.merge(tracked.room(), -1, Integer::sum);
                }
            }
        }
        RunInstance run = state.run;
        for (int i = 0; i < state.combatRooms.length && run.phase() == RunPhase.ACTIVE; i++) {
            int room = state.combatRooms[i];
            if (run.run().isRoomDiscovered(room) && !run.run().isRoomCleared(room)
                    && state.alive.getOrDefault(room, 0) <= 0) {
                run.clearRoom(room);
            }
        }
    }

    /**
     * Un mob est fini dès qu'il n'est plus dans le monde, quelle qu'en soit la raison : {@code isAlive()}
     * faux ne veut pas dire mort, et un mob retiré sans mourir ne doit pas bloquer la salle.
     */
    private static boolean isGone(ServerLevel level, CombatState.Tracked tracked) {
        Entity live = level.getEntity(tracked.id());
        return live == null || live.isRemoved();
    }

    // ---------------------------------------------------------------- boss

    @Override
    public void bossStarted(RunInstance run) {
        CombatState state = state(run);
        BossDefinition boss = run.definition().boss();
        state.bossBar = new ServerBossEvent(Component.translatable(boss.nameKey()),
                BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
        state.players.forEach(state.bossBar::addPlayer);
        spawnBoss(state);
    }

    @Override
    public void bossPhaseTwo(RunInstance run) {
        CombatState state = states.get(run);
        if (state == null) {
            return;
        }
        if (state.bossBar != null) {
            state.bossBar.setColor(BossEvent.BossBarColor.PURPLE);
        }
        if (state.boss != null) {
            applyPhaseTwo(run, state.boss.mob());
            bossFx(state, BossTimelines.PHASE_TWO, state.boss.mob());
        }
        ServerLevel level = run.level().orElse(null);
        int players = run.run().playerCount();
        int spawned = 0;
        for (Reinforcement reinforcement : run.definition().boss().phaseTwo().reinforcements()) {
            int count = run.definition().mobCount(reinforcement.count(), players, 0);
            for (int i = 0; level != null && state.bossSpawn != null && i < count; i++) {
                BlockPos at = state.bossSpawn.offset(i % 3 - 1, 0, i / 3 % 3 - 1);
                if (spawn(state, level, reinforcement.entity(), at, CombatState.REINFORCEMENT,
                        run.definition().healthMultiplier(players, 0),
                        run.definition().damageMultiplier(players, 0)) != null) {
                    spawned++;
                }
            }
        }
        state.players.forEach(player -> player.sendSystemMessage(Component.translatable(
                "arcadia_dungeon.combat.phase_two", Component.translatable(run.definition().boss().nameKey()))));
        CombatLog.info(run, "boss_phase_two", "reinforcements", spawned);
    }

    private void checkBoss(CombatState state, ServerLevel level) {
        RunInstance run = state.run;
        if (state.boss == null) {
            // Une apparition ratée est retentée : le boss ne doit jamais manquer.
            spawnBoss(state);
            return;
        }
        Mob boss = state.boss.mob();
        Entity live = level.getEntity(state.boss.id());
        if (live == null || live.isRemoved()) {
            Entity.RemovalReason reason = boss.getRemovalReason();
            if (reason == Entity.RemovalReason.KILLED || boss.isDeadOrDying()) {
                defeat(state);
            } else {
                if (++state.bossReplacements > BOSS_ATTEMPTS) {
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
            state.bossGraceTicks -= INTERVAL;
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
        if (state.bossTelegraphCooldown > 0) {
            state.bossTelegraphCooldown -= INTERVAL;
            return;
        }
        LivingEntity target = boss.getTarget();
        double range = BossTimelines.TELEGRAPH_RANGE * Math.max(1, boss.getScale());
        if (target == null || !target.isAlive() || target.level() != boss.level()
                || target.distanceToSqr(boss) > range * range) {
            return;
        }
        state.bossTelegraphCooldown = BossTimelines.TELEGRAPH_COOLDOWN;
        fx.bossFx(state.run, state.players, BossTimelines.TELEGRAPH, target.getX(), target.getY(), target.getZ(),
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
        }
        if (boss == null || !MobSpawner.add(level, boss)) {
            CombatLog.error(run, "boss_spawn_failed", "entity", definition.entity(), "attempt", state.bossFailures + 1);
            if (++state.bossFailures >= BOSS_ATTEMPTS) {
                abort(state, "boss_lost");
            }
            return;
        }
        state.boss = new CombatState.Tracked(boss.getUUID(), CombatState.BOSS, boss);
        if (!state.bossAnnounced) {
            state.bossGraceTicks = BossTimelines.INTRO_TICKS;
        }
        if (state.bossGraceTicks > 0) {
            boss.setNoAi(true);
        }
        if (!state.bossAnnounced) {
            state.bossAnnounced = true;
            state.bossTelegraphCooldown = BossTimelines.TELEGRAPH_COOLDOWN;
            bossFx(state, BossTimelines.SPAWN, boss);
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
    private void abort(CombatState state, String cause) {
        state.players.forEach(player -> player.sendSystemMessage(
                Component.translatable("arcadia_dungeon.combat.aborted." + cause)));
        CombatLog.error(state.run, "aborted", "cause", cause);
        state.run.abort();
    }

    private void defeat(CombatState state) {
        CombatLog.info(state.run, "boss_defeated");
        if (state.boss != null) {
            bossFx(state, BossTimelines.DEATH, state.boss.mob());
        }
        state.run.defeatBoss();
    }

    // ---------------------------------------------------------------- mobs

    private Mob spawn(CombatState state, ServerLevel level, String entity, BlockPos at, int room,
                      double health, double damage) {
        Mob mob = MobSpawner.create(level, entity, at, state.token);
        if (mob == null) {
            CombatLog.error(state.run, "spawn_failed", "entity", entity, "reason", "not_a_mob");
            return null;
        }
        MobSpawner.scale(mob, health, damage);
        if (!MobSpawner.add(level, mob)) {
            CombatLog.error(state.run, "spawn_failed", "entity", entity, "reason", "refused_by_level");
            return null;
        }
        state.mobs.put(mob.getUUID(), new CombatState.Tracked(mob.getUUID(), room, mob));
        if (room >= 0) {
            state.alive.merge(room, 1, Integer::sum);
        }
        return mob;
    }

    /**
     * Vague d'un marqueur {@code wave_trigger} : mobs suivis et retirés en fin de partie comme les
     * renforts, sans compter dans une salle.
     *
     * @return le nombre de mobs apparus
     */
    public int spawnWave(RunInstance run, String entity, List<BlockPos> at, int count) {
        CombatState state = states.get(run);
        ServerLevel level = run.level().orElse(null);
        if (state == null || level == null || at.isEmpty() || run.phase() != RunPhase.ACTIVE) {
            return 0;
        }
        int players = run.run().playerCount();
        int spawned = 0;
        for (int i = 0; i < count; i++) {
            if (spawn(state, level, entity, at.get(i % at.size()), CombatState.REINFORCEMENT,
                    run.definition().healthMultiplier(players, 0), run.definition().damageMultiplier(players, 0)) != null) {
                spawned++;
            }
        }
        CombatLog.info(run, "marker_wave", "entity", entity, "wanted", count, "spawned", spawned);
        return spawned;
    }

    private static int discard(CombatState.Tracked tracked) {
        if (tracked.mob().isRemoved()) {
            return 0;
        }
        tracked.mob().discard();
        return 1;
    }

    private CombatState state(RunInstance run) {
        return states.computeIfAbsent(run, key -> {
            CombatState state = new CombatState(key);
            byToken.put(state.token, state);
            return state;
        });
    }

    // ---------------------------------------------------------------- règles appliquées par CombatEvents

    /** Vrai si la marque désigne une partie en cours. */
    public boolean isActive(UUID token) {
        return byToken.containsKey(token);
    }

    /**
     * Un mob de partie ne vise que les joueurs vivants de sa partie. Les entités sans marque ne sont
     * pas concernées.
     */
    public boolean allowsTarget(Entity mob, LivingEntity target) {
        UUID token = MobSpawner.tokenOf(mob);
        if (token == null || target == null) {
            return true;
        }
        CombatState state = byToken.get(token);
        return state != null && target instanceof ServerPlayer player && !player.isSpectator()
                && state.players.contains(player);
    }

    /** Un reste d'ancienne partie chargé depuis le disque : retiré au prochain tick, jamais refusé. */
    void discardLater(Entity entity) {
        leftovers.add(entity);
    }

    /** Appelé à chaque tick serveur. */
    void tickLeftovers() {
        if (leftovers.isEmpty()) {
            return;
        }
        for (Entity entity : leftovers) {
            entity.discard();
        }
        CombatLog.info(null, "leftovers_removed", "count", leftovers.size());
        leftovers.clear();
    }

    void clear() {
        states.clear();
        byToken.clear();
        leftovers.clear();
    }

    // ---------------------------------------------------------------- lecture (tests, HUD)

    /** Mobs de vague et renforts encore suivis. */
    public List<Mob> mobs(RunInstance run) {
        CombatState state = states.get(run);
        return state == null ? List.of() : state.mobs.values().stream().map(CombatState.Tracked::mob).toList();
    }

    public List<UUID> mobIds(RunInstance run) {
        CombatState state = states.get(run);
        return state == null ? List.of() : List.copyOf(state.mobs.keySet());
    }

    public Optional<Mob> boss(RunInstance run) {
        CombatState state = states.get(run);
        return state == null || state.boss == null ? Optional.empty() : Optional.of(state.boss.mob());
    }

    public Optional<ServerBossEvent> bossBar(RunInstance run) {
        CombatState state = states.get(run);
        return state == null ? Optional.empty() : Optional.ofNullable(state.bossBar);
    }

    /** Salles de combat de la partie, dans l'ordre du plan. */
    public List<Integer> combatRooms(RunInstance run) {
        CombatState state = states.get(run);
        return state == null ? List.of() : java.util.Arrays.stream(state.combatRooms).boxed().toList();
    }

    public OptionalBox bossRoom(RunInstance run) {
        CombatState state = states.get(run);
        return new OptionalBox(state == null ? null : state.bossBox, state == null ? null : state.bossSpawn);
    }

    /** Salle du boss : son étendue et son point d'apparition, absents si inconnus. */
    public record OptionalBox(BoundingBox box, BlockPos spawn) {}
}
