package com.arcadia.dungeon.client.mist;

import com.arcadia.dungeon.client.fx.FxConfig;
import com.arcadia.dungeon.client.fx.ScreenFx;
import com.arcadia.dungeon.item.ModItems;
import com.arcadia.dungeon.mist.MistTravel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/**
 * Charge du sceptre vue par son porteur (opérateur) : couleurs qui se retirent, champ de vision qui se resserre, voile
 * nacré sur les bords, battement sourd de plus en plus rapproché, engrenages du sceptre qui accélèrent. Purement
 * visuel : la durée qui compte est celle du serveur.
 */
public final class MistCharge {

    private static int ticks;
    private static int previous;
    private static int nextBeat;

    private MistCharge() {}

    static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        boolean charging = player != null && player.isUsingItem() && player.getUseItem().is(ModItems.MIST_SCEPTER.get())
                && player.hasPermissions(2) && !MistCinematic.active();
        previous = ticks;
        if (!charging) {
            if (ticks >= MistTravel.CHARGE_TICKS && player != null
                    && com.arcadia.dungeon.item.ScepterStyle.of(player.getMainHandItem())
                    != com.arcadia.dungeon.item.ScepterStyle.KEY) {
                // Secousse et onde : au moment où le sceptre touche le sol (MistGesture). La clé sonne en tournant.
                MistSounds.release();
            }
            ticks = 0;
            previous = 0;
            nextBeat = 0;
            return;
        }
        ticks++;
        if (ticks == 1) {
            MistSounds.chargeStart();
        }
        float p = progress(ticks);
        float cine = Math.max(0.35f, FxConfig.spellCinematics());
        ScreenFx.desaturate(0.8f * p * cine);
        ScreenFx.pullFov(0.07f * p * cine);
        if (ticks >= nextBeat) {
            MistSounds.heartbeat(p);
            nextBeat = ticks + Math.round(Mth.lerp(p, 22, 11));
        }
        if (ticks == MistTravel.CHARGE_TICKS) {
            MistSounds.chargeFull();
        }
    }

    private static float progress(float t) {
        return Mth.clamp(t / MistTravel.CHARGE_TICKS, 0, 1);
    }

    /** Charge visible de 0 à 1 (interpolée). */
    public static float amount(float partial) {
        if (ticks == 0) {
            return 0;
        }
        return progress(Mth.lerp(partial, previous, ticks));
    }

    /** Ticks de charge (vitesse des engrenages du sceptre). */
    public static int ticks() {
        return ticks;
    }

    static void clear() {
        ticks = 0;
        previous = 0;
        nextBeat = 0;
    }
}
