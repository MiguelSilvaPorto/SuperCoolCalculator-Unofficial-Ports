package io.github.miguelsilvaporto.sccport.calculator;

import static io.github.miguelsilvaporto.sccport.calculator.CalculatorTestSupport.recipe;
import static io.github.miguelsilvaporto.sccport.calculator.CalculatorTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.order.OrderTreeData;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Random recipe graphs check that the calculator answer keeps every item: what goes in as base
 * resources and crafting output equals what crafting consumes, the target and the leftovers.
 */
class CalculatorRandomTest {

    private static Map<ItemKey, Long> add(Map<ItemKey, Long> map, ItemKey key, long amount) {
        if (amount == 0L) {
            return map;
        }
        Long current = map.get(key);
        map.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + amount));
        return map;
    }

    @Test
    void randomPlansConserveEveryItemWithoutLossOrDoubling() {
        for (int seed = 1; seed <= 30; seed++) {
            Random random = new Random(20261231L + seed);
            int kinds = 3 + random.nextInt(6);
            Item[] items = new Item[kinds];
            for (int i = 0; i < kinds; i++) {
                items[i] = CalculatorTestSupport.item();
            }
            CalculatorTestSupport.TestRecipeSource source = new CalculatorTestSupport.TestRecipeSource();
            // Item 0 is the target; higher indexes are deeper intermediates and base items.
            for (int i = 0; i < kinds - 1; i++) {
                int recipes = 1 + random.nextInt(2);
                for (int r = 0; r < recipes; r++) {
                    int outputCount = 1 + random.nextInt(3);
                    int slots = 1 + random.nextInt(2);
                    List<Ingredient> ingredients = new ArrayList<Ingredient>();
                    for (int s = 0; s < slots; s++) {
                        int ingredient = i + 1 + random.nextInt(kinds - i - 1);
                        int count = 1 + random.nextInt(3);
                        for (int c = 0; c < count; c++) {
                            ingredients.add(Ingredient.of(stack(items[ingredient], 1)));
                        }
                    }
                    CraftRecipe recipe = CraftRecipe.of(stack(items[i], outputCount), ingredients);
                    source.add(recipe);
                }
            }
            long amount = 1L + random.nextInt(500);
            CalculatorAnswerData data = CalculatorPlanner
                .plan(seed, stack(items[0], 1), amount, source, RecipeChoices.NONE);
            assertEquals(CalculatorAnswerData.Kind.RESULT, data.getKind(), "seed " + seed);

            Map<ItemKey, Long> balance = new LinkedHashMap<ItemKey, Long>();
            // Base resources are added on the left side of the balance.
            for (CalculatorAnswerData.Entry entry : data.getBaseResources()) {
                add(balance, entry.getItem(), entry.getAmount());
            }
            for (CalculatorAnswerData.Step step : data.getSteps()) {
                add(balance, step.getItem(), step.getProduced());
            }
            // Subtract leftovers and the target (right side of the balance).
            for (CalculatorAnswerData.Entry entry : data.getLeftovers()) {
                add(balance, entry.getItem(), -entry.getAmount());
            }
            add(balance, data.getTarget(), -data.getAmount());

            // Find each step's recipe to subtract its exact consumption.
            for (CalculatorAnswerData.Step step : data.getSteps()) {
                CraftRecipe recipe = findByOutputAndId(source, step.getItem(), step.getRecipeId());
                assertTrue(recipe != null, "seed " + seed + " step recipe not found");
                long runs = step.getCrafts();
                for (Ingredient ingredient : recipe.getIngredients()) {
                    ItemStack chosen = ingredient.getAccepted()
                        .get(0);
                    ItemKey key = ItemKey.of(chosen);
                    add(balance, key, -runs);
                }
            }
            for (Map.Entry<ItemKey, Long> entry : balance.entrySet()) {
                assertEquals(
                    Long.valueOf(0L),
                    entry.getValue(),
                    "seed " + seed + " item " + entry.getKey() + " is not balanced");
            }
            Map<ItemKey, Long> base = new LinkedHashMap<ItemKey, Long>();
            for (CalculatorAnswerData.Entry entry : data.getBaseResources()) {
                add(base, entry.getItem(), entry.getAmount());
            }
            Map<ItemKey, Long> leaves = new LinkedHashMap<ItemKey, Long>();
            collectLeaves(data.getRoot(), leaves);
            for (Map.Entry<ItemKey, Long> entry : leaves.entrySet()) {
                assertEquals(
                    base.get(entry.getKey()),
                    entry.getValue(),
                    "seed " + seed + " tree leaf " + entry.getKey() + " differs from the base list");
            }
            for (Map.Entry<ItemKey, Long> entry : base.entrySet()) {
                assertEquals(
                    entry.getValue(),
                    leaves.get(entry.getKey()),
                    "seed " + seed + " base item " + entry.getKey() + " missing in the tree");
            }
        }
    }

    private static void collectLeaves(OrderTreeData.Node node, Map<ItemKey, Long> leaves) {
        if (node == null) {
            return;
        }
        if (node.getChildren()
            .isEmpty()) {
            if (node.getItem() != null) {
                add(leaves, node.getItem(), node.getAmount());
            }
            return;
        }
        for (OrderTreeData.Node child : node.getChildren()) {
            collectLeaves(child, leaves);
        }
    }

    private static CraftRecipe findByOutputAndId(CalculatorTestSupport.TestRecipeSource source, ItemKey output,
        String id) {
        if (output == null || id == null) {
            return null;
        }
        List<CraftRecipe> list = source.recipesFor(output);
        for (CraftRecipe recipe : list) {
            if (id.equals(recipe.getId())) {
                return recipe;
            }
        }
        return null;
    }

    @Test
    void manyDifferentAmountsAlwaysScaleBaseResourcesLinearly() {
        Item out = CalculatorTestSupport.item();
        Item base = CalculatorTestSupport.item();
        CalculatorTestSupport.TestRecipeSource source = new CalculatorTestSupport.TestRecipeSource();
        source.add(recipe(stack(out, 3), stack(base, 2)));
        for (long amount = 1; amount <= 200; amount++) {
            CalculatorAnswerData data = CalculatorPlanner.plan(1, stack(out, 1), amount, source, RecipeChoices.NONE);
            long runs = (amount + 2L) / 3L;
            long baseExpected = runs * 2L;
            long baseGot = 0L;
            List<CalculatorAnswerData.Entry> list = data.getBaseResources();
            for (CalculatorAnswerData.Entry entry : list) {
                if (ItemKey.of(stack(base, 1))
                    .equals(entry.getItem())) {
                    baseGot = entry.getAmount();
                }
            }
            assertEquals(baseExpected, baseGot, "amount " + amount);
            assertEquals(
                runs,
                data.getSteps()
                    .get(0)
                    .getCrafts());
            assertEquals(
                Math.max(0L, runs * 3L - amount),
                data.getLeftovers()
                    .isEmpty() ? 0L
                        : data.getLeftovers()
                            .get(0)
                            .getAmount());
        }
    }
}
