package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class OrderBookPreviewTest {

    private static OrderBook.Line line(ItemKey key, long amount) {
        return new OrderBook.Line(key, amount);
    }

    private static Map<ItemKey, Long> stock(Object... pairs) {
        Map<ItemKey, Long> map = new LinkedHashMap<ItemKey, Long>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            map.put((ItemKey) pairs[i], Long.valueOf(((Number) pairs[i + 1]).longValue()));
        }
        return map;
    }

    private static ItemKey key(Item item) {
        return ItemKey.of(new ItemStack(item, 1));
    }

    @Test
    void topUpSubtractsStockAndIncomingWhileExtraOrdersEverything() {
        Item out = OrderTestSupport.registeredItem();
        Item in = OrderTestSupport.registeredItem();
        Item raw = OrderTestSupport.registeredItem();
        ItemKey outKey = key(out);
        ItemKey rawKey = key(raw);
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        source.add(OrderTestSupport.recipe(new ItemStack(out, 1), new ItemStack(in, 1), new ItemStack(in, 1)));
        source.add(OrderTestSupport.recipe(new ItemStack(in, 1), new ItemStack(raw, 1)));
        List<OrderBook.Line> lines = new ArrayList<OrderBook.Line>();
        lines.add(line(outKey, 10L));

        List<OrderBookPreview.Row> topUp = OrderBookPreview.computeRows(
            lines,
            0,
            true,
            stock(outKey, 1L, rawKey, 5L),
            stock(outKey, 2L),
            source,
            FluidStore.empty(),
            RecipeRules.EMPTY,
            RecipeChoices.NONE);
        assertEquals(1, topUp.size());
        OrderBookPreview.Row row = topUp.get(0);
        assertEquals(1L, row.have());
        assertEquals(2L, row.onOrder());
        assertEquals(7L, row.toOrder(), "10 requested, 1 in stock and 2 on their way");
        assertEquals(OrderBookPreview.STATE_MISSING, row.state());
        assertEquals(
            Long.valueOf(9L),
            row.missing()
                .get(rawKey),
            "7 out needs 14 raw, 5 are in stock");

        List<OrderBookPreview.Row> extra = OrderBookPreview.computeRows(
            lines,
            0,
            false,
            stock(outKey, 1L, rawKey, 5L),
            stock(outKey, 2L),
            source,
            FluidStore.empty(),
            RecipeRules.EMPTY,
            RecipeChoices.NONE);
        assertEquals(
            10L,
            extra.get(0)
                .toOrder(),
            "order extra ignores stock and incoming");
        assertEquals(
            Long.valueOf(15L),
            extra.get(0)
                .missing()
                .get(rawKey));
    }

    @Test
    void stockedCraftNoRecipeSlowAndBatchWindowRules() {
        Item out = OrderTestSupport.registeredItem();
        Item in = OrderTestSupport.registeredItem();
        Item raw = OrderTestSupport.registeredItem();
        Item noRecipe = OrderTestSupport.registeredItem();
        ItemKey outKey = key(out);
        ItemKey rawKey = key(raw);
        ItemKey noRecipeKey = key(noRecipe);
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        source.add(OrderTestSupport.recipe(new ItemStack(out, 1), new ItemStack(in, 1)));
        source.add(OrderTestSupport.recipe(new ItemStack(in, 1), new ItemStack(raw, 1)));

        List<OrderBook.Line> lines = new ArrayList<OrderBook.Line>();
        lines.add(line(outKey, 4L));
        lines.add(line(noRecipeKey, 3L));
        Map<ItemKey, Long> stock = stock(outKey, 4L, noRecipeKey, 1L, rawKey, 100L);
        List<OrderBookPreview.Row> rows = OrderBookPreview.computeRows(
            lines,
            0,
            true,
            stock,
            Collections.<ItemKey, Long>emptyMap(),
            source,
            FluidStore.empty(),
            RecipeRules.EMPTY,
            RecipeChoices.NONE);
        assertEquals(2, rows.size());
        assertEquals(
            OrderBookPreview.STATE_STOCKED,
            rows.get(0)
                .state());
        assertEquals(
            0L,
            rows.get(0)
                .toOrder());
        assertEquals(
            OrderBookPreview.STATE_NORECIPE,
            rows.get(1)
                .state(),
            "a target without any recipe is reported as no recipe");
        assertEquals(
            2L,
            rows.get(1)
                .toOrder(),
            "one is in stock, so only two are ordered");

        List<OrderBook.Line> craftLines = new ArrayList<OrderBook.Line>();
        craftLines.add(line(outKey, 2L));
        List<OrderBookPreview.Row> craft = OrderBookPreview.computeRows(
            craftLines,
            0,
            true,
            stock(rawKey, 100L),
            Collections.<ItemKey, Long>emptyMap(),
            source,
            FluidStore.empty(),
            RecipeRules.EMPTY,
            RecipeChoices.NONE);
        assertEquals(
            OrderBookPreview.STATE_CRAFT,
            craft.get(0)
                .state());
        assertTrue(
            craft.get(0)
                .steps() >= 2,
            "two recipe layers should produce at least two steps");

        List<OrderBook.Line> many = new ArrayList<OrderBook.Line>();
        for (int i = 0; i < 10; i++) {
            many.add(line(outKey, i + 1L));
        }
        List<OrderBookPreview.Row> first = OrderBookPreview.computeRows(
            many,
            0,
            true,
            stock(rawKey, 100L),
            Collections.<ItemKey, Long>emptyMap(),
            source,
            FluidStore.empty(),
            RecipeRules.EMPTY,
            RecipeChoices.NONE);
        assertEquals(OrderBookPayload.MAX_PREVIEW_BATCH, first.size());
        assertEquals(
            0,
            first.get(0)
                .index());
        assertEquals(
            7,
            first.get(7)
                .index());
        List<OrderBookPreview.Row> last = OrderBookPreview.computeRows(
            many,
            8,
            true,
            stock(rawKey, 100L),
            Collections.<ItemKey, Long>emptyMap(),
            source,
            FluidStore.empty(),
            RecipeRules.EMPTY,
            RecipeChoices.NONE);
        assertEquals(2, last.size());
        assertEquals(
            8,
            last.get(0)
                .index());
        assertEquals(
            9,
            last.get(1)
                .index());
    }

    @Test
    void incomingReservationsAreReleasedAndClamped() {
        Item item = OrderTestSupport.registeredItem();
        ItemKey key = key(item);
        OrderInFlight.clear();
        OrderInFlight.reserve("net", key, 5L);
        OrderInFlight.reserve("net", key, 7L);
        assertEquals(
            Long.valueOf(12L),
            OrderInFlight.reserved("net")
                .get(key));
        OrderInFlight.release("net", key, 5L);
        assertEquals(
            Long.valueOf(7L),
            OrderInFlight.reserved("net")
                .get(key));
        OrderInFlight.release("net", key, 100L);
        assertTrue(
            OrderInFlight.reserved("net")
                .isEmpty());
        OrderInFlight.reserve("", key, 5L);
        OrderInFlight.reserve("net", key, 0L);
        assertTrue(
            OrderInFlight.reserved("net")
                .isEmpty());
        OrderInFlight.clear();
    }
}
