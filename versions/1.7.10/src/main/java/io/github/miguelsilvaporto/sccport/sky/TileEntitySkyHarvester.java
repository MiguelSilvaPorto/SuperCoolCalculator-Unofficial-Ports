package io.github.miguelsilvaporto.sccport.sky;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;

import io.github.miguelsilvaporto.sccport.assembly.HarvesterAssembly;
import io.github.miguelsilvaporto.sccport.settings.BlockSettingsHost;

/**
 * Tile entity wrapper of the Sky Harvester. No world query happens on load; the core surveys
 * the masts and deck on its server tick. Inventory and state are synced for the window.
 */
public class TileEntitySkyHarvester extends TileEntity implements IInventory, ISidedInventory, BlockSettingsHost {

    public static final String INVENTORY_NAME = "container.scc_sky.harvester";

    private final SkyHarvesterCore core;
    private SkyHarvesterWorldImpl adapter;
    private final double[] clientAim = { 0.0D, 1.0D, 0.0D, -1.0D };
    private long clientFxTick = Long.MIN_VALUE;

    public TileEntitySkyHarvester() {
        this(1);
    }

    public TileEntitySkyHarvester(int size) {
        this.core = new SkyHarvesterCore(size);
    }

    /** Per-client lens aim smoothing state: x, y, z, tick; a negative tick resets it. */
    public double[] clientAim() {
        return clientAim;
    }

    /** True once per game tick on the client, for dust and sound effects driven by the renderer. */
    public boolean beginClientFxTick(long gameTime) {
        if (worldObj == null || worldObj.isRemote == false || clientFxTick == gameTime) {
            return false;
        }
        clientFxTick = gameTime;
        return true;
    }

    public SkyHarvesterCore core() {
        return core;
    }

    @Override
    public NBTTagCompound captureSettings() {
        boolean photon = core.photonMode();
        boolean hidden = core.beamsHidden();
        if (!photon && !hidden) {
            return null;
        }
        NBTTagCompound tag = new NBTTagCompound();
        if (photon) {
            tag.setBoolean("Photon", true);
        }
        if (hidden) {
            tag.setBoolean("HideBeams", true);
        }
        return tag;
    }

    @Override
    public void applySettings(NBTTagCompound settings) {
        NBTTagCompound tag = settings == null ? new NBTTagCompound() : settings;
        core.setBeamsHidden(tag.getBoolean("HideBeams"));
        core.setPhotonMode(tag.getBoolean("Photon"));
        markDirty();
        syncNow();
    }

    public void nudgeSurvey() {
        core.nudgeSurvey();
    }

    public void remove() {
        core.remove();
    }

    public java.util.List<ItemStack> drain() {
        return core.drain();
    }

