/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Destructor entity, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/DestructorBlockEntity.java. Breaks the block in front and only removes it when every
 * drop fits into the network, the target holds no items and no protection forbids it.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.List;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Destructor: breaks the block in front, puts every drop into the network and wears its tool. */
public class TileEntityDestructor extends TileEntity implements IInventory, SettingsCardHost {

    public static final int MIN_EVERY = 1;
    public static final int MAX_EVERY = 100;
    public static final int DEFAULT_EVERY = 10;

    private final ItemFilter filter = new ItemFilter();
    private int every = DEFAULT_EVERY;
    private long broken;
    private String status = "";
    private ItemStack tool;
    private UUID owner;
    private String ownerName = "";
    private transient long nextAttempt;

    public ItemFilter filter() {
        return filter;
    }

    public void setFilterEntry(int slot, String entry) {
        filter.set(slot, entry);
        io.github.miguelsilvaporto.sccport.diagnostics.SccStory.recordAt(
            worldObj,
            xCoord,
            yCoord,
            zCoord,
            io.github.miguelsilvaporto.sccport.diagnostics.SccStory.Kind.FILTER_CHANGED,
            "destructor");
        markSync();
    }

    public void setBlacklist(boolean value) {
        filter.setBlacklist(value);
        markSync();
    }

