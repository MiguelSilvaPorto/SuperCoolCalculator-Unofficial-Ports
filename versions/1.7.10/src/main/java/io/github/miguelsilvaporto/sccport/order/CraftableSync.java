/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Chunked craftable set delivery adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * craftable list handling in client/screen/NetworkTerminalScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Per-player delivery state of the craftable set: a payload version is delivered once per player
 * (per server session) and one chunk goes out per server tick, so a large set is spread over
 * several ticks. Players are weak keys; clearing resets everything on a new server session.
 */
public final class CraftableSync {

    public static final class Payload {

        private final int version;
        private final List<byte[]> chunks;

        public Payload(int version, List<byte[]> chunks) {
            this.version = version;
            List<byte[]> copy = new ArrayList<byte[]>();
            if (chunks != null) {
                for (byte[] chunk : chunks) {
                    if (chunk != null) {
                        copy.add(chunk);
                    }
                }
            }
            this.chunks = Collections.unmodifiableList(copy);
        }

        public int getVersion() {
            return version;
        }

        public List<byte[]> getChunks() {
            return chunks;
        }
    }

    public static final class Outgoing {

        private final Object player;
        private final int version;
        private final int chunkIndex;
        private final int chunkCount;
        private final byte[] data;

        private Outgoing(Object player, int version, int chunkIndex, int chunkCount, byte[] data) {
            this.player = player;
            this.version = version;
            this.chunkIndex = chunkIndex;
            this.chunkCount = chunkCount;
            this.data = data;
        }

        public Object getPlayer() {
            return player;
        }

        public int getVersion() {
            return version;
        }

        public int getChunkIndex() {
            return chunkIndex;
        }

        public int getChunkCount() {
            return chunkCount;
        }

        public byte[] getData() {
            return data;
        }
    }

    private static final class Transfer {

        private final Payload payload;
        private int next;

        private Transfer(Payload payload) {
            this.payload = payload;
        }
    }

    private final Map<Object, Integer> sentVersions = new WeakHashMap<Object, Integer>();
    private final Map<Object, Transfer> active = new WeakHashMap<Object, Transfer>();

    /** True when this player does not have this payload version yet. */
    public boolean needs(Object player, Payload payload) {
        if (player == null || payload == null) {
            return false;
        }
        Integer sent = sentVersions.get(player);
        return sent == null || sent.intValue() != payload.version;
    }

    /** Schedules a payload for the player unless that version was already sent. */
    public void offer(Object player, Payload payload) {
        if (player == null || payload == null || payload.chunks.isEmpty()) {
            return;
        }
        Integer sent = sentVersions.get(player);
        if (sent != null && sent.intValue() == payload.version) {
            return;
        }
        Transfer current = active.get(player);
        if (current != null && current.payload.version == payload.version) {
            return;
        }
        active.put(player, new Transfer(payload));
    }

    /** Returns the chunks to send this tick; at most one chunk per pending player. */
    public List<Outgoing> tick() {
        if (active.isEmpty()) {
            return Collections.emptyList();
        }
        List<Outgoing> result = new ArrayList<Outgoing>();
        List<Map.Entry<Object, Transfer>> entries = new ArrayList<Map.Entry<Object, Transfer>>(active.entrySet());
        for (Map.Entry<Object, Transfer> entry : entries) {
            Object player = entry.getKey();
            Transfer transfer = entry.getValue();
            Payload payload = transfer.payload;
            if (transfer.next >= payload.chunks.size()) {
                sentVersions.put(player, Integer.valueOf(payload.version));
                active.remove(player);
                continue;
            }
            int index = transfer.next++;
            result.add(new Outgoing(player, payload.version, index, payload.chunks.size(), payload.chunks.get(index)));
            if (transfer.next >= payload.chunks.size()) {
                sentVersions.put(player, Integer.valueOf(payload.version));
                active.remove(player);
            }
        }
        return result;
    }

    public boolean hasPending(Object player) {
        return active.containsKey(player);
    }

    public void forget(Object player) {
        active.remove(player);
        sentVersions.remove(player);
    }

    public void clear() {
        active.clear();
        sentVersions.clear();
    }
}
