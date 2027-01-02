package io.github.miguelsilvaporto.sccport.storage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * One scanned network: its nodes, its storage connectors (already sorted by store priority) and
 * the unloaded neighbours found on the way. Contents are not cached here; every listing, count,
 * insert and extract goes through the connector to the live container in front of it. Ported from
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), {@code de/scc/calculator/network/NetworkView.java}.
 */
public final class NetworkView implements ItemStore {

    private volatile Set<String> shedGroups = Collections.<String>emptySet();

    public void setShedGroups(Set<String> groups) {
        if (groups == null || groups.isEmpty()) {
            this.shedGroups = Collections.<String>emptySet();
        } else {
            this.shedGroups = Collections.unmodifiableSet(new LinkedHashSet<String>(groups));
        }
    }

    public boolean isShed(String group) {
        Set<String> shed = this.shedGroups;
        return shed != null && !shed.isEmpty() && shed.contains(group);
    }

    public Set<String> shedGroups() {
        return shedGroups;
    }

    /** Where the leading controller writes down who feeds the network and who uses its power. */
    public interface PowerBook {

        void fed(String source, long amount);

        void drew(String group, long amount);
    }

    private volatile PowerBook powerBook;

    public void setPowerBook(PowerBook book) {
        this.powerBook = book;
    }

    /** Power taken out by a group; a negative amount is power it gave back. */
    public void bookDraw(String group, long amount) {
        PowerBook book = powerBook;
        if (book != null && group != null && amount != 0L) {
            book.drew(group, amount);
        }
    }

    public void bookFed(String source, long amount) {
        PowerBook book = powerBook;
        if (book != null && source != null && amount > 0L) {
            book.fed(source, amount);
        }
    }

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
    /**
     * Foreign slots a click may read in one turn to be sure that nothing is left; a pass that
     * fits in this budget is finished inside the click, a larger one goes on in turns.
     */
    public static final int CLICK_REFRESH_SLOT_BUDGET = 4096;
    /** Wall-clock cap for one refresh call, so a slow foreign container cannot stall a tick. */
    private static final long REFRESH_NANOS_BUDGET = 2_000_000L;
    /** Foreign slots read in one tick after a storage announced a change. */
    private static final int NOTICE_SLOT_BUDGET = 2048;
    private static final long NOTICE_NANOS_BUDGET = 4_000_000L;
    /** Foreign slots read in one tick while the network is first discovered. */
    private static final int DISCOVERY_SLOT_BUDGET = 1024;
    private static final long DISCOVERY_NANOS_BUDGET = 1_200_000L;
    /** Foreign slots read per tick while a window, order or other consumer waits. */
    public static final int DEMAND_SLOT_BUDGET = 512;
    private static final long DEMAND_NANOS_BUDGET = 2_000_000L;
    /** Foreign slots read per tick by the cheap background round when nobody waits. */
    static final int IDLE_SLOT_BUDGET = 64;
    private static final long IDLE_NANOS_BUDGET = 2_000_000L;
    /** Quiet time after a background round before the next idle round starts. */
    static final long IDLE_REST_TICKS = 20L;
    /** How long a consumer's freshness request stays alive without being renewed. */
    private static final long DEMAND_HOLD_TICKS = 40L;
    private static final int[] HORIZONTAL_DX = { -1, 1, 0, 0 };
    private static final int[] HORIZONTAL_DZ = { 0, 0, -1, 1 };

    private final StorageWorld world;
    private final List<Site> sites = new ArrayList<Site>();
    private final Set<Site> siteSet = new HashSet<Site>();
    private final List<ConnectorRef> storages = new ArrayList<ConnectorRef>();
    private final List<Asleep> asleep = new ArrayList<Asleep>();
    private final Set<Long> asleepChunks = new HashSet<Long>();
    private boolean truncated;

    private final Map<ItemKey, Long> snapshot = new LinkedHashMap<ItemKey, Long>();
    private final Map<ItemKey, Long> readOnlySnapshot = Collections.unmodifiableMap(snapshot);
    /**
     * Keys of each item in snapshot order, built on the first item lookup and kept current while
     * present. A single-variant item stores its key directly; a list appears only for variants.
     */
    private Map<Item, Object> keysByItem;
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
    private int extractCalls;
    private int refreshCalls;
    private int refreshPasses;
    private long completedPasses;
    private long lastRefreshTurn = Long.MIN_VALUE;
    private boolean hasTicked;
    private boolean sawNotice;
    private long clock;
    private int originX;
    private int originY;
    private int originZ;
    private boolean originSet;
    private final Map<Long, int[]> focuses = new LinkedHashMap<Long, int[]>();
    /** One source for a position, or a list when several connectors reach it. */
    private final Map<Long, Object> targetIndex = new HashMap<Long, Object>();
    /** Only identities reached by more than one source; most storages use no memory here. */
    private final IdentityHashMap<Object, List<Source>> identityIndex = new IdentityHashMap<Object, List<Source>>();
    private final Map<Long, int[]> pendingNoticePositions = new LinkedHashMap<Long, int[]>();
    private final Set<Source> dirtySources = new LinkedHashSet<Source>();
    private final Set<Object> openWindows = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
    private boolean discoveryActive;
    private final List<ConnectorRef> discoveryConnectors = new ArrayList<ConnectorRef>();
    private int discoveryConnectorIndex;
    private Set<Object> discoverySeen;
    private Map<Object, Source> discoveryKeyed;
    private IdentityHashMap<Object, Source> discoveryIdentity;
    private Source discoveryCurrent;
    private long discoveryTotalSlots;
    private long discoveryDoneSlots;
    private boolean scheduledPass;
    private boolean scheduledPassDemand;
    private boolean noticeFlushedThisTick;
    private long fallbackServerTick;
    private long lastDiscoveryTurn = Long.MIN_VALUE;
    private final IdentityHashMap<Object, Long> freshOwners = new IdentityHashMap<Object, Long>();
    private boolean demandWasActive;
    private boolean demandPending;
    private long idleRestUntil = Long.MIN_VALUE;
    private int missingWaits;

    NetworkView(StorageWorld world) {
        this.world = world;
    }

    void setOrigin(int x, int y, int z) {
        originX = x;
        originY = y;
        originZ = z;
        originSet = true;
    }

    /** Marks where a player's window or consumer looks, so nearby storages are read first. */
    public void focus(int x, int y, int z) {
        long key = positionKey(x, y, z);
        if (!focuses.containsKey(Long.valueOf(key))) {
            focuses.put(Long.valueOf(key), new int[] { x, y, z });
            if (discoveryActive && discoveryConnectorIndex < discoveryConnectors.size()) {
                sortRemainingDiscovery();
            }
        }
    }

    private static long positionKey(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
    }

    public boolean isDiscovering() {
        return discoveryActive;
    }

    public long discoveryDoneSlots() {
        return discoveryActive ? discoveryDoneSlots : discoveryTotalSlots;
    }

    public long discoveryTotalSlots() {
        return discoveryTotalSlots;
    }

    /** True when the first read has taken longer than its work estimate allows for. */
    public boolean discoveryOverdue(int waitedTicks) {
        if (!discoveryActive) {
            return false;
        }
        long turns = (discoveryRemainingSlots() + DISCOVERY_SLOT_BUDGET - 1L) / DISCOVERY_SLOT_BUDGET;
        long limit = Math.min(600L, Math.max(20L, turns + 10L));
        return waitedTicks > limit;
    }

    public int discoveryPercent() {
        if (!discoveryActive) {
            return 100;
        }
        if (discoveryTotalSlots <= 0L) {
            return 0;
        }
        long percent = discoveryDoneSlots * 100L / discoveryTotalSlots;
        if (percent < 0L) {
            return 0;
        }
        if (percent > 99L) {
            return 99;
        }
        return (int) percent;
    }

    /** Called by open terminal windows: everything is read in demand rounds while one is open. */
    public void windowOpened(Object owner) {
        if (owner != null && openWindows.add(owner)) {
            boolean wasActive = hasDemand();
            idleRestUntil = Long.MIN_VALUE;
            if (!wasActive) {
                demandPending = true;
            }
        }
    }

    public void windowClosed(Object owner) {
        if (owner != null) {
            openWindows.remove(owner);
        }
    }

    /**
     * Keeps this network on demand while a consumer is waiting for its stock. Consumers renew
     * this every tick or every check; it lapses shortly after the last request so an abandoned
     * consumer cannot keep the network at the expensive cadence.
     */
    public void keepFresh(Object owner) {
        if (owner == null) {
            return;
        }
        boolean wasActive = hasDemand();
        freshOwners.put(owner, Long.valueOf(clock + DEMAND_HOLD_TICKS));
        idleRestUntil = Long.MIN_VALUE;
        if (!wasActive) {
            demandPending = true;
        }
    }

