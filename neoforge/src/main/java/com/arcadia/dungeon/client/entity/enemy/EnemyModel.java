package com.arcadia.dungeon.client.entity.enemy;

import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;

/**
 * Modèle d'un ennemi généré (os nommés, lumineux ou non). La pose est recalculée à chaque image depuis la pose de
 * repos par un {@link EnemyPoses.Poser} propre au rôle ; deux passes : le corps éclairé par le monde, puis les os
 * lumineux en pleine lumière (yeux, cœur, lame…). Aucune allocation par image.
 */
public final class EnemyModel<T extends EnemyEntity> extends EntityModel<T> {

    final ModelPart root;
    final ModelPart[] parts;
    private final PartPose[] rest;
    private final boolean[] glow;
    private final EnemyPoses.Poser poser;

    final int body;
    final int head;
    final int armR;
    final int armL;
    final int legR;
    final int legL;
    final int weapon;
    final int shield;
    final int halo;
    final int gear;
    final int plateR;
    final int plateL;
    final int robe;
    final int core;
    // Os des modèles des Cimes (quadrupède, cape, bannière, rocher tenu, étoffe en trois pans).
    final int hindR;
    final int hindL;
    final int tail;
    final int jaw;
    final int cape;
    final int banner;
    final int boulder;
    final int cloth1;
    final int cloth2;
    final int cloth3;

    /** Intensité de la lueur (0 à 1) et teinte, calculées par la pose. */
    float glowLevel = 1;
    int glowTint = 0xFFFFFF;
    private boolean glowPass;
    /** Vrai : pas de voile rouge de dégât pour cette image (statue qui se disloque : la pierre reste pierre). */
    boolean plain;

    EnemyModel(ModelPart root, String[] names, boolean[] glow, ModelPart[] parts, EnemyPoses.Poser poser) {
        this.root = root;
        this.parts = parts;
        this.glow = glow;
        this.poser = poser;
        this.rest = new PartPose[parts.length];
        for (int i = 0; i < parts.length; i++) {
            this.rest[i] = parts[i].getInitialPose();
        }
        this.body = index(names, "body");
        this.head = index(names, "head");
        this.armR = index(names, "arm_r");
        this.armL = index(names, "arm_l");
        this.legR = index(names, "leg_r");
        this.legL = index(names, "leg_l");
        this.weapon = index(names, "weapon");
        this.shield = index(names, "shield");
        this.halo = index(names, "halo");
        this.gear = index(names, "gear");
        this.plateR = index(names, "plate_r");
        this.plateL = index(names, "plate_l");
        this.robe = index(names, "robe");
        this.core = index(names, "core");
        this.hindR = index(names, "hind_r");
        this.hindL = index(names, "hind_l");
        this.tail = index(names, "tail");
        this.jaw = index(names, "jaw");
        this.cape = index(names, "cape");
        this.banner = index(names, "banner");
        this.boulder = index(names, "boulder");
        this.cloth1 = index(names, "cloth1");
        this.cloth2 = index(names, "cloth2");
        this.cloth3 = index(names, "cloth3");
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
    public void setupAnim(T enemy, float limbSwing, float limbAmount, float ageInTicks, float headYaw, float headPitch) {
        for (int i = 0; i < this.parts.length; i++) {
            ModelPart part = this.parts[i];
            part.loadPose(this.rest[i]);
            part.xScale = part.yScale = part.zScale = 1F;
            part.visible = true;
        }
        this.glowTint = 0xFFFFFF;
        this.plain = false;
        float partial = ageInTicks - enemy.tickCount;
        this.poser.pose(this, enemy, limbSwing, limbAmount, ageInTicks, partial, headYaw, headPitch);
    }

    /** Rotation ajoutée à un os ; indice absent (-1) : rien. */
    void rot(int index, float x, float y, float z) {
        if (index >= 0) {
            ModelPart p = this.parts[index];
            p.xRot += x;
            p.yRot += y;
            p.zRot += z;
        }
    }

    /** Décalage ajouté à un os, en pixels du modèle (y vers le bas). */
    void move(int index, float x, float y, float z) {
        if (index >= 0) {
            ModelPart p = this.parts[index];
            p.x += x;
            p.y += y;
            p.z += z;
        }
    }

    /** Masque un os (et ses enfants) pour cette image. */
    void hide(int index) {
        if (index >= 0) {
            this.parts[index].visible = false;
        }
    }

    ModelPart part(int index) {
        return index >= 0 ? this.parts[index] : null;
    }

    void glowPass(boolean value) {
        this.glowPass = value;
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color) {
        for (int i = 0; i < this.parts.length; i++) {
            this.parts[i].skipDraw = this.glow[i] != this.glowPass;
        }
        this.root.render(pose, buffer, light, this.plain ? net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY
                : overlay, color);
    }
}
