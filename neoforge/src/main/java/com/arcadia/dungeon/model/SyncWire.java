package com.arcadia.dungeon.model;

import com.arcadia.dungeon.core.sync.SyncPack;
import net.minecraft.Util;

/**
 * Ce qu'il faut pour envoyer un contenu publié (modèle ou clip) : son empreinte SHA-256, pour le manifeste, et son
 * flux compressé, s'il y gagne. Calculé une seule fois, hors du thread serveur quand c'est possible ({@link #get} par
 * la vérification ou la relecture, {@link #later} sinon) ; un appel venu trop tôt attend ce calcul unique.
 */
public final class SyncWire {

    private final boolean model;
    private final byte[] first;
    private final byte[] second;
    private boolean done;
    private String sha;
    private byte[] packed;

    private SyncWire(boolean model, byte[] first, byte[] second) {
        this.model = model;
        this.first = first;
        this.second = second;
    }

    /** Fil d'un modèle : JSON puis PNG. */
    public static SyncWire model(byte[] json, byte[] png) {
        return new SyncWire(true, json, png);
    }

    /** Fil d'un clip : son JSON. */
    public static SyncWire clip(byte[] json) {
        return new SyncWire(false, json, new byte[0]);
    }

    /** Calcule maintenant (à appeler hors du thread serveur) ; rend ce fil. */
    public synchronized SyncWire get() {
        if (!done) {
            sha = SyncPack.hex(model ? SyncPack.modelSha(first, second) : SyncPack.sha(first));
            packed = model ? SyncPack.pack(first, second) : SyncPack.pack(first);
            done = true;
        }
        return this;
    }

    /** Lance le calcul sur le groupe de threads d'entrées-sorties ; rend ce fil. */
    public SyncWire later() {
        Util.ioPool().execute(this::get);
        return this;
    }

    /** Empreinte en hexadécimal : celle du conteneur pour un modèle, celle du JSON pour un clip. */
    public String sha() {
        return get().sha;
    }

    /** Flux compressé, ou {@code null} si le contenu part tel quel. */
    public byte[] packed() {
        return get().packed;
    }

    /** Octets d'origine. */
    public int size() {
        return first.length + second.length;
    }
}
