package appeng.recipes.game;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.world.World;

/** Test double with the runtime class name and public input API of AE2's shapeless recipe. */
public class ShapelessRecipe implements IRecipe {

    private final ItemStack output;
    private final ArrayList<Object> input = new ArrayList<Object>();
    public int matchCalls;
    public int resultCalls;

    public ShapelessRecipe(ItemStack output, Object... inputs) {
        this.output = output.copy();
        for (Object input : inputs) {
            this.input.add(input);
        }
    }

    public ArrayList<Object> getInput() {
        return input;
    }

    @Override
    public boolean matches(InventoryCrafting inv, World world) {
        matchCalls++;
        List<Object> required = new ArrayList<Object>(input);
        for (int slotIndex = 0; slotIndex < inv.getSizeInventory(); slotIndex++) {
            ItemStack slot = inv.getStackInSlot(slotIndex);
            if (slot == null) {
                continue;
            }
            boolean found = false;
            for (int i = 0; i < required.size(); i++) {
                Object ingredient = required.get(i);
                for (ItemStack candidate : stacksOf(ingredient)) {
                    if (candidate.getItem() == slot.getItem() && candidate.getItemDamage() == slot.getItemDamage()) {
                        required.remove(i);
                        found = true;
                        break;
                    }
                }
                if (found) {
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return required.isEmpty();
    }

    private static List<ItemStack> stacksOf(Object ingredient) {
        List<ItemStack> result = new ArrayList<ItemStack>();
        if (ingredient instanceof ItemStack) {
            result.add((ItemStack) ingredient);
            return result;
        }
        try {
            Object value = ingredient.getClass()
                .getMethod("getItemStackSet")
                .invoke(ingredient);
            if (value instanceof ItemStack[]) {
                for (ItemStack stack : (ItemStack[]) value) {
                    result.add(stack);
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        return result;
    }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting inv) {
        resultCalls++;
        return output.copy();
    }

    @Override
    public int getRecipeSize() {
        return input.size();
    }

    @Override
    public ItemStack getRecipeOutput() {
        return output.copy();
    }
}
