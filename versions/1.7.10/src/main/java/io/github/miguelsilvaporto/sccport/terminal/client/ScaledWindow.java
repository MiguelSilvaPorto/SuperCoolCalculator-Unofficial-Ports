package io.github.miguelsilvaporto.sccport.terminal.client;

/** A window that chooses its own GUI scale so that it fits the screen, see {@link SccWindowEvents}. */
public interface ScaledWindow {

    /** The scale it needs, or 0 for the one the player set. */
    int wantedGuiScale();
}
