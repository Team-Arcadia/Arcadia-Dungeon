package com.arcadia.dungeon.client.entity.enemy;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de sanctum_soldier. FICHIER GÉNÉRÉ par tools/models/generate_enemy_models.py (source Blockbench :
 * art/blockbench/sanctum_soldier.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class SoldierGeometry {

    public static final int TEXTURE_SIZE = 128;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "leg_r", "leg_l", "body", "head", "eyes", "core", "back_cog", "back_cog_diag", "arm_r", "weapon", "blade_glow", "arm_l", "shield", "shield_cog", "shield_cog_diag", "shield_cog_hubglow"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, false, false, true, true, false, false, false, false, true, false, false, false, false, true};

    private SoldierGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_r = p_root.addOrReplaceChild("leg_r", CubeListBuilder.create()
                .texOffs(108, 23).addBox(-2.0F, 0.0F, -2F, 4F, 6F, 4F)
                .texOffs(90, 23).addBox(-2.0F, 6F, -2.5F, 4F, 5F, 5F)
                .texOffs(34, 59).addBox(-1.5F, 4F, -3.5F, 3F, 3F, 1F)
                .texOffs(28, 46).addBox(-2.0F, 11F, -3.5F, 4F, 1F, 6F)
                .texOffs(110, 59).addBox(-1.5F, 11F, -4.5F, 3F, 1F, 1F),
                PartPose.offsetAndRotation(-2.5F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_l = p_root.addOrReplaceChild("leg_l", CubeListBuilder.create()
                .texOffs(108, 23).addBox(-2.0F, 0.0F, -2F, 4F, 6F, 4F)
                .texOffs(90, 23).addBox(-2.0F, 6F, -2.5F, 4F, 5F, 5F)
                .texOffs(34, 59).addBox(-1.5F, 4F, -3.5F, 3F, 3F, 1F)
                .texOffs(28, 46).addBox(-2.0F, 11F, -3.5F, 4F, 1F, 6F)
                .texOffs(110, 59).addBox(-1.5F, 11F, -4.5F, 3F, 1F, 1F),
                PartPose.offsetAndRotation(2.5F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 46).addBox(-4.5F, -1F, -2.5F, 9F, 2F, 5F)
                .texOffs(64, 59).addBox(-1F, -1F, -3.5F, 2F, 2F, 1F)
                .texOffs(106, 36).addBox(-2F, 1F, -3.5F, 4F, 7F, 1F)
                .texOffs(88, 53).addBox(-4F, 1F, 2F, 8F, 4F, 1F)
                .texOffs(50, 0).addBox(-4.5F, -10F, -3F, 9F, 9F, 6F)
                .texOffs(48, 46).addBox(-3.5F, -9F, -3.5F, 7F, 6F, 1F)
                .texOffs(124, 59).addBox(-0.5F, -9F, -4.5F, 1F, 1F, 1F)
                .texOffs(26, 36).addBox(-3.5F, -11F, -3.5F, 7F, 2F, 7F)
                .texOffs(72, 23).addBox(-3F, -9F, 3F, 6F, 7F, 3F)
                .texOffs(66, 53).addBox(-3.5F, -10F, 2.5F, 7F, 1F, 4F)
                .texOffs(122, 36).addBox(-3F, -14F, 4F, 1F, 7F, 1F)
                .texOffs(62, 53).addBox(2F, -12F, 4F, 1F, 5F, 1F),
                PartPose.offsetAndRotation(0.0F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 23).addBox(-3F, -7F, -3F, 6F, 7F, 6F)
                .texOffs(54, 36).addBox(-3.5F, -7F, -3.5F, 7F, 1F, 7F)
                .texOffs(46, 53).addBox(-3.5F, -4F, -3.5F, 1F, 4F, 2F)
                .texOffs(46, 53).addBox(2.5F, -4F, -3.5F, 1F, 4F, 2F)
                .texOffs(6, 59).addBox(-2.5F, -5F, -3.5F, 5F, 3F, 1F)
                .texOffs(80, 46).addBox(-0.5F, -8F, -3F, 1F, 1F, 6F)
                .texOffs(82, 36).addBox(-0.5F, -10F, -2F, 1F, 2F, 6F)
                .texOffs(52, 53).addBox(-0.5F, -9F, 3F, 1F, 4F, 2F),
                PartPose.offsetAndRotation(0.0F, -10F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_eyes = p_head.addOrReplaceChild("eyes", CubeListBuilder.create()
                .texOffs(100, 59).addBox(-2F, -1F, -1F, 4F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -3F, -3F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_body.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(26, 59).addBox(-1.5F, -1.5F, -0.5F, 3F, 3F, 1F),
                PartPose.offsetAndRotation(0.0F, -6F, -3.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_back_cog = p_body.addOrReplaceChild("back_cog", CubeListBuilder.create()
                .texOffs(106, 53).addBox(-2F, -2.0F, 0.0F, 4F, 4F, 1F)
                .texOffs(74, 59).addBox(-3F, -0.5F, 0.0F, 6F, 1F, 1F)
                .texOffs(108, 46).addBox(-0.5F, -3.0F, 0.0F, 1F, 6F, 1F)
                .texOffs(18, 59).addBox(-1F, -1.0F, -0.5F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, -5.5F, 6F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_back_cog_diag = p_back_cog.addOrReplaceChild("back_cog_diag", CubeListBuilder.create()
                .texOffs(88, 59).addBox(-2.5F, -0.5F, 0.0F, 5F, 1F, 1F)
                .texOffs(58, 53).addBox(-0.5F, -2.5F, 0.0F, 1F, 5F, 1F)
                .texOffs(106, 53).addBox(-2F, -2.0F, 0.0F, 4F, 4F, 1F, new CubeDeformation(-0.01F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.7854F));
        PartDefinition p_arm_r = p_body.addOrReplaceChild("arm_r", CubeListBuilder.create()
                .texOffs(50, 23).addBox(-3.0F, -2F, -3F, 5F, 4F, 6F)
                .texOffs(0, 53).addBox(-2.5F, -3F, -2.5F, 4F, 1F, 5F)
                .texOffs(0, 36).addBox(-4.0F, -1F, -3F, 1F, 4F, 6F)
                .texOffs(14, 36).addBox(-1.5F, 2F, -1.5F, 3F, 7F, 3F)
                .texOffs(56, 59).addBox(-1.5F, 5F, 1.5F, 3F, 2F, 1F)
                .texOffs(18, 53).addBox(-2.0F, 6F, -2F, 4F, 2F, 4F)
                .texOffs(64, 46).addBox(-2.0F, 8F, -2F, 4F, 3F, 4F),
                PartPose.offsetAndRotation(-6.5F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_weapon = p_arm_r.addOrReplaceChild("weapon", CubeListBuilder.create()
                .texOffs(50, 59).addBox(-0.5F, -1F, 1F, 1F, 2F, 2F)
                .texOffs(116, 53).addBox(-0.5F, -1F, -2F, 1F, 2F, 3F)
                .texOffs(116, 36).addBox(-1.0F, -4F, -4F, 2F, 7F, 1F)
                .texOffs(22, 0).addBox(-0.5F, -2F, -17F, 1F, 3F, 13F)
                .texOffs(70, 59).addBox(-0.5F, -1.5F, -18F, 1F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, 10F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_blade_glow = p_weapon.addOrReplaceChild("blade_glow", CubeListBuilder.create()
                .texOffs(84, 0).addBox(-0.5F, -3F, -13F, 1F, 1F, 12F)
                .texOffs(118, 59).addBox(-1.0F, -1F, -1.5F, 2F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -3F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_l = p_body.addOrReplaceChild("arm_l", CubeListBuilder.create()
                .texOffs(50, 23).addBox(-2.0F, -2F, -3F, 5F, 4F, 6F)
                .texOffs(0, 53).addBox(-1.5F, -3F, -2.5F, 4F, 1F, 5F)
                .texOffs(0, 36).addBox(3.0F, -1F, -3F, 1F, 4F, 6F)
                .texOffs(14, 36).addBox(-1.5F, 2F, -1.5F, 3F, 7F, 3F)
                .texOffs(56, 59).addBox(-1.5F, 5F, 1.5F, 3F, 2F, 1F)
                .texOffs(18, 53).addBox(-2.0F, 6F, -2F, 4F, 2F, 4F)
                .texOffs(64, 46).addBox(-2.0F, 8F, -2F, 4F, 3F, 4F),
                PartPose.offsetAndRotation(6.5F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_shield = p_arm_l.addOrReplaceChild("shield", CubeListBuilder.create()
                .texOffs(0, 0).addBox(1F, -6F, -5F, 1F, 13F, 10F)
                .texOffs(24, 23).addBox(0.5F, -7F, -5.5F, 2F, 1F, 11F)
                .texOffs(24, 23).addBox(0.5F, 7F, -5.5F, 2F, 1F, 11F)
                .texOffs(80, 0).addBox(1.5F, -6F, -5.5F, 1F, 13F, 1F)
                .texOffs(80, 0).addBox(1.5F, -6F, 4.5F, 1F, 13F, 1F)
                .texOffs(0, 59).addBox(0.0F, -1F, -1F, 1F, 3F, 2F),
                PartPose.offsetAndRotation(2.5F, 6F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_shield_cog = p_shield.addOrReplaceChild("shield_cog", CubeListBuilder.create()
                .texOffs(96, 36).addBox(-1F, -2.0F, -2F, 1F, 4F, 4F)
                .texOffs(94, 46).addBox(-1F, -0.5F, -3F, 1F, 1F, 6F)
                .texOffs(108, 46).addBox(-1F, -3.0F, -0.5F, 1F, 6F, 1F),
                PartPose.offsetAndRotation(3F, 0.5F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_shield_cog_diag = p_shield_cog.addOrReplaceChild("shield_cog_diag", CubeListBuilder.create()
                .texOffs(34, 53).addBox(-1F, -0.5F, -2.5F, 1F, 1F, 5F)
                .texOffs(58, 53).addBox(-1F, -2.5F, -0.5F, 1F, 5F, 1F)
                .texOffs(96, 36).addBox(-1F, -2.0F, -2F, 1F, 4F, 4F, new CubeDeformation(-0.01F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.7854F, 0.0F, 0.0F));
        PartDefinition p_shield_cog_hubglow = p_shield_cog.addOrReplaceChild("shield_cog_hubglow", CubeListBuilder.create()
                .texOffs(42, 59).addBox(-1.5F, -1.0F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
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
        parts[7] = root.getChild("root").getChild("body").getChild("back_cog");
        parts[8] = root.getChild("root").getChild("body").getChild("back_cog").getChild("back_cog_diag");
        parts[9] = root.getChild("root").getChild("body").getChild("arm_r");
        parts[10] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon");
        parts[11] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon").getChild("blade_glow");
        parts[12] = root.getChild("root").getChild("body").getChild("arm_l");
        parts[13] = root.getChild("root").getChild("body").getChild("arm_l").getChild("shield");
        parts[14] = root.getChild("root").getChild("body").getChild("arm_l").getChild("shield").getChild("shield_cog");
        parts[15] = root.getChild("root").getChild("body").getChild("arm_l").getChild("shield").getChild("shield_cog").getChild("shield_cog_diag");
        parts[16] = root.getChild("root").getChild("body").getChild("arm_l").getChild("shield").getChild("shield_cog").getChild("shield_cog_hubglow");
        return parts;
    }
}
