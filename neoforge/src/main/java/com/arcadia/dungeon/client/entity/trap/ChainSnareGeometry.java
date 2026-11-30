package com.arcadia.dungeon.client.entity.trap;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de chain_snare. FICHIER GÉNÉRÉ par tools/models/generate_trap_models.py (source Blockbench :
 * art/blockbench/trap_chain_snare.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class ChainSnareGeometry {

    public static final int TEXTURE_SIZE = 64;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "body", "ring_glow", "rotor", "core", "lamp"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, true, false, true, true};

    private ChainSnareGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-8F, -1F, -8F, 16F, 1F, 16F)
                .texOffs(8, 33).addBox(5F, -2F, -7F, 2F, 1F, 2F)
                .texOffs(8, 33).addBox(-7F, -2F, -7F, 2F, 1F, 2F)
                .texOffs(8, 33).addBox(5F, -2F, 5F, 2F, 1F, 2F)
                .texOffs(8, 33).addBox(-7F, -2F, 5F, 2F, 1F, 2F)
                .texOffs(34, 17).addBox(-3F, -2F, -3F, 6F, 1F, 6F)
                .texOffs(24, 26).addBox(-3F, -7F, -3F, 1F, 5F, 1F)
                .texOffs(24, 26).addBox(2F, -7F, 2F, 1F, 5F, 1F)
                .texOffs(28, 26).addBox(-2F, -8F, -2F, 4F, 1F, 4F)
                .texOffs(0, 33).addBox(-7F, -2F, 5F, 2F, 1F, 2F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_ring_glow = p_body.addOrReplaceChild("ring_glow", CubeListBuilder.create()
                .texOffs(16, 33).addBox(-4F, -1F, -6F, 8F, 1F, 1F)
                .texOffs(16, 33).addBox(-4F, -1F, 5F, 8F, 1F, 1F)
                .texOffs(0, 17).addBox(-6F, -1F, -4F, 1F, 1F, 8F)
                .texOffs(0, 17).addBox(5F, -1F, -4F, 1F, 1F, 8F),
                PartPose.offsetAndRotation(0.0F, -1F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_rotor = p_body.addOrReplaceChild("rotor", CubeListBuilder.create()
                .texOffs(0, 26).addBox(-3F, -1F, -3F, 6F, 1F, 6F),
                PartPose.offsetAndRotation(0.0F, -1F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_root.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(18, 17).addBox(-2F, -2F, -2F, 4F, 4F, 4F)
                .texOffs(52, 26).addBox(-1F, -3F, -1F, 2F, 1F, 2F),
                PartPose.offsetAndRotation(0.0F, -4F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_lamp = p_root.addOrReplaceChild("lamp", CubeListBuilder.create()
                .texOffs(44, 26).addBox(-1F, -2F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(-6F, -2F, 6F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    /** Os du modèle cuit, rangés par indice. */
    public static ModelPart[] parts(ModelPart root) {
        ModelPart[] parts = new ModelPart[NAMES.length];
        parts[0] = root.getChild("root");
        parts[1] = root.getChild("root").getChild("body");
        parts[2] = root.getChild("root").getChild("body").getChild("ring_glow");
        parts[3] = root.getChild("root").getChild("body").getChild("rotor");
        parts[4] = root.getChild("root").getChild("core");
        parts[5] = root.getChild("root").getChild("lamp");
        return parts;
    }
}
