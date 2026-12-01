package com.arcadia.dungeon.client.mist;

import com.arcadia.dungeon.core.fx.PoseClip;
import com.arcadia.dungeon.item.ModItems;
import com.arcadia.dungeon.item.ScepterStyle;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Quaternionf;

/**
 * Pose du geste du sceptre : bras en 3e personne (canaux de {@link PoseClip}, mélangés par
 * {@code PlayerPoses.apply}) et objet en main en 1re personne (dessiné ici à la place du rendu vanilla). Charge :
 * le sceptre monte devant soi puis au-dessus de la tête, main libre ouverte ; plein : pause, petit sursaut du
 * verrouillage ; relâche : planté au sol à deux mains ; annulation : retour fluide. Aucune allocation.
 */
public final class MistGesturePose {

    /** Canaux de la 1re personne : décalage x, y, z, tangage, lacet, roulis (degrés). */
    static final int FX = 0;
    static final int FY = 1;
    static final int FZ = 2;
    static final int FPITCH = 3;
    static final int FYAW = 4;
    static final int FROLL = 5;
    private static final float[] FP = new float[6];
    private static final Quaternionf ROTATION = new Quaternionf();
    private static final float DEG = Mth.DEG_TO_RAD;

    private MistGesturePose() {}

    // ---------------------------------------------------------------- 3e personne

    /** Pose des bras du geste dans {@code out}, rend son poids (0 : aucun geste). */
    public static float thirdPerson(Player player, float partial, float[] out) {
        int slot = MistGesture.slotOf(player.getId());
        if (slot < 0) {
            return 0;
        }
        float w = MistGesture.weight(slot, partial);
        if (w <= 0) {
            return 0;
        }
        float time = player.tickCount + partial;
        int phase = MistGesture.phase(slot);
        java.util.Arrays.fill(out, 0);
        if (MistGesture.style(slot) == ScepterStyle.KEY) {
            keyPose(slot, partial, time, out);
            return w;
        }
        if (phase == MistGesture.RELEASE) {
            charge(1, 6, time, out);
            float age = MistGesture.age(slot, partial);
            float e = 1 - cube(1 - Mth.clamp(age / MistGesture.IMPACT, 0, 1));
            float recoil = age > MistGesture.IMPACT ? Mth.sin(Math.min(1, (age - MistGesture.IMPACT) / 6) * Mth.PI)
                    * 0.12f : 0;
            mix(out, PoseClip.MAIN_X, -0.55f - recoil, e);
            mix(out, PoseClip.MAIN_Y, -0.42f, e);
            mix(out, PoseClip.MAIN_Z, 0, e);
            mix(out, PoseClip.OFF_X, -0.7f - recoil, e);
            mix(out, PoseClip.OFF_Y, 0.5f, e);
            mix(out, PoseClip.OFF_Z, 0, e);
            mix(out, PoseClip.BODY_Y, 0.12f, e);
        } else {
            charge(MistGesture.charge(slot, partial), MistGesture.held(slot, partial), time, out);
        }
        return w;
    }

    /**
     * Clé : le sceptre est tendu droit devant à deux mains, comme une clé vers une serrure invisible ; à la relâche,
     * poussée en avant puis quart de tour du poignet.
     */
    private static void keyPose(int slot, float partial, float time, float[] out) {
        boolean release = MistGesture.phase(slot) == MistGesture.RELEASE;
        float p = release ? 1 : MistGesture.charge(slot, partial);
        float held = release ? 0 : MistGesture.held(slot, partial);
        float a = MistGesture.smooth(p / 0.55f);
        float tremble = (Mth.sin(time * 2.9f) + Mth.sin(time * 4.3f + 1)) * 0.01f * p * (held > 0 ? 0.3f : 1);
        float lock = held > 0 ? Mth.sin(Math.min(1, held / MistGesture.LOCK) * Mth.PI) * 0.08f : 0;
        float thrust = 0;
        float twist = 0;
        if (release) {
            float age = MistGesture.age(slot, partial);
            thrust = MistGesture.smooth(age / 2.5f);
            twist = MistGesture.smooth((age - 2) / (ScepterHeadKey.TURNED - 2));
        }
        out[PoseClip.MAIN_X] = -1.95f * a - 0.15f * thrust + tremble - lock;
        out[PoseClip.MAIN_Y] = -0.2f * a - 0.08f * thrust;
        out[PoseClip.MAIN_Z] = 0.35f * twist + tremble;
        out[PoseClip.OFF_X] = -1.75f * a - 0.15f * thrust - lock;
        out[PoseClip.OFF_Y] = 0.55f * a;
        out[PoseClip.OFF_Z] = -0.15f * a + 0.2f * twist;
        out[PoseClip.BODY_Y] = 0;
    }

    /** Pose de charge : {@code p} 0 à 1, {@code held} ticks au plein. */
    private static void charge(float p, float held, float time, float[] out) {
        float a = MistGesture.smooth(p / 0.4f);
        float b = MistGesture.smooth((p - 0.3f) / 0.7f);
        float lock = held > 0 ? Mth.sin(Math.min(1, held / MistGesture.LOCK) * Mth.PI) * 0.14f : 0;
        float breath = held > MistGesture.LOCK ? Mth.sin((held - MistGesture.LOCK) * 0.12f) * 0.035f : 0;
        float tremble = (Mth.sin(time * 2.9f) + Mth.sin(time * 4.3f + 1)) * 0.012f * p * p * (held > 0 ? 0.3f : 1);
        out[PoseClip.MAIN_X] = -1.3f * a - 1.5f * b - lock + breath + tremble;
        out[PoseClip.MAIN_Y] = -0.18f * a + 0.12f * b;
        out[PoseClip.MAIN_Z] = 0.14f * b + tremble;
        out[PoseClip.OFF_X] = -0.45f * a - 1.85f * b - lock * 0.6f + breath;
        out[PoseClip.OFF_Y] = 0.4f * a - 0.4f * b;
        out[PoseClip.OFF_Z] = -0.1f * a - 0.5f * b;
        out[PoseClip.BODY_Y] = 0;
    }

