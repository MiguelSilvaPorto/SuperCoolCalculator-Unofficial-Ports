/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client side renewal of the order list preview: chunks are requested one at a time and a
 * finished preview is renewed after five seconds, as the original stepPreview throttles it.
 */
package io.github.miguelsilvaporto.sccport.order.client;

/** Batches of the order list preview and the five second renewal throttle. */
public final class PreviewRefresher {

    public static final long RENEW_MS = 5000L;

    private String listId = "";
    private int lineCount;
    private int next;
    private long startedAt;
    private boolean started;

    public void reset(String listId, int lineCount, long now) {
        this.listId = listId == null ? "" : listId;
        this.lineCount = Math.max(0, lineCount);
        this.next = 0;
        this.startedAt = now;
        this.started = false;
    }

    /** Starts over when the list or its number of lines changed without an explicit reset. */
    public void sync(String listId, int lineCount, long now) {
        String id = listId == null ? "" : listId;
        if (!this.listId.equals(id) || this.lineCount != Math.max(0, lineCount)) {
            reset(id, lineCount, now);
        }
    }

    /**
     * Returns the first line index of the next preview batch, or -1 while waiting or before the
     * renewal throttle lets a finished preview be asked again.
     */
    public int next(long now, boolean waiting, int batch) {
        if (waiting || lineCount <= 0 || batch <= 0) {
            return -1;
        }
        if (next >= lineCount) {
            if (!started || now - startedAt < RENEW_MS) {
                return -1;
            }
            next = 0;
            startedAt = now;
            started = true;
        } else if (!started) {
            started = true;
            startedAt = now;
        }
        int from = next;
        next = Math.min(lineCount, next + batch);
        return from;
    }
}
