package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.block.DungeonChestBlock;
import com.arcadia.dungeon.core.gear.ChestStyle;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.kit.PieceKind;
import com.arcadia.dungeon.core.run.RunResult;
import com.arcadia.dungeon.net.SkillFx;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunListener;
import com.arcadia.dungeon.run.RunManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * Allure et ouverture des coffres marqués d'une partie, montrées aux joueurs (le butin, lui, reste tiré par
 * {@link com.arcadia.dungeon.gear.LootService} et par le coffre vanilla, sans changement). Au départ, chaque coffre
 * prend son allure ({@link ChestStyle#choose} : paramètre {@code style} du marqueur, sinon seed, position et profondeur
 * de la salle ; allure boss dans la salle du boss), écrite aussi dans l'état du bloc {@link DungeonChestBlock#STYLE}.
 * Chaque joueur entré reçoit l'état de tous les coffres ; l'état ouvert est propre à chaque joueur (butin personnel) :
 * sa première ouverture lui est envoyée avec l'heure de jeu, et reste ouverte pour lui jusqu'au changement de niveau. Messages {@link SkillFx}
 * {@value #FX} (protocole inchangé) : phase = allure, plus {@value #OPENED} si ouvert ; lacet = orientation du coffre.
 */
public final class ChestReveal implements RunListener {

    public static final String FX = ArcadiaDungeon.MOD_ID + ":dungeon_chest";
    public static final int OPENED = 8;

    private static final class Chest {
        final BlockPos pos;
        final ChestStyle style;
        final float yaw;
        /** Heure de jeu de l'ouverture, par joueur (état ouvert par joueur). */
        final Map<UUID, Long> openedAt = new HashMap<>();

        Chest(BlockPos pos, ChestStyle style, float yaw) {
            this.pos = pos;
            this.style = style;
            this.yaw = yaw;
        }
    }

    private static final class State {
        final List<Chest> chests = new ArrayList<>();
        final Set<UUID> pending = new LinkedHashSet<>();
        boolean built;
    }

    private final RunManager runs;
    private final MarkerService markers;
    private final Map<RunInstance, State> byRun = new HashMap<>();
    private BiConsumer<ServerPlayer, CustomPacketPayload> out = (player, payload) -> {};

    public ChestReveal(RunManager runs, MarkerService markers) {
        this.runs = runs;
        this.markers = markers;
    }

    public void use(BiConsumer<ServerPlayer, CustomPacketPayload> out) {
        this.out = out == null ? (player, payload) -> {} : out;
    }

    @Override
    public void started(RunInstance run) {
        State state = byRun.computeIfAbsent(run, key -> new State());
        build(run, state);
    }

    private void build(RunInstance run, State state) {
        if (state.built) {
            return;
        }
        MarkerRuntime runtime = markers.runtime(run).orElse(null);
        ServerLevel level = run.level().orElse(null);
        if (runtime == null || level == null) {
            return;
        }
        state.built = true;
        List<PlacedPiece> pieces = run.dungeon().map(dungeon -> dungeon.layout().pieces()).orElse(List.of());
        long seed = run.run().seed();
        for (ChestMarker chest : runtime.chests()) {
            int room = chest.placed().room();
            PlacedPiece piece = room >= 0 && room < pieces.size() ? pieces.get(room) : null;
            ChestStyle style = ChestStyle.choose(chest.placed().marker().params().text("style"), seed,
                    chest.pos().asLong(), piece == null ? 0 : piece.depth(),
                    piece != null && piece.definition().kind() == PieceKind.BOSS);
            BlockState block = level.getBlockState(chest.pos());
            if (block.getBlock() instanceof DungeonChestBlock && block.getValue(DungeonChestBlock.STYLE) != style.ordinal()) {
                level.setBlock(chest.pos(), block.setValue(DungeonChestBlock.STYLE, style.ordinal()), Block.UPDATE_CLIENTS);
            }
            float yaw = block.hasProperty(ChestBlock.FACING) ? block.getValue(ChestBlock.FACING).toYRot() : 180F;
            state.chests.add(new Chest(chest.pos(), style, yaw));
        }
    }

    @Override
    public void playerEntered(RunInstance run, ServerPlayer player) {
        byRun.computeIfAbsent(run, key -> new State()).pending.add(player.getUUID());
    }

    @Override
    public void playerRespawned(RunInstance run, ServerPlayer player) {
        playerEntered(run, player);
    }

    @Override
    public void tick(RunInstance run) {
        State state = byRun.get(run);
        if (state == null || state.pending.isEmpty()) {
            return;
        }
        build(run, state);
        if (!state.built) {
            return;
        }
        for (UUID id : state.pending) {
            ServerPlayer player = runs.player(id);
            if (player != null && run.hasEntered(id)) {
                for (Chest chest : state.chests) {
                    out.accept(player, message(chest, id, player.level().getGameTime()));
                }
            }
        }
        state.pending.clear();
    }

    @Override
    public void ended(RunInstance run, RunResult result) {
        byRun.remove(run);
    }

    public void clear() {
        byRun.clear();
    }

    /** Parties suivies (diagnostic). */
    public int trackedRuns() {
        return byRun.size();
    }

    /** Parties disparues sans {@link #ended} (écouteur en échec) : oubliées. */
    public void retainRuns(java.util.function.Predicate<RunInstance> live) {
        byRun.keySet().removeIf(run -> !live.test(run));
    }

    /**
     * Première ouverture d'un coffre marqué par ce joueur (jugée par {@link com.arcadia.dungeon.gear.ChestLootService}) :
     * l'animation lui est envoyée avec l'heure de jeu ; l'état ouvert est le sien seulement.
     *
     * @return vrai si l'ouverture a été annoncée (faux : coffre inconnu ou déjà ouvert par lui)
     */
    public boolean opened(RunInstance run, ServerPlayer player, BlockPos pos) {
        State state = byRun.get(run);
        if (state == null) {
            return false;
        }
        build(run, state);
        Chest chest = find(state, pos);
        if (chest == null || chest.openedAt.containsKey(player.getUUID())) {
            return false;
        }
        long now = player.level().getGameTime();
        chest.openedAt.put(player.getUUID(), now);
        out.accept(player, message(chest, player.getUUID(), now));
        ArcadiaDungeon.LOGGER.info("chest event=opened dungeon={} pos={} style={} player={}", run.definition().id(),
                pos.toShortString(), chest.style.id(), player.getUUID());
        return true;
    }

    private static Chest find(State state, BlockPos pos) {
        for (Chest candidate : state.chests) {
            if (candidate.pos.equals(pos)) {
                return candidate;
            }
        }
        return null;
    }

    /** Allure d'un coffre marqué de la partie (tests), {@code null} si inconnu. */
    public ChestStyle styleAt(RunInstance run, BlockPos pos) {
        State state = byRun.get(run);
        if (state != null) {
            for (Chest chest : state.chests) {
                if (chest.pos.equals(pos)) {
                    return chest.style;
                }
            }
        }
        return null;
    }

    private static SkillFx message(Chest chest, UUID viewer, long time) {
        Long openedAt = chest.openedAt.get(viewer);
        boolean opened = openedAt != null;
        Vec3 at = Vec3.atBottomCenterOf(chest.pos);
        return new SkillFx(FX, chest.style.ordinal() + (opened ? OPENED : 0), at.x, at.y, at.z, chest.yaw,
                chest.pos.asLong(), new UUID(0L, 0L), opened ? openedAt : time);
    }
}