    private boolean hasDemand() {
        if (!openWindows.isEmpty()) {
            return true;
        }
        if (freshOwners.isEmpty()) {
            return false;
        }
        Iterator<Map.Entry<Object, Long>> iterator = freshOwners.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            if (iterator.next()
                .getValue()
                .longValue() <= clock) {
                iterator.remove();
            }
        }
        return !freshOwners.isEmpty();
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

    /** A node in another dimension that a wireless link joins to this network, with its world. */
    public static final class Remote {

        private final StorageWorld world;
        private final Site site;

        Remote(StorageWorld world, Site site) {
            this.world = world;
            this.site = site;
        }

        public StorageWorld world() {
            return world;
        }

        public Site site() {
            return site;
        }
    }

    private final List<Remote> remote = new ArrayList<Remote>();
    /** Far ends of links that could not be read yet, with the number of their dimension. */
    private final List<int[]> remoteWaiting = new ArrayList<int[]>();

    void addRemote(StorageWorld where, Site site) {
        remote.add(new Remote(where, site));
    }

    void addRemoteWaiting(int dimension, int x, int z) {
        remoteWaiting.add(new int[] { dimension, x >> 4, z >> 4 });
    }

    /**
     * Nodes in other dimensions. Their storages are among {@link #storages()} like all others; {@link #sites()} keeps
     * to the own world, whose blocks everybody reads by position.
     */
    public List<Remote> remote() {
        return Collections.unmodifiableList(remote);
    }

    /** True when something in this world, or in one chunk of it, belongs to this network from another dimension. */
    boolean reachesInto(Object worldKey, int dimension, boolean anyChunk, int chunkX, int chunkZ) {
        for (Remote each : remote) {
            if (worldKey.equals(each.site.worldKey())
                && (anyChunk || each.site.x() >> 4 == chunkX && each.site.z() >> 4 == chunkZ)) {
                return true;
            }
        }
        for (int[] end : remoteWaiting) {
            if (end[0] == dimension && (anyChunk || end[1] == chunkX && end[2] == chunkZ)) {
                return true;
            }
        }
        return false;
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
            return storeOrderNow();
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
     * Connectors in the store order of their current priority. The scan sorted them once, but a
     * connector's priority may change between planning and taking or inserting without a new scan.
     */
    private List<ConnectorRef> storeOrderNow() {
        boolean ordered = true;
        boolean anyDead = false;
        int previous = Integer.MAX_VALUE;
        for (int i = 0; i < storages.size(); i++) {
            ConnectorRef connector = storages.get(i);
            if (!connector.alive()) {
                anyDead = true;
                continue;
            }
            int priority = connector.state()
                .priority();
            if (priority > previous) {
                ordered = false;
                break;
            }
            previous = priority;
        }
        if (ordered && !anyDead) {
            return storages;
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
                    .priority(),
                a.state()
                    .priority()));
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
        refillSnapshotForRead();
        return readOnlySnapshot;
    }

    private void refillSnapshotForRead() {
        if (!snapshotBuilt) {
            buildSnapshot();
            return;
        }
        if (discoveryActive) {
            return;
        }
        checkKeyedVersions();
        boolean noticed = false;
        if (!noticeFlushedThisTick && (!dirtySources.isEmpty() || !pendingNoticePositions.isEmpty())) {
            noticed = processDirtySources(CLICK_REFRESH_SLOT_BUDGET, System.nanoTime() + NOTICE_NANOS_BUDGET, true);
        }
        // The old callers (tests, simple tools) ask a list without ticking the network. They
        // keep the bounded turns; once a tick or a real notice arrived, the notification path
        // owns the refresh and a plain list stays read-only.
        if (!hasTicked && !sawNotice && !noticed) {
            refreshBudgeted();
        }
    }

    /**
     * Total stock of one item across all damage and NBT variants, using the per-item index
     * instead of walking the whole stock list.
     */
    public long countItem(Item item) {
        if (item == null) {
            return 0L;
        }
        refillSnapshotForRead();
        ensureItemIndex();
        Object entry = keysByItem.get(item);
        if (entry == null) {
            return 0L;
        }
        if (entry instanceof ItemKey) {
            Long count = snapshot.get(entry);
            return count == null ? 0L : count.longValue();
        }
        List<?> keys = (List<?>) entry;
        long total = 0L;
        for (int i = 0; i < keys.size(); i++) {
            Long count = snapshot.get((ItemKey) keys.get(i));
            if (count != null && count.longValue() > 0L) {
                total += count.longValue();
            }
        }
        return total;
    }

    /**
     * Takes up to {@code amount} of one item, trying each damage and NBT variant in stock order.
     * At most one variant is returned per call, as when extracting one key at a time.
     */
    public ItemStack extractItem(Item item, int amount, boolean simulate) {
        if (item == null || amount <= 0) {
            return null;
        }
        refillSnapshotForRead();
        ensureItemIndex();
        Object entry = keysByItem.get(item);
        if (entry == null) {
            return null;
        }
        if (entry instanceof ItemKey) {
            return extract((ItemKey) entry, amount, simulate);
        }
        List<?> keys = (List<?>) entry;
        if (keys.size() == 1) {
            return extract((ItemKey) keys.get(0), amount, simulate);
        }
        Object[] candidates = keys.toArray();
        for (int i = 0; i < candidates.length; i++) {
            ItemStack got = extract((ItemKey) candidates[i], amount, simulate);
            if (got != null && got.stackSize > 0) {
                return got;
            }
        }
        return null;
    }

    /** A tile beside a connector saved changes. Only mark the source; no storage is read here. */
    public void noticeAt(int x, int y, int z) {
        long key = positionKey(x, y, z);
        if (!sourcesBuilt) {
            pendingNoticePositions.put(Long.valueOf(key), new int[] { x, y, z });
            return;
        }
        absorbNoticeAt(x, y, z, key);
    }

    private void absorbPendingNotices() {
        if (pendingNoticePositions.isEmpty() || !sourcesBuilt) {
            return;
        }
        List<int[]> pending = new ArrayList<int[]>(pendingNoticePositions.values());
        pendingNoticePositions.clear();
        for (int[] position : pending) {
            absorbNoticeAt(position[0], position[1], position[2], positionKey(position[0], position[1], position[2]));
        }
    }

    private void absorbNoticeAt(int x, int y, int z, long key) {
        Set<Source> hit = Collections.newSetFromMap(new IdentityHashMap<Source, Boolean>());
        collectTarget(key, hit);
        try {
            if (world != null && world.isLoaded(x, y, z)) {
                Integer type = world.getChestType(x, y, z);
                if (type != null) {
                    for (int i = 0; i < HORIZONTAL_DX.length; i++) {
                        int nx = x + HORIZONTAL_DX[i];
                        int nz = z + HORIZONTAL_DZ[i];
                        if (!world.isLoaded(nx, y, nz)) {
                            continue;
                        }
                        Integer other = world.getChestType(nx, y, nz);
                        if (type.equals(other)) {
                            collectTarget(positionKey(nx, y, nz), hit);
                        }
                    }
                }
            }
        } catch (RuntimeException e) {
            // A neighbour that cannot be asked yet must not break the notice.
        } catch (LinkageError e) {
            // Same for a half-present optional mod.
        }
        if (hit.isEmpty()) {
            return;
        }
        List<Source> expanded = new ArrayList<Source>(hit);
        for (Source source : expanded) {
            if (source.targetIdentity == null) {
                continue;
            }
            List<Source> peers = identityIndex.get(source.targetIdentity);
            if (peers != null) {
                hit.addAll(peers);
            }
        }
        for (Source source : hit) {
            source.noticeSeq++;
            dirtySources.add(source);
            sawNotice = true;
        }
        noticeFlushedThisTick = false;
    }

    private void collectTarget(long key, Set<Source> hit) {
        Object at = targetIndex.get(Long.valueOf(key));
        if (at instanceof Source) {
            hit.add((Source) at);
        } else if (at instanceof List) {
            @SuppressWarnings("unchecked")
            List<Source> list = (List<Source>) at;
            hit.addAll(list);
        }
    }

    /** Rises with every change applied to the shared stock snapshot. */
    public long version() {
        return version;
    }

    /** True while a pass, a discovery, a demanded refresh or an announced change is still unread. */
    public boolean isRefreshing() {
        return snapshotBuilt && (discoveryActive || passRunning
            || passAgain
            || demandPending
            || !dirtySources.isEmpty()
            || !pendingNoticePositions.isEmpty());
    }

