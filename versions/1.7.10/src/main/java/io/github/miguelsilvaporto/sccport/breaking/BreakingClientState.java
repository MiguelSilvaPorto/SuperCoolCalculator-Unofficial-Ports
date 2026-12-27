/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Latest server snapshot per Breaking Calculator window, read by the client screen.
 */
package io.github.miguelsilvaporto.sccport.breaking;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.tier.BreakingGrade;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Latest server snapshot per Breaking Calculator window. Common code, no client classes. */
public final class BreakingClientState {

    public static final class Snapshot {

        private final SccTier tier;
        private final int bonusFortune;
        private final boolean toolWears;
        private final String status;
        private final String refusal;
        private final int redstone;
        private final boolean keepTool;
        private final boolean overdriveOn;
        private final boolean overdriveVisible;
        private final int odStep;
        private final boolean odStarved;
        private final double rate;
        private final double baseRate;
        private final int overdriveMax;
        private final int rampSeconds;
        private final int[] costs;
        private final String[] filters;
        private final int revision;

        private Snapshot(NBTTagCompound tag) {
            NBTTagCompound copy = tag == null ? new NBTTagCompound() : (NBTTagCompound) tag.copy();
            SccTier parsed = SccTier.byId(copy.getString("tier"));
            this.tier = parsed == null ? SccTier.BASIC : parsed;
            this.bonusFortune = copy.getInteger("bonusFortune");
            this.toolWears = copy.getBoolean("toolWears");
            this.status = copy.getString("status");
            this.refusal = copy.getString("refusal");
            this.redstone = Math.floorMod(copy.getInteger("redstone"), 3);
            this.keepTool = !copy.hasKey("keepTool") || copy.getBoolean("keepTool");
            this.overdriveOn = copy.getBoolean("overdriveOn");
            this.overdriveVisible = copy.getBoolean("overdriveVisible");
            this.odStep = Math.max(0, Math.min(BreakingOverdrive.STEPS, copy.getInteger("odStep")));
            this.odStarved = copy.getBoolean("odStarved");
            this.rate = copy.getDouble("rate");
            this.baseRate = copy.getDouble("baseRate");
            this.overdriveMax = copy.getInteger("overdriveMax");
            this.rampSeconds = copy.getInteger("rampSeconds");
            this.costs = new int[] { copy.getInteger("cost1"), copy.getInteger("cost2"), copy.getInteger("cost3"),
                copy.getInteger("cost4") };
            this.filters = new String[BreakingFilters.SLOTS];
            NBTTagList list = copy.getTagList("filters", 8);
            for (int i = 0; i < Math.min(filters.length, list.tagCount()); i++) {
                String entry = list.getStringTagAt(i);
                filters[i] = entry == null || entry.isEmpty() ? null : entry;
            }
            this.revision = copy.getInteger("revision");
        }

        public SccTier tier() {
            return tier;
        }

        public BreakingGrade grade() {
            return BreakingGrade.of(tier);
        }

        public int bonusFortune() {
            return bonusFortune;
        }

        public boolean toolWears() {
            return toolWears;
        }

        public String status() {
            return status == null ? "" : status;
        }

        public String refusal() {
            return refusal == null ? "" : refusal;
        }

        public int redstone() {
            return redstone;
        }

        public boolean keepTool() {
            return keepTool;
        }

        public boolean overdriveOn() {
            return overdriveOn;
        }

        public boolean overdriveVisible() {
            return overdriveVisible;
        }

        public int odStep() {
            return odStep;
        }

        public boolean odStarved() {
            return odStarved;
        }

        public double rate() {
            return rate;
        }

        public double baseRate() {
            return baseRate;
        }

        public int overdriveMax() {
            return overdriveMax;
        }

        public int rampSeconds() {
            return rampSeconds;
        }

        public int cost(int step) {
            int index = Math.max(0, Math.min(costs.length - 1, step - 1));
            return costs[index];
        }

        public String filter(int slot) {
            return slot >= 0 && slot < filters.length ? filters[slot] : null;
        }

        public String[] filtersCopy() {
            return filters.clone();
        }

        public int revision() {
            return revision;
        }
    }

    private static final class Key {

        private final int dimension;
        private final int x;
        private final int y;
        private final int z;

        private Key(int dimension, int x, int y, int z) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof Key)) {
                return false;
            }
            Key other = (Key) obj;
            return dimension == other.dimension && x == other.x && y == other.y && z == other.z;
        }

        @Override
        public int hashCode() {
            int result = dimension;
            result = 31 * result + x;
            result = 31 * result + y;
            result = 31 * result + z;
            return result;
        }
    }

    private static final Map<Key, Snapshot> STATES = new ConcurrentHashMap<Key, Snapshot>();

    private BreakingClientState() {}

    public static void put(BreakingSyncMessage message) {
        if (message == null || !message.isValid()) {
            return;
        }
        STATES.put(new Key(message.dimension(), message.x(), message.y(), message.z()), new Snapshot(message.state()));
    }

    public static void put(int dimension, int x, int y, int z, NBTTagCompound state) {
        STATES.put(new Key(dimension, x, y, z), new Snapshot(state));
    }

    public static Snapshot get(World world, int x, int y, int z) {
        if (world == null) {
            return null;
        }
        int dimension = world.provider == null ? 0 : world.provider.dimensionId;
        return STATES.get(new Key(dimension, x, y, z));
    }

    public static Snapshot get(int dimension, int x, int y, int z) {
        return STATES.get(new Key(dimension, x, y, z));
    }

    public static void remove(World world, int x, int y, int z) {
        if (world == null) {
            return;
        }
        int dimension = world.provider == null ? 0 : world.provider.dimensionId;
        STATES.remove(new Key(dimension, x, y, z));
    }

    public static void clear() {
        STATES.clear();
    }
}
