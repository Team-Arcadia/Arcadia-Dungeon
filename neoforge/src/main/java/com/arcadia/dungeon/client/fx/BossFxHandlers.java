package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.fx.BossTimelines;
import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.net.RunHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

import java.util.function.Supplier;

/**
 * Moments du boss, en trois temps : apparition (cercle qui se trace, braises aspirées, colonne de flammes qui
 * s'abat, onde et distorsion, intro), alerte au sol avant un coup lourd (cercle qui se remplit, paliers sonores
 * qui accélèrent, éruption), phase 2 (impact frame rouge, image figée, éclairs, aura de flammes tant qu'il vit),
 * mort (ralenti visuel, inversion, désaturation, colonne d'or, centaines d'éclats).
 * Et la barre de boss dans la DA, à la place de la barre vanilla du boss de la partie. Sons vanilla seuls.
 */
public final class BossFxHandlers {

    private static final int PHASE_ONE_COLOR = 0xFFE59A3A;
    private static final int PHASE_TWO_COLOR = FxColors.DANGER;
    private static final int COPPER = 0xFFB87333;
    private static final int PLAYED = 1;

    private static Supplier<RunHud> hud = () -> null;
    private static Component lastName = Component.empty();
    // Barre : valeurs lissées (mises à jour au tick, lues au rendu).
    private static float shown = 1;
    private static float trailing = 1;
    private static float trailingPrevious = 1;
    private static int phaseTwoAge = -1;

    private BossFxHandlers() {}

