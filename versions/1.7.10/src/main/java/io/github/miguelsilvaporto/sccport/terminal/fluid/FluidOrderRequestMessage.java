package io.github.miguelsilvaporto.sccport.terminal.fluid;

import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** Client request to order new fluid from the terminal fluid view. */
public final class FluidOrderRequestMessage implements IMessage {

    public static final int DEFAULT_AMOUNT = 1000;
    public static final int MAX_WIRE_BYTES = 32768;
    public static final int MAX_NAME_LENGTH = 256;

    private int x;
    private int y;
    private int z;
    private String fluidName = "";
    private boolean hasTag;
    private NBTTagCompound tag;
    private int amount;
    private boolean valid = true;

    public FluidOrderRequestMessage() {}

    public FluidOrderRequestMessage(int x, int y, int z, TerminalFluidKey fluid, int amount) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.fluidName = fluid == null ? "" : fluid.getName();
        if (fluid != null && fluid.getTag() != null) {
            this.hasTag = true;
            this.tag = fluid.getTag();
        }
        this.amount = amount;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf.readableBytes() > MAX_WIRE_BYTES) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            fluidName = ByteBufUtils.readUTF8String(buf);
            if (fluidName == null || fluidName.length() > MAX_NAME_LENGTH) {
                valid = false;
                return;
            }
            hasTag = buf.readBoolean();
            if (hasTag) {
                tag = ByteBufUtils.readTag(buf);
                if (tag == null) {
                    valid = false;
                    return;
                }
            }
            amount = buf.readInt();
            if (buf.readableBytes() != 0) {
                valid = false;
            }
        } catch (RuntimeException e) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        ByteBufUtils.writeUTF8String(buf, fluidName == null ? "" : fluidName);
        buf.writeBoolean(hasTag);
        if (hasTag) {
            ByteBufUtils.writeTag(buf, tag);
        }
        buf.writeInt(amount);
    }

    public boolean isValid() {
        return valid;
    }

    public boolean isWellFormed(TerminalFluidCodec.FluidNameResolver resolver) {
        return valid && resolver != null
            && !fluidName.isEmpty()
            && fluidName.length() <= MAX_NAME_LENGTH
            && resolver.fluidFor(fluidName) != null
            && amount > 0
            && amount <= 1000000;
    }

    public TerminalFluidKey getFluidKey(TerminalFluidCodec.FluidNameResolver resolver) {
        if (fluidName == null || fluidName.isEmpty() || resolver == null) {
            return null;
        }
        return TerminalFluidKey.of(resolver.fluidFor(fluidName), tag);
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

    public int getAmount() {
        return amount;
    }
}
