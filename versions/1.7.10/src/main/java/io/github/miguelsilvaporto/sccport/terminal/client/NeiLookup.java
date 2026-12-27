package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.item.ItemStack;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;

/** Opens the recipe or the uses of an item in NEI with the keys the player has set there. */
@SideOnly(Side.CLIENT)
public final class NeiLookup {

    private static boolean warned;

    private NeiLookup() {}

    /** Whether the key pressed now is one of NEI's two lookup keys and NEI took it for this item. */
    public static boolean open(ItemStack stack) {
        if (stack == null || !NeiSearch.available()) {
            return false;
        }
        try {
            if (pressed("gui.recipe")) {
                show("codechicken.nei.recipe.GuiCraftingRecipe", stack);
                return true;
            }
            if (pressed("gui.usage")) {
                show("codechicken.nei.recipe.GuiUsageRecipe", stack);
                return true;
            }
        } catch (Throwable error) {
            if (!warned) {
                warned = true;
                SccPort.LOG.warn("Could not open the recipe in NEI", error);
            }
        }
        return false;
    }

    private static boolean pressed(String key) throws ReflectiveOperationException {
        return Boolean.TRUE.equals(
            Class.forName("codechicken.nei.NEIClientConfig")
                .getMethod("isKeyHashDown", String.class)
                .invoke(null, key));
    }

    private static void show(String screen, ItemStack stack) throws ReflectiveOperationException {
        ItemStack one = stack.copy();
        one.stackSize = 1;
        Class.forName(screen)
            .getMethod("openRecipeGui", String.class, Object[].class)
            .invoke(null, "item", new Object[] { one });
    }
}
