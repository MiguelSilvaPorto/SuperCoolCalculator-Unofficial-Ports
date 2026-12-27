package io.github.miguelsilvaporto.sccport.controller;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Explicit list of batteries the network may draw from. Only endpoints accepted by
 * {@link EnergyPolicy#isBattery} are ever asked to extract; a machine that merely exposes an
 * energy handler is never touched unless the player explicitly chose it as a battery.
 */
public final class BatteryPool implements ControllerEnergy.EnergySupply {

    public static final class Entry {

        private final EnergyEndpoint endpoint;
        private final String blockKey;
        private final String typeKey;

        public Entry(EnergyEndpoint endpoint, String blockKey, String typeKey) {
            this.endpoint = endpoint;
            this.blockKey = blockKey;
            this.typeKey = typeKey;
        }

        public EnergyEndpoint endpoint() {
            return endpoint;
        }

        public String blockKey() {
            return blockKey;
        }

        public String typeKey() {
            return typeKey;
        }
    }

    private final List<Entry> entries;
    private final EnergyPolicy policy;
    private long lastRequested;
    private long lastDrawn;

    public BatteryPool(List<Entry> entries, EnergyPolicy policy) {
        List<Entry> copy = new ArrayList<Entry>();
        if (entries != null) {
            for (Entry entry : entries) {
                if (entry != null && entry.endpoint != null) {
                    copy.add(entry);
                }
            }
        }
        this.entries = Collections.unmodifiableList(copy);
        this.policy = policy == null ? new EnergyPolicy() : policy;
    }

    @Override
    public long drawBattery(long amount, boolean simulate) {
        lastRequested = Math.max(0L, amount);
        if (amount <= 0L) {
            lastDrawn = 0L;
            return 0L;
        }
        long remaining = amount;
        long drawn = 0L;
        for (Entry entry : entries) {
            if (remaining <= 0L) {
                break;
            }
            if (!policy.isBattery(entry.endpoint, entry.blockKey, entry.typeKey)) {
                continue;
            }
            long have = Math.max(0L, entry.endpoint.stored());
            long want = Math.min(remaining, have);
            if (want <= 0L) {
                continue;
            }
            long took = entry.endpoint.extract(want, simulate);
            if (took < 0L) {
                took = 0L;
            }
            if (took > want) {
                took = want;
            }
            drawn += took;
            remaining -= took;
        }
        lastDrawn = drawn;
        return drawn;
    }

    @Override
    public void giveBack(long amount) {
        if (amount <= 0L) {
            return;
        }
        long remaining = amount;
        for (Entry entry : entries) {
            if (remaining <= 0L) {
                break;
            }
            if (!policy.isBattery(entry.endpoint, entry.blockKey, entry.typeKey)) {
                continue;
            }
            long accepted = entry.endpoint.insert(remaining, false);
            if (accepted > 0L) {
                remaining -= Math.min(remaining, accepted);
            }
        }
    }

    public long lastRequested() {
        return lastRequested;
    }

    public long lastDrawn() {
        return lastDrawn;
    }
}
