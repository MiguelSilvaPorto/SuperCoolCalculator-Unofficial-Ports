package io.github.miguelsilvaporto.sccport.order;

import static io.github.miguelsilvaporto.sccport.order.OrderTestSupport.recipe;
import static io.github.miguelsilvaporto.sccport.order.OrderTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.ToolSummary;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Planner time and counts for the amounts named in the task on a 60,000-recipe source. */
class OrderPlannerScaleTest {

    private final OrderTestSupport.TestResolver resolver = new OrderTestSupport.TestResolver();

    private static final class MaterialToolItem extends Item {

        private final int toolDamage;
        private final int maxUses;

        MaterialToolItem(int toolDamage, int maxUses) {
            this.toolDamage = toolDamage;
            this.maxUses = maxUses;
            setMaxStackSize(1);
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            NBTTagCompound tag = stack.stackTagCompound;
            if (tag == null || !tag.hasKey("material")) {
                return null;
            }
            int wear = tag.getInteger("wear");
            if (wear + 1 >= maxUses) {
                return null;
            }
            ItemStack next = stack.copy();
            next.stackSize = 1;
            NBTTagCompound copy = (NBTTagCompound) tag.copy();
            copy.setInteger("wear", wear + 1);
            next.stackTagCompound = copy;
            return next;
        }
    }

