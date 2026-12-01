package com.arcadia.dungeon.client.chest;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie du coffre epic. FICHIER GÉNÉRÉ par tools/models/generate_chest_models.py (source Blockbench :
 * art/blockbench/chest_epic.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class EpicChestGeometry {

    public static final int TEXTURE_SIZE = 128;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "body", "lock_dial", "dial_glow", "lock_gear_r", "lock_gear_r_diag", "lock_gear_l", "lock_gear_l_diag", "lid", "gem", "latch_r", "latch_l", "crest", "spike_r", "spike_l", "runes", "crest_seat", "inner", "coin", "fly_gear", "fly_gear_diag"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, true, false, false, false, false, false, true, false, false, true, true, true, true, false, true, false, false, false};

    private EpicChestGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 16).addBox(-9F, -1F, -7F, 18F, 1F, 14F)
                .texOffs(0, 0).addBox(-7F, -7F, -5F, 14F, 6F, 10F)
                .texOffs(80, 53).addBox(-7F, -10F, -5F, 14F, 3F, 1F)
                .texOffs(80, 53).addBox(-7F, -10F, 4F, 14F, 3F, 1F)
                .texOffs(44, 31).addBox(-7F, -10F, -4F, 1F, 3F, 8F)
                .texOffs(44, 31).addBox(6F, -10F, -4F, 1F, 3F, 8F)
                .texOffs(0, 62).addBox(-6F, -9F, -6F, 12F, 1F, 1F)
                .texOffs(0, 62).addBox(-6F, -2F, -6F, 12F, 1F, 1F)
                .texOffs(0, 62).addBox(-6F, -9F, 5F, 12F, 1F, 1F)
                .texOffs(0, 62).addBox(-6F, -2F, 5F, 12F, 1F, 1F)
                .texOffs(40, 44).addBox(-8F, -9F, -4F, 1F, 1F, 8F)
                .texOffs(40, 44).addBox(-8F, -2F, -4F, 1F, 1F, 8F)
                .texOffs(72, 44).addBox(-4F, -10F, -7F, 8F, 6F, 1F)
                .texOffs(40, 44).addBox(7F, -9F, -4F, 1F, 1F, 8F)
                .texOffs(40, 44).addBox(7F, -2F, -4F, 1F, 1F, 8F)
                .texOffs(62, 31).addBox(-8F, -10F, 4F, 2F, 9F, 2F)
                .texOffs(56, 53).addBox(-9F, -2F, 4F, 3F, 2F, 3F)
                .texOffs(62, 31).addBox(6F, -10F, 4F, 2F, 9F, 2F)
                .texOffs(56, 53).addBox(6F, -2F, 4F, 3F, 2F, 3F)
                .texOffs(62, 31).addBox(-8F, -10F, -6F, 2F, 9F, 2F)
                .texOffs(56, 53).addBox(-9F, -2F, -7F, 3F, 2F, 3F)
                .texOffs(62, 31).addBox(6F, -10F, -6F, 2F, 9F, 2F)
                .texOffs(56, 53).addBox(6F, -2F, -7F, 3F, 2F, 3F)
                .texOffs(104, 44).addBox(-5F, -8F, -6F, 2F, 6F, 1F)
                .texOffs(104, 44).addBox(3F, -8F, -6F, 2F, 6F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_lock_dial = p_root.addOrReplaceChild("lock_dial", CubeListBuilder.create()
                .texOffs(0, 58).addBox(-1.5F, -1.5F, -1F, 3F, 3F, 1F),
                PartPose.offsetAndRotation(0.0F, -7F, -7F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_dial_glow = p_lock_dial.addOrReplaceChild("dial_glow", CubeListBuilder.create()
                .texOffs(86, 62).addBox(-0.5F, -0.5F, -1.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_lock_gear_r = p_root.addOrReplaceChild("lock_gear_r", CubeListBuilder.create()
                .texOffs(32, 58).addBox(-1.0F, -1.0F, 0.0F, 2F, 2F, 1F)
                .texOffs(52, 62).addBox(-2.0F, -0.5F, 0.0F, 4F, 1F, 1F)
                .texOffs(76, 53).addBox(-0.5F, -2.0F, 0.0F, 1F, 4F, 1F)
                .texOffs(8, 58).addBox(-1.0F, -1.0F, -0.5F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(-3.5F, -5.5F, -8F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_lock_gear_r_diag = p_lock_gear_r.addOrReplaceChild("lock_gear_r_diag", CubeListBuilder.create()
                .texOffs(72, 62).addBox(-1.5F, -0.5F, 0.0F, 3F, 1F, 1F)
                .texOffs(22, 58).addBox(-0.5F, -1.5F, 0.0F, 1F, 3F, 1F)
                .texOffs(32, 58).addBox(-1.0F, -1.0F, 0.0F, 2F, 2F, 1F, new CubeDeformation(-0.01F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.7854F));
        PartDefinition p_lock_gear_l = p_root.addOrReplaceChild("lock_gear_l", CubeListBuilder.create()
                .texOffs(32, 58).addBox(-1.0F, -1.0F, 0.0F, 2F, 2F, 1F)
                .texOffs(52, 62).addBox(-2.0F, -0.5F, 0.0F, 4F, 1F, 1F)
                .texOffs(76, 53).addBox(-0.5F, -2.0F, 0.0F, 1F, 4F, 1F)
                .texOffs(8, 58).addBox(-1.0F, -1.0F, -0.5F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(3.5F, -5.5F, -8F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_lock_gear_l_diag = p_lock_gear_l.addOrReplaceChild("lock_gear_l_diag", CubeListBuilder.create()
                .texOffs(72, 62).addBox(-1.5F, -0.5F, 0.0F, 3F, 1F, 1F)
                .texOffs(22, 58).addBox(-0.5F, -1.5F, 0.0F, 1F, 3F, 1F)
                .texOffs(32, 58).addBox(-1.0F, -1.0F, 0.0F, 2F, 2F, 1F, new CubeDeformation(-0.01F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.7854F));
        PartDefinition p_lid = p_root.addOrReplaceChild("lid", CubeListBuilder.create()
                .texOffs(64, 16).addBox(-8F, -2F, -12F, 16F, 2F, 12F)
                .texOffs(46, 58).addBox(-8F, -1F, -13F, 16F, 1F, 1F)
                .texOffs(80, 58).addBox(-8F, -1F, 0.0F, 16F, 1F, 1F)
                .texOffs(70, 31).addBox(-8F, -4F, -10F, 16F, 2F, 8F)
                .texOffs(0, 53).addBox(-8F, -5F, -8F, 16F, 1F, 4F)
                .texOffs(110, 53).addBox(-2F, -3F, -13.5F, 4F, 3F, 1F)
                .texOffs(48, 0).addBox(-5F, -3F, -12.5F, 2F, 3F, 13F)
                .texOffs(22, 31).addBox(-5F, -5F, -10.5F, 2F, 3F, 9F)
                .texOffs(90, 44).addBox(-5F, -6F, -8.5F, 2F, 2F, 5F)
                .texOffs(48, 0).addBox(3F, -3F, -12.5F, 2F, 3F, 13F)
                .texOffs(22, 31).addBox(3F, -5F, -10.5F, 2F, 3F, 9F)
                .texOffs(90, 44).addBox(3F, -6F, -8.5F, 2F, 2F, 5F)
                .texOffs(0, 31).addBox(-9F, -3F, -11F, 1F, 3F, 10F)
                .texOffs(58, 44).addBox(-9F, -5F, -9F, 1F, 2F, 6F)
                .texOffs(0, 31).addBox(8F, -3F, -11F, 1F, 3F, 10F)
                .texOffs(58, 44).addBox(8F, -5F, -9F, 1F, 2F, 6F),
                PartPose.offsetAndRotation(0.0F, -10F, 6F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_gem = p_lid.addOrReplaceChild("gem", CubeListBuilder.create()
                .texOffs(26, 58).addBox(-1F, -1.0F, -1F, 2F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, -1.5F, -13F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_latch_r = p_lid.addOrReplaceChild("latch_r", CubeListBuilder.create()
                .texOffs(16, 58).addBox(-1F, 0.0F, -0.5F, 2F, 3F, 1F),
                PartPose.offsetAndRotation(-3F, -1F, -13.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_latch_l = p_lid.addOrReplaceChild("latch_l", CubeListBuilder.create()
                .texOffs(16, 58).addBox(-1F, 0.0F, -0.5F, 2F, 3F, 1F),
                PartPose.offsetAndRotation(3F, -1F, -13.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_crest = p_lid.addOrReplaceChild("crest", CubeListBuilder.create()
                .texOffs(68, 53).addBox(-1.0F, -3F, -1.0F, 2F, 3F, 2F)
                .texOffs(86, 62).addBox(-0.5F, -4F, -0.5F, 1F, 1F, 1F)
                .texOffs(86, 62).addBox(-0.5F, -5F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -5F, -6F, 0.0F, -0.7854F, 0.0F));
        PartDefinition p_spike_r = p_lid.addOrReplaceChild("spike_r", CubeListBuilder.create()
                .texOffs(42, 58).addBox(-0.5F, -2F, -0.5F, 1F, 2F, 1F)
                .texOffs(86, 62).addBox(-0.5F, -3F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(-7F, -3F, -2F, 0.0F, -0.5236F, 0.0F));
        PartDefinition p_spike_l = p_lid.addOrReplaceChild("spike_l", CubeListBuilder.create()
                .texOffs(42, 58).addBox(-0.5F, -2F, -0.5F, 1F, 2F, 1F)
                .texOffs(86, 62).addBox(-0.5F, -3F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(7F, -3F, -2F, 0.0F, -1.0472F, 0.0F));
        PartDefinition p_runes = p_lid.addOrReplaceChild("runes", CubeListBuilder.create()
                .texOffs(62, 62).addBox(-7F, -2F, -0.5F, 4F, 1F, 1F)
                .texOffs(62, 62).addBox(3F, -2F, -0.5F, 4F, 1F, 1F)
                .texOffs(26, 62).addBox(-6F, -4.5F, 1.5F, 12F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -12F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_crest_seat = p_lid.addOrReplaceChild("crest_seat", CubeListBuilder.create()
                .texOffs(40, 53).addBox(-2F, -1F, -2F, 4F, 1F, 4F),
                PartPose.offsetAndRotation(0.0F, -5F, -6F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_inner = p_root.addOrReplaceChild("inner", CubeListBuilder.create()
                .texOffs(0, 44).addBox(-6F, -1F, -4F, 12F, 1F, 8F),
                PartPose.offsetAndRotation(0.0F, -7F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_coin = p_root.addOrReplaceChild("coin", CubeListBuilder.create()
                .texOffs(120, 53).addBox(-1.5F, -1.5F, -0.5F, 3F, 3F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_fly_gear = p_root.addOrReplaceChild("fly_gear", CubeListBuilder.create()
                .texOffs(32, 58).addBox(-1F, -1F, 0.0F, 2F, 2F, 1F)
                .texOffs(72, 62).addBox(-1.5F, -0.5F, 0.0F, 3F, 1F, 1F)
                .texOffs(22, 58).addBox(-0.5F, -1.5F, 0.0F, 1F, 3F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -0.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_fly_gear_diag = p_fly_gear.addOrReplaceChild("fly_gear_diag", CubeListBuilder.create()
                .texOffs(80, 62).addBox(-1.0F, -0.5F, 0.0F, 2F, 1F, 1F)
                .texOffs(38, 58).addBox(-0.5F, -1.0F, 0.0F, 1F, 2F, 1F)
                .texOffs(32, 58).addBox(-1F, -1F, 0.0F, 2F, 2F, 1F, new CubeDeformation(-0.01F)),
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
        parts[13] = root.getChild("root").getChild("lid").getChild("spike_r");
        parts[14] = root.getChild("root").getChild("lid").getChild("spike_l");
        parts[15] = root.getChild("root").getChild("lid").getChild("runes");
        parts[16] = root.getChild("root").getChild("lid").getChild("crest_seat");
        parts[17] = root.getChild("root").getChild("inner");
        parts[18] = root.getChild("root").getChild("coin");
        parts[19] = root.getChild("root").getChild("fly_gear");
        parts[20] = root.getChild("root").getChild("fly_gear").getChild("fly_gear_diag");
        return parts;
    }
}
