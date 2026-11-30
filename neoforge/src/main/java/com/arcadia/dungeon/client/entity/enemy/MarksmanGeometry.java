package com.arcadia.dungeon.client.entity.enemy;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de sanctum_marksman. FICHIER GÉNÉRÉ par tools/models/generate_enemy_models.py (source Blockbench :
 * art/blockbench/sanctum_marksman.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class MarksmanGeometry {

    public static final int TEXTURE_SIZE = 128;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "leg_r", "leg_l", "body", "head", "eyes", "quiver_glow", "arm_r", "weapon", "bolt_glow", "arm_l"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, false, false, true, true, false, false, true, false};

    private MarksmanGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_r = p_root.addOrReplaceChild("leg_r", CubeListBuilder.create()
                .texOffs(14, 15).addBox(-1.5F, 0.0F, -1.5F, 3F, 6F, 3F)
                .texOffs(0, 15).addBox(-1.5F, 6F, -2F, 3F, 6F, 4F),
                PartPose.offsetAndRotation(-2F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_l = p_root.addOrReplaceChild("leg_l", CubeListBuilder.create()
                .texOffs(14, 15).addBox(-1.5F, 0.0F, -1.5F, 3F, 6F, 3F)
                .texOffs(0, 15).addBox(-1.5F, 6F, -2F, 3F, 6F, 4F),
                PartPose.offsetAndRotation(2F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(64, 0).addBox(-3.5F, -9F, -2F, 7F, 9F, 4F)
                .texOffs(40, 15).addBox(-3.5F, 0.0F, 1F, 7F, 5F, 2F)
                .texOffs(26, 25).addBox(-3.5F, -4F, -3F, 7F, 1F, 1F)
                .texOffs(86, 0).addBox(-3F, -10F, 2F, 3F, 9F, 2F),
                PartPose.offsetAndRotation(0.0F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(40, 0).addBox(-3F, -7F, -3F, 6F, 7F, 6F)
                .texOffs(72, 15).addBox(-2F, -5F, -4F, 4F, 4F, 1F)
                .texOffs(82, 15).addBox(-3.5F, -6F, -4F, 7F, 1F, 2F),
                PartPose.offsetAndRotation(0.0F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_eyes = p_head.addOrReplaceChild("eyes", CubeListBuilder.create()
                .texOffs(100, 15).addBox(-1F, -1F, -1F, 2F, 2F, 1F),
                PartPose.offsetAndRotation(-1F, -4F, -4F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_quiver_glow = p_body.addOrReplaceChild("quiver_glow", CubeListBuilder.create()
                .texOffs(100, 15).addBox(-1.0F, -2F, -0.5F, 2F, 2F, 1F),
                PartPose.offsetAndRotation(-1.5F, -10F, 3F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_r = p_body.addOrReplaceChild("arm_r", CubeListBuilder.create()
                .texOffs(28, 0).addBox(-1.5F, -1F, -1.5F, 3F, 11F, 3F)
                .texOffs(26, 15).addBox(-1.5F, 6F, -2F, 3F, 4F, 4F),
                PartPose.offsetAndRotation(-5F, -8F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_weapon = p_arm_r.addOrReplaceChild("weapon", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-0.5F, -1F, -11F, 1F, 2F, 13F)
                .texOffs(58, 15).addBox(-1.5F, 0.0F, -6F, 3F, 3F, 4F)
                .texOffs(0, 25).addBox(-6F, -1F, -10F, 12F, 1F, 1F)
                .texOffs(106, 15).addBox(-6F, -1F, -9F, 1F, 1F, 2F)
                .texOffs(106, 15).addBox(5F, -1F, -9F, 1F, 1F, 2F),
                PartPose.offsetAndRotation(0.0F, 10F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_bolt_glow = p_weapon.addOrReplaceChild("bolt_glow", CubeListBuilder.create()
                .texOffs(96, 0).addBox(-0.5F, -1F, -7F, 1F, 1F, 9F),
                PartPose.offsetAndRotation(0.0F, -1F, -5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_l = p_body.addOrReplaceChild("arm_l", CubeListBuilder.create()
                .texOffs(28, 0).addBox(-1.5F, -1F, -1.5F, 3F, 11F, 3F)
                .texOffs(26, 15).addBox(-1.5F, 6F, -2F, 3F, 4F, 4F),
                PartPose.offsetAndRotation(5F, -8F, 0.0F, 0.0F, 0.0F, 0.0F));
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
        parts[6] = root.getChild("root").getChild("body").getChild("quiver_glow");
        parts[7] = root.getChild("root").getChild("body").getChild("arm_r");
        parts[8] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon");
        parts[9] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon").getChild("bolt_glow");
        parts[10] = root.getChild("root").getChild("body").getChild("arm_l");
        return parts;
    }
}
