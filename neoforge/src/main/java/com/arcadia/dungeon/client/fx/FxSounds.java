package com.arcadia.dungeon.client.fx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * Sons des effets : sons du mod ({@code ModSounds}) et sons vanilla, superposés avec pitch et volume travaillés, joués par paliers
 * le long de la timeline ({@link #cue}). Rien d'alloué hors des sons eux-mêmes.
 */
public final class FxSounds {

    private FxSounds() {}

    /**
     * Vrai une seule fois, au premier tick où {@code age >= at} ; le bit {@code bit} (1..30) de {@code fx.flags}
     * retient que le palier est passé. Un effet reçu très en retard (plus de 6 ticks après le palier) le saute.
     */
    public static boolean cue(FxInstance fx, int bit, int age, int at) {
        int mask = 1 << bit;
        if ((fx.flags & mask) != 0 || age < at) {
            return false;
        }
        fx.flags |= mask;
        return age - at <= 6;
    }

    public static void play(double x, double y, double z, SoundEvent sound, float volume, float pitch) {
        play(x, y, z, sound, volume, pitch, SoundSource.PLAYERS);
    }

    public static void play(double x, double y, double z, Holder<SoundEvent> sound, float volume, float pitch) {
        play(x, y, z, sound.value(), volume, pitch, SoundSource.PLAYERS);
    }

    public static void hostile(double x, double y, double z, SoundEvent sound, float volume, float pitch) {
        play(x, y, z, sound, volume, pitch, SoundSource.HOSTILE);
    }

    public static void hostile(double x, double y, double z, Holder<SoundEvent> sound, float volume, float pitch) {
        play(x, y, z, sound.value(), volume, pitch, SoundSource.HOSTILE);
    }

    private static void play(double x, double y, double z, SoundEvent sound, float volume, float pitch,
                             SoundSource source) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            level.playLocalSound(x, y, z, sound, source, volume, Math.max(0.5f, Math.min(2f, pitch)), false);
        }
    }
}
