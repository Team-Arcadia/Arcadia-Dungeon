package com.arcadia.dungeon.client.entity.trap;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de crystal_turret. FICHIER GÉNÉRÉ par tools/models/generate_trap_models.py (source Blockbench :
 * art/blockbench/trap_crystal_turret.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class CrystalTurretGeometry {

    public static final int TEXTURE_SIZE = 64;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "body", "lamp", "arm", "core", "rotor"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, true, false, true, false};

    private CrystalTurretGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 20).addBox(-7F, -1F, -7F, 14F, 1F, 14F)
                .texOffs(8, 54).addBox(-8F, -1F, -8F, 16F, 1F, 1F)
                .texOffs(8, 54).addBox(-8F, -1F, 7F, 16F, 1F, 1F)
                .texOffs(0, 54).addBox(-7F, -2F, 5F, 2F, 1F, 2F)
                .texOffs(32, 46).addBox(-7.5F, -5F, 4.5F, 3F, 1F, 3F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_lamp = p_root.addOrReplaceChild("lamp", CubeListBuilder.create()
                .texOffs(52, 46).addBox(-1F, -2F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(-6F, -2F, 6F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm = p_root.addOrReplaceChild("arm", CubeListBuilder.create()
                .texOffs(0, 35).addBox(-3F, -6F, -3F, 6F, 5F, 6F)
                .texOffs(44, 46).addBox(-1F, -18F, -4F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_arm.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-2F, -8F, -2F, 4F, 16F, 4F)
                .texOffs(24, 46).addBox(-1F, -12F, -1F, 2F, 4F, 2F),
                PartPose.offsetAndRotation(0.0F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_rotor = p_arm.addOrReplaceChild("rotor", CubeListBuilder.create()
                .texOffs(24, 35).addBox(-4F, 4F, -4F, 8F, 2F, 8F)
                .texOffs(0, 46).addBox(-3F, -4F, -3F, 6F, 2F, 6F),
                PartPose.offsetAndRotation(0.0F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    /** Os du modèle cuit, rangés par indice. */
    public static ModelPart[] parts(ModelPart root) {
        ModelPart[] parts = new ModelPart[NAMES.length];
        parts[0] = root.getChild("root");
        parts[1] = root.getChild("root").getChild("body");
        parts[2] = root.getChild("root").getChild("lamp");
        parts[3] = root.getChild("root").getChild("arm");
        parts[4] = root.getChild("root").getChild("arm").getChild("core");
        parts[5] = root.getChild("root").getChild("arm").getChild("rotor");
        return parts;
    }
}
