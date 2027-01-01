package io.github.miguelsilvaporto.sccport.order.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.order.OrderAmount;

class OrderAmountTest {

    @Test
    void evaluatesArithmeticAndShortForms() {
        assertEquals(202L, OrderAmount.eval("3*64+10"));
        assertEquals(16L, OrderAmount.eval("64/4"));
        assertEquals(16L, OrderAmount.eval("(16-8)*2"));
        assertEquals(12000L, OrderAmount.eval("12k"));
        assertEquals(1500000L, OrderAmount.eval("1.5m"));
        assertEquals(2000000000L, OrderAmount.eval("2G"));
        assertEquals(OrderAmount.INVALID, OrderAmount.eval("3/0"));
        assertEquals(OrderAmount.INVALID, OrderAmount.eval("1+"));
        assertEquals(OrderAmount.INVALID, OrderAmount.eval(""));
        assertEquals(OrderAmount.INVALID, OrderAmount.eval(null));
        assertEquals(OrderAmount.INVALID, OrderAmount.eval("12x"));
        assertEquals(9000000000000000L, OrderAmount.eval("9000000g"));
        assertTrue(OrderAmount.isExpression("3*64+10"));
        assertFalse(OrderAmount.isExpression("12345"));
    }

    @Test
    void allowedCharactersClampAndWheelStepsMatchTheOriginal() {
        for (char c : "0123456789+-*/xX() .,kKmMgG".toCharArray()) {
            assertTrue(OrderAmount.allowed(c), "allowed " + c);
        }
        assertFalse(OrderAmount.allowed('a'));
        assertFalse(OrderAmount.allowed(';'));
        assertEquals(1L, OrderAmount.clamped("bad", 1L, 1000000L, 1L));
        assertEquals(1000000L, OrderAmount.clamped("9999999", 1L, 1000000L, 1L));
        assertEquals(500L, OrderAmount.clamped("500", 1L, 1000000L, 1L));
        assertEquals(2L, OrderAmount.wheel(1L, 1.0D, OrderAmount.wheelStep(false, false), 1L, 1000000L));
        assertEquals(17L, OrderAmount.wheel(1L, 1.0D, OrderAmount.wheelStep(true, false), 1L, 1000000L));
        assertEquals(65L, OrderAmount.wheel(1L, 1.0D, OrderAmount.wheelStep(false, true), 1L, 1000000L));
        assertEquals(65L, OrderAmount.wheel(1L, 1.0D, OrderAmount.wheelStep(true, true), 1L, 1000000L));
        assertEquals(1L, OrderAmount.wheel(1L, -1.0D, 16L, 1L, 1000000L));
        assertEquals(1000000L, OrderAmount.wheel(999999L, 1.0D, 64L, 1L, 1000000L));
        assertEquals(5L, OrderAmount.wheel(5L, 0.0D, 16L, 1L, 1000000L));
    }
}
