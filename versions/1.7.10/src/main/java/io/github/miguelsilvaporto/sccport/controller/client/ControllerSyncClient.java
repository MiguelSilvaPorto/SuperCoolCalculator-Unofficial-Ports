/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client assembly of chunked, compressed per-viewer controller window snapshots.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.controller.client;

import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.Map;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.controller.ControllerSyncData;
import io.github.miguelsilvaporto.sccport.controller.ControllerSyncMessage;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

/** Holds the latest controller window snapshot on the client. */
@SideOnly(Side.CLIENT)
public final class ControllerSyncClient {

    private static final class Pos {

        final int x;
        final int y;
        final int z;

        Pos(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public int hashCode() {
            return (x * 31 + y) * 31 + z;
        }

        @Override
        public boolean equals(Object obj) {
            if (!(obj instanceof Pos)) {
                return false;
            }
            Pos other = (Pos) obj;
            return x == other.x && y == other.y && z == other.z;
        }
    }

    private static final class Pending {

        final int transferId;
        final int total;
        int nextIndex;
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        Pending(int transferId, int total) {
            this.transferId = transferId;
            this.total = total;
        }
    }

    private static final Map<Pos, ControllerSyncData> SNAPSHOTS = new HashMap<Pos, ControllerSyncData>();
    private static final Map<Pos, Pending> PENDING = new HashMap<Pos, Pending>();

    private ControllerSyncClient() {}

    public static ControllerSyncData snapshot(int x, int y, int z) {
        synchronized (SNAPSHOTS) {
            return SNAPSHOTS.get(new Pos(x, y, z));
        }
    }

    public static void clear(int x, int y, int z) {
        Pos pos = new Pos(x, y, z);
        synchronized (SNAPSHOTS) {
            SNAPSHOTS.remove(pos);
            PENDING.remove(pos);
        }
    }

    public static void handle(ControllerSyncMessage message) {
        if (message == null || !message.isValid()) {
            return;
        }
        Pos pos = new Pos(message.getX(), message.getY(), message.getZ());
        byte[] raw = null;
        synchronized (SNAPSHOTS) {
            if (message.getIndex() == 0) {
                PENDING.put(pos, new Pending(message.getTransferId(), message.getTotal()));
            }
            Pending pending = PENDING.get(pos);
            if (pending == null || pending.transferId != message.getTransferId()
                || pending.total != message.getTotal()
                || pending.nextIndex != message.getIndex()) {
                PENDING.remove(pos);
                return;
            }
            pending.bytes.write(message.getData(), 0, message.getData().length);
            pending.nextIndex++;
            if (pending.bytes.size() > ControllerSyncData.MAX_PAYLOAD_BYTES) {
                PENDING.remove(pos);
                return;
            }
            if (pending.nextIndex == pending.total) {
                raw = pending.bytes.toByteArray();
                PENDING.remove(pos);
            }
        }
        if (raw == null) {
            return;
        }
        try {
            byte[] nbt = TerminalItemCodec.decompress(raw, ControllerSyncData.MAX_PAYLOAD_BYTES);
            ControllerSyncData decoded = ControllerSyncData.fromBytes(nbt);
            if (decoded != null) {
                synchronized (SNAPSHOTS) {
                    SNAPSHOTS.put(pos, decoded);
                }
            }
        } catch (RuntimeException ignored) {
            // Ignore corrupt sync payloads; the next sync replaces them.
        }
    }
}
