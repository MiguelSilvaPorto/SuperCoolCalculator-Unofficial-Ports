package io.github.miguelsilvaporto.sccport.terminal.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.terminal.network.TerminalReadingMessage;

/** The client reading state ends in every case and never blocks an already received list. */
class TerminalReadingClientTest {

    @Test
    void readingEndsOnDoneMessageListMessageAndClose() {
        TerminalReadingState state = new TerminalReadingState();
        state.message(new TerminalReadingMessage(0, 0, 0, true, 42));
        assertTrue(state.isReading());
        assertEquals(42, state.percent());
        state.message(new TerminalReadingMessage(0, 0, 0, false, 0));
        assertFalse(state.isReading(), "the explicit end message clears the reading line");
        assertEquals(0, state.percent());

        state.message(new TerminalReadingMessage(0, 0, 0, true, 10));
        state.listReceived();
        assertFalse(state.isReading(), "a list message, even an empty one, clears the reading line");

        state.message(new TerminalReadingMessage(0, 0, 0, true, 10));
        state.closed();
        assertFalse(state.isReading(), "closing clears the reading line");
    }

    @Test
    void aReadingMessageThatIsNeverEndedIsClearedByTheClientTimeout() {
        TerminalReadingState state = new TerminalReadingState();
        state.message(new TerminalReadingMessage(0, 0, 0, true, 30));
        boolean expired = false;
        for (int tick = 0; tick < 100 && state.isReading(); tick++) {
            expired |= state.tick();
        }
        assertFalse(state.isReading(), "a lost end/list message cannot leave the reading line up for ever");
        assertTrue(expired, "the timeout reports that a resync is needed");
    }

    @Test
    void theReadingLineDoesNotDisableAnAlreadyReceivedList() {
        TerminalReadingState state = new TerminalReadingState();
        assertTrue(state.listUsable(true, true));
        state.message(new TerminalReadingMessage(0, 0, 0, true, 50));
        assertTrue(state.isReading());
        assertTrue(state.listUsable(true, true), "hovering, scrolling and clicking keep working while reading");
        assertFalse(state.listUsable(false, true), "an unsynced list is not interactive yet");
    }
}
