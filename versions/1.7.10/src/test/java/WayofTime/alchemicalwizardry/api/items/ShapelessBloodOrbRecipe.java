package WayofTime.alchemicalWizardry.api.items;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.world.World;

import WayofTime.alchemicalWizardry.api.items.interfaces.IBloodOrb;

/** BloodMagic shapeless orb recipe fixture mirroring the real class fields and matching rules. */
public class ShapelessBloodOrbRecipe implements IRecipe {

    public final ItemStack output;
    public final ArrayList<Object> input;

    public ShapelessBloodOrbRecipe(ItemStack output, Object... entries) {
        this.output = output.copy();
        this.input = new ArrayList<Object>();
        for (Object entry : entries) {
            input.add(entry);
        }
    }

    @Override
    public boolean matches(InventoryCrafting inventory, World world) {
        List<Object> left = new ArrayList<Object>(input);
        for (int i = 0; i < inventory.getSizeInventory(); i++) {
            ItemStack have = inventory.getStackInSlot(i);
            if (have == null) {
                continue;
            }
            boolean consumed = false;
            for (int j = 0; j < left.size(); j++) {
                Object wanted = left.get(j);
                if (wanted instanceof Integer) {
                    if (have.getItem() instanceof IBloodOrb
                        && ((IBloodOrb) have.getItem()).getOrbLevel() >= ((Integer) wanted).intValue()) {
                        left.remove(j);
                        consumed = true;
                        break;
                    }
                } else if (wanted instanceof ItemStack) {
                    ItemStack stack = (ItemStack) wanted;
                    if (have.getItem() == stack.getItem()
                        && (stack.getItemDamage() == 32767 || have.getItemDamage() == stack.getItemDamage())) {
                        left.remove(j);
                        consumed = true;
                        break;
                    }
                } else if (wanted instanceof List) {
                    boolean ok = false;
                    for (Object entry : (List<?>) wanted) {
                        if (entry instanceof ItemStack && have.getItem() == ((ItemStack) entry).getItem()
                            && (((ItemStack) entry).getItemDamage() == 32767
                                || have.getItemDamage() == ((ItemStack) entry).getItemDamage())) {
                            ok = true;
                            break;
                        }
                    }
                    if (ok) {
                        left.remove(j);
                        consumed = true;
                        break;
                    }
                }
            }
            if (!consumed) {
                return false;
            }
        }
        return left.isEmpty();
    }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting inventory) {
        return output.copy();
    }

    @Override
    public int getRecipeSize() {
        return input.size();
    }

    @Override
    public ItemStack getRecipeOutput() {
        return output;
    }
}
