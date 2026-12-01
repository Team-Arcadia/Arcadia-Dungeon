package com.arcadia.dungeon.client.decor;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.dungeon.Atmosphere;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

/**
 * Ciel et brouillard d'un donjon qui le demande ({@code atmosphere} de ses données) : effets de la dimension des
 * donjons ({@code arcadia_dungeon:dungeon}, identiques à ceux du monde normal tant qu'aucune atmosphère n'est reçue).
 * Ciel {@code peaks} : dôme en dégradé crépusculaire froid (lueur chaude à l'horizon couchant), étoiles discrètes qui
 * scintillent, deux rangs de pics lointains en silhouettes aux sommets enneigés, mer de nuages en rouleaux étagés loin
 * en contrebas qui dérive lentement. Brouillard : couleur et distances des données, plus dense et plus froid à mesure
 * que le joueur monte dans l'instance ({@code altitude_fog}). Maillage refait à chaque image dans le tesselateur commun
 * (environ 1 800 quads, rien d'alloué).
 */
final class PeaksSky extends DimensionSpecialEffects.OverworldEffects {

    /** Hauteur (blocs au-dessus de l'origine de l'instance) où l'altitude atteint 1. */
    static final double ALTITUDE_SPAN = 160;
    private static final float R = 100;
    private static final float DEG = (float) (Math.PI / 180);
    private static final float[] BANDS = {-90, -30, -12, -6, -3, 0, 2, 5, 10, 18, 30, 50, 70, 90};
    private static final int LON = 48;
    private static final int STARS = 260;
    private static final int RIDGE = 360;
    private static final int CLOUD_LAYERS = 6;
    /** Azimut du couchant (radians) : la lueur chaude de l'horizon. */
    private static final float SUN = (float) Math.PI * 1.15f;

    private static float fogR = 1;
    private static float fogG = 1;
    private static float fogB = 1;

