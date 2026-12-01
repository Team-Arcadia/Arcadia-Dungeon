package com.arcadia.dungeon.client.entity;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de la tourelle de l'Ingénieur. FICHIER GÉNÉRÉ par tools/models/generate_turret_model.py (source
 * Blockbench : art/blockbench/engineer_turret.bbmodel) : ne pas modifier à la main.
 */
public final class TurretGeometry {

    public static final int TEXTURE_SIZE = 128;
    /** Hauteur de l'axe de la tête et du canon au-dessus des pieds, en blocs. */
    public static final float PIVOT_HEIGHT = 1.0F;
    /** Distance de l'axe à la bouche du canon, en blocs. */
    public static final float MUZZLE_LENGTH = 0.8125F;
    /** Hauteur du centre du cristal, en blocs. */
    public static final float CRYSTAL_HEIGHT = 1.4062F;

    public static final int BASE = 0;
    public static final int GEAR = 1;
    public static final int GEAR_DIAG = 2;
    public static final int HUB_GLOW = 3;
    public static final int LEG0 = 4;
    public static final int STRUT0 = 5;
    public static final int FOOT0 = 6;
    public static final int LEG1 = 7;
    public static final int STRUT1 = 8;
    public static final int FOOT1 = 9;
    public static final int LEG2 = 10;
    public static final int STRUT2 = 11;
    public static final int FOOT2 = 12;
    public static final int HEAD = 13;
    public static final int PITCH = 14;
    public static final int BARREL = 15;
    public static final int MUZZLE_GLOW = 16;
    public static final int FLASH = 17;
    public static final int COIL_L = 18;
    public static final int COIL_L_GLOW = 19;
    public static final int COIL_R = 20;
    public static final int COIL_R_GLOW = 21;
    public static final int CRYSTAL_SEAT = 22;
    public static final int CRYSTAL = 23;
    public static final int COUNT = 24;
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {false, false, false, true, false, false, false, false, false, false, false, false, false, false, false, false, true, true, false, true, false, true, false, true};

