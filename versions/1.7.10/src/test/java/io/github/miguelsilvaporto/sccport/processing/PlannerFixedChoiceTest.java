package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.wearTool;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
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
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeIdentity;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.order.OrderPlanData;
import io.github.miguelsilvaporto.sccport.order.OrderPlanning;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Fixed player choices always win over the automatic cost comparison. */
class PlannerFixedChoiceTest {

    @Test
    void fixedRecipeWinsEvenWhenTheOtherWayIsCheaper() {
        Item iron = item("fix_iron");
        Item plate = item("fix_plate");
        Item hammer = wearTool("fix_hammer", 100);
        ItemStack hammerStack = stack(hammer, 1);
        CraftRecipe hammerRecipe = table(stack(hammer, 1), repeat(stack(iron, 1), 6));
        CraftRecipe hammerPlate = tableWithTool(
            stack(plate, 1),
            Arrays.asList(stack(iron, 1), stack(iron, 1)),
            hammerStack);
        CraftRecipe benderPlate = machine(
            "gregtech:bender",
            100,
            24,
            stack(plate, 1),
            Collections.singletonList(stack(iron, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(iron), Long.valueOf(100L));
        stock.put(key(hammer), Long.valueOf(1L));
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:bender", 1, 32L, true)
            .build();
        RecipeChoices fixedHammer = RecipeChoices.NONE.withRecipe(key(plate), hammerPlate.getId());
        for (List<CraftRecipe> order : Arrays.asList(
            Arrays.asList(hammerRecipe, hammerPlate, benderPlate),
            Arrays.asList(benderPlate, hammerPlate, hammerRecipe))) {
            CraftPlan plan = plan(stack(plate, 1), 8L, stock, source(order), env, fixedHammer);
            assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
            CraftStep target = stepFor(plan, key(plate));
            assertEquals(
                hammerPlate.getId(),
                target.getRecipe()
                    .getId());
            assertEquals(
                Long.valueOf(16L),
                plan.getItemsTaken()
                    .get(key(iron)));
            assertFalse(
                plan.getItemsTaken()
                    .containsKey(key(plate)));
        }
        // The same fixed choice on a plan answer and a fixed bender choice.
        RecipeChoices fixedBender = RecipeChoices.NONE.withRecipe(key(plate), benderPlate.getId());
        CraftPlan benderPlan = plan(
            stack(plate, 1),
            8L,
            stock,
            source(Arrays.asList(hammerPlate, benderPlate)),
            env,
            fixedBender);
        assertTrue(benderPlan.isPossible(), "missing=" + benderPlan.getMissingItems());
        assertEquals(
            benderPlate.getId(),
            stepFor(benderPlan, key(plate)).getRecipe()
                .getId());
        assertEquals(
            Long.valueOf(8L),
            benderPlan.getItemsTaken()
                .get(key(iron)));
    }

    @Test
    void fixedIngredientChoosesItsItemEvenWhenAnotherAcceptedItemIsCheaper() {
        Item iron = item("fix_ing_iron");
        Item copper = item("fix_ing_copper");
        Item part = item("fix_ing_part");
        Ingredient any = Ingredient.of(stack(iron, 1), stack(copper, 1));
        CraftRecipe recipe = CraftRecipe.of(stack(part, 1), any);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(iron), Long.valueOf(1000L));
        stock.put(key(copper), Long.valueOf(2L));
        Map<String, RecipeChoices.IngredientChoice> ingredients = new LinkedHashMap<String, RecipeChoices.IngredientChoice>();
        ingredients.put(RecipeIdentity.ingredientKey(any), RecipeChoices.IngredientChoice.item(key(copper)));
        RecipeChoices choices = RecipeChoices.of(Collections.<ItemKey, String>emptyMap(), ingredients);
        PlanEnvironment env = PlanEnvironment.builder()
            .noMachines()
            .build();
        CraftPlan plan = plan(stack(part, 1), 1L, stock, source(Collections.singletonList(recipe)), env, choices);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(
            Long.valueOf(1L),
            plan.getItemsTaken()
                .get(key(copper)));
        assertEquals(
            0L,
            plan.getItemsTaken()
                .getOrDefault(key(iron), Long.valueOf(0L))
                .longValue());
        assertEquals(
            recipe.getId(),
            stepFor(plan, key(part)).getRecipe()
                .getId());
    }

    @Test
    void fixedRecipeThatCannotRunIsMissingAndNeverFallsBack() {
        Item iron = item("fix_missing_iron");
        Item plate = item("fix_missing_plate");
        // Two slots in one table recipe just to make a distinct cheap recipe.
        CraftRecipe tableRecipe = table(stack(plate, 1), stack(iron, 1));
        CraftRecipe bender = machine(
            "gregtech:bender",
            100,
            24,
            stack(plate, 1),
            Collections.singletonList(stack(iron, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(iron), Long.valueOf(100L));
        RecipeChoices fixedBender = RecipeChoices.NONE.withRecipe(key(plate), bender.getId());
        PlanEnvironment unpowered = PlanEnvironment.builder()
            .machine("gregtech:bender", 1, 32L, false)
            .build();
        CraftPlan plan = plan(
            stack(plate, 1),
            1L,
            stock,
            source(Arrays.asList(tableRecipe, bender)),
            unpowered,
            fixedBender);
        assertFalse(plan.isPossible());
        assertTrue(
            plan.getSteps()
                .isEmpty(),
            "must not silently use the table recipe");
        assertTrue(
            plan.getMissingItems()
                .containsKey(key(plate)));
    }

    @Test
    void orderPlanningOverloadsKeepFixedChoicesAndEnvironment() {
        Item iron = item("fix_order_iron");
        Item plate = item("fix_order_plate");
        Item hammer = wearTool("fix_order_hammer", 100);
        ItemStack hammerStack = stack(hammer, 1);
        CraftRecipe hammerPlate = tableWithTool(
            stack(plate, 1),
            Arrays.asList(stack(iron, 1), stack(iron, 1)),
            hammerStack);
        CraftRecipe benderPlate = machine(
            "gregtech:bender",
            100,
            24,
            stack(plate, 1),
            Collections.singletonList(stack(iron, 1)),
            Collections.<ItemStack>emptyList(),
            null,
            null);
        Map<ItemKey, Long> live = new LinkedHashMap<ItemKey, Long>();
        live.put(key(iron), Long.valueOf(100L));
        live.put(key(hammer), Long.valueOf(1L));
        RecipeChoices choices = RecipeChoices.NONE.withRecipe(key(plate), hammerPlate.getId());
        PlanEnvironment env = PlanEnvironment.builder()
            .machine("gregtech:bender", 1, 32L, true)
            .build();
        CraftPlan plan = OrderPlanning.planCraft(
            stack(plate, 1),
            4,
            live,
            source(Arrays.asList(benderPlate, hammerPlate)),
            FluidStore.empty(),
            FluidOption.AUTO,
            live,
            Collections.singleton(key(hammer)),
            choices,
            env,
            null);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(
            hammerPlate.getId(),
            stepFor(plan, key(plate)).getRecipe()
                .getId());
        OrderPlanData answer = OrderPlanning.planAnswer(
            1,
            stack(plate, 1),
            4,
            live,
            source(Arrays.asList(hammerPlate, benderPlate)),
            FluidStore.empty(),
            FluidOption.AUTO,
            live,
            Collections.singleton(key(hammer)),
            choices,
            env,
            null);
        assertTrue(answer.isPossible());
        assertEquals(
            hammerPlate.getId(),
            stepFor(plan, key(plate)).getRecipe()
                .getId());
    }

    private static CraftRecipe table(ItemStack output, ItemStack... ingredients) {
        Ingredient[] slots = new Ingredient[ingredients.length];
        for (int i = 0; i < ingredients.length; i++) {
            slots[i] = Ingredient.of(ingredients[i]);
        }
        return CraftRecipe.of(output, slots);
    }

    private static CraftRecipe table(ItemStack output, List<ItemStack> ingredients) {
        List<Ingredient> slots = new ArrayList<Ingredient>();
        for (ItemStack stack : ingredients) {
            slots.add(Ingredient.of(stack));
        }
        return CraftRecipe.of(output, slots);
    }

    private static ItemStack[] repeat(ItemStack stack, int count) {
        ItemStack[] result = new ItemStack[count];
        Arrays.fill(result, stack);
        return result;
    }

    private static CraftRecipe tableWithTool(ItemStack output, List<ItemStack> plain, ItemStack tool) {
        List<Ingredient> list = new ArrayList<Ingredient>();
        for (ItemStack stack : plain) {
            list.add(Ingredient.of(stack));
        }
        list.add(Ingredient.of(tool));
        return CraftRecipe.of(output, list);
    }

    private static CraftRecipe machine(String type, int duration, long eu, ItemStack output, List<ItemStack> inputs,
        List<ItemStack> tools, List<CraftRecipe.ItemOutput> extra,
        Map<io.github.miguelsilvaporto.sccport.craft.FluidKey, Long> fluidOut) {
        List<Ingredient> ingredients = new ArrayList<Ingredient>();
        for (ItemStack stack : inputs) {
            ingredients.add(Ingredient.of(stack));
        }
        List<Ingredient> toolList = new ArrayList<Ingredient>();
        for (ItemStack stack : tools) {
            toolList.add(Ingredient.of(stack));
        }
        return CraftRecipe.machine(output, type, toolList, ingredients, null, fluidOut, duration, eu, extra, null);
    }

    private static CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, RecipeSource source,
        PlanEnvironment env, RecipeChoices choices) {
        return CraftPlanner.plan(
            target,
            amount,
            stock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            choices,
            env,
            null);
    }

    private static CraftStep stepFor(CraftPlan plan, ItemKey output) {
        CraftStep found = null;
        for (CraftStep step : plan.getSteps()) {
            if (output.equals(
                step.getRecipe()
                    .getOutputKey())) {
                found = step;
            }
        }
        assertTrue(found != null, "no step for " + output);
        return found;
    }

    private static TestSource source(List<CraftRecipe> recipes) {
        TestSource source = new TestSource();
        for (CraftRecipe recipe : recipes) {
            source.add(recipe);
        }
        return source;
    }

    private static final class TestSource implements RecipeSource {

        private final Map<ItemKey, List<CraftRecipe>> recipes = new LinkedHashMap<ItemKey, List<CraftRecipe>>();

        TestSource add(CraftRecipe recipe) {
            ItemKey key = recipe.getOutputKey();
            List<CraftRecipe> list = recipes.get(key);
            if (list == null) {
                list = new ArrayList<CraftRecipe>();
                recipes.put(key, list);
            }
            list.add(recipe);
            return this;
        }

        @Override
        public List<CraftRecipe> recipesFor(ItemKey output) {
            List<CraftRecipe> list = recipes.get(output);
            return list == null ? Collections.<CraftRecipe>emptyList() : list;
        }

        @Override
        public List<CraftRecipe> recipesMatchingOutput(ItemStack pattern) {
            List<CraftRecipe> result = new ArrayList<CraftRecipe>();
            if (pattern == null) {
                return result;
            }
            for (Map.Entry<ItemKey, List<CraftRecipe>> entry : recipes.entrySet()) {
                if (RecipeSource.patternMatches(pattern, entry.getKey())) {
                    result.addAll(entry.getValue());
                }
            }
            return result;
        }
    }
}
