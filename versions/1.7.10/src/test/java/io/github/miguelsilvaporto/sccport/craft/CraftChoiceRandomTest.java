package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.TestItems.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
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
 * Random small recipe sets with fixed recipe and ingredient choices, compared with a slow
 * brute-force search that obeys the same choices. Graphs are small enough for the planner's exact
 * fallback search, so this also checks that fixed choices win there.
 */
class CraftChoiceRandomTest {

    private static final int ITEMS = 5;
    private static final int FIRST_RAW = 3;
    private static final int MAX_COUNT = 16;
    private static final int MAX_STATES = 200000;

    private static CraftPlan plan(CaseData data, RecipeChoices choices) {
        return CraftPlanner.plan(
            stack(data.items[0], 1),
            data.amount,
            data.stock,
            data.source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            choices);
    }

    @Test
    void randomSmallRecipeSetsWithFixedChoicesMatchBruteForce() {
        Random random = new Random(0x0C401CE5L);
        int fixedRecipes = 0;
        int fixedIngredients = 0;
        for (int test = 0; test < 80; test++) {
            CaseData data = generate(random);
            RecipeChoices choices = choose(data, random);
            if (choices.hasFixedRecipes()) {
                fixedRecipes++;
            }
            if (choices.hasFixedIngredients()) {
                fixedIngredients++;
            }

            CraftPlan plan = plan(data, choices);
            BruteResult brute = bruteForce(data, choices);
            String context = "case " + test
                + " "
                + describe(data, choices, plan)
                + " brute="
                + brute.possible
                + "/"
                + brute.material;
            assertEquals(brute.possible, plan.isPossible(), context);
            assertFalse(plan.isLimitReached(), context);
            if (brute.possible) {
                assertFalse(plan.hasMissing(), context);
                assertEquals(brute.material, totalTaken(plan), context);
            } else {
                assertTrue(plan.hasMissing(), context);
            }
            assertFixedChoices(data, choices, plan);

            RecipeChoices cleared = cleared(choices);
            CraftPlan automatic = plan(data, RecipeChoices.NONE);
            CraftPlan afterClear = plan(data, cleared);
            assertSamePlan(automatic, afterClear, "clearing choices must restore the exact plan: " + context);
        }
        assertTrue(fixedRecipes >= 20, "random cases must cover fixed recipes, got " + fixedRecipes);
        assertTrue(fixedIngredients >= 20, "random cases must cover fixed ingredients, got " + fixedIngredients);
    }

    private static String describe(CaseData data, RecipeChoices choices, CraftPlan plan) {
        StringBuilder out = new StringBuilder();
        out.append("amount=")
            .append(data.amount)
            .append(" initial=");
        for (int i = 0; i < ITEMS; i++) {
            if (data.initial[i] > 0) {
                out.append(i)
                    .append('=')
                    .append(data.initial[i])
                    .append(',');
            }
        }
        out.append(" fixedRecipes=");
        for (Map.Entry<ItemKey, String> entry : choices.fixedRecipes()
            .entrySet()) {
            out.append(indexOf(data.keys, entry.getKey()))
                .append(':')
                .append(
                    entry.getValue()
                        .substring(0, 6))
                .append(',');
        }
        out.append(" fixedIngredients=");
        for (RecipeChoices.IngredientChoice choice : choices.fixedIngredients()
            .values()) {
            out.append(choice.isItem() ? indexOf(data.keys, choice.getItem()) : "*")
                .append(',');
        }
        out.append(" recipes=[");
        for (RecipeSpec spec : data.recipes) {
            out.append(spec.outputIndex)
                .append('x')
                .append(spec.outputCount)
                .append(':')
                .append(
                    spec.recipe.getId()
                        .substring(0, 6))
                .append('[');
            for (int slot = 0; slot < spec.options.length; slot++) {
                out.append('(');
                for (int option : spec.options[slot]) {
                    out.append(option)
                        .append(' ');
                }
                out.append(')');
            }
            out.append(']');
        }
        out.append("] planSteps=[");
        for (CraftStep step : plan.getSteps()) {
            out.append(
                indexOf(
                    data.keys,
                    step.getRecipe()
                        .getOutputKey()))
                .append('x')
                .append(step.getTimes())
                .append(':')
                .append(
                    step.getRecipe()
                        .getId()
                        .substring(0, 6))
                .append('{');
            for (Map.Entry<ItemKey, Long> used : step.getItemsUsed()
                .entrySet()) {
                out.append(indexOf(data.keys, used.getKey()))
                    .append('=')
                    .append(used.getValue())
                    .append(',');
            }
            out.append('}');
        }
        out.append("] missing={");
        for (Map.Entry<ItemKey, Long> missing : plan.getMissingItems()
            .entrySet()) {
            out.append(indexOf(data.keys, missing.getKey()))
                .append('=')
                .append(missing.getValue())
                .append(',');
        }
        out.append('}');
        return out.toString();
    }

