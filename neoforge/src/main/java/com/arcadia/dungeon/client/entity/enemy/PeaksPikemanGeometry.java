package com.arcadia.dungeon.client.entity.enemy;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de peaks_pikeman. FICHIER GÉNÉRÉ par tools/models/generate_peaks_models.py (source Blockbench :
 * art/blockbench/peaks_pikeman.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class PeaksPikemanGeometry {

    public static final int TEXTURE_SIZE = 128;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "leg_r", "veins_leg", "leg_l", "body", "head", "eyes", "core", "arm_r", "weapon", "pennant", "pike_glow", "arm_l"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, true, false, false, false, true, true, false, false, false, true, false};

    private PeaksPikemanGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_r = p_root.addOrReplaceChild("leg_r", CubeListBuilder.create()
                .texOffs(26, 52).addBox(-1.5F, 0.0F, -1.5F, 3F, 7F, 3F)
                .texOffs(0, 52).addBox(-1.5F, 7F, -2F, 3F, 6F, 4F)
                .texOffs(86, 69).addBox(-1F, 6F, -3F, 2F, 2F, 1F)
                .texOffs(106, 62).addBox(-1.5F, 13F, -3F, 3F, 1F, 5F),
                PartPose.offsetAndRotation(-2F, -14F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_veins_leg = p_leg_r.addOrReplaceChild("veins_leg", CubeListBuilder.create()
                .texOffs(22, 69).addBox(-4.4F, 2F, -1F, 1F, 4F, 1F)
                .texOffs(22, 69).addBox(3.4F, -4F, 0.0F, 1F, 4F, 1F),
                PartPose.offsetAndRotation(2F, 6F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_l = p_root.addOrReplaceChild("leg_l", CubeListBuilder.create()
                .texOffs(26, 52).addBox(-1.5F, 0.0F, -1.5F, 3F, 7F, 3F)
                .texOffs(0, 52).addBox(-1.5F, 7F, -2F, 3F, 6F, 4F)
                .texOffs(86, 69).addBox(-1F, 6F, -3F, 2F, 2F, 1F)
                .texOffs(106, 62).addBox(-1.5F, 13F, -3F, 3F, 1F, 5F),
                PartPose.offsetAndRotation(2F, -14F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(84, 62).addBox(-3.5F, -1F, -2F, 7F, 2F, 4F)
                .texOffs(68, 40).addBox(-3.5F, -9F, -2F, 7F, 8F, 4F)
                .texOffs(96, 52).addBox(-3F, -10F, -2.5F, 6F, 2F, 5F)
                .texOffs(44, 40).addBox(-3.5F, 1F, -2.5F, 7F, 7F, 5F)
                .texOffs(60, 62).addBox(-3.5F, -4F, -2.5F, 7F, 1F, 5F),
                PartPose.offsetAndRotation(0.0F, -14F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(102, 40).addBox(-2.5F, -5F, -2.5F, 5F, 5F, 5F)
                .texOffs(38, 52).addBox(-3F, -7F, -3F, 6F, 3F, 6F)
                .texOffs(0, 40).addBox(-5.5F, -5F, -5.5F, 11F, 1F, 11F)
                .texOffs(92, 69).addBox(-6F, -4.5F, -6F, 12F, 1F, 1F)
                .texOffs(26, 69).addBox(-1.5F, -8F, -1.5F, 3F, 1F, 3F)
                .texOffs(68, 69).addBox(-2.5F, -2F, -3F, 5F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_eyes = p_head.addOrReplaceChild("eyes", CubeListBuilder.create()
                .texOffs(118, 69).addBox(-2F, 0.0F, -0.2F, 4F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -3F, -3F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_body.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(80, 69).addBox(-1F, -1F, -0.5F, 2F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, -5F, -2.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_r = p_body.addOrReplaceChild("arm_r", CubeListBuilder.create()
                .texOffs(90, 40).addBox(-1.5F, 0.0F, -1.5F, 3F, 9F, 3F)
                .texOffs(32, 62).addBox(-1.5F, -1F, -2F, 3F, 3F, 4F)
                .texOffs(46, 62).addBox(-1.5F, 5F, -2F, 3F, 3F, 4F)
                .texOffs(18, 62).addBox(-1.5F, 8F, -2F, 3F, 3F, 4F),
                PartPose.offsetAndRotation(-5F, -8F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_weapon = p_arm_r.addOrReplaceChild("weapon", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-0.5F, -0.5F, -30F, 1F, 1F, 39F)
                .texOffs(38, 69).addBox(-1F, -1F, 9F, 2F, 2F, 2F)
                .texOffs(46, 69).addBox(-1F, -1F, -31F, 2F, 2F, 2F)
                .texOffs(84, 52).addBox(-0.5F, -1.5F, -36F, 1F, 3F, 5F)
                .texOffs(54, 69).addBox(-0.5F, -0.5F, -39F, 1F, 1F, 3F)
                .texOffs(0, 75).addBox(-0.5F, -2.5F, -31F, 1F, 1F, 1F)
                .texOffs(0, 75).addBox(-0.5F, 1.5F, -31F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, 10F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_pennant = p_weapon.addOrReplaceChild("pennant", CubeListBuilder.create()
                .texOffs(14, 52).addBox(-0.5F, 0.0F, -2F, 1F, 5F, 5F)
                .texOffs(62, 69).addBox(-0.5F, 5F, -2F, 1F, 2F, 2F)
                .texOffs(4, 75).addBox(-0.5F, 7F, -2F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -27F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_pike_glow = p_weapon.addOrReplaceChild("pike_glow", CubeListBuilder.create()
                .texOffs(12, 69).addBox(-0.5F, -0.5F, -3F, 1F, 1F, 4F, new CubeDeformation(0.08F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, -33F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_l = p_body.addOrReplaceChild("arm_l", CubeListBuilder.create()
                .texOffs(90, 40).addBox(-1.5F, 0.0F, -1.5F, 3F, 9F, 3F)
                .texOffs(46, 62).addBox(-1.5F, 5F, -2F, 3F, 3F, 4F)
                .texOffs(18, 62).addBox(-1.5F, 8F, -2F, 3F, 3F, 4F)
                .texOffs(80, 0).addBox(-1.5F, -3F, -3.5F, 5F, 6F, 7F)
                .texOffs(62, 52).addBox(-1F, 3F, -3F, 5F, 2F, 6F)
                .texOffs(0, 62).addBox(-0.5F, 5F, -2.5F, 4F, 2F, 5F)
                .texOffs(0, 69).addBox(0.0F, -5F, -2F, 2F, 2F, 4F),
                PartPose.offsetAndRotation(5F, -8F, 0.0F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    /** Os du modèle cuit, rangés par indice. */
    public static ModelPart[] parts(ModelPart root) {
        ModelPart[] parts = new ModelPart[NAMES.length];
        parts[0] = root.getChild("root");
        parts[1] = root.getChild("root").getChild("leg_r");
        parts[2] = root.getChild("root").getChild("leg_r").getChild("veins_leg");
        parts[3] = root.getChild("root").getChild("leg_l");
        parts[4] = root.getChild("root").getChild("body");
        parts[5] = root.getChild("root").getChild("body").getChild("head");
        parts[6] = root.getChild("root").getChild("body").getChild("head").getChild("eyes");
        parts[7] = root.getChild("root").getChild("body").getChild("core");
        parts[8] = root.getChild("root").getChild("body").getChild("arm_r");
        parts[9] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon");
        parts[10] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon").getChild("pennant");
        parts[11] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon").getChild("pike_glow");
        parts[12] = root.getChild("root").getChild("body").getChild("arm_l");
        return parts;
    }
}
