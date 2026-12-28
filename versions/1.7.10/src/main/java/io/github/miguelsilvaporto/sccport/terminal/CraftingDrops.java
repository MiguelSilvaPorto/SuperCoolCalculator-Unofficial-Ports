/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Grid drop behavior follows Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/CraftingTerminalBlockEntity.java:37-49.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.Collections;
import java.util.List;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

/** Drops crafting grid stacks into the world once, never in two places. */
public final class CraftingDrops {

    private CraftingDrops() {}

    /**
     * Puts a stack into the player's inventory and drops what does not fit. The game's own method
     * answers true as soon as one piece fitted, so the rest has to be looked at.
     */
    public static void giveOrDrop(EntityPlayer player, ItemStack stack) {
        ItemStack clean = CraftingGridState.normalize(stack);
        if (player == null || clean == null) {
            return;
        }
        ItemStack rest = CraftingGridState.normalize(
            StorageLogic
                .insert(Collections.singletonList(new PlayerMainInventory(player.inventory)), clean.copy(), false));
        if (rest != null) {
            player.dropPlayerItemWithRandomChoice(rest, false);
        }
    }

    public static void drop(World world, int x, int y, int z, List<ItemStack> stacks) {
        if (world == null || world.isRemote || stacks == null) {
            return;
        }
        for (ItemStack stack : stacks) {
            ItemStack clean = CraftingGridState.normalize(stack);
            if (clean == null) {
                continue;
            }
            EntityItem entity = new EntityItem(world, x + 0.5D, y + 0.5D, z + 0.5D, clean.copy());
            entity.delayBeforeCanPickup = 10;
            world.spawnEntityInWorld(entity);
        }
    }
}
