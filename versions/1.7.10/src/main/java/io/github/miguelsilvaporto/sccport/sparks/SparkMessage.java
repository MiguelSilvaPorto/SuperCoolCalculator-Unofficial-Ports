package io.github.miguelsilvaporto.sccport.sparks;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.netty.buffer.ByteBuf;

/**
 * One server to client particle burst: kind, place, count, spread, speed, and for dust the
 * RGB/size, plus whether the burst belongs to the star animations setting. Every number is
 * checked again on the client.
 */
public final class SparkMessage implements IMessage {

    public static final int BYTES = 4 + 24 + 4 + 24 + 8 + 4 + 4 + 1;

    private int kindId;
    private double x;
    private double y;
    private double z;
    private int count;
    private double spreadX;
    private double spreadY;
    private double spreadZ;
    private double speed;
    private int color;
    private float size;
    private boolean star;
    private boolean valid = true;

    public SparkMessage() {}

    public SparkMessage(int kindId, double x, double y, double z, int count, double spreadX, double spreadY,
        double spreadZ, double speed, int color, float size, boolean star) {
        this.kindId = kindId;
        this.x = x;
        this.y = y;
        this.z = z;
        this.count = count;
        this.spreadX = spreadX;
        this.spreadY = spreadY;
        this.spreadZ = spreadZ;
        this.speed = speed;
        this.color = color;
        this.size = size;
        this.star = star;
        this.valid = uint8(validate(kindId, x, y, z, count, spreadX, spreadY, spreadZ, speed, color, size));
    }

    /** Pure validation used both when building and after decoding a message. */
    public static boolean validate(int kindId, double x, double y, double z, int count, double spreadX, double spreadY,
        double spreadZ, double speed, int color, float size) {
        if (SparkKind.byId(kindId) == null) {
            return false;
        }
        if (!SparkMath.validCoordinate(x) || !SparkMath.validCoordinate(y) || !SparkMath.validCoordinate(z)) {
            return false;
        }
        if (count < 0 || count > SparkMath.MAX_COUNT) {
            return false;
        }
        if (!validSpread(spreadX) || !validSpread(spreadY) || !validSpread(spreadZ)) {
            return false;
        }
        if (!SparkMath.finite(speed) || speed < 0.0D || speed > SparkMath.MAX_SPEED) {
            return false;
        }
        if (color < 0 || color > 0xFFFFFF) {
            return false;
        }
        if (!SparkMath.finite(size) || size < SparkMath.MIN_SIZE || size > SparkMath.MAX_SIZE) {
            return false;
        }
        return true;
    }

    private static boolean validSpread(double value) {
        return SparkMath.finite(value) && Math.abs(value) <= SparkMath.MAX_SPREAD;
    }

    private static boolean uint8(boolean value) {
        return value;
    }

    public SparkKind kind() {
        return SparkKind.byId(kindId);
    }

    public int kindId() {
        return kindId;
    }

    public double x() {
        return x;
    }

    public double y() {
        return y;
    }

    public double z() {
        return z;
    }

    public int count() {
        return count;
    }

    public double spreadX() {
        return spreadX;
    }

    public double spreadY() {
        return spreadY;
    }

    public double spreadZ() {
        return spreadZ;
    }

    public double speed() {
        return speed;
    }

    public int color() {
        return color;
    }

    public float size() {
        return size;
    }

    public boolean star() {
        return star;
    }

    public boolean isValid() {
        return valid && validate(kindId, x, y, z, count, spreadX, spreadY, spreadZ, speed, color, size);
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
            kindId = buf.readInt();
            x = buf.readDouble();
            y = buf.readDouble();
            z = buf.readDouble();
            count = buf.readInt();
            spreadX = buf.readDouble();
            spreadY = buf.readDouble();
            spreadZ = buf.readDouble();
            speed = buf.readDouble();
            color = buf.readInt();
            size = buf.readFloat();
            star = buf.readBoolean();
            valid = validate(kindId, x, y, z, count, spreadX, spreadY, spreadZ, speed, color, size);
        } catch (RuntimeException bad) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(kindId);
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeInt(count);
        buf.writeDouble(spreadX);
        buf.writeDouble(spreadY);
        buf.writeDouble(spreadZ);
        buf.writeDouble(speed);
        buf.writeInt(color);
        buf.writeFloat(size);
        buf.writeBoolean(star);
    }

    public static final class Handler implements IMessageHandler<SparkMessage, IMessage> {

        @Override
        public IMessage onMessage(SparkMessage message, MessageContext ctx) {
            if (message == null || !message.isValid() || ctx == null || ctx.side != Side.CLIENT) {
                return null;
            }
            try {
                if (SccPort.proxy != null) {
                    SccPort.proxy.handleSparkMessage(message);
                }
            } catch (RuntimeException error) {
                if (SccPort.LOG != null) {
                    SccPort.LOG.warn("Ignoring a bad spark message", error);
                }
            }
            return null;
        }
    }
}
