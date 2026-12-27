package com.dreammaster.scripts;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

/** Test double containing the nested ShulkerNBTRecipe with DreamMaster's private fields. */
public final class ScriptEFR {

    private ScriptEFR() {}

    public static class ShulkerNBTRecipe implements IRecipe {

        private final ItemStack output;
        private final Item reqItem;
        private final int expectedColor;
        private final int expectedType;
        private final String dye;
        public int matchCalls;
        public int resultCalls;

        public ShulkerNBTRecipe(ItemStack output, ItemStack requiredShulker, String dye) {
            this.output = output;
            this.reqItem = requiredShulker.getItem();
            NBTTagCompound tag = requiredShulker.getTagCompound();
            this.expectedColor = byteOf(tag, "Color");
            this.expectedType = byteOf(tag, "Type");
            this.dye = dye;
        }

        private static int byteOf(NBTTagCompound tag, String key) {
            return tag != null && tag.hasKey(key) ? tag.getByte(key) : 0;
        }

        private boolean isRequiredShulker(ItemStack stack) {
            if (stack == null || stack.getItem() != reqItem) {
                return false;
            }
            NBTTagCompound tag = stack.getTagCompound();
            return byteOf(tag, "Color") == expectedColor && byteOf(tag, "Type") == expectedType;
        }

        @Override
        public boolean matches(InventoryCrafting inv, World world) {
            matchCalls++;
            boolean foundShulker = false;
            boolean foundDye = dye == null;
            int count = 0;
            for (int i = 0; i < inv.getSizeInventory(); i++) {
                ItemStack slot = inv.getStackInSlot(i);
                if (slot == null) {
                    continue;
                }
                count++;
                if (!foundShulker && isRequiredShulker(slot)) {
                    foundShulker = true;
                    continue;
                }
                if (dye != null && !foundDye && slot != null) {
                    foundDye = true;
                    continue;
                }
                return false;
            }
            return dye == null ? (foundShulker && count == 1) : (foundShulker && foundDye && count == 2);
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting inv) {
            resultCalls++;
            return output.copy();
        }

        @Override
        public int getRecipeSize() {
            return dye == null ? 1 : 2;
        }

        @Override
        public ItemStack getRecipeOutput() {
            return output.copy();
        }
    }
}
