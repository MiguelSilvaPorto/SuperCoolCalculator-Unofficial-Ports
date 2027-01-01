package io.github.miguelsilvaporto.sccport.terminal.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** Client request for one crafting grid slot click, a result click or Clear. */
public final class CraftingActionMessage implements IMessage {

    public static final int ACTION_GRID = 0;
    public static final int ACTION_RESULT = 1;
    public static final int ACTION_CLEAR = 2;
    /** The held stack is spread over several grid slots; see {@link #spread}. */
    public static final int ACTION_SPREAD = 3;
    /** Another result for a grid that fits several recipes; button 1 goes back. */
    public static final int ACTION_CHOICE = 4;

    private int x;
    private int y;
    private int z;
    private int action;
    private int slot;
    private int button;
    private boolean shift;
    private boolean valid = true;

    public CraftingActionMessage() {}

    public CraftingActionMessage(int x, int y, int z, int action, int slot, int button, boolean shift) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.action = action;
        this.slot = slot;
        this.button = button;
        this.shift = shift;
    }

    /** One bit for each of the nine slots: eight in the slot field, the ninth in the shift field. */
    public static CraftingActionMessage spread(int x, int y, int z, int slots, int button) {
        return new CraftingActionMessage(x, y, z, ACTION_SPREAD, (byte) slots, button, (slots & 0x100) != 0);
    }

    public int getSpreadSlots() {
        return slot & 0xFF | (shift ? 0x100 : 0);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            action = buf.readUnsignedByte();
            slot = buf.readByte();
            button = buf.readUnsignedByte();
            shift = buf.readBoolean();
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
        buf.writeByte(action);
        buf.writeByte(slot);
        buf.writeByte(button);
        buf.writeBoolean(shift);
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

    public int getAction() {
        return action;
    }

    public int getSlot() {
        return slot;
    }

    public int getButton() {
        return button;
    }

    public boolean isShift() {
        return shift;
    }
}
