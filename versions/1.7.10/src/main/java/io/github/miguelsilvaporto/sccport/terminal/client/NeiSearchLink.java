package io.github.miguelsilvaporto.sccport.terminal.client;

/**
 * The way back of the search sync. The original only sends the terminal's text to the recipe viewer; here what is typed
 * in NEI also searches the terminal. Only a change counts, so that neither side overwrites the other on its own.
 */
final class NeiSearchLink {

    private String last;

    /** The terminal has just written this into NEI. */
    void sent(String text) {
        last = text == null ? "" : text;
    }

    /** What NEI's field shows now; returns it once when the player has changed it there, otherwise null. */
    String heard(String text) {
        if (text == null) {
            return null;
        }
        boolean changed = last != null && !last.equals(text);
        last = text;
        return changed ? text : null;
    }
}
