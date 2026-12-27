/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Knowledge about an energy endpoint for the Stellar Distributor rules 8-12 (user report #193):
 * own buffer, both ways on the same sides, items/fluids, names and tags. No world class is used.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/** Facts about a block that holds or receives energy, used by {@link DistributorClassifier}. */
public final class EnergyInfo {

    public final String blockId;
    public final String typeId;
    public final String className;
    public final boolean canReceive;
    public final boolean canExtract;
    public final boolean sameSidesBothWays;
    public final boolean hasItemsOrFluids;
    public final boolean machineStorage;
    public final Set<String> tags;

    public EnergyInfo(String blockId, String typeId, String className, boolean canReceive, boolean canExtract,
        boolean sameSidesBothWays, boolean hasItemsOrFluids, boolean machineStorage, Set<String> tags) {
        this.blockId = blockId == null ? "" : blockId;
        this.typeId = typeId == null ? "" : typeId;
        this.className = className == null ? "" : className;
        this.canReceive = canReceive;
        this.canExtract = canExtract;
        this.sameSidesBothWays = sameSidesBothWays;
        this.hasItemsOrFluids = hasItemsOrFluids;
        this.machineStorage = machineStorage;
        Set<String> copy = new LinkedHashSet<String>();
        if (tags != null) {
            for (String tag : tags) {
                if (tag != null && !tag.trim()
                    .isEmpty()) {
                    copy.add(tag.trim());
                }
            }
        }
        this.tags = Collections.unmodifiableSet(copy);
    }

    public static Builder builder(String blockId, String typeId, String className) {
        return new Builder(blockId, typeId, className);
    }

    public static final class Builder {

        private final String blockId;
        private final String typeId;
        private final String className;
        private boolean canReceive;
        private boolean canExtract;
        private boolean sameSidesBothWays;
        private boolean hasItemsOrFluids;
        private boolean machineStorage;
        private final Set<String> tags = new LinkedHashSet<String>();

        private Builder(String blockId, String typeId, String className) {
            this.blockId = blockId;
            this.typeId = typeId;
            this.className = className;
        }

        public Builder receive(boolean value) {
            canReceive = value;
            return this;
        }

        public Builder extract(boolean value) {
            canExtract = value;
            return this;
        }

        public Builder sameSidesBothWays(boolean value) {
            sameSidesBothWays = value;
            return this;
        }

        public Builder hasItemsOrFluids(boolean value) {
            hasItemsOrFluids = value;
            return this;
        }

        public Builder machineStorage(boolean value) {
            machineStorage = value;
            return this;
        }

        public Builder tag(String tag) {
            if (tag != null && !tag.trim()
                .isEmpty()) {
                tags.add(tag);
            }
            return this;
        }

        public EnergyInfo build() {
            return new EnergyInfo(
                blockId,
                typeId,
                className,
                canReceive,
                canExtract,
                sameSidesBothWays,
                hasItemsOrFluids,
                machineStorage,
                tags);
        }
    }
}
