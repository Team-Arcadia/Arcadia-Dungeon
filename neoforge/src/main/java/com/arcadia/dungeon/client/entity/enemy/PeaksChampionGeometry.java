package com.arcadia.dungeon.client.entity.enemy;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de peaks_champion. FICHIER GÉNÉRÉ par tools/models/generate_peaks_models.py (source Blockbench :
 * art/blockbench/peaks_champion.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class PeaksChampionGeometry {

    public static final int TEXTURE_SIZE = 256;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "leg_r", "veins_leg_r", "leg_l", "veins_leg_l", "body", "head", "eyes", "halo", "mono_n", "mono_ne", "mono_nw", "mono_e", "mono_w", "mono_s", "halo_glow", "core", "cape", "arm_r", "plate_r", "plate_spire_r", "plate_spire_r2", "veins_arm_r", "weapon", "blade_edge", "arm_l", "plate_l", "plate_spire_l", "plate_spire_l2", "veins_arm_l"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, true, false, true, false, false, true, false, false, false, false, false, false, false, true, true, false, false, false, false, false, true, false, true, false, false, false, false, true};

    private PeaksChampionGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_r = p_root.addOrReplaceChild("leg_r", CubeListBuilder.create()
                .texOffs(50, 75).addBox(-3.5F, 0.0F, -4F, 7F, 10F, 8F)
                .texOffs(192, 46).addBox(-4.0F, 10F, -4.5F, 8F, 10F, 9F)
                .texOffs(64, 120).addBox(-3.0F, 7F, -6F, 6F, 5F, 1F)
                .texOffs(60, 126).addBox(-1.0F, 8F, -7F, 2F, 2F, 1F)
                .texOffs(188, 93).addBox(-4.0F, 20F, -6.5F, 8F, 2F, 11F)
                .texOffs(28, 126).addBox(-2.5F, 20F, -7.5F, 5F, 2F, 1F),
                PartPose.offsetAndRotation(-4.5F, -22F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_veins_leg_r = p_leg_r.addOrReplaceChild("veins_leg_r", CubeListBuilder.create()
                .texOffs(246, 108).addBox(0.0F, -2F, 0.0F, 1F, 6F, 1F)
                .texOffs(24, 126).addBox(-1.0F, -4F, 0.0F, 1F, 3F, 1F)
                .texOffs(246, 108).addBox(-4.7F, -13F, 3.8F, 1F, 6F, 1F),
                PartPose.offsetAndRotation(0.0F, 15F, -4.8F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_l = p_root.addOrReplaceChild("leg_l", CubeListBuilder.create()
                .texOffs(50, 75).addBox(-3.5F, 0.0F, -4F, 7F, 10F, 8F)
                .texOffs(192, 46).addBox(-4.0F, 10F, -4.5F, 8F, 10F, 9F)
                .texOffs(64, 120).addBox(-3.0F, 7F, -6F, 6F, 5F, 1F)
                .texOffs(60, 126).addBox(-1.0F, 8F, -7F, 2F, 2F, 1F)
                .texOffs(188, 93).addBox(-4.0F, 20F, -6.5F, 8F, 2F, 11F)
                .texOffs(28, 126).addBox(-2.5F, 20F, -7.5F, 5F, 2F, 1F),
                PartPose.offsetAndRotation(4.5F, -22F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_veins_leg_l = p_leg_l.addOrReplaceChild("veins_leg_l", CubeListBuilder.create()
                .texOffs(246, 108).addBox(-1.0F, -2F, 0.0F, 1F, 6F, 1F)
                .texOffs(24, 126).addBox(0.0F, -4F, 0.0F, 1F, 3F, 1F)
                .texOffs(246, 108).addBox(3.7F, -13F, 3.8F, 1F, 6F, 1F),
                PartPose.offsetAndRotation(0.0F, 15F, -4.8F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(140, 46).addBox(-8F, -2F, -5F, 16F, 9F, 10F)
                .texOffs(38, 120).addBox(-6F, 5F, -5.5F, 12F, 5F, 1F)
                .texOffs(68, 93).addBox(-8.5F, -3F, -5.5F, 17F, 3F, 11F)
                .texOffs(0, 46).addBox(-9F, -20F, -6F, 18F, 17F, 12F)
                .texOffs(0, 93).addBox(-8F, -18F, -7F, 16F, 14F, 1F)
                .texOffs(178, 108).addBox(-6F, -16F, -8F, 12F, 8F, 1F)
                .texOffs(172, 75).addBox(-6F, -21F, -6.5F, 12F, 3F, 13F)
                .texOffs(150, 108).addBox(-4F, 7F, -6F, 8F, 9F, 1F)
                .texOffs(0, 126).addBox(0.0F, 16F, -6F, 4F, 3F, 1F)
                .texOffs(40, 126).addBox(-4F, 16F, -6F, 3F, 2F, 1F)
                .texOffs(124, 93).addBox(-8F, -17F, 5F, 16F, 13F, 1F),
                PartPose.offsetAndRotation(0.0F, -22F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(136, 75).addBox(-4.5F, -8F, -4.5F, 9F, 8F, 9F)
                .texOffs(76, 108).addBox(-5F, -6F, -5F, 10F, 1F, 10F)
                .texOffs(0, 108).addBox(-5F, -10F, -5F, 10F, 2F, 10F)
                .texOffs(218, 120).addBox(-4F, -3F, -5.5F, 8F, 3F, 1F)
                .texOffs(116, 120).addBox(-0.5F, -6F, -5.5F, 1F, 5F, 1F)
                .texOffs(216, 108).addBox(-5F, -5F, -5F, 1F, 5F, 4F)
                .texOffs(216, 108).addBox(4F, -5F, -5F, 1F, 5F, 4F),
                PartPose.offsetAndRotation(0.0F, -20F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_eyes = p_head.addOrReplaceChild("eyes", CubeListBuilder.create()
                .texOffs(70, 126).addBox(-3.5F, -1F, -0.2F, 3F, 1F, 1F)
                .texOffs(70, 126).addBox(0.5F, -1F, -0.2F, 3F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -4F, -4.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_halo = p_head.addOrReplaceChild("halo", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_mono_n = p_halo.addOrReplaceChild("mono_n", CubeListBuilder.create()
                .texOffs(204, 108).addBox(-1.5F, -6F, -1.5F, 3F, 6F, 3F)
                .texOffs(10, 126).addBox(-1.0F, -8F, -1.0F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, 1F, -3.5F, 0.2443F, 0.0F, 0.0F));
        PartDefinition p_mono_ne = p_halo.addOrReplaceChild("mono_ne", CubeListBuilder.create()
                .texOffs(238, 108).addBox(-1.0F, -5F, -1.0F, 2F, 5F, 2F)
                .texOffs(66, 126).addBox(-0.5F, -7F, -0.5F, 1F, 2F, 1F),
                PartPose.offsetAndRotation(-3.5F, 1F, -2F, 0.1396F, 0.0F, -0.3142F));
        PartDefinition p_mono_nw = p_halo.addOrReplaceChild("mono_nw", CubeListBuilder.create()
                .texOffs(238, 108).addBox(-1.0F, -5F, -1.0F, 2F, 5F, 2F)
                .texOffs(66, 126).addBox(-0.5F, -7F, -0.5F, 1F, 2F, 1F),
                PartPose.offsetAndRotation(3.5F, 1F, -2F, 0.1396F, 0.0F, 0.3142F));
        PartDefinition p_mono_e = p_halo.addOrReplaceChild("mono_e", CubeListBuilder.create()
                .texOffs(108, 120).addBox(-1.0F, -4F, -1.0F, 2F, 4F, 2F)
                .texOffs(66, 126).addBox(-0.5F, -6F, -0.5F, 1F, 2F, 1F),
                PartPose.offsetAndRotation(-4F, 1F, 2F, -0.1396F, 0.0F, -0.4189F));
        PartDefinition p_mono_w = p_halo.addOrReplaceChild("mono_w", CubeListBuilder.create()
                .texOffs(108, 120).addBox(-1.0F, -4F, -1.0F, 2F, 4F, 2F)
                .texOffs(66, 126).addBox(-0.5F, -6F, -0.5F, 1F, 2F, 1F),
                PartPose.offsetAndRotation(4F, 1F, 2F, -0.1396F, 0.0F, 0.4189F));
        PartDefinition p_mono_s = p_halo.addOrReplaceChild("mono_s", CubeListBuilder.create()
                .texOffs(198, 120).addBox(-1.0F, -3F, -1.0F, 2F, 3F, 2F)
                .texOffs(66, 126).addBox(-0.5F, -5F, -0.5F, 1F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, 1F, 3.5F, -0.2793F, 0.0F, 0.0F));
        PartDefinition p_halo_glow = p_halo.addOrReplaceChild("halo_glow", CubeListBuilder.create()
                .texOffs(18, 126).addBox(-1F, -3F, -5.2F, 2F, 3F, 1F)
                .texOffs(78, 126).addBox(-4F, -4F, -3F, 1F, 1F, 1F)
                .texOffs(78, 126).addBox(3F, -4F, -3F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_body.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(78, 120).addBox(-2.5F, -2.5F, -1.6F, 5F, 5F, 1F)
                .texOffs(24, 126).addBox(-0.5F, -5.5F, -1.5F, 1F, 3F, 1F)
                .texOffs(24, 126).addBox(-0.5F, 2.5F, -1.5F, 1F, 3F, 1F)
                .texOffs(70, 126).addBox(-5.5F, -0.5F, -1.5F, 3F, 1F, 1F)
                .texOffs(70, 126).addBox(2.5F, -0.5F, -1.5F, 3F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -12F, -7F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_cape = p_body.addOrReplaceChild("cape", CubeListBuilder.create()
                .texOffs(162, 0).addBox(-9F, 0.0F, 0.0F, 18F, 32F, 1F)
                .texOffs(0, 120).addBox(-9F, 32F, 0.0F, 18F, 5F, 1F)
                .texOffs(178, 120).addBox(5F, 37F, 0.0F, 4F, 4F, 1F)
                .texOffs(0, 126).addBox(-1F, 37F, 0.0F, 4F, 3F, 1F)
                .texOffs(100, 120).addBox(-6F, 37F, 0.0F, 3F, 5F, 1F)
                .texOffs(48, 126).addBox(-9F, 37F, 0.0F, 2F, 2F, 1F)
                .texOffs(124, 120).addBox(-9.5F, 0.0F, -0.5F, 19F, 3F, 2F),
                PartPose.offsetAndRotation(0.0F, -20F, 6F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_r = p_body.addOrReplaceChild("arm_r", CubeListBuilder.create()
                .texOffs(114, 46).addBox(-3F, 4F, -3.5F, 6F, 13F, 7F)
                .texOffs(166, 120).addBox(-2.5F, 9F, 3.5F, 5F, 4F, 1F)
                .texOffs(158, 93).addBox(-3.5F, 12F, -4F, 7F, 6F, 8F)
                .texOffs(34, 93).addBox(-4F, 17F, -4.5F, 8F, 6F, 9F)
                .texOffs(236, 120).addBox(-4F, 19F, -5.5F, 8F, 3F, 1F),
                PartPose.offsetAndRotation(-14F, -18F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_plate_r = p_arm_r.addOrReplaceChild("plate_r", CubeListBuilder.create()
                .texOffs(60, 46).addBox(-7F, -5F, -7.5F, 12F, 9F, 15F)
                .texOffs(0, 75).addBox(-8F, 4F, -7F, 11F, 4F, 14F)
                .texOffs(80, 75).addBox(-8F, 4F, -8F, 12F, 1F, 16F)
                .texOffs(40, 108).addBox(-5F, -7F, -5F, 8F, 2F, 10F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_plate_spire_r = p_plate_r.addOrReplaceChild("plate_spire_r", CubeListBuilder.create()
                .texOffs(226, 108).addBox(-1.5F, -5F, -1.5F, 3F, 5F, 3F)
                .texOffs(10, 126).addBox(-1.0F, -7F, -1.0F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(-1F, -7F, 0.0F, 0.0F, 0.0F, -0.2443F));
        PartDefinition p_plate_spire_r2 = p_plate_r.addOrReplaceChild("plate_spire_r2", CubeListBuilder.create()
                .texOffs(206, 120).addBox(-1.0F, -3F, -1.0F, 2F, 3F, 2F)
                .texOffs(66, 126).addBox(-0.5F, -5F, -0.5F, 1F, 2F, 1F),
                PartPose.offsetAndRotation(1.5F, -6F, 3F, -0.1745F, 0.0F, 0.1396F));
        PartDefinition p_veins_arm_r = p_arm_r.addOrReplaceChild("veins_arm_r", CubeListBuilder.create()
                .texOffs(246, 108).addBox(0.0F, -5F, 0.0F, 1F, 6F, 1F)
                .texOffs(214, 120).addBox(-1F, 1F, 0.0F, 1F, 4F, 1F)
                .texOffs(120, 120).addBox(-4.2F, -5F, 3.8F, 1F, 5F, 1F),
                PartPose.offsetAndRotation(0.0F, 10F, -3.8F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_weapon = p_arm_r.addOrReplaceChild("weapon", CubeListBuilder.create()
                .texOffs(90, 120).addBox(-1F, -1.5F, 4F, 2F, 3F, 3F)
                .texOffs(116, 108).addBox(-0.5F, -0.5F, -6F, 1F, 1F, 10F)
                .texOffs(222, 75).addBox(-1.5F, -7F, -8F, 3F, 14F, 2F)
                .texOffs(188, 120).addBox(-1F, -9F, -8.5F, 2F, 2F, 3F)
                .texOffs(188, 120).addBox(-1F, 7F, -8.5F, 2F, 2F, 3F)
                .texOffs(138, 108).addBox(-1F, -3.5F, -12F, 2F, 7F, 4F)
                .texOffs(0, 0).addBox(-0.5F, -4F, -50F, 1F, 8F, 38F)
                .texOffs(168, 108).addBox(-0.5F, -3F, -54F, 1F, 6F, 4F),
                PartPose.offsetAndRotation(1F, 20F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_blade_edge = p_weapon.addOrReplaceChild("blade_edge", CubeListBuilder.create()
                .texOffs(78, 0).addBox(-0.5F, -4.5F, -22F, 1F, 1F, 41F)
                .texOffs(78, 0).addBox(-0.5F, 3.5F, -22F, 1F, 1F, 41F)
                .texOffs(120, 120).addBox(-0.5F, -2.5F, -27F, 1F, 5F, 1F)
                .texOffs(54, 126).addBox(-1F, -1F, 19.4F, 2F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -28F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_l = p_body.addOrReplaceChild("arm_l", CubeListBuilder.create()
                .texOffs(114, 46).addBox(-3F, 4F, -3.5F, 6F, 13F, 7F)
                .texOffs(166, 120).addBox(-2.5F, 9F, 3.5F, 5F, 4F, 1F)
                .texOffs(158, 93).addBox(-3.5F, 12F, -4F, 7F, 6F, 8F)
                .texOffs(34, 93).addBox(-4F, 17F, -4.5F, 8F, 6F, 9F)
                .texOffs(236, 120).addBox(-4F, 19F, -5.5F, 8F, 3F, 1F),
                PartPose.offsetAndRotation(14F, -18F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_plate_l = p_arm_l.addOrReplaceChild("plate_l", CubeListBuilder.create()
                .texOffs(60, 46).addBox(-5F, -5F, -7.5F, 12F, 9F, 15F)
                .texOffs(0, 75).addBox(-3F, 4F, -7F, 11F, 4F, 14F)
                .texOffs(80, 75).addBox(-4F, 4F, -8F, 12F, 1F, 16F)
                .texOffs(40, 108).addBox(-3F, -7F, -5F, 8F, 2F, 10F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_plate_spire_l = p_plate_l.addOrReplaceChild("plate_spire_l", CubeListBuilder.create()
                .texOffs(226, 108).addBox(-1.5F, -5F, -1.5F, 3F, 5F, 3F)
                .texOffs(10, 126).addBox(-1.0F, -7F, -1.0F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(1F, -7F, 0.0F, 0.0F, 0.0F, 0.2443F));
        PartDefinition p_plate_spire_l2 = p_plate_l.addOrReplaceChild("plate_spire_l2", CubeListBuilder.create()
                .texOffs(206, 120).addBox(-1.0F, -3F, -1.0F, 2F, 3F, 2F)
                .texOffs(66, 126).addBox(-0.5F, -5F, -0.5F, 1F, 2F, 1F),
                PartPose.offsetAndRotation(-1.5F, -6F, 3F, -0.1745F, 0.0F, -0.1396F));
        PartDefinition p_veins_arm_l = p_arm_l.addOrReplaceChild("veins_arm_l", CubeListBuilder.create()
                .texOffs(246, 108).addBox(-1F, -5F, 0.0F, 1F, 6F, 1F)
                .texOffs(214, 120).addBox(0.0F, 1F, 0.0F, 1F, 4F, 1F)
                .texOffs(120, 120).addBox(3.2F, -5F, 3.8F, 1F, 5F, 1F),
                PartPose.offsetAndRotation(0.0F, 10F, -3.8F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    /** Os du modèle cuit, rangés par indice. */
    public static ModelPart[] parts(ModelPart root) {
        ModelPart[] parts = new ModelPart[NAMES.length];
        parts[0] = root.getChild("root");
        parts[1] = root.getChild("root").getChild("leg_r");
        parts[2] = root.getChild("root").getChild("leg_r").getChild("veins_leg_r");
        parts[3] = root.getChild("root").getChild("leg_l");
        parts[4] = root.getChild("root").getChild("leg_l").getChild("veins_leg_l");
        parts[5] = root.getChild("root").getChild("body");
        parts[6] = root.getChild("root").getChild("body").getChild("head");
        parts[7] = root.getChild("root").getChild("body").getChild("head").getChild("eyes");
        parts[8] = root.getChild("root").getChild("body").getChild("head").getChild("halo");
        parts[9] = root.getChild("root").getChild("body").getChild("head").getChild("halo").getChild("mono_n");
        parts[10] = root.getChild("root").getChild("body").getChild("head").getChild("halo").getChild("mono_ne");
        parts[11] = root.getChild("root").getChild("body").getChild("head").getChild("halo").getChild("mono_nw");
        parts[12] = root.getChild("root").getChild("body").getChild("head").getChild("halo").getChild("mono_e");
        parts[13] = root.getChild("root").getChild("body").getChild("head").getChild("halo").getChild("mono_w");
        parts[14] = root.getChild("root").getChild("body").getChild("head").getChild("halo").getChild("mono_s");
        parts[15] = root.getChild("root").getChild("body").getChild("head").getChild("halo").getChild("halo_glow");
        parts[16] = root.getChild("root").getChild("body").getChild("core");
        parts[17] = root.getChild("root").getChild("body").getChild("cape");
        parts[18] = root.getChild("root").getChild("body").getChild("arm_r");
        parts[19] = root.getChild("root").getChild("body").getChild("arm_r").getChild("plate_r");
        parts[20] = root.getChild("root").getChild("body").getChild("arm_r").getChild("plate_r").getChild("plate_spire_r");
        parts[21] = root.getChild("root").getChild("body").getChild("arm_r").getChild("plate_r").getChild("plate_spire_r2");
        parts[22] = root.getChild("root").getChild("body").getChild("arm_r").getChild("veins_arm_r");
        parts[23] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon");
        parts[24] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon").getChild("blade_edge");
        parts[25] = root.getChild("root").getChild("body").getChild("arm_l");
        parts[26] = root.getChild("root").getChild("body").getChild("arm_l").getChild("plate_l");
        parts[27] = root.getChild("root").getChild("body").getChild("arm_l").getChild("plate_l").getChild("plate_spire_l");
        parts[28] = root.getChild("root").getChild("body").getChild("arm_l").getChild("plate_l").getChild("plate_spire_l2");
        parts[29] = root.getChild("root").getChild("body").getChild("arm_l").getChild("veins_arm_l");
        return parts;
    }
}
