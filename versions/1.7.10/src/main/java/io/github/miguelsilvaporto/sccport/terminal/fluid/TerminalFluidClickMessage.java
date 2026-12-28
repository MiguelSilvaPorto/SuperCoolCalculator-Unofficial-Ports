package io.github.miguelsilvaporto.sccport.terminal.fluid;

import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.netty.buffer.ByteBuf;

/** Client request for a fluid row or container click in the terminal. The server checks all fields. */
public final class TerminalFluidClickMessage implements IMessage {

    public static final int MODE_ROW = 1;
    public static final int MODE_CARRIED = 2;

    public static final int MAX_WIRE_BYTES = NetworkMessageGuard.MAX_BYTES;
    public static final int MAX_NAME_LENGTH = 256;

    /** Empty limit: drain the whole container. */
    public static final int LIMIT_ALL = 0;
    /** Limit for Shift-right: one bucket. */
    public static final int LIMIT_ONE_BUCKET = 1000;

    private int x;
    private int y;
    private int z;
    private int mode;
    private int button;
    private boolean shift;
    private boolean ctrl;
    private String fluidName = "";
    private boolean hasTag;
    private NBTTagCompound tag;
    private int amount;
    private boolean valid = true;

    public TerminalFluidClickMessage() {}

    public TerminalFluidClickMessage(int x, int y, int z, int mode, int button, boolean shift, boolean ctrl,
        String fluidName, NBTTagCompound tag, int amount) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.mode = mode;
        this.button = button;
        this.shift = shift;
        this.ctrl = ctrl;
        this.fluidName = fluidName == null ? "" : fluidName;
        if (tag != null) {
            this.hasTag = true;
            this.tag = (NBTTagCompound) tag.copy();
        }
        this.amount = amount;
    }

    public static TerminalFluidClickMessage row(int x, int y, int z, TerminalFluidKey fluid, int button, boolean shift,
        boolean ctrl) {
        return new TerminalFluidClickMessage(
            x,
            y,
            z,
            MODE_ROW,
            button,
            shift,
            ctrl,
            fluid == null ? "" : fluid.getName(),
            fluid == null ? null : fluid.getTag(),
            0);
    }

    public static TerminalFluidClickMessage carried(int x, int y, int z, TerminalFluidKey fluid, int button,
        boolean shift, boolean ctrl, int amount) {
        return new TerminalFluidClickMessage(
            x,
            y,
            z,
            MODE_CARRIED,
            button,
            shift,
            ctrl,
            fluid == null ? "" : fluid.getName(),
            fluid == null ? null : fluid.getTag(),
            amount);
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
            mode = buf.readInt();
            button = buf.readInt();
            shift = buf.readBoolean();
            ctrl = buf.readBoolean();
            fluidName = ByteBufUtils.readUTF8String(buf);
            if (fluidName == null) {
                fluidName = "";
            }
            if (fluidName.length() > MAX_NAME_LENGTH) {
                valid = false;
                return;
            }
            hasTag = buf.readBoolean();
            if (hasTag) {
                if (buf.readableBytes() <= 0) {
                    valid = false;
                    return;
                }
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
        buf.writeInt(mode);
        buf.writeInt(button);
        buf.writeBoolean(shift);
        buf.writeBoolean(ctrl);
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

    /** Wire integrity only, as TerminalClickMessage; the server still validates every field. */
    public boolean isWellFormed(TerminalFluidCodec.FluidNameResolver resolver) {
        if (!valid || resolver == null) {
            return false;
        }
        if (mode != MODE_ROW && mode != MODE_CARRIED) {
            return false;
        }
        if (button != 0 && button != 1) {
            return false;
        }
        if (mode == MODE_ROW) {
            if (amount != 0 || fluidName.isEmpty()) {
                return false;
            }
        } else {
            int expectedAmount = shift && !ctrl ? LIMIT_ONE_BUCKET : LIMIT_ALL;
            if (amount != expectedAmount) {
                return false;
            }
            if (fluidName.isEmpty() && hasTag) {
                return false;
            }
        }
        if (!fluidName.isEmpty()) {
            if (fluidName.length() > MAX_NAME_LENGTH) {
                return false;
            }
            if (resolver.fluidFor(fluidName) == null) {
                return false;
            }
        }
        return true;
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

    public int getMode() {
        return mode;
    }

    public int getButton() {
        return button;
    }

    public boolean isShift() {
        return shift;
    }

    public boolean isCtrl() {
        return ctrl;
    }

    public String getFluidName() {
        return fluidName;
    }

    public NBTTagCompound getTag() {
        return tag == null ? null : (NBTTagCompound) tag.copy();
    }

    public int getAmount() {
        return amount;
    }
}
