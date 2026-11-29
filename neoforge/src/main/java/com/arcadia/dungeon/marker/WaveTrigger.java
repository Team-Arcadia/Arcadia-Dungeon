package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.world.InstanceMarkers;
import net.minecraft.core.BlockPos;

import java.util.List;

/** Vague déclenchée une fois par une trigger_zone, aux mob_spawn liés ou à son propre point. */
public final class WaveTrigger extends Mechanism {

    private final List<BlockPos> points;
    private final String entity;
    private final int count;
    private boolean fired;
    private int spawned;

    WaveTrigger(InstanceMarkers.Placed placed, List<BlockPos> linkedSpawns) {
        super(placed);
        this.points = linkedSpawns.isEmpty() ? List.of(placed.min()) : List.copyOf(linkedSpawns);
        this.entity = placed.marker().params().text("group");
        this.count = placed.marker().params().integer("count");
    }

    public boolean hasFired() {
        return fired;
    }

    public int spawned() {
        return spawned;
    }

    @Override
    void trigger(MarkerContext context) {
        if (fired) {
            return;
        }
        fired = true;
        spawned = context.waves().spawn(placed.room(), entity, points, count);
        if (spawned == 0) {
            ArcadiaDungeon.LOGGER.warn("Marqueur {} : vague sans aucun mob", placed.id());
        }
    }
}
