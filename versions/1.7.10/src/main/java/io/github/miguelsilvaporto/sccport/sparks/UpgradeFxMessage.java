package io.github.miguelsilvaporto.sccport.sparks;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.netty.buffer.ByteBuf;

/** Server to client: start the 19-tick tier-upgrade animation at a block position. */
public final class UpgradeFxMessage implements IMessage {

    public static final int BYTES = 20;

    private int x;
    private int y;
    private int z;
    private int fromRgb;
    private int toRgb;
    private boolean valid = true;

    public UpgradeFxMessage() {}

    public UpgradeFxMessage(int x, int y, int z, int fromRgb, int toRgb) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.fromRgb = SparkMath.maskRgb(fromRgb);
        this.toRgb = SparkMath.maskRgb(toRgb);
        this.valid = validPosition(x, y, z);
    }

    public static boolean validPosition(int x, int y, int z) {
        return Math.abs((long) x) <= SparkMath.MAX_COORD && Math.abs((long) y) <= SparkMath.MAX_COORD
            && Math.abs((long) z) <= SparkMath.MAX_COORD;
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

    public int fromRgb() {
        return fromRgb;
    }

    public int toRgb() {
        return toRgb;
    }

    public boolean isValid() {
        return valid && validPosition(x, y, z) && validRgb(fromRgb) && validRgb(toRgb);
    }

    private static boolean validRgb(int rgb) {
        return rgb >= 0 && rgb <= 0xFFFFFF;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf == null || buf.readableBytes() != BYTES) {
                valid = false;
                if (buf != null && buf.readableBytes() > 0) {
                    buf.skipBytes(buf.readableBytes());
                }
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            fromRgb = buf.readInt();
            toRgb = buf.readInt();
            valid = isValid();
        } catch (RuntimeException bad) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeInt(fromRgb);
        buf.writeInt(toRgb);
    }

    public static void send(net.minecraft.world.World world, int x, int y, int z, int fromRgb, int toRgb) {
        if (world == null || world.isRemote) {
            return;
        }
        UpgradeFxMessage message = new UpgradeFxMessage(x, y, z, fromRgb, toRgb);
        if (message.isValid()) {
            SparkNetwork.sendToNear(world, message, x + 0.5D, y + 0.5D, z + 0.5D, SparkNetwork.NEARBY_RADIUS);
        }
    }

    public static final class Handler implements IMessageHandler<UpgradeFxMessage, IMessage> {

        @Override
        public IMessage onMessage(UpgradeFxMessage message, MessageContext ctx) {
            if (message == null || !message.isValid() || ctx == null || ctx.side != Side.CLIENT) {
                return null;
            }
            try {
                if (SccPort.proxy != null) {
                    SccPort.proxy.handleUpgradeFxMessage(message);
                }
            } catch (RuntimeException error) {
                if (SccPort.LOG != null) {
                    SccPort.LOG.warn("Ignoring a bad upgrade effect message", error);
                }
            }
            return null;
        }
    }
}
