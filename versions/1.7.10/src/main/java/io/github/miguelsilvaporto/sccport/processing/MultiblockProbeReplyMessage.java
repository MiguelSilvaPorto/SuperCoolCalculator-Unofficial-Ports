/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server to client answer of one look-at multiblock probe.
 */
package io.github.miguelsilvaporto.sccport.processing;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** Role, number and optional state reason of the looked-at multiblock part. */
public final class MultiblockProbeReplyMessage implements IMessage {

    private static final int MAX_TEXT = 128;

    private int dimension;
    private int x;
    private int y;
    private int z;
    private int number;
    private String roleId = "";
    private String stateKey = "";
    private boolean valid = true;

    public MultiblockProbeReplyMessage() {}

    public MultiblockProbeReplyMessage(int dimension, int x, int y, int z, String roleId, int number,
        String stateKey) {
        this.dimension = dimension;
        this.x = x;
        this.y = y;
        this.z = z;
        this.number = number;
        this.roleId = clip(roleId);
        this.stateKey = clip(stateKey);
    }

    private static String clip(String value) {
        if (value == null) {
            return "";
        }
        return value.length() <= MAX_TEXT ? value : value.substring(0, MAX_TEXT);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            dimension = buf.readInt();
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            number = buf.readInt();
            roleId = clip(ByteBufUtils.readUTF8String(buf));
            stateKey = clip(ByteBufUtils.readUTF8String(buf));
        } catch (RuntimeException e) {
            valid = false;
            roleId = "";
            stateKey = "";
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(dimension);
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeInt(number);
        ByteBufUtils.writeUTF8String(buf, clip(roleId));
        ByteBufUtils.writeUTF8String(buf, clip(stateKey));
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

    public int number() {
        return number;
    }

    public String roleId() {
        return roleId == null ? "" : roleId;
    }

    public String stateKey() {
        return stateKey == null ? "" : stateKey;
    }

    public static final class Handler implements IMessageHandler<MultiblockProbeReplyMessage, IMessage> {

        @Override
        public IMessage onMessage(MultiblockProbeReplyMessage message, MessageContext ctx) {
            if (message != null && message.valid) {
                ProcessingClientState.putProbe(
                    message.dimension,
                    message.x,
                    message.y,
                    message.z,
                    message.roleId,
                    message.number,
                    message.stateKey);
            }
            return null;
        }
    }
}
