package com.arcadia.dungeon.client.entity.trap;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de saw_rail. FICHIER GÉNÉRÉ par tools/models/generate_trap_models.py (source Blockbench :
 * art/blockbench/trap_saw_rail.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class SawRailGeometry {

    public static final int TEXTURE_SIZE = 128;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "body", "core", "lamp", "rotor", "arm", "blade", "blade_glow"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, true, true, false, false, false, true};

    private SawRailGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 28).addBox(-6F, -8F, 2F, 12F, 8F, 6F)
                .texOffs(50, 28).addBox(-7F, -9F, 1F, 14F, 1F, 7F)
                .texOffs(76, 42).addBox(-1F, -7F, 1F, 3F, 3F, 1F)
                .texOffs(48, 42).addBox(-5F, -12F, 5F, 2F, 3F, 2F)
                .texOffs(16, 42).addBox(-3F, -3F, 0.0F, 6F, 3F, 2F)
                .texOffs(32, 42).addBox(-2F, -2F, 3F, 4F, 1F, 4F)
                .texOffs(84, 42).addBox(-2F, -5F, 3F, 1F, 3F, 1F)
                .texOffs(84, 42).addBox(1F, -5F, 6F, 1F, 3F, 1F)
                .texOffs(84, 42).addBox(1F, -5F, 3F, 1F, 3F, 1F)
                .texOffs(84, 42).addBox(-2F, -5F, 6F, 1F, 3F, 1F)
                .texOffs(88, 42).addBox(-1F, -6F, 4F, 2F, 1F, 2F)
                .texOffs(104, 42).addBox(-0.5F, -7F, 4.5F, 1F, 1F, 1F)
                .texOffs(88, 42).addBox(4F, -10F, 4F, 2F, 1F, 2F)
                .texOffs(56, 42).addBox(3.5F, -13F, 3.5F, 3F, 1F, 3F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_root.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(68, 42).addBox(-1F, -1F, -1F, 2F, 2F, 2F)
                .texOffs(108, 42).addBox(-0.5F, -1.5F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -3F, 5F, 0.0F, -0.7854F, 0.0F));
        PartDefinition p_lamp = p_root.addOrReplaceChild("lamp", CubeListBuilder.create()
                .texOffs(68, 42).addBox(-1F, -2F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(5F, -10F, 5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_rotor = p_root.addOrReplaceChild("rotor", CubeListBuilder.create()
                .texOffs(36, 28).addBox(-2F, -3F, -3F, 1F, 6F, 6F),
                PartPose.offsetAndRotation(-5F, -4F, 5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm = p_root.addOrReplaceChild("arm", CubeListBuilder.create()
                .texOffs(92, 28).addBox(-3F, -2F, -3F, 6F, 2F, 6F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_blade = p_arm.addOrReplaceChild("blade", CubeListBuilder.create()
                .texOffs(40, 0).addBox(-1F, -7F, -7F, 2F, 14F, 14F)
                .texOffs(0, 0).addBox(-1F, -5F, -9F, 2F, 10F, 18F)
                .texOffs(72, 0).addBox(-1F, -9F, -5F, 2F, 18F, 10F)
                .texOffs(0, 42).addBox(-2F, -2F, -2F, 4F, 4F, 4F),
                PartPose.offsetAndRotation(0.0F, -8F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_blade_glow = p_blade.addOrReplaceChild("blade_glow", CubeListBuilder.create()
                .texOffs(96, 42).addBox(-1F, 7F, -1F, 2F, 1F, 2F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    /** Os du modèle cuit, rangés par indice. */
    public static ModelPart[] parts(ModelPart root) {
        ModelPart[] parts = new ModelPart[NAMES.length];
        parts[0] = root.getChild("root");
        parts[1] = root.getChild("root").getChild("body");
        parts[2] = root.getChild("root").getChild("core");
        parts[3] = root.getChild("root").getChild("lamp");
        parts[4] = root.getChild("root").getChild("rotor");
        parts[5] = root.getChild("root").getChild("arm");
        parts[6] = root.getChild("root").getChild("arm").getChild("blade");
        parts[7] = root.getChild("root").getChild("arm").getChild("blade").getChild("blade_glow");
        return parts;
    }
}
