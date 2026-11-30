package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.core.fx.SkillTimelines;
import com.arcadia.dungeon.net.SkillFx;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;

/**
 * Effets du Chasseur, signature corail et braise : flèches de l'arc (trait fin à cœur blanc, pointe lumineuse,
 * éclats de plumes ; tir chargé plus épais, perçant, avec un anneau au sol) et pluie de flèches (l'arc tire vers le
 * ciel, les flèches retombent une à une sur un cercle de chasse, puis des ronces lumineuses entravent la zone). Le
 * bond, la marque et le familier sont dans {@link FamiliarFx}. Même vol que le missile du Mage (règle serveur).
 */
final class HunterFx {

    static final int CORAL = FxColors.HUNTER;
    static final int EMBER = 0xFFFFD2B8;
    static final int RUST = 0xFFC2452F;
    private static final String ARROW = SkillFxHandlers.id("hunter_arrow");
    private static final String CHARGED = SkillFxHandlers.id("charged_arrow");
    /** Rayon de la pluie dans les données du Chasseur (dessin seulement). */
    private static final float VOLLEY_RADIUS = 3.5f;
    private static final int VOLLEY_ARROWS = 14;

    private HunterFx() {}

    static void register() {
        FxEngine.register(ARROW, new Arrow(false));
        FxEngine.register(CHARGED, new Arrow(true));
        FxEngine.register(SkillFxHandlers.id("volley"), new Volley());
    }

