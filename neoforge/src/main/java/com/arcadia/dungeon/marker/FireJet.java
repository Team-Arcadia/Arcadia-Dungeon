package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.core.kit.marker.Facing;
import com.arcadia.dungeon.core.kit.marker.MarkerParams;
import com.arcadia.dungeon.world.InstanceMarkers;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Jet de flammes depuis le bloc du marqueur, sur {@code length} blocs dans sa direction, pendant
 * {@code duration} : brûle et blesse les joueurs touchés.
 */
public final class FireJet extends Trap {

    /** Ticks entre deux bouffées de flammes (particules et dégâts). */
    static final int PULSE = 4;

    private final int duration;
    private final float damage;
    private final AABB jet;
    private final double cx, cy, cz, sx, sy, sz;
    private final int count;
    private int burning;

    FireJet(InstanceMarkers.Placed placed) {
        super(placed, placed.marker().params().ticks("interval_seconds"), 0);
        MarkerParams params = placed.marker().params();
        Facing facing = placed.marker().facing();
        int length = params.integer("length");
        this.duration = params.ticks("duration_seconds");
        this.damage = (float) params.number("damage");
        int x0 = minX + facing.dx(), y0 = minY + facing.dy(), z0 = minZ + facing.dz();
        int x1 = minX + facing.dx() * length, y1 = minY + facing.dy() * length, z1 = minZ + facing.dz() * length;
        this.jet = blocks(Math.min(x0, x1), Math.min(y0, y1), Math.min(z0, z1),
                Math.max(x0, x1), Math.max(y0, y1), Math.max(z0, z1));
        this.cx = (jet.minX + jet.maxX) / 2;
        this.cy = (jet.minY + jet.maxY) / 2;
        this.cz = (jet.minZ + jet.maxZ) / 2;
        this.sx = (jet.maxX - jet.minX) / 4;
        this.sy = (jet.maxY - jet.minY) / 4;
        this.sz = (jet.maxZ - jet.minZ) / 4;
        this.count = 4 * length;
    }

    public boolean isBurning() {
        return burning > 0;
    }

    @Override
    void fire(MarkerContext context) {
        burning = duration;
        context.level().playSound(null, cx, cy, cz, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.8f, 0.9f);
    }

    @Override
    void tick(MarkerContext context) {
        super.tick(context);
        if (burning <= 0) {
            return;
        }
        if (burning-- % PULSE != 0) {
            return;
        }
        ServerLevel level = context.level();
        level.sendParticles(ParticleTypes.FLAME, cx, cy, cz, count, sx, sy, sz, 0.02);
        List<ServerPlayer> players = context.players();
        for (int i = 0; i < players.size(); i++) {
            ServerPlayer player = players.get(i);
            if (counts(player, context) && player.getBoundingBox().intersects(jet)) {
                player.igniteForSeconds(3);
                if (damage > 0) {
                    player.hurt(level.damageSources().inFire(), damage);
                }
            }
        }
    }
}
