package io.github.miguelsilvaporto.sccport.craft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Random network rules with planner availability parity and no-loss execution checks. */
class RuleRandomTest {

    private static final class FakeCodec implements RecipeRules.KeyCodec {

        private final Map<ItemKey, String> forward = new HashMap<ItemKey, String>();
        private final Map<String, ItemKey> backward = new HashMap<String, ItemKey>();
        private int next = 1;

        @Override
        public String encode(ItemKey key) {
            String encoded = forward.get(key);
            if (encoded == null) {
                encoded = "k" + (next++);
                forward.put(key, encoded);
                backward.put(encoded, key);
            }
            return encoded;
        }

        @Override
        public ItemKey decode(String encoded) {
            return backward.get(encoded);
        }
    }

    private static CraftRecipe recipe(ItemStack output, String id, ItemStack... ingredients) {
        List<Ingredient> slots = new ArrayList<Ingredient>();
        for (ItemStack ingredient : ingredients) {
            slots.add(Ingredient.of(ingredient));
        }
        return CraftRecipe.of(output, slots, id);
    }

    private static CraftRecipe machine(ItemStack output, String id, String type, ItemStack... ingredients) {
        List<Ingredient> slots = new ArrayList<Ingredient>();
        for (ItemStack ingredient : ingredients) {
            slots.add(Ingredient.of(ingredient));
        }
        return CraftRecipe.machine(output, type, Collections.<Ingredient>emptyList(), slots);
    }

    private static ItemKey key(Item item) {
        return ItemKey.of(TestItems.stack(item, 1));
    }

