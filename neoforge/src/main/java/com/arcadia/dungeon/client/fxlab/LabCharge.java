package com.arcadia.dungeon.client.fxlab;

import com.arcadia.dungeon.client.fx.mesh.*;
import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.FxInstance;
import com.arcadia.dungeon.client.fx.FxParticles;
import com.arcadia.dungeon.client.fx.FxSounds;
import net.minecraft.sounds.SoundEvents;

import static com.arcadia.dungeon.client.fx.mesh.FxEmit.*;

/**
 * Part commune des sorts d'essai, autour du point du sort :
 * <ul>
 *   <li>charge : cercles en maillage qui se tracent, traits qui convergent vers un cœur qui grossit, runes qui
 *   montent, blocs du terrain qui se soulèvent, grand cercle dans le ciel pour les grands sorts, écran qui
 *   s'assombrit, sifflement qui monte et battements sourds ;</li>
 *   <li>relâche : mur d'onde de choc, anneau au sol, colonne de lumière, rayons, blocs projetés, flash et secousse ;</li>
 *   <li>trace : fissures lumineuses et cercle éteint qui restent au sol puis s'effacent.</li>
 * </ul>
 */
final class LabCharge {

    /** Bits de {@link FxSounds#cue} réservés à la part commune (les sorts gardent 0 à 19). */
    private static final int BIT = 20;
    private static final float CORE_Y = 1.2f;
    private static final float SKY_Y = 13;

    private LabCharge() {}

    // ---------------------------------------------------------------- sons et mise en scène

