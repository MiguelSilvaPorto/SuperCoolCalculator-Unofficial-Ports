package io.github.miguelsilvaporto.sccport.terminal.client;

import io.github.miguelsilvaporto.sccport.terminal.network.TerminalReadingMessage;

/**
 * Client-side lifetime of the terminal's "reading network" line. It ends on the server's done
 * message, on the first list chunk or delta, on closing the window, and after a silence timeout
 * when the end or list message was lost.
 */
final class TerminalReadingState {

    static final int TIMEOUT_TICKS = 40;

    private boolean reading;
    private int percent;
    private int ticks;

    void message(TerminalReadingMessage message) {
        if (message == null || !message.isValid()) {
            return;
        }
        reading = message.isReading();
        ticks = 0;
        percent = reading ? Math.max(0, Math.min(100, message.getPercent())) : 0;
    }

    void listReceived() {
        reading = false;
        percent = 0;
        ticks = 0;
    }

    void closed() {
        reading = false;
        percent = 0;
        ticks = 0;
    }

    /** Advances one client tick; true when a silent reading time just timed out. */
    boolean tick() {
        if (!reading) {
            return false;
        }
        ticks++;
        if (ticks < TIMEOUT_TICKS) {
            return false;
        }
        reading = false;
        percent = 0;
        ticks = 0;
        return true;
    }

    boolean isReading() {
        return reading;
    }

    int percent() {
        return percent;
    }

    /** The reading line never blocks an already received list: search, scroll and clicks stay usable. */
    boolean listUsable(boolean synced, boolean hasNetwork) {
        return synced && hasNetwork;
    }
}
