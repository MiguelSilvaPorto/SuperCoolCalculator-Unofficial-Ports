/*
 * Part of Super Cool Calculator (Unofficial Port).
 * A small ring of what happened on a network, kept without building any text until somebody
 * (a fault or the report) asks for it.
 */
package io.github.miguelsilvaporto.sccport.diagnostics;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Last events of every network in memory; no event is recorded per moved item. */
public final class SccStory {

    /** Something worth remembering after a fault. */
    public enum Kind {

        NETWORK_BUILT("network built"),
        NETWORK_CHANGED("network changed"),
        NETWORK_SPLIT("network split"),
        CONTROLLER_ON("controller on"),
        CONTROLLER_OFF("controller off"),
        ENERGY_OUT("energy ran out"),
        ORDER_PLACED("order placed"),
        ORDER_PLANNED("order planned"),
        STEP_STARTED("step started"),
        STEP_FINISHED("step finished"),
        ORDER_FINISHED("order finished"),
        ORDER_CANCELLED("order cancelled"),
        ORDER_STUCK("order stuck"),
        MACHINE_LOST("machine lost"),
        VAULT_LOADED("vault file loaded"),
        VAULT_WRITTEN("vault file written"),
        FILTER_CHANGED("filter changed"),
        CHUNK_UNLOADED("chunk unloaded"),
        WRENCH_DISMANTLED("wrench dismantled");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /** One event as it is kept in the ring; {@link #describe()} builds its text on demand. */
    public static final class Event {

        private final long tick;
        private final long millis;
        private final Kind kind;
        private final Object[] args;

        Event(long tick, long millis, Kind kind, Object[] args) {
            this.tick = tick;
            this.millis = millis;
            this.kind = kind;
            this.args = args;
        }

        public long tick() {
            return tick;
        }

        public long millis() {
            return millis;
        }

        public Kind kind() {
            return kind;
        }

        public Object[] args() {
            return args.clone();
        }

        public String describe() {
            StringBuilder text = new StringBuilder();
            text.append('[')
                .append(SccLog.formatTime(millis))
                .append(" tick=")
                .append(tick)
                .append("] ")
                .append(kind.label);
            for (Object arg : args) {
                text.append(' ');
                if (arg == null) {
                    text.append('-');
                } else if (arg instanceof Object[]) {
                    Object[] list = (Object[]) arg;
                    for (int i = 0; i < list.length; i++) {
                        if (i > 0) {
                            text.append(',');
                        }
                        text.append(String.valueOf(list[i]));
                    }
                } else {
                    text.append(String.valueOf(arg));
                }
            }
            return text.toString();
        }
    }

    public static final int RING_SIZE = 200;
    private static final int MAX_KEYED_NETWORKS = 4096;

    private static final class Ring {

        final ArrayDeque<Event> events = new ArrayDeque<Event>(64);

        void add(Event event) {
            events.addLast(event);
            while (events.size() > RING_SIZE) {
                events.removeFirst();
            }
        }
    }

    private static final Map<Object, Ring> RINGS = new WeakHashMap<Object, Ring>();
    private static final Map<String, Ring> KEYED = new LinkedHashMap<String, Ring>(16, 0.75f, true) {

        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Ring> eldest) {
            return size() > MAX_KEYED_NETWORKS;
        }
    };

    private SccStory() {}

    /** Records an event at a block position on the network there, if one is cached, else by position. */
    public static void recordAt(net.minecraft.world.World world, int x, int y, int z, Kind kind, Object... args) {
        if (world == null) {
            return;
        }
        Object key = null;
        try {
            if (!world.isRemote) {
                net.minecraft.world.World current = world;
                io.github.miguelsilvaporto.sccport.storage.NetworkView view = io.github.miguelsilvaporto.sccport.storage.NetworkCache
                    .peek(current, x, y, z);
                if (view != null) {
                    key = view;
                }
            }
        } catch (Throwable ignored) {
            // fall through to the position key
        }
        if (key == null) {
            int dimension;
            try {
                dimension = world.provider == null ? 0 : world.provider.dimensionId;
            } catch (Throwable ignored) {
                dimension = 0;
            }
            key = dimension + ":" + x + "," + y + "," + z;
        }
        record(key, kind, args);
    }

    public static void record(Object network, Kind kind, Object... args) {
        if (network == null || kind == null) {
            return;
        }
        Ring ring = ringFor(network, true);
        if (ring == null) {
            return;
        }
        Object[] kept = args == null || args.length == 0 ? new Object[0] : args.clone();
        Event event = new Event(SccLog.currentTick(), SccLog.now(), kind, kept);
        synchronized (RINGS) {
            ring.add(event);
        }
    }

    private static Object stableKey(Object network) {
        if (network instanceof io.github.miguelsilvaporto.sccport.storage.NetworkView) {
            io.github.miguelsilvaporto.sccport.storage.NetworkView view = (io.github.miguelsilvaporto.sccport.storage.NetworkView) network;
            io.github.miguelsilvaporto.sccport.storage.NetworkView.Site first = null;
            for (io.github.miguelsilvaporto.sccport.storage.NetworkView.Site site : view.sites()) {
                if (first == null || site.x() < first.x()
                    || site.x() == first.x()
                        && (site.y() < first.y() || site.y() == first.y() && site.z() < first.z())) {
                    first = site;
                }
            }
            if (first != null) {
                String dimension = "";
                if (first.worldKey() instanceof net.minecraft.world.World) {
                    net.minecraft.world.World world = (net.minecraft.world.World) first.worldKey();
                    dimension = world.provider == null ? "0" : String.valueOf(world.provider.dimensionId);
                }
                return dimension + ":" + first.x() + "," + first.y() + "," + first.z();
            }
        }
        return network;
    }

    private static Ring ringFor(Object network, boolean create) {
        Object keyed = stableKey(network);
        synchronized (RINGS) {
            if (keyed instanceof CharSequence) {
                String key = keyed.toString();
                Ring ring = KEYED.get(key);
                if (ring == null && create) {
                    ring = new Ring();
                    KEYED.put(key, ring);
                }
                return ring;
            }
            Ring ring = RINGS.get(keyed);
            if (ring == null && create) {
                ring = new Ring();
                RINGS.put(keyed, ring);
            }
            return ring;
        }
    }

    /** Events of one network, oldest first. Empty when nothing was recorded. */
    public static List<Event> events(Object network) {
        Ring ring = ringFor(network, false);
        if (ring == null) {
            return Collections.emptyList();
        }
        synchronized (RINGS) {
            return Collections.unmodifiableList(new ArrayList<Event>(ring.events));
        }
    }

    /** The story of a network as readable lines, oldest first; empty when nothing is known. */
    public static List<String> lines(Object network) {
        List<Event> events = events(network);
        if (events.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> lines = new ArrayList<String>(events.size());
        for (Event event : events) {
            lines.add(event.describe());
        }
        return lines;
    }

    public static String nameOf(Object network) {
        if (network == null) {
            return "-";
        }
        if (network instanceof CharSequence) {
            return network.toString();
        }
        return network.getClass()
            .getSimpleName();
    }

    public static void clearForTests() {
        synchronized (RINGS) {
            RINGS.clear();
            KEYED.clear();
        }
    }
}
