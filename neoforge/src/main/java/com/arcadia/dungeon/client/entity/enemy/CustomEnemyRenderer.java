package com.arcadia.dungeon.client.entity.enemy;

import com.arcadia.dungeon.client.anim.ClipClock;
import com.arcadia.dungeon.client.anim.ClipEvents;
import com.arcadia.dungeon.client.anim.ClipLibrary;
import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.CompiledClip;
import com.arcadia.dungeon.entity.enemy.CustomEnemyEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/**
 * Rendu de l'ennemi générique ({@code custom_enemy}) : aucune géométrie ni pose Java. Il cuit le modèle porté
 * ({@link ModelLibrary#bakeStandalone}) et ne joue que des clips en données : état forcé (clip de phase, intro),
 * mort, attaque (état synchronisé {@code MOVE_CLIP}, puis {@code attackN}), touché, marche, repos. Sans clip : pose de
 * repos et léger balancement de la racine. L'échelle vient de l'attribut vanilla {@code SCALE}. Client seulement.
 */
public final class CustomEnemyRenderer extends MobRenderer<CustomEnemyEntity, CustomEnemyRenderer.Body> {

    private static final Body EMPTY = new Body(null);
    /** Modèles cuits par identifiant, recuits quand leur compteur change. */
    private final Map<String, Body> bodies = new HashMap<>();

    public CustomEnemyRenderer(EntityRendererProvider.Context context) {
        super(context, EMPTY, 0.6F);
        addLayer(new GlowLayer(this));
    }

    private Body body(String id) {
        if (id.isEmpty()) {
            return EMPTY;
        }
        Body b = this.bodies.get(id);
        int now = ModelLibrary.generation(id);
        if (b == null || b.seen != now) {
            if (this.bodies.size() >= 32) {
                this.bodies.clear();
            }
            ModelLibrary.Baked baked = ModelLibrary.bakeStandalone(id);
            b = baked == null ? new Body(null) : new Body(id, baked);
            b.seen = now;
            this.bodies.put(id, b);
        }
        return b;
    }

    @Override
    public ResourceLocation getTextureLocation(CustomEnemyEntity enemy) {
        return ModelLibrary.texture(enemy.modelId());
    }

    @Override
    protected float getFlipDegrees(CustomEnemyEntity enemy) {
        // Un clip de mort joue la chute ; sans lui, la bascule vanilla.
        return this.model.clips != null && this.model.clips.get(2) != null ? 0 : 90;
    }

    @Override
    public void render(CustomEnemyEntity enemy, float yaw, float partial, PoseStack pose, MultiBufferSource buffers,
                       int light) {
        this.model = body(enemy.modelId());
        if (this.model.root == null) {
            return; // modèle absent chez ce client : rien plutôt qu'un cube manquant
        }
        this.shadowRadius = 0.6F * enemy.getScale();
        this.model.glowPass = false;
        super.render(enemy, yaw, partial, pose, buffers, light);
    }

    /** Modèle en données d'un ennemi générique, animé par ses seuls clips. */
    public static final class Body extends EntityModel<CustomEnemyEntity> {
        final ModelPart root;
        final ModelPart[] parts;
        private final PartPose[] rest;
        private final PartPose rootRest;
        private final boolean[] glow;
        final ClipLibrary.Binding clips;
        int seen;
        boolean glowPass;

        Body(Object none) {
            this.root = null;
            this.parts = new ModelPart[0];
            this.rest = new PartPose[0];
            this.rootRest = null;
            this.glow = new boolean[0];
            this.clips = null;
        }

        Body(String id, ModelLibrary.Baked baked) {
            this.root = baked.root();
            this.parts = baked.parts();
            this.rest = ClipLibrary.rest(baked.parts());
            this.rootRest = baked.root().getInitialPose();
            this.glow = baked.glow();
            this.clips = ClipLibrary.bind(id, baked.names());
        }

        /** État joué à la dernière image (vide : repos balancé). Auto-test. */
        public String lastState = "";

        /** Clip joué à la dernière image ({@code null} : repos balancé). Auto-test. */
        public CompiledClip lastClip() {
            return this.clips == null ? null : this.clips.last;
        }

