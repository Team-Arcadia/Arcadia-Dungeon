package com.arcadia.dungeon.client.fx.mesh;

import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.FxInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Vrais blocs du terrain arrachés par les sorts, dessinés côté client seulement : on lit l'état du bloc du sol à
 * des positions tirées de la graine (mêmes blocs chez tous), on le dessine soulevé, en orbite ou projeté, et un
 * creux sombre couvre sa place tant qu'il est en l'air. Le monde n'est jamais modifié : rien à restaurer, rien
 * qui fuit. Lecture des blocs et dessin sans allocation.
 */
public final class FxTerrain {

    public static final ResourceLocation HOLE = ResourceLocation.withDefaultNamespace("block/black_concrete");
    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();
    private static final float TAU = (float) (Math.PI * 2);
    private static int bx;
    private static int by;
    private static int bz;

    private FxTerrain() {}

    /** Bloc du sol sous (x, z) à hauteur ~{@code y} (deux essais vers le bas), ou {@code null}. */
    private static BlockState ground(FxSolids s, double x, double y, double z) {
        bx = (int) Math.floor(x);
        bz = (int) Math.floor(z);
        int top = (int) Math.floor(y + 0.01) - 1;
        for (int k = 0; k < 3; k++) {
            POS.set(bx, top - k, bz);
            BlockState state = s.level().getBlockState(POS);
            if (!state.isAir() && state.getRenderShape() == RenderShape.MODEL && state.getFluidState().isEmpty()) {
                by = top - k;
                return state;
            }
        }
        return null;
    }

    /**
     * Soulèvement : {@code count} blocs dans un disque de rayon {@code radius} montent jusqu'à {@code lift} blocs
     * (bascule et rotation lente), flottent, puis retombent à leur place ; {@code t} est l'âge depuis le début du
     * soulèvement, {@code life} sa durée totale. {@code swirl} fait tourner l'ensemble autour du centre.
     */
    public static void lift(FxSolids s, FxInstance fx, float t, double cx, double cy, double cz, int count, float radius,
                     float lift, float life, float swirl, int salt) {
        if (t < 0 || t > life) {
            return;
        }
        int n = FxEmit.count(fx, count);
        for (int i = 0; i < n; i++) {
            float a = FxDraw.unit(fx.seed, salt + i) * TAU;
            float r = radius * (0.25f + 0.75f * (float) Math.sqrt(FxDraw.unit(fx.seed, salt + 100 + i)));
            BlockState state = ground(s, cx + Math.cos(a) * r, cy, cz + Math.sin(a) * r);
            if (state == null) {
                continue;
            }
            float delay = 0.12f * FxDraw.unit(fx.seed, salt + 200 + i);
            float k = FxEmit.clamp((t / life - delay) / (1 - delay));
            float up = FxEmit.easeOut(FxEmit.span(k, 0, 0.25f)) * (1 - FxEmit.easeIn(FxEmit.span(k, 0.78f, 1)));
            if (up <= 0.001f) {
                continue;
            }
            float h = lift * (0.45f + 0.55f * FxDraw.unit(fx.seed, salt + 300 + i));
            float bob = 0.15f * (float) Math.sin(t * 0.15f + i);
            float turn = swirl * t * (0.6f + 0.4f * FxDraw.unit(fx.seed, salt + 400 + i));
            double ox = bx + 0.5 - cx;
            double oz = bz + 0.5 - cz;
            double rx = ox * Math.cos(turn * up) - oz * Math.sin(turn * up);
            double rz = ox * Math.sin(turn * up) + oz * Math.cos(turn * up);
            hole(s, bx, by, bz, up);
            float size = 0.92f - 0.25f * FxDraw.unit(fx.seed, salt + 500 + i);
            s.push(cx + rx, by + up * (h + bob) + 0.02, cz + rz);
            s.yaw(FxDraw.signed(fx.seed, salt + 600 + i) * 180 + t * 2.5f * up);
            s.pitch(FxDraw.signed(fx.seed, salt + 700 + i) * 35 * up);
            s.scale(size, size, size);
            s.block(state, s.light());
            s.pop();
        }
    }

