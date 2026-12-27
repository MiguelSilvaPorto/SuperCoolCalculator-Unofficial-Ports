package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.order.OrderTestSupport.TestResolver;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class OrderRecentHistoryTest {

    private final TestResolver resolver = new TestResolver();

    private ItemKey key() {
        return ItemKey.of(OrderTestSupport.stack(resolver.item(), 1));
    }

    @Test
    void recordPutsTheNewestOrderFirstMovesDuplicatesAndCapsAt18() {
        List<OrderRecentLine> lines = new ArrayList<OrderRecentLine>();
        List<ItemKey> keys = new ArrayList<ItemKey>();
        for (int i = 0; i < 20; i++) {
            ItemKey key = key();
            keys.add(key);
            lines = OrderRecentHistory.record(lines, key, i + 1L);
        }
        assertEquals(OrderRecentHistory.MAX, lines.size());
        assertEquals(
            keys.get(19),
            lines.get(0)
                .getKey());
        assertEquals(
            20L,
            lines.get(0)
                .getAmount());
        assertEquals(
            keys.get(2),
            lines.get(lines.size() - 1)
                .getKey(),
            "the oldest two entries were dropped");
        assertFalse(lines.contains(new OrderRecentLine(keys.get(0), 1L)));
        assertFalse(lines.contains(new OrderRecentLine(keys.get(1), 2L)));

        List<OrderRecentLine> moved = OrderRecentHistory.record(lines, keys.get(5), 999L);
        assertEquals(18, moved.size());
        assertEquals(
            keys.get(5),
            moved.get(0)
                .getKey());
        assertEquals(
            999L,
            moved.get(0)
                .getAmount());
        assertEquals(1, countKey(moved, keys.get(5)), "dedupe moves the old line instead of repeating it");
        assertEquals(
            keys.get(19),
            moved.get(1)
                .getKey());
    }

    @Test
    void recordClampsAmountsAndNormalizeRejectsDuplicatesAndExcess() {
        ItemKey key = key();
        List<OrderRecentLine> lines = OrderRecentHistory
            .record(Collections.<OrderRecentLine>emptyList(), key, OrderLimits.MAX_AMOUNT + 50L);
        assertEquals(
            OrderLimits.MAX_AMOUNT,
            lines.get(0)
                .getAmount());

        List<OrderRecentLine> input = new ArrayList<OrderRecentLine>();
        for (int i = 0; i < 25; i++) {
            input.add(new OrderRecentLine(key(), OrderLimits.MAX_AMOUNT));
        }
        input.add(input.get(0));
        List<OrderRecentLine> normalized = OrderRecentHistory.normalize(input);
        assertEquals(OrderRecentHistory.MAX, normalized.size());

        List<OrderRecentLine> duplicate = new ArrayList<OrderRecentLine>();
        ItemKey same = key();
        duplicate.add(new OrderRecentLine(same, 5L));
        duplicate.add(new OrderRecentLine(same, 9L));
        List<OrderRecentLine> deduped = OrderRecentHistory.normalize(duplicate);
        assertEquals(1, deduped.size());
        assertEquals(
            5L,
            deduped.get(0)
                .getAmount());
    }

    @Test
    void forgetRemovesOnlyTheRequestedItemAndKeepsOrder() {
        ItemKey first = key();
        ItemKey second = key();
        ItemKey third = key();
        List<OrderRecentLine> lines = new ArrayList<OrderRecentLine>();
        lines = OrderRecentHistory.record(lines, first, 2L);
        lines = OrderRecentHistory.record(lines, second, 3L);
        lines = OrderRecentHistory.record(lines, third, 4L);
        List<OrderRecentLine> after = OrderRecentHistory.forget(lines, second);
        assertEquals(2, after.size());
        assertEquals(
            third,
            after.get(0)
                .getKey());
        assertEquals(
            first,
            after.get(1)
                .getKey());
        assertEquals(3, lines.size(), "input list is not mutated");
        assertTrue(
            OrderRecentHistory.forget(lines, key())
                .size() == 3);
    }

    private static int countKey(List<OrderRecentLine> lines, ItemKey key) {
        int count = 0;
        for (OrderRecentLine line : lines) {
            if (line.getKey()
                .equals(key)) {
                count++;
            }
        }
        return count;
    }
}
