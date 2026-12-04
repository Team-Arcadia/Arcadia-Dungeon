package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.FxCompose;
import com.arcadia.dungeon.core.fx.FxEffect;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxLayerType;

/**
 * Effets lancés par les calques effet ({@link com.arcadia.dungeon.core.fx.FxSpawn}) : joués en place, dans le
 * tick et le dessin de l'effet qui les porte, sur une instance de travail par niveau (rien n'est alloué, aucune case
 * du moteur n'est prise). L'effet lancé part du point et du cap du calque au moment du lancement, reçoit la cible, le
 * rayon et la portée du porteur (pas sa durée : il garde son rythme). Gardes du client, même si le serveur a vérifié
 * ({@link FxCompose}) : profondeur, chaîne sans cycle, {@value FxCompose#MAX_SPAWNS} lancements par passe au plus,
 * effet inconnu ignoré. Thread client seul.
 */
final class FxSpawns {

    private static final FxInstance[] CHILD = new FxInstance[FxCompose.MAX_DEPTH + 1];
    /** Effets de la chaîne en cours, de la racine au niveau courant. */
    private static final String[] CHAIN = new String[FxCompose.MAX_DEPTH + 1];
    private static int depth;
    /** Lancements visités depuis le début de la passe de la racine. */
    private static int visited;

    static {
        for (int i = 0; i < CHILD.length; i++) {
            CHILD[i] = new FxInstance();
        }
    }

    private FxSpawns() {}

    /** Début d'une passe (tick ou dessin) d'un effet : à la racine, la chaîne et le compteur repartent. */
    static void enter(FxLibrary.Compiled compiled) {
        if (depth == 0) {
            CHAIN[0] = compiled.id;
            visited = 0;
        }
    }

    /** Vrai pendant le jeu d'un effet lancé (les traînées d'os ne relèvent rien sur l'instance de travail). */
    static boolean nested() {
        return depth > 0;
    }

    /**
     * Âge de l'effet lancé par l'exemplaire {@code copy}, en ticks réels ({@code age} : âge réel du porteur,
     * {@code stretch} : son étirement), négatif avant le lancement. En boucle, le dernier lancement du tour compte.
     */
    static float childAge(FxEffect parent, FxLayer layer, int copy, float age, float stretch) {
        float trigger = (layer.startOf(copy) + (layer.spawn.atEnd() ? layer.span() : 0)) * stretch;
        if (!parent.loop()) {
            return age - trigger;
        }
        float period = parent.length() * stretch;
        float a = age % period - trigger;
        return a < 0 && age >= period ? a + period : a;
    }

    /** Tick des effets lancés par ce calque. */
    static void tick(FxInstance fx, FxEffect effect, FxLayer layer, int age, float stretch) {
        for (int k = 0; k < layer.repeat; k++) {
            float a = childAge(effect, layer, k, age, stretch);
            FxInstance child = a < 0 ? null : child(fx, layer, k, a);
            if (child != null) {
                depth++;
                CHAIN[depth] = layer.spawn.fx();
                try {
                    DataFx.HANDLER.tick(child, (int) Math.floor(a));
                } finally {
                    depth--;
                }
            }
        }
    }

    /** Dessin des effets lancés par ce calque. */
    static void render(FxInstance fx, FxEffect effect, FxLayer layer, float age, float stretch, FxDraw draw) {
        for (int k = 0; k < layer.repeat; k++) {
            float a = childAge(effect, layer, k, age, stretch);
            FxInstance child = a < 0 ? null : child(fx, layer, k, a);
            if (child != null) {
                depth++;
                CHAIN[depth] = layer.spawn.fx();
                try {
                    DataFx.HANDLER.render(child, a, draw);
                } finally {
                    depth--;
                }
            }
        }
    }

    /** Instance de travail placée pour cet exemplaire, ou {@code null} (inconnu, cycle, trop profond, fini). */
    private static FxInstance child(FxInstance fx, FxLayer layer, int copy, float age) {
        if (depth >= FxCompose.MAX_DEPTH || visited >= FxCompose.MAX_SPAWNS) {
            return null;
        }
        String id = layer.spawn.fx();
        for (int i = 0; i <= depth; i++) {
            if (id.equals(CHAIN[i])) {
                return null;
            }
        }
        FxLibrary.Compiled compiled = FxLibrary.get(id);
        if (compiled == null || age >= extent(compiled.effect, 1, depth + 1)) {
            return null;
        }
        visited++;
        DataFxDraw.place(fx, layer, layer.spawn.atEnd() ? layer.span() : 0);
        FxInstance c = CHILD[depth + 1];
        c.handler = DataFx.HANDLER;
        c.effectId = null;
        c.data = compiled;
        c.phase = fx.phase;
        c.x = DataFxDraw.px;
        c.y = DataFxDraw.py;
        c.z = DataFxDraw.pz;
        c.ox = c.x;
        c.oy = c.y;
        c.oz = c.z;
        c.yaw = fx.yaw;
        c.dx = DataFxDraw.hx;
        c.dy = 0;
        c.dz = DataFxDraw.hz;
        c.seed = fx.seed * 31 + layer.seed * 977L + copy;
        c.casterId = fx.casterId;
        c.startTick = fx.startTick;
        c.color = fx.color;
        c.lod = fx.lod;
        c.flags = 0;
        c.aux = -1;
        c.follow = null;
        c.followAt = null;
        c.hasTarget = fx.hasTarget;
        c.tx = fx.tx;
        c.ty = fx.ty;
        c.tz = fx.tz;
        c.ctxRadius = fx.ctxRadius;
        c.ctxRange = fx.ctxRange;
        c.ctxDuration = 0;
        c.trailCount = 0;
        c.trailHead = 0;
        c.trailOwner = null;
        return c;
    }

    /**
     * Durée de vie d'un effet en ticks réels, effets lancés compris (un effet sans boucle dure jusqu'à la fin du
     * dernier qu'il lance), à l'étirement {@code stretch}, au niveau {@code level} (au-delà de la profondeur : rien).
     */
    static float extent(FxEffect effect, float stretch, int level) {
        float life = effect.life() * stretch;
        if (effect.loop() || level >= FxCompose.MAX_DEPTH) {
            return life;
        }
        for (int l = 0; l < effect.layers().size(); l++) {
            FxLayer layer = effect.layers().get(l);
            if (layer.type != FxLayerType.EFFECT) {
                continue;
            }
            FxLibrary.Compiled child = FxLibrary.get(layer.spawn.fx());
            if (child != null) {
                float trigger = (layer.startOf(layer.repeat - 1) + (layer.spawn.atEnd() ? layer.span() : 0))
                        * stretch;
                life = Math.max(life, trigger + extent(child.effect, 1, level + 1));
            }
        }
        return life;
    }
}
