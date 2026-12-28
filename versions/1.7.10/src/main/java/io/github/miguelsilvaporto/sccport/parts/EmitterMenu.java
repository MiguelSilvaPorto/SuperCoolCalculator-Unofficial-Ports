/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Redstone emitter container slots and action encoding adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), network/RedstoneEmitterMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.SccContainer;

public class EmitterMenu extends SccContainer {

    public static final int INV_X = 8;
    public static final int INV_Y = 120;
    public static final int HOTBAR_Y = 178;
    public static final int ACTION_MODE = 2000000;
    public static final int ACTION_ITEM_BASE = 3000000;
    public static final int ACTION_AMOUNT_BASE = 4000000;
    public static final int ACTION_AMOUNT_LIMIT = 4999999;

    private final World world;
    private final int x;
    private final int y;
    private final int z;

    public EmitterMenu(EntityPlayer player, World world, int x, int y, int z) {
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

    public TileEntityRedstoneEmitter tile() {
        if (world == null) {
            return null;
        }
        try {
            if (!world.blockExists(x, y, z)) {
                return null;
            }
            net.minecraft.tileentity.TileEntity tile = world.getTileEntity(x, y, z);
            return tile instanceof TileEntityRedstoneEmitter ? (TileEntityRedstoneEmitter) tile : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static int itemButton(Item item) {
        int id = 0;
        if (item != null) {
            try {
                id = Item.getIdFromItem(item);
            } catch (Throwable ignored) {
                id = 0;
            }
        }
        if (id < 0) {
            id = 0;
        }
        return ACTION_ITEM_BASE + id;
    }

    public static int amountButton(long amount) {
        return ACTION_AMOUNT_BASE + (int) RedstoneEmitterLogic.clampAmount(amount);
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