    private static CaseData generate(Random random) {
        CaseData data = new CaseData();
        data.items = new Item[ITEMS];
        data.keys = new ItemKey[ITEMS];
        for (int i = 0; i < ITEMS; i++) {
            data.items[i] = TestItems.item();
            data.keys[i] = ItemKey.of(stack(data.items[i], 1));
        }
        data.source = new TestRecipeSource();
        data.recipes = new ArrayList<RecipeSpec>();
        data.specByRecipe = new IdentityHashMap<CraftRecipe, RecipeSpec>();
        for (int output = 0; output < FIRST_RAW; output++) {
            int count = 1 + random.nextInt(2);
            for (int r = 0; r < count; r++) {
                RecipeSpec spec = new RecipeSpec();
                spec.outputIndex = output;
                spec.outputCount = 1 + random.nextInt(2);
                int slots = 1 + random.nextInt(2);
                spec.options = new int[slots][];
                spec.ingredientKeys = new String[slots];
                Ingredient[] ingredients = new Ingredient[slots];
                for (int slot = 0; slot < slots; slot++) {
                    int higher = ITEMS - output - 1;
                    int optionCount = higher >= 2 && random.nextInt(100) < 45 ? 2 : 1;
                    int[] options = new int[optionCount];
                    for (int option = 0; option < optionCount; option++) {
                        int picked;
                        do {
                            picked = output + 1 + random.nextInt(ITEMS - output - 1);
                        } while (contains(options, option, picked));
                        options[option] = picked;
                    }
                    Arrays.sort(options);
                    spec.options[slot] = options;
                    ItemStack[] accepted = new ItemStack[options.length];
                    for (int option = 0; option < options.length; option++) {
                        accepted[option] = stack(data.items[options[option]], 1);
                    }
                    ingredients[slot] = Ingredient.of(accepted);
                    spec.ingredientKeys[slot] = RecipeIdentity.ingredientKey(ingredients[slot]);
                }
                spec.recipe = CraftRecipe.of(stack(data.items[output], spec.outputCount), ingredients);
                data.recipes.add(spec);
                data.specByRecipe.put(spec.recipe, spec);
                data.source.add(spec.recipe);
            }
        }
        data.initial = new int[ITEMS];
        data.stock = new LinkedHashMap<ItemKey, Long>();
        for (int i = FIRST_RAW; i < ITEMS; i++) {
            int count = random.nextInt(4);
            data.initial[i] = count;
            if (count > 0) {
                data.stock.put(data.keys[i], Long.valueOf(count));
            }
        }
        data.amount = 1 + random.nextInt(2);
        return data;
    }

    private static boolean contains(int[] values, int length, int wanted) {
        for (int i = 0; i < length; i++) {
            if (values[i] == wanted) {
                return true;
            }
        }
        return false;
    }

    private static RecipeChoices choose(CaseData data, Random random) {
        Map<ItemKey, String> fixedRecipes = new LinkedHashMap<ItemKey, String>();
        List<Integer> outputs = new ArrayList<Integer>();
        for (int output = 0; output < FIRST_RAW; output++) {
            if (recipesFor(data, output).size() > 1) {
                outputs.add(Integer.valueOf(output));
            }
        }
        Collections.shuffle(outputs, random);
        if (!outputs.isEmpty()) {
            int picks = 1 + random.nextInt(Math.min(2, outputs.size()));
            for (int i = 0; i < picks; i++) {
                int output = outputs.get(i)
                    .intValue();
                List<RecipeSpec> recipes = recipesFor(data, output);
                RecipeSpec chosen = recipes.get(random.nextInt(recipes.size()));
                fixedRecipes.put(data.keys[output], chosen.recipe.getId());
            }
        }
        Map<String, int[]> uniqueOptions = new LinkedHashMap<String, int[]>();
        List<String> multiOptionKeys = new ArrayList<String>();
        for (RecipeSpec spec : data.recipes) {
            for (int slot = 0; slot < spec.options.length; slot++) {
                String key = spec.ingredientKeys[slot];
                if (!uniqueOptions.containsKey(key)) {
                    uniqueOptions.put(key, spec.options[slot]);
                    if (spec.options[slot].length > 1) {
                        multiOptionKeys.add(key);
                    }
                }
            }
        }
        Map<String, RecipeChoices.IngredientChoice> fixedIngredients = new LinkedHashMap<String, RecipeChoices.IngredientChoice>();
        Collections.shuffle(multiOptionKeys, random);
        for (String key : multiOptionKeys) {
            int[] options = uniqueOptions.get(key);
            int option = options[random.nextInt(options.length)];
            fixedIngredients.put(key, RecipeChoices.IngredientChoice.item(data.keys[option]));
        }
        return RecipeChoices.of(fixedRecipes, fixedIngredients);
    }

