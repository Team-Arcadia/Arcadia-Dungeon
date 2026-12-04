package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.fx.FxCurves;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Post-effets optionnels ({@code shaders/post/fx.json}) : lueurs des effets (le lot d'effets est redessiné dans une
 * cible à part, floutée à deux échelles puis ajoutée), déformation d'écran (ondes de choc et air qui tremble, au plus
 * {@value FxDistort#MAX} sources), impact frames (inversion ou désaturation contrastée sur 2-3 images), désaturation.
 * La chaîne n'est construite qu'à l'entrée en donjon ou au premier besoin et ne tourne que si quelque chose l'exige :
 * rien au repos. Coupée par l'option Effets d'écran, sous un mod de shaders dont l'API ne répond pas
 * ({@link FxCompat}), ou si elle ne compile pas ou échoue en tournant : elle reste alors éteinte jusqu'au prochain
 * rechargement des ressources, les
 * effets du monde restent visibles. Aussi jouée sur la vue de l'Atelier ({@link #preview}) pour montrer la
 * déformation, découpée au cadre de la vue.
 */
public final class FxPost {

    private static final float BLOOM = 1.25f;
    /** Part du halo large ajoutée au halo serré. */
    private static final float WIDE = 0.6f;

    private static PostChain chain;
    private static boolean failed;
    private static String failure = "";
    private static boolean warmPending;
    private static int width;
    private static int height;
    /** Sources de déformation passées à la dernière passe (monde ou Atelier). */
    private static int lastSources;
    private static int previewPasses;
    private static int worldPasses;

    // Impact frames, comptées en images rendues.
    private static int impactFrames;
    private static int impactMode;
    private static int impactTint = FxColors.WHITE;
    // Désaturation (ticks restants, force).
    private static float desaturate;
    // Onde de choc des effets codés : une seule à la fois, la plus récente.
    private static double shockX;
    private static double shockY;
    private static double shockZ;
    private static float shockRadius;
    private static float shockStrength;
    private static long shockStart = Long.MIN_VALUE;
    private static int shockTicks;

    private static final Vector4f CLIP = new Vector4f();
    private static final Matrix4f VIEW_PROJ = new Matrix4f();
    private static final Vector3f LEFT = new Vector3f();
    private static final String[][] NAMES = new String[FxDistort.MAX][];
    private static int slots;
    private static float slotU, slotV, slotScale;

    static {
        for (int i = 0; i < FxDistort.MAX; i++) {
            NAMES[i] = new String[] {"DistX" + i, "DistY" + i, "DistR" + i, "DistT" + i, "DistS" + i, "DistH" + i,
                    "DistQ" + i};
        }
    }

    private FxPost() {}

    // ---------------------------------------------------------------- état

    /** Vrai si les post-effets sont voulus et ont une chance de marcher. */
    static boolean usable() {
        return FxConfig.postEffects() && !failed && !FxCompat.postBlocked();
    }

    /** Vrai si la déformation d'écran peut se voir. */
    public static boolean distortionOn() {
        return usable() && FxConfig.distortion() > 0;
    }

    /** Raison de l'état : {@code on}, {@code off_option}, {@code shader_pack}, {@code failed}. */
    public static String state() {
        return failed ? "failed" : !FxConfig.postEffects() ? "off_option" : FxCompat.postBlocked()
                ? "shader_pack" : "on";
    }

    /** État pour le MCP et l'auto-test (hors rendu). */
    public static JsonObject status() {
        JsonObject out = new JsonObject();
        out.addProperty("state", state());
        out.addProperty("distortion", distortionOn() ? FxConfig.distortion() : 0);
        out.addProperty("glow", usable() ? FxConfig.glow() : 0);
        out.addProperty("last_sources", lastSources);
        out.addProperty("preview_passes", previewPasses);
        out.addProperty("world_passes", worldPasses);
        if (failed) {
            out.addProperty("failure", failure);
        }
        return out;
    }

    /** Sources de déformation passées à la dernière passe. */
    public static int lastSources() {
        return lastSources;
    }

    /** Passes jouées sur l'image du monde depuis le lancement. */
    public static int worldPasses() {
        return worldPasses;
    }

    /** Passes jouées sur la vue de l'Atelier depuis le lancement. */
    public static int previewPasses() {
        return previewPasses;
    }

    // ---------------------------------------------------------------- demandes

    /** Impact frame : {@code frames} images (2-3), inversion ou désaturation teintée. Ignorée si flashs réduits. */
    static void impact(int frames, boolean invert, int tint) {
        impactFrames = Math.max(impactFrames, Math.min(frames, 3));
        impactMode = invert ? 0 : 1;
        impactTint = tint;
    }

    static void desaturate(float amount) {
        desaturate = Math.max(desaturate, FxCurves.clamp(amount));
    }

    /** Onde de distorsion autour d'un point du monde, rayon maximal en blocs, durée en ticks. */
    static void shock(double x, double y, double z, float radius, int ticks, float strength, long gameTime) {
        shockX = x;
        shockY = y;
        shockZ = z;
        shockRadius = radius;
        shockTicks = Math.max(1, ticks);
        shockStrength = FxCurves.clamp(strength);
        shockStart = gameTime;
    }

    static void tick() {
        if (desaturate > 0) {
            desaturate = desaturate < 0.01f ? 0 : desaturate * 0.93f;
        }
    }

    static void clear() {
        impactFrames = 0;
        desaturate = 0;
        shockStart = Long.MIN_VALUE;
    }

    /** Ressources rechargées : la chaîne est refaite au prochain besoin (un échec passé est oublié). */
    static void reload() {
        if (chain != null) {
            chain.close();
        }
        chain = null;
        failed = false;
        failure = "";
        width = height = 0;
    }

    /** Entrée en donjon : construit et fait tourner la chaîne une fois au prochain rendu. */
    static void prewarm() {
        warmPending = true;
    }

    /** Coupe la chaîne jusqu'au prochain rechargement, en le disant une fois dans le journal. */
    private static void fail(String what, Throwable error) {
        failed = true;
        failure = what;
        if (chain != null) {
            try {
                chain.close();
            } catch (RuntimeException ignored) {
                // Déjà en échec : rien de plus à faire.
            }
        }
        chain = null;
        ArcadiaDungeon.LOGGER.warn("Post-effets des effets coupés jusqu'au prochain rechargement ({})", what, error);
    }

    /** Auto-test : rechargement des ressources simulé (la chaîne sera refaite). */
    public static void reloadForTest() {
        reload();
    }

    /** Auto-test : simule l'échec de la passe (coupure propre), {@link #reload} la rend. */
    public static void failForTest() {
        fail("selftest", new IllegalStateException("échec simulé"));
    }

    // ---------------------------------------------------------------- rendu

    private static boolean shockActive(long gameTime, float partial) {
        return shockStart != Long.MIN_VALUE && gameTime + partial - shockStart < shockTicks;
    }

    /** Quelque chose exige la chaîne cette image. */
    static boolean needed(boolean worldFx, long gameTime, float partial) {
        if (!usable()) {
            return false;
        }
        return worldFx || impactFrames > 0 || desaturate > 0 || shockActive(gameTime, partial) || warmPending;
    }

    private static boolean ensure() {
        if (failed) {
            return false;
        }
        Minecraft minecraft = Minecraft.getInstance();
        RenderTarget main = minecraft.getMainRenderTarget();
        try {
            if (chain == null) {
                chain = new PostChain(minecraft.getTextureManager(), minecraft.getResourceManager(), main,
                        ArcadiaDungeon.id("shaders/post/fx.json"));
                width = height = 0;
            }
            if (main.width != width || main.height != height) {
                width = main.width;
                height = main.height;
                chain.resize(width, height);
            }
        } catch (Exception error) {
            fail("build", error);
            return false;
        }
        return true;
    }

    /** Prépare la cible de lumière (profondeur du monde recopiée) ; faux si indisponible. */
    static boolean beginBloomTarget() {
        if (!usable() || FxConfig.glow() <= 0 || !ensure()) {
            return false;
        }
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        RenderTarget fx = chain.getTempTarget("fx");
        if (fx == null) {
            return false;
        }
        fx.setClearColor(0, 0, 0, 0);
        fx.clear(Minecraft.ON_OSX);
        fx.copyDepthFrom(main);
        fx.bindWrite(false);
        return true;
    }

    static void endBloomTarget() {
        Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
    }

    /**
     * Fait tourner la chaîne sur l'image du monde. {@code bloom} vrai si la cible de lumière a été remplie cette
     * image. Matrices de la vue et de la projection du monde, pour placer les déformations à l'écran.
     */
    static void process(boolean bloom, Matrix4f view, Matrix4f projection, Vector3f cameraLeft, double camX,
                        double camY, double camZ, long gameTime, float partial) {
        if (!ensure()) {
            return;
        }
        if (warmPending && !bloom) {
            RenderTarget fx = chain.getTempTarget("fx");
            if (fx != null) {
                fx.setClearColor(0, 0, 0, 0);
                fx.clear(Minecraft.ON_OSX);
            }
        }
        warmPending = false;
        boolean flashes = !FxConfig.reducedFlashes();
        chain.setUniform("BloomStrength", bloom ? BLOOM * FxConfig.glow() : 0);
        chain.setUniform("BloomWide", WIDE);
        float impact = flashes && impactFrames > 0 ? 1 : 0;
        chain.setUniform("ImpactAmount", impact);
        chain.setUniform("ImpactMode", impactMode);
        chain.setUniform("ImpactR", (impactTint >> 16 & 0xFF) / 255f);
        chain.setUniform("ImpactG", (impactTint >> 8 & 0xFF) / 255f);
        chain.setUniform("ImpactB", (impactTint & 0xFF) / 255f);
        chain.setUniform("Desaturate", desaturate);
        chain.setUniform("Aberration", impact > 0 ? 1.5f : desaturate * 0.8f);
        clip(0, 0, 1, 1);
        VIEW_PROJ.set(projection).mul(view);
        slots = 0;
        float scale = FxConfig.distortion();
        if (scale > 0) {
            if (shockActive(gameTime, partial)) {
                float t = FxCurves.clamp((gameTime + partial - shockStart) / shockTicks);
                float radius = shockRadius * FxCurves.easeOutCubic(t) + 0.2f;
                // Bande à 35 % du rayon : l'onde des effets codés garde son allure d'avant.
                slot((float) (shockX - camX), (float) (shockY - camY), (float) (shockZ - camZ), cameraLeft, radius,
                        -0.35f, shockStrength * (1 - t) * scale, false, false);
            }
            sources(cameraLeft, scale);
        }
        upload(gameTime, partial);
        if (impactFrames > 0) {
            impactFrames--;
        }
        worldPasses++;
        run(partial);
    }

    /**
     * Passe de l'Atelier, après la passe 3D de la vue : déformations de l'aperçu recueillies par {@link FxDistort}
     * pendant cette image, projetées avec la caméra de la vue ({@code view}, {@code projection} : écran entier),
     * découpées au cadre {@code x, y, w, h} (coordonnées d'interface sur un écran {@code screenW x screenH}). Rien
     * si aucune source ou si la déformation est coupée. Ni lueur, ni impact, ni désaturation.
     */
    public static void preview(Matrix4f view, Matrix4f projection, int x, int y, int w, int h, int screenW,
                               int screenH) {
        if (FxDistort.count == 0 || !distortionOn() || screenW <= 0 || screenH <= 0 || !ensure()) {
            return;
        }
        chain.setUniform("BloomStrength", 0);
        chain.setUniform("ImpactAmount", 0);
        chain.setUniform("Desaturate", 0);
        chain.setUniform("Aberration", 0);
        // Origine des uv en bas à gauche.
        clip((float) x / screenW, 1 - (float) (y + h) / screenH, (float) (x + w) / screenW, 1 - (float) y / screenH);
        VIEW_PROJ.set(projection).mul(view);
        LEFT.set(-view.m00(), -view.m10(), -view.m20()).normalize();
        slots = 0;
        sources(LEFT, FxConfig.distortion());
        if (slots == 0) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        long time = minecraft.level == null ? 0 : minecraft.level.getGameTime();
        upload(time, 0);
        previewPasses++;
        run(0);
    }

    private static void clip(float x0, float y0, float x1, float y1) {
        chain.setUniform("ClipX0", x0);
        chain.setUniform("ClipY0", y0);
        chain.setUniform("ClipX1", x1);
        chain.setUniform("ClipY1", y1);
    }

    private static void sources(Vector3f left, float scale) {
        for (int i = 0; i < FxDistort.count && slots < FxDistort.MAX; i++) {
            slot(FxDistort.X[i], FxDistort.Y[i], FxDistort.Z[i], left, FxDistort.RADIUS[i], FxDistort.WIDTH[i],
                    FxDistort.STRENGTH[i] * scale, FxDistort.HEAT[i], FxDistort.GROUND[i]);
        }
    }

    /**
     * Projette une source (centre relatif à la caméra, rayon et épaisseur en blocs ; épaisseur négative : part du
     * rayon) et la pose dans le prochain jeu d'uniformes. Derrière la caméra ou hors de l'écran : ignorée.
     * {@code ground} : onde couchée au sol, aplatie à l'écran comme le sol vu en biais.
     */
    private static void slot(float cx, float cy, float cz, Vector3f left, float radius, float thickness,
                             float strength, boolean heat, boolean ground) {
        if (strength <= 0.001f || !project(cx, cy, cz)) {
            return;
        }
        float u = slotU;
        float v = slotV;
        float unit = Math.max(1, radius);
        if (!project(cx + left.x * unit, cy + left.y * unit, cz + left.z * unit)) {
            return;
        }
        float aspect = height <= 0 ? 1 : (float) width / height;
        float du = (slotU - u) * aspect;
        float dv = slotV - v;
        float perBlock = (float) Math.sqrt(du * du + dv * dv) / unit;
        float r = Math.min(2, radius * perBlock);
        float t = thickness < 0 ? r * -thickness : Math.min(1, thickness * perBlock);
        float squash = 1;
        float fx = left.z;
        float fz = -left.x;
        float flat = (float) Math.sqrt(fx * fx + fz * fz);
        if (ground && flat > 0.05f && project(cx + fx / flat * unit, cy, cz + fz / flat * unit)) {
            // Axe du sol qui fuit vers l'horizon : son raccourci à l'écran donne l'aplatissement de l'onde.
            float du2 = (slotU - u) * aspect;
            float dv2 = slotV - v;
            squash = Math.max(0.12f, Math.min(1, (float) Math.sqrt(du2 * du2 + dv2 * dv2) / unit / perBlock));
        }
        // Hors de l'écran de plus que son rayon : rien à déformer.
        if (u < -r - t || u > 1 + r + t || v < -r - t || v > 1 + r + t || r < 0.002f) {
            return;
        }
        String[] n = NAMES[slots++];
        chain.setUniform(n[0], u);
        chain.setUniform(n[1], v);
        chain.setUniform(n[2], r);
        chain.setUniform(n[3], t);
        chain.setUniform(n[4], Math.min(1, strength));
        chain.setUniform(n[5], heat ? 1 : 0);
        chain.setUniform(n[6], squash);
    }

    /** Point relatif à la caméra vers l'écran (uv, origine en bas à gauche) ; faux derrière la caméra. */
    private static boolean project(float x, float y, float z) {
        CLIP.set(x, y, z, 1).mul(VIEW_PROJ);
        if (CLIP.w <= 0.05f) {
            return false;
        }
        slotU = CLIP.x / CLIP.w * 0.5f + 0.5f;
        slotV = CLIP.y / CLIP.w * 0.5f + 0.5f;
        return Float.isFinite(slotU) && Float.isFinite(slotV);
    }

    /** Jeux d'uniformes non remplis éteints, temps et format. */
    private static void upload(long gameTime, float partial) {
        lastSources = slots;
        for (int i = slots; i < FxDistort.MAX; i++) {
            chain.setUniform(NAMES[i][4], 0);
        }
        chain.setUniform("FxTime", (float) ((gameTime % 72000L) + partial) / 20f);
        chain.setUniform("Aspect", height <= 0 ? 1 : (float) width / height);
    }

    private static void run(float partial) {
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.resetTextureMatrix();
        try {
            chain.process(partial);
        } catch (RuntimeException error) {
            fail("process", error);
        } finally {
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
        }
    }
}
