/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Chunk assembly adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * craftable list handling in client/screen/NetworkTerminalScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

/** Collects craftable set chunks of one version, in any arrival order. */
public final class CraftableAssembler {

    private int currentVersion;
    private int chunkCount;
    private byte[][] chunks;
    private int received;
    private int lastCompletedVersion;

    /**
     * Accepts one chunk and returns the joined compressed payload when all chunks of a version
     * arrived, otherwise null. Out-of-order chunks are kept; chunks of a new version discard the
     * incomplete previous transfer.
     */
    public byte[] accept(int version, int chunkIndex, int chunkCount, byte[] data) {
        if (chunkCount <= 0 || chunkCount > OrderCraftableMessage.MAX_CHUNKS
            || chunkIndex < 0
            || chunkIndex >= chunkCount
            || data == null
            || data.length > OrderCraftableMessage.MAX_CHUNK_BYTES) {
            return null;
        }
        if (chunks != null && version == currentVersion) {
            if (chunkCount != this.chunkCount) {
                return null;
            }
            if (chunks[chunkIndex] != null) {
                return null;
            }
        } else {
            if (version == lastCompletedVersion) {
                return null;
            }
            currentVersion = version;
            this.chunkCount = chunkCount;
            chunks = new byte[chunkCount][];
            received = 0;
        }
        chunks[chunkIndex] = data;
        received++;
        if (received < chunkCount) {
            return null;
        }
        int total = 0;
        for (byte[] chunk : chunks) {
            if (chunk == null) {
                return null;
            }
            total += chunk.length;
        }
        byte[] joined = new byte[total];
        int offset = 0;
        for (byte[] chunk : chunks) {
            System.arraycopy(chunk, 0, joined, offset, chunk.length);
            offset += chunk.length;
        }
        chunks = null;
        currentVersion = 0;
        chunkCount = 0;
        received = 0;
        lastCompletedVersion = version;
        return joined;
    }

    public void reset() {
        chunks = null;
        currentVersion = 0;
        chunkCount = 0;
        received = 0;
        lastCompletedVersion = 0;
    }
}
