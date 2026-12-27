package io.github.miguelsilvaporto.sccport;

import java.nio.charset.StandardCharsets;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.miguelsilvaporto.sccport.client.ConnectorInfoClient;
import io.github.miguelsilvaporto.sccport.storage.ConnectorStatus;
import io.netty.buffer.ByteBuf;

/** Server to client snapshot of what one Storage Connector touches and how full it is. */
public class ConnectorInfoMessage implements IMessage {

    private int dimension;
    private int x;
    private int y;
    private int z;
    private int encodedSide;
    private int targetX;
    private int targetY;
    private int targetZ;
    private long fillUsed;
    private long fillTotal;
    private int status;
    private String blockKey;

    public ConnectorInfoMessage() {
        blockKey = "";
    }

    public ConnectorInfoMessage(int dimension, int x, int y, int z, int encodedSide, int targetX, int targetY,
        int targetZ, long fillUsed, long fillTotal, ConnectorStatus.Reason reason, String blockKey) {
        this.dimension = dimension;
        this.x = x;
        this.y = y;
        this.z = z;
        this.encodedSide = encodedSide;
        this.targetX = targetX;
        this.targetY = targetY;
        this.targetZ = targetZ;
        this.fillUsed = fillUsed;
        this.fillTotal = fillTotal;
        this.status = reason == null ? ConnectorStatus.Reason.NO_CONTAINER.ordinal() : reason.ordinal();
        this.blockKey = blockKey == null ? "" : blockKey;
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

    public int encodedSide() {
        return encodedSide;
    }

    public int targetX() {
        return targetX;
    }

    public int targetY() {
        return targetY;
    }

    public int targetZ() {
        return targetZ;
    }

    public long fillUsed() {
        return fillUsed;
    }

    public long fillTotal() {
        return fillTotal;
    }

    public ConnectorStatus.Reason reason() {
        ConnectorStatus.Reason[] values = ConnectorStatus.Reason.values();
        return status >= 0 && status < values.length ? values[status] : ConnectorStatus.Reason.FOREIGN_ERROR;
    }

    public String blockKey() {
        return blockKey;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        dimension = buf.readInt();
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        encodedSide = buf.readByte();
        targetX = buf.readInt();
        targetY = buf.readInt();
        targetZ = buf.readInt();
        fillUsed = buf.readLong();
        fillTotal = buf.readLong();
        status = buf.readByte();
        int length = buf.readInt();
        byte[] bytes = new byte[Math.max(0, Math.min(length, 512))];
        buf.readBytes(bytes);
        blockKey = new String(bytes, StandardCharsets.UTF_8);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(dimension);
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeByte(encodedSide);
        buf.writeInt(targetX);
        buf.writeInt(targetY);
        buf.writeInt(targetZ);
        buf.writeLong(fillUsed);
        buf.writeLong(fillTotal);
        buf.writeByte(status);
        byte[] bytes = blockKey.getBytes(StandardCharsets.UTF_8);
        buf.writeInt(bytes.length);
        buf.writeBytes(bytes);
    }

    public static class Handler implements IMessageHandler<ConnectorInfoMessage, IMessage> {

        @Override
        public IMessage onMessage(ConnectorInfoMessage message, MessageContext ctx) {
            ConnectorInfoClient.put(message);
            return null;
        }
    }
}
