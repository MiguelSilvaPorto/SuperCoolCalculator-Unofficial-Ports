package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;

class TerminalToolThrottleTest {

    @Test
    void firstRequestIsAlwaysAllowedThenWaitsForTheInterval() {
        TerminalToolThrottle throttle = new TerminalToolThrottle(20L, 10L);
        UUID player = UUID.randomUUID();
        assertTrue(throttle.allow(player, 0, 100L));
        assertFalse(throttle.allow(player, 0, 100L));
        assertFalse(throttle.allow(player, 0, 115L));
        assertTrue(throttle.allow(player, 0, 120L));
        assertFalse(throttle.allow(player, 0, 139L));
        assertTrue(throttle.allow(player, 0, 140L));
    }

    @Test
    void eachSlotAndEachPlayerHasItsOwnClock() {
        TerminalToolThrottle throttle = new TerminalToolThrottle(20L, 10L);
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        assertTrue(throttle.allow(first, 0, 5L));
        assertFalse(throttle.allow(first, 0, 6L));
        assertTrue(throttle.allow(first, 1, 6L));
        assertTrue(throttle.allow(second, 0, 6L));
        assertFalse(throttle.allow(null, 0, 6L));
        assertFalse(throttle.allow(first, 7, 6L));
        assertFalse(throttle.allow(first, -1, 6L));
    }

    @Test
    void clockGoingBackwardsNeverLocksARequestOut() {
        TerminalToolThrottle throttle = new TerminalToolThrottle(20L);
        UUID player = UUID.randomUUID();
        assertTrue(throttle.allow(player, 0, 500L));
        assertFalse(throttle.allow(player, 0, 510L));
        assertTrue(throttle.allow(player, 0, 100L));
        assertFalse(throttle.allow(player, 0, 110L));
    }

    @Test
    void oldPlayersArePrunedAndTheMapStaysBounded() {
        TerminalToolThrottle throttle = new TerminalToolThrottle(20L);
        for (int i = 0; i < 256; i++) {
            assertTrue(throttle.allow(UUID.randomUUID(), 0, 100L));
        }
        assertEquals(256, throttle.size());
        // A new player at a much later game time prunes the old entries first.
        assertTrue(throttle.allow(UUID.randomUUID(), 0, 10000L));
        assertTrue(throttle.size() <= 256);
        throttle.clear();
        assertEquals(0, throttle.size());
    }
}
