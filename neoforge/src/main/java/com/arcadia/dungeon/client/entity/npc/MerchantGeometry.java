package com.arcadia.dungeon.client.entity.npc;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de merchant. FICHIER GÉNÉRÉ par tools/models/generate_npc_models.py (source Blockbench :
 * art/blockbench/merchant.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class MerchantGeometry {

    public static final int TEXTURE_SIZE = 128;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "leg_r", "leg_l", "body", "head", "pack", "lantern", "lantern_glow", "arm_r", "weapon", "arm_l", "scale", "scale_glow"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, false, false, false, false, true, false, false, false, false, true};

    private MerchantGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_r = p_root.addOrReplaceChild("leg_r", CubeListBuilder.create()
                .texOffs(0, 29).addBox(-2.0F, 0.0F, -2F, 4F, 5F, 4F)
                .texOffs(106, 17).addBox(-2.0F, 5F, -2.5F, 4F, 5F, 5F),
                PartPose.offsetAndRotation(-2.5F, -10F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_l = p_root.addOrReplaceChild("leg_l", CubeListBuilder.create()
                .texOffs(0, 29).addBox(-2.0F, 0.0F, -2F, 4F, 5F, 4F)
                .texOffs(106, 17).addBox(-2.0F, 5F, -2.5F, 4F, 5F, 5F),
                PartPose.offsetAndRotation(2.5F, -10F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-5F, -10F, -3.5F, 10F, 10F, 7F)
                .texOffs(24, 17).addBox(-3.5F, -7F, -4F, 7F, 11F, 1F)
                .texOffs(40, 17).addBox(-5.5F, -4F, -4F, 11F, 2F, 8F)
                .texOffs(0, 38).addBox(-4.5F, -10F, -3.7F, 9F, 6F, 1F),
                PartPose.offsetAndRotation(0.0F, -10F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 17).addBox(-3F, -6F, -3F, 6F, 6F, 6F)
                .texOffs(48, 38).addBox(-3F, -2F, -3.5F, 6F, 4F, 1F)
                .texOffs(62, 0).addBox(-6F, -7F, -6F, 12F, 1F, 12F)
                .texOffs(78, 17).addBox(-3.5F, -10F, -3.5F, 7F, 3F, 7F)
                .texOffs(52, 29).addBox(-3.5F, -8F, -3.5F, 7F, 1F, 7F, new CubeDeformation(0.15F)),
                PartPose.offsetAndRotation(0.0F, -10F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_pack = p_body.addOrReplaceChild("pack", CubeListBuilder.create()
                .texOffs(34, 0).addBox(-4.5F, -7F, -1.5F, 9F, 12F, 5F)
                .texOffs(20, 29).addBox(-5F, -1F, -2F, 10F, 2F, 6F)
                .texOffs(80, 29).addBox(-5.5F, -10F, -1F, 11F, 3F, 4F)
                .texOffs(16, 29).addBox(5F, -10F, 0.0F, 1F, 8F, 1F),
                PartPose.offsetAndRotation(0.0F, -6F, 5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_lantern = p_pack.addOrReplaceChild("lantern", CubeListBuilder.create()
                .texOffs(82, 38).addBox(-1.5F, 0.0F, -1.5F, 3F, 1F, 3F)
                .texOffs(70, 38).addBox(-1.5F, 4F, -1.5F, 3F, 1F, 3F),
                PartPose.offsetAndRotation(-6.5F, -6F, 2F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_lantern_glow = p_lantern.addOrReplaceChild("lantern_glow", CubeListBuilder.create()
                .texOffs(62, 38).addBox(-1.0F, -2F, -1F, 2F, 3F, 2F),
                PartPose.offsetAndRotation(0.0F, 3F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_r = p_body.addOrReplaceChild("arm_r", CubeListBuilder.create()
                .texOffs(110, 0).addBox(-1.5F, 0.0F, -2F, 3F, 9F, 4F)
                .texOffs(20, 38).addBox(-1.5F, 7F, -2.5F, 3F, 2F, 5F)
                .texOffs(106, 38).addBox(-1.0F, 9F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(-6.5F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_weapon = p_arm_r.addOrReplaceChild("weapon", CubeListBuilder.create()
                .texOffs(36, 38).addBox(-1.5F, 1F, -1.5F, 3F, 3F, 3F)
                .texOffs(118, 38).addBox(-1.0F, 0.0F, -1F, 2F, 1F, 2F),
                PartPose.offsetAndRotation(0.0F, 11F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_l = p_body.addOrReplaceChild("arm_l", CubeListBuilder.create()
                .texOffs(110, 0).addBox(-1.5F, 0.0F, -2F, 3F, 9F, 4F)
                .texOffs(20, 38).addBox(-1.5F, 7F, -2.5F, 3F, 2F, 5F)
                .texOffs(106, 38).addBox(-1.0F, 9F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(6.5F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_scale = p_arm_l.addOrReplaceChild("scale", CubeListBuilder.create()
                .texOffs(0, 45).addBox(-3.5F, 0.0F, -0.5F, 7F, 1F, 1F)
                .texOffs(94, 38).addBox(-4.5F, 4F, -1.5F, 3F, 1F, 3F)
                .texOffs(94, 38).addBox(1.5F, 4F, -1.5F, 3F, 1F, 3F)
                .texOffs(114, 38).addBox(-4.0F, 1F, -0.5F, 1F, 3F, 1F)
                .texOffs(114, 38).addBox(3.0F, 1F, -0.5F, 1F, 3F, 1F),
                PartPose.offsetAndRotation(0.0F, 10F, -1F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_scale_glow = p_scale.addOrReplaceChild("scale_glow", CubeListBuilder.create()
                .texOffs(16, 45).addBox(-0.5F, -5F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, 5F, 0.0F, 0.0F, 0.0F, 0.0F));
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
        parts[5] = root.getChild("root").getChild("body").getChild("pack");
        parts[6] = root.getChild("root").getChild("body").getChild("pack").getChild("lantern");
        parts[7] = root.getChild("root").getChild("body").getChild("pack").getChild("lantern").getChild("lantern_glow");
        parts[8] = root.getChild("root").getChild("body").getChild("arm_r");
        parts[9] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon");
        parts[10] = root.getChild("root").getChild("body").getChild("arm_l");
        parts[11] = root.getChild("root").getChild("body").getChild("arm_l").getChild("scale");
        parts[12] = root.getChild("root").getChild("body").getChild("arm_l").getChild("scale").getChild("scale_glow");
        return parts;
    }
}
