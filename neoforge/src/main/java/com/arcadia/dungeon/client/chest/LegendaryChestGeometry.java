package com.arcadia.dungeon.client.chest;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie du coffre legendary. FICHIER GÉNÉRÉ par tools/models/generate_chest_models.py (source Blockbench :
 * art/blockbench/chest_legendary.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class LegendaryChestGeometry {

    public static final int TEXTURE_SIZE = 128;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "body", "lock_dial", "dial_glow", "lock_gear_r", "lock_gear_r_diag", "lock_gear_l", "lock_gear_l_diag", "lid", "gem", "latch_r", "latch_l", "crest", "crest_seat", "inner", "side_gear_r", "side_gear_r_diag", "side_gear_r_hubglow", "side_gear_l", "side_gear_l_diag", "side_gear_l_hubglow", "coin", "fly_gear", "fly_gear_diag"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, true, false, false, false, false, false, true, false, false, true, false, true, false, false, true, false, false, true, false, false, false};

    private LegendaryChestGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 19).addBox(-9F, -1F, -8F, 18F, 1F, 16F)
                .texOffs(0, 0).addBox(-7F, -8F, -6F, 14F, 7F, 12F)
                .texOffs(24, 70).addBox(-7F, -11F, -6F, 14F, 3F, 1F)
                .texOffs(24, 70).addBox(-7F, -11F, 5F, 14F, 3F, 1F)
                .texOffs(52, 36).addBox(-7F, -11F, -5F, 1F, 3F, 10F)
                .texOffs(52, 36).addBox(6F, -11F, -5F, 1F, 3F, 10F)
                .texOffs(76, 75).addBox(-6F, -10F, -7F, 12F, 1F, 1F)
                .texOffs(76, 75).addBox(-6F, -2F, -7F, 12F, 1F, 1F)
                .texOffs(76, 75).addBox(-6F, -10F, 6F, 12F, 1F, 1F)
                .texOffs(76, 75).addBox(-6F, -2F, 6F, 12F, 1F, 1F)
                .texOffs(52, 51).addBox(-8F, -10F, -5F, 1F, 1F, 10F)
                .texOffs(52, 51).addBox(-8F, -2F, -5F, 1F, 1F, 10F)
                .texOffs(68, 63).addBox(-4F, -11F, -8F, 8F, 6F, 1F)
                .texOffs(52, 51).addBox(7F, -10F, -5F, 1F, 1F, 10F)
                .texOffs(52, 51).addBox(7F, -2F, -5F, 1F, 1F, 10F)
                .texOffs(0, 51).addBox(-8F, -11F, 5F, 2F, 10F, 2F)
                .texOffs(0, 70).addBox(-9F, -2F, 5F, 3F, 2F, 3F)
                .texOffs(0, 51).addBox(6F, -11F, 5F, 2F, 10F, 2F)
                .texOffs(0, 70).addBox(6F, -2F, 5F, 3F, 2F, 3F)
                .texOffs(0, 51).addBox(-8F, -11F, -7F, 2F, 10F, 2F)
                .texOffs(0, 70).addBox(-9F, -2F, -8F, 3F, 2F, 3F)
                .texOffs(0, 51).addBox(6F, -11F, -7F, 2F, 10F, 2F)
                .texOffs(0, 70).addBox(6F, -2F, -8F, 3F, 2F, 3F)
                .texOffs(120, 51).addBox(-5F, -9F, -7F, 2F, 7F, 1F)
                .texOffs(120, 51).addBox(3F, -9F, -7F, 2F, 7F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_lock_dial = p_root.addOrReplaceChild("lock_dial", CubeListBuilder.create()
                .texOffs(72, 70).addBox(-1.5F, -1.5F, -1F, 3F, 3F, 1F),
                PartPose.offsetAndRotation(0.0F, -8F, -8F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_dial_glow = p_lock_dial.addOrReplaceChild("dial_glow", CubeListBuilder.create()
                .texOffs(0, 78).addBox(-0.5F, -0.5F, -1.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_lock_gear_r = p_root.addOrReplaceChild("lock_gear_r", CubeListBuilder.create()
                .texOffs(120, 70).addBox(-1.0F, -1.0F, 0.0F, 2F, 2F, 1F)
                .texOffs(102, 75).addBox(-2.0F, -0.5F, 0.0F, 4F, 1F, 1F)
                .texOffs(20, 70).addBox(-0.5F, -2.0F, 0.0F, 1F, 4F, 1F)
                .texOffs(80, 70).addBox(-1.0F, -1.0F, -0.5F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(-3.5F, -6.5F, -9F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_lock_gear_r_diag = p_lock_gear_r.addOrReplaceChild("lock_gear_r_diag", CubeListBuilder.create()
                .texOffs(112, 75).addBox(-1.5F, -0.5F, 0.0F, 3F, 1F, 1F)
                .texOffs(110, 70).addBox(-0.5F, -1.5F, 0.0F, 1F, 3F, 1F)
                .texOffs(120, 70).addBox(-1.0F, -1.0F, 0.0F, 2F, 2F, 1F, new CubeDeformation(-0.01F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.7854F));
        PartDefinition p_lock_gear_l = p_root.addOrReplaceChild("lock_gear_l", CubeListBuilder.create()
                .texOffs(120, 70).addBox(-1.0F, -1.0F, 0.0F, 2F, 2F, 1F)
                .texOffs(102, 75).addBox(-2.0F, -0.5F, 0.0F, 4F, 1F, 1F)
                .texOffs(20, 70).addBox(-0.5F, -2.0F, 0.0F, 1F, 4F, 1F)
                .texOffs(80, 70).addBox(-1.0F, -1.0F, -0.5F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(3.5F, -6.5F, -9F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_lock_gear_l_diag = p_lock_gear_l.addOrReplaceChild("lock_gear_l_diag", CubeListBuilder.create()
                .texOffs(112, 75).addBox(-1.5F, -0.5F, 0.0F, 3F, 1F, 1F)
                .texOffs(110, 70).addBox(-0.5F, -1.5F, 0.0F, 1F, 3F, 1F)
                .texOffs(120, 70).addBox(-1.0F, -1.0F, 0.0F, 2F, 2F, 1F, new CubeDeformation(-0.01F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.7854F));
        PartDefinition p_lid = p_root.addOrReplaceChild("lid", CubeListBuilder.create()
                .texOffs(68, 19).addBox(-8F, -2F, -14F, 16F, 2F, 14F)
                .texOffs(8, 75).addBox(-8F, -1F, -15F, 16F, 1F, 1F)
                .texOffs(42, 75).addBox(-8F, -1F, 0.0F, 16F, 1F, 1F)
                .texOffs(74, 36).addBox(-8F, -4F, -12F, 16F, 2F, 10F)
                .texOffs(0, 63).addBox(-8F, -5F, -10F, 16F, 1F, 6F)
                .texOffs(54, 70).addBox(-2F, -3F, -15.5F, 4F, 3F, 1F)
                .texOffs(52, 0).addBox(-5F, -3F, -14.5F, 2F, 3F, 15F)
                .texOffs(26, 36).addBox(-5F, -5F, -12.5F, 2F, 3F, 11F)
                .texOffs(92, 51).addBox(-5F, -6F, -10.5F, 2F, 2F, 7F)
                .texOffs(52, 0).addBox(3F, -3F, -14.5F, 2F, 3F, 15F)
                .texOffs(26, 36).addBox(3F, -5F, -12.5F, 2F, 3F, 11F)
                .texOffs(92, 51).addBox(3F, -6F, -10.5F, 2F, 2F, 7F)
                .texOffs(0, 36).addBox(-9F, -3F, -13F, 1F, 3F, 12F)
                .texOffs(74, 51).addBox(-9F, -5F, -11F, 1F, 2F, 8F)
                .texOffs(0, 36).addBox(8F, -3F, -13F, 1F, 3F, 12F)
                .texOffs(74, 51).addBox(8F, -5F, -11F, 1F, 2F, 8F),
                PartPose.offsetAndRotation(0.0F, -11F, 7F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_gem = p_lid.addOrReplaceChild("gem", CubeListBuilder.create()
                .texOffs(114, 70).addBox(-1F, -1.0F, -1F, 2F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, -1.5F, -15F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_latch_r = p_lid.addOrReplaceChild("latch_r", CubeListBuilder.create()
                .texOffs(104, 70).addBox(-1F, 0.0F, -0.5F, 2F, 3F, 1F),
                PartPose.offsetAndRotation(-3F, -1F, -15.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_latch_l = p_lid.addOrReplaceChild("latch_l", CubeListBuilder.create()
                .texOffs(104, 70).addBox(-1F, 0.0F, -0.5F, 2F, 3F, 1F),
                PartPose.offsetAndRotation(3F, -1F, -15.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_crest = p_lid.addOrReplaceChild("crest", CubeListBuilder.create()
                .texOffs(12, 70).addBox(-1.0F, -3F, -1.0F, 2F, 3F, 2F)
                .texOffs(0, 78).addBox(-0.5F, -4F, -0.5F, 1F, 1F, 1F)
                .texOffs(0, 78).addBox(-0.5F, -5F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -6F, -7F, 0.0F, -0.7854F, 0.0F));
        PartDefinition p_crest_seat = p_lid.addOrReplaceChild("crest_seat", CubeListBuilder.create()
                .texOffs(44, 63).addBox(-3F, -1F, -3F, 6F, 1F, 6F)
                .texOffs(0, 75).addBox(2F, -3F, -3F, 1F, 2F, 1F)
                .texOffs(0, 75).addBox(-3F, -3F, -3F, 1F, 2F, 1F)
                .texOffs(0, 75).addBox(2F, -3F, 2F, 1F, 2F, 1F)
                .texOffs(0, 75).addBox(-3F, -3F, 2F, 1F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, -5F, -7F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_inner = p_root.addOrReplaceChild("inner", CubeListBuilder.create()
                .texOffs(8, 51).addBox(-6F, -1F, -5F, 12F, 1F, 10F),
                PartPose.offsetAndRotation(0.0F, -8F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_side_gear_r = p_root.addOrReplaceChild("side_gear_r", CubeListBuilder.create()
                .texOffs(110, 51).addBox(-1F, -2.0F, -2F, 1F, 4F, 4F)
                .texOffs(86, 63).addBox(-1F, -0.5F, -3F, 1F, 1F, 6F)
                .texOffs(100, 63).addBox(-1F, -3.0F, -0.5F, 1F, 6F, 1F)
                .texOffs(88, 70).addBox(-1.5F, -1.0F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(-8F, -6.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_side_gear_r_diag = p_side_gear_r.addOrReplaceChild("side_gear_r_diag", CubeListBuilder.create()
                .texOffs(104, 63).addBox(-1F, -0.5F, -2.5F, 1F, 1F, 5F)
                .texOffs(116, 63).addBox(-1F, -2.5F, -0.5F, 1F, 5F, 1F)
                .texOffs(110, 51).addBox(-1F, -2.0F, -2F, 1F, 4F, 4F, new CubeDeformation(-0.01F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.7854F, 0.0F, 0.0F));
        PartDefinition p_side_gear_r_hubglow = p_side_gear_r.addOrReplaceChild("side_gear_r_hubglow", CubeListBuilder.create()
                .texOffs(96, 70).addBox(-1.5F, -1.0F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_side_gear_l = p_root.addOrReplaceChild("side_gear_l", CubeListBuilder.create()
                .texOffs(110, 51).addBox(-1F, -2.0F, -2F, 1F, 4F, 4F)
                .texOffs(86, 63).addBox(-1F, -0.5F, -3F, 1F, 1F, 6F)
                .texOffs(100, 63).addBox(-1F, -3.0F, -0.5F, 1F, 6F, 1F)
                .texOffs(88, 70).addBox(-1.5F, -1.0F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(9F, -6.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_side_gear_l_diag = p_side_gear_l.addOrReplaceChild("side_gear_l_diag", CubeListBuilder.create()
                .texOffs(104, 63).addBox(-1F, -0.5F, -2.5F, 1F, 1F, 5F)
                .texOffs(116, 63).addBox(-1F, -2.5F, -0.5F, 1F, 5F, 1F)
                .texOffs(110, 51).addBox(-1F, -2.0F, -2F, 1F, 4F, 4F, new CubeDeformation(-0.01F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.7854F, 0.0F, 0.0F));
        PartDefinition p_side_gear_l_hubglow = p_side_gear_l.addOrReplaceChild("side_gear_l_hubglow", CubeListBuilder.create()
                .texOffs(96, 70).addBox(-1.5F, -1.0F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_coin = p_root.addOrReplaceChild("coin", CubeListBuilder.create()
                .texOffs(64, 70).addBox(-1.5F, -1.5F, -0.5F, 3F, 3F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_fly_gear = p_root.addOrReplaceChild("fly_gear", CubeListBuilder.create()
                .texOffs(120, 70).addBox(-1F, -1F, 0.0F, 2F, 2F, 1F)
                .texOffs(112, 75).addBox(-1.5F, -0.5F, 0.0F, 3F, 1F, 1F)
                .texOffs(110, 70).addBox(-0.5F, -1.5F, 0.0F, 1F, 3F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -0.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_fly_gear_diag = p_fly_gear.addOrReplaceChild("fly_gear_diag", CubeListBuilder.create()
                .texOffs(120, 75).addBox(-1.0F, -0.5F, 0.0F, 2F, 1F, 1F)
                .texOffs(4, 75).addBox(-0.5F, -1.0F, 0.0F, 1F, 2F, 1F)
                .texOffs(120, 70).addBox(-1F, -1F, 0.0F, 2F, 2F, 1F, new CubeDeformation(-0.01F)),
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
        parts[14] = root.getChild("root").getChild("inner");
        parts[15] = root.getChild("root").getChild("side_gear_r");
        parts[16] = root.getChild("root").getChild("side_gear_r").getChild("side_gear_r_diag");
        parts[17] = root.getChild("root").getChild("side_gear_r").getChild("side_gear_r_hubglow");
        parts[18] = root.getChild("root").getChild("side_gear_l");
        parts[19] = root.getChild("root").getChild("side_gear_l").getChild("side_gear_l_diag");
        parts[20] = root.getChild("root").getChild("side_gear_l").getChild("side_gear_l_hubglow");
        parts[21] = root.getChild("root").getChild("coin");
        parts[22] = root.getChild("root").getChild("fly_gear");
        parts[23] = root.getChild("root").getChild("fly_gear").getChild("fly_gear_diag");
        return parts;
    }
}
