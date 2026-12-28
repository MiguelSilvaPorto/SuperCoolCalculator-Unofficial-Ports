/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item Collector entity, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ItemCollectorBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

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

    private int range = DEFAULT_RANGE;
    private int every = DEFAULT_EVERY;
    private final ItemFilter filter = new ItemFilter();
    private long collected;
    private transient long nextSweep;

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
        markSync();
    }

    public void setFilterBlacklist(boolean value) {
        filter.setBlacklist(value);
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
        nextSweep = now + Math.max(1, every);
        sweep(worldObj, now);
    }

    private void sweep(World world, long now) {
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
            return;
        }
        if (found == null || found.isEmpty()) {
            return;
        }
        List<EntityItem> entities = new ArrayList<EntityItem>(found);
        NetworkView view = null;
        boolean changed = false;
        try {
            for (EntityItem entity : entities) {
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
                    break;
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
                }
            }
        } catch (Throwable ignored) {
            // One broken entity never stops the sweep.
        }
        if (changed) {
            markSync();
        }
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
}
