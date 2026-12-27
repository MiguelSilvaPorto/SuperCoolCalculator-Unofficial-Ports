/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item/fluid key wire encoding adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file network/CraftPlanPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

import cpw.mods.fml.common.network.ByteBufUtils;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.netty.buffer.ByteBuf;

/**
 * Compact wire format for item and fluid keys used by order packets and the craftable set. Numeric
 * item ids are the 1.7.10 registry ids (small and stable for one running server and its clients);
 * NBT is written as a compressed-stream NBT compound. Resolvers are injectable so codecs can be
 * tested without the Minecraft item or fluid registry.
 */
public final class OrderWire {

    public interface Resolver {

        int itemId(Item item);

        Item item(int id);

        String fluidName(Fluid fluid);

        Fluid fluid(String name);
    }

    public static final Resolver REGISTRY = new Resolver() {

        @Override
        public int itemId(Item item) {
            if (item == null) {
                return -1;
            }
            try {
                return Item.getIdFromItem(item);
            } catch (RuntimeException e) {
                return -1;
            } catch (LinkageError e) {
                return -1;
            }
        }

        @Override
        public Item item(int id) {
            if (id < 0) {
                return null;
            }
            try {
                return Item.getItemById(id);
            } catch (RuntimeException e) {
                return null;
            } catch (LinkageError e) {
                return null;
            }
        }

        @Override
        public String fluidName(Fluid fluid) {
            if (fluid == null) {
                return null;
            }
            try {
                return fluid.getName();
            } catch (RuntimeException e) {
                return null;
            }
        }

        @Override
        public Fluid fluid(String name) {
            if (name == null || name.isEmpty()) {
                return null;
            }
            try {
                return FluidRegistry.getFluid(name);
            } catch (RuntimeException e) {
                return null;
            } catch (LinkageError e) {
                return null;
            }
        }
    };

    private OrderWire() {}

    public static void writeKey(DataOutputStream out, ItemKey key, Resolver resolver) throws IOException {
        int id = resolver.itemId(key == null ? null : key.getItem());
        if (key == null || id < 0) {
            throw new IOException("item key cannot be encoded");
        }
        out.writeInt(id);
        out.writeInt(key.getDamage());
        NBTTagCompound tag = key.getTag();
        out.writeBoolean(tag != null);
        if (tag != null) {
            CompressedStreamTools.write(tag, out);
        }
    }

    public static ItemKey readKey(DataInputStream in, Resolver resolver) throws IOException {
        int id = in.readInt();
        int damage = in.readInt();
        boolean hasTag = in.readBoolean();
        NBTTagCompound tag = hasTag ? CompressedStreamTools.read(in) : null;
        Item item = resolver.item(id);
        if (item == null) {
            throw new IOException("unknown item id " + id);
        }
        ItemStack stack = new ItemStack(item, 1, damage);
        if (tag != null) {
            stack.stackTagCompound = tag;
        }
        ItemKey key = ItemKey.of(stack);
        if (key == null) {
            throw new IOException("item key is empty");
        }
        return key;
    }

    public static void writeFluid(DataOutputStream out, FluidKey key, Resolver resolver) throws IOException {
        String name = key == null ? null : resolver.fluidName(key.getFluid());
        if (name == null || name.isEmpty()) {
            throw new IOException("fluid key cannot be encoded");
        }
        out.writeUTF(name);
        NBTTagCompound tag = key.getTag();
        out.writeBoolean(tag != null);
        if (tag != null) {
            CompressedStreamTools.write(tag, out);
        }
    }

    public static FluidKey readFluid(DataInputStream in, Resolver resolver) throws IOException {
        String name = in.readUTF();
        boolean hasTag = in.readBoolean();
        NBTTagCompound tag = hasTag ? CompressedStreamTools.read(in) : null;
        Fluid fluid = resolver.fluid(name);
        if (fluid == null) {
            throw new IOException("unknown fluid " + name);
        }
        return FluidKey.of(fluid, tag);
    }

    public static void writeKeyBuf(ByteBuf buf, ItemKey key, Resolver resolver) throws IOException {
        int id = resolver.itemId(key == null ? null : key.getItem());
        if (key == null || id < 0) {
            throw new IOException("item key cannot be encoded");
        }
        buf.writeInt(id);
        buf.writeInt(key.getDamage());
        NBTTagCompound tag = key.getTag();
        buf.writeBoolean(tag != null);
        if (tag != null) {
            ByteBufUtils.writeTag(buf, tag);
        }
    }

    public static ItemKey readKeyBuf(ByteBuf buf, Resolver resolver) throws IOException {
        int id = buf.readInt();
        int damage = buf.readInt();
        boolean hasTag = buf.readBoolean();
        NBTTagCompound tag = null;
        if (hasTag) {
            tag = ByteBufUtils.readTag(buf);
            if (tag == null) {
                throw new IOException("missing NBT tag");
            }
        }
        Item item = resolver.item(id);
        if (item == null) {
            throw new IOException("unknown item id " + id);
        }
        ItemStack stack = new ItemStack(item, 1, damage);
        if (tag != null) {
            stack.stackTagCompound = tag;
        }
        ItemKey key = ItemKey.of(stack);
        if (key == null) {
            throw new IOException("item key is empty");
        }
        return key;
    }

    public static void writeVarInt(DataOutputStream out, int value) throws IOException {
        int current = value;
        while ((current & ~0x7F) != 0) {
            out.writeByte((current & 0x7F) | 0x80);
            current >>>= 7;
        }
        out.writeByte(current);
    }

    public static int readVarInt(DataInputStream in) throws IOException {
        int result = 0;
        for (int shift = 0; shift < 35; shift += 7) {
            int next = in.readUnsignedByte();
            result |= (next & 0x7F) << shift;
            if ((next & 0x80) == 0) {
                return result;
            }
        }
        throw new IOException("varint too long");
    }

    public static void writeVarLong(DataOutputStream out, long value) throws IOException {
        long current = value;
        while ((current & ~0x7FL) != 0L) {
            out.writeByte((int) ((current & 0x7FL) | 0x80L));
            current >>>= 7;
        }
        out.writeByte((int) current);
    }

    public static long readVarLong(DataInputStream in) throws IOException {
        long result = 0L;
        for (int shift = 0; shift < 70; shift += 7) {
            int next = in.readUnsignedByte();
            result |= (long) (next & 0x7F) << shift;
            if ((next & 0x80) == 0) {
                return result;
            }
        }
        throw new IOException("varlong too long");
    }

    public static long packItemDamage(int itemId, int damage) {
        return ((long) itemId << 32) | (damage & 0xFFFFFFFFL);
    }

    public static int packedItemId(long packed) {
        return (int) (packed >> 32);
    }

    public static int packedDamage(long packed) {
        return (int) packed;
    }
}