    PeaksSky() {
        super();
    }

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterDimensionSpecialEffectsEvent event) ->
                event.register(ArcadiaDungeon.id("dungeon"), new PeaksSky()));
        NeoForge.EVENT_BUS.addListener(PeaksSky::fogColor);
        NeoForge.EVENT_BUS.addListener(PeaksSky::fog);
    }

    static boolean skyOn() {
        return Atmosphere.SKY_PEAKS.equals(DecorClient.atmosphere.sky());
    }

    // ---------------------------------------------------------------- brouillard

    /** Couleur du brouillard (ARGB) à l'altitude donnée. */
    static int fogAt(float alt) {
        Atmosphere a = DecorClient.atmosphere;
        int base = a.fogColor();
        return a.altitudeFog() ? mix(base, 0xB4C4DA, alt * 0.4f) : base;
    }

    private static void fogColor(ViewportEvent.ComputeFogColor event) {
        Atmosphere a = DecorClient.atmosphere;
        if (a.isNone()) {
            return;
        }
        int c = fogAt(DecorClient.altitude(event.getCamera().getPosition().y));
        fogR = (c >> 16 & 255) / 255f;
        fogG = (c >> 8 & 255) / 255f;
        fogB = (c & 255) / 255f;
        event.setRed(fogR);
        event.setGreen(fogG);
        event.setBlue(fogB);
    }

    private static void fog(ViewportEvent.RenderFog event) {
        Atmosphere a = DecorClient.atmosphere;
        if (a.isNone() || event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) {
            return;
        }
        float alt = a.altitudeFog() ? DecorClient.altitude(event.getCamera().getPosition().y) : 0;
        float far = (float) a.fogEnd() * (1 - 0.45f * alt);
        float near = (float) a.fogStart() * (1 - 0.6f * alt);
        far = Math.min(far, event.getFarPlaneDistance());
        event.setNearPlaneDistance(Math.min(near, far * 0.8f));
        event.setFarPlaneDistance(far);
        event.setCanceled(true);
    }

    // ---------------------------------------------------------------- effets de la dimension

    @Override
    public boolean renderClouds(ClientLevel level, int ticks, float partialTick, com.mojang.blaze3d.vertex.PoseStack pose,
                                double camX, double camY, double camZ, Matrix4f modelView, Matrix4f projection) {
        return skyOn();
    }

    @Override
    public boolean renderSnowAndRain(ClientLevel level, int ticks, float partialTick,
                                     net.minecraft.client.renderer.LightTexture light, double camX, double camY,
                                     double camZ) {
        return skyOn();
    }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f modelView, Camera camera,
                             Matrix4f projection, boolean isFoggy, Runnable setupFog) {
        if (!skyOn()) {
            return false;
        }
        float time = ticks + partialTick;
        Atmosphere a = DecorClient.atmosphere;
        float alt = DecorClient.altitude(camera.getPosition().y);
        int fog = fogAt(alt);
        int top = a.skyTop();
        int horizon = a.skyHorizon();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.disableBlend();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        dome(b, modelView, top, horizon, fog);
        peaks(b, modelView, top, horizon, fog);
        clouds(b, modelView, horizon, fog, time);
        draw(b);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        stars(b, modelView, time);
        glow(b, modelView, horizon);
        draw(b);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        return true;
    }

    private static void draw(BufferBuilder b) {
        MeshData mesh = b.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    // ---------------------------------------------------------------- dôme

    private static float warm(float lon) {
        float c = (float) Math.cos(lon - SUN);
        return c > 0 ? c * c * c : 0;
    }

    private static int skyColor(float elev, float lon, int top, int horizon, int fog) {
        float w = warm(lon);
        int edge = mix(mix(fog, top, 0.35f), horizon, 0.2f + 0.75f * w);
        if (elev >= 0) {
            float t = (float) Math.pow(elev / 90f, 0.5);
            t = t * t * (3 - 2 * t);
            return mix(edge, top, t);
        }
        return mix(edge, mix(fog, 0x000000, 0.55f), Math.min(1, -elev / 30f));
    }

    private static void dome(BufferBuilder b, Matrix4f m, int top, int horizon, int fog) {
        for (int band = 0; band < BANDS.length - 1; band++) {
            float e0 = BANDS[band];
            float e1 = BANDS[band + 1];
            for (int k = 0; k < LON; k++) {
                float l0 = (float) (2 * Math.PI * k / LON);
                float l1 = (float) (2 * Math.PI * (k + 1) / LON);
                vertex(b, m, e0, l0, R, skyColor(e0, l0, top, horizon, fog));
                vertex(b, m, e1, l0, R, skyColor(e1, l0, top, horizon, fog));
                vertex(b, m, e1, l1, R, skyColor(e1, l1, top, horizon, fog));
                vertex(b, m, e0, l1, R, skyColor(e0, l1, top, horizon, fog));
            }
        }
    }

    // ---------------------------------------------------------------- pics lointains

    /** Profil d'un rang de pics (degrés d'élévation du sommet) : arêtes vives, quelques grands sommets. */
    private static float ridge(float lon, int layer) {
        float s = layer * 2.1f;
        // dents de scie à plusieurs échelles : arêtes vives, aiguilles, quelques grands sommets
        float r = 0.45f * tri(lon * 2.6f / (float) Math.PI + s) + 0.3f * tri(lon * 7.3f / (float) Math.PI + 0.3f + s)
                + 0.17f * tri(lon * 17.1f / (float) Math.PI + 0.7f + s) + 0.08f * tri(lon * 41f / (float) Math.PI + s);
        float big = (float) Math.pow(tri(lon * 1.5f / (float) Math.PI + 0.2f + s * 0.7f), 5);
        float h = (float) Math.pow(r, 1.8) * (layer == 0 ? 9 : 6) + big * (layer == 0 ? 8 : 15);
        return -2.5f + h + (layer == 0 ? 0.6f : -1.2f);
    }

    /** Onde en triangle (0 à 1, pointe à 1) : arêtes droites. */
    private static float tri(float x) {
        float f = x - (float) Math.floor(x);
        return 1 - 2 * Math.abs(f - 0.5f);
    }

    private static void peaks(BufferBuilder b, Matrix4f m, int top, int horizon, int fog) {
        for (int layer = 0; layer < 2; layer++) {
            float dist = layer == 0 ? R * 0.98f : R * 0.95f;
            int body = layer == 0 ? mix(mix(fog, top, 0.55f), 0x0, 0.15f) : mix(top, 0x05070C, 0.45f);
            int snow = layer == 0 ? mix(fog, 0xDDE4F0, 0.45f) : mix(0xC8D2E2, top, 0.25f);
            for (int k = 0; k < RIDGE; k++) {
                float l0 = (float) (2 * Math.PI * k / RIDGE);
                float l1 = (float) (2 * Math.PI * (k + 1) / RIDGE);
                float h0 = ridge(l0, layer);
                float h1 = ridge(l1, layer);
                // flanc éclairé côté couchant
                int lit0 = mix(body, horizon, 0.28f * warm(l0));
                int lit1 = mix(body, horizon, 0.28f * warm(l1));
                float c0 = h0 - Math.max(0.6f, (h0 + 2.5f) * 0.14f);
                float c1 = h1 - Math.max(0.6f, (h1 + 2.5f) * 0.14f);
                vertex(b, m, -8, l0, dist, body);
                vertex(b, m, c0, l0, dist, lit0);
                vertex(b, m, c1, l1, dist, lit1);
                vertex(b, m, -8, l1, dist, body);
                int s0 = h0 > 4 ? snow : lit0;
                int s1 = h1 > 4 ? snow : lit1;
                vertex(b, m, c0, l0, dist, lit0);
                vertex(b, m, h0, l0, dist, s0);
                vertex(b, m, h1, l1, dist, s1);
                vertex(b, m, c1, l1, dist, lit1);
            }
        }
    }

    // ---------------------------------------------------------------- mer de nuages

    private static void clouds(BufferBuilder b, Matrix4f m, int horizon, int fog, float time) {
        int light = mix(0x95A2BA, fog, 0.4f);
        int shadow = mix(0x343C50, fog, 0.3f);
        int seg = 192;
        for (int j = 0; j < CLOUD_LAYERS; j++) {
            float base = -1.6f - j * 2.6f - j * j * 0.45f;
            float drift = time * 0.00012f * (j + 1);
            float freq = 5 + j * 3;
            float dist = R * (0.93f - j * 0.02f);
            float depth = 5 + j * 4 + (j == CLOUD_LAYERS - 1 ? 60 : 0);
            for (int k = 0; k < seg; k++) {
                float l0 = (float) (2 * Math.PI * k / seg);
                float l1 = (float) (2 * Math.PI * (k + 1) / seg);
                float t0 = base + roll(l0, j, freq, drift);
                float t1 = base + roll(l1, j, freq, drift);
                int top0 = mix(light, horizon, 0.45f * warm(l0) * (1 - j * 0.12f));
                int top1 = mix(light, horizon, 0.45f * warm(l1) * (1 - j * 0.12f));
                int belly = mix(shadow, light, 0.6f);
                vertex(b, m, Math.max(-90, t0 - depth), l0, dist, shadow);
                vertex(b, m, t0 - 1.4f, l0, dist, belly);
                vertex(b, m, t1 - 1.4f, l1, dist, belly);
                vertex(b, m, Math.max(-90, t1 - depth), l1, dist, shadow);
                // crête éclairée des rouleaux
                vertex(b, m, t0 - 1.4f, l0, dist, belly);
                vertex(b, m, t0, l0, dist, top0);
                vertex(b, m, t1, l1, dist, top1);
                vertex(b, m, t1 - 1.4f, l1, dist, belly);
            }
        }
    }

    /** Bosses des rouleaux de nuages (degrés), qui dérivent lentement. */
    private static float roll(float lon, int j, float freq, float drift) {
        float a = 0.5f + 0.5f * (float) Math.sin(lon * freq + j * 1.7f + drift);
        float c = 0.5f + 0.5f * (float) Math.sin(lon * freq * 2.7f + j * 0.6f - drift * 1.4f);
        return (float) Math.pow(a, 0.6) * (0.8f + j * 0.3f) + c * 0.25f;
    }

    // ---------------------------------------------------------------- étoiles et lueur

    private static void stars(BufferBuilder b, Matrix4f m, float time) {
        for (int k = 0; k < STARS; k++) {
            float elev = 14 + 74 * DecorGlow.hash(k * 3 + 11);
            float lon = (float) (2 * Math.PI * DecorGlow.hash(k * 3 + 12));
            float size = 0.12f + 0.22f * DecorGlow.hash(k * 3 + 13);
            float twinkle = 0.65f + 0.35f * (float) Math.sin(time * (0.05f + 0.08f * DecorGlow.hash(k)) + k);
            float fade = Math.min(1, (elev - 14) / 30f) * twinkle;
            int a = (int) (200 * fade);
            int c = a << 24 | 0xDCE6FF;
            vertex(b, m, elev - size, lon - size * DEG / cos(elev), R, c);
            vertex(b, m, elev + size, lon - size * DEG / cos(elev), R, c);
            vertex(b, m, elev + size, lon + size * DEG / cos(elev), R, c);
            vertex(b, m, elev - size, lon + size * DEG / cos(elev), R, c);
        }
    }

    private static float cos(float deg) {
        return Math.max(0.2f, (float) Math.cos(deg * DEG));
    }

    /** Lueur chaude du couchant, derrière les pics (éventail de quads à bord transparent). */
    private static void glow(BufferBuilder b, Matrix4f m, int horizon) {
        int seg = 24;
        float span = 0.9f;
        for (int k = 0; k < seg; k++) {
            float l0 = SUN - span + 2 * span * k / seg;
            float l1 = SUN - span + 2 * span * (k + 1) / seg;
            float w0 = (float) Math.cos((l0 - SUN) / span * Math.PI / 2);
            float w1 = (float) Math.cos((l1 - SUN) / span * Math.PI / 2);
            int c0 = (int) (110 * w0 * w0) << 24 | horizon & 0xFFFFFF;
            int c1 = (int) (110 * w1 * w1) << 24 | horizon & 0xFFFFFF;
            int z = horizon & 0xFFFFFF;
            vertex(b, m, -3, l0, R * 0.99f, c0);
            vertex(b, m, 16, l0, R * 0.99f, z);
            vertex(b, m, 16, l1, R * 0.99f, z);
            vertex(b, m, -3, l1, R * 0.99f, c1);
        }
    }

    // ---------------------------------------------------------------- aides

    private static void vertex(BufferBuilder b, Matrix4f m, float elevDeg, float lon, float r, int argb) {
        float e = elevDeg * DEG;
        float ce = (float) Math.cos(e);
        b.addVertex(m, ce * (float) Math.cos(lon) * r, (float) Math.sin(e) * r, ce * (float) Math.sin(lon) * r)
                .setColor(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24);
    }

    /** Mélange de deux couleurs RGB, résultat opaque (alpha 255). */
    static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }
}
