package com.arcadia.dungeon.client.entity.trap;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de bolt_rain. FICHIER GÉNÉRÉ par tools/models/generate_trap_models.py (source Blockbench :
 * art/blockbench/trap_bolt_rain.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class BoltRainGeometry {

    public static final int TEXTURE_SIZE = 64;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "body", "core", "lamp", "rotor", "focus_glow"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, true, true, false, true};

    private BoltRainGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-5F, -1F, -5F, 10F, 1F, 10F)
                .texOffs(10, 20).addBox(-1F, -6F, -4F, 2F, 6F, 1F)
                .texOffs(38, 11).addBox(-3F, -6F, -3F, 6F, 1F, 6F)
                .texOffs(0, 20).addBox(2F, -5F, 1F, 2F, 4F, 3F)
                .texOffs(32, 11).addBox(-4F, -6F, -1F, 1F, 6F, 2F)
                .texOffs(32, 11).addBox(3F, -6F, -1F, 1F, 6F, 2F)
                .texOffs(16, 20).addBox(-2F, -7F, -2F, 4F, 1F, 4F)
                .texOffs(8, 27).addBox(-2F, -10F, -2F, 1F, 3F, 1F)
                .texOffs(8, 27).addBox(1F, -10F, 1F, 1F, 3F, 1F)
                .texOffs(8, 27).addBox(1F, -10F, -2F, 1F, 3F, 1F)
                .texOffs(8, 27).addBox(-2F, -10F, 1F, 1F, 3F, 1F)
                .texOffs(12, 27).addBox(-1F, -11F, -1F, 2F, 1F, 2F)
                .texOffs(20, 27).addBox(-0.5F, -12F, -0.5F, 1F, 1F, 1F)
                .texOffs(12, 27).addBox(-1F, -2F, 4F, 2F, 1F, 2F)
                .texOffs(48, 20).addBox(-1.5F, -5F, 3.5F, 3F, 1F, 3F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_root.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(0, 27).addBox(-1F, -1F, -1F, 2F, 2F, 2F)
                .texOffs(24, 27).addBox(-0.5F, -1.5F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -8F, 0.0F, 0.0F, -0.7854F, 0.0F));
        PartDefinition p_lamp = p_root.addOrReplaceChild("lamp", CubeListBuilder.create()
                .texOffs(0, 27).addBox(-1F, -2F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, -2F, 5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_rotor = p_root.addOrReplaceChild("rotor", CubeListBuilder.create()
                .texOffs(0, 11).addBox(-4F, 0.0F, -4F, 8F, 1F, 8F),
                PartPose.offsetAndRotation(0.0F, -11F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_focus_glow = p_rotor.addOrReplaceChild("focus_glow", CubeListBuilder.create()
                .texOffs(32, 20).addBox(-2F, -1F, -2F, 4F, 1F, 4F),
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
        parts[5] = root.getChild("root").getChild("rotor").getChild("focus_glow");
        return parts;
    }
}