    private TurretGeometry() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition base = root.addOrReplaceChild("base", CubeListBuilder.create()
                .texOffs(32, 0).addBox(-3F, -7F, -3F, 6F, 5F, 6F)
                .texOffs(18, 35).addBox(-1F, -5F, -4F, 2F, 2F, 1F)
                .texOffs(84, 23).addBox(-3F, -13F, -0.5F, 1F, 6F, 1F)
                .texOffs(52, 13).addBox(-2F, -12F, -2F, 4F, 5F, 4F)
                .texOffs(76, 13).addBox(-3F, -13F, -3F, 6F, 1F, 6F),
                PartPose.offsetAndRotation(0.0F, 24F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition gear = base.addOrReplaceChild("gear", CubeListBuilder.create()
                .texOffs(20, 13).addBox(-4F, -1F, -4F, 8F, 1F, 8F)
                .texOffs(100, 30).addBox(-5F, -1F, -1F, 10F, 1F, 2F)
                .texOffs(56, 0).addBox(-1F, -1F, -5F, 2F, 1F, 10F),
                PartPose.offsetAndRotation(0.0F, -1F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition gear_diag = gear.addOrReplaceChild("gear_diag", CubeListBuilder.create()
                .texOffs(100, 30).addBox(-5F, -1F, -1F, 10F, 1F, 2F)
                .texOffs(56, 0).addBox(-1F, -1F, -5F, 2F, 1F, 10F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, -0.7854F, 0.0F));
        PartDefinition hub_glow = base.addOrReplaceChild("hub_glow", CubeListBuilder.create()
                .texOffs(100, 13).addBox(-3F, -0.5F, -3F, 6F, 1F, 6F, new CubeDeformation(0.15F)),
                PartPose.offsetAndRotation(0.0F, -4.5F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition leg0 = base.addOrReplaceChild("leg0", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, -6F, 0.0F, 0.0F, -3.1416F, 0.0F));
        PartDefinition strut0 = leg0.addOrReplaceChild("strut0", CubeListBuilder.create()
                .texOffs(80, 0).addBox(-1F, 0.0F, -1F, 2F, 9F, 2F)
                .texOffs(82, 30).addBox(-1.5F, 4F, -1.5F, 3F, 1F, 3F)
                .texOffs(88, 23).addBox(-0.5F, 2F, 1F, 1F, 6F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.8378F, 0.0F, 0.0F));
        PartDefinition foot0 = strut0.addOrReplaceChild("foot0", CubeListBuilder.create()
                .texOffs(70, 30).addBox(-1.5F, -1F, -1.5F, 3F, 1F, 3F)
                .texOffs(48, 35).addBox(-1F, -1F, -2.5F, 2F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, 9F, 0.0F, 0.8378F, 0.0F, 0.0F));
        PartDefinition leg1 = base.addOrReplaceChild("leg1", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, -6F, 0.0F, 0.0F, -5.236F, 0.0F));
        PartDefinition strut1 = leg1.addOrReplaceChild("strut1", CubeListBuilder.create()
                .texOffs(80, 0).addBox(-1F, 0.0F, -1F, 2F, 9F, 2F)
                .texOffs(82, 30).addBox(-1.5F, 4F, -1.5F, 3F, 1F, 3F)
                .texOffs(88, 23).addBox(-0.5F, 2F, 1F, 1F, 6F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.8378F, 0.0F, 0.0F));
        PartDefinition foot1 = strut1.addOrReplaceChild("foot1", CubeListBuilder.create()
                .texOffs(70, 30).addBox(-1.5F, -1F, -1.5F, 3F, 1F, 3F)
                .texOffs(48, 35).addBox(-1F, -1F, -2.5F, 2F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, 9F, 0.0F, 0.8378F, 0.0F, 0.0F));
        PartDefinition leg2 = base.addOrReplaceChild("leg2", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, -6F, 0.0F, 0.0F, -7.3304F, 0.0F));
        PartDefinition strut2 = leg2.addOrReplaceChild("strut2", CubeListBuilder.create()
                .texOffs(80, 0).addBox(-1F, 0.0F, -1F, 2F, 9F, 2F)
                .texOffs(82, 30).addBox(-1.5F, 4F, -1.5F, 3F, 1F, 3F)
                .texOffs(88, 23).addBox(-0.5F, 2F, 1F, 1F, 6F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.8378F, 0.0F, 0.0F));
        PartDefinition foot2 = strut2.addOrReplaceChild("foot2", CubeListBuilder.create()
                .texOffs(70, 30).addBox(-1.5F, -1F, -1.5F, 3F, 1F, 3F)
                .texOffs(48, 35).addBox(-1F, -1F, -2.5F, 2F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, 9F, 0.0F, 0.8378F, 0.0F, 0.0F));
        PartDefinition head = base.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(24, 23).addBox(-3F, 2F, -3F, 6F, 1F, 6F),
                PartPose.offsetAndRotation(0.0F, -16F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition pitch = head.addOrReplaceChild("pitch", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4F, -3F, -4F, 8F, 5F, 8F)
                .texOffs(0, 23).addBox(-3F, -4F, -3F, 6F, 1F, 6F)
                .texOffs(14, 30).addBox(-3F, -2.5F, -5F, 6F, 4F, 1F)
                .texOffs(48, 23).addBox(-3F, -2.5F, 4F, 6F, 4F, 3F)
                .texOffs(0, 30).addBox(-2F, 1.5F, 4F, 4F, 2F, 3F)
                .texOffs(0, 35).addBox(-3.5F, -3.5F, -5.5F, 7F, 1F, 2F)
                .texOffs(88, 0).addBox(-4.5F, 1.5F, -4.5F, 9F, 1F, 9F)
                .texOffs(94, 30).addBox(-4.5F, -4F, 1F, 1F, 2F, 2F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition barrel = pitch.addOrReplaceChild("barrel", CubeListBuilder.create()
                .texOffs(0, 13).addBox(-1.5F, -1.5F, -7F, 3F, 3F, 7F)
                .texOffs(38, 30).addBox(-2F, -2F, -4F, 4F, 4F, 1F)
                .texOffs(28, 30).addBox(-2F, -2F, -2F, 4F, 4F, 1F)
                .texOffs(66, 23).addBox(-0.5F, -2.5F, -6F, 1F, 1F, 6F)
                .texOffs(92, 23).addBox(-2F, -2F, -8F, 4F, 4F, 2F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -5F, 0.0F, 0.0F, 0.0F));
        PartDefinition muzzle_glow = barrel.addOrReplaceChild("muzzle_glow", CubeListBuilder.create()
                .texOffs(24, 35).addBox(-1F, -1F, -0.25F, 2F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -8F, 0.0F, 0.0F, 0.0F));
        PartDefinition flash = barrel.addOrReplaceChild("flash", CubeListBuilder.create()
                .texOffs(48, 30).addBox(-2F, -2F, -0.5F, 4F, 4F, 1F)
                .texOffs(34, 35).addBox(-3F, -0.5F, -1.0F, 6F, 1F, 1F)
                .texOffs(80, 23).addBox(-0.5F, -3F, -1.0F, 1F, 6F, 1F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -8.5F, 0.0F, 0.0F, 0.0F));
        PartDefinition coil_l = pitch.addOrReplaceChild("coil_l", CubeListBuilder.create()
                .texOffs(58, 30).addBox(-1.5F, 1.5F, -1.5F, 3F, 1F, 3F)
                .texOffs(58, 30).addBox(-1.5F, -0.5F, -1.5F, 3F, 1F, 3F)
                .texOffs(58, 30).addBox(-1.5F, -2.5F, -1.5F, 3F, 1F, 3F),
                PartPose.offsetAndRotation(5.5F, -0.5F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition coil_l_glow = coil_l.addOrReplaceChild("coil_l_glow", CubeListBuilder.create()
                .texOffs(68, 13).addBox(-1.0F, -3.0F, -1F, 2F, 6F, 2F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition coil_r = pitch.addOrReplaceChild("coil_r", CubeListBuilder.create()
                .texOffs(58, 30).addBox(-1.5F, 1.5F, -1.5F, 3F, 1F, 3F)
                .texOffs(58, 30).addBox(-1.5F, -0.5F, -1.5F, 3F, 1F, 3F)
                .texOffs(58, 30).addBox(-1.5F, -2.5F, -1.5F, 3F, 1F, 3F),
                PartPose.offsetAndRotation(-5.5F, -0.5F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition coil_r_glow = coil_r.addOrReplaceChild("coil_r_glow", CubeListBuilder.create()
                .texOffs(68, 13).addBox(-1.0F, -3.0F, -1F, 2F, 6F, 2F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition crystal_seat = pitch.addOrReplaceChild("crystal_seat", CubeListBuilder.create()
                .texOffs(112, 23).addBox(-2F, -1F, -2F, 4F, 1F, 4F)
                .texOffs(30, 35).addBox(1F, -3F, -0.5F, 1F, 2F, 1F)
                .texOffs(30, 35).addBox(-2F, -3F, -0.5F, 1F, 2F, 1F)
                .texOffs(30, 35).addBox(-0.5F, -3F, -2F, 1F, 2F, 1F)
                .texOffs(30, 35).addBox(-0.5F, -3F, 1F, 1F, 2F, 1F),
                PartPose.offsetAndRotation(0.0F, -4F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition crystal = crystal_seat.addOrReplaceChild("crystal", CubeListBuilder.create()
                .texOffs(104, 23).addBox(-1F, -2.0F, -1F, 2F, 4F, 2F)
                .texOffs(54, 35).addBox(-0.5F, -3.0F, -0.5F, 1F, 1F, 1F),
                PartPose.offsetAndRotation(0.0F, -2.5F, 0.0F, 0.0F, -0.7854F, 0.0F));
        return LayerDefinition.create(mesh, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    /** Os du modèle cuit, rangés par indice. */
    public static ModelPart[] parts(ModelPart root) {
        ModelPart[] parts = new ModelPart[COUNT];
        parts[0] = root.getChild("base");
        parts[1] = root.getChild("base").getChild("gear");
        parts[2] = root.getChild("base").getChild("gear").getChild("gear_diag");
        parts[3] = root.getChild("base").getChild("hub_glow");
        parts[4] = root.getChild("base").getChild("leg0");
        parts[5] = root.getChild("base").getChild("leg0").getChild("strut0");
        parts[6] = root.getChild("base").getChild("leg0").getChild("strut0").getChild("foot0");
        parts[7] = root.getChild("base").getChild("leg1");
        parts[8] = root.getChild("base").getChild("leg1").getChild("strut1");
        parts[9] = root.getChild("base").getChild("leg1").getChild("strut1").getChild("foot1");
        parts[10] = root.getChild("base").getChild("leg2");
        parts[11] = root.getChild("base").getChild("leg2").getChild("strut2");
        parts[12] = root.getChild("base").getChild("leg2").getChild("strut2").getChild("foot2");
        parts[13] = root.getChild("base").getChild("head");
        parts[14] = root.getChild("base").getChild("head").getChild("pitch");
        parts[15] = root.getChild("base").getChild("head").getChild("pitch").getChild("barrel");
        parts[16] = root.getChild("base").getChild("head").getChild("pitch").getChild("barrel").getChild("muzzle_glow");
        parts[17] = root.getChild("base").getChild("head").getChild("pitch").getChild("barrel").getChild("flash");
        parts[18] = root.getChild("base").getChild("head").getChild("pitch").getChild("coil_l");
        parts[19] = root.getChild("base").getChild("head").getChild("pitch").getChild("coil_l").getChild("coil_l_glow");
        parts[20] = root.getChild("base").getChild("head").getChild("pitch").getChild("coil_r");
        parts[21] = root.getChild("base").getChild("head").getChild("pitch").getChild("coil_r").getChild("coil_r_glow");
        parts[22] = root.getChild("base").getChild("head").getChild("pitch").getChild("crystal_seat");
        parts[23] = root.getChild("base").getChild("head").getChild("pitch").getChild("crystal_seat").getChild("crystal");
        return parts;
    }
}
