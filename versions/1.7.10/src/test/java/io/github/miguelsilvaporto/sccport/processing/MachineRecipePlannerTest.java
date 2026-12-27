package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.tool;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.order.OrderPlanning;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** CraftPlanner uses taught machine recipes: furnace, any inventory machine, tools, self-consuming. */
class MachineRecipePlannerTest {

    private static TaughtRecipe recipe(String id, String machineType, Item out, int outCount, Item... inputs) {
        List<RecipeIngredient> list = new java.util.ArrayList<RecipeIngredient>();
        for (Item input : inputs) {
            list.add(new RecipeIngredient(key(input), 1, false));
        }
        return new TaughtRecipe(id, machineType, key(out), outCount, list);
    }

    private static MachineRecipeSource source(TaughtRecipe... recipes) {
        return new MachineRecipeSource(RecipeSource.empty(), Arrays.asList(recipes));
    }

    private static CraftRecipe cast(TaughtRecipe recipe) {
        CraftRecipe converted = MachineRecipes.toCraftRecipe(recipe);
        assertNotNull(converted);
        return converted;
    }

    @Test
    void machineRecipeCarriesMachineTypeToolsAndSelfConsumingGain() {
        Item ingot = item("ingot");
        Item plate = item("plate");
        Item press = tool("press");
        TaughtRecipe taught = new TaughtRecipe(
            "press",
            "test:press",
            key(plate),
            1,
            Arrays.asList(new RecipeIngredient(key(ingot), 1, false), RecipeIngredient.tool(key(press))));
        CraftRecipe converted = cast(taught);
        assertTrue(converted.isMachineRecipe());
        assertEquals("test:press", converted.getMachineType());
        assertEquals(
            1,
            converted.getTools()
                .size());
        assertTrue(
            converted.getTools()
                .get(0)
                .matches(stack(press, 1)));
        assertEquals(
            1,
            converted.getIngredients()
                .size());
        assertTrue(
            converted.getIngredients()
                .get(0)
                .matches(stack(ingot, 1)));
        assertFalse(converted.isSelfConsuming());
        assertEquals(1L, converted.netGainPerRun());

        Item potato = item("potato");
        Item poison = item("poison");
        TaughtRecipe self = new TaughtRecipe(
            "self",
            "test:potato",
            key(potato),
            4,
            Arrays.asList(new RecipeIngredient(key(potato), 1, false), new RecipeIngredient(key(poison), 1, false)));
        CraftRecipe selfRecipe = cast(self);
        assertTrue(selfRecipe.isSelfConsuming());
        assertEquals(1L, selfRecipe.selfConsumedPerRun());
        assertEquals(3L, selfRecipe.netGainPerRun());
        TaughtRecipe back = MachineRecipes.fromCraftRecipe(selfRecipe);
        assertNotNull(back);
        assertEquals("test:potato", back.machineType());
        assertEquals(key(potato), back.output());
        assertEquals(4, back.outputCount());
        assertEquals(1L, back.consumedPerRun(key(potato)));
        assertEquals(1L, back.consumedPerRun(key(poison)));
    }