    public boolean addFilter(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return false;
        }
        String entry = ItemFilter.entryFor(stack);
        if (entry == null) {
            return false;
        }
        for (int i = 0; i < ItemFilter.SLOTS; i++) {
            if (entry.equals(filter.entry(i))) {
                return true;
            }
        }
        int slot = filter.firstFree();
        if (slot < 0) {
            return false;
        }
        setFilterEntry(slot, entry);
        return true;
    }

    public int every() {
        return every;
    }

    public void setEvery(int value) {
        every = Math.max(MIN_EVERY, Math.min(MAX_EVERY, value));
        nextAttempt = 0L;
        markSync();
    }

    public long broken() {
        return broken;
    }

    public String status() {
        return status == null ? "" : status;
    }

    public UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName == null ? "" : ownerName;
    }

    /** Remembers who placed this machine so protection events act as the owner, not "[SCC]". */
    public void setOwner(UUID owner, String ownerName) {
        this.owner = owner;
        this.ownerName = ownerName == null ? "" : ownerName;
        markSync();
    }

    public void setOwner(EntityPlayer player) {
        if (player != null) {
            setOwner(player.getUniqueID(), player.getCommandSenderName());
        }
    }

    public ItemStack tool() {
        return tool;
    }

    public void setToolInternal(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            tool = null;
        } else {
            tool = stack.copy();
            tool.stackSize = 1;
        }
    }

    public void dropTool(World world, int x, int y, int z) {
        ItemStack current = tool;
        if (current == null || current.stackSize <= 0 || current.getItem() == null) {
            return;
        }
        tool = null;
        PartMachineLogic.spawnDropped(world, x + 0.5D, y + 0.5D, z + 0.5D, current, false);
        markSync();
    }

    @Override
    public NBTTagCompound captureSettings() {
        if (every == DEFAULT_EVERY && filter.isEmpty() && !filter.blacklist()) {
            return null;
        }
        return copySettings();
    }

    @Override
    public NBTTagCompound copySettings() {
        NBTTagCompound tag = new NBTTagCompound();
        filter.save(tag);
        tag.setInteger("every", every);
        return tag;
    }

    @Override
    public boolean pasteSettings(NBTTagCompound settings) {
        if (settings == null) {
            return false;
        }
        filter.load(settings);
        every = settings.hasKey("every") ? Math.max(MIN_EVERY, Math.min(MAX_EVERY, settings.getInteger("every")))
            : DEFAULT_EVERY;
        nextAttempt = 0L;
        markSync();
        return true;
    }

    public void markSync() {
        super.markDirty();
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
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
        long now = worldObj.getTotalWorldTime();
        if (now < nextAttempt) {
            return;
        }
        nextAttempt = now + Math.max(1, every);
        if (worldObj.isBlockIndirectlyGettingPowered(xCoord, yCoord, zCoord)) {
            setStatus("redstone");
            return;
        }
        try {
            run(worldObj);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Destructor operation failed",
                ignored);
            // A broken target or block never stops the server tick.
        }
    }

    private void setStatus(String value) {
        String wanted = value == null ? "" : value;
        if (!wanted.equals(status)) {
            status = wanted;
            markSync();
        }
    }

    private boolean run(World world) {
        Block self = world.getBlock(xCoord, yCoord, zCoord);
        if (!(self instanceof BlockDestructor)) {
            return false;
        }
        int facing = PartFrontTurn.facingOf(world.getBlockMetadata(xCoord, yCoord, zCoord));
        ForgeDirection direction = ForgeDirection.getOrientation(facing);
        int tx = xCoord + direction.offsetX;
        int ty = yCoord + direction.offsetY;
        int tz = zCoord + direction.offsetZ;
        if (!world.blockExists(tx, ty, tz)) {
            setStatus("idle");
            return false;
        }
        Block block = world.getBlock(tx, ty, tz);
        int metadata = world.getBlockMetadata(tx, ty, tz);
        if (block == null || block.isAir(world, tx, ty, tz)
            || block.getMaterial() == Material.lava
            || block.getMaterial() == Material.water
            || block == Blocks.fire) {
            setStatus("idle");
            return false;
        }
        if (block.getBlockHardness(world, tx, ty, tz) < 0.0F) {
            setStatus("unbreakable");
            return false;
        }
        if (!listed(block, metadata)) {
            setStatus("filtered");
            return false;
        }
        TileEntity targetTile = null;
        try {
            targetTile = world.getTileEntity(tx, ty, tz);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Destructor operation failed",
                ignored);
            targetTile = null;
        }
        if (PartMachineLogic.isOwnNetworkBlock(block, targetTile)) {
            setStatus("own");
            return false;
        }
        NetworkView view;
        try {
            view = NetworkCache.view(world, xCoord, yCoord, zCoord);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Destructor operation failed",
                ignored);
            view = null;
        }
        if (view == null || view.storages()
            .isEmpty()) {
            setStatus("offline");
            return false;
        }
        view.keepFresh(this);
        if (view.isDiscovering() && !view.readMissing()) {
            return false;
        }
        if (PartMachineLogic.holdsItems(targetTile)) {
            setStatus("inventory");
            return false;
        }
        ItemStack toolCopy = tool == null || tool.stackSize <= 0 ? null : tool.copy();
        if (PartMachineLogic.toolSpent(toolCopy)) {
            setStatus("spent");
            return false;
        }
        if (!PartProtection.canBreak(world, tx, ty, tz, block, metadata, null, toolCopy, owner, ownerName)) {
            setStatus("protected");
            return false;
        }
        if (!PartMachineLogic.canHarvest(world, block, metadata, toolCopy)) {
            setStatus("tool");
            return false;
        }
        List<ItemStack> drops = PartMachineLogic.drops(world, tx, ty, tz, block, metadata, toolCopy);
        if (!PartMachineLogic.canFit(view, drops)) {
            setStatus("full");
            return false;
        }
        boolean removed;
        try {
            removed = world.setBlockToAir(tx, ty, tz);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Destructor operation failed",
                ignored);
            removed = false;
        }
        if (!removed) {
            setStatus("protected");
            return false;
        }
        try {
            world.playAuxSFX(2001, tx, ty, tz, Block.getIdFromBlock(block) + (metadata << 12));
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Destructor operation failed",
                ignored);
            // Particles are optional.
        }
        PartMachineLogic.deliverDrops(view, drops, new PartMachineLogic.Sink() {

            @Override
            public void drop(ItemStack stack) {
                PartMachineLogic.spawnDropped(world, xCoord + 0.5D, yCoord + 0.85D, zCoord + 0.5D, stack, false);
            }
        });
        if (toolCopy != null && toolCopy.stackSize > 0) {
            ItemStack worn = PartMachineLogic.damageTool(toolCopy);
            setToolInternal(worn);
        }
        broken++;
        status = "working";
        markSync();
        return true;
    }

    private boolean listed(Block block, int metadata) {
        if (filter.isEmpty()) {
            return true;
        }
        Item item = Item.getItemFromBlock(block);
        if (item == null) {
            return filter.blacklist();
        }
        return filter.accepts(new ItemStack(item, 1, block.damageDropped(metadata)));
    }

    private void writeState(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        filter.save(tag);
        tag.setInteger("every", every);
        tag.setLong("broken", broken);
        tag.setString("state", status == null ? "" : status);
        if (owner != null) {
            tag.setString("owner", owner.toString());
            tag.setString("ownerName", ownerName == null ? "" : ownerName);
        }
        if (tool != null && tool.stackSize > 0 && tool.getItem() != null) {
            NBTTagCompound toolTag = new NBTTagCompound();
            tool.writeToNBT(toolTag);
            tag.setTag("tool", toolTag);
        }
    }

    private void readState(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        filter.load(tag);
        every = tag.hasKey("every") ? Math.max(MIN_EVERY, Math.min(MAX_EVERY, tag.getInteger("every"))) : DEFAULT_EVERY;
        broken = Math.max(0L, tag.getLong("broken"));
        status = tag.getString("state");
        owner = null;
        ownerName = "";
        if (tag.hasKey("owner")) {
            try {
                owner = UUID.fromString(tag.getString("owner"));
                ownerName = tag.getString("ownerName");
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                    "Destructor operation failed",
                    ignored);
                owner = null;
                ownerName = "";
            }
        }
        tool = null;
        if (tag.hasKey("tool", 10)) {
            try {
                ItemStack loaded = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("tool"));
                if (loaded != null && loaded.getItem() != null && loaded.stackSize > 0) {
                    tool = loaded.copy();
                    tool.stackSize = 1;
                }
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                    "Destructor operation failed",
                    ignored);
                tool = null;
            }
        }
        nextAttempt = 0L;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        readState(tag);
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        writeState(tag);
    }

    @Override
    public net.minecraft.network.Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeState(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
        if (pkt != null) {
            readState(pkt.func_148857_g());
        }
        if (worldObj != null && worldObj.isRemote) {
            worldObj
                .markBlockRangeForRenderUpdate(xCoord - 1, yCoord - 1, zCoord - 1, xCoord + 1, yCoord + 1, zCoord + 1);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Tool slot inventory (one item, any tool or item)
    // ---------------------------------------------------------------------------------------------

    @Override
    public int getSizeInventory() {
        return 1;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return slot == 0 ? tool : null;
    }

    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        if (slot != 0 || tool == null || amount <= 0) {
            return null;
        }
        ItemStack taken;
        if (tool.stackSize <= amount) {
            taken = tool.copy();
            tool = null;
        } else {
            taken = tool.splitStack(amount);
        }
        markSync();
        return taken;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return null;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        if (slot == 0) {
            setToolInternal(stack);
            markSync();
        }
    }

    @Override
    public String getInventoryName() {
        return "container.scc_destructor";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 1;
    }

    @Override
    public void markDirty() {
        markSync();
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return player != null && worldObj != null
            && player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) <= 64.0D;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return slot == 0 && stack != null && stack.getItem() != null && stack.stackSize > 0;
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
