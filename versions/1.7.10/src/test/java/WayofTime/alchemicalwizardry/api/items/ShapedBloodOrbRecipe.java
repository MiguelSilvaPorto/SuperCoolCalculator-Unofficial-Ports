package WayofTime.alchemicalWizardry.api.items;

import java.util.List;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.world.World;

import WayofTime.alchemicalWizardry.api.items.interfaces.IBloodOrb;

/** BloodMagic shaped orb recipe fixture mirroring the real class fields and matching rules. */
public class ShapedBloodOrbRecipe implements IRecipe {

    public final ItemStack output;
    public final Object[] input;
    public final int width;
    public final int height;

    public ShapedBloodOrbRecipe(ItemStack output, Object[] input, int width, int height) {
        this.output = output.copy();
        this.input = input;
        this.width = width;
        this.height = height;
    }

    @Override
    public boolean matches(InventoryCrafting inventory, World world) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                Object wanted = input[x + y * width];
                ItemStack have = inventory.getStackInRowAndColumn(x, y);
                if (wanted == null) {
                    if (have != null) {
                        return false;
                    }
                } else if (wanted instanceof Integer) {
                    if (have == null || !(have.getItem() instanceof IBloodOrb)
                        || ((IBloodOrb) have.getItem()).getOrbLevel() < ((Integer) wanted).intValue()) {
                        return false;
                    }
                } else if (wanted instanceof ItemStack) {
                    ItemStack stack = (ItemStack) wanted;
                    if (have == null || have.getItem() != stack.getItem()
                        || stack.getItemDamage() != 32767 && have.getItemDamage() != stack.getItemDamage()) {
                        return false;
                    }
                } else if (wanted instanceof List) {
                    boolean ok = false;
                    for (Object entry : (List<?>) wanted) {
                        if (entry instanceof ItemStack && have != null
                            && have.getItem() == ((ItemStack) entry).getItem()
                            && (((ItemStack) entry).getItemDamage() == 32767
                                || have.getItemDamage() == ((ItemStack) entry).getItemDamage())) {
                            ok = true;
                            break;
                        }
                    }
                    if (!ok) {
                        return false;
                    }
                } else {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting inventory) {
        return output.copy();
    }

    @Override
    public int getRecipeSize() {
        return input.length;
    }

    @Override
    public ItemStack getRecipeOutput() {
        return output;
    }
}
