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
    public static final String[] NAMES = {"root", "leg_r", "leg_l", "body", "head", "eyes", "core", "arm_r", "weapon", "blade_glow", "arm_l", "shield"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, false, false, true, true, false, false, true, false, false};

    private SoldierGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_r = p_root.addOrReplaceChild("leg_r", CubeListBuilder.create()
                .texOffs(56, 17).addBox(-2.0F, 0.0F, -2F, 4F, 6F, 4F)
                .texOffs(0, 17).addBox(-2.0F, 6F, -2.5F, 4F, 6F, 5F)
                .texOffs(98, 28).addBox(-1.5F, 5F, -3F, 3F, 2F, 1F),
                PartPose.offsetAndRotation(-2.5F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_l = p_root.addOrReplaceChild("leg_l", CubeListBuilder.create()
                .texOffs(56, 17).addBox(-2.0F, 0.0F, -2F, 4F, 6F, 4F)
                .texOffs(0, 17).addBox(-2.0F, 6F, -2.5F, 4F, 6F, 5F)
                .texOffs(98, 28).addBox(-1.5F, 5F, -3F, 3F, 2F, 1F),
                PartPose.offsetAndRotation(2.5F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(98, 17).addBox(-4.5F, -1F, -2.5F, 9F, 2F, 5F)
                .texOffs(52, 28).addBox(-4F, 0.0F, -3F, 8F, 4F, 1F)
                .texOffs(18, 0).addBox(-4.5F, -10F, -3F, 9F, 9F, 6F)
                .texOffs(0, 28).addBox(-3.5F, -9F, -3.5F, 7F, 6F, 1F)
                .texOffs(38, 17).addBox(-3F, -9F, 3F, 6F, 7F, 3F)
                .texOffs(32, 28).addBox(-3F, -13F, 4F, 1F, 6F, 1F),
                PartPose.offsetAndRotation(0.0F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(100, 0).addBox(-3F, -7F, -3F, 6F, 7F, 6F)
                .texOffs(84, 17).addBox(-0.5F, -9F, -3F, 1F, 2F, 6F)
                .texOffs(78, 28).addBox(-2.5F, -5F, -3.5F, 5F, 3F, 1F),
                PartPose.offsetAndRotation(0.0F, -10F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_eyes = p_head.addOrReplaceChild("eyes", CubeListBuilder.create()
                .texOffs(110, 28).addBox(-2F, -1F, -1F, 4F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -3F, -3F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_body.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(90, 28).addBox(-1.5F, -1F, -1F, 3F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, -6F, -3F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_r = p_body.addOrReplaceChild("arm_r", CubeListBuilder.create()
                .texOffs(18, 17).addBox(-2.0F, -2F, -3F, 4F, 4F, 6F)
                .texOffs(72, 17).addBox(-1.5F, 2F, -1.5F, 3F, 7F, 3F)
                .texOffs(16, 28).addBox(-2.0F, 8F, -2F, 4F, 3F, 4F),
                PartPose.offsetAndRotation(-6.5F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_weapon = p_arm_r.addOrReplaceChild("weapon", CubeListBuilder.create()
                .texOffs(70, 28).addBox(-0.5F, -1F, -2F, 1F, 2F, 3F)
                .texOffs(36, 28).addBox(-1.5F, -3F, -4F, 3F, 5F, 1F)
                .texOffs(48, 0).addBox(-0.5F, -2F, -16F, 1F, 3F, 12F)
                .texOffs(106, 28).addBox(-0.5F, -1.5F, -17F, 1F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, 10F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_blade_glow = p_weapon.addOrReplaceChild("blade_glow", CubeListBuilder.create()
                .texOffs(74, 0).addBox(-0.5F, -3F, -13F, 1F, 1F, 12F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -3F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_l = p_body.addOrReplaceChild("arm_l", CubeListBuilder.create()
                .texOffs(18, 17).addBox(-2.0F, -2F, -3F, 4F, 4F, 6F)
                .texOffs(72, 17).addBox(-1.5F, 2F, -1.5F, 3F, 7F, 3F)
                .texOffs(16, 28).addBox(-2.0F, 8F, -2F, 4F, 3F, 4F),
                PartPose.offsetAndRotation(6.5F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_shield = p_arm_l.addOrReplaceChild("shield", CubeListBuilder.create()
                .texOffs(0, 0).addBox(0.0F, -4F, -4F, 1F, 9F, 8F)
                .texOffs(44, 28).addBox(1F, -1F, -1F, 1F, 3F, 3F),
                PartPose.offsetAndRotation(2.5F, 6F, 0.0F, 0.0F, 0.0F, 0.0F));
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
        parts[9] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon").getChild("blade_glow");
        parts[10] = root.getChild("root").getChild("body").getChild("arm_l");
        parts[11] = root.getChild("root").getChild("body").getChild("arm_l").getChild("shield");
        return parts;
    }
}
