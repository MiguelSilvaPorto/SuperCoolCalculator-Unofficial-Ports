package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class OrderCommandTest {

    @Test
    void amountsOutsideTheLimitsAreRefused() {
        assertEquals(64, OrderCommand.amountOf("64"));
        assertEquals(0, OrderCommand.amountOf("0"));
        assertEquals(0, OrderCommand.amountOf("-3"));
        assertEquals(0, OrderCommand.amountOf("99999999999"));
        assertEquals(0, OrderCommand.amountOf("many"));
    }

    @Test
    void unknownNamesGiveNothing() {
        assertNull(OrderCommand.itemOf("nomod:nothing"));
        assertNull(OrderCommand.itemOf("nomod:nothing:3"));
        assertNull(OrderCommand.itemOf("a:b:c"));
    }
}
