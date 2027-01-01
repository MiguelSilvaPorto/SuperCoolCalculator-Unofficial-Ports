/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item Collector entity, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ItemCollectorBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Item Collector: sweeps nearby dropped items into the network through its filter. */
public class TileEntityItemCollector extends TileEntity implements SettingsCardHost {

    public static final int MIN_RANGE = 1;
    public static final int MAX_RANGE = 8;
    public static final int MIN_EVERY = 1;
    public static final int MAX_EVERY = 100;
    public static final int DEFAULT_RANGE = 3;
    public static final int DEFAULT_EVERY = 10;

    private static final int SWEEP_ENTITY_BUDGET = 64;
    /** So many kinds may be refused before the network counts as full for this sweep. */
    private static final int SWEEP_REFUSED_BUDGET = 16;
    private static final long SWEEP_NANOS_BUDGET = 1_500_000L;

    private int range = DEFAULT_RANGE;
    private int every = DEFAULT_EVERY;
    private final ItemFilter filter = new ItemFilter();
    private long collected;
    private transient long nextSweep;
    private transient int sweepTurn;

    public int range() {
        return range;
    }

    public void setRange(int value) {
        range = Math.max(MIN_RANGE, Math.min(MAX_RANGE, value));
        nextSweep = 0L;
        markSync();
    }

    public int every() {
        return every;
    }

    public void setEvery(int value) {
        every = Math.max(MIN_EVERY, Math.min(MAX_EVERY, value));
        nextSweep = 0L;
        markSync();
    }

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
            "collector");
        markSync();
    }

    public void setFilterBlacklist(boolean value) {
        filter.setBlacklist(value);
        io.github.miguelsilvaporto.sccport.diagnostics.SccStory.recordAt(
            worldObj,
            xCoord,
            yCoord,
            zCoord,
            io.github.miguelsilvaporto.sccport.diagnostics.SccStory.Kind.FILTER_CHANGED,
            "collector");
        markSync();
    }

    public long collected() {
        return collected;
    }

    public void markSync() {
        super.markDirty();
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    @Override
    public NBTTagCompound captureSettings() {
        if (range == DEFAULT_RANGE && every == DEFAULT_EVERY && filter.isEmpty() && !filter.blacklist()) {
            return null;
        }
        return copySettings();
    }

    @Override
    public NBTTagCompound copySettings() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("range", range);
        tag.setInteger("every", every);
        filter.save(tag);
        return tag;
    }

    @Override
    public boolean pasteSettings(NBTTagCompound settings) {
        if (settings == null) {
            return false;
        }
        range = settings.hasKey("range") ? Math.max(MIN_RANGE, Math.min(MAX_RANGE, settings.getInteger("range")))
            : DEFAULT_RANGE;
        every = settings.hasKey("every") ? Math.max(MIN_EVERY, Math.min(MAX_EVERY, settings.getInteger("every")))
            : DEFAULT_EVERY;
        filter.load(settings);
        nextSweep = 0L;
        markSync();
        return true;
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
        if (now < nextSweep) {
            return;
        }
        boolean more = sweep(worldObj, now);
        nextSweep = now + (more ? 1L : (long) Math.max(1, every));
    }

    private boolean sweep(World world, long now) {
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
            xCoord - range,
            yCoord - range,
            zCoord - range,
            xCoord + range + 1,
            yCoord + range + 1,
            zCoord + range + 1);
        List<EntityItem> found;
        try {
            found = world.getEntitiesWithinAABB(EntityItem.class, box);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Collector operation failed",
                ignored);
            return false;
        }
        if (found == null || found.isEmpty()) {
            return false;
        }
        List<EntityItem> entities = new ArrayList<EntityItem>(found);
        int total = entities.size();
        int start = Math.floorMod(sweepTurn, total);
        int checked = 0;
        boolean more = false;
        boolean full = false;
        long deadline = System.nanoTime() + SWEEP_NANOS_BUDGET;
        NetworkView view = null;
        boolean changed = false;
        Set<ItemKey> refused = null;
        try {
            for (; checked < total && checked < SWEEP_ENTITY_BUDGET; checked++) {
                if (checked > 0 && (checked & 7) == 0 && System.nanoTime() >= deadline) {
                    more = true;
                    break;
                }
                int index = (start + checked) % total;
                EntityItem entity = entities.get(index);
                if (entity == null || entity.isDead || entity.delayBeforeCanPickup > 0) {
                    continue;
                }
                ItemStack stack = entity.getEntityItem();
                if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
                    continue;
                }
                if (PartMachineLogic.isFresh(entity, now)) {
                    continue;
                }
                if (!filter.accepts(stack)) {
                    continue;
                }
                if (view == null) {
                    view = NetworkCache.view(world, xCoord, yCoord, zCoord);
                }
                if (view == null || view.storages()
                    .isEmpty()) {
                    full = true;
                    break;
                }
                view.keepFresh(this);
                if (view.isDiscovering() && !view.readMissing()) {
                    break;
                }
                ItemKey key = ItemKey.of(stack);
                if (refused != null && refused.contains(key)) {
                    continue;
                }
                ItemStack before = stack.copy();
                ItemStack remainder = PartMachineLogic.collectIntoStore(view, stack);
                int moved = before.stackSize - (remainder == null ? 0 : remainder.stackSize);
                if (moved > 0) {
                    collected += moved;
                    changed = true;
                    if (remainder == null || remainder.stackSize <= 0) {
                        entity.setDead();
                    } else {
                        entity.setEntityItemStack(remainder);
                    }
                } else {
                    // No storage takes this kind now, but one may take the next; a full network is still
                    // not asked for everything that lies on the floor.
                    if (refused == null) {
                        refused = new HashSet<ItemKey>();
                    }
                    refused.add(key);
                    if (refused.size() >= SWEEP_REFUSED_BUDGET) {
                        full = true;
                        checked++;
                        break;
                    }
                }
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Collector operation failed",
                ignored);
            // One broken entity never stops the sweep.
        }
        sweepTurn = total == 0 ? 0 : (start + checked) % Math.max(1, total);
        if (!full && !more && checked < total) {
            more = true;
        }
        if (changed) {
            markSync();
        }
        return more;
    }

    private void writeState(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        tag.setInteger("range", range);
        tag.setInteger("every", every);
        tag.setLong("collected", collected);
        filter.save(tag);
    }

    private void readState(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        range = tag.hasKey("range") ? Math.max(MIN_RANGE, Math.min(MAX_RANGE, tag.getInteger("range"))) : DEFAULT_RANGE;
        every = tag.hasKey("every") ? Math.max(MIN_EVERY, Math.min(MAX_EVERY, tag.getInteger("every"))) : DEFAULT_EVERY;
        collected = Math.max(0L, tag.getLong("collected"));
        filter.load(tag);
        nextSweep = 0L;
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

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
