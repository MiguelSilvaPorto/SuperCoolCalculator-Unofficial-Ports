package io.github.miguelsilvaporto.sccport.storage;

import java.util.Objects;

import net.minecraft.nbt.NBTTagCompound;

/**
 * Settings of one Storage Connector (flow, store and take priority, filter, filter-hides option
 * and facing). Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * {@code de/scc/calculator/network/StorageConnectorBlockEntity.java}.
 */
public final class ConnectorState {

    public enum Flow {

        BOTH("both"),
        IMPORT("import"),
        EXPORT("export");

        private final String id;

        Flow(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        public boolean reads() {
            return this != EXPORT;
        }

        public boolean writes() {
            return this != IMPORT;
        }

        public Flow next() {
            return this == BOTH ? IMPORT : this == IMPORT ? EXPORT : BOTH;
        }

        public static Flow of(String id) {
            if ("import".equals(id)) {
                return IMPORT;
            }
            if ("export".equals(id)) {
                return EXPORT;
            }
            return BOTH;
        }
    }

    public static final int NORTH = 2;
    public static final int MIN_PRIORITY = -999;
    public static final int MAX_PRIORITY = 999;

    private Flow flow = Flow.BOTH;
    private int priority;
    private Integer extractPriority;
    private final ItemFilter filter;
    private boolean filterReads;
    private int facing = NORTH;

    public ConnectorState() {
        this(new ItemFilter(ItemFilter.CONNECTOR_SLOTS));
    }

    ConnectorState(ItemFilter filter) {
        this.filter = filter == null ? new ItemFilter(ItemFilter.CONNECTOR_SLOTS) : filter;
    }

    public Flow flow() {
        return flow;
    }

    public void setFlow(Flow value) {
        if (value != null) {
            flow = value;
        }
    }

    public void cycleFlow() {
        flow = flow.next();
    }

    public int priority() {
        return priority;
    }

    public void setPriority(int value) {
        priority = clamp(value);
    }

    public int extractPriority() {
        return extractPriority == null ? priority : extractPriority.intValue();
    }

    public boolean hasOwnExtractPriority() {
        return extractPriority != null;
    }

    public Integer rawExtractPriority() {
        return extractPriority;
    }

    public void setExtractPriority(int value) {
        extractPriority = Integer.valueOf(clamp(value));
    }

    public void clearExtractPriority() {
        extractPriority = null;
    }

    public static int clamp(int value) {
        return Math.max(MIN_PRIORITY, Math.min(MAX_PRIORITY, value));
    }

    public ItemFilter filter() {
        return filter;
    }

    public boolean filterReads() {
        return filterReads;
    }

    public void setFilterReads(boolean value) {
        filterReads = value;
    }

    /** True when the filter hides non-matching items from the network (not just from inserts). */
    public boolean hidesFiltered() {
        return filterReads && !filter.isEmpty();
    }

    public int facing() {
        return facing;
    }

    public void setFacing(int value) {
        facing = normalizeFacing(value);
    }

    public static int normalizeFacing(int side) {
        return side < 0 || side > 5 ? NORTH : side;
    }

    public ConnectorState copy() {
        ConnectorState copy = new ConnectorState();
        copy.copyFrom(this);
        return copy;
    }

    public void copyFrom(ConnectorState other) {
        if (other == null) {
            return;
        }
        flow = other.flow;
        priority = other.priority;
        extractPriority = other.extractPriority;
        filterReads = other.filterReads;
        facing = other.facing;
        NBTTagCompound tag = new NBTTagCompound();
        other.filter.save(tag);
        filter.load(tag);
    }

    public void save(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        if (flow != Flow.BOTH) {
            tag.setString("flow", flow.id());
        }
        if (priority != 0) {
            tag.setInteger("priority", priority);
        }
        if (extractPriority != null) {
            tag.setInteger("prioOut", extractPriority.intValue());
        }
        if (filterReads) {
            tag.setBoolean("filterReads", true);
        }
        tag.setInteger("facing", facing);
        filter.save(tag);
    }

    public void load(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        flow = Flow.of(tag.getString("flow"));
        priority = tag.hasKey("priority") ? clamp(tag.getInteger("priority")) : 0;
        extractPriority = tag.hasKey("prioOut") ? Integer.valueOf(clamp(tag.getInteger("prioOut"))) : null;
        filterReads = tag.getBoolean("filterReads");
        facing = tag.hasKey("facing") ? normalizeFacing(tag.getInteger("facing")) : NORTH;
        filter.load(tag);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof ConnectorState)) {
            return false;
        }
        ConnectorState other = (ConnectorState) obj;
        return flow == other.flow && priority == other.priority
            && filterReads == other.filterReads
            && facing == other.facing
            && Objects.equals(extractPriority, other.extractPriority)
            && filter.equals(other.filter);
    }

    @Override
    public int hashCode() {
        return Objects.hash(
            flow,
            Integer.valueOf(priority),
            extractPriority,
            Boolean.valueOf(filterReads),
            filter,
            Integer.valueOf(facing));
    }
}
