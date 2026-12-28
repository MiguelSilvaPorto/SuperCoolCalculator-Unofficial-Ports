package io.github.miguelsilvaporto.sccport.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.OrderTimeouts;

class OrderTimeoutsTest {

    @Test
    void choicesNamesClampAndCyclingMatchTheOriginal() {
        assertEquals(8, OrderTimeouts.CHOICES.length);
        assertEquals(OrderTimeouts.CHOICES.length, OrderTimeouts.NAMES.length);
        assertEquals("default", OrderTimeouts.nameOf(0));
        assertEquals("30s", OrderTimeouts.nameOf(30));
        assertEquals("1m", OrderTimeouts.nameOf(60));
        assertEquals("2m", OrderTimeouts.nameOf(120));
        assertEquals("5m", OrderTimeouts.nameOf(300));
        assertEquals("10m", OrderTimeouts.nameOf(600));
        assertEquals("30m", OrderTimeouts.nameOf(1800));
        assertEquals("30m", OrderTimeouts.nameOf(5000));
        assertEquals("never", OrderTimeouts.nameOf(-1));
        assertEquals(0, OrderTimeouts.codeOf("default"));
        assertEquals(-1, OrderTimeouts.codeOf("never"));
        assertEquals(0, OrderTimeouts.codeOf("missing"));
        assertEquals(30, OrderTimeouts.next(0, false));
        assertEquals(-1, OrderTimeouts.next(0, true));
        assertEquals(0, OrderTimeouts.next(-1, false));
        assertEquals(1800, OrderTimeouts.next(-1, true));
        assertEquals(-1, OrderTimeouts.clamp(-5));
        assertEquals(604800, OrderTimeouts.clamp(9999999));
        assertEquals(30, OrderTimeouts.clamp(30));
        assertTrue(OrderTimeouts.never(OrderTimeouts.NEVER));
        assertFalse(OrderTimeouts.never(OrderTimeouts.NEVER - 1));
    }

    @Test
    void ticksResolveControllerPlayerDefaultCapAndNeverExactly() {
        assertEquals(0, OrderTimeouts.ticks(0, 0, 0, 0));
        assertEquals(600, OrderTimeouts.ticks(30, 60, 120, 0), "controller wins over player and default");
        assertEquals(1200, OrderTimeouts.ticks(0, 60, 120, 0), "player wins over default");
        assertEquals(2400, OrderTimeouts.ticks(0, 0, 120, 0));
        assertEquals(30 * 20, OrderTimeouts.ticks(0, 0, 30, 60));
        assertEquals(60 * 20, OrderTimeouts.ticks(0, 0, 300, 60), "server cap limits finite values");
        assertEquals(OrderTimeouts.NEVER, OrderTimeouts.ticks(-1, 0, 0, 0));
        assertEquals(600, OrderTimeouts.ticks(-1, 0, 0, 30), "server cap also limits Never");
        assertEquals(OrderTimeouts.NEVER, OrderTimeouts.ticks(-1, 0, 0, 0));
        assertEquals(604800 * 20, OrderTimeouts.ticks(604800, 0, 0, 0));
    }
}
