package io.github.miguelsilvaporto.sccport.craft;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Immutable, name-based snapshot of an item stack. Used in recipe fingerprints and in cache files
 * so numeric item ids never leak into the cache.
 */
final class StackData {

    final Item item;
    final String name;
    final int damage;
    final int count;
    final byte[] nbt;
    private byte[] canonicalBytes;

    StackData(Item item, String name, int damage, int count, byte[] nbt) {
        this.item = item;
        this.name = name;
        this.damage = damage;
        this.count = count;
        this.nbt = nbt == null ? null : nbt.clone();
    }

    static StackData capture(ItemStack stack, ItemNames names) {
        if (stack == null) {
            return null;
        }
        Item item = stack.getItem();
        String name = item == null ? null : names.nameOf(item);
        byte[] nbt = stack.stackTagCompound == null ? null : NbtCodec.encode(stack.stackTagCompound);
        return new StackData(item, name, stack.getItemDamage(), stack.stackSize, nbt);
    }

    boolean isValid() {
        return item != null && count > 0;
    }

    ItemStack toStack() {
        if (item == null) {
            return null;
        }
        ItemStack stack = new ItemStack(item, count, damage);
        if (nbt != null) {
            try {
                stack.stackTagCompound = NbtCodec.decode(nbt);
            } catch (IOException e) {
                throw new IllegalStateException("invalid NBT in stack snapshot", e);
            }
        }
        return stack;
    }

    byte[] canonicalBytes() {
        if (canonicalBytes == null) {
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                DataOutputStream out = new DataOutputStream(bytes);
                NbtCodec.writeString(out, name);
                out.writeInt(damage);
                out.writeInt(count);
                if (nbt == null) {
                    out.writeBoolean(false);
                } else {
                    out.writeBoolean(true);
                    out.writeInt(nbt.length);
                    out.write(nbt);
                }
                out.flush();
                canonicalBytes = bytes.toByteArray();
            } catch (IOException e) {
                throw new IllegalStateException("could not encode stack data", e);
            }
        }
        return canonicalBytes;
    }

    void writeTo(DataOutputStream out) throws IOException {
        NbtCodec.writeString(out, name);
        out.writeInt(damage);
        out.writeInt(count);
        if (nbt == null) {
            out.writeInt(-1);
        } else {
            out.writeInt(nbt.length);
            out.write(nbt);
        }
    }

    static StackData readFrom(DataInputStream in, ItemNames names) throws IOException {
        String name = NbtCodec.readString(in);
        int damage = in.readInt();
        int count = in.readInt();
        int nbtLength = in.readInt();
        byte[] nbt = null;
        if (nbtLength >= 0) {
            if (nbtLength > 16 * 1024 * 1024 || nbtLength > in.available()) {
                throw new IOException("invalid NBT length in stack");
            }
            nbt = new byte[nbtLength];
            in.readFully(nbt);
        } else if (nbtLength != -1) {
            throw new IOException("invalid NBT marker in stack");
        }
        Item item = null;
        if (name != null) {
            item = names.itemOf(name);
            if (item == null) {
                throw new IOException("unknown item name " + name);
            }
        }
        return new StackData(item, name, damage, count, nbt);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof StackData)) {
            return false;
        }
        StackData other = (StackData) obj;
        return damage == other.damage && count == other.count
            && (name == null ? other.name == null : name.equals(other.name))
            && Arrays.equals(nbt, other.nbt);
    }

    @Override
    public int hashCode() {
        int result = name == null ? 0 : name.hashCode();
        result = 31 * result + damage;
        result = 31 * result + count;
        result = 31 * result + Arrays.hashCode(nbt);
        return result;
    }

    @Override
    public String toString() {
        return name + ":" + damage + "x" + count + (nbt == null ? "" : "+nbt");
    }
}
