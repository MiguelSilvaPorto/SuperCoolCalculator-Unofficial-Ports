package io.github.miguelsilvaporto.sccport.terminal.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TerminalLifecycleTest {

    @Test
    void childWindowSuspendsTheTerminalWithoutClosingSoundOrState() {
        TerminalLifecycle lifecycle = new TerminalLifecycle();
        assertTrue(lifecycle.onInitGui(), "first open");
        assertTrue(lifecycle.consumeOpenSound(), "the terminal opens with a sound once");
        assertFalse(lifecycle.consumeOpenSound());

        assertEquals(
            TerminalLifecycle.CloseResult.SUSPENDED,
            lifecycle.onGuiClosed(true),
            "a child window keeps the terminal and its container open");
        assertTrue(lifecycle.isSuspended());
        assertFalse(lifecycle.isClosed());
        assertFalse(lifecycle.consumeCloseSound(), "opening a child must not play the closing sound");

        assertFalse(lifecycle.onInitGui(), "coming back from a child is not a new opening");
        assertFalse(lifecycle.isSuspended());
        assertFalse(lifecycle.consumeOpenSound(), "coming back from a child does not play the open sound again");

        assertEquals(TerminalLifecycle.CloseResult.CLOSED, lifecycle.onGuiClosed(false));
        assertTrue(lifecycle.isClosed());
        assertTrue(lifecycle.consumeCloseSound(), "the real close plays the closing sound once");
        assertFalse(lifecycle.consumeCloseSound());
        assertEquals(TerminalLifecycle.CloseResult.IGNORED, lifecycle.onGuiClosed(false));
        assertFalse(lifecycle.consumeCloseSound());
    }
}
