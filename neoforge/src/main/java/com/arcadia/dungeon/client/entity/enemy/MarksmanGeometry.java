package com.arcadia.dungeon.client.entity.enemy;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de sanctum_marksman. FICHIER GÉNÉRÉ par tools/models/generate_enemy_models.py (source Blockbench :
 * art/blockbench/sanctum_marksman.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class MarksmanGeometry {

    public static final int TEXTURE_SIZE = 128;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "leg_r", "leg_l", "body", "head", "eyes", "quiver_glow", "bandolier", "band_bolts", "arm_r", "weapon", "bolt_glow", "crank", "crank_diag", "arm_l"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, false, false, true, true, false, true, false, false, true, false, false, false};

    private MarksmanGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_r = p_root.addOrReplaceChild("leg_r", CubeListBuilder.create()
                .texOffs(32, 14).addBox(-1.5F, 0.0F, -1.5F, 3F, 6F, 3F)
                .texOffs(72, 30).addBox(-1F, 4F, -2.5F, 2F, 2F, 1F)
                .texOffs(18, 14).addBox(-1.5F, 7F, -2F, 3F, 5F, 4F)
                .texOffs(24, 24).addBox(-2F, 6F, -2.5F, 4F, 1F, 5F)
                .texOffs(44, 34).addBox(-1.5F, 11F, -3F, 3F, 1F, 1F),
                PartPose.offsetAndRotation(-2F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_l = p_root.addOrReplaceChild("leg_l", CubeListBuilder.create()
                .texOffs(32, 14).addBox(-1.5F, 0.0F, -1.5F, 3F, 6F, 3F)
                .texOffs(72, 30).addBox(-1F, 4F, -2.5F, 2F, 2F, 1F)
                .texOffs(18, 14).addBox(-1.5F, 7F, -2F, 3F, 5F, 4F)
                .texOffs(24, 24).addBox(-2F, 6F, -2.5F, 4F, 1F, 5F)
                .texOffs(44, 34).addBox(-1.5F, 11F, -3F, 3F, 1F, 1F),
                PartPose.offsetAndRotation(2F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(50, 0).addBox(-3.5F, -9F, -2F, 7F, 9F, 4F)
                .texOffs(0, 14).addBox(-3.5F, 0.0F, 1F, 7F, 8F, 2F)
                .texOffs(44, 14).addBox(-3.5F, 0.0F, -2F, 1F, 6F, 3F)
                .texOffs(44, 14).addBox(2.5F, 0.0F, -2F, 1F, 6F, 3F)
                .texOffs(0, 24).addBox(-3.5F, 0.0F, -2.5F, 7F, 1F, 5F)
                .texOffs(84, 30).addBox(-3F, 1F, -3F, 2F, 2F, 1F)
                .texOffs(94, 0).addBox(-3F, -10F, 2F, 3F, 9F, 2F)
                .texOffs(100, 24).addBox(-3.5F, -10F, 1.5F, 4F, 1F, 3F)
                .texOffs(84, 0).addBox(0.0F, -9F, 2.5F, 4F, 12F, 1F),
                PartPose.offsetAndRotation(0.0F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(26, 0).addBox(-3F, -7F, -3F, 6F, 7F, 6F)
                .texOffs(62, 24).addBox(-2F, -7F, 2F, 4F, 2F, 3F)
                .texOffs(0, 30).addBox(-1F, -6F, 5F, 2F, 2F, 2F)
                .texOffs(36, 30).addBox(-3F, -2F, -3.5F, 6F, 2F, 1F)
                .texOffs(50, 30).addBox(-2F, -3F, -4F, 4F, 2F, 1F)
                .texOffs(52, 14).addBox(-3.5F, -4.5F, -3.5F, 7F, 1F, 7F)
                .texOffs(66, 30).addBox(0.0F, -5F, -4.5F, 2F, 2F, 1F)
                .texOffs(60, 30).addBox(-2F, -5F, -4.5F, 2F, 2F, 1F)
                .texOffs(18, 30).addBox(-3.5F, -6F, -4F, 7F, 1F, 2F),
                PartPose.offsetAndRotation(0.0F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_eyes = p_head.addOrReplaceChild("eyes", CubeListBuilder.create()
                .texOffs(78, 30).addBox(-1F, -1F, -1F, 2F, 2F, 1F),
                PartPose.offsetAndRotation(-1F, -4F, -4F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_quiver_glow = p_body.addOrReplaceChild("quiver_glow", CubeListBuilder.create()
                .texOffs(78, 30).addBox(-1.0F, -2F, -0.5F, 2F, 2F, 1F)
                .texOffs(96, 30).addBox(-0.5F, -3F, 0.5F, 1F, 2F, 1F),
                PartPose.offsetAndRotation(-1.5F, -10F, 3F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_bandolier = p_body.addOrReplaceChild("bandolier", CubeListBuilder.create()
                .texOffs(0, 34).addBox(-5F, -0.5F, -0.5F, 10F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -4.5F, -2.5F, 0.0F, 0.0F, -0.6109F));
        PartDefinition p_band_bolts = p_bandolier.addOrReplaceChild("band_bolts", CubeListBuilder.create()
                .texOffs(52, 34).addBox(2.5F, -0.5F, -1F, 1F, 1F, 1F)
                .texOffs(52, 34).addBox(0.0F, -0.5F, -1F, 1F, 1F, 1F)
                .texOffs(52, 34).addBox(-2.5F, -0.5F, -1F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -0.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_r = p_body.addOrReplaceChild("arm_r", CubeListBuilder.create()
                .texOffs(72, 0).addBox(-1.5F, 0.0F, -1.5F, 3F, 10F, 3F)
                .texOffs(94, 14).addBox(-1.5F, -1F, -2F, 3F, 3F, 4F)
                .texOffs(80, 14).addBox(-1.5F, 6F, -2F, 3F, 4F, 4F),
                PartPose.offsetAndRotation(-5F, -8F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_weapon = p_arm_r.addOrReplaceChild("weapon", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-0.5F, -1F, -11F, 1F, 2F, 12F)
                .texOffs(42, 24).addBox(-1F, -1F, 0.0F, 2F, 3F, 3F)
                .texOffs(52, 24).addBox(-1F, -4F, -8F, 2F, 3F, 3F)
                .texOffs(86, 24).addBox(-0.5F, -3F, -4F, 1F, 1F, 4F)
                .texOffs(100, 30).addBox(-6F, -1F, -11F, 12F, 1F, 1F)
                .texOffs(90, 30).addBox(-6F, -1F, -10F, 1F, 1F, 2F)
                .texOffs(90, 30).addBox(5F, -1F, -10F, 1F, 1F, 2F)
                .texOffs(22, 34).addBox(-5F, -1F, -8F, 10F, 1F, 1F, new CubeDeformation(-0.35F)),
                PartPose.offsetAndRotation(0.0F, 10F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_bolt_glow = p_weapon.addOrReplaceChild("bolt_glow", CubeListBuilder.create()
                .texOffs(104, 0).addBox(-0.5F, -1F, -7F, 1F, 1F, 9F)
                .texOffs(52, 34).addBox(-0.5F, -2F, 0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -1F, -5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_crank = p_weapon.addOrReplaceChild("crank", CubeListBuilder.create()
                .texOffs(8, 30).addBox(-1F, -1.0F, -1F, 1F, 2F, 2F)
                .texOffs(76, 24).addBox(-1F, -0.5F, -2F, 1F, 1F, 4F)
                .texOffs(96, 24).addBox(-1F, -2.0F, -0.5F, 1F, 4F, 1F),
                PartPose.offsetAndRotation(-1F, 1.5F, -4F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_crank_diag = p_crank.addOrReplaceChild("crank_diag", CubeListBuilder.create()
                .texOffs(114, 24).addBox(-1F, -0.5F, -1.5F, 1F, 1F, 3F)
                .texOffs(14, 30).addBox(-1F, -1.5F, -0.5F, 1F, 3F, 1F)
                .texOffs(8, 30).addBox(-1F, -1.0F, -1F, 1F, 2F, 2F, new CubeDeformation(-0.01F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.7854F, 0.0F, 0.0F));
        PartDefinition p_arm_l = p_body.addOrReplaceChild("arm_l", CubeListBuilder.create()
                .texOffs(72, 0).addBox(-1.5F, 0.0F, -1.5F, 3F, 10F, 3F)
                .texOffs(94, 14).addBox(-1.5F, -1F, -2F, 3F, 3F, 4F)
                .texOffs(80, 14).addBox(-1.5F, 6F, -2F, 3F, 4F, 4F),
                PartPose.offsetAndRotation(5F, -8F, 0.0F, 0.0F, 0.0F, 0.0F));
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
        parts[6] = root.getChild("root").getChild("body").getChild("quiver_glow");
        parts[7] = root.getChild("root").getChild("body").getChild("bandolier");
        parts[8] = root.getChild("root").getChild("body").getChild("bandolier").getChild("band_bolts");
        parts[9] = root.getChild("root").getChild("body").getChild("arm_r");
        parts[10] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon");
        parts[11] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon").getChild("bolt_glow");
        parts[12] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon").getChild("crank");
        parts[13] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon").getChild("crank").getChild("crank_diag");
        parts[14] = root.getChild("root").getChild("body").getChild("arm_l");
        return parts;
    }
}
