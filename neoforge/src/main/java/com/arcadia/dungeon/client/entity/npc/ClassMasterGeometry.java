package com.arcadia.dungeon.client.entity.npc;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de class_master. FICHIER GÉNÉRÉ par tools/models/generate_npc_models.py (source Blockbench :
 * art/blockbench/class_master.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class ClassMasterGeometry {

    public static final int TEXTURE_SIZE = 128;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "leg_r", "leg_l", "body", "head", "sigils", "sigil_guardian", "sigil_mage", "sigil_engineer", "sigil_hunter", "arm_r", "weapon", "arm_l"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, false, false, true, true, true, true, true, false, false, false};

    private ClassMasterGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_r = p_root.addOrReplaceChild("leg_r", CubeListBuilder.create()
                .texOffs(48, 19).addBox(-1.25F, 0.0F, -2F, 3F, 6F, 4F)
                .texOffs(76, 0).addBox(-1.25F, 6F, -2.5F, 3F, 6F, 5F),
                PartPose.offsetAndRotation(-2.25F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_l = p_root.addOrReplaceChild("leg_l", CubeListBuilder.create()
                .texOffs(48, 19).addBox(-1.75F, 0.0F, -2F, 3F, 6F, 4F)
                .texOffs(76, 0).addBox(-1.75F, 6F, -2.5F, 3F, 6F, 5F),
                PartPose.offsetAndRotation(2.25F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(92, 19).addBox(-4.5F, -1F, -2.5F, 9F, 2F, 5F)
                .texOffs(22, 0).addBox(-4F, -10F, -2.5F, 8F, 9F, 5F)
                .texOffs(0, 29).addBox(-3.5F, -9F, -3F, 7F, 6F, 1F)
                .texOffs(0, 0).addBox(-5F, -10F, 2.5F, 10F, 18F, 1F)
                .texOffs(62, 19).addBox(-4.5F, -11F, -3F, 9F, 2F, 6F),
                PartPose.offsetAndRotation(0.0F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(52, 0).addBox(-3F, -7F, -3F, 6F, 7F, 6F)
                .texOffs(0, 19).addBox(-3.5F, -8F, -3.5F, 7F, 3F, 7F)
                .texOffs(30, 29).addBox(-3.5F, -6F, 2.5F, 7F, 5F, 1F)
                .texOffs(98, 29).addBox(-3.5F, -5F, -3.6F, 7F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -10F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_sigils = p_body.addOrReplaceChild("sigils", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, -20F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_sigil_guardian = p_sigils.addOrReplaceChild("sigil_guardian", CubeListBuilder.create()
                .texOffs(54, 29).addBox(-1F, -1F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -8F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_sigil_mage = p_sigils.addOrReplaceChild("sigil_mage", CubeListBuilder.create()
                .texOffs(70, 29).addBox(-1F, -1F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(-8F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_sigil_engineer = p_sigils.addOrReplaceChild("sigil_engineer", CubeListBuilder.create()
                .texOffs(46, 29).addBox(-1F, -1F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 8F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_sigil_hunter = p_sigils.addOrReplaceChild("sigil_hunter", CubeListBuilder.create()
                .texOffs(62, 29).addBox(-1F, -1F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(8F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_r = p_body.addOrReplaceChild("arm_r", CubeListBuilder.create()
                .texOffs(28, 19).addBox(-2F, -2F, -3F, 4F, 4F, 6F)
                .texOffs(92, 0).addBox(-1.5F, 2F, -1.5F, 3F, 8F, 3F)
                .texOffs(16, 29).addBox(-1.5F, 9F, -2F, 3F, 3F, 4F),
                PartPose.offsetAndRotation(-6F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_weapon = p_arm_r.addOrReplaceChild("weapon", CubeListBuilder.create()
                .texOffs(94, 29).addBox(-0.5F, -2F, -0.5F, 1F, 2F, 1F)
                .texOffs(90, 29).addBox(-0.5F, 0.0F, -0.5F, 1F, 2F, 1F)
                .texOffs(78, 29).addBox(-2F, 2F, -1F, 4F, 1F, 2F)
                .texOffs(48, 0).addBox(-0.5F, 3F, -0.5F, 1F, 13F, 1F),
                PartPose.offsetAndRotation(0.0F, 11F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_l = p_body.addOrReplaceChild("arm_l", CubeListBuilder.create()
                .texOffs(28, 19).addBox(-2F, -2F, -3F, 4F, 4F, 6F)
                .texOffs(92, 0).addBox(-1.5F, 2F, -1.5F, 3F, 8F, 3F)
                .texOffs(16, 29).addBox(-1.5F, 9F, -2F, 3F, 3F, 4F),
                PartPose.offsetAndRotation(6F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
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
        parts[5] = root.getChild("root").getChild("body").getChild("sigils");
        parts[6] = root.getChild("root").getChild("body").getChild("sigils").getChild("sigil_guardian");
        parts[7] = root.getChild("root").getChild("body").getChild("sigils").getChild("sigil_mage");
        parts[8] = root.getChild("root").getChild("body").getChild("sigils").getChild("sigil_engineer");
        parts[9] = root.getChild("root").getChild("body").getChild("sigils").getChild("sigil_hunter");
        parts[10] = root.getChild("root").getChild("body").getChild("arm_r");
        parts[11] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon");
        parts[12] = root.getChild("root").getChild("body").getChild("arm_l");
        return parts;
    }
}
