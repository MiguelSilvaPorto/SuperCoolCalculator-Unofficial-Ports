package io.github.miguelsilvaporto.sccport.transfer;

import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** Server to client settings/status snapshot of one Transfer Calculator window. */
public final class TransferSyncMessage implements IMessage {

    private int dimension;
    private int x;
    private int y;
    private int z;
    private int side;
    private NBTTagCompound state;
    private boolean valid = true;

    public TransferSyncMessage() {}

    public TransferSyncMessage(int dimension, int x, int y, int z, int side, NBTTagCompound state) {
        this.dimension = dimension;
        this.x = x;
        this.y = y;
        this.z = z;
        this.side = side;
        this.state = state == null ? new NBTTagCompound() : (NBTTagCompound) state.copy();
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            dimension = buf.readInt();
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            side = buf.readInt();
            state = ByteBufUtils.readTag(buf);
            if (state == null) {
                valid = false;
                state = new NBTTagCompound();
            }
        } catch (RuntimeException e) {
            valid = false;
            state = new NBTTagCompound();
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(dimension);
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeInt(side);
        ByteBufUtils.writeTag(buf, state == null ? new NBTTagCompound() : state);
    }

    public boolean isValid() {
        return valid;
    }

    public int dimension() {
        return dimension;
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

    public int side() {
        return side;
    }

    public NBTTagCompound state() {
        return state == null ? new NBTTagCompound() : (NBTTagCompound) state.copy();
    }

    public static final class Handler implements IMessageHandler<TransferSyncMessage, IMessage> {

        @Override
        public IMessage onMessage(TransferSyncMessage message, MessageContext ctx) {
            if (message != null && message.valid) {
                TransferClientState.put(message);
            }
            return null;
        }
    }
}
