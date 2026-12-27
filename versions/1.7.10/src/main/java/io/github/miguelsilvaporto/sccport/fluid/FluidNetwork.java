package io.github.miguelsilvaporto.sccport.fluid;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Many fluid storages (connectors) combined into one network. The same tank exposed twice by
 * identity counts once. Mutating calls visit at most workLimit nodes per call in priority order
 * with a round-robin cursor; list/count visit each unique node once.
 */
public final class FluidNetwork {

    public static final int DEFAULT_WORK_LIMIT = 64;

    private final List<Entry> entries = new ArrayList<Entry>();
    private final Set<FluidSide> seenSides = Collections.newSetFromMap(new IdentityHashMap<FluidSide, Boolean>());
    private final Set<Object> seenIdentities = new HashSet<Object>();
    private int workLimit;
    private int fillCursor;
    private int drainCursor;
    private FluidKey lockedFluid;

    public FluidNetwork() {
        this(DEFAULT_WORK_LIMIT);
    }

    public FluidNetwork(int workLimit) {
        this.workLimit = Math.max(1, workLimit);
    }

    public int getWorkLimit() {
        return workLimit;
    }

    public void setWorkLimit(int workLimit) {
        this.workLimit = Math.max(1, workLimit);
    }

    public FluidKey getLockedFluid() {
        return lockedFluid;
    }

    public void lockTo(FluidKey fluid) {
        this.lockedFluid = fluid;
    }

    public void clearLock() {
        this.lockedFluid = null;
    }

    /** Locks the whole network to the first non-empty fluid of its nodes and returns it, or null. */
    public FluidKey lockToCurrent() {
        for (Entry entry : entries) {
            List<TankState> states = entry.node.snapshotTanks();
            if (states == null) {
                continue;
            }
            for (TankState state : states) {
                if (state.getFluid() != null && state.getAmount() > 0L) {
                    lockedFluid = state.getFluid();
                    return lockedFluid;
                }
            }
        }
        return null;
    }

    public int size() {
        return entries.size();
    }

    public boolean add(FluidSide side) {
        return add(side, null, 0);
    }

    public boolean add(FluidSide side, Object identity) {
        return add(side, identity, 0);
    }

    public boolean add(FluidSide side, Object identity, int priority) {
        if (side == null) {
            return false;
        }
        if (seenSides.contains(side)) {
            return false;
        }
        Object resolved = identity;
        if (resolved == null) {
            try {
                resolved = side.identity();
            } catch (RuntimeException e) {
                FluidFailures.logOnce(safeTypeName(side), e);
            } catch (LinkageError e) {
                FluidFailures.logOnce(safeTypeName(side), e);
            }
        }
        if (resolved == null) {
            resolved = side;
        }
        if (seenIdentities.contains(resolved)) {
            seenSides.add(side);
            return false;
        }
        FluidNode node = new FluidNode(side, resolved);
        if (!addNode(node, priority)) {
            return false;
        }
        seenSides.add(side);
        return true;
    }

    public boolean add(FluidNode node) {
        return add(node, 0);
    }

    public boolean add(FluidNode node, int priority) {
        if (node == null) {
            return false;
        }
        if (seenSides.contains(node.getSide())) {
            return false;
        }
        if (seenIdentities.contains(node.getIdentity())) {
            seenSides.add(node.getSide());
            return false;
        }
        return addNode(node, priority);
    }

