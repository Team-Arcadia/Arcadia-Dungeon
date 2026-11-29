package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.combat.MobSpawner;
import com.arcadia.dungeon.core.kit.marker.MarkerParams;
import com.arcadia.dungeon.world.InstanceMarkers;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Point de repos : à chaque battement, soigne les joueurs à portée ; en zone sûre, repousse les mobs
 * de partie qui s'en approchent.
 */
public final class RestPoint extends Mechanism {

    private final double radius;
    private final float heal;
    private final int interval;
    private final boolean safe;
    private final AABB area;
    private final double x, y, z;
    private int timer;

    RestPoint(InstanceMarkers.Placed placed) {
        super(placed);
        MarkerParams params = placed.marker().params();
        this.radius = params.number("radius");
        this.heal = (float) params.number("heal");
        this.interval = Math.max(1, params.ticks("interval_seconds"));
        this.safe = params.bool("safe");
        this.x = minX + 0.5;
        this.y = minY;
        this.z = minZ + 0.5;
        this.area = new AABB(x - radius, y - 2, z - radius, x + radius, y + 3, z + radius);
        this.timer = interval;
    }

    @Override
    void tick(MarkerContext context) {
        if (--timer > 0) {
            return;
        }
        timer = interval;
        ServerLevel level = context.level();
        List<ServerPlayer> players = context.players();
        boolean healed = false;
        for (int i = 0; i < players.size(); i++) {
            ServerPlayer player = players.get(i);
            if (counts(player, context) && player.distanceToSqr(x, y, z) <= radius * radius
                    && heal > 0 && player.getHealth() < player.getMaxHealth()) {
                player.heal(heal);
                player.displayClientMessage(Component.translatable("arcadia_dungeon.marker.rest"), true);
                healed = true;
            }
        }
        if (healed) {
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, x, y + 0.5, z, 6, radius / 3, 0.3, radius / 3, 0);
        }
        if (safe) {
            // Une recherche par battement (secondes), jamais à chaque tick.
            for (Mob mob : level.getEntitiesOfClass(Mob.class, area, mob -> MobSpawner.tokenOf(mob) != null)) {
                if (mob.distanceToSqr(x, y, z) <= radius * radius) {
                    mob.knockback(1.2, x - mob.getX(), z - mob.getZ());
                    mob.hurtMarked = true;
                }
            }
        }
    }
}
