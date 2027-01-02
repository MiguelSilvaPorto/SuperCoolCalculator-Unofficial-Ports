package io.github.miguelsilvaporto.sccport.sky;

import java.util.List;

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
import net.minecraftforge.common.util.ForgeDirection;

import cofh.api.energy.IEnergyReceiver;
import cpw.mods.fml.common.Optional;
import io.github.miguelsilvaporto.sccport.settings.BlockSettingsHost;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Tile entity wrapper of the Star Quarry. Loading never reads the world; the engine works only
 * through {@link QuarryWorld}, which answers from loaded chunks without asking for new ones.
 */
@Optional.Interface(iface = "cofh.api.energy.IEnergyReceiver", modid = "CoFHAPI|energy", striprefs = true)
public class TileEntityStarQuarry extends TileEntity
    implements IInventory, ISidedInventory, IEnergyReceiver, BlockSettingsHost {

    public static final String INVENTORY_NAME = "container.scc_sky.quarry";

    private final QuarryEngine engine;
    private QuarryWorldImpl adapter;
    private int syncCooldown;
    private int tickCounter;
    private final double[] renderStar = new double[3];
    private final double[] renderBoxScratch = new double[6];

    public TileEntityStarQuarry() {
        this(SccTier.BASIC);
    }

    public TileEntityStarQuarry(SccTier tier) {
        this.engine = new QuarryEngine(tier);
    }

    public QuarryEngine core() {
        return engine;
    }

    @Override
    public NBTTagCompound captureSettings() {
        return engine.captureSettings();
    }

    @Override
    public void applySettings(NBTTagCompound settings) {
        engine.applySettings(settings);
        markDirty();
        syncNow();
    }

    public NBTTagCompound captureItemExtras() {
        NBTTagCompound tag = new NBTTagCompound();
        if (engine.energy() > 0) {
            tag.setInteger("energy", engine.energy());
        }
        return tag;
    }

    public void applyItemExtras(NBTTagCompound blockTag) {
        if (blockTag == null) {
            return;
        }
        if (blockTag.hasKey("energy", 99)) {
            engine.restoreEnergy(blockTag.getInteger("energy"));
            markDirty();
            syncNow();
        }
    }

    public SccTier tier() {
        return engine.tier();
    }

    @Override
    public boolean canUpdate() {
        return true;
    }

    @Override
    public void updateEntity() {
        if (worldObj == null) {
            return;
        }
        if (worldObj.isRemote) {
            return;
        }
        engine.setPosition(xCoord, yCoord, zCoord);
        engine.setDimensionId(worldObj.provider == null ? 0 : worldObj.provider.dimensionId);
        engine.setMaxBuildHeight(worldObj.getHeight());
        if (worldObj.blockExists(xCoord, yCoord, zCoord)) {
            int meta = worldObj.getBlockMetadata(xCoord, yCoord, zCoord);
            engine.setFacing(BlockStarQuarry.facingOf(meta));
            if (!engine.running() && BlockStarQuarry.isActive(meta)) {
                BlockStarQuarry.setActive(worldObj, xCoord, yCoord, zCoord, false);
            }
        }
        if (adapter == null) {
            adapter = new QuarryWorldImpl(worldObj, xCoord, yCoord, zCoord, engine.tier());
        }
        engine.tick(adapter);
        if (engine.running() && worldObj.getTotalWorldTime() % 20L == 0L
            && !"done".equals(engine.status())
            && !"redstone".equals(engine.status())) {
            QuarryChunks.holdSelf(worldObj, xCoord, yCoord, zCoord);
        }
        if (engine.consumeDirty()) {
            markDirty();
        }
        boolean watched = adapter.watched();
        if (engine.consumeSync() || (watched && --syncCooldown <= 0)) {
            syncCooldown = watched ? 10 : 0;
            syncNow();
        }
        if (watched && worldObj.getTotalWorldTime() % 10L == 0L) {
            syncNow();
        }
    }

    public void syncNow() {
        if (worldObj != null && !worldObj.isRemote && worldObj.blockExists(xCoord, yCoord, zCoord)) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    @Override
    public void validate() {
        super.validate();
    }

    @Override
    public void invalidate() {
        super.invalidate();
        adapter = null;
        if (worldObj != null && !worldObj.isRemote) {
            QuarryChunks.release(worldObj, xCoord, yCoord, zCoord);
        }
    }

    // ------------------------------------------------------------------ inventory

    @Override
    public int getSizeInventory() {
        return engine.getSizeInventory();
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        return engine.getStack(index);
    }

    @Override
    public ItemStack decrStackSize(int index, int count) {
        ItemStack result = engine.decrStackSize(index, count);
        if (result != null) {
            syncNow();
            markDirty();
        }
        return result;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int index) {
        ItemStack stack = engine.getStack(index);
        engine.setStack(index, null);
        return stack;
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        engine.setStack(index, stack);
        syncNow();
        markDirty();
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
        if (player == null || worldObj == null || !worldObj.blockExists(xCoord, yCoord, zCoord)) {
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
        return engine.isItemValidForSlot(index, stack);
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        int[] slots = new int[QuarryEngine.MACHINE_SLOTS];
        for (int i = 0; i < slots.length; i++) {
            slots[i] = i;
        }
        return slots;
    }

    @Override
    public boolean canInsertItem(int index, ItemStack stack, int side) {
        return engine.isItemValidForSlot(index, stack);
    }

    @Override
    public boolean canExtractItem(int index, ItemStack stack, int side) {
        return index >= QuarryEngine.CARD_SLOTS && index < QuarryEngine.CARD_SLOTS + QuarryEngine.BUFFER_SLOTS;
    }

    public List<ItemStack> drain() {
        return engine.drain();
    }

    public int comparatorLevel() {
        return engine.comparatorLevel();
    }

    // ------------------------------------------------------------------ save and sync

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        engine.writeNBT(tag);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        engine.setPosition(xCoord, yCoord, zCoord);
        engine.readNBT(tag);
        // The stored facing/dimension already came from NBT; no world query happens while loading.
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        engine.writeSyncNBT(tag);
        engine.clearFx();
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 2, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        if (packet == null || packet.func_148857_g() == null) {
            return;
        }
        long time = worldObj == null ? 0L : worldObj.getTotalWorldTime();
        engine.setPosition(xCoord, yCoord, zCoord);
        engine.readSyncNBT(packet.func_148857_g(), time);
        if (worldObj != null && worldObj.isRemote) {
            worldObj
                .markBlockRangeForRenderUpdate(xCoord - 1, yCoord - 1, zCoord - 1, xCoord + 1, yCoord + 1, zCoord + 1);
        }
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        QuarryEngine.Area area = engine.area();
        boolean orbital = engine.orbital();
        io.github.miguelsilvaporto.sccport.assembly.QuarryAssembly.starPosition(
            area.minX(),
            area.maxX(),
            area.minZ(),
            area.maxZ(),
            area.maxY(),
            xCoord,
            yCoord,
            zCoord,
            orbital,
            renderStar);
        io.github.miguelsilvaporto.sccport.assembly.QuarryAssembly.renderBox(
            xCoord,
            yCoord,
            zCoord,
            area.minX(),
            area.maxX(),
            area.minY(),
            area.maxY(),
            area.minZ(),
            area.maxZ(),
            renderStar[0],
            renderStar[1],
            renderStar[2],
            orbital,
            renderBoxScratch);
        return AxisAlignedBB.getBoundingBox(
            renderBoxScratch[0],
            renderBoxScratch[1],
            renderBoxScratch[2],
            renderBoxScratch[3],
            renderBoxScratch[4],
            renderBoxScratch[5]);
    }

    @Override
    public double getMaxRenderDistanceSquared() {
        return 4096.0D * 4096.0D;
    }

    // ------------------------------------------------------------------ energy straight from a cable, 1 RF = 1 FE

    @Override
    public int receiveEnergy(ForgeDirection from, int maxReceive, boolean simulate) {
        if (worldObj != null && worldObj.isRemote) {
            return 0;
        }
        int accepted = Math.min(Math.max(0, maxReceive), Math.max(0, engine.capacity() - engine.energy()));
        if (!simulate && accepted > 0) {
            engine.receiveEnergy(accepted);
            markDirty();
        }
        return accepted;
    }

    @Override
    public int getEnergyStored(ForgeDirection from) {
        return engine.energy();
    }

    @Override
    public int getMaxEnergyStored(ForgeDirection from) {
        return engine.capacity();
    }

    @Override
    public boolean canConnectEnergy(ForgeDirection from) {
        return true;
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
