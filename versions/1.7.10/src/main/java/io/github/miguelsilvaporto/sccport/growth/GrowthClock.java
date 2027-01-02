/*
 * Part of Super Cool Calculator (Unofficial Port). Own addition, not in the original.
 */
package io.github.miguelsilvaporto.sccport.growth;

/**
 * The progress as the client shows it. The server works once a second and may be slow; in between this clock runs on by
 * itself. It never goes back: a slow server makes it wait at the end, and only a harvest starts it again.
 */
public final class GrowthClock {

    private int now;
    private boolean started;

    public void tick(int whole) {
        if (started && now < whole - 1) {
            now++;
        }
    }

    /** What the server says about the running plant; only news that are further on count. */
    public void hear(int value, int whole) {
        int said = Math.max(0, Math.min(whole - 1, value));
        if (!started || said > now) {
            now = said;
        }
        started = true;
    }

    /** The server has harvested, the next plant begins. */
    public void harvest() {
        now = 0;
        started = true;
    }

    public void stop() {
        now = 0;
        started = false;
    }

    /** From 0 to 1; the part of a tick is only added while it runs. */
    public float at(float partialTick, int whole) {
        float part = now < whole - 1 ? partialTick : 0.0F;
        return Math.min(1.0F, (now + part) / whole);
    }
}