    @Test
    void toolNeverConsumedInPlannerAndMachineHeldToolCountsAsAvailable() {
        Item ingot = item("ingot");
        Item plate = item("plate");
        Item press = tool("press");
        TaughtRecipe taught = new TaughtRecipe(
            "press",
            "test:press",
            key(plate),
            1,
            Arrays.asList(new RecipeIngredient(key(ingot), 1, false), RecipeIngredient.tool(key(press))));
        MachineRecipeSource source = source(taught);
        Map<ItemKey, Long> noPress = new LinkedHashMap<ItemKey, Long>();
        noPress.put(key(ingot), 2L);
        CraftPlan missingTool = CraftPlanner
            .plan(stack(plate, 1), 2, noPress, source, FluidStore.empty(), FluidOption.AUTO);
        assertFalse(missingTool.isPossible());
        assertTrue(
            missingTool.getMissingItems()
                .containsKey(key(press)));

        Map<ItemKey, Long> withPress = new LinkedHashMap<ItemKey, Long>(noPress);
        withPress.put(key(press), 1L);
        CraftPlan fromStock = CraftPlanner
            .plan(stack(plate, 1), 2, withPress, source, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(fromStock.isPossible());
        assertEquals(
            1,
            fromStock.getSteps()
                .size());
        CraftStep step = fromStock.getSteps()
            .get(0);
        assertEquals(2L, step.getTimes());
        assertEquals(
            "test:press",
            step.getRecipe()
                .getMachineType());
        assertEquals(
            2L,
            fromStock.getItemsTaken()
                .get(key(ingot))
                .longValue());
        assertFalse(
            fromStock.getItemsTaken()
                .containsKey(key(press)),
            "kept tool is not consumed");
        assertEquals(
            2L,
            fromStock.getItemsLeft()
                .get(key(plate))
                .longValue());

        // Rule 6 / report 422: the tool already inside the machine counts as available.
        CraftPlan held = CraftPlanner.plan(
            stack(plate, 1),
            2,
            noPress,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.singleton(key(press)));
        assertTrue(held.isPossible());
        assertTrue(
            held.getMissingItems()
                .isEmpty());
        assertEquals(
            1,
            held.getSteps()
                .size());
    }

    @Test
    void selfConsumingMachineRecipeUsesNetGainAndReservesOneSeed() {
        Item potato = item("potato");
        Item poison = item("poison");
        TaughtRecipe self = new TaughtRecipe(
            "self",
            "test:potato",
            key(potato),
            4,
            Arrays.asList(new RecipeIngredient(key(potato), 1, false), new RecipeIngredient(key(poison), 1, false)));
        MachineRecipeSource source = source(self);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(poison), 4L);
        Map<ItemKey, Long> seeds = new LinkedHashMap<ItemKey, Long>();
        seeds.put(key(potato), 1L);

        CraftPlan plan = CraftPlanner.plan(
            stack(potato, 1),
            7,
            stock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            seeds,
            Collections.<ItemKey>emptySet());
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(
            1,
            plan.getSteps()
                .size());
        CraftStep step = plan.getSteps()
            .get(0);
        assertEquals(3L, step.getTimes(), "ceil(7 / net gain 3) = 3 runs, not 7 / 4");
        assertEquals(
            3L,
            plan.getItemsTaken()
                .get(key(poison))
                .longValue());
        assertFalse(
            plan.getItemsTaken()
                .containsKey(key(potato)),
            "seed is reserved, not consumed by the plan");
        assertEquals(
            9L,
            plan.getItemsLeft()
                .get(key(potato))
                .longValue(),
            "3 runs gain 9 net potatoes");
        assertEquals(
            2L,
            plan.getLeftovers()
                .get(key(potato))
                .longValue());

        CraftPlan noSeed = CraftPlanner.plan(stack(potato, 1), 7, stock, source, FluidStore.empty(), FluidOption.AUTO);
        assertFalse(noSeed.isPossible());
        assertTrue(
            noSeed.getMissingItems()
                .containsKey(key(potato)),
            "missing seed names the item");
        assertTrue(
            noSeed.getMissingItems()
                .get(key(potato))
                .longValue() >= 1L);

        // Net gain <= 0 is never used.
        TaughtRecipe noGain = new TaughtRecipe(
            "nogain",
            "test:potato",
            key(potato),
            1,
            Arrays.asList(new RecipeIngredient(key(potato), 1, false), new RecipeIngredient(key(poison), 1, false)));
        MachineRecipeSource noGainSource = source(noGain);
        CraftPlan refused = CraftPlanner.plan(
            stack(potato, 1),
            1,
            stock,
            noGainSource,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            seeds,
            Collections.<ItemKey>emptySet());
        assertFalse(refused.isPossible());
        assertTrue(
            refused.getSteps()
                .isEmpty());
    }

