package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * Icônes de l'Atelier : une planche blanche sur transparent, dessinée par {@code tools/atelier/generate_icons.py}
 * (contour d'une seule épaisseur, grille de 16 unités), teintée au rendu. Les constantes suivent l'ordre du script.
 */
final class AtelierIcons {

    static final ResourceLocation ATLAS = ResourceLocation.fromNamespaceAndPath(ArcadiaDungeon.MOD_ID,
            "textures/gui/atelier/icons.png");

    static final int MOVE = 0, RESIZE = 1, ROTATE = 2, PIVOT = 3, IK = 4, PENCIL = 5, ERASER = 6, FILL = 7,
            PIPETTE = 8, LINE = 9, RECT = 10, EYE = 11, EYE_OFF = 12, GLOW = 13, LOCK = 14, LOCK_OPEN = 15,
            FOLDER = 16, CUBE = 17, PLAY = 18, PAUSE = 19, MIRROR = 20, KEY = 21, PERSON = 22, IMAGE = 23, GRID = 24,
            PLUS = 25, CLOSE = 26, CHEVRON_DOWN = 27, CHEVRON_RIGHT = 28, SEARCH = 29, MORE = 30, UNDO = 31,
            REDO = 32, FIRST = 33, LAST = 34, STOP = 35, LOOP = 36, CURVES = 37, MAGNET = 38, GLOBE = 39, LOCAL = 40,
            PUBLISH = 41, HISTORY = 42, KEYBOARD = 43, COMMAND = 44, BONE = 45, TRASH = 46, COPY = 47, HOME = 48,
            FRAME = 49, SCALE = 50, CHECK = 51, WARNING = 52, INFO = 53, CLIP = 54, TEXTURE = 55, CAMERA = 56,
            ONION = 57, IMPORT = 58, MINUS = 59, CHEVRON_LEFT = 60, CHEVRON_UP = 61, BEZIER = 62, TARGET = 63,
            BRUSH = 64, GRADIENT = 65, ELLIPSE = 66, STAMP = 67, SELECT_RECT = 68, SELECT_ELLIPSE = 69, LASSO = 70,
            WAND = 71, FLIP_V = 72, UNWRAP = 73, MERGE_DOWN = 74, BLEND = 75, OPACITY_DOWN = 76, OPACITY_UP = 77,
            ALPHA_LOCK = 78, SPARKLE = 79, RING = 80, RING_DASH = 81, RUNES = 82, POLYGON = 83, STAR = 84,
            GLYPHS = 85, MOTIF = 86, WAVE = 87, BEAM = 88, SPHERE = 89, COLUMN = 90, ARC = 91, LIGHTNING = 92,
            PARTICLES = 93, LIGHT = 94, SHAKE = 95, FLASH = 96, SOUND = 97, SPEED = 98, TRY = 99;

    private static final int CELL = 32, SHEET_W = 512, SHEET_H = 256, COLS = 16;

    private AtelierIcons() {}

    /** Dessine l'icône dans un carré de {@code size} pixels d'interface, teintée de {@code argb}. */
    static void draw(GuiGraphics g, int icon, int x, int y, int size, int argb) {
        if (icon < 0) {
            return;
        }
        RenderSystem.enableBlend();
        g.setColor((argb >> 16 & 0xFF) / 255f, (argb >> 8 & 0xFF) / 255f, (argb & 0xFF) / 255f, (argb >>> 24) / 255f);
        g.blit(ATLAS, x, y, size, size, icon % COLS * CELL, icon / COLS * CELL, CELL, CELL, SHEET_W, SHEET_H);
        g.setColor(1, 1, 1, 1);
    }
}
