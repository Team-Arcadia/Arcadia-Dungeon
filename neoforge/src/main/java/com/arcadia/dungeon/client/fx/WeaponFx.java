package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.core.fx.PoseClips;
import com.arcadia.dungeon.core.fx.SkillTimelines;
import com.arcadia.dungeon.net.SkillFx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;

/**
 * Effets des attaques de base : coups du marteau (étincelles dorées, onde au sol au coup écrasant), coups de la clé
 * (étincelles et arcs électriques verts), missile arcanique du bâton (projectile bleu à cœur blanc et traînée, depuis
 * la pointe du cristal, éclat à l'impact). Les coups se calent sur la frappe de la pose ({@link PoseClips}).
 */
final class WeaponFx {

    private static final int GOLD = FxColors.GUARDIAN;
    private static final int GOLD_LIGHT = 0xFFFFE2A0;
    private static final int GREEN = FxColors.ENGINEER;
    private static final int GREEN_LIGHT = 0xFFC8FFE8;
    private static final int ARCANE = FxColors.MAGE;
    private static final int ETHER = 0xFFB8D8FF;
    private static final int VIOLET = 0xFF9A86FF;
    /** Bit de phase des coups : dernier coup de la série (voir {@code Combos.FINISHER}). */
    private static final int FINISHER = 4;
    private static final String MISSILE = SkillFxHandlers.id("arcane_missile");

    private WeaponFx() {}

    static void register() {
        FxEngine.register(SkillFxHandlers.id("combo_hammer"), new Hit(true));
        FxEngine.register(SkillFxHandlers.id("combo_wrench"), new Hit(false));
        FxEngine.register(MISSILE, new Missile());
    }

    // ---------------------------------------------------------------- coups d'arme

    private static final class Hit implements FxHandler {
        private final boolean hammer;

        Hit(boolean hammer) {
            this.hammer = hammer;
        }

        private static boolean finisher(FxInstance fx) {
            return (fx.phase & FINISHER) != 0;
        }

        /** Âge de la frappe de la pose jouée pour ce coup. */
        private int strike(FxInstance fx) {
            int step = fx.phase & 3;
            int hits = finisher(fx) ? step + 1 : 3;
            return Math.max(0, Math.round(PoseClips.combo(hammer ? "hammer" : "wrench", step, hits).strike()) - 1);
        }

        @Override
        public int durationTicks(FxInstance fx) {
            return SkillTimelines.COMBO_SPARKS + 8;
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.color = hammer ? GOLD : GREEN;
            fx.lod = SkillFxHandlers.lod(distance);
            fx.aux = strike(fx);
            fx.oy = ground(fx.x, fx.y, fx.z);
        }

