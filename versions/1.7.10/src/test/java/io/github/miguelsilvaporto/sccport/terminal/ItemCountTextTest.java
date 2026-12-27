package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ItemCountTextTest {

    @Test
    void exactNumbersBelowOneThousand() {
        assertEquals("0", ItemCountText.format(0L));
        assertEquals("1", ItemCountText.format(1L));
        assertEquals("999", ItemCountText.format(999L));
    }

    @Test
    void thousandsBorders() {
        assertEquals("1.0K", ItemCountText.format(1000L));
        assertEquals("1.0K", ItemCountText.format(1001L));
        assertEquals("1.2K", ItemCountText.format(1234L));
        assertEquals("1.9K", ItemCountText.format(1999L));
        assertEquals("999.9K", ItemCountText.format(999999L));
    }

    @Test
    void millionsBorders() {
        assertEquals("1.0M", ItemCountText.format(1000000L));
        assertEquals("3.4M", ItemCountText.format(3456789L));
        assertEquals("999.9M", ItemCountText.format(999999999L));
    }

    @Test
    void aboveIntegerMaxValueUsesLongWithoutOverflow() {
        assertEquals("2.1B", ItemCountText.format(Integer.MAX_VALUE));
        assertEquals("2.1B", ItemCountText.format(2147483647L));
        assertEquals("2.1B", ItemCountText.format(2147483648L));
        assertEquals("3.0B", ItemCountText.format(3000000000L));
        assertEquals("999.9B", ItemCountText.format(999999999999L));
    }

    @Test
    void trillionsAndLongMaxDoNotOverflow() {
        assertEquals("1.0T", ItemCountText.format(1000000000000L));
        assertEquals("9223372.0T", ItemCountText.format(Long.MAX_VALUE));
    }

    @Test
    void negativeCountsStayReadable() {
        assertEquals("-1", ItemCountText.format(-1L));
    }
}
