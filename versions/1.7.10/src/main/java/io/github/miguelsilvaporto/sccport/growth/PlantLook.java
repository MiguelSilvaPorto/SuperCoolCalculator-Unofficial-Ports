/*
 * Part of Super Cool Calculator (Unofficial Port). Own addition, not in the original.
 */
package io.github.miguelsilvaporto.sccport.growth;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;

/** What a plant looked like while it grew: some pictures of its real blocks, small enough for a packet. */
public final class PlantLook {

    static final int MOST_FRAMES = 8;
    /** Blocks of one picture that are sent; those that nobody can see are left out first. */
    static final int MOST_BLOCKS = 1500;

    /** A block of the plant; its data is that of its tile entity, or null. */
    public static final class Kind {

        private final Block block;
        private final int meta;
        private final NBTTagCompound data;

        Kind(Block block, int meta, NBTTagCompound data) {
            this.block = block;
            this.meta = meta;
            this.data = data;
        }

        public Block block() {
            return block;
        }

        public int meta() {
            return meta;
        }

        public NBTTagCompound data() {
            return data;
        }

        private boolean same(Kind other) {
            return block == other.block && meta == other.meta
                && (data == null ? other.data == null : data.equals(other.data));
        }
    }

    private final List<Kind> kinds = new ArrayList<Kind>();
    /** Four bytes for each block: x, height above the ground, z and the number of its kind. */
    private final List<byte[]> frames = new ArrayList<byte[]>();
    private int id;

    public List<Kind> kinds() {
        return kinds;
    }

    public List<byte[]> frames() {
        return frames;
    }

    /** The same for plants that look the same. */
    public int id() {
        return id;
    }

    /** Takes a picture of all that stands now. */
    void add(List<GrowthWorld.Cell> standing) {
        java.util.Set<Long> there = new java.util.HashSet<Long>();
        for (GrowthWorld.Cell cell : standing) {
            there.add(at(cell.x, cell.y, cell.z));
        }
        // Blocks of one kind in one picture belong to one plant and share their data.
        List<Kind> seen = new ArrayList<Kind>();
        byte[] picture = new byte[Math.min(standing.size(), MOST_BLOCKS) * 4];
        int size = 0;
        for (GrowthWorld.Cell cell : standing) {
            int height = cell.y - GrowthWorld.GROUND - 1;
            if (size == picture.length || Math.abs(cell.x) > 100
                || Math.abs(cell.z) > 100
                || height < 0
                || height > 120
                || hidden(there, cell)) {
                continue;
            }
            int kind = kindOf(cell, seen);
            if (kind > 127) {
                continue;
            }
            picture[size++] = (byte) cell.x;
            picture[size++] = (byte) height;
            picture[size++] = (byte) cell.z;
            picture[size++] = (byte) kind;
        }
        picture = Arrays.copyOf(picture, size);
        if (size == 0 || !frames.isEmpty() && Arrays.equals(frames.get(frames.size() - 1), picture)) {
            return;
        }
        if (frames.size() >= MOST_FRAMES * 4) {
            thin(MOST_FRAMES);
        }
        frames.add(picture);
    }

    private int kindOf(GrowthWorld.Cell cell, List<Kind> seen) {
        Kind found = null;
        for (Kind kind : seen) {
            if (kind.block == cell.block && kind.meta == cell.meta) {
                found = kind;
                break;
            }
        }
        if (found == null) {
            found = new Kind(cell.block, cell.meta, dataOf(cell.tile));
            seen.add(found);
        }
        for (int i = 0; i < kinds.size(); i++) {
            if (kinds.get(i)
                .same(found)) {
                return i;
            }
        }
        kinds.add(found);
        return kinds.size() - 1;
    }

    private static NBTTagCompound dataOf(TileEntity tile) {
        if (tile == null) {
            return null;
        }
        try {
            NBTTagCompound data = new NBTTagCompound();
            tile.writeToNBT(data);
            data.removeTag("x");
            data.removeTag("y");
            data.removeTag("z");
            return data;
        } catch (RuntimeException error) {
            return null;
        }
    }

    private static Long at(int x, int y, int z) {
        return Long.valueOf((x + 4096L) << 32 | (z + 4096L) << 16 | y);
    }

    private static boolean hidden(java.util.Set<Long> there, GrowthWorld.Cell cell) {
        return there.contains(at(cell.x + 1, cell.y, cell.z)) && there.contains(at(cell.x - 1, cell.y, cell.z))
            && there.contains(at(cell.x, cell.y + 1, cell.z))
            && there.contains(at(cell.x, cell.y - 1, cell.z))
            && there.contains(at(cell.x, cell.y, cell.z + 1))
            && there.contains(at(cell.x, cell.y, cell.z - 1));
    }

    /** Keeps the first and the last picture and some between them. */
    private void thin(int most) {
        if (frames.size() <= most) {
            return;
        }
        List<byte[]> kept = new ArrayList<byte[]>();
        for (int i = 0; i < most; i++) {
            kept.add(frames.get(i * (frames.size() - 1) / (most - 1)));
        }
        frames.clear();
        frames.addAll(kept);
    }

    /** No more pictures; null when there is nothing to see. */
    PlantLook done() {
        thin(MOST_FRAMES);
        number();
        return frames.isEmpty() ? null : this;
    }

    private void number() {
        int sum = 17;
        for (Kind kind : kinds) {
            sum = sum * 31 + Block.getIdFromBlock(kind.block);
            sum = sum * 31 + kind.meta;
            sum = sum * 31 + (kind.data == null ? 0
                : kind.data.toString()
                    .hashCode());
        }
        for (byte[] frame : frames) {
            sum = sum * 31 + Arrays.hashCode(frame);
        }
        id = sum;
    }

    NBTTagCompound write() {
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        for (Kind kind : kinds) {
            NBTTagCompound row = new NBTTagCompound();
            row.setInteger("Block", Block.getIdFromBlock(kind.block));
            row.setInteger("Meta", kind.meta);
            if (kind.data != null) {
                row.setTag("Data", kind.data);
            }
            list.appendTag(row);
        }
        tag.setTag("Kinds", list);
        tag.setInteger("Frames", frames.size());
        for (int i = 0; i < frames.size(); i++) {
            tag.setByteArray("F" + i, frames.get(i));
        }
        return tag;
    }

    static PlantLook read(NBTTagCompound tag) {
        PlantLook look = new PlantLook();
        NBTTagList list = tag.getTagList("Kinds", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound row = list.getCompoundTagAt(i);
            look.kinds.add(
                new Kind(
                    Block.getBlockById(row.getInteger("Block")),
                    row.getInteger("Meta"),
                    row.hasKey("Data", 10) ? row.getCompoundTag("Data") : null));
        }
        for (int i = 0; i < Math.min(MOST_FRAMES, tag.getInteger("Frames")); i++) {
            byte[] frame = tag.getByteArray("F" + i);
            boolean good = frame.length > 0 && frame.length % 4 == 0;
            for (int at = 3; good && at < frame.length; at += 4) {
                good = frame[at] >= 0 && frame[at] < look.kinds.size();
            }
            if (good) {
                look.frames.add(frame);
            }
        }
        return look.done();
    }
}
