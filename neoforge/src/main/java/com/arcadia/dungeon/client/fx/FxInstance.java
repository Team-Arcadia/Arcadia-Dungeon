package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.net.SkillFx;

import java.util.UUID;

/** Un effet actif ; les cases sont réutilisées par {@link FxEngine}, jamais allouées pendant le rendu. */
public final class FxInstance {

    FxHandler handler;
    public String effectId;
    public int phase;
    public double x;
    public double y;
    public double z;
    public float yaw;
    public long seed;
    public UUID casterId;
    public long startTick;
    /** Couleur choisie par le moteur (classe du lanceur si connue), modifiable par l'effet. */
    public int color = FxColors.WHITE;
    /** Point de départ (lanceur, canon de tourelle), rempli par {@link FxHandler#start} si besoin. */
    public double ox;
    public double oy;
    public double oz;
    /** Drapeaux libres de l'effet (paliers déjà joués...), remis à zéro à chaque nouvel effet. */
    public int flags;
    /** Direction (regard du lanceur), remplie par {@link FxHandler#start} si besoin. */
    public float dx;
    public float dy;
    public float dz = 1;
    /** Niveau de détail : 1 près de la caméra, moins au loin (nombre de particules). */
    public float lod = 1;
    /** Valeur libre de l'effet (ex. âge de disparition d'une tourelle), -1 au départ. */
    public float aux = -1;
    /** Donnée propre à l'effet (effet en données lu par {@link DataFx}), {@code null} au départ. */
    public Object data;
    /** Porteur suivi par un effet lié ({@link FxBinds}), {@code null} : l'effet reste où il est né. */
    public net.minecraft.world.entity.Entity follow;
    /** Point d'attache suivi sur {@link #follow} ({@code feet}, {@code head}, {@code bone:<os>}...). */
    public String followAt;
    /** Cible fournie par le jeu (point de l'événement quand l'effet part d'ailleurs), suivie par les trajectoires. */
    public boolean hasTarget;
    public double tx;
    public double ty;
    public double tz;
    /** Contexte de l'action fourni par le jeu (0 : inconnu) : rayon et portée en blocs, durée en ticks. */
    public float ctxRadius;
    public float ctxRange;
    public int ctxDuration;
    /** Positions passées de l'os suivi par une traînée (x, y, z par tick, anneau), voir {@link FxTrails}. */
    final double[] trailHistory = new double[3 * (com.arcadia.dungeon.core.fx.FxTrail.MAX_LENGTH + 2)];
    int trailHead;
    int trailCount;
    /** Porteur dont l'os est relevé, trouvé au premier relevé. */
    net.minecraft.world.entity.Entity trailOwner;

    void set(SkillFx fx, FxHandler handler) {
        this.handler = handler;
        this.effectId = fx.effectId();
        this.phase = fx.phase();
        this.x = fx.x();
        this.y = fx.y();
        this.z = fx.z();
        this.yaw = fx.yaw();
        this.seed = fx.seed();
        this.casterId = fx.casterId();
        this.startTick = fx.startTick();
        this.color = FxColors.WHITE;
        this.ox = fx.x();
        this.oy = fx.y();
        this.oz = fx.z();
        this.flags = 0;
        this.dx = 0;
        this.dy = 0;
        this.dz = 1;
        this.lod = 1;
        this.aux = -1;
        this.data = null;
        this.follow = null;
        this.followAt = null;
        this.hasTarget = fx.hasTarget();
        this.tx = fx.tx();
        this.ty = fx.ty();
        this.tz = fx.tz();
        this.ctxRadius = fx.radius();
        this.ctxRange = fx.range();
        this.ctxDuration = fx.duration();
        this.trailCount = 0;
        this.trailHead = 0;
        this.trailOwner = null;
    }

    boolean active() {
        return handler != null;
    }

    void release() {
        handler = null;
        casterId = null;
        effectId = null;
        data = null;
        follow = null;
        followAt = null;
        trailOwner = null;
    }

    /** Recale l'effet sur son porteur suivi (perdu ou disparu : l'effet reste où il est). */
    void track(float partial) {
        if (follow == null) {
            return;
        }
        if (follow.isRemoved()) {
            follow = null;
            return;
        }
        FxAnchor.resolve(followAt, follow, x, y, z, partial);
        x = FxAnchor.x;
        y = FxAnchor.y;
        z = FxAnchor.z;
        ox = x;
        oy = y;
        oz = z;
    }
}
