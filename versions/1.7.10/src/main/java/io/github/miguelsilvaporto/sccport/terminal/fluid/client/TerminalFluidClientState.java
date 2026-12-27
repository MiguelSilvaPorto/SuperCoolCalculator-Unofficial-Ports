package io.github.miguelsilvaporto.sccport.terminal.fluid.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidAmount;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidCodec;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidListMessage;

/** Client side fluid list received from the server, kept per terminal position. */
@SideOnly(Side.CLIENT)
public final class TerminalFluidClientState {

    private static final class Snapshot {

        final int sequence;
        final Map<TerminalFluidKey, Long> amounts;
        final boolean limitReached;

        Snapshot(int sequence, Map<TerminalFluidKey, Long> amounts, boolean limitReached) {
            this.sequence = sequence;
            this.amounts = amounts;
            this.limitReached = limitReached;
        }
    }

    private static final Map<String, Snapshot> SNAPSHOTS = new HashMap<String, Snapshot>();

    private TerminalFluidClientState() {}

    public static synchronized void accept(TerminalFluidListMessage message) {
        if (message == null || !message.isValid()) {
            return;
        }
        Map<TerminalFluidKey, Long> decoded;
        try {
            decoded = TerminalFluidCodec.decodeMap(message.getData(), TerminalFluidCodec.REGISTRY);
        } catch (IllegalArgumentException e) {
            SccPort.LOG.warn("Ignoring invalid terminal fluid list", e);
            return;
        }
        String key = key(message.getX(), message.getY(), message.getZ());
        Snapshot previous = SNAPSHOTS.get(key);
        if (previous != null && message.getSequence() <= previous.sequence) {
            return;
        }
        SNAPSHOTS.put(
            key,
            new Snapshot(
                message.getSequence(),
                Collections.unmodifiableMap(new LinkedHashMap<TerminalFluidKey, Long>(decoded)),
                message.isLimitReached()));
    }

    public static synchronized Map<TerminalFluidKey, Long> list(int x, int y, int z) {
        Snapshot snapshot = SNAPSHOTS.get(key(x, y, z));
        if (snapshot == null) {
            return Collections.emptyMap();
        }
        return new LinkedHashMap<TerminalFluidKey, Long>(snapshot.amounts);
    }

    public static synchronized List<TerminalFluidAmount> rows(int x, int y, int z) {
        Snapshot snapshot = SNAPSHOTS.get(key(x, y, z));
        if (snapshot == null) {
            return Collections.emptyList();
        }
        return new ArrayList<TerminalFluidAmount>(TerminalFluidAmount.sorted(snapshot.amounts, Integer.MAX_VALUE));
    }

    public static synchronized boolean isLimitReached(int x, int y, int z) {
        Snapshot snapshot = SNAPSHOTS.get(key(x, y, z));
        return snapshot != null && snapshot.limitReached;
    }

    public static synchronized void clear(int x, int y, int z) {
        SNAPSHOTS.remove(key(x, y, z));
    }

    public static synchronized void clearAll() {
        SNAPSHOTS.clear();
    }

    private static String key(int x, int y, int z) {
        return x + "|" + y + "|" + z;
    }
}
