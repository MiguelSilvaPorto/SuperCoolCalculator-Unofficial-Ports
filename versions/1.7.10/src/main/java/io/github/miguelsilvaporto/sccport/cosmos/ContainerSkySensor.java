/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Sky Sensor window container adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * cosmos/SkySensorMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.ICrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.SccContainer;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;

/** No inventory slots; seven synced values and the seven button actions. */
public class ContainerSkySensor extends SccContainer {

    public static final int MODE_PREV = 0;
    public static final int MODE_NEXT = 1;
    public static final int STAR_PREV = 2;
    public static final int STAR_NEXT = 3;
    public static final int THRESHOLD_DOWN = 4;
    public static final int THRESHOLD_UP = 5;
    public static final int INVERT = 6;

    public static final int D_MODE = 0;
    public static final int D_STAR = 1;
    public static final int D_THRESHOLD = 2;
    public static final int D_INVERT = 3;
    public static final int D_SIGNAL = 4;
    public static final int D_ANALOG = 5;
    public static final int D_ALT = 6;
    private static final int D_COUNT = 7;

    private final int x;
    private final int y;
    private final int z;
    private final World world;
    private TileEntitySkySensor tile;
    private int syncTimer;

    // Client-side copies filled by updateProgressBar / description packet.
    public int clientMode;
    public int clientStar = SkyObject.YELLOW_STAR.ordinal();
    public int clientThreshold = 45;
    public boolean clientInvert;
    public int clientSignal;
    public int clientAnalog;
    public int clientAltitudeTenths;

    public ContainerSkySensor(InventoryPlayer inventory, World world, int x, int y, int z) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        if (world != null && world.blockExists(x, y, z)) {
            TileEntity found = world.getTileEntity(x, y, z);
            if (found instanceof TileEntitySkySensor) {
                this.tile = (TileEntitySkySensor) found;
                readFromTile();
            }
        }
    }

    private void readFromTile() {
        if (tile != null) {
            clientMode = tile.mode()
                .ordinal();
            clientStar = tile.star()
                .ordinal();
            clientThreshold = tile.threshold();
            clientInvert = tile.inverted();
            clientAnalog = tile.analog();
            clientAltitudeTenths = tile.altitudeTenths();
            if (world != null && world.blockExists(x, y, z)) {
                clientSignal = world.getBlockMetadata(x, y, z);
            }
        }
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

    public SkySensorMode mode() {
        return SkySensorMode.byId(clientMode);
    }

    public SkyObject star() {
        SkyObject[] all = SkyObject.values();
        return all[Math.floorMod(clientStar, all.length)];
    }

    public int threshold() {
        return clientThreshold;
    }

    public boolean inverted() {
        return clientInvert;
    }

    public int signal() {
        return clientSignal;
    }

    public int analog() {
        return clientAnalog;
    }

    public double altitude() {
        return (short) clientAltitudeTenths / 10.0D;
    }

    public boolean handleAction(EntityPlayer player, int action) {
        if (player == null || world == null || world.isRemote || !world.blockExists(x, y, z)) {
            return false;
        }
        TileEntity found = world.getTileEntity(x, y, z);
        if (!(found instanceof TileEntitySkySensor)) {
            return false;
        }
        TileEntitySkySensor sensor = (TileEntitySkySensor) found;
        SkyObject[] stars = SkyObject.values();
        switch (action) {
            case MODE_PREV:
                sensor.setMode(
                    SkySensorMode.byId(
                        sensor.mode()
                            .ordinal() - 1));
                break;
            case MODE_NEXT:
                sensor.setMode(
                    SkySensorMode.byId(
                        sensor.mode()
                            .ordinal() + 1));
                break;
            case STAR_PREV:
                sensor.setStar(
                    stars[Math.floorMod(
                        sensor.star()
                            .ordinal() - 1,
                        stars.length)]);
                break;
            case STAR_NEXT:
                sensor.setStar(
                    stars[Math.floorMod(
                        sensor.star()
                            .ordinal() + 1,
                        stars.length)]);
                break;
            case THRESHOLD_DOWN:
                sensor.setThreshold(sensor.threshold() - 5);
                break;
            case THRESHOLD_UP:
                sensor.setThreshold(sensor.threshold() + 5);
                break;
            case INVERT:
                sensor.setInvert(!sensor.inverted());
                break;
            default:
                return false;
        }
        tile = sensor;
        readFromTile();
        return true;
    }

    @Override
    public void addCraftingToCrafters(ICrafting crafter) {
        super.addCraftingToCrafters(crafter);
        pushState(crafter);
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (world == null || world.isRemote) {
            return;
        }
        if (world.blockExists(x, y, z)) {
            TileEntity found = world.getTileEntity(x, y, z);
            if (found instanceof TileEntitySkySensor) {
                tile = (TileEntitySkySensor) found;
            }
        }
        if (tile == null) {
            return;
        }
        if (syncTimer-- > 0) {
            return;
        }
        syncTimer = 2;
        for (Object object : crafters) {
            if (object instanceof ICrafting) {
                pushState((ICrafting) object);
            }
        }
    }

    private void pushState(ICrafting crafter) {
        if (crafter == null || tile == null || world == null || !world.blockExists(x, y, z)) {
            return;
        }
        crafter.sendProgressBarUpdate(
            this,
            D_MODE,
            tile.mode()
                .ordinal());
        crafter.sendProgressBarUpdate(
            this,
            D_STAR,
            tile.star()
                .ordinal());
        crafter.sendProgressBarUpdate(this, D_THRESHOLD, tile.threshold());
        crafter.sendProgressBarUpdate(this, D_INVERT, tile.inverted() ? 1 : 0);
        crafter.sendProgressBarUpdate(this, D_SIGNAL, world.getBlockMetadata(x, y, z));
        crafter.sendProgressBarUpdate(this, D_ANALOG, tile.analog());
        crafter.sendProgressBarUpdate(this, D_ALT, tile.altitudeTenths());
    }

    @Override
    public void updateProgressBar(int id, int data) {
        switch (id) {
            case D_MODE:
                clientMode = data;
                break;
            case D_STAR:
                clientStar = data;
                break;
            case D_THRESHOLD:
                clientThreshold = data;
                break;
            case D_INVERT:
                clientInvert = data != 0;
                break;
            case D_SIGNAL:
                clientSignal = data;
                break;
            case D_ANALOG:
                clientAnalog = data;
                break;
            case D_ALT:
                clientAltitudeTenths = data;
                break;
            default:
                break;
        }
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
        if (!(world.getBlock(x, y, z) instanceof BlockSkySensor)) {
            return false;
        }
        return player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) <= 64.0D;
    }

    public void sendAction(int action) {
        CosmosNetwork.sendAction(x, y, z, action, 0);
    }
}
