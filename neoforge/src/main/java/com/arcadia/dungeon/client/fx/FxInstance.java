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
    }

    boolean active() {
        return handler != null;
    }

    void release() {
        handler = null;
        casterId = null;
        effectId = null;
    }
}
