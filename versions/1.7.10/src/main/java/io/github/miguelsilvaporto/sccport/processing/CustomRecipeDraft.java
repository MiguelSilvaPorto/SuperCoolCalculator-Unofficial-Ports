/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure editor draft of an own recipe: 18 items in two pages of 9, each used up or kept, two
 * fluid ingredients, one main output and up to three by-products with chance. Adapted from
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), client/screen/CustomRecipeScreen.java
 * (put/clearField/startEdit/sccMouseScrolled) and JeiTransfer recipe transfer.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fluids.FluidStack;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.RecipeFlow;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Client-side draft of the recipe editor; contains no GUI or packet class. */
public final class CustomRecipeDraft {

    public static final int MAX_INGREDIENTS = 18;
    public static final int PAGE_SIZE = 9;
    public static final int PAGES = 2;
    public static final int MAX_FLUIDS = 2;
    public static final int MAX_BYPRODUCTS = 3;
    public static final int MAIN = -1;

    private final ItemKey[] items = new ItemKey[MAX_INGREDIENTS];
    private final int[] counts = new int[MAX_INGREDIENTS];
    private final boolean[] kept = new boolean[MAX_INGREDIENTS];
    private final FluidKey[] fluidKeys = new FluidKey[MAX_FLUIDS];
    private final int[] fluidAmounts = new int[MAX_FLUIDS];
    private final ItemKey[] byproductItems = new ItemKey[MAX_BYPRODUCTS];
    private final int[] byproductCounts = new int[MAX_BYPRODUCTS];
    private final int[] byproductChances = new int[MAX_BYPRODUCTS];
    /** Fluids the recipe gives, taken over from the recipe viewer; they are collected with the items. */
    private final List<RecipeFluid> fluidOutputs = new ArrayList<RecipeFluid>();
    private ItemKey mainItem;
    private int mainCount = 1;
    private boolean reversed;
    private RecipeFlow flow = RecipeFlow.NONE;

    public void clear() {
        for (int i = 0; i < MAX_INGREDIENTS; i++) {
            items[i] = null;
            counts[i] = 0;
            kept[i] = false;
        }
        for (int i = 0; i < MAX_FLUIDS; i++) {
            fluidKeys[i] = null;
            fluidAmounts[i] = 0;
        }
        for (int i = 0; i < MAX_BYPRODUCTS; i++) {
            byproductItems[i] = null;
            byproductCounts[i] = 0;
            byproductChances[i] = 0;
        }
        fluidOutputs.clear();
        mainItem = null;
        mainCount = 1;
        reversed = false;
        flow = RecipeFlow.NONE;
    }

    public List<RecipeFluid> fluidOutputs() {
        return Collections.unmodifiableList(fluidOutputs);
    }

    private void addFluidOutput(FluidKey key, int amount) {
        if (key != null && key.getFluid() != null && fluidOutputs.size() < CustomRecipeValidator.MAX_FLUID_OUTPUTS) {
            fluidOutputs.add(new RecipeFluid(key, clamp(amount, RecipeFluid.MIN_AMOUNT, RecipeFluid.MAX_AMOUNT)));
        }
    }

    /** Takes over what a recipe viewer shows: icons of fluids become fluids, everything else stays an item. */
    public void applyViewer(List<ItemStack> outputs, List<ItemStack> inputs) {
        CustomRecipeFluids.Split in = CustomRecipeFluids.split(inputs);
        CustomRecipeFluids.Split out = CustomRecipeFluids.split(outputs);
        applyViewer(out.items, in.items, in.fluids);
        for (FluidStack fluid : out.fluids) {
            addFluidOutput(FluidKey.of(fluid.getFluid(), fluid.tag), fluid.amount);
        }
    }

    public void load(TaughtRecipe recipe) {
        clear();
        if (recipe == null) {
            return;
        }
        int index = 0;
        for (RecipeIngredient ingredient : recipe.ingredients()) {
            if (index >= MAX_INGREDIENTS) {
                break;
            }
            items[index] = ingredient.item();
            counts[index] = ingredient.count();
            kept[index] = ingredient.isTool();
            index++;
        }
        index = 0;
        for (RecipeFluid fluid : recipe.fluidIngredients()) {
            if (index >= MAX_FLUIDS) {
                break;
            }
            if (fluid.fluid() != null) {
                fluidKeys[index] = fluid.fluid();
                fluidAmounts[index] = fluid.amount();
                index++;
            }
        }
        index = 0;
        for (RecipeByproduct byproduct : recipe.byproducts()) {
            if (index >= MAX_BYPRODUCTS) {
                break;
            }
            byproductItems[index] = byproduct.item();
            byproductCounts[index] = byproduct.count();
            byproductChances[index] = byproduct.chance();
            index++;
        }
        for (RecipeFluid fluid : recipe.fluidOutputs()) {
            addFluidOutput(fluid.fluid(), fluid.amount());
        }
        mainItem = recipe.output();
        mainCount = recipe.outputCount();
        reversed = recipe.reversed();
        flow = recipe.flow() == null ? RecipeFlow.NONE : recipe.flow();
    }

