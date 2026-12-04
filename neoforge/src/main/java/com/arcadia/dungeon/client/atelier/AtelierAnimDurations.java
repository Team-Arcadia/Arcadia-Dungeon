package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.fx.FxLibrary;
import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.AnimEvents;
import com.arcadia.dungeon.core.anim.OggLength;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Durée réelle des événements, en ticks, pour la longueur de leur bloc sur la ligne de temps : vie de l'effet en
 * données, longueur du fichier du son (lue une fois hors du fil de rendu, puis gardée), repère court pour les effets
 * codés et les secousses.
 */
final class AtelierAnimDurations {

    /** Son dont le fichier n'est pas encore lu (ou illisible) : l'écart minimal entre deux sons. */
    static final int SOUND = AnimEvents.SOUND_GAP;
    private static final Map<String, Integer> SOUNDS = new HashMap<>();

    private AtelierAnimDurations() {}

    /** Durée de l'événement en ticks, au moins 1. */
    static int of(AnimClip.Event e) {
        return Math.max(1, switch (e.type()) {
            case AnimEvents.SOUND -> sound(e.id());
            case AnimEvents.FX -> fx(e.id());
            case AnimEvents.SHAKE -> AtelierAnimFx.HINT;
            default -> 1;
        });
    }

    /** Vie d'un effet : celle de l'effet en données s'il est connu, sinon le repère court des effets codés. */
    static int fx(String id) {
        if (AnimEvents.dataFx(id)) {
            FxLibrary.Compiled compiled = AtelierFxSession.preview(AtelierAnimFx.effect(id));
            return compiled == null ? AtelierAnimFx.HINT : compiled.effect.life();
        }
        return AnimEvents.FLASH.equals(id) ? 6 : AtelierAnimFx.HINT;
    }

    /** Longueur du son : lue une fois dans son fichier (premier son de l'événement), puis gardée. */
    static int sound(String id) {
        Integer known = SOUNDS.get(id);
        if (known != null) {
            return known;
        }
        SOUNDS.put(id, SOUND);
        ResourceLocation rl = ResourceLocation.tryParse(id);
        WeighedSoundEvents events = rl == null ? null : Minecraft.getInstance().getSoundManager().getSoundEvent(rl);
        Sound sound = events == null ? null : events.getSound(RandomSource.create(0));
        if (sound == null || sound == net.minecraft.client.sounds.SoundManager.EMPTY_SOUND) {
            return SOUND;
        }
        ResourceLocation path = sound.getPath();
        AtelierIo.ask(() -> {
            var resource = Minecraft.getInstance().getResourceManager().getResource(path);
            if (resource.isEmpty()) {
                return -1;
            }
            try (InputStream in = resource.get().open()) {
                return OggLength.ticks(in.readAllBytes());
            } catch (java.io.IOException e) {
                return -1;
            }
        }, ticks -> SOUNDS.put(id, ticks == null || ticks <= 0 ? SOUND : ticks));
        return SOUND;
    }
}
