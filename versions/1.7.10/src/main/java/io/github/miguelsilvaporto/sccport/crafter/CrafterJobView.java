package io.github.miguelsilvaporto.sccport.crafter;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Immutable snapshot of one crafter job for windows, monitors and tests. */
public final class CrafterJobView {

    private final ItemStack result;
    private final int amount;
    private final long remainingCrafts;
    private final long totalCrafts;
    private final long doneCrafts;
    private final int stepIndex;
    private final int stepCount;
    private final String status;
    private final long owner;

    public CrafterJobView(ItemStack result, int amount, long remainingCrafts, long totalCrafts, long doneCrafts,
        int stepIndex, int stepCount, String status, long owner) {
        this.result = result == null ? null : result.copy();
        if (this.result != null) {
            this.result.stackSize = 1;
        }
        this.amount = Math.max(0, amount);
        this.remainingCrafts = Math.max(0L, remainingCrafts);
        this.totalCrafts = Math.max(0L, totalCrafts);
        this.doneCrafts = Math.max(0L, doneCrafts);
        this.stepIndex = Math.max(0, stepIndex);
        this.stepCount = Math.max(1, stepCount);
        this.status = status == null ? "" : status;
        this.owner = owner;
    }

    public ItemStack result() {
        return result == null ? null : result.copy();
    }

    /** Internal read-only stack for the renderer; callers must not modify it. */
    public ItemStack renderStack() {
        return result;
    }

    public ItemKey resultKey() {
        return result == null ? null : ItemKey.of(result);
    }

    public int amount() {
        return amount;
    }

    public long remainingCrafts() {
        return remainingCrafts;
    }

    public long totalCrafts() {
        return totalCrafts;
    }

    public long doneCrafts() {
        return doneCrafts;
    }

    /** Items done so far, derived from the craft progress and the requested amount. */
    public long doneItems() {
        if (amount <= 0) {
            return 0L;
        }
        if (totalCrafts <= 0L || doneCrafts >= totalCrafts) {
            return doneCrafts >= totalCrafts ? amount : 0L;
        }
        return Math.min(amount, (long) ((double) amount * doneCrafts / totalCrafts));
    }

    public double progress() {
        if (totalCrafts <= 0L) {
            return 0.0D;
        }
        return Math.max(0.0D, Math.min(1.0D, (double) doneCrafts / (double) totalCrafts));
    }

    /** Zero-based current step index. */
    public int stepIndex() {
        return stepIndex;
    }

    public int stepCount() {
        return stepCount;
    }

    /** One-based display step, clamped to 1..stepCount. */
    public int step() {
        return Math.max(1, Math.min(stepCount, stepIndex + 1));
    }

    /** Text key suffix of the status; blank means the job is crafting. */
    public String status() {
        return status;
    }

    public String statusKeySuffix() {
        return status.isEmpty() ? "start" : status;
    }

    public long owner() {
        return owner;
    }
}
