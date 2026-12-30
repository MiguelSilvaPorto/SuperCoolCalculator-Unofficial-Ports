/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Distributor pure engine: batteries feed the network and stay out of the loop,
 * machines with their own buffer are consumers and never batteries, the kind never depends on
 * the fill level, linked blocks are always fed steadily, player choices per block/type/mod are
 * respected, loss is billed with rounding so no power is created and full targets are skipped
 * for a few ticks so 500 machines stay cheap.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;
import io.github.miguelsilvaporto.sccport.controller.EnergyPolicy;

/** Pure wireless energy distribution engine working on {@link DistributorEndpoint} lists. */
public final class DistributorEngine {

    /** Most ticks a full/refusing target is left alone before it is asked again (0.35 s max). */
    public static final int MAX_SKIP_TICKS = 7;
    /** Below this many targets every target is checked each tick; above it full ones are spread out. */
    public static final int SPREAD_THRESHOLD = 16;

    public static final class View {

        private final String blockKey;
        private final String typeKey;
        private final DistributorClassifier.Kind kind;
        private final boolean source;
        private final boolean feed;
        private final boolean linked;
        private final String reason;
        private final long delivered;
        private final long stored;
        private final long capacity;

        private View(String blockKey, String typeKey, DistributorClassifier.Kind kind, boolean source, boolean feed,
            boolean linked, String reason, long delivered, long stored, long capacity) {
            this.blockKey = blockKey;
            this.typeKey = typeKey;
            this.kind = kind;
            this.source = source;
            this.feed = feed;
            this.linked = linked;
            this.reason = reason == null ? "" : reason;
            this.delivered = delivered;
            this.stored = stored;
            this.capacity = capacity;
        }

        public String blockKey() {
            return blockKey;
        }

        public String typeKey() {
            return typeKey;
        }

        public DistributorClassifier.Kind kind() {
            return kind;
        }

        public boolean source() {
            return source;
        }

        public boolean feed() {
            return feed;
        }

        public boolean linked() {
            return linked;
        }

        public String reason() {
            return reason;
        }

        public long delivered() {
            return delivered;
        }

        public long stored() {
            return stored;
        }

        public long capacity() {
            return capacity;
        }
    }

    private static final class KindCache {

        long revision = Long.MIN_VALUE;
        int infoHash;
        DistributorClassifier.Kind kind;
    }

    private static final class RoleState {

        long revision = Long.MIN_VALUE;
        int infoHash;
        boolean linked;
        boolean includeBatteries;
        boolean networkSource;
        boolean source;
        boolean feed;
        String reason = "";
    }

    private static final class TargetState {

        long skipUntil;
        int fullStreak;
        long stored;
        long capacity;
        boolean known;
        long seenTick;
    }

    private static final class Entry {

        final DistributorEndpoint endpoint;
        final DistributorClassifier.Kind kind;
        boolean source;
        boolean feed;
        String reason;
        long delivered;
        long stored;
        long capacity;
        boolean knownStorage;

        Entry(DistributorEndpoint endpoint, DistributorClassifier.Kind kind) {
            this.endpoint = endpoint;
            this.kind = kind;
        }
    }

    private final EnergyPolicy policy;
    private boolean includeBatteries;
    private int cursor;
    private long tickCounter;
    private List<View> views = Collections.emptyList();
    private long lastDelivered;
    private long lastDrawn;
    private final Map<String, KindCache> kinds = new HashMap<String, KindCache>();
    private final Map<String, RoleState> roles = new HashMap<String, RoleState>();
    private final Map<String, TargetState> states = new HashMap<String, TargetState>();

    public DistributorEngine(EnergyPolicy policy) {
        this.policy = policy == null ? new EnergyPolicy() : policy;
    }

    public EnergyPolicy policy() {
        return policy;
    }

    public boolean includeBatteries() {
        return includeBatteries;
    }

