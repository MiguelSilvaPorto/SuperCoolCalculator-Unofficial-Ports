package io.github.miguelsilvaporto.sccport.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.ConnectorInfoMessage;
import io.github.miguelsilvaporto.sccport.storage.ConnectorStatus;

/**
 * Latest server snapshot of a connector window. Filled by {@link ConnectorInfoMessage.Handler}
 * and read by the Storage Connector screen; the server sends at most twice a second while the
 * window is open.
 */
public final class ConnectorInfoClient {

    public static final class Info {

        private final int targetX;
        private final int targetY;
        private final int targetZ;
        private final long fillUsed;
        private final long fillTotal;
        private final ConnectorStatus.Reason reason;
        private final String blockKey;

        private Info(int targetX, int targetY, int targetZ, long fillUsed, long fillTotal,
            ConnectorStatus.Reason reason, String blockKey) {
            this.targetX = targetX;
            this.targetY = targetY;
            this.targetZ = targetZ;
            this.fillUsed = fillUsed;
            this.fillTotal = fillTotal;
            this.reason = reason;
            this.blockKey = blockKey;
        }

        public int targetX() {
            return targetX;
        }

        public int targetY() {
            return targetY;
        }

        public int targetZ() {
            return targetZ;
        }

        public long fillUsed() {
            return fillUsed;
        }

        public long fillTotal() {
            return fillTotal;
        }

        public ConnectorStatus.Reason reason() {
            return reason;
        }

        public String blockKey() {
            return blockKey;
        }
    }

    private static final class Key {

        private final int dimension;
        private final int x;
        private final int y;
        private final int z;
        private final int encodedSide;

        private Key(int dimension, int x, int y, int z, int encodedSide) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.encodedSide = encodedSide;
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
            return dimension == other.dimension && x == other.x
                && y == other.y
                && z == other.z
                && encodedSide == other.encodedSide;
        }

        @Override
        public int hashCode() {
            int result = dimension;
            result = 31 * result + x;
            result = 31 * result + y;
            result = 31 * result + z;
            result = 31 * result + encodedSide;
            return result;
        }
    }

    private static final Map<Key, Info> INFOS = new ConcurrentHashMap<Key, Info>();

    private ConnectorInfoClient() {}

    public static void put(ConnectorInfoMessage message) {
        if (message == null) {
            return;
        }
        Key key = new Key(message.dimension(), message.x(), message.y(), message.z(), message.encodedSide());
        INFOS.put(
            key,
            new Info(
                message.targetX(),
                message.targetY(),
                message.targetZ(),
                message.fillUsed(),
                message.fillTotal(),
                message.reason(),
                message.blockKey()));
    }

    public static Info get(World world, int x, int y, int z, int encodedSide) {
        if (world == null) {
            return null;
        }
        int dimension = world.provider == null ? 0 : world.provider.dimensionId;
        return INFOS.get(new Key(dimension, x, y, z, encodedSide));
    }

    public static void remove(World world, int x, int y, int z, int encodedSide) {
        if (world == null) {
            return;
        }
        int dimension = world.provider == null ? 0 : world.provider.dimensionId;
        INFOS.remove(new Key(dimension, x, y, z, encodedSide));
    }

    public static void clear() {
        INFOS.clear();
    }
}
