/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client request for one of the extra terminal bar buttons, ported from the menu button
 * 2000014 (store inventory) and the hole dump payload of Super Cool Calculator 1.7.3 (MIT).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.network;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.github.miguelsilvaporto.sccport.terminal.TerminalTool;
import io.netty.buffer.ByteBuf;

/** Client to server: one tool action of the open terminal window. */
public final class TerminalToolMessage implements IMessage {

    private int x;
    private int y;
    private int z;
    private int op;
    private int source;
    private String key = "";
    private long amount;
    private boolean valid = true;

    public TerminalToolMessage() {}

    private TerminalToolMessage(int x, int y, int z, int op) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.op = op;
        this.source = TerminalTool.HOLE_NETWORK;
        this.key = "";
        this.amount = 0L;
    }

    public static TerminalToolMessage storeInventory(int x, int y, int z) {
        return new TerminalToolMessage(x, y, z, TerminalTool.OP_STORE_INVENTORY);
    }

    public static TerminalToolMessage netCheck(int x, int y, int z) {
        return new TerminalToolMessage(x, y, z, TerminalTool.OP_NET_CHECK);
    }

    public static TerminalToolMessage machineOverview(int x, int y, int z) {
        return new TerminalToolMessage(x, y, z, TerminalTool.OP_MACHINE_OVERVIEW);
    }

    public static TerminalToolMessage holeAsk(int x, int y, int z, int source, String key) {
        TerminalToolMessage message = new TerminalToolMessage(x, y, z, TerminalTool.OP_HOLE_ASK);
        message.source = source;
        message.key = key == null ? "" : key;
        if (!TerminalTool.validHoleSource(source) || message.key.length() > TerminalTool.MAX_TEXT) {
            message.valid = false;
        }
        return message;
    }

    public static TerminalToolMessage holeDump(int x, int y, int z, int source, String key, long amount) {
        TerminalToolMessage message = new TerminalToolMessage(x, y, z, TerminalTool.OP_HOLE_DUMP);
        message.source = source;
        message.key = key == null ? "" : key;
        message.amount = amount;
        if (!TerminalTool.validHoleSource(source) || message.key.length() > TerminalTool.MAX_TEXT
            || amount < 1L
            || amount > TerminalTool.MAX_HOLE_AMOUNT
            || (source == TerminalTool.HOLE_NETWORK && message.key.isEmpty())
            || (source == TerminalTool.HOLE_CARRIED && !message.key.isEmpty())) {
            message.valid = false;
        }
        return message;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf == null || buf.readableBytes() > NetworkMessageGuard.MAX_BYTES || buf.readableBytes() < 23) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            op = buf.readByte();
            source = buf.readByte();
            amount = buf.readLong();
            key = ByteBufUtils.readUTF8String(buf);
            if (key == null) {
                key = "";
            }
            if (!TerminalTool.validOp(op) || key.length() > TerminalTool.MAX_TEXT
                || amount < 0L
                || amount > TerminalTool.MAX_AMOUNT) {
                valid = false;
                return;
            }
            if (op == TerminalTool.OP_HOLE_ASK || op == TerminalTool.OP_HOLE_DUMP) {
                if (!TerminalTool.validHoleSource(source) || amount > TerminalTool.MAX_HOLE_AMOUNT) {
                    valid = false;
                    return;
                }
                boolean carried = source == TerminalTool.HOLE_CARRIED;
                if (carried && !key.isEmpty()) {
                    valid = false;
                    return;
                }
                if (!carried && key.isEmpty()) {
                    valid = false;
                    return;
                }
                if (op == TerminalTool.OP_HOLE_ASK && amount != 0L) {
                    valid = false;
                    return;
                }
                if (op == TerminalTool.OP_HOLE_DUMP && amount < 1L) {
                    valid = false;
                    return;
                }
            } else if (source != 0 || amount != 0L || !key.isEmpty()) {
                valid = false;
                return;
            }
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
        buf.writeByte(op);
        buf.writeByte(source);
        buf.writeLong(amount);
        ByteBufUtils.writeUTF8String(buf, key == null ? "" : key);
    }

    public boolean isValid() {
        return valid;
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

    public int getOp() {
        return op;
    }

    public int getSource() {
        return source;
    }

    public String getKey() {
        return key == null ? "" : key;
    }

    public long getAmount() {
        return amount;
    }
}
