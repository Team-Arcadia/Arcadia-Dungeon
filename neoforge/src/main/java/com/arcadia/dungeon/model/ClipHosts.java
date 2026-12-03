package com.arcadia.dungeon.model;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Recherche des porteurs d'état d'animation ({@link ClipHost}) autour d'un joueur. */
public final class ClipHosts {

    private ClipHosts() {}

    /**
     * Porteur visé par le regard du joueur : l'entité {@link ClipHost} la plus proche sur le rayon (jamais derrière
     * un bloc), sinon le bloc-entité {@link ClipHost} du bloc visé, sinon {@code null}. Un seul lancer de rayon,
     * dans les chunks déjà chargés autour du joueur.
     *
     * @param reach portée en blocs (bornée à 64)
     */
    public static ClipHost looked(ServerPlayer player, double reach) {
        double range = Math.max(1, Math.min(64, reach));
        ServerLevel level = player.serverLevel();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1F);
        Vec3 end = eye.add(look.scale(range));
        BlockHitResult block = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE,
                player));
        boolean hit = block.getType() == HitResult.Type.BLOCK;
        Vec3 stop = hit ? block.getLocation() : end;
        AABB box = new AABB(eye, stop).inflate(1);
        EntityHitResult entity = ProjectileUtil.getEntityHitResult(level, player, eye, stop, box,
                found -> found instanceof ClipHost && found.isAlive(), 0.1F);
        if (entity != null && entity.getEntity() instanceof ClipHost host) {
            return host;
        }
        if (hit && level.getBlockEntity(block.getBlockPos()) instanceof ClipHost host) {
            return host;
        }
        return null;
    }
}
