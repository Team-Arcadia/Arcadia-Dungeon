package com.arcadia.dungeon.client.chest;

import com.arcadia.dungeon.client.ui.Anim;
import com.arcadia.dungeon.client.ui.UiSounds;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Rouages et expérience gagnés à l'ouverture, qui défilent de 0 à leur valeur une fois tous les objets apparus (tic à
 * chaque pas, tintement à la fin). Textes refaits seulement quand le nombre change. Client seulement.
 */
final class LootCounters {

    private static final int DURATION = 1100;

    private final Component coinsLabel = Component.translatable("arcadia_dungeon.chest.coins");
    private final Component xpLabel = Component.translatable("arcadia_dungeon.chest.xp");
    private long startAt = -1;
    private int shownCoins = -1;
    private int shownXp = -1;
    private String coinsText = "";
    private String xpText = "";

    /** Départ du défilement (une seule fois). */
    void start(long at) {
        if (startAt < 0) {
            startAt = at;
        }
    }

    void render(GuiGraphics g, Font font, int coinsTotal, int xpTotal, int x, int y, long now) {
        if (startAt < 0 || now < startAt) {
            return;
        }
        float t = Anim.easeOut(Anim.clamp((now - startAt) / (float) DURATION));
        int coins = Math.round(coinsTotal * t);
        int xp = Math.round(xpTotal * t);
        if (coins != shownCoins) {
            if (shownCoins >= 0 && coins > shownCoins) {
                UiSounds.tick(1.4f + 0.4f * t);
            }
            shownCoins = coins;
            coinsText = "+" + coins;
            if (coins == coinsTotal && coins > 0) {
                ChestLootScreen.play(ModSounds.COINS.value(), 1.1f, 0.5f);
            }
        }
        if (xp != shownXp) {
            shownXp = xp;
            xpText = "+" + xp;
        }
        float a = Anim.clamp((now - startAt) / 200f);
        ChestLootDraw.counter(g, font, true, coinsText, coinsLabel, x, y, a);
        ChestLootDraw.counter(g, font, false, xpText, xpLabel, x + 110, y, a);
    }
}
