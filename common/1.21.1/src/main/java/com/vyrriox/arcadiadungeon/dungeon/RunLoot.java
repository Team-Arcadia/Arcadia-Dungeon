package com.vyrriox.arcadiadungeon.dungeon;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * What one player received during a run, its bosses included, once the chances are rolled.
 *
 * @author vyrriox
 */
public final class RunLoot {

    /** One stack for each kind of item. A count may be over what a slot holds. */
    private final List<ItemStack> items = new ArrayList<>();
    private int experience;

    void addExperience(int points) {
        experience += points;
    }

    void addItem(ItemStack stack) {
        if (stack.isEmpty()) return;
        ItemStack known = find(stack);
        if (known == null) items.add(stack.copy());
        else known.grow(stack.getCount());
    }

    /** Runs a command and takes note of the items it put in the inventory: its text does not name them. */
    void addWhatItGives(ServerPlayer player, Runnable command) {
        RunLoot before = carriedBy(player);
        command.run();
        for (ItemStack stack : carriedBy(player).items) {
            ItemStack had = before.find(stack);
            addItem(stack.copyWithCount(stack.getCount() - (had == null ? 0 : had.getCount())));
        }
    }

    private static RunLoot carriedBy(ServerPlayer player) {
        RunLoot carried = new RunLoot();
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            carried.addItem(player.getInventory().getItem(slot));
        }
        return carried;
    }

    private ItemStack find(ItemStack kind) {
        for (ItemStack stack : items) {
            if (ItemStack.isSameItemSameComponents(stack, kind)) return stack;
        }
        return null;
    }

    public List<ItemStack> items() {
        return Collections.unmodifiableList(items);
    }

    public int experience() {
        return experience;
    }
}
