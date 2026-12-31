package io.github.miguelsilvaporto.sccport.terminal.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class TerminalScreensTest {

    private static final class Host implements TerminalScreens.Tracked {

        private final int x;
        private final int y;
        private final int z;

        Host(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean matchesTerminal(int x, int y, int z) {
            return this.x == x && this.y == y && this.z == z;
        }
    }

    @AfterEach
    void clean() {
        TerminalScreens.clear();
    }

    @Test
    void terminalBehindAChildIsStillFoundByItsCoordinates() {
        Host first = new Host(1, 2, 3);
        Host second = new Host(4, 5, 6);
        TerminalScreens.opened(first);
        assertSame(first, TerminalScreens.behind(1, 2, 3));
        assertNull(TerminalScreens.behind(4, 5, 6));

        TerminalScreens.opened(second);
        assertSame(second, TerminalScreens.behind(4, 5, 6));
        assertNull(TerminalScreens.behind(1, 2, 3), "a new terminal replaces the old one");

        TerminalScreens.closed(first);
        assertSame(second, TerminalScreens.behind(4, 5, 6), "closing another screen keeps the current one");
        TerminalScreens.closed(second);
        assertNull(TerminalScreens.behind(4, 5, 6));

        TerminalScreens.opened(first);
        TerminalScreens.clear();
        assertNull(TerminalScreens.behind(1, 2, 3), "leaving the world drops the tracked terminal");
    }

    @Test
    void replacingByChildMeansTheSameContainerStaysOpen() {
        Object container = new Object();
        assertTrue(TerminalScreens.replacedByChild(container, container));
        assertFalse(TerminalScreens.replacedByChild(container, new Object()));
        assertFalse(TerminalScreens.replacedByChild(container, null));
        assertFalse(TerminalScreens.replacedByChild(null, container));
    }
}
