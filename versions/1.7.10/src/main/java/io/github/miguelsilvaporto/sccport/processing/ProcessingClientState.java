/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Latest server snapshot per Processing Calculator window, read by the client screen.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Latest server snapshot per Processing Calculator window. Contains no client-only classes. */
public final class ProcessingClientState {

    public static final class Snapshot {

        private final ProcessingSettings settings;
        private final SccTier tier;
        private final int facing;
        private final String targetBlock;
        private final String machineType;
        private final RecipeBook visibleRecipes;
        private final int activeSlot;
        private final boolean working;
        private final String status;
        private final String message;
        private final long target;
        private final long delivered;
        private final long runsPlanned;
        private final long runsDone;
        private final long etaTicks;
        private final int stepMachines;
        private final String machineLines;
        private final String recipeId;
        private final int revision;

        private Snapshot(NBTTagCompound tag) {
            NBTTagCompound copy = tag == null ? new NBTTagCompound() : (NBTTagCompound) tag.copy();
            if (copy.hasKey("settings", 10)) {
                this.settings = new ProcessingSettings();
                this.settings.readFromNBT(copy.getCompoundTag("settings"));
            } else {
                this.settings = new ProcessingSettings();
            }
            SccTier parsedTier = SccTier.byId(copy.getString("tier"));
            this.tier = parsedTier == null ? SccTier.BASIC : parsedTier;
            this.facing = copy.getInteger("facing");
            this.targetBlock = copy.getString("targetBlock");
            this.machineType = copy.getString("machineType");
            this.visibleRecipes = new RecipeBook();
            if (copy.hasKey("recipes", 9)) {
                NBTTagCompound holder = new NBTTagCompound();
                holder.setTag("recipes", copy.getTagList("recipes", 10));
                // RecipeBook reads every slot from NBT; hidden slots above the tier are filtered by the screen.
                this.visibleRecipes.readFromNBT(holder);
            }
            this.activeSlot = copy.hasKey("activeSlot") ? copy.getInteger("activeSlot") : -1;
            this.working = copy.getBoolean("working");
            this.status = copy.getString("status");
            this.message = copy.getString("message");
            this.target = copy.getLong("target");
            this.delivered = copy.getLong("delivered");
            this.runsPlanned = copy.getLong("runsPlanned");
            this.runsDone = copy.getLong("runsDone");
            this.etaTicks = copy.hasKey("etaTicks") ? copy.getLong("etaTicks") : -1L;
            this.stepMachines = copy.getInteger("stepMachines");
            this.machineLines = copy.getString("machineLines");
            this.recipeId = copy.getString("recipeId");
            this.revision = copy.getInteger("revision");
        }

        public ProcessingSettings settings() {
            return settings;
        }

        public SccTier tier() {
            return tier;
        }

        public int facing() {
            return facing;
        }

        public String targetBlock() {
            return targetBlock;
        }

        public String machineType() {
            return machineType;
        }

        public RecipeBook recipes() {
            return visibleRecipes;
        }

        public int activeSlot() {
            return activeSlot;
        }

        public boolean working() {
            return working;
        }

        public String status() {
            return status;
        }

        public String message() {
            return message;
        }

        public long target() {
            return target;
        }

        public long delivered() {
            return delivered;
        }

        public long runsPlanned() {
            return runsPlanned;
        }

        public long runsDone() {
            return runsDone;
        }

        public long etaTicks() {
            return etaTicks;
        }

        public int stepMachines() {
            return stepMachines;
        }

        public String machineLines() {
            return machineLines == null ? "" : machineLines;
        }

        public String recipeId() {
            return recipeId;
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

    private ProcessingClientState() {}

    public static void put(ProcessingSyncMessage message) {
        if (message == null || !message.isValid()) {
            return;
        }
        STATES.put(new Key(message.dimension(), message.x(), message.y(), message.z()), new Snapshot(message.state()));
    }

    public static Snapshot get(World world, int x, int y, int z) {
        if (world == null) {
            return null;
        }
        int dimension = world.provider == null ? 0 : world.provider.dimensionId;
        return get(dimension, x, y, z);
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
