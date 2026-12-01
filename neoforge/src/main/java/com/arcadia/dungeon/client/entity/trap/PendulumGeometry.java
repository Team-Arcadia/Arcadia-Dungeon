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
    public static final String[] NAMES = {"root", "body", "box_cog", "box_cog_diag", "core", "lamp", "beam", "arm", "edge_glow"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, false, true, true, false, false, true};

    private PendulumGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 46).addBox(-4F, -7F, 0.0F, 8F, 7F, 5F)
                .texOffs(44, 46).addBox(-5F, -8F, -1F, 10F, 1F, 7F)
                .texOffs(38, 58).addBox(-5F, -6F, 1F, 1F, 4F, 3F)
                .texOffs(88, 46).addBox(-4.5F, -3F, -0.5F, 9F, 1F, 6F)
                .texOffs(0, 58).addBox(-3F, -9F, -1F, 6F, 1F, 6F)
                .texOffs(104, 58).addBox(-3F, -14F, -1F, 1F, 5F, 1F)
                .texOffs(104, 58).addBox(2F, -14F, 4F, 1F, 5F, 1F)
                .texOffs(104, 58).addBox(2F, -14F, -1F, 1F, 5F, 1F)
                .texOffs(104, 58).addBox(-3F, -14F, 4F, 1F, 5F, 1F)
                .texOffs(108, 58).addBox(-2F, -15F, 0.0F, 4F, 1F, 4F)
                .texOffs(72, 65).addBox(-0.5F, -16F, 1.5F, 1F, 1F, 1F)
                .texOffs(64, 65).addBox(3F, -9F, 3F, 2F, 1F, 2F)
                .texOffs(36, 65).addBox(2.5F, -12F, 2.5F, 3F, 1F, 3F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_box_cog = p_body.addOrReplaceChild("box_cog", CubeListBuilder.create()
                .texOffs(78, 46).addBox(-1F, -2F, -2.0F, 1F, 4F, 4F)
                .texOffs(24, 58).addBox(-1F, -0.5F, -3.0F, 1F, 1F, 6F)
                .texOffs(46, 58).addBox(-1F, -3F, -0.5F, 1F, 6F, 1F)
                .texOffs(48, 65).addBox(-1.5F, -1F, -1.0F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(4F, -4F, 2.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_box_cog_diag = p_box_cog.addOrReplaceChild("box_cog_diag", CubeListBuilder.create()
                .texOffs(66, 58).addBox(-1F, -0.5F, -2.5F, 1F, 1F, 5F)
                .texOffs(100, 58).addBox(-1F, -2.5F, -0.5F, 1F, 5F, 1F)
                .texOffs(78, 46).addBox(-1F, -2F, -2.0F, 1F, 4F, 4F, new CubeDeformation(-0.01F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.7854F, 0.0F, 0.0F));
        PartDefinition p_core = p_root.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(78, 58).addBox(-1.5F, -1.5F, -1.5F, 3F, 3F, 3F)
                .texOffs(76, 65).addBox(-0.5F, -2.5F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -11F, 2F, 0.0F, -0.7854F, 0.0F));
        PartDefinition p_lamp = p_root.addOrReplaceChild("lamp", CubeListBuilder.create()
                .texOffs(56, 65).addBox(-1F, -2F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(4F, -9F, 4F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_beam = p_root.addOrReplaceChild("beam", CubeListBuilder.create()
                .texOffs(0, 65).addBox(-8F, -1F, -1F, 16F, 2F, 2F)
                .texOffs(26, 46).addBox(-8F, -3F, -3F, 3F, 6F, 6F)
                .texOffs(26, 46).addBox(5F, -3F, -3F, 3F, 6F, 6F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm = p_beam.addOrReplaceChild("arm", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-1F, 0.0F, -1F, 2F, 44F, 2F)
                .texOffs(50, 58).addBox(-2F, 24F, -2F, 4F, 2F, 4F)
                .texOffs(8, 0).addBox(-1F, 44F, -9F, 2F, 6F, 18F)
                .texOffs(90, 58).addBox(-1F, 45F, -12F, 2F, 3F, 3F)
                .texOffs(90, 58).addBox(-1F, 45F, 9F, 2F, 3F, 3F)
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
        parts[2] = root.getChild("root").getChild("body").getChild("box_cog");
        parts[3] = root.getChild("root").getChild("body").getChild("box_cog").getChild("box_cog_diag");
        parts[4] = root.getChild("root").getChild("core");
        parts[5] = root.getChild("root").getChild("lamp");
        parts[6] = root.getChild("root").getChild("beam");
        parts[7] = root.getChild("root").getChild("beam").getChild("arm");
        parts[8] = root.getChild("root").getChild("beam").getChild("arm").getChild("edge_glow");
        return parts;
    }
}
