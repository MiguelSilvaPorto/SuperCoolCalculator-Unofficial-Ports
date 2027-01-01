package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.count;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.stock;
import static io.github.miguelsilvaporto.sccport.craft.TestItems.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.order.OrderMaxPlanner;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class CraftChoiceTest {

    @TempDir
    File tempDir;

    private static CraftRecipe recipe(ItemStack output, ItemStack... ingredients) {
        List<Ingredient> slots = new ArrayList<Ingredient>();
        for (ItemStack ingredient : ingredients) {
            slots.add(Ingredient.of(ingredient));
        }
        return CraftRecipe.of(output, slots);
    }

    private static CraftPlan planWithChoices(ItemStack target, long amount, Map<ItemKey, Long> stock,
        RecipeSource source, RecipeChoices choices) {
        return CraftPlanner.plan(
            target,
            amount,
            stock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            java.util.Collections.<ItemKey>emptyList(),
            java.util.Collections.<ItemKey, Long>emptyMap(),
            java.util.Collections.<ItemKey>emptySet(),
            choices);
    }

    @Test
    void recipeIdentityIsStableContentBasedAndIngredientKeyIsOrderIndependent() {
        Item out = TestItems.item();
        Item a = TestItems.item();
        Item b = TestItems.item();
        CraftRecipe first = recipe(stack(out, 1), stack(a, 1), stack(b, 1));
        CraftRecipe sameContent = recipe(stack(out, 1), stack(a, 1), stack(b, 1));
        assertNotNull(first.getId());
        assertEquals(first.getId(), sameContent.getId(), "same content must produce the same identity");

        CraftRecipe reordered = recipe(stack(out, 1), stack(b, 1), stack(a, 1));
        assertNotEquals(first.getId(), reordered.getId(), "slot order is part of the recipe identity");

        CraftRecipe differentOutput = recipe(stack(out, 2), stack(a, 1), stack(b, 1));
        assertNotEquals(first.getId(), differentOutput.getId(), "output count is part of the identity");

        CraftRecipe tagged = recipe(stack(out, 1), TestItems.withTag(stack(a, 1), "tier", 1), stack(b, 1));
        assertNotEquals(first.getId(), tagged.getId(), "NBT is part of the identity");

        CraftRecipe machine = CraftRecipe.machine(
            stack(out, 1),
            "minecraft:furnace",
            java.util.Collections.<Ingredient>emptyList(),
            Arrays.asList(Ingredient.of(stack(a, 1)), Ingredient.of(stack(b, 1))));
        assertNotEquals(first.getId(), machine.getId(), "machine type is part of the identity");

        String explicit = CraftRecipe.of(stack(out, 1), Arrays.asList(Ingredient.of(stack(a, 1))), "stable-id")
            .getId();
        assertEquals("stable-id", explicit, "explicit fingerprints are kept");

        assertEquals(
            RecipeIdentity.ingredientKey(Ingredient.of(stack(a, 1), stack(b, 1))),
            RecipeIdentity.ingredientKey(Ingredient.of(stack(b, 1), stack(a, 1))),
            "accepted item order must not change the ingredient key");
        assertNotEquals(
            RecipeIdentity.ingredientKey(Ingredient.of(stack(a, 1), stack(b, 1))),
            RecipeIdentity.ingredientKey(Ingredient.of(stack(a, 1))));
    }

    @Test
    void fixedRecipeIsUsedAndNeverSilentlySwitchedWhenItCannotBeBuilt() {
        Item out = TestItems.item();
        Item baseA = TestItems.item();
        Item baseB = TestItems.item();
        CraftRecipe cheap = recipe(stack(out, 1), stack(baseA, 1));
        CraftRecipe chosen = recipe(stack(out, 1), stack(baseB, 1));
        TestRecipeSource source = new TestRecipeSource();
        source.add(cheap)
            .add(chosen);
        Map<ItemKey, Long> both = stock(stack(baseA, 1), stack(baseB, 1));
        ItemKey outKey = ItemKey.of(stack(out, 1));
        ItemKey baseAKey = ItemKey.of(stack(baseA, 1));
        ItemKey baseBKey = ItemKey.of(stack(baseB, 1));

        CraftPlan automatic = planWithChoices(stack(out, 1), 1L, both, source, RecipeChoices.NONE);
        assertTrue(automatic.isPossible());
        assertEquals(
            1,
            automatic.getSteps()
                .size());

        RecipeChoices chooseB = RecipeChoices.NONE.withRecipe(outKey, chosen.getId());
        CraftPlan fixedPlan = planWithChoices(stack(out, 1), 1L, both, source, chooseB);
        assertTrue(fixedPlan.isPossible());
        assertEquals(
            chosen.getId(),
            fixedPlan.getSteps()
                .get(0)
                .getRecipe()
                .getId());
        assertEquals(1L, count(fixedPlan.getItemsTaken(), stack(baseB, 1)));
        assertEquals(0L, count(fixedPlan.getItemsTaken(), stack(baseA, 1)));

        CraftPlan missingB = planWithChoices(stack(out, 1), 1L, stock(stack(baseA, 1)), source, chooseB);
        assertFalse(missingB.isPossible(), "the fixed recipe must not fall back to the other recipe");
        assertEquals(1L, count(missingB.getMissingItems(), stack(baseB, 1)));
        assertEquals(0L, count(missingB.getMissingItems(), stack(baseA, 1)));
        assertEquals(0L, count(missingB.getItemsTaken(), stack(baseA, 1)));
        assertEquals(
            1,
            missingB.getSteps()
                .size(),
            "the fixed recipe keeps its step so the missing material is reported for that recipe");
        assertEquals(
            chosen.getId(),
            missingB.getSteps()
                .get(0)
                .getRecipe()
                .getId());

        RecipeChoices gone = RecipeChoices.NONE.withRecipe(outKey, "recipe-that-no-longer-exists");
        CraftPlan gonePlan = planWithChoices(stack(out, 1), 1L, both, source, gone);
        assertFalse(gonePlan.isPossible(), "a missing fixed recipe is never replaced");
        assertEquals(1L, count(gonePlan.getMissingItems(), stack(out, 1)));
        assertEquals(0L, count(gonePlan.getItemsTaken(), stack(baseA, 1)));
        assertEquals(0L, count(gonePlan.getItemsTaken(), stack(baseB, 1)));
        assertTrue(
            gonePlan.getSteps()
                .isEmpty());
        assertTrue(outKey != null && baseAKey != null && baseBKey != null);
    }

    @Test
    void fixedIngredientUsesOnlyItsItemAndReportsItWhenUnavailable() {
        Item out = TestItems.item();
        Item altA = TestItems.item();
        Item altB = TestItems.item();
        Ingredient either = Ingredient.of(stack(altA, 1), stack(altB, 1));
        CraftRecipe recipe = CraftRecipe.of(stack(out, 1), either);
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe);
        String ingredientKey = RecipeIdentity.ingredientKey(either);
        ItemKey keyA = ItemKey.of(stack(altA, 1));
        ItemKey keyB = ItemKey.of(stack(altB, 1));

        CraftPlan automatic = planWithChoices(stack(out, 1), 1L, stock(stack(altB, 1)), source, RecipeChoices.NONE);
        assertTrue(automatic.isPossible());
        assertEquals(1L, count(automatic.getItemsTaken(), stack(altB, 1)));

        RecipeChoices fixedA = RecipeChoices.NONE
            .withIngredient(ingredientKey, RecipeChoices.IngredientChoice.item(keyA));
        CraftPlan missingA = planWithChoices(stack(out, 1), 1L, stock(stack(altB, 1)), source, fixedA);
        assertFalse(missingA.isPossible(), "fixed ingredient must not fall back to accepted item B");
        assertEquals(1L, count(missingA.getMissingItems(), stack(altA, 1)));
        assertEquals(0L, count(missingA.getItemsTaken(), stack(altB, 1)));

        CraftPlan withA = planWithChoices(stack(out, 1), 1L, stock(stack(altA, 1), stack(altB, 1)), source, fixedA);
        assertTrue(withA.isPossible());
        assertEquals(1L, count(withA.getItemsTaken(), stack(altA, 1)));
        assertEquals(0L, count(withA.getItemsTaken(), stack(altB, 1)));
        assertEquals(
            1L,
            count(
                withA.getSteps()
                    .get(0)
                    .getItemsUsed(),
                stack(altA, 1)));

        Ingredient changed = Ingredient.of(stack(altB, 1));
        CraftRecipe changedRecipe = CraftRecipe.of(stack(out, 1), changed);
        String changedKey = RecipeIdentity.ingredientKey(changed);
        assertNotEquals(ingredientKey, changedKey);
        RecipeChoices staleChoice = RecipeChoices.NONE
            .withIngredient(changedKey, RecipeChoices.IngredientChoice.item(keyA));
        TestRecipeSource changedSource = new TestRecipeSource();
        changedSource.add(changedRecipe);
        CraftPlan stale = planWithChoices(stack(out, 1), 1L, stock(stack(altB, 1)), changedSource, staleChoice);
        assertFalse(stale.isPossible(), "a fixed item no longer accepted is reported, not switched");
        assertEquals(1L, count(stale.getMissingItems(), stack(altA, 1)));
    }

    @Test
    void anyAcceptedItemChoiceAllowsStockAcrossAllAcceptedKinds() {
        Item out = TestItems.item();
        Item altA = TestItems.item();
        Item altB = TestItems.item();
        Ingredient either = Ingredient.of(stack(altA, 1), stack(altB, 1));
        CraftRecipe recipe = CraftRecipe.of(stack(out, 1), either);
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe);
        String ingredientKey = RecipeIdentity.ingredientKey(either);
        RecipeChoices any = RecipeChoices.NONE.withIngredient(ingredientKey, RecipeChoices.IngredientChoice.any());

        CraftPlan plan = planWithChoices(stack(out, 1), 2L, stock(stack(altA, 1), stack(altB, 1)), source, any);
        assertTrue(plan.isPossible());
        assertEquals(1L, count(plan.getItemsTaken(), stack(altA, 1)));
        assertEquals(1L, count(plan.getItemsTaken(), stack(altB, 1)));
        assertEquals(RecipeChoices.IngredientChoice.any(), any.fixedIngredientKey(ingredientKey));
    }

    @Test
    void cacheRoundTripKeepsTheStableRecipeIdentity() {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:base");
        Item out = names.item("test:out");
        RecipeCacheTestSupport.Counter counter = new RecipeCacheTestSupport.Counter();
        List<IRecipe> recipes = Arrays.<IRecipe>asList(
            new RecipeCacheTestSupport.CountingShaped(
                counter,
                1,
                1,
                new ItemStack[] { stack(base, 1) },
                stack(out, 1)));
        File file = new File(tempDir, "identity.cache");
        RecipeCache first = RecipeCache
            .prepare(RecipeSnapshot.read(recipes, names, OreEntries.none()), file, names, null);
        String id = first.recipesFor(ItemKey.of(stack(out, 1)))
            .get(0)
            .getId();
        assertNotNull(id);
        RecipeCache second = RecipeCache
            .prepare(RecipeSnapshot.read(recipes, names, OreEntries.none()), file, names, null);
        assertEquals(
            id,
            second.recipesFor(ItemKey.of(stack(out, 1)))
                .get(0)
                .getId(),
            "cache reuse and rebuild keep the same recipe identity");
    }

    @Test
    void fixedRecipeWinsInTheExactFallbackSearchAndMissingStaysOnThatRecipe() {
        Item out = TestItems.item();
        Item cheapMaterial = TestItems.item();
        Item chosenMaterial = TestItems.item();
        CraftRecipe cheap = recipe(stack(out, 1), stack(cheapMaterial, 1));
        CraftRecipe chosen = recipe(
            stack(out, 1),
            stack(chosenMaterial, 1),
            stack(chosenMaterial, 1),
            stack(chosenMaterial, 1),
            stack(chosenMaterial, 1));
        TestRecipeSource source = new TestRecipeSource();
        source.add(cheap)
            .add(chosen);
        ItemKey outKey = ItemKey.of(stack(out, 1));
        RecipeChoices fixChosen = RecipeChoices.NONE.withRecipe(outKey, chosen.getId());

        CraftPlan automatic = planWithChoices(
            stack(out, 1),
            2L,
            stock(stack(cheapMaterial, 8), stack(chosenMaterial, 8)),
            source,
            RecipeChoices.NONE);
        assertTrue(automatic.isPossible());
        assertEquals(
            cheap,
            automatic.getSteps()
                .get(0)
                .getRecipe());
        assertEquals(2L, count(automatic.getItemsTaken(), stack(cheapMaterial, 1)));

        CraftPlan fixed = planWithChoices(
            stack(out, 1),
            2L,
            stock(stack(cheapMaterial, 8), stack(chosenMaterial, 8)),
            source,
            fixChosen);
        assertTrue(fixed.isPossible(), "missing=" + fixed.getMissingItems());
        assertEquals(
            1,
            fixed.getSteps()
                .size());
        assertEquals(
            chosen,
            fixed.getSteps()
                .get(0)
                .getRecipe(),
            "the exact search must not replace the fixed recipe by the cheaper one");
        assertEquals(8L, count(fixed.getItemsTaken(), stack(chosenMaterial, 1)));
        assertEquals(0L, count(fixed.getItemsTaken(), stack(cheapMaterial, 1)));

        CraftPlan missing = planWithChoices(stack(out, 1), 2L, stock(stack(cheapMaterial, 8)), source, fixChosen);
        assertFalse(missing.isPossible(), "the exact search must not fall back to the other recipe");
        assertEquals(8L, count(missing.getMissingItems(), stack(chosenMaterial, 1)));
        assertEquals(0L, count(missing.getItemsTaken(), stack(cheapMaterial, 1)));
        assertEquals(
            chosen,
            missing.getSteps()
                .get(0)
                .getRecipe(),
            "the missing plan reports the ingredients of the fixed recipe");
    }

    @Test
    void fixedIngredientWinsInTheExactFallbackSearch() {
        Item out = TestItems.item();
        Item altA = TestItems.item();
        Item altB = TestItems.item();
        Ingredient either = Ingredient.of(stack(altA, 1), stack(altB, 1));
        CraftRecipe recipe = CraftRecipe.of(stack(out, 1), either);
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe);
        RecipeChoices fixedA = RecipeChoices.NONE.withIngredient(
            RecipeIdentity.ingredientKey(either),
            RecipeChoices.IngredientChoice.item(ItemKey.of(stack(altA, 1))));

        CraftPlan missing = planWithChoices(stack(out, 1), 2L, stock(stack(altB, 8)), source, fixedA);
        assertFalse(missing.isPossible(), "the exact search must not use the other accepted item");
        assertEquals(2L, count(missing.getMissingItems(), stack(altA, 1)));
        assertEquals(0L, count(missing.getItemsTaken(), stack(altB, 1)));
    }

    @Test
    void fixedRecipeWinsForToolsAndMissingToolsStayOnThatRecipe() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        Item materialA = TestItems.item();
        Item materialB = TestItems.item();
        TestItems.DamageToolItem tool = new TestItems.DamageToolItem(10);
        ItemStack toolStack = stack(tool, 1);
        CraftRecipe cheapTool = recipe(toolStack, stack(materialA, 1));
        CraftRecipe chosenTool = recipe(toolStack, stack(materialB, 1));
        CraftRecipe target = CraftRecipe.of(stack(out, 1), Ingredient.of(stack(base, 1)), Ingredient.of(toolStack));
        TestRecipeSource source = new TestRecipeSource();
        source.add(cheapTool)
            .add(chosenTool)
            .add(target);
        RecipeChoices fixChosen = RecipeChoices.NONE.withRecipe(ItemKey.of(toolStack), chosenTool.getId());

        CraftPlan automatic = planWithChoices(
            stack(out, 1),
            2L,
            stock(stack(base, 2), stack(materialA, 100), stack(materialB, 1)),
            source,
            RecipeChoices.NONE);
        assertTrue(automatic.isPossible(), "missing=" + automatic.getMissingItems());
        assertEquals(1L, count(automatic.getItemsTaken(), stack(materialA, 1)));
        assertEquals(0L, count(automatic.getItemsTaken(), stack(materialB, 1)));

        CraftPlan fixed = planWithChoices(
            stack(out, 1),
            2L,
            stock(stack(base, 2), stack(materialA, 100), stack(materialB, 1)),
            source,
            fixChosen);
        assertTrue(fixed.isPossible(), "missing=" + fixed.getMissingItems());
        assertEquals(1L, count(fixed.getItemsTaken(), stack(materialB, 1)));
        assertEquals(0L, count(fixed.getItemsTaken(), stack(materialA, 1)));
        boolean craftedChosen = false;
        boolean craftedCheap = false;
        for (CraftStep step : fixed.getSteps()) {
            if (step.getRecipe() == chosenTool) {
                craftedChosen = true;
            }
            if (step.getRecipe() == cheapTool) {
                craftedCheap = true;
            }
        }
        assertTrue(craftedChosen, "the fixed tool recipe must be crafted");
        assertFalse(craftedCheap, "the cheaper tool recipe must not be used");

        CraftPlan missing = planWithChoices(
            stack(out, 1),
            2L,
            stock(stack(base, 2), stack(materialA, 1)),
            source,
            fixChosen);
        assertFalse(missing.isPossible());
        assertEquals(1L, count(missing.getMissingItems(), stack(materialB, 1)));
        assertEquals(0L, count(missing.getItemsTaken(), stack(materialA, 1)));
        boolean missingOnChosen = false;
        for (CraftStep step : missing.getSteps()) {
            if (step.getRecipe() == chosenTool) {
                missingOnChosen = true;
            }
            assertFalse(step.getRecipe() == cheapTool, "must not fall back to the cheap tool recipe");
        }
        assertTrue(missingOnChosen, "missing report must stay on the fixed tool recipe");
    }

    @Test
    void fixedMachineRecipeWinsOverTableRecipeInPlanAndMaximum() {
        Item out = TestItems.item();
        Item materialA = TestItems.item();
        Item materialB = TestItems.item();
        ItemStack target = stack(out, 1);
        CraftRecipe table = recipe(target, stack(materialA, 1));
        CraftRecipe machine = CraftRecipe.machine(
            stack(out, 1),
            "furnace",
            Collections.<Ingredient>emptyList(),
            Collections.singletonList(Ingredient.of(stack(materialB, 1))));
        TestRecipeSource source = new TestRecipeSource();
        source.add(table)
            .add(machine);
        RecipeChoices fixMachine = RecipeChoices.NONE.withRecipe(ItemKey.of(target), machine.getId());
        Map<ItemKey, Long> live = stock(stack(materialA, 4), stack(materialB, 2));

        CraftPlan automatic = planWithChoices(target, 2L, live, source, RecipeChoices.NONE);
        assertTrue(automatic.isPossible(), "missing=" + automatic.getMissingItems());
        assertEquals(
            table,
            automatic.getSteps()
                .get(0)
                .getRecipe());

        CraftPlan fixed = planWithChoices(target, 2L, live, source, fixMachine);
        assertTrue(fixed.isPossible(), "missing=" + fixed.getMissingItems());
        assertEquals(
            1,
            fixed.getSteps()
                .size());
        assertEquals(
            machine,
            fixed.getSteps()
                .get(0)
                .getRecipe());
        assertEquals(
            "furnace",
            fixed.getSteps()
                .get(0)
                .getRecipe()
                .getMachineType());
        assertEquals(0L, count(fixed.getItemsTaken(), stack(materialA, 1)));
        assertEquals(2L, count(fixed.getItemsTaken(), stack(materialB, 1)));
        assertEquals(
            2L,
            fixed.getSteps()
                .get(0)
                .getTimes());

        CraftPlan missing = planWithChoices(target, 2L, stock(stack(materialA, 4)), source, fixMachine);
        assertFalse(missing.isPossible());
        assertEquals(2L, count(missing.getMissingItems(), stack(materialB, 1)));
        assertEquals(0L, count(missing.getItemsTaken(), stack(materialA, 1)));
        boolean machineStep = false;
        for (CraftStep step : missing.getSteps()) {
            if (step.getRecipe() == machine) {
                machineStep = true;
            }
            assertFalse(step.getRecipe() == table, "must not fall back to the table recipe");
        }
        assertTrue(machineStep, "missing report must stay on the fixed machine recipe");

        assertEquals(
            2,
            OrderMaxPlanner.evaluate(target, live, source, FluidStore.empty(), FluidOption.AUTO, fixMachine)
                .getMaxAmount(),
            "the fixed machine recipe limits the maximum to its own material");
        assertEquals(
            6,
            OrderMaxPlanner.evaluate(target, live, source, FluidStore.empty(), FluidOption.AUTO)
                .getMaxAmount(),
            "without the fixed choice both recipes can be mixed to make six");
    }

    @Test
    void fixedIngredientForAMachineToolIsObeyed() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        Item toolA = TestItems.item();
        Item toolB = TestItems.item();
        ItemStack toolBStack = stack(toolB, 1);
        Ingredient eitherTool = Ingredient.of(stack(toolA, 1), toolBStack);
        CraftRecipe machine = CraftRecipe.machine(
            stack(out, 1),
            "furnace",
            Collections.singletonList(eitherTool),
            Collections.singletonList(Ingredient.of(stack(base, 1))));
        TestRecipeSource source = new TestRecipeSource();
        source.add(machine);
        String key = RecipeIdentity.ingredientKey(eitherTool);
        RecipeChoices fixToolB = RecipeChoices.NONE
            .withIngredient(key, RecipeChoices.IngredientChoice.item(ItemKey.of(toolBStack)));

        CraftPlan automatic = planWithChoices(
            stack(out, 1),
            1L,
            stock(stack(base, 1), stack(toolA, 1)),
            source,
            RecipeChoices.NONE);
        assertTrue(automatic.isPossible(), "missing=" + automatic.getMissingItems());

        CraftPlan missing = planWithChoices(
            stack(out, 1),
            1L,
            stock(stack(base, 1), stack(toolA, 1)),
            source,
            fixToolB);
        assertFalse(missing.isPossible(), "the machine tool choice must not fall back to tool A");
        assertEquals(1L, count(missing.getMissingItems(), stack(toolB, 1)));
        assertEquals(0L, count(missing.getMissingItems(), stack(toolA, 1)));

        CraftPlan possible = planWithChoices(
            stack(out, 1),
            1L,
            stock(stack(base, 1), stack(toolA, 1), stack(toolB, 1)),
            source,
            fixToolB);
        assertTrue(possible.isPossible(), "missing=" + possible.getMissingItems());
    }

    @Test
    void flowPriorityPrefersTheHigherPriorityRecipe() {
        priorityWins(7, true);
        priorityWins(-7, false);
    }

    private static void priorityWins(int priority, boolean wins) {
        Item out = TestItems.item();
        Item baseA = TestItems.item();
        Item baseB = TestItems.item();
        CraftRecipe low = recipe(stack(out, 1), stack(baseA, 1));
        CraftRecipe high = recipe(stack(out, 1), stack(baseB, 1)).withFlow(
            new RecipeFlow(
                Collections.<RecipeFlow.Route>emptyList(),
                Collections.<Integer>emptyList(),
                0,
                false,
                0,
                0,
                0,
                0,
                0,
                0,
                priority,
                0,
                "",
                null));
        TestRecipeSource source = new TestRecipeSource();
        source.add(low)
            .add(high);
        CraftPlan plan = planWithChoices(
            stack(out, 1),
            1L,
            stock(stack(baseA, 1), stack(baseB, 1)),
            source,
            RecipeChoices.NONE);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(
            1,
            plan.getSteps()
                .size());
        assertEquals(
            (wins ? high : low).getId(),
            plan.getSteps()
                .get(0)
                .getRecipe()
                .getId(),
            "priority " + priority + " against an equal recipe without one");
    }
}
