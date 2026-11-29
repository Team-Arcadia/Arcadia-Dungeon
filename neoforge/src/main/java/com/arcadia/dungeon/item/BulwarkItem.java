package com.arcadia.dungeon.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;

/**
 * Rempart du Gardien : bloque comme un bouclier vanilla (même action {@code shield_block}), mais avec
 * son propre modèle 3D, sans durabilité et sans bannière.
 */
public class BulwarkItem extends ShieldItem {

    private final int color;

    public BulwarkItem(Properties properties, int color) {
        super(properties);
        this.color = color;
    }

    @Override
    public String getDescriptionId(ItemStack stack) {
        // ShieldItem préfixe par la couleur de bannière : on garde la clé de l'objet.
        return getDescriptionId();
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(getDescriptionId(stack)).withColor(color);
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repair) {
        return false;
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return false;
    }
}
