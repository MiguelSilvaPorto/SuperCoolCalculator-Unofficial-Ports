/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server side checks and clamping for player-taught recipes, adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), network/CustomRecipe.java decode rules and CustomRecipePayload checks.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fluids.Fluid;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.RecipeFlow;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Pure validation of a recipe payload: never trusts the client, clamps every field. */
public final class CustomRecipeValidator {

    public static final int MAX_INPUTS = 18;
    public static final int MAX_FLUIDS = 2;
    public static final int MAX_FLUID_OUTPUTS = 4;
    public static final int MAX_BYPRODUCTS = 3;
    public static final int MAX_ITEMS = 9999;
    public static final int MAX_NAME = 64;
    public static final double MAX_DISTANCE_SQ = 144.0D;

    private CustomRecipeValidator() {}

    public static boolean validSlot(SccTier tier, int slot) {
        return slot >= 0 && slot < RecipeBook.slotsFor(tier);
    }

    public static boolean inReach(double distanceSq) {
        return distanceSq <= MAX_DISTANCE_SQ;
    }

    /**
     * Turns a client payload into a recipe. Invalid entries are skipped, counts and chances are
     * clamped, lists are capped at 18/2/3; returns null when no output or no ingredient remains.
     */
    public static TaughtRecipe sanitize(NBTTagCompound tag, SccTier tier, int slot, String machineType) {
        if (tag == null || tag.hasNoTags()) {
            return null;
        }
        if (tier != null && !validSlot(tier, slot)) {
            return null;
        }
        ItemKey output = RecipeNbt.readKey(tag.getCompoundTag("output"));
        if (output == null) {
            return null;
        }
        int outCount = clamp(tag.getInteger("outCount"), 1, MAX_ITEMS);
        List<RecipeIngredient> ingredients = new ArrayList<RecipeIngredient>();
        List<Integer> ingredientSlots = new ArrayList<Integer>();
        NBTTagList inputs = tag.getTagList("inputs", 10);
        for (int i = 0; i < inputs.tagCount() && ingredients.size() < MAX_INPUTS; i++) {
            NBTTagCompound one = inputs.getCompoundTagAt(i);
            if (one == null) {
                continue;
            }
            ItemKey key = RecipeNbt.readKey(one.getCompoundTag("item"));
            int count = one.getInteger("count");
            if (key == null || count <= 0) {
                continue;
            }
            boolean tool = one.getBoolean("tool");
            ingredientSlots
                .add(Integer.valueOf(one.hasKey("slot") ? clamp(one.getInteger("slot"), 0, MAX_INPUTS - 1) : i));
            ingredients.add(new RecipeIngredient(key, tool ? 1 : clamp(count, 1, MAX_ITEMS), tool));
        }
        List<Integer> fluidSlots = new ArrayList<Integer>();
        List<RecipeFluid> fluids = readFluids(tag.getTagList("fluids", 10), MAX_FLUIDS, fluidSlots);
        List<RecipeFluid> fluidOutputs = readFluids(tag.getTagList("outFluids", 10), MAX_FLUID_OUTPUTS);
        if (ingredients.isEmpty() && fluids.isEmpty()) {
            return null;
        }
        List<RecipeByproduct> byproducts = new ArrayList<RecipeByproduct>();
        NBTTagList byproductList = tag.getTagList("byproducts", 10);
        for (int i = 0; i < byproductList.tagCount() && byproducts.size() < MAX_BYPRODUCTS; i++) {
            NBTTagCompound one = byproductList.getCompoundTagAt(i);
            if (one == null) {
                continue;
            }
            ItemKey key = RecipeNbt.readKey(one.getCompoundTag("item"));
            int count = one.getInteger("count");
            if (key == null || count <= 0) {
                continue;
            }
            int chance = clamp(
                one.hasKey("chance") ? one.getInteger("chance") : RecipeByproduct.FULL_CHANCE,
                0,
                RecipeByproduct.FULL_CHANCE);
            byproducts.add(new RecipeByproduct(key, clamp(count, 1, RecipeByproduct.MAX_COUNT), chance));
        }
        String id = "custom:" + slot;
        String machine = machineType == null || machineType.trim()
            .isEmpty() ? tag.getString("machine") : machineType;
        if (machine == null || machine.trim()
            .isEmpty()) {
            machine = TaughtRecipe.ANY_MACHINE;
        }
        RecipeFlow flow = tag.hasKey("flow", 10) ? RecipeFlow.readFromNBT(tag.getCompoundTag("flow")) : RecipeFlow.NONE;
        if (!flow.isDefault()) {
            flow = flow.remap(ingredientSlots, fluidSlots);
        }
        try {
            return new TaughtRecipe(
                id,
                machine,
                output,
                outCount,
                ingredients,
                fluids,
                byproducts,
                fluidOutputs,
                tag.getBoolean("reversed"),
                null,
                null,
                -1,
                -1,
                0,
                flow);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static List<RecipeFluid> readFluids(NBTTagList list, int limit) {
        return readFluids(list, limit, null);
    }

    private static List<RecipeFluid> readFluids(NBTTagList list, int limit, List<Integer> slots) {
        List<RecipeFluid> fluids = new ArrayList<RecipeFluid>();
        for (int i = 0; i < list.tagCount() && fluids.size() < limit; i++) {
            NBTTagCompound one = list.getCompoundTagAt(i);
            if (one == null) {
                continue;
            }
            String name = one.getString("name");
            Fluid fluid = FluidNames.byName(name);
            int amount = one.getInteger("amount");
            if (fluid == null || amount <= 0) {
                continue;
            }
            if (slots != null) {
                slots.add(Integer.valueOf(one.hasKey("slot") ? clamp(one.getInteger("slot"), 0, MAX_FLUIDS - 1) : i));
            }
            fluids.add(
                new RecipeFluid(
                    FluidKey.of(fluid, null),
                    clamp(amount, RecipeFluid.MIN_AMOUNT, RecipeFluid.MAX_AMOUNT)));
        }
        return fluids;
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }
}
