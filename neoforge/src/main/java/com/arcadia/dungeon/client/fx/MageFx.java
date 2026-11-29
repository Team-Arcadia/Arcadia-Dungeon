package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.core.fx.SkillTimelines;
import com.arcadia.dungeon.net.SkillFx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/**
 * Mage : arcane bleu éthéré et runique. Trait = sceau runique qui se trace devant le cristal du bâton, projectile
 * à cœur blanc avec double hélice et ruban, éclat runique à l'impact (onde, étoile, runes qui s'envolent),
 * flammes arcaniques résiduelles. Cercle de soin = cercle runique tracé en deux couronnes, colonne de lumière
 * verte, hélices de soin autour des alliés, centaines de lueurs qui montent.
 */
final class MageFx {

    private static final int ARCANE = FxColors.MAGE;
    private static final int ETHER = 0xFFB8D8FF;
    private static final int VIOLET = 0xFF9A86FF;
    private static final int HEAL = FxColors.HEAL;
    private static final float HEAL_RADIUS = 6;
    private static final int MAX_HEALED = 6;
    private static final float[] LOOK = new float[3];

    private MageFx() {}

    static void register() {
        FxEngine.register(SkillFxHandlers.id("bolt"), new Bolt());
        FxEngine.register(SkillFxHandlers.id("healing_circle"), new Heal());
    }

    // ---------------------------------------------------------------- Trait arcanique

    private static final class Bolt implements FxHandler {
        @Override
        public int durationTicks(FxInstance fx) {
            return SkillTimelines.duration("bolt", fx.phase);
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.color = ARCANE;
            fx.lod = SkillFxHandlers.lod(distance);
            FxOrigin.fromHeldTip(fx);
            if (fx.phase == SkillFx.CAST) {
                FxOrigin.look(fx, LOOK);
                fx.dx = LOOK[0];
                fx.dy = LOOK[1];
                fx.dz = LOOK[2];
            } else {
                double dx = fx.x - fx.ox;
                double dy = fx.y - fx.oy;
                double dz = fx.z - fx.oz;
                double len = Math.max(1e-4, Math.sqrt(dx * dx + dy * dy + dz * dz));
                fx.dx = (float) (dx / len);
                fx.dy = (float) (dy / len);
                fx.dz = (float) (dz / len);
            }
        }

