package com.arcadia.dungeon.client.chest;

import com.arcadia.dungeon.client.gear.GearText;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.net.ChestLootState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Un objet de l'écran de butin : entrée du serveur, textes construits une fois, heures d'apparition et de départ. */
final class LootSlot {

    ChestLootState.Entry entry;
    final int tier;
    final int color;
    final Component name;
    final List<Component> lines;
    long revealAt;
    boolean revealed;
    /** Heure (ms) où l'objet a été pris, -1 s'il est encore au coffre. */
    long goneAt = -1;

    private LootSlot(ChestLootState.Entry entry, Component name, List<Component> lines, long revealAt) {
        this.entry = entry;
        this.tier = entry.gear() ? entry.piece().rarity().ordinal() : 0;
        this.color = entry.gear() ? GearText.color(entry.piece()) : Theme.COPPER;
        this.name = name;
        this.lines = lines;
        this.revealAt = revealAt;
    }

    static LootSlot of(ChestLootState.Entry entry, long revealAt) {
        if (entry.gear()) {
            return new LootSlot(entry, GearText.name(entry.piece()), List.of(), revealAt);
        }
        return new LootSlot(entry, entry.stack().getHoverName(),
                Screen.getTooltipFromItem(Minecraft.getInstance(), entry.stack()), revealAt);
    }

    /** Objets encore au coffre. */
    static int live(List<LootSlot> slots) {
        int n = 0;
        for (LootSlot slot : slots) {
            if (slot.goneAt < 0) {
                n++;
            }
        }
        return n;
    }

    /** Prochain objet présent depuis {@code from} dans ce sens (puis dans l'autre), -1 s'il n'y en a plus. */
    static int next(List<LootSlot> slots, int from, int dir) {
        for (int i = from + dir; i >= 0 && i < slots.size(); i += dir) {
            if (slots.get(i).goneAt < 0) {
                return i;
            }
        }
        for (int i = Math.max(0, Math.min(from, slots.size() - 1)); i >= 0 && i < slots.size(); i += dir) {
            if (slots.get(i).goneAt < 0) {
                return i;
            }
        }
        return -1;
    }
}