    /** Include batteries: feed blocks that give power back out instead of treating them as sources. */
    public void setIncludeBatteries(boolean value) {
        if (value != includeBatteries) {
            includeBatteries = value;
            roles.clear();
        }
    }

    public List<View> views() {
        return views;
    }

    public long lastDelivered() {
        return lastDelivered;
    }

    public long lastDrawn() {
        return lastDrawn;
    }

    /** Ticks this engine has run; lets tests check what was skipped. */
    public long tickCount() {
        return tickCounter;
    }

    /** Loss -> network cost: ceil(amount * 100 / (100 - loss)). */
    public static long withLoss(long amount, int loss) {
        if (amount <= 0L) {
            return 0L;
        }
        int percent = Math.max(0, Math.min(90, loss));
        if (percent == 0) {
            return amount;
        }
        long keep = 100L - percent;
        if (amount > Long.MAX_VALUE / 100L - 100L) {
            return Long.MAX_VALUE / 100L;
        }
        return (amount * 100L + keep - 1L) / keep;
    }

    /** Network cost -> what reaches the target: floor(amount * (100 - loss) / 100). */
    public static long afterLoss(long amount, int loss) {
        if (amount <= 0L) {
            return 0L;
        }
        int percent = Math.max(0, Math.min(90, loss));
        if (percent == 0) {
            return amount;
        }
        long keep = 100L - percent;
        if (amount > Long.MAX_VALUE / 100L) {
            return Long.MAX_VALUE;
        }
        return amount * keep / 100L;
    }

    /** Runs one distribution step with at most {@code budget} FE taken from source batteries. */
    public long tick(List<DistributorEndpoint> endpoints, long budget) {
        tickCounter++;
        List<DistributorEndpoint> list = endpoints == null ? Collections.<DistributorEndpoint>emptyList() : endpoints;
        List<Entry> entries = new ArrayList<Entry>(list.size());
        List<Entry> sources = new ArrayList<Entry>();
        List<Entry> feeds = new ArrayList<Entry>();
        List<Entry> linkedFeeds = new ArrayList<Entry>();
        long maxBudget = Math.max(0L, budget);
        long revision = policy.revision();

        boolean hasNetworkSource = false;
        for (DistributorEndpoint endpoint : list) {
            if (endpoint != null && endpoint.networkSource) {
                hasNetworkSource = true;
                break;
            }
        }

        IdentityHashMap<EnergyEndpoint, Boolean> begun = new IdentityHashMap<EnergyEndpoint, Boolean>();
        for (DistributorEndpoint endpoint : list) {
            if (endpoint == null) {
                continue;
            }
            if (begun.put(endpoint.endpoint, Boolean.TRUE) == null && endpoint.endpoint instanceof TickAwareEndpoint) {
                try {
                    ((TickAwareEndpoint) endpoint.endpoint).beginTick();
                } catch (Throwable ignored) {
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                        "Distributor operation failed",
                        ignored);
                    // A broken optional hook must not stop the distributor.
                }
            }
            DistributorClassifier.Kind kind = classify(endpoint, revision);
            Entry entry = new Entry(endpoint, kind);
            boolean canReceive = endpoint.info.canReceive;
            boolean canExtract = endpoint.info.canExtract;
            boolean linked = endpoint.linked;
            EnergyPolicy.FeedMode mode = policy.feedMode(endpoint.ruleBlockKey, endpoint.typeKey);
            if (kind == DistributorClassifier.Kind.NEVER || kind == DistributorClassifier.Kind.IGNORED) {
                entry.source = false;
                entry.feed = false;
            } else if (endpoint.networkSource) {
                // The synthetic network endpoint is the power the distributor draws from the SCC
                // network: it is always a source and never a target, whatever its facts say.
                entry.source = canExtract;
                entry.feed = false;
            } else if (kind == DistributorClassifier.Kind.BATTERY) {
                if (linked) {
                    // Rule 10: a linked block is always a consumer, whatever it exposes, and is
                    // therefore never a source at the same time (no loop).
                    entry.feed = canReceive;
                    entry.source = false;
                } else if (includeBatteries) {
                    // Decided after the pass: if no other source exists, one battery stays source.
                    entry.feed = canReceive;
                    entry.source = false;
                } else {
                    entry.source = canExtract;
                    entry.feed = false;
                }
            } else { // MACHINE
                if (linked) {
                    entry.feed = canReceive;
                    entry.source = false;
                } else {
                    entry.feed = canReceive && mode != EnergyPolicy.FeedMode.NEVER;
                    entry.source = false;
                }
            }
            entries.add(entry);
        }