    /** Rises whenever a whole pass over the foreign storages finishes. */
    public long completedRefreshPasses() {
        return completedPasses;
    }

    /** One shared server-tick turn, for worlds that do not expose a clock in tests. */
    void tickServer() {
        long tick = world == null ? -1L : world.worldTick();
        if (tick < 0L) {
            tick = ++fallbackServerTick;
        }
        advanceRefresh(tick);
    }

    /** One bounded refresh turn per game tick, shared by all open windows of this network. */
    public boolean advanceRefresh(long tick) {
        if (lastRefreshTurn == tick) {
            return false;
        }
        lastRefreshTurn = tick;
        hasTicked = true;
        clock = tick;
        noticeFlushedThisTick = false;
        boolean demand = hasDemand();
        if (demand && !demandWasActive) {
            idleRestUntil = Long.MIN_VALUE;
            demandPending = true;
            if (passRunning && scheduledPass && !scheduledPassDemand) {
                restartScheduledPass();
            }
        }
        demandWasActive = demand;
        if (!snapshotBuilt) {
            startIncrementalDiscovery();
        } else if (!sourcesBuilt && !discoveryActive) {
            ensureSources();
        }
        boolean did = false;
        if (!discoveryActive && !noticeFlushedThisTick
            && (!dirtySources.isEmpty() || !pendingNoticePositions.isEmpty())) {
            did |= processDirtySources(NOTICE_SLOT_BUDGET, System.nanoTime() + NOTICE_NANOS_BUDGET, false);
        }
        if (discoveryActive) {
            lastDiscoveryTurn = clock;
            did |= discoveryStep(DISCOVERY_SLOT_BUDGET, System.nanoTime() + DISCOVERY_NANOS_BUDGET);
            return did;
        }
        if (passRunning && !scheduledPass) {
            return advanceOldPass(REFRESH_SLOT_BUDGET, System.nanoTime() + REFRESH_NANOS_BUDGET) || did;
        }
        if (!passRunning) {
            refreshChangedSources();
        }
        if (did) {
            did |= checkKeyedVersions();
        } else {
            did |= backgroundTick();
        }
        return did;
    }

    /**
     * Reads the storages that are still older than the last change. A network whose foreign
     * slots fit in {@link #CLICK_REFRESH_SLOT_BUDGET} finishes the whole missing part in this
     * call; a larger one advances one bounded turn and returns false, so the caller goes on in
     * the next tick. Returns true when no storage is left unread.
     */
    public boolean readMissing() {
        if (!snapshotBuilt) {
            buildSnapshot();
            missingWaits = 0;
            return true;
        }
        refreshCalls++;
        boolean demand = hasDemand();
        if (demand && passRunning && scheduledPass && !scheduledPassDemand) {
            restartScheduledPass();
        }
        boolean did = false;
        if (!discoveryActive && (!dirtySources.isEmpty() || !pendingNoticePositions.isEmpty())) {
            boolean whole = dirtyTotalSlots() <= CLICK_REFRESH_SLOT_BUDGET;
            did |= processDirtySources(
                whole ? Integer.MAX_VALUE : NOTICE_SLOT_BUDGET,
                whole ? Long.MAX_VALUE : System.nanoTime() + NOTICE_NANOS_BUDGET,
                whole);
            if (!dirtySources.isEmpty() || !pendingNoticePositions.isEmpty()) {
                return waitOrFresh();
            }
        }
        if (discoveryActive) {
            boolean whole = discoveryRemainingSlots() <= CLICK_REFRESH_SLOT_BUDGET;
            if (!whole && hasTicked && lastDiscoveryTurn == clock) {
                return waitOrFresh();
            }
            if (!whole) {
                lastDiscoveryTurn = clock;
            }
            did |= discoveryStep(
                whole ? Integer.MAX_VALUE : DISCOVERY_SLOT_BUDGET,
                whole ? Long.MAX_VALUE : System.nanoTime() + DISCOVERY_NANOS_BUDGET);
            if (discoveryActive) {
                return waitOrFresh();
            }
            demandPending = false;
        }
        if (!dirtySources.isEmpty() || !pendingNoticePositions.isEmpty()) {
            boolean whole = dirtyTotalSlots() <= CLICK_REFRESH_SLOT_BUDGET;
            did |= processDirtySources(
                whole ? Integer.MAX_VALUE : NOTICE_SLOT_BUDGET,
                whole ? Long.MAX_VALUE : System.nanoTime() + NOTICE_NANOS_BUDGET,
                whole);
            if (!dirtySources.isEmpty() || !pendingNoticePositions.isEmpty()) {
                return waitOrFresh();
            }
        }
        if (!passRunning && !passAgain && !demand) {
            missingWaits = 0;
            return true;
        }
        if (did && !passRunning) {
            passAgain = false;
            demandPending = false;
            missingWaits = 0;
            return true;
        }
        refreshChangedSources();
        if (!passRunning) {
            if (!passAgain && !demand) {
                missingWaits = 0;
                return true;
            }
            if (!startPass()) {
                passAgain = false;
                demandPending = false;
                missingWaits = 0;
                return true;
            }
            passAgain = false;
        }
        boolean wholePass = foreignSlots(CLICK_REFRESH_SLOT_BUDGET) <= CLICK_REFRESH_SLOT_BUDGET;
        int turnBudget = demand ? DEMAND_SLOT_BUDGET : REFRESH_SLOT_BUDGET;
        int slotsLeft = wholePass ? Integer.MAX_VALUE : turnBudget;
        long deadline = wholePass ? Long.MAX_VALUE : System.nanoTime() + REFRESH_NANOS_BUDGET;
        while (passIndex < sources.size()) {
            Source source = sources.get(passIndex);
            if (!source.keyed) {
                slotsLeft -= source.step(slotsLeft, deadline);
                if (source.cursor < source.slotCount) {
                    return waitOrFresh();
                }
                source.cursor = 0;
                finishScheduledScan(source);
            }
            passIndex++;
        }
        passRunning = false;
        passSeen = null;
        passIndex = 0;
        scheduledPass = false;
        scheduledPassDemand = false;
        passAgain = false;
        completedPasses++;
        demandPending = false;
        missingWaits = 0;
        return true;
    }

    /** Counts one bounded wait turn; after a generous number of unstable turns the read is forced. */
    private boolean waitOrFresh() {
        missingWaits++;
        if (missingWaits < missingTurnLimit()) {
            return false;
        }
        forceMissingNow();
        missingWaits = 0;
        return true;
    }

    private int missingTurnLimit() {
        long slots = discoveryActive ? discoveryRemainingSlots() : foreignSlots(Integer.MAX_VALUE);
        long perTurn = discoveryActive ? DISCOVERY_SLOT_BUDGET : DEMAND_SLOT_BUDGET;
        long turns = (slots + perTurn - 1L) / perTurn;
        long limit = 32L + 2L * turns;
        return (int) Math.min(1000L, Math.max(64L, limit));
    }

    /** The last resort when a network changes or fails faster than a pass can finish. */
    private void forceMissingNow() {
        if (discoveryActive) {
            while (discoveryActive) {
                discoveryStep(Integer.MAX_VALUE, Long.MAX_VALUE);
            }
        }
        if (!sourcesBuilt && !discoveryActive) {
            ensureSources();
        }
        if (!dirtySources.isEmpty() || !pendingNoticePositions.isEmpty()) {
            processDirtySources(Integer.MAX_VALUE, Long.MAX_VALUE, true);
            if (!dirtySources.isEmpty() || !pendingNoticePositions.isEmpty()) {
                acknowledgeAllNotices();
            }
        }
        if (passRunning) {
            while (passIndex < sources.size()) {
                Source source = sources.get(passIndex);
                if (!source.keyed) {
                    source.step(Integer.MAX_VALUE, Long.MAX_VALUE);
                    source.cursor = 0;
                    finishScheduledScan(source);
                }
                passIndex++;
            }
            passRunning = false;
            passSeen = null;
            passIndex = 0;
            scheduledPass = false;
            scheduledPassDemand = false;
            completedPasses++;
        }
        passAgain = false;
        demandPending = false;
    }

    private void restartScheduledPass() {
        passRunning = false;
        passSeen = null;
        passIndex = 0;
        scheduledPass = false;
        scheduledPassDemand = false;
        passAgain = false;
        for (Source source : sources) {
            source.cursor = 0;
            source.scanChanged = false;
        }
    }

    private boolean checkKeyedVersions() {
        boolean did = false;
        for (Source source : sources) {
            if (source.keyed && source.bulk != null) {
                long now = contentVersion(source.bulk);
                if (now != source.storageVersion) {
                    source.recomputeKeyed();
                    did = true;
                }
            }
        }
        return did;
    }

