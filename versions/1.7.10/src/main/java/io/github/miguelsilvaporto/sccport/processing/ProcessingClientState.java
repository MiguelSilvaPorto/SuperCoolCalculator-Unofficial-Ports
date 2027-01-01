/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Latest server snapshot per Processing Calculator window, read by the client screen.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Latest server snapshot per Processing Calculator window. Contains no client-only classes. */
public final class ProcessingClientState {

    /** One resolved multiblock part shown by the Info tab. */
    public static final class StructurePart {

        public final String role;
        public final int number;
        public final int x;
        public final int y;
        public final int z;
        public final boolean usable;
        public final boolean me;
        public final boolean voided;
        public final boolean crafting;

        StructurePart(String role, int number, int x, int y, int z, boolean usable, boolean me, boolean voided,
            boolean crafting) {
            this.role = role == null ? "" : role;
            this.number = number;
            this.x = x;
            this.y = y;
            this.z = z;
            this.usable = usable;
            this.me = me;
            this.voided = voided;
            this.crafting = crafting;
        }
    }

    public static final class Snapshot {

        private final ProcessingSettings settings;
        private final SccTier tier;
        private final int facing;
        private final String targetBlock;
        private final String machineType;
        private final int dilation;
        private final boolean chrononStarved;
        private final int chrononCost;
        private final String manualMachine;
        private final String manualCategory;
        private final TableStation station;
        private final int stationKind;
        private final String structureBlock;
        private final String structureState;
        private final List<StructurePart> structureParts;
        private final List<int[]> ports;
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
        private final io.github.miguelsilvaporto.sccport.storage.ItemKey making;
        private final List<io.github.miguelsilvaporto.sccport.storage.ItemKey> goingIn = new java.util.ArrayList<io.github.miguelsilvaporto.sccport.storage.ItemKey>();
        private final int revision;
        private final int fuelInside;
        private final long feInside;
        private final long feRoom;

        private Snapshot(NBTTagCompound tag) {
            NBTTagCompound copy = tag == null ? new NBTTagCompound() : (NBTTagCompound) tag.copy();
            if (copy.hasKey("settings", 10)) {
                this.settings = ProcessingSettings.ofNewCalculator();
                this.settings.readFromNBT(copy.getCompoundTag("settings"));
            } else {
                this.settings = ProcessingSettings.ofNewCalculator();
            }
            SccTier parsedTier = SccTier.byId(copy.getString("tier"));
            this.tier = parsedTier == null ? SccTier.BASIC : parsedTier;
            this.facing = copy.getInteger("facing");
            this.targetBlock = copy.getString("targetBlock");
            this.machineType = copy.getString("machineType");
            this.dilation = copy.getInteger("dilation");
            this.chrononStarved = copy.getBoolean("chrononStarved");
            this.chrononCost = copy.getInteger("chrononCost");
            this.manualMachine = copy.getString("manualMachine");
            this.manualCategory = copy.getString("manualCategory");
            this.station = copy.hasKey("station", 10) ? TableStation.readFromNBT(copy.getCompoundTag("station"))
                : new TableStation();
            this.stationKind = copy.getInteger("stationKind");
            this.structureBlock = copy.getString("structureBlock");
            this.structureState = copy.getString("structureState");
            List<StructurePart> parts = new ArrayList<StructurePart>();
            NBTTagList partTags = copy.getTagList("structureParts", 10);
            for (int i = 0; i < partTags.tagCount(); i++) {
                NBTTagCompound one = partTags.getCompoundTagAt(i);
                if (one == null) {
                    continue;
                }
                parts.add(
                    new StructurePart(
                        one.getString("role"),
                        one.getInteger("number"),
                        one.getInteger("x"),
                        one.getInteger("y"),
                        one.getInteger("z"),
                        one.getBoolean("usable"),
                        one.getBoolean("me"),
                        one.getBoolean("voided"),
                        one.getBoolean("crafting")));
            }
            this.structureParts = Collections.unmodifiableList(parts);
            List<int[]> portList = new ArrayList<int[]>();
            NBTTagList portTags = copy.getTagList("ports", 10);
            for (int i = 0; i < portTags.tagCount() && i < 16; i++) {
                NBTTagCompound one = portTags.getCompoundTagAt(i);
                if (one == null) {
                    continue;
                }
                portList.add(
                    new int[] { one.getInteger("x"), one.getInteger("y"), one.getInteger("z"), one.getInteger("face"),
                        one.getInteger("mode") });
            }
            this.ports = Collections.unmodifiableList(portList);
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
            this.making = RecipeNbt.readKey(copy.getCompoundTag("making"));
            net.minecraft.nbt.NBTTagList going = copy.getTagList("goingIn", 10);
            for (int i = 0; i < Math.min(6, going.tagCount()); i++) {
                io.github.miguelsilvaporto.sccport.storage.ItemKey key = RecipeNbt.readKey(going.getCompoundTagAt(i));
                if (key != null) {
                    this.goingIn.add(key);
                }
            }
            this.revision = copy.getInteger("revision");
            this.fuelInside = copy.hasKey("fuelInside") ? copy.getInteger("fuelInside") : -1;
            this.feInside = copy.getLong("feInside");
            this.feRoom = copy.getLong("feRoom");
        }