    private static List<RecipeSpec> recipesFor(CaseData data, int output) {
        List<RecipeSpec> result = new ArrayList<RecipeSpec>();
        for (RecipeSpec spec : data.recipes) {
            if (spec.outputIndex == output) {
                result.add(spec);
            }
        }
        return result;
    }

    private static RecipeChoices cleared(RecipeChoices choices) {
        RecipeChoices result = choices;
        for (ItemKey item : new ArrayList<ItemKey>(
            choices.fixedRecipes()
                .keySet())) {
            result = result.withRecipe(item, null);
        }
        for (String key : new ArrayList<String>(
            choices.fixedIngredients()
                .keySet())) {
            result = result.withIngredient(key, null);
        }
        assertFalse(result.hasChoices());
        return result;
    }

    private static void assertFixedChoices(CaseData data, RecipeChoices choices, CraftPlan plan) {
        for (CraftStep step : plan.getSteps()) {
            CraftRecipe recipe = step.getRecipe();
            ItemKey output = recipe.getOutputKey();
            String fixed = choices.fixedRecipe(output);
            if (fixed != null) {
                assertEquals(fixed, recipe.getId(), "a step must use the fixed recipe for " + output);
            }
            RecipeSpec spec = data.specByRecipe.get(recipe);
            if (spec == null) {
                continue;
            }
            Map<ItemKey, Long> used = step.getItemsUsed();
            for (int slot = 0; slot < spec.options.length; slot++) {
                RecipeChoices.IngredientChoice choice = choices.fixedIngredientKey(spec.ingredientKeys[slot]);
                if (choice == null || !choice.isItem()) {
                    continue;
                }
                Set<ItemKey> allowedByOtherSlots = new HashSet<ItemKey>();
                for (int other = 0; other < spec.options.length; other++) {
                    if (other == slot) {
                        continue;
                    }
                    for (int option : spec.options[other]) {
                        allowedByOtherSlots.add(data.keys[option]);
                    }
                }
                for (int option : spec.options[slot]) {
                    ItemKey optionKey = data.keys[option];
                    if (optionKey.equals(choice.getItem())) {
                        continue;
                    }
                    if (used.containsKey(optionKey) && !allowedByOtherSlots.contains(optionKey)) {
                        fail("fixed ingredient " + choice.getItem() + " was not respected: " + used);
                    }
                }
            }
        }
    }

    private static long totalTaken(CraftPlan plan) {
        long total = 0L;
        for (Long value : plan.getItemsTaken()
            .values()) {
            total += value.longValue();
        }
        return total;
    }

    private static void assertSamePlan(CraftPlan expected, CraftPlan actual, String message) {
        assertEquals(expected.getTargetKey(), actual.getTargetKey(), message);
        assertEquals(expected.getTargetAmount(), actual.getTargetAmount(), message);
        assertEquals(expected.isPossible(), actual.isPossible(), message);
        assertEquals(expected.getProblem(), actual.getProblem(), message);
        assertEquals(expected.getProblemMessage(), actual.getProblemMessage(), message);
        assertEquals(expected.getItemsTaken(), actual.getItemsTaken(), message);
        assertEquals(expected.getItemsLeft(), actual.getItemsLeft(), message);
        assertEquals(expected.getFluidUsed(), actual.getFluidUsed(), message);
        assertEquals(expected.getMissingItems(), actual.getMissingItems(), message);
        assertEquals(expected.getMissingFluids(), actual.getMissingFluids(), message);
        assertEquals(
            expected.getTools()
                .size(),
            actual.getTools()
                .size(),
            message);
        assertEquals(
            expected.getSteps()
                .size(),
            actual.getSteps()
                .size(),
            message);
        for (int i = 0; i < expected.getSteps()
            .size(); i++) {
            CraftStep left = expected.getSteps()
                .get(i);
            CraftStep right = actual.getSteps()
                .get(i);
            assertEquals(left.getRecipe(), right.getRecipe(), message);
            assertEquals(left.getTimes(), right.getTimes(), message);
            assertEquals(left.getItemsUsed(), right.getItemsUsed(), message);
            assertEquals(left.getFluidUsed(), right.getFluidUsed(), message);
            assertEquals(left.getToolUses(), right.getToolUses(), message);
        }
    }

