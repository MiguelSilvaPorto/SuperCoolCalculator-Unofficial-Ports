package io.github.miguelsilvaporto.sccport.craft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Compares the planner with an independent slow brute-force search on small acyclic recipe
 * sets. The brute-force search shares stock globally, can mix several recipes for the same
 * item and tries every craft count up to a small production cap.
 */
class CraftExhaustiveRandomTest {

    private static final int ITEMS = 4;
    private static final int CAP = 12;

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    private static CraftRecipe recipe(ItemStack output, ItemStack... ingredientStacks) {
        Ingredient[] ingredients = new Ingredient[ingredientStacks.length];
        for (int i = 0; i < ingredientStacks.length; i++) {
            ingredients[i] = Ingredient.of(ingredientStacks[i]);
        }
        return CraftRecipe.of(output, ingredients);
    }

    @Test
    void mixesSeveralRecipesForTheSameItem() {
        Item first = TestItems.item();
        Item second = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(first, 1)))
            .add(recipe(stack(out, 1), stack(second, 1)));
        Map<ItemKey, Long> available = new LinkedHashMap<ItemKey, Long>();
        available.put(ItemKey.of(stack(first, 1)), 1L);
        available.put(ItemKey.of(stack(second, 1)), 1L);
        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 2L, available, source);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(2L, totalTaken(plan));
    }

    @Test
    void backtracksToAnAlternativeRecipeForAScarceSharedIngredient() {
        Item out = TestItems.item();
        Item a = TestItems.item();
        Item b = TestItems.item();
        Item x = TestItems.item();
        Item y = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(a, 1), stack(b, 1)))
            .add(recipe(stack(a, 1), stack(x, 1)))
            .add(recipe(stack(a, 1), stack(y, 1)))
            .add(recipe(stack(b, 1), stack(x, 1)));
        Map<ItemKey, Long> available = new LinkedHashMap<ItemKey, Long>();
        available.put(ItemKey.of(stack(x, 1)), 1L);
        available.put(ItemKey.of(stack(y, 1)), 1L);
        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 1L, available, source);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(2L, totalTaken(plan));
    }

    @Test
    void protectsScarceStockToUseTheLeastMaterial() {
        Item out = TestItems.item();
        Item a = TestItems.item();
        Item b = TestItems.item();
        Item x = TestItems.item();
        Item y = TestItems.item();
        Item z = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(a, 1), stack(b, 1)))
            .add(recipe(stack(a, 1), stack(x, 1)))
            .add(recipe(stack(a, 1), stack(y, 1)))
            .add(recipe(stack(b, 1), stack(x, 1)))
            .add(recipe(stack(b, 1), stack(z, 1), stack(z, 1)));
        Map<ItemKey, Long> available = new LinkedHashMap<ItemKey, Long>();
        available.put(ItemKey.of(stack(x, 1)), 1L);
        available.put(ItemKey.of(stack(y, 1)), 1L);
        available.put(ItemKey.of(stack(z, 1)), 1L);
        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 1L, available, source);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(2L, totalTaken(plan));
    }

    @Test
    void possibleRecipeStillUsesLeastMaterialWhenStockIsShared() {
        Item out = TestItems.item();
        Item a = TestItems.item();
        Item b = TestItems.item();
        Item x = TestItems.item();
        Item y = TestItems.item();
        Item z = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(a, 1), stack(b, 1)))
            .add(recipe(stack(a, 1), stack(x, 1)))
            .add(recipe(stack(a, 1), stack(y, 1)))
            .add(recipe(stack(b, 1), stack(x, 1)))
            .add(recipe(stack(b, 1), stack(z, 1), stack(z, 1)));
        Map<ItemKey, Long> available = new LinkedHashMap<ItemKey, Long>();
        available.put(ItemKey.of(stack(x, 1)), 1L);
        available.put(ItemKey.of(stack(y, 1)), 1L);
        available.put(ItemKey.of(stack(z, 1)), 2L);
        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 1L, available, source);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(2L, totalTaken(plan), "one unit of X is cheaper than two units of Z");
    }

    @Test
    void randomSmallRecipeSetsMatchSlowExhaustiveSearch() {
        Random random = new Random(0x5EEDC0DEL);
        int possible = 0;
        int impossible = 0;
        for (int test = 0; test < 80; test++) {
            Case generated = generate(random);
            CraftPlan plan = CraftPlanner
                .plan(stack(generated.items[0], 1), generated.amount, generated.stock, generated.source);
            Exact exact = slowExact(generated);
            String context = "case " + test
                + " amount="
                + generated.amount
                + " stock="
                + generated.stock
                + " planSteps="
                + plan.getSteps()
                + " planTaken="
                + plan.getItemsTaken()
                + " planMissing="
                + plan.getMissingItems();
            assertEquals(exact.possible, plan.isPossible(), context);
            if (exact.possible) {
                possible++;
                assertFalse(plan.isLimitReached(), context);
                assertFalse(plan.hasMissing(), context);
                assertEquals(
                    exact.material,
                    totalTaken(plan),
                    "the possible plan must use the least stock material: " + context);
            } else {
                impossible++;
                assertFalse(plan.isLimitReached(), context);
                assertEquals(PlanProblem.NONE, plan.getProblem(), context);
                assertTrue(plan.hasMissing(), "an impossible order must say what is missing: " + context);
            }
        }
        assertTrue(possible >= 10, "random cases should cover possible plans, got " + possible);
        assertTrue(impossible >= 10, "random cases should cover impossible plans, got " + impossible);
    }

    private static long totalTaken(CraftPlan plan) {
        long total = 0L;
        for (Long value : plan.getItemsTaken()
            .values()) {
            total += value.longValue();
        }
        return total;
    }

    private static final class Case {

        Item[] items;
        long amount;
        Map<ItemKey, Long> stock;
        TestRecipeSource source;
        List<RecipeSpec> recipes;
        int[] initialStock;
    }

    private static final class RecipeSpec {

        int output;
        int outputCount;
        int[] needs;
    }

    private static Case generate(Random random) {
        Case result = new Case();
        result.items = new Item[ITEMS];
        for (int i = 0; i < ITEMS; i++) {
            result.items[i] = TestItems.item();
        }
        result.recipes = new ArrayList<RecipeSpec>();
        result.source = new TestRecipeSource();
        boolean[] hasRecipe = new boolean[ITEMS];
        for (int output = 0; output < ITEMS - 1; output++) {
            int count = output == 0 ? 1 + random.nextInt(2) : random.nextInt(3);
            for (int r = 0; r < count; r++) {
                RecipeSpec spec = new RecipeSpec();
                spec.output = output;
                spec.outputCount = 1 + random.nextInt(2);
                spec.needs = new int[ITEMS];
                int slots = 1 + random.nextInt(2);
                Ingredient[] ingredients = new Ingredient[slots];
                for (int slot = 0; slot < slots; slot++) {
                    int ingredient = output + 1 + random.nextInt(ITEMS - output - 1);
                    spec.needs[ingredient]++;
                    ingredients[slot] = Ingredient.of(stack(result.items[ingredient], 1));
                }
                result.recipes.add(spec);
                result.source.add(CraftRecipe.of(stack(result.items[spec.output], spec.outputCount), ingredients));
                hasRecipe[output] = true;
            }
        }
        result.initialStock = new int[ITEMS];
        result.stock = new LinkedHashMap<ItemKey, Long>();
        for (int i = 0; i < ITEMS; i++) {
            if (hasRecipe[i]) {
                continue;
            }
            int quantity = random.nextInt(4);
            result.initialStock[i] = quantity;
            if (quantity > 0) {
                result.stock.put(ItemKey.of(stack(result.items[i], 1)), Long.valueOf(quantity));
            }
        }
        result.amount = 1 + random.nextInt(2);
        return result;
    }

    private static final class Exact {

        boolean possible;
        long material;
    }

    private static final class SearchState implements Comparable<SearchState> {

        final int[] inventory;
        final long material;
        final long crafts;
        final int serial;

        SearchState(int[] inventory, long material, long crafts, int serial) {
            this.inventory = inventory;
            this.material = material;
            this.crafts = crafts;
            this.serial = serial;
        }

        @Override
        public int compareTo(SearchState other) {
            if (material != other.material) {
                return material < other.material ? -1 : 1;
            }
            if (crafts != other.crafts) {
                return crafts < other.crafts ? -1 : 1;
            }
            return Integer.compare(serial, other.serial);
        }
    }

    private static Exact slowExact(Case test) {
        int[] initial = test.initialStock.clone();
        int reserved = Math.min(initial[0], (int) test.amount);
        initial[0] -= reserved;
        int need = (int) test.amount - reserved;
        Exact result = new Exact();
        if (need <= 0) {
            result.possible = true;
            result.material = reserved;
            return result;
        }
        Set<String> visited = new HashSet<String>();
        PriorityQueue<SearchState> queue = new PriorityQueue<SearchState>();
        int serial = 0;
        int[] start = initial.clone();
        queue.add(new SearchState(start, reserved, 0L, serial++));
        visited.add(key(start));
        while (!queue.isEmpty()) {
            SearchState state = queue.poll();
            if (state.inventory[0] >= need) {
                result.possible = true;
                result.material = state.material;
                return result;
            }
            for (RecipeSpec recipe : test.recipes) {
                int maxTimes = CAP;
                for (int i = 0; i < ITEMS; i++) {
                    if (recipe.needs[i] > 0) {
                        maxTimes = Math.min(maxTimes, state.inventory[i] / recipe.needs[i]);
                    }
                }
                if (maxTimes <= 0) {
                    continue;
                }
                maxTimes = Math.min(maxTimes, Math.max(1, need * 2));
                for (int times = 1; times <= maxTimes; times++) {
                    int[] next = state.inventory.clone();
                    for (int i = 0; i < ITEMS; i++) {
                        next[i] -= recipe.needs[i] * times;
                    }
                    next[recipe.output] += recipe.outputCount * times;
                    if (next[recipe.output] > CAP) {
                        continue;
                    }
                    String key = key(next);
                    if (!visited.add(key)) {
                        continue;
                    }
                    long material = reserved;
                    for (int i = 1; i < ITEMS; i++) {
                        if (initial[i] > next[i]) {
                            material += initial[i] - next[i];
                        }
                    }
                    queue.add(new SearchState(next, material, state.crafts + times, serial++));
                }
            }
        }
        result.possible = false;
        return result;
    }

    private static String key(int[] inventory) {
        StringBuilder builder = new StringBuilder(inventory.length * 3);
        for (int value : inventory) {
            builder.append(value)
                .append(',');
        }
        return builder.toString();
    }
}
