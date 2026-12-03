package com.arcadia.dungeon.client;

import com.arcadia.dungeon.net.RunHud;
import com.arcadia.dungeon.sanctuary.SanctuaryNpc;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Musique du mod, côté client seulement : donjon, boss (phase 1 puis 2), lieu central, puis jingle de fin de partie.
 * Pilotée par l'état déjà reçu ({@link ClientState#hud()}, résultat de partie) ; le lieu central est reconnu à un
 * personnage du mod à proximité (vérifié toutes les deux secondes). Tant qu'un morceau du mod joue, la musique
 * vanilla est coupée ({@link SelectMusicEvent}). Fondu enchaîné à chaque changement ; catégorie MUSIC, donc réglée par
 * le volume « Musique » du joueur. Rien n'est alloué par tick hors changement de morceau.
 */
public final class MusicDirector {

    private static final int FADE_IN = 40;
    private static final int FADE_OUT = 30;
    private static final int HUB_SCAN = 40;
    private static final double HUB_RADIUS = 40;

    private static Holder<SoundEvent> wanted;
    private static Track current;
    private static Track jingle;
    private static boolean nearHub;
    private static int scanTimer;

    private MusicDirector() {}

    static void register() {
        ActMusic.register();
        NeoForge.EVENT_BUS.addListener((SelectMusicEvent event) -> {
            if (current != null || jingle != null) {
                event.setMusic(null);
            }
        });
    }

    /** Fin de partie : jingle de victoire ou de défaite, la musique en cours s'efface. */
    static void onResult(int outcome) {
        if (jingle != null) {
            jingle.fadeOut();
        }
        fadeCurrent();
        wanted = null;
        jingle = new Track(outcome == 0 ? ModSounds.MUSIC_VICTORY : ModSounds.MUSIC_DEFEAT, false);
        Minecraft.getInstance().getSoundManager().play(jingle);
    }

    static void tick(Minecraft minecraft) {
        if (jingle != null && (jingle.isStopped() || (jingle.age > 10 && !minecraft.getSoundManager().isActive(jingle)))) {
            jingle = null;
        }
        Holder<SoundEvent> next = jingle != null ? null : choose(minecraft);
        if (current != null && current.isStopped()) {
            current = null;
        }
        if (next != wanted || (next != null && current == null)) {
            wanted = next;
            fadeCurrent();
            if (next != null) {
                current = new Track(next, true);
                minecraft.getSoundManager().play(current);
            }
        }
    }

    static void clear() {
        fadeCurrent();
        if (jingle != null) {
            jingle.fadeOut();
            jingle = null;
        }
        wanted = null;
        nearHub = false;
        ActMusic.clear();
    }

    private static void fadeCurrent() {
        if (current != null) {
            current.fadeOut();
            current = null;
        }
    }

    private static Holder<SoundEvent> choose(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null) {
            nearHub = false;
            return null;
        }
        if (minecraft.level.dimension() == com.arcadia.dungeon.mist.MistHall.KEY) {
            return ModSounds.MUSIC_MIST;
        }
        RunHud hud = ClientState.INSTANCE.hud();
        if (hud != null) {
            // La musique de boss attend la fin de son introduction (caméra, dialogue, boss encore figé).
            boolean boss = hud.hasBoss() && !com.arcadia.dungeon.client.fx.BossIntro.bossHeld();
            Holder<SoundEvent> act = ActMusic.track(player, boss);
            if (act != null) {
                return act;
            }
            if (boss) {
                return hud.bossPhaseTwo() ? ModSounds.MUSIC_BOSS2 : ModSounds.MUSIC_BOSS1;
            }
            return ModSounds.MUSIC_DUNGEON;
        }
        if (--scanTimer <= 0) {
            scanTimer = HUB_SCAN;
            nearHub = !minecraft.level.getEntitiesOfClass(SanctuaryNpc.class,
                    player.getBoundingBox().inflate(HUB_RADIUS)).isEmpty();
        }
        return nearHub ? ModSounds.MUSIC_HUB : null;
    }

    /** Un morceau qui monte en fondu, boucle ou non, et s'efface avant de s'arrêter. */
    private static final class Track extends AbstractTickableSoundInstance {

        private int age;
        private int fadeOutLeft = -1;

        Track(Holder<SoundEvent> sound, boolean loop) {
            super(sound.value(), SoundSource.MUSIC, RandomSource.create());
            this.looping = loop;
            this.delay = 0;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.volume = 0.01F;
        }

        void fadeOut() {
            if (fadeOutLeft < 0) {
                fadeOutLeft = FADE_OUT;
            }
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            age++;
            if (fadeOutLeft >= 0) {
                if (fadeOutLeft-- == 0) {
                    stop();
                    return;
                }
                volume = Math.min(volume, Math.max(0.01F, (float) fadeOutLeft / FADE_OUT));
            } else {
                volume = Math.min(1F, Math.max(0.01F, (float) age / FADE_IN));
            }
        }
    }
}
