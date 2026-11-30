package com.arcadia.dungeon.client.sanctuary;

import com.arcadia.dungeon.client.fx.mesh.FxBaked;
import com.arcadia.dungeon.client.fx.mesh.FxSolids;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import com.arcadia.dungeon.item.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Quaternionf;

/**
 * Géométrie pleine du lieu central, mise en cache sur la carte graphique ({@link FxBaked}) et posée à chaque image
 * par une matrice : engrenages des pans diagonaux (un grand, deux qui s'y engrènent), couronne dentée du sol,
 * astrolabe (anneaux qui tournent sur des axes différents autour d'un cœur de cristal), conduites de cuivre avec
 * brides et volants, colliers des tubes lumineux, cristaux flottants, balance à engrenages et piles de pièces du
 * marchand ; armes des quatre classes en lévitation sur les socles du maître des classes. Rien d'alloué par image.
 */
final class HallSolids {

    private static final ResourceLocation AMETHYST = ResourceLocation.withDefaultNamespace("block/amethyst_block");
    private static final ResourceLocation GOLD = FxSolids.BRASS;
    private static final int BRASS = 0xFFE6C27A;
    private static final int COPPER = 0xFFD49A74;
    private static final float BIG = 2.2f;
    private static final float SMALL = 1.1f;
    private static final float TINY = 0.7f;
    /** Socles du maître des classes : u, v (repère du stand) ; ordre des classes du HUD (gardien, mage, ingénieur, chasseur). */
    static final float[][] PEDESTALS = {{-3, 2}, {-2, 3}, {2, 3}, {3, 2}};

    private static final FxBaked BIG_GEAR = new FxBaked(b -> b.gear(BIG, 0.22f, 24, GOLD, BRASS));
    private static final FxBaked SMALL_GEAR = new FxBaked(b -> b.gear(SMALL, 0.2f, 12, FxSolids.COPPER, COPPER));
    private static final FxBaked TINY_GEAR = new FxBaked(b -> b.gear(TINY, 0.18f, 8, GOLD, BRASS));
    private static final FxBaked FLOOR_RIM = new FxBaked(b -> b.rim(5.0f, 0.2f, 0.06f, 72, 24, FxSolids.COPPER,
            0xFFE8A070));
    private static final FxBaked ASTRO_OUTER = new FxBaked(b -> b.light(15).rim(2.4f, 0.15f, 0.12f, 44, 24, GOLD, BRASS));
    private static final FxBaked ASTRO_BAND = new FxBaked(b -> b.light(15).rim(2.75f, 0.1f, 0.2f, 56, 12,
            FxSolids.COPPER, COPPER));
    private static final FxBaked ASTRO_MID = new FxBaked(b -> b.light(15).rim(1.95f, 0.12f, 0.1f, 34, 12, GOLD, BRASS));
    private static final FxBaked ASTRO_INNER = new FxBaked(b -> b.light(15).rim(1.45f, 0.1f, 0.08f, 26, 8,
            FxSolids.COPPER, COPPER));
    private static final FxBaked CRYSTAL = new FxBaked(HallSolids::crystal);
    private static final FxBaked PIPE = new FxBaked(HallSolids::pipe);
    private static final FxBaked CLAMP = new FxBaked(b -> {
        b.box(0, 0, 0, 0.1f, 0.34f, 0.34f, GOLD, BRASS);
        b.box(0, -0.22f, 0, 0.08f, 0.12f, 0.08f, FxSolids.DARK, 0xFFA0A0A8);
    });
    private static final FxBaked BALANCE = new FxBaked(HallSolids::balanceBase);
    private static final FxBaked BEAM = new FxBaked(b -> {
        b.box(0, 0, 0, 0.86f, 0.045f, 0.05f, GOLD, BRASS);
        b.box(-0.43f, 0, 0, 0.06f, 0.08f, 0.08f, GOLD, BRASS);
        b.box(0.43f, 0, 0, 0.06f, 0.08f, 0.08f, GOLD, BRASS);
    });
    private static final FxBaked PAN = new FxBaked(HallSolids::pan);
    private static final FxBaked COINS = new FxBaked(HallSolids::coins);

    private static final PoseStack POSE = new PoseStack();
    private static final Quaternionf Q = new Quaternionf();
    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();
    private static final double[] AT = new double[3];
    private static ItemStack[] weapons;
    private static double camX;
    private static double camY;
    private static double camZ;

