package io.github.miguelsilvaporto.sccport.transfer;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Latest server snapshot per Transfer Calculator window, read by the client screen. */
public final class TransferClientState {

    public static final class Snapshot {

        private final TransferSettings settings;
        private final String status;
        private final String tierId;
        private final int facing;
        private final String targetBlock;

        private Snapshot(NBTTagCompound tag) {
            NBTTagCompound copy = tag == null ? new NBTTagCompound() : (NBTTagCompound) tag.copy();
            this.settings = TransferSettings.fromNBT(copy);
            this.status = copy.getString("state");
            this.tierId = copy.getString("tier");
            this.facing = copy.getInteger("facing");
            this.targetBlock = copy.getString("targetBlock");
        }

        public TransferSettings settings() {
            return settings;
        }

        public String status() {
            return status;
        }

        public String tierId() {
            return tierId;
        }

        public SccTier tier() {
            SccTier tier = SccTier.byId(tierId);
            return tier == null ? SccTier.BASIC : tier;
        }

        public int facing() {
            return facing;
        }

        public String targetBlock() {
            return targetBlock;
        }
    }

    private static final class Key {

        private final int dimension;
        private final int x;
        private final int y;
        private final int z;
        private final int side;

        private Key(int dimension, int x, int y, int z, int side) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.side = side;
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
            return dimension == other.dimension && x == other.x && y == other.y && z == other.z && side == other.side;
        }

        @Override
        public int hashCode() {
            int result = dimension;
            result = 31 * result + x;
            result = 31 * result + y;
            result = 31 * result + z;
            result = 31 * result + side;
            return result;
        }
    }

    private static final Map<Key, Snapshot> STATES = new ConcurrentHashMap<Key, Snapshot>();

    private TransferClientState() {}

    public static void put(TransferSyncMessage message) {
        if (message == null || !message.isValid()) {
            return;
        }
        Key key = new Key(message.dimension(), message.x(), message.y(), message.z(), message.side());
        STATES.put(key, new Snapshot(message.state()));
    }

    public static Snapshot get(World world, int x, int y, int z, int side) {
        if (world == null) {
            return null;
        }
        int dimension = world.provider == null ? 0 : world.provider.dimensionId;
        return get(dimension, x, y, z, side);
    }

    public static Snapshot get(int dimension, int x, int y, int z, int side) {
        return STATES.get(new Key(dimension, x, y, z, side));
    }

    public static void remove(World world, int x, int y, int z, int side) {
        if (world == null) {
            return;
        }
        int dimension = world.provider == null ? 0 : world.provider.dimensionId;
        STATES.remove(new Key(dimension, x, y, z, side));
    }

    public static void clear() {
        STATES.clear();
    }
}
