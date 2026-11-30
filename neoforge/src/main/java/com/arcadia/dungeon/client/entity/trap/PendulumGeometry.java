package com.arcadia.dungeon.client.entity.trap;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de pendulum. FICHIER GÉNÉRÉ par tools/models/generate_trap_models.py (source Blockbench :
 * art/blockbench/trap_pendulum.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class PendulumGeometry {

    public static final int TEXTURE_SIZE = 128;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "body", "core", "lamp", "beam", "arm", "edge_glow"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, true, true, false, false, true};

    private PendulumGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 46).addBox(-4F, -7F, 0.0F, 8F, 7F, 5F)
                .texOffs(44, 46).addBox(-5F, -8F, -1F, 10F, 1F, 7F)
                .texOffs(118, 46).addBox(-5F, -6F, 1F, 1F, 4F, 3F)
                .texOffs(94, 46).addBox(-3F, -9F, -1F, 6F, 1F, 6F)
                .texOffs(26, 58).addBox(-3F, -14F, -1F, 1F, 5F, 1F)
                .texOffs(26, 58).addBox(2F, -14F, 4F, 1F, 5F, 1F)
                .texOffs(30, 58).addBox(-2F, -15F, 0.0F, 4F, 1F, 4F)
                .texOffs(98, 58).addBox(3F, -9F, 3F, 2F, 1F, 2F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_root.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(78, 46).addBox(-2F, -2F, -2F, 4F, 4F, 4F)
                .texOffs(90, 58).addBox(-1F, -3F, -1F, 2F, 1F, 2F),
                PartPose.offsetAndRotation(0.0F, -11F, 2F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_lamp = p_root.addOrReplaceChild("lamp", CubeListBuilder.create()
                .texOffs(82, 58).addBox(-1F, -2F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(4F, -9F, 4F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_beam = p_root.addOrReplaceChild("beam", CubeListBuilder.create()
                .texOffs(46, 58).addBox(-8F, -1F, -1F, 16F, 2F, 2F)
                .texOffs(26, 46).addBox(-8F, -3F, -3F, 3F, 6F, 6F)
                .texOffs(26, 46).addBox(5F, -3F, -3F, 3F, 6F, 6F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm = p_beam.addOrReplaceChild("arm", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-1F, 0.0F, -1F, 2F, 44F, 2F)
                .texOffs(0, 58).addBox(-2F, 24F, -2F, 4F, 2F, 4F)
                .texOffs(8, 0).addBox(-1F, 44F, -9F, 2F, 6F, 18F)
                .texOffs(16, 58).addBox(-1F, 45F, -12F, 2F, 3F, 3F)
                .texOffs(16, 58).addBox(-1F, 45F, 9F, 2F, 3F, 3F)
                .texOffs(84, 0).addBox(-2F, 43F, -6F, 4F, 2F, 12F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_edge_glow = p_arm.addOrReplaceChild("edge_glow", CubeListBuilder.create()
                .texOffs(48, 0).addBox(-1F, 0.0F, -8F, 2F, 1F, 16F),
                PartPose.offsetAndRotation(0.0F, 50F, 0.0F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    /** Os du modèle cuit, rangés par indice. */
    public static ModelPart[] parts(ModelPart root) {
        ModelPart[] parts = new ModelPart[NAMES.length];
        parts[0] = root.getChild("root");
        parts[1] = root.getChild("root").getChild("body");
        parts[2] = root.getChild("root").getChild("core");
        parts[3] = root.getChild("root").getChild("lamp");
        parts[4] = root.getChild("root").getChild("beam");
        parts[5] = root.getChild("root").getChild("beam").getChild("arm");
        parts[6] = root.getChild("root").getChild("beam").getChild("arm").getChild("edge_glow");
        return parts;
    }
}