    static void tick(LabFx f, FxInstance fx, int age) {
        int c = f.spell.charge;
        float p = clamp((float) age / c);
        if (age < c) {
            LabStage.hold(fx.x, fx.y, fx.z, 0.35f + 0.45f * p * Math.min(1, f.power), f.power >= 2);
            if (age % 4 == 0) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.AMETHYST_BLOCK_RESONATE, 0.5f + 0.6f * p, 0.5f + 1.3f * p);
            }
            if (age % 3 == 0) {
                float a = age * 1.7f;
                double r = f.size * 1.1f;
                FxParticles.spawn(FxParticles.EMBER, fx.x + Math.cos(a) * r, fx.y + 0.1, fx.z + Math.sin(a) * r, 0,
                        0.06f + 0.06f * p, 0, 20, 0.12f, f.accent, 0.96f, -0.002f, fx.y);
            }
        } else if (age < c + 12) {
            LabStage.hold(fx.x, fx.y, fx.z, 0.6f * (1 - (age - c) / 12f), false);
        }
        if (FxSounds.cue(fx, BIT, age, 0)) {
            FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.BEACON_POWER_SELECT, 1, 0.6f);
            FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.8f, 0.7f);
        }
        if (FxSounds.cue(fx, BIT + 1, age, Math.max(1, c - 14))) {
            FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.WARDEN_HEARTBEAT, 2, 0.55f);
        }
        if (FxSounds.cue(fx, BIT + 2, age, Math.max(2, c - 6))) {
            FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.WARDEN_HEARTBEAT, 2.5f, 0.5f);
        }
        if (FxSounds.cue(fx, BIT + 3, age, c)) {
            LabStage.release(fx.x, fx.y, fx.z, f.power, f.main, f.size * 2.5f);
            FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.GENERIC_EXPLODE, 0.9f * f.power, 0.55f);
            FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.TRIDENT_THUNDER, 0.5f * f.power, 1.4f);
            if (f.power >= 2) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.WARDEN_SONIC_BOOM, 1.2f, 0.6f);
            }
        }
    }

    // ---------------------------------------------------------------- lumière

    static void glow(LabFx f, FxInstance fx, float age, FxDraw draw) {
        int c = f.spell.charge;
        float p = clamp(age / c);
        float t = age - c;
        int variant = (int) (fx.seed & 3);
        double x = fx.x;
        double y = fx.y;
        double z = fx.z;
        float size = f.size;
        if (t < 4) {
            float in = 1 - span(t, 0, 4);
            float e = easeOut(p);
            draw.groundCircle(x, y, z, size * (0.5f + 0.6f * e), age * 0.03f, FxDraw.CIRCLE_ENGINEER, variant, p,
                    alpha(f.main, 0.95f * in));
            for (int k = 0; k < 3; k++) {
                float r = size * (1.05f - 0.25f * k);
                float rot = (k % 2 == 0 ? 1 : -1) * age * 0.04f;
                float reveal = clamp(p * 1.4f - k * 0.15f);
                FxMesh.ring(draw, x, y + 0.06 + k * 0.02, z, 0, 1, 0, r, 0.1f + 0.06f * k, rot, 0, reveal,
                        alpha(k == 1 ? f.accent : f.main, 0.9f * in), 0.5f);
            }
            for (int k = 0; k < 8; k++) {
                float a = k * TAU / 8 + age * 0.05f;
                float rise = (age * 0.03f + k * 0.125f) % 1f;
                draw.glyph(x + Math.cos(a) * size * 0.9f, y + 0.3 + rise * 2.2f * p, z + Math.sin(a) * size * 0.9f,
                        0.45f, k & 3, alpha(f.accent, p * (1 - rise) * in));
            }
            int n = Math.round(30 * fx.lod * (0.5f + f.power * 0.5f));
            FxMesh.converge(draw, x, y + CORE_Y, z, size * 1.8f, age, p, n, fx.seed, alpha(f.accent, in));
            FxMesh.orb(draw, x, y + CORE_Y, z, 0.15f + 0.45f * e * Math.min(1.4f, f.power), age * 0.2f,
                    alpha(f.main, 0.9f * in), alpha(f.accent, 0.9f * in));
            if (f.power >= 2) {
                float sky = size * 2.4f * e;
                draw.circle(x, y + SKY_Y, z, 0, -1, 0, sky, -age * 0.02f, FxDraw.CIRCLE_MAGE, variant, p,
                        alpha(f.main, 0.85f * in));
                FxMesh.ring(draw, x, y + SKY_Y, z, 0, 1, 0, sky * 1.08f, 0.3f, age * 0.03f, 0, p,
                        alpha(f.accent, in), 0.6f);
                FxMesh.ring(draw, x, y + SKY_Y - 0.5, z, 0, 1, 0, sky * 0.7f, 0.2f, -age * 0.05f, 0, p,
                        alpha(f.main, in), 0.4f);
                draw.beam(x, y + SKY_Y, z, x, y + CORE_Y, z, 0.25f + 0.5f * p * p, alpha(f.main, 0.6f * p * in));
            }
        }
        if (t >= 0 && t < 30) {
            float k = span(t, 0, 30);
            float fade = 1 - easeIn(k);
            float grow = easeOut(span(t, 0, 16));
            FxMesh.wall(draw, x, y, z, size * (0.3f + 2.4f * grow), (2.8f * f.power) * (1 - k),
                    alpha(f.main, 0.6f * fade), 0.5f);
            FxMesh.flatRing(draw, x, y + 0.08, z, size * (0.3f + 3f * grow), 0.35f * (1 - k) + 0.1f,
                    alpha(0xFFFFFFFF, 0.7f * fade), 0.8f);
            draw.shockRing(x, y, z, size * 2.6f * grow, alpha(f.accent, 0.55f * fade), fx.seed);
            FxMesh.rays(draw, x, y, z, size * (1 + 1.5f * grow), 14, fx.seed, alpha(f.accent, fade));
            float col = 1 - span(t, 2, 16);
            if (col > 0) {
                FxMesh.pillar(draw, x, y, z, 0.5f * f.power + 0.4f * col, 18 * f.power, age,
                        alpha(f.main, col));
            }
            float flash = 1 - span(t, 0, 7);
            if (flash > 0) {
                draw.flare(x, y + CORE_Y, z, size * 2f * flash, age * 0.05f, alpha(0xFFFFFFFF, flash));
                draw.halo(x, y + CORE_Y, z, size * 2.2f * flash, alpha(f.main, 0.5f * flash));
            }
            if (f.power >= 2) {
                FxMesh.ring(draw, x, y + SKY_Y, z, 0, 1, 0, size * (2.6f + 2.5f * grow), 0.6f * fade, 0, 0, 1,
                        alpha(f.accent, fade), 0.7f);
            }
        }
        if (t >= 0) {
            float end = f.durationTicks(fx);
            float trace = clamp(span(t, 2, 10)) * (1 - span(age, end - 40, end));
            if (trace > 0) {
                draw.ground(x, y + 0.035, z, size * 1.2f, (fx.seed & 7) * 0.8f, FxAtlas.CRACKS,
                        alpha(f.accent, 0.85f * trace));
                FxMesh.rays(draw, x, y, z, size * 1.6f, 10, fx.seed ^ 0x5A5AL, alpha(f.accent, 0.55f * trace));
                FxMesh.flatRing(draw, x, y + 0.05, z, size * 0.95f, 0.07f, alpha(f.main, 0.5f * trace), 0.2f);
            }
        }
    }

    // ---------------------------------------------------------------- blocs du terrain

    static void solids(LabFx f, FxInstance fx, float age, FxSolids s) {
        if (f.debris <= 0) {
            return;
        }
        int c = f.spell.charge;
        FxTerrain.lift(s, fx, age, fx.x, fx.y, fx.z, f.debris / 2, f.size * 1.3f, 1 + f.power, c + f.blastAt() + 14,
                0.015f,
                1000);
        FxTerrain.blast(s, fx, age - c - f.blastAt(), fx.x, fx.y, fx.z, f.debris, f.size * 0.9f, 0.16f * f.power, 40,
                2000);
    }
}