        @Override
        public void setupAnim(CustomEnemyEntity enemy, float swing, float amount, float age, float headYaw,
                              float headPitch) {
            if (this.root == null) {
                return;
            }
            this.root.loadPose(this.rootRest);
            for (int i = 0; i < this.parts.length; i++) {
                this.parts[i].loadPose(this.rest[i]);
                this.parts[i].xScale = this.parts[i].yScale = this.parts[i].zScale = 1F;
                this.parts[i].visible = true;
            }
            this.clips.last = null;
            this.lastState = "";
            float partial = age - enemy.tickCount;
            // État forcé : clip de phase (roar), intro, mannequin de l'Atelier.
            String forced = enemy.clipState();
            if (!forced.isEmpty()) {
                CompiledClip free = this.clips.state(forced);
                if (free != null) {
                    float since = ClipClock.since(enemy, forced, enemy.clipSeq(), age);
                    float at = free.end == AnimClip.ONCE ? since % (free.length + 20F) : since;
                    if (free.end != AnimClip.ONCE || at <= free.length) {
                        play(enemy, forced, free, at, 1F);
                        return;
                    }
                }
            }
            CompiledClip clip = null;
            String state = "";
            float time = 0;
            float weight = 1;
            int move = enemy.move();
            if (enemy.isDeadOrDying()) {
                clip = this.clips.get(2);
                state = ClipLibrary.DEATH;
                time = enemy.deathTime + partial;
            } else if (move > 0) {
                // Clip de l'attaque synchronisé (attack_<id> ou celui de la définition), puis attackN par rang.
                String named = enemy.moveClip();
                clip = named.isEmpty() ? null : this.clips.state(named);
                state = named;
                if (clip == null) {
                    clip = this.clips.get(ClipLibrary.FIRST_ATTACK + move - 1);
                    state = "attack" + move;
                }
                if (clip != null) {
                    time = AnimClip.retime(enemy.moveAge(partial), enemy.moveWindup(), clip.strike);
                }
            } else if (enemy.hurtTime > 0 && this.clips.get(3) != null) {
                clip = this.clips.get(3);
                state = ClipLibrary.HURT;
                time = enemy.hurtDuration - enemy.hurtTime + partial;
            }
            if (clip == null && move == 0 && !enemy.isDeadOrDying()) {
                if (amount > 0.05F && this.clips.get(1) != null) {
                    clip = this.clips.get(1);
                    state = ClipLibrary.WALK;
                    time = swing * 1.5F;
                    weight = Math.min(1F, amount * 2F);
                } else {
                    clip = this.clips.get(0);
                    state = ClipLibrary.IDLE;
                    time = age;
                }
            }
            if (clip != null && !(clip.end == AnimClip.ONCE && time > clip.length)) {
                play(enemy, state, clip, time, weight * clip.fade(time));
                return;
            }
            // Repli sans clip : balancement lent de la racine, pour ne pas laisser une statue figée.
            if (!enemy.isDeadOrDying()) {
                this.root.zRot += (float) Math.sin(age * 0.07F) * 0.025F;
                this.root.xRot += (float) Math.sin(age * 0.05F + 1F) * 0.015F;
                this.root.y += (float) Math.sin(age * 0.1F) * 0.3F;
            }
        }

        private void play(CustomEnemyEntity enemy, String state, CompiledClip clip, float time, float weight) {
            this.lastState = state;
            float t = clip.time(time);
            this.clips.apply(clip, t, weight, this.parts, this.rest);
            ClipEvents.events(enemy, clip, t);
        }

        @Override
        public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color) {
            if (this.root == null) {
                return;
            }
            for (int i = 0; i < this.parts.length; i++) {
                this.parts[i].skipDraw = this.glow[i] != this.glowPass;
            }
            this.root.render(pose, buffer, light, overlay, color);
        }

        boolean anyGlow() {
            for (boolean g : this.glow) {
                if (g) {
                    return true;
                }
            }
            return false;
        }
    }

    /** Os lumineux du modèle, en pleine lumière. */
    private static final class GlowLayer extends RenderLayer<CustomEnemyEntity, Body> {
        GlowLayer(RenderLayerParent<CustomEnemyEntity, Body> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, CustomEnemyEntity enemy, float swing,
                           float amount, float partial, float age, float headYaw, float headPitch) {
            Body body = getParentModel();
            if (body.root == null || !body.anyGlow()) {
                return;
            }
            body.glowPass = true;
            body.renderToBuffer(pose, buffers.getBuffer(RenderType.eyes(getTextureLocation(enemy))),
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            body.glowPass = false;
        }
    }
}
