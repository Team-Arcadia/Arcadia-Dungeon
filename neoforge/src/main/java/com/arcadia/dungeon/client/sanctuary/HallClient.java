package com.arcadia.dungeon.client.sanctuary;

import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import com.arcadia.dungeon.sanctuary.SanctuaryNpc;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Habillage du lieu central côté client : repère retrouvé à partir des personnages ({@link HallFrame}), géométrie en
 * cache ({@link HallSolids}), lumières et particules ({@link HallGlowFx}), sons d'ambiance (nappe de la brume
 * atténuée tant qu'on est dans la salle, souffles de vapeur, carillon de l'astrolabe) et accueil des personnages :
 * quand on s'approche, le personnage salue (animation locale), une lueur à sa couleur part de ses pieds et un son
 * l'accompagne. Rien côté serveur, rien d'alloué par image.
 */
public final class HallClient {

    private static final double GREET_IN = 4.5;
    private static final double GREET_OUT = 7;
    private static final double NEAR = 5;
    private static final int GREET_COOLDOWN = 400;
    private static final float AMBIENCE_VOLUME = 0.22f;
    private static final RandomSource RANDOM = RandomSource.create();
    private static final double[] PIPE = new double[4];
    private static final boolean[] ARMED = {true, true, true};
    private static final long[] WELCOMED = {-10_000, -10_000, -10_000};
    private static final float[] NEARNESS = new float[3];
    private static SoundInstance ambience;
    private static int recheck;

    private HallClient() {}

    public static void register() {
        FxEngine.ambient(new HallGlowFx());
        NeoForge.EVENT_BUS.addListener(HallSolids::render);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clear());
    }

    private static void tick(Minecraft minecraft) {
        HallFrame.tick(minecraft);
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null || !HallFrame.here()) {
            stopAmbience(minecraft);
            java.util.Arrays.fill(NEARNESS, 0);
            return;
        }
        long now = minecraft.level.getGameTime();
        welcome(player, now);
        ambience(minecraft, player);
        sounds(player, now);
    }

    // ---------------------------------------------------------------- accueil

    private static void welcome(LocalPlayer player, long now) {
        for (int role = 0; role < WELCOMED.length; role++) {
            SanctuaryNpc npc = HallFrame.npc(role);
            if (npc == null) {
                NEARNESS[role] = 0;
                continue;
            }
            double dist = Math.sqrt(npc.distanceToSqr(player));
            NEARNESS[role] = (float) Math.max(0, Math.min(1, (NEAR - dist) / 1.5));
            if (dist > GREET_OUT) {
                ARMED[role] = true;
            } else if (dist < GREET_IN && ARMED[role] && now - WELCOMED[role] > GREET_COOLDOWN) {
                ARMED[role] = false;
                WELCOMED[role] = now;
                npc.handleEntityEvent(SanctuaryNpc.GREET);
                SoundEvent sound = role == NpcRole.MERCHANT.ordinal() ? ModSounds.COINS.get()
                        : role == NpcRole.CLASS_MASTER.ordinal() ? SoundEvents.AMETHYST_BLOCK_RESONATE
                        : SoundEvents.AMETHYST_BLOCK_CHIME;
                play(sound, npc.getX(), npc.getY() + 1, npc.getZ(), 0.45f, role == 0 ? 1.3f : 1.0f);
            }
        }
    }

    /** Âge de la bouffée de vapeur de la conduite {@code pipe} (0..7), -1 entre deux (auto-test). */
    public static int steamAge(int pipe) {
        var level = Minecraft.getInstance().level;
        return level == null ? -1 : HallGlowFx.puffAge(pipe, level.getGameTime());
    }

    /** 0 loin, 1 tout près du personnage (présence douce). */
    static float nearness(int role) {
        return NEARNESS[role];
    }

    /** Ticks depuis le dernier accueil du personnage (grand s'il n'y en a pas eu). */
    static float welcomeAge(int role, float time) {
        return time - WELCOMED[role];
    }

    // ---------------------------------------------------------------- sons

    private static void ambience(Minecraft minecraft, LocalPlayer player) {
        var manager = minecraft.getSoundManager();
        boolean inside = HallFrame.inside(player.getX(), player.getY(), player.getZ());
        if (inside && --recheck <= 0 && (ambience == null || !manager.isActive(ambience))) {
            recheck = 100;
            ambience = new SimpleSoundInstance(ModSounds.MIST_AMBIENCE.get().getLocation(), SoundSource.AMBIENT,
                    AMBIENCE_VOLUME, 0.9f, RANDOM, true, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
            manager.play(ambience);
        } else if (!inside) {
            stopAmbience(minecraft);
        }
    }

    private static void stopAmbience(Minecraft minecraft) {
        if (ambience != null) {
            minecraft.getSoundManager().stop(ambience);
            ambience = null;
            recheck = 0;
        }
    }

    /** Souffle de chaque bouffée de vapeur à son départ, carillon de l'astrolabe de temps en temps. */
    private static void sounds(LocalPlayer player, long now) {
        for (int i = 0; i < 8; i++) {
            if (HallGlowFx.puffAge(i, now) != 0) {
                continue;
            }
            HallGlowFx.pipe(i, PIPE);
            double y = HallFrame.y(HallFrame.FLOOR + 2.9);
            if (player.distanceToSqr(PIPE[0], y, PIPE[1]) < 18 * 18) {
                play(SoundEvents.LAVA_EXTINGUISH, PIPE[0], y, PIPE[1], 0.07f, 1.6f + RANDOM.nextFloat() * 0.3f);
            }
        }
        if (now % 160 == 37 && !HallFrame.legacy()) {
            play(SoundEvents.AMETHYST_BLOCK_CHIME, HallFrame.x(HallFrame.CX), HallFrame.y(HallFrame.ASTRO_Y),
                    HallFrame.z(HallFrame.CZ), 0.35f, 0.7f + RANDOM.nextFloat() * 0.4f);
        }
    }

    private static void play(SoundEvent sound, double x, double y, double z, float volume, float pitch) {
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(sound, SoundSource.AMBIENT, volume,
                pitch, RANDOM, x, y, z));
    }

    private static void clear() {
        stopAmbience(Minecraft.getInstance());
        HallFrame.clear();
        java.util.Arrays.fill(ARMED, true);
        java.util.Arrays.fill(WELCOMED, -10_000);
        java.util.Arrays.fill(NEARNESS, 0);
    }
}
