package com.arcadia.dungeon.client.entity;

import com.arcadia.dungeon.client.model.ModelLibrary;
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

    private static final int ROOT = index("root");
    private static final int LEG_FR = index("leg_fr");
    private static final int LEG_FL = index("leg_fl");
    private static final int LEG_BR = index("leg_br");
    private static final int LEG_BL = index("leg_bl");
    private static final int BODY = index("body");
    private static final int HEAD = index("head");
    private static final int JAW = index("jaw");
    private static final int EAR_R = index("ear_r");
    private static final int EAR_L = index("ear_l");
    private static final int TAIL = index("tail");
    private static final int TAIL_TIP = index("tail_tip");
    private static final int GEAR = index("gear");

    /** Indice d'un os par son nom (l'arbre généré peut grandir sans décaler l'animation). */
    private static int index(String name) {
        for (int i = 0; i < FamiliarGeometry.NAMES.length; i++) {
            if (FamiliarGeometry.NAMES[i].equals(name)) {
                return i;
            }
        }
        throw new IllegalStateException("os du familier absent : " + name);
    }

    private final ModelPart root;
    private final ModelPart[] parts;
    private final PartPose[] rest;
    /** Os lumineux, alignés sur {@link #parts} (les os ajoutés par un modèle en données suivent). */
    private final boolean[] glow;
    private boolean glowPass;
    /** Éclat des lueurs (0 à 1), calculé par la pose. */
    float glowLevel = 1;

    /** Clips en données ({@code idle}, {@code walk}, {@code bite}, {@code pounce}, {@code recall}). */
    private final com.arcadia.dungeon.client.anim.ClipLibrary.Binding clips;

    FamiliarModel(ModelLibrary.Baked baked) {
        this.clips = com.arcadia.dungeon.client.anim.ClipLibrary.bind("hunter_familiar", baked.names());
        this.root = baked.root();
        this.parts = baked.parts();
        this.glow = baked.glow();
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
        // État de l'image : bond, morsure, rappel, trot, sinon repos ; clip en données s'il existe.
        float pounceAge = pet.pounceAge(partial);
        float biteAge = pet.biteAge(partial);
        String state = pounceAge < FamiliarEntity.POUNCE_TICKS ? "pounce" : biteAge < FamiliarEntity.BITE_TICKS
                ? "bite" : pet.isRecalled() ? "recall" : amount > 0.05F ? "walk" : "idle";
        float stateAge = "pounce".equals(state) ? pounceAge : "bite".equals(state) ? biteAge
                : "walk".equals(state) ? swing * 1.5F : age;
        com.arcadia.dungeon.core.anim.CompiledClip clip = clips.choose(pet.clipState(), state, stateAge, age);
        if (!clips.hosted && (clip == null || !clip.replace)) {
            coded(pet, swing, amount, age, partial, headYaw, headPitch);
        } else {
            this.glowLevel = 1;
        }
        if (clip != null) {
            clips.run(clip, parts, rest, pet);
        }
    }

    /** Animation codée : trot, souffle, morsure, bond. */
    private void coded(FamiliarEntity pet, float swing, float amount, float age, float partial, float headYaw,
            float headPitch) {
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
            parts[i].skipDraw = this.glow[i] != this.glowPass;
        }
        this.root.render(pose, buffer, light, overlay, color);
    }
}
