package com.arcadia.dungeon.gear;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.MobSpawner;
import com.arcadia.dungeon.core.gear.DungeonLoot;
import com.arcadia.dungeon.core.gear.GearBase;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.GearRoller;
import com.arcadia.dungeon.core.gear.LootSource;
import com.arcadia.dungeon.core.gear.LootTable;
import com.arcadia.dungeon.core.run.Outcome;
import com.arcadia.dungeon.core.run.RunPhase;
import com.arcadia.dungeon.core.run.RunPlayer;
import com.arcadia.dungeon.core.run.RunResult;
import com.arcadia.dungeon.data.DataRegistry;
import com.arcadia.dungeon.entity.enemy.ArcadiaBoss;
import com.arcadia.dungeon.marker.MarkerService;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunListener;
import com.arcadia.dungeon.run.RunManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Butin de donjon, personnel : chaque joueur entré tire le sien (graine de la partie salée par son numéro de tirage,
 * source, numéro, joueur) quand un
 * ennemi de la partie tombe, quand il ouvre un coffre marqué (une fois par coffre) et à la victoire. Chaque pièce va
 * aussitôt dans son {@link GearStore}, à part de l'inventaire isolé : ni une déconnexion ni une restauration ratée ne
 * la font perdre.
 */
public final class LootService implements RunListener {

    /** Pièces montrées à l'écran de résultat au plus. */
    public static final int MAX_SHOWN = 24;

    /** Où va un butin trouvé (réseau, ou enregistreur des tests). */
    public interface Sink {
        Sink NONE = new Sink() {};

        /** @param at lieu de la trouvaille, {@code null} sans effet visuel (victoire) */
        default void found(ServerPlayer player, GearPiece piece, Vec3 at) {}

        default void bagFull(ServerPlayer player) {}
    }

    private static final class RunLoot {
        int kills;
        final Map<UUID, Set<Long>> chests = new HashMap<>();
        final Map<UUID, List<GearPiece>> found = new HashMap<>();
        /** Numéro de tirage de chaque joueur pour cette partie, pris à son premier butin. */
        final Map<UUID, Long> draws = new HashMap<>();
    }

    private final RunManager runs;
    private final MarkerService markers;
    private final DataRegistry<GearBase> bases;
    private final DataRegistry<DungeonLoot> loot;
    private final Map<RunInstance, RunLoot> byRun = new HashMap<>();
    /** Butin de la dernière partie de chaque joueur, pour son écran de résultat. */
    private final Map<UUID, List<GearPiece>> lastRun = new HashMap<>();
    private Sink sink = Sink.NONE;
    /** Chaque pièce rangée, joueur présent ou non (quêtes). */
    private java.util.function.BiConsumer<UUID, GearPiece> observer = (player, piece) -> {};

    public LootService(RunManager runs, MarkerService markers, DataRegistry<GearBase> bases,
                       DataRegistry<DungeonLoot> loot) {
        this.runs = runs;
        this.markers = markers;
        this.bases = bases;
        this.loot = loot;
    }

    /** Branche un observateur des pièces trouvées ; {@code null} le coupe. */
    public void useObserver(java.util.function.BiConsumer<UUID, GearPiece> observer) {
        this.observer = observer == null ? (player, piece) -> {} : observer;
    }

    public void useSink(Sink value) {
        this.sink = value == null ? Sink.NONE : value;
    }

    public DataRegistry<GearBase> bases() {
        return bases;
    }

    public DataRegistry<DungeonLoot> tables() {
        return loot;
    }

    // ---------------------------------------------------------------- cycle de vie

    @Override
    public void started(RunInstance run) {
        byRun.put(run, new RunLoot());
    }

    @Override
    public void ended(RunInstance run, RunResult result) {
        RunLoot state = byRun.remove(run);
        if (state == null) {
            state = new RunLoot();
        }
        MinecraftServer server = run.level().map(level -> level.getServer()).orElse(null);
        if (server != null && result.outcome() == Outcome.VICTORY) {
            for (UUID id : result.rewards().keySet()) {
                grant(server, run, state, id, LootSource.BOSS, 0, null);
            }
        }
        for (UUID id : result.rewards().keySet()) {
            if (runs.player(id) == null) {
                // Absent : son butin est déjà dans son équipement, aucun écran de résultat à remplir.
                continue;
            }
            List<GearPiece> found = state.found.getOrDefault(id, List.of());
            lastRun.put(id, List.copyOf(found.subList(0, Math.min(MAX_SHOWN, found.size()))));
        }
    }

    /** Butin de la dernière partie finie du joueur (une seule fois). */
    public List<GearPiece> takeLastRun(UUID player) {
        List<GearPiece> found = lastRun.remove(player);
        return found == null ? List.of() : found;
    }