    private HallSolids() {}

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || !HallFrame.here()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        float time = minecraft.level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        camX = cam.x;
        camY = cam.y;
        camZ = cam.z;
        if (FxBaked.begin()) {
            try {
                wallGears(time);
                floor(time);
                if (!HallFrame.legacy()) {
                    astrolabe(time);
                }
                pipes();
                crystals(time);
                merchant(time);
            } finally {
                FxBaked.end();
            }
        }
        weapons(minecraft, time);
    }

    // ---------------------------------------------------------------- salle

    private static void wallGears(float time) {
        float spin = time * 0.25f;
        double y = HallFrame.y(HallFrame.WALL_GEAR_Y);
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                float face = (float) Math.toDegrees(Math.atan2(-sx, -sz));
                // Les trois s'engrènent : vitesses au rapport des rayons.
                gear(BIG_GEAR, sx, sz, HallFrame.BIG_H, y, face, spin);
                gear(SMALL_GEAR, sx, sz, HallFrame.SMALL_H, y + HallFrame.SMALL_DY, face, -spin * BIG / SMALL + 15);
                gear(TINY_GEAR, sx, sz, HallFrame.TINY_H, y + HallFrame.TINY_DY, face, -spin * BIG / TINY + 22);
            }
        }
    }

    private static void gear(FxBaked mesh, int sx, int sz, double h, double y, float face, float spin) {
        HallFrame.wall(sx, sz, h, HallFrame.WALL_GEAR_OFF, AT);
        at(AT[0], y, AT[2]);
        yaw(face);
        roll(spin);
        mesh.draw(POSE);
        POSE.popPose();
    }

    private static void floor(float time) {
        at(HallFrame.x(HallFrame.CX), HallFrame.y(HallFrame.FLOOR + 0.035), HallFrame.z(HallFrame.CZ));
        pitch(90);
        roll(time * 0.06f);
        FLOOR_RIM.draw(POSE);
        POSE.popPose();
    }

    private static void astrolabe(float time) {
        double x = HallFrame.x(HallFrame.CX);
        double y = HallFrame.y(HallFrame.ASTRO_Y);
        double z = HallFrame.z(HallFrame.CZ);
        at(x, y, z);
        yaw(time * 0.3f);
        ASTRO_OUTER.draw(POSE);
        POSE.popPose();
        at(x, y, z);
        pitch(90);
        roll(-time * 0.15f);
        ASTRO_BAND.draw(POSE);
        POSE.popPose();
        at(x, y, z);
        yaw(time * 0.5f);
        pitch(67);
        roll(time * 1.1f);
        ASTRO_MID.draw(POSE);
        POSE.popPose();
        at(x, y, z);
        yaw(-time * 0.8f);
        pitch(-35);
        roll(-time * 1.6f);
        ASTRO_INNER.draw(POSE);
        POSE.popPose();
        at(x, y, z);
        yaw(time * 1.4f);
        float pulse = HallGlowFx.pulse(time * 0.05f);
        FxBaked.tint(0.85f + 0.3f * pulse, 0.8f + 0.25f * pulse, 1);
        CRYSTAL.draw(POSE);
        FxBaked.tint(1, 1, 1);
        POSE.popPose();
    }

    private static void pipes() {
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                for (int k = 0; k < 2; k++) {
                    int a = k == 0 ? HallFrame.PIPE_A : HallFrame.PIPE_B;
                    int b = k == 0 ? HallFrame.PIPE_B : HallFrame.PIPE_A;
                    at(HallFrame.x(HallFrame.CX + sx * a), HallFrame.y(HallFrame.FLOOR),
                            HallFrame.z(HallFrame.CZ + sz * b));
                    yaw((float) Math.toDegrees(Math.atan2(-sx * a, -sz * b)));
                    PIPE.draw(POSE);
                    POSE.popPose();
                }
                // Colliers du tube lumineux qui relie les deux conduites au ras du mur.
                for (int i = 1; i < 7; i++) {
                    double t = i / 7.0;
                    double ox = HallFrame.PIPE_A + (HallFrame.PIPE_B - HallFrame.PIPE_A) * t - 0.2;
                    double oz = HallFrame.PIPE_B + (HallFrame.PIPE_A - HallFrame.PIPE_B) * t - 0.2;
                    at(HallFrame.x(HallFrame.CX + sx * ox), HallFrame.y(HallFrame.FLOOR + 1.1),
                            HallFrame.z(HallFrame.CZ + sz * oz));
                    yaw((float) Math.toDegrees(Math.atan2(-sx, -sz)));
                    CLAMP.draw(POSE);
                    POSE.popPose();
                }
            }
        }
    }

    private static void crystals(float time) {
        for (int k = 0; k < 8; k++) {
            double a = Math.toRadians(22.5 + 45 * k);
            double bob = Math.sin(time * 0.03 + k * 1.3) * 0.25;
            at(HallFrame.x(HallFrame.CX + Math.cos(a) * HallFrame.CRYSTAL_R), HallFrame.y(HallFrame.CRYSTAL_Y + bob),
                    HallFrame.z(HallFrame.CZ + Math.sin(a) * HallFrame.CRYSTAL_R));
            yaw(time * 0.6f + k * 40);
            float pulse = HallGlowFx.pulse(time * 0.04f + k * 0.9f);
            FxBaked.tint(0.8f + 0.3f * pulse, 0.75f + 0.25f * pulse, 0.95f + 0.1f * pulse);
            POSE.scale(0.8f, 0.8f, 0.8f);
            CRYSTAL.draw(POSE);
            POSE.popPose();
        }
        FxBaked.tint(1, 1, 1);
    }

    private static void merchant(float time) {
        int role = NpcRole.MERCHANT.ordinal();
        float yaw = -HallFrame.yaw(role);
        HallFrame.stand(role, -1, 4, 2.0, AT);
        at(AT[0], AT[1], AT[2]);
        yaw(yaw);
        BALANCE.draw(POSE);
        float tilt = (float) Math.sin(time * 0.035) * 9;
        local(0, 0.62f, 0);
        roll(tilt);
        BEAM.draw(POSE);
        POSE.popPose();
        for (int side = -1; side <= 1; side += 2) {
            double rad = Math.toRadians(tilt);
            float px = (float) (side * 0.43 * Math.cos(rad));
            float py = (float) (0.62 + side * 0.43 * Math.sin(rad));
            local(px, py, 0);
            PAN.draw(POSE);
            POSE.popPose();
        }
        POSE.popPose();
        HallFrame.stand(role, 0.9, 4.1, 2.0, AT);
        at(AT[0], AT[1], AT[2]);
        yaw(yaw + 20);
        COINS.draw(POSE);
        POSE.popPose();
    }

    /** Armes des quatre classes qui tournent au-dessus des socles du maître des classes. */
    private static void weapons(Minecraft minecraft, float time) {
        if (weapons == null) {
            weapons = new ItemStack[] {new ItemStack(ModItems.GUARDIAN_HAMMER.get()),
                    new ItemStack(ModItems.MAGE_STAFF.get()), new ItemStack(ModItems.ENGINEER_WRENCH.get()),
                    new ItemStack(ModItems.HUNTER_BOW.get())};
        }
        int role = NpcRole.CLASS_MASTER.ordinal();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        for (int k = 0; k < weapons.length; k++) {
            float bob = (float) Math.sin(time * 0.05 + k * 1.7) * 0.08f;
            HallFrame.stand(role, PEDESTALS[k][0], PEDESTALS[k][1], 3.95 + bob, AT);
            POS.set(AT[0], AT[1], AT[2]);
            int light = LevelRenderer.getLightColor(minecraft.level, POS);
            at(AT[0], AT[1], AT[2]);
            yaw(time * 1.2f + k * 90);
            POSE.scale(1.6f, 1.6f, 1.6f);
            minecraft.getItemRenderer().renderStatic(weapons[k], ItemDisplayContext.FIXED, light,
                    OverlayTexture.NO_OVERLAY, POSE, buffers, minecraft.level, k);
            POSE.popPose();
        }
        buffers.endBatch();
    }

    // ---------------------------------------------------------------- repère

    private static void at(double x, double y, double z) {
        POSE.pushPose();
        POSE.translate(x - camX, y - camY, z - camZ);
    }

    private static void local(float x, float y, float z) {
        POSE.pushPose();
        POSE.translate(x, y, z);
    }

    private static void yaw(float degrees) {
        POSE.mulPose(Q.rotationY(degrees * ((float) Math.PI / 180)));
    }

    private static void pitch(float degrees) {
        POSE.mulPose(Q.rotationX(degrees * ((float) Math.PI / 180)));
    }

    private static void roll(float degrees) {
        POSE.mulPose(Q.rotationZ(degrees * ((float) Math.PI / 180)));
    }

    // ---------------------------------------------------------------- formes (construites une fois)

    /** Cristal à facettes : fût debout tourné de 45°, deux éclats penchés. */
    private static void crystal(FxBaked.Builder b) {
        b.light(15);
        b.push(0, 0, 0).yaw(45);
        b.box(0, 0, 0, 0.36f, 1.0f, 0.36f, AMETHYST, 0xFFFFFFFF);
        b.box(0, 0.58f, 0, 0.22f, 0.22f, 0.22f, AMETHYST, 0xFFFFFFFF);
        b.box(0, -0.58f, 0, 0.22f, 0.22f, 0.22f, AMETHYST, 0xFFFFFFFF);
        b.pop();
        b.push(0.2f, -0.15f, 0).roll(-28).box(0, 0, 0, 0.16f, 0.52f, 0.16f, AMETHYST, 0xFFE8D8FF);
        b.pop();
        b.push(-0.18f, -0.1f, 0.06f).roll(32).pitch(15).box(0, 0, 0, 0.14f, 0.44f, 0.14f, AMETHYST, 0xFFE8D8FF);
        b.pop();
    }

    /** Conduite verticale de 11 blocs : tube à huit pans, brides, volant tourné vers +Z (vers la salle). */
    private static void pipe(FxBaked.Builder b) {
        b.tube(0.21f, 11, 8, FxSolids.COPPER, COPPER);
        for (float y : new float[] {0.08f, 2.5f, 5f, 7.5f, 10.4f}) {
            b.box(0, y, 0, 0.58f, 0.14f, 0.58f, FxSolids.COPPER, 0xFFD89060);
        }
        b.box(0, 2.9f, 0.27f, 0.14f, 0.14f, 0.16f, GOLD, BRASS);
        b.push(0, 2.9f, 0.38f);
        b.rim(0.2f, 0.045f, 0.05f, 8, 4, GOLD, BRASS);
        b.pop();
        b.box(0, 4.2f, 0.25f, 0.22f, 0.22f, 0.1f, GOLD, BRASS);
        b.box(0, 4.2f, 0.31f, 0.15f, 0.15f, 0.02f, ResourceLocation.withDefaultNamespace("block/quartz_block_bottom"),
                0xFFF4EEDC);
    }

    /** Pied, colonne et pivot denté de la balance (le fléau et les plateaux bougent à part). */
    private static void balanceBase(FxBaked.Builder b) {
        b.box(0, 0.03f, 0, 0.42f, 0.06f, 0.26f, FxSolids.DARK, 0xFFB8B0A8);
        b.box(0, 0.1f, 0, 0.3f, 0.08f, 0.18f, GOLD, BRASS);
        b.box(0, 0.38f, 0, 0.05f, 0.5f, 0.05f, GOLD, BRASS);
        b.push(0, 0.62f, 0.04f);
        b.gear(0.1f, 0.03f, 8, FxSolids.COPPER, COPPER);
        b.pop();
        b.box(0, 0.72f, 0, 0.03f, 0.14f, 0.03f, GOLD, BRASS);
    }

    /** Plateau pendu : trois fils et une coupelle de cuivre, deux pièces dedans. */
    private static void pan(FxBaked.Builder b) {
        b.box(0, -0.13f, 0, 0.012f, 0.26f, 0.012f, FxSolids.DARK, 0xFF8A8A90);
        b.box(0, -0.27f, 0, 0.24f, 0.025f, 0.24f, FxSolids.COPPER, COPPER);
        b.box(0, -0.25f, 0, 0.2f, 0.02f, 0.2f, FxSolids.COPPER, 0xFFC88050);
        b.box(0.03f, -0.235f, 0.02f, 0.08f, 0.015f, 0.08f, GOLD, 0xFFFFE08A);
        b.box(-0.04f, -0.22f, -0.03f, 0.08f, 0.015f, 0.08f, GOLD, 0xFFFFE08A);
    }

    /** Trois piles de pièces d'or et quelques pièces éparses sur le comptoir. */
    private static void coins(FxBaked.Builder b) {
        int[][] stacks = {{0, 0, 7}, {14, -8, 4}, {-10, 9, 10}};
        for (int[] s : stacks) {
            for (int i = 0; i < s[2]; i++) {
                float jitter = ((i * 37 + s[0]) % 5 - 2) * 0.004f;
                b.box(s[0] / 100f + jitter, 0.012f + i * 0.026f, s[1] / 100f - jitter, 0.1f, 0.022f, 0.1f, GOLD,
                        0xFFFFE08A);
            }
        }
        b.box(0.05f, 0.012f, 0.16f, 0.1f, 0.022f, 0.1f, GOLD, 0xFFFFD070);
        b.box(-0.17f, 0.012f, -0.05f, 0.1f, 0.022f, 0.1f, GOLD, 0xFFFFD070);
    }
}
