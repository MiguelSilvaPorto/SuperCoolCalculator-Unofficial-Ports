package io.github.miguelsilvaporto.sccport;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import io.github.miguelsilvaporto.sccport.container.SccContainer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.block.ConnectorLookup;
import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.storage.ConnectorStatus;

/**
 * Container of the Storage Connector screen: the player's own inventory only; the 27 filter slots
 * are ghost slots drawn and edited by the screen, as in the original. Slot layout adapted from
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), StorageConnectorMenu.java.
 */
public class ContainerConnector extends SccContainer {

    public static final int INV_Y = 188;
    public static final int HOTBAR_Y = 246;

    private final World world;
    private final int x;
    private final int y;
    private final int z;
    private final int encodedSide;
    private final InfoThrottle infoThrottle = new InfoThrottle();

    public ContainerConnector(InventoryPlayer playerInventory, World world, int x, int y, int z, int encodedSide) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.encodedSide = encodedSide;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(playerInventory, col, 8 + col * 18, HOTBAR_Y));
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

    public int encodedSide() {
        return encodedSide;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player == null || world == null) {
            return false;
        }
        if (!ConnectorLookup.isPresent(world, x, y, z, encodedSide)) {
            return false;
        }
        return player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) <= 64.0D;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        return null;
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (world == null || world.isRemote || crafters == null || crafters.isEmpty()) {
            return;
        }
        if (!infoThrottle.due(world.getTotalWorldTime())) {
            return;
        }
        ConnectorInfoMessage message = buildInfo();
        if (message == null) {
            return;
        }
        for (Object crafter : crafters) {
            if (crafter instanceof EntityPlayerMP) {
                ModNetwork.sendInfo((EntityPlayerMP) crafter, message);
            }
        }
    }

    private ConnectorInfoMessage buildInfo() {
        ConnectorRef ref = ConnectorLookup.find(world, x, y, z, encodedSide);
        if (ref == null) {
            return null;
        }
        ConnectorStatus.Result status = ConnectorStatus.inspect(ref);
        int tx = ref.targetX();
        int ty = ref.targetY();
        int tz = ref.targetZ();
        String blockKey = "";
        try {
            if (world.blockExists(tx, ty, tz)) {
                Block block = world.getBlock(tx, ty, tz);
                if (block != null) {
                    blockKey = block.getUnlocalizedName();
                }
            }
        } catch (Throwable ignored) {
            blockKey = "";
        }
        int dimension = world.provider == null ? 0 : world.provider.dimensionId;
        return new ConnectorInfoMessage(
            dimension,
            x,
            y,
            z,
            encodedSide,
            tx,
            ty,
            tz,
            status.fillUsed(),
            status.fillTotal(),
            status.reason(),
            blockKey);
    }
}
