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
    public static final String[] NAMES = {"root", "leg_r", "leg_l", "body", "head", "eyes", "furnace", "back_cog", "back_cog_diag", "back_cog_hubglow", "arm_r", "cog_r", "cog_r_diag", "arm_l", "cog_l", "cog_l_diag"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, false, false, true, true, false, false, true, false, false, false, false, false, false};

    private ColossusGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_r = p_root.addOrReplaceChild("leg_r", CubeListBuilder.create()
                .texOffs(0, 58).addBox(-3F, 0.0F, -3F, 6F, 7F, 6F)
                .texOffs(38, 80).addBox(-2.5F, 4F, -4F, 5F, 3F, 1F)
                .texOffs(54, 28).addBox(-3.5F, 7F, -4F, 7F, 7F, 8F)
                .texOffs(4, 80).addBox(-3.5F, 12F, -6F, 7F, 2F, 2F),
                PartPose.offsetAndRotation(-5F, -14F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_l = p_root.addOrReplaceChild("leg_l", CubeListBuilder.create()
                .texOffs(0, 58).addBox(-3F, 0.0F, -3F, 6F, 7F, 6F)
                .texOffs(38, 80).addBox(-2.5F, 4F, -4F, 5F, 3F, 1F)
                .texOffs(54, 28).addBox(-3.5F, 7F, -4F, 7F, 7F, 8F)
                .texOffs(4, 80).addBox(-3.5F, 12F, -6F, 7F, 2F, 2F),
                PartPose.offsetAndRotation(5F, -14F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(68, 44).addBox(-8F, -3F, -5F, 16F, 4F, 10F)
                .texOffs(0, 0).addBox(-10F, -19F, -6F, 20F, 16F, 12F)
                .texOffs(0, 44).addBox(-10.5F, -17F, -6.5F, 21F, 1F, 13F)
                .texOffs(0, 44).addBox(-10.5F, -5F, -6.5F, 21F, 1F, 13F)
                .texOffs(18, 71).addBox(-5F, -13F, -7F, 10F, 7F, 1F)
                .texOffs(60, 85).addBox(-6F, -14F, -7.5F, 12F, 1F, 1F)
                .texOffs(34, 85).addBox(-6F, -6F, -7.5F, 12F, 1F, 1F)
                .texOffs(66, 80).addBox(-9F, -16F, -7F, 3F, 3F, 1F)
                .texOffs(22, 85).addBox(7F, -10F, -7F, 2F, 2F, 1F)
                .texOffs(24, 58).addBox(5F, -26F, 2F, 3F, 10F, 3F)
                .texOffs(76, 58).addBox(-8F, -24F, 2F, 3F, 8F, 3F)
                .texOffs(110, 71).addBox(4.5F, -27F, 1.5F, 4F, 1F, 4F)
                .texOffs(110, 71).addBox(-8.5F, -25F, 1.5F, 4F, 1F, 4F)
                .texOffs(28, 85).addBox(-1F, -19F, -7F, 2F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, -14F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(42, 58).addBox(-4F, -5F, -4F, 8F, 6F, 6F)
                .texOffs(86, 85).addBox(-4.5F, -4F, -4.5F, 9F, 1F, 1F)
                .texOffs(0, 85).addBox(-3F, -1F, -4.5F, 6F, 2F, 1F)
                .texOffs(0, 80).addBox(-4.5F, -8F, -2F, 1F, 4F, 1F)
                .texOffs(74, 80).addBox(3.5F, -7F, -2F, 1F, 3F, 1F),
                PartPose.offsetAndRotation(0.0F, -19F, -2F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_eyes = p_head.addOrReplaceChild("eyes", CubeListBuilder.create()
                .texOffs(106, 85).addBox(-3F, -0.5F, -0.5F, 6F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -1.5F, -4F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_furnace = p_body.addOrReplaceChild("furnace", CubeListBuilder.create()
                .texOffs(68, 71).addBox(-4F, -2.5F, -0.5F, 8F, 5F, 1F)
                .texOffs(14, 85).addBox(5.5F, -16.5F, 9.5F, 2F, 1F, 2F),
                PartPose.offsetAndRotation(0.0F, -9.5F, -7F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_back_cog = p_body.addOrReplaceChild("back_cog", CubeListBuilder.create()
                .texOffs(0, 71).addBox(-4F, -4F, 0.0F, 8F, 8F, 1F)
                .texOffs(78, 80).addBox(-6F, -1.0F, 0.0F, 12F, 2F, 1F)
                .texOffs(36, 58).addBox(-1.0F, -6F, 0.0F, 2F, 12F, 1F)
                .texOffs(50, 80).addBox(-1F, -1F, -0.5F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, -10F, 6F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_back_cog_diag = p_back_cog.addOrReplaceChild("back_cog_diag", CubeListBuilder.create()
                .texOffs(104, 80).addBox(-5.5F, -1.0F, 0.0F, 11F, 2F, 1F)
                .texOffs(70, 58).addBox(-1.0F, -5.5F, 0.0F, 2F, 11F, 1F)
                .texOffs(0, 71).addBox(-4F, -4F, 0.0F, 8F, 8F, 1F, new CubeDeformation(-0.01F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.7854F));
        PartDefinition p_back_cog_hubglow = p_back_cog.addOrReplaceChild("back_cog_hubglow", CubeListBuilder.create()
                .texOffs(58, 80).addBox(-1F, -1F, -0.5F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_r = p_body.addOrReplaceChild("arm_r", CubeListBuilder.create()
                .texOffs(0, 28).addBox(-3.5F, -4F, -5F, 7F, 6F, 10F)
                .texOffs(92, 58).addBox(-2.5F, -5F, -4F, 5F, 1F, 8F)
                .texOffs(34, 28).addBox(-2.0F, 2F, -3F, 4F, 10F, 6F)
                .texOffs(88, 58).addBox(-3.0F, 2F, -1F, 1F, 9F, 1F)
                .texOffs(64, 0).addBox(-4.5F, 12F, -5F, 8F, 10F, 10F)
                .texOffs(22, 80).addBox(-4.0F, 19F, -6F, 7F, 3F, 1F)
                .texOffs(98, 71).addBox(-1.5F, 8F, -4F, 3F, 5F, 1F),
                PartPose.offsetAndRotation(-12.5F, -16F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_cog_r = p_arm_r.addOrReplaceChild("cog_r", CubeListBuilder.create()
                .texOffs(40, 71).addBox(-1F, -2F, -2F, 1F, 4F, 4F)
                .texOffs(50, 71).addBox(-1F, -0.5F, -3F, 1F, 1F, 6F)
                .texOffs(64, 71).addBox(-1F, -3F, -0.5F, 1F, 6F, 1F)
                .texOffs(50, 80).addBox(-1.5F, -1F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(-4.5F, 17F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_cog_r_diag = p_cog_r.addOrReplaceChild("cog_r_diag", CubeListBuilder.create()
                .texOffs(86, 71).addBox(-1F, -0.5F, -2.5F, 1F, 1F, 5F)
                .texOffs(106, 71).addBox(-1F, -2.5F, -0.5F, 1F, 5F, 1F)
                .texOffs(40, 71).addBox(-1F, -2F, -2F, 1F, 4F, 4F, new CubeDeformation(-0.01F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.7854F, 0.0F, 0.0F));
        PartDefinition p_arm_l = p_body.addOrReplaceChild("arm_l", CubeListBuilder.create()
                .texOffs(0, 28).addBox(-3.5F, -4F, -5F, 7F, 6F, 10F)
                .texOffs(92, 58).addBox(-2.5F, -5F, -4F, 5F, 1F, 8F)
                .texOffs(34, 28).addBox(-2.0F, 2F, -3F, 4F, 10F, 6F)
                .texOffs(88, 58).addBox(2.0F, 2F, -1F, 1F, 9F, 1F)
                .texOffs(64, 0).addBox(-3.5F, 12F, -5F, 8F, 10F, 10F)
                .texOffs(22, 80).addBox(-3.0F, 19F, -6F, 7F, 3F, 1F)
                .texOffs(98, 71).addBox(-1.5F, 8F, -4F, 3F, 5F, 1F),
                PartPose.offsetAndRotation(12.5F, -16F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_cog_l = p_arm_l.addOrReplaceChild("cog_l", CubeListBuilder.create()
                .texOffs(40, 71).addBox(0.0F, -2F, -2F, 1F, 4F, 4F)
                .texOffs(50, 71).addBox(0.0F, -0.5F, -3F, 1F, 1F, 6F)
                .texOffs(64, 71).addBox(0.0F, -3F, -0.5F, 1F, 6F, 1F)
                .texOffs(50, 80).addBox(-0.5F, -1F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(4.5F, 17F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_cog_l_diag = p_cog_l.addOrReplaceChild("cog_l_diag", CubeListBuilder.create()
                .texOffs(86, 71).addBox(0.0F, -0.5F, -2.5F, 1F, 1F, 5F)
                .texOffs(106, 71).addBox(0.0F, -2.5F, -0.5F, 1F, 5F, 1F)
                .texOffs(40, 71).addBox(0.0F, -2F, -2F, 1F, 4F, 4F, new CubeDeformation(-0.01F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.7854F, 0.0F, 0.0F));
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
        parts[7] = root.getChild("root").getChild("body").getChild("back_cog");
        parts[8] = root.getChild("root").getChild("body").getChild("back_cog").getChild("back_cog_diag");
        parts[9] = root.getChild("root").getChild("body").getChild("back_cog").getChild("back_cog_hubglow");
        parts[10] = root.getChild("root").getChild("body").getChild("arm_r");
        parts[11] = root.getChild("root").getChild("body").getChild("arm_r").getChild("cog_r");
        parts[12] = root.getChild("root").getChild("body").getChild("arm_r").getChild("cog_r").getChild("cog_r_diag");
        parts[13] = root.getChild("root").getChild("body").getChild("arm_l");
        parts[14] = root.getChild("root").getChild("body").getChild("arm_l").getChild("cog_l");
        parts[15] = root.getChild("root").getChild("body").getChild("arm_l").getChild("cog_l").getChild("cog_l_diag");
        return parts;
    }
}
