package com.arcadia.dungeon.client.mist;

import com.arcadia.dungeon.client.fx.mesh.FxSolids;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Grande porte du sceptre clé, en vrai volume (géométrie pleine, {@link FxSolids}) : seuil à deux marches,
 * montants sur plinthes, chapiteaux, arc en plein cintre de voussoirs (même forme que la tête du sceptre et que la
 * porte de lumière de la salle), clé de voûte frappée d'un engrenage, moulures de laiton. Deux vantaux découpés à la
 * forme de l'arc (bord supérieur qui suit le cintre, aucun jour fermé), épais, à panneaux en relief, gonds et
 * pentures de laiton, engrenage et constellation gravés légèrement lumineux, liseré lumineux sur les arêtes ;
 * matière bleu nuit texturée en dégradé, jamais un aplat noir. Les vantaux pivotent sur leurs gonds (accélération
 * douce, léger rebond en fin de course) vers le lanceur ; derrière eux, un fond de brume opaque découpé à la forme
 * de l'arc (jamais le décor à travers l'ouverture, sous aucun angle), vivant (bandes qui dérivent, lueur qui pulse,
 * plus clair au centre, plus sombre vers l'arc), avec un dos ; la porte sort du sol et y rentre. Repère : origine au
 * centre du seuil au sol, x en travers, z vers l'au-delà. Environ 2,7 fois la taille du joueur. Rien d'alloué.
 */
public final class KeyDoor {

    /** Demi-largeur de l'ouverture, hauteur des naissances au-dessus du seuil, hauteur du seuil (blocs). */
    static final float H = KeyGestureFx.DOOR_HALF;
    static final float S = KeyGestureFx.DOOR_SPRING;
    static final float STEP = KeyGestureFx.DOOR_STEP;
    /** Ouverture complète des vantaux (degrés). */
    private static final float SWING = 100;
    private static final float T = 0.16f;
    private static final int STRIPS = 12;
    private static final int VOUSSOIRS = 13;

    private static final ResourceLocation STONE = ResourceLocation.withDefaultNamespace("block/polished_deepslate");
    private static final ResourceLocation TILES = ResourceLocation.withDefaultNamespace("block/deepslate_tiles");
    private static final ResourceLocation LEAF = ResourceLocation.withDefaultNamespace("block/polished_blackstone");
    private static final int STONE_TINT = 0xFFD2D6E2;
    private static final int TILE_TINT = 0xFFBCC2D4;
    private static final int BRASS = 0xFFF2D290;
    private static final int COPPER = 0xFFF0C0A0;
    /** Bronze des panneaux des vantaux (cuivre assombri). */
    private static final int BRONZE = 0xFFB89870;
    /** Gravures lumineuses (bleu pâle). */
    private static final int ENGRAVE = 0xFFA8D4FF;
    /** Dégradé des vantaux : bas, haut (bleu nuit texturé). */
    private static final int LEAF_LOW = 0xFF5A6CA8;
    private static final int LEAF_HIGH = 0xFF8CA0E0;
    private static final float[] BANDS = {0, 1.2f, 2.4f, 3.4f, 9};
    /** Étoiles de la constellation du panneau haut (fractions du panneau) et traits qui les relient. */
    private static final float[] STARS = {0.2f, 0.15f, 0.48f, 0.38f, 0.75f, 0.25f, 0.6f, 0.78f, 0.3f, 0.9f};
    private static final int[] LINKS = {0, 1, 1, 2, 1, 3, 3, 4};

    /** Fond de brume : centre, bords de l'arc ; texture de bloc teintée (grain doux). */
    private static final ResourceLocation MIST = ResourceLocation.withDefaultNamespace("block/white_concrete_powder");
    private static final int MIST_CENTER = 0xFF4A62A8;
    private static final int MIST_EDGE = 0xFF0E1434;
    /** Profondeur du fond de brume (vers l'au-delà) : derrière les vantaux, dans l'épaisseur de l'encadrement. */
    static final float BACK = 0.36f;
    /** Brume plein écran quand la caméra traverse le fond (0 à 1), lue puis remise à zéro par l'écran. */
    static float fog;

    private static boolean test;
    private static double testX;
    private static double testY;
    private static double testZ;
    private static float testYaw;
    private static float testOpen;

    private KeyDoor() {}

    // ---------------------------------------------------------------- porte d'essai (auto-test)

    /** Porte d'essai posée au point donné (centre du seuil), tournée vers {@code yawRad}, ouverte de 0 à 1. */
    public static void test(double x, double y, double z, float yawRad, float open) {
        test = true;
        testX = x;
        testY = y;
        testZ = z;
        testYaw = yawRad;
        testOpen = open;
    }

    public static void testOff() {
        test = false;
    }

    static boolean testing() {
        return test;
    }

    static double testX() {
        return testX;
    }

    static double testY() {
        return testY;
    }

    static double testZ() {
        return testZ;
    }

    static float testYaw() {
        return testYaw;
    }

    static float testOpen() {
        return testOpen;
    }

    // ---------------------------------------------------------------- mouvement

    /** Angle des vantaux (degrés) pour une ouverture de 0 à 1 : accélération douce, léger rebond en fin de course. */
    static float swing(float open) {
        float t = Mth.clamp(open, 0, 1);
        float e = t * t * (3 - 2 * t);
        float bump = t > 0.72f ? 0.06f * Mth.sin(Mth.PI * (t - 0.72f) / 0.28f) : 0;
        return SWING * (e + bump);
    }

    // ---------------------------------------------------------------- dessin

    /**
     * Porte au seuil {@code (x, y, z)}, avant (vers l'au-delà) {@code (fx, fz)} ; {@code shown} 0 à 1 : sortie du sol,
     * {@code open} 0 à 1 : vantaux.
     */
    static void render(FxSolids s, double x, double y, double z, float fx, float fz, float shown, float open) {
        if (shown <= 0.01f) {
            return;
        }
        s.lightAt(x, y + 1, z);
        int lit = s.light();
        float e = 1 - (1 - shown) * (1 - shown) * (1 - shown);
        float sink = (1 - e) * (S + H + 1.2f);
        s.push(x, y - sink, z);
        s.yaw((float) Math.toDegrees(Math.atan2(fx, fz)));
        frame(s, lit);
        backdrop(s);
        float deg = swing(open);
        for (int side = -1; side <= 1; side += 2) {
            s.pushLocal(side * H, STEP, 0);
            s.yaw(-side * deg);
            leaf(s, side, lit, open);
            s.pop();
        }
        s.pop();
    }

    /** Seuil, montants, chapiteaux, voussoirs, clé de voûte, moulures. */
    private static void frame(FxSolids s, int lit) {
        s.box(0, 0.075f, 0, 2 * H + 2.6f, 0.15f, 2.4f, STONE, STONE_TINT, lit);
        s.box(0, 0.225f, 0, 2 * H + 1.8f, 0.15f, 1.6f, TILES, TILE_TINT, lit);
        for (int z = -1; z <= 1; z += 2) {
            s.box(0, 0.15f, z * 1.2f, 2 * H + 2.6f, 0.05f, 0.05f, FxSolids.BRASS, BRASS, lit);
            s.box(0, 0.3f, z * 0.8f, 2 * H + 1.8f, 0.05f, 0.05f, FxSolids.BRASS, BRASS, lit);
        }
        float y0 = STEP;
        for (int side = -1; side <= 1; side += 2) {
            float jx = side * (H + 0.27f);
            s.box(jx, y0 + 0.22f, 0, 0.9f, 0.44f, 1.24f, STONE, STONE_TINT, lit);
            s.box(jx, y0 + S / 2, 0, 0.54f, S, 1.0f, TILES, TILE_TINT, lit);
            s.box(side * (H + 0.62f), y0 + S / 2, 0, 0.18f, S - 0.2f, 0.7f, STONE, STONE_TINT, lit);
            s.box(jx, y0 + S - 0.16f, 0, 0.92f, 0.32f, 1.2f, FxSolids.COPPER, COPPER, lit);
            s.box(jx, y0 + S - 0.36f, 0, 0.7f, 0.08f, 1.1f, FxSolids.BRASS, BRASS, lit);
            for (int z = -1; z <= 1; z += 2) {
                s.box(jx, y0 + S / 2, z * 0.515f, 0.1f, S - 0.6f, 0.04f, FxSolids.BRASS, BRASS, lit);
                s.box(side * (H + 0.015f), y0 + S / 2, z * 0.33f, 0.05f, S, 0.06f, FxSolids.BRASS, BRASS, lit);
            }
        }
        s.pushLocal(0, y0 + S, 0);
        float step = 180f / VOUSSOIRS;
        float chord = 2 * (H + 0.27f) * Mth.sin(step / 2 * Mth.DEG_TO_RAD) * 1.04f;
        for (int k = 0; k < VOUSSOIRS; k++) {
            float a = step * (k + 0.5f);
            s.pushLocal(0, 0, 0);
            s.roll(a - 90);
            boolean key = k == VOUSSOIRS / 2;
            if (key) {
                s.box(0, H + 0.34f, 0, chord * 1.25f, 0.8f, 1.24f, FxSolids.COPPER, COPPER, lit);
                s.box(0, H + 0.86f, 0, chord * 0.7f, 0.24f, 0.8f, FxSolids.BRASS, BRASS, lit);
                for (int z = -1; z <= 1; z += 2) {
                    s.pushLocal(0, H + 0.36f, z * 0.63f);
                    s.gear(0.2f, 0.04f, 10, 0, FxSolids.BRASS, BRASS, s.glow());
                    s.pop();
                }
            } else {
                s.box(0, H + 0.27f, 0, chord, 0.54f, 1.0f, k % 2 == 0 ? STONE : TILES, k % 2 == 0 ? STONE_TINT
                        : TILE_TINT, lit);
                // Archivolte : second arc en retrait, plus large.
                s.box(0, H + 0.68f, 0, chord * 1.3f, 0.26f, 0.7f, STONE, STONE_TINT, lit);
            }
            // Moulures de laiton : intrados et extrados, sur les deux faces.
            float inner = 2 * (H + 0.02f) * Mth.sin(step / 2 * Mth.DEG_TO_RAD) * 1.06f;
            float outer = 2 * (H + 0.56f) * Mth.sin(step / 2 * Mth.DEG_TO_RAD) * 1.06f;
            for (int z = -1; z <= 1; z += 2) {
                s.box(0, H + 0.015f, z * 0.33f, inner, 0.05f, 0.06f, FxSolids.BRASS, BRASS, lit);
                if (!key) {
                    s.box(0, H + 0.56f, z * 0.515f, outer, 0.08f, 0.04f, FxSolids.BRASS, BRASS, lit);
                }
            }
            s.pop();
        }
        s.pop();
    }

    /**
     * Fond de brume opaque à la forme exacte de l'ouverture (bandes verticales qui montent jusqu'au cintre, le
     * dépassement se cache dans les voussoirs), en pleine lumière : dégradé du centre clair vers l'arc sombre, bandes
     * de brume qui dérivent et lueur centrale qui pulse. Deux faces (vu de dos aussi).
     */
    private static void backdrop(FxSolids s) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        float time = mc.level == null ? 0 : mc.level.getGameTime() + mc.getTimer().getGameTimeDeltaPartialTick(false);
        int n = 2 * STRIPS;
        float w = 2 * H / n;
        float pulse = 0.5f + 0.5f * Mth.sin(time * 0.07f);
        for (int i = 0; i < n; i++) {
            float x = -H + (i + 0.5f) * w;
            float inner = Math.min(Math.abs(x - w / 2), Math.abs(x + w / 2));
            float topY = top(Math.abs(x) < w / 2 ? 0 : inner);
            for (int b = 0; b < 8; b++) {
                float lo = topY * b / 8;
                float hi = topY * (b + 1) / 8;
                float cy = (lo + hi) / 2;
                // Distance au centre de l'ouverture (0 au centre, 1 contre l'arc), brume qui dérive.
                float r = Mth.clamp(Mth.sqrt(x * x + (cy - S * 0.62f) * (cy - S * 0.62f) * 0.35f) / H, 0, 1);
                float drift = 0.5f + 0.5f * Mth.sin(time * 0.05f + x * 2.1f - cy * 1.3f)
                        * Mth.sin(time * 0.031f - x * 1.2f + cy * 0.7f);
                float k = (1 - r) * (0.55f + 0.25f * drift + 0.2f * pulse);
                int tint = 0xFF000000 | ScepterGlow.mix(MIST_EDGE, MIST_CENTER, k);
                s.box(x, STEP + cy, BACK, w + 0.004f, hi - lo + 0.004f, 0.05f, MIST, tint, s.glow());
            }
        }
    }

    /** Haut du vantail à la distance {@code d} du centre : le cintre. */
    private static float top(float d) {
        return S + Mth.sqrt(Math.max(0, H * H - d * d));
    }

    /**
     * Vantail du côté {@code side} dans le repère de son gond : il s'étend de x = 0 (gond) à x = -side * H (centre),
     * épousant le cintre ; le haut des bandes prend le point le plus haut de chaque bande (le dépassement se cache
     * dans les voussoirs, aucun jour).
     */
    private static void leaf(FxSolids s, int side, int lit, float open) {
        float w = H / STRIPS;
        for (int i = 0; i < STRIPS; i++) {
            float topY = top(i * w);
            float cx = -side * (H - (i + 0.5f) * w);
            for (int b = 0; b + 1 < BANDS.length && BANDS[b] < topY; b++) {
                float lo = BANDS[b];
                float hi = Math.min(topY, BANDS[b + 1]);
                int tint = 0xFF000000 | ScepterGlow.mix(LEAF_LOW, LEAF_HIGH, (lo + hi) / 2 / (S + H));
                s.box(cx, (lo + hi) / 2, 0, w + 0.004f, hi - lo, T, LEAF, tint, lit);
            }
        }
        float mid = -side * H / 2;
        int glow = s.glow();
        int line = 0xFF000000 | ScepterGlow.mix(MistCinematic.tint().rim, 0xFFFFFF, 0.35f);
        for (int z = -1; z <= 1; z += 2) {
            float fz = z * (T / 2 + 0.025f);
            // Panneaux en relief : montants, traverses, cintre.
            s.box(-side * 0.1f, (S + 0.3f) / 2, fz, 0.18f, S + 0.3f, 0.05f, FxSolids.COPPER, BRONZE, lit);
            s.box(-side * (H - 0.1f), (S + H - 0.1f) / 2, fz, 0.18f, S + H - 0.1f, 0.05f, FxSolids.COPPER, BRONZE,
                    lit);
            s.box(mid, 0.12f, fz, H, 0.2f, 0.05f, FxSolids.COPPER, BRONZE, lit);
            s.box(mid, 1.55f, fz, H, 0.16f, 0.05f, FxSolids.COPPER, BRONZE, lit);
            s.box(mid, 3.0f, fz, H, 0.14f, 0.05f, FxSolids.COPPER, BRONZE, lit);
            arch(s, side, fz, H - 0.1f, 0.14f, FxSolids.COPPER, BRONZE, lit);
            arch(s, side, fz, H - 0.01f, 0.05f, FxSolids.BRASS, line, glow);
            // Pentures et gonds.
            for (int k = 0; k < 3; k++) {
                float hy = k == 0 ? 0.55f : k == 1 ? S * 0.5f + 0.2f : S - 0.2f;
                s.box(-side * 0.5f, hy, fz * 1.25f, 1.0f, 0.12f, 0.03f, FxSolids.BRASS, BRASS, lit);
                s.pushLocal(-side * 1.0f, hy, fz * 1.25f);
                s.roll(45);
                s.box(0, 0, 0, 0.16f, 0.16f, 0.03f, FxSolids.BRASS, BRASS, lit);
                s.pop();
            }
            // Engrenage gravé (panneau bas) et constellation (panneau haut), légèrement lumineux.
            s.pushLocal(mid, 0.84f, fz * 1.1f);
            s.gear(0.38f, 0.025f, 12, open * 160 * side, FxSolids.IRON, ENGRAVE, glow);
            s.pop();
            constellation(s, side, fz * 1.1f, glow);
            // Anneau de tirage.
            s.box(-side * (H - 0.34f), 1.4f, fz * 1.6f, 0.06f, 0.3f, 0.06f, FxSolids.BRASS, BRASS, lit);
        }
        for (int k = 0; k < 3; k++) {
            float hy = k == 0 ? 0.55f : k == 1 ? S * 0.5f + 0.2f : S - 0.2f;
            s.box(0, hy, 0, 0.17f, 0.42f, 0.26f, FxSolids.BRASS, BRASS, lit);
        }
        // Liseré lumineux de l'arête centrale.
        s.box(-side * (H - 0.015f), top(0.02f) / 2, 0, 0.03f, top(0.02f), T + 0.02f, FxSolids.BRASS, line, glow);
    }

    /** Moulure qui suit le cintre du vantail au rayon {@code r} (huit segments). */
    private static void arch(FxSolids s, int side, float z, float r, float thick, ResourceLocation tex, int argb,
                             int light) {
        for (int k = 0; k < 8; k++) {
            float a0 = k * Mth.HALF_PI / 8;
            float a1 = (k + 1) * Mth.HALF_PI / 8;
            float x0 = side * r * Mth.cos(a0) - side * H;
            float y0 = S + r * Mth.sin(a0);
            float x1 = side * r * Mth.cos(a1) - side * H;
            float y1 = S + r * Mth.sin(a1);
            float len = Mth.sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0));
            s.pushLocal((x0 + x1) / 2, (y0 + y1) / 2, z);
            s.roll((float) Math.toDegrees(Math.atan2(y1 - y0, x1 - x0)));
            s.box(0, 0, 0, len * 1.08f, thick, 0.05f, tex, argb, light);
            s.pop();
        }
    }

    /** Constellation du panneau haut : étoiles et traits lumineux. */
    private static void constellation(FxSolids s, int side, float z, int glow) {
        float x0 = -side * 0.25f;
        float x1 = -side * (H - 0.25f);
        float ya = 1.75f;
        float yb = 2.85f;
        for (int k = 0; k < LINKS.length; k += 2) {
            int a = LINKS[k] * 2;
            int b = LINKS[k + 1] * 2;
            float ax = Mth.lerp(STARS[a], x0, x1);
            float ay = Mth.lerp(STARS[a + 1], ya, yb);
            float bx = Mth.lerp(STARS[b], x0, x1);
            float by = Mth.lerp(STARS[b + 1], ya, yb);
            float len = Mth.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay));
            s.pushLocal((ax + bx) / 2, (ay + by) / 2, z);
            s.roll((float) Math.toDegrees(Math.atan2(by - ay, bx - ax)));
            s.box(0, 0, 0, len, 0.025f, 0.02f, FxSolids.IRON, ENGRAVE, glow);
            s.pop();
        }
        for (int k = 0; k < STARS.length; k += 2) {
            s.pushLocal(Mth.lerp(STARS[k], x0, x1), Mth.lerp(STARS[k + 1], ya, yb), z);
            s.roll(45);
            s.box(0, 0, 0, 0.09f, 0.09f, 0.03f, FxSolids.IRON, 0xFFF0F8FF, glow);
            s.pop();
        }
    }
}
