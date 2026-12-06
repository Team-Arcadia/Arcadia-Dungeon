package com.arcadia.dungeon.client.entity.npc;

import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import com.arcadia.dungeon.sanctuary.SanctuaryNpc;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.util.Mth;

/**
 * Modèle d'un personnage du lieu central (géométrie générée par tools/models/generate_npc_models.py). Poses en code,
 * recalculées à chaque image depuis le repos, sans allocation : respiration, tête qui suit le joueur, objet du rôle qui
 * vit (astrolabe qui tourne, sceaux des classes en orbite, lanterne et balance qui se balancent) et salut au clic
 * (bras levé, montée puis retour amorti). Deux passes : le corps éclairé par le monde, puis les os lumineux.
 */
final class NpcModel extends EntityModel<SanctuaryNpc> {

    /** Durée du salut, en ticks. */
    private static final float GREET = 26F;

    private final ModelPart root;
    private final ModelPart[] parts;
    private final PartPose[] rest;
    private final boolean[] glow;
    private final NpcRole role;
    private final int body;
    private final int head;
    private final int armR;
    private final int armL;
    private final int legR;
    private final int legL;
    private final int weapon;
    private final int orrery;
    private final int orreryCore;
    private final int sigils;
    private final int[] sigil;
    private final int lantern;
    private final int scale;
    private final int pack;
    private final int book;
    private boolean glowPass;
    /** Éclat des os lumineux (0 à 1), calculé par la pose. */
    float glowLevel = 1;

    /** Clips en données du modèle porté (états {@code idle}, {@code walk}, {@code talk}). */
    private final com.arcadia.dungeon.client.anim.ClipLibrary.Binding clips;

    NpcModel(String id, ModelPart root, String[] names, boolean[] glow, ModelPart[] parts, NpcRole role) {
        this.clips = com.arcadia.dungeon.client.anim.ClipLibrary.bind(id, names);
        this.root = root;
        this.parts = parts;
        this.glow = glow;
        this.role = role;
        this.rest = new PartPose[parts.length];
        for (int i = 0; i < parts.length; i++) {
            this.rest[i] = parts[i].getInitialPose();
        }
        body = index(names, "body");
        head = index(names, "head");
        armR = index(names, "arm_r");
        armL = index(names, "arm_l");
        legR = index(names, "leg_r");
        legL = index(names, "leg_l");
        weapon = index(names, "weapon");
        orrery = index(names, "orrery");
        orreryCore = index(names, "orrery_core");
        sigils = index(names, "sigils");
        sigil = new int[] {index(names, "sigil_guardian"), index(names, "sigil_mage"), index(names, "sigil_engineer"),
                index(names, "sigil_hunter")};
        lantern = index(names, "lantern");
        scale = index(names, "scale");
        pack = index(names, "pack");
        book = index(names, "book");
    }