    private static void mix(float[] out, int channel, float target, float t) {
        out[channel] = Mth.lerp(t, out[channel], target);
    }

    private static float cube(float x) {
        return x * x * x;
    }

    // ---------------------------------------------------------------- 1re personne

    /** Vrai si le geste du joueur local montre encore l'objet en main (début de la relâche pendant la brume). */
    public static boolean handVisible() {
        int slot = MistGesture.localSlot();
        int keep = MistGesture.style(slot < 0 ? 0 : slot) == ScepterStyle.KEY ? 22 : 14;
        return slot >= 0 && MistGesture.phase(slot) == MistGesture.RELEASE && MistGesture.age(slot, 0) < keep;
    }

    /** Décalages de la 1re personne dans {@link #FP}. */
    private static void firstPerson(int slot, float partial, float time) {
        java.util.Arrays.fill(FP, 0);
        int phase = MistGesture.phase(slot);
        float p = phase == MistGesture.RELEASE ? 1 : MistGesture.charge(slot, partial);
        float held = phase == MistGesture.RELEASE ? 6 : MistGesture.held(slot, partial);
        float a = MistGesture.smooth(p / 0.45f);
        float b = MistGesture.smooth((p - 0.3f) / 0.7f);
        float lock = held > 0 ? Mth.sin(Math.min(1, held / MistGesture.LOCK) * Mth.PI) : 0;
        float still = held > 0 ? 0.25f : 1;
        float shake = (0.003f + 0.016f * p * p) * still;
        FP[FX] = -0.18f * a - 0.05f * b + Mth.sin(time * 0.09f) * 0.012f * p
                + (Mth.sin(time * 3.1f) + Mth.sin(time * 5.7f + 2)) * shake;
        FP[FY] = 0.03f * a + 0.1f * b + 0.04f * lock + Mth.sin(time * 0.13f) * 0.01f * p
                + (Mth.sin(time * 3.7f + 1) + Mth.sin(time * 6.3f)) * shake;
        FP[FZ] = -0.3f * a - 0.28f * b;
        FP[FPITCH] = 4 * a + 4 * b - 5 * lock;
        FP[FYAW] = -6 * a;
        FP[FROLL] = 5 * a + 2 * b + Mth.sin(time * 0.07f) * 2 * p;
        if (MistGesture.style(slot) == ScepterStyle.KEY) {
            // Clé tendue devant soi, tête vers l'horizon, puis poussée dans la serrure (le quart de tour est fait
            // par le rendu de l'objet).
            float k = MistGesture.smooth(p / 0.55f);
            float thrust = phase == MistGesture.RELEASE ? MistGesture.smooth(MistGesture.age(slot, partial) / 2.5f) : 0;
            FP[FX] = -0.34f * k + (Mth.sin(time * 3.1f) + Mth.sin(time * 5.7f + 2)) * shake * 0.6f;
            FP[FY] = 0.16f * k + 0.02f * lock + (Mth.sin(time * 3.7f + 1) + Mth.sin(time * 6.3f)) * shake * 0.6f;
            FP[FZ] = -0.12f * k - 0.3f * thrust;
            FP[FPITCH] = -72 * k - 4 * lock;
            FP[FYAW] = 8 * k;
            FP[FROLL] = 0;
            return;
        }
        if (phase == MistGesture.RELEASE) {
            float age = MistGesture.age(slot, partial);
            float e = 1 - cube(1 - Mth.clamp(age / MistGesture.IMPACT, 0, 1));
            FP[FY] -= 1.15f * e;
            FP[FZ] -= 0.25f * e;
            FP[FX] -= 0.05f * e;
            FP[FPITCH] -= 50 * e;
        }
    }

    /** Remplace le rendu vanilla de l'objet en main pendant le geste du joueur local. */
    static void renderHand(RenderHandEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ItemStack stack = event.getItemStack();
        int slot = MistGesture.localSlot();
        if (player == null || slot < 0 || event.getHand() != InteractionHand.MAIN_HAND
                || !stack.is(ModItems.MIST_SCEPTER.get())) {
            return;
        }
        float partial = event.getPartialTick();
        float w = MistGesture.weight(slot, partial);
        if (w <= 0) {
            return;
        }
        event.setCanceled(true);
        if (MistGesture.phase(slot) == MistGesture.RELEASE && MistGesture.age(slot, partial)
                > (MistGesture.style(slot) == ScepterStyle.KEY ? 22 : 12)) {
            return;
        }
        firstPerson(slot, partial, player.tickCount + partial);
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        float side = right ? 1 : -1;
        float equip = event.getEquipProgress() * (1 - w);
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(side * 0.56f, -0.52f + equip * -0.6f, -0.72f);
        pose.translate(side * FP[FX] * w, FP[FY] * w, FP[FZ] * w);
        pose.mulPose(ROTATION.rotationY(side * FP[FYAW] * w * DEG));
        pose.mulPose(ROTATION.rotationX(FP[FPITCH] * w * DEG));
        pose.mulPose(ROTATION.rotationZ(side * FP[FROLL] * w * DEG));
        MistScepterRender.firstPerson(player, stack, slot, partial, right, pose, event.getMultiBufferSource(),
                event.getPackedLight());
        pose.popPose();
    }
}
