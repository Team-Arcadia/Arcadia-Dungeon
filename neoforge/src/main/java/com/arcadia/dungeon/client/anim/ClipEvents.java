package com.arcadia.dungeon.client.anim;

import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.AnimEvents;
import com.arcadia.dungeon.core.anim.CompiledClip;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Événements des clips d'animation (sons, effets, éclairs) : déclenchés quand la lecture d'un clip franchit leur
 * instant, une fois par passage et par porteur.
 */
public final class ClipEvents {

    private ClipEvents() {}

    /** Suivi des événements d'une entité ou d'un bloc : dernier temps vu, clip joué, tick du dernier son. */
    static final class Heard implements CompiledClip.EventSink {
        float time = -1;
        CompiledClip clip;
        /** Tick du dernier son joué ; loin dans le passé au départ (pas de débordement dans la soustraction). */
        long sound = -1_000_000L;
        /** Tick de la dernière secousse, et du dernier effet de chaque nom de {@link AnimEvents#FX_IDS}. */
        long shake = -1_000_000L;
        final long[] fx = new long[AnimEvents.FX_IDS.size()];
        /** Tick du dernier effet en données ({@code fx:<id>}), par case tirée du nom. */
        final long[] dataFx = new long[4];
        /** Porteur (entité) quand c'en est une : point d'attache des effets en données. */
        Object owner;

        Heard() {
            java.util.Arrays.fill(fx, -1_000_000L);
            java.util.Arrays.fill(dataFx, -1_000_000L);
        }
        net.minecraft.world.level.Level level;
        double x, y, z;
        float height;

        @Override
        public void fire(int index) {
            trigger(clip.event(index), this);
        }
    }

    static final Map<Object, Heard> HEARD = new WeakHashMap<>();

    static int fired;
    /** Éclairs plein écran et secousses joués (auto-test : cadence observée). */
    static int flashes, shakes;

    /** Tick du dernier éclair venu d'un clip, toutes sources confondues. */
    static long lastFlash = -1_000_000L;

    /** Événements joués depuis le lancement (auto-test). */
    public static int firedEvents() {
        return fired;
    }

    /** Éclairs plein écran déclenchés par des clips depuis le lancement (auto-test). */
    public static int firedFlashes() {
        return flashes;
    }

    /** Secousses déclenchées par des clips depuis le lancement (auto-test). */
    public static int firedShakes() {
        return shakes;
    }

    /**
     * Événements d'un clip pour une entité (son, effet, secousse) : joués quand le temps franchit leur tick entre
     * deux images, sans rattrapage après un saut de temps ni à l'entrée en vue. Tout passe par la liste blanche
     * {@link AnimEvents} ; aucun ne porte de logique de jeu.
     */
    public static void events(Entity entity, CompiledClip clip, float time) {
        if (clip.eventCount() != 0) {
            events(entity, entity.level(), entity.getX(), entity.getY(), entity.getZ(), entity.getBbHeight(), clip,
                    time);
        }
    }

    /** Les mêmes pour ce qui n'est pas une entité (coffre) : {@code owner} sert de clé de suivi. */
    public static void events(Object owner, net.minecraft.world.level.Level level, double x, double y, double z,
            float height, CompiledClip clip, float time) {
        if (clip.eventCount() == 0 || level == null || Minecraft.getInstance().isPaused()) {
            return;
        }
        Heard heard = HEARD.get(owner);
        if (heard == null) {
            heard = new Heard();
            HEARD.put(owner, heard);
        }
        float previous = heard.clip == clip ? heard.time : -1;
        heard.time = time;
        heard.clip = clip;
        heard.level = level;
        heard.x = x;
        heard.y = y;
        heard.z = z;
        heard.height = height;
        heard.owner = owner;
        clip.events(previous, time, 5, heard);
        heard.level = null;
        heard.owner = null;
    }

