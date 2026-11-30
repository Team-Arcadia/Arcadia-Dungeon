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
    public static final String[] NAMES = {"root", "body", "vent_glow", "core", "lamp", "arm", "head_glow"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, true, true, true, false, true};

    private PistonWallGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-8F, -16F, 4F, 16F, 16F, 4F)
                .texOffs(28, 20).addBox(-8F, -18F, 2F, 16F, 2F, 6F)
                .texOffs(0, 32).addBox(-8F, -2F, 2F, 16F, 2F, 2F)
                .texOffs(0, 20).addBox(-5F, -13F, 2F, 10F, 10F, 2F)
                .texOffs(88, 20).addBox(-8F, -6F, 4F, 4F, 1F, 4F)
                .texOffs(44, 32).addBox(-8F, -9F, 4F, 1F, 3F, 1F)
                .texOffs(44, 32).addBox(-5F, -9F, 7F, 1F, 3F, 1F)
                .texOffs(48, 32).addBox(-7F, -10F, 5F, 2F, 1F, 2F)
                .texOffs(48, 32).addBox(5F, -17F, 5F, 2F, 1F, 2F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_vent_glow = p_body.addOrReplaceChild("vent_glow", CubeListBuilder.create()
                .texOffs(24, 20).addBox(-7F, -4F, 0.0F, 1F, 8F, 1F)
                .texOffs(24, 20).addBox(6F, -4F, 0.0F, 1F, 8F, 1F),
                PartPose.offsetAndRotation(0.0F, -8F, 2F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_root.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(36, 32).addBox(-1F, -1F, -1F, 2F, 2F, 2F)
                .texOffs(56, 32).addBox(-1F, -2F, -1F, 2F, 1F, 2F),
                PartPose.offsetAndRotation(-6F, -7F, 6F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_lamp = p_root.addOrReplaceChild("lamp", CubeListBuilder.create()
                .texOffs(36, 32).addBox(-1F, -2F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(6F, -17F, 6F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm = p_root.addOrReplaceChild("arm", CubeListBuilder.create()
                .texOffs(72, 20).addBox(-2F, -2F, -4F, 4F, 4F, 4F)
                .texOffs(74, 0).addBox(-7F, -7F, -6F, 14F, 14F, 2F)
                .texOffs(40, 0).addBox(-8F, -8F, -7F, 16F, 16F, 1F),
                PartPose.offsetAndRotation(0.0F, -8F, 2F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head_glow = p_arm.addOrReplaceChild("head_glow", CubeListBuilder.create()
                .texOffs(104, 20).addBox(-3F, -2F, -1F, 6F, 4F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -7F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    /** Os du modèle cuit, rangés par indice. */
    public static ModelPart[] parts(ModelPart root) {
        ModelPart[] parts = new ModelPart[NAMES.length];
        parts[0] = root.getChild("root");
        parts[1] = root.getChild("root").getChild("body");
        parts[2] = root.getChild("root").getChild("body").getChild("vent_glow");
        parts[3] = root.getChild("root").getChild("core");
        parts[4] = root.getChild("root").getChild("lamp");
        parts[5] = root.getChild("root").getChild("arm");
        parts[6] = root.getChild("root").getChild("arm").getChild("head_glow");
        return parts;
    }
}