    /** Sol sous un point (jusqu'à 4 blocs plus bas), sinon un peu sous le point. */
    static double ground(double x, double y, double z) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return y - 1;
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy <= 4; dy++) {
            pos.set(x, y - dy, z);
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
                return pos.getY() + 1;
            }
        }
        return y - 1;
    }

    // ---------------------------------------------------------------- flèches de l'arc

    private static final class Arrow implements FxHandler {
        private final boolean charged;
        private final String id;
        private final float k;

        Arrow(boolean charged) {
            this.charged = charged;
            this.id = charged ? CHARGED : ARROW;
            this.k = charged ? 1.7f : 1;
        }

        @Override
        public int durationTicks(FxInstance fx) {
            return SkillTimelines.duration(charged ? "charged_arrow" : "hunter_arrow", fx.phase) + SkillTimelines.FADE;
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.color = CORAL;
            fx.lod = SkillFxHandlers.lod(distance);
            if (fx.phase != SkillFx.CAST) {
                fx.oy = ground(fx.x, fx.y, fx.z);
                FxInstance flight = FxEngine.find(id, fx.seed, SkillFx.CAST);
                if (flight != null && flight.aux < 0) {
                    Minecraft minecraft = Minecraft.getInstance();
                    flight.aux = minecraft.level == null ? 0 : minecraft.level.getGameTime() - flight.startTick;
                }
                return;
            }
            FxOrigin.fromHeldTip(fx);
            double dx = fx.x - fx.ox;
            double dy = fx.y - fx.oy;
            double dz = fx.z - fx.oz;
            double len = Math.max(1e-3, Math.sqrt(dx * dx + dy * dy + dz * dz));
            fx.dx = (float) (dx / len);
            fx.dy = (float) (dy / len);
            fx.dz = (float) (dz / len);
        }

        private static double length(FxInstance fx) {
            return Math.sqrt((fx.x - fx.ox) * (fx.x - fx.ox) + (fx.y - fx.oy) * (fx.y - fx.oy)
                    + (fx.z - fx.oz) * (fx.z - fx.oz));
        }

        private static double travelled(FxInstance fx, float age) {
            float until = fx.aux >= 0 ? Math.min(age, fx.aux) : age;
            return Math.min(length(fx), until * SkillTimelines.MISSILE_SPEED);
        }

        @Override
        public void tick(FxInstance fx, int age) {
            if (fx.phase == SkillFx.CAST) {
                if (FxSounds.cue(fx, 1, age, 0)) {
                    FxSounds.play(fx.ox, fx.oy, fx.oz, ModSounds.HUNTER_SHOT, charged ? 1f : 0.6f, charged ? 0.85f : 1.1f);
                    if (charged) {
                        FxSounds.play(fx.ox, fx.oy, fx.oz, SoundEvents.CROSSBOW_SHOOT, 0.7f, 0.8f);
                        SkillFxHandlers.sparks(fx.seed, 5, SkillFxHandlers.count(fx, 14), fx.ox, fx.oy, fx.oz, 0.04f,
                                0.14f, 0.1f, 9, 0.07f, EMBER, 0, Double.NaN);
                    }
                    if (FxOrigin.isLocal(fx)) {
                        ScreenFx.kickFov(charged ? 0.025f : 0.008f);
                        if (charged) {
                            ScreenFx.kick(0, -0.6f, 0);
                        }
                    }
                }
                if ((fx.aux < 0 || age <= fx.aux) && (age & 1) == 0) {
                    double d = travelled(fx, age);
                    SkillFxHandlers.sparks(fx.seed + age, 1, SkillFxHandlers.count(fx, charged ? 3 : 1),
                            fx.ox + fx.dx * d, fx.oy + fx.dy * d, fx.oz + fx.dz * d, 0.005f, 0.02f * k, 0, 8,
                            0.05f * k, (age & 2) == 0 ? CORAL : EMBER, 0.004f, Double.NaN);
                }
                return;
            }
            if (FxSounds.cue(fx, 1, age, 0)) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.ARROW_HIT, charged ? 1f : 0.7f, charged ? 0.7f : 1.2f);
                SkillFxHandlers.sparks(fx.seed, 2, SkillFxHandlers.count(fx, charged ? 30 : 16), fx.x, fx.y, fx.z,
                        0.06f, 0.26f * k, 0.15f, 10, 0.08f, CORAL, 0.02f, Double.NaN);
                // Éclats de plumes et de bois, qui retombent.
                SkillFxHandlers.sparks(fx.seed, 3, SkillFxHandlers.count(fx, charged ? 10 : 5), fx.x, fx.y, fx.z,
                        0.03f, 0.12f, 0.4f, 18, 0.1f, RUST, 0.03f, fx.oy);
                if (charged) {
                    SkillFxHandlers.ringOut(FxParticles.EMBER, fx.seed, 4, SkillFxHandlers.count(fx, 18), fx.x, fx.oy,
                            fx.z, 0.3f, 0.12f, 14, 0.1f, EMBER);
                    if (FxOrigin.isLocal(fx)) {
                        ScreenFx.shake(0.08f, 0);
                    }
                }
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            if (fx.phase != SkillFx.CAST) {
                int burst = charged ? SkillTimelines.CHARGED_ARROW_BURST : SkillTimelines.ARROW_BURST;
                float fade = 1 - FxCurves.window(age, 0, burst);
                float pop = FxCurves.easeOutCubic(FxCurves.window(age, 0, charged ? 5 : 3));
                draw.flare(fx.x, fx.y, fx.z, 0.8f * k * fade, age * 0.25f, FxColors.withAlpha(EMBER, fade));
                draw.halo(fx.x, fx.y, fx.z, 0.5f * k * (0.5f + pop), FxColors.withAlpha(CORAL, fade * 0.8f));
                if (charged) {
                    // Le tir chargé éclate sur 1,5 bloc (données du Chasseur).
                    draw.shockRing(fx.x, fx.oy + 0.05, fx.z, 0.3f + 1.2f * pop, FxColors.withAlpha(CORAL, fade * 0.8f),
                            fx.seed);
                    draw.groundCircle(fx.x, fx.oy, fx.z, 1.5f, age * 0.04f, FxDraw.CIRCLE_GUARDIAN, 2,
                            1 - FxCurves.window(age, 3, burst), FxColors.withAlpha(CORAL, fade * 0.6f));
                }
                return;
            }
            double len = length(fx);
            double head = travelled(fx, age);
            boolean arrived = fx.aux >= 0 ? age > fx.aux : head >= len;
            float stopAge = arrived ? (float) (fx.aux >= 0 ? fx.aux : len / SkillTimelines.MISSILE_SPEED) : age;
            float fade = arrived ? 1 - FxCurves.window(age - stopAge, 0, SkillTimelines.FADE) : 1;
            if (fade <= 0) {
                return;
            }
            double tail = Math.max(0, head - 3.2 * k * FxCurves.window(age, 0, 2));
            if (arrived) {
                tail = head - (head - tail) * fade;
            }
            double hx = fx.ox + fx.dx * head;
            double hy = fx.oy + fx.dy * head;
            double hz = fx.oz + fx.dz * head;
            double tx = fx.ox + fx.dx * tail;
            double ty = fx.oy + fx.dy * tail;
            double tz = fx.oz + fx.dz * tail;
            int n = SkillFxHandlers.line(tx, ty, tz, hx, hy, hz, 8);
            draw.ribbon(SkillFxHandlers.TRAIL, n, 0.16f * k, 0.02f, FxColors.withAlpha(CORAL, fade),
                    FxColors.withAlpha(RUST, 0), FxDraw.BEAM, fx.seed);
            draw.streak(tx, ty, tz, hx, hy, hz, 0.05f * k, FxColors.withAlpha(FxColors.WHITE, fade), 0.8f);
            if (charged) {
                // Spirale de braise enroulée autour du trait.
                draw.lightning(tx, ty, tz, hx, hy, hz, fx.seed + (long) (age * 0.5f), 8, 0.12f, 0.035f,
                        FxColors.withAlpha(EMBER, fade * 0.8f));
            }
            if (!arrived) {
                draw.sprite(hx, hy, hz, 0.32f * k, age * 0.4f, FxAtlas.SHARD, EMBER, 0.6f);
                draw.halo(hx, hy, hz, 0.22f * k, FxColors.WHITE);
            }
            float release = 1 - FxCurves.window(age, 0, charged ? 6 : 3);
            if (release > 0) {
                draw.flare(fx.ox, fx.oy, fx.oz, 0.45f * k * release, 0, FxColors.withAlpha(EMBER, release));
            }
        }
    }

    // ---------------------------------------------------------------- pluie de flèches

    private static final class Volley implements FxHandler {
        @Override
        public int durationTicks(FxInstance fx) {
            return SkillTimelines.duration("volley", fx.phase) + SkillTimelines.FADE;
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.color = CORAL;
            fx.lod = SkillFxHandlers.lod(distance);
            if (fx.phase == SkillFx.CAST) {
                FxOrigin.fromHeldTip(fx);
            } else {
                fx.oy = ground(fx.x, fx.y + 0.5, fx.z);
            }
        }

        /** Point d'arrivée de la flèche {@code i} sur le cercle (disque uniforme, déterministe). */
        private static float arrowX(FxInstance fx, int i) {
            float a = FxDraw.unit(fx.seed, 900 + i * 3) * 6.2831855f;
            return (float) Math.cos(a) * VOLLEY_RADIUS * (float) Math.sqrt(FxDraw.unit(fx.seed, 901 + i * 3));
        }

        private static float arrowZ(FxInstance fx, int i) {
            float a = FxDraw.unit(fx.seed, 900 + i * 3) * 6.2831855f;
            return (float) Math.sin(a) * VOLLEY_RADIUS * (float) Math.sqrt(FxDraw.unit(fx.seed, 901 + i * 3));
        }

        /** Tick d'arrivée de la flèche {@code i}, réparties sur la pluie. */
        private static float landAt(FxInstance fx, int i) {
            return 2 + (SkillTimelines.VOLLEY_RAIN - 2) * (i + FxDraw.unit(fx.seed, 950 + i)) / VOLLEY_ARROWS;
        }

        @Override
        public void tick(FxInstance fx, int age) {
            if (fx.phase == SkillFx.CAST) {
                if (FxSounds.cue(fx, 1, age, 4)) {
                    FxSounds.play(fx.ox, fx.oy, fx.oz, ModSounds.HUNTER_VOLLEY, 0.9f, 1.2f);
                    SkillFxHandlers.sparks(fx.seed, 1, SkillFxHandlers.count(fx, 12), fx.ox, fx.oy, fx.oz, 0.04f,
                            0.12f, 0.9f, 10, 0.07f, EMBER, 0, Double.NaN);
                    if (FxOrigin.isLocal(fx)) {
                        ScreenFx.kickFov(0.015f);
                    }
                }
                return;
            }
            if (FxSounds.cue(fx, 1, age, 1)) {
                FxSounds.play(fx.x, fx.oy, fx.z, ModSounds.HUNTER_VOLLEY, 1f, 0.8f);
            }
            for (int i = 0; i < VOLLEY_ARROWS; i++) {
                int land = Math.round(landAt(fx, i));
                if (age == land && (i % 2 == 0 || fx.lod >= 1)) {
                    double x = fx.x + arrowX(fx, i);
                    double z = fx.z + arrowZ(fx, i);
                    SkillFxHandlers.sparks(fx.seed + i, 2, SkillFxHandlers.count(fx, 5), x, fx.oy + 0.1, z, 0.03f,
                            0.12f, 0.7f, 9, 0.06f, CORAL, 0.02f, fx.oy);
                    if (i % 4 == 0) {
                        FxSounds.play(x, fx.oy, z, SoundEvents.ARROW_HIT, 0.4f, 1.1f + 0.1f * (i % 3));
                    }
                }
            }
            if (FxSounds.cue(fx, 2, age, SkillTimelines.VOLLEY_RAIN)) {
                SkillFxHandlers.ringOut(FxParticles.EMBER, fx.seed, 3, SkillFxHandlers.count(fx, 20), fx.x, fx.oy,
                        fx.z, VOLLEY_RADIUS * 0.3f, 0.09f, 16, 0.1f, EMBER);
                SkillFxHandlers.debris(fx.seed, SkillFxHandlers.count(fx, 10), fx.x, fx.oy, fx.z, 0.12f);
                if (FxOrigin.isLocal(fx)) {
                    ScreenFx.shake(0.06f, 0);
                }
            }
            if (age > SkillTimelines.VOLLEY_RAIN && age % 6 == 0) {
                SkillFxHandlers.rise(FxParticles.GLYPH, fx.seed + age, 4, SkillFxHandlers.count(fx, 2), fx.x,
                        fx.oy, fx.z, VOLLEY_RADIUS, 0.02f, 16, 0.14f, FxColors.withAlpha(CORAL, 0.8f));
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            if (fx.phase == SkillFx.CAST) {
                // Arc levé : trois traits filent vers le ciel depuis la corde.
                float on = FxCurves.window(age, 2, 6);
                float fade = 1 - FxCurves.window(age, 6, SkillTimelines.VOLLEY_CAST);
                if (on <= 0 || fade <= 0) {
                    return;
                }
                for (int i = 0; i < 3; i++) {
                    double sx = fx.ox + FxDraw.signed(fx.seed, i) * 0.3;
                    double sz = fx.oz + FxDraw.signed(fx.seed, i + 7) * 0.3;
                    double top = fx.oy + 6 * FxCurves.easeOutCubic(on);
                    draw.streak(sx, top - 1.6, sz, sx, top, sz, 0.07f, FxColors.withAlpha(EMBER, fade), 0.8f);
                }
                draw.flare(fx.ox, fx.oy, fx.oz, 0.6f * fade, age * 0.3f, FxColors.withAlpha(CORAL, fade));
                return;
            }
            double floor = fx.oy;
            float draw0 = FxCurves.window(age, 0, 4);
            float end = 1 - FxCurves.window(age, SkillTimelines.VOLLEY_IMPACT - 14, SkillTimelines.VOLLEY_IMPACT);
            // Cercle de chasse : tracé à l'arrivée, il tient tant que l'entrave dure.
            draw.groundCircle(fx.x, floor, fx.z, VOLLEY_RADIUS, age * 0.01f, FxDraw.CIRCLE_GUARDIAN, 1, draw0,
                    FxColors.withAlpha(CORAL, 0.75f * end));
            draw.groundCircle(fx.x, floor + 0.01, fx.z, VOLLEY_RADIUS * 0.55f, -age * 0.02f, FxDraw.CIRCLE_MAGE, 3,
                    draw0, FxColors.withAlpha(RUST, 0.6f * end));
            for (int i = 0; i < VOLLEY_ARROWS; i++) {
                float land = landAt(fx, i);
                double x = fx.x + arrowX(fx, i);
                double z = fx.z + arrowZ(fx, i);
                if (age < land) {
                    // En chute : un trait qui descend à grande vitesse, légèrement incliné.
                    float t = 1 - (land - age) / 6f;
                    if (t < 0) {
                        continue;
                    }
                    double y = floor + 9 * (1 - t);
                    draw.streak(x + 0.4, y + 1.8, z + 0.2, x, y, z, 0.06f, EMBER, 0.9f);
                    draw.halo(x, y, z, 0.15f, FxColors.withAlpha(CORAL, 0.8f));
                    continue;
                }
                // Plantée : la flèche reste un temps dans le sol, sa pointe rougeoie puis s'éteint.
                float stay = 1 - FxCurves.window(age, land + 18, land + 30);
                if (stay <= 0) {
                    continue;
                }
                float hit = 1 - FxCurves.window(age, land, land + 5);
                draw.streak(x + 0.12, floor + 0.7, z + 0.06, x, floor, z, 0.05f, FxColors.withAlpha(RUST, stay), 0.4f);
                draw.halo(x, floor + 0.05, z, 0.12f + 0.5f * hit, FxColors.withAlpha(CORAL, 0.4f * stay + 0.5f * hit));
                if (hit > 0) {
                    draw.shockRing(x, floor + 0.04, z, 0.2f + 0.6f * (1 - hit), FxColors.withAlpha(EMBER, hit), fx.seed + i);
                }
            }
            // Ronces lumineuses : l'entrave qui reste.
            float thorns = FxCurves.window(age, SkillTimelines.VOLLEY_RAIN, SkillTimelines.VOLLEY_RAIN + 8) * end;
            if (thorns > 0) {
                for (int i = 0; i < 6; i++) {
                    float a = i / 6f * 6.2831855f + age * 0.01f;
                    double x = fx.x + Math.cos(a) * VOLLEY_RADIUS * 0.8;
                    double z = fx.z + Math.sin(a) * VOLLEY_RADIUS * 0.8;
                    draw.lightning(x, floor + 0.05, z, fx.x + Math.cos(a + 0.9) * VOLLEY_RADIUS * 0.35, floor + 0.1,
                            fx.z + Math.sin(a + 0.9) * VOLLEY_RADIUS * 0.35, fx.seed + i + (long) (age * 0.2f), 6,
                            0.15f, 0.03f, FxColors.withAlpha(CORAL, 0.7f * thorns));
                }
            }
        }
    }
}
