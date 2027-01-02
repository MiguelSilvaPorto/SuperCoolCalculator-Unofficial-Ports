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

    private PlantStage(int frame, byte[] cells, float grown) {
        this.frame = frame;
        int x1 = 127;
        int x2 = -128;
        int z1 = 127;
        int z2 = -128;
        int top = 0;
        for (int at = 0; at < cells.length; at += 4) {
            x1 = Math.min(x1, cells[at]);
            x2 = Math.max(x2, cells[at]);
            top = Math.max(top, cells[at + 1]);
            z1 = Math.min(z1, cells[at + 2]);
            z2 = Math.max(z2, cells[at + 2]);
        }
        int wide = Math.max(x2 - x1, z2 - z1) + 1;
        this.scale = Math.min(MOST, Math.min(WIDE / wide, HIGH / (top + 1))) * grown;
        this.middleX = (x1 + x2 + 1) / 2.0F;
        this.middleZ = (z1 + z2 + 1) / 2.0F;
    }

    public static PlantStage of(List<byte[]> frames, float growth) {
        float at = Math.max(0.0F, Math.min(0.9999F, growth));
        int last = frames.size() - 1;
        if (frames.get(last).length / 4 > TREE) {
            if (last > 0 && at < SAPLING) {
                float part = at / SAPLING;
                int frame = Math.min(last - 1, (int) (part * last));
                return new PlantStage(frame, frames.get(frame), 0.4F + 0.3F * part);
            }
            float part = last > 0 ? (at - SAPLING) / (1.0F - SAPLING) : at;
            return new PlantStage(last, frames.get(last), 0.35F + 0.65F * part);
        }
        int frame = (int) (at * frames.size());
        float part = at * frames.size() - frame;
        return new PlantStage(frame, frames.get(frame), last == 0 ? 0.3F + 0.7F * at : 0.9F + 0.1F * part);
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