        @Override
        public void tick(FxInstance fx, int age) {
            int at = (int) fx.aux;
            if (!FxSounds.cue(fx, 1, age, at)) {
                return;
            }
            boolean big = finisher(fx);
            boolean local = FxOrigin.isLocal(fx);
            if (hammer) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.ANVIL_PLACE, big ? 0.35f : 0.18f, big ? 0.7f : 1.3f);
                SkillFxHandlers.sparks(fx.seed, 1, SkillFxHandlers.count(fx, big ? 40 : 18), fx.x, fx.y, fx.z, 0.08f,
                        big ? 0.45f : 0.3f, 0.35f, 14, 0.11f, GOLD_LIGHT, 0.03f, fx.oy);
                if (big) {
                    FxSounds.play(fx.x, fx.oy, fx.z, SoundEvents.GENERIC_EXPLODE, 0.25f, 1.6f);
                    SkillFxHandlers.ringOut(FxParticles.EMBER, fx.seed, 2, SkillFxHandlers.count(fx, 24), fx.x, fx.oy,
                            fx.z, 0.4f, 0.16f, 16, 0.12f, GOLD);
                    SkillFxHandlers.debris(fx.seed, SkillFxHandlers.count(fx, 10), fx.x, fx.oy, fx.z, 0.15f);
                    if (GuardianFx.distanceToPlayer(fx) < 16) {
                        ScreenFx.shockwave(fx.x, fx.oy, fx.z, 2.5f, 8, 0.35f);
                    }
                    if (local) {
                        ScreenFx.shake(0.22f, 0);
                    }
                } else if (local) {
                    ScreenFx.shake(0.07f, 0);
                }
            } else {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.COPPER_HIT, 0.6f, 1.5f);
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.BEEHIVE_WORK, 0.25f, 2f);
                SkillFxHandlers.sparks(fx.seed, 1, SkillFxHandlers.count(fx, big ? 34 : 16), fx.x, fx.y, fx.z, 0.1f,
                        big ? 0.4f : 0.28f, 0.1f, 10, 0.08f, GREEN_LIGHT, 0.02f, fx.oy);
                if (big) {
                    SkillFxHandlers.rise(FxParticles.HEXBIT, fx.seed, 2, SkillFxHandlers.count(fx, 10), fx.x, fx.y - 0.4,
                            fx.z, 0.5f, 0.04f, 18, 0.14f, GREEN);
                }
                if (local) {
                    ScreenFx.shake(big ? 0.12f : 0.05f, 0);
                }
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            float local = age - fx.aux;
            if (local < 0) {
                return;
            }
            boolean big = finisher(fx);
            float fade = 1 - FxCurves.window(local, 0, big ? 12 : 6);
            if (fade <= 0) {
                return;
            }
            if (hammer) {
                draw.flare(fx.x, fx.y, fx.z, (big ? 1.4f : 0.8f) * fade, local * 0.2f, FxColors.withAlpha(GOLD_LIGHT, fade));
                if (big) {
                    float grow = FxCurves.easeOutCubic(FxCurves.window(local, 0, 10));
                    draw.shockRing(fx.x, fx.oy, fx.z, 0.5f + 3.2f * grow, FxColors.withAlpha(GOLD, fade), fx.seed);
                    draw.groundCircle(fx.x, fx.oy, fx.z, 1.6f, local * 0.1f, FxDraw.CIRCLE_GUARDIAN, 0,
                            FxCurves.window(local, 0, 4), FxColors.withAlpha(GOLD, fade * 0.8f));
                }
            } else {
                draw.flare(fx.x, fx.y, fx.z, (big ? 1.0f : 0.6f) * fade, local * 0.4f, FxColors.withAlpha(GREEN_LIGHT, fade));
                int arcs = big ? 4 : 2;
                for (int i = 0; i < arcs; i++) {
                    float a = FxDraw.unit(fx.seed, 40 + i) * 6.2831855f;
                    float r = (big ? 1.1f : 0.7f) * (0.6f + 0.4f * FxDraw.unit(fx.seed, 50 + i));
                    draw.lightning(fx.x, fx.y, fx.z, fx.x + Math.cos(a) * r, fx.y + FxDraw.signed(fx.seed, 60 + i) * r,
                            fx.z + Math.sin(a) * r, fx.seed + i + (long) local, 5, 0.18f, 0.05f,
                            FxColors.withAlpha(GREEN, fade), big ? 1 : 0);
                }
            }
        }
    }

    /** Sol sous un point (au plus 3 blocs plus bas), lu une fois à l'arrivée de l'effet. */
    private static double ground(double x, double y, double z) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return y - 1.1;
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy <= 3; dy++) {
            pos.set(x, y - dy, z);
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
                return pos.getY() + 1.0;
            }
        }
        return y - 1.1;
    }

    // ---------------------------------------------------------------- missile arcanique

    /**
     * Lancer ({@link SkillFx#CAST}) : le message porte le point d'arrivée ; la tête part de la pointe du bâton et
     * avance à {@link SkillTimelines#MISSILE_SPEED}. Impact ({@link SkillFx#IMPACT}) : éclat, et arrêt du vol du
     * lancer de même graine.
     */
    private static final class Missile implements FxHandler {

        @Override
        public int durationTicks(FxInstance fx) {
            return SkillTimelines.duration("arcane_missile", fx.phase) + SkillTimelines.FADE;
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.color = ARCANE;
            fx.lod = SkillFxHandlers.lod(distance);
            if (fx.phase != SkillFx.CAST) {
                FxInstance flight = FxEngine.find(MISSILE, fx.seed, SkillFx.CAST);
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

        /** Distance parcourue à l'âge donné, bornée au trajet et à l'arrêt par l'impact. */
        private static double travelled(FxInstance fx, float age) {
            double len = Math.sqrt((fx.x - fx.ox) * (fx.x - fx.ox) + (fx.y - fx.oy) * (fx.y - fx.oy)
                    + (fx.z - fx.oz) * (fx.z - fx.oz));
            float until = fx.aux >= 0 ? Math.min(age, fx.aux) : age;
            return Math.min(len, until * SkillTimelines.MISSILE_SPEED);
        }

        @Override
        public void tick(FxInstance fx, int age) {
            if (fx.phase == SkillFx.CAST) {
                if (FxSounds.cue(fx, 1, age, 0)) {
                    FxSounds.play(fx.ox, fx.oy, fx.oz, SoundEvents.AMETHYST_BLOCK_CHIME, 0.9f, 1.7f);
                    FxSounds.play(fx.ox, fx.oy, fx.oz, SoundEvents.ILLUSIONER_CAST_SPELL, 0.25f, 1.9f);
                    if (FxOrigin.isLocal(fx)) {
                        ScreenFx.kickFov(0.01f);
                    }
                }
                if (fx.aux < 0 || age <= fx.aux) {
                    double d = travelled(fx, age);
                    SkillFxHandlers.sparks(fx.seed + age, 1, SkillFxHandlers.count(fx, 3), fx.ox + fx.dx * d,
                            fx.oy + fx.dy * d, fx.oz + fx.dz * d, 0.01f, 0.04f, 0, 10, 0.08f, ETHER, 0, Double.NaN);
                }
                return;
            }
            if (FxSounds.cue(fx, 1, age, 0)) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.AMETHYST_CLUSTER_BREAK, 0.7f, 1.5f);
                SkillFxHandlers.sparks(fx.seed, 2, SkillFxHandlers.count(fx, 36), fx.x, fx.y, fx.z, 0.08f, 0.35f, 0.1f,
                        12, 0.1f, ETHER, 0.01f, Double.NaN);
                SkillFxHandlers.sparks(fx.seed, 3, SkillFxHandlers.count(fx, 12), fx.x, fx.y, fx.z, 0.04f, 0.18f, 0.2f,
                        16, 0.12f, VIOLET, 0, Double.NaN);
                SkillFxHandlers.rise(FxParticles.GLYPH, fx.seed, 4, SkillFxHandlers.count(fx, 4), fx.x, fx.y - 0.2,
                        fx.z, 0.4f, 0.04f, 18, 0.18f, ARCANE);
                if (FxOrigin.isLocal(fx)) {
                    ScreenFx.shake(0.05f, 0);
                }
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            if (fx.phase != SkillFx.CAST) {
                float fade = 1 - FxCurves.window(age, 0, SkillTimelines.MISSILE_BURST);
                float pop = FxCurves.easeOutCubic(FxCurves.window(age, 0, 4));
                draw.flare(fx.x, fx.y, fx.z, 1.1f * fade, age * 0.2f, FxColors.withAlpha(ETHER, fade));
                draw.shockSphere(fx.x, fx.y, fx.z, 0.2f + 0.8f * pop, FxColors.withAlpha(ARCANE, fade * 0.7f), fx.seed);
                return;
            }
            double head = travelled(fx, age);
            double len = Math.sqrt((fx.x - fx.ox) * (fx.x - fx.ox) + (fx.y - fx.oy) * (fx.y - fx.oy)
                    + (fx.z - fx.oz) * (fx.z - fx.oz));
            boolean arrived = fx.aux >= 0 ? age > fx.aux : head >= len;
            float stopAge = arrived ? (float) (fx.aux >= 0 ? fx.aux : len / SkillTimelines.MISSILE_SPEED) : age;
            float fade = arrived ? 1 - FxCurves.window(age - stopAge, 0, SkillTimelines.FADE) : 1;
            if (fade <= 0) {
                return;
            }
            double tail = Math.max(0, head - 2.2 * FxCurves.window(age, 0, 2));
            if (arrived) {
                tail = head - (head - tail) * fade;
            }
            double hx = fx.ox + fx.dx * head;
            double hy = fx.oy + fx.dy * head;
            double hz = fx.oz + fx.dz * head;
            int n = SkillFxHandlers.line(fx.ox + fx.dx * tail, fx.oy + fx.dy * tail, fx.oz + fx.dz * tail, hx, hy, hz, 10);
            draw.ribbon(SkillFxHandlers.TRAIL, n, 0.35f, 0.04f, FxColors.withAlpha(ARCANE, fade),
                    FxColors.withAlpha(VIOLET, 0), FxDraw.BEAM, fx.seed);
            draw.ribbon(SkillFxHandlers.TRAIL, n, 0.12f, 0.02f, FxColors.withAlpha(FxColors.WHITE, fade),
                    FxColors.withAlpha(ETHER, 0), 0, 0);
            if (!arrived) {
                draw.flare(hx, hy, hz, 0.55f, age * 0.3f, ETHER);
                draw.halo(hx, hy, hz, 0.35f, FxColors.WHITE);
            }
            // Éclair de bouche à la pointe du bâton.
            float muzzle = 1 - FxCurves.window(age, 0, 4);
            if (muzzle > 0) {
                draw.flare(fx.ox, fx.oy, fx.oz, 0.6f * muzzle, 0, FxColors.withAlpha(ETHER, muzzle));
            }
        }
    }
}