    @Override
    public boolean canUpdate() {
        return true;
    }

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        core.setPosition(xCoord, yCoord, zCoord);
        core.setWorldKey(worldObj);
        if (adapter == null) {
            adapter = new SkyHarvesterWorldImpl(worldObj, xCoord, yCoord, zCoord);
        }
        io.github.miguelsilvaporto.sccport.storage.NetworkView shedView = io.github.miguelsilvaporto.sccport.storage.NetworkCache
            .peek(worldObj, xCoord, yCoord, zCoord);
        if (shedView != null && shedView.isShed(io.github.miguelsilvaporto.sccport.controller.PowerGroups.HARVESTERS)) {
            return;
        }
        core.tick(adapter);
        if (core.consumeDirty()) {
            markDirty();
        }
    }

    public void syncNow() {
        if (worldObj != null && !worldObj.isRemote && worldObj.blockExists(xCoord, yCoord, zCoord)) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
            markDirty();
        }
    }

    @Override
    public void validate() {
        super.validate();
        if (worldObj != null) {
            core.setWorldKey(worldObj);
        }
    }

    @Override
    public void invalidate() {
        core.remove();
        super.invalidate();
    }

    @Override
    public void onChunkUnload() {
        core.remove();
        super.onChunkUnload();
    }

    // ------------------------------------------------------------------ inventory

    @Override
    public int getSizeInventory() {
        return core.getSizeInventory();
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        return core.getStack(index);
    }

    @Override
    public ItemStack decrStackSize(int index, int count) {
        ItemStack result = core.decrStackSize(index, count);
        if (result != null) {
            syncNow();
        }
        return result;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int index) {
        ItemStack stack = core.getStack(index);
        core.setStack(index, null);
        return stack;
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        ItemStack previous = core.getStack(index);
        core.setStack(index, stack);
        if (index == SkyHarvesterCore.SLOT_LENS && previous == null
            && stack != null
            && stack.getItem() instanceof LensItem
            && worldObj != null
            && !worldObj.isRemote) {
            worldObj.playSoundEffect(xCoord + 0.5D, yCoord + 1.0D, zCoord + 0.5D, "scc_sky:lens_insert", 0.8F, 1.0F);
        }
        syncNow();
    }

    @Override
    public String getInventoryName() {
        return INVENTORY_NAME;
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        if (player == null || worldObj == null) {
            return false;
        }
        if (!worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return false;
        }
        return worldObj.getTileEntity(xCoord, yCoord, zCoord) == this
            && player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) <= 64.0D;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int index, ItemStack stack) {
        return core.isItemValidForSlot(index, stack);
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        return new int[] { 0, 1, 2, 3, 4, 5 };
    }

    @Override
    public boolean canInsertItem(int index, ItemStack stack, int side) {
        return index == SkyHarvesterCore.SLOT_LENS && core.isItemValidForSlot(index, stack);
    }

    @Override
    public boolean canExtractItem(int index, ItemStack stack, int side) {
        return index >= SkyHarvesterCore.SLOT_FIRST_OUTPUT && index < SkyHarvesterCore.SLOTS;
    }

    // ------------------------------------------------------------------ save and sync

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        core.writeNBT(tag);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        core.readNBT(tag);
        core.setWorldKey(worldObj);
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        core.writeNBT(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        if (packet == null || packet.func_148857_g() == null) {
            return;
        }
        core.readNBT(packet.func_148857_g());
        if (worldObj != null && worldObj.isRemote) {
            int radius = core.size() > 1 ? HarvesterAssembly.reach(core.size()) + 3 : 1;
            worldObj.markBlockRangeForRenderUpdate(
                xCoord - radius,
                yCoord - 2,
                zCoord - radius,
                xCoord + radius,
                yCoord + core.masts() + 3,
                zCoord + radius);
        }
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        boolean great = core.size() > 1;
        double minX = xCoord;
        double minY = yCoord;
        double minZ = zCoord;
        double maxX = xCoord + 1.0D;
        double maxY = yCoord + 1.0D;
        double maxZ = zCoord + 1.0D;
        if (great) {
            int reach = HarvesterAssembly.reach(core.size());
            double radius = Math.max(reach + 0.5D, core.size() >= 5 ? 6.0D : 2.1D);
            minX -= radius;
            maxX += radius;
            minZ -= radius;
            maxZ += radius;
            maxY += core.lensHeight() + 3.0D;
        } else {
            maxY += 4.0D;
        }
        int beams = core.beams();
        if (beams != 0 && worldObj != null) {
            double turn = SkyObject.turn(worldObj.getWorldTime(), 0.0F);
            double cx = xCoord + 0.5D;
            double cy = yCoord + core.lensHeight();
            double cz = zCoord + 0.5D;
            if (great) {
                maxY = Math.max(maxY, cy + 222.0D);
            }
            for (SkyObject object : SkyObject.values()) {
                if ((beams & 1 << object.ordinal()) == 0) {
                    continue;
                }
                net.minecraft.util.Vec3 dir = object.direction(turn);
                double ex = cx + dir.xCoord * 256.0D;
                double ey = cy + dir.yCoord * 256.0D;
                double ez = cz + dir.zCoord * 256.0D;
                minX = Math.min(minX, ex);
                minY = Math.min(minY, ey);
                minZ = Math.min(minZ, ez);
                maxX = Math.max(maxX, ex);
                maxY = Math.max(maxY, ey);
                maxZ = Math.max(maxZ, ez);
            }
            double pad = great ? 34.0D : 10.0D;
            minX -= pad;
            minY -= pad;
            minZ -= pad;
            maxX += pad;
            maxY += pad;
            maxZ += pad;
        }
        return AxisAlignedBB.getBoundingBox(minX, minY, minZ, maxX, maxY, maxZ);
    }

    @Override
    public double getMaxRenderDistanceSquared() {
        return 256.0D * 256.0D;
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
