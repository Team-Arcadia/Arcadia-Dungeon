package com.arcadia.dungeon.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Arme de base d'une classe : un objet simple dont le nom prend la couleur de la classe. */
public class ClassItem extends Item {

    private final int color;

    public ClassItem(Properties properties, int color) {
        super(properties);
        this.color = color;
    }

    public int color() {
        return color;
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(getDescriptionId(stack)).withColor(color);
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return false;
    }
}
