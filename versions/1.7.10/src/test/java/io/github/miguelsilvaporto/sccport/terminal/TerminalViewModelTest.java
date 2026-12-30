package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidEntry;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;

/** The list of the terminal window with many kinds: small steps, and in the end the right order. */
class TerminalViewModelTest {

    private int namesAsked;

    private final Item item = new Item() {

        @Override
        public String getItemStackDisplayName(ItemStack stack) {
            namesAsked++;
            return name(stack.getItemDamage());
        }
    };

    private static String name(int damage) {
        return (damage % 7 == 0 ? "\u00C1gua " : damage % 2 == 0 ? "Sword " : "bow ")
            + Integer.toString(damage * 7919 % 100003, 36);
    }

    private ItemKey key(int damage) {
        return ItemKey.of(new ItemStack(item, 1, damage));
    }

    private static List<String> text(List<TerminalEntry> entries) {
        List<String> text = new ArrayList<String>();
        for (TerminalEntry entry : entries) {
            text.add(
                entry.getCount() + "x"
                    + entry.getKey()
                        .getDamage());
        }
        return text;
    }

    @Test
    void anyMixOfChangesEndsLikeSortingAndFilteringEverything() {
        for (int seed = 0; seed < 60; seed++) {
            Random random = new Random(seed);
            TerminalViewModel model = new TerminalViewModel();
            TerminalRecency recency = new TerminalRecency();
            model.setRecency(recency);
            Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
            TerminalSearch.SortMode mode = TerminalSearch.SortMode.COUNT;
            String query = "";
            for (int step = 0; step < 300; step++) {
                switch (random.nextInt(12)) {
                    case 0:
                        mode = TerminalSearch.SortMode.values()[random.nextInt(5)];
                        model.setSortMode(mode);
                        break;
                    case 1:
                        String[] queries = { "", "sword", "bow 1", "agua", "nothing at all", "a" };
                        query = queries[random.nextInt(queries.length)];
                        model.setQuery(query);
                        break;
                    case 2:
                    case 3:
                        Map<ItemKey, Long> changes = new LinkedHashMap<ItemKey, Long>();
                        for (int i = random.nextInt(random.nextInt(20) == 0 ? 2500 : 8); i >= 0; i--) {
                            changes.put(key(random.nextInt(3000)), Long.valueOf(random.nextInt(5)));
                        }
                        recency.markChanges(changes);
                        for (Map.Entry<ItemKey, Long> change : changes.entrySet()) {
                            if (change.getValue()
                                .longValue() == 0L) {
                                stock.remove(change.getKey());
                                model.remove(change.getKey());
                            } else {
                                stock.put(change.getKey(), change.getValue());
                                model.set(
                                    change.getKey(),
                                    change.getValue()
                                        .longValue());
                            }
                        }
                        break;
                    default:
                        model.step(random.nextInt(3) == 0 ? 0L : 100000L);
                        break;
                }
            }
            List<TerminalEntry> expected = TerminalSearch.view(stock, query, mode, TerminalCategory.ALL, "", recency);
            assertEquals(text(expected), text(model.getView()), "seed " + seed + " " + mode + " '" + query + "'");
            assertFalse(model.isBusy());
            assertSame(model.view(), model.getView(), "nothing is made anew without a change");
        }
    }

    @Test
    void fiftyThousandKindsNeverTakeLongInOnePicture() {
        TerminalViewModel model = new TerminalViewModel();
        for (int i = 0; i < 50000; i++) {
            // As they come from the server.
            model.set(key(i % 32000 + (i / 32000) * 32768), 1L + i % 40);
        }
        assertEquals(0, namesAsked, "no name is asked while the list arrives");
        int pictures = 0;
        long most = 0L;
        long before = model.work();
        boolean listed = false;
        while (model.step(Long.MAX_VALUE)) {
            pictures++;
            most = Math.max(most, model.work() - before);
            before = model.work();
            listed |= !model.view()
                .isEmpty();
            assertTrue(pictures < 5000);
        }
        assertTrue(listed);
        assertEquals(
            50000,
            model.view()
                .size());
        long limit = TerminalViewModel.NAMES_PER_STEP + TerminalViewModel.CHANGES_PER_STEP
            + TerminalViewModel.SEARCHED_PER_STEP;
        assertTrue(most <= limit, most + " units in one picture");
        int asked = namesAsked;
        assertEquals(50000, asked, "every name once");

        // One change does not sort, name or search everything again.
        before = model.work();
        model.set(key(5), 1000000L);
        model.getView();
        assertTrue(model.work() - before < 10L, (model.work() - before) + " units for one change");
        assertEquals(
            5,
            model.view()
                .get(0)
                .getKey()
                .getDamage());

        // Another order: the old list stays until the new one is ready.
        model.setSortMode(TerminalSearch.SortMode.NAME);
        List<TerminalEntry> old = model.view();
        before = model.work();
        model.step(Long.MAX_VALUE);
        assertSame(old, model.view());
        assertTrue(model.work() - before <= TerminalViewModel.SORTED_PER_STEP);
        model.getView();
        // Another search: in portions too.
        model.setQuery("agua");
        before = model.work();
        model.step(Long.MAX_VALUE);
        assertTrue(model.work() - before <= TerminalViewModel.SEARCHED_PER_STEP);
        List<TerminalEntry> found = model.getView();
        assertTrue(found.size() > 5000 && found.size() < 9000, "found " + found.size());
        assertEquals(asked, namesAsked, "names are remembered");
    }

    @Test
    void anotherOrderInTheMiddleOfASearchLosesNoLine() {
        TerminalViewModel model = new TerminalViewModel();
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        for (int i = 0; i < 20000; i++) {
            stock.put(key(i), Long.valueOf(1L + i * 31L % 977L));
            model.set(key(i), 1L + i * 31L % 977L);
        }
        model.getView();
        model.setQuery("agua");
        model.step(Long.MAX_VALUE);
        assertTrue(model.isBusy(), "the search is not finished after one step");
        model.setSortMode(TerminalSearch.SortMode.NAME);
        assertEquals(text(TerminalSearch.view(stock, "agua", TerminalSearch.SortMode.NAME)), text(model.getView()));
    }

    @Test
    void fluidsLieWhereTheOrderPutsThem() {
        List<TerminalEntry> items = new ArrayList<TerminalEntry>();
        for (long count : new long[] { 500, 90, 90, 7, 1 }) {
            items.add(new TerminalEntry(key(items.size()), count, "item " + items.size(), ""));
        }
        long[][] cases = { {}, { 600 }, { 600, 500, 90, 8, 0 }, { 90 }, { 0, 0 } };
        String[] expected = { "500 90 90 7 1", "f600 500 90 90 7 1", "f600 500 f500 90 90 f90 f8 7 1 f0",
            "500 90 90 f90 7 1", "500 90 90 7 1 f0 f0" };
        for (int i = 0; i < cases.length; i++) {
            List<TerminalFluidEntry> fluids = new ArrayList<TerminalFluidEntry>();
            for (long amount : cases[i]) {
                fluids.add(new TerminalFluidEntry(TerminalFluidKey.of(new Fluid("f" + amount)), amount, "f", ""));
            }
            StringBuilder text = new StringBuilder();
            for (TerminalCell cell : TerminalCell.join(items, fluids, TerminalSearch.SortMode.COUNT)) {
                text.append(text.length() == 0 ? "" : " ")
                    .append(
                        cell.item() != null ? "" + cell.item()
                            .getCount()
                            : "f" + cell.fluid()
                                .getAmount());
            }
            assertEquals(expected[i], text.toString());
        }
    }
}
