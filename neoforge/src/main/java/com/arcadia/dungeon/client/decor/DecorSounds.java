package com.arcadia.dungeon.client.decor;

import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Sons d'ambiance des décors, côté client et sobres : vent d'altitude en boucle quand le donjon a un brouillard
 * d'altitude et que le joueur est haut dans l'instance (volume selon la hauteur), et de temps en temps, près d'un décor,
 * un grincement de chaîne, un claquement de bannière, la forge lointaine (braises) ou la mine (filon). Regard toutes
 * les deux secondes seulement ; catégorie Ambiance.
 */
final class DecorSounds {

    private static final int SCAN = 40;
    private static final double NEAR = 14;
    private static Wind wind;
    private static int timer;
    private static final RandomSource RANDOM = RandomSource.create();

    private DecorSounds() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
    }

    /** Volume voulu du vent (0 : aucun). */
    static float windVolume() {
        var a = DecorClient.atmosphere;
        Minecraft mc = Minecraft.getInstance();
        if (!a.altitudeFog() || mc.player == null) {
            return 0;
        }
        float alt = DecorClient.altitude(mc.player.getY());
        return alt < 0.35f ? 0 : Math.min(0.7f, (alt - 0.35f) * 1.4f);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        if (wind == null && windVolume() > 0.02f) {
            wind = new Wind();
            mc.getSoundManager().play(wind);
        }
        if (++timer < SCAN) {
            return;
        }
        timer = 0;
        DecorClient.DecorStore s = DecorClient.RUN;
        if (s.count == 0 || RANDOM.nextFloat() > 0.45f) {
            return;
        }
        Vec3 p = mc.player.position();
        int start = RANDOM.nextInt(s.count);
        for (int n = 0; n < s.count; n++) {
            int i = (start + n) % s.count;
            double x = (s.x0[i] + s.x1[i] + 1) * 0.5;
            double y = (s.y0[i] + s.y1[i] + 1) * 0.5;
            double z = (s.z0[i] + s.z1[i] + 1) * 0.5;
            if (p.distanceToSqr(x, y, z) > NEAR * NEAR) {
                continue;
            }
            SoundEvent sound = switch (s.kind[i]) {
                case DecorMesh.CHAIN -> ModSounds.PEAKS_CHAIN_CREAK.get();
                case DecorMesh.BANNER -> ModSounds.PEAKS_BANNER_FLAP.get();
                case DecorMesh.EMBERS -> ModSounds.PEAKS_AMBIENT_FORGE.get();
                case DecorMesh.VEIN -> ModSounds.PEAKS_AMBIENT_MINE.get();
                default -> null;
            };
            if (sound != null) {
                mc.level.playLocalSound(x, y - (s.hangs(i) ? s.length[i] * 0.5 : 0), z, sound, SoundSource.AMBIENT,
                        0.5f, 0.9f + RANDOM.nextFloat() * 0.2f, false);
            }
            return;
        }
    }

    /** Vent en boucle : suit le joueur, volume selon la hauteur, s'efface hors d'une instance qui en a. */
    private static final class Wind extends AbstractTickableSoundInstance {

        Wind() {
            super(ModSounds.PEAKS_AMBIENT_WIND.get(), SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01f;
            this.relative = true;
        }

        @Override
        public void tick() {
            float want = windVolume();
            volume += (want - volume) * 0.05f;
            if (want <= 0 && volume < 0.01f) {
                stop();
                wind = null;
            }
        }
    }
}
