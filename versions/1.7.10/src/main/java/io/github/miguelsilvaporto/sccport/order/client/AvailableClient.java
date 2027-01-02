/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client side diff tracking adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * craftable list handling in client/screen/NetworkTerminalScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.client.ClientNetwork;
import io.github.miguelsilvaporto.sccport.order.AvailableCodec;
import io.github.miguelsilvaporto.sccport.order.CraftableAssembler;
import io.github.miguelsilvaporto.sccport.order.OrderAvailableMessage;
import io.github.miguelsilvaporto.sccport.order.OrderAvailableRequestMessage;
import io.github.miguelsilvaporto.sccport.order.OrderNetwork;
import io.github.miguelsilvaporto.sccport.order.OrderWire;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Client side holder of the available item set per open terminal coordinates. */
@SideOnly(Side.CLIENT)
public final class AvailableClient {

    private static final class TerminalKey {

        private final int x;
        private final int y;
        private final int z;
        private final boolean machines;

        TerminalKey(int x, int y, int z) {
            this(x, y, z, false);
        }

        TerminalKey(int x, int y, int z, boolean machines) {
            this.machines = machines;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof TerminalKey)) {
                return false;
            }
            TerminalKey other = (TerminalKey) obj;
            return x == other.x && y == other.y && z == other.z && machines == other.machines;
        }

        @Override
        public int hashCode() {
            int result = x;
            result = 31 * result + y;
            result = 31 * result + z;
            return machines ? ~result : result;
        }
    }

    private static final class State {

        final CraftableAssembler assembler = new CraftableAssembler();
        final LinkedHashSet<ItemKey> items = new LinkedHashSet<ItemKey>();
        List<ItemKey> keys = Collections.emptyList();
        int version;
        boolean received;
    }

    private static final int MAX_REMEMBERED_TERMINALS = 4;

    private static final Map<TerminalKey, State> STATES = new LinkedHashMap<TerminalKey, State>();
    private static final Map<TerminalKey, List<ItemKey>> REMEMBERED = new LinkedHashMap<TerminalKey, List<ItemKey>>();
    private static int revision;

    private AvailableClient() {}

    /** Starts a fresh view for a newly opened terminal screen, showing the remembered set at once. */
    public static synchronized void resetTerminal(int x, int y, int z) {
        TerminalKey terminal = new TerminalKey(x, y, z);
        State previous = STATES.get(terminal);
        if (previous != null && !previous.items.isEmpty()) {
            remember(terminal, previous.items);
        }
        State state = new State();
        List<ItemKey> remembered = REMEMBERED.get(terminal);
        if (remembered != null && !remembered.isEmpty()) {
            state.items.addAll(remembered);
            state.keys = remembered;
        }
        STATES.put(terminal, state);
        STATES.remove(new TerminalKey(x, y, z, true));
        revision++;
    }

    /** Closes the live view but keeps its last known set for the next open of this terminal. */
    public static synchronized void forget(int x, int y, int z) {
        TerminalKey terminal = new TerminalKey(x, y, z);
        STATES.remove(new TerminalKey(x, y, z, true));
        State state = STATES.remove(terminal);
        if (state != null) {
            if (!state.items.isEmpty()) {
                remember(terminal, state.items);
            }
            revision++;
        }
    }

    public static synchronized void clear() {
        STATES.clear();
        REMEMBERED.clear();
        revision++;
    }

    private static void remember(TerminalKey terminal, java.util.Collection<ItemKey> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        REMEMBERED.remove(terminal);
        REMEMBERED.put(terminal, Collections.unmodifiableList(new ArrayList<ItemKey>(items)));
        while (REMEMBERED.size() > MAX_REMEMBERED_TERMINALS) {
            java.util.Iterator<Map.Entry<TerminalKey, List<ItemKey>>> iterator = REMEMBERED.entrySet()
                .iterator();
            iterator.next();
            iterator.remove();
        }
    }

    public static final class Accepted {

        private final boolean needsResync;
        private final int x;
        private final int y;
        private final int z;

        private Accepted(boolean needsResync, int x, int y, int z) {
            this.needsResync = needsResync;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public boolean needsResync() {
            return needsResync;
        }

        public int getX() {
            return x;
        }

        public int getY() {
            return y;
        }

        public int getZ() {
            return z;
        }
    }

    /** Accepts one chunk; returns whether the client must ask for a full set again. */
    public static synchronized Accepted accept(OrderAvailableMessage message) {
        if (message == null || !message.isValid()) {
            return new Accepted(false, 0, 0, 0);
        }
        int x = message.getX();
        int y = message.getY();
        int z = message.getZ();
        TerminalKey key = new TerminalKey(x, y, z, message.isOfMachines());
        State state = STATES.get(key);
        if (state == null) {
            state = new State();
            STATES.put(key, state);
        }
        int messageVersion = message.getVersion();
        byte[] joined = state.assembler
            .accept(messageVersion, message.getChunkIndex(), message.getChunkCount(), message.getData());
        if (joined == null) {
            return new Accepted(false, x, y, z);
        }
        if (state.received && state.version == messageVersion) {
            return new Accepted(false, x, y, z);
        }
        try {
            AvailableCodec.Payload payload = AvailableCodec.decode(joined, OrderWire.REGISTRY);
            if (payload.getVersion() != messageVersion) {
                return new Accepted(true, x, y, z);
            }
            if (payload.isFull()) {
                if (!payload.getRemoved()
                    .isEmpty()) {
                    return new Accepted(true, x, y, z);
                }
                LinkedHashSet<ItemKey> merged = new LinkedHashSet<ItemKey>();
                for (ItemKey existing : state.items) {
                    if (payload.getAdded()
                        .contains(existing)) {
                        merged.add(existing);
                    }
                }
                for (ItemKey added : payload.getAdded()) {
                    if (added != null) {
                        merged.add(added);
                    }
                }
                state.items.clear();
                state.items.addAll(merged);
            } else {
                if (!state.received || payload.getBaseVersion() != state.version) {
                    return new Accepted(true, x, y, z);
                }
                for (ItemKey removed : payload.getRemoved()) {
                    state.items.remove(removed);
                }
                for (ItemKey added : payload.getAdded()) {
                    if (added != null) {
                        state.items.add(added);
                    }
                }
            }
            boolean changed = !state.received || !state.keys.equals(new ArrayList<ItemKey>(state.items));
            state.version = payload.getVersion();
            state.received = true;
            state.keys = Collections.unmodifiableList(new ArrayList<ItemKey>(state.items));
            if (changed) {
                revision++;
            }
            return new Accepted(false, x, y, z);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Ignoring invalid available set", e);
            return new Accepted(true, x, y, z);
        }
    }

    public static synchronized List<ItemKey> keys(int x, int y, int z) {
        State state = STATES.get(new TerminalKey(x, y, z));
        if (state == null || state.keys.isEmpty()) {
            return Collections.emptyList();
        }
        return state.keys;
    }

    /** Everything that the machines of this network have a recipe for, also without the ingredients. */
    public static synchronized List<ItemKey> machineKeys(int x, int y, int z) {
        State state = STATES.get(new TerminalKey(x, y, z, true));
        return state == null ? Collections.<ItemKey>emptyList() : state.keys;
    }

    public static synchronized boolean machineMakes(int x, int y, int z, ItemKey key) {
        State state = STATES.get(new TerminalKey(x, y, z, true));
        return key != null && state != null && state.items.contains(key);
    }

    /** Also true for what only a machine of the network makes; {@link CraftableClient} knows the table recipes. */
    public static synchronized boolean contains(int x, int y, int z, ItemKey key) {
        State state = STATES.get(new TerminalKey(x, y, z));
        return key != null && state != null && state.items.contains(key);
    }

    public static synchronized boolean hasAnswer(int x, int y, int z) {
        State state = STATES.get(new TerminalKey(x, y, z));
        return state != null && state.received;
    }

    public static synchronized int revision() {
        return revision;
    }

    /** Asks the server to send the full set of this open terminal again. */
    public static void requestFull(int x, int y, int z) {
        OrderNetwork.sendToServer(new OrderAvailableRequestMessage(x, y, z), ClientNetwork.player());
    }

    // Kept for tests and reflection readability.
    static Set<ItemKey> snapshot(int x, int y, int z) {
        State state = STATES.get(new TerminalKey(x, y, z));
        return state == null ? Collections.<ItemKey>emptySet()
            : Collections.unmodifiableSet(new LinkedHashSet<ItemKey>(state.items));
    }
}
