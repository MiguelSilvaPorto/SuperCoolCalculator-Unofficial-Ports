package com.dreammaster.recipes;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.world.World;

/** Test double with the runtime class name and public API of DreamMaster's recipe. */
public class ShapelessUniversalRecipe implements IRecipe {

    private final ItemStack output;
    private final ArrayList<Object> recipe = new ArrayList<Object>();
    private final ArrayList<Object> recipeXY = new ArrayList<Object>();
    public int matchCalls;
    public int resultCalls;

    public ShapelessUniversalRecipe(ItemStack output, Object... inputs) {
        this.output = output.copy();
        for (Object value : inputs) {
            if (value == null) {
                continue;
            }
            if (value instanceof CustomItem) {
                recipe.add(value);
                recipeXY.add(((CustomItem) value).getStack());
            } else {
                recipe.add(value);
                recipeXY.add(value);
            }
        }
    }

    public ArrayList<Object> getInput() {
        return recipeXY;
    }

    @Override
    public boolean matches(InventoryCrafting inv, World world) {
        matchCalls++;
        List<Object> required = new ArrayList<Object>(recipe);
        invloop: for (int slotIndex = 0; slotIndex < inv.getSizeInventory(); slotIndex++) {
            ItemStack slot = inv.getStackInSlot(slotIndex);
            if (slot == null) {
                continue;
            }
            for (int i = 0; i < required.size(); i++) {
                Object entry = required.get(i);
                if (entry instanceof CustomItem) {
                    if (((CustomItem) entry).matches(slot)) {
                        required.remove(i);
                        continue invloop;
                    }
                } else if (entry instanceof ItemStack) {
                    if (same((ItemStack) entry, slot)) {
                        required.remove(i);
                        continue invloop;
                    }
                } else if (entry instanceof List) {
                    for (Object element : (List<?>) entry) {
                        if (element instanceof ItemStack && same((ItemStack) element, slot)) {
                            required.remove(i);
                            continue invloop;
                        }
                    }
                }
            }
            return false;
        }
        return required.isEmpty();
    }

    private static boolean same(ItemStack first, ItemStack second) {
        return first.getItem() == second.getItem() && first.getItemDamage() == second.getItemDamage()
            && java.util.Objects.equals(first.stackTagCompound, second.stackTagCompound);
    }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting inv) {
        resultCalls++;
        return output.copy();
    }

    @Override
    public int getRecipeSize() {
        return recipe.size();
    }

    @Override
    public ItemStack getRecipeOutput() {
        return output.copy();
    }
}
