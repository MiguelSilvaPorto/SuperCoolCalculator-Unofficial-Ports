/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item Collector container and layout constants, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/ItemCollectorMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.SccContainer;

public class ItemCollectorMenu extends SccContainer {

    public static final int STAGE_Y = 18;
    public static final int STAGE_H = 42;
    public static final int RANGE_Y = 64;
    public static final int EVERY_Y = 80;
    public static final int FILTER_Y = 96;
    public static final int FILTER_SLOTS_Y = 114;
    public static final int INV_X = 8;
    public static final int INV_Y = 138;
    public static final int HOTBAR_Y = 196;
    public static final int ACTION_RANGE = 1000;
    public static final int ACTION_EVERY = 2000;

    private final World world;
    private final int x;
    private final int y;
    private final int z;

    public ItemCollectorMenu(EntityPlayer player, World world, int x, int y, int z) {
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

    public TileEntityItemCollector tile() {
        if (world == null) {
            return null;
        }
        try {
            if (!world.blockExists(x, y, z)) {
                return null;
            }
            net.minecraft.tileentity.TileEntity tile = world.getTileEntity(x, y, z);
            return tile instanceof TileEntityItemCollector ? (TileEntityItemCollector) tile : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player == null || world == null || !world.blockExists(x, y, z) || tile() == null) {
            return false;
        }
        return player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) <= 64.0D;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        return null;
    }
}
