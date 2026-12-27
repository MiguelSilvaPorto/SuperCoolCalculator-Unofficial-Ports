package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TerminalNumbersTest {

    @Test
    void shortNumbersTruncateLikeTheOriginal() {
        assertEquals("0", TerminalNumbers.shortNumber(0L));
        assertEquals("999", TerminalNumbers.shortNumber(999L));
        assertEquals("1K", TerminalNumbers.shortNumber(1000L));
        assertEquals("1K", TerminalNumbers.shortNumber(1234L));
        assertEquals("1K", TerminalNumbers.shortNumber(1999L));
        assertEquals("999K", TerminalNumbers.shortNumber(999999L));
        assertEquals("1M", TerminalNumbers.shortNumber(1000000L));
        assertEquals("3M", TerminalNumbers.shortNumber(3456789L));
        assertEquals("999M", TerminalNumbers.shortNumber(999999999L));
        assertEquals("1B", TerminalNumbers.shortNumber(1000000000L));
        assertEquals("1234B", TerminalNumbers.shortNumber(1234567890123L));
        assertEquals("-1", TerminalNumbers.shortNumber(-1L));
    }

    @Test
    void tooltipNumbersUseGroupingAndStackBreakdown() {
        assertEquals("1,234", TerminalNumbers.grouped(1234L));
        assertEquals("0", TerminalNumbers.grouped(0L));
        assertEquals("19 x 64 + 18", TerminalNumbers.stacks(1234L, 64));
        assertEquals("2 x 64", TerminalNumbers.stacks(128L, 64));
        assertEquals("", TerminalNumbers.stacks(30L, 64));
        assertEquals("", TerminalNumbers.stacks(30L, 1));
    }
}
