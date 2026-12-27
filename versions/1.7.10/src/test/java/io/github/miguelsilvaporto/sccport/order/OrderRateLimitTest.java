package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class OrderRateLimitTest {

    @Test
    void allowsFourPlansPerTwentyTicksPerPlayer() {
        OrderRateLimit limit = new OrderRateLimit();
        Object first = new Object();
        Object second = new Object();

        assertTrue(limit.allow(first, 0L));
        assertTrue(limit.allow(first, 1L));
        assertTrue(limit.allow(first, 2L));
        assertTrue(limit.allow(first, 3L));
        assertFalse(limit.allow(first, 4L), "fifth plan in the same second is refused");
        assertFalse(limit.allow(first, 19L), "window is still full on tick 19");
        assertTrue(limit.allow(first, 20L), "the first slot expired on tick 20");
        assertFalse(limit.allow(first, 20L), "only the expired slots were released");

        assertTrue(limit.allow(second, 4L), "another player has a separate window");
        assertFalse(limit.allow(null, 0L));
    }

    @Test
    void handlesWindowRolloverAndWorldTimeReset() {
        OrderRateLimit limit = new OrderRateLimit(2, 10L);
        Object player = new Object();
        assertTrue(limit.allow(player, 5L));
        assertTrue(limit.allow(player, 10L));
        assertFalse(limit.allow(player, 11L));
        assertTrue(limit.allow(player, 15L), "tick 5 left the 10 tick window");
        assertFalse(limit.allow(player, 16L));
        assertTrue(limit.allow(player, 20L), "tick 10 left the 10 tick window");
        assertTrue(limit.allow(player, 1L), "lower world time starts a fresh window");
        assertTrue(limit.allow(player, 2L));
        assertFalse(limit.allow(player, 3L));
    }
}
