/*
 * Part of Super Cool Calculator (Unofficial Port). Own addition, not in the original.
 */
package io.github.miguelsilvaporto.sccport.growth;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

import io.github.miguelsilvaporto.sccport.controller.PowerGroups;
import io.github.miguelsilvaporto.sccport.parts.PartMachineLogic;
import io.github.miguelsilvaporto.sccport.sky.SkyConfig;
import io.github.miguelsilvaporto.sccport.sky.SkyPower;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Growth Calculator: one seed stays inside, each harvest goes into the network. A harvest that finds no room waits here
 * and the plant rests until it is gone, so nothing is ever lost or thrown away.
 */
public class TileEntityGrowthCalculator extends TileEntity {

    public static final int SLOT_SEED = 0;
    public static final int SLOT_SOIL = 1;
    /** It works once a second. */
    static final int STEP = 20;
    private static final int HARVESTED = 1;

    private static final int[] TICKS = { 1200, 800, 500, 300, 160, 80 };
    private static final int[] FE_PER_TICK = { 8, 16, 32, 64, 128, 256 };

    /** Seed and soil; not an inventory of the block, or a Storage Connector would take the seed for stock. */
    private final class Content extends InventoryBasic {

        Content() {
            super("growth", false, 2);
        }

        @Override
        public int getInventoryStackLimit() {
            return 1;
        }

        @Override
        public void markDirty() {
            super.markDirty();
            contentChanged();
        }
    }

    private final Content content = new Content();
    private final List<ItemStack> waiting = new ArrayList<ItemStack>();
    private List<GrowthSamples.Yield> yields = Collections.emptyList();
    private int progress;
    private long harvests;
    private String state = "empty";
    private boolean loading;
    private GrowthSamples samples;
    private int shownVersion = -1;
    /** Client: runs between two words of the server. */
    private final GrowthClock clock = new GrowthClock();
    private PlantLook look;

    public static int ticksPerHarvest(SccTier tier) {
        return TICKS[tier == null ? 0 : tier.ordinal()];
    }

    public static int fePerTick(SccTier tier) {
        return FE_PER_TICK[tier == null ? 0 : tier.ordinal()];
    }

    public InventoryBasic content() {
        return content;
    }

    public SccTier tier() {
        return worldObj != null && getBlockType() instanceof BlockGrowthCalculator
            ? ((BlockGrowthCalculator) getBlockType()).tier()
            : SccTier.BASIC;
    }

    public int progress() {
        return progress;
    }

    /** Client: how far the plant is, from 0 to 1, without jumps. */
    public float growth(float partialTicks) {
        return clock.at("growing".equals(state) ? partialTicks : 0.0F, ticksPerHarvest(tier()));
    }

    /** Client: the pictures of the plant, or null. */
    public PlantLook look() {
        return look;
    }

    public long harvests() {
        return harvests;
    }

    /** "growing" or a short word for what it waits for. */
    public String state() {
        return state;
    }

    public List<GrowthSamples.Yield> yields() {
        return yields;
    }

    List<ItemStack> waiting() {
        return waiting;
    }

    private void contentChanged() {
        if (loading || worldObj != null && worldObj.isRemote) {
            return;
        }
        samples = null;
        progress = 0;
        yields = Collections.emptyList();
        shownVersion = -1;
        state = content.getStackInSlot(SLOT_SEED) == null ? "empty" : "looking";
        sync();
    }

