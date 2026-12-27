package appeng.recipes.game;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.world.World;

/** Test double with the runtime class name and public input API of AE2's shaped recipe. */
public class ShapedRecipe implements IRecipe {

    private final ItemStack output;
    private final Object[] input;
    private final int width;
    private final int height;
    public int matchCalls;
    public int resultCalls;

    public ShapedRecipe(ItemStack output, int width, int height, Object[] input) {
        this.output = output.copy();
        this.width = width;
        this.height = height;
        this.input = input;
    }

    public Object[] getInput() {
        return input;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    @Override
    public boolean matches(InventoryCrafting inv, World world) {
        matchCalls++;
        for (int i = 0; i < input.length; i++) {
            Object expected = input[i];
            ItemStack slot = inv.getStackInSlot(i);
            if (expected == null) {
                if (slot != null) {
                    return false;
                }
                continue;
            }
            if (slot == null) {
                return false;
            }
            boolean matched = false;
            for (ItemStack candidate : stacksOf(expected)) {
                if (candidate.getItem() == slot.getItem() && candidate.getItemDamage() == slot.getItemDamage()) {
                    matched = true;
                    break;
                }
            }
            if (!matched) {
                return false;
            }
        }
        for (int i = input.length; i < inv.getSizeInventory(); i++) {
            if (inv.getStackInSlot(i) != null) {
                return false;
            }
        }
        return true;
    }

    private static List<ItemStack> stacksOf(Object ingredient) {
        if (ingredient instanceof ItemStack) {
            List<ItemStack> one = new ArrayList<ItemStack>();
            one.add((ItemStack) ingredient);
            return one;
        }
        try {
            Object value = ingredient.getClass()
                .getMethod("getItemStackSet")
                .invoke(ingredient);
            List<ItemStack> result = new ArrayList<ItemStack>();
            if (value instanceof ItemStack[]) {
                for (ItemStack stack : (ItemStack[]) value) {
                    result.add(stack);
                }
            }
            return result;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting inv) {
        resultCalls++;
        return output.copy();
    }

    @Override
    public int getRecipeSize() {
        return input.length;
    }

    @Override
    public ItemStack getRecipeOutput() {
        return output.copy();
    }
}
