package com.arcadia.dungeon.client.entity.trap;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de collapse_rift. FICHIER GÉNÉRÉ par tools/models/generate_trap_models.py (source Blockbench :
 * art/blockbench/trap_collapse_rift.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class CollapseRiftGeometry {

    public static final int TEXTURE_SIZE = 64;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "body", "crack_glow", "core", "lamp", "rotor", "lamp_mount"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, true, true, true, false, false};

    private CollapseRiftGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(26, 0).addBox(-4F, -1F, -4F, 8F, 1F, 8F)
                .texOffs(28, 20).addBox(-1F, -1F, -7F, 2F, 1F, 3F)
                .texOffs(28, 20).addBox(-1F, -1F, 4F, 2F, 1F, 3F)
                .texOffs(46, 20).addBox(-7F, -1F, -1F, 3F, 1F, 2F)
                .texOffs(46, 20).addBox(4F, -1F, -1F, 3F, 1F, 2F)
                .texOffs(0, 13).addBox(-3F, -2F, -3F, 6F, 1F, 6F)
                .texOffs(60, 13).addBox(-3F, -7F, -3F, 1F, 5F, 1F)
                .texOffs(60, 13).addBox(2F, -7F, 2F, 1F, 5F, 1F)
                .texOffs(60, 13).addBox(2F, -7F, -3F, 1F, 5F, 1F)
                .texOffs(60, 13).addBox(-3F, -7F, 2F, 1F, 5F, 1F)
                .texOffs(0, 20).addBox(-2F, -8F, -2F, 4F, 1F, 4F)
                .texOffs(26, 25).addBox(-0.5F, -9F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_crack_glow = p_body.addOrReplaceChild("crack_glow", CubeListBuilder.create()
                .texOffs(0, 25).addBox(-6F, -1F, -1F, 12F, 1F, 1F)
                .texOffs(0, 0).addBox(-1F, -1F, -6F, 1F, 1F, 12F),
                PartPose.offsetAndRotation(0.0F, -1F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_root.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(48, 13).addBox(-1.5F, -1.5F, -1.5F, 3F, 3F, 3F)
                .texOffs(30, 25).addBox(-0.5F, -2.5F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -4F, 0.0F, 0.0F, -0.7854F, 0.0F));
        PartDefinition p_lamp = p_root.addOrReplaceChild("lamp", CubeListBuilder.create()
                .texOffs(38, 20).addBox(-1F, -2F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, -8F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_rotor = p_root.addOrReplaceChild("rotor", CubeListBuilder.create()
                .texOffs(24, 13).addBox(-3F, 0.0F, -3F, 6F, 1F, 6F),
                PartPose.offsetAndRotation(0.0F, -7F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_lamp_mount = p_root.addOrReplaceChild("lamp_mount", CubeListBuilder.create()
                .texOffs(56, 20).addBox(-1F, -8F, -1F, 2F, 1F, 2F)
                .texOffs(16, 20).addBox(-1.5F, -11F, -1.5F, 3F, 1F, 3F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    /** Os du modèle cuit, rangés par indice. */
    public static ModelPart[] parts(ModelPart root) {
        ModelPart[] parts = new ModelPart[NAMES.length];
        parts[0] = root.getChild("root");
        parts[1] = root.getChild("root").getChild("body");
        parts[2] = root.getChild("root").getChild("body").getChild("crack_glow");
        parts[3] = root.getChild("root").getChild("core");
        parts[4] = root.getChild("root").getChild("lamp");
        parts[5] = root.getChild("root").getChild("rotor");
        parts[6] = root.getChild("root").getChild("lamp_mount");
        return parts;
    }
}