    private static int index(String[] names, String name) {
        for (int i = 0; i < names.length; i++) {
            if (names[i].equals(name)) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public void setupAnim(SanctuaryNpc npc, float swing, float amount, float age, float headYaw, float headPitch) {
        for (int i = 0; i < parts.length; i++) {
            parts[i].loadPose(rest[i]);
            parts[i].xScale = parts[i].yScale = parts[i].zScale = 1F;
        }
        float partial = age - npc.tickCount;
        // État de l'image : parler (salut déclenché par le serveur), marcher, sinon repos ; clip en données s'il
        // existe, par-dessus l'animation codée ou à sa place.
        float greetAge = npc.greetAge(partial);
        boolean talking = greetAge < GREET;
        boolean walking = !talking && amount > 0.05F;
        com.arcadia.dungeon.core.anim.CompiledClip clip = clips.choose(npc.clipState(),
                talking ? "talk" : walking ? "walk" : "idle",
                talking ? greetAge : walking ? swing * 1.5F : age,
                npc.clipState().isEmpty() ? age
                        : com.arcadia.dungeon.client.anim.ClipClock.since(npc, npc.clipState(), npc.clipSeq(), age));
        if (!clips.hosted && (clip == null || !clip.replace)) {
            coded(npc, age, partial, headYaw, headPitch);
        } else {
            glowLevel = 1;
        }
        if (clip != null) {
            clips.run(clip, parts, rest, npc);
        }
    }

    /** Animation codée du rôle : respiration, regard, salut. */
    private void coded(SanctuaryNpc npc, float age, float partial, float headYaw, float headPitch) {
        float breath = Mth.sin(age * 0.08F);
        move(body, 0, breath * 0.25F, 0);
        rot(body, breath * 0.012F, 0, 0);
        rot(head, headPitch * Mth.DEG_TO_RAD, headYaw * Mth.DEG_TO_RAD, 0);
        move(head, 0, breath * 0.1F, 0);
        rot(armR, -0.05F + breath * 0.03F, 0, 0.06F + breath * 0.02F);
        rot(armL, -0.05F - breath * 0.03F, 0, -0.06F - breath * 0.02F);
        // Salut : montée rapide, tenue, retour amorti.
        float t = npc.greetAge(partial) / GREET;
        float greet = t >= 1 ? 0 : t < 0.3F ? FxCurves.easeOutCubic(t / 0.3F) : 1 - FxCurves.easeInOutSine((t - 0.3F) / 0.7F);
        float wave = Mth.sin(age * 0.7F) * greet;
        glowLevel = 0.75F + 0.25F * Mth.sin(age * 0.12F) + 0.35F * greet;
        switch (role) {
            case DUNGEON_MASTER -> {
                rot(orrery, 0, age * 0.045F + greet * 2.5F, Mth.sin(age * 0.05F) * 0.1F);
                if (orreryCore >= 0) {
                    float pulse = 1 + 0.12F * Mth.sin(age * 0.2F) + 0.25F * greet;
                    parts[orreryCore].xScale = parts[orreryCore].yScale = parts[orreryCore].zScale = pulse;
                }
                // Le bâton monte, l'autre main ouvre le livre.
                rot(armR, -0.9F * greet, 0, 0.1F * greet);
                rot(armL, -0.35F - 0.4F * greet, 0.2F * greet, 0);
                rot(book, 0.3F + 0.2F * greet, 0, 0);
            }
            case CLASS_MASTER -> {
                rot(sigils, 0, age * 0.03F + greet * 3.0F, 0);
                for (int i = 0; i < sigil.length; i++) {
                    move(sigil[i], 0, Mth.sin(age * 0.1F + i * 2.1F) * 0.8F - greet * 1.5F, 0);
                    rot(sigil[i], age * 0.05F, age * 0.07F + i, 0);
                }
                // Salut, poing à la poitrine.
                rot(armR, -1.5F * greet, -0.45F * greet, 0.25F * greet);
                rot(weapon, 0.6F * greet, 0, 0);
                rot(legR, 0, 0, 0.02F * breath);
                rot(legL, 0, 0, -0.02F * breath);
            }
            case MERCHANT -> {
                rot(lantern, Mth.sin(age * 0.06F) * 0.05F, 0, Mth.sin(age * 0.07F) * 0.14F + wave * 0.2F);
                rot(scale, 0, 0, Mth.sin(age * 0.09F) * 0.12F);
                rot(armL, -0.55F, 0, 0);
                move(pack, 0, breath * 0.15F, 0);
                // Salut : la bourse levée et agitée, la tête s'incline.
                rot(armR, -1.9F * greet, 0, -0.2F * greet + wave * 0.35F);
                rot(head, 0.25F * greet, 0, 0);
            }
        }
    }

    private void rot(int index, float x, float y, float z) {
        if (index >= 0) {
            ModelPart p = parts[index];
            p.xRot += x;
            p.yRot += y;
            p.zRot += z;
        }
    }

    private void move(int index, float x, float y, float z) {
        if (index >= 0) {
            ModelPart p = parts[index];
            p.x += x;
            p.y += y;
            p.z += z;
        }
    }

    void glowPass(boolean value) {
        glowPass = value;
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color) {
        for (int i = 0; i < parts.length; i++) {
            parts[i].skipDraw = glow[i] != glowPass;
        }
        root.render(pose, buffer, light, overlay, color);
    }
}
