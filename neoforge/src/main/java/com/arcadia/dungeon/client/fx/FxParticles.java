package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.FxCurves;

/**
 * Particules maison en quads additifs : étincelles étirées selon leur vitesse, braises, éclats qui tournent,
 * runes qui flottent. Tableaux fixes de {@value #MAX} cases (la plus ancienne est remplacée), aucune
 * allocation ; simulées au tick (ralenti visuel compris), interpolées au rendu.
 */
public final class FxParticles {

    public static final int MAX = 2048;

    /** Étincelle étirée le long de sa vitesse, cœur blanc qui refroidit vers la couleur. */
    public static final int SPARK = 0;
    /** Braise ou poussière de lumière : point doux qui scintille. */
    public static final int EMBER = 1;
    /** Éclat de cristal qui tourne. */
    public static final int SHARD = 2;
    /** Rune qui flotte (une des quatre de l'atlas). */
    public static final int GLYPH = 3;
    /** Petit hexagone (Ingénieur). */
    public static final int HEXBIT = 4;
    /** Volute douce qui grossit. */
    public static final int PUFF = 5;

    private static final double[] X = new double[MAX];
    private static final double[] Y = new double[MAX];
    private static final double[] Z = new double[MAX];
    private static final double[] PX = new double[MAX];
    private static final double[] PY = new double[MAX];
    private static final double[] PZ = new double[MAX];
    private static final float[] VX = new float[MAX];
    private static final float[] VY = new float[MAX];
    private static final float[] VZ = new float[MAX];
    private static final float[] AGE = new float[MAX];
    private static final float[] LIFE = new float[MAX];
    private static final float[] SIZE = new float[MAX];
    private static final float[] DRAG = new float[MAX];
    private static final float[] GRAVITY = new float[MAX];
    private static final double[] FLOOR = new double[MAX];
    private static final int[] COLOR = new int[MAX];
    private static final byte[] KIND = new byte[MAX];
    private static final boolean[] ALIVE = new boolean[MAX];

    private static int alive;
    private static int next;

    private FxParticles() {}

    public static int count() {
        return alive;
    }

    /**
     * Lance une particule. {@code floor} : hauteur du sol où elle rebondit ({@link Double#NaN} : aucun).
     * Vitesses en blocs par tick, durée en ticks.
     */
    public static void spawn(int kind, double x, double y, double z, float vx, float vy, float vz, float life,
                             float size, int argb, float drag, float gravity, double floor) {
        int i = next;
        next = (next + 1) % MAX;
        if (!ALIVE[i]) {
            alive++;
        }
        ALIVE[i] = true;
        KIND[i] = (byte) kind;
        X[i] = PX[i] = x;
        Y[i] = PY[i] = y;
        Z[i] = PZ[i] = z;
        VX[i] = vx;
        VY[i] = vy;
        VZ[i] = vz;
        AGE[i] = 0;
        LIFE[i] = Math.max(1, life);
        SIZE[i] = size;
        COLOR[i] = argb;
        DRAG[i] = drag;
        GRAVITY[i] = gravity;
        FLOOR[i] = floor;
    }

    static void clear() {
        for (int i = 0; i < MAX; i++) {
            ALIVE[i] = false;
        }
        alive = 0;
        next = 0;
    }

    /** Retire seulement les particules sous la hauteur {@code y} (réserve de l'aperçu de l'Atelier). */
    static void clearBelow(double y) {
        for (int i = 0; i < MAX; i++) {
            if (ALIVE[i] && Y[i] < y) {
                ALIVE[i] = false;
                alive--;
            }
        }
    }

    /** Un tick de simulation, {@code dt} &lt; 1 pendant un ralenti. */
    static void tick(float dt) {
        if (alive == 0) {
            return;
        }
        float drag;
        for (int i = 0; i < MAX; i++) {
            if (!ALIVE[i]) {
                continue;
            }
            AGE[i] += dt;
            if (AGE[i] >= LIFE[i]) {
                ALIVE[i] = false;
                alive--;
                continue;
            }
            PX[i] = X[i];
            PY[i] = Y[i];
            PZ[i] = Z[i];
            X[i] += VX[i] * dt;
            Y[i] += VY[i] * dt;
            Z[i] += VZ[i] * dt;
            drag = dt >= 1 ? DRAG[i] : (float) Math.pow(DRAG[i], dt);
            VX[i] *= drag;
            VY[i] = VY[i] * drag - GRAVITY[i] * dt;
            VZ[i] *= drag;
            if (!Double.isNaN(FLOOR[i]) && Y[i] < FLOOR[i]) {
                Y[i] = FLOOR[i];
                VY[i] = -VY[i] * 0.35f;
                VX[i] *= 0.6f;
                VZ[i] *= 0.6f;
            }
        }
    }

    static void render(FxDraw draw, float partial, float timeScale) {
        if (alive == 0) {
            return;
        }
        float p = partial;
        float ap = partial * timeScale;
        for (int i = 0; i < MAX; i++) {
            if (!ALIVE[i]) {
                continue;
            }
            double x = PX[i] + (X[i] - PX[i]) * p;
            double y = PY[i] + (Y[i] - PY[i]) * p;
            double z = PZ[i] + (Z[i] - PZ[i]) * p;
            float t = FxCurves.clamp((AGE[i] + ap) / LIFE[i]);
            float fade = 1 - t * t;
            int color = COLOR[i];
            float size = SIZE[i];
            switch (KIND[i]) {
                case SPARK -> {
                    float stretch = 2.2f;
                    double tx = x - VX[i] * stretch;
                    double ty = y - VY[i] * stretch;
                    double tz = z - VZ[i] * stretch;
                    draw.streak(x, y, z, tx, ty, tz, size, FxColors.withAlpha(color, fade), 1 - t);
                }
                case EMBER -> {
                    float flicker = 0.75f + 0.25f * (float) Math.sin((AGE[i] + ap) * 1.7f + i);
                    draw.sprite(x, y, z, size * (0.6f + 0.4f * fade), 0, FxAtlas.DOT,
                            FxColors.withAlpha(color, fade * flicker), 0.5f);
                }
                case SHARD -> draw.sprite(x, y, z, size * (0.4f + 0.6f * fade), (AGE[i] + ap) * 0.35f + i,
                        FxAtlas.SHARD, FxColors.withAlpha(color, fade), 0.6f);
                case GLYPH -> draw.glyph(x, y, z, size, i & 3, FxColors.withAlpha(color,
                        fade * FxCurves.smoothstep(0, 0.15f, t)));
                case HEXBIT -> draw.sprite(x, y, z, size, (AGE[i] + ap) * 0.2f + i, FxAtlas.HEX,
                        FxColors.withAlpha(color, fade), 0.3f);
                default -> draw.sprite(x, y, z, size * (0.5f + t), i, FxAtlas.SMOKE,
                        FxColors.withAlpha(color, fade * 0.5f), 0);
            }
        }
    }
}
