package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.world.InstanceMarkers;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.AABB;

/**
 * Fosse : les blocs de la zone (le sol) s'effondrent {@code delay} après qu'un joueur a marché dessus,
 * puis reviennent après {@code restore} si personne n'est dans la zone (0 : jamais). Le kit construit
 * le fond de la fosse sous la zone, dans la pièce.
 */
public final class PitTrap extends Trap {

    /** Attente, en ticks, avant de réessayer de refermer une fosse occupée. */
    static final int RETRY = 10;
    /** Profondeur, en blocs, examinée sous la fosse avant de la refermer. */
    static final int DEPTH = 8;

    private final MovingBlocks blocks;
    private final int restore;
    private final AABB zone;
    private boolean collapsed;
    private int restoreTimer;

    PitTrap(InstanceMarkers.Placed placed) {
        super(placed, 20, placed.marker().params().ticks("delay_seconds"));
        this.blocks = new MovingBlocks(minX, minY, minZ, maxX, maxY, maxZ);
        this.restore = placed.marker().params().ticks("restore_seconds");
        // Au-dessus et au fond de la fosse : on ne referme pas le sol sur un joueur tombé.
        this.zone = blocks(minX, minY - DEPTH, minZ, maxX, maxY + 2, maxZ);
    }

    public boolean isCollapsed() {
        return collapsed;
    }

    @Override
    void start(MarkerContext context) {
        blocks.capture(context.level());
    }

    /** Un joueur se tient sur le sol de la fosse. */
    @Override
    boolean stepped(MarkerContext context) {
        return !collapsed && anyFeetIn(context, minX, maxY + 1, minZ, maxX, maxY + 1, maxZ);
    }

    @Override
    void trigger(MarkerContext context) {
        if (!collapsed) {
            super.trigger(context);
        }
    }

    @Override
    void warn(MarkerContext context) {
        context.level().playSound(null, centerX(), maxY + 1, centerZ(), SoundEvents.GRAVEL_HIT, SoundSource.BLOCKS, 1f, 0.6f);
    }

    @Override
    void fire(MarkerContext context) {
        if (collapsed) {
            return;
        }
        for (int layer = blocks.layers() - 1; layer >= 0; layer--) {
            blocks.remove(context.level(), layer);
        }
        collapsed = true;
        restoreTimer = restore;
        context.level().playSound(null, centerX(), maxY + 1, centerZ(), SoundEvents.GRAVEL_BREAK, SoundSource.BLOCKS, 1f, 0.7f);
    }

    @Override
    void tick(MarkerContext context) {
        super.tick(context);
        if (!collapsed || restore <= 0 || --restoreTimer > 0) {
            return;
        }
        if (anyPlayerTouches(context, zone)) {
            restoreTimer = RETRY;
            return;
        }
        for (int layer = 0; layer < blocks.layers(); layer++) {
            blocks.restore(context.level(), layer);
        }
        collapsed = false;
        cooldown = 20;
    }
}
