/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Recipe slots per tier from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/CustomProcessingCalculatorBlockEntity.java slotsFor()/setRecipe().
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * The recipes taught to one Processing Calculator, one per slot. The six tiers have
 * 3, 6, 9, 12, 15 and 30 slots (original slotsFor: SINGULARITY ? 30 : 3 * (ordinal + 1)).
 * All 30 slots are stored in NBT even on a lower tier, so an upgrade reveals the rest.
 */
public final class RecipeBook {

    public static final int MAX_SLOTS = 30;
    private static final int NBT_VERSION = 1;

    private final TaughtRecipe[] slots = new TaughtRecipe[MAX_SLOTS];
    /** Raw entries whose item or fluid could not be resolved, kept so a removed mod never loses them. */
    private final NBTTagCompound[] pending = new NBTTagCompound[MAX_SLOTS];

    public static int slotsFor(SccTier tier) {
        SccTier value = tier == null ? SccTier.BASIC : tier;
        return value == SccTier.SINGULARITY ? MAX_SLOTS : 3 * (value.ordinal() + 1);
    }

    public TaughtRecipe get(int slot) {
        return slot >= 0 && slot < MAX_SLOTS ? slots[slot] : null;
    }

    /** True when a slot holds a raw recipe waiting for a mod that is not installed now. */
    public boolean isPending(int slot) {
        return slot >= 0 && slot < MAX_SLOTS && pending[slot] != null;
    }

    public int pendingCount() {
        int count = 0;
        for (NBTTagCompound tag : pending) {
            if (tag != null) {
                count++;
            }
        }
        return count;
    }

    /** Raw NBT of an unresolved recipe in this slot, or null. */
    public NBTTagCompound pendingTag(int slot) {
        return slot >= 0 && slot < MAX_SLOTS && pending[slot] != null ? (NBTTagCompound) pending[slot].copy() : null;
    }

    /** Stores a recipe only in a slot that belongs to this tier. */
    public boolean set(SccTier tier, int slot, TaughtRecipe recipe) {
        if (slot < 0 || slot >= slotsFor(tier)) {
            return false;
        }
        slots[slot] = recipe;
        pending[slot] = null;
        return true;
    }

    /** Stores a recipe from storage even when its slot is above the current tier. */
    public boolean setStored(int slot, TaughtRecipe recipe) {
        if (slot < 0 || slot >= MAX_SLOTS) {
            return false;
        }
        slots[slot] = recipe;
        pending[slot] = null;
        return true;
    }

    public boolean remove(SccTier tier, int slot) {
        if (slot < 0 || slot >= slotsFor(tier) || (slots[slot] == null && pending[slot] == null)) {
            return false;
        }
        slots[slot] = null;
        pending[slot] = null;
        return true;
    }

    /** True when at least one visible recipe can be used by the planner. */
    public boolean hasUsable(SccTier tier) {
        for (TaughtRecipe recipe : all(tier)) {
            if (recipe != null && recipe.usable()) {
                return true;
            }
        }
        return false;
    }

    /** First free slot of this tier, or -1 when all are in use. */
    public int firstFreeSlot(SccTier tier) {
        int limit = slotsFor(tier);
        for (int slot = 0; slot < limit; slot++) {
            if (slots[slot] == null && pending[slot] == null) {
                return slot;
            }
        }
        return -1;
    }

    /** Every visible recipe in slot order for this tier. */
    public List<TaughtRecipe> all(SccTier tier) {
        int limit = slotsFor(tier);
        List<TaughtRecipe> result = new ArrayList<TaughtRecipe>(limit);
        for (int slot = 0; slot < limit; slot++) {
            if (slots[slot] != null) {
                result.add(slots[slot]);
            }
        }
        return Collections.unmodifiableList(result);
    }

    public List<TaughtRecipe> allStored() {
        List<TaughtRecipe> result = new ArrayList<TaughtRecipe>(MAX_SLOTS);
        for (TaughtRecipe recipe : slots) {
            if (recipe != null) {
                result.add(recipe);
            }
        }
        return Collections.unmodifiableList(result);
    }

    public int count(SccTier tier) {
        int count = 0;
        int limit = slotsFor(tier);
        for (int slot = 0; slot < limit; slot++) {
            if (slots[slot] != null) {
                count++;
            }
        }
        return count;
    }

    /** Recipes of this tier that produce {@code output} and can run in {@code machineType}. */
    public List<TaughtRecipe> recipesFor(SccTier tier, String machineType, ItemKey output) {
        List<TaughtRecipe> result = new ArrayList<TaughtRecipe>();
        for (TaughtRecipe recipe : all(tier)) {
            if (output != null && !output.equals(recipe.output())) {
                continue;
            }
            if (machineType != null && !recipe.matchesMachine(machineType)) {
                continue;
            }
            result.add(recipe);
        }
        return result;
    }

    public List<TaughtRecipe> recipesFor(ItemKey output) {
        List<TaughtRecipe> result = new ArrayList<TaughtRecipe>();
        for (TaughtRecipe recipe : slots) {
            if (recipe != null && (output == null || output.equals(recipe.output()))) {
                result.add(recipe);
            }
        }
        return result;
    }

    public void clear() {
        for (int i = 0; i < MAX_SLOTS; i++) {
            slots[i] = null;
            pending[i] = null;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // NBT
    // ---------------------------------------------------------------------------------------------

    public void writeToNBT(NBTTagCompound parent) {
        if (parent == null) {
            return;
        }
        NBTTagList list = new NBTTagList();
        for (int slot = 0; slot < MAX_SLOTS; slot++) {
            TaughtRecipe recipe = slots[slot];
            NBTTagCompound source = recipe != null ? RecipeNbt.writeRecipe(recipe)
                : (pending[slot] != null ? pending[slot] : null);
            if (source == null) {
                continue;
            }
            NBTTagCompound tag = (NBTTagCompound) source.copy();
            tag.setInteger("slot", slot);
            if (!tag.hasKey("version")) {
                tag.setInteger("version", NBT_VERSION);
            }
            list.appendTag(tag);
        }
        parent.setTag("recipes", list);
    }

    public void readFromNBT(NBTTagCompound parent) {
        clear();
        if (parent == null || !parent.hasKey("recipes", 9)) {
            return;
        }
        NBTTagList list = parent.getTagList("recipes", 10);
        for (int i = 0; i < list.tagCount() && i < MAX_SLOTS * 4; i++) {
            NBTTagCompound tag = list.getCompoundTagAt(i);
            if (tag == null) {
                continue;
            }
            int slot = tag.getInteger("slot");
            if (slot < 0 || slot >= MAX_SLOTS) {
                continue;
            }
            TaughtRecipe recipe = RecipeNbt.readRecipe(tag);
            if (recipe != null) {
                slots[slot] = recipe;
                pending[slot] = null;
            } else {
                // Keep the raw entry: the missing item or fluid may come back with its mod.
                NBTTagCompound copy = (NBTTagCompound) tag.copy();
                copy.removeTag("slot");
                pending[slot] = copy;
            }
        }
    }
}
