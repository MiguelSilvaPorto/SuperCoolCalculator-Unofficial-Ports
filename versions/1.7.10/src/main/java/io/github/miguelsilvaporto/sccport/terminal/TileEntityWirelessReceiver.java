/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tile entity of the Wireless Receiver adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/WirelessReceiverBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

import io.github.miguelsilvaporto.sccport.settings.BlockSettingsHost;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.StorageWorld;
import io.github.miguelsilvaporto.sccport.wireless.WirelessLink;

/** Wireless Receiver: remembers the transmitter it is bound to and validates it without chunk loads. */
public class TileEntityWirelessReceiver extends TileEntity implements BlockSettingsHost {

    private WirelessLink link;

    public boolean linked() {
        return link != null;
    }

    public WirelessLink link() {
        return link;
    }

    public void link(int x, int y, int z, int dimension) {
        WirelessLink next = new WirelessLink(x, y, z, dimension);
        if (!next.equals(link)) {
            link = next;
            markDirty();
            changed();
        }
    }

    @Override
    public NBTTagCompound captureSettings() {
        if (link == null) {
            return null;
        }
        NBTTagCompound tag = new NBTTagCompound();
        TileEntityWirelessReceiver.writeTag(tag, link);
        return tag;
    }

    @Override
    public void applySettings(NBTTagCompound settings) {
        WirelessLink loaded = TileEntityWirelessReceiver.readTag(settings);
        if (loaded == null) {
            unlink();
        } else {
            link(loaded.x(), loaded.y(), loaded.z(), loaded.dimension());
        }
    }

    @Override
    public void writeSettingsToItem(net.minecraft.item.ItemStack stack) {
        NBTTagCompound tag = captureSettings();
        stack.setTagCompound(tag == null ? null : (NBTTagCompound) tag.copy());
    }

    @Override
    public NBTTagCompound settingsFromItem(net.minecraft.item.ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) {
            return null;
        }
        NBTTagCompound root = (NBTTagCompound) stack.getTagCompound()
            .copy();
        root.removeTag("display");
        return root.hasNoTags() ? null : root;
    }

    public void unlink() {
        if (link != null) {
            link = null;
            markDirty();
            changed();
        }
    }

    private void changed() {
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
            NetworkCache.invalidate(worldObj);
        }
    }

    public static WirelessLink readTag(NBTTagCompound tag) {
        if (tag == null || !tag.hasKey("scc_link") || !tag.hasKey("scc_link_dim")) {
            return null;
        }
        long packed = tag.getLong("scc_link");
        return new WirelessLink(
            WirelessLink.unpackX(packed),
            WirelessLink.unpackY(packed),
            WirelessLink.unpackZ(packed),
            tag.getInteger("scc_link_dim"));
    }

    public static NBTTagCompound writeTag(NBTTagCompound tag, WirelessLink link) {
        if (tag == null || link == null) {
            return tag;
        }
        tag.setLong("scc_link", link.packedPosition());
        tag.setInteger("scc_link_dim", link.dimension());
        return tag;
    }

    public void copyLinkFromItem(net.minecraft.item.ItemStack stack) {
        WirelessLink found = WirelessLink.readReceiver(stack);
        if (found != null) {
            link(found.x(), found.y(), found.z(), found.dimension());
        }
    }

    /**
     * Resolves the linked transmitter only when its world and chunk are loaded. Same world
     * lookup skips the DimensionManager; an unloaded chunk or dimension returns null.
     */
    public TileEntityWirelessTransmitter transmitter(World context) {
        if (link == null || context == null || context.isRemote) {
            return null;
        }
        World world = context;
        if (world.provider.dimensionId != link.dimension()) {
            world = DimensionManager.getWorld(link.dimension());
        }
        if (world == null || world.isRemote) {
            return null;
        }
        if (!world.blockExists(link.x(), link.y(), link.z())) {
            return null;
        }
        TileEntity tile = world.getTileEntity(link.x(), link.y(), link.z());
        if (!(tile instanceof TileEntityWirelessTransmitter)) {
            return null;
        }
        TileEntityWirelessTransmitter transmitter = (TileEntityWirelessTransmitter) tile;
        int receiverDim = worldObj == null ? 0 : worldObj.provider.dimensionId;
        if (!transmitter.reaches(receiverDim, xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D)) {
            return null;
        }
        return transmitter;
    }

    /** StorageWorld variant used by the network scanner; never loads a chunk. */
    public static TileEntityWirelessTransmitter resolveTransmitter(StorageWorld world, int receiverDim, int receiverX,
        int receiverY, int receiverZ, WirelessLink link) {
        if (world == null || link == null
            || world.dimension() != link.dimension()
            || world.dimension() != receiverDim) {
            return null;
        }
        if (!world.isLoaded(link.x(), link.y(), link.z())) {
            return null;
        }
        TileEntity tile = world.getTileEntity(link.x(), link.y(), link.z());
        if (!(tile instanceof TileEntityWirelessTransmitter)) {
            return null;
        }
        TileEntityWirelessTransmitter transmitter = (TileEntityWirelessTransmitter) tile;
        if (!transmitter.reaches(receiverDim, receiverX + 0.5D, receiverY + 0.5D, receiverZ + 0.5D)) {
            return null;
        }
        return transmitter;
    }

    public static void tick(TileEntityWirelessReceiver receiver) {
        World world = receiver.worldObj;
        if (world == null || world.isRemote) {
            return;
        }
        if (world.getTotalWorldTime() % 20L != 0L) {
            return;
        }
        TileEntityWirelessTransmitter transmitter = receiver.transmitter(world);
        boolean shouldBeActive = transmitter != null;
        if (shouldBeActive) {
            transmitter.heartbeat(world.provider.dimensionId, receiver.xCoord, receiver.yCoord, receiver.zCoord);
        }
        int meta = world.getBlockMetadata(receiver.xCoord, receiver.yCoord, receiver.zCoord);
        int next = shouldBeActive ? (meta | 1) : (meta & ~1);
        if (next != meta) {
            world.setBlockMetadataWithNotify(receiver.xCoord, receiver.yCoord, receiver.zCoord, next, 2);
        }
    }

    @Override
    public void updateEntity() {
        tick(this);
    }

    @Override
    public boolean canUpdate() {
        return true;
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        if (link != null) {
            writeTag(tag, link);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        link = readTag(tag);
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
