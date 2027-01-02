/*
 * Part of Super Cool Calculator (Unofficial Port). Own addition, not in the original.
 */
package io.github.miguelsilvaporto.sccport.growth;

/**
 * The progress as the client shows it. The server works once a second; between two of its words this clock runs on by
 * itself, so that nothing jumps. A word that fits the clock changes nothing.
 */
public final class GrowthClock {

    /** The clock may be so far ahead of the last word: one step of the server and some delay. */
    private static final int AHEAD = TileEntityGrowthCalculator.STEP + 10;
    private static final int BEHIND = 10;

    private int now;
    private boolean started;

    public void tick(int whole) {
        if (started) {
            now = now + 1 >= whole ? 0 : now + 1;
        }
    }

    /** What the server says. */
    public void hear(int value, int whole) {
        int lead = now - value;
        if (lead > whole / 2) {
            lead -= whole;
        } else if (lead < -whole / 2) {
            lead += whole;
        }
        if (!started || lead < -BEHIND || lead > AHEAD) {
            now = Math.max(0, Math.min(whole - 1, value));
        }
        started = true;
    }

    public void stop() {
        now = 0;
        started = false;
    }

    /** From 0 to 1; the part of a tick is only added while it runs. */
    public float at(float partialTick, int whole) {
        return Math.min(1.0F, (now + partialTick) / whole);
    }
}