        @Override
        public void tick(FxInstance fx, int age) {
            boolean local = FxOrigin.isLocal(fx);
            if (fx.phase == SkillFx.CAST) {
                if (FxSounds.cue(fx, 1, age, 0)) {
                    FxSounds.play(fx.ox, fx.oy, fx.oz, SoundEvents.ILLUSIONER_CAST_SPELL, 0.55f, 1.6f);
                    FxSounds.play(fx.ox, fx.oy, fx.oz, SoundEvents.AMETHYST_BLOCK_HIT, 1f, 1.4f);
                    FxSounds.play(fx.ox, fx.oy, fx.oz, SoundEvents.ENCHANTMENT_TABLE_USE, 0.6f, 1.5f);
                    if (local) {
                        ScreenFx.pullFov(0.03f);
                    }
                    for (int i = 0; i < SkillFxHandlers.count(fx, 6); i++) {
                        float a = i * 1.0471976f;
                        FxParticles.spawn(FxParticles.GLYPH, fx.ox + fx.dx * 0.6 + Math.cos(a) * 0.5,
                                fx.oy + fx.dy * 0.6 + Math.sin(a) * 0.5, fx.oz + fx.dz * 0.6, 0, 0.03f, 0, 14, 0.22f,
                                ETHER, 0.95f, 0, Double.NaN);
                    }
                }
                return;
            }
            int flight = SkillTimelines.BOLT_FLIGHT;
            if (age < flight) {
                float t = (age + 1f) / flight;
                double hx = fx.ox + (fx.x - fx.ox) * t;
                double hy = fx.oy + (fx.y - fx.oy) * t;
                double hz = fx.oz + (fx.z - fx.oz) * t;
                SkillFxHandlers.sparks(fx.seed + age, 1, SkillFxHandlers.count(fx, 6), hx, hy, hz, 0.02f, 0.08f, 0,
                        12, 0.1f, ETHER, 0, Double.NaN);
            }
            if (FxSounds.cue(fx, 2, age, flight)) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.AMETHYST_CLUSTER_BREAK, 1f, 1.2f);
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.4f, 1.6f);
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.BEACON_DEACTIVATE, 0.3f, 2f);
                if (local) {
                    ScreenFx.shake(0.12f, 0);
                    ScreenFx.kickFov(0.03f);
                }
                if (GuardianFx.distanceToPlayer(fx) < 24) {
                    ScreenFx.shockwave(fx.x, fx.y, fx.z, 2.5f, 8, 0.5f);
                }
                SkillFxHandlers.sparks(fx.seed, 2, SkillFxHandlers.count(fx, 90), fx.x, fx.y, fx.z, 0.12f, 0.55f, 0.1f,
                        14, 0.12f, ETHER, 0.01f, Double.NaN);
                SkillFxHandlers.sparks(fx.seed, 3, SkillFxHandlers.count(fx, 30), fx.x, fx.y, fx.z, 0.05f, 0.25f, 0.2f,
                        20, 0.14f, VIOLET, 0, Double.NaN);
                SkillFxHandlers.rise(FxParticles.GLYPH, fx.seed, 4, SkillFxHandlers.count(fx, 10), fx.x, fx.y - 0.3,
                        fx.z, 0.8f, 0.04f, 26, 0.26f, ARCANE);
                SkillFxHandlers.rise(FxParticles.EMBER, fx.seed, 5, SkillFxHandlers.count(fx, 20), fx.x, fx.y - 0.3,
                        fx.z, 0.9f, 0.05f, 22, 0.14f, ETHER);
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            if (fx.phase == SkillFx.CAST) {
                renderSigil(fx, age, draw);
                return;
            }
            int flight = SkillTimelines.BOLT_FLIGHT;
            if (age < flight) {
                renderFlight(fx, age / flight, age, draw);
            } else {
                renderBurst(fx, age - flight, draw);
            }
            // Rémanence : la ligne du tir reste un instant.
            float line = 0.6f * (1 - FxCurves.window(age, 0, flight + 10));
            if (line > 0) {
                draw.beam(fx.ox, fx.oy, fx.oz, fx.x, fx.y, fx.z, 0.25f, FxColors.withAlpha(ARCANE, line));
            }
        }

        private void renderSigil(FxInstance fx, float age, FxDraw draw) {
            float grow = FxCurves.easeOutBack(FxCurves.window(age, 0, 3));
            float fade = 1 - FxCurves.window(age, 5, SkillTimelines.BOLT_SIGIL);
            double cx = fx.ox + fx.dx * 0.6;
            double cy = fx.oy + fx.dy * 0.6;
            double cz = fx.oz + fx.dz * 0.6;
            draw.circle(cx, cy, cz, fx.dx, fx.dy, fx.dz, 0.75f * grow, age * 0.2f, FxDraw.CIRCLE_MAGE, 0,
                    FxCurves.window(age, 0, 3), FxColors.withAlpha(ARCANE, fade));
            draw.circle(cx + fx.dx * 0.15, cy + fx.dy * 0.15, cz + fx.dz * 0.15, fx.dx, fx.dy, fx.dz, 0.45f * grow,
                    -age * 0.3f, FxDraw.CIRCLE_MAGE, 1, FxCurves.window(age, 1, 4), FxColors.withAlpha(VIOLET, fade));
            draw.flare(fx.ox, fx.oy, fx.oz, 0.9f * fade + 0.2f, age * 0.15f, FxColors.withAlpha(ETHER, fade));
        }

        private void renderFlight(FxInstance fx, float t, float age, FxDraw draw) {
            double hx = fx.ox + (fx.x - fx.ox) * t;
            double hy = fx.oy + (fx.y - fx.oy) * t;
            double hz = fx.oz + (fx.z - fx.oz) * t;
            float tail = Math.max(0, t - 0.55f);
            double tx = fx.ox + (fx.x - fx.ox) * tail;
            double ty = fx.oy + (fx.y - fx.oy) * tail;
            double tz = fx.oz + (fx.z - fx.oz) * tail;
            int n = SkillFxHandlers.line(tx, ty, tz, hx, hy, hz, 12);
            draw.ribbon(SkillFxHandlers.TRAIL, n, 0.7f, 0.1f, ARCANE, FxColors.withAlpha(VIOLET, 0), FxDraw.BEAM, fx.seed);
            draw.ribbon(SkillFxHandlers.TRAIL, n, 0.22f, 0.04f, FxColors.WHITE, FxColors.withAlpha(ETHER, 0), 0, 0);
            // Double hélice autour du trajet.
            float px = -fx.dz;
            float pz = fx.dx;
            float pl = (float) Math.sqrt(px * px + pz * pz);
            if (pl < 1e-3f) {
                px = 1;
                pz = 0;
                pl = 1;
            }
            px /= pl;
            pz /= pl;
            // Second axe perpendiculaire : direction x premier axe.
            float qx = fx.dy * pz;
            float qy = fx.dz * px - fx.dx * pz;
            float qz = -fx.dy * px;
            for (int strand = 0; strand < 2; strand++) {
                for (int i = 0; i < n; i++) {
                    double k = 1 - (double) i / (n - 1);
                    double bx = SkillFxHandlers.TRAIL[i * 3];
                    double by = SkillFxHandlers.TRAIL[i * 3 + 1];
                    double bz = SkillFxHandlers.TRAIL[i * 3 + 2];
                    double phase = (k * 9 + age * 1.6) + strand * Math.PI;
                    double r = 0.28 * (0.3 + 0.7 * k);
                    double c = Math.cos(phase) * r;
                    double s = Math.sin(phase) * r;
                    HELIX[i * 3] = bx + px * c + qx * s;
                    HELIX[i * 3 + 1] = by + qy * s;
                    HELIX[i * 3 + 2] = bz + pz * c + qz * s;
                }
                draw.ribbon(HELIX, n, 0.12f, 0.02f, strand == 0 ? ETHER : VIOLET, FxColors.withAlpha(ARCANE, 0), 0, 0);
            }
            draw.flare(hx, hy, hz, 1.1f, age * 0.4f, ETHER);
            draw.halo(hx, hy, hz, 1.9f, ARCANE);
        }

        private void renderBurst(FxInstance fx, float after, FxDraw draw) {
            float t = FxCurves.window(after, 0, SkillTimelines.BOLT_BURST);
            float end = 1 - FxCurves.window(after, SkillTimelines.BOLT_BURST, SkillTimelines.BOLT_IMPACT);
            float fade = 1 - t;
            draw.circle(fx.x - fx.dx * 0.2, fx.y - fx.dy * 0.2, fx.z - fx.dz * 0.2, -fx.dx, -fx.dy, -fx.dz,
                    0.6f + 1.2f * FxCurves.easeOutBack(t), after * 0.15f, FxDraw.CIRCLE_MAGE, 2, 1,
                    FxColors.withAlpha(ARCANE, fade * 0.9f + 0.1f * end));
            draw.shockSphere(fx.x, fx.y, fx.z, 0.3f + 2f * FxCurves.easeOutExpo(t), FxColors.withAlpha(ETHER, fade * 0.8f),
                    fx.seed);
            draw.flare(fx.x, fx.y, fx.z, 2.8f * fade, 0.4f, FxColors.withAlpha(ETHER, fade));
            draw.halo(fx.x, fx.y, fx.z, 1 + 2.2f * FxCurves.easeOutCubic(t), FxColors.withAlpha(ARCANE, fade));
            draw.sprite(fx.x, fx.y, fx.z, 3.2f * FxCurves.easeOutExpo(t), after * 0.05f, FxAtlas.RAYS,
                    FxColors.withAlpha(VIOLET, fade * 0.6f), 0.4f);
            // Flammes arcaniques résiduelles.
            draw.column(fx.x, fx.y - 0.6, fx.z, 0.9f, 1.4f * end, FxDraw.FLAME, fx.seed, FxColors.withAlpha(ARCANE, end * 0.8f));
        }
    }

    private static final double[] HELIX = new double[(FxDraw.MAX_SEGMENTS + 1) * 3];

    // ---------------------------------------------------------------- Cercle de soin

    private static final class Heal implements FxHandler {
        @Override
        public int durationTicks(FxInstance fx) {
            return SkillTimelines.HEAL;
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.color = ARCANE;
            fx.lod = SkillFxHandlers.lod(distance);
        }

        @Override
        public void tick(FxInstance fx, int age) {
            if (FxSounds.cue(fx, 1, age, 0)) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.AMETHYST_BLOCK_RESONATE, 1f, 1.2f);
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.ENCHANTMENT_TABLE_USE, 0.5f, 1.2f);
            }
            if (FxSounds.cue(fx, 2, age, SkillTimelines.HEAL_DRAW)) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.PLAYER_LEVELUP, 0.3f, 1.8f);
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.BEACON_POWER_SELECT, 0.4f, 1.5f);
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 1.6f);
                SkillFxHandlers.rise(FxParticles.EMBER, fx.seed, 1, SkillFxHandlers.count(fx, 120), fx.x, fx.y, fx.z,
                        HEAL_RADIUS, 0.07f, 34, 0.2f, HEAL);
                SkillFxHandlers.rise(FxParticles.GLYPH, fx.seed, 2, SkillFxHandlers.count(fx, 18), fx.x, fx.y, fx.z,
                        HEAL_RADIUS * 0.8f, 0.05f, 30, 0.3f, ETHER);
                SkillFxHandlers.ringOut(FxParticles.SPARK, fx.seed, 3, SkillFxHandlers.count(fx, 60), fx.x, fx.y, fx.z,
                        HEAL_RADIUS * 0.2f, 0.4f, 14, 0.12f, HEAL);
            }
            if (FxSounds.cue(fx, 3, age, SkillTimelines.HEAL_BLOOM + 6)) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.AMETHYST_BLOCK_CHIME, 0.7f, 2f);
            }
            if (age > SkillTimelines.HEAL_DRAW && age < 44 && age % 2 == 0) {
                SkillFxHandlers.rise(FxParticles.EMBER, fx.seed + age, 4, SkillFxHandlers.count(fx, 5), fx.x, fx.y,
                        fx.z, HEAL_RADIUS, 0.06f, 26, 0.17f, age % 4 == 0 ? HEAL : ETHER);
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            float outer = FxCurves.window(age, 0, SkillTimelines.HEAL_DRAW);
            float inner = FxCurves.window(age, 2, SkillTimelines.HEAL_DRAW);
            float alpha = FxCurves.envelope(age, SkillTimelines.HEAL, 1, 20);
            float bloom = FxCurves.window(age, SkillTimelines.HEAL_DRAW, SkillTimelines.HEAL_BLOOM);
            int ring = FxDraw.mix(ARCANE, HEAL, bloom);
            draw.groundCircle(fx.x, fx.y, fx.z, HEAL_RADIUS, age * 0.03f, FxDraw.CIRCLE_MAGE, 0, outer,
                    FxColors.withAlpha(ring, alpha));
            draw.groundCircle(fx.x, fx.y + 0.01, fx.z, HEAL_RADIUS * 0.55f, -age * 0.05f, FxDraw.CIRCLE_MAGE, 2, inner,
                    FxColors.withAlpha(FxDraw.mix(VIOLET, HEAL, bloom), alpha));
            draw.ground(fx.x, fx.y + 0.02, fx.z, HEAL_RADIUS, 0, FxAtlas.HALO, FxColors.withAlpha(ring, 0.25f * alpha));
            if (age >= SkillTimelines.HEAL_DRAW) {
                float t = FxCurves.window(age, SkillTimelines.HEAL_DRAW, SkillTimelines.HEAL_DRAW + 10);
                draw.shockRing(fx.x, fx.y, fx.z, HEAL_RADIUS * FxCurves.easeOutExpo(t), FxColors.withAlpha(HEAL, 1 - t), fx.seed);
                float column = 1 - FxCurves.window(age, SkillTimelines.HEAL_BLOOM, 34);
                draw.column(fx.x, fx.y, fx.z, 3.2f * (0.4f + 0.6f * column), 6 * FxCurves.easeOutExpo(t), FxDraw.FLAME,
                        fx.seed, FxColors.withAlpha(HEAL, 0.7f * column));
                draw.column(fx.x, fx.y, fx.z, 0.8f, 7 * FxCurves.easeOutExpo(t), FxDraw.BEAM, fx.seed,
                        FxColors.withAlpha(0xFFE8FFF0, 0.8f * column));
                renderAllies(fx, age, draw);
            }
        }

        private void renderAllies(FxInstance fx, float age, FxDraw draw) {
            float helix = FxCurves.during(age, SkillTimelines.HEAL_DRAW, 36, 4);
            ClientLevel level = Minecraft.getInstance().level;
            if (helix <= 0 || level == null) {
                return;
            }
            float partial = age - (float) Math.floor(age);
            List<? extends Player> players = level.players();
            int drawn = 0;
            for (int i = 0; i < players.size() && drawn < MAX_HEALED; i++) {
                Player ally = players.get(i);
                if (ally.isSpectator() || ally.distanceToSqr(fx.x, fx.y, fx.z) > HEAL_RADIUS * HEAL_RADIUS) {
                    continue;
                }
                drawn++;
                double x = ally.xo + (ally.getX() - ally.xo) * partial;
                double y = ally.yo + (ally.getY() - ally.yo) * partial;
                double z = ally.zo + (ally.getZ() - ally.zo) * partial;
                float climb = FxCurves.window(age, SkillTimelines.HEAL_DRAW, 30);
                for (int strand = 0; strand < 2; strand++) {
                    int n = 12;
                    for (int k = 0; k < n; k++) {
                        double h = 2.2 * climb * (1 - (double) k / (n - 1));
                        double a = h * 3.2 + age * 0.25 + strand * Math.PI;
                        double r = 0.65 - h * 0.1;
                        HELIX[k * 3] = x + Math.cos(a) * r;
                        HELIX[k * 3 + 1] = y + h;
                        HELIX[k * 3 + 2] = z + Math.sin(a) * r;
                    }
                    draw.ribbon(HELIX, n, 0.16f, 0.04f, FxColors.withAlpha(0xFFE8FFF0, helix),
                            FxColors.withAlpha(HEAL, 0), 0, 0);
                }
                draw.halo(x, y + 1, z, 2.2f, FxColors.withAlpha(HEAL, 0.35f * helix));
            }
        }
    }
}
