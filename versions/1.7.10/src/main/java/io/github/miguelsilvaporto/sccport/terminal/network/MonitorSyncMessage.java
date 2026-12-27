/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client sync of monitor display state; only sent by the server to players close enough to see
 * the monitor and only after a displayed value changed (throttled by MonitorSyncTracker).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.network;

import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.common.network.ByteBufUtils;
import io.netty.buffer.ByteBuf;

public final class MonitorSyncMessage implements cpw.mods.fml.common.network.simpleimpl.IMessage {

    private int x;
    private int y;
    private int z;
    private int side;
    private int kind;
    private NBTTagCompound state = new NBTTagCompound();

    public MonitorSyncMessage() {}

    public MonitorSyncMessage(int x, int y, int z, int side, int kind, NBTTagCompound state) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.side = side;
        this.kind = kind;
        this.state = state == null ? new NBTTagCompound() : state;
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

    public int getSide() {
        return side;
    }

    public int getKind() {
        return kind;
    }

    public NBTTagCompound getState() {
        return state;
    }

    public boolean isValid() {
        return side >= -1 && side <= 5 && kind >= 0 && kind < 3 && state != null;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        side = buf.readByte();
        kind = buf.readByte();
        NBTTagCompound tag = ByteBufUtils.readTag(buf);
        state = tag == null ? new NBTTagCompound() : tag;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeByte(side);
        buf.writeByte(kind);
        ByteBufUtils.writeTag(buf, state == null ? new NBTTagCompound() : state);
    }
}