    @Test
    void orderPlanningUsesKeptSeedStockWhileTargetIsRemovedFromFreeStock() {
        Item potato = item("potato");
        Item poison = item("poison");
        TaughtRecipe self = new TaughtRecipe(
            "self",
            "test:potato",
            key(potato),
            4,
            Arrays.asList(new RecipeIngredient(key(potato), 1, false), new RecipeIngredient(key(poison), 1, false)));
        Item ingot = item("ingot");
        Item plate = item("plate");
        TaughtRecipe plateRecipe = recipe("plate", "minecraft:furnace", plate, 1, ingot);
        MachineRecipeSource source = source(self, plateRecipe);
        Map<ItemKey, Long> live = new LinkedHashMap<ItemKey, Long>();
        live.put(key(potato), 1L);
        live.put(key(poison), 4L);
        live.put(key(ingot), 2L);
        CraftPlan potatoPlan = OrderPlanning.planCraft(
            stack(potato, 1),
            3,
            live,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            live,
            Collections.<ItemKey>emptySet());
        assertTrue(potatoPlan.isPossible(), "missing=" + potatoPlan.getMissingItems());
        assertEquals(
            1,
            potatoPlan.getSteps()
                .size());
        assertEquals(
            1L,
            potatoPlan.getSteps()
                .get(0)
                .getTimes());

        CraftPlan furnacePlan = OrderPlanning.planCraft(
            stack(plate, 1),
            2,
            live,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            live,
            Collections.<ItemKey>emptySet());
        assertTrue(furnacePlan.isPossible());
        assertEquals(
            FurnaceMachineTarget.TYPE,
            furnacePlan.getSteps()
                .get(0)
                .getRecipe()
                .getMachineType());
        assertEquals(
            2L,
            furnacePlan.getSteps()
                .get(0)
                .getTimes());
    }

    @Test
    void furnaceSmeltingMapBecomesMachineRecipesForFurnaces() {
        Item ore = item("iron_ore");
        Item ingot = item("iron_ingot");
        Map<ItemStack, ItemStack> furnace = new LinkedHashMap<ItemStack, ItemStack>();
        furnace.put(stack(ore, 1), stack(ingot, 1));
        furnace.put(stack(ingot, 1), stack(ore, 2));
        java.util.List<TaughtRecipe> recipes = MachineRecipeSource.fromFurnaceMap(furnace);
        assertNotNull(recipes);
        assertEquals(2, recipes.size());
        for (TaughtRecipe recipe : recipes) {
            assertEquals(FurnaceMachineTarget.TYPE, recipe.machineType());
            assertTrue(
                recipe.ingredients()
                    .size() == 1);
            assertFalse(
                recipe.ingredients()
                    .get(0)
                    .isTool());
        }
        MachineRecipeSource source = new MachineRecipeSource(RecipeSource.empty(), recipes);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ore), 2L);
        CraftPlan plan = CraftPlanner.plan(stack(ingot, 1), 2, stock, source, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(plan.isPossible());
        assertEquals(
            FurnaceMachineTarget.TYPE,
            plan.getSteps()
                .get(0)
                .getRecipe()
                .getMachineType());
        assertEquals(
            2L,
            plan.getSteps()
                .get(0)
                .getTimes());
    }

    @Test
    void tableRecipeWithMachineRecipeBuildsCombinedPlan() {
        Item log = item("log");
        Item plank = item("plank");
        Item ingot = item("ingot");
        Item machineOut = item("machine_out");
        RecipeSource table = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                if (key(plank).equals(output)) {
                    return Collections.singletonList(CraftRecipe.of(stack(plank, 2), Ingredient.of(stack(log, 1))));
                }
                return Collections.emptyList();
            }
        };
        TaughtRecipe machine = new TaughtRecipe(
            "combine",
            "test:assembler",
            key(machineOut),
            1,
            Arrays.asList(new RecipeIngredient(key(ingot), 1, false), new RecipeIngredient(key(plank), 2, false)));
        MachineRecipeSource source = new MachineRecipeSource(table, Collections.singletonList(machine));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(log), 1L);
        stock.put(key(ingot), 1L);
        CraftPlan plan = CraftPlanner
            .plan(stack(machineOut, 1), 1, stock, source, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(
            2,
            plan.getSteps()
                .size());
        boolean sawTable = false;
        boolean sawMachine = false;
        for (CraftStep step : plan.getSteps()) {
            sawTable |= !step.getRecipe()
                .isMachineRecipe();
            sawMachine |= step.getRecipe()
                .isMachineRecipe();
        }
        assertTrue(sawTable && sawMachine);
    }
}