        if (includeBatteries && !hasNetworkSource) {
            Entry keeper = null;
            for (Entry entry : entries) {
                if (entry.kind == DistributorClassifier.Kind.BATTERY && entry.feed
                    && !entry.endpoint.linked
                    && entry.endpoint.info.canExtract) {
                    keeper = entry;
                    break;
                }
            }
            if (keeper != null) {
                keeper.feed = false;
                keeper.source = true;
            }
        }

        for (Entry entry : entries) {
            entry.reason = reason(entry, revision);
            if (entry.source) {
                sources.add(entry);
            }
            if (entry.feed) {
                if (entry.endpoint.linked) {
                    linkedFeeds.add(entry);
                } else {
                    feeds.add(entry);
                }
            }
        }

        List<Entry> ordered = new ArrayList<Entry>(linkedFeeds.size() + feeds.size());
        ordered.addAll(linkedFeeds);
        if (!feeds.isEmpty()) {
            int start = Math.floorMod(cursor, feeds.size());
            for (int i = 0; i < feeds.size(); i++) {
                ordered.add(feeds.get((start + i) % feeds.size()));
            }
            cursor = (cursor + 1) % feeds.size();
        }

        boolean spread = ordered.size() >= SPREAD_THRESHOLD;
        long remaining = maxBudget;
        long deliveredTotal = 0L;
        long spentTotal = 0L;
        long[] drawnPerSource = new long[sources.size()];
        for (Entry entry : ordered) {
            if (remaining <= 0L) {
                break;
            }
            DistributorEndpoint endpoint = entry.endpoint;
            EnergyEndpoint target = endpoint.endpoint;
            TargetState state = state(endpoint.blockKey);
            if (spread && !endpoint.linked && state.skipUntil >= tickCounter) {
                entry.stored = state.stored;
                entry.capacity = state.capacity;
                entry.knownStorage = state.known;
                continue;
            }
            long capacity = safeCapacity(target);
            long stored = safeStored(target);
            state.capacity = capacity;
            state.stored = stored;
            state.known = true;
            entry.capacity = capacity;
            entry.stored = stored;
            entry.knownStorage = true;
            if (capacity <= 0L || stored >= capacity) {
                state.stored = capacity;
                if (spread && !endpoint.linked) {
                    retire(state, endpoint.blockKey);
                }
                continue;
            }
            long room = Math.max(0L, capacity - stored);
            long offerLimit = afterLoss(remaining, endpoint.loss);
            long want = Math.min(room, offerLimit);
            if (want <= 0L) {
                continue;
            }
            long simulated = safeInsert(target, want, true);
            if (simulated > want) {
                simulated = want;
            }
            if (simulated <= 0L) {
                if (spread && !endpoint.linked) {
                    retire(state, endpoint.blockKey);
                }
                continue;
            }
            long plannedCost = withLoss(simulated, endpoint.loss);
            if (plannedCost <= 0L || plannedCost > remaining) {
                long reduced = afterLoss(remaining, endpoint.loss);
                simulated = Math.min(simulated, reduced);
                if (simulated <= 0L) {
                    continue;
                }
                plannedCost = withLoss(simulated, endpoint.loss);
                if (plannedCost > remaining) {
                    continue;
                }
            }
            long drawn = drawFromSources(sources, plannedCost, drawnPerSource);
            if (drawn <= 0L) {
                break;
            }
            long targetOffer = Math.min(simulated, afterLoss(drawn, endpoint.loss));
            if (targetOffer <= 0L) {
                returnToSources(sources, drawnPerSource);
                continue;
            }
            long accepted = safeInsert(target, targetOffer, false);
            if (accepted > targetOffer) {
                accepted = targetOffer;
            }
            if (accepted <= 0L) {
                returnToSources(sources, drawnPerSource);
                if (spread && !endpoint.linked) {
                    retire(state, endpoint.blockKey);
                }
                continue;
            }
            long cost = Math.min(drawn, withLoss(accepted, endpoint.loss));
            long extra = drawn - cost;
            if (extra > 0L) {
                returnExcess(sources, drawnPerSource, cost);
            }
            entry.delivered += accepted;
            deliveredTotal += accepted;
            spentTotal += cost;
            remaining -= cost;
            state.stored = Math.min(capacity, stored + accepted);
            state.fullStreak = 0;
            state.known = true;
            state.capacity = capacity;
        }

