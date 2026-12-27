package io.github.miguelsilvaporto.sccport.client;

import io.github.miguelsilvaporto.sccport.storage.ConnectorStatus;

/**
 * Fill level and moving-star timing of the Storage Connector stage vessel. Matches the original
 * screen: the vessel eases towards the real fill level and a content change starts the moving
 * star and faster lanes for 2.5 seconds.
 */
final class StageFill {

    static final long MOVE_MILLIS = 2500L;

    private long lastUsed = -1L;
    private long movedAt = Long.MIN_VALUE;
    private int movedDir;
    private float shownFill = -1.0F;
    private boolean hasContainer;
    private boolean endless;

    void update(ConnectorStatus.Reason reason, long used, long total, long now) {
        hasContainer = reason == ConnectorStatus.Reason.OK;
        long safeUsed = hasContainer ? Math.max(0L, used) : 0L;
        long safeTotal = hasContainer ? Math.max(0L, total) : 0L;
        if (hasContainer && lastUsed >= 0L && safeUsed != lastUsed) {
            movedDir = safeUsed > lastUsed ? 1 : -1;
            movedAt = now;
        }
        lastUsed = hasContainer ? safeUsed : -1L;
        endless = hasContainer && safeTotal <= 0L;
        float target = !hasContainer ? 0.0F
            : (endless ? (safeUsed > 0L ? 0.55F : 0.0F)
                : (safeTotal > 0L ? Math.min(1.0F, (float) safeUsed / (float) safeTotal) : 0.0F));
        if (shownFill < 0.0F) {
            shownFill = target;
        }
        shownFill += (target - shownFill) * 0.12F;
    }

    boolean moved(long now) {
        return movedAt != Long.MIN_VALUE && now - movedAt < MOVE_MILLIS;
    }

    int movedDir() {
        return movedDir;
    }

    float shownFill() {
        return Math.max(0.0F, Math.min(1.0F, shownFill));
    }

    boolean hasContainer() {
        return hasContainer;
    }

    boolean endless() {
        return endless;
    }
}
