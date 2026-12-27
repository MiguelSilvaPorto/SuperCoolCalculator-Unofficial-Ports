package io.github.miguelsilvaporto.sccport.client;

import io.github.miguelsilvaporto.sccport.craft.RecipeProgress;

/** What the bar shows; the notice at the end counts from the moment it is first seen, not from its arrival. */
public final class RecipeProgressState {

    public static final long NOTICE_MILLIS = 4000L;

    private RecipeProgress progress;
    private long firstSeen = -1L;

    public synchronized void accept(RecipeProgress next) {
        if (progress == null || next == null || next.state != progress.state) {
            firstSeen = -1L;
        }
        progress = next;
    }

    public synchronized void clear() {
        accept(null);
    }

    /** What to draw now, or null for nothing. */
    public synchronized RecipeProgress visible(long now) {
        if (progress == null || progress.state == RecipeProgress.NONE) {
            return null;
        }
        if (progress.state == RecipeProgress.RUNNING) {
            return progress;
        }
        if (firstSeen < 0L) {
            firstSeen = now;
        }
        if (now - firstSeen >= NOTICE_MILLIS) {
            progress = null;
            return null;
        }
        return progress;
    }
}
