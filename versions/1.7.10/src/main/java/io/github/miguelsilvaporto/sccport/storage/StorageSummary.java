package io.github.miguelsilvaporto.sccport.storage;

/** Read-only snapshot of the contents of a storage network. */
public final class StorageSummary {

    private final int inventoryCount;
    private final long slotsUsed;
    private final long slotsTotal;
    private final long itemCount;

    public StorageSummary(int inventoryCount, long slotsUsed, long slotsTotal, long itemCount) {
        this.inventoryCount = inventoryCount;
        this.slotsUsed = slotsUsed;
        this.slotsTotal = slotsTotal;
        this.itemCount = itemCount;
    }

    public int getInventoryCount() {
        return inventoryCount;
    }

    public long getSlotsUsed() {
        return slotsUsed;
    }

    public long getSlotsTotal() {
        return slotsTotal;
    }

    public long getItemCount() {
        return itemCount;
    }
}
