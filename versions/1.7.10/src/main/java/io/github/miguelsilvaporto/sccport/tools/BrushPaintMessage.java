/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client -> server Design Brush gear picker request.
 * Slot mapping: 0..3 = armor inventory, 4..39 = main inventory 0..35.
 */
package io.github.miguelsilvaporto.sccport.tools;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** Paints one carried gear stack selected in the brush window. */
public final class BrushPaintMessage implements IMessage {

    public static final int ARMOR_SLOTS = 4;
    public static final int MAIN_SLOTS = 36;
    public static final int TOTAL_SLOTS = ARMOR_SLOTS + MAIN_SLOTS;

    private int slot;
    private boolean valid;

    public BrushPaintMessage() {}

    public BrushPaintMessage(int slot) {
        this.slot = slot;
        this.valid = validSlot(slot);
    }

    public static boolean validSlot(int slot) {
        return slot >= 0 && slot < TOTAL_SLOTS;
    }

    public int slot() {
        return slot;
    }

    public boolean isValid() {
        return valid && validSlot(slot);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        if (buf == null || buf.readableBytes() < 4) {
            valid = false;
            return;
        }
        slot = buf.readInt();
        valid = validSlot(slot);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(slot);
    }
}
