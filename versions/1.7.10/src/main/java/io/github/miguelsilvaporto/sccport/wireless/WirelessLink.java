/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item link tags adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WirelessLink.java and WirelessAccess.java (scc_antenna / scc_dim).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wireless;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** Immutable link between a wireless terminal/receiver item and a block position + dimension. */
public final class WirelessLink {

    public static final String TAG_POS = "scc_antenna";
    public static final String TAG_DIM = "scc_dim";
    public static final String RECEIVER_TAG_POS = "scc_link";
    public static final String RECEIVER_TAG_DIM = "scc_link_dim";

    private final int x;
    private final int y;
    private final int z;
    private final int dimension;

    public WirelessLink(int x, int y, int z, int dimension) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.dimension = dimension;
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    public int dimension() {
        return dimension;
    }

    public boolean matches(int px, int py, int pz, int pdim) {
        return x == px && y == py && z == pz && dimension == pdim;
    }

    public long packedPosition() {
        return packPosition(x, y, z);
    }

    public static long packPosition(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (y & 0xFFF) << 26) | (long) (z & 0x3FFFFFF);
    }

    public static int unpackX(long packed) {
        int value = (int) ((packed >>> 38) & 0x3FFFFFFL);
        return value >= 0x2000000 ? value - 0x4000000 : value;
    }

    public static int unpackY(long packed) {
        return (int) ((packed >>> 26) & 0xFFFL);
    }

    public static int unpackZ(long packed) {
        int value = (int) (packed & 0x3FFFFFFL);
        return value >= 0x2000000 ? value - 0x4000000 : value;
    }

    public static void write(ItemStack stack, int x, int y, int z, int dimension) {
        writeWithKeys(stack, TAG_POS, TAG_DIM, x, y, z, dimension);
    }

    public static void writeReceiver(ItemStack stack, int x, int y, int z, int dimension) {
        writeWithKeys(stack, RECEIVER_TAG_POS, RECEIVER_TAG_DIM, x, y, z, dimension);
    }

    private static void writeWithKeys(ItemStack stack, String posKey, String dimKey, int x, int y, int z,
        int dimension) {
        if (stack == null) {
            return;
        }
        NBTTagCompound tag = stack.hasTagCompound() ? (NBTTagCompound) stack.getTagCompound()
            .copy() : new NBTTagCompound();
        tag.setLong(posKey, packPosition(x, y, z));
        tag.setInteger(dimKey, dimension);
        stack.setTagCompound(tag);
    }

    public static void clear(ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) {
            return;
        }
        NBTTagCompound tag = (NBTTagCompound) stack.getTagCompound()
            .copy();
        tag.removeTag(TAG_POS);
        tag.removeTag(TAG_DIM);
        if (tag.hasNoTags()) {
            stack.setTagCompound(null);
        } else {
            stack.setTagCompound(tag);
        }
    }

    public static WirelessLink read(ItemStack stack) {
        return readWithKeys(stack, TAG_POS, TAG_DIM);
    }

    public static WirelessLink readReceiver(ItemStack stack) {
        return readWithKeys(stack, RECEIVER_TAG_POS, RECEIVER_TAG_DIM);
    }

    private static WirelessLink readWithKeys(ItemStack stack, String posKey, String dimKey) {
        if (stack == null || !stack.hasTagCompound()) {
            return null;
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (!tag.hasKey(posKey) || !tag.hasKey(dimKey)) {
            return null;
        }
        long packed = tag.getLong(posKey);
        return new WirelessLink(unpackX(packed), unpackY(packed), unpackZ(packed), tag.getInteger(dimKey));
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof WirelessLink)) {
            return false;
        }
        WirelessLink other = (WirelessLink) obj;
        return x == other.x && y == other.y && z == other.z && dimension == other.dimension;
    }

    @Override
    public int hashCode() {
        int result = x;
        result = 31 * result + y;
        result = 31 * result + z;
        result = 31 * result + dimension;
        return result;
    }

    @Override
    public String toString() {
        return x + "/" + y + "/" + z + "@" + dimension;
    }
}
