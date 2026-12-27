package io.github.miguelsilvaporto.sccport.order;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** One remembered order: the target item and the amount that was ordered. */
public final class OrderRecentLine {

    private final ItemKey key;
    private final long amount;

    public OrderRecentLine(ItemKey key, long amount) {
        if (key == null) {
            throw new IllegalArgumentException("key");
        }
        if (amount < 1L || amount > OrderLimits.MAX_AMOUNT) {
            throw new IllegalArgumentException("amount");
        }
        this.key = key;
        this.amount = amount;
    }

    public ItemKey getKey() {
        return key;
    }

    public long getAmount() {
        return amount;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof OrderRecentLine)) {
            return false;
        }
        OrderRecentLine line = (OrderRecentLine) other;
        return amount == line.amount && key.equals(line.key);
    }

    @Override
    public int hashCode() {
        return 31 * key.hashCode() + Long.valueOf(amount)
            .hashCode();
    }

    @Override
    public String toString() {
        return "OrderRecentLine{" + key + " x" + amount + '}';
    }
}
