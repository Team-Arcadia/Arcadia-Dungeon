package com.arcadia.dungeon.client.atelier;

import net.minecraft.client.gui.Font;
import net.minecraft.client.resources.language.I18n;

import static com.arcadia.dungeon.client.atelier.AtelierNewScreen.BAR;
import static com.arcadia.dungeon.client.atelier.AtelierNewScreen.FIELD_W;
import static com.arcadia.dungeon.client.atelier.AtelierNewScreen.H;
import static com.arcadia.dungeon.client.atelier.AtelierNewScreen.K;
import static com.arcadia.dungeon.client.atelier.AtelierNewScreen.PAD;
import static com.arcadia.dungeon.client.atelier.AtelierNewScreen.ROW;
import static com.arcadia.dungeon.client.atelier.AtelierNewScreen.STARTS;
import static com.arcadia.dungeon.client.atelier.AtelierNewScreen.W;

/**
 * Géométrie de l'assistant « Nouveau modèle » ({@link AtelierNewScreen}) : place du panneau, de la liste des
 * points de départ et de chaque contrôle, selon la taille de l'écran.
 */
final class AtelierNewLayout {

    private AtelierNewLayout() {}

    static int left(int width) {
        return (width - Math.min(W, width - 8)) / 2;
    }

    static int top(int height) {
        return Math.max(2, (height - H) / 2);
    }

    static int panelW(int width) {
        return Math.min(W, width - 8);
    }

    static int listX(int width) {
        return left(width) + PAD + FIELD_W + 14;
    }

    static int listW(int width) {
        return left(width) + panelW(width) - PAD - listX(width);
    }

    static int listY(int height) {
        return top(height) + BAR + PAD + 11;
    }

    /** Rectangle {x, y, l, h} d'un contrôle : {@code id}, {@code name}, {@code size.N}, {@code start.<nom>}, … */
    static int[] rect(Font font, int width, int height, String what) {
        int x = left(width) + PAD;
        int y = top(height) + BAR + PAD;
        if (what.startsWith("size.")) {
            int index = Integer.parseInt(what.substring(5));
            int w = (FIELD_W - 5 * 2) / 6;
            return new int[] {x + index * (w + 2), y + 90, w, AtelierTheme.CONTROL_H};
        }
        if (what.startsWith("start.")) {
            int index = STARTS.indexOf(what.substring(6));
            return new int[] {listX(width), listY(height) + index * ROW, listW(width), ROW};
        }
        int bottom = top(height) + H - PAD - AtelierTheme.CONTROL_H;
        int createW = Math.max(60, font.width(I18n.get(K + "create")) + 20);
        int cancelW = Math.max(50, font.width(I18n.get(K + "cancel")) + 16);
        return switch (what) {
            case "id" -> new int[] {x, y + 11, FIELD_W, AtelierTheme.CONTROL_H};
            case "name" -> new int[] {x, y + 53, FIELD_W, AtelierTheme.CONTROL_H};
            case "fill" -> new int[] {x, y + 118, FIELD_W, ROW};
            case "source.prev" -> new int[] {listX(width), listY(height) + STARTS.size() * ROW + 16, 16, AtelierTheme.CONTROL_H};
            case "source.next" -> new int[] {listX(width) + listW(width) - 16, listY(height) + STARTS.size() * ROW + 16, 16,
                    AtelierTheme.CONTROL_H};
            case "create" -> new int[] {left(width) + panelW(width) - PAD - createW, bottom, createW, AtelierTheme.CONTROL_H};
            case "cancel" -> new int[] {left(width) + panelW(width) - PAD - createW - 6 - cancelW, bottom, cancelW,
                    AtelierTheme.CONTROL_H};
            case "close" -> new int[] {left(width) + panelW(width) - 20, top(height) + 2, 16, 16};
            default -> new int[] {0, 0, 0, 0};
        };
    }
}
