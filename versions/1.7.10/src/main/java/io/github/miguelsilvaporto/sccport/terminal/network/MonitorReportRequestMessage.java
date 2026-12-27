/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Calculator Monitor "Network report" button request; adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/ReportRequestPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

public final class MonitorReportRequestMessage implements IMessage {

    private int x;
    private int y;
    private int z;
    private int side;

    public MonitorReportRequestMessage() {}

    public MonitorReportRequestMessage(int x, int y, int z, int side) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.side = side;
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

    public boolean isValid() {
        return side >= -1 && side <= 5;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        side = buf.readByte();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeByte(side);
    }
}
