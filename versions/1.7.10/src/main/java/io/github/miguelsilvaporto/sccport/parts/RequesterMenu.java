/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Container and action encoding constants of the Requester window, adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), network/RequesterMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public class RequesterMenu extends Container {

    public static final int INV_Y = 137;
    public static final int INV_X = 39;
    public static final int HOTBAR_Y = 195;
    public static final int ACTION_ITEM_BASE = 3000000;
    public static final int ITEM_STRIDE = 100000;
    public static final int ACTION_AMOUNT_BASE = 4000000;
    public static final int AMOUNT_STRIDE = 10000;
    public static final int ACTION_INTERVAL_BASE = 5000000;
    public static final int INTERVAL_STRIDE = 100;
    public static final int ACTION_TOGGLE_BASE = 6000000;
    public static final int ACTION_CLEAR_BASE = 6000100;
    public static final int ACTION_FLUID_BASE = 6000200;
    public static final int ACTION_QUIET = 6000300;
    public static final int ACTION_BATCH_BASE = 7000000;
    public static final int BATCH_STRIDE = 10000;

    private final World world;
    private final int x;
    private final int y;
    private final int z;

    public RequesterMenu(EntityPlayer player, World world, int x, int y, int z) {
        if (player == null) {
            throw new IllegalArgumentException("player");
        }
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(player.inventory, col + row * 9 + 9, INV_X + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(player.inventory, col, INV_X + col * 18, HOTBAR_Y));
        }
    }

    public World world() {
        return world;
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

    public TileEntityRequester tile() {
        if (world == null) {
            return null;
        }
        try {
            if (!world.blockExists(x, y, z)) {
                return null;
            }
            net.minecraft.tileentity.TileEntity tile = world.getTileEntity(x, y, z);
            return tile instanceof TileEntityRequester ? (TileEntityRequester) tile : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static boolean fitsButton(Item item) {
        if (item == null) {
            return true;
        }
        try {
            int id = Item.getIdFromItem(item);
            return id >= 0 && id < ITEM_STRIDE;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static int itemButton(int row, Item item) {
        int id = 0;
        if (item != null) {
            try {
                id = Item.getIdFromItem(item);
            } catch (Throwable ignored) {
                id = 0;
            }
        }
        if (id < 0 || id >= ITEM_STRIDE) {
            id = 0;
        }
        return ACTION_ITEM_BASE + row * ITEM_STRIDE + id;
    }

    public static int amountButton(int row, int amount) {
        int clamped = Math.max(1, Math.min(9999, amount));
        return ACTION_AMOUNT_BASE + row * AMOUNT_STRIDE + clamped;
    }

    public static int intervalButton(int row, int interval) {
        return ACTION_INTERVAL_BASE + row * INTERVAL_STRIDE + Math.max(0, interval);
    }

    public static int batchButton(int row, int batch) {
        return ACTION_BATCH_BASE + row * BATCH_STRIDE + Math.max(0, Math.min(9999, batch));
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player == null || world == null) {
            return false;
        }
        if (!world.blockExists(x, y, z) || tile() == null) {
            return false;
        }
        return player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) <= 64.0D;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        return null;
    }
}
