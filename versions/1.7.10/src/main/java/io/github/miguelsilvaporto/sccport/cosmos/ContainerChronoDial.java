/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Chrono Dial window container adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ChronoDialMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.SccContainer;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;

/** No slots; actions set the three time modes, four weather modes and 24 hours. */
public class ContainerChronoDial extends SccContainer {

    public static final int ACTION_TIME = 10;
    public static final int ACTION_WEATHER = 20;
    public static final int ACTION_HOUR = 100;

    private final int x;
    private final int y;
    private final int z;
    private final World world;

    public ContainerChronoDial(InventoryPlayer inventory, World world, int x, int y, int z) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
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

    public TileEntityChronoDial dial() {
        if (world == null || !world.blockExists(x, y, z)) {
            return null;
        }
        return world.getTileEntity(x, y, z) instanceof TileEntityChronoDial
            ? (TileEntityChronoDial) world.getTileEntity(x, y, z)
            : null;
    }

    public boolean handleAction(EntityPlayer player, int action) {
        if (world == null || world.isRemote || !world.blockExists(x, y, z)) {
            return false;
        }
        if (!SccSecurity.check(player, world, x, y, z, SccSecurity.Right.BUILD)) {
            return true;
        }
        TileEntityChronoDial dial = dial();
        if (dial == null) {
            return false;
        }
        if (action >= ACTION_HOUR && action < ACTION_HOUR + 24) {
            dial.setHour(action - ACTION_HOUR);
            return true;
        }
        if (action >= ACTION_WEATHER && action < ACTION_WEATHER + 4) {
            dial.setWeatherMode(action - ACTION_WEATHER);
            return true;
        }
        if (action >= ACTION_TIME && action < ACTION_TIME + 4) {
            dial.setTimeMode(action - ACTION_TIME);
            return true;
        }
        return false;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        return null;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player == null || world == null || !world.blockExists(x, y, z)) {
            return false;
        }
        if (!(world.getBlock(x, y, z) instanceof BlockChronoDial)) {
            return false;
        }
        return player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) <= 64.0D;
    }

    public void sendAction(int action) {
        CosmosNetwork.sendAction(x, y, z, action, 0);
    }
}