    public static void register(IEventBus modBus, Supplier<RunHud> runHud) {
        hud = runHud;
        FxEngine.register(id(BossTimelines.SPAWN), new Spawn());
        FxEngine.register(id(BossTimelines.TELEGRAPH), new Telegraph());
        FxEngine.register(id(BossTimelines.PHASE_TWO), new PhaseTwo());
        FxEngine.register(id(BossTimelines.DEATH), new Death());
        FxEngine.ambient(new Aura());
        BossIntro.register(BossFxHandlers::bossName);
        modBus.addListener((RegisterGuiLayersEvent event) -> {
            event.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, ArcadiaDungeon.id("boss_bar"), BossFxHandlers::renderBar);
            event.registerAboveAll(BossIntro.LAYER, BossIntro::render);
        });
        NeoForge.EVENT_BUS.addListener(BossFxHandlers::hideVanillaBar);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tickBar());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
            BossIntro.stop();
            phaseTwoAge = -1;
            bossEntity = -1;
            lastName = Component.empty();
        });
    }

    private static String id(String event) {
        return ArcadiaDungeon.MOD_ID + ":" + event;
    }

    private static Component bossName() {
        RunHud h = hud.get();
        return h != null && h.hasBoss() ? Component.translatable(h.bossNameKey()) : lastName;
    }

    private static final int EMBER = 0xFFFF8A5C;
    private static final int HOT = 0xFFFFE2C8;
    private static final int GOLD = FxColors.GUARDIAN;

    /** Identifiant réseau (entier) du boss vu à l'apparition, pour l'aura de phase 2 ; -1 inconnu. */
    private static int bossEntity = -1;

    private static float flashStrength(float wanted) {
        return FxConfig.reducedFlashes() ? Math.min(wanted, 0.5f) : wanted;
    }

    private static float distance(FxInstance fx) {
        return GuardianFx.distanceToPlayer(fx);
    }

    // ---------------------------------------------------------------- apparition

    private static final class Spawn implements FxHandler {
        @Override
        public int durationTicks(FxInstance fx) {
            return BossTimelines.SPAWN_TICKS;
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.lod = SkillFxHandlers.lod(distance);
            ClientLevel level = Minecraft.getInstance().level;
            if (level != null) {
                for (Entity entity : level.entitiesForRendering()) {
                    if (entity.getUUID().equals(fx.casterId)) {
                        lastName = entity.getDisplayName();
                        bossEntity = entity.getId();
                        break;
                    }
                }
            }
            if (distance < 48) {
                BossIntro.start(fx.casterId, fx.x, fx.y, fx.z);
            }
        }

        @Override
        public void tick(FxInstance fx, int age) {
            if (FxSounds.cue(fx, 1, age, 0)) {
                FxSounds.hostile(fx.x, fx.y, fx.z, SoundEvents.WARDEN_HEARTBEAT, 1f, 0.6f);
                FxSounds.hostile(fx.x, fx.y, fx.z, SoundEvents.BEACON_ACTIVATE, 0.6f, 0.5f);
                ScreenFx.vignette(FxColors.DANGER, 0.3f);
            }
            if (age < BossTimelines.SPAWN_STRIKE && age % 2 == 0) {
                // Braises aspirées vers le centre.
                int n = SkillFxHandlers.count(fx, 14);
                for (int i = 0; i < n; i++) {
                    int k = age * 50 + i * 3;
                    float a = FxDraw.unit(fx.seed, k) * 6.2831855f;
                    float r = 5 + FxDraw.unit(fx.seed, k + 1) * 2;
                    FxParticles.spawn(FxParticles.SPARK, fx.x + Math.cos(a) * r, fx.y + 0.2 + FxDraw.unit(fx.seed, k + 2),
                            fx.z + Math.sin(a) * r, (float) -Math.cos(a) * r / 10, 0.04f, (float) -Math.sin(a) * r / 10, 10,
                            0.14f, i % 2 == 0 ? FxColors.DANGER : EMBER, 1, 0, Double.NaN);
                }
            }
            if (FxSounds.cue(fx, 2, age, 6)) {
                FxSounds.hostile(fx.x, fx.y, fx.z, SoundEvents.WARDEN_HEARTBEAT, 1f, 0.8f);
            }
            if (FxSounds.cue(fx, 3, age, BossTimelines.SPAWN_STRIKE)) {
                float d = distance(fx);
                FxSounds.hostile(fx.x, fx.y, fx.z, SoundEvents.WITHER_SPAWN, 0.5f, 0.8f);
                FxSounds.hostile(fx.x, fx.y, fx.z, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.6f, 0.6f);
                FxSounds.hostile(fx.x, fx.y, fx.z, SoundEvents.GENERIC_EXPLODE, 0.6f, 0.6f);
                ScreenFx.shake(0.65f, d);
                ScreenFx.kick(0, -3f, d);
                ScreenFx.vignette(FxColors.DANGER, 0.5f);
                if (d < 32) {
                    ScreenFx.shockwave(fx.x, fx.y + 1, fx.z, 12, 16, 1f);
                }
                double floor = fx.y + 0.05;
                SkillFxHandlers.sparks(fx.seed, 2, SkillFxHandlers.count(fx, 160), fx.x, fx.y + 0.5, fx.z, 0.25f, 0.9f,
                        0.5f, 22, 0.16f, HOT, 0.04f, floor);
                SkillFxHandlers.ringOut(FxParticles.EMBER, fx.seed, 3, SkillFxHandlers.count(fx, 60), fx.x, fx.y, fx.z,
                        1f, 0.55f, 20, 0.35f, FxColors.DANGER);
                SkillFxHandlers.debris(fx.seed, 30, fx.x, fx.y, fx.z, 0.4f);
            }
            if (age > BossTimelines.SPAWN_STRIKE && age < 44 && age % 3 == 0) {
                SkillFxHandlers.rise(FxParticles.EMBER, fx.seed + age, 4, SkillFxHandlers.count(fx, 6), fx.x, fx.y, fx.z,
                        3.5f, 0.09f, 30, 0.24f, EMBER);
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            float drawCircle = FxCurves.window(age, 0, BossTimelines.SPAWN_STRIKE);
            float fade = 1 - FxCurves.window(age, 34, BossTimelines.SPAWN_TICKS);
            // Anticipation : cercle d'alerte qui se trace, vortex de lumière.
            draw.groundCircle(fx.x, fx.y, fx.z, 4.5f, age * 0.04f, FxDraw.CIRCLE_MAGE, 3, drawCircle,
                    FxColors.withAlpha(FxColors.DANGER, 0.85f * fade));
            draw.groundCircle(fx.x, fx.y + 0.01, fx.z, 2.6f, -age * 0.07f, FxDraw.CIRCLE_GUARDIAN, 2, drawCircle,
                    FxColors.withAlpha(EMBER, 0.7f * fade));
            if (age < BossTimelines.SPAWN_STRIKE) {
                draw.halo(fx.x, fx.y + 1.2, fx.z, 1 + 3 * drawCircle, FxColors.withAlpha(FxColors.DANGER, 0.6f * drawCircle));
                return;
            }
            // Impact : la colonne s'abat, onde ; rémanence : la colonne s'amincit.
            float after = age - BossTimelines.SPAWN_STRIKE;
            float strike = FxCurves.easeOutExpo(FxCurves.window(after, 0, 4));
            float thin = 1 - FxCurves.window(after, 4, BossTimelines.SPAWN_TICKS - BossTimelines.SPAWN_STRIKE);
            draw.column(fx.x, fx.y, fx.z, 3.4f * thin + 0.3f, 26 * strike, FxDraw.FLAME, fx.seed,
                    FxColors.withAlpha(FxColors.DANGER, 0.8f * thin));
            draw.column(fx.x, fx.y, fx.z, 1.1f * thin + 0.1f, 28 * strike, FxDraw.BEAM, fx.seed,
                    FxColors.withAlpha(HOT, 0.9f * thin));
            float wave = FxCurves.window(after, 0, 16);
            draw.shockRing(fx.x, fx.y, fx.z, 1 + 11 * FxCurves.easeOutExpo(wave), FxColors.withAlpha(FxColors.DANGER, 1 - wave),
                    fx.seed);
            draw.shockSphere(fx.x, fx.y + 1.5, fx.z, 1 + 5 * FxCurves.easeOutExpo(wave),
                    FxColors.withAlpha(EMBER, 0.6f * (1 - wave)), fx.seed);
            draw.halo(fx.x, fx.y + 1.5, fx.z, 5 * thin + 1, FxColors.withAlpha(0xFFFFB070, 0.5f * thin));
            draw.groundCore(fx.x, fx.y + 0.04, fx.z, 4, 0.7f, FxAtlas.CRACKS, FxColors.withAlpha(FxColors.DANGER, 0.7f * fade),
                    0.3f);
        }
    }

    // ---------------------------------------------------------------- alerte

    private static final class Telegraph implements FxHandler {
        @Override
        public int durationTicks(FxInstance fx) {
            return BossTimelines.TELEGRAPH_TICKS;
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.lod = SkillFxHandlers.lod(distance);
        }

        @Override
        public void tick(FxInstance fx, int age) {
            // Paliers d'alerte qui montent et se rapprochent.
            if (FxSounds.cue(fx, 1, age, 0)) {
                FxSounds.hostile(fx.x, fx.y, fx.z, SoundEvents.NOTE_BLOCK_BASS, 0.8f, 0.5f);
            }
            if (FxSounds.cue(fx, 2, age, 7)) {
                FxSounds.hostile(fx.x, fx.y, fx.z, SoundEvents.NOTE_BLOCK_BASS, 0.8f, 0.7f);
            }
            if (FxSounds.cue(fx, 3, age, 12)) {
                FxSounds.hostile(fx.x, fx.y, fx.z, SoundEvents.NOTE_BLOCK_BASS, 0.9f, 0.9f);
            }
            int warn = BossTimelines.TELEGRAPH_WARN;
            if (age < warn && age % 2 == 0) {
                float r = BossTimelines.TELEGRAPH_RADIUS;
                SkillFxHandlers.ringOut(FxParticles.EMBER, fx.seed + age, 1, SkillFxHandlers.count(fx, 6), fx.x, fx.y,
                        fx.z, r, -0.12f, 10, 0.18f, FxColors.DANGER);
            }
            if (FxSounds.cue(fx, 4, age, warn)) {
                FxSounds.hostile(fx.x, fx.y, fx.z, SoundEvents.GENERIC_EXPLODE, 0.35f, 1.4f);
                FxSounds.hostile(fx.x, fx.y, fx.z, SoundEvents.FIRECHARGE_USE, 0.6f, 0.6f);
                float d = distance(fx);
                ScreenFx.shake(d < BossTimelines.TELEGRAPH_RADIUS + 1 ? 0.4f : 0.2f, d);
                SkillFxHandlers.sparks(fx.seed, 2, SkillFxHandlers.count(fx, 80), fx.x, fx.y + 0.3, fx.z, 0.2f, 0.7f, 0.6f,
                        18, 0.14f, HOT, 0.04f, fx.y + 0.05);
                SkillFxHandlers.debris(fx.seed, 16, fx.x, fx.y, fx.z, 0.3f);
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            float r = BossTimelines.TELEGRAPH_RADIUS;
            int warn = BossTimelines.TELEGRAPH_WARN;
            if (age < warn) {
                float fill = FxCurves.window(age, 0, warn);
                float urgency = FxCurves.pulse(age, 8 - 5 * fill, 0.4f);
                draw.groundCircle(fx.x, fx.y, fx.z, r, age * 0.03f, FxDraw.CIRCLE_MAGE, 1, Math.min(1, fill * 1.6f),
                        FxColors.withAlpha(FxColors.DANGER, 0.9f));
                draw.ground(fx.x, fx.y + 0.02, fx.z, r * FxCurves.easeInCubic(fill) + 0.05f, 0, FxAtlas.HALO,
                        FxColors.withAlpha(FxColors.DANGER, 0.55f * urgency));
                draw.shockRing(fx.x, fx.y, fx.z, r * 1.02f, FxColors.withAlpha(FxColors.DANGER, 0.5f * urgency), fx.seed);
                return;
            }
            float after = age - warn;
            float t = FxCurves.window(after, 0, BossTimelines.TELEGRAPH_TICKS - warn);
            float erupt = 1 - FxCurves.window(after, 0, BossTimelines.TELEGRAPH_ERUPT + 4);
            draw.column(fx.x, fx.y, fx.z, r * 1.6f * erupt + 0.2f, 5 * FxCurves.easeOutExpo(FxCurves.window(after, 0, 3)),
                    FxDraw.FLAME, fx.seed, FxColors.withAlpha(FxColors.DANGER, erupt));
            draw.shockRing(fx.x, fx.y, fx.z, r * (1 + 1.2f * FxCurves.easeOutExpo(t)), FxColors.withAlpha(HOT, 1 - t), fx.seed);
            draw.groundCore(fx.x, fx.y + 0.04, fx.z, r * 1.1f, FxDraw.unit(fx.seed, 3) * 6.28f, FxAtlas.CRACKS,
                    FxColors.withAlpha(FxColors.DANGER, 1 - t), 0.4f);
            draw.halo(fx.x, fx.y + 0.5, fx.z, r * 2.4f * erupt, FxColors.withAlpha(EMBER, 0.6f * erupt));
        }
    }

    // ---------------------------------------------------------------- phase 2

    private static final class PhaseTwo implements FxHandler {
        @Override
        public int durationTicks(FxInstance fx) {
            return BossTimelines.PHASE_TWO_TICKS;
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.lod = SkillFxHandlers.lod(distance);
            ScreenFx.flash(FxColors.DANGER, flashStrength(0.8f), 8);
            if (!FxConfig.reducedFlashes()) {
                ScreenFx.freeze(BossTimelines.FREEZE_TICKS);
            }
            ScreenFx.shake(0.5f, distance);
            ScreenFx.kick(0, -2.5f, distance);
            ScreenFx.vignette(FxColors.DANGER, 0.7f);
            if (distance < 32) {
                ScreenFx.impactFrame(3, false, FxColors.DANGER);
                ScreenFx.shockwave(fx.x, fx.y + 1.5, fx.z, 10, 18, 1f);
                ScreenFx.desaturate(0.5f);
            }
            phaseTwoAge = 0;
        }

        @Override
        public void tick(FxInstance fx, int age) {
            if (FxSounds.cue(fx, 1, age, 0)) {
                FxSounds.hostile(fx.x, fx.y, fx.z, SoundEvents.ENDER_DRAGON_GROWL, 0.6f, 0.7f);
                FxSounds.hostile(fx.x, fx.y, fx.z, SoundEvents.RAVAGER_ROAR, 0.8f, 0.6f);
                SkillFxHandlers.sparks(fx.seed, 1, SkillFxHandlers.count(fx, 150), fx.x, fx.y + 1.5, fx.z, 0.2f, 0.8f,
                        0.2f, 24, 0.16f, FxColors.DANGER, 0.02f, fx.y + 0.05);
                SkillFxHandlers.ringOut(FxParticles.EMBER, fx.seed, 2, SkillFxHandlers.count(fx, 50), fx.x, fx.y, fx.z,
                        1.5f, 0.5f, 20, 0.35f, EMBER);
            }
            if (FxSounds.cue(fx, 2, age, 3)) {
                FxSounds.hostile(fx.x, fx.y, fx.z, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.5f, 0.8f);
            }
            if (age > 4 && age < 36 && age % 2 == 0) {
                SkillFxHandlers.rise(FxParticles.EMBER, fx.seed + age, 3, SkillFxHandlers.count(fx, 5), fx.x, fx.y, fx.z,
                        2.5f, 0.12f, 24, 0.22f, FxColors.DANGER);
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            float t = age / BossTimelines.PHASE_TWO_TICKS;
            float early = 1 - FxCurves.window(age, 0, 14);
            draw.shockRing(fx.x, fx.y, fx.z, 1 + 9 * FxCurves.easeOutExpo(t), FxColors.withAlpha(FxColors.DANGER, 1 - t), fx.seed);
            draw.shockSphere(fx.x, fx.y + 1.5, fx.z, 1 + 5 * FxCurves.easeOutExpo(FxCurves.window(age, 0, 10)),
                    FxColors.withAlpha(FxColors.DANGER, 0.7f * early), fx.seed);
            draw.halo(fx.x, fx.y + 1.6, fx.z, 3.5f * (1 - t) + 1, FxColors.withAlpha(FxColors.DANGER, 0.6f * (1 - t)));
            draw.column(fx.x, fx.y, fx.z, 3 * (1 - t) + 0.5f, 5, FxDraw.FLAME, fx.seed,
                    FxColors.withAlpha(FxColors.DANGER, 0.7f * (1 - t)));
            // Éclairs rouges qui tombent sur le boss.
            if (age < 12) {
                for (int i = 0; i < 5; i++) {
                    float a = i * 1.2566371f + FxDraw.signed(fx.seed, i);
                    float on = FxCurves.during(age, i * 1.5f, i * 1.5f + 4, 1);
                    if (on > 0) {
                        draw.lightning(fx.x + Math.cos(a) * 3, fx.y + 14, fx.z + Math.sin(a) * 3, fx.x, fx.y + 1.5, fx.z,
                                fx.seed + i * 17, 12, 0.6f, 0.18f, FxColors.withAlpha(FxColors.DANGER, on), 2);
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- mort

    private static final class Death implements FxHandler {
        @Override
        public int durationTicks(FxInstance fx) {
            return BossTimelines.DEATH_TICKS;
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.lod = SkillFxHandlers.lod(distance);
            ScreenFx.flash(0xFFFFF2D8, flashStrength(1f), 12);
            ScreenFx.shake(0.8f, distance);
            ScreenFx.kickFov(0.08f);
            if (distance < 48) {
                // Coup final : ralenti visuel, impact frame, désaturation qui reflue.
                ScreenFx.slowmo(BossTimelines.SLOW_TICKS, BossTimelines.SLOW_RATE);
                ScreenFx.impactFrame(3, true, FxColors.WHITE);
                ScreenFx.desaturate(0.85f);
                ScreenFx.shockwave(fx.x, fx.y + 1.4, fx.z, 14, 24, 1f);
            }
            bossEntity = -1;
            BossIntro.stop();
        }

        @Override
        public void tick(FxInstance fx, int age) {
            if (FxSounds.cue(fx, 1, age, 0)) {
                FxSounds.hostile(fx.x, fx.y, fx.z, SoundEvents.GENERIC_EXPLODE, 1f, 0.55f);
                FxSounds.hostile(fx.x, fx.y, fx.z, SoundEvents.WITHER_DEATH, 0.35f, 1.2f);
                double cy = fx.y + 1.4;
                SkillFxHandlers.sparks(fx.seed, 1, SkillFxHandlers.count(fx, 260), fx.x, cy, fx.z, 0.2f, 1.1f, 0.2f,
                        40, 0.18f, HOT, 0.02f, fx.y + 0.05);
                SkillFxHandlers.sparks(fx.seed, 2, SkillFxHandlers.count(fx, 80), fx.x, cy, fx.z, 0.1f, 0.6f, 0.3f,
                        45, 0.22f, GOLD, 0.015f, fx.y + 0.05);
                for (int i = 0; i < SkillFxHandlers.count(fx, 40); i++) {
                    FxParticles.spawn(FxParticles.SHARD, fx.x, cy, fx.z, FxDraw.signed(fx.seed, 90 + i) * 0.4f,
                            FxDraw.signed(fx.seed, 91 + i) * 0.3f + 0.15f, FxDraw.signed(fx.seed, 92 + i) * 0.4f, 50, 0.45f,
                            i % 2 == 0 ? GOLD : HOT, 0.93f, 0.01f, fx.y + 0.05);
                }
                SkillFxHandlers.debris(fx.seed, 30, fx.x, fx.y, fx.z, 0.45f);
            }
            if (FxSounds.cue(fx, 2, age, 8)) {
                FxSounds.hostile(fx.x, fx.y, fx.z, SoundEvents.BELL_RESONATE, 0.8f, 0.7f);
            }
            if (FxSounds.cue(fx, 3, age, 20)) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.PLAYER_LEVELUP, 0.6f, 0.7f);
            }
            if (FxSounds.cue(fx, 4, age, 30)) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.BEACON_DEACTIVATE, 0.8f, 0.5f);
            }
            if (age > 10 && age < 50 && age % 2 == 0) {
                SkillFxHandlers.rise(FxParticles.EMBER, fx.seed + age, 5, SkillFxHandlers.count(fx, 6), fx.x, fx.y, fx.z,
                        3f, 0.1f, 30, 0.25f, GOLD);
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            // Ralenti visuel : l'explosion se déploie lentement puis rattrape le temps.
            float slow = BossTimelines.slowAge(age);
            float t = FxCurves.clamp(slow / BossTimelines.DEATH_TICKS);
            float fade = 1 - t;
            double cy = fx.y + 1.4;
            draw.halo(fx.x, cy, fx.z, 2 + 8 * FxCurves.easeOutCubic(t), FxColors.withAlpha(HOT, 0.9f * fade));
            draw.flare(fx.x, cy, fx.z, 6 * fade, slow * 0.02f, FxColors.withAlpha(FxColors.WHITE, fade));
            draw.sprite(fx.x, cy, fx.z, 4 + 10 * FxCurves.easeOutExpo(t), slow * 0.03f, FxAtlas.RAYS,
                    FxColors.withAlpha(GOLD, 0.8f * fade), 0.6f);
            draw.shockSphere(fx.x, cy, fx.z, 1 + 7 * FxCurves.easeOutExpo(FxCurves.clamp(t * 2)),
                    FxColors.withAlpha(GOLD, fade), fx.seed);
            draw.shockRing(fx.x, fx.y, fx.z, 1 + 14 * FxCurves.easeOutExpo(t), FxColors.withAlpha(GOLD, fade), fx.seed);
            draw.shockRing(fx.x, fx.y, fx.z, 1 + 8 * FxCurves.easeOutExpo(FxCurves.clamp(t * 1.5f)),
                    FxColors.withAlpha(HOT, fade * 0.8f), fx.seed + 1);
            float rise = FxCurves.easeOutExpo(FxCurves.clamp(t * 2));
            draw.column(fx.x, fx.y, fx.z, 3.5f * fade + 0.3f, 30 * rise, FxDraw.FLAME, fx.seed, FxColors.withAlpha(GOLD, 0.8f * fade));
            draw.column(fx.x, fx.y, fx.z, 1.2f * fade + 0.1f, 32 * rise, FxDraw.BEAM, fx.seed, FxColors.withAlpha(HOT, fade));
            draw.groundCircle(fx.x, fx.y, fx.z, 5, slow * 0.02f, FxDraw.CIRCLE_GUARDIAN, 1, FxCurves.clamp(t * 3),
                    FxColors.withAlpha(GOLD, 0.8f * fade));
        }
    }

    // ---------------------------------------------------------------- aura de phase 2

    /** Aura du boss en phase 2 : flammes rouges, cercle au sol, braises (dessin permanent tant qu'il vit). */
    private static final class Aura implements FxEngine.Ambient {
        private long seed = 7;

        private Entity boss() {
            RunHud h = hud.get();
            ClientLevel level = Minecraft.getInstance().level;
            if (bossEntity < 0 || h == null || !h.hasBoss() || !h.bossPhaseTwo() || level == null) {
                return null;
            }
            Entity entity = level.getEntity(bossEntity);
            return entity == null || !entity.isAlive() ? null : entity;
        }

        @Override
        public boolean active() {
            return boss() != null;
        }

        @Override
        public void tick(long gameTime) {
            Entity boss = boss();
            if (boss != null && gameTime % 3 == 0) {
                seed++;
                SkillFxHandlers.rise(FxParticles.EMBER, seed, 1, 3, boss.getX(), boss.getY(), boss.getZ(),
                        boss.getBbWidth() * 0.8f, 0.09f, 22, 0.2f, gameTime % 2 == 0 ? FxColors.DANGER : EMBER);
            }
        }

        @Override
        public void render(long gameTime, float partial, FxDraw draw) {
            Entity boss = boss();
            if (boss == null) {
                return;
            }
            double x = boss.xo + (boss.getX() - boss.xo) * partial;
            double y = boss.yo + (boss.getY() - boss.yo) * partial;
            double z = boss.zo + (boss.getZ() - boss.zo) * partial;
            float time = (gameTime % 24000) + partial;
            float w = boss.getBbWidth();
            draw.column(x, y, z, w * 2.2f, boss.getBbHeight() * 1.3f, FxDraw.FLAME, boss.getId(),
                    FxColors.withAlpha(FxColors.DANGER, 0.35f));
            draw.groundCircle(x, y, z, w + 1.4f, time * 0.03f, FxDraw.CIRCLE_MAGE, 3, 1,
                    FxColors.withAlpha(FxColors.DANGER, 0.45f * FxCurves.pulse(time, 24, 0.6f)));
        }
    }

    // ---------------------------------------------------------------- barre de boss

    /** Le boss de la partie a sa barre maison : la barre vanilla du même nom n'est pas dessinée. */
    private static void hideVanillaBar(CustomizeGuiOverlayEvent.BossEventProgress event) {
        RunHud h = hud.get();
        if (h != null && h.hasBoss() && event.getBossEvent().getName().getContents() instanceof TranslatableContents tc
                && tc.getKey().equals(h.bossNameKey())) {
            event.setCanceled(true);
        }
    }

    private static void tickBar() {
        RunHud h = hud.get();
        if (h == null || !h.hasBoss()) {
            shown = trailing = trailingPrevious = 1;
            phaseTwoAge = -1;
            return;
        }
        float target = FxCurves.clamp(h.bossProgress());
        shown = target;
        trailingPrevious = trailing;
        // Le morceau perdu s'efface en ~250 ms.
        trailing = trailing < target ? target : trailing + (target - trailing) * 0.25f;
        if (phaseTwoAge >= 0 && phaseTwoAge < 100) {
            phaseTwoAge++;
        }
    }

    private static int mix(int a, int b, float t) {
        int ar = a >> 16 & 0xFF, ag = a >> 8 & 0xFF, ab = a & 0xFF;
        int br = b >> 16 & 0xFF, bg = b >> 8 & 0xFF, bb = b & 0xFF;
        return 0xFF000000 | Math.round(ar + (br - ar) * t) << 16 | Math.round(ag + (bg - ag) * t) << 8
                | Math.round(ab + (bb - ab) * t);
    }

    private static void renderBar(GuiGraphics graphics, DeltaTracker delta) {
        RunHud h = hud.get();
        Minecraft minecraft = Minecraft.getInstance();
        if (h == null || !h.hasBoss() || minecraft.options.hideGui) {
            return;
        }
        Font font = minecraft.font;
        float partial = delta.getGameTimeDeltaPartialTick(false);
        int w = Math.min(240, graphics.guiWidth() - 32);
        int x = (graphics.guiWidth() - w) / 2;
        int y = 14;
        int barH = 7;
        // Couleur : passage en phase 2 sur ~250 ms ; phase 2 déjà en cours (reconnexion) : directe.
        float phase = !h.bossPhaseTwo() ? 0
                : phaseTwoAge < 0 ? 1 : FxCurves.easeOutCubic(FxCurves.clamp((phaseTwoAge + partial) / 5f));
        int fill = mix(PHASE_ONE_COLOR, PHASE_TWO_COLOR, phase);
        // Verre fumé, filet cuivré.
        graphics.fill(x - 3, y - 3, x + w + 3, y + barH + 3, 0xCC0B0F17);
        graphics.fill(x - 3, y - 3, x + w + 3, y - 2, FxColors.withAlpha(COPPER, 0.8f));
        graphics.fill(x - 3, y + barH + 2, x + w + 3, y + barH + 3, FxColors.withAlpha(COPPER, 0.8f));
        graphics.fill(x, y, x + w, y + barH, 0xFF1A1F2B);
        float trail = trailingPrevious + (trailing - trailingPrevious) * partial;
        int trailW = Math.round(w * Math.max(trail, shown));
        int fillW = Math.round(w * shown);
        if (trailW > fillW) {
            graphics.fill(x + fillW, y, x + trailW, y + barH, 0xCCFFF2D8);
        }
        if (fillW > 0) {
            graphics.fillGradient(x, y, x + fillW, y + barH, fill, mix(fill, 0xFF000000, 0.35f));
            graphics.fill(x, y, x + fillW, y + 1, FxColors.withAlpha(0xFFFFFFFF, 0.35f));
        }
        for (int i = 1; i < 10; i++) {
            int tx = x + w * i / 10;
            graphics.fill(tx, y + barH - 2, tx + 1, y + barH, 0x80000000);
        }
        Component title = h.bossPhaseTwo()
                ? Component.translatable("arcadia_dungeon.hud.boss_phase_two", Component.translatable(h.bossNameKey()))
                : Component.translatable(h.bossNameKey());
        graphics.drawString(font, title, x + (w - font.width(title)) / 2, y - 12,
                h.bossPhaseTwo() ? mix(0xFFF2E6D0, PHASE_TWO_COLOR, phase) : 0xFFF2E6D0, true);
    }
}
