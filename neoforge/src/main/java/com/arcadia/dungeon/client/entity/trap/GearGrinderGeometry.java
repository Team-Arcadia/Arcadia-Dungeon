package com.arcadia.dungeon.client.entity.trap;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de gear_grinder. FICHIER GÉNÉRÉ par tools/models/generate_trap_models.py (source Blockbench :
 * art/blockbench/trap_gear_grinder.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class GearGrinderGeometry {

    public static final int TEXTURE_SIZE = 64;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "body", "grind_cog_e", "grind_cog_e_diag", "grind_cog_w", "grind_cog_w_diag", "slot_glow", "core", "lamp"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, false, false, false, true, true, true};

    private GearGrinderGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 25).addBox(-8F, -1F, -8F, 16F, 1F, 1F)
                .texOffs(0, 25).addBox(-8F, -1F, 7F, 16F, 1F, 1F)
                .texOffs(0, 0).addBox(-8F, -1F, -7F, 1F, 1F, 14F)
                .texOffs(0, 0).addBox(7F, -1F, -7F, 1F, 1F, 14F)
                .texOffs(20, 21).addBox(-7F, -1F, -6F, 14F, 1F, 2F)
                .texOffs(20, 21).addBox(-7F, -1F, -1F, 14F, 1F, 2F)
                .texOffs(20, 21).addBox(-7F, -1F, 4F, 14F, 1F, 2F)
                .texOffs(30, 0).addBox(-3F, -2F, -3F, 6F, 1F, 6F)
                .texOffs(12, 15).addBox(-3F, -7F, -3F, 1F, 5F, 1F)
                .texOffs(12, 15).addBox(2F, -7F, 2F, 1F, 5F, 1F)
                .texOffs(12, 15).addBox(2F, -7F, -3F, 1F, 5F, 1F)
                .texOffs(12, 15).addBox(-3F, -7F, 2F, 1F, 5F, 1F)
                .texOffs(16, 15).addBox(-2F, -8F, -2F, 4F, 1F, 4F)
                .texOffs(60, 25).addBox(-0.5F, -9F, -0.5F, 1F, 1F, 1F)
                .texOffs(52, 21).addBox(-7F, -2F, -7F, 2F, 1F, 2F)
                .texOffs(46, 15).addBox(-7.5F, -5F, -7.5F, 3F, 1F, 3F)
                .texOffs(60, 25).addBox(7.0F, -1.75F, -8.0F, 1F, 1F, 1F, new CubeDeformation(-0.2F))
                .texOffs(60, 25).addBox(7.0F, -1.75F, 7.0F, 1F, 1F, 1F, new CubeDeformation(-0.2F))
                .texOffs(60, 25).addBox(-8.0F, -1.75F, -8.0F, 1F, 1F, 1F, new CubeDeformation(-0.2F))
                .texOffs(60, 25).addBox(-8.0F, -1.75F, 7.0F, 1F, 1F, 1F, new CubeDeformation(-0.2F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_grind_cog_e = p_body.addOrReplaceChild("grind_cog_e", CubeListBuilder.create()
                .texOffs(32, 15).addBox(-1F, -0.5F, -2F, 1F, 1F, 4F)
                .texOffs(42, 15).addBox(-1F, -2F, -0.5F, 1F, 4F, 1F),
                PartPose.offsetAndRotation(-6F, -1F, 5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_grind_cog_e_diag = p_grind_cog_e.addOrReplaceChild("grind_cog_e_diag", CubeListBuilder.create()
                .texOffs(0, 21).addBox(-1F, -0.5F, -1.5F, 1F, 1F, 3F)
                .texOffs(16, 21).addBox(-1F, -1.5F, -0.5F, 1F, 3F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.7854F, 0.0F, 0.0F));
        PartDefinition p_grind_cog_w = p_body.addOrReplaceChild("grind_cog_w", CubeListBuilder.create()
                .texOffs(32, 15).addBox(-1F, -0.5F, -2F, 1F, 1F, 4F)
                .texOffs(42, 15).addBox(-1F, -2F, -0.5F, 1F, 4F, 1F),
                PartPose.offsetAndRotation(7F, -1F, -5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_grind_cog_w_diag = p_grind_cog_w.addOrReplaceChild("grind_cog_w_diag", CubeListBuilder.create()
                .texOffs(0, 21).addBox(-1F, -0.5F, -1.5F, 1F, 1F, 3F)
                .texOffs(16, 21).addBox(-1F, -1.5F, -0.5F, 1F, 3F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.7854F, 0.0F, 0.0F));
        PartDefinition p_slot_glow = p_body.addOrReplaceChild("slot_glow", CubeListBuilder.create()
                .texOffs(34, 25).addBox(-6F, -2F, -5F, 12F, 1F, 1F)
                .texOffs(34, 25).addBox(-6F, -2F, 0.0F, 12F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_root.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(0, 15).addBox(-1.5F, -1.5F, -1.5F, 3F, 3F, 3F)
                .texOffs(0, 27).addBox(-0.5F, -2.5F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -4F, 0.0F, 0.0F, -0.7854F, 0.0F));
        PartDefinition p_lamp = p_root.addOrReplaceChild("lamp", CubeListBuilder.create()
                .texOffs(8, 21).addBox(-1F, -2F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(-6F, -2F, -6F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    /** Os du modèle cuit, rangés par indice. */
    public static ModelPart[] parts(ModelPart root) {
        ModelPart[] parts = new ModelPart[NAMES.length];
        parts[0] = root.getChild("root");
        parts[1] = root.getChild("root").getChild("body");
        parts[2] = root.getChild("root").getChild("body").getChild("grind_cog_e");
        parts[3] = root.getChild("root").getChild("body").getChild("grind_cog_e").getChild("grind_cog_e_diag");
        parts[4] = root.getChild("root").getChild("body").getChild("grind_cog_w");
        parts[5] = root.getChild("root").getChild("body").getChild("grind_cog_w").getChild("grind_cog_w_diag");
        parts[6] = root.getChild("root").getChild("body").getChild("slot_glow");
        parts[7] = root.getChild("root").getChild("core");
        parts[8] = root.getChild("root").getChild("lamp");
        return parts;
    }
}
