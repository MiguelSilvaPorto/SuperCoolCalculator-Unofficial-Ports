/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client -> server pocket wheel action: 0 TAKE, 1 PUT_AWAY, 2 OPEN, 3 BEST_TOOL.
 */
package io.github.miguelsilvaporto.sccport.tools;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** Pocket action request. */
public final class PocketActionMessage implements IMessage {

    private int action;
    private int slot;
    private boolean valid;

    public PocketActionMessage() {}

    public PocketActionMessage(int action, int slot) {
        this.action = action;
        this.slot = slot;
        this.valid = isValidAction(action);
    }

    public static boolean isValidAction(int action) {
        return action >= 0 && action <= 3;
    }

    public int action() {
        return action;
    }

    public int slot() {
        return slot;
    }

    public boolean isValid() {
        return valid && isValidAction(action);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        if (buf == null || buf.readableBytes() < 8) {
            valid = false;
            return;
        }
        action = buf.readInt();
        slot = buf.readInt();
        valid = isValidAction(action) && slot >= -1;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(action);
        buf.writeInt(slot);
    }
}
