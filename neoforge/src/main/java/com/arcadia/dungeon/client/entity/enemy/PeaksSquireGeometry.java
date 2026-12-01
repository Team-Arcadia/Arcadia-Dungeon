package com.arcadia.dungeon.client.entity.enemy;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de peaks_squire. FICHIER GÉNÉRÉ par tools/models/generate_peaks_models.py (source Blockbench :
 * art/blockbench/peaks_squire.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class PeaksSquireGeometry {

    public static final int TEXTURE_SIZE = 128;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "leg_r", "leg_l", "body", "head", "eyes", "core", "veins_torso", "arm_r", "weapon", "blade_vein", "arm_l", "shield", "boss_gem"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, false, false, true, true, true, false, false, true, false, false, true};

    private PeaksSquireGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_r = p_root.addOrReplaceChild("leg_r", CubeListBuilder.create()
                .texOffs(64, 18).addBox(-2.0F, 0.0F, -2F, 4F, 6F, 4F)
                .texOffs(46, 18).addBox(-2.0F, 6F, -2.5F, 4F, 5F, 5F)
                .texOffs(12, 46).addBox(-1.5F, 4F, -3.5F, 3F, 3F, 1F)
                .texOffs(102, 30).addBox(-2.0F, 11F, -3.5F, 4F, 1F, 6F)
                .texOffs(60, 46).addBox(-1.5F, 11F, -4.5F, 3F, 1F, 1F),
                PartPose.offsetAndRotation(-2.5F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_l = p_root.addOrReplaceChild("leg_l", CubeListBuilder.create()
                .texOffs(64, 18).addBox(-2.0F, 0.0F, -2F, 4F, 6F, 4F)
                .texOffs(46, 18).addBox(-2.0F, 6F, -2.5F, 4F, 5F, 5F)
                .texOffs(12, 46).addBox(-1.5F, 4F, -3.5F, 3F, 3F, 1F)
                .texOffs(102, 30).addBox(-2.0F, 11F, -3.5F, 4F, 1F, 6F)
                .texOffs(60, 46).addBox(-1.5F, 11F, -4.5F, 3F, 1F, 1F),
                PartPose.offsetAndRotation(2.5F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(74, 30).addBox(-4.5F, -1F, -2.5F, 9F, 2F, 5F)
                .texOffs(42, 46).addBox(-1F, -1F, -3.5F, 2F, 2F, 1F)
                .texOffs(62, 0).addBox(-4F, -10F, -2.5F, 8F, 9F, 5F)
                .texOffs(58, 30).addBox(-3.5F, -9F, -3.5F, 7F, 7F, 1F)
                .texOffs(32, 39).addBox(-3F, 1F, -3.5F, 6F, 6F, 1F)
                .texOffs(46, 0).addBox(-3.5F, -9F, 2.5F, 7F, 15F, 1F)
                .texOffs(74, 46).addBox(1F, 7F, -3.5F, 2F, 1F, 1F)
                .texOffs(54, 46).addBox(-2F, 7F, -3.5F, 2F, 2F, 1F)
                .texOffs(80, 18).addBox(-3.5F, -11F, -3.5F, 7F, 2F, 7F),
                PartPose.offsetAndRotation(0.0F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 18).addBox(-3F, -6F, -3F, 6F, 6F, 6F)
                .texOffs(4, 30).addBox(-3.5F, -5F, -3.5F, 7F, 1F, 7F)
                .texOffs(60, 39).addBox(-2.5F, -7F, -2.5F, 5F, 1F, 5F)
                .texOffs(0, 46).addBox(-1.5F, -8F, -1.5F, 3F, 1F, 3F)
                .texOffs(122, 39).addBox(-0.5F, -5F, -4F, 1F, 4F, 1F)
                .texOffs(116, 39).addBox(-3.5F, -3F, -3.5F, 1F, 3F, 2F)
                .texOffs(116, 39).addBox(2.5F, -3F, -3.5F, 1F, 3F, 2F),
                PartPose.offsetAndRotation(0.0F, -10F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_eyes = p_head.addOrReplaceChild("eyes", CubeListBuilder.create()
                .texOffs(68, 46).addBox(-2.5F, -1F, -0.2F, 2F, 1F, 1F)
                .texOffs(68, 46).addBox(0.5F, -1F, -0.2F, 2F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -3F, -3F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_body.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(48, 46).addBox(-1F, -1F, -0.2F, 2F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, -6F, -4F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_veins_torso = p_body.addOrReplaceChild("veins_torso", CubeListBuilder.create()
                .texOffs(104, 39).addBox(-4.6F, -2F, -1F, 1F, 5F, 1F)
                .texOffs(38, 46).addBox(-4.6F, -4F, 0.0F, 1F, 3F, 1F)
                .texOffs(38, 46).addBox(3.6F, -1F, 0.0F, 1F, 3F, 1F),
                PartPose.offsetAndRotation(0.0F, -5F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_r = p_body.addOrReplaceChild("arm_r", CubeListBuilder.create()
                .texOffs(24, 18).addBox(-3.0F, -2F, -3F, 5F, 4F, 6F)
                .texOffs(32, 30).addBox(-4.0F, 2F, -3.5F, 6F, 1F, 7F)
                .texOffs(80, 39).addBox(-2.5F, -3F, -2.5F, 4F, 1F, 5F)
                .texOffs(108, 18).addBox(-1.5F, 3F, -1.5F, 3F, 6F, 3F)
                .texOffs(16, 39).addBox(-2.0F, 5F, -2F, 4F, 3F, 4F)
                .texOffs(0, 39).addBox(-2.0F, 8F, -2F, 4F, 3F, 4F),
                PartPose.offsetAndRotation(-6.5F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_weapon = p_arm_r.addOrReplaceChild("weapon", CubeListBuilder.create()
                .texOffs(26, 46).addBox(-0.5F, -1F, 1F, 1F, 2F, 2F)
                .texOffs(108, 39).addBox(-0.5F, -1F, -2F, 1F, 2F, 3F)
                .texOffs(120, 18).addBox(-1.0F, -4F, -4F, 2F, 8F, 1F)
                .texOffs(18, 0).addBox(-0.5F, -2F, -17F, 1F, 4F, 13F)
                .texOffs(32, 46).addBox(-0.5F, -1F, -19F, 1F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, 10F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_blade_vein = p_weapon.addOrReplaceChild("blade_vein", CubeListBuilder.create()
                .texOffs(88, 0).addBox(-0.5F, -0.5F, -6F, 1F, 1F, 11F, new CubeDeformation(0.1F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, -10F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_l = p_body.addOrReplaceChild("arm_l", CubeListBuilder.create()
                .texOffs(24, 18).addBox(-2.0F, -2F, -3F, 5F, 4F, 6F)
                .texOffs(32, 30).addBox(-2.0F, 2F, -3.5F, 6F, 1F, 7F)
                .texOffs(80, 39).addBox(-1.5F, -3F, -2.5F, 4F, 1F, 5F)
                .texOffs(108, 18).addBox(-1.5F, 3F, -1.5F, 3F, 6F, 3F)
                .texOffs(16, 39).addBox(-2.0F, 5F, -2F, 4F, 3F, 4F)
                .texOffs(0, 39).addBox(-2.0F, 8F, -2F, 4F, 3F, 4F),
                PartPose.offsetAndRotation(6.5F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_shield = p_arm_l.addOrReplaceChild("shield", CubeListBuilder.create()
                .texOffs(0, 0).addBox(1F, -5F, -4F, 1F, 10F, 8F)
                .texOffs(0, 30).addBox(1F, -4F, -5F, 1F, 8F, 1F)
                .texOffs(0, 30).addBox(1F, -4F, 4F, 1F, 8F, 1F)
                .texOffs(46, 39).addBox(1.5F, -6F, -3F, 1F, 1F, 6F)
                .texOffs(46, 39).addBox(1.5F, 5F, -3F, 1F, 1F, 6F)
                .texOffs(20, 46).addBox(2F, -1F, -1F, 1F, 2F, 2F)
                .texOffs(98, 39).addBox(0.0F, -2F, -1F, 1F, 4F, 2F),
                PartPose.offsetAndRotation(2.5F, 6F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_boss_gem = p_shield.addOrReplaceChild("boss_gem", CubeListBuilder.create()
                .texOffs(80, 46).addBox(-0.5F, -0.5F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(3F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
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
        parts[8] = root.getChild("root").getChild("body").getChild("arm_r");
        parts[9] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon");
        parts[10] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon").getChild("blade_vein");
        parts[11] = root.getChild("root").getChild("body").getChild("arm_l");
        parts[12] = root.getChild("root").getChild("body").getChild("arm_l").getChild("shield");
        parts[13] = root.getChild("root").getChild("body").getChild("arm_l").getChild("shield").getChild("boss_gem");
        return parts;
    }
}
