package com.arcadia.dungeon.client.mist;

import com.arcadia.dungeon.mist.MistHall;
import com.arcadia.dungeon.mist.OrbTint;
import com.arcadia.dungeon.net.MistScene;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * Sons du voyage : charge, battement, montée de brume, percée des nuages, allumage de la boule, teinte, redescente ;
 * nappe d'ambiance en boucle tant qu'on est dans la salle (la musique, elle, passe par le directeur de musique).
 */
final class MistSounds {

    private static final RandomSource RANDOM = RandomSource.create();
    private static SoundInstance ambience;
    private static int recheck;

    private MistSounds() {}

    private static void play(Holder<SoundEvent> sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound.value(), pitch, volume));
    }

    static void chargeStart() {
        play(ModSounds.MIST_CHARGE, 1, 0.8f);
    }

    static void chargeFull() {
        play(ModSounds.MIST_CHARGE_FULL, 1, 0.7f);
    }

    static void heartbeat(float p) {
        play(ModSounds.MIST_HEARTBEAT, 0.9f + 0.15f * p, 0.45f + 0.45f * p);
    }

    static void release() {
        play(ModSounds.MIST_RELEASE, 1, 0.9f);
    }

    /** Clé du sceptre tournée : déclic aigu, puis la porte de lumière s'ouvre. */
    static void keyTurn() {
        play(ModSounds.MIST_RELEASE, 1.35f, 0.75f);
        play(ModSounds.MIST_DOOR, 1, 0.85f);
    }

    static void onScene(int kind, OrbTint tint) {
        switch (kind) {
            case MistScene.DEPART, MistScene.LEAVE -> play(ModSounds.MIST_RISE, 1, 0.9f);
            case MistScene.BACK -> play(ModSounds.MIST_DESCEND, 1, 0.8f);
            case MistScene.TINT -> play(ModSounds.MIST_TINT, 0.85f + 0.1f * tint.ordinal(), 0.8f);
            default -> {
            }
        }
    }

    /** Un tick client : temps forts du vol, nappe de la salle. */
    static void tick(int flightAge) {
        if (MistCinematic.mode() == MistCinematic.Mode.FLIGHT && !MistCinematic.shortCut()) {
            if (flightAge == 50) {
                play(ModSounds.MIST_BREACH, 1, 0.8f);
            } else if (flightAge == MistCinematic.IGNITE) {
                play(ModSounds.MIST_ORB, 1, 0.9f);
            } else if (flightAge == 214) {
                play(ModSounds.MIST_DOOR, 1, 0.5f);
            }
        }
        Minecraft minecraft = Minecraft.getInstance();
        boolean inHall = minecraft.level != null && minecraft.level.dimension() == MistHall.KEY;
        var manager = minecraft.getSoundManager();
        if (inHall && --recheck <= 0 && (ambience == null || !manager.isActive(ambience))) {
            recheck = 100;
            ambience = new SimpleSoundInstance(ModSounds.MIST_AMBIENCE.get().getLocation(), SoundSource.AMBIENT, 1, 1,
                    RANDOM, true, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
            manager.play(ambience);
        } else if (!inHall && ambience != null) {
            manager.stop(ambience);
            ambience = null;
        }
    }

    static void clear() {
        if (ambience != null) {
            Minecraft.getInstance().getSoundManager().stop(ambience);
            ambience = null;
        }
    }
}
