package com.arcadia.dungeon.client.entity.enemy;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de peaks_bulwark. FICHIER GÉNÉRÉ par tools/models/generate_peaks_models.py (source Blockbench :
 * art/blockbench/peaks_bulwark.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class PeaksBulwarkGeometry {

    public static final int TEXTURE_SIZE = 128;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "leg_r", "leg_l", "body", "head", "eyes", "core", "arm_r", "weapon", "arm_l", "shield", "veins_shield"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, false, false, true, true, false, false, false, false, true};

    private PeaksBulwarkGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_r = p_root.addOrReplaceChild("leg_r", CubeListBuilder.create()
                .texOffs(74, 36).addBox(-2.5F, 0.0F, -2.5F, 5F, 5F, 5F)
                .texOffs(50, 36).addBox(-3F, 5F, -3F, 6F, 4F, 6F)
                .texOffs(84, 56).addBox(-2F, 3F, -4F, 4F, 3F, 1F)
                .texOffs(86, 47).addBox(-3F, 9F, -4F, 6F, 1F, 7F),
                PartPose.offsetAndRotation(-3F, -10F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_l = p_root.addOrReplaceChild("leg_l", CubeListBuilder.create()
                .texOffs(74, 36).addBox(-2.5F, 0.0F, -2.5F, 5F, 5F, 5F)
                .texOffs(50, 36).addBox(-3F, 5F, -3F, 6F, 4F, 6F)
                .texOffs(84, 56).addBox(-2F, 3F, -4F, 4F, 3F, 1F)
                .texOffs(86, 47).addBox(-3F, 9F, -4F, 6F, 1F, 7F),
                PartPose.offsetAndRotation(3F, -10F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 47).addBox(-5.5F, -2F, -3F, 11F, 3F, 6F)
                .texOffs(90, 23).addBox(-5F, 1F, -3.5F, 10F, 4F, 7F)
                .texOffs(40, 0).addBox(-6F, -11F, -4F, 12F, 9F, 8F)
                .texOffs(0, 56).addBox(-5F, -9F, -5F, 10F, 7F, 1F)
                .texOffs(54, 23).addBox(-4.5F, -11F, -4.5F, 9F, 2F, 9F)
                .texOffs(80, 0).addBox(-4F, -8F, 4F, 8F, 14F, 1F),
                PartPose.offsetAndRotation(0.0F, -10F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 23).addBox(-3.5F, -6F, -3.5F, 7F, 6F, 7F)
                .texOffs(34, 47).addBox(-4F, -7F, -4F, 8F, 1F, 8F)
                .texOffs(36, 64).addBox(-3F, -3F, -4F, 6F, 1F, 1F)
                .texOffs(62, 64).addBox(-3F, -1.5F, -4F, 2F, 1F, 1F)
                .texOffs(62, 64).addBox(1F, -1.5F, -4F, 2F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -10F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_eyes = p_head.addOrReplaceChild("eyes", CubeListBuilder.create()
                .texOffs(50, 64).addBox(-2.5F, -1F, -0.2F, 5F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -3F, -3.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_body.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(94, 56).addBox(-1.5F, -1.5F, -0.5F, 3F, 3F, 1F),
                PartPose.offsetAndRotation(0.0F, -5F, -4.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_r = p_body.addOrReplaceChild("arm_r", CubeListBuilder.create()
                .texOffs(98, 0).addBox(-3.5F, -3F, -4F, 7F, 6F, 8F)
                .texOffs(16, 36).addBox(-4.5F, 3F, -4.5F, 8F, 1F, 9F)
                .texOffs(0, 36).addBox(-2F, 3F, -2F, 4F, 7F, 4F)
                .texOffs(66, 47).addBox(-2.5F, 9F, -2.5F, 5F, 4F, 5F),
                PartPose.offsetAndRotation(-9F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_weapon = p_arm_r.addOrReplaceChild("weapon", CubeListBuilder.create()
                .texOffs(28, 23).addBox(-0.5F, -0.5F, -10F, 1F, 1F, 12F)
                .texOffs(118, 56).addBox(-1F, -1.0F, 2F, 2F, 2F, 1F)
                .texOffs(94, 36).addBox(-2F, -2.5F, -15F, 4F, 5F, 5F)
                .texOffs(70, 56).addBox(-0.5F, -3.5F, -14.5F, 1F, 1F, 4F)
                .texOffs(70, 56).addBox(-0.5F, 2.5F, -14.5F, 1F, 1F, 4F)
                .texOffs(70, 56).addBox(-3F, -0.5F, -14.5F, 1F, 1F, 4F)
                .texOffs(70, 56).addBox(2F, -0.5F, -14.5F, 1F, 1F, 4F)
                .texOffs(0, 64).addBox(-1F, -1.0F, -16F, 2F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, 11.5F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_l = p_body.addOrReplaceChild("arm_l", CubeListBuilder.create()
                .texOffs(98, 0).addBox(-3.5F, -3F, -4F, 7F, 6F, 8F)
                .texOffs(16, 36).addBox(-3.5F, 3F, -4.5F, 8F, 1F, 9F)
                .texOffs(0, 36).addBox(-2F, 3F, -2F, 4F, 7F, 4F)
                .texOffs(66, 47).addBox(-2.5F, 9F, -2.5F, 5F, 4F, 5F),
                PartPose.offsetAndRotation(9F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_shield = p_arm_l.addOrReplaceChild("shield", CubeListBuilder.create()
                .texOffs(8, 0).addBox(-8F, -15F, -8F, 14F, 20F, 2F)
                .texOffs(34, 56).addBox(-8.5F, -17F, -8.5F, 15F, 2F, 3F)
                .texOffs(34, 56).addBox(-8.5F, 5F, -8.5F, 15F, 2F, 3F)
                .texOffs(0, 0).addBox(-9F, -15F, -8.5F, 1F, 20F, 3F)
                .texOffs(0, 0).addBox(6F, -15F, -8.5F, 1F, 20F, 3F)
                .texOffs(106, 56).addBox(-3F, -18F, -8F, 4F, 1F, 2F)
                .texOffs(6, 64).addBox(-8F, -6F, -9F, 14F, 1F, 1F)
                .texOffs(22, 56).addBox(-1F, -8F, -6F, 2F, 6F, 2F),
                PartPose.offsetAndRotation(0.0F, 11F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_veins_shield = p_shield.addOrReplaceChild("veins_shield", CubeListBuilder.create()
                .texOffs(80, 56).addBox(-0.5F, -7F, -0.2F, 1F, 4F, 1F)
                .texOffs(102, 56).addBox(0.5F, -3F, -0.2F, 1F, 3F, 1F)
                .texOffs(30, 56).addBox(-0.5F, 0.0F, -0.2F, 1F, 5F, 1F)
                .texOffs(80, 56).addBox(-1.5F, 5F, -0.2F, 1F, 4F, 1F)
                .texOffs(80, 56).addBox(-0.5F, 9F, -0.2F, 1F, 4F, 1F)
                .texOffs(68, 64).addBox(-2.5F, -3F, -0.2F, 1F, 1F, 1F)
                .texOffs(68, 64).addBox(1.5F, 6F, -0.2F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(-1F, -8F, -9F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    /** Os du modèle cuit, rangés par indice. */
    public static ModelPart[] parts(ModelPart root) {
        ModelPart[] parts = new ModelPart[NAMES.length];
        parts[0] = root.getChild("root");
        parts[1] = root.getChild("root").getChild("leg_r");
        parts[2] = root.getChild("root").getChild("leg_l");
        parts[3] = root.getChild("root").getChild("body");
        parts[4] = root.getChild("root").getChild("body").getChild("head");
        parts[5] = root.getChild("root").getChild("body").getChild("head").getChild("eyes");
        parts[6] = root.getChild("root").getChild("body").getChild("core");
        parts[7] = root.getChild("root").getChild("body").getChild("arm_r");
        parts[8] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon");
        parts[9] = root.getChild("root").getChild("body").getChild("arm_l");
        parts[10] = root.getChild("root").getChild("body").getChild("arm_l").getChild("shield");
        parts[11] = root.getChild("root").getChild("body").getChild("arm_l").getChild("shield").getChild("veins_shield");
        return parts;
    }
}