    private long dirtyTotalSlots() {
        long total = 0L;
        for (Source source : dirtySources) {
            total += source.keyed ? 1L : Math.max(0, source.slotCount);
            if (total > CLICK_REFRESH_SLOT_BUDGET) {
                return total;
            }
        }
        if (!pendingNoticePositions.isEmpty()) {
            return CLICK_REFRESH_SLOT_BUDGET + 1L;
        }
        return total;
    }

    private long discoveryRemainingSlots() {
        long left = 0L;
        if (discoveryCurrent != null) {
            left += discoveryCurrent.keyed ? 1L : Math.max(0, discoveryCurrent.slotCount - discoveryCurrent.cursor);
        }
        long unresolved = Math.max(0, discoveryConnectors.size() - discoveryConnectorIndex);
        left += unresolved * 27L;
        return left;
    }

    private void startIncrementalDiscovery() {
        if (snapshotBuilt) {
            return;
        }
        clearSnapshot();
        discoveryConnectors.clear();
        for (ConnectorRef connector : storages) {
            discoveryConnectors.add(connector);
        }
        discoveryConnectors.sort((a, b) -> Long.compare(connectorDistance(a), connectorDistance(b)));
        discoveryConnectorIndex = 0;
        discoverySeen = StorageAccess.newSeen(Math.max(16, storages.size() * 32));
        discoveryKeyed = new HashMap<Object, Source>();
        discoveryIdentity = new IdentityHashMap<Object, Source>();
        discoveryCurrent = null;
        discoveryActive = true;
        snapshotBuilt = true;
        discoveryTotalSlots = discoveryConnectors.size();
        discoveryDoneSlots = 0L;
    }

    private void sortRemainingDiscovery() {
        if (discoveryConnectorIndex >= discoveryConnectors.size()) {
            return;
        }
        List<ConnectorRef> remaining = new ArrayList<ConnectorRef>(
            discoveryConnectors.subList(discoveryConnectorIndex, discoveryConnectors.size()));
        remaining.sort((a, b) -> Long.compare(connectorDistance(a), connectorDistance(b)));
        for (int i = 0; i < remaining.size(); i++) {
            discoveryConnectors.set(discoveryConnectorIndex + i, remaining.get(i));
        }
    }

    private long connectorDistance(ConnectorRef connector) {
        int x = connector == null ? originX : connector.targetX();
        int y = connector == null ? originY : connector.targetY();
        int z = connector == null ? originZ : connector.targetZ();
        if (!focuses.isEmpty()) {
            long best = Long.MAX_VALUE;
            for (int[] focus : focuses.values()) {
                best = Math.min(best, distanceSq(x, y, z, focus[0], focus[1], focus[2]));
            }
            return best;
        }
        if (originSet) {
            return distanceSq(x, y, z, originX, originY, originZ);
        }
        return 0L;
    }

    private static long distanceSq(int x, int y, int z, int ox, int oy, int oz) {
        long dx = (long) x - ox;
        long dy = (long) y - oy;
        long dz = (long) z - oz;
        return dx * dx + dy * dy + dz * dz;
    }

    private boolean discoveryStep(int budget, long deadline) {
        int remaining = budget;
        boolean did = false;
        while (true) {
            if (discoveryCurrent == null) {
                if (discoveryConnectorIndex >= discoveryConnectors.size()) {
                    break;
                }
                if (remaining <= 0 && did) {
                    break;
                }
                if (did && System.nanoTime() >= deadline) {
                    break;
                }
                ConnectorRef connector = discoveryConnectors.get(discoveryConnectorIndex++);
                if (connector == null || !connector.alive()) {
                    discoveryDoneSlots++;
                    did = true;
                    continue;
                }
                StorageAccess.Storage storage = resolve(connector, discoverySeen);
                BulkStorage bulk = storage == null ? null : storage.bulk();
                if (bulk != null && keyed(bulk)) {
                    Object key = storage.key();
                    if (key == null) {
                        key = connector;
                    }
                    Source existing = discoveryKeyed.get(key);
                    if (existing != null) {
                        if (!existing.connectors.contains(connector)) {
                            existing.connectors.add(connector);
                            indexConnector(existing, connector);
                        }
                        sourceByConnector.put(connector, existing);
                        discoveryDoneSlots++;
                        did = true;
                        continue;
                    }
                    Source created = new Source(connector, bulk, true);
                    discoveryKeyed.put(key, created);
                    sources.add(created);
                    sourceByConnector.put(connector, created);
                    indexConnector(created, connector);
                    indexIdentity(created);
                    Map<ItemKey, Long> fresh = created.readKeyed();
                    if (fresh != null) {
                        replaceEntries(created, fresh);
                        created.storageVersion = contentVersion(created.bulk);
                    } else {
                        created.refuseKeys();
                    }
                    if (created.keyed || created.bulk == null || created.slotCount <= 0) {
                        releaseSourceDedup(created);
                        discoveryDoneSlots++;
                        did = true;
                        if (created.keyed) {
                            deadline = System.nanoTime() + DISCOVERY_NANOS_BUDGET;
                        }
                        if (System.nanoTime() >= deadline && remaining <= 0) {
                            break;
                        }
                        continue;
                    }
                    discoveryCurrent = created;
                    continue;
                }
                Source created = new Source(connector, bulk, false);
                sources.add(created);
                sourceByConnector.put(connector, created);
                indexConnector(created, connector);
                indexIdentity(created);
                if (created.slotCount <= 0) {
                    releaseSourceDedup(created);
                    discoveryDoneSlots++;
                    did = true;
                    if (System.nanoTime() >= deadline && remaining <= 0) {
                        break;
                    }
                    continue;
                }
                discoveryCurrent = created;
                continue;
            }
            Source source = discoveryCurrent;
            if (source.keyed) {
                Map<ItemKey, Long> fresh = source.readKeyed();
                if (fresh != null) {
                    replaceEntries(source, fresh);
                    source.storageVersion = contentVersion(source.bulk);
                } else {
                    source.refuseKeys();
                }
                releaseSourceDedup(source);
                discoveryCurrent = null;
                discoveryDoneSlots++;
                did = true;
                deadline = System.nanoTime() + DISCOVERY_NANOS_BUDGET;
                continue;
            }
            if (source.slotCount <= 0) {
                source.cursor = 0;
                releaseSourceDedup(source);
                discoveryCurrent = null;
                discoveryDoneSlots++;
                did = true;
                continue;
            }
            if (remaining <= 0 && did) {
                break;
            }
            int used = source.step(remaining <= 0 ? 1 : remaining, deadline);
            remaining -= used;
            did = did || used > 0;
            if (source.cursor < source.slotCount) {
                break;
            }
            source.cursor = 0;
            releaseSourceDedup(source);
            discoveryCurrent = null;
            discoveryDoneSlots++;
            if (did && System.nanoTime() >= deadline) {
                break;
            }
        }
        if (discoveryConnectorIndex >= discoveryConnectors.size() && discoveryCurrent == null) {
            finishDiscovery();
        }
        return did;
    }

    private void indexConnector(Source source, ConnectorRef connector) {
        if (connector == null) {
            return;
        }
        Long key = Long.valueOf(positionKey(connector.targetX(), connector.targetY(), connector.targetZ()));
        Object existing = targetIndex.get(key);
        if (existing == null) {
            targetIndex.put(key, source);
        } else if (existing instanceof Source) {
            if (existing != source) {
                List<Source> list = new ArrayList<Source>(2);
                list.add((Source) existing);
                list.add(source);
                targetIndex.put(key, list);
            }
        } else {
            @SuppressWarnings("unchecked")
            List<Source> list = (List<Source>) existing;
            if (!list.contains(source)) {
                list.add(source);
            }
        }
    }

    private void indexIdentity(Source source) {
        Object id = source.targetIdentity;
        if (id == null) {
            return;
        }
        Source first = discoveryIdentity.get(id);
        if (first == null) {
            discoveryIdentity.put(id, source);
            return;
        }
        if (first == source) {
            return;
        }
        first.shared = true;
        source.shared = true;
        List<Source> peers = identityIndex.get(id);
        if (peers == null) {
            peers = new ArrayList<Source>(2);
            peers.add(first);
            identityIndex.put(id, peers);
        }
        if (!peers.contains(source)) {
            peers.add(source);
        }
    }

    private static void releaseSourceDedup(Source source) {
        if (source.bulk instanceof InventoryBulkStorage) {
            ((InventoryBulkStorage) source.bulk).releaseCountOnce();
        }
    }

