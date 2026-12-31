package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.assertCount;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.contents;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.count;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.inventories;
import static io.github.miguelsilvaporto.sccport.craft.CraftTestUtil.stock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.stream.Stream;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.ExecutionResult;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.PlanProblem;
import io.github.miguelsilvaporto.sccport.craft.ToolLogic;
import io.github.miguelsilvaporto.sccport.craft.ToolSummary;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tag.NetworkTag;
import io.github.miguelsilvaporto.sccport.tag.NetworkTags;
import io.github.miguelsilvaporto.sccport.tag.TagEntry;
import io.github.miguelsilvaporto.sccport.tag.TagRule;

class NetworkTagRulesTest {

    static Stream<ToolVariant> variants() {
        return ToolVariant.all().stream();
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

    private static NetworkTags tags(NetworkTag... list) {
        NetworkTags tags = new NetworkTags();
        for (NetworkTag tag : list) {
            tags.add(tag);
        }
        return tags;
    }

    private static NetworkTag itemTag(String name, TagRule rule, ItemStack icon, ItemStack... matches) {
        NetworkTag tag = new NetworkTag(name, icon, 0xFFFFFF, rule);
        for (ItemStack match : matches) {
            tag.addEntry(TagEntry.item(true, match));
        }
        return tag;
    }

    private static CraftPlan planWithTags(ItemStack target, long amount, Map<ItemKey, Long> stock,
        TestRecipeSource source, NetworkTags tags) {
        return CraftPlanner.plan(target, amount, stock, source, io.github.miguelsilvaporto.sccport.craft.FluidStore.empty(),
            io.github.miguelsilvaporto.sccport.craft.FluidOption.AUTO, java.util.Collections.<ItemKey>emptyList(),
            java.util.Collections.<ItemKey, Long>emptyMap(), java.util.Collections.<ItemKey>emptySet(),
            java.util.Collections.<String>emptySet(), io.github.miguelsilvaporto.sccport.craft.RecipeChoices.NONE,
            io.github.miguelsilvaporto.sccport.craft.PlanEnvironment.DEFAULT,
            io.github.miguelsilvaporto.sccport.craft.RecipeRules.EMPTY, tags, null);
    }

    private static CraftPlan planNoTags(ItemStack target, long amount, Map<ItemKey, Long> stock,
        TestRecipeSource source) {
        return CraftPlanner.plan(target, amount, stock, source);
    }

    @ParameterizedTest
    @MethodSource("variants")
    void neverRuleBlocksToolAndPlanFailsBeforeAnythingIsTaken(ToolVariant variant) {
        int maxUses = 20;
        Item tool = variant.newTool(maxUses);
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 1), variant.fresh(tool)));

        ItemStack fresh = variant.fresh(tool);
        NetworkTags tags = tags(itemTag("Protected", TagRule.never(), fresh, fresh));

        CraftPlan plan = planWithTags(stack(out, 1), 1L, stock(fresh, stack(base, 1)), source, tags);
        assertFalse(plan.isPossible(), "never-tagged tool must not be used automatically");
        assertEquals(PlanProblem.TAG_RULE, plan.getProblem());
        assertTrue(plan.getProblemMessage() != null && plan.getProblemMessage().contains("Protected"),
            "reason must name the tag: " + plan.getProblemMessage());
        assertTrue(plan.getProblemMessage().contains("never"),
            "reason must name the rule: " + plan.getProblemMessage());

        TestInventory inventory = new TestInventory(10);
        inventory.put(0, fresh.copy());
        inventory.put(1, stack(base, 1));
        ExecutionResult result = io.github.miguelsilvaporto.sccport.craft.CraftExecutor.execute(plan,
            inventories(inventory));
        assertFalse(result.isSuccess());
        assertCount(contents(inventory), fresh, 1L);
        assertCount(contents(inventory), stack(base, 1), 1L);
        assertCount(contents(inventory), stack(out, 1), 0L);
    }

    @ParameterizedTest
    @MethodSource("variants")
    void keepToolUsesLeavesReserveAndCountsAllowedUsesTogether(ToolVariant variant) {
        int maxUses = 20;
        Item tool = variant.newTool(maxUses);
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 1), variant.fresh(tool)));

        // Two worn tools: 5 and 4 uses left. Keep 2 uses remaining on tools of this tag.
        // Allowed: (5-2) + (4-2) = 5 uses total.
        ItemStack worn5 = variant.withRemaining(tool, maxUses, 5);
        ItemStack worn4 = variant.withRemaining(tool, maxUses, 4);
        NetworkTags tags = tags(itemTag("Precious", TagRule.keepToolUses(2), worn5, worn5));

        CraftPlan ok = planWithTags(stack(out, 1), 5L, stock(worn5, worn4, stack(base, 5)), source, tags);
        assertTrue(ok.isPossible(), String.valueOf(ok.getProblem()) + " " + ok.getProblemMessage());
        assertEquals(5L, ok.getTools().get(0).getUsesNeeded());

        TestInventory inv = new TestInventory(10);
        inv.put(0, worn5.copy());
        inv.put(1, worn4.copy());
        inv.put(2, stack(base, 5));
        ExecutionResult result = io.github.miguelsilvaporto.sccport.craft.CraftExecutor.execute(ok, inventories(inv));
        assertTrue(result.isSuccess(), result.getReason());
        Map<ItemKey, Long> after = contents(inv);
        assertCount(after, stack(out, 1), 5L);
        // 2 uses remain on worn5 and 2 on worn4 (the last kept uses).
        ItemStack remain5 = variant.withRemaining(tool, maxUses, 2);
        ItemStack remain4 = variant.withRemaining(tool, maxUses, 2);
        assertCount(after, remain5, 1L);
        assertCount(after, remain4, 1L);

        // Asking for 6 uses fails before anything is taken.
        CraftPlan bad = planWithTags(stack(out, 1), 6L, stock(worn5, worn4, stack(base, 6)), source, tags);
        assertFalse(bad.isPossible(), "must not use the reserved tool uses");
        TestInventory inv2 = new TestInventory(10);
        inv2.put(0, worn5.copy());
        inv2.put(1, worn4.copy());
        inv2.put(2, stack(base, 6));
        ExecutionResult r2 = io.github.miguelsilvaporto.sccport.craft.CraftExecutor.execute(bad, inventories(inv2));
        assertFalse(r2.isSuccess());
        assertCount(contents(inv2), worn5, 1L);
        assertCount(contents(inv2), worn4, 1L);
        assertCount(contents(inv2), stack(base, 1), 6L);
    }

    @Test
    void keepItemsLeavesPiecesInNetwork() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 1)));

        NetworkTags tags = tags(itemTag("Stock", TagRule.keepItems(10), stack(base, 1), stack(base, 1)));

        CraftPlan bad = planWithTags(stack(out, 60L), 60L, stock(stack(base, 64)), source, tags);
        assertFalse(bad.isPossible(), "must keep 10 pieces in network");

        CraftPlan ok = planWithTags(stack(out, 54L), 54L, stock(stack(base, 64)), source, tags);
        assertTrue(ok.isPossible(), String.valueOf(ok.getProblem()) + " " + ok.getProblemMessage());

        TestInventory inv = new TestInventory(10);
        inv.put(0, stack(base, 64));
        ExecutionResult result = io.github.miguelsilvaporto.sccport.craft.CraftExecutor.execute(ok, inventories(inv));
        assertTrue(result.isSuccess(), result.getReason());
        assertCount(contents(inv), stack(base, 1), 10L);
        assertCount(contents(inv), stack(out, 1), 54L);
    }

    @Test
    void priorityFirstTagWithRuleDecides() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 1)));

        // First tag (top priority) allows, second would never-allow. First wins.
        NetworkTag allow = itemTag("Allow", TagRule.allow(), stack(base, 1), stack(base, 1));
        NetworkTag never = itemTag("Never", TagRule.never(), stack(base, 1), stack(base, 1));
        NetworkTags tags = tags(allow, never);
        NetworkTags.RuleDecision decision = tags.decide(stack(base, 1));
        assertTrue(decision.hasRule());
        assertEquals("Allow", decision.tag.getName());
        assertEquals(TagRule.Kind.ALLOW, decision.rule.getKind());
        assertEquals(1, decision.losingTags.size());
        assertEquals("Never", decision.losingTags.get(0).getName());

        CraftPlan plan = planWithTags(stack(out, 1), 1L, stock(stack(base, 1)), source, tags);
        assertTrue(plan.isPossible(), "first tag rule (allow) must win: " + plan.getProblemMessage());

        // Reverse: never wins.
        NetworkTags reversed = tags(never, allow);
        CraftPlan blocked = planWithTags(stack(out, 1), 1L, stock(stack(base, 1)), source, reversed);
        assertFalse(blocked.isPossible());
        assertEquals("Never", reversed.decide(stack(base, 1)).tag.getName());
    }

    @Test
    void tagWithoutRuleIsPassedOverForPriority() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 1)));

        NetworkTag orderingOnly = itemTag("OrderOnly", TagRule.NONE, stack(base, 1), stack(base, 1));
        NetworkTag realRule = itemTag("Real", TagRule.keepItems(1), stack(base, 1), stack(base, 1));
        NetworkTags tags = tags(orderingOnly, realRule);

        NetworkTags.RuleDecision decision = tags.decide(stack(base, 1));
        assertEquals("Real", decision.tag.getName(), "tag without rule must be passed over");
        assertEquals(TagRule.Kind.KEEP_ITEMS, decision.rule.getKind());
    }

    @ParameterizedTest
    @MethodSource("variants")
    void toolTagMatchesAfterWearChange(ToolVariant variant) {
        int maxUses = 20;
        Item tool = variant.newTool(maxUses);
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(recipe(stack(out, 1), stack(base, 1), variant.fresh(tool)));

        // Tag was created from a fresh tool, but the stock has a worn one.
        ItemStack fresh = variant.fresh(tool);
        ItemStack worn = variant.withRemaining(tool, maxUses, 5);
        NetworkTags tags = tags(itemTag("Protected", TagRule.never(), fresh, fresh));

        CraftPlan plan = planWithTags(stack(out, 1), 1L, stock(worn, stack(base, 1)), source, tags);
        assertFalse(plan.isPossible(), "worn tool must still match the tag created from fresh tool");
    }
}