    /** Butin déjà trouvé dans la partie en cours (écran d'abandon). */
    public List<GearPiece> foundSoFar(RunInstance run, UUID player) {
        RunLoot state = byRun.get(run);
        List<GearPiece> found = state == null ? List.of() : state.found.getOrDefault(player, List.of());
        return List.copyOf(found.subList(0, Math.min(MAX_SHOWN, found.size())));
    }

    /** Numéro de tirage du joueur dans la partie, vide s'il n'a encore rien tiré (tests). */
    public Optional<Long> drawOf(RunInstance run, UUID player) {
        RunLoot state = byRun.get(run);
        return state == null ? Optional.empty() : Optional.ofNullable(state.draws.get(player));
    }

    public void forget(UUID player) {
        lastRun.remove(player);
    }

    public void clear() {
        byRun.clear();
        lastRun.clear();
    }

    // ---------------------------------------------------------------- sources

    /** Un ennemi d'une partie active tombe sous les coups d'un joueur : chaque joueur entré tire son butin. */
    public void onKill(LivingEntity dead, DamageSource source) {
        if (!(source.getEntity() instanceof ServerPlayer killer) || MobSpawner.tokenOf(dead) == null
                || dead instanceof ArcadiaBoss || MobSpawner.isLootless(dead)) {
            return;
        }
        RunInstance run = runs.runOf(killer.getUUID()).orElse(null);
        RunLoot state = run == null ? null : byRun.get(run);
        if (state == null || run.phase() != RunPhase.ACTIVE || !run.hasEntered(killer.getUUID())
                || BuiltInRegistries.ENTITY_TYPE.getKey(dead.getType()).toString()
                .equals(run.definition().boss().entity())) {
            return;
        }
        int index = state.kills++;
        Vec3 at = dead.position();
        for (RunPlayer member : run.run().players()) {
            if (run.hasEntered(member.id())) {
                grant(killer.server, run, state, member.id(), LootSource.ENEMY, index, at);
            }
        }
    }

    /**
     * Un joueur ouvre un coffre marqué de sa partie : son butin, une seule fois par coffre.
     *
     * @return vrai si un tirage a eu lieu
     */
    public boolean onChest(ServerPlayer player, BlockPos pos) {
        RunInstance run = runs.runOf(player.getUUID()).orElse(null);
        RunLoot state = run == null ? null : byRun.get(run);
        if (state == null || run.phase() != RunPhase.ACTIVE || !run.hasEntered(player.getUUID())
                || player.gameMode.getGameModeForPlayer() == GameType.SPECTATOR || !markers.hasChestAt(run, pos)
                || !state.chests.computeIfAbsent(player.getUUID(), id -> new HashSet<>()).add(pos.asLong())) {
            return false;
        }
        grant(player.server, run, state, player.getUUID(), LootSource.CHEST, pos.asLong(),
                Vec3.atBottomCenterOf(pos).add(0, 0.9, 0));
        return true;
    }

    // ---------------------------------------------------------------- tirage

    private void grant(MinecraftServer server, RunInstance run, RunLoot state, UUID id, LootSource source, long index,
                       Vec3 at) {
        Optional<LootTable> table = loot.get(run.definition().id()).flatMap(dungeon -> dungeon.table(source));
        if (table.isEmpty()) {
            return;
        }
        String classId = run.run().player(id).map(RunPlayer::classId).orElse("");
        int level = ProfileStore.get(server).get(id).level(classId);
        long draw = state.draws.computeIfAbsent(id, key -> GearStore.get(server).nextDraw(key));
        long seed = GearRoller.seed(run.run().seed(), draw, source, index, id);
        ServerPlayer player = runs.player(id);
        for (GearPiece rolled : GearRoller.roll(table.get(), bases::get, seed, classId, level)) {
            Optional<GearPiece> stored = GearStore.get(server).change(id, bag -> bag.add(rolled));
            if (stored.isEmpty()) {
                ArcadiaDungeon.LOGGER.warn("loot event=bag_full player={} dungeon={} source={}", id,
                        run.definition().id(), source.id());
                if (player != null) {
                    sink.bagFull(player);
                }
                continue;
            }
            state.found.computeIfAbsent(id, key -> new ArrayList<>()).add(stored.get());
            observer.accept(id, stored.get());
            ArcadiaDungeon.LOGGER.info("loot event=found player={} dungeon={} source={} gear={} rarity={} level={}",
                    id, run.definition().id(), source.id(), stored.get().baseId(), stored.get().rarity().id(),
                    stored.get().itemLevel());
            if (player != null) {
                sink.found(player, stored.get(), at);
            }
        }
    }
}
