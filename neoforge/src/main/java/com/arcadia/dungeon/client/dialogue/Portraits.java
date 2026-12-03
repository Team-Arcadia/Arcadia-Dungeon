package com.arcadia.dungeon.client.dialogue;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.core.dialogue.Expression;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/**
 * Portraits des dialogues ({@code textures/gui/portrait/<personnage>.png}, tools/models/generate_portraits.py) :
 * planche de 4 expressions x 3 cases (repos, yeux fermés, bouche ouverte). Animation en code : clignement des yeux à
 * intervalles irréguliers, bouche qui bat pendant la parole, respiration et léger balancement. Couleur et voix de
 * chaque personnage ; un personnage sans planche est dessiné en emblème.
 */
public final class Portraits {

    /** Côté d'une case de la planche, en pixels de texture. */
    public static final int SIZE = 64;
    private static final int SHEET_W = SIZE * 3;
    private static final int SHEET_H = SIZE * 4;
    private static final Map<String, Boolean> PRESENT = new HashMap<>();
    private static final Map<String, ResourceLocation> TEXTURES = new HashMap<>();

    private Portraits() {}

    /** Couleur du personnage : fond du portrait, lueurs du cadre. */
    public static int color(String speaker) {
        return switch (speaker) {
            case "dungeon_master" -> 0xFFF2B544;
            case "class_master" -> 0xFF7FD8C8;
            case "merchant" -> 0xFFE3A25E;
            case "regent" -> 0xFFFF7A44;
            case "champion", "captain" -> 0xFFFFB04A;
            default -> Theme.COPPER;
        };
    }

    private static ResourceLocation texture(String speaker) {
        return TEXTURES.computeIfAbsent(speaker, s -> ArcadiaDungeon.id("textures/gui/portrait/" + s + ".png"));
    }

    /** Vrai si le personnage a sa planche de portrait (sinon : emblème) ; auto-test. */
    public static boolean has(String speaker) {
        return present(speaker);
    }

    private static boolean present(String speaker) {
        return PRESENT.computeIfAbsent(speaker, s -> !s.isEmpty() && s.matches("[a-z0-9_]+")
                && Minecraft.getInstance().getResourceManager().getResource(texture(s)).isPresent());
    }

    /** Yeux fermés à cet instant (clignement de 130 ms, toutes les 2,5 à 5,5 s, décalé par personnage). */
    static boolean blinking(String speaker, long ms) {
        long seed = speaker.hashCode() * 0x9E3779B97F4A7C15L;
        long t = ms + (seed & 0xFFF);
        long period = 2500 + Math.floorMod(seed >>> 20, 3000);
        long phase = t % period;
        // double clignement de temps en temps
        return phase < 130 || (((t / period) % 4 == 0) && phase > 260 && phase < 380);
    }

    /**
     * Dessine le portrait dans un carré de {@code size} pixels à (x, y), découpé au carré : respiration, balancement,
     * clignement, bouche ouverte si {@code talking} (battement de 90 ms).
     */
    static void draw(GuiGraphics g, String speaker, Expression expression, boolean talking, int x, int y, int size,
                     long ms, float alpha) {
        int color = color(speaker);
        g.fillGradient(x, y, x + size, y + size, Theme.alpha(Theme.mix(color, 0xFF0B1019, 0.78f), alpha),
                Theme.alpha(Theme.mix(color, 0xFF0B1019, 0.45f), alpha));
        // halo derrière la tête
        int halo = size / 2;
        g.fillGradient(x + size / 2 - halo / 2, y + size / 6, x + size / 2 + halo / 2, y + size * 5 / 6,
                Theme.alpha(color, 0.0f), Theme.alpha(color, 0.18f * alpha));
        // rouage qui tourne lentement derrière la tête
        float cx = x + size / 2f;
        float cy = y + size * 0.42f;
        float r = size * 0.40f;
        float turn = (ms % 24000L) / 24000f * (float) (Math.PI * 2);
        Draw.arc(g, cx, cy, r * 0.86f, r * 0.92f, 0, (float) (Math.PI * 2), Theme.alpha(color, 0.16f * alpha));
        for (int i = 0; i < 12; i++) {
            float start = turn + i * (float) (Math.PI / 6);
            Draw.arc(g, cx, cy, r * 0.92f, r, start, 0.16f, Theme.alpha(color, 0.16f * alpha));
        }
        Draw.arc(g, cx, cy, r * 0.30f, r * 0.34f, 0, (float) (Math.PI * 2), Theme.alpha(color, 0.10f * alpha));
        g.flush();
        if (!present(speaker)) {
            int scale = Math.max(1, (size - 8) / Draw.EMBLEM);
            int e = Draw.EMBLEM * scale;
            Draw.emblem(g, null, x + (size - e) / 2, y + (size - e) / 2, scale, Theme.alpha(color, alpha));
            return;
        }
        int frame = blinking(speaker, ms) ? 1 : talking && (ms / 90) % 2 == 0 ? 2 : 0;
        float breath = (float) Math.sin(ms / 900.0);
        float sway = (float) Math.sin(ms / 1700.0);
        g.enableScissor(x, y, x + size, y + size);
        g.pose().pushPose();
        g.pose().translate(x + size / 2f + sway * size / 128f, y + size + 1, 0);
        g.pose().scale(1, 1 + breath * 0.012f, 1);
        g.pose().translate(-size / 2f, -size + breath * size / 160f, 0);
        if (alpha < 1) {
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            g.setColor(1, 1, 1, alpha);
        }
        g.blit(texture(speaker), 0, 0, size, size, frame * SIZE, expression.ordinal() * SIZE, SIZE, SIZE, SHEET_W,
                SHEET_H);
        g.setColor(1, 1, 1, 1);
        g.pose().popPose();
        g.disableScissor();
    }
}
