/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tile entity and subnet view rules adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/InterfaceBlockEntity.java, network/WholeNetworkItems.java and network/SubnetPort.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.iface.InterfaceEngine;
import io.github.miguelsilvaporto.sccport.iface.InterfaceStepResult;
import io.github.miguelsilvaporto.sccport.storage.BulkStorage;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.SubnetStorage;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluids;

/**
 * The Interface block entity: nine templates kept stocked from the network, nine buffer slots
 * that pipes, hoppers and machines see on every side, and a subnet view for a Storage Connector
 * of another network facing it. All item movement is the pure {@link InterfaceEngine}; fluids
 * go straight into or out of the network for the {@code f:} templates.
 */
public class TileEntityInterface extends TileEntity
    implements ISidedInventory, IFluidHandler, SubnetStorage, SettingsCardHost {

    public static final int SLOTS = InterfaceEngine.SLOTS;

    /** Always shown empty: the one slot through which others put items in, whatever the nine others hold. */
    static final int INPUT = SLOTS;
    public static final int MAX_AMOUNT = InterfaceEngine.MAX_AMOUNT;
    public static final int EVERY = 10;
    private static final int RETURN_WAIT_PASSES = 120;

    private final InterfaceEngine engine = new InterfaceEngine();
    private UUID placedBy;
    private final List<ItemStack> returns = new ArrayList<ItemStack>();
    private int returnWait;
    private int cooldown;

    @Override
    public boolean canUpdate() {
        return true;
    }

    public InterfaceEngine engine() {
        return engine;
    }

    @Override
    public NBTTagCompound copySettings() {
        NBTTagCompound settings = engine.writeToNBT();
        settings.removeTag("buffer");
        return settings;
    }

    @Override
    public NBTTagCompound captureSettings() {
        NBTTagCompound settings = copySettings();
        return settings == null || settings.hasNoTags() ? null : settings;
    }

    @Override
    public boolean pasteSettings(NBTTagCompound settings) {
        if (settings == null) {
            return false;
        }
        NBTTagCompound merged = (NBTTagCompound) settings.copy();
        try {
            NBTTagCompound current = engine.writeToNBT();
            if (current.hasKey("buffer", 10)) {
                merged.setTag("buffer", current.getTag("buffer"));
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Interface storage operation failed",
                ignored);
            // Keep the pasted configuration even if the old buffer cannot be read.
        }
        try {
            engine.readFromNBT(merged);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Interface storage operation failed",
                ignored);
            return false;
        }
        markChanged();
        return true;
    }

    // ---------------------------------------------------------------------------------------------
    // Template and amount settings (server side, also called by the action handler)
    // ---------------------------------------------------------------------------------------------

    public void setFilterEntry(int slot, String entry) {
        io.github.miguelsilvaporto.sccport.diagnostics.SccStory.recordAt(
            worldObj,
            xCoord,
            yCoord,
            zCoord,
            io.github.miguelsilvaporto.sccport.diagnostics.SccStory.Kind.FILTER_CHANGED,
            "interface");
        boolean had = engine.hasTemplate(slot);
        boolean applied = engine.setFilterEntry(slot, entry);
        if (applied || !had) {
            markChanged();
        }
    }

    public void setFilterRaw(int slot, String entry) {
        if (slot < 0 || slot >= SLOTS) {
            return;
        }
        io.github.miguelsilvaporto.sccport.diagnostics.SccStory.recordAt(
            worldObj,
            xCoord,
            yCoord,
            zCoord,
            io.github.miguelsilvaporto.sccport.diagnostics.SccStory.Kind.FILTER_CHANGED,
            "interface");
        if (entry == null || entry.isEmpty()) {
            engine.clearTemplate(slot);
        } else {
            engine.setFilterEntry(slot, entry);
        }
        markChanged();
    }

    public void setAmount(int slot, int amount) {
        if (slot < 0 || slot >= SLOTS) {
            return;
        }
        engine.setAmount(slot, amount);
        markChanged();
    }

    public void setPlacedBy(UUID value) {
        placedBy = value;
        markChanged();
    }

    public UUID placedBy() {
        return placedBy;
    }

    public boolean mayTakeWhole(NetworkView view) {
        // 1.7.10 port has no controller rights tree: the placer is kept for parity and tools only.
        return view != null || placedBy == null;
    }

    private void markChanged() {
        markDirty();
        sync();
    }

    public void sync() {
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Inventory seen by pipes, hoppers, GregTech machines and by the Interface's own slots
    // ---------------------------------------------------------------------------------------------

    private NetworkView networkView() {
        if (worldObj == null || worldObj.isRemote) {
            return null;
        }
        try {
            return NetworkCache.view(worldObj, xCoord, yCoord, zCoord);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Interface storage operation failed",
                ignored);
            return null;
        }
    }

    private void prepareNetwork() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        NetworkView view = networkView();
        if (view == null || view.storages()
            .isEmpty()) {
            engine.setNetwork(Collections.<IInventory>emptyList());
        } else {
            engine.setNetwork(InterfaceNetwork.inventories(view));
        }
    }

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        NetworkView view = networkView();
        if (view != null) {
            view.keepFresh(this);
            if (view.isDiscovering() && !view.readMissing()) {
                return;
            }
        }
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        cooldown = EVERY;
        try {
            flushReturns();
            if (view != null && !view.storages()
                .isEmpty()) {
                InterfaceStepResult result = InterfaceNetwork.step(engine, view);
                if (result != null && result.worked()) {
                    markChanged();
                }
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Interface storage operation failed",
                ignored);
            // A foreign container must never stop the server tick.
        }
    }

    private void flushReturns() {
        if (returns.isEmpty() || worldObj == null || worldObj.isRemote) {
            return;
        }
        NetworkView view = networkView();
        boolean online = view != null && !view.storages()
            .isEmpty();
        if (online) {
            view.keepFresh(this);
            if (view.isDiscovering() && !view.readMissing()) {
                if (++returnWait < RETURN_WAIT_PASSES) {
                    return;
                }
                online = false;
            }
        } else if (++returnWait < RETURN_WAIT_PASSES) {
            return;
        }
        returnWait = 0;
        List<ItemStack> copy = new ArrayList<ItemStack>(returns);
        returns.clear();
        for (ItemStack stack : copy) {
            if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
                continue;
            }
            ItemStack remainder = online ? InterfaceNetwork.giveBackOne(view, stack) : stack.copy();
            if (remainder != null && remainder.stackSize > 0) {
                dropStack(remainder);
            }
        }
        markDirty();
    }

    private void dropStack(ItemStack stack) {
        if (worldObj == null || stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return;
        }
        if (WrenchDrops.record(stack)) {
            return;
        }
        EntityItem entity = new EntityItem(worldObj, xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, stack.copy());
        entity.delayBeforeCanPickup = 0;
        worldObj.spawnEntityInWorld(entity);
    }

    /** Inserts into the live network (simulated or real); returns the remainder or null. */
    public ItemStack insertIntoNetwork(ItemStack stack, boolean simulate) {
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return null;
        }
        prepareNetwork();
        NetworkView view = networkView();
        if (view == null || view.storages()
            .isEmpty()) {
            return stack.copy();
        }
        view.keepFresh(this);
        if (view.isDiscovering() && !view.readMissing()) {
            return stack.copy();
        }
        return InterfaceNetwork.insert(engine, view, stack.copy(), simulate);
    }

    /** Puts a remainder into a free or matching buffer slot; returns how many items were kept. */
    public int addToBuffer(int slot, ItemStack stack) {
        return engine.addToBufferDirect(slot, stack);
    }

    /** Takes one stack out of the buffer through the window; never touches the rest. */
    public ItemStack takeFromBuffer(int slot, int amount) {
        if (slot < 0 || slot >= SLOTS || amount <= 0) {
            return null;
        }
        ItemStack taken = engine.itemView()
            .decrStackSize(slot, amount);
        if (taken != null && taken.stackSize > 0) {
            markChanged();
            return taken;
        }
        return null;
    }

    /** Menu-visible stack (at most one normal stack) of one buffer slot. */
    public ItemStack menuStack(int slot) {
        if (slot < 0 || slot >= SLOTS) {
            return null;
        }
        ItemStack stack = engine.itemView()
            .getStackInSlot(slot);
        return stack == null || stack.stackSize <= 0 ? null : stack;
    }

    @Override
    public int getSizeInventory() {
        return SLOTS + 1;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return engine.itemView()
            .getStackInSlot(slot);
    }

    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        ItemStack taken = engine.itemView()
            .decrStackSize(slot, amount);
        if (taken != null && taken.stackSize > 0) {
            markChanged();
            return taken;
        }
        return null;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return engine.itemView()
            .getStackInSlotOnClosing(slot);
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        if (slot < 0 || slot > INPUT || stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return;
        }
        prepareNetwork();
        ItemStack remainder = InterfaceNetwork.insert(engine, networkView(), stack.copy(), false);
        if (remainder != null && remainder.stackSize > 0) {
            int added = slot == INPUT ? 0 : engine.addToBufferDirect(slot, remainder);
            if (added < remainder.stackSize) {
                ItemStack loose = remainder.copy();
                loose.stackSize = remainder.stackSize - added;
                dropStack(loose);
            }
        }
        markChanged();
    }

    @Override
    public String getInventoryName() {
        return "container.scc_interface";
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
        return player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) <= 64.0D;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        // A shown stack that a hopper raises, or a pipe writes back larger, would lose or double items.
        if (slot != INPUT || stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return false;
        }
        prepareNetwork();
        NetworkView view = networkView();
        if (view == null || view.storages()
            .isEmpty()) {
            return false;
        }
        return InterfaceNetwork.insert(engine, view, stack.copy(), true) == null;
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        return side < 0 || side > 5 ? new int[0] : new int[] { 0, 1, 2, 3, 4, 5, 6, 7, 8, INPUT };
    }

    @Override
    public boolean canInsertItem(int slot, ItemStack stack, int side) {
        return isItemValidForSlot(slot, stack);
    }

    @Override
    public boolean canExtractItem(int slot, ItemStack stack, int side) {
        return slot >= 0 && slot < SLOTS && engine.held(slot) > 0;
    }

    // ---------------------------------------------------------------------------------------------
    // Fluids (f: templates): any fluid goes into the network, only exported f: names drain
    // ---------------------------------------------------------------------------------------------

    private List<String> exportedFluids() {
        List<String> names = new ArrayList<String>();
        for (int slot = 0; slot < SLOTS; slot++) {
            String name = engine.templateFluidName(slot);
            if (name != null && !name.isEmpty() && !names.contains(name)) {
                names.add(name);
            }
        }
        return names;
    }

    private TerminalFluids fluids() {
        NetworkView view = networkView();
        if (view == null || view.storages()
            .isEmpty()) {
            return null;
        }
        return new NetworkFluids(view);
    }

    @Override
    public int fill(ForgeDirection from, FluidStack resource, boolean doFill) {
        if (resource == null || resource.getFluid() == null || resource.amount <= 0) {
            return 0;
        }
        TerminalFluids fluids = fluids();
        if (fluids == null) {
            return 0;
        }
        try {
            long moved = fluids.fill(TerminalFluidKey.of(resource), resource.amount, !doFill);
            if (moved > 0 && doFill) {
                markDirty();
            }
            return (int) Math.min(Math.max(0L, moved), Integer.MAX_VALUE);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Interface storage operation failed",
                ignored);
            return 0;
        }
    }

    @Override
    public FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
        if (resource == null || resource.getFluid() == null || resource.amount <= 0) {
            return null;
        }
        List<String> exported = exportedFluids();
        if (!exported.contains(
            resource.getFluid()
                .getName())) {
            return null;
        }
        TerminalFluids fluids = fluids();
        if (fluids == null) {
            return null;
        }
        try {
            long moved = fluids.drain(TerminalFluidKey.of(resource), resource.amount, !doDrain);
            if (moved > 0 && doDrain) {
                markDirty();
            }
            if (moved <= 0) {
                return null;
            }
            return new FluidStack(resource.getFluid(), (int) Math.min(moved, Integer.MAX_VALUE));
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Interface storage operation failed",
                ignored);
            return null;
        }
    }

    @Override
    public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
        if (maxDrain <= 0) {
            return null;
        }
        TerminalFluids fluids = fluids();
        if (fluids == null) {
            return null;
        }
        for (String name : exportedFluids()) {
            Fluid fluid = FluidRegistry.getFluid(name);
            if (fluid == null) {
                continue;
            }
            try {
                long moved = fluids.drain(TerminalFluidKey.of(fluid), maxDrain, !doDrain);
                if (moved > 0) {
                    if (doDrain) {
                        markDirty();
                    }
                    return new FluidStack(fluid, (int) Math.min(moved, Integer.MAX_VALUE));
                }
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                    "Interface storage operation failed",
                    ignored);
                // Try the next exported fluid.
            }
        }
        return null;
    }

    @Override
    public boolean canFill(ForgeDirection from, Fluid fluid) {
        if (fluid == null) {
            return false;
        }
        TerminalFluids fluids = fluids();
        if (fluids == null) {
            return false;
        }
        try {
            return fluids.fill(TerminalFluidKey.of(fluid), 1L, true) > 0L;
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Interface storage operation failed",
                ignored);
            return false;
        }
    }

    @Override
    public boolean canDrain(ForgeDirection from, Fluid fluid) {
        if (fluid == null || !exportedFluids().contains(fluid.getName())) {
            return false;
        }
        TerminalFluids fluids = fluids();
        if (fluids == null) {
            return false;
        }
        try {
            return fluids.drain(TerminalFluidKey.of(fluid), 1L, true) > 0L;
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Interface storage operation failed",
                ignored);
            return false;
        }
    }

    @Override
    public FluidTankInfo[] getTankInfo(ForgeDirection from) {
        List<String> exported = exportedFluids();
        TerminalFluids fluids = fluids();
        int tanks = Math.max(1, exported.size());
        FluidTankInfo[] info = new FluidTankInfo[tanks];
        if (fluids == null) {
            for (int i = 0; i < tanks; i++) {
                info[i] = new FluidTankInfo(null, Integer.MAX_VALUE);
            }
            return info;
        }
        for (int i = 0; i < tanks; i++) {
            if (i >= exported.size()) {
                info[i] = new FluidTankInfo(null, Integer.MAX_VALUE);
                continue;
            }
            Fluid fluid = FluidRegistry.getFluid(exported.get(i));
            long amount = 0L;
            if (fluid != null) {
                try {
                    Long value = fluids.list()
                        .get(TerminalFluidKey.of(fluid));
                    amount = value == null ? 0L : value.longValue();
                } catch (Throwable ignored) {
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                        "Interface storage operation failed",
                        ignored);
                    amount = 0L;
                }
            }
            FluidStack stack = fluid == null || amount <= 0L ? null
                : new FluidStack(fluid, (int) Math.min(amount, Integer.MAX_VALUE));
            info[i] = new FluidTankInfo(stack, Integer.MAX_VALUE);
        }
        return info;
    }

    // ---------------------------------------------------------------------------------------------
    // Subnet view for a Storage Connector of another network facing this Interface
    // ---------------------------------------------------------------------------------------------

    @Override
    public BulkStorage subnetStorage() {
        final NetworkView view = networkView();
        final Object identity = view != null ? (Object) view : engine.getNetworkId();
        return new SubnetBulkStorage(new SubnetBulkStorage.Remote() {

            @Override
            public List<IInventory> inventories() {
                return view == null ? Collections.<IInventory>emptyList() : InterfaceNetwork.inventories(view);
            }

            @Override
            public Object identity() {
                return identity;
            }
        });
    }

    // ---------------------------------------------------------------------------------------------
    // Breaking the block: nothing in the buffers or returns may disappear
    // ---------------------------------------------------------------------------------------------

    public void dropContents() {
        if (worldObj == null) {
            return;
        }
        NetworkView view = networkView();
        if (view != null) {
            view.keepFresh(this);
            if (view.isDiscovering() && !view.readMissing()) {
                view = null;
            }
        }
        List<ItemStack> leftovers = InterfaceNetwork.emptyInto(engine, view);
        for (ItemStack stack : leftovers) {
            dropStack(stack);
        }
        for (ItemStack stack : returns) {
            dropStack(stack);
        }
        returns.clear();
        markDirty();
    }

    /** For tests and the block's drop path: the stacks that would be dropped right now. */
    public List<ItemStack> bufferSnapshot() {
        List<ItemStack> result = new ArrayList<ItemStack>();
        for (int slot = 0; slot < SLOTS; slot++) {
            ItemStack stack = engine.heldStack(slot);
            if (stack != null && stack.stackSize > 0) {
                result.add(stack);
            }
        }
        return result;
    }

    public List<ItemStack> returns() {
        return returns;
    }

    // ---------------------------------------------------------------------------------------------
    // NBT and client sync
    // ---------------------------------------------------------------------------------------------

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        engine.readFromNBT(tag);
        placedBy = readUuid(tag);
        returns.clear();
        NBTTagList list = tag.getTagList("returns", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            try {
                ItemStack stack = ItemStack.loadItemStackFromNBT(list.getCompoundTagAt(i));
                if (stack != null && stack.getItem() != null && stack.stackSize > 0) {
                    returns.add(stack);
                }
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                    "Interface storage operation failed",
                    ignored);
                // Skip one broken old return stack.
            }
        }
        cooldown = 0;
        returnWait = 0;
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        writeEngine(tag);
        if (placedBy != null) {
            tag.setString("placedBy", placedBy.toString());
        }
        if (!returns.isEmpty()) {
            NBTTagList list = new NBTTagList();
            for (ItemStack stack : returns) {
                if (stack != null && stack.getItem() != null && stack.stackSize > 0) {
                    list.appendTag(stack.writeToNBT(new NBTTagCompound()));
                }
            }
            tag.setTag("returns", list);
        }
    }

    private void writeEngine(NBTTagCompound tag) {
        NBTTagCompound engineTag = engine.writeToNBT();
        for (String key : engineTag.func_150296_c()) {
            tag.setTag(key, engineTag.getTag(key));
        }
    }

    private static UUID readUuid(NBTTagCompound tag) {
        if (!tag.hasKey("placedBy")) {
            return null;
        }
        try {
            String text = tag.getString("placedBy");
            return text == null || text.isEmpty() ? null : UUID.fromString(text);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Interface storage operation failed",
                ignored);
            return null;
        }
    }

    @Override
    public net.minecraft.network.Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeEngine(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
        if (pkt == null || pkt.func_148857_g() == null) {
            return;
        }
        engine.readFromNBT(pkt.func_148857_g());
        if (worldObj != null && worldObj.isRemote) {
            worldObj
                .markBlockRangeForRenderUpdate(xCoord - 1, yCoord - 1, zCoord - 1, xCoord + 1, yCoord + 1, zCoord + 1);
        }
    }

    @Override
    public void validate() {
        super.validate();
        if (worldObj != null && !worldObj.isRemote && worldObj.blockExists(xCoord, yCoord, zCoord)) {
            NetworkCache.invalidateChunk(worldObj, xCoord >> 4, zCoord >> 4);
        }
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (worldObj != null && !worldObj.isRemote) {
            NetworkCache.invalidateChunk(worldObj, xCoord >> 4, zCoord >> 4);
        }
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        if (worldObj != null && !worldObj.isRemote) {
            NetworkCache.invalidateChunk(worldObj, xCoord >> 4, zCoord >> 4);
        }
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
