package io.github.miguelsilvaporto.sccport.terminal.network;

import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.github.miguelsilvaporto.sccport.terminal.CraftingGridState;
import io.netty.buffer.ByteBuf;

/** Client request for a NEI recipe transfer into the nine crafting grid slots. */
public final class CraftingTransferMessage implements IMessage {

    public static final int MAX_BYTES = NetworkMessageGuard.MAX_BYTES;

    private int x;
    private int y;
    private int z;
    private final ItemStack[] targets = new ItemStack[CraftingGridState.SLOTS];
    private boolean valid = true;

    public CraftingTransferMessage() {}

    public CraftingTransferMessage(int x, int y, int z, ItemStack[] targets) {
        this.x = x;
        this.y = y;
        this.z = z;
        for (int i = 0; i < CraftingGridState.SLOTS; i++) {
            ItemStack stack = targets != null && i < targets.length ? targets[i] : null;
            this.targets[i] = stack == null ? null : stack.copy();
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf == null || buf.readableBytes() > MAX_BYTES) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            for (int i = 0; i < CraftingGridState.SLOTS; i++) {
                targets[i] = ByteBufUtils.readItemStack(buf);
                if (targets[i] != null && (targets[i].stackSize <= 0 || targets[i].getItem() == null)) {
                    targets[i] = null;
                }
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
        for (int i = 0; i < CraftingGridState.SLOTS; i++) {
            ByteBufUtils.writeItemStack(buf, targets[i]);
        }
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

    public ItemStack[] getTargets() {
        ItemStack[] copy = new ItemStack[CraftingGridState.SLOTS];
        for (int i = 0; i < copy.length; i++) {
            copy[i] = targets[i] == null ? null : targets[i].copy();
        }
        return copy;
    }
}
