package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxLayerType;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Aperçu d'un effet en données dans la vue 3D de l'Atelier : le même lecteur que le jeu ({@link DataFx}) et le même
 * lot additif, dessinés avec la caméra de l'Atelier. L'effet est posé très bas sous le monde ({@link #DEPTH}) : ses
 * particules vivent dans la réserve commune sans jamais se montrer dans la scène du jeu, et l'aperçu les dessine
 * autour du mannequin. Éclair et secousse restent dans la vue ({@link #flash()}, {@link #shake()}), le son est joué
 * sans position. Thread client seulement, aucune allocation par image.
 */
public final class FxPreview {

    /** Hauteur où l'aperçu est posé, loin sous toute scène du jeu. */
    public static final double DEPTH = -6000;

    private static final FxDraw DRAW = new FxDraw();
    private static final FxInstance FX = new FxInstance();
    private static final Vector3f LEFT = new Vector3f();
    private static final Vector3f UP = new Vector3f();
    private static final Vector3f EYE = new Vector3f();
    private static final Matrix4f INVERSE = new Matrix4f();
    private static VertexBuffer vbo;
    private static int flashColor;
    private static float flash;
    private static int flashTicks;
    private static float shake;
    /** Décalage de l'effet autour du pied du mannequin (blocs), le temps d'un appel ({@link #at}). */
    private static double offX, offY, offZ;

    /** Contexte d'action de l'aperçu (rayon, portée en blocs ; 0 : inconnu, échelle 1). */
    private static float ctxRadius, ctxRange;
    private static int ctxDuration;

    /** Cible d'aperçu (blocs, origine au pied du mannequin) ; hors service : l'effet part en avant. */
    private static boolean target;
    private static double targetX, targetZ;

    private FxPreview() {}

    /**
     * Pose ou retire la cible d'aperçu, au sol, à {@code (x, z)} blocs du pied du mannequin (bornée à 48 blocs) :
     * les trajectoires tournées vers la cible s'y étirent et, sans portée donnée,
     * les annonces liées à la portée s'allongent jusqu'à elle.
     */
    public static void target(boolean on, double x, double z) {
        target = on && Double.isFinite(x) && Double.isFinite(z);
        targetX = target ? Math.max(-48, Math.min(48, x)) : 0;
        targetZ = target ? Math.max(-48, Math.min(48, z)) : 0;
    }

    public static boolean hasTarget() {
        return target;
    }

    public static double targetX() {
        return targetX;
    }

    public static double targetZ() {
        return targetZ;
    }

    /**
     * Contexte d'action simulé par l'aperçu pour les calques liés au contexte (0 : inconnu). La durée n'est pas
     * simulée : la ligne de temps de l'éditeur reste celle de l'effet.
     */
    public static void context(float radius, float range) {
        context(radius, range, 0);
    }

    /**
     * Même contexte, avec la durée d'action donnée par le jeu (lot FX4 : annonce d'une action composée, étirée
     * jusqu'à son coup comme en jeu ; 0 : aucune).
     */
    public static void context(float radius, float range, int duration) {
        ctxRadius = Float.isFinite(radius) ? Math.max(0, Math.min(64, radius)) : 0;
        ctxRange = Float.isFinite(range) ? Math.max(0, Math.min(64, range)) : 0;
        ctxDuration = Math.max(0, Math.min(com.arcadia.dungeon.core.fx.FxEffectLimits.MAX_TICKS, duration));
    }

    public static float contextRadius() {
        return ctxRadius;
    }

    public static float contextRange() {
        return ctxRange;
    }

    /** Point d'attache des prochains {@link #tick} et {@link #render} (blocs, origine au pied du mannequin). */
    public static void at(double x, double y, double z) {
        offX = x;
        offY = y;
        offZ = z;
    }

    /**
     * Échantillonneur des os posés (aperçu d'Animer) pour les traînées d'os des prochains {@link #render} ;
     * {@code null} : aucun, la traînée suit son calque.
     */
    public static void bones(FxTrails.BoneSampler sampler) {
        FxTrails.sampler = sampler;
    }

    /** Place l'instance d'aperçu sur ce brouillon ; {@code classCode} : teinte du lanceur (0 : blanche). */
    private static void bind(FxLibrary.Compiled compiled, int classCode) {
        FX.handler = DataFx.HANDLER;
        FX.effectId = FxEffectLimits.EFFECT_PREFIX + compiled.id;
        FX.phase = classCode;
        FX.x = offX;
        FX.y = DEPTH + offY;
        FX.z = offZ;
        FX.yaw = 0;
        FX.seed = 0x5EED;
        FX.color = DataFx.casterColor(classCode);
        FX.dx = 0;
        FX.dy = 0;
        FX.dz = 1;
        FX.lod = 1;
        FX.data = compiled;
        FX.ctxRadius = ctxRadius;
        FX.ctxRange = ctxRange;
        FX.ctxDuration = ctxDuration;
        FX.hasTarget = target;
        if (target) {
            // Cible à hauteur de poitrine. Le mannequin et l'effet gardent leur cap (+z) : poignées et courbes de
            // l'éditeur restent justes ; seules les trajectoires « vers la cible » s'y étirent.
            FX.tx = targetX;
            FX.ty = DEPTH + 1.2;
            FX.tz = targetZ;
            if (ctxRange <= 0) {
                double hx = targetX - offX, hz = targetZ - offZ;
                FX.ctxRange = (float) Math.min(64, Math.sqrt(hx * hx + hz * hz));
            }
        }
    }

    /** Un tick de lecture à l'âge {@code age} : particules lancées, effets d'écran et sons de ce tick. */
    public static void tick(FxLibrary.Compiled compiled, int classCode, int age) {
        bind(compiled, classCode);
        DataFx.preview = true;
        try {
            DataFx.HANDLER.tick(FX, age);
        } finally {
            DataFx.preview = false;
        }
    }

    /** Fin de tick de l'aperçu : l'éclair et la secousse retombent. */
    public static void decay() {
        if (flashTicks > 0) {
            flashTicks--;
        } else {
            flash *= 0.7f;
        }
        shake *= 0.75f;
    }

    /** Effet d'écran ou son d'un calque, appelé par {@link DataFx} pendant un tick d'aperçu. */
    static void once(FxLayer layer, int argb, float intensity) {
        switch (layer.type) {
            case FLASH -> {
                flashColor = argb & 0xFFFFFF;
                flash = Math.min(FxEffectLimits.MAX_FLASH, intensity);
                flashTicks = layer.params.ticks();
            }
            case SHAKE -> shake = Math.max(shake, Math.min(FxEffectLimits.MAX_SHAKE, intensity));
            case SOUND -> {
                ResourceLocation id = ResourceLocation.tryParse(layer.params.sound());
                SoundEvent sound = id == null ? null : BuiltInRegistries.SOUND_EVENT.get(id);
                if (sound != null) {
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound,
                            layer.params.pitch(), Math.min(1, layer.params.volume() * Math.min(1, intensity))));
                }
            }
            default -> {
            }
        }
    }

    /** Couleur ARGB du voile d'éclair à poser sur la vue (alpha 0 : rien). */
    public static int flash() {
        int alpha = Math.round(Math.max(0, Math.min(1, flash)) * 200);
        return alpha << 24 | flashColor;
    }

    /** Force de la secousse en cours (0 : aucune). */
    public static float shake() {
        return shake;
    }

    /**
     * Vide les particules et émetteurs de l'aperçu (changement d'effet dans l'atelier) ; ceux du monde, posés bien
     * au-dessus de {@link #DEPTH}, restent en vol.
     */
    public static void clearParticles() {
        FxParticles.clearBelow(DEPTH / 2);
        FxEmitters.clearBelow(DEPTH / 2);
    }

    public static void stop() {
        flash = 0;
        flashTicks = 0;
        shake = 0;
    }

    /**
     * Dessine l'effet à l'âge {@code age} avec une caméra quelconque ({@code view} : monde vers œil, origine au pied
     * du mannequin, unités en blocs). Appelé dans une passe 3D déjà ouverte (profondeur du mannequin gardée).
     *
     * @param particles vrai : les particules de l'aperçu sont dessinées aussi
     */
    public static void render(FxLibrary.Compiled compiled, int classCode, float age, Matrix4f view,
                              Matrix4f projection, float partial, boolean particles) {
        bind(compiled, classCode);
        // Droite et haut de la caméra : première et deuxième rangées de la rotation de la vue.
        LEFT.set(-view.m00(), -view.m10(), -view.m20()).normalize();
        UP.set(view.m01(), view.m11(), view.m21()).normalize();
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX_COLOR);
        DRAW.begin(buffer, FxShaders.available(), 0, DEPTH, 0, LEFT, UP);
        // Œil de la vue (les rubans se tournent vers lui) : translation de l'inverse de la vue.
        view.invert(INVERSE).getTranslation(EYE);
        FxTrails.eye = true;
        FxTrails.eyeX = EYE.x;
        FxTrails.eyeY = EYE.y + DEPTH;
        FxTrails.eyeZ = EYE.z;
        try {
            DataFx.HANDLER.render(FX, age, DRAW);
        } finally {
            FxTrails.eye = false;
        }
        if (particles) {
            FxParticles.render(DRAW, partial, 1);
            FxEmitters.render(DRAW, partial, 1);
        }
        DRAW.end();
        MeshData mesh = buffer.build();
        FxModelPass.flush(view, projection);
        if (mesh != null) {
            if (vbo == null) {
                vbo = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
            }
            FxAtlas.ensureFilter();
            Minecraft minecraft = Minecraft.getInstance();
            long time = minecraft.level == null ? 0 : minecraft.level.getGameTime();
            ShaderInstance shader = FxShaders.bind((float) ((time % 72000L) + partial) / 20f);
            RenderSystem.setShaderTexture(0, FxAtlas.TEXTURE);
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            vbo.bind();
            vbo.upload(mesh);
            vbo.drawWithShader(view, projection, shader);
            VertexBuffer.unbind();
        }
        FxMotifPass.flush(view, projection);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /**
     * Recueil des déformations d'écran des prochains {@link #render} (vue du mode Effets de l'Atelier) : vrai ouvre
     * un lot neuf, faux le ferme. Hors recueil, les calques de déformation ne posent rien.
     */
    public static void captureDistortion(boolean on) {
        if (on) {
            FxDistort.begin();
        } else {
            FxDistort.end();
        }
        FxDistort.hint = on;
    }

    /** Vrai si cette sorte de calque se voit dans la vue (ni son ni effet d'écran). */
    public static boolean drawn(FxLayerType type) {
        return type.kind != FxLayerType.Kind.SCREEN && type.kind != FxLayerType.Kind.AUDIO;
    }
}
