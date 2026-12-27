package io.github.miguelsilvaporto.sccport.terminal.network;

import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.github.miguelsilvaporto.sccport.terminal.CraftingGridState;
import io.netty.buffer.ByteBuf;

/** Server snapshot of the 3x3 crafting grid and its result for the open crafting window. */
public final class CraftingGridSyncMessage implements IMessage {

    private int x;
    private int y;
    private int z;
    private long revision;
    private final ItemStack[] grid = new ItemStack[CraftingGridState.SLOTS];
    private ItemStack result;
    private boolean valid = true;

    public CraftingGridSyncMessage() {}

    public CraftingGridSyncMessage(int x, int y, int z, long revision, ItemStack[] grid, ItemStack result) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.revision = revision;
        for (int i = 0; i < CraftingGridState.SLOTS; i++) {
            ItemStack stack = i < grid.length ? grid[i] : null;
            this.grid[i] = stack == null ? null : stack.copy();
        }
        this.result = result == null ? null : result.copy();
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            revision = buf.readLong();
            for (int i = 0; i < CraftingGridState.SLOTS; i++) {
                grid[i] = ByteBufUtils.readItemStack(buf);
            }
            result = ByteBufUtils.readItemStack(buf);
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
        buf.writeLong(revision);
        for (int i = 0; i < CraftingGridState.SLOTS; i++) {
            ByteBufUtils.writeItemStack(buf, grid[i]);
        }
        ByteBufUtils.writeItemStack(buf, result);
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

    public long getRevision() {
        return revision;
    }

    public ItemStack getGridStack(int slot) {
        if (slot < 0 || slot >= CraftingGridState.SLOTS || grid[slot] == null) {
            return null;
        }
        return grid[slot].copy();
    }

    public ItemStack getResult() {
        return result == null ? null : result.copy();
    }
}
