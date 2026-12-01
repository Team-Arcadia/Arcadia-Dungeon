package com.arcadia.dungeon.client.entity.trap;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de rockfall. FICHIER GÉNÉRÉ par tools/models/generate_rockfall_models.py (source Blockbench :
 * art/blockbench/trap_rockfall.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class RockfallGeometry {

    public static final int TEXTURE_SIZE = 128;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "body", "crack_glow", "core", "lamp", "rotor", "lamp_mount"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, true, true, true, false, false};

    private RockfallGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-6F, -2F, -6F, 12F, 2F, 12F)
                .texOffs(48, 0).addBox(-5F, -6F, -5F, 10F, 4F, 10F)
                .texOffs(44, 14).addBox(-5.5F, -5F, -5.5F, 11F, 1F, 11F)
                .texOffs(0, 26).addBox(2F, -16F, -4F, 2F, 10F, 2F)
                .texOffs(0, 26).addBox(-4F, -16F, 2F, 2F, 10F, 2F)
                .texOffs(8, 26).addBox(-4F, -14F, -4F, 2F, 8F, 2F)
                .texOffs(16, 26).addBox(2F, -13F, 2F, 2F, 7F, 2F)
                .texOffs(88, 14).addBox(-5F, -18F, -5F, 10F, 2F, 10F)
                .texOffs(0, 14).addBox(-5.5F, -15F, -5.5F, 11F, 1F, 11F)
                .texOffs(48, 26).addBox(6F, -3F, -2F, 1F, 3F, 4F)
                .texOffs(90, 26).addBox(-7F, -2F, -2F, 1F, 2F, 4F)
                .texOffs(24, 38).addBox(-5F, -12F, -1F, 2F, 1F, 2F)
                .texOffs(24, 26).addBox(-3F, -7F, -3F, 6F, 1F, 6F)
                .texOffs(100, 26).addBox(-3F, -12F, -3F, 1F, 5F, 1F)
                .texOffs(100, 26).addBox(2F, -12F, 2F, 1F, 5F, 1F)
                .texOffs(100, 26).addBox(2F, -12F, -3F, 1F, 5F, 1F)
                .texOffs(100, 26).addBox(-3F, -12F, 2F, 1F, 5F, 1F)
                .texOffs(104, 26).addBox(-2F, -13F, -2F, 4F, 1F, 4F)
                .texOffs(46, 38).addBox(-0.5F, -14F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_crack_glow = p_body.addOrReplaceChild("crack_glow", CubeListBuilder.create()
                .texOffs(20, 38).addBox(5F, 0.0F, -1F, 1F, 3F, 1F)
                .texOffs(20, 38).addBox(-6F, 1F, 0.0F, 1F, 3F, 1F)
                .texOffs(40, 38).addBox(-1F, -11F, -6F, 2F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -6F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_root.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(78, 26).addBox(-1.5F, -1.5F, -1.5F, 3F, 3F, 3F)
                .texOffs(50, 38).addBox(-0.5F, -2.5F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -9F, 0.0F, 0.0F, -0.7854F, 0.0F));
        PartDefinition p_lamp = p_root.addOrReplaceChild("lamp", CubeListBuilder.create()
                .texOffs(12, 38).addBox(-1F, -2F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(-5F, -13F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_rotor = p_root.addOrReplaceChild("rotor", CubeListBuilder.create()
                .texOffs(58, 26).addBox(-2.5F, -1F, -2.5F, 5F, 1F, 5F),
                PartPose.offsetAndRotation(0.0F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_lamp_mount = p_root.addOrReplaceChild("lamp_mount", CubeListBuilder.create()
                .texOffs(32, 38).addBox(-6F, -13F, -1F, 2F, 1F, 2F)
                .texOffs(0, 38).addBox(-6.5F, -16F, -1.5F, 3F, 1F, 3F),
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
