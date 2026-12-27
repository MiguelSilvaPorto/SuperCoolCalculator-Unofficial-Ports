package logisticspipes.recipes;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.world.World;

/** LogisticsPipes reset recipe fixture mirroring the real fields and result count rule. */
public class ShapelessResetRecipe implements IRecipe {

    private final Item item;
    private final int meta;
    private final ItemStack output;

    public ShapelessResetRecipe(Item item, int meta) {
        this.item = item;
        this.meta = meta;
        this.output = new ItemStack(item, 1, meta);
    }

    @Override
    public boolean matches(InventoryCrafting inventory, World world) {
        int found = 0;
        for (int i = 0; i < inventory.getSizeInventory(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (stack == null) {
                continue;
            }
            if (stack.getItem() != item || stack.getItemDamage() != meta) {
                return false;
            }
            found++;
        }
        return found > 0;
    }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting inventory) {
        int count = 0;
        for (int i = 0; i < inventory.getSizeInventory(); i++) {
            if (inventory.getStackInSlot(i) != null) {
                count++;
            }
        }
        return new ItemStack(item, count, meta);
    }

    @Override
    public int getRecipeSize() {
        return 1;
    }

    @Override
    public ItemStack getRecipeOutput() {
        return output;
    }
}
