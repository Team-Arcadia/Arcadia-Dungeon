package com.arcadia.dungeon.gear;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.MobSpawner;
import com.arcadia.dungeon.core.gear.ChestTable;
import com.arcadia.dungeon.core.gear.ChestTableRoller;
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
 * ennemi de la partie tombe, quand il ouvre un coffre marqué (une fois par coffre : pièces gardées au coffre jusqu'à
 * ce qu'il les prenne, {@link ChestLootService}) et à la victoire. Chaque pièce rangée va dans son {@link GearStore}, à part de l'inventaire isolé : ni une déconnexion ni une restauration ratée ne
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
        run.level().ifPresent(level -> warm(level.getServer(), run));
    }

    /**
     * Préchargement hors du chemin des morts : sacs d'équipement, profils, table de butin et classes du tirage. Sans
     * lui, le premier ennemi vaincu d'une partie lisait ces fichiers et chargeait ces classes (pic mesuré de 7,6 ms).
     * Le tirage d'essai n'a aucun effet (graine fixe, rien n'est rangé ni compté).
     */
    public void warm(MinecraftServer server, RunInstance run) {
        GearStore.get(server);
        ProfileStore.get(server);
        if (run == null) {
            return;
        }
        String classId = run.run().players().isEmpty() ? "" : run.run().players().getFirst().classId();
        loot.get(run.definition().id()).flatMap(dungeon -> dungeon.table(LootSource.ENEMY))
                .ifPresent(table -> GearRoller.roll(table, bases::get, 0L, classId, 1));
    }

    @Override
    public void ended(RunInstance run, RunResult result) {
        RunLoot state = byRun.remove(run);
        if (state == null) {
            state = new RunLoot();
        }
        MinecraftServer server = run.level().map(level -> level.getServer()).orElse(null);
        if (server != null && result.outcome() == Outcome.VICTORY && !run.debugForced()) {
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

    /** Parties suivies (diagnostic). */
    public int trackedRuns() {
        return byRun.size();
    }

    /** Butins de fin de partie pas encore montrés (diagnostic). */
    public int lastRunCount() {
        return lastRun.size();
    }

    /** Parties disparues sans {@link #ended} (écouteur en échec) : oubliées. */
    public void retainRuns(java.util.function.Predicate<RunInstance> live) {
        byRun.keySet().removeIf(run -> !live.test(run));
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
        int rolls = rolls(run, dead, index);
        for (RunPlayer member : run.run().players()) {
            if (run.hasEntered(member.id())) {
                for (int r = 0; r < rolls; r++) {
                    grant(killer.server, run, state, member.id(), LootSource.ENEMY, index + ((long) r << 32), at);
                }
            }
        }
    }

    /**
     * Tirages de butin pour cet ennemi : chance de l'ennemi ({@code loot_chance}) fois la part de butin du donjon ;
     * la partie décimale est une chance d'un tirage de plus, tirée selon la seed. 1 par défaut.
     */
    static int rolls(RunInstance run, LivingEntity dead, int index) {
        double chance = dead instanceof com.arcadia.dungeon.entity.enemy.EnemyEntity enemy
                ? enemy.definition().lootChance() : 1;
        double expected = chance * run.definition().difficulty().loot();
        int whole = (int) Math.floor(expected);
        double rest = expected - whole;
        if (rest > 0 && new java.util.SplittableRandom(run.run().seed() * 31 + index).nextDouble() < rest) {
            whole++;
        }
        return whole;
    }

    /**
     * Première ouverture d'un coffre marqué par ce joueur : son butin d'équipement est tiré (une seule fois par coffre
     * et par joueur) mais pas rangé ; {@link ChestLootService} le garde dans le coffre jusqu'à ce qu'il le prenne.
     *
     * La table du coffre ajoute aux pièces du donjon (source {@code chest}, si elle les demande : tirage d'avant les
     * tables, même graine) ses propres entrées, tirées d'une graine salée à part.
     *
     * @return les pièces et objets tirés, vides si rien (ou déjà tiré)
     */
    public ChestTableRoller.Roll rollChest(ServerPlayer player, RunInstance run, BlockPos pos, ChestTable table,
                                           ChestTable.Context context, ChestTables tables) {
        RunLoot state = byRun.get(run);
        if (state == null || !state.chests.computeIfAbsent(player.getUUID(), id -> new HashSet<>()).add(pos.asLong())) {
            return new ChestTableRoller.Roll(List.of(), List.of());
        }
        UUID id = player.getUUID();
        List<GearPiece> pieces = new ArrayList<>();
        if (table.dungeonGear()) {
            pieces.addAll(roll(player.server, run, state, id, LootSource.CHEST, pos.asLong()));
        }
        if (table.rollsMax() <= 0 || table.entries().isEmpty()) {
            // Table sans entrée (table par défaut) : aucun tirage de plus, compteur de tirages inchangé.
            return new ChestTableRoller.Roll(List.copyOf(pieces), List.of());
        }
        String classId = run.run().player(id).map(RunPlayer::classId).orElse("");
        int level = ProfileStore.get(player.server).get(id).level(classId);
        long draw = state.draws.computeIfAbsent(id, key -> GearStore.get(player.server).nextDraw(key));
        long seed = GearRoller.seed(run.run().seed(), draw, LootSource.CHEST, pos.asLong(), id) ^ TABLE_SALT;
        ChestTableRoller.Roll extra = ChestTableRoller.roll(table, context, seed, bases::get, tables::slotBases,
                classId, level);
        pieces.addAll(extra.pieces());
        return new ChestTableRoller.Roll(List.copyOf(pieces), extra.items());
    }

    /** Sel de la graine des entrées d'une table de coffre (distincte de celle des pièces du donjon). */
    private static final long TABLE_SALT = 0x7A3C_51E9_D2B4_6F01L;

    /**
     * Range une pièce de coffre prise par le joueur (ou rendue d'office à la fin de la partie) : sac, butin de la
     * partie, quêtes. Vide si le sac est plein (la pièce reste alors au coffre, ou est perdue à la fin).
     */
    public Optional<GearPiece> store(MinecraftServer server, RunInstance run, UUID id, GearPiece piece) {
        RunLoot state = byRun.get(run);
        return keep(server, run, state, id, piece, LootSource.CHEST, null);
    }

    // ---------------------------------------------------------------- tirage

    private void grant(MinecraftServer server, RunInstance run, RunLoot state, UUID id, LootSource source, long index,
                       Vec3 at) {
        for (GearPiece rolled : roll(server, run, state, id, source, index)) {
            keep(server, run, state, id, rolled, source, at);
        }
    }

    private List<GearPiece> roll(MinecraftServer server, RunInstance run, RunLoot state, UUID id, LootSource source,
                                 long index) {
        Optional<LootTable> table = loot.get(run.definition().id()).flatMap(dungeon -> dungeon.table(source));
        if (table.isEmpty()) {
            return List.of();
        }
        String classId = run.run().player(id).map(RunPlayer::classId).orElse("");
        int level = ProfileStore.get(server).get(id).level(classId);
        long draw = state.draws.computeIfAbsent(id, key -> GearStore.get(server).nextDraw(key));
        long seed = GearRoller.seed(run.run().seed(), draw, source, index, id);
        return GearRoller.roll(table.get(), bases::get, seed, classId, level);
    }

    private Optional<GearPiece> keep(MinecraftServer server, RunInstance run, RunLoot state, UUID id, GearPiece rolled,
                                     LootSource source, Vec3 at) {
        ServerPlayer player = runs.player(id);
        Optional<GearPiece> stored = GearStore.get(server).change(id, bag -> bag.add(rolled));
        if (stored.isEmpty()) {
            ArcadiaDungeon.LOGGER.warn("loot event=bag_full player={} dungeon={} source={}", id,
                    run.definition().id(), source.id());
            if (player != null) {
                sink.bagFull(player);
            }
            return stored;
        }
        if (state != null) {
            state.found.computeIfAbsent(id, key -> new ArrayList<>()).add(stored.get());
        }
        observer.accept(id, stored.get());
        ArcadiaDungeon.LOGGER.info("loot event=found player={} dungeon={} source={} gear={} rarity={} level={}",
                id, run.definition().id(), source.id(), stored.get().baseId(), stored.get().rarity().id(),
                stored.get().itemLevel());
        if (player != null) {
            sink.found(player, stored.get(), at);
        }
        return stored;
    }
}
