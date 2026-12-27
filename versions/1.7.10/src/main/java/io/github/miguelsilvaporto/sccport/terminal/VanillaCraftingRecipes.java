/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Recipe lookup and slot semantics follow Minecraft 1.7.10 CraftingManager and SlotCrafting.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.world.World;

/** 1.7.10 recipe lookup for the shared crafting grid. */
public final class VanillaCraftingRecipes implements CraftingGridLogic.RecipeFinder {

    private final World world;
    private final Container dummy = new Container() {

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return false;
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            return null;
        }
    };

    public VanillaCraftingRecipes(World world) {
        this.world = world;
    }

    @Override
    public ItemStack result(ItemStack[] grid) {
        if (grid == null || grid.length != CraftingGridState.SLOTS) {
            return null;
        }
        try {
            InventoryCrafting matrix = new InventoryCrafting(dummy, 3, 3);
            boolean any = false;
            for (int i = 0; i < CraftingGridState.SLOTS; i++) {
                ItemStack stack = CraftingGridState.normalize(grid[i]);
                if (stack != null) {
                    matrix.setInventorySlotContents(i, stack.copy());
                    any = true;
                }
            }
            if (!any) {
                return null;
            }
            ItemStack result = CraftingManager.getInstance()
                .findMatchingRecipe(matrix, world);
            return CraftingGridState.normalize(result == null ? null : result.copy());
        } catch (RuntimeException e) {
            return null;
        }
    }
}