    public boolean isEmpty() {
        if (mainItem != null) {
            return false;
        }
        for (ItemKey item : items) {
            if (item != null) {
                return false;
            }
        }
        for (FluidKey key : fluidKeys) {
            if (key != null) {
                return false;
            }
        }
        for (ItemKey item : byproductItems) {
            if (item != null) {
                return false;
            }
        }
        return true;
    }

    /** Usable when a main output and at least one item or fluid ingredient are present. */
    public boolean usable() {
        if (mainItem == null) {
            return false;
        }
        for (ItemKey item : items) {
            if (item != null) {
                return true;
            }
        }
        for (FluidKey key : fluidKeys) {
            if (key != null) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------
    // Fields and edits
    // ---------------------------------------------------------------------------------------------

    public ItemKey ingredient(int slot) {
        return slot >= 0 && slot < MAX_INGREDIENTS ? items[slot] : null;
    }

    public int ingredientCount(int slot) {
        return slot >= 0 && slot < MAX_INGREDIENTS ? counts[slot] : 0;
    }

    public boolean ingredientKept(int slot) {
        return slot >= 0 && slot < MAX_INGREDIENTS && kept[slot];
    }

    public void putIngredient(int slot, ItemKey key, int count, boolean asTool) {
        if (slot < 0 || slot >= MAX_INGREDIENTS || key == null) {
            return;
        }
        boolean same = key.equals(items[slot]);
        items[slot] = key;
        counts[slot] = same && count <= 0 ? Math.max(1, counts[slot]) : clamp(count <= 0 ? 1 : count, 1, 9999);
        kept[slot] = same ? kept[slot] : asTool;
    }

    public void clearIngredient(int slot) {
        if (slot < 0 || slot >= MAX_INGREDIENTS) {
            return;
        }
        items[slot] = null;
        counts[slot] = 0;
        kept[slot] = false;
    }

    public void toggleKept(int slot) {
        if (slot >= 0 && slot < MAX_INGREDIENTS && items[slot] != null) {
            kept[slot] = !kept[slot];
        }
    }

    public void adjustIngredient(int slot, int delta) {
        if (slot >= 0 && slot < MAX_INGREDIENTS && items[slot] != null) {
            counts[slot] = clamp(counts[slot] + delta, 1, 9999);
        }
    }

    public void setIngredientCount(int slot, int value) {
        if (slot >= 0 && slot < MAX_INGREDIENTS && items[slot] != null) {
            counts[slot] = clamp(value, 1, 9999);
        }
    }

    public String fluidName(int index) {
        FluidKey key = fluidKey(index);
        return key == null ? null : FluidNames.nameOf(key.getFluid());
    }

    public FluidKey fluidKey(int index) {
        return index >= 0 && index < MAX_FLUIDS ? fluidKeys[index] : null;
    }

    public int fluidAmount(int index) {
        return index >= 0 && index < MAX_FLUIDS ? fluidAmounts[index] : 0;
    }

    public boolean putFluid(int index, FluidKey key, int amount) {
        if (index < 0 || index >= MAX_FLUIDS || key == null || key.getFluid() == null) {
            return false;
        }
        boolean same = key.equals(fluidKeys[index]);
        fluidKeys[index] = key;
        fluidAmounts[index] = same && amount <= 0 ? Math.max(1, fluidAmounts[index])
            : clamp(amount <= 0 ? 1 : amount, 1, RecipeFluid.MAX_AMOUNT);
        return true;
    }

    public boolean putFluid(int index, String name, int amount) {
        net.minecraftforge.fluids.Fluid fluid = FluidNames.byName(name);
        return fluid != null && putFluid(index, FluidKey.of(fluid, null), amount);
    }

    public void clearFluid(int index) {
        if (index >= 0 && index < MAX_FLUIDS) {
            fluidKeys[index] = null;
            fluidAmounts[index] = 0;
        }
    }

    public void adjustFluid(int index, int delta) {
        if (index >= 0 && index < MAX_FLUIDS && fluidKeys[index] != null) {
            fluidAmounts[index] = clamp(fluidAmounts[index] + delta, 1, RecipeFluid.MAX_AMOUNT);
        }
    }

    public void setFluidAmount(int index, int value) {
        if (index >= 0 && index < MAX_FLUIDS && fluidKeys[index] != null) {
            fluidAmounts[index] = clamp(value, 1, RecipeFluid.MAX_AMOUNT);
        }
    }

    public ItemKey mainItem() {
        return mainItem;
    }

    public int mainCount() {
        return mainCount;
    }

    public void setMain(ItemKey key, int count) {
        if (key == null) {
            return;
        }
        mainItem = key;
        mainCount = count <= 0 ? 1 : clamp(count, 1, 9999);
    }

    public void clearMain() {
        mainItem = null;
        mainCount = 1;
    }

    public void adjustMain(int delta) {
        if (mainItem != null) {
            mainCount = clamp(mainCount + delta, 1, 9999);
        }
    }

    public ItemKey byproductItem(int index) {
        return index >= 0 && index < MAX_BYPRODUCTS ? byproductItems[index] : null;
    }

    public int byproductCount(int index) {
        return index >= 0 && index < MAX_BYPRODUCTS ? byproductCounts[index] : 0;
    }

    public int byproductChance(int index) {
        return index >= 0 && index < MAX_BYPRODUCTS ? byproductChances[index] : 0;
    }

    public void setByproduct(int index, ItemKey key, int count, int chance) {
        if (index < 0 || index >= MAX_BYPRODUCTS || key == null) {
            return;
        }
        byproductItems[index] = key;
        byproductCounts[index] = clamp(count <= 0 ? 1 : count, 1, 9999);
        byproductChances[index] = clamp(
            chance < 0 ? RecipeByproduct.FULL_CHANCE : chance,
            0,
            RecipeByproduct.FULL_CHANCE);
    }

    public void clearByproduct(int index) {
        if (index >= 0 && index < MAX_BYPRODUCTS) {
            byproductItems[index] = null;
            byproductCounts[index] = 0;
            byproductChances[index] = 0;
        }
    }

    public void adjustByproductCount(int index, int delta) {
        if (index >= 0 && index < MAX_BYPRODUCTS && byproductItems[index] != null) {
            byproductCounts[index] = clamp(byproductCounts[index] + delta, 1, 9999);
        }
    }

    public void setByproductChance(int index, int chance) {
        if (index >= 0 && index < MAX_BYPRODUCTS && byproductItems[index] != null) {
            byproductChances[index] = clamp(chance, 0, RecipeByproduct.FULL_CHANCE);
        }
    }

    public boolean reversed() {
        return reversed;
    }

    public void setReversed(boolean value) {
        reversed = value;
    }

    public RecipeFlow flow() {
        return flow == null ? RecipeFlow.NONE : flow;
    }

    public void setFlow(RecipeFlow value) {
        flow = value == null ? RecipeFlow.NONE : value;
    }

    // ---------------------------------------------------------------------------------------------
    // Viewer transfer
    // ---------------------------------------------------------------------------------------------

    /**
     * Copies a recipe from the recipe viewer (NEI drag/transfer) into this draft. Keeps the
     * reversed flag; resets the rest. Up to 4 outputs, 18 inputs (empty positions preserved while
     * there are at most 18; duplicates merged and overflow dropped beyond), 2 fluids.
     */
    public void applyViewer(List<ItemStack> outputs, List<ItemStack> inputs, List<FluidStack> fluids) {
        boolean keepReversed = reversed;
        clear();
        reversed = keepReversed;
        if (outputs != null) {
            int outIndex = 0;
            for (ItemStack stack : outputs) {
                if (outIndex >= 4) {
                    break;
                }
                if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
                    continue;
                }
                ItemKey key = ItemKey.of(stack);
                if (key == null) {
                    continue;
                }
                int count = clamp(stack.stackSize, 1, 9999);
                if (outIndex == 0) {
                    setMain(key, count);
                } else if (outIndex - 1 < MAX_BYPRODUCTS) {
                    setByproduct(outIndex - 1, key, count, RecipeByproduct.FULL_CHANCE);
                }
                outIndex++;
            }
        }
        if (inputs != null) {
            if (inputs.size() <= MAX_INGREDIENTS) {
                for (int i = 0; i < inputs.size(); i++) {
                    ItemStack stack = inputs.get(i);
                    if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
                        continue;
                    }
                    ItemKey key = ItemKey.of(stack);
                    if (key != null) {
                        putIngredient(i, key, clamp(stack.stackSize, 1, 9999), false);
                    }
                }
            } else {
                int free = 0;
                for (ItemStack stack : inputs) {
                    if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
                        continue;
                    }
                    ItemKey key = ItemKey.of(stack);
                    if (key == null) {
                        continue;
                    }
                    boolean merged = false;
                    for (int i = 0; i < MAX_INGREDIENTS; i++) {
                        if (items[i] != null && items[i].equals(key)) {
                            counts[i] = clamp(counts[i] + stack.stackSize, 1, 9999);
                            merged = true;
                            break;
                        }
                    }
                    if (merged) {
                        continue;
                    }
                    while (free < MAX_INGREDIENTS && items[free] != null) {
                        free++;
                    }
                    if (free >= MAX_INGREDIENTS) {
                        break;
                    }
                    putIngredient(free, key, clamp(stack.stackSize, 1, 9999), false);
                    free++;
                }
            }
        }
        if (fluids != null) {
            int fluidIndex = 0;
            for (FluidStack stack : fluids) {
                if (fluidIndex >= MAX_FLUIDS) {
                    break;
                }
                if (stack == null || stack.getFluid() == null || stack.amount <= 0) {
                    continue;
                }
                FluidKey key = FluidKey.of(stack.getFluid(), stack.tag);
                if (key != null && putFluid(fluidIndex, key, clamp(stack.amount, 1, RecipeFluid.MAX_AMOUNT))) {
                    fluidIndex++;
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Recipe and NBT conversion
    // ---------------------------------------------------------------------------------------------

    public TaughtRecipe toRecipe(String id, String machineType) {
        if (!usable()) {
            return null;
        }
        List<RecipeIngredient> ingredientList = new ArrayList<RecipeIngredient>();
        for (int i = 0; i < MAX_INGREDIENTS; i++) {
            if (items[i] == null) {
                continue;
            }
            ingredientList.add(new RecipeIngredient(items[i], counts[i], kept[i]));
        }
        List<RecipeFluid> fluidList = new ArrayList<RecipeFluid>();
        for (int i = 0; i < MAX_FLUIDS; i++) {
            if (fluidKeys[i] != null) {
                fluidList.add(new RecipeFluid(fluidKeys[i], fluidAmounts[i]));
            }
        }
        List<RecipeByproduct> byproductList = new ArrayList<RecipeByproduct>();
        for (int i = 0; i < MAX_BYPRODUCTS; i++) {
            if (byproductItems[i] != null) {
                byproductList.add(new RecipeByproduct(byproductItems[i], byproductCounts[i], byproductChances[i]));
            }
        }
        try {
            return new TaughtRecipe(
                id,
                machineType,
                mainItem,
                mainCount,
                ingredientList,
                fluidList,
                byproductList,
                new ArrayList<RecipeFluid>(fluidOutputs),
                reversed,
                null,
                null,
                -1,
                -1,
                0,
                flow());
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /** NBT payload matching {@link RecipeNbt}; usable even without a complete recipe. */
    public NBTTagCompound toTag(String id, String machineType) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("id", id == null ? "" : id);
        tag.setString("machine", machineType == null ? "" : machineType);
        tag.setInteger("outCount", mainItem == null ? 0 : mainCount);
        if (mainItem != null) {
            tag.setTag("output", RecipeNbt.writeKey(mainItem));
        }
        NBTTagList inputs = new NBTTagList();
        for (int i = 0; i < MAX_INGREDIENTS; i++) {
            if (items[i] == null) {
                continue;
            }
            NBTTagCompound one = new NBTTagCompound();
            one.setTag("item", RecipeNbt.writeKey(items[i]));
            one.setInteger("count", kept[i] ? 1 : counts[i]);
            one.setBoolean("tool", kept[i]);
            one.setInteger("slot", i);
            inputs.appendTag(one);
        }
        tag.setTag("inputs", inputs);
        NBTTagList fluids = new NBTTagList();
        for (int i = 0; i < MAX_FLUIDS; i++) {
            if (fluidKeys[i] == null) {
                continue;
            }
            String name = FluidNames.nameOf(fluidKeys[i].getFluid());
            if (name == null) {
                continue;
            }
            NBTTagCompound one = new NBTTagCompound();
            one.setString("name", name);
            one.setInteger("amount", fluidAmounts[i]);
            one.setInteger("slot", i);
            fluids.appendTag(one);
        }
        tag.setTag("fluids", fluids);
        if (!fluidOutputs.isEmpty()) {
            NBTTagList given = new NBTTagList();
            for (RecipeFluid fluid : fluidOutputs) {
                String name = FluidNames.nameOf(
                    fluid.fluid()
                        .getFluid());
                if (name != null) {
                    NBTTagCompound one = new NBTTagCompound();
                    one.setString("name", name);
                    one.setInteger("amount", fluid.amount());
                    given.appendTag(one);
                }
            }
            tag.setTag("outFluids", given);
        }
        NBTTagList byproducts = new NBTTagList();
        for (int i = 0; i < MAX_BYPRODUCTS; i++) {
            if (byproductItems[i] == null) {
                continue;
            }
            NBTTagCompound one = new NBTTagCompound();
            one.setTag("item", RecipeNbt.writeKey(byproductItems[i]));
            one.setInteger("count", byproductCounts[i]);
            one.setInteger("chance", byproductChances[i]);
            byproducts.appendTag(one);
        }
        tag.setTag("byproducts", byproducts);
        tag.setBoolean("reversed", reversed);
        if (flow() != null && !flow().isDefault()) {
            tag.setTag("flow", flow().writeToNBT());
        }
        return tag;
    }

    public void loadTag(NBTTagCompound tag, String machineType) {
        clear();
        if (tag == null) {
            return;
        }
        ItemKey output = RecipeNbt.readKey(tag.getCompoundTag("output"));
        if (output != null) {
            mainItem = output;
            mainCount = clamp(tag.getInteger("outCount"), 1, 9999);
        }
        NBTTagList inputs = tag.getTagList("inputs", 10);
        for (int i = 0; i < inputs.tagCount() && i < MAX_INGREDIENTS; i++) {
            NBTTagCompound one = inputs.getCompoundTagAt(i);
            if (one == null) {
                continue;
            }
            ItemKey key = RecipeNbt.readKey(one.getCompoundTag("item"));
            if (key != null) {
                int slot = one.hasKey("slot") ? clamp(one.getInteger("slot"), 0, MAX_INGREDIENTS - 1) : i;
                int count = clamp(one.getInteger("count"), 1, 9999);
                putIngredient(slot, key, count, one.getBoolean("tool"));
            }
        }
        NBTTagList fluids = tag.getTagList("fluids", 10);
        for (int i = 0; i < fluids.tagCount() && i < MAX_FLUIDS; i++) {
            NBTTagCompound one = fluids.getCompoundTagAt(i);
            if (one != null) {
                int slot = one.hasKey("slot") ? clamp(one.getInteger("slot"), 0, MAX_FLUIDS - 1) : i;
                net.minecraftforge.fluids.Fluid fluid = FluidNames.byName(one.getString("name"));
                if (fluid != null) {
                    putFluid(
                        slot,
                        FluidKey.of(fluid, null),
                        clamp(one.getInteger("amount"), 1, RecipeFluid.MAX_AMOUNT));
                }
            }
        }
        NBTTagList given = tag.getTagList("outFluids", 10);
        for (int i = 0; i < given.tagCount(); i++) {
            NBTTagCompound one = given.getCompoundTagAt(i);
            net.minecraftforge.fluids.Fluid fluid = FluidNames.byName(one.getString("name"));
            if (fluid != null) {
                addFluidOutput(FluidKey.of(fluid, null), one.getInteger("amount"));
            }
        }
        NBTTagList byproducts = tag.getTagList("byproducts", 10);
        for (int i = 0; i < byproducts.tagCount() && i < MAX_BYPRODUCTS; i++) {
            NBTTagCompound one = byproducts.getCompoundTagAt(i);
            if (one == null) {
                continue;
            }
            ItemKey key = RecipeNbt.readKey(one.getCompoundTag("item"));
            if (key != null) {
                setByproduct(
                    i,
                    key,
                    clamp(one.getInteger("count"), 1, 9999),
                    clamp(one.getInteger("chance"), 0, RecipeByproduct.FULL_CHANCE));
            }
        }
        reversed = tag.getBoolean("reversed");
        flow = tag.hasKey("flow", 10) ? RecipeFlow.readFromNBT(tag.getCompoundTag("flow")) : RecipeFlow.NONE;
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }
}
