package com.arcadia.dungeon.client.entity;

import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.entity.FamiliarEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.util.Mth;

/**
 * Modèle du familier (géométrie générée {@link FamiliarGeometry}) animé en code : trot en diagonale, souffle,
 * queue qui bat, engrenage qui tourne ; morsure (tête en avant, gueule ouverte), bond (corps tendu, pattes
 * allongées), rappel (oreilles couchées, queue basse) et chute (il bascule sur le flanc, ses lueurs s'éteignent).
 * Deux passes comme les ennemis : corps éclairé par le monde, puis os lumineux en pleine lumière. Aucune allocation
 * par image.
 */
public final class FamiliarModel extends EntityModel<FamiliarEntity> {

    private static final int ROOT = 0;
    private static final int LEG_FR = 1;
    private static final int LEG_FL = 2;
    private static final int LEG_BR = 3;
    private static final int LEG_BL = 4;
    private static final int BODY = 5;
    private static final int HEAD = 6;
    private static final int JAW = 7;
    private static final int EAR_R = 8;
    private static final int EAR_L = 9;
    private static final int TAIL = 11;
    private static final int TAIL_TIP = 12;
    private static final int GEAR = 13;

    private final ModelPart root;
    private final ModelPart[] parts;
    private final PartPose[] rest;
    private boolean glowPass;
    /** Éclat des lueurs (0 à 1), calculé par la pose. */
    float glowLevel = 1;

    FamiliarModel(ModelPart root) {
        this.root = root;
        this.parts = FamiliarGeometry.parts(root);
        this.rest = new PartPose[parts.length];
        for (int i = 0; i < parts.length; i++) {
            this.rest[i] = parts[i].getInitialPose();
        }
    }

    private void rot(int i, float x, float y, float z) {
        ModelPart p = parts[i];
        p.xRot += x;
        p.yRot += y;
        p.zRot += z;
    }

    private void move(int i, float x, float y, float z) {
        ModelPart p = parts[i];
        p.x += x;
        p.y += y;
        p.z += z;
    }

    @Override
    public void setupAnim(FamiliarEntity pet, float swing, float amount, float age, float headYaw, float headPitch) {
        for (int i = 0; i < parts.length; i++) {
            parts[i].loadPose(rest[i]);
        }
        float partial = age - pet.tickCount;
        amount = Math.min(1, amount);
        // Trot : pattes en diagonale, rebond du corps.
        float c = Mth.cos(swing * 0.9F);
        rot(LEG_FR, c * 0.9F * amount, 0, 0);
        rot(LEG_BL, c * 0.9F * amount, 0, 0);
        rot(LEG_FL, -c * 0.9F * amount, 0, 0);
        rot(LEG_BR, -c * 0.9F * amount, 0, 0);
        move(BODY, 0, -Math.abs(Mth.sin(swing * 0.9F)) * 0.8F * amount, 0);
        // Souffle, regard, queue, engrenage.
        float breath = Mth.sin(age * 0.09F);
        move(BODY, 0, breath * 0.25F, 0);
        rot(HEAD, headPitch * Mth.DEG_TO_RAD * 0.7F, headYaw * Mth.DEG_TO_RAD * 0.7F, 0);
        float wag = Mth.sin(age * (0.25F + 0.35F * amount)) * (0.25F + 0.35F * amount);
        rot(TAIL, -0.35F, wag, 0);
        rot(TAIL_TIP, 0.25F, wag * 0.8F, 0);
        rot(GEAR, age * (0.08F + 0.25F * amount), 0, 0);
        rot(EAR_R, 0, 0, Mth.sin(age * 0.05F) > 0.97F ? -0.4F : 0);
        this.glowLevel = 0.75F + 0.25F * (0.5F + 0.5F * Mth.sin(age * 0.12F));
        if (pet.isRecalled()) {
            rot(EAR_R, 0.6F, 0, 0);
            rot(EAR_L, 0.6F, 0, 0);
            rot(TAIL, 0.6F, 0, 0);
            rot(HEAD, 0.15F, 0, 0);
        }
        // Morsure : la tête se jette en avant, la gueule s'ouvre puis claque.
        float bite = pet.biteAge(partial);
        if (bite < FamiliarEntity.BITE_TICKS) {
            float t = bite / FamiliarEntity.BITE_TICKS;
            float open = t < 0.35F ? FxCurves.easeOutCubic(t / 0.35F) : 1 - FxCurves.easeInOutSine((t - 0.35F) / 0.65F);
            move(HEAD, 0, 0.5F * open, -2.2F * open);
            rot(HEAD, 0.25F * open, 0, 0);
            rot(JAW, 0.75F * open, 0, 0);
            move(BODY, 0, 0, -0.8F * open);
            rot(LEG_FR, -0.35F * open, 0, 0);
            rot(LEG_FL, -0.35F * open, 0, 0);
            this.glowLevel = Math.min(1, this.glowLevel + 0.4F * open);
        }
        // Bond : ramassé, puis tendu en vol, pattes allongées.
        float pounce = pet.pounceAge(partial);
        if (pounce < FamiliarEntity.POUNCE_TICKS) {
            float t = pounce / FamiliarEntity.POUNCE_TICKS;
            float stretch = Mth.sin(t * Mth.PI);
            move(ROOT, 0, -5F * stretch, 0);
            rot(BODY, -0.35F * stretch, 0, 0);
            rot(LEG_FR, -1.1F * stretch, 0, 0);
            rot(LEG_FL, -1.1F * stretch, 0, 0);
            rot(LEG_BR, 1.0F * stretch, 0, 0);
            rot(LEG_BL, 1.0F * stretch, 0, 0);
            rot(TAIL, 0.5F * stretch, 0, 0);
            rot(JAW, 0.6F * stretch, 0, 0);
            this.glowLevel = 1;
        }
        // Chute : bascule sur le flanc, pattes repliées, lueurs qui s'éteignent.
        if (pet.deathTime > 0) {
            float t = Math.min(1, (pet.deathTime + partial) / 18F);
            float fall = FxCurves.easeOutCubic(t);
            rot(ROOT, 0, 0, 1.45F * fall);
            move(ROOT, -3F * fall, 1.5F * fall, 0);
            rot(LEG_FR, 0.6F * fall, 0, 0.3F * fall);
            rot(LEG_FL, 0.6F * fall, 0, -0.3F * fall);
            rot(LEG_BR, -0.5F * fall, 0, 0.3F * fall);
            rot(LEG_BL, -0.5F * fall, 0, -0.3F * fall);
            rot(HEAD, 0.4F * fall, 0, 0);
            rot(JAW, 0.3F * fall, 0, 0);
            rot(TAIL, 0.8F * fall, 0, 0);
            this.glowLevel = (1 - t) * (0.5F + 0.5F * Mth.sin(age * 1.7F));
        }
    }

    void glowPass(boolean value) {
        this.glowPass = value;
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color) {
        for (int i = 0; i < parts.length; i++) {
            parts[i].skipDraw = FamiliarGeometry.GLOW[i] != this.glowPass;
        }
        this.root.render(pose, buffer, light, overlay, color);
    }
}
