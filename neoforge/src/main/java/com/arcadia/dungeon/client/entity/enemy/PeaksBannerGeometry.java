package com.arcadia.dungeon.client.entity.enemy;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de peaks_banner. FICHIER GÉNÉRÉ par tools/models/generate_peaks_models.py (source Blockbench :
 * art/blockbench/peaks_banner.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class PeaksBannerGeometry {

    public static final int TEXTURE_SIZE = 128;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "body", "head", "core", "cloth1", "cloth2", "cloth3", "veins_base", "shard_a", "shard_b"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, true, false, false, false, true, false, false};

    private PeaksBannerGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-1F, -41F, -1F, 2F, 41F, 2F)
                .texOffs(38, 51).addBox(-8F, -39F, -1F, 16F, 1F, 2F)
                .texOffs(112, 43).addBox(-9F, -39.5F, -1.5F, 1F, 2F, 3F)
                .texOffs(112, 43).addBox(8F, -39.5F, -1.5F, 1F, 2F, 3F)
                .texOffs(108, 0).addBox(-2F, -4F, -2F, 4F, 4F, 4F)
                .texOffs(8, 0).addBox(-5F, 0.0F, -5F, 10F, 3F, 10F)
                .texOffs(44, 43).addBox(5F, 1F, -3F, 2F, 2F, 5F)
                .texOffs(0, 43).addBox(-7F, -1F, 2F, 3F, 4F, 4F)
                .texOffs(8, 51).addBox(-1F, 1F, -7F, 5F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, -3F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(100, 43).addBox(-1.5F, -2F, -1.5F, 3F, 2F, 3F)
                .texOffs(58, 43).addBox(-2.5F, -3F, -2.5F, 5F, 1F, 5F)
                .texOffs(30, 51).addBox(-2.5F, -6F, -0.5F, 1F, 3F, 1F)
                .texOffs(30, 51).addBox(1.5F, -6F, -0.5F, 1F, 3F, 1F)
                .texOffs(120, 51).addBox(-0.5F, -5F, -2.5F, 1F, 2F, 1F)
                .texOffs(120, 51).addBox(-0.5F, -5F, 1.5F, 1F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, -41F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_head.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(78, 43).addBox(-1F, -4F, -1F, 2F, 4F, 2F)
                .texOffs(116, 51).addBox(-0.5F, -6F, -0.5F, 1F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, -3F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_cloth1 = p_body.addOrReplaceChild("cloth1", CubeListBuilder.create()
                .texOffs(78, 0).addBox(-7F, 0.0F, -0.5F, 14F, 8F, 1F)
                .texOffs(74, 51).addBox(-7.5F, 0.0F, -1.0F, 15F, 1F, 2F),
                PartPose.offsetAndRotation(0.0F, -38F, 1.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_cloth2 = p_cloth1.addOrReplaceChild("cloth2", CubeListBuilder.create()
                .texOffs(48, 0).addBox(-7F, 0.0F, -0.5F, 14F, 8F, 1F),
                PartPose.offsetAndRotation(0.0F, 8F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_cloth3 = p_cloth2.addOrReplaceChild("cloth3", CubeListBuilder.create()
                .texOffs(14, 43).addBox(-7F, 0.0F, -0.5F, 14F, 6F, 1F)
                .texOffs(120, 43).addBox(4F, 6F, -0.5F, 3F, 4F, 1F)
                .texOffs(22, 51).addBox(0.0F, 6F, -0.5F, 3F, 3F, 1F)
                .texOffs(94, 43).addBox(-3F, 6F, -0.5F, 2F, 5F, 1F)
                .texOffs(108, 51).addBox(-7F, 6F, -0.5F, 3F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, 8F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_veins_base = p_body.addOrReplaceChild("veins_base", CubeListBuilder.create()
                .texOffs(8, 56).addBox(2F, -2F, -5.2F, 1F, 1F, 1F)
                .texOffs(0, 56).addBox(-1F, -1F, -5.2F, 3F, 1F, 1F)
                .texOffs(34, 51).addBox(-6.2F, -2F, -1F, 1F, 3F, 1F),
                PartPose.offsetAndRotation(0.0F, 1F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_shard_a = p_body.addOrReplaceChild("shard_a", CubeListBuilder.create()
                .texOffs(86, 43).addBox(-1.0F, -4F, -1.0F, 2F, 4F, 2F)
                .texOffs(124, 51).addBox(-0.5F, -6F, -0.5F, 1F, 2F, 1F),
                PartPose.offsetAndRotation(-3.5F, 1F, -3.5F, -0.2094F, 0.0F, -0.3142F));
        PartDefinition p_shard_b = p_body.addOrReplaceChild("shard_b", CubeListBuilder.create()
                .texOffs(0, 51).addBox(-1.0F, -3F, -1.0F, 2F, 3F, 2F)
                .texOffs(124, 51).addBox(-0.5F, -5F, -0.5F, 1F, 2F, 1F),
                PartPose.offsetAndRotation(4F, 1F, 3.5F, 0.2443F, 0.0F, 0.2793F));
        return LayerDefinition.create(mesh, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    /** Os du modèle cuit, rangés par indice. */
    public static ModelPart[] parts(ModelPart root) {
        ModelPart[] parts = new ModelPart[NAMES.length];
        parts[0] = root.getChild("root");
        parts[1] = root.getChild("root").getChild("body");
        parts[2] = root.getChild("root").getChild("body").getChild("head");
        parts[3] = root.getChild("root").getChild("body").getChild("head").getChild("core");
        parts[4] = root.getChild("root").getChild("body").getChild("cloth1");
        parts[5] = root.getChild("root").getChild("body").getChild("cloth1").getChild("cloth2");
        parts[6] = root.getChild("root").getChild("body").getChild("cloth1").getChild("cloth2").getChild("cloth3");
        parts[7] = root.getChild("root").getChild("body").getChild("veins_base");
        parts[8] = root.getChild("root").getChild("body").getChild("shard_a");
        parts[9] = root.getChild("root").getChild("body").getChild("shard_b");
        return parts;
    }
}
