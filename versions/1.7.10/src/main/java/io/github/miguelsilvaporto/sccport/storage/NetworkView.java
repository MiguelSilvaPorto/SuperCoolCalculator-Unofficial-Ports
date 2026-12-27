package io.github.miguelsilvaporto.sccport.storage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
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

    /** Foreign slots looked at in one refresh call; the walk continues in turns on the next call. */
    public static final int REFRESH_SLOT_BUDGET = 256;
    /** Wall-clock cap for one refresh call, so a slow foreign container cannot stall a tick. */
    private static final long REFRESH_NANOS_BUDGET = 2_000_000L;
    private static final int SOURCE_SLICE = 64;

    private final StorageWorld world;
    private final List<Site> sites = new ArrayList<Site>();
    private final Set<Site> siteSet = new HashSet<Site>();
    private final List<ConnectorRef> storages = new ArrayList<ConnectorRef>();
    private final List<Asleep> asleep = new ArrayList<Asleep>();
    private final Set<Long> asleepChunks = new HashSet<Long>();
    private boolean truncated;

    private final Map<ItemKey, Long> snapshot = new LinkedHashMap<ItemKey, Long>();
    private final Map<ItemKey, Long> readOnlySnapshot = Collections.unmodifiableMap(snapshot);
    private long version;
    private boolean snapshotBuilt;
    private boolean sourcesBuilt;
    private final List<Source> sources = new ArrayList<Source>();
    private final IdentityHashMap<ConnectorRef, Source> sourceByConnector = new IdentityHashMap<ConnectorRef, Source>();
    private int refreshTurn;

    NetworkView(StorageWorld world) {
        this.world = world;
    }

    public StorageWorld world() {
        return world;
    }

    void addSite(Site site) {
        sites.add(site);
        siteSet.add(site);
    }

    /** True when this view already contains a network node at the position. */
    public boolean hasSite(Object worldKey, int x, int y, int z) {
        return siteSet.contains(new Site(worldKey, x, y, z));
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
        storages.add(connector);
    }

    /** Stable sort by store priority, highest first; one sort instead of insertion per connector. */
    void sortConnectors() {
        storages.sort(
            (a, b) -> Integer.compare(
                b.state()
                    .priority(),
                a.state()
                    .priority()));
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

    /** Current stock snapshot; the same unmodifiable map for every reader until the next change. */
    @Override
    public Map<ItemKey, Long> list() {
        if (!snapshotBuilt) {
            buildSnapshot();
        } else {
            refreshBudgeted();
        }
        return readOnlySnapshot;
    }

    /** Rises with every change applied to the shared stock snapshot. */
    public long version() {
        return version;
    }

    /** Alias for {@link #version()} used by callers that name the stock a snapshot. */
    public long stockVersion() {
        return version;
    }

    @Override
    public long count(ItemKey key) {
        if (key == null) {
            return 0L;
        }
        if (!snapshotBuilt) {
            // Before the first listing, answer directly: keyed storages answer from their index
            // without building a snapshot or scanning a single slot.
            long total = 0L;
            Set<Object> seen = StorageAccess.newSeen();
            for (ConnectorRef connector : storages) {
                total += connector.count(key, seen);
            }
            return total;
        }
        refreshBudgeted();
        Long value = snapshot.get(key);
        return value == null ? 0L : value.longValue();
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
        ItemKey key = null;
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
            if (!simulate && key == null) {
                key = ItemKey.of(input);
            }
            int before = remaining.stackSize;
            remaining = connector.insert(remaining, simulate);
            int after = remaining == null ? 0 : remaining.stackSize;
            int accepted = before - after;
            if (!simulate && accepted > 0) {
                if (parts != null) {
                    parts.add(new InsertPart(connector, accepted));
                }
                recordMutation(connector, key, accepted);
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
        List<Mutation> mutations = simulate ? null : new ArrayList<Mutation>(2);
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
                if (mutations != null) {
                    mutations.add(new Mutation(connector, got.stackSize));
                }
            }
        }
        if (taken <= 0) {
            return null;
        }
        if (mutations != null) {
            for (Mutation mutation : mutations) {
                recordMutation(mutation.connector, key, -mutation.amount);
            }
        }
        ItemStack result = key.toStack(taken);
        return result;
    }

    public ItemStack extract(ItemStack prototype, int amount, boolean simulate) {
        return extract(ItemKey.of(prototype), amount, simulate);
    }

    // ---------------------------------------------------------------------------------------
    // Shared stock snapshot
    // ---------------------------------------------------------------------------------------

    private static final class SlotState {

        final ItemKey key;
        final long count;

        SlotState(ItemKey key, long count) {
            this.key = key;
            this.count = count;
        }
    }

    private static final class Mutation {

        final ConnectorRef connector;
        final int amount;

        Mutation(ConnectorRef connector, int amount) {
            this.connector = connector;
            this.amount = amount;
        }
    }

    private void recordMutation(ConnectorRef connector, ItemKey key, long delta) {
        if (delta == 0L) {
            return;
        }
        if (!snapshotBuilt) {
            version++;
            return;
        }
        ensureSources();
        Source source = sourceByConnector.get(connector);
        if (source == null) {
            version++;
            return;
        }
        if (source.keyed) {
            if (key != null && source.visible(key)) {
                source.applyDelta(key, delta);
                source.storageVersion = contentVersion(source.bulk);
            }
            return;
        }
        // A foreign storage changed through us. Keep the map object and let the budgeted slot
        // walk read the change back; small storages finish in this call, large ones in turns.
        for (int i = 0; i < sources.size(); i++) {
            Source foreign = sources.get(i);
            if (!foreign.keyed) {
                foreign.startRebuild();
            }
        }
        refreshBudgeted();
    }

    private static boolean keyed(BulkStorage bulk) {
        if (bulk == null) {
            return false;
        }
        try {
            return bulk.isKeyed();
        } catch (RuntimeException e) {
            StorageFailures.logOnce(StorageFailures.typeName(bulk), e);
            return false;
        } catch (LinkageError e) {
            StorageFailures.logOnce(StorageFailures.typeName(bulk), e);
            return false;
        }
    }

    private static long contentVersion(BulkStorage bulk) {
        if (bulk == null) {
            return 0L;
        }
        try {
            return bulk.contentVersion();
        } catch (RuntimeException e) {
            return 0L;
        } catch (LinkageError e) {
            return 0L;
        }
    }

    private void ensureSources() {
        if (sourcesBuilt) {
            return;
        }
        sourcesBuilt = true;
        Set<Object> seen = StorageAccess.newSeen();
        Map<Object, Source> keyedByStorage = new HashMap<Object, Source>();
        for (ConnectorRef connector : storages) {
            if (connector == null || !connector.alive()) {
                continue;
            }
            StorageAccess.Storage readable = null;
            try {
                readable = connector.readStorage(seen);
            } catch (RuntimeException e) {
                StorageFailures.logOnce("connector", e);
            } catch (LinkageError e) {
                StorageFailures.logOnce("connector", e);
            }
            BulkStorage bulk = readable == null ? null : readable.bulk();
            if (bulk != null && keyed(bulk)) {
                addKeyedSource(keyedByStorage, connector, readable, bulk);
                continue;
            }
            if (bulk == null) {
                StorageAccess.Storage plain = null;
                try {
                    plain = connector.storage();
                } catch (RuntimeException e) {
                    plain = null;
                } catch (LinkageError e) {
                    plain = null;
                }
                if (plain != null && plain.bulk() != null && keyed(plain.bulk())) {
                    addKeyedSource(keyedByStorage, connector, plain, plain.bulk());
                    continue;
                }
            }
            Source foreign = new Source(connector, bulk, false);
            sources.add(foreign);
            sourceByConnector.put(connector, foreign);
        }
    }

    private void addKeyedSource(Map<Object, Source> keyedByStorage, ConnectorRef connector,
        StorageAccess.Storage storage, BulkStorage bulk) {
        Object key = storage.key();
        if (key == null) {
            key = connector;
        }
        Source existing = keyedByStorage.get(key);
        if (existing == null) {
            existing = new Source(connector, bulk, true);
            keyedByStorage.put(key, existing);
            sources.add(existing);
        } else {
            existing.connectors.add(connector);
        }
        sourceByConnector.put(connector, existing);
    }

    private void buildSnapshot() {
        ensureSources();
        snapshot.clear();
        for (int i = 0; i < sources.size(); i++) {
            Source source = sources.get(i);
            source.signature = source.computeSignature();
            if (source.keyed) {
                Map<ItemKey, Long> fresh = source.readKeyed();
                if (fresh != null) {
                    source.entries.putAll(fresh);
                    for (Map.Entry<ItemKey, Long> entry : fresh.entrySet()) {
                        addSnapshotRaw(
                            entry.getKey(),
                            entry.getValue()
                                .longValue());
                    }
                    source.storageVersion = contentVersion(source.bulk);
                    continue;
                }
                source.keyed = false;
                source.initForeignSlots();
            }
            source.fullScanInitial();
            for (Map.Entry<ItemKey, Long> entry : source.entries.entrySet()) {
                addSnapshotRaw(
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
        }
        snapshotBuilt = true;
    }

    private void refreshBudgeted() {
        if (!snapshotBuilt) {
            buildSnapshot();
            return;
        }
        boolean rekey = false;
        for (int i = 0; i < sources.size(); i++) {
            Source source = sources.get(i);
            long signature = source.computeSignature();
            if (signature != source.signature) {
                source.signature = signature;
                if (source.keyed) {
                    source.recomputeKeyed();
                } else {
                    rekey = true;
                }
            } else if (source.keyed && contentVersion(source.bulk) != source.storageVersion) {
                source.recomputeKeyed();
            }
        }
        if (rekey) {
            rekeyForeign();
        }
        if (sources.isEmpty()) {
            return;
        }
        // A whole small network fits in one turn of the slot budget, so finish that turn even
        // under a scheduler hiccup (ordinary chests keep their immediate snapshot semantics).
        // Larger networks are bounded by both the slot budget and the wall-clock deadline.
        int totalForeignSlots = 0;
        for (int i = 0; i < sources.size(); i++) {
            Source source = sources.get(i);
            if (source.keyed) {
                continue;
            }
            int slots = source.rebuildSlots != null ? source.rebuildSlots.length : source.slotCount;
            totalForeignSlots += Math.max(0, slots);
            if (totalForeignSlots > REFRESH_SLOT_BUDGET) {
                break;
            }
        }
        boolean wholeTurn = totalForeignSlots <= REFRESH_SLOT_BUDGET;
        long deadline = wholeTurn ? Long.MAX_VALUE : System.nanoTime() + REFRESH_NANOS_BUDGET;
        int slotsLeft = REFRESH_SLOT_BUDGET;
        int count = sources.size();
        int index = Math.floorMod(refreshTurn, count);
        int visited = 0;
        while (slotsLeft > 0 && visited < count) {
            if (visited > 0 && System.nanoTime() >= deadline) {
                break;
            }
            Source source = sources.get(index);
            if (source.keyed) {
                index = (index + 1) % count;
                visited++;
                continue;
            }
            int slice = wholeTurn ? slotsLeft : Math.min(slotsLeft, SOURCE_SLICE);
            int used = source.step(slice, deadline);
            slotsLeft -= used;
            index = (index + 1) % count;
            visited++;
        }
        refreshTurn = index % count;
    }

    private void rekeyForeign() {
        Set<Object> seen = StorageAccess.newSeen();
        for (ConnectorRef connector : storages) {
            if (connector == null) {
                continue;
            }
            Source source = sourceByConnector.get(connector);
            if (source == null || source.keyed) {
                continue;
            }
            StorageAccess.Storage readable = null;
            if (connector.alive()) {
                try {
                    readable = connector.readStorage(seen);
                } catch (RuntimeException e) {
                    StorageFailures.logOnce("connector", e);
                } catch (LinkageError e) {
                    StorageFailures.logOnce("connector", e);
                }
            }
            source.bulk = readable == null ? null : readable.bulk();
            source.initForeignSlots();
            source.startRebuild();
        }
    }

    private void addSnapshotRaw(ItemKey key, long count) {
        if (key == null || count <= 0L) {
            return;
        }
        Long old = snapshot.get(key);
        long next = (old == null ? 0L : old.longValue()) + count;
        if (next > 0L) {
            snapshot.put(key, Long.valueOf(next));
        }
    }

    private void changeSnapshot(ItemKey key, long delta) {
        if (key == null || delta == 0L) {
            return;
        }
        Long old = snapshot.get(key);
        long next = (old == null ? 0L : old.longValue()) + delta;
        if (next <= 0L) {
            if (old != null) {
                snapshot.remove(key);
                version++;
            }
        } else if (old == null || old.longValue() != next) {
            snapshot.put(key, Long.valueOf(next));
            version++;
        }
    }

    private void applySourceDelta(Source source, ItemKey key, long delta) {
        if (source == null || key == null || delta == 0L) {
            return;
        }
        Long old = source.entries.get(key);
        long next = (old == null ? 0L : old.longValue()) + delta;
        if (next <= 0L) {
            source.entries.remove(key);
        } else {
            source.entries.put(key, Long.valueOf(next));
        }
        changeSnapshot(key, delta);
    }

    private void replaceEntries(Source source, Map<ItemKey, Long> fresh) {
        Map<ItemKey, Long> before = new LinkedHashMap<ItemKey, Long>(source.entries);
        for (Map.Entry<ItemKey, Long> entry : before.entrySet()) {
            ItemKey key = entry.getKey();
            Long now = fresh.get(key);
            long target = now == null ? 0L : now.longValue();
            long old = entry.getValue()
                .longValue();
            if (target != old) {
                changeSnapshot(key, target - old);
            }
        }
        for (Map.Entry<ItemKey, Long> entry : fresh.entrySet()) {
            if (!before.containsKey(entry.getKey())) {
                changeSnapshot(
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
        }
        source.entries.clear();
        source.entries.putAll(fresh);
    }

    private final class Source {

        final List<ConnectorRef> connectors = new ArrayList<ConnectorRef>();
        final ConnectorRef connector;
        BulkStorage bulk;
        boolean keyed;
        long signature;
        long storageVersion;
        final Map<ItemKey, Long> entries = new LinkedHashMap<ItemKey, Long>();
        SlotState[] slotStates;
        SlotState[] rebuildSlots;
        int rebuildCursor;
        int cursor;
        int slotCount;

        Source(ConnectorRef connector, BulkStorage bulk, boolean keyed) {
            this.connector = connector;
            this.connectors.add(connector);
            this.bulk = bulk;
            this.keyed = keyed;
            if (keyed) {
                this.storageVersion = contentVersion(bulk);
            } else {
                initForeignSlots();
            }
            this.signature = computeSignature();
        }

        long computeSignature() {
            long hash = 1469598103934665603L;
            for (int i = 0; i < connectors.size(); i++) {
                ConnectorRef each = connectors.get(i);
                hash = (hash ^ (each.alive() ? 1L : 0L)) * 1099511628211L;
                hash = (hash ^ (each.reads() ? 1L : 0L)) * 1099511628211L;
                hash = (hash ^ each.facing()) * 1099511628211L;
                hash = (hash ^ (each.state()
                    .hidesFiltered() ? 1L : 0L)) * 1099511628211L;
                hash = (hash ^ each.state()
                    .filter()
                    .stamp()) * 1099511628211L;
            }
            return hash;
        }

        boolean visible(ItemKey key) {
            if (key == null) {
                return false;
            }
            for (int i = 0; i < connectors.size(); i++) {
                ConnectorRef each = connectors.get(i);
                if (each.alive() && each.reads() && !each.hidden(key)) {
                    return true;
                }
            }
            return false;
        }

        void initForeignSlots() {
            slotStates = null;
            slotCount = 0;
            cursor = 0;
            if (bulk == null) {
                slotStates = new SlotState[0];
                return;
            }
            try {
                slotCount = Math.max(0, bulk.getSlotCount());
            } catch (RuntimeException e) {
                StorageFailures.logOnce(StorageFailures.typeName(bulk), e);
                slotCount = 0;
            } catch (LinkageError e) {
                StorageFailures.logOnce(StorageFailures.typeName(bulk), e);
                slotCount = 0;
            }
            slotStates = new SlotState[slotCount];
        }

        Map<ItemKey, Long> readKeyed() {
            if (bulk == null) {
                return null;
            }
            final Map<ItemKey, Long> fresh = new LinkedHashMap<ItemKey, Long>();
            boolean ok;
            try {
                ok = bulk.visitKeys(new BulkStorage.KeyVisitor() {

                    @Override
                    public boolean accept(ItemKey key, long count) {
                        if (key == null || count <= 0L || !visible(key)) {
                            return true;
                        }
                        Long old = fresh.get(key);
                        fresh.put(key, Long.valueOf((old == null ? 0L : old.longValue()) + count));
                        return true;
                    }
                });
            } catch (RuntimeException e) {
                StorageFailures.logOnce(StorageFailures.typeName(bulk), e);
                return null;
            } catch (LinkageError e) {
                StorageFailures.logOnce(StorageFailures.typeName(bulk), e);
                return null;
            }
            return ok ? fresh : null;
        }

        void recomputeKeyed() {
            if (!keyed) {
                return;
            }
            Map<ItemKey, Long> fresh = readKeyed();
            if (fresh == null) {
                keyed = false;
                initForeignSlots();
                startRebuild();
                return;
            }
            replaceEntries(this, fresh);
            storageVersion = contentVersion(bulk);
        }

        void applyDelta(ItemKey key, long delta) {
            applySourceDelta(this, key, delta);
        }

        SlotState readSlot(int slot) {
            if (bulk == null || slot < 0 || slot >= slotCount) {
                return null;
            }
            try {
                if (bulk.isCreative(slot)) {
                    return null;
                }
                long count = bulk.getCount(slot);
                if (count <= 0L) {
                    return null;
                }
                ItemStack prototype = bulk.getPrototype(slot);
                if (prototype == null || prototype.getItem() == null) {
                    return null;
                }
                ItemKey key = ItemKey.of(prototype);
                if (key == null) {
                    return null;
                }
                return new SlotState(key, count);
            } catch (RuntimeException e) {
                StorageFailures.logOnce(StorageFailures.typeName(bulk), e);
                return null;
            } catch (LinkageError e) {
                StorageFailures.logOnce(StorageFailures.typeName(bulk), e);
                return null;
            }
        }

        void fullScanInitial() {
            if (slotStates == null) {
                initForeignSlots();
            }
            entries.clear();
            for (int slot = 0; slot < slotStates.length; slot++) {
                SlotState state = readSlot(slot);
                slotStates[slot] = state;
                if (state != null) {
                    Long old = entries.get(state.key);
                    entries.put(state.key, Long.valueOf((old == null ? 0L : old.longValue()) + state.count));
                }
            }
        }

        void startRebuild() {
            if (keyed) {
                return;
            }
            beginRebuild();
            if (rebuildSlots != null && rebuildSlots.length == 0) {
                finishRebuild();
            }
        }

        void beginRebuild() {
            if (slotStates == null || slotCount <= 0 || bulk == null) {
                rebuildSlots = new SlotState[0];
                rebuildCursor = 0;
                return;
            }
            rebuildSlots = new SlotState[slotCount];
            rebuildCursor = 0;
        }

        int step(int budget, long deadline) {
            if (keyed) {
                return 0;
            }
            if (rebuildSlots != null) {
                int used = 0;
                while (used < budget && rebuildCursor < rebuildSlots.length) {
                    if (used > 0 && (used & 7) == 0 && System.nanoTime() >= deadline) {
                        break;
                    }
                    rebuildSlots[rebuildCursor] = readSlot(rebuildCursor);
                    rebuildCursor++;
                    used++;
                }
                if (rebuildCursor >= rebuildSlots.length) {
                    finishRebuild();
                }
                return used;
            }
            if (slotStates == null || slotCount <= 0) {
                return 0;
            }
            int used = 0;
            while (used < budget) {
                if (used > 0 && (used & 7) == 0 && System.nanoTime() >= deadline) {
                    break;
                }
                int slot = cursor;
                SlotState state = readSlot(slot);
                SlotState old = slotStates[slot];
                if (!sameState(old, state)) {
                    slotStates[slot] = state;
                    applySlotChange(old, state);
                }
                used++;
                cursor = slot + 1;
                if (cursor >= slotCount) {
                    cursor = 0;
                    break;
                }
            }
            return used;
        }

        void finishRebuild() {
            if (rebuildSlots == null) {
                return;
            }
            Map<ItemKey, Long> fresh = new LinkedHashMap<ItemKey, Long>();
            for (int i = 0; i < rebuildSlots.length; i++) {
                SlotState state = rebuildSlots[i];
                if (state == null) {
                    continue;
                }
                Long old = fresh.get(state.key);
                fresh.put(state.key, Long.valueOf((old == null ? 0L : old.longValue()) + state.count));
            }
            replaceEntries(this, fresh);
            slotStates = rebuildSlots;
            slotCount = rebuildSlots.length;
            rebuildSlots = null;
            rebuildCursor = 0;
            cursor = 0;
        }

        void applySlotChange(SlotState old, SlotState state) {
            if (old != null && state != null && old.key.equals(state.key)) {
                long delta = state.count - old.count;
                if (delta != 0L) {
                    applySourceDelta(this, state.key, delta);
                }
                return;
            }
            if (old != null) {
                applySourceDelta(this, old.key, -old.count);
            }
            if (state != null) {
                applySourceDelta(this, state.key, state.count);
            }
        }

        boolean sameState(SlotState first, SlotState second) {
            if (first == second) {
                return true;
            }
            if (first == null || second == null) {
                return false;
            }
            return first.count == second.count && first.key.equals(second.key);
        }
    }
}
