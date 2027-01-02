/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Chunked set delivery adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * craftable list handling in client/screen/NetworkTerminalScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Per-open-terminal delivery of available item changes: the first answer is a full set, later
 * answers are only removed and added keys relative to the last completed transfer. One chunk
 * goes out per server tick; a newer answer replaces an incomplete pending transfer and is again
 * computed from the last set the client actually completed.
 */
public final class AvailableDelivery {

    public static final class Outgoing {

        private final int x;
        private final int y;
        private final int z;
        private final int version;
        private final int chunkIndex;
        private final int chunkCount;
        private final byte[] data;

        Outgoing(int x, int y, int z, int version, int chunkIndex, int chunkCount, byte[] data) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.version = version;
            this.chunkIndex = chunkIndex;
            this.chunkCount = chunkCount;
            this.data = data;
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

    private final int x;
    private final int y;
    private final int z;
    private final OrderWire.Resolver resolver;

    private Set<ItemKey> delivered = Collections.emptySet();
    private boolean hasDelivered;
    private int deliveredVersion;
    private int nextVersion = 1;

    private Set<ItemKey> pendingTarget;
    private List<byte[]> pendingChunks;
    private int pendingVersion;
    private int pendingNext;

    public AvailableDelivery(int x, int y, int z, OrderWire.Resolver resolver) {
        if (resolver == null) {
            throw new IllegalArgumentException("resolver");
        }
        this.x = x;
        this.y = y;
        this.z = z;
        this.resolver = resolver;
    }

    public boolean hasDelivered() {
        return hasDelivered;
    }

    public int getDeliveredVersion() {
        return deliveredVersion;
    }

    public Set<ItemKey> getDelivered() {
        return delivered;
    }

    public boolean hasPending() {
        return pendingChunks != null;
    }

    /**
     * Queues the difference between the last completed delivery and {@code target}. Returns true
     * when a message was prepared. A pending older transfer is replaced.
     */
    public boolean offer(Set<ItemKey> target) {
        LinkedHashSet<ItemKey> next = new LinkedHashSet<ItemKey>();
        if (target != null) {
            for (ItemKey key : target) {
                if (key != null) {
                    next.add(key);
                }
            }
        }
        Set<ItemKey> targetSet = Collections.unmodifiableSet(next);
        if (hasDelivered && targetSet.equals(delivered)) {
            pendingChunks = null;
            pendingTarget = null;
            pendingNext = 0;
            return false;
        }
        if (pendingChunks != null && targetSet.equals(pendingTarget)) {
            return false;
        }
        boolean full = !hasDelivered;
        Set<ItemKey> removed = new LinkedHashSet<ItemKey>();
        Set<ItemKey> added = new LinkedHashSet<ItemKey>();
        if (full) {
            added.addAll(targetSet);
        } else {
            for (ItemKey key : delivered) {
                if (!targetSet.contains(key)) {
                    removed.add(key);
                }
            }
            for (ItemKey key : targetSet) {
                if (!delivered.contains(key)) {
                    added.add(key);
                }
            }
        }
        int prettyVersion = nextVersion++;
        if (prettyVersion == 0) {
            prettyVersion = nextVersion++;
        }
        byte[] compressed = AvailableCodec.encode(
            new AvailableCodec.Payload(full, prettyVersion, hasDelivered ? deliveredVersion : 0, removed, added),
            resolver);
        List<byte[]> chunks = split(compressed, OrderAvailableMessage.MAX_CHUNK_BYTES);
        if (chunks.isEmpty() || chunks.size() > OrderAvailableMessage.MAX_CHUNKS) {
            return false;
        }
        pendingTarget = targetSet;
        pendingChunks = chunks;
        pendingVersion = prettyVersion;
        pendingNext = 0;
        return true;
    }

    /** Sends the next chunk of the pending transfer, or returns null when nothing is pending. */
    public Outgoing tick() {
        if (pendingChunks == null) {
            return null;
        }
        int index = pendingNext++;
        Outgoing outgoing = new Outgoing(
            x,
            y,
            z,
            pendingVersion,
            index,
            pendingChunks.size(),
            pendingChunks.get(index));
        if (pendingNext >= pendingChunks.size()) {
            delivered = pendingTarget;
            hasDelivered = true;
            deliveredVersion = pendingVersion;
            pendingChunks = null;
            pendingTarget = null;
            pendingNext = 0;
        }
        return outgoing;
    }

    /** A complete set, packed once on a worker thread for every window that shows it. */
    static final class Ready {

        private static final java.util.concurrent.atomic.AtomicInteger VERSIONS = new java.util.concurrent.atomic.AtomicInteger();

        private final Set<ItemKey> target;
        private final int version;
        private final List<byte[]> chunks;

        Ready(Set<ItemKey> target, OrderWire.Resolver resolver) {
            this.target = Collections.unmodifiableSet(target);
            this.version = VERSIONS.incrementAndGet();
            this.chunks = split(
                AvailableCodec.encode(
                    new AvailableCodec.Payload(true, version, 0, Collections.<ItemKey>emptySet(), this.target),
                    resolver),
                OrderAvailableMessage.MAX_CHUNK_BYTES);
        }

        boolean holds(Set<ItemKey> other) {
            return target.equals(other);
        }
    }

    /** Sends a set that was packed before; a window gets either these or those of {@link #offer(Set)}, never both. */
    void offer(Ready ready) {
        if (ready == null || ready.target == (pendingChunks != null ? pendingTarget : hasDelivered ? delivered : null)
            || ready.chunks.size() > OrderAvailableMessage.MAX_CHUNKS) {
            return;
        }
        pendingTarget = ready.target;
        pendingChunks = ready.chunks;
        pendingVersion = ready.version;
        pendingNext = 0;
    }

    /** Client missed a delta: the next answer must replace its set with a full one. */
    public void requestFull() {
        hasDelivered = false;
        delivered = Collections.emptySet();
        pendingChunks = null;
        pendingTarget = null;
        pendingNext = 0;
    }

    public void reset() {
        delivered = Collections.emptySet();
        hasDelivered = false;
        deliveredVersion = 0;
        pendingTarget = null;
        pendingChunks = null;
        pendingVersion = 0;
        pendingNext = 0;
        nextVersion = 1;
    }

    static List<byte[]> split(byte[] data, int maxChunk) {
        List<byte[]> chunks = new ArrayList<byte[]>();
        if (data == null || data.length == 0) {
            chunks.add(new byte[0]);
            return chunks;
        }
        int offset = 0;
        while (offset < data.length) {
            int length = Math.min(maxChunk, data.length - offset);
            byte[] chunk = new byte[length];
            System.arraycopy(data, offset, chunk, 0, length);
            chunks.add(chunk);
            offset += length;
        }
        return chunks;
    }
}
