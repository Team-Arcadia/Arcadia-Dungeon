package com.arcadia.dungeon.client.anim;

import com.arcadia.dungeon.core.fx.PoseClip;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Quaternionf;

/**
 * Objet en main principale en 1re personne pendant une pose : le rendu vanilla de la main est remplacé par la
 * même position de base ({@code applyItemArmTransform} vanilla) plus le décalage de la pose, sans l'élan vanilla.
 * Aucune allocation : un seul quaternion réutilisé.
 */
final class FirstPersonPoses {

    private static final float[] OUT = new float[PoseClip.CHANNELS];
    private static final Quaternionf ROTATION = new Quaternionf();
    private static final float DEG = (float) (Math.PI / 180);

    private FirstPersonPoses() {}

    static void render(RenderHandEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ItemStack stack = event.getItemStack();
        if (event.getHand() != InteractionHand.MAIN_HAND || player == null || stack.isEmpty()
                || player.isUsingItem() || player.isScoping()) {
            return;
        }
        float w = PlayerPoses.firstPerson(player, event.getPartialTick(), OUT);
        if (w <= 0) {
            return;
        }
        event.setCanceled(true);
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        float side = right ? 1 : -1;
        float equip = event.getEquipProgress() * (1 - w);
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(side * 0.56f, -0.52f + equip * -0.6f, -0.72f);
        pose.translate(side * OUT[PoseClip.FP_X] * w, OUT[PoseClip.FP_Y] * w, OUT[PoseClip.FP_Z] * w);
        pose.mulPose(ROTATION.rotationY(side * OUT[PoseClip.FP_YAW] * w * DEG));
        pose.mulPose(ROTATION.rotationX(OUT[PoseClip.FP_PITCH] * w * DEG));
        pose.mulPose(ROTATION.rotationZ(side * OUT[PoseClip.FP_ROLL] * w * DEG));
        minecraft.getEntityRenderDispatcher().getItemInHandRenderer().renderItem(player, stack,
                right ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND,
                !right, pose, event.getMultiBufferSource(), event.getPackedLight());
        pose.popPose();
    }
}
