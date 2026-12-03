package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerParser;
import com.arcadia.dungeon.core.kit.marker.MarkerValidator;
import com.arcadia.dungeon.marker.MarkerContext;
import com.arcadia.dungeon.marker.MarkerRuntime;
import com.arcadia.dungeon.world.InstanceChunks;
import com.arcadia.dungeon.world.InstanceMarkers;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/** Banc d'essai des marqueurs : un carré de 16 x 16, sol de pierre en y 4 (et 1 sous les fosses), air jusqu'en y 12, chunks forcés. */
final class MarkerBench {

    /** Origine des bancs, loin de tout ; un banc par index, 64 blocs d'écart. */
    static final BlockPos BASE = new BlockPos(2_000_000, 100, 2_000_000);

    final ServerLevel level;
    final BlockPos origin;
    final BoundingBox box;
    final List<ServerPlayer> players = new ArrayList<>();
    MarkerContext.WaveSink waves = MarkerContext.WaveSink.NONE;
    MarkerContext.Rooms rooms = MarkerContext.Rooms.NONE;
    boolean preview;
    final AtomicReference<MarkerRuntime> runtime = new AtomicReference<>();

    MarkerBench(GameTestHelper helper, int index) {
        this.level = helper.getLevel();
        this.origin = BASE.offset(64 * index, 0, 0);
        this.box = BoundingBox.fromCorners(origin, origin.offset(15, 15, 15));
        InstanceChunks.force(level, box);
        GameTestHarness.awaitEntities(level, box);
        for (BlockPos pos : BlockPos.betweenClosed(origin, origin.offset(15, 12, 15))) {
            int y = pos.getY() - origin.getY();
            level.setBlock(pos, y == 4 || y == 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
    }

    BlockPos at(int x, int y, int z) {
        return origin.offset(x, y, z);
    }

    BlockState state(int x, int y, int z) {
        return level.getBlockState(at(x, y, z));
    }

    void set(int x, int y, int z, BlockState state) {
        level.setBlock(at(x, y, z), state, 2);
    }

    AABB area() {
        return AABB.of(box);
    }

    MarkerGameTests.Victim player(int x, int y, int z) {
        MarkerGameTests.Victim victim = new MarkerGameTests.Victim(level);
        BlockPos at = at(x, y, z);
        victim.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        players.add(victim);
        return victim;
    }

    MarkerRuntime build(String json) {
        List<Marker> markers = MarkerParser.parse(JsonParser.parseString(json), "banc");
        List<String> problems = MarkerValidator.problems("banc", markers, 16, 16, 16);
        if (!problems.isEmpty()) {
            throw new IllegalStateException(String.join(" ; ", problems));
        }
        BlockPoint offset = new BlockPoint(origin.getX(), origin.getY(), origin.getZ());
        List<InstanceMarkers.Placed> placed = markers.stream()
                .map(marker -> InstanceMarkers.Placed.of(0, marker.translate(offset)))
                .toList();
        MarkerRuntime built = new MarkerRuntime(new MarkerContext(level, players, 42, waves, rooms, preview), placed);
        built.start();
        runtime.set(built);
        return built;
    }

    void release() {
        MarkerRuntime built = runtime.get();
        if (built != null) {
            built.close();
        }
        InstanceChunks.release(level, box);
    }
}