    @Test
    void amountsFromOneToMaxStayFastOnSixtyThousandRecipes() {
        int depth = 28;
        int alternatives = 20;
        MaterialToolItem saw = (MaterialToolItem) resolver.register(new MaterialToolItem(1, 100));
        Item base = resolver.item();
        Item toolBase = resolver.item();
        Item missingRaw = resolver.item();
        Item chainTop = base;
        ItemKey[] chainKeys = new ItemKey[depth];
        String[] chainIds = new String[depth];
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        int recipeCount = 0;

        ItemStack template = new ItemStack(saw, 1, 1);
        ItemStack realSaw = new ItemStack(saw, 1, 1);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("material", 5);
        tag.setInteger("wear", 0);
        realSaw.stackTagCompound = tag;
        source.add(recipe(realSaw, stack(toolBase, 1)));
        recipeCount++;
        for (int level = 0; level < depth; level++) {
            Item output = resolver.item();
            for (int alternative = 0; alternative < alternatives - 1; alternative++) {
                source.add(recipe(stack(output, 1), stack(missingRaw, 1)));
                recipeCount++;
            }
            CraftRecipe chainRecipe = recipe(stack(output, 1), stack(chainTop, 1));
            source.add(chainRecipe);
            chainKeys[level] = ItemKey.of(stack(output, 1));
            chainIds[level] = chainRecipe.getId();
            recipeCount++;
            chainTop = output;
        }
        Item target = resolver.item();
        CraftRecipe targetRecipe = recipe(stack(target, 1), stack(chainTop, 1), template);
        source.add(targetRecipe);
        recipeCount++;
        Item fillerBase = resolver.item();
        while (recipeCount < 60000) {
            Item filler = resolver.item();
            source.add(recipe(stack(filler, 1), stack(fillerBase, 1)));
            recipeCount++;
        }
        assertEquals(60000, recipeCount, "fixture must have 60,000 recipes");

        long maxAmount = OrderLimits.MAX_AMOUNT;
        int maxTools = (int) ((maxAmount + 99L) / 100L);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(ItemKey.of(stack(base, 1)), Long.valueOf(maxAmount));
        stock.put(ItemKey.of(stack(toolBase, 1)), Long.valueOf(maxTools));

        for (int warmup = 0; warmup < 3; warmup++) {
            CraftPlan ignored = CraftPlanner.plan(stack(target, 1), 1L, stock, source);
            assertTrue(ignored.isPossible());
        }
        long[] amounts = new long[] { 1L, 64L, 4096L, 256000L, 1000000L, maxAmount };
        long fastest = Long.MAX_VALUE;
        long slowest = 0L;
        for (long amount : amounts) {
            long elapsed = Long.MAX_VALUE;
            CraftPlan plan = null;
            for (int run = 0; run < 3; run++) {
                long started = System.nanoTime();
                plan = CraftPlanner.plan(stack(target, 1), amount, stock, source);
                long one = System.nanoTime() - started;
                elapsed = Math.min(elapsed, one);
            }
            fastest = Math.min(fastest, elapsed);
            slowest = Math.max(slowest, elapsed);
            assertTrue(plan.isPossible(), "amount " + amount + " problem=" + plan.getProblem());
            assertEquals(
                2 + depth,
                plan.getSteps()
                    .size());
            long toolsNeeded = (amount + 99L) / 100L;
            ItemKey realSawKey = ItemKey.of(realSaw);
            boolean sawStep = false;
            boolean toolStep = false;
            for (io.github.miguelsilvaporto.sccport.craft.CraftStep step : plan.getSteps()) {
                if (step.getRecipe() == targetRecipe) {
                    assertEquals(amount, step.getTimes());
                    sawStep = true;
                }
                if (realSawKey.equals(
                    step.getRecipe()
                        .getOutputKey())) {
                    assertEquals(toolsNeeded, step.getTimes());
                    toolStep = true;
                }
            }
            assertTrue(sawStep, "target step must be present");
            assertTrue(toolStep, "batched tool craft step must be present");
            ToolSummary summary = plan.getTools()
                .get(0);
            assertEquals(amount, summary.getUsesNeeded());
            assertEquals(toolsNeeded, summary.getToolsCrafted());
            assertEquals(amount / 100L, summary.getToolsBroken());
            assertEquals(amount % 100L == 0L ? 0L : 1L, summary.getToolsReturned());
            assertEquals(
                Long.valueOf(amount),
                plan.getItemsTaken()
                    .get(ItemKey.of(stack(base, 1))));
            assertEquals(
                Long.valueOf(toolsNeeded),
                plan.getItemsTaken()
                    .get(ItemKey.of(stack(toolBase, 1))));
            assertEquals(
                Long.valueOf(amount),
                plan.getItemsLeft()
                    .get(ItemKey.of(stack(target, 1))));
            System.out.println(
                String.format(
                    Locale.ROOT,
                    "[planner-scale] recipes=60000 amount=%d ms=%.3f steps=%d tools=%d",
                    amount,
                    elapsed / 1000000.0,
                    plan.getSteps()
                        .size(),
                    toolsNeeded));
        }
        assertTrue(
            slowest <= fastest * 8L + 10000000L,
            "large amounts must not degrade into per-use work: fastest=" + fastest + "ns slowest=" + slowest + "ns");

        OrderPlanData answer = OrderPlanning
            .planAnswer(77, stack(target, 1), (int) maxAmount, stock, source, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(answer.isPossible());
        assertEquals(
            depth + 2,
            answer.getSteps()
                .size());
        assertNotNull(answer.getMaterials());
        byte[] encoded = OrderPlanCodec.encodeBounded(answer, resolver, OrderLimits.MAX_PLAN_BYTES)
            .getData();
        OrderPlanData decoded = OrderPlanCodec.decode(encoded, resolver);
        assertTrue(decoded.isPossible());
        assertEquals((int) maxAmount, decoded.getAmount());
        assertEquals(
            depth + 2,
            decoded.getSteps()
                .size());

        RecipeChoices fixed = RecipeChoices.NONE;
        for (int level = 0; level < 20; level++) {
            fixed = fixed.withRecipe(chainKeys[level], chainIds[level]);
        }
        assertEquals(
            20,
            fixed.fixedRecipes()
                .size());
        for (long amount : amounts) {
            long elapsed = Long.MAX_VALUE;
            CraftPlan plan = null;
            for (int run = 0; run < 3; run++) {
                long started = System.nanoTime();
                plan = CraftPlanner.plan(
                    stack(target, 1),
                    amount,
                    stock,
                    source,
                    FluidStore.empty(),
                    FluidOption.AUTO,
                    Collections.<ItemKey>emptyList(),
                    Collections.<ItemKey, Long>emptyMap(),
                    Collections.<ItemKey>emptySet(),
                    fixed);
                elapsed = Math.min(elapsed, System.nanoTime() - started);
            }
            assertTrue(plan.isPossible(), "fixed amount " + amount + " problem=" + plan.getProblem());
            assertEquals(
                depth + 2,
                plan.getSteps()
                    .size());
            for (io.github.miguelsilvaporto.sccport.craft.CraftStep step : plan.getSteps()) {
                ItemKey output = step.getRecipe()
                    .getOutputKey();
                String chosen = fixed.fixedRecipe(output);
                if (chosen != null) {
                    assertEquals(
                        chosen,
                        step.getRecipe()
                            .getId(),
                        "fixed recipe must be used at amount " + amount);
                }
            }
            System.out.println(
                String.format(
                    Locale.ROOT,
                    "[planner-scale-fixed] recipes=60000 fixed=20 amount=%d ms=%.3f steps=%d",
                    amount,
                    elapsed / 1000000.0,
                    plan.getSteps()
                        .size()));
            assertTrue(
                elapsed < 100_000_000L,
                "planning with 20 fixed choices must stay below 0.1 s: amount=" + amount + " ns=" + elapsed);
        }
    }
}
