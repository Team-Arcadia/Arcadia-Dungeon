package com.arcadia.dungeon.client.entity.enemy;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de sanctum_arcanist. FICHIER GÉNÉRÉ par tools/models/generate_enemy_models.py (source Blockbench :
 * art/blockbench/sanctum_arcanist.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class ArcanistGeometry {

    public static final int TEXTURE_SIZE = 128;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "robe", "body", "head", "eyes", "halo", "core", "arm_r", "weapon", "crystal", "arm_l"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, false, true, true, true, false, false, true, false};

    private ArcanistGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_robe = p_root.addOrReplaceChild("robe", CubeListBuilder.create()
                .texOffs(4, 0).addBox(-4F, 0.0F, -3F, 8F, 10F, 6F)
                .texOffs(92, 0).addBox(-4.5F, 10F, -3.5F, 9F, 2F, 7F),
                PartPose.offsetAndRotation(0.0F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(70, 0).addBox(-3.5F, -9F, -2F, 7F, 9F, 4F)
                .texOffs(30, 27).addBox(-3.5F, -2F, -2.5F, 7F, 2F, 5F)
                .texOffs(0, 27).addBox(-4.5F, -10F, -3F, 9F, 3F, 6F),
                PartPose.offsetAndRotation(0.0F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(46, 0).addBox(-3F, -7F, -3F, 6F, 7F, 6F)
                .texOffs(74, 27).addBox(-2F, -9F, -1F, 4F, 2F, 4F)
                .texOffs(94, 27).addBox(-2F, -5F, -4F, 4F, 4F, 1F),
                PartPose.offsetAndRotation(0.0F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_eyes = p_head.addOrReplaceChild("eyes", CubeListBuilder.create()
                .texOffs(20, 36).addBox(-2F, -0.5F, -0.5F, 4F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -3.5F, -4F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_halo = p_head.addOrReplaceChild("halo", CubeListBuilder.create()
                .texOffs(6, 36).addBox(-3F, -4F, -0.5F, 6F, 1F, 1F)
                .texOffs(6, 36).addBox(-3F, 3F, -0.5F, 6F, 1F, 1F)
                .texOffs(70, 27).addBox(-4F, -3F, -0.5F, 1F, 6F, 1F)
                .texOffs(70, 27).addBox(3F, -3F, -0.5F, 1F, 6F, 1F),
                PartPose.offsetAndRotation(0.0F, -5F, 4.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_body.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(0, 36).addBox(-1F, -1F, -0.5F, 2F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, -5F, -2.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_r = p_body.addOrReplaceChild("arm_r", CubeListBuilder.create()
                .texOffs(32, 0).addBox(-1.5F, -1F, -2F, 3F, 11F, 4F)
                .texOffs(54, 27).addBox(-1.5F, 8F, -2.5F, 3F, 2F, 5F)
                .texOffs(120, 27).addBox(-1F, 10F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(-5F, -8F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_weapon = p_arm_r.addOrReplaceChild("weapon", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-0.5F, -15F, -0.5F, 1F, 26F, 1F)
                .texOffs(112, 27).addBox(-1F, 10F, -1F, 2F, 2F, 2F)
                .texOffs(90, 27).addBox(-2F, -20F, -0.5F, 1F, 5F, 1F)
                .texOffs(90, 27).addBox(1F, -20F, -0.5F, 1F, 5F, 1F)
                .texOffs(90, 27).addBox(-0.5F, -20F, -2F, 1F, 5F, 1F)
                .texOffs(90, 27).addBox(-0.5F, -20F, 1F, 1F, 5F, 1F),
                PartPose.offsetAndRotation(0.0F, 11F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_crystal = p_weapon.addOrReplaceChild("crystal", CubeListBuilder.create()
                .texOffs(104, 27).addBox(-1F, -1.5F, -1F, 2F, 3F, 2F),
                PartPose.offsetAndRotation(0.0F, -17.5F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_l = p_body.addOrReplaceChild("arm_l", CubeListBuilder.create()
                .texOffs(32, 0).addBox(-1.5F, -1F, -2F, 3F, 11F, 4F)
                .texOffs(54, 27).addBox(-1.5F, 8F, -2.5F, 3F, 2F, 5F)
                .texOffs(120, 27).addBox(-1F, 10F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(5F, -8F, 0.0F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    /** Os du modèle cuit, rangés par indice. */
    public static ModelPart[] parts(ModelPart root) {
        ModelPart[] parts = new ModelPart[NAMES.length];
        parts[0] = root.getChild("root");
        parts[1] = root.getChild("root").getChild("robe");
        parts[2] = root.getChild("root").getChild("body");
        parts[3] = root.getChild("root").getChild("body").getChild("head");
        parts[4] = root.getChild("root").getChild("body").getChild("head").getChild("eyes");
        parts[5] = root.getChild("root").getChild("body").getChild("head").getChild("halo");
        parts[6] = root.getChild("root").getChild("body").getChild("core");
        parts[7] = root.getChild("root").getChild("body").getChild("arm_r");
        parts[8] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon");
        parts[9] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon").getChild("crystal");
        parts[10] = root.getChild("root").getChild("body").getChild("arm_l");
        return parts;
    }
}
