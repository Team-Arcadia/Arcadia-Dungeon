package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.world.InstanceMarkers;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.List;

/** Pointes : blesse les joueurs dont les pieds sont dans la zone, {@code delay} après le déclenchement. */
public final class SpikeTrap extends Trap {

    private final float damage;

    SpikeTrap(InstanceMarkers.Placed placed) {
        super(placed, placed.marker().params().ticks("interval_seconds"), placed.marker().params().ticks("delay_seconds"));
        this.damage = (float) placed.marker().params().number("damage");
    }

    @Override
    void warn(MarkerContext context) {
        context.level().playSound(null, centerX(), minY, centerZ(), SoundEvents.STONE_PRESSURE_PLATE_CLICK_ON,
                SoundSource.BLOCKS, 0.6f, 0.6f);
    }

    @Override
    void fire(MarkerContext context) {
        ServerLevel level = context.level();
        List<ServerPlayer> players = context.players();
        for (int i = 0; i < players.size(); i++) {
            ServerPlayer player = players.get(i);
            if (counts(player, context) && feetIn(player, minX, minY, minZ, maxX, maxY, maxZ)) {
                player.hurt(level.damageSources().stalagmite(), damage);
            }
        }
        int area = (maxX - minX + 1) * (maxZ - minZ + 1);
        level.sendParticles(ParticleTypes.CRIT, centerX(), minY + 0.2, centerZ(), Math.min(40, area * 3),
                (maxX - minX + 1) / 2.5, 0.15, (maxZ - minZ + 1) / 2.5, 0.2);
        level.playSound(null, centerX(), minY, centerZ(), SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.7f, 1.6f);
    }
}
