/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Distributor pure engine (user report #193, rules 8-11): batteries feed the network
 * and stay out of the loop, machines with their own buffer are consumers and never batteries,
 * linked/forced blocks are always fed steadily (top up any room, not only after reaching 0),
 * player choices per block and type are respected and a reason is published for every entry.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;
import io.github.miguelsilvaporto.sccport.controller.EnergyPolicy;

/** Pure wireless energy distribution engine working on {@link DistributorEndpoint} lists. */
public final class DistributorEngine {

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

    private static final class Entry {

        final DistributorEndpoint endpoint;
        final DistributorClassifier.Kind kind;
        final boolean source;
        final boolean feed;
        final String reason;
        long delivered;

        Entry(DistributorEndpoint endpoint, DistributorClassifier.Kind kind, boolean source, boolean feed,
            String reason) {
            this.endpoint = endpoint;
            this.kind = kind;
            this.source = source;
            this.feed = feed;
            this.reason = reason;
        }
    }

    private final EnergyPolicy policy;
    private int cursor;
    private List<View> views = Collections.emptyList();
    private long lastDelivered;
    private long lastDrawn;

    public DistributorEngine(EnergyPolicy policy) {
        this.policy = policy == null ? new EnergyPolicy() : policy;
    }

    public EnergyPolicy policy() {
        return policy;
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

    /** Runs one distribution step with at most {@code budget} FE taken from source batteries. */
    public long tick(List<DistributorEndpoint> endpoints, long budget) {
        List<DistributorEndpoint> list = endpoints == null ? Collections.<DistributorEndpoint>emptyList() : endpoints;
        List<Entry> entries = new ArrayList<Entry>(list.size());
        List<Entry> sources = new ArrayList<Entry>();
        List<Entry> feeds = new ArrayList<Entry>();
        List<Entry> linkedFeeds = new ArrayList<Entry>();
        long maxBudget = Math.max(0L, budget);

        for (DistributorEndpoint endpoint : list) {
            if (endpoint == null) {
                continue;
            }
            DistributorClassifier.Kind kind = DistributorClassifier.classify(endpoint, policy);
            EnergyPolicy.FeedMode mode = policy.feedMode(endpoint.blockKey, endpoint.typeKey);
            boolean forcedFeed = kind != DistributorClassifier.Kind.NEVER
                && kind != DistributorClassifier.Kind.IGNORED
                && endpoint.info.canReceive
                && (endpoint.linked || mode == EnergyPolicy.FeedMode.ALWAYS);
            boolean source = false;
            boolean feed = false;
            if (kind == DistributorClassifier.Kind.NEVER || kind == DistributorClassifier.Kind.IGNORED) {
                // ignored blocks are never touched
            } else if (kind == DistributorClassifier.Kind.BATTERY) {
                if (forcedFeed) {
                    // Rule 10: a linked (or always-feed) block is fed whatever we think it is;
                    // it is then not used as a source so it is not in a drain/feed loop.
                    feed = true;
                } else {
                    source = endpoint.info.canExtract;
                }
            } else {
                // A machine with its own buffer is a consumer, never a battery (rule 8).
                if (endpoint.info.canReceive) {
                    if (mode == EnergyPolicy.FeedMode.NEVER) {
                        feed = false;
                    } else if (mode == EnergyPolicy.FeedMode.ALWAYS) {
                        feed = true;
                    } else {
                        feed = true; // DECIDE: our rules say machines are fed, batteries are not
                    }
                }
            }
            Entry entry = new Entry(
                endpoint,
                kind,
                source,
                feed,
                DistributorClassifier.reason(endpoint, policy, source, feed));
            entries.add(entry);
            if (source) {
                sources.add(entry);
            }
            if (feed) {
                if (endpoint.linked) {
                    linkedFeeds.add(entry);
                } else {
                    feeds.add(entry);
                }
            }
        }

        for (Entry source : sources) {
            if (source.endpoint.endpoint instanceof TickAwareEndpoint) {
                ((TickAwareEndpoint) source.endpoint.endpoint).beginTick();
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

        long remaining = maxBudget;
        long deliveredTotal = 0L;
        long spentTotal = 0L;
        for (Entry entry : ordered) {
            if (remaining <= 0L) {
                break;
            }
            EnergyEndpoint target = entry.endpoint.endpoint;
            long capacity = safeCapacity(target);
            long stored = safeStored(target);
            if (capacity <= 0L) {
                continue;
            }
            long room = Math.max(0L, capacity - stored);
            if (room <= 0L) {
                continue;
            }
            long want = Math.min(remaining, room);
            long simulated = safeInsert(target, want, true);
            long offer = Math.min(want, Math.max(0L, simulated));
            if (offer <= 0L) {
                continue;
            }
            long drawn = drawFromSources(sources, offer);
            if (drawn <= 0L) {
                break;
            }
            long accepted = safeInsert(target, drawn, false);
            if (accepted < 0L) {
                accepted = 0L;
            }
            if (accepted > drawn) {
                accepted = drawn;
            }
            long back = drawn - accepted;
            long returned = back > 0L ? returnToSources(sources, back) : 0L;
            long lost = Math.max(0L, back - returned);
            long spent = accepted + lost;
            entry.delivered += accepted;
            deliveredTotal += accepted;
            spentTotal += spent;
            remaining -= spent;
        }

        List<View> built = new ArrayList<View>(entries.size());
        for (Entry entry : entries) {
            EnergyEndpoint ep = entry.endpoint.endpoint;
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
                    safeStored(ep),
                    safeCapacity(ep)));
        }
        views = Collections.unmodifiableList(built);
        lastDelivered = deliveredTotal;
        lastDrawn = spentTotal;
        return deliveredTotal;
    }

    private static long drawFromSources(List<Entry> sources, long amount) {
        long remaining = amount;
        long drawn = 0L;
        for (Entry source : sources) {
            if (remaining <= 0L) {
                break;
            }
            EnergyEndpoint endpoint = source.endpoint.endpoint;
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
            drawn += got;
            remaining -= got;
        }
        return drawn;
    }

    private static long returnToSources(List<Entry> sources, long amount) {
        long remaining = amount;
        long returned = 0L;
        for (Entry source : sources) {
            if (remaining <= 0L) {
                break;
            }
            EnergyEndpoint endpoint = source.endpoint.endpoint;
            long room = Math.max(0L, safeCapacity(endpoint) - safeStored(endpoint));
            long want = Math.min(remaining, room);
            if (want <= 0L) {
                continue;
            }
            long accepted = safeInsert(endpoint, want, false);
            if (accepted <= 0L) {
                continue;
            }
            if (accepted > want) {
                accepted = want;
            }
            returned += accepted;
            remaining -= accepted;
        }
        return returned;
    }

    private static long safeStored(EnergyEndpoint endpoint) {
        try {
            return Math.max(0L, endpoint.stored());
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    private static long safeCapacity(EnergyEndpoint endpoint) {
        try {
            return Math.max(0L, endpoint.capacity());
        } catch (Throwable ignored) {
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
            return 0L;
        }
    }
}