    static void trigger(AnimClip.Event event, Heard at) {
        if (AnimEvents.problem(event.type(), event.id()) != null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        float distance = (float) Math.min(1e6, Math.sqrt(
                mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(at.x, at.y, at.z)));
        switch (event.type()) {
            case AnimEvents.SOUND -> {
                ResourceLocation id = ResourceLocation.tryParse(event.id());
                long now = at.level.getGameTime();
                // Un son connu du registre du mod, et au plus un toutes les dix ticks par source.
                if (id == null || !net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.containsKey(id)
                        || now - at.sound < AnimEvents.SOUND_GAP && now >= at.sound) {
                    return;
                }
                at.sound = now;
                mc.getSoundManager().play(new SimpleSoundInstance(SoundEvent.createVariableRangeEvent(id),
                        SoundSource.HOSTILE, 1F, 1F, at.level.random, at.x, at.y, at.z));
            }
            case AnimEvents.SHAKE -> {
                long now = at.level.getGameTime();
                if (!AnimEvents.due(now, at.shake, AnimEvents.SHAKE_GAP)) {
                    return;
                }
                at.shake = now;
                shakes++;
                com.arcadia.dungeon.client.fx.ScreenFx.shake(AnimEvents.shake(event.id()), distance);
            }
            case AnimEvents.FX -> {
                long now = at.level.getGameTime();
                if (AnimEvents.dataFx(event.id())) {
                    // Effet en données : un même nom par source toutes les dix ticks.
                    int box = (event.id().hashCode() & 0x7FFFFFFF) % at.dataFx.length;
                    if (!AnimEvents.due(now, at.dataFx[box], AnimEvents.FX_GAP)
                            || !com.arcadia.dungeon.client.fx.FxBinds.clip(event.id(),
                            at.owner instanceof Entity entity ? entity : null, at.x, at.y, at.z)) {
                        return;
                    }
                    at.dataFx[box] = now;
                    break;
                }
                int slot = AnimEvents.FX_IDS.indexOf(event.id());
                boolean flash = AnimEvents.FLASH.equals(event.id());
                // Un effet de même nom par source toutes les dix ticks ; l'éclair : vingt ticks par source, et un
                // par seconde au plus toutes sources confondues.
                if (slot < 0 || !AnimEvents.due(now, at.fx[slot], AnimEvents.gap(AnimEvents.FX, event.id()))
                        || flash && (distance >= 24 || !AnimEvents.due(now, lastFlash, AnimEvents.FLASH_GLOBAL_GAP))) {
                    return;
                }
                at.fx[slot] = now;
                if (flash) {
                    lastFlash = now;
                    flashes++;
                }
                fx(at, event.id(), distance);
            }
            default -> {
                return;
            }
        }
        fired++;
    }

    static void fx(Heard at, String id, float distance) {
        double x = at.x, y = at.y + at.height * 0.5, z = at.z;
        var level = at.level;
        var random = level.random;
        double feet = at.y;
        switch (id) {
            case "flash" -> {
                if (distance < 24) {
                    com.arcadia.dungeon.client.fx.ScreenFx.flash(0xFFFFFF, 0.25F * (1 - distance / 24), 5);
                }
            }
            case "shockwave" -> com.arcadia.dungeon.client.fx.ScreenFx.shockwave(x, y, z, 6, 16, 0.6F);
            case "sparks" -> {
                for (int i = 0; i < 12; i++) {
                    level.addParticle(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, x, y, z,
                            random.nextGaussian() * 0.15, random.nextDouble() * 0.2, random.nextGaussian() * 0.15);
                }
            }
            case "smoke" -> {
                for (int i = 0; i < 10; i++) {
                    level.addParticle(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE,
                            x + random.nextGaussian() * 0.3, feet + 0.1, z + random.nextGaussian() * 0.3,
                            0, 0.03, 0);
                }
            }
            default -> {
                for (int i = 0; i < 8; i++) {
                    level.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD,
                            x + random.nextGaussian() * 0.4, y + random.nextGaussian() * 0.5,
                            z + random.nextGaussian() * 0.4, 0, 0.02, 0);
                }
            }
        }
    }
}