    private void finishDiscovery() {
        discoveryActive = false;
        discoveryDoneSlots = discoveryTotalSlots;
        discoveryCurrent = null;
        discoverySeen = null;
        discoveryKeyed = null;
        discoveryIdentity = null;
        discoveryConnectors.clear();
        sourcesBuilt = true;
        absorbPendingNotices();
        completedPasses++;
        initSchedulesAfterDiscovery();
    }

    private void acknowledgeAllNotices() {
        pendingNoticePositions.clear();
        for (Source source : sources) {
            source.noticeSeq = 0L;
            source.readNoticeSeq = 0L;
        }
        dirtySources.clear();
    }

    private void initSchedulesAfterDiscovery() {
        idleRestUntil = Long.MIN_VALUE;
        demandPending = false;
        passAgain = false;
        for (Source source : sources) {
            source.cursor = 0;
            source.scanChanged = false;
            source.lastReadTick = clock;
        }
    }

    private boolean processDirtySources(int slotBudget, long deadline, boolean finishIfFits) {
        if (!sourcesBuilt) {
            if (pendingNoticePositions.isEmpty()) {
                return false;
            }
            ensureSources();
        }
        absorbPendingNotices();
        if (dirtySources.isEmpty()) {
            return false;
        }
        long dirtySlots = dirtyTotalSlots();
        if (finishIfFits && dirtySlots <= CLICK_REFRESH_SLOT_BUDGET) {
            slotBudget = Integer.MAX_VALUE;
            deadline = Long.MAX_VALUE;
        } else if (slotBudget > NOTICE_SLOT_BUDGET) {
            slotBudget = NOTICE_SLOT_BUDGET;
        }
        if (passRunning && !scheduledPass) {
            passRunning = false;
            passSeen = null;
            passIndex = 0;
            passAgain = false;
        }
        Set<Object> seen = StorageAccess.newSeen();
        int usedBudget = 0;
        boolean did = false;
        boolean identitiesChanged = false;
        for (int index = 0; index < sources.size(); index++) {
            Source source = sources.get(index);
            if (!dirtySources.contains(source)) {
                continue;
            }
            int needed = source.keyed ? 1 : Math.max(0, source.slotCount);
            if (slotBudget != Integer.MAX_VALUE && usedBudget > 0 && needed > slotBudget) {
                break;
            }
            BulkStorage live = null;
            boolean typeChanged = false;
            for (ConnectorRef connector : source.connectors) {
                if (connector == null || !connector.alive()) {
                    continue;
                }
                StorageAccess.Storage storage = resolve(connector, seen);
                if (storage == null) {
                    continue;
                }
                BulkStorage found = storage.bulk();
                if (found == null) {
                    continue;
                }
                boolean keyedNow = keyed(found);
                if (keyedNow != source.keyed) {
                    typeChanged = true;
                }
                if (keyedNow && source.keyed && identity(found) != source.targetIdentity) {
                    typeChanged = true;
                }
                live = found;
                break;
            }
            if (typeChanged) {
                restructure();
                noticeFlushedThisTick = true;
                return true;
            }
            if (source.keyed) {
                long seq = source.noticeSeq;
                if (live == null) {
                    replaceEntries(source, new LinkedHashMap<ItemKey, Long>());
                    source.bulk = null;
                    source.targetIdentity = null;
                    source.storageVersion = 0L;
                    source.readNoticeSeq = seq;
                    source.lastReadTick = clock;
                    if (source.noticeSeq == seq) {
                        dirtySources.remove(source);
                    }
                    did = true;
                    continue;
                }
                source.bulk = live;
                source.targetIdentity = identity(live);
                source.recomputeKeyed();
                source.readNoticeSeq = seq;
                source.lastReadTick = clock;
                if (source.keyed && source.noticeSeq == seq) {
                    dirtySources.remove(source);
                }
                usedBudget += 1;
                if (slotBudget != Integer.MAX_VALUE) {
                    slotBudget -= 1;
                }
                did = true;
            } else {
                long seq = source.noticeSeq;
                Object oldIdentity = source.targetIdentity;
                source.reconcileWith(live);
                identitiesChanged = identitiesChanged || oldIdentity != source.targetIdentity;
                source.readNoticeSeq = seq;
                source.lastReadTick = clock;
                source.scanChanged = false;
                if (source.noticeSeq == seq) {
                    dirtySources.remove(source);
                }
                usedBudget += needed;
                if (slotBudget != Integer.MAX_VALUE) {
                    slotBudget -= needed;
                }
                did = true;
            }
        }
        if (identitiesChanged) {
            rebuildIndexes();
        }
        if (did) {
            noticeFlushedThisTick = true;
        }
        return did;
    }

    private boolean backgroundTick() {
        boolean did = checkKeyedVersions();
        boolean demand = hasDemand();
        int budget = demand ? DEMAND_SLOT_BUDGET : IDLE_SLOT_BUDGET;
        long nanos = demand ? DEMAND_NANOS_BUDGET : IDLE_NANOS_BUDGET;
        if (passRunning && scheduledPass) {
            did |= stepScheduledPass(budget, System.nanoTime() + nanos);
            return did;
        }
        if (passRunning) {
            return did;
        }
        if (clock < idleRestUntil) {
            return did;
        }
        if (!startPass()) {
            return true;
        }
        scheduledPass = true;
        scheduledPassDemand = demand;
        passAgain = false;
        did |= stepScheduledPass(budget, System.nanoTime() + nanos);
        return did;
    }

    private boolean advanceOldPass(int slotBudget, long deadline) {
        if (!passRunning) {
            return false;
        }
        int slotsLeft = slotBudget;
        while (passIndex < sources.size()) {
            Source source = sources.get(passIndex);
            if (!source.keyed) {
                slotsLeft -= source.step(slotsLeft, deadline);
                if (source.cursor < source.slotCount) {
                    return true;
                }
            }
            passIndex++;
            if (slotsLeft <= 0 || System.nanoTime() >= deadline) {
                return true;
            }
        }
        passRunning = false;
        passSeen = null;
        passIndex = 0;
        passAgain = false;
        completedPasses++;
        return true;
    }

    private boolean stepScheduledPass(int slotBudget, long deadline) {
        if (!passRunning) {
            return false;
        }
        int slotsLeft = slotBudget;
        boolean did = false;
        while (passIndex < sources.size()) {
            if (slotsLeft <= 0 && did) {
                break;
            }
            if (did && System.nanoTime() >= deadline) {
                break;
            }
            Source source = sources.get(passIndex);
            if (source.keyed) {
                passIndex++;
                continue;
            }
            if (source.cursor == 0) {
                source.scanChanged = false;
            }
            int used = source.step(slotsLeft, deadline);
            slotsLeft -= used;
            did = did || used > 0;
            if (source.cursor < source.slotCount) {
                return did;
            }
            source.cursor = 0;
            finishScheduledScan(source);
            passIndex++;
        }
        if (passIndex >= sources.size()) {
            passRunning = false;
            passSeen = null;
            passIndex = 0;
            scheduledPass = false;
            scheduledPassDemand = false;
            passAgain = false;
            completedPasses++;
            demandPending = false;
            if (hasDemand() && !sources.isEmpty()) {
                if (startPass()) {
                    scheduledPass = true;
                    scheduledPassDemand = true;
                }
            } else {
                idleRestUntil = clock + IDLE_REST_TICKS;
            }
        }
        return did;
    }

    private void finishScheduledScan(Source source) {
        source.scanChanged = false;
        source.lastReadTick = clock;
    }

    /** Alias for {@link #version()} used by callers that name the stock a snapshot. */
    public long stockVersion() {
        return version;
    }

    /** A storage that holds something of what was looked for. */
    public static final class Place {

        public final ConnectorRef storage;
        public final long count;

        Place(ConnectorRef storage, long count) {
            this.storage = storage;
            this.count = count;
        }
    }

