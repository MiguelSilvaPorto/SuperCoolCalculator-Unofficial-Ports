/*
 * Part of Super Cool Calculator (Unofficial Port). Own addition, not in the original.
 */
package io.github.miguelsilvaporto.sccport.growth;

import java.util.List;

/** Which picture of a plant is shown at a moment of its life, how large and around which middle. */
public final class PlantStage {

    /** Room on top of the block, in blocks. */
    private static final float WIDE = 0.95F;
    private static final float HIGH = 1.4F;
    /** A single block is not shown larger than this. */
    private static final float MOST = 0.8F;
    /** More blocks than this at the end: a tree, which stands there at once and then only becomes larger. */
    private static final int TREE = 8;
    private static final float SAPLING = 0.3F;

    private final int frame;
    private final float scale;
    private final float middleX;
    private final float middleZ;

    /** The size is taken from {@code sized}, the middle from the cells that are shown. */
    private PlantStage(int frame, byte[] cells, byte[] sized, float grown) {
        this.frame = frame;
        int[] shown = extent(cells);
        int[] full = extent(sized);
        int wide = Math.max(full[1] - full[0], full[3] - full[2]) + 1;
        this.scale = Math.min(MOST, Math.min(WIDE / wide, HIGH / (full[4] + 1))) * grown;
        this.middleX = (shown[0] + shown[1] + 1) / 2.0F;
        this.middleZ = (shown[2] + shown[3] + 1) / 2.0F;
    }

    /** Least and most x, least and most z, highest y. */
    private static int[] extent(byte[] cells) {
        int[] out = { 127, -128, 127, -128, 0 };
        for (int at = 0; at < cells.length; at += 4) {
            out[0] = Math.min(out[0], cells[at]);
            out[1] = Math.max(out[1], cells[at]);
            out[2] = Math.min(out[2], cells[at + 2]);
            out[3] = Math.max(out[3], cells[at + 2]);
            out[4] = Math.max(out[4], cells[at + 1]);
        }
        return out;
    }

    public static PlantStage of(List<byte[]> frames, float growth) {
        float at = Math.max(0.0F, Math.min(0.9999F, growth));
        int last = frames.size() - 1;
        byte[] grown = frames.get(last);
        if (grown.length / 4 > TREE) {
            if (last > 0 && at < SAPLING) {
                float part = at / SAPLING;
                int frame = Math.min(last - 1, (int) (part * last));
                return new PlantStage(frame, frames.get(frame), frames.get(frame), 0.4F + 0.3F * part);
            }
            float part = last > 0 ? (at - SAPLING) / (1.0F - SAPLING) : at;
            return new PlantStage(last, grown, grown, 0.4F + 0.6F * part);
        }
        int frame = (int) (at * frames.size());
        // One size for all of its life: a size for each picture made the plant shrink again and again.
        return new PlantStage(frame, frames.get(frame), grown, last == 0 ? 0.3F + 0.7F * at : 0.85F + 0.15F * at);
    }

    public int frame() {
        return frame;
    }

    public float scale() {
        return scale;
    }

    public float middleX() {
        return middleX;
    }

    public float middleZ() {
        return middleZ;
    }
}
