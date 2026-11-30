package com.arcadia.dungeon.client.entity.npc;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de dungeon_master. FICHIER GÉNÉRÉ par tools/models/generate_npc_models.py (source Blockbench :
 * art/blockbench/dungeon_master.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class DungeonMasterGeometry {

    public static final int TEXTURE_SIZE = 128;
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {"root", "robe", "body", "head", "monocle", "core", "arm_r", "weapon", "orrery", "orrery_core", "arm_l", "book"};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, false, true, true, false, false, false, true, false, false};

    private DungeonMasterGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p_root = mesh.getRoot().addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_robe = p_root.addOrReplaceChild("robe", CubeListBuilder.create()
                .texOffs(4, 0).addBox(-4.5F, 0.0F, -3.5F, 9F, 10F, 7F)
                .texOffs(0, 29).addBox(-5F, 10F, -4F, 10F, 2F, 8F),
                PartPose.offsetAndRotation(0.0F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_body = p_root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(36, 0).addBox(-4F, -10F, -2.5F, 8F, 10F, 5F)
                .texOffs(96, 29).addBox(-4F, -2F, -3F, 8F, 2F, 6F)
                .texOffs(36, 29).addBox(-5F, -11F, -3F, 10F, 4F, 6F)
                .texOffs(42, 39).addBox(-2F, -7F, -3.2F, 1F, 6F, 1F)
                .texOffs(42, 39).addBox(1F, -7F, -3.2F, 1F, 6F, 1F),
                PartPose.offsetAndRotation(0.0F, -12F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(76, 0).addBox(-3F, -7F, -3F, 6F, 7F, 6F)
                .texOffs(30, 39).addBox(-2.5F, -2F, -3.5F, 5F, 6F, 1F)
                .texOffs(16, 39).addBox(-3F, -7F, 2.5F, 6F, 6F, 1F)
                .texOffs(68, 29).addBox(-3.5F, -7F, -3.5F, 7F, 1F, 7F)
                .texOffs(100, 0).addBox(-3.5F, -8F, 1F, 7F, 8F, 3F),
                PartPose.offsetAndRotation(0.0F, -10F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_monocle = p_head.addOrReplaceChild("monocle", CubeListBuilder.create()
                .texOffs(14, 46).addBox(-0.5F, -0.5F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(-1.5F, -3.5F, -3.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_core = p_body.addOrReplaceChild("core", CubeListBuilder.create()
                .texOffs(104, 39).addBox(-1F, -0.5F, -0.5F, 2F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, -5.5F, -3F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_r = p_body.addOrReplaceChild("arm_r", CubeListBuilder.create()
                .texOffs(62, 0).addBox(-1.5F, 0.0F, -2F, 3F, 10F, 4F)
                .texOffs(0, 39).addBox(-1.5F, 8F, -2.5F, 3F, 2F, 5F)
                .texOffs(88, 39).addBox(-1F, 10F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(-5F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_weapon = p_arm_r.addOrReplaceChild("weapon", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-0.5F, -16F, -0.5F, 1F, 28F, 1F)
                .texOffs(80, 39).addBox(-1F, 10F, -1F, 2F, 2F, 2F)
                .texOffs(72, 39).addBox(-1F, -16F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, 11F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_orrery = p_weapon.addOrReplaceChild("orrery", CubeListBuilder.create()
                .texOffs(0, 46).addBox(-3F, -3.5F, -0.5F, 6F, 1F, 1F)
                .texOffs(110, 39).addBox(-3F, 2.5F, -0.5F, 6F, 1F, 1F)
                .texOffs(56, 39).addBox(-4F, -2.5F, -0.5F, 1F, 5F, 1F)
                .texOffs(56, 39).addBox(3F, -2.5F, -0.5F, 1F, 5F, 1F)
                .texOffs(60, 39).addBox(-0.5F, -2.5F, -3F, 1F, 5F, 1F)
                .texOffs(60, 39).addBox(-0.5F, -2.5F, 2F, 1F, 5F, 1F),
                PartPose.offsetAndRotation(0.0F, -19.5F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_orrery_core = p_orrery.addOrReplaceChild("orrery_core", CubeListBuilder.create()
                .texOffs(96, 39).addBox(-1F, -1F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, 0.5F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_arm_l = p_body.addOrReplaceChild("arm_l", CubeListBuilder.create()
                .texOffs(62, 0).addBox(-1.5F, 0.0F, -2F, 3F, 10F, 4F)
                .texOffs(0, 39).addBox(-1.5F, 8F, -2.5F, 3F, 2F, 5F)
                .texOffs(88, 39).addBox(-1F, 10F, -1F, 2F, 2F, 2F),
                PartPose.offsetAndRotation(5F, -9F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_book = p_arm_l.addOrReplaceChild("book", CubeListBuilder.create()
                .texOffs(46, 39).addBox(-2F, -3F, -2F, 4F, 5F, 1F)
                .texOffs(64, 39).addBox(-1.5F, -2.5F, -1F, 3F, 4F, 1F),
                PartPose.offsetAndRotation(0.0F, 9F, -2F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    /** Os du modèle cuit, rangés par indice. */
    public static ModelPart[] parts(ModelPart root) {
        ModelPart[] parts = new ModelPart[NAMES.length];
        parts[0] = root.getChild("root");
        parts[1] = root.getChild("root").getChild("robe");
        parts[2] = root.getChild("root").getChild("body");
        parts[3] = root.getChild("root").getChild("body").getChild("head");
        parts[4] = root.getChild("root").getChild("body").getChild("head").getChild("monocle");
        parts[5] = root.getChild("root").getChild("body").getChild("core");
        parts[6] = root.getChild("root").getChild("body").getChild("arm_r");
        parts[7] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon");
        parts[8] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon").getChild("orrery");
        parts[9] = root.getChild("root").getChild("body").getChild("arm_r").getChild("weapon").getChild("orrery").getChild("orrery_core");
        parts[10] = root.getChild("root").getChild("body").getChild("arm_l");
        parts[11] = root.getChild("root").getChild("body").getChild("arm_l").getChild("book");
        return parts;
    }
}