    /** Where these items lie, the fullest storage first. Every storage is read once. */
    public List<Place> locate(Set<ItemKey> wanted) {
        List<Place> places = new ArrayList<Place>();
        if (wanted == null || wanted.isEmpty()) {
            return places;
        }
        Set<Object> seen = StorageAccess.newSeen();
        for (ConnectorRef connector : storages) {
            Map<ItemKey, Long> here = new HashMap<ItemKey, Long>();
            connector.collect(here, seen);
            long total = 0L;
            for (Map.Entry<ItemKey, Long> entry : here.entrySet()) {
                if (wanted.contains(entry.getKey())) {
                    total += Math.max(
                        0L,
                        entry.getValue()
                            .longValue());
                }
            }
            if (total > 0L) {
                places.add(new Place(connector, total));
            }
        }
        Collections.sort(places, new java.util.Comparator<Place>() {

            @Override
            public int compare(Place first, Place second) {
                return Long.compare(second.count, first.count);
            }
        });
        return places;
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
        if (discoveryActive) {
            Long value = snapshot.get(key);
            return value == null ? 0L : value.longValue();
        }
        checkKeyedVersions();
        boolean noticed = false;
        if (!noticeFlushedThisTick && (!dirtySources.isEmpty() || !pendingNoticePositions.isEmpty())) {
            noticed = processDirtySources(CLICK_REFRESH_SLOT_BUDGET, System.nanoTime() + NOTICE_NANOS_BUDGET, true);
        }
        if (!hasTicked && !sawNotice && !noticed) {
            refreshBudgeted();
        }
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
        List<ConnectorRef> base = storeOrderNow();
        if (stack == null) {
            return base;
        }
        boolean anyPreferred = false;
        boolean[] preferred = new boolean[base.size()];
        for (int i = 0; i < base.size(); i++) {
            ConnectorRef connector = base.get(i);
            if (connector.alive() && connector.state()
                .filter()
                .mayPrefer() && connector.prefers(stack)) {
                anyPreferred = true;
                preferred[i] = true;
            }
        }
        if (!anyPreferred) {
            return base;
        }
        List<ConnectorRef> order = new ArrayList<ConnectorRef>(base.size());
        int i = 0;
        while (i < base.size()) {
            int priority = base.get(i)
                .state()
                .priority();
            int end = i + 1;
            while (end < base.size() && base.get(end)
                .state()
                .priority() == priority) {
                end++;
            }
            for (int j = i; j < end; j++) {
                if (preferred[j] && base.get(j)
                    .alive()) {
                    order.add(base.get(j));
                }
            }
            for (int j = i; j < end; j++) {
                if ((!preferred[j] || !base.get(j)
                    .alive()) && base.get(j)
                        .alive()) {
                    order.add(base.get(j));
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
        flushNoticesForOperation();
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
            Source source = snapshotBuilt ? sourceByConnector.get(connector) : null;
            boolean fast = !simulate && source != null
                && !source.keyed
                && !source.shared
                && source.slotCount > 0
                && source.bulk != null;
            int before = remaining.stackSize;
            if (fast) {
                List<StorageLogic.SlotChange> changes = new ArrayList<StorageLogic.SlotChange>(2);
                remaining = connector.insertTracked(remaining, false, changes);
                int after = remaining == null ? 0 : remaining.stackSize;
                int accepted = before - after;
                if (accepted > 0) {
                    if (parts != null) {
                        parts.add(new InsertPart(connector, accepted));
                    }
                    updateAfterInsert(source, connector, changes, key);
                }
                continue;
            }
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
        flushNoticesForOperation();
        extractCalls++;
        int remaining = amount;
        int taken = 0;
        List<Mutation> slowMutations = simulate ? null : new ArrayList<Mutation>(2);
        for (ConnectorRef connector : takeOrder()) {
            if (remaining <= 0) {
                break;
            }
            if (!connector.alive()) {
                continue;
            }
            Source source = snapshotBuilt ? sourceByConnector.get(connector) : null;
            boolean indexed = source != null && !source.keyed
                && !source.shared
                && source.slotCount > 0
                && source.bulk != null;
            if (!indexed) {
                ItemStack got = connector.extract(key, remaining, simulate);
                if (got != null && got.stackSize > 0) {
                    taken += got.stackSize;
                    remaining -= got.stackSize;
                    if (slowMutations != null) {
                        slowMutations.add(new Mutation(connector, got.stackSize));
                    }
                }
                continue;
            }
            if (!connector.reads() || connector.hidden(key)) {
                continue;
            }
            StorageAccess.Storage live = connector.storage();
            if (live == null || live.bulk() == null) {
                continue;
            }
            BulkStorage bulk = live.bulk();
            if (keyed(bulk)) {
                ItemStack got = connector.extract(key, remaining, simulate);
                if (got != null && got.stackSize > 0) {
                    taken += got.stackSize;
                    remaining -= got.stackSize;
                    if (slowMutations != null) {
                        slowMutations.add(new Mutation(connector, got.stackSize));
                    }
                }
                continue;
            }
            Object liveIdentity = identity(bulk);
            if (source.targetIdentity != liveIdentity) {
                if (simulate) {
                    ItemStack got = connector.extract(key, remaining, simulate);
                    if (got != null && got.stackSize > 0) {
                        taken += got.stackSize;
                        remaining -= got.stackSize;
                    }
                    continue;
                }
                source.reconcileWith(bulk);
            }
            source.syncVisibility();
            int[] slots = source.slotsFor(key);
            if (slots == null || slots.length == 0) {
                continue;
            }
            for (int attempt = 0; attempt < 2 && remaining > 0; attempt++) {
                long expected = 0L;
                for (int i = 0; i < slots.length; i++) {
                    int slot = slots[i];
                    SlotState state = source.slotStates != null && slot >= 0 && slot < source.slotStates.length
                        ? source.slotStates[slot]
                        : null;
                    if (state != null) {
                        expected += state.count;
                    }
                }
                int before = remaining;
                StorageLogic.SlotExtraction result = StorageLogic
                    .extractKnownSlots(bulk, slots, key, remaining, simulate);
                if (result.taken > 0) {
                    taken += (int) result.taken;
                    remaining -= (int) result.taken;
                }
                if (simulate) {
                    break;
                }
                boolean reconciled = reconcileAfterExtract(source, bulk, slots, result, key);
                if (!reconciled && remaining > 0 && result.taken < Math.min((long) before, expected)) {
                    source.reconcileWith(bulk);
                    reconciled = true;
                }
                if (!reconciled || remaining <= 0) {
                    break;
                }
                slots = source.slotsFor(key);
                if (slots == null || slots.length == 0) {
                    break;
                }
            }
        }
        if (taken <= 0) {
            return null;
        }
        if (slowMutations != null) {
            for (Mutation mutation : slowMutations) {
                recordMutation(mutation.connector, key, -mutation.amount);
            }
        }
        ItemStack result = key.toStack(taken);
        return result;
    }

    /**
     * Corrects the shared stock after an insert into one foreign chest. The live slot must hold
     * what the insert promised; when it does not, that one chest is read again.
     */
    private void updateAfterInsert(Source source, ConnectorRef connector, List<StorageLogic.SlotChange> changes,
        ItemKey key) {
        StorageAccess.Storage live = connector.storage();
        BulkStorage bulk = live == null ? null : live.bulk();
        boolean ok = bulk != null && identity(bulk) == source.targetIdentity && !keyed(bulk);
        if (!ok) {
            refreshBudgeted();
            return;
        }
        if (changes.isEmpty()) {
            source.reconcileWith(bulk);
            return;
        }
        for (int i = 0; i < changes.size(); i++) {
            StorageLogic.SlotChange change = changes.get(i);
            int slot = change.slot;
            if (!change.insert || slot < 0 || slot >= source.slotStates.length) {
                ok = false;
                break;
            }
            SlotState old = source.slotStates[slot];
            SlotState expected;
            if (old == null) {
                expected = new SlotState(key, change.amount);
            } else if (old.key.equals(key)) {
                expected = new SlotState(key, old.count + change.amount);
            } else {
                ok = false;
                break;
            }
            SlotRead now = source.readSlot(bulk, slot);
            if (!source.sameState(expected, now == null ? null : now.state)) {
                ok = false;
                break;
            }
        }
        if (ok) {
            for (int i = 0; i < changes.size(); i++) {
                StorageLogic.SlotChange change = changes.get(i);
                int slot = change.slot;
                SlotRead now = source.readSlot(bulk, slot);
                source.updateSlot(slot, now);
            }
            return;
        }
        source.reconcileWith(bulk);
    }

    /**
     * Corrects the shared stock after extracting from known slots. A slot that no longer held what
     * the stock remembered makes that one chest read again; everything else is applied as a delta.
     * Returns true when the source was read again and its slot index is fresh.
     */
    private boolean reconcileAfterExtract(Source source, BulkStorage bulk, int[] slots,
        StorageLogic.SlotExtraction result, ItemKey key) {
        boolean mismatch = result.storageFailed;
        boolean[] changed = new boolean[slots.length];
        for (int i = 0; i < result.changes.size(); i++) {
            StorageLogic.SlotChange change = result.changes.get(i);
            int position = indexOf(slots, change.slot);
            if (position < 0 || change.insert) {
                mismatch = true;
                continue;
            }
            changed[position] = true;
            SlotState old = change.slot < source.slotStates.length ? source.slotStates[change.slot] : null;
            if (old == null || !old.key.equals(key) || change.amount < 0L || change.amount > old.count) {
                mismatch = true;
                continue;
            }
            long left = old.count - change.amount;
            SlotRead read = source.readSlot(bulk, change.slot);
            SlotState now = read == null ? null : read.state;
            boolean same = left == 0L ? now == null : now != null && now.key.equals(key) && now.count == left;
            if (!same) {
                mismatch = true;
            }
        }
        for (int i = 0; i < result.attempted && i < slots.length; i++) {
            if (!changed[i]) {
                mismatch = true;
                break;
            }
        }
        if (mismatch) {
            source.reconcileWith(bulk);
            return true;
        }
        for (int i = 0; i < result.changes.size(); i++) {
            StorageLogic.SlotChange change = result.changes.get(i);
            SlotRead now = source.readSlot(bulk, change.slot);
            source.updateSlot(change.slot, now);
        }
        return false;
    }

    /** A click, take or put uses the latest announced changes before it decides. */
    private void flushNoticesForOperation() {
        if (!snapshotBuilt || discoveryActive || dirtySources.isEmpty() && pendingNoticePositions.isEmpty()) {
            return;
        }
        processDirtySources(CLICK_REFRESH_SLOT_BUDGET, System.nanoTime() + NOTICE_NANOS_BUDGET, true);
    }

    private static int indexOf(int[] slots, int slot) {
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] == slot) {
                return i;
            }
        }
        return -1;
    }

