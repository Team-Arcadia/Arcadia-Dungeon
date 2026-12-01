package com.arcadia.dungeon.client.entity;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de hunter_familiar. FICHIER GÉNÉRÉ par tools/models/generate_familiar_model.py (source Blockbench :
 * art/blockbench/hunter_familiar.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class FamiliarGeometry {

    public static final int TEXTURE_SIZE = 64;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "leg_fr", "leg_fl", "leg_br", "leg_bl", "body", "head", "jaw", "ear_r", "ear_l", "eyes", "tail", "tail_tip", "tail_glow", "gear", "gear_diag", "core", "spine_glow", "collar_tag"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, false, false, false, false, false, false, false, true, false, false, true, false, false, true, true, true};

    private FamiliarGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_fr = p_root.addOrReplaceChild("leg_fr", CubeListBuilder.create()
                .texOffs(44, 13).addBox(-2.0F, -1F, -2F, 4F, 3F, 4F)
                .texOffs(22, 35).addBox(-1.0F, 2F, -1F, 2F, 3F, 2F)
                .texOffs(0, 40).addBox(-1.5F, 5F, -2F, 3F, 1F, 3F)
                .texOffs(12, 48).addBox(0.5F, 5.0F, -2.8F, 1F, 1F, 1F, new CubeDeformation(-0.2F))
                .texOffs(12, 48).addBox(-0.5F, 5.0F, -2.8F, 1F, 1F, 1F, new CubeDeformation(-0.2F))
                .texOffs(12, 48).addBox(-1.5F, 5.0F, -2.8F, 1F, 1F, 1F, new CubeDeformation(-0.2F)),
                PartPose.offsetAndRotation(-2.5F, -6F, -3F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_fl = p_root.addOrReplaceChild("leg_fl", CubeListBuilder.create()
                .texOffs(44, 13).addBox(-2.0F, -1F, -2F, 4F, 3F, 4F)
                .texOffs(22, 35).addBox(-1.0F, 2F, -1F, 2F, 3F, 2F)
                .texOffs(0, 40).addBox(-1.5F, 5F, -2F, 3F, 1F, 3F)
                .texOffs(12, 48).addBox(-1.5F, 5.0F, -2.8F, 1F, 1F, 1F, new CubeDeformation(-0.2F))
                .texOffs(12, 48).addBox(-0.5F, 5.0F, -2.8F, 1F, 1F, 1F, new CubeDeformation(-0.2F))
                .texOffs(12, 48).addBox(0.5F, 5.0F, -2.8F, 1F, 1F, 1F, new CubeDeformation(-0.2F)),
                PartPose.offsetAndRotation(2.5F, -6F, -3F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_br = p_root.addOrReplaceChild("leg_br", CubeListBuilder.create()
                .texOffs(14, 22).addBox(-1.5F, -1F, -1.5F, 3F, 4F, 3F)
                .texOffs(40, 44).addBox(-1.5F, 1F, 1.5F, 3F, 2F, 1F)
                .texOffs(6, 44).addBox(-0.5F, 2F, 1.5F, 1F, 3F, 1F)
                .texOffs(30, 40).addBox(-1.0F, 3F, -0.5F, 2F, 2F, 2F)
                .texOffs(0, 40).addBox(-1.5F, 5F, -1.5F, 3F, 1F, 3F)
                .texOffs(12, 48).addBox(0.5F, 5.0F, -2.3F, 1F, 1F, 1F, new CubeDeformation(-0.2F))
                .texOffs(12, 48).addBox(-0.5F, 5.0F, -2.3F, 1F, 1F, 1F, new CubeDeformation(-0.2F))
                .texOffs(12, 48).addBox(-1.5F, 5.0F, -2.3F, 1F, 1F, 1F, new CubeDeformation(-0.2F)),
                PartPose.offsetAndRotation(-2.5F, -6F, 3.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_bl = p_root.addOrReplaceChild("leg_bl", CubeListBuilder.create()
                .texOffs(14, 22).addBox(-1.5F, -1F, -1.5F, 3F, 4F, 3F)
                .texOffs(40, 44).addBox(-1.5F, 1F, 1.5F, 3F, 2F, 1F)
                .texOffs(6, 44).addBox(-0.5F, 2F, 1.5F, 1F, 3F, 1F)
                .texOffs(30, 40).addBox(-1.0F, 3F, -0.5F, 2F, 2F, 2F)
                .texOffs(0, 40).addBox(-1.5F, 5F, -1.5F, 3F, 1F, 3F)
                .texOffs(12, 48).addBox(-1.5F, 5.0F, -2.3F, 1F, 1F, 1F, new CubeDeformation(-0.2F))
                .texOffs(12, 48).addBox(-0.5F, 5.0F, -2.3F, 1F, 1F, 1F, new CubeDeformation(-0.2F))
                .texOffs(12, 48).addBox(0.5F, 5.0F, -2.3F, 1F, 1F, 1F, new CubeDeformation(-0.2F)),
                PartPose.offsetAndRotation(2.5F, -6F, 3.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-3F, -2F, -4F, 6F, 4F, 9F)
                .texOffs(30, 0).addBox(-4F, -3F, -3F, 8F, 2F, 7F)
                .texOffs(30, 22).addBox(-2F, 2F, -2F, 4F, 1F, 5F)
                .texOffs(48, 29).addBox(-3F, -1F, -5F, 6F, 4F, 1F)
                .texOffs(14, 29).addBox(-3.5F, -3F, -5.5F, 7F, 3F, 2F)
                .texOffs(0, 44).addBox(-0.5F, -5F, -2F, 1F, 2F, 2F)
                .texOffs(0, 44).addBox(-0.5F, -5F, 1F, 1F, 2F, 2F)
                .texOffs(12, 40).addBox(-1.5F, -5F, 3F, 3F, 2F, 2F)
                .texOffs(60, 44).addBox(-0.5F, -7F, 3.5F, 1F, 2F, 1F)
                .texOffs(0, 13).addBox(-4F, -1F, -3F, 1F, 3F, 6F)
                .texOffs(0, 13).addBox(3F, -1F, -3F, 1F, 3F, 6F),
                PartPose.offsetAndRotation(0.0F, -7F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(14, 13).addBox(-3F, -3F, -3F, 6F, 4F, 4F)
                .texOffs(14, 35).addBox(-3.5F, -1F, -3F, 1F, 2F, 3F)
                .texOffs(14, 35).addBox(2.5F, -1F, -3F, 1F, 2F, 3F)
                .texOffs(0, 35).addBox(-2F, -1F, -6F, 4F, 2F, 3F)
                .texOffs(30, 44).addBox(-1.5F, -2F, -5F, 3F, 1F, 2F)
                .texOffs(6, 48).addBox(-1F, -1F, -7F, 2F, 1F, 1F)
                .texOffs(14, 44).addBox(-3F, -4F, -2F, 6F, 1F, 2F)
                .texOffs(0, 29).addBox(-0.5F, -5F, -3F, 1F, 2F, 4F),
                PartPose.offsetAndRotation(0.0F, -2F, -4F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_jaw = p_head.addOrReplaceChild("jaw", CubeListBuilder.create()
                .texOffs(32, 29).addBox(-2F, 0.0F, -4F, 4F, 1F, 4F)
                .texOffs(12, 48).addBox(-2F, -1F, -3F, 1F, 1F, 1F)
                .texOffs(12, 48).addBox(1F, -1F, -3F, 1F, 1F, 1F)
                .texOffs(42, 35).addBox(-1.5F, 1F, -3F, 3F, 1F, 3F),
                PartPose.offsetAndRotation(0.0F, 1F, -2F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_ear_r = p_head.addOrReplaceChild("ear_r", CubeListBuilder.create()
                .texOffs(30, 35).addBox(-1F, -4F, -0.5F, 2F, 4F, 1F),
                PartPose.offsetAndRotation(-2F, -3F, -0.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_ear_l = p_head.addOrReplaceChild("ear_l", CubeListBuilder.create()
                .texOffs(30, 35).addBox(-1F, -4F, -0.5F, 2F, 4F, 1F),
                PartPose.offsetAndRotation(2F, -3F, -0.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_eyes = p_head.addOrReplaceChild("eyes", CubeListBuilder.create()
                .texOffs(0, 48).addBox(-3F, -0.5F, -0.5F, 2F, 1F, 1F)
                .texOffs(0, 48).addBox(1F, -0.5F, -0.5F, 2F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -1.5F, -3.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_tail = p_body.addOrReplaceChild("tail", CubeListBuilder.create()
                .texOffs(38, 40).addBox(-1F, -1F, 0.0F, 2F, 2F, 2F)
                .texOffs(46, 40).addBox(-1F, -2F, 2F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, -2F, 5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_tail_tip = p_tail.addOrReplaceChild("tail_tip", CubeListBuilder.create()
                .texOffs(54, 40).addBox(-1F, -2F, -1F, 2F, 2F, 2F)
                .texOffs(36, 35).addBox(-0.5F, -5F, -1F, 1F, 3F, 2F),
                PartPose.offsetAndRotation(0.0F, -2F, 4F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_tail_glow = p_tail_tip.addOrReplaceChild("tail_glow", CubeListBuilder.create()
                .texOffs(10, 44).addBox(-0.5F, -2F, 0.0F, 1F, 3F, 1F),
                PartPose.offsetAndRotation(0.0F, -3F, 1F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_gear = p_body.addOrReplaceChild("gear", CubeListBuilder.create()
                .texOffs(34, 13).addBox(-1F, -2F, -2.0F, 1F, 4F, 4F)
                .texOffs(0, 22).addBox(-1F, -0.5F, -3.0F, 1F, 1F, 6F)
                .texOffs(26, 22).addBox(-1F, -3F, -0.5F, 1F, 6F, 1F)
                .texOffs(22, 40).addBox(-1.5F, -1F, -1.0F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(-4F, -1F, -1.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_gear_diag = p_gear.addOrReplaceChild("gear_diag", CubeListBuilder.create()
                .texOffs(48, 22).addBox(-1F, -0.5F, -2.5F, 1F, 1F, 5F)
                .texOffs(10, 29).addBox(-1F, -2.5F, -0.5F, 1F, 5F, 1F)
                .texOffs(34, 13).addBox(-1F, -2F, -2.0F, 1F, 4F, 4F, new CubeDeformation(-0.01F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.7854F, 0.0F, 0.0F));
        PartDefinition p_core = p_body.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(48, 44).addBox(-1F, -1F, -0.5F, 2F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, 1F, -6.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_spine_glow = p_body.addOrReplaceChild("spine_glow", CubeListBuilder.create()
                .texOffs(54, 44).addBox(-0.5F, -0.5F, -3.5F, 1F, 1F, 2F)
                .texOffs(54, 44).addBox(-0.5F, -0.5F, -0.5F, 1F, 1F, 2F)
                .texOffs(16, 48).addBox(-0.5F, -0.5F, 2.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -3F, 0.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_collar_tag = p_body.addOrReplaceChild("collar_tag", CubeListBuilder.create()
                .texOffs(16, 48).addBox(-0.5F, 0.0F, -1.0F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.5F, -5.5F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    /** Os du modèle cuit, rangés par indice. */
    public static ModelPart[] parts(ModelPart root) {
        ModelPart[] parts = new ModelPart[NAMES.length];
        parts[0] = root.getChild("root");
        parts[1] = root.getChild("root").getChild("leg_fr");
        parts[2] = root.getChild("root").getChild("leg_fl");
        parts[3] = root.getChild("root").getChild("leg_br");
        parts[4] = root.getChild("root").getChild("leg_bl");
        parts[5] = root.getChild("root").getChild("body");
        parts[6] = root.getChild("root").getChild("body").getChild("head");
        parts[7] = root.getChild("root").getChild("body").getChild("head").getChild("jaw");
        parts[8] = root.getChild("root").getChild("body").getChild("head").getChild("ear_r");
        parts[9] = root.getChild("root").getChild("body").getChild("head").getChild("ear_l");
        parts[10] = root.getChild("root").getChild("body").getChild("head").getChild("eyes");
        parts[11] = root.getChild("root").getChild("body").getChild("tail");
        parts[12] = root.getChild("root").getChild("body").getChild("tail").getChild("tail_tip");
        parts[13] = root.getChild("root").getChild("body").getChild("tail").getChild("tail_tip").getChild("tail_glow");
        parts[14] = root.getChild("root").getChild("body").getChild("gear");
        parts[15] = root.getChild("root").getChild("body").getChild("gear").getChild("gear_diag");
        parts[16] = root.getChild("root").getChild("body").getChild("core");
        parts[17] = root.getChild("root").getChild("body").getChild("spine_glow");
        parts[18] = root.getChild("root").getChild("body").getChild("collar_tag");
        return parts;
    }
}
