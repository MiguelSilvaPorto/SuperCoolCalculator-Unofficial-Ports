package io.github.miguelsilvaporto.sccport.real;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.processing.RecipeByproduct;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Carries a plan out step by step on a copy of the stock, without asking the planner anything. What
 * a plan says is missing is put into the storage first, so an incomplete plan can be checked too.
 */
public final class PlanChecker {

    private final Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
    private final Map<FluidKey, Long> fluids = new HashMap<FluidKey, Long>();
    private final Map<FluidKey, Long> producedFluids = new HashMap<FluidKey, Long>();
    private final CraftPlan plan;
    private final FluidStore stored;

    private PlanChecker(CraftPlan plan, Map<ItemKey, Long> stock, FluidStore stored) {
        this.plan = plan;
        this.stored = stored;
        items.putAll(stock);
        for (Map.Entry<ItemKey, Long> entry : plan.getMissingItems()
            .entrySet()) {
            add(entry.getKey(), entry.getValue());
        }
    }

    /** The first thing that is wrong with the plan, or null. */
    public static String check(CraftPlan plan, long amount, Map<ItemKey, Long> stock, FluidStore stored,
        PlanEnvironment environment) {
        return new PlanChecker(plan, stock, stored).run(amount, environment);
    }

    private String run(long amount, PlanEnvironment environment) {
        ItemKey target = plan.getTargetKey();
        long before = count(target);
        for (CraftStep step : plan.getSteps()) {
            CraftRecipe recipe = step.getRecipe();
            if (recipe.isMachineRecipe() && !environment.canRunMachine(recipe.getMachineType())) {
                return "no machine for " + step;
            }
            String wrong = fits(step);
            if (wrong != null) {
                return wrong + " in " + step;
            }
            for (Map.Entry<ItemKey, Long> used : step.getItemsUsed()
                .entrySet()) {
                if (count(used.getKey()) < used.getValue()) {
                    return "only " + count(used.getKey()) + " of " + used + " in " + step;
                }
                add(used.getKey(), -used.getValue());
            }
            for (Ingredient tool : recipe.getTools()) {
                if (!holds(tool)) {
                    return "no kept tool for " + step;
                }
            }
            for (int slot = 0; slot < recipe.getIngredients()
                .size()
                && !step.getToolUses()
                    .isEmpty(); slot++) {
                Ingredient ingredient = recipe.getIngredients()
                    .get(slot);
                if (ingredient.isToolTemplate() && !holds(ingredient)) {
                    return "no tool for slot " + slot + " of " + step;
                }
            }
            if (recipe.getOutputKey() != null) {
                add(recipe.getOutputKey(), step.getTimes() * (long) recipe.getOutputCount());
            }
            for (net.minecraft.item.ItemStack leftover : recipe.getLeftovers()) {
                if (leftover == null || leftover.getItem() == null || leftover.stackSize <= 0) {
                    continue;
                }
                ItemKey key = ItemKey.of(leftover);
                if (key != null) {
                    add(key, step.getTimes() * (long) leftover.stackSize);
                }
            }
            for (CraftRecipe.ItemOutput extra : recipe.getChanceOutputs()) {
                if (extra != null && extra.getChance() >= RecipeByproduct.FULL_CHANCE) {
                    add(extra.getItem(), step.getTimes() * (long) extra.getCount());
                }
            }
            for (Map.Entry<FluidKey, Long> fluid : step.getFluidUsed()
                .entrySet()) {
                Long used = fluids.get(fluid.getKey());
                fluids.put(fluid.getKey(), (used == null ? 0L : used) + fluid.getValue());
            }
            for (Map.Entry<FluidKey, Long> fluid : recipe.getFluidOutputs()
                .entrySet()) {
                if (fluid.getKey() == null || fluid.getValue() == null) {
                    continue;
                }
                Long added = producedFluids.get(fluid.getKey());
                long fluidAmount = Math.multiplyExact(
                    fluid.getValue()
                        .longValue(),
                    step.getTimes());
                producedFluids
                    .put(fluid.getKey(), Long.valueOf((added == null ? 0L : added.longValue()) + fluidAmount));
            }
        }
        for (Map.Entry<FluidKey, Long> fluid : fluids.entrySet()) {
            long produced = producedFluids.containsKey(fluid.getKey()) ? producedFluids.get(fluid.getKey())
                .longValue() : 0L;
            if (fluid.getValue() > stored.getAmount(fluid.getKey()) + produced) {
                return "too little of " + fluid;
            }
        }
        long gained = count(target) - before;
        return gained >= amount ? null : "gives only " + gained;
    }

    /**
     * Every slot of every run is paid by an accepted consumed item or by a tool use, and nothing
     * else is taken. A slot that accepts both a single-use item and a real tool is flexible: the
     * planner may pay it with either.
     */
    private static String fits(CraftStep step) {
        Map<ItemKey, Long> left = new LinkedHashMap<ItemKey, Long>(step.getItemsUsed());
        List<Ingredient> slots = step.getRecipe()
            .getIngredients();
        long flexible = 0L;
        long fixed = 0L;
        for (Ingredient slot : slots) {
            if (slot.isToolTemplate()) {
                flexible += step.getTimes();
            } else {
                fixed += step.getTimes();
                boolean accepted = false;
                for (ItemKey key : left.keySet()) {
                    accepted |= slot.matches(key.toStack(1));
                }
                if (!accepted) {
                    return "slot " + slot.getAccepted() + " is not paid";
                }
            }
        }
        long used = 0L;
        for (Map.Entry<ItemKey, Long> entry : left.entrySet()) {
            used += entry.getValue();
            boolean wanted = false;
            for (Ingredient slot : slots) {
                wanted |= slot.matches(
                    entry.getKey()
                        .toStack(1));
            }
            if (!wanted) {
                return entry + " is not part of the recipe";
            }
        }
        long tools = 0L;
        for (Long count : step.getToolUses()
            .values()) {
            tools += count == null ? 0L : count.longValue();
        }
        if (tools > flexible) {
            return tools + " tool uses for " + flexible + " tool slots";
        }
        if (used < fixed) {
            return "only " + used + " consumed items for " + fixed + " fixed slots";
        }
        long total = used + tools;
        long expected = (long) slots.size() * step.getTimes();
        return total == expected ? null : total + " slot payments instead of " + expected;
    }

    private boolean holds(Ingredient tool) {
        for (Map.Entry<ItemKey, Long> entry : items.entrySet()) {
            if (entry.getValue() > 0L && tool.matches(
                entry.getKey()
                    .toStack(1))) {
                return true;
            }
        }
        return false;
    }

    private long count(ItemKey key) {
        Long value = items.get(key);
        return value == null ? 0L : value;
    }

    private void add(ItemKey key, long amount) {
        items.put(key, count(key) + amount);
    }
}