    public ItemStack extract(ItemStack prototype, int amount, boolean simulate) {
        return extract(ItemKey.of(prototype), amount, simulate);
    }

    /**
     * Takes up to {@code amount}. A short take while a refresh is still running finishes the
     * missing part when it fits in one turn and tries the rest once more.
     */
    public ItemStack extractFresh(ItemKey key, int amount, boolean simulate) {
        if (key == null || amount <= 0) {
            return null;
        }
        ItemStack taken = extract(key, amount, simulate);
        int got = taken == null ? 0 : taken.stackSize;
        if (got >= amount || !isRefreshing()) {
            return taken;
        }
        if (!readMissing()) {
            return taken;
        }
        if (simulate || got <= 0) {
            // A trial took nothing yet: asking for the rest would count the same items twice.
            return extract(key, amount, simulate);
        }
        ItemStack more = extract(key, amount - got, simulate);
        if (more == null || more.stackSize <= 0) {
            return taken;
        }
        ItemStack combined = taken.copy();
        combined.stackSize = got + more.stackSize;
        return combined;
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
        if (discoveryActive) {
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
        Set<Object> seen = StorageAccess.newSeen(Math.max(16, storages.size() * 32));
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
        updateSharedSources();
        rebuildIndexes();
        absorbPendingNotices();
    }

    private void rebuildIndexes() {
        targetIndex.clear();
        identityIndex.clear();
        if (!sourcesBuilt) {
            return;
        }
        IdentityHashMap<Object, Source> firstByIdentity = new IdentityHashMap<Object, Source>();
        for (Source source : sources) {
            for (ConnectorRef connector : source.connectors) {
                if (connector == null) {
                    continue;
                }
                Long key = Long.valueOf(positionKey(connector.targetX(), connector.targetY(), connector.targetZ()));
                Object existing = targetIndex.get(key);
                if (existing == null) {
                    targetIndex.put(key, source);
                } else if (existing instanceof Source) {
                    if (existing != source) {
                        List<Source> list = new ArrayList<Source>(2);
                        list.add((Source) existing);
                        list.add(source);
                        targetIndex.put(key, list);
                    }
                } else {
                    @SuppressWarnings("unchecked")
                    List<Source> list = (List<Source>) existing;
                    if (!list.contains(source)) {
                        list.add(source);
                    }
                }
            }
            Object id = source.targetIdentity;
            if (id != null) {
                Source first = firstByIdentity.get(id);
                if (first == null) {
                    firstByIdentity.put(id, source);
                } else {
                    List<Source> peers = identityIndex.get(id);
                    if (peers == null) {
                        peers = new ArrayList<Source>(2);
                        peers.add(first);
                        identityIndex.put(id, peers);
                    }
                    if (!peers.contains(source)) {
                        peers.add(source);
                    }
                }
            }
        }
    }

    /** A storage reached by two connectors must not be corrected through one connector alone. */
    private void updateSharedSources() {
        IdentityHashMap<Object, Integer> counts = new IdentityHashMap<Object, Integer>();
        for (Source source : sources) {
            Object id = source.targetIdentity;
            if (id == null) {
                continue;
            }
            Integer old = counts.get(id);
            counts.put(id, Integer.valueOf(old == null ? 1 : old.intValue() + 1));
        }
        for (Source source : sources) {
            Object id = source.targetIdentity;
            Integer count = id == null ? null : counts.get(id);
            source.shared = count != null && count.intValue() > 1;
        }
        tellWhatIsReadDirectly(counts.keySet());
    }

    /** An ME network may reach one of our own storages through a storage bus; that counts once. */
    private void tellWhatIsReadDirectly(Set<Object> identities) {
        Set<Object> others = null;
        for (Source source : sources) {
            if (!source.keyed || source.bulk == null || !StorageAdapters.isMeNetwork(source.bulk)) {
                continue;
            }
            if (others == null) {
                others = java.util.Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
                others.addAll(identities);
            }
            StorageAdapters.readDirectly(source.bulk, others);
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
        acknowledgeAllNotices();
        clearSnapshot();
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
        discoveryActive = false;
        discoveryTotalSlots = 0L;
        discoveryDoneSlots = 0L;
        for (Source source : sources) {
            discoveryTotalSlots += source.keyed ? 1L : Math.max(0, source.slotCount);
        }
        discoveryDoneSlots = discoveryTotalSlots;
        initSchedulesAfterDiscovery();
    }

    private void readAll() {
        passRunning = false;
        passAgain = false;
        passSeen = null;
        passIndex = 0;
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
        targetIndex.clear();
        identityIndex.clear();
        dirtySources.clear();
        pendingNoticePositions.clear();
        scheduledPass = false;
        scheduledPassDemand = false;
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
        rebuildIndexes();
        // A notice that arrived while the new view was read stays pending for the next turn.
    }

    private void refreshChangedSources() {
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
    }

    private void refreshBudgeted() {
        refreshCalls++;
        if (!snapshotBuilt) {
            buildSnapshot();
            return;
        }
        refreshChangedSources();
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
                deadline = foreignSlots(REFRESH_SLOT_BUDGET) <= REFRESH_SLOT_BUDGET ? Long.MAX_VALUE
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
            if (!passAgain) {
                completedPasses++;
            }
        }
    }

    private int foreignSlots(int limit) {
        int total = 0;
        for (int i = 0; i < sources.size() && total <= limit; i++) {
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
        scheduledPass = false;
        int expected = Math.max(16, foreignSlots(Integer.MAX_VALUE) + sources.size() * 2);
        Set<Object> seen = StorageAccess.newSeen(expected);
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
        updateSharedSources();
        rebuildIndexes();
        passRunning = true;
        passIndex = 0;
        refreshPasses++;
        return true;
    }

    /** Visible for tests: calls to {@link #extract(ItemKey, int, boolean)}. */
    int extractCalls() {
        return extractCalls;
    }

    /** Visible for tests: calls to the budgeted refresh, including its first snapshot build. */
    int refreshCalls() {
        return refreshCalls;
    }

    /** Visible for tests: foreign-storage passes started by the budgeted refresh. */
    int refreshPasses() {
        return refreshPasses;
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
            if (old == null) {
                indexKey(key);
            }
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
                unindexKey(key);
                version++;
            }
        } else if (old == null || old.longValue() != next) {
            snapshot.put(key, Long.valueOf(next));
            if (old == null) {
                indexKey(key);
            }
            version++;
        }
    }

    private void clearSnapshot() {
        snapshot.clear();
        keysByItem = null;
    }

    private void ensureItemIndex() {
        if (keysByItem != null) {
            return;
        }
        keysByItem = new HashMap<Item, Object>();
        for (ItemKey key : snapshot.keySet()) {
            addKeyToIndex(key);
        }
    }

    private void indexKey(ItemKey key) {
        if (keysByItem == null) {
            return;
        }
        addKeyToIndex(key);
    }

    private void addKeyToIndex(ItemKey key) {
        Item item = key.getItem();
        if (item == null) {
            return;
        }
        Object existing = keysByItem.get(item);
        if (existing == null) {
            keysByItem.put(item, key);
            return;
        }
        if (existing instanceof ItemKey) {
            List<ItemKey> keys = new ArrayList<ItemKey>(2);
            keys.add((ItemKey) existing);
            keys.add(key);
            keysByItem.put(item, keys);
            return;
        }
        addToList(existing, key);
    }

