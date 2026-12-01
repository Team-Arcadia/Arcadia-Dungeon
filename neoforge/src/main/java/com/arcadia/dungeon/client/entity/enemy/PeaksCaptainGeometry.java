package com.arcadia.dungeon.client.entity.enemy;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de peaks_captain. FICHIER GÉNÉRÉ par tools/models/generate_peaks_models.py (source Blockbench :
 * art/blockbench/peaks_captain.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class PeaksCaptainGeometry {

    public static final int TEXTURE_SIZE = 128;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "leg_r", "leg_l", "body", "head", "eyes", "core", "cape", "banner", "banner_gem", "arm_r", "weapon", "blade_vein", "arm_l"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, false, false, true, true, false, false, true, false, false, true, false};

    private PeaksCaptainGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_r = p_root.addOrReplaceChild("leg_r", CubeListBuilder.create()
                .texOffs(68, 56).addBox(-2.0F, 0.0F, -2F, 4F, 7F, 4F)
                .texOffs(34, 56).addBox(-2.0F, 7F, -2.5F, 4F, 6F, 5F)
                .texOffs(46, 85).addBox(-1.5F, 5F, -3.5F, 3F, 3F, 1F)
                .texOffs(52, 77).addBox(-2.0F, 13F, -4F, 4F, 1F, 6F)
                .texOffs(26, 91).addBox(-1.5F, 13F, -5F, 3F, 1F, 1F),
                PartPose.offsetAndRotation(-2.5F, -14F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_l = p_root.addOrReplaceChild("leg_l", CubeListBuilder.create()
                .texOffs(68, 56).addBox(-2.0F, 0.0F, -2F, 4F, 7F, 4F)
                .texOffs(34, 56).addBox(-2.0F, 7F, -2.5F, 4F, 6F, 5F)
                .texOffs(46, 85).addBox(-1.5F, 5F, -3.5F, 3F, 3F, 1F)
                .texOffs(52, 77).addBox(-2.0F, 13F, -4F, 4F, 1F, 6F)
                .texOffs(26, 91).addBox(-1.5F, 13F, -5F, 3F, 1F, 1F),
                PartPose.offsetAndRotation(2.5F, -14F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(72, 67).addBox(-5F, -1F, -3F, 10F, 2F, 6F)
                .texOffs(0, 91).addBox(-1.5F, -1F, -4F, 3F, 2F, 1F)
                .texOffs(0, 39).addBox(-5F, -12F, -3F, 10F, 11F, 6F)
                .texOffs(38, 67).addBox(-4F, -11F, -4F, 8F, 8F, 1F)
                .texOffs(56, 67).addBox(-3.5F, 1F, -4F, 7F, 8F, 1F)
                .texOffs(0, 56).addBox(-5F, 1F, -3.5F, 10F, 4F, 7F)
                .texOffs(90, 56).addBox(-4F, -13F, -4F, 8F, 2F, 8F),
                PartPose.offsetAndRotation(0.0F, -14F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(32, 39).addBox(-3F, -7F, -3F, 6F, 7F, 6F)
                .texOffs(0, 77).addBox(-3.5F, -6F, -3.5F, 7F, 1F, 7F)
                .texOffs(92, 85).addBox(-3.5F, -2F, -3.5F, 7F, 2F, 1F)
                .texOffs(52, 56).addBox(-0.5F, -11F, -3F, 1F, 4F, 7F)
                .texOffs(104, 77).addBox(-1F, -8F, -2F, 2F, 1F, 5F)
                .texOffs(0, 85).addBox(-0.5F, -11F, 3F, 1F, 2F, 4F)
                .texOffs(10, 85).addBox(-0.5F, -9F, 5F, 1F, 4F, 2F),
                PartPose.offsetAndRotation(0.0F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_eyes = p_head.addOrReplaceChild("eyes", CubeListBuilder.create()
                .texOffs(40, 91).addBox(-2.5F, -0.5F, -0.2F, 2F, 1F, 1F)
                .texOffs(40, 91).addBox(0.5F, -0.5F, -0.2F, 2F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -4F, -3F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_body.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(38, 85).addBox(-1.5F, -1.5F, -0.5F, 3F, 3F, 1F),
                PartPose.offsetAndRotation(0.0F, -8F, -4F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_cape = p_body.addOrReplaceChild("cape", CubeListBuilder.create()
                .texOffs(46, 0).addBox(-5F, 0.0F, 0.5F, 10F, 21F, 1F)
                .texOffs(8, 91).addBox(2F, 21F, 0.5F, 3F, 2F, 1F)
                .texOffs(54, 85).addBox(-2F, 21F, 0.5F, 2F, 3F, 1F)
                .texOffs(34, 91).addBox(-5F, 21F, 0.5F, 2F, 1F, 1F)
                .texOffs(16, 91).addBox(-5F, 0.0F, -0.5F, 2F, 2F, 1F)
                .texOffs(16, 91).addBox(3F, 0.0F, -0.5F, 2F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, -13F, 3.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_banner = p_body.addOrReplaceChild("banner", CubeListBuilder.create()
                .texOffs(0, 0).addBox(3.5F, -30F, 0.0F, 1F, 38F, 1F)
                .texOffs(72, 85).addBox(3F, -28F, -0.5F, 8F, 1F, 2F)
                .texOffs(82, 39).addBox(3.5F, -27F, 1F, 7F, 11F, 1F)
                .texOffs(116, 85).addBox(7.5F, -16F, 1F, 3F, 2F, 1F)
                .texOffs(30, 85).addBox(3.5F, -16F, 1F, 3F, 3F, 1F)
                .texOffs(108, 85).addBox(3F, -31F, -0.5F, 2F, 1F, 2F),
                PartPose.offsetAndRotation(0.0F, -6F, 6F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_banner_gem = p_banner.addOrReplaceChild("banner_gem", CubeListBuilder.create()
                .texOffs(22, 91).addBox(-0.5F, -1F, -0.5F, 1F, 2F, 1F),
                PartPose.offsetAndRotation(4F, -32F, 0.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_r = p_body.addOrReplaceChild("arm_r", CubeListBuilder.create()
                .texOffs(56, 39).addBox(-3.5F, -3F, -3.5F, 6F, 5F, 7F)
                .texOffs(12, 67).addBox(-4.5F, 2F, -3.5F, 6F, 2F, 7F)
                .texOffs(28, 77).addBox(-5.0F, 4F, -3F, 6F, 2F, 6F)
                .texOffs(16, 85).addBox(-2.0F, -4F, -2F, 3F, 1F, 4F)
                .texOffs(0, 67).addBox(-1.5F, 4F, -1.5F, 3F, 7F, 3F)
                .texOffs(88, 77).addBox(-2.0F, 7F, -2F, 4F, 3F, 4F)
                .texOffs(72, 77).addBox(-2.0F, 10F, -2F, 4F, 3F, 4F),
                PartPose.offsetAndRotation(-7.5F, -11F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_weapon = p_arm_r.addOrReplaceChild("weapon", CubeListBuilder.create()
                .texOffs(60, 85).addBox(-0.5F, -1F, 2F, 1F, 2F, 2F)
                .texOffs(118, 77).addBox(-0.5F, -1F, -2F, 1F, 2F, 4F)
                .texOffs(84, 56).addBox(-1.0F, -5F, -4F, 2F, 10F, 1F)
                .texOffs(4, 0).addBox(-0.5F, -2F, -24F, 1F, 4F, 20F)
                .texOffs(66, 85).addBox(-0.5F, -1F, -26F, 1F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, 12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_blade_vein = p_weapon.addOrReplaceChild("blade_vein", CubeListBuilder.create()
                .texOffs(68, 0).addBox(-0.5F, -0.5F, -9F, 1F, 1F, 18F, new CubeDeformation(0.1F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, -14F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_l = p_body.addOrReplaceChild("arm_l", CubeListBuilder.create()
                .texOffs(56, 39).addBox(-2.5F, -3F, -3.5F, 6F, 5F, 7F)
                .texOffs(12, 67).addBox(-1.5F, 2F, -3.5F, 6F, 2F, 7F)
                .texOffs(28, 77).addBox(-1.0F, 4F, -3F, 6F, 2F, 6F)
                .texOffs(16, 85).addBox(-1.0F, -4F, -2F, 3F, 1F, 4F)
                .texOffs(0, 67).addBox(-1.5F, 4F, -1.5F, 3F, 7F, 3F)
                .texOffs(88, 77).addBox(-2.0F, 7F, -2F, 4F, 3F, 4F)
                .texOffs(72, 77).addBox(-2.0F, 10F, -2F, 4F, 3F, 4F),
                PartPose.offsetAndRotation(7.5F, -11F, 0.0F, 0.0F, 0.0F, 0.0F));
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
        parts[7] = root.getChild("root").getChild("body").getChild("cape");
        parts[8] = root.getChild("root").getChild("body").getChild("banner");
        parts[9] = root.getChild("root").getChild("body").getChild("banner").getChild("banner_gem");
        parts[10] = root.getChild("root").getChild("body").getChild("arm_r");
        parts[11] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon");
        parts[12] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon").getChild("blade_vein");
        parts[13] = root.getChild("root").getChild("body").getChild("arm_l");
        return parts;
    }
}
