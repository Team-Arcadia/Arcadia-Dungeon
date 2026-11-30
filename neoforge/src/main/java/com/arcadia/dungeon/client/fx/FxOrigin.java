package com.arcadia.dungeon.client.fx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Point de départ des effets lancés : pointe de l'objet tenu, approchée côté client à partir des yeux, du regard
 * et de la main du lanceur (bâton : pointe du cristal ; marteau : tête ; clé : mâchoires). Appelé à l'arrivée
 * d'un effet seulement.
 */
final class FxOrigin {

    private FxOrigin() {}

    /** Le lanceur visible et proche du point de l'effet, sinon {@code null}. */
    static Player caster(FxInstance fx) {
        ClientLevel level = Minecraft.getInstance().level;
        Player caster = level == null || fx.casterId == null ? null : level.getPlayerByUUID(fx.casterId);
        return caster != null && caster.distanceToSqr(fx.x, fx.y, fx.z) < 64 * 64 ? caster : null;
    }

    static boolean isLocal(FxInstance fx) {
        Player me = Minecraft.getInstance().player;
        return me != null && me.getUUID().equals(fx.casterId);
    }

    /** Hauteur de la pointe au-dessus de la main (blocs), d'après le modèle de l'objet (pixels 0..16, main à 8). */
    private static float tipHeight(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0.1f;
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return switch (key.getPath()) {
            case "mage_staff" -> (24 - 8) / 16f * 0.9f;
            case "guardian_hammer" -> (20.5f - 8) / 16f * 0.9f;
            case "engineer_wrench" -> (16.5f - 8) / 16f * 0.9f;
            default -> 0.3f;
        };
    }

    /**
     * Remplit {@code fx.ox/oy/oz} avec la pointe de l'objet tenu en main principale ; sans lanceur visible, garde
     * le point du message relevé à hauteur de main.
     */
    static void fromHeldTip(FxInstance fx) {
        Player caster = caster(fx);
        if (caster == null) {
            fx.ox = fx.x;
            fx.oy = fx.y + 1.3;
            fx.oz = fx.z;
            return;
        }
        float yaw = (float) Math.toRadians(caster.getYRot());
        float pitch = (float) Math.toRadians(caster.getXRot());
        double lx = -Math.sin(yaw) * Math.cos(pitch);
        double ly = -Math.sin(pitch);
        double lz = Math.cos(yaw) * Math.cos(pitch);
        // Droite horizontale du regard.
        double rx = -Math.cos(yaw);
        double rz = -Math.sin(yaw);
        double side = caster.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        double tip = tipHeight(caster.getMainHandItem());
        fx.ox = caster.getX() + lx * 0.55 + rx * 0.36 * side;
        fx.oy = caster.getEyeY() - 0.42 + ly * 0.55 + tip;
        fx.oz = caster.getZ() + lz * 0.55 + rz * 0.36 * side;
    }

    /**
     * Pointe de l'objet tenu par {@code player} à l'image {@code partial} (positions et angles interpolés), dans
     * {@code out} (x, y, z) ; même géométrie que {@link #fromHeldTip}. Sans allocation (chemin de rendu).
     */
    static void heldTip(Player player, float partial, double[] out) {
        float yaw = (float) Math.toRadians(player.getViewYRot(partial));
        float pitch = (float) Math.toRadians(player.getViewXRot(partial));
        double lx = -Math.sin(yaw) * Math.cos(pitch);
        double ly = -Math.sin(pitch);
        double lz = Math.cos(yaw) * Math.cos(pitch);
        double rx = -Math.cos(yaw);
        double rz = -Math.sin(yaw);
        double side = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        double tip = tipHeight(player.getUseItem().isEmpty() ? player.getMainHandItem() : player.getUseItem());
        double x = player.xOld + (player.getX() - player.xOld) * partial;
        double y = player.yOld + (player.getY() - player.yOld) * partial + player.getEyeHeight();
        double z = player.zOld + (player.getZ() - player.zOld) * partial;
        out[0] = x + lx * 0.55 + rx * 0.36 * side;
        out[1] = y - 0.42 + ly * 0.55 + tip;
        out[2] = z + lz * 0.55 + rz * 0.36 * side;
    }

    /** Direction du regard du lanceur dans {@code out} (3 valeurs) ; repli sur le lacet du message. */
    static void look(FxInstance fx, float[] out) {
        Player caster = caster(fx);
        float yaw = (float) Math.toRadians(caster == null ? fx.yaw : caster.getYRot());
        float pitch = caster == null ? 0 : (float) Math.toRadians(caster.getXRot());
        out[0] = (float) (-Math.sin(yaw) * Math.cos(pitch));
        out[1] = (float) -Math.sin(pitch);
        out[2] = (float) (Math.cos(yaw) * Math.cos(pitch));
    }
}
