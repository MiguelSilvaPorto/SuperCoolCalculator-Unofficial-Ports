package io.github.miguelsilvaporto.sccport.craft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalEntry;
import io.github.miguelsilvaporto.sccport.terminal.TerminalSearch;
import io.github.miguelsilvaporto.sccport.terminal.TerminalViewModel;

/** Measurement for 20,000 unique items (task point 3). Not a speed gate. */
class ManyUniqueItemsMeasureTest {

    private static ItemStack uniqueStack(Item item, int n) {
        ItemStack stack = new ItemStack(item, 1, 0);
        stack.stackTagCompound = new NBTTagCompound();
        stack.stackTagCompound.setInteger("u", n);
        return stack;
    }

    @Test
    void measure20kUniqueItems() {
        final int n = 20000;
        Item uniqueBase = TestItems.item();
        List<TerminalEntry> entries = new ArrayList<TerminalEntry>(n);
        Map<ItemKey, Long> stock = new HashMap<ItemKey, Long>(n * 2);
        for (int i = 0; i < n; i++) {
            ItemStack stack = uniqueStack(uniqueBase, i);
            ItemKey key = ItemKey.of(stack);
            assertTrue(key != null, "key");
            entries.add(new TerminalEntry(key, i + 1L, "Item " + i, "minecraft"));
            stock.put(key, Long.valueOf(i + 1L));
        }

        long t0 = System.nanoTime();
        TerminalViewModel model = new TerminalViewModel();
        model.setEntries(entries);
        List<TerminalEntry> view = model.getView();
        long buildNs = System.nanoTime() - t0;
        assertEquals(n, view.size());

        long t1 = System.nanoTime();
        model.setQuery("Item 19999");
        List<TerminalEntry> filtered = model.getView();
        long searchNs = System.nanoTime() - t1;
        assertTrue(filtered.size() >= 1);

        long t2 = System.nanoTime();
        model.setQuery("");
        model.setSortMode(TerminalSearch.SortMode.NAME);
        List<TerminalEntry> sorted = model.getView();
        long sortNs = System.nanoTime() - t2;
        assertEquals(n, sorted.size());

        // Plan with a tool among 20k unrelated unique items.
        ToolVariant variant = ToolVariant.all()
            .get(0);
        Item tool = variant.newTool(100);
        Item base = TestItems.item();
        Item out = TestItems.item();
        TestRecipeSource source = new TestRecipeSource();
        source.add(
            CraftRecipe
                .of(new ItemStack(out, 1), Ingredient.of(new ItemStack(base, 1)), Ingredient.of(variant.fresh(tool))));
        Map<ItemKey, Long> planStock = new HashMap<ItemKey, Long>(stock);
        ItemStack freshTool = variant.fresh(tool);
        planStock.put(ItemKey.of(freshTool), 1L);
        planStock.put(ItemKey.of(new ItemStack(base, 1, 0)), 10L);

        long t3 = System.nanoTime();
        CraftPlan plan = CraftPlanner.plan(new ItemStack(out, 1), 10L, planStock, source);
        long planNs = System.nanoTime() - t3;
        assertTrue(plan.isPossible(), String.valueOf(plan.getProblem()));

        // "Taking and putting back the tool": planner copies stock (no mutation on original);
        // a second plan sees the same tool still present.
        long t4 = System.nanoTime();
        CraftPlan plan2 = CraftPlanner.plan(new ItemStack(out, 1), 1L, planStock, source);
        long takePutBackNs = System.nanoTime() - t4;
        assertTrue(plan2.isPossible(), String.valueOf(plan2.getProblem()));
        assertEquals(Long.valueOf(1L), planStock.get(ItemKey.of(freshTool)));

        System.out.println("MEASURE_20K buildMs=" + (buildNs / 1000000.0));
        System.out.println("MEASURE_20K searchMs=" + (searchNs / 1000000.0));
        System.out.println("MEASURE_20K sortMs=" + (sortNs / 1000000.0));
        System.out.println("MEASURE_20K planMs=" + (planNs / 1000000.0));
        System.out.println("MEASURE_20K takePutBackPlanMs=" + (takePutBackNs / 1000000.0));
        System.out.println(
            "MEASURE_20K note=no split applied (measurement only; no in-game slowdown observed by this unit-level path)");
    }
}
