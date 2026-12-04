package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.mojang.blaze3d.systems.RenderSystem;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;

/**
 * Cohabitation avec un mod de shaders (Iris, Oculus ; docs/SHADERS.md). Les effets du monde sont dessinés à la fin du
 * rendu du monde, après l'image finale du pack, avec la profondeur de la scène : quand un pack est actif, ils sont
 * légèrement avancés en profondeur ({@link #beginDepthBias}) et les passes d'écran restent permises
 * ({@link #postBlocked}). Lecture par l'API publique du mod de shaders, appelée par réflexion (aucune dépendance) et
 * relue une fois par seconde ; si le mod est là mais que l'API ne répond pas, un pack est supposé actif et les passes
 * d'écran sont coupées par prudence. Thread de rendu seulement.
 */
public final class FxCompat {

    private static final long RECHECK_MS = 1000;
    /** Avance en profondeur sous un pack : pente (pixels) puis pas fixes de la profondeur. */
    private static final float BIAS_FACTOR = -2f;
    private static final float BIAS_UNITS = -64f;
    /** Comparaison : replis sous un pack coupés ({@code -Darcadia_dungeon.fx.noShaderFallback=true}). */
    private static final boolean NO_FALLBACK = Boolean.getBoolean("arcadia_dungeon.fx.noShaderFallback");

    private static boolean probed;
    private static boolean shaderMod;
    private static Object api;
    private static Method inUse;
    private static boolean packActive;
    private static long checkedAt;
    /** Réponse imposée par l'auto-test ({@code null} : la vraie). */
    private static Boolean forced;

    private FxCompat() {}

    /** Vrai si un pack de shaders est (ou peut être) actif. */
    public static boolean shaderPackActive() {
        if (forced != null) {
            return forced;
        }
        if (!probed) {
            probe();
        }
        if (!shaderMod) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (now - checkedAt >= RECHECK_MS) {
            checkedAt = now;
            packActive = ask();
        }
        return packActive;
    }

    /**
     * Vrai si les passes d'écran (lueurs, déformation, images d'impact) doivent rester coupées. Elles tournent après
     * l'image finale du pack (fin du rendu du monde) et ne lisent pas la profondeur : elles restent permises sous un
     * pack reconnu par l'API (vu avec les six packs de docs/SHADERS.md) ; coupées si l'API ne répond pas, si
     * l'auto-test l'impose, ou avec {@code -Darcadia_dungeon.fx.noShaderFallback=true} (rendu d'avant, comparaison).
     */
    public static boolean postBlocked() {
        if (forced != null) {
            return forced;
        }
        return shaderPackActive() && (NO_FALLBACK || inUse == null);
    }

    /**
     * Sous un pack de shaders, la profondeur de la scène est écrite par les programmes du pack (projection décalée
     * d'une image à l'autre par l'anticrénelage temporel, autre précision) : un calque posé à plat sur le sol perd le
     * test de profondeur et disparaît. Les effets sont alors légèrement avancés en profondeur, sans rien déplacer ;
     * sans pack, rien ne change. À appeler autour des lots transparents des effets, profondeur déjà active.
     */
    public static boolean beginDepthBias() {
        if (NO_FALLBACK || !shaderPackActive()) {
            return false;
        }
        RenderSystem.enablePolygonOffset();
        RenderSystem.polygonOffset(BIAS_FACTOR, BIAS_UNITS);
        return true;
    }

    public static void endDepthBias(boolean began) {
        if (began) {
            RenderSystem.polygonOffset(0, 0);
            RenderSystem.disablePolygonOffset();
        }
    }

    /** Auto-test : impose la réponse ({@code null} rend la vraie). */
    public static void force(Boolean active) {
        forced = active;
    }

    private static void probe() {
        probed = true;
        ModList mods = ModList.get();
        shaderMod = mods != null && (mods.isLoaded("iris") || mods.isLoaded("oculus"));
        if (!shaderMod) {
            return;
        }
        try {
            Class<?> type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            api = type.getMethod("getInstance").invoke(null);
            inUse = type.getMethod("isShaderPackInUse");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            api = null;
            inUse = null;
            ArcadiaDungeon.LOGGER.info("Mod de shaders sans API lisible : passes d'écran des effets coupées");
        }
        checkedAt = 0;
    }

    private static boolean ask() {
        if (inUse == null) {
            return true;
        }
        try {
            return Boolean.TRUE.equals(inUse.invoke(api));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            inUse = null;
            return true;
        }
    }
}
