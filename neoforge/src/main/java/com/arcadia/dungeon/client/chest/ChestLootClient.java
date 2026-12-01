package com.arcadia.dungeon.client.chest;

import com.arcadia.dungeon.core.gear.ChestStyle;
import com.arcadia.dungeon.net.ChestLootAction;
import com.arcadia.dungeon.net.ChestLootState;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Butin d'un coffre de donjon côté client. Première ouverture : l'animation du coffre se joue en vue libre (aucun écran),
 * la caméra se rapproche un peu (champ de vision resserré, réglé par l'option vanilla des effets de champ de vision),
 * puis l'écran de butin ({@link ChestLootScreen}) s'ouvre. Coffre rouvert : l'écran s'ouvre aussitôt. Une mise à jour
 * du serveur pendant que l'écran est ouvert lui est passée. Rien n'est alloué à l'image. Client seulement.
 */
public final class ChestLootClient {

    /** Délai avant l'écran (ticks) : fin du couvercle et de la gerbe de l'allure. */
    private static final int[] DELAY = {34, 36, 38, 44, 50};
    /** Resserrement du champ de vision pendant l'animation (part). */
    private static final float ZOOM = 0.12F;
    /** Au-delà, l'animation est abandonnée (le butin reste au coffre). */
    private static final double MAX_DISTANCE_SQR = 10 * 10;

    private static ChestLootState pending;
    private static long openAt;
    private static int delay;
    private static float zoom;
    private static float zoomPrev;
    private static float zoomTarget;

    private ChestLootClient() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeFov event) -> {
            float z = Mth.lerp((float) event.getPartialTick(), zoomPrev, zoom);
            if (z > 0.001F) {
                float scale = Minecraft.getInstance().options.fovEffectScale().get().floatValue();
                event.setFOV(event.getFOV() * (1 - ZOOM * scale * z));
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clear());
    }

    /** Message du serveur. */
    public static void receive(ChestLootState state) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (mc.screen instanceof ChestLootScreen screen && screen.pos() == state.pos()) {
            screen.update(state);
            return;
        }
        if (state.opening()) {
            pending = state;
            ChestStyle style = ChestStyle.byOrdinal(state.style());
            delay = DELAY[style == null ? 0 : style.ordinal()];
            openAt = mc.level.getGameTime() + delay;
            return;
        }
        if (state.entries().isEmpty()) {
            mc.player.displayClientMessage(Component.translatable("arcadia_dungeon.chest.empty"), true);
            return;
        }
        if (mc.screen == null) {
            mc.setScreen(new ChestLootScreen(state, false));
        }
    }

    /** Vrai pendant l'animation d'ouverture, avant l'écran (auto-test). */
    public static boolean animating() {
        return pending != null;
    }

    /** Écran ouvert à la main (auto-test) : même chemin que la fin de l'animation. */
    public static void openNow() {
        if (pending != null) {
            openAt = Long.MIN_VALUE;
        }
    }

    static void send(long pos, int action, int entry) {
        if (Minecraft.getInstance().getConnection() != null) {
            PacketDistributor.sendToServer(new ChestLootAction(pos, action, entry));
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        zoomTarget = 0;
        if (pending != null && mc.level != null && mc.player != null) {
            BlockPos pos = BlockPos.of(pending.pos());
            if (mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > MAX_DISTANCE_SQR) {
                pending = null;
            } else {
                long now = mc.level.getGameTime();
                float t = 1F - Mth.clamp((openAt - now) / (float) Math.max(1, delay), 0F, 1F);
                zoomTarget = Mth.clamp(t * 2.2F, 0F, 1F);
                if (now >= openAt && mc.screen == null) {
                    mc.setScreen(new ChestLootScreen(pending, true));
                    pending = null;
                }
            }
        } else if (pending != null) {
            pending = null;
        }
        if (mc.screen instanceof ChestLootScreen) {
            zoomTarget = 1;
        }
        zoomPrev = zoom;
        zoom += (zoomTarget - zoom) * 0.25F;
        if (Math.abs(zoom - zoomTarget) < 0.002F) {
            zoom = zoomTarget;
        }
    }

    public static void clear() {
        pending = null;
        zoom = 0;
        zoomPrev = 0;
        zoomTarget = 0;
    }
}
