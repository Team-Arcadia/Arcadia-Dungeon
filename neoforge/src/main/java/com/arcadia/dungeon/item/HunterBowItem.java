package com.arcadia.dungeon.item;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;

/**
 * Arc du Chasseur : même règle que le bâton du Mage (le serveur compte le maintien, vérifie partie, classe, énergie et
 * recharge), mais une flèche au relâchement et la pose d'arc vanilla pendant qu'on le tend ; le modèle se tend
 * avec la charge (propriétés {@code pull} et {@code pulling} du client).
 */
public class HunterBowItem extends StaffItem {

    public HunterBowItem(Properties properties, int color) {
        super(properties, color);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }
}
