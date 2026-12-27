package io.github.miguelsilvaporto.sccport.storage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import net.minecraft.item.ItemStack;

/**
 * One scanned network: its nodes, its storage connectors (already sorted by store priority) and
 * the unloaded neighbours found on the way. Contents are not cached here; every listing, count,
 * insert and extract goes through the connector to the live container in front of it. Ported from
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), {@code de/scc/calculator/network/NetworkView.java}.
 */
public final class NetworkView implements ItemStore {

    public static final class Site {

        private final Object worldKey;
        private final int x;
        private final int y;
        private final int z;

        public Site(Object worldKey, int x, int y, int z) {
            this.worldKey = worldKey;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public Object worldKey() {
            return worldKey;
        }

        public int x() {
            return x;
        }

        public int y() {
            return y;
        }

        public int z() {
            return z;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof Site)) {
                return false;
            }
            Site other = (Site) obj;
            return x == other.x && y == other.y && z == other.z && Objects.equals(worldKey, other.worldKey);
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(worldKey);
            result = 31 * result + x;
            result = 31 * result + y;
            result = 31 * result + z;
            return result;
        }

        @Override
        public String toString() {
            return "(" + x + "," + y + "," + z + ")";
        }
    }

    public static final class Asleep {

        private final int x;
        private final int y;
        private final int z;
        private final String kind;

        public Asleep(int x, int y, int z, String kind) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.kind = kind;
        }

        public int x() {
            return x;
        }

        public int y() {
            return y;
        }

        public int z() {
            return z;
        }

        public String kind() {
            return kind;
        }

        @Override
        public String toString() {
            return "(" + x + "," + y + "," + z + " " + kind + ")";
        }
    }

    private final StorageWorld world;
    private final List<Site> sites = new ArrayList<Site>();
    private final List<ConnectorRef> storages = new ArrayList<ConnectorRef>();
    private final List<Asleep> asleep = new ArrayList<Asleep>();
    private final Set<Long> asleepChunks = new HashSet<Long>();
    private boolean truncated;

    NetworkView(StorageWorld world) {
        this.world = world;
    }

    public StorageWorld world() {
        return world;
    }

    void addSite(Site site) {
        sites.add(site);
    }

    void setTruncated() {
        truncated = true;
    }

    public boolean truncated() {
        return truncated;
    }

    public List<Site> sites() {
        return Collections.unmodifiableList(sites);
    }

    public int nodeCount() {
        return sites.size();
    }

    public List<Asleep> asleep() {
        return Collections.unmodifiableList(asleep);
    }

    public void addAsleep(int x, int y, int z, String kind) {
        long chunk = chunkKey(x >> 4, z >> 4);
        if (!asleepChunks.add(Long.valueOf(chunk))) {
            return;
        }
        if (asleep.size() < 64) {
            asleep.add(new Asleep(x, y, z, kind));
        }
    }

    /** True when this view has a site or an unloaded neighbour in the chunk. */
    boolean touchesChunk(int chunkX, int chunkZ) {
        for (Site site : sites) {
            if ((site.x() >> 4) == chunkX && (site.z() >> 4) == chunkZ) {
                return true;
            }
        }
        return asleepChunks.contains(Long.valueOf(chunkKey(chunkX, chunkZ)));
    }

    private static long chunkKey(int chunkX, int chunkZ) {
        return ((long) chunkX << 32) ^ (chunkZ & 0xffffffffL);
    }

    void addConnector(ConnectorRef connector) {
        int priority = connector.state()
            .priority();
        int index = storages.size();
        for (int i = 0; i < storages.size(); i++) {
            if (storages.get(i)
                .state()
                .priority() < priority) {
                index = i;
                break;
            }
        }
        storages.add(index, connector);
    }

    /** All connectors on this network, highest store priority first (equal priorities keep scan order). */
    public List<ConnectorRef> storages() {
        return Collections.unmodifiableList(storages);
    }

    /** Order for taking items: take priority if any connector has its own, else the store order. */
    public List<ConnectorRef> takeOrder() {
        boolean own = false;
        for (ConnectorRef connector : storages) {
            if (connector.alive() && connector.state()
                .hasOwnExtractPriority()) {
                own = true;
                break;
            }
        }
        if (!own) {
            return storages();
        }
        List<ConnectorRef> order = new ArrayList<ConnectorRef>(storages.size());
        for (ConnectorRef connector : storages) {
            if (connector.alive()) {
                order.add(connector);
            }
        }
        order.sort(
            (a, b) -> Integer.compare(
                b.state()
                    .extractPriority(),
                a.state()
                    .extractPriority()));
        return order;
    }

    /**
     * Connectors counted for stock totals and listings: two connectors reaching the same storage
     * (including both halves of a double chest, and different sides of a plain chest) count once.
     */
    public List<ConnectorRef> counted() {
        if (storages.size() < 2) {
            return storages;
        }
        Set<StorageAccess.StorageKey> seen = new HashSet<StorageAccess.StorageKey>();
        List<ConnectorRef> result = new ArrayList<ConnectorRef>(storages.size());
        for (ConnectorRef connector : storages) {
            if (!connector.alive()) {
                continue;
            }
            StorageAccess.StorageKey key = connector.storeKey();
            if (key == null || seen.add(key)) {
                result.add(connector);
            }
        }
        return result;
    }

    @Override
    public Map<ItemKey, Long> list() {
        Map<ItemKey, Long> totals = new LinkedHashMap<ItemKey, Long>();
        Set<Object> seen = StorageAccess.newSeen();
        for (ConnectorRef connector : storages) {
            connector.collect(totals, seen);
        }
        return totals;
    }

    @Override
    public long count(ItemKey key) {
        long total = 0L;
        Set<Object> seen = StorageAccess.newSeen();
        for (ConnectorRef connector : storages) {
            total += connector.count(key, seen);
        }
        return total;
    }

    public long[] slotUsage() {
        long used = 0L;
        long slots = 0L;
        Set<Object> seen = StorageAccess.newSeen();
        for (ConnectorRef connector : storages) {
            long[] usage = connector.slotUsage(seen);
            used += usage[0];
            slots += usage[1];
        }
        return new long[] { used, slots };
    }

    private List<ConnectorRef> insertOrder(ItemStack stack) {
        if (stack == null) {
            return storages();
        }
        boolean anyPreferred = false;
        boolean[] preferred = null;
        for (int i = 0; i < storages.size(); i++) {
            ConnectorRef connector = storages.get(i);
            if (connector.alive() && connector.state()
                .filter()
                .mayPrefer() && connector.prefers(stack)) {
                if (!anyPreferred) {
                    anyPreferred = true;
                    preferred = new boolean[storages.size()];
                }
                preferred[i] = true;
            }
        }
        if (!anyPreferred) {
            return storages();
        }
        List<ConnectorRef> order = new ArrayList<ConnectorRef>(storages.size());
        int i = 0;
        while (i < storages.size()) {
            int priority = storages.get(i)
                .state()
                .priority();
            int end = i + 1;
            while (end < storages.size() && storages.get(end)
                .state()
                .priority() == priority) {
                end++;
            }
            for (int j = i; j < end; j++) {
                if (preferred[j] && storages.get(j)
                    .alive()) {
                    order.add(storages.get(j));
                }
            }
            for (int j = i; j < end; j++) {
                if ((!preferred[j] || !storages.get(j)
                    .alive()) && storages.get(j)
                        .alive()) {
                    order.add(storages.get(j));
                }
            }
            i = end;
        }
        return order;
    }

    /** One connector that accepted part of an insert, kept so a failed operation can withdraw it. */
    public static final class InsertPart {

        private final ConnectorRef connector;
        private final int amount;

        private InsertPart(ConnectorRef connector, int amount) {
            this.connector = connector;
            this.amount = amount;
        }

        public ConnectorRef connector() {
            return connector;
        }

        public int amount() {
            return amount;
        }
    }

    /** Inserts into connectors in priority order. Returns the remainder, or null when everything fit. */
    @Override
    public ItemStack insert(ItemStack input, boolean simulate) {
        return insertInternal(input, simulate, null, false);
    }

    /**
     * Like {@link #insert(ItemStack, boolean)}, and records into {@code parts} which connectors
     * really accepted how much, so a caller can withdraw that output again if a later step fails.
     */
    public ItemStack insert(ItemStack input, boolean simulate, List<InsertPart> parts) {
        return insertInternal(input, simulate, parts, false);
    }

    /**
     * Puts an item back only into connectors the network can read again, so rollback never hides
     * it in an export-only storage.
     */
    public ItemStack insertReadable(ItemStack input, boolean simulate) {
        return insertInternal(input, simulate, null, true);
    }

    private ItemStack insertInternal(ItemStack input, boolean simulate, List<InsertPart> parts, boolean readableOnly) {
        if (input == null || input.stackSize <= 0 || input.getItem() == null) {
            return null;
        }
        ItemStack remaining = input.copy();
        for (ConnectorRef connector : insertOrder(input)) {
            if (remaining == null || remaining.stackSize <= 0) {
                break;
            }
            if (!connector.alive()) {
                continue;
            }
            if (readableOnly && !connector.reads()) {
                continue;
            }
            int before = remaining.stackSize;
            remaining = connector.insert(remaining, simulate);
            int after = remaining == null ? 0 : remaining.stackSize;
            if (!simulate && parts != null && before > after) {
                parts.add(new InsertPart(connector, before - after));
            }
        }
        if (remaining != null && remaining.stackSize <= 0) {
            return null;
        }
        return remaining;
    }

    /** Takes from connectors in take order. Returns the taken stack, or null when nothing matched. */
    @Override
    public ItemStack extract(ItemKey key, int amount, boolean simulate) {
        if (key == null || amount <= 0) {
            return null;
        }
        int remaining = amount;
        int taken = 0;
        for (ConnectorRef connector : takeOrder()) {
            if (remaining <= 0) {
                break;
            }
            if (!connector.alive()) {
                continue;
            }
            ItemStack got = connector.extract(key, remaining, simulate);
            if (got != null && got.stackSize > 0) {
                taken += got.stackSize;
                remaining -= got.stackSize;
            }
        }
        if (taken <= 0) {
            return null;
        }
        ItemStack result = key.toStack(taken);
        return result;
    }

    public ItemStack extract(ItemStack prototype, int amount, boolean simulate) {
        return extract(ItemKey.of(prototype), amount, simulate);
    }
}