    private static BruteResult bruteForce(CaseData data, RecipeChoices choices) {
        int[] start = data.initial.clone();
        PriorityQueue<BruteState> queue = new PriorityQueue<BruteState>();
        Set<String> visited = new HashSet<String>();
        int serial = 0;
        BruteState first = new BruteState(start, 0L, 0L, serial++);
        queue.add(first);
        visited.add(stateKey(start));
        while (!queue.isEmpty()) {
            BruteState current = queue.poll();
            if (current.inventory[0] >= data.amount) {
                return new BruteResult(true, current.material);
            }
            if (visited.size() > MAX_STATES) {
                throw new AssertionError("brute force state cap exceeded");
            }
            for (RecipeSpec spec : data.recipes) {
                String fixedId = choices.fixedRecipe(data.keys[spec.outputIndex]);
                if (fixedId != null && !fixedId.equals(spec.recipe.getId())) {
                    continue;
                }
                List<int[]> combinations = combinations(data, spec, choices);
                for (int[] selected : combinations) {
                    int[] consumed = new int[ITEMS];
                    boolean enough = true;
                    for (int item : selected) {
                        consumed[item]++;
                        if (consumed[item] > current.inventory[item]) {
                            enough = false;
                        }
                    }
                    if (!enough) {
                        continue;
                    }
                    int[] next = current.inventory.clone();
                    long material = current.material;
                    for (int i = 0; i < ITEMS; i++) {
                        if (consumed[i] <= 0) {
                            continue;
                        }
                        next[i] -= consumed[i];
                        if (i >= FIRST_RAW) {
                            material += consumed[i];
                        }
                    }
                    next[spec.outputIndex] += spec.outputCount;
                    if (next[spec.outputIndex] > MAX_COUNT) {
                        continue;
                    }
                    String key = stateKey(next);
                    if (!visited.add(key)) {
                        continue;
                    }
                    queue.add(new BruteState(next, material, current.crafts + 1L, serial++));
                }
            }
        }
        return new BruteResult(false, 0L);
    }

    private static List<int[]> combinations(CaseData data, RecipeSpec spec, RecipeChoices choices) {
        List<int[]> result = new ArrayList<int[]>();
        result.add(new int[0]);
        for (int slot = 0; slot < spec.options.length; slot++) {
            RecipeChoices.IngredientChoice choice = choices.fixedIngredientKey(spec.ingredientKeys[slot]);
            int[] allowed;
            if (choice != null && choice.isItem()) {
                int index = indexOf(data.keys, choice.getItem());
                if (index < 0 || !contains(spec.options[slot], spec.options[slot].length, index)) {
                    return Collections.emptyList();
                }
                allowed = new int[] { index };
            } else {
                allowed = spec.options[slot];
            }
            List<int[]> next = new ArrayList<int[]>();
            for (int[] prefix : result) {
                for (int option : allowed) {
                    int[] extended = Arrays.copyOf(prefix, prefix.length + 1);
                    extended[prefix.length] = option;
                    next.add(extended);
                }
            }
            result = next;
        }
        return result;
    }

    private static int indexOf(ItemKey[] keys, ItemKey wanted) {
        for (int i = 0; i < keys.length; i++) {
            if (keys[i].equals(wanted)) {
                return i;
            }
        }
        return -1;
    }

    private static String stateKey(int[] inventory) {
        StringBuilder builder = new StringBuilder(inventory.length * 3);
        for (int value : inventory) {
            builder.append(value)
                .append(',');
        }
        return builder.toString();
    }

    private static final class CaseData {

        Item[] items;
        ItemKey[] keys;
        int[] initial;
        Map<ItemKey, Long> stock;
        TestRecipeSource source;
        List<RecipeSpec> recipes;
        Map<CraftRecipe, RecipeSpec> specByRecipe;
        int amount;
    }

    private static final class RecipeSpec {

        int outputIndex;
        int outputCount;
        CraftRecipe recipe;
        String[] ingredientKeys;
        int[][] options;
    }

    private static final class BruteState implements Comparable<BruteState> {

        final int[] inventory;
        final long material;
        final long crafts;
        final int serial;

        BruteState(int[] inventory, long material, long crafts, int serial) {
            this.inventory = inventory;
            this.material = material;
            this.crafts = crafts;
            this.serial = serial;
        }

        @Override
        public int compareTo(BruteState other) {
            if (material != other.material) {
                return material < other.material ? -1 : 1;
            }
            if (crafts != other.crafts) {
                return crafts < other.crafts ? -1 : 1;
            }
            return Integer.compare(serial, other.serial);
        }
    }

    private static final class BruteResult {

        final boolean possible;
        final long material;

        BruteResult(boolean possible, long material) {
            this.possible = possible;
            this.material = material;
        }
    }
}
