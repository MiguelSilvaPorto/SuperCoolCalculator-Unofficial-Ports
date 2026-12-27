package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.List;

/** Collects numbered list chunks until a complete list is available. */
public final class TerminalListAssembler {

    public static final class Complete {

        private final int sequence;
        private final boolean hasNetwork;
        private final boolean limitReached;
        private final byte[] data;

        private Complete(int sequence, boolean hasNetwork, boolean limitReached, byte[] data) {
            this.sequence = sequence;
            this.hasNetwork = hasNetwork;
            this.limitReached = limitReached;
            this.data = data;
        }

        public int getSequence() {
            return sequence;
        }

        public boolean hasNetwork() {
            return hasNetwork;
        }

        public boolean isLimitReached() {
            return limitReached;
        }

        public byte[] getData() {
            return data;
        }
    }

    private int currentSequence = Integer.MIN_VALUE;
    private int chunkCount;
    private boolean hasNetwork;
    private boolean limitReached;
    private byte[][] chunks;
    private int received;
    private int lastCompletedSequence = Integer.MIN_VALUE;

    public Complete accept(int sequence, int chunkIndex, int chunkCount, boolean hasNetwork, boolean limitReached,
        byte[] data) {
        if (chunkCount <= 0 || chunkIndex < 0 || chunkIndex >= chunkCount || data == null) {
            return null;
        }
        if (chunks != null && sequence == currentSequence) {
            if (chunkCount != this.chunkCount || hasNetwork != this.hasNetwork || limitReached != this.limitReached) {
                return null;
            }
            if (chunks[chunkIndex] != null) {
                return null;
            }
        } else {
            if (sequence == lastCompletedSequence) {
                return null;
            }
            currentSequence = sequence;
            this.chunkCount = chunkCount;
            this.hasNetwork = hasNetwork;
            this.limitReached = limitReached;
            chunks = new byte[chunkCount][];
            received = 0;
        }
        chunks[chunkIndex] = data;
        received++;
        if (received < chunkCount) {
            return null;
        }
        List<byte[]> parts = new ArrayList<byte[]>(chunkCount);
        for (int i = 0; i < chunkCount; i++) {
            parts.add(chunks[i]);
        }
        byte[] joined;
        try {
            joined = TerminalItemCodec.join(parts);
        } catch (IllegalArgumentException e) {
            chunks = null;
            currentSequence = Integer.MIN_VALUE;
            return null;
        }
        Complete complete = new Complete(sequence, hasNetwork, limitReached, joined);
        lastCompletedSequence = sequence;
        chunks = null;
        currentSequence = Integer.MIN_VALUE;
        chunkCount = 0;
        received = 0;
        return complete;
    }

    public void reset() {
        currentSequence = Integer.MIN_VALUE;
        chunkCount = 0;
        hasNetwork = false;
        limitReached = false;
        chunks = null;
        received = 0;
        lastCompletedSequence = Integer.MIN_VALUE;
    }
}
