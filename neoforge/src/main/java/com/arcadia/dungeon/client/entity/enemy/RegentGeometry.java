package com.arcadia.dungeon.client.entity.enemy;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de sanctum_regent. FICHIER GÉNÉRÉ par tools/models/generate_enemy_models.py (source Blockbench :
 * art/blockbench/sanctum_regent.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class RegentGeometry {

    public static final int TEXTURE_SIZE = 128;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "leg_r", "leg_l", "body", "head", "eyes", "crown_glow", "core", "plate_r", "plate_l", "gear", "gear_glow", "arm_r", "weapon", "mace_glow", "arm_l", "orb"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, false, false, true, true, true, false, false, false, true, false, false, true, false, true};

    private RegentGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_r = p_root.addOrReplaceChild("leg_r", CubeListBuilder.create()
                .texOffs(72, 56).addBox(-3.5F, 0.0F, -3.5F, 7F, 10F, 7F)
                .texOffs(92, 33).addBox(-4F, 10F, -4.5F, 8F, 10F, 9F)
                .texOffs(62, 101).addBox(-3.5F, 8F, -5.5F, 7F, 4F, 1F),
                PartPose.offsetAndRotation(-5F, -20F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_l = p_root.addOrReplaceChild("leg_l", CubeListBuilder.create()
                .texOffs(72, 56).addBox(-3.5F, 0.0F, -3.5F, 7F, 10F, 7F)
                .texOffs(92, 33).addBox(-4F, 10F, -4.5F, 8F, 10F, 9F)
                .texOffs(62, 101).addBox(-3.5F, 8F, -5.5F, 7F, 4F, 1F),
                PartPose.offsetAndRotation(5F, -20F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(8, 74).addBox(-7F, -3F, -4.5F, 14F, 4F, 9F)
                .texOffs(42, 89).addBox(-7F, 0.0F, -5.5F, 14F, 8F, 1F)
                .texOffs(0, 0).addBox(-9F, -18F, 6F, 18F, 32F, 1F)
                .texOffs(38, 0).addBox(-10F, -19F, -6.5F, 20F, 16F, 13F)
                .texOffs(0, 89).addBox(-6F, -20F, -5F, 12F, 3F, 9F),
                PartPose.offsetAndRotation(0.0F, -20F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(96, 89).addBox(-2.5F, -2F, -2.5F, 5F, 2F, 5F)
                .texOffs(0, 56).addBox(-5F, -11F, -5F, 10F, 9F, 9F)
                .texOffs(74, 74).addBox(-5.5F, -13F, -5.5F, 11F, 2F, 10F)
                .texOffs(96, 101).addBox(-5F, -17F, -5F, 1F, 4F, 1F)
                .texOffs(96, 101).addBox(4F, -17F, -5F, 1F, 4F, 1F)
                .texOffs(100, 101).addBox(-5F, -16F, 3F, 1F, 3F, 1F)
                .texOffs(100, 101).addBox(4F, -16F, 3F, 1F, 3F, 1F)
                .texOffs(58, 101).addBox(-0.5F, -18F, -5F, 1F, 5F, 1F),
                PartPose.offsetAndRotation(0.0F, -19F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_eyes = p_head.addOrReplaceChild("eyes", CubeListBuilder.create()
                .texOffs(64, 108).addBox(-3.5F, -0.5F, -0.5F, 7F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -6.5F, -5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_crown_glow = p_head.addOrReplaceChild("crown_glow", CubeListBuilder.create()
                .texOffs(58, 108).addBox(-1F, -1F, -0.5F, 2F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, -14F, -5.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_body.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(20, 101).addBox(-3F, -3F, -0.5F, 6F, 6F, 1F),
                PartPose.offsetAndRotation(0.0F, -11F, -6.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_plate_r = p_body.addOrReplaceChild("plate_r", CubeListBuilder.create()
                .texOffs(54, 74).addBox(0.0F, -6F, -0.5F, 9F, 12F, 1F),
                PartPose.offsetAndRotation(-9F, -11F, -7F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_plate_l = p_body.addOrReplaceChild("plate_l", CubeListBuilder.create()
                .texOffs(54, 74).addBox(-9F, -6F, -0.5F, 9F, 12F, 1F),
                PartPose.offsetAndRotation(9F, -11F, -7F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_gear = p_body.addOrReplaceChild("gear", CubeListBuilder.create()
                .texOffs(0, 33).addBox(-11F, -11F, -0.5F, 22F, 22F, 1F)
                .texOffs(0, 108).addBox(-14F, -1F, -0.5F, 28F, 2F, 1F)
                .texOffs(104, 0).addBox(-1F, -14F, -0.5F, 2F, 28F, 1F),
                PartPose.offsetAndRotation(0.0F, -12F, 7.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_gear_glow = p_gear.addOrReplaceChild("gear_glow", CubeListBuilder.create()
                .texOffs(34, 101).addBox(-2.5F, -2.5F, -0.5F, 5F, 5F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 1.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_r = p_body.addOrReplaceChild("arm_r", CubeListBuilder.create()
                .texOffs(46, 33).addBox(-5.5F, -4F, -6F, 11F, 8F, 12F)
                .texOffs(46, 101).addBox(-2.5F, -7F, -1.5F, 3F, 3F, 3F)
                .texOffs(72, 56).addBox(-3.5F, 4F, -3.5F, 7F, 10F, 7F)
                .texOffs(38, 56).addBox(-4.0F, 13F, -4.5F, 8F, 8F, 9F),
                PartPose.offsetAndRotation(-12.5F, -16F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_weapon = p_arm_r.addOrReplaceChild("weapon", CubeListBuilder.create()
                .texOffs(0, 74).addBox(-1.0F, 0.0F, -1F, 2F, 13F, 2F)
                .texOffs(100, 56).addBox(-3.5F, 12F, -3.5F, 7F, 8F, 7F)
                .texOffs(88, 89).addBox(-5.5F, 13F, -1F, 2F, 6F, 2F)
                .texOffs(88, 89).addBox(3.5F, 13F, -1F, 2F, 6F, 2F)
                .texOffs(88, 101).addBox(-1.0F, 20F, -1F, 2F, 3F, 2F),
                PartPose.offsetAndRotation(0.0F, 19F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_mace_glow = p_weapon.addOrReplaceChild("mace_glow", CubeListBuilder.create()
                .texOffs(78, 101).addBox(-2.0F, -2F, -0.5F, 4F, 4F, 1F),
                PartPose.offsetAndRotation(0.0F, 16F, -3.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_l = p_body.addOrReplaceChild("arm_l", CubeListBuilder.create()
                .texOffs(46, 33).addBox(-5.5F, -4F, -6F, 11F, 8F, 12F)
                .texOffs(46, 101).addBox(-0.5F, -7F, -1.5F, 3F, 3F, 3F)
                .texOffs(72, 56).addBox(-3.5F, 4F, -3.5F, 7F, 10F, 7F)
                .texOffs(38, 56).addBox(-4.0F, 13F, -4.5F, 8F, 8F, 9F)
                .texOffs(0, 101).addBox(-2.5F, 21F, -2.5F, 5F, 2F, 5F),
                PartPose.offsetAndRotation(12.5F, -16F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_orb = p_arm_l.addOrReplaceChild("orb", CubeListBuilder.create()
                .texOffs(72, 89).addBox(-2.0F, -2F, -2F, 4F, 4F, 4F),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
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
        parts[6] = root.getChild("root").getChild("body").getChild("head").getChild("crown_glow");
        parts[7] = root.getChild("root").getChild("body").getChild("core");
        parts[8] = root.getChild("root").getChild("body").getChild("plate_r");
        parts[9] = root.getChild("root").getChild("body").getChild("plate_l");
        parts[10] = root.getChild("root").getChild("body").getChild("gear");
        parts[11] = root.getChild("root").getChild("body").getChild("gear").getChild("gear_glow");
        parts[12] = root.getChild("root").getChild("body").getChild("arm_r");
        parts[13] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon");
        parts[14] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon").getChild("mace_glow");
        parts[15] = root.getChild("root").getChild("body").getChild("arm_l");
        parts[16] = root.getChild("root").getChild("body").getChild("arm_l").getChild("orb");
        return parts;
    }
}
