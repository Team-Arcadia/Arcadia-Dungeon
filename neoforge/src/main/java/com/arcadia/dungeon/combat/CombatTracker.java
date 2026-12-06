package com.arcadia.dungeon.combat;

import com.arcadia.dungeon.core.dungeon.BossDefinition;
import com.arcadia.dungeon.entity.enemy.ArcadiaBoss;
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
import com.arcadia.dungeon.core.spawn.WavePlan;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunListener;
import com.arcadia.dungeon.server.ServerSettings;
import com.arcadia.dungeon.world.BuildBudget;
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
    private java.util.function.ToIntBiFunction<String, List<net.minecraft.server.level.ServerPlayer>> intro =
            (dungeon, players) -> 0;
    private java.util.function.Predicate<net.minecraft.server.level.ServerPlayer> direct = player -> false;
    private final CombatBoss boss = new CombatBoss(this);
    /** Joueurs protégés pendant l'introduction mise en scène d'un boss : tick de jeu où la protection tombe. */
    private final Map<UUID, Long> shields = new HashMap<>();

    /** Effets visuels du boss ; {@code null} : aucun. */
    public void useFx(BossFxSink sink) {
        this.fx = sink == null ? BossFxSink.NONE : sink;
    }

    public BossFxSink fx() {
        return fx;
    }

    /**
     * Intro du boss (dialogue joué chez les joueurs) : rend la grâce à ajouter, en ticks ; {@code null} : aucune.
     */
    public void useIntro(java.util.function.ToIntBiFunction<String, List<net.minecraft.server.level.ServerPlayer>> intro) {
        this.intro = intro == null ? (dungeon, players) -> 0 : intro;
    }

    int bossIntro(CombatState state) {
        return bossIntro(state, state.players);
    }

    int bossIntro(CombatState state, List<net.minecraft.server.level.ServerPlayer> viewers) {
        return Math.max(0, intro.applyAsInt(state.run.definition().id(), List.copyOf(viewers)));
    }

    /** Préférence « aller droit au but » d'un joueur (introduction de boss écourtée) ; {@code null} : jamais. */
    public void useDirect(java.util.function.Predicate<net.minecraft.server.level.ServerPlayer> direct) {
        this.direct = direct == null ? player -> false : direct;
    }

    boolean direct(net.minecraft.server.level.ServerPlayer player) {
        return direct.test(player);
    }

    /** Protège le joueur jusqu'au tick de jeu {@code until} (introduction d'un boss). */
    void shield(net.minecraft.server.level.ServerPlayer player, long until) {
        shields.put(player.getUUID(), until);
    }

    /** Vrai si le joueur est protégé par l'introduction d'un boss : il ne prend aucun dégât. */
    public boolean shielded(net.minecraft.server.level.ServerPlayer player) {
        if (shields.isEmpty()) {
            return false;
        }
        Long until = shields.get(player.getUUID());
        if (until == null) {
            return false;
        }
        if (player.level().getGameTime() >= until) {
            shields.remove(player.getUUID());
            return false;
        }
        return true;
    }

    /** Ticks restants de la grâce d'intro du boss de la partie, 0 hors intro (diagnostic, tests). */
    public int introTicksLeft(RunInstance run) {
        CombatState state = states.get(run);
        return state == null ? 0 : Math.max(0, state.bossGraceTicks);
    }

    void bossFx(CombatState state, String event, Entity at) {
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
        com.arcadia.dungeon.command.DebugGod.release(player);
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
        if (state != null && !state.queue.isEmpty()) {
            state.queue.drain(this, state);
        }
        if (state == null || ++state.ticks % INTERVAL != 0) {
            return;
        }
        ServerLevel level = run.level().orElse(null);
        if (level == null) {
            return;
        }
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            // Les monstres sont retirés par le jeu : les salles se videraient toutes seules.
            boss.abort(state, "peaceful");
            return;
        }
        scanPlayers(state);
        if (run.phase() == RunPhase.ACTIVE) {
            checkMobs(state, level);
        }
        if (run.phase() == RunPhase.ACTIVE && run.run().bossStarted()) {
            boss.check(state, level);
        }
    }

    @Override
    public void ended(RunInstance run, RunResult result) {
        CombatState state = states.remove(run);
        if (state == null) {
            return;
        }
        state.players.forEach(com.arcadia.dungeon.command.DebugGod::release);
        close(state);
        CombatLog.info(run, "ended", "outcome", result.outcome(), "reason", result.reason(), "mobs_removed",
                state.removed);
    }

    /** Parties disparues sans {@link #ended} (écouteur en échec) : leurs mobs retirés, leur état oublié. */
    public void retainRuns(java.util.function.Predicate<RunInstance> live) {
        states.entrySet().removeIf(e -> {
            if (live.test(e.getKey())) {
                return false;
            }
            close(e.getValue());
            CombatLog.info(e.getKey(), "forgotten", "mobs_removed", e.getValue().removed);
            return true;
        });
    }

    /** Parties suivies (diagnostic). */
    public int trackedRuns() {
        return states.size();
    }

    private void close(CombatState state) {
        byToken.remove(state.token);
        com.arcadia.dungeon.entity.enemy.EnemyBook.close(state.token);
        int removed = 0;
        for (CombatState.Tracked tracked : state.mobs.values()) {
            removed += discard(tracked);
        }
        if (state.boss != null) {
            removed += discard(state.boss);
        }
        state.mobs.clear();
        state.alive.clear();
        state.queue.clear();
        state.boss = null;
        if (state.bossBar != null) {
            state.bossBar.removeAllPlayers();
            state.bossBar = null;
        }
        state.players.clear();
        state.removed = removed;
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
        int count = Math.min(ServerSettings.maxLiveEnemiesPerRun(),
                definition.mobCount(group.count(), players, piece.depth()));
        double health = definition.healthMultiplier(players, piece.depth());
        double damage = definition.damageMultiplier(players, piece.depth());
        int spawned = 0;
        int queued = 0;
        for (int i = 0; level != null && !markers.isEmpty() && i < count; i++) {
            InstanceMarkers.SpawnPoint point = markers.get(i % markers.size());
            String entity = point.entity() != null ? point.entity() : group.entity();
            // Les premiers tout de suite, les suivants quelques par tick (apparitions et premiers chemins étalés).
            if (i >= BuildBudget.mobsPerTick() || !SpawnQueue.take(level)) {
                state.queue.add(new SpawnQueue.Pending(entity, point.pos(), room, health, damage));
                queued++;
            } else if (spawn(state, level, entity, point.pos(), room, health, damage) != null) {
                spawned++;
            }
        }
        CombatLog.info(run, "wave", "room", room, "entity", group.entity(), "wanted", count, "spawned", spawned,
                "queued", queued);
        if (spawned == 0 && queued == 0) {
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
                    && state.alive.getOrDefault(room, 0) <= 0 && !state.queue.waiting(room)) {
                run.clearRoom(room);
            }
        }
    }

    /**
     * Un mob est fini dès qu'il n'est plus dans le monde, quelle qu'en soit la raison : {@code isAlive()}
     * faux ne veut pas dire mort, et un mob retiré sans mourir ne doit pas bloquer la salle. Un mob ajouté mais pas
     * encore visible (section de chunk pas encore chargée pour les entités) n'est pas fini : la salle l'attend.
     */
    private static boolean isGone(ServerLevel level, CombatState.Tracked tracked) {
        Entity live = level.getEntity(tracked.id());
        return live == null ? tracked.mob().isRemoved() : live.isRemoved();
    }

    // ---------------------------------------------------------------- boss

    @Override
    public void bossStarted(RunInstance run) {
        boss.started(state(run));
    }

    @Override
    public void bossPhaseTwo(RunInstance run) {
        CombatState state = states.get(run);
        if (state != null) {
            boss.phaseTwo(state);
        }
    }

    // ---------------------------------------------------------------- mobs

    private static int customs(CombatState state) {
        int count = 0;
        for (CombatState.Tracked tracked : state.mobs.values()) {
            if (tracked.mob() instanceof com.arcadia.dungeon.entity.enemy.CustomEnemyEntity && tracked.mob().isAlive()) {
                count++;
            }
        }
        return count;
    }

    Mob spawn(CombatState state, ServerLevel level, String entity, BlockPos at, int room,
                      double health, double damage) {
        if (state.mobs.size() >= ServerSettings.maxLiveEnemiesPerRun()) {
            // Plafond d'ennemis vivants de la partie (réglage serveur maxLiveEnemiesPerRun).
            CombatLog.info(state.run, "spawn_capped", "entity", entity, "live", state.mobs.size());
            return null;
        }
        if (com.arcadia.dungeon.entity.enemy.EnemyKey.custom(entity)
                && customs(state) >= ServerSettings.maxLiveCustomEnemiesPerRun()) {
            // Plafond d'ennemis génériques vivants (réglage serveur maxLiveCustomEnemiesPerRun).
            CombatLog.info(state.run, "spawn_capped", "entity", entity, "live_custom", customs(state));
            return null;
        }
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
        return wave(run, entity, at, count, false, false);
    }

    /**
     * Ennemis de {@code /arcadia_dungeon debug spawn} : suivis comme une vague, comptés dans le plafond de la partie ;
     * sans l'option {@code debugLoot}, marqués « débogage » (ni butin ni progression de quête).
     */
    public int spawnDebug(RunInstance run, String entity, List<BlockPos> at, int count) {
        boolean real = com.arcadia.dungeon.server.ServerSettings.debugLoot();
        return wave(run, entity, at, count, !real, !real);
    }

    /**
     * Un mob d'une vague configurée ({@code core.spawn.WavePlan}) : suivi comme ceux de {@link #spawnWave}, vie et
     * dégâts selon les joueurs, la profondeur de la salle si {@code depth}, et le niveau de l'entrée.
     *
     * @return le mob, {@code null} si la partie n'est pas active ou si le monde l'a refusé
     */
    public Mob spawnMarkerMob(RunInstance run, String entity, BlockPos at, int room, int level, boolean depth) {
        CombatState state = states.get(run);
        ServerLevel world = run.level().orElse(null);
        if (state == null || world == null || run.phase() != RunPhase.ACTIVE) {
            return null;
        }
        List<PlacedPiece> pieces = run.dungeon().map(d -> d.layout().pieces()).orElse(List.of());
        int roomDepth = depth && room >= 0 && room < pieces.size() ? pieces.get(room).depth() : 0;
        int players = run.run().playerCount();
        return spawn(state, world, entity, at, CombatState.REINFORCEMENT,
                run.definition().healthMultiplier(players, roomDepth) * WavePlan.levelHealth(level),
                run.definition().damageMultiplier(players, roomDepth) * WavePlan.levelDamage(level));
    }

    private int wave(RunInstance run, String entity, List<BlockPos> at, int count, boolean lootless, boolean debug) {
        CombatState state = states.get(run);
        ServerLevel level = run.level().orElse(null);
        if (state == null || level == null || at.isEmpty() || run.phase() != RunPhase.ACTIVE) {
            return 0;
        }
        int players = run.run().playerCount();
        int spawned = 0;
        for (int i = 0; i < count; i++) {
            Mob mob = spawn(state, level, entity, at.get(i % at.size()), CombatState.REINFORCEMENT,
                    run.definition().healthMultiplier(players, 0), run.definition().damageMultiplier(players, 0));
            if (mob != null) {
                if (lootless) {
                    MobSpawner.markLootless(mob);
                }
                if (debug) {
                    com.arcadia.dungeon.server.EntityMarks.markDebugSpawned(mob);
                }
                spawned++;
            }
        }
        CombatLog.info(run, "marker_wave", "entity", entity, "wanted", count, "spawned", spawned);
        return spawned;
    }

    /**
     * Renforts appelés par un boss du mod : suivis comme ceux de la phase 2, sans butin (le boss en rappelle tant
     * que le combat dure).
     *
     * @return le nombre apparu, -1 si l'appelant n'appartient à aucune partie en cours
     */
    public int summon(Entity caller, String entity, List<BlockPos> at, int count) {
        UUID token = MobSpawner.tokenOf(caller);
        CombatState state = token == null ? null : byToken.get(token);
        return state == null ? -1 : wave(state.run, entity, at, count, true, false);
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
            // Ennemis de la partie : réglages figés à son début (un réglage fait en jeu vaut pour les suivantes).
            com.arcadia.dungeon.entity.enemy.EnemyBook.open(state.token);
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
        shields.clear();
        byToken.clear();
        com.arcadia.dungeon.entity.enemy.EnemyBook.clear();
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

    // ---------------------------------------------------------------- débogage (command.DebugCommand)

    /** Ennemis vivants suivis par la partie, boss compris. */
    public int liveEnemies(RunInstance run) {
        CombatState state = states.get(run);
        if (state == null) {
            return 0;
        }
        int live = state.boss != null && !state.boss.mob().isRemoved() ? 1 : 0;
        for (CombatState.Tracked tracked : state.mobs.values()) {
            if (!tracked.mob().isRemoved()) {
                live++;
            }
        }
        return live;
    }

    /** Indice de la salle du boss dans le plan, -1 si inconnue. */
    public int bossRoomIndex(RunInstance run) {
        CombatState state = states.get(run);
        return state == null ? -1 : state.bossRoom;
    }

    /** Phase du boss en place (à partir de 1), 0 sans boss. */
    public int bossPhase(RunInstance run) {
        CombatState state = states.get(run);
        return state == null ? 0 : boss.phase(state);
    }

    public int bossPhases(RunInstance run) {
        CombatState state = states.get(run);
        return state == null ? 0 : boss.phases(state);
    }

    /**
     * Une commande de débogage vient de fausser la partie (téléportation dans une salle, phase du boss forcée,
     * ennemis ajoutés) : sans l'option {@code debugLoot}, elle est marquée « fin forcée » comme après
     * {@link #debugBossKill} (ni butin, ni expérience, ni record, ni quête à la victoire).
     */
    public void debugTouched(RunInstance run) {
        if (!com.arcadia.dungeon.server.ServerSettings.debugLoot()) {
            run.markDebugForced();
        }
    }

    /**
     * Retire sans butin les ennemis suivis de la partie qui ne sont pas le boss (renforts compris) : tous si
     * {@code room} est négatif, sinon ceux de la salle {@code room} (par leur salle d'origine ou par leur position
     * actuelle, que rend {@code inRoom}). La partie est marquée comme faussée.
     *
     * @return le nombre d'ennemis retirés
     */
    public int debugClear(RunInstance run, int room, java.util.function.ToIntFunction<Mob> inRoom) {
        CombatState state = states.get(run);
        if (state == null || run.phase() != RunPhase.ACTIVE) {
            return 0;
        }
        UUID bossId = state.boss == null ? null : state.boss.id();
        int removed = 0;
        for (CombatState.Tracked tracked : List.copyOf(state.mobs.values())) {
            if (tracked.id().equals(bossId) || tracked.room() == CombatState.BOSS) {
                continue;
            }
            if (room < 0 || tracked.room() == room || inRoom.applyAsInt(tracked.mob()) == room) {
                removed += discard(tracked);
            }
        }
        debugTouched(run);
        return removed;
    }

    /** Rejoue l'introduction du boss en place ; faux sans boss. */
    public boolean debugBossIntro(RunInstance run) {
        CombatState state = states.get(run);
        return state != null && run.phase() == RunPhase.ACTIVE && boss.replayIntro(state);
    }

    /** Force une phase du boss en place ; faux sans boss, ou si la phase est derrière lui ou n'existe pas. */
    public boolean debugBossPhase(RunInstance run, int phase) {
        CombatState state = states.get(run);
        return state != null && run.phase() == RunPhase.ACTIVE && boss.forcePhase(state, phase);
    }

    /**
     * Tue le boss en place : la victoire passe par le chemin normal ; sans l'option {@code debugLoot}, la partie est
     * marquée « fin forcée » (ni butin, ni expérience, ni record, ni quête). Faux sans boss.
     */
    public boolean debugBossKill(RunInstance run) {
        CombatState state = states.get(run);
        if (state == null || run.phase() != RunPhase.ACTIVE) {
            return false;
        }
        boolean before = run.debugForced();
        if (!com.arcadia.dungeon.server.ServerSettings.debugLoot()) {
            run.markDebugForced();
        }
        if (!boss.kill(state)) {
            if (!before) {
                run.clearDebugForced();
            }
            return false;
        }
        return true;
    }

    /** Salle du boss : son étendue et son point d'apparition, absents si inconnus. */
    public record OptionalBox(BoundingBox box, BlockPos spawn) {}
}
