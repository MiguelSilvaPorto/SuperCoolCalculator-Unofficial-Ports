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

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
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

    public static int slotsFor(SccTier tier) {
        SccTier value = tier == null ? SccTier.BASIC : tier;
        return value == SccTier.SINGULARITY ? MAX_SLOTS : 3 * (value.ordinal() + 1);
    }

    public TaughtRecipe get(int slot) {
        return slot >= 0 && slot < MAX_SLOTS ? slots[slot] : null;
    }

    /** Stores a recipe only in a slot that belongs to this tier. */
    public boolean set(SccTier tier, int slot, TaughtRecipe recipe) {
        if (slot < 0 || slot >= slotsFor(tier)) {
            return false;
        }
        slots[slot] = recipe;
        return true;
    }

    public boolean remove(SccTier tier, int slot) {
        if (slot < 0 || slot >= slotsFor(tier) || slots[slot] == null) {
            return false;
        }
        slots[slot] = null;
        return true;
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
            if (recipe == null) {
                continue;
            }
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("slot", slot);
            tag.setInteger("version", NBT_VERSION);
            tag.setString("id", recipe.id());
            tag.setString("machine", recipe.machineType());
            tag.setInteger("outCount", recipe.outputCount());
            tag.setTag("output", stackTag(recipe.output()));
            NBTTagList inputs = new NBTTagList();
            for (RecipeIngredient ingredient : recipe.ingredients()) {
                NBTTagCompound item = new NBTTagCompound();
                item.setTag("item", stackTag(ingredient.item()));
                item.setInteger("count", ingredient.count());
                item.setBoolean("tool", ingredient.isTool());
                inputs.appendTag(item);
            }
            tag.setTag("inputs", inputs);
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
            if (slot < 0 || slot >= MAX_SLOTS || !tag.hasKey("id", 8) || !tag.hasKey("machine", 8)) {
                continue;
            }
            ItemKey output = readKey(tag.getCompoundTag("output"));
            int outCount = tag.getInteger("outCount");
            if (output == null || outCount <= 0 || !tag.hasKey("inputs", 9)) {
                continue;
            }
            NBTTagList inputList = tag.getTagList("inputs", 10);
            List<RecipeIngredient> ingredients = new ArrayList<RecipeIngredient>();
            boolean bad = false;
            for (int j = 0; j < inputList.tagCount() && j < 64; j++) {
                NBTTagCompound item = inputList.getCompoundTagAt(j);
                if (item == null) {
                    continue;
                }
                ItemKey key = readKey(item.getCompoundTag("item"));
                int count = item.getInteger("count");
                boolean tool = item.getBoolean("tool");
                if (key == null || count <= 0) {
                    bad = true;
                    break;
                }
                ingredients.add(new RecipeIngredient(key, count, tool));
            }
            if (bad || ingredients.isEmpty()) {
                continue;
            }
            try {
                slots[slot] = new TaughtRecipe(
                    tag.getString("id"),
                    tag.getString("machine"),
                    output,
                    outCount,
                    ingredients);
            } catch (RuntimeException ignored) {
                // A damaged recipe slot is skipped; other slots stay usable.
            }
        }
    }

    private static NBTTagCompound stackTag(ItemKey key) {
        NBTTagCompound tag = new NBTTagCompound();
        try {
            ItemStack stack = key.toStack(1);
            stack.writeToNBT(tag);
            String name = Item.itemRegistry.getNameForObject(key.getItem());
            if (name != null) {
                tag.setString("sccName", name);
            }
        } catch (Throwable ignored) {
            // The fallback fields below still allow recovery where the item exists.
        }
        return tag;
    }

    private static ItemKey readKey(NBTTagCompound tag) {
        if (tag == null) {
            return null;
        }
        try {
            ItemStack stack = ItemStack.loadItemStackFromNBT(tag);
            if (stack != null && stack.getItem() != null) {
                return ItemKey.of(stack);
            }
        } catch (Throwable ignored) {
            // fall through
        }
        if (tag.hasKey("sccName", 8)) {
            try {
                Object object = Item.itemRegistry.getObject(tag.getString("sccName"));
                if (object instanceof Item) {
                    int damage = Math.max(0, tag.getShort("Damage"));
                    return ItemKey.of(new ItemStack((Item) object, 1, damage));
                }
            } catch (Throwable ignored) {
                // damaged item tag
            }
        }
        return null;
    }
}
