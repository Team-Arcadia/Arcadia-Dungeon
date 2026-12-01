package com.arcadia.dungeon.entity.enemy;

import net.minecraft.util.Mth;

/** Course en ligne droite, partagée par le colosse, le soldat et le régent : touche chaque joueur une fois, s'arrête au mur. */
final class EnemyCharge {
    static final int RUNNING = 0;
    static final int DONE = 1;
    static final int WALL = 2;

    private final EnemyEntity owner;
    private final double speed;
    private float yaw;
    private double length;
    private double travelled;
    private boolean running;
    private float damage;
    private double halfWidth;
    private double knock;
    private int hitMask;

    EnemyCharge(EnemyEntity owner, double speed) {
        this.owner = owner;
        this.speed = speed;
    }

    void aim(float yaw, double length) {
        this.yaw = yaw;
        this.length = length;
    }

    void start(float damage, double halfWidth, double knock) {
        this.running = true;
        this.travelled = 0;
        this.damage = damage;
        this.halfWidth = halfWidth;
        this.knock = knock;
        this.hitMask = 0;
    }

    boolean running() {
        return this.running;
    }

    /** Un tick de course. */
    int step() {
        if (!this.running) {
            return DONE;
        }
        float r = this.yaw * Mth.DEG_TO_RAD;
        double dx = -Mth.sin(r) * this.speed;
        double dz = Mth.cos(r) * this.speed;
        this.owner.setYRot(this.yaw);
        this.owner.yBodyRot = this.yaw;
        this.owner.setDeltaMovement(dx, this.owner.getDeltaMovement().y, dz);
        this.travelled += this.speed;
        var players = this.owner.level().getEntitiesOfClass(net.minecraft.world.entity.player.Player.class,
                this.owner.getBoundingBox().inflate(this.halfWidth * 0.5, 0.2, this.halfWidth * 0.5));
        for (int i = 0; i < players.size(); i++) {
            var player = players.get(i);
            int bit = 1 << (Math.floorMod(player.getId(), 31));
            if ((this.hitMask & bit) == 0 && this.owner.canHit(player)) {
                this.hitMask |= bit;
                this.owner.hurt(player, this.damage, this.knock, dx, dz);
            }
        }
        if (this.owner.horizontalCollision && this.travelled > this.speed * 2) {
            stop();
            return WALL;
        }
        if (this.travelled >= this.length) {
            stop();
            return DONE;
        }
        return RUNNING;
    }

    void stop() {
        if (this.running) {
            this.running = false;
            this.owner.setDeltaMovement(0, this.owner.getDeltaMovement().y, 0);
        }
    }
}
