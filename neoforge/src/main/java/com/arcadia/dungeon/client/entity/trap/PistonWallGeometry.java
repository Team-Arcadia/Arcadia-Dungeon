package com.arcadia.dungeon.client.entity.trap;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de piston_wall. FICHIER GÉNÉRÉ par tools/models/generate_trap_models.py (source Blockbench :
 * art/blockbench/trap_piston_wall.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class PistonWallGeometry {

    public static final int TEXTURE_SIZE = 128;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "body", "housing_cog", "housing_cog_diag", "vent_glow", "core", "lamp", "arm", "head_glow"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, false, true, true, true, false, true};

    private PistonWallGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-8F, -16F, 4F, 16F, 16F, 4F)
                .texOffs(34, 20).addBox(-8F, -18F, 2F, 16F, 2F, 6F)
                .texOffs(30, 32).addBox(-8F, -2F, 2F, 16F, 2F, 2F)
                .texOffs(0, 20).addBox(-5F, -13F, 2F, 10F, 10F, 2F)
                .texOffs(86, 32).addBox(-5F, -16F, 8F, 3F, 3F, 1F)
                .texOffs(106, 0).addBox(-8F, -16F, 8F, 1F, 14F, 1F)
                .texOffs(0, 32).addBox(-8F, -6F, 4F, 4F, 1F, 4F)
                .texOffs(102, 32).addBox(-8F, -9F, 4F, 1F, 3F, 1F)
                .texOffs(102, 32).addBox(-5F, -9F, 7F, 1F, 3F, 1F)
                .texOffs(102, 32).addBox(-5F, -9F, 4F, 1F, 3F, 1F)
                .texOffs(102, 32).addBox(-8F, -9F, 7F, 1F, 3F, 1F)
                .texOffs(16, 37).addBox(-7F, -10F, 5F, 2F, 1F, 2F)
                .texOffs(24, 37).addBox(-6.5F, -11F, 5.5F, 1F, 1F, 1F)
                .texOffs(16, 37).addBox(5F, -17F, 5F, 2F, 1F, 2F)
                .texOffs(66, 32).addBox(4.5F, -20F, 4.5F, 3F, 1F, 3F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_housing_cog = p_body.addOrReplaceChild("housing_cog", CubeListBuilder.create()
                .texOffs(100, 20).addBox(-3F, -3F, 0.0F, 6F, 6F, 1F)
                .texOffs(106, 32).addBox(-4F, -1.0F, 0.0F, 8F, 2F, 1F)
                .texOffs(24, 20).addBox(-1.0F, -4F, 0.0F, 2F, 8F, 1F)
                .texOffs(94, 32).addBox(-1F, -1F, -0.5F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(3F, -8F, 8F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_housing_cog_diag = p_housing_cog.addOrReplaceChild("housing_cog_diag", CubeListBuilder.create()
                .texOffs(0, 37).addBox(-3.5F, -1.0F, 0.0F, 7F, 2F, 1F)
                .texOffs(94, 20).addBox(-1.0F, -3.5F, 0.0F, 2F, 7F, 1F)
                .texOffs(100, 20).addBox(-3F, -3F, 0.0F, 6F, 6F, 1F, new CubeDeformation(-0.01F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.7854F));
        PartDefinition p_vent_glow = p_body.addOrReplaceChild("vent_glow", CubeListBuilder.create()
                .texOffs(30, 20).addBox(-7F, -4F, 0.0F, 1F, 8F, 1F)
                .texOffs(30, 20).addBox(6F, -4F, 0.0F, 1F, 8F, 1F),
                PartPose.offsetAndRotation(0.0F, -8F, 2F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_root.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(78, 32).addBox(-1F, -1F, -1F, 2F, 2F, 2F)
                .texOffs(28, 37).addBox(-0.5F, -1.5F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(-6F, -7F, 6F, 0.0F, -0.7854F, 0.0F));
        PartDefinition p_lamp = p_root.addOrReplaceChild("lamp", CubeListBuilder.create()
                .texOffs(78, 32).addBox(-1F, -2F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(6F, -17F, 6F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm = p_root.addOrReplaceChild("arm", CubeListBuilder.create()
                .texOffs(78, 20).addBox(-2F, -2F, -4F, 4F, 4F, 4F)
                .texOffs(74, 0).addBox(-7F, -7F, -6F, 14F, 14F, 2F)
                .texOffs(40, 0).addBox(-8F, -8F, -7F, 16F, 16F, 1F),
                PartPose.offsetAndRotation(0.0F, -8F, 2F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head_glow = p_arm.addOrReplaceChild("head_glow", CubeListBuilder.create()
                .texOffs(16, 32).addBox(-3F, -2F, -1F, 6F, 4F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -7F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    /** Os du modèle cuit, rangés par indice. */
    public static ModelPart[] parts(ModelPart root) {
        ModelPart[] parts = new ModelPart[NAMES.length];
        parts[0] = root.getChild("root");
        parts[1] = root.getChild("root").getChild("body");
        parts[2] = root.getChild("root").getChild("body").getChild("housing_cog");
        parts[3] = root.getChild("root").getChild("body").getChild("housing_cog").getChild("housing_cog_diag");
        parts[4] = root.getChild("root").getChild("body").getChild("vent_glow");
        parts[5] = root.getChild("root").getChild("core");
        parts[6] = root.getChild("root").getChild("lamp");
        parts[7] = root.getChild("root").getChild("arm");
        parts[8] = root.getChild("root").getChild("arm").getChild("head_glow");
        return parts;
    }
}