    @SuppressWarnings("unchecked")
    private void addToList(Object existing, ItemKey key) {
        ((List<ItemKey>) existing).add(key);
    }

    private void unindexKey(ItemKey key) {
        if (keysByItem == null) {
            return;
        }
        Item item = key.getItem();
        if (item == null) {
            return;
        }
        Object existing = keysByItem.get(item);
        if (existing == null) {
            return;
        }
        if (existing instanceof ItemKey) {
            if (existing.equals(key)) {
                keysByItem.remove(item);
            }
            return;
        }
        removeFromList(existing, key, item);
    }

    @SuppressWarnings("unchecked")
    private void removeFromList(Object existing, ItemKey key, Item item) {
        List<ItemKey> keys = (List<ItemKey>) existing;
        keys.remove(key);
        if (keys.isEmpty()) {
            keysByItem.remove(item);
        } else if (keys.size() == 1) {
            keysByItem.put(item, keys.get(0));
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
        long visibilitySignature;
        long storageVersion;
        final Map<ItemKey, Long> entries = new LinkedHashMap<ItemKey, Long>();
        SlotState[] slotStates;
        /** Raw read state is kept apart from whether the connectors currently offer it. */
        boolean[] slotOffered;
        boolean[] slotShown;
        private Map<ItemKey, int[]> slotsByKey;
        private boolean slotsIndexDirty = true;
        /** It says it has keys but could not walk them; read by slots from then on. */
        boolean keysRefused;
        int cursor;
        int slotCount;
        Object targetIdentity;
        /** Its storage is also reached through another connector. */
        boolean shared;
        long noticeSeq;
        long readNoticeSeq;
        long lastReadTick;
        boolean scanChanged;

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
            this.visibilitySignature = this.signature;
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
            markSlotsChanged();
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

        private void markSlotsChanged() {
            slotsIndexDirty = true;
            slotsByKey = null;
        }

        /** The slots holding this kind, remembered so taking never walks empty slots again. */
        int[] slotsFor(ItemKey key) {
            if (key == null) {
                return null;
            }
            if (slotsIndexDirty || slotsByKey == null) {
                rebuildSlotsByKey();
            }
            return slotsByKey.get(key);
        }

        private void rebuildSlotsByKey() {
            Map<ItemKey, List<Integer>> byKey = new LinkedHashMap<ItemKey, List<Integer>>();
            if (slotStates != null) {
                for (int slot = 0; slot < slotStates.length; slot++) {
                    SlotState state = slotStates[slot];
                    if (state == null || state.count <= 0L || slotOffered == null || !slotOffered[slot]) {
                        continue;
                    }
                    List<Integer> list = byKey.get(state.key);
                    if (list == null) {
                        list = new ArrayList<Integer>(2);
                        byKey.put(state.key, list);
                    }
                    list.add(Integer.valueOf(slot));
                }
            }
            Map<ItemKey, int[]> built = new HashMap<ItemKey, int[]>();
            for (Map.Entry<ItemKey, List<Integer>> entry : byKey.entrySet()) {
                List<Integer> list = entry.getValue();
                int[] slots = new int[list.size()];
                for (int i = 0; i < slots.length; i++) {
                    slots[i] = list.get(i)
                        .intValue();
                }
                built.put(entry.getKey(), slots);
            }
            slotsByKey = built;
            slotsIndexDirty = false;
        }

        /** Corrects one remembered slot after an operation of our own. */
        void updateSlot(int slot, SlotRead read) {
            if (slotStates == null || slot < 0 || slot >= slotStates.length) {
                return;
            }
            SlotState old = slotStates[slot];
            boolean oldOffered = slotOffered != null && slot < slotOffered.length && slotOffered[slot];
            boolean oldShown = slotShown != null && slot < slotShown.length && slotShown[slot];
            SlotState state = read == null ? null : read.state;
            boolean offered = read != null && read.offered;
            boolean shown = state != null && visible(state.key);
            if (sameState(old, state) && oldOffered == offered && oldShown == shown) {
                return;
            }
            SlotState before = oldOffered ? old : null;
            SlotState after = offered ? state : null;
            slotStates[slot] = state;
            slotOffered[slot] = offered;
            slotShown[slot] = shown;
            if (!sameState(before, after)) {
                applySlotChange(before, after);
            }
        }

        /** Reads one chest again after something did not match what the stock remembered. */
        void reconcileWith(BulkStorage live) {
            if (live == null) {
                clearAll();
                slotCount = 0;
                slotStates = new SlotState[0];
                slotOffered = new boolean[0];
                slotShown = new boolean[0];
                cursor = 0;
                bulk = null;
                targetIdentity = null;
                markSlotsChanged();
                return;
            }
            int count = countSlots(live);
            SlotState[] freshStates = new SlotState[count];
            boolean[] freshOffered = new boolean[count];
            boolean[] freshShown = new boolean[count];
            Map<ItemKey, Long> fresh = new LinkedHashMap<ItemKey, Long>();
            for (int slot = 0; slot < count; slot++) {
                SlotRead read = readSlot(live, slot, count);
                SlotState state = read == null ? null : read.state;
                boolean offered = read != null && read.offered;
                freshStates[slot] = state;
                freshOffered[slot] = offered;
                freshShown[slot] = state != null && visible(state.key);
                if (offered) {
                    Long old = fresh.get(state.key);
                    fresh.put(state.key, Long.valueOf((old == null ? 0L : old.longValue()) + state.count));
                }
            }
            slotStates = freshStates;
            slotOffered = freshOffered;
            slotShown = freshShown;
            slotCount = count;
            cursor = 0;
            bulk = live;
            targetIdentity = identity(live);
            signature = computeSignature();
            visibilitySignature = signature;
            markSlotsChanged();
            replaceEntries(this, fresh);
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
            markSlotsChanged();
        }

        void resizeSlots(int count) {
            markSlotsChanged();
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
            markSlotsChanged();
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
            visibilitySignature = computeSignature();
        }

        /** Applies visibility changes made between operations without rereading any slot contents. */
        void syncVisibility() {
            long now = computeSignature();
            if (now != visibilitySignature) {
                applyVisibility();
            }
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
                NetworkView.this.updateSharedSources();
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
                markSlotsChanged();
                NetworkView.this.updateSharedSources();
                return;
            }
            targetIdentity = nowIdentity;
            resizeSlots(countSlots(now));
            NetworkView.this.updateSharedSources();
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
            return readSlot(bulk, slot, slotCount);
        }

        SlotRead readSlot(BulkStorage of, int slot) {
            return readSlot(of, slot, countSlots(of));
        }

        SlotRead readSlot(BulkStorage of, int slot, int count) {
            if (of == null || slot < 0 || slot >= count) {
                return null;
            }
            try {
                if (of.isCreative(slot)) {
                    return null;
                }
                if (of instanceof InventoryBulkStorage) {
                    InventoryBulkStorage.SnapshotRead read = ((InventoryBulkStorage) of).readForSnapshot(slot);
                    ItemStack stack = read.raw;
                    if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
                        return null;
                    }
                    ItemKey key = ItemKey.of(stack);
                    if (key == null) {
                        return null;
                    }
                    return new SlotRead(new SlotState(key, stack.stackSize), read.offered && visible(key));
                }
                long countInSlot = of.getCount(slot);
                if (countInSlot > 0L) {
                    ItemStack prototype = of.getPrototype(slot);
                    if (prototype == null || prototype.getItem() == null) {
                        return null;
                    }
                    ItemKey key = ItemKey.of(prototype);
                    if (key == null) {
                        return null;
                    }
                    SlotState state = new SlotState(key, countInSlot);
                    return new SlotRead(state, visible(key));
                }
                long rawCount = of.getRawCount(slot);
                if (rawCount <= 0L) {
                    return null;
                }
                ItemStack rawPrototype = of.getRawPrototype(slot);
                if (rawPrototype == null || rawPrototype.getItem() == null) {
                    return null;
                }
                ItemKey rawKey = ItemKey.of(rawPrototype);
                if (rawKey == null) {
                    return null;
                }
                return new SlotRead(new SlotState(rawKey, rawCount), false);
            } catch (RuntimeException e) {
                StorageFailures.logOnce(StorageFailures.typeName(of), e);
                return null;
            } catch (LinkageError e) {
                StorageFailures.logOnce(StorageFailures.typeName(of), e);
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
            visibilitySignature = computeSignature();
            markSlotsChanged();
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
            markSlotsChanged();
            scanChanged = true;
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
