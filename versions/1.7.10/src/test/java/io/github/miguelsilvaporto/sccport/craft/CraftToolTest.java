package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.assertCount;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.contents;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.count;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.inventories;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.stock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.stream.Stream;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class CraftToolTest {

    static Stream<ToolVariant> variants() {
        return ToolVariant.all()
            .stream();
    }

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

    private static long totalToolItems(Map<ItemKey, Long> counts, Item item) {
        long total = 0L;
        for (Map.Entry<ItemKey, Long> entry : counts.entrySet()) {
            if (entry.getKey()
                .getItem() == item) {
                total += entry.getValue()
                    .longValue();
            }
        }
        return total;
    }

    private static long totalRemaining(Map<ItemKey, Long> counts, ToolVariant variant, Item tool) {
        long total = 0L;
        for (Map.Entry<ItemKey, Long> entry : counts.entrySet()) {
            if (entry.getKey()
                .getItem() == tool) {
                long remaining = variant.remaining(
                    tool,
                    entry.getKey()
                        .toStack(1));
                if (remaining < 0L) {
                    throw new AssertionError("tool remaining uses unknown");
                }
                total += remaining * entry.getValue()
                    .longValue();
            }
        }
        return total;
    }

    @ParameterizedTest
    @MethodSource("variants")
    void tenCraftsWithOneToolUseOneTool(ToolVariant variant) {
        int maxUses = 100;
        Item tool = variant.newTool(maxUses);
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 1), variant.fresh(tool)));

        ItemStack fresh = variant.fresh(tool);
        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 10L, stock(fresh, stack(base, 10)), source);
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));
        assertEquals(
            1,
            plan.getSteps()
                .size());
        assertEquals(
            10L,
            plan.getSteps()
                .get(0)
                .getTimes());
        assertEquals(
            1,
            plan.getTools()
                .size());
        ToolSummary summary = plan.getTools()
            .get(0);
        assertEquals(10L, summary.getUsesNeeded());
        assertEquals(1L, summary.getToolsTaken());
        assertEquals(0L, summary.getToolsCrafted());
        assertEquals(0L, summary.getToolsBroken());
        assertEquals(1L, summary.getToolsReturned());
        ToolKind kind = variant.kind(tool);
        assertEquals(
            Long.valueOf(10L),
            plan.getSteps()
                .get(0)
                .getToolUses()
                .get(kind));
        assertEquals(
            0L,
            count(
                plan.getSteps()
                    .get(0)
                    .getItemsUsed(),
                fresh));
        assertEquals(
            Long.valueOf(10L),
            plan.getSteps()
                .get(0)
                .getItemsUsed()
                .get(ItemKey.of(stack(base, 1))));

        ItemStack worn = variant.withRemaining(tool, maxUses, maxUses - 10);
        assertCount(plan.getItemsTaken(), fresh, 1L);
        assertCount(plan.getItemsTaken(), stack(base, 1), 10L);
        assertCount(plan.getItemsLeft(), stack(out, 1), 10L);
        assertCount(plan.getItemsLeft(), worn, 1L);

        TestInventory inventory = new TestInventory(10);
        inventory.put(0, fresh.copy());
        inventory.put(1, stack(base, 10));
        ExecutionResult result = CraftExecutor.execute(plan, inventories(inventory));
        assertTrue(result.isSuccess(), result.getReason());
        Map<ItemKey, Long> after = contents(inventory);
        assertEquals(1L, totalToolItems(after, tool));
        assertCount(after, worn, 1L);
        assertEquals(maxUses - 10L, totalRemaining(after, variant, tool));
        assertCount(after, stack(out, 1), 10L);
    }

    @ParameterizedTest
    @MethodSource("variants")
    void twoOrdersInARowUseTheSameTool(ToolVariant variant) {
        int maxUses = 100;
        Item tool = variant.newTool(maxUses);
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 1), variant.fresh(tool)));

        TestInventory inventory = new TestInventory(10);
        inventory.put(0, variant.fresh(tool));
        inventory.put(1, stack(base, 20));

        CraftPlan first = CraftPlanner
            .plan(stack(out, 1), 10L, stock(inventory.getStackInSlot(0), inventory.getStackInSlot(1)), source);
        assertTrue(first.isPossible());
        assertTrue(
            CraftExecutor.execute(first, inventories(inventory))
                .isSuccess());
        assertEquals(1L, totalToolItems(contents(inventory), tool));

        CraftPlan second = CraftPlanner.plan(stack(out, 1), 15L, contents(inventory), source);
        assertTrue(second.isPossible());
        ToolSummary summary = second.getTools()
            .get(0);
        assertEquals(1L, summary.getToolsTaken());
        assertEquals(0L, summary.getToolsCrafted());
        assertEquals(0L, summary.getToolsBroken());
        assertEquals(5L, summary.getUsesNeeded());
        assertTrue(
            CraftExecutor.execute(second, inventories(inventory))
                .isSuccess());

        Map<ItemKey, Long> after = contents(inventory);
        assertEquals(1L, totalToolItems(after, tool));
        assertEquals(maxUses - 15L, totalRemaining(after, variant, tool));
        assertCount(after, stack(out, 1), 15L);
    }

    @ParameterizedTest
    @MethodSource("variants")
    void wornToolInStorageIsUsedBeforeNewTool(ToolVariant variant) {
        int maxUses = 100;
        Item tool = variant.newTool(maxUses);
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 1), variant.fresh(tool)));

        ItemStack worn = variant.withRemaining(tool, maxUses, 10);
        ItemStack fresh = variant.fresh(tool);
        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 1L, stock(worn, fresh, stack(base, 1)), source);
        assertTrue(plan.isPossible());
        ToolSummary summary = plan.getTools()
            .get(0);
        assertEquals(1L, summary.getToolsTaken());
        assertEquals(0L, summary.getToolsCrafted());
        assertEquals(0L, summary.getToolsBroken());
        assertCount(plan.getItemsTaken(), worn, 1L);
        assertCount(plan.getItemsTaken(), fresh, 0L);
        ItemStack moreWorn = variant.withRemaining(tool, maxUses, 9);
        assertCount(plan.getItemsLeft(), moreWorn, 1L);

        TestInventory inventory = new TestInventory(6);
        inventory.put(0, worn.copy());
        inventory.put(1, fresh.copy());
        inventory.put(2, stack(base, 1));
        assertTrue(
            CraftExecutor.execute(plan, inventories(inventory))
                .isSuccess());
        Map<ItemKey, Long> after = contents(inventory);
        assertCount(after, moreWorn, 1L);
        assertCount(after, fresh, 1L);
        assertEquals(2L, totalToolItems(after, tool));
    }

    @ParameterizedTest
    @MethodSource("variants")
    void severalWornToolsAreCountedTogetherAndUsedMostWornFirst(ToolVariant variant) {
        int maxUses = 20;
        Item tool = variant.newTool(maxUses);
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 1), variant.fresh(tool)));

        // Most worn has 3 uses left, next has 5. Need 4: use 3 from the worn one (it breaks),
        // then 1 from the next. The freshest tool must stay untouched.
        ItemStack worn3 = variant.withRemaining(tool, maxUses, 3);
        ItemStack worn5 = variant.withRemaining(tool, maxUses, 5);
        ItemStack fresh = variant.fresh(tool);
        CraftPlan plan = CraftPlanner.plan(
            stack(out, 1),
            4L,
            stock(worn3, worn5, fresh, stack(base, 4)),
            source);
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()) + " " + plan.getProblemMessage());
        ToolSummary summary = plan.getTools().get(0);
        assertEquals(4L, summary.getUsesNeeded());
        assertEquals(2L, summary.getToolsTaken());
        assertEquals(0L, summary.getToolsCrafted());
        assertEquals(1L, summary.getToolsBroken());
        assertEquals(1L, summary.getToolsReturned());
        assertCount(plan.getItemsTaken(), worn3, 1L);
        assertCount(plan.getItemsTaken(), worn5, 1L);
        assertCount(plan.getItemsTaken(), fresh, 0L);
        assertCount(plan.getItemsLeft(), fresh, 1L);
        ItemStack worn5after = variant.withRemaining(tool, maxUses, 4);
        assertCount(plan.getItemsLeft(), worn5after, 1L);

        TestInventory inventory = new TestInventory(10);
        inventory.put(0, worn3.copy());
        inventory.put(1, worn5.copy());
        inventory.put(2, fresh.copy());
        inventory.put(3, stack(base, 4));
        ExecutionResult result = CraftExecutor.execute(plan, inventories(inventory));
        assertTrue(result.isSuccess(), result.getReason());
        Map<ItemKey, Long> after = contents(inventory);
        assertCount(after, fresh, 1L);
        assertCount(after, worn5after, 1L);
        assertEquals(2L, totalToolItems(after, tool));
        assertCount(after, stack(out, 1), 4L);
    }

    @ParameterizedTest
    @MethodSource("variants")
    void notEnoughToolUsesTogetherFailsBeforeAnythingIsTaken(ToolVariant variant) {
        int maxUses = 20;
        Item tool = variant.newTool(maxUses);
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 1), variant.fresh(tool)));

        // 3 + 2 = 5 uses total, but 6 are needed. No recipe makes the tool.
        ItemStack worn3 = variant.withRemaining(tool, maxUses, 3);
        ItemStack worn2 = variant.withRemaining(tool, maxUses, 2);
        CraftPlan plan = CraftPlanner.plan(
            stack(out, 1),
            6L,
            stock(worn3, worn2, stack(base, 6)),
            source);
        assertFalse(plan.isPossible(), "plan must fail when total tool uses are not enough");
        assertTrue(plan.hasMissing() || plan.getProblem() != PlanProblem.NONE,
            "plan must explain why: " + plan.getProblem() + " " + plan.getProblemMessage());

        // Nothing taken: executing an impossible plan is refused.
        TestInventory inventory = new TestInventory(10);
        inventory.put(0, worn3.copy());
        inventory.put(1, worn2.copy());
        inventory.put(2, stack(base, 6));
        ExecutionResult result = CraftExecutor.execute(plan, inventories(inventory));
        assertFalse(result.isSuccess());
        Map<ItemKey, Long> after = contents(inventory);
        assertCount(after, worn3, 1L);
        assertCount(after, worn2, 1L);
        assertCount(after, stack(base, 1), 6L);
        assertCount(after, stack(out, 1), 0L);
    }

    @ParameterizedTest
    @MethodSource("variants")
    void toolBreaksInTheMiddleAndExactlyOneNewToolIsCrafted(ToolVariant variant) {
        int maxUses = 10;
        Item tool = variant.newTool(maxUses);
        Item material = TestItems.item();
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        CraftRecipe toolRecipe = recipe(variant.fresh(tool), stack(material, 1));
        CraftRecipe targetRecipe = recipe(stack(out, 1), stack(base, 1), variant.fresh(tool));
        source.add(toolRecipe)
            .add(targetRecipe);

        ItemStack worn = variant.withRemaining(tool, maxUses, 3);
        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 5L, stock(worn, stack(base, 5), stack(material, 1)), source);
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));
        assertEquals(
            2,
            plan.getSteps()
                .size());
        assertEquals(
            toolRecipe,
            plan.getSteps()
                .get(0)
                .getRecipe());
        assertEquals(
            targetRecipe,
            plan.getSteps()
                .get(1)
                .getRecipe());
        ToolSummary summary = plan.getTools()
            .get(0);
        assertEquals(5L, summary.getUsesNeeded());
        assertEquals(1L, summary.getToolsTaken());
        assertEquals(1L, summary.getToolsCrafted());
        assertEquals(1L, summary.getToolsBroken());
        assertEquals(1L, summary.getToolsReturned());
        ItemStack newWorn = variant.withRemaining(tool, maxUses, maxUses - 2);
        assertCount(plan.getItemsTaken(), worn, 1L);
        assertCount(plan.getItemsTaken(), stack(material, 1), 1L);
        assertCount(plan.getItemsTaken(), stack(base, 1), 5L);
        assertCount(plan.getItemsLeft(), stack(out, 1), 5L);
        assertCount(plan.getItemsLeft(), newWorn, 1L);

        TestInventory inventory = new TestInventory(6);
        inventory.put(0, worn.copy());
        inventory.put(1, stack(base, 5));
        inventory.put(2, stack(material, 1));
        assertTrue(
            CraftExecutor.execute(plan, inventories(inventory))
                .isSuccess());
        Map<ItemKey, Long> after = contents(inventory);
        assertEquals(1L, totalToolItems(after, tool));
        assertCount(after, newWorn, 1L);
        assertEquals(maxUses - 2L, totalRemaining(after, variant, tool));
    }

    @ParameterizedTest
    @MethodSource("variants")
    void sameToolIsUsedAcrossSeveralSteps(ToolVariant variant) {
        int maxUses = 100;
        Item tool = variant.newTool(maxUses);
        Item base = TestItems.item();
        Item intermediate = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        CraftRecipe first = recipe(stack(intermediate, 1), stack(base, 1), variant.fresh(tool));
        CraftRecipe second = recipe(stack(out, 1), stack(intermediate, 1), variant.fresh(tool));
        source.add(first)
            .add(second);

        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 5L, stock(variant.fresh(tool), stack(base, 5)), source);
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));
        assertEquals(
            2,
            plan.getSteps()
                .size());
        ToolKind kind = variant.kind(tool);
        for (CraftStep step : plan.getSteps()) {
            assertEquals(
                Long.valueOf(5L),
                step.getToolUses()
                    .get(kind));
        }
        ToolSummary summary = plan.getTools()
            .get(0);
        assertEquals(10L, summary.getUsesNeeded());
        assertEquals(1L, summary.getToolsTaken());
        assertEquals(0L, summary.getToolsCrafted());
        assertEquals(0L, summary.getToolsBroken());
        assertEquals(1L, summary.getToolsReturned());
        ItemStack worn = variant.withRemaining(tool, maxUses, maxUses - 10);
        assertCount(plan.getItemsTaken(), variant.fresh(tool), 1L);
        assertCount(plan.getItemsTaken(), stack(base, 1), 5L);
        assertCount(plan.getItemsLeft(), stack(out, 1), 5L);
        assertCount(plan.getItemsLeft(), worn, 1L);

        TestInventory inventory = new TestInventory(6);
        inventory.put(0, variant.fresh(tool));
        inventory.put(1, stack(base, 5));
        assertTrue(
            CraftExecutor.execute(plan, inventories(inventory))
                .isSuccess());
        assertCount(contents(inventory), worn, 1L);
    }

    @ParameterizedTest
    @MethodSource("variants")
    void toolNeededToCraftAnotherTool(ToolVariant variant) {
        int maxUses = 50;
        Item toolA = variant.newTool(maxUses);
        Item toolB = variant.newTool(maxUses);
        Item materialA = TestItems.item();
        Item materialB = TestItems.item();
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        CraftRecipe recipeA = recipe(variant.fresh(toolA), stack(materialA, 1));
        CraftRecipe recipeB = recipe(variant.fresh(toolB), stack(materialB, 1), variant.fresh(toolA));
        CraftRecipe target = recipe(stack(out, 1), stack(base, 1), variant.fresh(toolB));
        source.add(recipeA)
            .add(recipeB)
            .add(target);

        CraftPlan plan = CraftPlanner
            .plan(stack(out, 1), 1L, stock(stack(materialA, 1), stack(materialB, 1), stack(base, 1)), source);
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));
        assertEquals(
            3,
            plan.getSteps()
                .size());
        assertEquals(
            recipeA,
            plan.getSteps()
                .get(0)
                .getRecipe());
        assertEquals(
            recipeB,
            plan.getSteps()
                .get(1)
                .getRecipe());
        assertEquals(
            target,
            plan.getSteps()
                .get(2)
                .getRecipe());
        ToolSummary summaryA = plan.getToolSummary(variant.kind(toolA));
        ToolSummary summaryB = plan.getToolSummary(variant.kind(toolB));
        assertNotNull(summaryA);
        assertNotNull(summaryB);
        assertEquals(1L, summaryA.getToolsCrafted());
        assertEquals(0L, summaryA.getToolsTaken());
        assertEquals(0L, summaryA.getToolsBroken());
        assertEquals(1L, summaryA.getToolsReturned());
        assertEquals(1L, summaryA.getUsesNeeded());
        assertEquals(1L, summaryB.getToolsCrafted());
        assertEquals(1L, summaryB.getToolsBroken() + summaryB.getToolsReturned());
        assertEquals(1L, summaryB.getUsesNeeded());
        assertEquals(
            Long.valueOf(1L),
            plan.getSteps()
                .get(1)
                .getToolUses()
                .get(variant.kind(toolA)));
        assertEquals(
            Long.valueOf(1L),
            plan.getSteps()
                .get(2)
                .getToolUses()
                .get(variant.kind(toolB)));

        ItemStack wornA = variant.withRemaining(toolA, maxUses, maxUses - 1);
        ItemStack wornB = variant.withRemaining(toolB, maxUses, maxUses - 1);
        assertCount(plan.getItemsLeft(), wornA, 1L);
        assertCount(plan.getItemsLeft(), wornB, 1L);
        assertCount(plan.getItemsTaken(), stack(materialA, 1), 1L);
        assertCount(plan.getItemsTaken(), stack(materialB, 1), 1L);
        assertCount(plan.getItemsTaken(), stack(base, 1), 1L);

        TestInventory inventory = new TestInventory(8);
        inventory.put(0, stack(materialA, 1));
        inventory.put(1, stack(materialB, 1));
        inventory.put(2, stack(base, 1));
        assertTrue(
            CraftExecutor.execute(plan, inventories(inventory))
                .isSuccess());
        Map<ItemKey, Long> after = contents(inventory);
        assertEquals(1L, totalToolItems(after, toolA));
        assertEquals(1L, totalToolItems(after, toolB));
        assertCount(after, wornA, 1L);
        assertCount(after, wornB, 1L);
    }

    @ParameterizedTest
    @MethodSource("variants")
    void noSpaceForWornToolFailsAndChangesNothing(ToolVariant variant) {
        int maxUses = 100;
        Item tool = variant.newTool(maxUses);
        Item base = TestItems.item();
        Item out = TestItems.singleItem();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 1), variant.fresh(tool)));

        ItemStack fresh = variant.fresh(tool);
        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 1L, stock(fresh, stack(base, 64)), source);
        assertTrue(plan.isPossible());

        TestInventory inventory = new TestInventory(2);
        inventory.put(0, fresh.copy());
        inventory.put(1, stack(base, 64));
        ItemStack[] before = inventory.snapshot();
        ExecutionResult result = CraftExecutor.execute(plan, inventories(inventory));
        assertFalse(result.isSuccess());
        assertNotNull(result.getReason());
        assertTrue(
            result.getReason()
                .contains("scc.craft.msg.no_space_item"));
        for (int i = 0; i < before.length; i++) {
            CraftTestUtil.assertStackEquals(before[i], inventory.snapshot()[i]);
        }
    }

    @ParameterizedTest
    @MethodSource("variants")
    void twoHundredOrdersLeaveAtMostOnePartlyUsedTool(ToolVariant variant) {
        int maxUses = 40;
        Item tool = variant.newTool(maxUses);
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 1), variant.fresh(tool)))
            .add(recipe(variant.fresh(tool), stack(base, 1)));

        TestInventory inventory = new TestInventory(40);
        inventory.put(0, stack(base, 64));
        inventory.put(1, stack(base, 64));
        inventory.put(2, stack(base, 64));
        inventory.put(3, stack(base, 64));
        inventory.put(4, stack(base, 64));
        int order = 0;
        for (; order < 200; order++) {
            CraftPlan plan = CraftPlanner.plan(stack(out, 1), 3L, contents(inventory), source);
            assertTrue(plan.isPossible(), "order " + order + ": " + plan.getProblem());
            ExecutionResult result = CraftExecutor.execute(plan, inventories(inventory));
            assertTrue(result.isSuccess(), "order " + order + ": " + result.getReason());
            Map<ItemKey, Long> after = contents(inventory);
            long toolCount = totalToolItems(after, tool);
            assertTrue(toolCount <= 1L, variant + " order " + order + " left " + toolCount + " tools");
            if (toolCount == 1L) {
                long remaining = totalRemaining(after, variant, tool);
                assertTrue(
                    remaining > 0L && remaining < maxUses,
                    variant + " order " + order + " remaining=" + remaining);
            }
            // Withdraw the crafted outputs and keep enough base material for later orders.
            for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
                ItemStack stack = inventory.getStackInSlot(slot);
                if (stack != null && stack.getItem() == out) {
                    inventory.put(slot, null);
                }
            }
            Map<ItemKey, Long> counts = contents(inventory);
            if (count(counts, stack(base, 1)) < 30L) {
                boolean placed = false;
                for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
                    if (inventory.getStackInSlot(slot) == null) {
                        inventory.put(slot, stack(base, 64));
                        placed = true;
                        break;
                    }
                }
                assertTrue(placed, "could not refill base material at order " + order);
            }
        }
        assertEquals(200, order);
        assertTrue(totalToolItems(contents(inventory), tool) <= 1L);
        // The tool material must have been consumed for every replacement tool.
        long baseLeft = count(contents(inventory), stack(base, 1));
        assertTrue(baseLeft < 64L * 10L);
    }

    @ParameterizedTest
    @MethodSource("variants")
    void exactNumberOfToolsForTenThousandCrafts(ToolVariant variant) {
        int maxUses = 100;
        Item tool = variant.newTool(maxUses);
        Item material = TestItems.item();
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        CraftRecipe toolRecipe = recipe(variant.fresh(tool), stack(material, 1));
        CraftRecipe targetRecipe = recipe(stack(out, 1), stack(base, 1), variant.fresh(tool));
        source.add(toolRecipe)
            .add(targetRecipe);

        CraftPlan plan = CraftPlanner
            .plan(stack(out, 1), 10000L, stock(stack(base, 10000), stack(material, 100)), source);
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));
        assertEquals(
            2,
            plan.getSteps()
                .size(),
            "one batched tool craft step and one target step");
        assertEquals(
            100L,
            plan.getSteps()
                .get(0)
                .getTimes());
        ToolSummary summary = plan.getTools()
            .get(0);
        assertEquals(10000L, summary.getUsesNeeded());
        assertEquals(0L, summary.getToolsTaken());
        assertEquals(100L, summary.getToolsCrafted());
        assertEquals(100L, summary.getToolsBroken());
        assertEquals(0L, summary.getToolsReturned());
        assertCount(plan.getItemsTaken(), stack(base, 1), 10000L);
        assertCount(plan.getItemsTaken(), stack(material, 1), 100L);
        assertCount(plan.getItemsLeft(), stack(out, 1), 10000L);
        assertEquals(0L, totalToolItems(plan.getItemsLeft(), tool));

        CraftPlan oneMore = CraftPlanner
            .plan(stack(out, 1), 10001L, stock(stack(base, 10001), stack(material, 101)), source);
        assertTrue(oneMore.isPossible());
        ToolSummary oneMoreSummary = oneMore.getTools()
            .get(0);
        assertEquals(10001L, oneMoreSummary.getUsesNeeded());
        assertEquals(101L, oneMoreSummary.getToolsCrafted());
        assertEquals(100L, oneMoreSummary.getToolsBroken());
        assertEquals(1L, oneMoreSummary.getToolsReturned());
        ItemStack partlyUsed = variant.withRemaining(tool, maxUses, maxUses - 1);
        assertCount(oneMore.getItemsLeft(), partlyUsed, 1L);
    }

    @Test
    void stepLimitIsReportedInsteadOfHanging() {
        // One craft step per intermediate would exceed the step cap before the target is reached.
        Item base = TestItems.item();
        Item out = TestItems.item();
        int intermediates = CraftPlanner.MAX_STEPS + 10;
        TestRecipeSource source = new TestRecipeSource();
        ItemStack[] ingredients = new ItemStack[intermediates];
        int baseCount = 0;
        for (int i = 0; i < intermediates; i++) {
            Item intermediate = TestItems.item();
            source.add(recipe(stack(intermediate, 1), stack(base, 1)));
            ingredients[i] = stack(intermediate, 1);
            baseCount++;
        }
        Ingredient[] slots = new Ingredient[ingredients.length];
        for (int i = 0; i < ingredients.length; i++) {
            slots[i] = Ingredient.of(ingredients[i]);
        }
        source.add(CraftRecipe.of(stack(out, 1), slots));
        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 1L, stock(stack(base, baseCount)), source);
        assertFalse(plan.isPossible());
        assertEquals(PlanProblem.STEP_LIMIT, plan.getProblem());
        assertTrue(plan.isLimitReached());
        assertTrue(
            plan.getSteps()
                .isEmpty());
    }

    @Test
    void nbtToolDamageIsItsTypeNotItsWear() {
        int maxUses = 50;
        TestItems.NbtToolItem tool = new TestItems.NbtToolItem(maxUses);
        Item material = TestItems.item();
        Item base = TestItems.item();
        Item out = TestItems.item();
        ItemStack freshType7 = new ItemStack(tool, 1, 7);
        ItemStack wornType3 = TestItems.wornNbtTool(tool, 3, 2);
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 1), freshType7))
            .add(recipe(freshType7.copy(), stack(material, 1)));

        CraftPlan plan = CraftPlanner
            .plan(stack(out, 1), 1L, stock(wornType3, stack(base, 1), stack(material, 1)), source);
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));
        ItemKey type3Key = ItemKey.of(wornType3);
        assertFalse(
            plan.getItemsTaken()
                .containsKey(type3Key));
        assertCount(plan.getItemsTaken(), stack(material, 1), 1L);
        assertCount(plan.getItemsTaken(), stack(base, 1), 1L);
        assertEquals(
            2,
            plan.getItemsTaken()
                .size());
        ItemStack newType7Worn = TestItems.wornNbtTool(tool, 7, 1);
        assertCount(plan.getItemsLeft(), newType7Worn, 1L);
        assertCount(plan.getItemsLeft(), stack(out, 1), 1L);
        assertEquals(
            1,
            plan.getTools()
                .size());
        assertEquals(
            7,
            plan.getTools()
                .get(0)
                .getKind()
                .getTypeDamage());
    }

    @ParameterizedTest
    @MethodSource("variants")
    void wearThatCannotBeComparedFallsBackToUsedToolThenNew(ToolVariant variant) {
        int maxUses = ToolLogic.MAX_WEAR_COMPARE_USES + 100;
        Item tool = variant.newTool(maxUses);
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 1), variant.fresh(tool)));

        ItemStack fresh = variant.fresh(tool);
        ItemStack used = variant.withRemaining(tool, maxUses, maxUses - 3);
        CraftPlan plan = CraftPlanner.plan(stack(out, 1), 1L, stock(used, fresh, stack(base, 1)), source);
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));
        assertCount(plan.getItemsTaken(), used, 1L);
        assertCount(plan.getItemsTaken(), fresh, 0L);
        assertEquals(
            1,
            plan.getTools()
                .size());
        assertEquals(
            1L,
            plan.getTools()
                .get(0)
                .getToolsTaken());
        assertEquals(
            0L,
            plan.getTools()
                .get(0)
                .getToolsCrafted());
        ItemStack moreWorn = variant.withRemaining(tool, maxUses, maxUses - 4);
        assertCount(plan.getItemsLeft(), moreWorn, 1L);
    }
}
