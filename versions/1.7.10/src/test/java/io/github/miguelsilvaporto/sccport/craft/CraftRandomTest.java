package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.contents;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class CraftRandomTest {

    private static final long SEED = 20261226L;

    @Test
    void thousandRandomPlansConserveEveryItemContainerFluidAndMb() {
        Random random = new Random(SEED);
        int possiblePlans = 0;
        int impossiblePlans = 0;
        int fluidUsedPlans = 0;
        int missingFluidPlans = 0;
        int containerReturnedPlans = 0;

        for (int caseIndex = 0; caseIndex < 1000; caseIndex++) {
            Scenario scenario = Scenario.generate(random, caseIndex);
            long amount = 1L + random.nextInt(4);
            ItemStack targetStack = scenario.target.copy();
            targetStack.stackSize = 1;

            CraftPlan plan = CraftPlanner
                .plan(targetStack, amount, scenario.stock, scenario.source, scenario.fluidStore, scenario.option);

            if (!plan.isPossible()) {
                impossiblePlans++;
                if (!plan.getMissingFluids()
                    .isEmpty()) {
                    missingFluidPlans++;
                }
                assertFalse(plan.isPossible());
                if (plan.getProblem() == PlanProblem.NONE) {
                    assertTrue(plan.hasMissing(), "impossible without missing or problem at case " + caseIndex);
                } else {
                    assertTrue(
                        plan.getSteps()
                            .isEmpty(),
                        "a limit plan has no partial steps at case " + caseIndex);
                }
                TestInventory inventory = scenario.inventory();
                Map<ItemKey, Long> beforeItems = contents(inventory);
                Map<FluidKey, Long> beforeFluid = scenario.fluidStore.snapshot();
                ExecutionResult result = CraftExecutor
                    .execute(plan, CraftTestUtil.inventories(inventory), scenario.fluidStore);
                assertFalse(result.isSuccess());
                assertEquals(beforeItems, contents(inventory), "failed execute changed items at case " + caseIndex);
                assertEquals(
                    beforeFluid,
                    scenario.fluidStore.snapshot(),
                    "failed execute changed fluid at case " + caseIndex);
                continue;
            }

            possiblePlans++;
            if (!plan.getFluidUsed()
                .isEmpty()) {
                fluidUsedPlans++;
            }
            Map<ItemKey, Long> expected = new LinkedHashMap<ItemKey, Long>(scenario.stock);
            normalize(expected);
            Map<FluidKey, Long> expectedFluid = scenario.fluidStore.snapshot();
            Map<FluidKey, Long> fluidFromSteps = new LinkedHashMap<FluidKey, Long>();

            for (CraftStep step : plan.getSteps()) {
                assertTrue(step.getTimes() > 0L, "non-positive times at case " + caseIndex);
                for (Map.Entry<ItemKey, Long> used : step.getItemsUsed()
                    .entrySet()) {
                    long count = used.getValue()
                        .longValue();
                    long current = countOf(expected, used.getKey());
                    assertTrue(
                        current >= count,
                        "case " + caseIndex
                            + " used "
                            + count
                            + " of "
                            + used.getKey()
                            + " but only "
                            + current
                            + " planned");
                    put(expected, used.getKey(), current - count);
                    ItemStack usedStack = used.getKey()
                        .toStack(1);
                    boolean syntheticEmptyContainer = usedStack.getItem() instanceof TestItems.FluidTestItem
                        && ((TestItems.FluidTestItem) usedStack.getItem()).getFluid(usedStack) == null;
                    if (!syntheticEmptyContainer) {
                        ItemStack remainder = ToolLogic.containerItem(usedStack);
                        if (remainder != null) {
                            ItemKey remainderKey = ItemKey.of(remainder);
                            put(expected, remainderKey, countOf(expected, remainderKey) + count);
                            containerReturnedPlans++;
                        }
                    }
                }
                ItemKey outputKey = step.getRecipe()
                    .getOutputKey();
                long produced = Math.multiplyExact(
                    step.getRecipe()
                        .getOutputCount(),
                    step.getTimes());
                put(expected, outputKey, countOf(expected, outputKey) + produced);
                for (Map.Entry<FluidKey, Long> fluid : step.getFluidUsed()
                    .entrySet()) {
                    long count = fluid.getValue()
                        .longValue();
                    putFluid(fluidFromSteps, fluid.getKey(), countOfFluid(fluidFromSteps, fluid.getKey()) + count);
                    putFluid(expectedFluid, fluid.getKey(), countOfFluid(expectedFluid, fluid.getKey()) - count);
                }
            }
            normalize(expected);
            normalizeFluid(expectedFluid);
            assertEquals(plan.getFluidUsed(), fluidFromSteps, "step fluid totals differ at case " + caseIndex);

            TestInventory inventory = scenario.inventory();
            ExecutionResult result = CraftExecutor
                .execute(plan, CraftTestUtil.inventories(inventory), scenario.fluidStore);
            assertTrue(result.isSuccess(), "case " + caseIndex + ": " + result.getReason());
            assertEquals(expected, contents(inventory), "item counts differ at case " + caseIndex);
            assertEquals(expectedFluid, scenario.fluidStore.snapshot(), "fluid differs at case " + caseIndex);
        }

        assertTrue(possiblePlans > 100, "too few possible random plans: " + possiblePlans);
        assertTrue(impossiblePlans > 100, "too few impossible random plans: " + impossiblePlans);
        assertTrue(fluidUsedPlans > 20, "too few plans using fluid: " + fluidUsedPlans);
        assertTrue(missingFluidPlans > 10, "too few plans missing fluid: " + missingFluidPlans);
        assertTrue(containerReturnedPlans > 20, "too few container returns: " + containerReturnedPlans);
    }

    private static Map<ItemKey, Long> normalize(Map<ItemKey, Long> map) {
        for (java.util.Iterator<Map.Entry<ItemKey, Long>> it = map.entrySet()
            .iterator(); it.hasNext();) {
            Map.Entry<ItemKey, Long> entry = it.next();
            if (entry.getValue() == null || entry.getValue()
                .longValue() <= 0L) {
                it.remove();
            }
        }
        return map;
    }

    private static void normalizeFluid(Map<FluidKey, Long> map) {
        for (java.util.Iterator<Map.Entry<FluidKey, Long>> it = map.entrySet()
            .iterator(); it.hasNext();) {
            Map.Entry<FluidKey, Long> entry = it.next();
            if (entry.getValue() == null || entry.getValue()
                .longValue() <= 0L) {
                it.remove();
            }
        }
    }

    private static long countOf(Map<ItemKey, Long> map, ItemKey key) {
        Long value = map.get(key);
        return value == null ? 0L : value.longValue();
    }

    private static long countOfFluid(Map<FluidKey, Long> map, FluidKey key) {
        Long value = map.get(key);
        return value == null ? 0L : value.longValue();
    }

    private static void put(Map<ItemKey, Long> map, ItemKey key, long value) {
        if (value > 0L) {
            map.put(key, Long.valueOf(value));
        } else {
            map.remove(key);
        }
    }

    private static void putFluid(Map<FluidKey, Long> map, FluidKey key, long value) {
        if (value > 0L) {
            map.put(key, Long.valueOf(value));
        } else {
            map.remove(key);
        }
    }

    private static final class Scenario {

        final TestRecipeSource source = new TestRecipeSource();
        final Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        final MapFluidStore fluidStore = new MapFluidStore();
        final ItemStack target;
        final FluidOption option;

        private Scenario(ItemStack target, FluidOption option) {
            this.target = target;
            this.option = option;
        }

        TestInventory inventory() {
            int slots = 20;
            for (Map.Entry<ItemKey, Long> entry : stock.entrySet()) {
                ItemStack prototype = entry.getKey()
                    .toStack(1);
                int max = Math.max(1, prototype.getMaxStackSize());
                slots += (int) ((entry.getValue()
                    .longValue() + max
                    - 1L) / max);
            }
            TestInventory inventory = new TestInventory(slots);
            int slot = 0;
            for (Map.Entry<ItemKey, Long> entry : stock.entrySet()) {
                ItemStack prototype = entry.getKey()
                    .toStack(1);
                int max = Math.max(1, prototype.getMaxStackSize());
                long remaining = entry.getValue()
                    .longValue();
                while (remaining > 0L) {
                    int chunk = (int) Math.min(remaining, (long) max);
                    ItemStack stack = entry.getKey()
                        .toStack(chunk);
                    inventory.put(slot++, stack);
                    remaining -= chunk;
                }
            }
            return inventory;
        }

        static Scenario generate(Random random, int index) {
            List<ItemStack> raw = new ArrayList<ItemStack>();
            for (int i = 0; i < 4; i++) {
                raw.add(new ItemStack(TestItems.item(), 1, 0));
            }
            Item sharedVariant = TestItems.item();
            raw.add(new ItemStack(sharedVariant, 1, 0));
            raw.add(new ItemStack(sharedVariant, 1, 1));
            ItemStack taggedRaw = new ItemStack(TestItems.item(), 1, 0);
            taggedRaw.stackTagCompound = new NBTTagCompound();
            taggedRaw.stackTagCompound.setInteger("tier", 1);
            raw.add(taggedRaw);
            Item catalyst = TestItems.item();
            Item emptyCatalyst = TestItems.item();
            catalyst.setContainerItem(emptyCatalyst);
            raw.add(new ItemStack(catalyst, 1, 0));

            Fluid directFluid = new Fluid("random_direct_fluid_" + index);
            Fluid consumingFluid = new Fluid("random_consuming_fluid_" + index);
            TestItems.FluidTestItem directContainer = new TestItems.FluidTestItem(directFluid, 1000, true);
            TestItems.FluidTestItem consumingContainer = new TestItems.FluidTestItem(consumingFluid, 1000, false);
            NBTTagCompound specialTag = new NBTTagCompound();
            specialTag.setString("kind", "special_" + index);
            ItemStack directPlain = directContainer.filled(1000, null);
            ItemStack directTagged = directContainer.filled(1000, specialTag);
            ItemStack consumingFilled = consumingContainer.filled(1000, null);
            List<ItemStack> fluidInputs = Arrays.asList(directPlain, directTagged, consumingFilled);

            List<ItemStack> pool = new ArrayList<ItemStack>(raw);
            pool.addAll(fluidInputs);
            List<ItemStack> intermediates = new ArrayList<ItemStack>();
            List<CraftRecipe> generatedRecipes = new ArrayList<CraftRecipe>();
            for (int i = 0; i < 8; i++) {
                Item item = TestItems.item();
                ItemStack template = new ItemStack(item, 1, 0);
                if (i % 3 == 1) {
                    template.setItemDamage(2);
                }
                if (i % 4 == 2) {
                    template.stackTagCompound = new NBTTagCompound();
                    template.stackTagCompound.setInteger("v", i);
                }
                intermediates.add(template);
                int recipeCount = random.nextInt(4) == 0 ? 2 : 1;
                for (int r = 0; r < recipeCount; r++) {
                    int ingredientSlots = 1 + random.nextInt(3);
                    List<Ingredient> ingredients = new ArrayList<Ingredient>();
                    for (int slot = 0; slot < ingredientSlots; slot++) {
                        boolean forceFluid = r == 0 && (i == 1 || i == 4) && slot == 0;
                        boolean forceCatalyst = r == 0 && i == 6 && slot == 0;
                        if (forceFluid) {
                            ItemStack filled = fluidInputs.get(random.nextInt(fluidInputs.size()));
                            ingredients.add(Ingredient.of(filled));
                        } else if (forceCatalyst) {
                            ingredients.add(Ingredient.of(new ItemStack(catalyst, 1, 0)));
                        } else if (!pool.isEmpty() && random.nextInt(5) == 0) {
                            List<ItemStack> accepted = new ArrayList<ItemStack>();
                            accepted.add(pool.get(random.nextInt(pool.size())));
                            if (pool.size() > 1) {
                                ItemStack second = pool.get(random.nextInt(pool.size()));
                                if (ItemKey.of(second)
                                    .equals(ItemKey.of(accepted.get(0)))) {
                                    second = pool.get((pool.size() - 1));
                                }
                                if (!ItemKey.of(second)
                                    .equals(ItemKey.of(accepted.get(0)))) {
                                    accepted.add(second);
                                }
                            }
                            ingredients.add(Ingredient.of(accepted));
                        } else if (random.nextInt(8) == 0 && !fluidInputs.isEmpty()) {
                            ingredients.add(Ingredient.of(fluidInputs.get(random.nextInt(fluidInputs.size()))));
                        } else {
                            ingredients.add(Ingredient.of(pool.get(random.nextInt(pool.size()))));
                        }
                    }
                    ItemStack output = template.copy();
                    output.stackSize = 1 + random.nextInt(3);
                    CraftRecipe recipe = CraftRecipe.of(output, ingredients);
                    // Add after building so this recipe cannot refer to its own output (DAG).
                    generatedRecipes.add(recipe);
                }
                pool.add(template);
            }
            Scenario scenario = new Scenario(
                intermediates.get(random.nextInt(intermediates.size()))
                    .copy(),
                FluidOption.values()[random.nextInt(FluidOption.values().length)]);
            for (CraftRecipe recipe : generatedRecipes) {
                scenario.source.add(recipe);
            }
            for (ItemStack rawStack : raw) {
                int count = random.nextInt(4) == 0 ? 0 : 1 + random.nextInt(12);
                if (count > 0) {
                    addStock(scenario.stock, rawStack, count);
                }
            }
            for (ItemStack fluidInput : fluidInputs) {
                int count = random.nextInt(3) == 0 ? 1 + random.nextInt(2) : 0;
                if (count > 0) {
                    addStock(scenario.stock, fluidInput, count);
                }
            }
            int emptyDirect = random.nextInt(3) == 0 ? 1 + random.nextInt(2) : 0;
            int emptyConsuming = random.nextInt(3) == 0 ? 1 + random.nextInt(2) : 0;
            if (emptyDirect > 0) {
                addStock(scenario.stock, directContainer.emptyStack(), emptyDirect);
            }
            if (emptyConsuming > 0) {
                addStock(scenario.stock, consumingContainer.emptyStack(), emptyConsuming);
            }
            FluidKey keyDirectPlain = FluidKey.of(TestFluids.stack(directFluid, 1000, null));
            FluidKey keyDirectTagged = FluidKey.of(TestFluids.stack(directFluid, 1000, specialTag));
            FluidKey keyConsuming = FluidKey.of(TestFluids.stack(consumingFluid, 1000, null));
            scenario.fluidStore.set(keyDirectPlain, random.nextInt(5) * 1000L)
                .set(keyDirectTagged, random.nextInt(3) == 0 ? 1000L : 0L)
                .set(keyConsuming, random.nextInt(4) * 1000L);
            return scenario;
        }

        private static void addStock(Map<ItemKey, Long> stock, ItemStack prototype, long amount) {
            ItemKey key = ItemKey.of(prototype);
            Long current = stock.get(key);
            stock.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + amount));
        }
    }
}
