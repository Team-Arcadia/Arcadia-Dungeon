package com.arcadia.dungeon.client.entity.enemy;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de peaks_golem. FICHIER GÉNÉRÉ par tools/models/generate_peaks_models.py (source Blockbench :
 * art/blockbench/peaks_golem.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class PeaksGolemGeometry {

    public static final int TEXTURE_SIZE = 256;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "leg_r", "leg_l", "body", "head", "eyes", "core", "veins_torso", "back_geode", "geode_b1", "geode_b2", "geode_b3", "arm_r", "geode_r", "geode_r1", "geode_r2", "geode_r3", "crag_r", "veins_arm_r", "boulder", "arm_l", "geode_l", "geode_l1", "geode_l2", "geode_l3", "crag_l", "veins_arm_l"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, false, false, true, true, true, false, true, true, true, false, false, true, true, true, false, true, false, false, false, true, true, true, false, true};

    private PeaksGolemGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_r = p_root.addOrReplaceChild("leg_r", CubeListBuilder.create()
                .texOffs(160, 0).addBox(-3.5F, 0.0F, -4.5F, 7F, 12F, 9F)
                .texOffs(0, 60).addBox(-3.0F, 2F, -5.5F, 6F, 5F, 1F)
                .texOffs(0, 46).addBox(-4.5F, 11F, -6F, 9F, 3F, 11F),
                PartPose.offsetAndRotation(-5.5F, -14F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_l = p_root.addOrReplaceChild("leg_l", CubeListBuilder.create()
                .texOffs(160, 0).addBox(-3.5F, 0.0F, -4.5F, 7F, 12F, 9F)
                .texOffs(0, 60).addBox(-3.0F, 2F, -5.5F, 6F, 5F, 1F)
                .texOffs(0, 46).addBox(-4.5F, 11F, -6F, 9F, 3F, 11F),
                PartPose.offsetAndRotation(5.5F, -14F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(38, 27).addBox(-8F, -5F, -5.5F, 16F, 7F, 11F)
                .texOffs(0, 0).addBox(-9F, -18F, -6F, 18F, 14F, 13F)
                .texOffs(192, 0).addBox(-10F, -22F, -7F, 20F, 8F, 12F)
                .texOffs(132, 46).addBox(-7F, -13F, -8F, 14F, 9F, 2F)
                .texOffs(92, 27).addBox(-9F, -20F, 7F, 18F, 16F, 1F)
                .texOffs(160, 27).addBox(-8.5F, -5F, -7F, 17F, 2F, 14F),
                PartPose.offsetAndRotation(0.0F, -14F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(40, 46).addBox(-4F, -4F, -6F, 8F, 7F, 7F)
                .texOffs(168, 46).addBox(-5F, -4F, -7F, 10F, 3F, 4F)
                .texOffs(196, 46).addBox(-3F, 2F, -5F, 6F, 2F, 5F),
                PartPose.offsetAndRotation(0.0F, -16F, -6F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_eyes = p_head.addOrReplaceChild("eyes", CubeListBuilder.create()
                .texOffs(102, 60).addBox(-2.5F, -0.5F, -0.4F, 2F, 1F, 1F)
                .texOffs(102, 60).addBox(0.5F, -0.5F, -0.4F, 2F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -6F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_body.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(26, 60).addBox(-2.5F, -2.5F, -0.6F, 5F, 5F, 1F)
                .texOffs(98, 60).addBox(-0.5F, -4.5F, -0.4F, 1F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, -8.5F, -8F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_veins_torso = p_body.addOrReplaceChild("veins_torso", CubeListBuilder.create()
                .texOffs(38, 60).addBox(-6F, -4F, -0.6F, 1F, 5F, 1F)
                .texOffs(78, 60).addBox(-7F, -6F, -0.6F, 1F, 3F, 1F)
                .texOffs(38, 60).addBox(6F, -5F, -0.6F, 1F, 5F, 1F)
                .texOffs(78, 60).addBox(5F, -1F, -0.6F, 1F, 3F, 1F)
                .texOffs(70, 46).addBox(1F, -3F, 14.2F, 1F, 13F, 1F),
                PartPose.offsetAndRotation(0.0F, -16F, -7F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_back_geode = p_body.addOrReplaceChild("back_geode", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, -22F, 2F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_geode_b1 = p_back_geode.addOrReplaceChild("geode_b1", CubeListBuilder.create()
                .texOffs(218, 46).addBox(-1.5F, -4F, -1.5F, 3F, 4F, 3F)
                .texOffs(82, 60).addBox(-1.0F, -5F, -1.0F, 2F, 1F, 2F)
                .texOffs(108, 60).addBox(-0.5F, -6F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(3F, 0.0F, -1F, 0.0F, -0.5236F, 0.0F));
        PartDefinition p_geode_b2 = p_back_geode.addOrReplaceChild("geode_b2", CubeListBuilder.create()
                .texOffs(70, 60).addBox(-1.0F, -2F, -1.0F, 2F, 2F, 2F)
                .texOffs(108, 60).addBox(-0.5F, -3F, -0.5F, 1F, 1F, 1F)
                .texOffs(108, 60).addBox(-0.5F, -4F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(-3F, 0.0F, 0.5F, 0.0F, -0.7854F, 0.0F));
        PartDefinition p_geode_b3 = p_back_geode.addOrReplaceChild("geode_b3", CubeListBuilder.create()
                .texOffs(90, 60).addBox(-1.0F, -1F, -1.0F, 2F, 1F, 2F)
                .texOffs(108, 60).addBox(-0.5F, -2F, -0.5F, 1F, 1F, 1F)
                .texOffs(108, 60).addBox(-0.5F, -3F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, 1F, 3F, 0.0F, -1.0472F, 0.0F));
        PartDefinition p_arm_r = p_body.addOrReplaceChild("arm_r", CubeListBuilder.create()
                .texOffs(62, 0).addBox(-6F, -7F, -7F, 12F, 12F, 14F)
                .texOffs(96, 46).addBox(-4F, -9F, -5F, 8F, 2F, 10F)
                .texOffs(130, 27).addBox(-4F, 6F, -4F, 7F, 9F, 8F)
                .texOffs(0, 27).addBox(-5F, 15F, -5F, 9F, 9F, 10F)
                .texOffs(114, 0).addBox(-6F, 24F, -6F, 11F, 9F, 12F)
                .texOffs(230, 46).addBox(-5.5F, 26F, -7F, 10F, 5F, 1F),
                PartPose.offsetAndRotation(-15F, -19F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_geode_r = p_arm_r.addOrReplaceChild("geode_r", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_geode_r1 = p_geode_r.addOrReplaceChild("geode_r1", CubeListBuilder.create()
                .texOffs(218, 46).addBox(-1.5F, -4F, -1.5F, 3F, 4F, 3F)
                .texOffs(82, 60).addBox(-1.0F, -5F, -1.0F, 2F, 1F, 2F)
                .texOffs(108, 60).addBox(-0.5F, -6F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(1F, 0.0F, -1F, 0.0F, -0.7854F, 0.0F));
        PartDefinition p_geode_r2 = p_geode_r.addOrReplaceChild("geode_r2", CubeListBuilder.create()
                .texOffs(70, 60).addBox(-1.0F, -2F, -1.0F, 2F, 2F, 2F)
                .texOffs(108, 60).addBox(-0.5F, -3F, -0.5F, 1F, 1F, 1F)
                .texOffs(108, 60).addBox(-0.5F, -4F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(-2F, 1F, 2.5F, 0.0F, -0.3491F, 0.0F));
        PartDefinition p_geode_r3 = p_geode_r.addOrReplaceChild("geode_r3", CubeListBuilder.create()
                .texOffs(70, 60).addBox(-1.0F, -2F, -1.0F, 2F, 2F, 2F)
                .texOffs(108, 60).addBox(-0.5F, -3F, -0.5F, 1F, 1F, 1F)
                .texOffs(108, 60).addBox(-0.5F, -4F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(-2F, 3F, -5F, 0.0F, -1.2217F, 0.0F));
        PartDefinition p_crag_r = p_arm_r.addOrReplaceChild("crag_r", CubeListBuilder.create()
                .texOffs(74, 46).addBox(-3F, -5F, -3F, 5F, 7F, 6F)
                .texOffs(58, 60).addBox(-2F, -7F, -2F, 3F, 2F, 3F),
                PartPose.offsetAndRotation(-4F, -5F, 3F, -0.1396F, 0.0F, -0.2793F));
        PartDefinition p_veins_arm_r = p_arm_r.addOrReplaceChild("veins_arm_r", CubeListBuilder.create()
                .texOffs(164, 46).addBox(-1F, -6F, -0.2F, 1F, 7F, 1F)
                .texOffs(38, 60).addBox(1F, 4F, -0.7F, 1F, 5F, 1F)
                .texOffs(98, 60).addBox(0.0F, 3F, -0.7F, 1F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, 13F, -5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_boulder = p_arm_r.addOrReplaceChild("boulder", CubeListBuilder.create()
                .texOffs(222, 27).addBox(-4.0F, -4F, -4F, 8F, 8F, 8F)
                .texOffs(14, 60).addBox(-2.0F, -3F, -5F, 5F, 5F, 1F)
                .texOffs(42, 60).addBox(-2.0F, -5F, -2F, 4F, 1F, 4F),
                PartPose.offsetAndRotation(-0.5F, 28F, -10F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_l = p_body.addOrReplaceChild("arm_l", CubeListBuilder.create()
                .texOffs(62, 0).addBox(-6F, -7F, -7F, 12F, 12F, 14F)
                .texOffs(96, 46).addBox(-4F, -9F, -5F, 8F, 2F, 10F)
                .texOffs(130, 27).addBox(-3F, 6F, -4F, 7F, 9F, 8F)
                .texOffs(0, 27).addBox(-4F, 15F, -5F, 9F, 9F, 10F)
                .texOffs(114, 0).addBox(-5F, 24F, -6F, 11F, 9F, 12F)
                .texOffs(230, 46).addBox(-4.5F, 26F, -7F, 10F, 5F, 1F),
                PartPose.offsetAndRotation(15F, -19F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_geode_l = p_arm_l.addOrReplaceChild("geode_l", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_geode_l1 = p_geode_l.addOrReplaceChild("geode_l1", CubeListBuilder.create()
                .texOffs(218, 46).addBox(-1.5F, -4F, -1.5F, 3F, 4F, 3F)
                .texOffs(82, 60).addBox(-1.0F, -5F, -1.0F, 2F, 1F, 2F)
                .texOffs(108, 60).addBox(-0.5F, -6F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(-1F, 0.0F, -1F, 0.0F, 0.7854F, 0.0F));
        PartDefinition p_geode_l2 = p_geode_l.addOrReplaceChild("geode_l2", CubeListBuilder.create()
                .texOffs(70, 60).addBox(-1.0F, -2F, -1.0F, 2F, 2F, 2F)
                .texOffs(108, 60).addBox(-0.5F, -3F, -0.5F, 1F, 1F, 1F)
                .texOffs(108, 60).addBox(-0.5F, -4F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(2F, 1F, 2.5F, 0.0F, 0.3491F, 0.0F));
        PartDefinition p_geode_l3 = p_geode_l.addOrReplaceChild("geode_l3", CubeListBuilder.create()
                .texOffs(70, 60).addBox(-1.0F, -2F, -1.0F, 2F, 2F, 2F)
                .texOffs(108, 60).addBox(-0.5F, -3F, -0.5F, 1F, 1F, 1F)
                .texOffs(108, 60).addBox(-0.5F, -4F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(2F, 3F, -5F, 0.0F, 1.2217F, 0.0F));
        PartDefinition p_crag_l = p_arm_l.addOrReplaceChild("crag_l", CubeListBuilder.create()
                .texOffs(74, 46).addBox(-2F, -5F, -3F, 5F, 7F, 6F)
                .texOffs(58, 60).addBox(-1F, -7F, -2F, 3F, 2F, 3F),
                PartPose.offsetAndRotation(4F, -5F, 3F, -0.1396F, 0.0F, 0.2793F));
        PartDefinition p_veins_arm_l = p_arm_l.addOrReplaceChild("veins_arm_l", CubeListBuilder.create()
                .texOffs(164, 46).addBox(0.0F, -6F, -0.2F, 1F, 7F, 1F)
                .texOffs(38, 60).addBox(-2F, 4F, -0.7F, 1F, 5F, 1F)
                .texOffs(98, 60).addBox(-1F, 3F, -0.7F, 1F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, 13F, -5F, 0.0F, 0.0F, 0.0F));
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
        parts[7] = root.getChild("root").getChild("body").getChild("veins_torso");
        parts[8] = root.getChild("root").getChild("body").getChild("back_geode");
        parts[9] = root.getChild("root").getChild("body").getChild("back_geode").getChild("geode_b1");
        parts[10] = root.getChild("root").getChild("body").getChild("back_geode").getChild("geode_b2");
        parts[11] = root.getChild("root").getChild("body").getChild("back_geode").getChild("geode_b3");
        parts[12] = root.getChild("root").getChild("body").getChild("arm_r");
        parts[13] = root.getChild("root").getChild("body").getChild("arm_r").getChild("geode_r");
        parts[14] = root.getChild("root").getChild("body").getChild("arm_r").getChild("geode_r").getChild("geode_r1");
        parts[15] = root.getChild("root").getChild("body").getChild("arm_r").getChild("geode_r").getChild("geode_r2");
        parts[16] = root.getChild("root").getChild("body").getChild("arm_r").getChild("geode_r").getChild("geode_r3");
        parts[17] = root.getChild("root").getChild("body").getChild("arm_r").getChild("crag_r");
        parts[18] = root.getChild("root").getChild("body").getChild("arm_r").getChild("veins_arm_r");
        parts[19] = root.getChild("root").getChild("body").getChild("arm_r").getChild("boulder");
        parts[20] = root.getChild("root").getChild("body").getChild("arm_l");
        parts[21] = root.getChild("root").getChild("body").getChild("arm_l").getChild("geode_l");
        parts[22] = root.getChild("root").getChild("body").getChild("arm_l").getChild("geode_l").getChild("geode_l1");
        parts[23] = root.getChild("root").getChild("body").getChild("arm_l").getChild("geode_l").getChild("geode_l2");
        parts[24] = root.getChild("root").getChild("body").getChild("arm_l").getChild("geode_l").getChild("geode_l3");
        parts[25] = root.getChild("root").getChild("body").getChild("arm_l").getChild("crag_l");
        parts[26] = root.getChild("root").getChild("body").getChild("arm_l").getChild("veins_arm_l");
        return parts;
    }
}