    private boolean addNode(FluidNode node, int priority) {
        if (seenSides.contains(node.getSide()) || seenIdentities.contains(node.getIdentity())) {
            return false;
        }
        int index = entries.size();
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).priority < priority) {
                index = i;
                break;
            }
        }
        entries.add(index, new Entry(node, priority));
        seenSides.add(node.getSide());
        seenIdentities.add(node.getIdentity());
        fillCursor = 0;
        drainCursor = 0;
        return true;
    }

    public Map<FluidKey, Long> list() {
        Map<FluidKey, Long> totals = new LinkedHashMap<FluidKey, Long>();
        for (Entry entry : entries) {
            Map<FluidKey, Long> local = entry.node.list();
            for (Map.Entry<FluidKey, Long> item : local.entrySet()) {
                FluidKey key = item.getKey();
                if (lockedFluid != null && !lockedFluid.equals(key)) {
                    continue;
                }
                Long current = totals.get(key);
                totals.put(
                    key,
                    Long.valueOf(
                        saturatedAdd(
                            current == null ? 0L : current.longValue(),
                            item.getValue()
                                .longValue())));
            }
        }
        return totals;
    }

    public long count(FluidKey fluid) {
        if (fluid == null || (lockedFluid != null && !lockedFluid.equals(fluid))) {
            return 0L;
        }
        long total = 0L;
        for (Entry entry : entries) {
            total = saturatedAdd(total, entry.node.count(fluid));
        }
        return total;
    }

    public long fill(FluidKey fluid, long amount, boolean simulate) {
        if (fluid == null || amount <= 0L || (lockedFluid != null && !lockedFluid.equals(fluid))) {
            return 0L;
        }
        int size = entries.size();
        if (size == 0) {
            return 0L;
        }
        int start = cursor(fillCursor, size);
        int budget = Math.min(workLimit, size);
        long remaining = amount;
        long total = 0L;
        int visited = 0;
        for (int i = 0; i < budget && remaining > 0L; i++) {
            int index = (start + i) % size;
            long accepted = entries.get(index).node.fill(fluid, remaining, simulate);
            if (accepted > remaining) {
                accepted = remaining;
            }
            if (accepted > 0L) {
                total = saturatedAdd(total, accepted);
                remaining -= accepted;
            }
            visited++;
        }
        if (!simulate && visited > 0) {
            fillCursor = (start + visited) % size;
        }
        return total;
    }

    public long drain(FluidKey fluid, long amount, boolean simulate) {
        if (fluid == null || amount <= 0L || (lockedFluid != null && !lockedFluid.equals(fluid))) {
            return 0L;
        }
        int size = entries.size();
        if (size == 0) {
            return 0L;
        }
        int start = cursor(drainCursor, size);
        int budget = Math.min(workLimit, size);
        long remaining = amount;
        long total = 0L;
        int visited = 0;
        for (int i = 0; i < budget && remaining > 0L; i++) {
            int index = (start + i) % size;
            long removed = entries.get(index).node.drain(fluid, remaining, simulate);
            if (removed > remaining) {
                removed = remaining;
            }
            if (removed > 0L) {
                total = saturatedAdd(total, removed);
                remaining -= removed;
            }
            visited++;
        }
        if (!simulate && visited > 0) {
            drainCursor = (start + visited) % size;
        }
        return total;
    }

    List<Entry> entries() {
        return entries;
    }

    int getFillCursor() {
        return fillCursor;
    }

    int getDrainCursor() {
        return drainCursor;
    }

    void setCursors(int fill, int drain) {
        int size = entries.size();
        fillCursor = size == 0 ? 0 : Math.max(0, fill) % size;
        drainCursor = size == 0 ? 0 : Math.max(0, drain) % size;
    }

    private static int cursor(int value, int size) {
        if (size <= 0) {
            return 0;
        }
        return value >= 0 && value < size ? value : Math.max(0, value) % size;
    }

    private static String safeTypeName(FluidSide side) {
        try {
            String name = side.typeName();
            if (name != null && name.length() > 0) {
                return name;
            }
        } catch (RuntimeException e) {
            // Fall through to the class name.
        } catch (LinkageError e) {
            // Fall through to the class name.
        }
        return side.getClass()
            .getName();
    }

    private static long saturatedAdd(long first, long second) {
        if (second > 0L && Long.MAX_VALUE - first < second) {
            return Long.MAX_VALUE;
        }
        return first + second;
    }

    static final class Entry {

        final FluidNode node;
        final int priority;

        Entry(FluidNode node, int priority) {
            this.node = node;
            this.priority = priority;
        }
    }
}
