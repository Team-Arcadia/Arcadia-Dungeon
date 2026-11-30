package com.arcadia.dungeon.client.entity.enemy;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de sanctum_colossus. FICHIER GÉNÉRÉ par tools/models/generate_enemy_models.py (source Blockbench :
 * art/blockbench/sanctum_colossus.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class ColossusGeometry {

    public static final int TEXTURE_SIZE = 128;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "leg_r", "leg_l", "body", "head", "eyes", "furnace", "arm_r", "arm_l"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, false, false, true, true, false, false};

    private ColossusGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_r = p_root.addOrReplaceChild("leg_r", CubeListBuilder.create()
                .texOffs(52, 44).addBox(-3F, 0.0F, -3F, 6F, 7F, 6F)
                .texOffs(54, 28).addBox(-3.5F, 7F, -4F, 7F, 7F, 8F),
                PartPose.offsetAndRotation(-5F, -14F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_l = p_root.addOrReplaceChild("leg_l", CubeListBuilder.create()
                .texOffs(52, 44).addBox(-3F, 0.0F, -3F, 6F, 7F, 6F)
                .texOffs(54, 28).addBox(-3.5F, 7F, -4F, 7F, 7F, 8F),
                PartPose.offsetAndRotation(5F, -14F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 44).addBox(-8F, -3F, -5F, 16F, 4F, 10F)
                .texOffs(0, 0).addBox(-10F, -19F, -6F, 20F, 16F, 12F)
                .texOffs(0, 58).addBox(-5F, -13F, -7F, 10F, 7F, 1F)
                .texOffs(76, 44).addBox(5F, -26F, 2F, 3F, 10F, 3F)
                .texOffs(116, 44).addBox(-8F, -24F, 2F, 3F, 8F, 3F),
                PartPose.offsetAndRotation(0.0F, -14F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(88, 44).addBox(-4F, -5F, -4F, 8F, 6F, 6F),
                PartPose.offsetAndRotation(0.0F, -19F, -2F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_eyes = p_head.addOrReplaceChild("eyes", CubeListBuilder.create()
                .texOffs(48, 58).addBox(-3F, -0.5F, -0.5F, 6F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -1.5F, -4F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_furnace = p_body.addOrReplaceChild("furnace", CubeListBuilder.create()
                .texOffs(22, 58).addBox(-4F, -2.5F, -0.5F, 8F, 5F, 1F),
                PartPose.offsetAndRotation(0.0F, -9.5F, -7F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_r = p_body.addOrReplaceChild("arm_r", CubeListBuilder.create()
                .texOffs(0, 28).addBox(-3.5F, -4F, -5F, 7F, 6F, 10F)
                .texOffs(34, 28).addBox(-2.0F, 2F, -3F, 4F, 10F, 6F)
                .texOffs(64, 0).addBox(-4.5F, 12F, -5F, 8F, 10F, 10F)
                .texOffs(40, 58).addBox(-1.5F, 8F, -4F, 3F, 5F, 1F),
                PartPose.offsetAndRotation(-12.5F, -16F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_l = p_body.addOrReplaceChild("arm_l", CubeListBuilder.create()
                .texOffs(0, 28).addBox(-3.5F, -4F, -5F, 7F, 6F, 10F)
                .texOffs(34, 28).addBox(-2.0F, 2F, -3F, 4F, 10F, 6F)
                .texOffs(64, 0).addBox(-3.5F, 12F, -5F, 8F, 10F, 10F)
                .texOffs(40, 58).addBox(-1.5F, 8F, -4F, 3F, 5F, 1F),
                PartPose.offsetAndRotation(12.5F, -16F, 0.0F, 0.0F, 0.0F, 0.0F));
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
        parts[6] = root.getChild("root").getChild("body").getChild("furnace");
        parts[7] = root.getChild("root").getChild("body").getChild("arm_r");
        parts[8] = root.getChild("root").getChild("body").getChild("arm_l");
        return parts;
    }
}
