package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.sound.ModSounds;
import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.kit.marker.Facing;
import com.arcadia.dungeon.core.kit.marker.MarkerParams;
import com.arcadia.dungeon.world.InstanceMarkers;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;

import java.util.ArrayList;
import java.util.List;

/** Tire une vraie flèche depuis le bloc du marqueur, dans sa direction. Flèches non ramassables, retirées en fin. */
public final class ArrowTrap extends Trap {

    /** Flèches gardées par piège ; au-delà, la plus ancienne est retirée. */
    static final int MAX_ARROWS = 16;

    private final Facing facing;
    private final float damage;
    private final float speed;
    private final List<Arrow> arrows = new ArrayList<>(MAX_ARROWS);

    ArrowTrap(InstanceMarkers.Placed placed) {
        super(placed, placed.marker().params().ticks("interval_seconds"), 0);
        MarkerParams params = placed.marker().params();
        this.facing = placed.marker().facing();
        this.damage = (float) params.number("damage");
        this.speed = (float) params.number("speed");
    }

    /** Flèches de ce piège encore dans le monde. */
    public int arrowsInWorld() {
        int count = 0;
        for (int i = 0; i < arrows.size(); i++) {
            if (!arrows.get(i).isRemoved()) {
                count++;
            }
        }
        return count;
    }

    @Override
    void fire(MarkerContext context) {
        ServerLevel level = context.level();
        for (int i = arrows.size() - 1; i >= 0; i--) {
            if (arrows.get(i).isRemoved()) {
                arrows.remove(i);
            }
        }
        if (arrows.size() >= MAX_ARROWS) {
            arrows.remove(0).discard();
        }
        double x = centerX() + facing.dx() * 0.7;
        double y = minY + 0.5 + facing.dy() * 0.7;
        double z = centerZ() + facing.dz() * 0.7;
        Arrow arrow = new Arrow(EntityType.ARROW, level);
        arrow.setPos(x, y, z);
        arrow.shoot(facing.dx(), facing.dy(), facing.dz(), speed, 0);
        // Les dégâts d'une flèche valent sa vitesse fois ses dégâts de base.
        arrow.setBaseDamage(damage / speed);
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        if (!level.addFreshEntity(arrow)) {
            arrow.discard();
            ArcadiaDungeon.LOGGER.warn("Marqueur {} : flèche refusée par le niveau", placed.id());
            return;
        }
        arrows.add(arrow);
        level.playSound(null, x, y, z, ModSounds.ARROW_TRAP.get(), SoundSource.BLOCKS, 0.9f, 1.0f);
        level.sendParticles(ParticleTypes.SMOKE, x, y, z, 3, 0.05, 0.05, 0.05, 0.01);
    }

    @Override
    void close(MarkerContext context) {
        for (Arrow arrow : arrows) {
            arrow.discard();
        }
        arrows.clear();
    }
}
