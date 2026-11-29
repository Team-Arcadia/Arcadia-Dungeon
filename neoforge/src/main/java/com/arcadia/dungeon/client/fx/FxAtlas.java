package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * L'atlas des effets : grille 4x4 de cases de 256 px (1024 px), blanc + alpha, généré par
 * {@code tools/fx/generate_fx_atlas.py}. La couleur vient des sommets.
 */
public final class FxAtlas {

    public static final ResourceLocation TEXTURE = ArcadiaDungeon.id("textures/fx/atlas.png");
    public static final int HALO = 0;
    public static final int RING = 1;
    public static final int STAR = 2;
    public static final int RUNES = 3;
    public static final int SACRED = 4;
    public static final int GEAR = 5;
    public static final int STREAK = 6;
    public static final int FLARE = 7;
    public static final int SHARD = 8;
    /** Quatre runes en 2x2 : voir {@link #glyph}. */
    public static final int GLYPHS = 9;
    public static final int HEX = 10;
    public static final int CRACKS = 11;
    public static final int SMOKE = 12;
    public static final int SHOCK = 13;
    public static final int DOT = 14;
    public static final int RAYS = 15;
    /** Ancien nom gardé pour la lisibilité des effets. */
    public static final int SPARK = STAR;

    private static final int GRID = 4;
    private static final float TEXELS = 1024;
    /** Demi-texel de marge pour éviter les fuites entre cases au filtrage. */
    private static final float INSET = 0.5f / TEXELS;
    /** Instance de texture dont le filtre est réglé : une nouvelle (rechargement F3+T) est réglée à son tour. */
    private static AbstractTexture filtered;

    private FxAtlas() {}

    static float u0(int cell) {
        return (float) (cell % GRID) / GRID + INSET;
    }

    static float u1(int cell) {
        return (float) (cell % GRID + 1) / GRID - INSET;
    }

    static float v0(int cell) {
        return (float) (cell / GRID) / GRID + INSET;
    }

    static float v1(int cell) {
        return (float) (cell / GRID + 1) / GRID - INSET;
    }

    /** Coin d'une des quatre runes de la case {@link #GLYPHS} (0..3), en fraction de case. */
    static float glyphU(int glyph) {
        return (glyph & 1) * 0.5f;
    }

    static float glyphV(int glyph) {
        return (glyph >> 1 & 1) * 0.5f;
    }

    /**
     * Filtrage linéaire, sans mipmap : les dégradés restent doux une fois agrandis. Appelé avant chaque dessin ;
     * une simple comparaison tant que la texture ne change pas, réglage à nouveau après un rechargement.
     */
    static void ensureFilter() {
        AbstractTexture texture = Minecraft.getInstance().getTextureManager().getTexture(TEXTURE);
        if (texture != filtered) {
            texture.setFilter(true, false);
            filtered = texture;
        }
    }

    /** Charge la texture d'avance (entrée en donjon) pour éviter un à-coup au premier effet. */
    static void preload() {
        ensureFilter();
    }
}