        public ProcessingSettings settings() {
            return settings;
        }

        /** Fuel in the machine, items or mB; -1 when it takes none. */
        public int fuelInside() {
            return fuelInside;
        }

        public long feInside() {
            return feInside;
        }

        /** 0 when the machine takes no energy. */
        public long feRoom() {
            return feRoom;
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

        public int dilation() {
            return dilation;
        }

        public boolean chrononStarved() {
            return chrononStarved;
        }

        public int chrononCost() {
            return chrononCost;
        }

        public String manualMachine() {
            return manualMachine == null ? "" : manualMachine;
        }

        public String manualCategory() {
            return manualCategory == null ? "" : manualCategory;
        }

        public TableStation station() {
            return station == null ? new TableStation() : station;
        }

        public int stationKind() {
            return stationKind;
        }

        public String structureBlock() {
            return structureBlock == null ? "" : structureBlock;
        }

        public String structureState() {
            return structureState == null ? "" : structureState;
        }

        public List<StructurePart> structureParts() {
            return structureParts == null ? Collections.<StructurePart>emptyList() : structureParts;
        }

        /** Linked port offsets and modes: {dx, dy, dz, face, mode}; mode 1 input, 2 output, 4 fuel. */
        public List<int[]> ports() {
            return ports == null ? Collections.<int[]>emptyList() : ports;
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

        /** Product of the machine now, or null while it stands still. */
        public io.github.miguelsilvaporto.sccport.storage.ItemKey making() {
            return making;
        }

        public List<io.github.miguelsilvaporto.sccport.storage.ItemKey> goingIn() {
            return goingIn;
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

    /** Cached answer of the look-at HUD probe for one block position. */
    public static final class Probe {

        public final String roleId;
        public final int number;
        public final String stateKey;

        Probe(String roleId, int number, String stateKey) {
            this.roleId = roleId == null ? "" : roleId;
            this.number = number;
            this.stateKey = stateKey == null ? "" : stateKey;
        }
    }

    private static final Map<Key, Snapshot> STATES = new ConcurrentHashMap<Key, Snapshot>();
    private static final Map<Key, Probe> PROBES = new ConcurrentHashMap<Key, Probe>();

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
        PROBES.clear();
    }

    public static void putProbe(int dimension, int x, int y, int z, String roleId, int number, String stateKey) {
        PROBES.put(new Key(dimension, x, y, z), new Probe(roleId, number, stateKey));
    }

    public static Probe probe(World world, int x, int y, int z) {
        if (world == null) {
            return null;
        }
        int dimension = world.provider == null ? 0 : world.provider.dimensionId;
        return PROBES.get(new Key(dimension, x, y, z));
    }

    public static Probe probe(int dimension, int x, int y, int z) {
        return PROBES.get(new Key(dimension, x, y, z));
    }

    public static void removeProbe(int dimension, int x, int y, int z) {
        PROBES.remove(new Key(dimension, x, y, z));
    }
}
