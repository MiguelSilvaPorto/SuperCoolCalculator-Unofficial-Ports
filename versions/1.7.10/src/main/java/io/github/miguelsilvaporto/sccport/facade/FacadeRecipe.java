/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Facade crafting recipe adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/FacadeRecipe.java and network/FacadeDisplayRecipes.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.facade;

import java.util.List;

import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.world.World;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.SccPort;

/**
 * Three ways in one recipe: iron nuggets in a cross around a full block give four facades of
 * that block; an empty middle gives four blank facades; a blank facade plus any full block in
 * the crafting grid stamps that one facade. Unlike the 1.7.3 code (which only tested the item
 * class) a stamped facade is not accepted by the stamp form, so the old block is never lost.
 */
public class FacadeRecipe implements IRecipe {

    public static final String NUGGET_ORE = "nuggetIron";

    @Override
    public boolean matches(InventoryCrafting inventory, World world) {
        return result(inventory) != null;
    }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting inventory) {
        ItemStack result = result(inventory);
        return result == null ? null : result.copy();
    }

    /** The result of the current 3x3 or shapeless grid, or null when it does not match. */
    public static ItemStack result(InventoryCrafting inventory) {
        if (inventory == null) {
            return null;
        }
        ItemStack cross = fromCross(inventory);
        return cross != null ? cross : fromStamp(inventory);
    }

    public static ItemStack fromCross(InventoryCrafting inventory) {
        if (inventory.getSizeInventory() != 9) {
            return null;
        }
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = nonEmpty(inventory.getStackInSlot(slot));
            boolean corner = slot == 0 || slot == 2 || slot == 6 || slot == 8;
            boolean edge = slot == 1 || slot == 3 || slot == 5 || slot == 7;
            if (corner) {
                if (stack != null) {
                    return null;
                }
            } else if (edge) {
                if (!isIronNugget(stack)) {
                    return null;
                }
            }
        }
        ItemStack center = nonEmpty(inventory.getStackInSlot(4));
        if (center == null) {
            return SccPort.facade == null ? null : new ItemStack(SccPort.facade, 4, 0);
        }
        FacadeLook look = FacadeBlocks.lookFromStack(center);
        if (look == null || SccPort.facade == null) {
            return null;
        }
        ItemStack result = FacadeItem.of(look.block(), look.meta());
        result.stackSize = 4;
        return result;
    }

    public static ItemStack fromStamp(InventoryCrafting inventory) {
        ItemStack facade = null;
        ItemStack other = null;
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = nonEmpty(inventory.getStackInSlot(slot));
            if (stack == null) {
                continue;
            }
            if (stack.getItem() instanceof FacadeItem) {
                if (facade != null) {
                    return null;
                }
                facade = stack;
            } else {
                if (other != null) {
                    return null;
                }
                other = stack;
            }
        }
        if (facade == null || other == null) {
            return null;
        }
        // The written rule of the facade (scc.jei.facade): only a blank facade is stamped.
        if (!FacadeItem.isBlank(facade)) {
            return null;
        }
        FacadeLook look = FacadeBlocks.lookFromStack(other);
        if (look == null || SccPort.facade == null) {
            return null;
        }
        return FacadeItem.of(look.block(), look.meta());
    }

    private static ItemStack nonEmpty(ItemStack stack) {
        return stack == null || stack.stackSize <= 0 || stack.getItem() == null ? null : stack;
    }

    private static List<ItemStack> nuggetOres() {
        try {
            List<ItemStack> nuggets = OreDictionary.getOres(NUGGET_ORE);
            return nuggets == null ? java.util.Collections.<ItemStack>emptyList() : nuggets;
        } catch (Throwable ignored) {
            // Headless unit tests do not run Forge's Bootstrap, so the Ore Dictionary cannot load.
            return java.util.Collections.emptyList();
        }
    }

    /** Iron nugget of 1.7.10/GTNH (OreDictionary nuggetIron), with the iron ingot fallback. */
    public static boolean isIronNugget(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        List<ItemStack> nuggets = nuggetOres();
        if (nuggets.isEmpty()) {
            if (Items.iron_ingot != null && stack.getItem() == Items.iron_ingot) {
                return true;
            }
            try {
                Object name = Item.itemRegistry.getNameForObject(stack.getItem());
                return "minecraft:iron_ingot".equals(name) || "minecraft:nuggetIron".equals(name);
            } catch (Throwable ignored) {
                return false;
            }
        }
        for (ItemStack nugget : nuggets) {
            if (nugget != null && nugget.getItem() != null) {
                try {
                    if (OreDictionary.itemMatches(nugget, stack, false)) {
                        return true;
                    }
                } catch (Throwable ignored) {
                    if (nugget.getItem() == stack.getItem()
                        && (nugget.getItemDamage() == stack.getItemDamage() || nugget.getItemDamage() == 32767)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static Item nuggetFallback;

    /** The ingredient item shown for the iron nugget in NEI pages. */
    public static ItemStack nuggetDisplay() {
        List<ItemStack> nuggets = nuggetOres();
        if (!nuggets.isEmpty() && nuggets.get(0) != null
            && nuggets.get(0)
                .getItem() != null) {
            return nuggets.get(0)
                .copy();
        }
        Item iron = Items.iron_ingot;
        if (iron == null) {
            synchronized (FacadeRecipe.class) {
                if (nuggetFallback == null) {
                    nuggetFallback = new Item();
                }
                iron = nuggetFallback;
            }
        }
        return new ItemStack(iron, 1, 0);
    }

    @Override
    public int getRecipeSize() {
        return 9;
    }

    @Override
    public ItemStack getRecipeOutput() {
        return SccPort.facade == null ? null : new ItemStack(SccPort.facade, 4, 0);
    }
}
