package com.arcadia.dungeon.client.entity.enemy;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de peaks_hound. FICHIER GÉNÉRÉ par tools/models/generate_peaks_models.py (source Blockbench :
 * art/blockbench/peaks_hound.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class PeaksHoundGeometry {

    public static final int TEXTURE_SIZE = 128;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "leg_r", "leg_l", "hind_r", "hind_l", "body", "head", "jaw", "eyes", "tail", "tail_shard", "core", "spine_a", "spine_b", "spine_c", "spine_d"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, false, false, false, false, false, true, false, true, true, true, true, true, true};

    private PeaksHoundGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_r = p_root.addOrReplaceChild("leg_r", CubeListBuilder.create()
                .texOffs(50, 17).addBox(-2.0F, 0.0F, -2F, 4F, 7F, 4F)
                .texOffs(98, 29).addBox(-2.0F, 6F, -3.5F, 4F, 2F, 5F)
                .texOffs(40, 45).addBox(-1.5F, 7F, -4.5F, 3F, 1F, 1F),
                PartPose.offsetAndRotation(-4.5F, -8F, -5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_leg_l = p_root.addOrReplaceChild("leg_l", CubeListBuilder.create()
                .texOffs(50, 17).addBox(-2.0F, 0.0F, -2F, 4F, 7F, 4F)
                .texOffs(98, 29).addBox(-2.0F, 6F, -3.5F, 4F, 2F, 5F)
                .texOffs(40, 45).addBox(-1.5F, 7F, -4.5F, 3F, 1F, 1F),
                PartPose.offsetAndRotation(4.5F, -8F, -5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_hind_r = p_root.addOrReplaceChild("hind_r", CubeListBuilder.create()
                .texOffs(32, 17).addBox(-2.0F, -1F, -2F, 4F, 6F, 5F)
                .texOffs(18, 38).addBox(-1.5F, 4F, 0.0F, 3F, 4F, 3F)
                .texOffs(0, 38).addBox(-2.0F, 7F, -2F, 4F, 2F, 5F),
                PartPose.offsetAndRotation(-4.5F, -9F, 5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_hind_l = p_root.addOrReplaceChild("hind_l", CubeListBuilder.create()
                .texOffs(32, 17).addBox(-2.0F, -1F, -2F, 4F, 6F, 5F)
                .texOffs(18, 38).addBox(-1.5F, 4F, 0.0F, 3F, 4F, 3F)
                .texOffs(0, 38).addBox(-2.0F, 7F, -2F, 4F, 2F, 5F),
                PartPose.offsetAndRotation(4.5F, -9F, 5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(38, 0).addBox(-5.5F, -5F, -9F, 11F, 9F, 7F)
                .texOffs(0, 0).addBox(-4.5F, -4F, -2F, 9F, 7F, 10F)
                .texOffs(66, 17).addBox(-5F, -3F, 4F, 10F, 5F, 5F)
                .texOffs(96, 17).addBox(-6F, -6F, -9.5F, 12F, 7F, 2F)
                .texOffs(24, 29).addBox(-3.5F, 3F, -1F, 7F, 1F, 7F)
                .texOffs(110, 38).addBox(3.0F, -7.0F, -9.5F, 2F, 2F, 2F, new CubeDeformation(-0.1F))
                .texOffs(110, 38).addBox(0.5F, -7.0F, -9.5F, 2F, 2F, 2F, new CubeDeformation(-0.1F))
                .texOffs(110, 38).addBox(-2.5F, -7.0F, -9.5F, 2F, 2F, 2F, new CubeDeformation(-0.1F))
                .texOffs(110, 38).addBox(-5.0F, -7.0F, -9.5F, 2F, 2F, 2F, new CubeDeformation(-0.1F))
                .texOffs(110, 38).addBox(-7.0F, -3.0F, -9.5F, 2F, 2F, 2F, new CubeDeformation(-0.1F))
                .texOffs(110, 38).addBox(5.0F, -3.0F, -9.5F, 2F, 2F, 2F, new CubeDeformation(-0.1F)),
                PartPose.offsetAndRotation(0.0F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(74, 0).addBox(-4.5F, -4F, -7F, 9F, 6F, 7F)
                .texOffs(42, 38).addBox(-5F, -5F, -8F, 10F, 2F, 4F)
                .texOffs(76, 29).addBox(-3.5F, -2F, -11F, 7F, 3F, 4F)
                .texOffs(48, 45).addBox(-1.5F, -2F, -12F, 3F, 1F, 1F)
                .texOffs(102, 38).addBox(-5F, -7F, -3F, 2F, 3F, 2F)
                .texOffs(102, 38).addBox(3F, -7F, -3F, 2F, 3F, 2F)
                .texOffs(0, 29).addBox(-5.5F, -1F, -6F, 1F, 4F, 5F)
                .texOffs(0, 29).addBox(4.5F, -1F, -6F, 1F, 4F, 5F),
                PartPose.offsetAndRotation(0.0F, -2F, -8F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_jaw = p_head.addOrReplaceChild("jaw", CubeListBuilder.create()
                .texOffs(0, 17).addBox(-3.5F, 0.0F, -9F, 7F, 3F, 9F)
                .texOffs(24, 45).addBox(-2.5F, -2F, -8.5F, 1F, 2F, 1F)
                .texOffs(24, 45).addBox(1.5F, -2F, -8.5F, 1F, 2F, 1F)
                .texOffs(28, 45).addBox(-2.5F, -1F, -7F, 5F, 1F, 1F, new CubeDeformation(-0.1F)),
                PartPose.offsetAndRotation(0.0F, 2F, -2F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_eyes = p_head.addOrReplaceChild("eyes", CubeListBuilder.create()
                .texOffs(56, 45).addBox(-3F, -0.5F, -0.4F, 2F, 1F, 1F)
                .texOffs(56, 45).addBox(1F, -0.5F, -0.4F, 2F, 1F, 1F)
                .texOffs(70, 38).addBox(-2.5F, 3.0F, -1F, 5F, 1F, 5F),
                PartPose.offsetAndRotation(0.0F, -2.5F, -7F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_tail = p_body.addOrReplaceChild("tail", CubeListBuilder.create()
                .texOffs(64, 29).addBox(-1F, -1F, 0.0F, 2F, 4F, 4F)
                .texOffs(90, 38).addBox(-1.5F, 2F, 3F, 3F, 3F, 3F),
                PartPose.offsetAndRotation(0.0F, -2F, 7F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_tail_shard = p_tail.addOrReplaceChild("tail_shard", CubeListBuilder.create()
                .texOffs(16, 45).addBox(-1.0F, -1F, -1.0F, 2F, 1F, 2F)
                .texOffs(62, 45).addBox(-0.5F, -2F, -0.5F, 1F, 1F, 1F)
                .texOffs(62, 45).addBox(-0.5F, -3F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, 2F, 5F, 0.0F, -0.7854F, 0.0F));
        PartDefinition p_core = p_body.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(118, 38).addBox(-1.5F, -2F, -0.5F, 3F, 3F, 1F),
                PartPose.offsetAndRotation(0.0F, -1F, -9.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_spine_a = p_body.addOrReplaceChild("spine_a", CubeListBuilder.create()
                .texOffs(52, 29).addBox(-1.5F, -5F, -1.5F, 3F, 5F, 3F)
                .texOffs(8, 45).addBox(-1.0F, -6F, -1.0F, 2F, 1F, 2F)
                .texOffs(62, 45).addBox(-0.5F, -7F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -5F, -5.5F, 0.0F, -0.7854F, 0.0F));
        PartDefinition p_spine_b = p_body.addOrReplaceChild("spine_b", CubeListBuilder.create()
                .texOffs(12, 29).addBox(-1.5F, -6F, -1.5F, 3F, 6F, 3F)
                .texOffs(8, 45).addBox(-1.0F, -7F, -1.0F, 2F, 1F, 2F)
                .texOffs(62, 45).addBox(-0.5F, -8F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -4F, -1.5F, 0.0F, -0.5236F, 0.0F));
        PartDefinition p_spine_c = p_body.addOrReplaceChild("spine_c", CubeListBuilder.create()
                .texOffs(30, 38).addBox(-1.5F, -4F, -1.5F, 3F, 4F, 3F)
                .texOffs(8, 45).addBox(-1.0F, -5F, -1.0F, 2F, 1F, 2F)
                .texOffs(62, 45).addBox(-0.5F, -6F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -4F, 2.5F, 0.0F, -1.0472F, 0.0F));
        PartDefinition p_spine_d = p_body.addOrReplaceChild("spine_d", CubeListBuilder.create()
                .texOffs(0, 45).addBox(-1.0F, -2F, -1.0F, 2F, 2F, 2F)
                .texOffs(62, 45).addBox(-0.5F, -3F, -0.5F, 1F, 1F, 1F)
                .texOffs(62, 45).addBox(-0.5F, -4F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -3F, 6F, 0.0F, -0.7854F, 0.0F));
        return LayerDefinition.create(mesh, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    /** Os du modèle cuit, rangés par indice. */
    public static ModelPart[] parts(ModelPart root) {
        ModelPart[] parts = new ModelPart[NAMES.length];
        parts[0] = root.getChild("root");
        parts[1] = root.getChild("root").getChild("leg_r");
        parts[2] = root.getChild("root").getChild("leg_l");
        parts[3] = root.getChild("root").getChild("hind_r");
        parts[4] = root.getChild("root").getChild("hind_l");
        parts[5] = root.getChild("root").getChild("body");
        parts[6] = root.getChild("root").getChild("body").getChild("head");
        parts[7] = root.getChild("root").getChild("body").getChild("head").getChild("jaw");
        parts[8] = root.getChild("root").getChild("body").getChild("head").getChild("eyes");
        parts[9] = root.getChild("root").getChild("body").getChild("tail");
        parts[10] = root.getChild("root").getChild("body").getChild("tail").getChild("tail_shard");
        parts[11] = root.getChild("root").getChild("body").getChild("core");
        parts[12] = root.getChild("root").getChild("body").getChild("spine_a");
        parts[13] = root.getChild("root").getChild("body").getChild("spine_b");
        parts[14] = root.getChild("root").getChild("body").getChild("spine_c");
        parts[15] = root.getChild("root").getChild("body").getChild("spine_d");
        return parts;
    }
}
