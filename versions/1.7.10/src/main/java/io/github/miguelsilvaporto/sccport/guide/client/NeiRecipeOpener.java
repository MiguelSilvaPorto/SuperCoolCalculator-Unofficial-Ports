/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Opens the recipe/usage view of the item shown in the SCC Manual, a port addition so the
 * manual can hand an item to NEI.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.guide.client;

import net.minecraft.item.ItemStack;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Opens NEI's recipe or usage page for a stack when Not Enough Items is installed. */
@SideOnly(Side.CLIENT)
final class NeiRecipeOpener {

    private static Boolean available;

    private NeiRecipeOpener() {}

    static boolean available() {
        Boolean value = available;
        if (value == null) {
            boolean found;
            try {
                Class.forName("codechicken.nei.recipe.GuiCraftingRecipe");
                found = true;
            } catch (Throwable ignored) {
                found = false;
            }
            value = Boolean.valueOf(found);
            available = value;
        }
        return value.booleanValue();
    }

    static boolean show(ItemStack stack, boolean usage) {
        if (stack == null || stack.getItem() == null || !available()) {
            return false;
        }
        try {
            ItemStack one = stack.copy();
            one.stackSize = 1;
            String screen = usage ? "codechicken.nei.recipe.GuiUsageRecipe"
                : "codechicken.nei.recipe.GuiCraftingRecipe";
            Class.forName(screen)
                .getMethod("openRecipeGui", String.class, Object[].class)
                .invoke(null, "item", new Object[] { one });
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
