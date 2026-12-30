/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client-to-server Security Terminal actions adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/SecurityEditPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.security;

import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;

/** One action of the Security Terminal window; everything is checked again on the server. */
public final class SecurityActionMessage implements IMessage {

    public static final int REFRESH = 0;
    public static final int ADD = 1;
    public static final int SET = 2;
    public static final int REMOVE = 3;
    public static final int CLAIM = 4;

    public static final int MAX_BYTES = 4096;

    private int x;
    private int y;
    private int z;
    private int side;
    private int action;
    private UUID target;
    private String name = "";
    private int bits;
    private boolean valid = true;

    public SecurityActionMessage() {}

    public SecurityActionMessage(int x, int y, int z, int side, int action, UUID target, String name, int bits) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.side = side;
        this.action = action;
        this.target = target;
        this.name = name == null ? "" : name;
        this.bits = bits;
    }

    public static SecurityActionMessage refresh(int x, int y, int z, int side) {
        return new SecurityActionMessage(x, y, z, side, REFRESH, null, "", 0);
    }

    public static SecurityActionMessage claim(int x, int y, int z, int side) {
        return new SecurityActionMessage(x, y, z, side, CLAIM, null, "", 0);
    }

    public static SecurityActionMessage add(int x, int y, int z, int side, String name, int bits) {
        return new SecurityActionMessage(x, y, z, side, ADD, null, name, bits);
    }

    public static SecurityActionMessage set(int x, int y, int z, int side, UUID target, int bits) {
        return new SecurityActionMessage(x, y, z, side, SET, target, "", bits);
    }

    public static SecurityActionMessage remove(int x, int y, int z, int side, UUID target) {
        return new SecurityActionMessage(x, y, z, side, REMOVE, target, "", 0);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf == null || buf.readableBytes() < 20 || buf.readableBytes() > MAX_BYTES) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            side = buf.readByte();
            action = buf.readByte();
            boolean hasTarget = buf.readBoolean();
            if (hasTarget) {
                target = new UUID(buf.readLong(), buf.readLong());
            }
            name = ByteBufUtils.readUTF8String(buf);
            bits = buf.readInt();
            if (name == null || name.length() > SecurityView.MAX_ACTION_NAME
                || side < -1
                || side > 5
                || action < REFRESH
                || action > CLAIM
                || buf.readableBytes() != 0) {
                valid = false;
            }
        } catch (RuntimeException exception) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeByte(side);
        buf.writeByte(action);
        buf.writeBoolean(target != null);
        if (target != null) {
            buf.writeLong(target.getMostSignificantBits());
            buf.writeLong(target.getLeastSignificantBits());
        }
        ByteBufUtils.writeUTF8String(buf, name == null ? "" : name);
        buf.writeInt(bits);
    }

    public boolean isValid() {
        return valid;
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

    public int action() {
        return action;
    }

    public UUID target() {
        return target;
    }

    public String name() {
        return name;
    }

    public int bits() {
        return bits;
    }

    public static final class Handler implements IMessageHandler<SecurityActionMessage, IMessage> {

        @Override
        public IMessage onMessage(SecurityActionMessage message, MessageContext ctx) {
            try {
                if (message == null || !message.valid
                    || ctx == null
                    || ctx.side != Side.SERVER
                    || ctx.getServerHandler() == null) {
                    return null;
                }
                EntityPlayerMP player = ctx.getServerHandler().playerEntity;
                SecurityServer.handleAction(player, message);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.SECURITY,
                    "Security action failed",
                    ignored);
                // A stale or forged action must never disconnect or crash the player.
            }
            return null;
        }
    }
}
