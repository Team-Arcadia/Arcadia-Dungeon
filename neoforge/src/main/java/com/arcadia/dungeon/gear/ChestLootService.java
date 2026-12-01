package com.arcadia.dungeon.gear;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.block.DungeonChestBlock;
import com.arcadia.dungeon.block.DungeonChestBlockEntity;
import com.arcadia.dungeon.core.gear.ChestStyle;
import com.arcadia.dungeon.core.gear.ChestTable;
import com.arcadia.dungeon.core.gear.ChestTableRoller;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.run.RunPhase;
import com.arcadia.dungeon.core.run.RunPlayer;
import com.arcadia.dungeon.core.run.RunResult;
import com.arcadia.dungeon.economy.WalletStore;
import com.arcadia.dungeon.marker.ChestMarker;
import com.arcadia.dungeon.marker.ChestReveal;
import com.arcadia.dungeon.marker.MarkerRuntime;
import com.arcadia.dungeon.marker.MarkerService;
import com.arcadia.dungeon.net.ChestLootAction;
import com.arcadia.dungeon.net.ChestLootState;
import com.arcadia.dungeon.net.RateLimiter;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunListener;
import com.arcadia.dungeon.run.RunManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * Butin des coffres de donjon, par joueur, jugé par le serveur seul.
 * <ul>
 *   <li>Première ouverture (clic droit d'un joueur entré, à portée) : son équipement est tiré ({@link LootService#rollChest}),
 *   ses objets vanilla aussi ({@link ChestMarker#rollItems}), rouages et expérience sont crédités aussitôt ; rien n'est
 *   rangé : tout reste au coffre, pour lui seul. Le client joue l'animation puis ouvre l'écran de butin.</li>
 *   <li>Prise d'un objet ou de tout : l'objet est retiré du coffre avant d'être rangé (une seule fois, quel que soit
 *   le nombre de clics) ; sac plein ou inventaire plein : il reste au coffre (reste d'une pile compris).</li>
 *   <li>Écran fermé sans tout prendre : le reste reste au coffre pour ce joueur (rouvrir le coffre le montre). À la fin
 *   de la partie ou à son départ, ses pièces d'équipement non prises vont d'office dans son sac (rien de perdu, sauf sac
 *   plein) ; ses objets vanilla non pris disparaissent avec l'instance, comme l'inventaire de partie.</li>
 * </ul>
 * Demandes limitées à une tous les {@value #INTERVAL} ticks par joueur, coffre marqué de sa partie, à portée de clic.
 */
public final class ChestLootService implements RunListener {

    static final int INTERVAL = 2;
    /** Marge ajoutée à la portée de clic du joueur (blocs). */
    static final double REACH = 1.5;

    private static final class Entry {
        final int id;
        final GearPiece piece;
        ItemStack stack;

        Entry(int id, GearPiece piece, ItemStack stack) {
            this.id = id;
            this.piece = piece;
            this.stack = stack;
        }
    }

    private static final class Box {
        final BlockPos pos;
        final ChestStyle style;
        final List<Entry> entries = new ArrayList<>();
        int coins;
        int xp;

        Box(BlockPos pos, ChestStyle style) {
            this.pos = pos;
            this.style = style;
        }
    }

    private static final class RunChests {
        final Map<UUID, Map<Long, Box>> boxes = new HashMap<>();
        int nextId = 1;
    }

    private final RunManager runs;
    private final MarkerService markers;
    private final LootService loot;
    private final ChestReveal reveal;
    private final ChestTables tables;
    private final Map<RunInstance, RunChests> byRun = new HashMap<>();
    private final RateLimiter limiter = new RateLimiter(INTERVAL);
    private BiConsumer<ServerPlayer, CustomPacketPayload> out = (player, payload) -> {};

    public ChestLootService(RunManager runs, MarkerService markers, LootService loot, ChestReveal reveal,
                            ChestTables tables) {
        this.tables = tables;
        this.runs = runs;
        this.markers = markers;
        this.loot = loot;
        this.reveal = reveal;
    }

    public void use(BiConsumer<ServerPlayer, CustomPacketPayload> out) {
        this.out = out == null ? (player, payload) -> {} : out;
    }

    // ---------------------------------------------------------------- cycle de vie

    @Override
    public void started(RunInstance run) {
        byRun.put(run, new RunChests());
    }

    @Override
    public void playerLeaving(RunInstance run, ServerPlayer player) {
        RunChests state = byRun.get(run);
        if (state != null) {
            bank(player.server, run, player.getUUID(), state.boxes.remove(player.getUUID()));
        }
    }

    /** Avant {@link LootService#ended} : les pièces non prises comptent dans le butin de la partie. */
    @Override
    public void ended(RunInstance run, RunResult result) {
        RunChests state = byRun.remove(run);
        MinecraftServer server = run.level().map(ServerLevel::getServer).orElse(null);
        if (state == null || server == null) {
            return;
        }
        for (Map.Entry<UUID, Map<Long, Box>> entry : state.boxes.entrySet()) {
            bank(server, run, entry.getKey(), entry.getValue());
        }
    }

    public void forget(UUID player) {
        limiter.forget(player);
    }

    public void clear() {
        byRun.clear();
        limiter.clear();
    }

    /** Parties suivies (diagnostic). */
    public int trackedRuns() {
        return byRun.size();
    }

    /** Joueurs suivis par le limiteur (diagnostic). */
    public int limiterSize() {
        return limiter.size();
    }

    /** Parties disparues sans {@link #ended} (écouteur en échec) : oubliées. */
    public void retainRuns(java.util.function.Predicate<RunInstance> live) {
        byRun.keySet().removeIf(run -> !live.test(run));
    }

    private void bank(MinecraftServer server, RunInstance run, UUID id, Map<Long, Box> boxes) {
        if (boxes == null) {
            return;
        }
        for (Box box : boxes.values()) {
            for (Entry entry : box.entries) {
                if (entry.piece != null && loot.store(server, run, id, entry.piece).isEmpty()) {
                    ArcadiaDungeon.LOGGER.warn("chest event=lost player={} pos={} gear={} (sac plein)", id,
                            box.pos.toShortString(), entry.piece.baseId());
                }
            }
            box.entries.clear();
        }
    }

    // ---------------------------------------------------------------- ouverture

    /**
     * Clic droit d'un joueur sur un bloc : coffre marqué de sa partie (un ancien coffre vanilla est converti sur place),
     * ouvert ou rouvert pour lui.
     *
     * @return vrai si le clic est pris (l'évènement vanilla est alors annulé : pas d'écran de coffre vanilla)
     */
    public boolean onUse(ServerPlayer player, BlockPos pos, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || player.gameMode.getGameModeForPlayer() == GameType.SPECTATOR) {
            return false;
        }
        RunInstance run = runs.runOf(player.getUUID()).orElse(null);
        RunChests state = run == null ? null : byRun.get(run);
        MarkerRuntime runtime = run == null ? null : markers.runtime(run).orElse(null);
        ChestMarker marker = runtime == null ? null : runtime.chestAt(pos);
        if (state == null || marker == null || run.phase() != RunPhase.ACTIVE || !run.hasEntered(player.getUUID())
                || player.level() != run.level().orElse(null)) {
            return false;
        }
        if (player.isSecondaryUseActive() && (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty())) {
            return false;
        }
        ServerLevel level = (ServerLevel) player.level();
        BlockState block = level.getBlockState(pos);
        if (!(block.getBlock() instanceof DungeonChestBlock)) {
            // Coffre vanilla d'une instance d'avant le coffre du mod : converti au premier clic.
            ChestMarker.convert(level, pos, block.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                    ? block.getValue(BlockStateProperties.HORIZONTAL_FACING) : Direction.NORTH);
            ChestStyle style = reveal.styleAt(run, pos);
            BlockState converted = level.getBlockState(pos);
            if (style != null && converted.getBlock() instanceof DungeonChestBlock) {
                level.setBlock(pos, converted.setValue(DungeonChestBlock.STYLE, style.ordinal()), Block.UPDATE_CLIENTS);
            }
        }
        if (!near(player, pos)) {
            return true;
        }
        Box box = state.boxes.computeIfAbsent(player.getUUID(), id -> new HashMap<>()).get(pos.asLong());
        boolean opening = box == null;
        if (opening) {
            box = open(player, run, state, marker, level, pos);
        }
        send(player, box, opening, ChestLootState.NONE);
        return true;
    }

    private Box open(ServerPlayer player, RunInstance run, RunChests state, ChestMarker marker, ServerLevel level,
                     BlockPos pos) {
        UUID id = player.getUUID();
        ChestStyle announced = reveal.styleAt(run, pos);
        ChestStyle style = announced != null ? announced : DungeonChestBlock.style(level.getBlockState(pos));
        Box box = new Box(pos, style);
        state.boxes.get(id).put(pos.asLong(), box);
        if (level.getBlockEntity(pos) instanceof DungeonChestBlockEntity chest) {
            chest.markOpened(id);
        }
        ChestTable table = tables.table(marker.lootTable());
        ChestTable.Context context = new ChestTable.Context(depth(run, marker), style, run.run().players().size());
        ChestTableRoller.Roll rolled = loot.rollChest(player, run, pos, table, context, tables);
        for (GearPiece piece : rolled.pieces()) {
            if (box.entries.size() < ChestLootState.MAX_ENTRIES) {
                box.entries.add(new Entry(state.nextId++, piece, ItemStack.EMPTY));
            }
        }
        List<ItemStack> stacks = table.markerItems() ? new ArrayList<>(marker.rollItems(level, run.run().seed(), player))
                : new ArrayList<>();
        stacks.addAll(stacks(rolled.items()));
        for (ItemStack stack : stacks) {
            if (box.entries.size() < ChestLootState.MAX_ENTRIES) {
                box.entries.add(new Entry(state.nextId++, null, stack));
            }
        }
        long h = mix(run.run().seed() ^ pos.asLong() * 31 ^ id.getMostSignificantBits() ^ id.getLeastSignificantBits());
        box.coins = table.coins(style, h);
        box.xp = table.xp(style);
        if (box.coins > 0) {
            WalletStore.get(player.server).credit(id, box.coins);
        }
        String classId = run.run().player(id).map(RunPlayer::classId).orElse("");
        if (!classId.isEmpty() && box.xp > 0) {
            ProfileStore.get(player.server).update(id, progress -> progress.addXp(classId, box.xp));
        }
        reveal.opened(run, player, pos);
        ArcadiaDungeon.LOGGER.info("chest event=loot player={} pos={} style={} table={} entries={} coins={} xp={}",
                id, pos.toShortString(), style.id(), table.id(), box.entries.size(), box.coins, box.xp);
        return box;
    }

    /** Profondeur de la salle du coffre dans le plan de la partie (0 si inconnue). */
    private static int depth(RunInstance run, ChestMarker marker) {
        int room = marker.placed().room();
        List<PlacedPiece> pieces = run.dungeon().map(dungeon -> dungeon.layout().pieces()).orElse(List.of());
        return room >= 0 && room < pieces.size() ? pieces.get(room).depth() : 0;
    }

    /** Objets tirés par la table : piles pleines au plus ; objet inconnu écarté. */
    private static List<ItemStack> stacks(List<ChestTableRoller.ItemDrop> drops) {
        List<ItemStack> out = new ArrayList<>();
        for (ChestTableRoller.ItemDrop drop : drops) {
            ResourceLocation id = ResourceLocation.tryParse(drop.item());
            Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            if (item == null || item == Items.AIR) {
                ArcadiaDungeon.LOGGER.warn("chest event=unknown_item item={}", drop.item());
                continue;
            }
            int left = drop.count();
            while (left > 0 && out.size() < ChestMarker.MAX_ITEMS) {
                int n = Math.min(left, item.getDefaultMaxStackSize());
                out.add(new ItemStack(item, n));
                left -= n;
            }
        }
        return out;
    }

    private static long mix(long z) {
        z = (z ^ (z >>> 33)) * 0xff51afd7ed558ccdL;
        z = (z ^ (z >>> 33)) * 0xc4ceb9fe1a85ec53L;
        return z ^ (z >>> 33);
    }

    private static boolean near(ServerPlayer player, BlockPos pos) {
        return player.canInteractWithBlock(pos, REACH);
    }

    // ---------------------------------------------------------------- prises

    /** Demande de l'écran de butin. @return vrai si acceptée */
    public boolean onAction(ServerPlayer player, ChestLootAction action) {
        if (!limiter.tryAcquire(player.getUUID(), player.level().getGameTime())) {
            return false;
        }
        RunInstance run = runs.runOf(player.getUUID()).orElse(null);
        RunChests state = run == null ? null : byRun.get(run);
        Map<Long, Box> boxes = state == null ? null : state.boxes.get(player.getUUID());
        Box box = boxes == null ? null : boxes.get(action.pos());
        if (box == null || run.phase() != RunPhase.ACTIVE || !run.hasEntered(player.getUUID())
                || player.level() != run.level().orElse(null)) {
            return false;
        }
        if (action.action() == ChestLootAction.CLOSE) {
            return true;
        }
        if (!near(player, box.pos)) {
            send(player, box, false, ChestLootState.TOO_FAR);
            return false;
        }
        int notice = ChestLootState.NONE;
        if (action.action() == ChestLootAction.TAKE) {
            int index = indexOf(box, action.entry());
            if (index < 0) {
                // Double clic ou objet déjà pris : rien à faire, l'état est renvoyé.
                send(player, box, false, notice);
                return false;
            }
            notice = take(player, run, box, index);
        } else if (action.action() == ChestLootAction.TAKE_ALL) {
            for (int i = 0; i < box.entries.size(); ) {
                int before = box.entries.size();
                int result = take(player, run, box, i);
                if (result != ChestLootState.NONE) {
                    notice = result;
                }
                if (box.entries.size() == before) {
                    i++;
                }
            }
        } else {
            return false;
        }
        send(player, box, false, notice);
        return notice == ChestLootState.NONE;
    }

    private static int indexOf(Box box, int id) {
        for (int i = 0; i < box.entries.size(); i++) {
            if (box.entries.get(i).id == id) {
                return i;
            }
        }
        return -1;
    }

    /** Retire l'objet du coffre puis le range ; remis au coffre (ou son reste) s'il n'y a pas de place. */
    private int take(ServerPlayer player, RunInstance run, Box box, int index) {
        Entry entry = box.entries.remove(index);
        if (entry.piece != null) {
            if (loot.store(player.server, run, player.getUUID(), entry.piece).isPresent()) {
                return ChestLootState.NONE;
            }
            box.entries.add(index, entry);
            return ChestLootState.BAG_FULL;
        }
        ItemStack rest = entry.stack.copy();
        player.getInventory().add(rest);
        player.containerMenu.broadcastChanges();
        if (rest.isEmpty()) {
            return ChestLootState.NONE;
        }
        entry.stack = rest;
        box.entries.add(index, entry);
        return ChestLootState.INVENTORY_FULL;
    }

    private void send(ServerPlayer player, Box box, boolean opening, int notice) {
        List<ChestLootState.Entry> entries = new ArrayList<>(box.entries.size());
        for (Entry entry : box.entries) {
            entries.add(new ChestLootState.Entry(entry.id, entry.piece, entry.piece != null ? ItemStack.EMPTY
                    : entry.stack.copy()));
        }
        out.accept(player, new ChestLootState(box.pos.asLong(), box.style.ordinal(), opening, box.coins, box.xp, notice,
                entries));
    }

    /** Objets encore au coffre pour ce joueur (tests), -1 si jamais ouvert. */
    public int remaining(RunInstance run, UUID player, BlockPos pos) {
        RunChests state = byRun.get(run);
        Map<Long, Box> boxes = state == null ? null : state.boxes.get(player);
        Box box = boxes == null ? null : boxes.get(pos.asLong());
        return box == null ? -1 : box.entries.size();
    }

    /** Numéros des objets encore au coffre pour ce joueur (tests). */
    public List<Integer> entryIds(RunInstance run, UUID player, BlockPos pos) {
        RunChests state = byRun.get(run);
        Map<Long, Box> boxes = state == null ? null : state.boxes.get(player);
        Box box = boxes == null ? null : boxes.get(pos.asLong());
        List<Integer> ids = new ArrayList<>();
        if (box != null) {
            box.entries.forEach(entry -> ids.add(entry.id));
        }
        return ids;
    }
}