        // Refresh display numbers for sources and entries that were only skipped.
        for (Entry entry : entries) {
            if (entry.feed) {
                TargetState state = states.get(entry.endpoint.blockKey);
                if (state != null && state.known) {
                    entry.stored = state.stored;
                    entry.capacity = state.capacity;
                    entry.knownStorage = true;
                }
            }
            if (!entry.knownStorage) {
                entry.stored = safeStored(entry.endpoint.endpoint);
                entry.capacity = safeCapacity(entry.endpoint.endpoint);
                entry.knownStorage = true;
            }
        }

        List<View> built = new ArrayList<View>(entries.size());
        for (Entry entry : entries) {
            built.add(
                new View(
                    entry.endpoint.blockKey,
                    entry.endpoint.typeKey,
                    entry.kind,
                    entry.source,
                    entry.feed,
                    entry.endpoint.linked,
                    entry.reason,
                    entry.delivered,
                    entry.stored,
                    entry.capacity));
        }
        views = Collections.unmodifiableList(built);
        long now = tickCounter;
        Iterator<Map.Entry<String, TargetState>> iterator = states.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, TargetState> each = iterator.next();
            if (each.getValue().seenTick != now) {
                iterator.remove();
            }
        }
        lastDelivered = deliveredTotal;
        lastDrawn = spentTotal;
        return deliveredTotal;
    }

    private DistributorClassifier.Kind classify(DistributorEndpoint endpoint, long revision) {
        KindCache cache = kinds.get(endpoint.blockKey);
        int infoHash = System.identityHashCode(endpoint.info);
        if (cache != null && cache.revision == revision && cache.infoHash == infoHash) {
            return cache.kind;
        }
        KindCache fresh = new KindCache();
        fresh.revision = revision;
        fresh.infoHash = infoHash;
        fresh.kind = DistributorClassifier.classify(endpoint, policy);
        kinds.put(endpoint.blockKey, fresh);
        return fresh.kind;
    }

    private String reason(Entry entry, long revision) {
        DistributorEndpoint endpoint = entry.endpoint;
        RoleState state = roles.get(endpoint.blockKey);
        int infoHash = System.identityHashCode(endpoint.info);
        if (state == null || state.revision != revision
            || state.infoHash != infoHash
            || state.linked != endpoint.linked
            || state.includeBatteries != includeBatteries
            || state.networkSource != endpoint.networkSource
            || state.source != entry.source
            || state.feed != entry.feed) {
            state = new RoleState();
            state.revision = revision;
            state.infoHash = infoHash;
            state.linked = endpoint.linked;
            state.includeBatteries = includeBatteries;
            state.networkSource = endpoint.networkSource;
            state.source = entry.source;
            state.feed = entry.feed;
            state.reason = DistributorClassifier.reason(endpoint, policy, entry.source, entry.feed);
            roles.put(endpoint.blockKey, state);
        }
        return state.reason;
    }

    private TargetState state(String key) {
        TargetState state = states.get(key);
        if (state == null) {
            state = new TargetState();
            states.put(key, state);
        }
        state.seenTick = tickCounter;
        return state;
    }

    private static void retire(TargetState state, String key) {
        if (state.fullStreak == 0) {
            // First full check: spread the targets over the skip window by their key hash so
            // the rechecks stay evenly divided across ticks instead of lining up in piles.
            int wave = Math.floorMod(key.hashCode(), MAX_SKIP_TICKS);
            state.skipUntil = state.seenTick + 1 + wave;
        } else {
            // Subsequent full checks all wait the full window; the initial stagger keeps the
            // waves apart (500 full targets cost at most ~150 endpoint calls per tick).
            state.skipUntil = state.seenTick + MAX_SKIP_TICKS;
        }
        state.fullStreak = Math.min(4, state.fullStreak + 1);
    }

    private long drawFromSources(List<Entry> sources, long amount, long[] drawnPerSource) {
        long remaining = amount;
        long drawn = 0L;
        for (int i = 0; i < sources.size(); i++) {
            drawnPerSource[i] = 0L;
            if (remaining <= 0L) {
                continue;
            }
            EnergyEndpoint endpoint = sources.get(i).endpoint.endpoint;
            long have = safeStored(endpoint);
            long want = Math.min(remaining, have);
            if (want <= 0L) {
                continue;
            }
            long got = safeExtract(endpoint, want, false);
            if (got <= 0L) {
                continue;
            }
            if (got > want) {
                got = want;
            }
            drawnPerSource[i] = got;
            drawn += got;
            remaining -= got;
        }
        return drawn;
    }

    private long returnToSources(List<Entry> sources, long[] drawnPerSource) {
        return returnExcess(sources, drawnPerSource, 0L);
    }

    /** Returns the part of what was drawn that was not spent; sources never gain more than they lost. */
    private long returnExcess(List<Entry> sources, long[] drawnPerSource, long spent) {
        long totalDrawn = 0L;
        for (long each : drawnPerSource) {
            totalDrawn += each;
        }
        long remaining = Math.max(0L, totalDrawn - spent);
        long returned = 0L;
        for (int i = sources.size() - 1; i >= 0 && remaining > 0L; i--) {
            long available = Math.min(remaining, drawnPerSource[i]);
            if (available <= 0L) {
                continue;
            }
            long accepted = safeInsert(sources.get(i).endpoint.endpoint, available, false);
            if (accepted > available) {
                accepted = available;
            }
            if (accepted > 0L) {
                drawnPerSource[i] -= accepted;
                remaining -= accepted;
                returned += accepted;
            }
        }
        return returned;
    }

    private static long safeStored(EnergyEndpoint endpoint) {
        try {
            return Math.max(0L, endpoint.stored());
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                "Distributor operation failed",
                ignored);
            return 0L;
        }
    }

    private static long safeCapacity(EnergyEndpoint endpoint) {
        try {
            return Math.max(0L, endpoint.capacity());
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                "Distributor operation failed",
                ignored);
            return 0L;
        }
    }

    private static long safeInsert(EnergyEndpoint endpoint, long amount, boolean simulate) {
        if (amount <= 0L) {
            return 0L;
        }
        try {
            return endpoint.insert(amount, simulate);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                "Distributor operation failed",
                ignored);
            return 0L;
        }
    }

    private static long safeExtract(EnergyEndpoint endpoint, long amount, boolean simulate) {
        if (amount <= 0L) {
            return 0L;
        }
        try {
            return endpoint.extract(amount, simulate);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                "Distributor operation failed",
                ignored);
            return 0L;
        }
    }
}
