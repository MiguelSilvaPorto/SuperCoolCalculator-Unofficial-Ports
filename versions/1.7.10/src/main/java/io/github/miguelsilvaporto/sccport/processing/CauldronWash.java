package io.github.miguelsilvaporto.sccport.processing;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * What a Processing Calculator washes in the cauldron in front of it. A cauldron holds no items, so they lie here. One
 * level of water cleans up to a stack, just as when a player throws it in; an empty cauldron is filled by the network.
 */
final class CauldronWash implements IInventory {

    /** The cauldron block in the world. */
    interface Basin {

        /** Levels of water from 0 to 3, or -1 when there is no cauldron. */
        int level();

        void setLevel(int level);

        /** Takes {@link #WATER_PER_LEVEL} out of the network; false and nothing taken when it has less. */
        boolean takeWater();
    }

    static final int INPUT = 0;
    static final int OUTPUT = 1;
    /** One level of water, as GregTech counts it. */
    static final int WATER_PER_LEVEL = 333;
    /** So long it waits for more of the same, so that a large order does not pay a level for every piece. */
    private static final int SETTLE_TICKS = 10;

    private final ItemStack[] slots = new ItemStack[2];
    private int settle;
    private boolean dry;

    /** True when neither the cauldron nor the network had water the last time it was needed. */
    boolean isDry() {
        return dry;
    }

    boolean isWashing() {
        return slots[INPUT] != null && !dry;
    }

    boolean isEmpty() {
        return slots[INPUT] == null && slots[OUTPUT] == null;
    }

    /** One tick of work; true when something changed. */
    boolean tick(Basin basin, List<TaughtRecipe> recipes) {
        ItemStack input = slots[INPUT];
        if (input == null) {
            dry = false;
            return false;
        }
        if (settle > 0) {
            settle--;
            if (input.stackSize < input.getMaxStackSize()) {
                return false;
            }
        }
        int level = basin.level();
        ItemStack clean = level < 0 ? null : washed(input, recipes);
        if (clean == null || !fits(clean)) {
            return false;
        }
        if (level == 0) {
            if (!basin.takeWater()) {
                dry = true;
                settle = 20;
                return false;
            }
        } else {
            basin.setLevel(level - 1);
        }
        dry = false;
        slots[INPUT] = null;
        if (slots[OUTPUT] == null) {
            slots[OUTPUT] = clean;
        } else {
            slots[OUTPUT].stackSize += clean.stackSize;
        }
        return true;
    }

    private boolean fits(ItemStack clean) {
        ItemStack there = slots[OUTPUT];
        return there == null || there.isItemEqual(clean) && ItemStack.areItemStackTagsEqual(there, clean)
            && there.stackSize + clean.stackSize <= there.getMaxStackSize();
    }

    /** What the cauldron makes of this stack, or null. */
    static ItemStack washed(ItemStack dirty, List<TaughtRecipe> recipes) {
        ItemKey key = ItemKey.of(dirty);
        if (key == null) {
            return null;
        }
        for (TaughtRecipe recipe : recipes) {
            if (recipe.ingredients()
                .get(0)
                .accepts(key)) {
                return recipe.output()
                    .toStack(dirty.stackSize);
            }
        }
        return null;
    }

    void writeToNBT(NBTTagCompound tag) {
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] != null) {
                NBTTagCompound stack = new NBTTagCompound();
                slots[i].writeToNBT(stack);
                tag.setTag("slot" + i, stack);
            }
        }
    }

    void readFromNBT(NBTTagCompound tag) {
        for (int i = 0; i < slots.length; i++) {
            slots[i] = tag.hasKey("slot" + i, 10) ? ItemStack.loadItemStackFromNBT(tag.getCompoundTag("slot" + i))
                : null;
        }
    }

    @Override
    public int getSizeInventory() {
        return slots.length;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return slots[slot];
    }

    @Override
    public ItemStack decrStackSize(int slot, int count) {
        ItemStack there = slots[slot];
        if (there == null || count <= 0) {
            return null;
        }
        ItemStack taken = there.splitStack(Math.min(count, there.stackSize));
        if (there.stackSize <= 0) {
            slots[slot] = null;
        }
        return taken;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return null;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        slots[slot] = stack == null || stack.stackSize <= 0 ? null : stack;
        if (slot == INPUT) {
            settle = SETTLE_TICKS;
        }
    }

    @Override
    public String getInventoryName() {
        return "scc_cauldron";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public void markDirty() {}

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return false;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return slot == INPUT;
    }
}
