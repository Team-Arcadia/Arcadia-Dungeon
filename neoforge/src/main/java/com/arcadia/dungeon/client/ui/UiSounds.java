package com.arcadia.dungeon.client.ui;

import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** Sons d'interface (clic et niveau du mod, le reste vanilla), joués à volume discret. */
public final class UiSounds {

    private UiSounds() {}

    public static void click(float pitch) {
        play(ModSounds.UI_CLICK, pitch, 0.5f);
    }

    /** Changement d'onglet ou de page. */
    public static void page() {
        play(SoundEvents.BOOK_PAGE_TURN, 1.1f, 0.6f);
    }

    public static void tick(float pitch) {
        play(SoundEvents.EXPERIENCE_ORB_PICKUP, pitch, 0.15f);
    }

    public static void levelUp() {
        play(ModSounds.LEVEL_UP, 1.0f, 0.6f);
    }

    /** Rang de talent pris. */
    public static void talent() {
        play(ModSounds.LEVEL_UP, 1.25f, 0.4f);
    }

    /** Quête acceptée ({@code false}) ou finie, réclamée ({@code true}). */
    public static void quest(boolean done) {
        if (done) {
            play(ModSounds.LEVEL_UP, 1.5f, 0.45f);
        } else {
            play(SoundEvents.NOTE_BLOCK_CHIME, 1.1f, 0.4f);
        }
    }

    public static void victory() {
        play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 0.5f);
    }

    public static void defeat() {
        play(SoundEvents.BEACON_DEACTIVATE, 0.8f, 0.6f);
    }

    public static void ready() {
        play(SoundEvents.NOTE_BLOCK_CHIME, 1.4f, 0.4f);
    }

    private static void play(Holder<SoundEvent> sound, float pitch, float volume) {
        play(sound.value(), pitch, volume);
    }

    private static void play(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }
}
