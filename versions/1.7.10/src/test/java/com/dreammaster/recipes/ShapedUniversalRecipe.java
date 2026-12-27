package com.dreammaster.recipes;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.oredict.ShapedOreRecipe;

/**
 * Test double of the GTNH recipe: the parent holds nine placeholders, the real inputs come from
 * the overridden getInput().
 */
public class ShapedUniversalRecipe extends ShapedOreRecipe {

    private final ItemStack output;
    private final Object[] recipeXY = new Object[9];

    public ShapedUniversalRecipe(ItemStack output, Item placeholder, Object... inputs) {
        super(output, "xxx", "xxx", "xxx", 'x', new ItemStack(placeholder));
        this.output = output.copy();
        System.arraycopy(inputs, 0, recipeXY, 0, inputs.length);
    }

    @Override
    public Object[] getInput() {
        return recipeXY;
    }

    @Override
    public boolean matches(InventoryCrafting inv, World world) {
        for (int i = 0; i < 9; i++) {
            ItemStack found = inv.getStackInRowAndColumn(i % 3, i / 3);
            ItemStack wanted = (ItemStack) recipeXY[i];
            if (wanted == null ? found != null : found == null || found.getItem() != wanted.getItem()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting inv) {
        return output.copy();
    }

    @Override
    public ItemStack getRecipeOutput() {
        return output;
    }
}
