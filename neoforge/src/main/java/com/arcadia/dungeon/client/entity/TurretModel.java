package com.arcadia.dungeon.client.entity;

import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.entity.TurretEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

import static com.arcadia.dungeon.client.entity.TurretGeometry.*;

/**
 * Pose animée de la tourelle, recalculée à chaque image depuis la pose de repos (aucune allocation) :
 * déploiement (jambes qui s'écartent, tête qui sort du moyeu, canon qui sort du carter), lacet et tangage de
 * la visée, recul et éclat de bouche au tir, bobines et cristal qui pulsent, repli à la fin.
 */
final class TurretModel {

    private final ModelPart root;
    private final ModelPart[] parts;
    private final PartPose[] rest;
    /** Os lumineux, alignés sur {@link #parts} (les os ajoutés par un modèle en données suivent). */
    private final boolean[] lit;
    /** Intensité de la lueur calculée par {@link #pose} (0 à 1). */
    float glow;

    /** Clips en données ({@code idle}, {@code deploy}, {@code fold}, {@code shoot}). */
    private final com.arcadia.dungeon.client.anim.ClipLibrary.Binding clips;

    TurretModel(ModelLibrary.Baked baked) {
        this.clips = com.arcadia.dungeon.client.anim.ClipLibrary.bind("engineer_turret", baked.names());
        this.root = baked.root();
        this.parts = baked.parts();
        this.lit = baked.glow();
        this.rest = new PartPose[this.parts.length];
        for (int i = 0; i < this.parts.length; i++) {
            this.rest[i] = this.parts[i].getInitialPose();
        }
    }

    void pose(TurretEntity turret, float partial, float bodyYaw) {
        for (int i = 0; i < this.parts.length; i++) {
            ModelPart part = this.parts[i];
            part.loadPose(this.rest[i]);
            part.xScale = part.yScale = part.zScale = 1F;
            part.visible = true;
        }
        // État de l'image : tir, repli, déploiement, sinon repos ; clip en données s'il existe.
        float clock = turret.tickCount + partial;
        float shotAge = turret.shotAge(partial);
        float deployed = turret.deploy(partial);
        String state = turret.folded(partial) > 0 ? "fold" : deployed < 1 ? "deploy"
                : shotAge >= 0 && shotAge < 8 ? "shoot" : "idle";
        float stateAge = "shoot".equals(state) ? shotAge : "deploy".equals(state) ? clock : clock;
        com.arcadia.dungeon.core.anim.CompiledClip clip = this.clips.choose(turret.clipState(), state, stateAge,
                clock);
        if (!this.clips.hosted && (clip == null || !clip.replace)) {
            coded(turret, partial, bodyYaw);
        } else {
            this.glow = 1;
        }
        if (clip != null) {
            this.clips.run(clip, this.parts, this.rest, turret);
        }
    }

    /** Animation codée : trépied, tête, canon, bobines. */
    private void coded(TurretEntity turret, float partial, float bodyYaw) {
        float time = turret.tickCount + partial;
        float open = FxCurves.easeOutBack(turret.deploy(partial));
        float fold = turret.folded(partial);
        float d = Mth.clamp(open * (1 - fold * fold * (3 - 2 * fold)), 0F, 1.1F);
        float shot = turret.shotAge(partial);

        // Trépied : de jambes serrées sous le moyeu à l'écartement de repos ; pieds gardés à plat.
        legs(STRUT0, FOOT0, d);
        legs(STRUT1, FOOT1, d);
        legs(STRUT2, FOOT2, d);
        this.parts[GEAR].yRot = this.rest[GEAR].yRot + time * 0.03F + (1 - d) * 3F;

        // Tête : sort du moyeu, puis suit la visée (lacet sur la tête, tangage sur le carter).
        ModelPart head = this.parts[HEAD];
        head.y += (1 - d) * 5F;
        head.xScale = head.yScale = head.zScale = 0.5F + 0.5F * Math.min(1F, d);
        head.yRot = Mth.wrapDegrees(turret.headYaw(partial) - bodyYaw) * Mth.DEG_TO_RAD * Math.min(1F, d);
        this.parts[PITCH].xRot = turret.headPitch(partial) * Mth.DEG_TO_RAD * Math.min(1F, d);

        // Canon : rentré au repos, recul bref au tir (coup sec, retour amorti).
        float kick = shot < 0 ? 0 : shot < 1.5F ? shot / 1.5F : Math.max(0F, 1 - (shot - 1.5F) / 5F);
        this.parts[BARREL].z += (1 - Math.min(1F, d)) * 5F + kick * kick * 2.5F;
        ModelPart flash = this.parts[FLASH];
        flash.visible = shot >= 0 && shot < 2.5F && d > 0.5F;
        float burst = 1.4F - shot * 0.35F;
        flash.xScale = flash.yScale = burst;
        flash.zScale = 1 + shot;

        // Bobines : pulsation, plus forte juste après un tir.
        float boost = shot >= 0 && shot < 8 ? 1 - shot / 8 : 0;
        float pulse = 0.5F + 0.5F * Mth.sin(time * 0.25F);
        float coil = 1 + 0.06F * pulse + 0.12F * boost;
        scale(COIL_L_GLOW, coil);
        scale(COIL_R_GLOW, coil);

        // Cristal : tourne et flotte ; n'apparaît qu'en fin de déploiement.
        ModelPart crystal = this.parts[CRYSTAL];
        crystal.yRot = this.rest[CRYSTAL].yRot + time * 0.06F;
        crystal.y += Mth.sin(time * 0.1F) * 0.4F;
        float shown = Mth.clamp((d - 0.6F) / 0.4F, 0F, 1F);
        crystal.xScale = crystal.yScale = crystal.zScale = shown * (1 + 0.1F * boost);
        crystal.visible = shown > 0;

        this.glow = Mth.clamp((0.55F + 0.3F * pulse + 0.45F * boost) * Math.min(1F, d), 0F, 1F);
    }

    private void legs(int strut, int foot, float d) {
        float tilt = this.rest[strut].xRot * d;
        this.parts[strut].xRot = tilt;
        this.parts[foot].xRot = -tilt;
    }

    private void scale(int index, float s) {
        ModelPart part = this.parts[index];
        part.xScale = part.yScale = part.zScale = s;
    }

    /** Une passe : les os lumineux seulement ({@code glowPass}) ou tout le reste. */
    void render(PoseStack pose, VertexConsumer buffer, int light, boolean glowPass, int color) {
        for (int i = 0; i < this.parts.length; i++) {
            this.parts[i].skipDraw = this.lit[i] != glowPass;
        }
        this.root.render(pose, buffer, light, OverlayTexture.NO_OVERLAY, color);
    }
}