    private void sync() {
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markTileEntityChunkModified(xCoord, yCoord, zCoord, this);
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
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
            if ("growing".equals(state)) {
                clock.tick(ticksPerHarvest(tier()));
            }
            return;
        }
        // Each block has its own tick of the second.
        long turn = worldObj.getTotalWorldTime() + (xCoord * 7L + yCoord * 3L + zCoord * 13L);
        if (Math.floorMod(turn, (long) STEP) != 0L) {
            return;
        }
        String next;
        try {
            next = step();
        } catch (RuntimeException error) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.PROCESSING,
                "Growth Calculator failed",
                error);
            next = "error";
        }
        boolean changed = !next.equals(state);
        state = next;
        if (samples != null && samples.version() != shownVersion && (shownVersion < 0 || progress == 0)) {
            shownVersion = samples.version();
            yields = samples.yields();
            changed = true;
        }
        worldObj.markTileEntityChunkModified(xCoord, yCoord, zCoord, this);
        if (changed) {
            sync();
        }
        int meta = "growing".equals(state) ? 1 : 0;
        if (worldObj.getBlockMetadata(xCoord, yCoord, zCoord) != meta) {
            worldObj.setBlockMetadataWithNotify(xCoord, yCoord, zCoord, meta, 2);
        }
    }

    private String step() {
        ItemStack seed = content.getStackInSlot(SLOT_SEED);
        if (seed == null && waiting.isEmpty()) {
            return "empty";
        }
        NetworkView view = NetworkCache.view(worldObj, xCoord, yCoord, zCoord);
        if (view == null || view.storages()
            .isEmpty()) {
            return "network";
        }
        view.keepFresh(this);
        if (view.isDiscovering() && !view.readMissing()) {
            return state;
        }
        deliver(view);
        if (!waiting.isEmpty()) {
            return "full";
        }
        if (seed == null) {
            return "empty";
        }
        if (samples == null) {
            samples = GrowthSamples.of(seed, content.getStackInSlot(SLOT_SOIL));
        }
        if (!samples.ready(worldObj)) {
            progress = 0;
            return samples.problem() == null ? "looking" : samples.problem();
        }
        SccTier tier = tier();
        int whole = ticksPerHarvest(tier);
        if (progress < whole) {
            if (!paid(fePerTick(tier) * (long) STEP)) {
                return "power";
            }
            progress += STEP;
        }
        if (progress >= whole) {
            List<ItemStack> harvest = samples.harvest(worldObj);
            if (harvest != null) {
                progress = 0;
                harvests++;
                worldObj.addBlockEvent(xCoord, yCoord, zCoord, getBlockType(), HARVESTED, 0);
                waiting.addAll(harvest);
                deliver(view);
            }
        }
        return "growing";
    }

    private boolean paid(long wanted) {
        if (!SkyConfig.power()) {
            return true;
        }
        long got = SkyPower.draw(worldObj, xCoord, yCoord, zCoord, wanted, false, PowerGroups.MACHINES)
            .drawn();
        if (got >= wanted) {
            return true;
        }
        SkyPower.giveBack(worldObj, xCoord, yCoord, zCoord, got, PowerGroups.MACHINES);
        return false;
    }

    private void deliver(NetworkView view) {
        for (int i = waiting.size() - 1; i >= 0; i--) {
            ItemStack left = PartMachineLogic.collectIntoStore(view, waiting.get(i));
            if (left == null || left.stackSize <= 0) {
                waiting.remove(i);
            } else {
                waiting.set(i, left);
            }
        }
    }

    /** Everything inside, for a block that is taken down; afterwards it is empty. */
    List<ItemStack> takeAll() {
        List<ItemStack> all = new ArrayList<ItemStack>(waiting);
        waiting.clear();
        loading = true;
        for (int slot = 0; slot < content.getSizeInventory(); slot++) {
            ItemStack there = content.getStackInSlot(slot);
            if (there != null) {
                all.add(there);
                content.setInventorySlotContents(slot, null);
            }
        }
        loading = false;
        contentChanged();
        return all;
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        writeShown(tag);
        NBTTagList list = new NBTTagList();
        for (ItemStack stack : waiting) {
            NBTTagCompound row = stack.writeToNBT(new NBTTagCompound());
            row.setInteger("Amount", stack.stackSize);
            list.appendTag(row);
        }
        tag.setTag("Waiting", list);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        readShown(tag);
        waiting.clear();
        NBTTagList list = tag.getTagList("Waiting", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound row = list.getCompoundTagAt(i);
            ItemStack stack = ItemStack.loadItemStackFromNBT(row);
            if (stack != null) {
                // The game keeps a byte, a large tree gives more.
                stack.stackSize = Math.max(1, row.getInteger("Amount"));
                waiting.add(stack);
            }
        }
    }

    private void writeShown(NBTTagCompound tag) {
        for (int slot = 0; slot < content.getSizeInventory(); slot++) {
            ItemStack there = content.getStackInSlot(slot);
            if (there != null) {
                tag.setTag("Slot" + slot, there.writeToNBT(new NBTTagCompound()));
            }
        }
        tag.setInteger("Progress", progress);
        tag.setLong("Harvests", harvests);
        tag.setString("State", state);
        NBTTagList list = new NBTTagList();
        for (GrowthSamples.Yield yield : yields) {
            NBTTagCompound row = yield.stack()
                .writeToNBT(new NBTTagCompound());
            row.setLong("Hundredths", yield.hundredths());
            list.appendTag(row);
        }
        tag.setTag("Yields", list);
    }

    private void readShown(NBTTagCompound tag) {
        loading = true;
        for (int slot = 0; slot < content.getSizeInventory(); slot++) {
            content.setInventorySlotContents(
                slot,
                tag.hasKey("Slot" + slot, 10) ? ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Slot" + slot))
                    : null);
        }
        loading = false;
        samples = null;
        shownVersion = -1;
        progress = Math.max(0, tag.getInteger("Progress"));
        harvests = Math.max(0L, tag.getLong("Harvests"));
        state = tag.hasKey("State") ? tag.getString("State") : "empty";
        List<GrowthSamples.Yield> read = new ArrayList<GrowthSamples.Yield>();
        NBTTagList list = tag.getTagList("Yields", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound row = list.getCompoundTagAt(i);
            ItemStack stack = ItemStack.loadItemStackFromNBT(row);
            if (stack != null) {
                read.add(new GrowthSamples.Yield(stack, row.getLong("Hundredths")));
            }
        }
        yields = read;
    }

    @Override
    public net.minecraft.network.Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeShown(tag);
        PlantLook plant = samples == null ? null : samples.look();
        if (plant != null) {
            tag.setTag("Look", plant.write());
        }
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        if (packet != null) {
            NBTTagCompound tag = packet.func_148857_g();
            readShown(tag);
            PlantLook next = tag.hasKey("Look", 10) ? PlantLook.read(tag.getCompoundTag("Look")) : null;
            boolean other = look == null ? next != null : next == null || next.id() != look.id();
            if (other) {
                look = next;
                clock.stop();
            }
            if (content.getStackInSlot(SLOT_SEED) == null) {
                clock.stop();
            } else {
                clock.hear(progress, ticksPerHarvest(tier()));
            }
        }
    }

    /** The window tells the client the progress between two packets. */
    void showProgress(int value) {
        progress = value;
        clock.hear(value, ticksPerHarvest(tier()));
    }

    void showHarvests(long value) {
        harvests = value;
    }

    /** Each harvest starts the clock of all who see the block anew. */
    @Override
    public boolean receiveClientEvent(int id, int value) {
        if (id != HARVESTED) {
            return super.receiveClientEvent(id, value);
        }
        if (worldObj != null && worldObj.isRemote) {
            clock.harvest();
        }
        return true;
    }

    /** The plant stands on the block. */
    @Override
    public net.minecraft.util.AxisAlignedBB getRenderBoundingBox() {
        return net.minecraft.util.AxisAlignedBB
            .getBoundingBox(xCoord, yCoord, zCoord, xCoord + 1.0D, yCoord + 2.5D, zCoord + 1.0D);
    }

    @Override
    public double getMaxRenderDistanceSquared() {
        return 48.0D * 48.0D;
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
