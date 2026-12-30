package io.github.miguelsilvaporto.sccport.storage;

import java.util.Map;

/**
 * Server-side description of what a Storage Connector touches: whether the target can be read,
 * why not when it cannot, and how full the container is. Used by the connector window status and
 * fill display, which only receives it at most twice a second.
 */
public final class ConnectorStatus {

    public enum Reason {

        OK,
        NO_CONTAINER,
        UNLOADED,
        REFUSED,
        FOREIGN_ERROR
    }

    public static final class Result {

        private final Reason reason;
        private final long fillUsed;
        private final long fillTotal;

        public Result(Reason reason, long fillUsed, long fillTotal) {
            this.reason = reason;
            this.fillUsed = fillUsed;
            this.fillTotal = fillTotal;
        }

        public Reason reason() {
            return reason;
        }

        public long fillUsed() {
            return fillUsed;
        }

        public long fillTotal() {
            return fillTotal;
        }
    }

    private ConnectorStatus() {}

    public static Result inspect(ConnectorRef ref) {
        if (ref == null || !ref.alive()) {
            return new Result(Reason.NO_CONTAINER, 0L, 0L);
        }
        try {
            net.minecraft.tileentity.TileEntity tile = ref.world()
                .getTileEntity(ref.targetX(), ref.targetY(), ref.targetZ());
            if (tile instanceof io.github.miguelsilvaporto.sccport.vault.TileEntityVaultStorage) {
                io.github.miguelsilvaporto.sccport.vault.TileEntityVaultStorage vault = (io.github.miguelsilvaporto.sccport.vault.TileEntityVaultStorage) tile;
                return new Result(Reason.OK, vault.fillUsed(), vault.fillTotal());
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Connector status could not inspect its target",
                ignored);
            // Fall through to the ordinary storage inspection.
        }
        StorageAccess.Target target;
        try {
            target = StorageAccess.inspect(ref.world(), ref.targetX(), ref.targetY(), ref.targetZ(), ref.targetSide());
        } catch (Throwable thrown) {
            return new Result(Reason.FOREIGN_ERROR, 0L, 0L);
        }
        switch (target.status()) {
            case UNLOADED:
                return new Result(Reason.UNLOADED, 0L, 0L);
            case NO_CONTAINER:
                return new Result(Reason.NO_CONTAINER, 0L, 0L);
            case REFUSED:
                return new Result(Reason.REFUSED, 0L, 0L);
            case FOREIGN_ERROR:
                return new Result(Reason.FOREIGN_ERROR, 0L, 0L);
            default:
                break;
        }
        StorageAccess.Storage storage = target.storage();
        if (storage == null) {
            return new Result(Reason.NO_CONTAINER, 0L, 0L);
        }
        long used = 0L;
        try {
            Map<ItemKey, Long> items = storage.list();
            if (storage.isBroken()) {
                return new Result(Reason.FOREIGN_ERROR, 0L, 0L);
            }
            for (Long count : items.values()) {
                if (count != null) {
                    used += count.longValue();
                }
            }
        } catch (Throwable thrown) {
            return new Result(Reason.FOREIGN_ERROR, 0L, 0L);
        }
        return new Result(Reason.OK, used, storage.capacity());
    }
}
