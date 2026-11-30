package com.arcadia.dungeon.client.dialogue;

import com.arcadia.dungeon.client.fx.FxConfig;
import com.arcadia.dungeon.core.dialogue.DialogueVoice;
import com.arcadia.dungeon.core.dialogue.VoiceCadence;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;

/**
 * Une réplique écrite lettre par lettre : texte replié une fois pour toutes (les mots ne sautent pas de ligne en
 * cours d'écriture), pauses après la ponctuation, voix de baragouin du personnage ({@link VoiceCadence} : une syllabe
 * toutes les 2 à 3 lettres, catégorie Voix, coupée par l'option « Voix des personnages »). Le rythme suit l'horloge
 * (millisecondes), pas les images.
 */
final class Typewriter {

    /** Lettres par seconde. */
    static final float SPEED = 42;
    private static final int PAUSE_LONG = 240;
    private static final int PAUSE_SHORT = 110;
    private static final float VOLUME = 0.45f;
    private static final RandomSource RANDOM = RandomSource.create();

    private final List<String> lines = new ArrayList<>();
    private int total;
    private float shown;
    private long last;
    private long pauseUntil;
    private final StringBuilder flat = new StringBuilder();
    private byte[] tones = new byte[256];
    private int untilSyllable;
    private ResourceLocation voice;
    private float basePitch = 1;
    private float speed = SPEED;
    private boolean timed;
    private boolean mute;
    /** Les deux dernières syllabes : la plus ancienne est coupée quand une troisième part. */
    private SoundInstance previous;
    private SoundInstance current;

    /** Nouvelle réplique, repliée sur {@code width}. */
    void start(Font font, Component text, int width, DialogueVoice voice, long now) {
        lines.clear();
        flat.setLength(0);
        for (FormattedText line : font.getSplitter().splitLines(text, Math.max(40, width), Style.EMPTY)) {
            String string = line.getString();
            lines.add(string);
            flat.append(string);
        }
        total = flat.length();
        tones = VoiceCadence.tones(flat, tones);
        shown = 0;
        untilSyllable = 1;
        last = now;
        pauseUntil = now + 120;
        var holder = voice == null || voice.silent() ? null : ModSounds.VOICES.get(voice.sound());
        this.voice = holder == null ? null : holder.getId();
        basePitch = voice == null ? 1 : voice.pitch();
        speed = SPEED;
        timed = false;
    }

    /** Vitesse plus haute pour une scène chronométrée (toute la réplique en {@code ms} au plus). */
    void fitIn(int ms) {
        speed = Math.max(SPEED, total * 1000f / Math.max(200, ms));
        timed = true;
    }

    void mute(boolean value) {
        mute = value;
    }

    /** Avance l'écriture jusqu'à {@code now}. */
    void update(long now) {
        long dt = Math.max(0, Math.min(250, now - last));
        last = now;
        if (done() || now < pauseUntil) {
            return;
        }
        int before = (int) shown;
        // une scène chronométrée garde sa vitesse ; sinon une phrase qui traîne s'écrit plus lentement
        float factor = timed ? 1 : VoiceCadence.speed(tones[before]);
        shown = Math.min(total, shown + dt * speed * factor / 1000f);
        int after = (int) shown;
        for (int i = before; i < after; i++) {
            char c = flat.charAt(i);
            if (VoiceCadence.voiced(c) && --untilSyllable <= 0) {
                untilSyllable = VoiceCadence.gap(tones[i], RANDOM.nextInt(2));
                syllable(tones[i]);
            }
            if (c == '.' || c == '!' || c == '?' || c == '…') {
                pause(i, now, PAUSE_LONG);
                break;
            }
            if (c == ',' || c == ';' || c == ':') {
                pause(i, now, PAUSE_SHORT);
                break;
            }
        }
    }

    private void pause(int index, long now, int ms) {
        shown = index + 1;
        if (index + 1 < total) {
            pauseUntil = now + ms;
        }
    }

    private void syllable(byte tone) {
        if (mute || voice == null || !FxConfig.npcVoices()) {
            return;
        }
        float pitch = VoiceCadence.pitch(basePitch, tone, RANDOM.nextFloat() * 2 - 1);
        var sounds = Minecraft.getInstance().getSoundManager();
        if (previous != null) {
            sounds.stop(previous);
        }
        previous = current;
        current = new SimpleSoundInstance(voice, SoundSource.VOICE, VOLUME, pitch, RANDOM, false, 0,
                SoundInstance.Attenuation.NONE, 0, 0, 0, true);
        sounds.play(current);
    }

    /** Affiche tout d'un coup. */
    void finish() {
        shown = total;
        pauseUntil = 0;
    }

    /** Hauteur de base de la voix en cours (auto-test). */
    float basePitch() {
        return basePitch;
    }

    /** Son de la voix en cours, {@code null} : muet (auto-test). */
    ResourceLocation voice() {
        return voice;
    }

    boolean done() {
        return shown >= total;
    }

    /** Vrai pendant que des lettres s'écrivent (bouche du portrait). */
    boolean speaking(long now) {
        return !done() && now >= pauseUntil;
    }

    /** Lignes repliées. */
    List<String> lines() {
        return lines;
    }

    /** Lettres visibles de la ligne {@code i}. */
    int visible(int i) {
        int left = (int) shown;
        for (int j = 0; j < i; j++) {
            left -= lines.get(j).length();
        }
        return Math.max(0, Math.min(lines.get(i).length(), left));
    }
}
