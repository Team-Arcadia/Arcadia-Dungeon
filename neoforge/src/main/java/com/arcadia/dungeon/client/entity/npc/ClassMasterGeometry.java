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
    public static final String[] NAMES = {"root", "leg_r", "leg_l", "body", "head", "sigils", "sigil_guardian", "sigil_mage", "sigil_engineer", "sigil_hunter", "class_gems", "sheath", "arm_r", "weapon", "sword_runes", "arm_l"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, false, false, false, true, true, true, true, true, false, false, false, true, false};

    private ClassMasterGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_r = p_root.addOrReplaceChild("leg_r", CubeListBuilder.create()
                .texOffs(36, 20).addBox(-1.25F, 0.0F, -2F, 3F, 6F, 4F)
                .texOffs(20, 20).addBox(-1.25F, 7F, -2.5F, 3F, 5F, 5F)
                .texOffs(0, 30).addBox(-1.75F, 6F, -3F, 4F, 1F, 6F)
                .texOffs(20, 42).addBox(-1.25F, 11F, -3.5F, 3F, 1F, 1F),
                PartPose.offsetAndRotation(-2.25F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_l = p_root.addOrReplaceChild("leg_l", CubeListBuilder.create()
                .texOffs(36, 20).addBox(-1.75F, 0.0F, -2F, 3F, 6F, 4F)
                .texOffs(20, 20).addBox(-1.75F, 7F, -2.5F, 3F, 5F, 5F)
                .texOffs(0, 30).addBox(-2.25F, 6F, -3F, 4F, 1F, 6F)
                .texOffs(20, 42).addBox(-1.75F, 11F, -3.5F, 3F, 1F, 1F),
                PartPose.offsetAndRotation(2.25F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(94, 20).addBox(-4.5F, -1F, -2.5F, 9F, 2F, 5F)
                .texOffs(50, 37).addBox(-1F, -1F, -3.5F, 2F, 2F, 1F)
                .texOffs(22, 0).addBox(-4F, -10F, -2.5F, 8F, 9F, 5F)
                .texOffs(36, 30).addBox(-3.5F, -9F, -3F, 7F, 6F, 1F)
                .texOffs(80, 20).addBox(-2F, 0.0F, -3F, 4F, 7F, 1F)
                .texOffs(0, 0).addBox(-5F, -10F, 2.5F, 10F, 19F, 1F)
                .texOffs(64, 37).addBox(-5.5F, 9F, 2.5F, 11F, 1F, 1F)
                .texOffs(50, 20).addBox(-4.5F, -11F, -3F, 9F, 2F, 6F),
                PartPose.offsetAndRotation(0.0F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(48, 0).addBox(-3F, -7F, -3F, 6F, 7F, 6F)
                .texOffs(94, 0).addBox(-3.5F, -8F, -3.5F, 7F, 3F, 7F)
                .texOffs(66, 30).addBox(-3.5F, -6F, 2.5F, 7F, 5F, 1F)
                .texOffs(30, 37).addBox(-1F, -10F, 0.0F, 2F, 2F, 2F)
                .texOffs(8, 37).addBox(-1.5F, -9F, -0.5F, 3F, 1F, 3F)
                .texOffs(88, 37).addBox(-3.5F, -5F, -3.6F, 7F, 1F, 1F)
                .texOffs(98, 30).addBox(-1F, -5F, 3.5F, 2F, 5F, 1F),
                PartPose.offsetAndRotation(0.0F, -10F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_sigils = p_body.addOrReplaceChild("sigils", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, -20F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_sigil_guardian = p_sigils.addOrReplaceChild("sigil_guardian", CubeListBuilder.create()
                .texOffs(112, 30).addBox(-1F, -1.5F, -1F, 2F, 3F, 2F)
                .texOffs(114, 37).addBox(-2F, -0.5F, -0.5F, 4F, 1F, 1F)
                .texOffs(32, 42).addBox(-0.5F, -2.5F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -8F, 0.0F, -0.7854F, 0.0F));
        PartDefinition p_sigil_mage = p_sigils.addOrReplaceChild("sigil_mage", CubeListBuilder.create()
                .texOffs(0, 37).addBox(-1F, -1.5F, -1F, 2F, 3F, 2F)
                .texOffs(10, 42).addBox(-2F, -0.5F, -0.5F, 4F, 1F, 1F)
                .texOffs(40, 42).addBox(-0.5F, -2.5F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(-8F, 0.0F, 0.0F, 0.0F, -0.7854F, 0.0F));
        PartDefinition p_sigil_engineer = p_sigils.addOrReplaceChild("sigil_engineer", CubeListBuilder.create()
                .texOffs(104, 30).addBox(-1F, -1.5F, -1F, 2F, 3F, 2F)
                .texOffs(104, 37).addBox(-2F, -0.5F, -0.5F, 4F, 1F, 1F)
                .texOffs(28, 42).addBox(-0.5F, -2.5F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 8F, 0.0F, -0.7854F, 0.0F));
        PartDefinition p_sigil_hunter = p_sigils.addOrReplaceChild("sigil_hunter", CubeListBuilder.create()
                .texOffs(120, 30).addBox(-1F, -1.5F, -1F, 2F, 3F, 2F)
                .texOffs(0, 42).addBox(-2F, -0.5F, -0.5F, 4F, 1F, 1F)
                .texOffs(36, 42).addBox(-0.5F, -2.5F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(8F, 0.0F, 0.0F, 0.0F, -0.7854F, 0.0F));
        PartDefinition p_class_gems = p_body.addOrReplaceChild("class_gems", CubeListBuilder.create()
                .texOffs(32, 42).addBox(1F, -1.5F, -0.5F, 1F, 1F, 1F)
                .texOffs(40, 42).addBox(-2F, -1.5F, -0.5F, 1F, 1F, 1F)
                .texOffs(28, 42).addBox(1F, 0.5F, -0.5F, 1F, 1F, 1F)
                .texOffs(36, 42).addBox(-2F, 0.5F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -6F, -3.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_sheath = p_body.addOrReplaceChild("sheath", CubeListBuilder.create()
                .texOffs(72, 0).addBox(0.0F, -1F, -1F, 1F, 10F, 2F)
                .texOffs(20, 37).addBox(-0.5F, 9F, -1.5F, 2F, 1F, 3F),
                PartPose.offsetAndRotation(4.5F, 1F, 0.0F, 0.0F, 0.0F, -0.3491F));
        PartDefinition p_arm_r = p_body.addOrReplaceChild("arm_r", CubeListBuilder.create()
                .texOffs(0, 20).addBox(-2F, -2F, -3F, 4F, 4F, 6F)
                .texOffs(82, 30).addBox(-1.5F, -3F, -2.5F, 3F, 1F, 5F)
                .texOffs(78, 0).addBox(-1.5F, 2F, -1.5F, 3F, 8F, 3F)
                .texOffs(20, 30).addBox(-2F, 6F, -2F, 4F, 3F, 4F)
                .texOffs(52, 30).addBox(-1.5F, 9F, -2F, 3F, 3F, 4F),
                PartPose.offsetAndRotation(-6F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_weapon = p_arm_r.addOrReplaceChild("weapon", CubeListBuilder.create()
                .texOffs(60, 37).addBox(-0.5F, -2F, -0.5F, 1F, 2F, 1F)
                .texOffs(56, 37).addBox(-0.5F, 0.0F, -0.5F, 1F, 2F, 1F)
                .texOffs(38, 37).addBox(-2F, 2F, -1F, 4F, 1F, 2F)
                .texOffs(90, 0).addBox(-0.5F, 3F, -0.5F, 1F, 10F, 1F),
                PartPose.offsetAndRotation(0.0F, 11F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_sword_runes = p_weapon.addOrReplaceChild("sword_runes", CubeListBuilder.create()
                .texOffs(90, 20).addBox(-0.5F, -5F, -0.5F, 1F, 7F, 1F),
                PartPose.offsetAndRotation(0.0F, 10F, -0.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_l = p_body.addOrReplaceChild("arm_l", CubeListBuilder.create()
                .texOffs(0, 20).addBox(-2F, -2F, -3F, 4F, 4F, 6F)
                .texOffs(82, 30).addBox(-1.5F, -3F, -2.5F, 3F, 1F, 5F)
                .texOffs(78, 0).addBox(-1.5F, 2F, -1.5F, 3F, 8F, 3F)
                .texOffs(20, 30).addBox(-2F, 6F, -2F, 4F, 3F, 4F)
                .texOffs(52, 30).addBox(-1.5F, 9F, -2F, 3F, 3F, 4F),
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
        parts[10] = root.getChild("root").getChild("body").getChild("class_gems");
        parts[11] = root.getChild("root").getChild("body").getChild("sheath");
        parts[12] = root.getChild("root").getChild("body").getChild("arm_r");
        parts[13] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon");
        parts[14] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon").getChild("sword_runes");
        parts[15] = root.getChild("root").getChild("body").getChild("arm_l");
        return parts;
    }
}