    /**
     * Projection : {@code count} blocs autour du centre partent en cloche vers l'extérieur ({@code speed} blocs par
     * tick, gravité), tournent, puis rétrécissent et disparaissent en fin de vol.
     */
    public static void blast(FxSolids s, FxInstance fx, float t, double cx, double cy, double cz, int count, float radius,
                      float speed, float life, int salt) {
        if (t < 0 || t > life) {
            return;
        }
        int n = FxEmit.count(fx, count);
        for (int i = 0; i < n; i++) {
            float a = FxDraw.unit(fx.seed, salt + i) * TAU;
            float r = radius * (float) Math.sqrt(FxDraw.unit(fx.seed, salt + 100 + i));
            BlockState state = ground(s, cx + Math.cos(a) * r, cy, cz + Math.sin(a) * r);
            if (state == null) {
                continue;
            }
            float v = speed * (0.5f + 0.5f * FxDraw.unit(fx.seed, salt + 200 + i));
            float vy = 0.35f + 0.45f * FxDraw.unit(fx.seed, salt + 300 + i);
            double x = bx + 0.5 + Math.cos(a) * v * t;
            double z = bz + 0.5 + Math.sin(a) * v * t;
            double y = by + 0.5 + vy * t - 0.022 * t * t;
            if (y < by - 0.5) {
                continue;
            }
            float k = t / life;
            float size = (0.85f - 0.3f * FxDraw.unit(fx.seed, salt + 400 + i)) * (1 - FxEmit.easeIn(FxEmit.span(k,
                    0.6f, 1)));
            hole(s, bx, by, bz, 1 - FxEmit.span(k, 0.7f, 1));
            s.push(x, y - size / 2, z);
            s.yaw(t * 9 * FxDraw.signed(fx.seed, salt + 500 + i));
            s.pitch(t * 7 * FxDraw.signed(fx.seed, salt + 600 + i));
            s.scale(size, size, size);
            s.block(state, s.light());
            s.pop();
        }
    }

    /** Orbite : blocs du terrain arrachés qui tournent autour d'un point en l'air, tirés vers lui par {@code pull}. */
    public static void orbit(FxSolids s, FxInstance fx, float t, double cx, double cy, double cz, double groundY, int count,
                      float radius, float pull, float fade, int salt) {
        int n = FxEmit.count(fx, count);
        for (int i = 0; i < n; i++) {
            float a = FxDraw.unit(fx.seed, salt + i) * TAU;
            float r = radius * (0.5f + 0.5f * FxDraw.unit(fx.seed, salt + 100 + i));
            BlockState state = ground(s, cx + Math.cos(a) * r, groundY, cz + Math.sin(a) * r);
            if (state == null) {
                continue;
            }
            float p = FxEmit.clamp(pull - 0.25f * FxDraw.unit(fx.seed, salt + 200 + i));
            float e = FxEmit.easeOut(p);
            float ang = a + t * (0.05f + 0.07f * e) * (FxDraw.unit(fx.seed, salt + 300 + i) > 0.3f ? 1 : -1);
            float rr = r + (radius * 0.35f - r) * e;
            float ly = (float) ((cy - groundY) * e + FxDraw.signed(fx.seed, salt + 400 + i) * 1.2f * e);
            float size = (0.8f - 0.3f * FxDraw.unit(fx.seed, salt + 500 + i)) * fade;
            if (size <= 0.02f) {
                continue;
            }
            hole(s, bx, by, bz, Math.min(1, e * 4));
            s.push(cx + Math.cos(ang) * rr, by + 0.02 + ly, cz + Math.sin(ang) * rr);
            s.yaw(t * 6 * FxDraw.signed(fx.seed, salt + 600 + i));
            s.roll(t * 5 * FxDraw.signed(fx.seed, salt + 700 + i) * e);
            s.scale(size, size, size);
            s.block(state, s.light());
            s.pop();
        }
    }

    /** Creux sombre à la place d'un bloc parti ({@code amount} 0 à 1). */
    private static void hole(FxSolids s, int x, int y, int z, float amount) {
        if (amount <= 0.05f) {
            return;
        }
        s.push(x + 0.5, y + 1, z + 0.5);
        s.box(0, 0.006f, 0, 0.98f * amount, 0.012f, 0.98f * amount, HOLE, 0xFF0C0C12, FxSolids.DARK_LIGHT);
        s.pop();
    }
}
