package com.arcadia.dungeon.client.entity.trap;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de steam_vents. FICHIER GÉNÉRÉ par tools/models/generate_trap_models.py (source Blockbench :
 * art/blockbench/trap_steam_vents.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class SteamVentsGeometry {

    public static final int TEXTURE_SIZE = 64;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "body", "firebox", "core", "lamp", "rotor"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, true, true, true, false};

    private SteamVentsGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-3F, -8F, 1F, 9F, 8F, 6F)
                .texOffs(0, 14).addBox(-4F, -5F, 0.0F, 11F, 2F, 8F)
                .texOffs(30, 0).addBox(-1F, -2F, -8F, 2F, 2F, 9F)
                .texOffs(48, 24).addBox(2.5F, -11F, 1.5F, 3F, 3F, 1F)
                .texOffs(50, 14).addBox(-2F, -12F, 4F, 2F, 4F, 2F)
                .texOffs(16, 24).addBox(-2.5F, -13F, 3.5F, 3F, 1F, 3F)
                .texOffs(0, 24).addBox(-7F, -2F, 1F, 4F, 1F, 4F)
                .texOffs(56, 24).addBox(-7F, -5F, 1F, 1F, 3F, 1F)
                .texOffs(56, 24).addBox(-4F, -5F, 4F, 1F, 3F, 1F)
                .texOffs(56, 24).addBox(-4F, -5F, 1F, 1F, 3F, 1F)
                .texOffs(56, 24).addBox(-7F, -5F, 4F, 1F, 3F, 1F)
                .texOffs(24, 29).addBox(-6F, -6F, 2F, 2F, 1F, 2F)
                .texOffs(32, 29).addBox(-5.5F, -7F, 2.5F, 1F, 1F, 1F)
                .texOffs(24, 29).addBox(3F, -10F, 3F, 2F, 1F, 2F)
                .texOffs(28, 24).addBox(2.5F, -13F, 2.5F, 3F, 1F, 3F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_firebox = p_body.addOrReplaceChild("firebox", CubeListBuilder.create()
                .texOffs(0, 29).addBox(-1F, -2F, -1F, 5F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, -1F, 1F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_root.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(40, 24).addBox(-1F, -1F, -1F, 2F, 2F, 2F)
                .texOffs(36, 29).addBox(-0.5F, -1.5F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(-5F, -3F, 3F, 0.0F, -0.7854F, 0.0F));
        PartDefinition p_lamp = p_root.addOrReplaceChild("lamp", CubeListBuilder.create()
                .texOffs(40, 24).addBox(-1F, -2F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(4F, -10F, 4F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_rotor = p_root.addOrReplaceChild("rotor", CubeListBuilder.create()
                .texOffs(38, 14).addBox(-1F, -1F, -2F, 2F, 2F, 4F)
                .texOffs(12, 29).addBox(-2F, -1F, -1F, 4F, 1F, 2F),
                PartPose.offsetAndRotation(0.0F, -9F, 5F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    /** Os du modèle cuit, rangés par indice. */
    public static ModelPart[] parts(ModelPart root) {
        ModelPart[] parts = new ModelPart[NAMES.length];
        parts[0] = root.getChild("root");
        parts[1] = root.getChild("root").getChild("body");
        parts[2] = root.getChild("root").getChild("body").getChild("firebox");
        parts[3] = root.getChild("root").getChild("core");
        parts[4] = root.getChild("root").getChild("lamp");
        parts[5] = root.getChild("root").getChild("rotor");
        return parts;
    }
}