    @Test
    void randomRulesHoldForPlannerAvailabilityAndExecution() {
        Random random = new Random(20261227L);
        int plans = 0;
        int blocked = 0;
        int preferredChosen = 0;
        for (int caseIndex = 0; caseIndex < 120; caseIndex++) {
            Item target = TestItems.item();
            Item baseA = TestItems.item();
            Item baseB = TestItems.item();
            Item baseC = TestItems.item();
            Item extra = TestItems.item();
            ItemStack targetStack = TestItems.stack(target, 1);
            ItemKey targetKey = key(target);
            FakeCodec codec = new FakeCodec();
            String ruleKey = codec.encode(targetKey);
            TestRecipeSource source = new TestRecipeSource();
            List<CraftRecipe> candidates = new ArrayList<CraftRecipe>();
            ItemStack baseAStack = TestItems.stack(baseA, 1);
            ItemStack baseBStack = TestItems.stack(baseB, 1);
            ItemStack baseCStack = TestItems.stack(baseC, 1);
            ItemStack extraStack = TestItems.stack(extra, 1);
            List<CraftRecipe> pool = Arrays.asList(
                recipe(targetStack, "craft:a", baseAStack),
                recipe(targetStack, "craft:b", baseBStack),
                machine(targetStack, "machine:c", "test:furnace", baseCStack),
                machine(targetStack, "machine:d", "test:crusher", extraStack),
                CraftRecipe
                    .of(targetStack, Arrays.asList(Ingredient.of(baseAStack, baseBStack, baseCStack)), "mix:ab"));
            Collections.shuffle(pool, random);
            int recipeCount = 2 + random.nextInt(4);
            for (int i = 0; i < recipeCount; i++) {
                CraftRecipe candidate = pool.get(i);
                source.add(candidate);
                candidates.add(candidate);
            }
            RecipeRules rules = new RecipeRules(codec, new RecipeRules.TagMatcher() {

                @Override
                public boolean matches(ItemKey item, String tag) {
                    return tag.equals("all");
                }
            });
            int action = random.nextInt(10);
            if (action == 0) {
                rules.apply("never\t" + ruleKey + "\t" + RecipeRules.CRAFTING_TYPE + "\t1", "test", 1L);
            } else if (action == 1) {
                rules.apply(
                    "never\t" + ruleKey
                        + "\t="
                        + candidates.get(random.nextInt(candidates.size()))
                            .getId()
                        + "\t1",
                    "test",
                    1L);
            } else if (action == 2) {
                rules.apply(
                    "front\t" + ruleKey
                        + "\t"
                        + RecipeRules.recipeType(candidates.get(random.nextInt(candidates.size()))),
                    "test",
                    1L);
            } else if (action == 3) {
                rules.apply(
                    "pick\t" + ruleKey
                        + "\t"
                        + candidates.get(random.nextInt(candidates.size()))
                            .getId(),
                    "test",
                    1L);
            } else if (action == 4) {
                rules.apply("never\t@" + "test:furnace\ttest:furnace\t1", "test", 1L);
            } else if (action == 5) {
                rules.apply("front\t" + RecipeRules.MAT_ALL + "\t" + codec.encode(key(baseC)) + "\t1", "test", 1L);
            } else if (action == 6) {
                rules.apply("move\t" + RecipeRules.MAT_ALL + "\t" + codec.encode(key(baseB)) + "\t1", "test", 1L);
                rules.apply("move\t" + RecipeRules.MAT_ALL + "\t" + codec.encode(key(baseA)) + "\t1", "test", 1L);
            } else if (action == 7) {
                rules.apply("pick\t@" + "test:furnace\ttest:furnace", "test", 1L);
            }
            Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
            for (Item base : Arrays.asList(baseA, baseB, baseC, extra)) {
                int amount = random.nextInt(4);
                if (amount > 0) {
                    stock.put(key(base), Long.valueOf(amount));
                }
            }
            RecipeChoices choices = RecipeChoices.NONE;
            if (random.nextInt(3) == 0) {
                choices = choices.withRecipe(
                    targetKey,
                    candidates.get(0)
                        .getId());
            }
            CraftPlan plan = CraftPlanner.plan(
                targetStack,
                1L,
                stock,
                source,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey>emptyList(),
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet(),
                Collections.<String>emptySet(),
                choices,
                rules);
            boolean plannerSays = plan.isPossible();
            AvailabilityRecipes graph = AvailabilityRecipes.of(source);
            if (choices.fixedRecipe(targetKey) == null) {
                boolean available = AvailabilityChecker.canMake(
                    graph,
                    targetStack,
                    1L,
                    stock,
                    FluidStore.empty(),
                    FluidOption.AUTO,
                    Collections.<ItemKey, Long>emptyMap(),
                    Collections.<ItemKey>emptySet(),
                    Collections.<String>emptySet(),
                    rules) == AvailabilityChecker.Verdict.YES;
                assertEquals(
                    plannerSays,
                    available,
                    "planner/availability differ in case " + caseIndex
                        + " action="
                        + action
                        + " rules="
                        + rules.encode()
                        + " stock="
                        + stock);
            }
            if (!plannerSays) {
                blocked++;
                continue;
            }
            plans++;
            String preferred = rules.preferredRecipe(targetKey);
            boolean chosenPreferred = false;
            for (CraftStep step : plan.getSteps()) {
                CraftRecipe stepRecipe = step.getRecipe();
                assertFalse(rules.forbidsRecipe(stepRecipe), "forbidden recipe planned in case " + caseIndex);
                if (stepRecipe.getOutputKey()
                    .equals(targetKey)
                    && stepRecipe.getId()
                        .equals(preferred)) {
                    chosenPreferred = true;
                }
            }
            boolean preferredUsable = false;
            if (preferred != null) {
                for (CraftRecipe candidate : candidates) {
                    if (!candidate.getId()
                        .equals(preferred) || rules.forbidsRecipe(candidate)) {
                        continue;
                    }
                    boolean hasIngredients = true;
                    for (Ingredient ingredient : candidate.getIngredients()) {
                        boolean any = false;
                        for (ItemStack accepted : ingredient.getAccepted()) {
                            Long have = stock.get(ItemKey.of(accepted));
                            if (have != null && have.longValue() > 0L) {
                                any = true;
                                break;
                            }
                        }
                        if (!any) {
                            hasIngredients = false;
                            break;
                        }
                    }
                    if (hasIngredients) {
                        preferredUsable = true;
                        break;
                    }
                }
            }
            if (preferredUsable) {
                assertTrue(chosenPreferred, "usable preferred recipe not used in case " + caseIndex);
                preferredChosen++;
            }
            List<CraftStep> firstSteps = plan.getSteps();
            CraftPlan second = CraftPlanner.plan(
                targetStack,
                1L,
                stock,
                source,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey>emptyList(),
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet(),
                Collections.<String>emptySet(),
                choices,
                rules);
            assertEquals(
                firstSteps.size(),
                second.getSteps()
                    .size());
            for (int i = 0; i < firstSteps.size(); i++) {
                assertEquals(
                    firstSteps.get(i)
                        .getRecipe()
                        .getId(),
                    second.getSteps()
                        .get(i)
                        .getRecipe()
                        .getId());
                assertEquals(
                    firstSteps.get(i)
                        .getTimes(),
                    second.getSteps()
                        .get(i)
                        .getTimes());
            }
            TestInventory inventory = new TestInventory(18);
            int slot = 0;
            Map<ItemKey, Long> expected = new LinkedHashMap<ItemKey, Long>();
            for (Map.Entry<ItemKey, Long> entry : stock.entrySet()) {
                long left = entry.getValue()
                    .longValue();
                expected.put(entry.getKey(), Long.valueOf(left));
                while (left > 0L) {
                    int chunk = (int) Math.min(64L, left);
                    inventory.put(
                        slot++,
                        entry.getKey()
                            .toStack(chunk));
                    left -= chunk;
                }
            }
            for (CraftStep step : plan.getSteps()) {
                for (Map.Entry<ItemKey, Long> used : step.getItemsUsed()
                    .entrySet()) {
                    long have = expected.getOrDefault(used.getKey(), Long.valueOf(0L))
                        .longValue();
                    assertTrue(have >= used.getValue(), "case " + caseIndex + " took missing material");
                    long left = have - used.getValue();
                    if (left <= 0L) {
                        expected.remove(used.getKey());
                    } else {
                        expected.put(used.getKey(), Long.valueOf(left));
                    }
                }
                CraftRecipe recipe = step.getRecipe();
                long produced = (long) recipe.getOutputCount() * step.getTimes();
                ItemKey outKey = recipe.getOutputKey();
                expected.put(
                    outKey,
                    Long.valueOf(
                        expected.getOrDefault(outKey, Long.valueOf(0L))
                            .longValue() + produced));
            }
            for (ItemKey key : new ArrayList<ItemKey>(expected.keySet())) {
                if (expected.get(key)
                    .longValue() <= 0L) {
                    expected.remove(key);
                }
            }
            ExecutionResult result = CraftExecutor
                .execute(plan, CraftTestUtil.inventories(inventory), FluidStore.empty());
            assertTrue(result.isSuccess(), "execution failed in case " + caseIndex + ": " + result.getReason());
            assertEquals(expected, CraftTestUtil.contents(inventory), "item conservation in case " + caseIndex);
        }
        assertTrue(plans > 20, "too few possible random rule plans: " + plans);
        assertTrue(blocked > 10, "too few blocked random rule plans: " + blocked);
        assertTrue(preferredChosen > 0, "random test never exercised a preferred recipe");
    }
}
