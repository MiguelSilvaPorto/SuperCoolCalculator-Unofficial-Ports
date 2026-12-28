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
    /** A pass looks at every foreign storage once, in the order of the connectors. */
    private boolean passRunning;
    private boolean passAgain;
    private int passIndex;
    private Set<Object> passSeen;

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

    private static final class SlotRead {

        final SlotState state;
        final boolean offered;

        SlotRead(SlotState state, boolean offered) {
            this.state = state;
            this.offered = offered;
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
            long now = contentVersion(source.bulk);
            if (now == source.storageVersion) {
                return; // read again already, together with a change before this one
            }
            if (now == source.storageVersion + 1L) {
                if (key != null && source.visible(key)) {
                    source.applyDelta(key, delta);
                }
                source.storageVersion = now;
            } else {
                // Something else changed it as well since we last looked: the difference alone would hide that.
                source.recomputeKeyed();
            }
            return;
        }
        // A foreign storage changed through us: small networks are read again at once, large ones in turns.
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
            StorageAccess.Storage storage = resolve(connector, seen);
            BulkStorage bulk = storage == null ? null : storage.bulk();
            if (bulk != null && keyed(bulk)) {
                addKeyedSource(keyedByStorage, connector, storage, bulk);
                continue;
            }
            Source foreign = new Source(connector, bulk, false);
            sources.add(foreign);
            sourceByConnector.put(connector, foreign);
        }
    }

    /** What stands in front of a connector now; one with keys also when the network may not read it. */
    private static StorageAccess.Storage resolve(ConnectorRef connector, Set<Object> seen) {
        if (!connector.alive()) {
            return null;
        }
        try {
            StorageAccess.Storage readable = connector.readStorage(seen);
            if (readable != null) {
                return readable;
            }
            StorageAccess.Storage plain = connector.storage();
            return plain != null && plain.bulk() != null && keyed(plain.bulk()) ? plain : null;
        } catch (RuntimeException e) {
            StorageFailures.logOnce("connector", e);
        } catch (LinkageError e) {
            StorageFailures.logOnce("connector", e);
        }
        return null;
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
        readAll();
        for (Source source : sources) {
            for (Map.Entry<ItemKey, Long> entry : source.entries.entrySet()) {
                addSnapshotRaw(
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
        }
        snapshotBuilt = true;
    }

    private void readAll() {
        passRunning = false;
        passAgain = false;
        passSeen = null;
        for (int i = 0; i < sources.size(); i++) {
            Source source = sources.get(i);
            source.signature = source.computeSignature();
            if (source.keyed) {
                long now = contentVersion(source.bulk);
                Map<ItemKey, Long> fresh = source.readKeyed();
                if (fresh != null) {
                    source.entries.putAll(fresh);
                    source.storageVersion = now;
                    continue;
                }
                source.refuseKeys();
            }
            source.fullScanInitial();
        }
    }

    /** Another storage with keys than before stands somewhere: everything is read anew, the map stays the same. */
    private void restructure() {
        sources.clear();
        sourceByConnector.clear();
        sourcesBuilt = false;
        ensureSources();
        readAll();
        Map<ItemKey, Long> fresh = new HashMap<ItemKey, Long>();
        for (Source source : sources) {
            for (Map.Entry<ItemKey, Long> entry : source.entries.entrySet()) {
                Long old = fresh.get(entry.getKey());
                fresh.put(
                    entry.getKey(),
                    Long.valueOf(
                        (old == null ? 0L : old.longValue()) + entry.getValue()
                            .longValue()));
            }
        }
        moveSnapshot(new LinkedHashMap<ItemKey, Long>(snapshot), fresh);
    }

    private void refreshBudgeted() {
        if (!snapshotBuilt) {
            buildSnapshot();
            return;
        }
        for (int i = 0; i < sources.size(); i++) {
            Source source = sources.get(i);
            long signature = source.computeSignature();
            if (signature != source.signature) {
                source.signature = signature;
                if (source.keyed) {
                    source.recomputeKeyed();
                } else if (passRunning) {
                    // Let the running pass finish, then do one more; meanwhile nothing gone or filtered out may be
                    // offered from the pass that is still running.
                    passAgain = true;
                    source.connectorChangedDuringPass();
                } else {
                    passAgain = true;
                }
            } else if (source.keyed && contentVersion(source.bulk) != source.storageVersion) {
                source.recomputeKeyed();
            }
        }
        // A running pass is always finished; whatever changed meanwhile is seen by the one after it. A network that
        // fits into one turn is read completely, without looking at the clock: ordinary chests are never behind.
        int slotsLeft = REFRESH_SLOT_BUDGET;
        long deadline = 0L;
        boolean begun = false;
        while (true) {
            if (!passRunning) {
                if (begun && !passAgain) {
                    return;
                }
                if (!startPass()) {
                    return;
                }
                begun = true;
                passAgain = false;
                deadline = 0L;
            }
            if (deadline == 0L) {
                deadline = foreignSlots() <= REFRESH_SLOT_BUDGET ? Long.MAX_VALUE
                    : System.nanoTime() + REFRESH_NANOS_BUDGET;
            }
            while (passIndex < sources.size()) {
                Source source = sources.get(passIndex);
                if (!source.keyed) {
                    slotsLeft -= source.step(slotsLeft, deadline);
                    if (source.cursor < source.slotCount) {
                        return;
                    }
                }
                passIndex++;
            }
            passRunning = false;
            passSeen = null;
        }
    }

    private int foreignSlots() {
        int total = 0;
        for (int i = 0; i < sources.size() && total <= REFRESH_SLOT_BUDGET; i++) {
            Source source = sources.get(i);
            total += source.keyed ? 0 : source.slotCount;
        }
        return total;
    }

    /**
     * Asks every connector again what stands in front of it: a block may have been placed or its chunk loaded again,
     * and what the filter hides is decided per slot while reading. All of them share one set of what was counted, so
     * they have to start together. Returns false when everything was read anew already.
     */
    private boolean startPass() {
        Set<Object> seen = StorageAccess.newSeen();
        passSeen = seen;
        List<Source> found = new ArrayList<Source>();
        List<BulkStorage> bulks = new ArrayList<BulkStorage>();
        for (ConnectorRef connector : storages) {
            if (connector == null) {
                continue;
            }
            StorageAccess.Storage storage = resolve(connector, seen);
            BulkStorage bulk = storage == null ? null : storage.bulk();
            Source source = sourceByConnector.get(connector);
            if (source == null) {
                if (connector.alive()) {
                    restructure();
                    return false;
                }
                continue;
            }
            boolean keyedNow = bulk != null && keyed(bulk) && !source.keysRefused;
            if (keyedNow != source.keyed || keyedNow && identity(bulk) != identity(source.bulk)) {
                restructure();
                return false;
            }
            found.add(source);
            bulks.add(bulk);
        }
        for (int i = 0; i < found.size(); i++) {
            Source source = found.get(i);
            if (source.keyed) {
                source.bulk = bulks.get(i);
            } else {
                source.adopt(bulks.get(i));
            }
        }
        passRunning = true;
        passIndex = 0;
        return true;
    }

    private static Object identity(BulkStorage bulk) {
        try {
            return bulk.getStorageIdentity();
        } catch (RuntimeException e) {
            return bulk;
        } catch (LinkageError e) {
            return bulk;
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
        moveSnapshot(new LinkedHashMap<ItemKey, Long>(source.entries), fresh);
        source.entries.clear();
        source.entries.putAll(fresh);
    }

    private void moveSnapshot(Map<ItemKey, Long> before, Map<ItemKey, Long> fresh) {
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
        /** Raw read state is kept apart from whether the connectors currently offer it. */
        boolean[] slotOffered;
        boolean[] slotShown;
        /** It says it has keys but could not walk them; read by slots from then on. */
        boolean keysRefused;
        int cursor;
        int slotCount;
        Object targetIdentity;

        Source(ConnectorRef connector, BulkStorage bulk, boolean keyed) {
            this.connector = connector;
            this.connectors.add(connector);
            this.bulk = bulk;
            this.keyed = keyed;
            this.targetIdentity = identity(bulk);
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
            slotOffered = null;
            slotShown = null;
            slotCount = 0;
            cursor = 0;
            if (bulk == null) {
                slotStates = new SlotState[0];
                slotOffered = new boolean[0];
                slotShown = new boolean[0];
                return;
            }
            slotCount = countSlots(bulk);
            slotStates = new SlotState[slotCount];
            slotOffered = new boolean[slotCount];
            slotShown = new boolean[slotCount];
        }

        int countSlots(BulkStorage of) {
            if (of == null) {
                return 0;
            }
            try {
                return Math.max(0, of.getSlotCount());
            } catch (RuntimeException e) {
                StorageFailures.logOnce(StorageFailures.typeName(of), e);
                return 0;
            } catch (LinkageError e) {
                StorageFailures.logOnce(StorageFailures.typeName(of), e);
                return 0;
            }
        }

        /** Drops every entry and remembered slot of this source. */
        void clearAll() {
            replaceEntries(this, new LinkedHashMap<ItemKey, Long>());
            if (slotStates != null) {
                for (int slot = 0; slot < slotStates.length; slot++) {
                    slotStates[slot] = null;
                }
                java.util.Arrays.fill(slotOffered, false);
                java.util.Arrays.fill(slotShown, false);
            }
        }

        void resizeSlots(int count) {
            if (slotStates == null) {
                slotStates = new SlotState[count];
                slotOffered = new boolean[count];
                slotShown = new boolean[count];
                slotCount = count;
                cursor = 0;
                return;
            }
            if (count < slotStates.length) {
                SlotState[] shrunk = new SlotState[count];
                boolean[] offered = new boolean[count];
                boolean[] shown = new boolean[count];
                System.arraycopy(slotStates, 0, shrunk, 0, count);
                System.arraycopy(slotOffered, 0, offered, 0, count);
                System.arraycopy(slotShown, 0, shown, 0, count);
                slotStates = shrunk;
                slotOffered = offered;
                slotShown = shown;
            } else if (count > slotStates.length) {
                SlotState[] grown = new SlotState[count];
                boolean[] offered = new boolean[count];
                boolean[] shown = new boolean[count];
                System.arraycopy(slotStates, 0, grown, 0, slotStates.length);
                System.arraycopy(slotOffered, 0, offered, 0, slotOffered.length);
                System.arraycopy(slotShown, 0, shown, 0, slotShown.length);
                slotStates = grown;
                slotOffered = offered;
                slotShown = shown;
            }
            slotCount = count;
            if (cursor > count) {
                cursor = count;
            }
            applyVisibility();
        }

        /** The slots keep what they hold; only what the connectors may show changes. */
        void applyVisibility() {
            Map<ItemKey, Long> fresh = new LinkedHashMap<ItemKey, Long>();
            if (slotStates != null) {
                for (int slot = 0; slot < slotStates.length; slot++) {
                    SlotState state = slotStates[slot];
                    if (state == null) {
                        slotOffered[slot] = false;
                        slotShown[slot] = false;
                        continue;
                    }
                    boolean shownNow = visible(state.key);
                    boolean offered = slotOffered[slot];
                    if (offered) {
                        if (!shownNow) {
                            offered = false;
                        }
                    } else if (shownNow && !slotShown[slot]) {
                        offered = true;
                    }
                    slotOffered[slot] = offered;
                    slotShown[slot] = shownNow;
                    if (offered) {
                        Long old = fresh.get(state.key);
                        fresh.put(state.key, Long.valueOf((old == null ? 0L : old.longValue()) + state.count));
                    }
                }
            }
            replaceEntries(this, fresh);
        }

        /**
         * A connector changed while this source's pass is running. Keep the cursor so the pass finishes, but
         * re-resolve what stands in front of the connector so nothing gone or filtered out is offered meanwhile.
         */
        void connectorChangedDuringPass() {
            if (connector != null && connector.alive() && !connector.reads()) {
                applyVisibility();
                return;
            }
            BulkStorage now = null;
            if (connector != null && connector.alive() && connector.reads()) {
                Set<Object> seen = passSeen == null ? StorageAccess.newSeen() : passSeen;
                StorageAccess.Storage storage = resolve(connector, seen);
                if (storage != null) {
                    BulkStorage found = storage.bulk();
                    if (found != null && !keyed(found)) {
                        now = found;
                    }
                }
            }
            Object nowIdentity = identity(now);
            boolean same = now != null && targetIdentity != null && targetIdentity == nowIdentity;
            bulk = now;
            if (now == null) {
                clearAll();
                return;
            }
            if (!same) {
                clearAll();
                int count = countSlots(now);
                slotStates = new SlotState[count];
                slotOffered = new boolean[count];
                slotShown = new boolean[count];
                slotCount = count;
                if (cursor > count) {
                    cursor = count;
                }
                targetIdentity = nowIdentity;
                return;
            }
            targetIdentity = nowIdentity;
            resizeSlots(countSlots(now));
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
            long now = contentVersion(bulk);
            Map<ItemKey, Long> fresh = readKeyed();
            if (fresh == null) {
                refuseKeys();
                passRunning = false;
                return;
            }
            replaceEntries(this, fresh);
            storageVersion = now;
        }

        void refuseKeys() {
            keyed = false;
            keysRefused = true;
            if (!entries.isEmpty()) {
                replaceEntries(this, new LinkedHashMap<ItemKey, Long>());
            }
            initForeignSlots();
        }

        /**
         * The storage as it is at the start of a pass; slots that are gone, or hidden now, lose what they held.
         * Another storage behind the same connector starts over without carrying stale slots.
         */
        void adopt(BulkStorage now) {
            if (now == null && connector != null && connector.alive() && !connector.reads() && bulk != null) {
                applyVisibility();
                cursor = 0;
                return;
            }
            Object nowIdentity = identity(now);
            boolean same = now != null && targetIdentity != null && targetIdentity == nowIdentity;
            if (!same) {
                clearAll();
                bulk = now;
                targetIdentity = nowIdentity;
                initForeignSlots();
                return;
            }
            bulk = now;
            targetIdentity = nowIdentity;
            resizeSlots(countSlots(now));
            cursor = 0;
        }

        void applyDelta(ItemKey key, long delta) {
            applySourceDelta(this, key, delta);
        }

        SlotRead readSlot(int slot) {
            if (bulk == null || slot < 0 || slot >= slotCount) {
                return null;
            }
            try {
                if (bulk.isCreative(slot)) {
                    return null;
                }
                long count = bulk.getCount(slot);
                if (count > 0L) {
                    ItemStack prototype = bulk.getPrototype(slot);
                    if (prototype == null || prototype.getItem() == null) {
                        return null;
                    }
                    ItemKey key = ItemKey.of(prototype);
                    if (key == null) {
                        return null;
                    }
                    SlotState state = new SlotState(key, count);
                    return new SlotRead(state, visible(key));
                }
                long rawCount = bulk.getRawCount(slot);
                if (rawCount <= 0L) {
                    return null;
                }
                ItemStack rawPrototype = bulk.getRawPrototype(slot);
                if (rawPrototype == null || rawPrototype.getItem() == null) {
                    return null;
                }
                ItemKey rawKey = ItemKey.of(rawPrototype);
                if (rawKey == null) {
                    return null;
                }
                return new SlotRead(new SlotState(rawKey, rawCount), false);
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
                SlotRead read = readSlot(slot);
                SlotState state = read == null ? null : read.state;
                boolean offered = read != null && read.offered;
                slotStates[slot] = state;
                slotOffered[slot] = offered;
                slotShown[slot] = state != null && visible(state.key);
                if (offered) {
                    Long old = entries.get(state.key);
                    entries.put(state.key, Long.valueOf((old == null ? 0L : old.longValue()) + state.count));
                }
            }
        }

        int step(int budget, long deadline) {
            int used = 0;
            while (used < budget && cursor < slotCount) {
                if (used > 0 && (used & 7) == 0 && System.nanoTime() >= deadline) {
                    break;
                }
                SlotRead read = readSlot(cursor);
                SlotState state = read == null ? null : read.state;
                boolean offered = read != null && read.offered;
                SlotState old = slotStates[cursor];
                boolean oldOffered = slotOffered[cursor];
                boolean shown = state != null && visible(state.key);
                if (!sameState(old, state) || oldOffered != offered || slotShown[cursor] != shown) {
                    SlotState before = oldOffered ? old : null;
                    SlotState after = offered ? state : null;
                    slotStates[cursor] = state;
                    slotOffered[cursor] = offered;
                    slotShown[cursor] = shown;
                    if (!sameState(before, after)) {
                        applySlotChange(before, after);
                    }
                }
                used++;
                cursor++;
            }
            return used;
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
