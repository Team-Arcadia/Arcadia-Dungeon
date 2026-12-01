package com.arcadia.dungeon.client.chest;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie du coffre boss. FICHIER GÉNÉRÉ par tools/models/generate_chest_models.py (source Blockbench :
 * art/blockbench/chest_boss.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class BossChestGeometry {

    public static final int TEXTURE_SIZE = 256;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "body", "lock_dial", "dial_glow", "lock_gear_r", "lock_gear_r_diag", "lock_gear_l", "lock_gear_l_diag", "lid", "gem", "latch_r", "latch_l", "crest", "crest_seat", "spike_r", "spike_l", "inner", "side_gear_r", "side_gear_r_diag", "side_gear_r_hubglow", "side_gear_l", "side_gear_l_diag", "side_gear_l_hubglow", "back_gear", "back_gear_diag", "back_gear_hubglow", "coin", "fly_gear", "fly_gear_diag"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, true, false, false, false, false, false, true, false, false, true, false, true, true, true, false, false, true, false, false, true, false, false, true, false, false, false};

    private BossChestGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(118, 0).addBox(-13F, -1F, -10F, 26F, 1F, 20F)
                .texOffs(0, 0).addBox(-11F, -11F, -8F, 22F, 10F, 16F)
                .texOffs(0, 73).addBox(-11F, -14F, -8F, 22F, 3F, 1F)
                .texOffs(0, 73).addBox(-11F, -14F, 7F, 22F, 3F, 1F)
                .texOffs(152, 26).addBox(-11F, -14F, -7F, 1F, 3F, 14F)
                .texOffs(152, 26).addBox(10F, -14F, -7F, 1F, 3F, 14F)
                .texOffs(50, 77).addBox(-10F, -13F, -9F, 20F, 1F, 1F)
                .texOffs(50, 77).addBox(-10F, -2F, -9F, 20F, 1F, 1F)
                .texOffs(50, 77).addBox(-10F, -13F, 8F, 20F, 1F, 1F)
                .texOffs(50, 77).addBox(-10F, -2F, 8F, 20F, 1F, 1F)
                .texOffs(144, 46).addBox(-12F, -13F, -7F, 1F, 1F, 14F)
                .texOffs(144, 46).addBox(-12F, -2F, -7F, 1F, 1F, 14F)
                .texOffs(186, 62).addBox(-4F, -14F, -10F, 8F, 6F, 1F)
                .texOffs(144, 46).addBox(11F, -13F, -7F, 1F, 1F, 14F)
                .texOffs(144, 46).addBox(11F, -2F, -7F, 1F, 1F, 14F)
                .texOffs(174, 46).addBox(-12F, -14F, 7F, 2F, 13F, 2F)
                .texOffs(218, 62).addBox(-13F, -2F, 7F, 3F, 2F, 3F)
                .texOffs(174, 46).addBox(10F, -14F, 7F, 2F, 13F, 2F)
                .texOffs(218, 62).addBox(10F, -2F, 7F, 3F, 2F, 3F)
                .texOffs(174, 46).addBox(-12F, -14F, -9F, 2F, 13F, 2F)
                .texOffs(218, 62).addBox(-13F, -2F, -10F, 3F, 2F, 3F)
                .texOffs(174, 46).addBox(10F, -14F, -9F, 2F, 13F, 2F)
                .texOffs(218, 62).addBox(10F, -2F, -10F, 3F, 2F, 3F)
                .texOffs(74, 62).addBox(-9F, -12F, -9F, 2F, 10F, 1F)
                .texOffs(74, 62).addBox(7F, -12F, -9F, 2F, 10F, 1F)
                .texOffs(204, 62).addBox(-3F, -7F, -9F, 6F, 4F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_lock_dial = p_root.addOrReplaceChild("lock_dial", CubeListBuilder.create()
                .texOffs(64, 73).addBox(-1.5F, -1.5F, -1F, 3F, 3F, 1F),
                PartPose.offsetAndRotation(0.0F, -11F, -10F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_dial_glow = p_lock_dial.addOrReplaceChild("dial_glow", CubeListBuilder.create()
                .texOffs(116, 77).addBox(-0.5F, -0.5F, -1.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_lock_gear_r = p_root.addOrReplaceChild("lock_gear_r", CubeListBuilder.create()
                .texOffs(162, 73).addBox(-1.0F, -1F, 0.0F, 2F, 2F, 1F)
                .texOffs(92, 77).addBox(-2.0F, -0.5F, 0.0F, 4F, 1F, 1F)
                .texOffs(238, 62).addBox(-0.5F, -2F, 0.0F, 1F, 4F, 1F)
                .texOffs(72, 73).addBox(-1.0F, -1F, -0.5F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(-3.5F, -9F, -11F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_lock_gear_r_diag = p_lock_gear_r.addOrReplaceChild("lock_gear_r_diag", CubeListBuilder.create()
                .texOffs(102, 77).addBox(-1.5F, -0.5F, 0.0F, 3F, 1F, 1F)
                .texOffs(102, 73).addBox(-0.5F, -1.5F, 0.0F, 1F, 3F, 1F)
                .texOffs(162, 73).addBox(-1.0F, -1F, 0.0F, 2F, 2F, 1F, new CubeDeformation(-0.01F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.7854F));
        PartDefinition p_lock_gear_l = p_root.addOrReplaceChild("lock_gear_l", CubeListBuilder.create()
                .texOffs(162, 73).addBox(-1.0F, -1F, 0.0F, 2F, 2F, 1F)
                .texOffs(92, 77).addBox(-2.0F, -0.5F, 0.0F, 4F, 1F, 1F)
                .texOffs(238, 62).addBox(-0.5F, -2F, 0.0F, 1F, 4F, 1F)
                .texOffs(72, 73).addBox(-1.0F, -1F, -0.5F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(3.5F, -9F, -11F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_lock_gear_l_diag = p_lock_gear_l.addOrReplaceChild("lock_gear_l_diag", CubeListBuilder.create()
                .texOffs(102, 77).addBox(-1.5F, -0.5F, 0.0F, 3F, 1F, 1F)
                .texOffs(102, 73).addBox(-0.5F, -1.5F, 0.0F, 1F, 3F, 1F)
                .texOffs(162, 73).addBox(-1.0F, -1F, 0.0F, 2F, 2F, 1F, new CubeDeformation(-0.01F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.7854F));
        PartDefinition p_lid = p_root.addOrReplaceChild("lid", CubeListBuilder.create()
                .texOffs(0, 26).addBox(-12F, -2F, -18F, 24F, 2F, 18F)
                .texOffs(176, 73).addBox(-12F, -1F, -19F, 24F, 1F, 1F)
                .texOffs(0, 77).addBox(-12F, -1F, 0.0F, 24F, 1F, 1F)
                .texOffs(0, 46).addBox(-12F, -4F, -16F, 24F, 2F, 14F)
                .texOffs(0, 62).addBox(-12F, -5F, -14F, 24F, 1F, 10F)
                .texOffs(46, 73).addBox(-2F, -3F, -19.5F, 4F, 3F, 1F)
                .texOffs(76, 0).addBox(-9F, -3F, -18.5F, 2F, 3F, 19F)
                .texOffs(118, 26).addBox(-9F, -5F, -16.5F, 2F, 3F, 15F)
                .texOffs(208, 46).addBox(-9F, -6F, -14.5F, 2F, 2F, 11F)
                .texOffs(76, 0).addBox(7F, -3F, -18.5F, 2F, 3F, 19F)
                .texOffs(118, 26).addBox(7F, -5F, -16.5F, 2F, 3F, 15F)
                .texOffs(208, 46).addBox(7F, -6F, -14.5F, 2F, 2F, 11F)
                .texOffs(84, 26).addBox(-13F, -3F, -17F, 1F, 3F, 16F)
                .texOffs(182, 46).addBox(-13F, -5F, -15F, 1F, 2F, 12F)
                .texOffs(84, 26).addBox(12F, -3F, -17F, 1F, 3F, 16F)
                .texOffs(182, 46).addBox(12F, -5F, -15F, 1F, 2F, 12F),
                PartPose.offsetAndRotation(0.0F, -14F, 9F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_gem = p_lid.addOrReplaceChild("gem", CubeListBuilder.create()
                .texOffs(156, 73).addBox(-1F, -1.0F, -1F, 2F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, -1.5F, -19F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_latch_r = p_lid.addOrReplaceChild("latch_r", CubeListBuilder.create()
                .texOffs(96, 73).addBox(-1F, 0.0F, -0.5F, 2F, 3F, 1F),
                PartPose.offsetAndRotation(-3F, -1F, -19.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_latch_l = p_lid.addOrReplaceChild("latch_l", CubeListBuilder.create()
                .texOffs(96, 73).addBox(-1F, 0.0F, -0.5F, 2F, 3F, 1F),
                PartPose.offsetAndRotation(3F, -1F, -19.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_crest = p_lid.addOrReplaceChild("crest", CubeListBuilder.create()
                .texOffs(150, 62).addBox(-1.5F, -5F, -1.5F, 3F, 5F, 3F)
                .texOffs(148, 73).addBox(-1.0F, -6F, -1.0F, 2F, 1F, 2F)
                .texOffs(116, 77).addBox(-0.5F, -7F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -6F, -9F, 0.0F, -0.7854F, 0.0F));
        PartDefinition p_crest_seat = p_lid.addOrReplaceChild("crest_seat", CubeListBuilder.create()
                .texOffs(162, 62).addBox(-3F, -1F, -3F, 6F, 1F, 6F)
                .texOffs(168, 73).addBox(2F, -3F, -3F, 1F, 2F, 1F)
                .texOffs(168, 73).addBox(-3F, -3F, -3F, 1F, 2F, 1F)
                .texOffs(168, 73).addBox(2F, -3F, 2F, 1F, 2F, 1F)
                .texOffs(168, 73).addBox(-3F, -3F, 2F, 1F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, -5F, -9F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_spike_r = p_lid.addOrReplaceChild("spike_r", CubeListBuilder.create()
                .texOffs(230, 62).addBox(-1.0F, -3F, -1.0F, 2F, 3F, 2F)
                .texOffs(120, 77).addBox(-0.5F, -4F, -0.5F, 1F, 1F, 1F)
                .texOffs(120, 77).addBox(-0.5F, -5F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(-10F, -3F, -9F, 0.0F, -0.5236F, 0.0F));
        PartDefinition p_spike_l = p_lid.addOrReplaceChild("spike_l", CubeListBuilder.create()
                .texOffs(230, 62).addBox(-1.0F, -3F, -1.0F, 2F, 3F, 2F)
                .texOffs(120, 77).addBox(-0.5F, -4F, -0.5F, 1F, 1F, 1F)
                .texOffs(120, 77).addBox(-0.5F, -5F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(10F, -3F, -9F, 0.0F, -1.0472F, 0.0F));
        PartDefinition p_inner = p_root.addOrReplaceChild("inner", CubeListBuilder.create()
                .texOffs(76, 46).addBox(-10F, -1F, -7F, 20F, 1F, 14F),
                PartPose.offsetAndRotation(0.0F, -11F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_side_gear_r = p_root.addOrReplaceChild("side_gear_r", CubeListBuilder.create()
                .texOffs(234, 46).addBox(-1F, -3.0F, -3F, 1F, 6F, 6F)
                .texOffs(80, 62).addBox(-1F, -1.0F, -4F, 1F, 2F, 8F)
                .texOffs(104, 62).addBox(-1F, -4.0F, -1.0F, 1F, 8F, 2F)
                .texOffs(80, 73).addBox(-1.5F, -1.0F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(-12F, -7.5F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_side_gear_r_diag = p_side_gear_r.addOrReplaceChild("side_gear_r_diag", CubeListBuilder.create()
                .texOffs(128, 62).addBox(-1F, -1.0F, -3.5F, 1F, 2F, 7F)
                .texOffs(144, 62).addBox(-1F, -3.5F, -1.0F, 1F, 7F, 2F)
                .texOffs(234, 46).addBox(-1F, -3.0F, -3F, 1F, 6F, 6F, new CubeDeformation(-0.01F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.7854F, 0.0F, 0.0F));
        PartDefinition p_side_gear_r_hubglow = p_side_gear_r.addOrReplaceChild("side_gear_r_hubglow", CubeListBuilder.create()
                .texOffs(88, 73).addBox(-1.5F, -1.0F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_side_gear_l = p_root.addOrReplaceChild("side_gear_l", CubeListBuilder.create()
                .texOffs(234, 46).addBox(-1F, -3.0F, -3F, 1F, 6F, 6F)
                .texOffs(80, 62).addBox(-1F, -1.0F, -4F, 1F, 2F, 8F)
                .texOffs(104, 62).addBox(-1F, -4.0F, -1.0F, 1F, 8F, 2F)
                .texOffs(80, 73).addBox(-1.5F, -1.0F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(13F, -7.5F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_side_gear_l_diag = p_side_gear_l.addOrReplaceChild("side_gear_l_diag", CubeListBuilder.create()
                .texOffs(128, 62).addBox(-1F, -1.0F, -3.5F, 1F, 2F, 7F)
                .texOffs(144, 62).addBox(-1F, -3.5F, -1.0F, 1F, 7F, 2F)
                .texOffs(234, 46).addBox(-1F, -3.0F, -3F, 1F, 6F, 6F, new CubeDeformation(-0.01F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.7854F, 0.0F, 0.0F));
        PartDefinition p_side_gear_l_hubglow = p_side_gear_l.addOrReplaceChild("side_gear_l_hubglow", CubeListBuilder.create()
                .texOffs(88, 73).addBox(-1.5F, -1.0F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_back_gear = p_root.addOrReplaceChild("back_gear", CubeListBuilder.create()
                .texOffs(110, 62).addBox(-4F, -4.0F, 0.0F, 8F, 8F, 1F)
                .texOffs(106, 73).addBox(-5F, -1.0F, 0.0F, 10F, 2F, 1F)
                .texOffs(68, 62).addBox(-1.0F, -5.0F, 0.0F, 2F, 10F, 1F)
                .texOffs(80, 73).addBox(-1F, -1.0F, -0.5F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, -8.0F, 10F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_back_gear_diag = p_back_gear.addOrReplaceChild("back_gear_diag", CubeListBuilder.create()
                .texOffs(128, 73).addBox(-4.5F, -1.0F, 0.0F, 9F, 2F, 1F)
                .texOffs(98, 62).addBox(-1.0F, -4.5F, 0.0F, 2F, 9F, 1F)
                .texOffs(110, 62).addBox(-4F, -4.0F, 0.0F, 8F, 8F, 1F, new CubeDeformation(-0.01F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.7854F));
        PartDefinition p_back_gear_hubglow = p_back_gear.addOrReplaceChild("back_gear_hubglow", CubeListBuilder.create()
                .texOffs(88, 73).addBox(-1F, -1.0F, -0.5F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_coin = p_root.addOrReplaceChild("coin", CubeListBuilder.create()
                .texOffs(56, 73).addBox(-1.5F, -1.5F, -0.5F, 3F, 3F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_fly_gear = p_root.addOrReplaceChild("fly_gear", CubeListBuilder.create()
                .texOffs(162, 73).addBox(-1F, -1F, 0.0F, 2F, 2F, 1F)
                .texOffs(102, 77).addBox(-1.5F, -0.5F, 0.0F, 3F, 1F, 1F)
                .texOffs(102, 73).addBox(-0.5F, -1.5F, 0.0F, 1F, 3F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -0.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_fly_gear_diag = p_fly_gear.addOrReplaceChild("fly_gear_diag", CubeListBuilder.create()
                .texOffs(110, 77).addBox(-1.0F, -0.5F, 0.0F, 2F, 1F, 1F)
                .texOffs(172, 73).addBox(-0.5F, -1.0F, 0.0F, 1F, 2F, 1F)
                .texOffs(162, 73).addBox(-1F, -1F, 0.0F, 2F, 2F, 1F, new CubeDeformation(-0.01F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.7854F));
        return LayerDefinition.create(mesh, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    /** Os du modèle cuit, rangés par indice. */
    public static ModelPart[] parts(ModelPart root) {
        ModelPart[] parts = new ModelPart[NAMES.length];
        parts[0] = root.getChild("root");
        parts[1] = root.getChild("root").getChild("body");
        parts[2] = root.getChild("root").getChild("lock_dial");
        parts[3] = root.getChild("root").getChild("lock_dial").getChild("dial_glow");
        parts[4] = root.getChild("root").getChild("lock_gear_r");
        parts[5] = root.getChild("root").getChild("lock_gear_r").getChild("lock_gear_r_diag");
        parts[6] = root.getChild("root").getChild("lock_gear_l");
        parts[7] = root.getChild("root").getChild("lock_gear_l").getChild("lock_gear_l_diag");
        parts[8] = root.getChild("root").getChild("lid");
        parts[9] = root.getChild("root").getChild("lid").getChild("gem");
        parts[10] = root.getChild("root").getChild("lid").getChild("latch_r");
        parts[11] = root.getChild("root").getChild("lid").getChild("latch_l");
        parts[12] = root.getChild("root").getChild("lid").getChild("crest");
        parts[13] = root.getChild("root").getChild("lid").getChild("crest_seat");
        parts[14] = root.getChild("root").getChild("lid").getChild("spike_r");
        parts[15] = root.getChild("root").getChild("lid").getChild("spike_l");
        parts[16] = root.getChild("root").getChild("inner");
        parts[17] = root.getChild("root").getChild("side_gear_r");
        parts[18] = root.getChild("root").getChild("side_gear_r").getChild("side_gear_r_diag");
        parts[19] = root.getChild("root").getChild("side_gear_r").getChild("side_gear_r_hubglow");
        parts[20] = root.getChild("root").getChild("side_gear_l");
        parts[21] = root.getChild("root").getChild("side_gear_l").getChild("side_gear_l_diag");
        parts[22] = root.getChild("root").getChild("side_gear_l").getChild("side_gear_l_hubglow");
        parts[23] = root.getChild("root").getChild("back_gear");
        parts[24] = root.getChild("root").getChild("back_gear").getChild("back_gear_diag");
        parts[25] = root.getChild("root").getChild("back_gear").getChild("back_gear_hubglow");
        parts[26] = root.getChild("root").getChild("coin");
        parts[27] = root.getChild("root").getChild("fly_gear");
        parts[28] = root.getChild("root").getChild("fly_gear").getChild("fly_gear_diag");
        return parts;
    }
}
