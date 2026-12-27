package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.RecipeCacheTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.craft.RecipeCacheTestSupport.tagged;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class RecipeCacheRandomTest {

    @TempDir
    File tempDir;

    @Test
    void cacheAndScratchGiveIdenticalPlansForFiveHundredRandomCases() {
        long seed = 20261226L;
        Random setup = new Random(seed);
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        List<ItemStack> specs = new ArrayList<ItemStack>();
        for (int i = 0; i < 12; i++) {
            Item item = names.item("test:item_" + i);
            ItemStack stack;
            if (i % 4 == 1) {
                stack = new ItemStack(item, 1, 1);
            } else if (i % 4 == 2) {
                stack = tagged(item, 1, "tier", i % 3 + 1);
            } else {
                stack = stack(item, 1);
            }
            specs.add(stack);
        }
        RecipeCacheTestSupport.FakeOres ores = new RecipeCacheTestSupport.FakeOres();
        ores.register("test:ore_one", specs.get(1), specs.get(2), specs.get(5));
        ores.register("test:ore_two", specs.get(0), specs.get(3), specs.get(7), specs.get(9));

        List<RecipeSpec> recipeSpecs = new ArrayList<RecipeSpec>();
        for (int outputIndex = 4; outputIndex < specs.size(); outputIndex++) {
            ItemStack output = specs.get(outputIndex)
                .copy();
            output.stackSize = 1 + setup.nextInt(2);
            int kind = setup.nextInt(3);
            if (kind == 0) {
                String oreName = setup.nextBoolean() ? "test:ore_one" : "test:ore_two";
                recipeSpecs.add(RecipeSpec.ore(output, oreName));
            } else if (kind == 1) {
                int width = 1 + setup.nextInt(2);
                int height = 1 + setup.nextInt(2);
                ItemStack[] inputs = new ItemStack[width * height];
                for (int slot = 0; slot < inputs.length; slot++) {
                    if (setup.nextInt(5) != 0) {
                        int ingredient = setup.nextInt(outputIndex);
                        inputs[slot] = specs.get(ingredient)
                            .copy();
                    }
                }
                if (allNull(inputs)) {
                    inputs[0] = specs.get(setup.nextInt(outputIndex))
                        .copy();
                }
                recipeSpecs.add(RecipeSpec.shaped(output, width, height, inputs));
            } else {
                int count = 1 + setup.nextInt(2);
                List<ItemStack> inputs = new ArrayList<ItemStack>();
                for (int i = 0; i < count; i++) {
                    inputs.add(
                        specs.get(setup.nextInt(outputIndex))
                            .copy());
                }
                recipeSpecs.add(RecipeSpec.shapeless(output, inputs));
            }
        }

        RecipeCacheTestSupport.Counter firstCounter = new RecipeCacheTestSupport.Counter();
        List<IRecipe> recipes = materialize(recipeSpecs, specs, ores, firstCounter);
        File cacheFile = new File(tempDir, "random.cache");
        RecipeCache built = RecipeCache.prepare(RecipeSnapshot.read(recipes, names, ores), cacheFile, names, null);
        assertTrue(
            built.getReport()
                .contains("rebuilt"),
            built.getReport());

        RecipeCacheTestSupport.Counter reloadCounter = new RecipeCacheTestSupport.Counter();
        List<IRecipe> reloadedRecipes = materialize(recipeSpecs, specs, ores, reloadCounter);
        RecipeCache cached = RecipeCache
            .prepare(RecipeSnapshot.read(reloadedRecipes, names, ores), cacheFile, names, null);
        assertEquals(0, reloadCounter.matches, "reloaded cache must not confirm recipes");
        assertEquals(0, reloadCounter.results);
        assertTrue(
            cached.getReport()
                .contains("used"),
            cached.getReport());

        RecipeSource scratch = new CraftingRecipeSource(recipes);

        Random plans = new Random(seed + 1L);
        int possible = 0;
        int impossible = 0;
        for (int caseIndex = 0; caseIndex < 500; caseIndex++) {
            Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
            for (int i = 0; i < specs.size(); i++) {
                int amount = i < 4 ? plans.nextInt(35) : plans.nextInt(8);
                if (amount > 0) {
                    stock.put(ItemKey.of(specs.get(i)), Long.valueOf(amount));
                }
            }
            ItemStack target = specs.get(plans.nextInt(specs.size()))
                .copy();
            target.stackSize = 1;
            long amount = 1L + plans.nextInt(6);
            List<ItemKey> preferred = new ArrayList<ItemKey>();
            if (plans.nextInt(4) == 0) {
                int count = 1 + plans.nextInt(2);
                for (int i = 0; i < count; i++) {
                    preferred.add(ItemKey.of(specs.get(plans.nextInt(specs.size()))));
                }
            }

            CraftPlan fromCache = CraftPlanner
                .plan(target, amount, stock, cached, FluidStore.empty(), FluidOption.AUTO, preferred);
            CraftPlan fromScratch = CraftPlanner
                .plan(target, amount, stock, scratch, FluidStore.empty(), FluidOption.AUTO, preferred);
            if (fromCache.isPossible()) {
                possible++;
            } else {
                impossible++;
            }
            assertPlansEqual(fromCache, fromScratch, caseIndex);
        }
        assertTrue(possible > 10, "too few possible random plans: " + possible);
        assertTrue(impossible > 10, "too few impossible random plans: " + impossible);
    }

    private static boolean allNull(ItemStack[] inputs) {
        for (ItemStack input : inputs) {
            if (input != null) {
                return false;
            }
        }
        return true;
    }

    private static List<IRecipe> materialize(List<RecipeSpec> recipeSpecs, List<ItemStack> specs,
        RecipeCacheTestSupport.FakeOres ores, RecipeCacheTestSupport.Counter counter) {
        List<IRecipe> recipes = new ArrayList<IRecipe>();
        for (RecipeSpec spec : recipeSpecs) {
            switch (spec.kind) {
                case SHAPED:
                    recipes.add(
                        new RecipeCacheTestSupport.CountingShaped(
                            counter,
                            spec.width,
                            spec.height,
                            spec.inputs,
                            spec.output.copy()));
                    break;
                case SHAPELESS:
                    List<ItemStack> shapeless = new ArrayList<ItemStack>();
                    for (ItemStack input : spec.inputs) {
                        shapeless.add(input.copy());
                    }
                    recipes.add(new RecipeCacheTestSupport.CountingShapeless(counter, spec.output.copy(), shapeless));
                    break;
                case ORE:
                    recipes.add(
                        new RecipeCacheTestSupport.CountingOreRecipe(counter, spec.output.copy(), ores.list(spec.ore)));
                    break;
                default:
                    throw new AssertionError(spec.kind);
            }
        }
        return recipes;
    }

    private static void assertPlansEqual(CraftPlan expected, CraftPlan actual, int caseIndex) {
        String context = "random plan " + caseIndex;
        assertEquals(expected.getTargetKey(), actual.getTargetKey(), context);
        assertEquals(expected.getTargetAmount(), actual.getTargetAmount(), context);
        assertEquals(expected.isPossible(), actual.isPossible(), context);
        assertEquals(expected.getProblem(), actual.getProblem(), context);
        assertEquals(expected.getItemsTaken(), actual.getItemsTaken(), context);
        assertEquals(expected.getItemsLeft(), actual.getItemsLeft(), context);
        assertEquals(expected.getLeftovers(), actual.getLeftovers(), context);
        assertEquals(expected.getFluidUsed(), actual.getFluidUsed(), context);
        assertEquals(expected.getMissingItems(), actual.getMissingItems(), context);
        assertEquals(expected.getMissingFluids(), actual.getMissingFluids(), context);
        assertEquals(
            expected.getSteps()
                .size(),
            actual.getSteps()
                .size(),
            context);
        for (int i = 0; i < expected.getSteps()
            .size(); i++) {
            CraftStep first = expected.getSteps()
                .get(i);
            CraftStep second = actual.getSteps()
                .get(i);
            assertEquals(first.getTimes(), second.getTimes(), context + " step " + i);
            assertEquals(first.getItemsUsed(), second.getItemsUsed(), context + " step " + i);
            assertEquals(first.getFluidUsed(), second.getFluidUsed(), context + " step " + i);
            assertEquals(first.getToolUses(), second.getToolUses(), context + " step " + i);
            assertRecipesEqual(first.getRecipe(), second.getRecipe(), context + " recipe " + i);
        }
        assertEquals(
            expected.getTools()
                .size(),
            actual.getTools()
                .size(),
            context);
        for (int i = 0; i < expected.getTools()
            .size(); i++) {
            ToolSummary first = expected.getTools()
                .get(i);
            ToolSummary second = actual.getTools()
                .get(i);
            assertEquals(first.getKind(), second.getKind(), context + " tool " + i);
            assertEquals(first.getUsesNeeded(), second.getUsesNeeded(), context + " tool " + i);
            assertEquals(first.getToolsTaken(), second.getToolsTaken(), context + " tool " + i);
            assertEquals(first.getToolsCrafted(), second.getToolsCrafted(), context + " tool " + i);
            assertEquals(first.getToolsBroken(), second.getToolsBroken(), context + " tool " + i);
            assertEquals(first.getToolsReturned(), second.getToolsReturned(), context + " tool " + i);
        }
    }

    private static void assertRecipesEqual(CraftRecipe expected, CraftRecipe actual, String context) {
        assertEquals(expected.getOutputKey(), actual.getOutputKey(), context);
        assertEquals(expected.getOutputCount(), actual.getOutputCount(), context);
        assertEquals(
            expected.getIngredients()
                .size(),
            actual.getIngredients()
                .size(),
            context);
        for (int i = 0; i < expected.getIngredients()
            .size(); i++) {
            assertEquals(
                acceptedKeys(
                    expected.getIngredients()
                        .get(i)),
                acceptedKeys(
                    actual.getIngredients()
                        .get(i)),
                context + " ingredient " + i);
        }
        assertEquals(stackKeys(expected.getLeftovers()), stackKeys(actual.getLeftovers()), context);
    }

    private static List<ItemKey> acceptedKeys(Ingredient ingredient) {
        List<ItemKey> keys = new ArrayList<ItemKey>();
        for (ItemStack stack : ingredient.getAccepted()) {
            keys.add(ItemKey.of(stack));
        }
        return keys;
    }

    private static List<String> stackKeys(List<ItemStack> stacks) {
        List<String> keys = new ArrayList<String>();
        for (ItemStack stack : stacks) {
            keys.add(ItemKey.of(stack) + "x" + stack.stackSize);
        }
        return keys;
    }

    private static final class RecipeSpec {

        enum Kind {
            SHAPED,
            SHAPELESS,
            ORE
        }

        final Kind kind;
        final ItemStack output;
        final int width;
        final int height;
        final ItemStack[] inputs;
        final String ore;

        private RecipeSpec(Kind kind, ItemStack output, int width, int height, ItemStack[] inputs, String ore) {
            this.kind = kind;
            this.output = output;
            this.width = width;
            this.height = height;
            this.inputs = inputs;
            this.ore = ore;
        }

        static RecipeSpec shaped(ItemStack output, int width, int height, ItemStack[] inputs) {
            return new RecipeSpec(Kind.SHAPED, output, width, height, inputs, null);
        }

        static RecipeSpec shapeless(ItemStack output, List<ItemStack> inputs) {
            return new RecipeSpec(Kind.SHAPELESS, output, -1, -1, inputs.toArray(new ItemStack[inputs.size()]), null);
        }

        static RecipeSpec ore(ItemStack output, String ore) {
            return new RecipeSpec(Kind.ORE, output, -1, -1, new ItemStack[0], ore);
        }
    }
}
