/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tile entity of the Wireless Transmitter adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/WirelessTransmitterBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;

import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.wireless.WirelessLink;
import io.github.miguelsilvaporto.sccport.wireless.WirelessRange;
import io.github.miguelsilvaporto.sccport.wireless.WirelessReceivers;

/** Wireless Transmitter: range upgrades, known receivers and the wireless heartbeat table. */
public class TileEntityWirelessTransmitter extends TileEntity {

    public static final int MAX_KNOWN = 256;
    private static final int HEARTBEAT_TIMEOUT = 100;
    private static final int HEARTBEAT_EVERY = 20;

    private final WirelessRange range = new WirelessRange();
    private final Map<WirelessLink, Long> live = new LinkedHashMap<WirelessLink, Long>();
    private final Map<WirelessLink, Boolean> known = new LinkedHashMap<WirelessLink, Boolean>();
    private boolean active;
    private boolean bookedKnown;

    public WirelessRange rangeState() {
        return range;
    }

    public int range() {
        return range.range();
    }

    public boolean infinite() {
        return range.infinite();
    }

    public boolean dimensional() {
        return range.dimensional();
    }

    public int rangeUpgrades() {
        return range.rangeUpgrades();
    }

    public int powerCostHundredths() {
        return range.powerCostHundredths();
    }

    public boolean addRangeUpgrade() {
        if (!range.addRangeUpgrade()) {
            return false;
        }
        upgradesChanged();
        return true;
    }

    public boolean addInfiniteUpgrade() {
        if (!range.addInfiniteUpgrade()) {
            return false;
        }
        upgradesChanged();
        return true;
    }

    public boolean addDimensionalUpgrade() {
        if (!range.addDimensionalUpgrade()) {
            return false;
        }
        upgradesChanged();
        return true;
    }

    public int takeRangeUpgrades() {
        int taken = range.takeRangeUpgrades();
        if (taken > 0) {
            upgradesChanged();
        }
        return taken;
    }

    public boolean takeInfiniteUpgrade() {
        if (!range.takeInfiniteUpgrade()) {
            return false;
        }
        upgradesChanged();
        return true;
    }

    public boolean takeDimensionalUpgrade() {
        if (!range.takeDimensionalUpgrade()) {
            return false;
        }
        upgradesChanged();
        return true;
    }

    /** Must be called after the exposed range state is mutated directly. */
    public void rangeChanged() {
        upgradesChanged();
    }

    private void upgradesChanged() {
        markDirty();
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
            NetworkCache.invalidate(worldObj);
        }
    }

    public boolean reaches(int targetDim, double targetX, double targetY, double targetZ) {
        int sourceDim = worldObj == null ? 0 : worldObj.provider.dimensionId;
        return range
            .reaches(sourceDim, xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, targetDim, targetX, targetY, targetZ);
    }

    public void heartbeat(int dim, int x, int y, int z) {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        WirelessLink link = new WirelessLink(x, y, z, dim);
        long now = worldObj.getTotalWorldTime();
        Long previous = live.put(link, Long.valueOf(now));
        boolean addedKnown = known.size() < MAX_KNOWN && known.put(link, Boolean.TRUE) == null;
        if (previous == null || addedKnown) {
            markDirty();
            NetworkCache.invalidate(worldObj);
        }
        if (addedKnown) {
            WirelessReceivers
                .noteKnown(worldObj, link, new WirelessLink(xCoord, yCoord, zCoord, transmitterDimension()));
        }
        if (!active) {
            active = true;
            updateActiveMetadata(true);
        }
    }

    /** Registers a known receiver without a live heartbeat (used by tests and placement). */
    public boolean rememberReceiver(int dimension, int x, int y, int z) {
        WirelessLink link = new WirelessLink(x, y, z, dimension);
        if (known.containsKey(link)) {
            return true;
        }
        if (known.size() >= MAX_KNOWN) {
            return false;
        }
        known.put(link, Boolean.TRUE);
        return true;
    }

    public List<WirelessLink> knownReceivers() {
        List<WirelessLink> list = new ArrayList<WirelessLink>(known.keySet());
        for (WirelessLink endpoint : live.keySet()) {
            if (!list.contains(endpoint) && list.size() < MAX_KNOWN) {
                list.add(endpoint);
            }
        }
        return list;
    }

    public int receiverCount() {
        return liveReceivers().size();
    }

    /** Known receivers that reported in during the last timeout window. */
    public List<WirelessLink> liveReceivers() {
        ArrayList<WirelessLink> result = new ArrayList<WirelessLink>();
        if (worldObj == null) {
            return result;
        }
        long now = worldObj.getTotalWorldTime();
        for (Map.Entry<WirelessLink, Long> entry : live.entrySet()) {
            Long seen = entry.getValue();
            if (entry.getKey() != null && seen != null && now - seen.longValue() <= HEARTBEAT_TIMEOUT) {
                result.add(entry.getKey());
            }
        }
        return result;
    }

    public boolean isLive(WirelessLink link) {
        if (link == null || worldObj == null) {
            return false;
        }
        Long seen = live.get(link);
        return seen != null && worldObj.getTotalWorldTime() - seen.longValue() <= HEARTBEAT_TIMEOUT;
    }

    private int transmitterDimension() {
        return worldObj != null && worldObj.provider != null ? worldObj.provider.dimensionId : 0;
    }

    public boolean active() {
        return active;
    }

    private void prune() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        long now = worldObj.getTotalWorldTime();
        Iterator<Map.Entry<WirelessLink, Long>> liveIterator = live.entrySet()
            .iterator();
        boolean changed = false;
        while (liveIterator.hasNext()) {
            Map.Entry<WirelessLink, Long> entry = liveIterator.next();
            if (now - entry.getValue()
                .longValue() > HEARTBEAT_TIMEOUT) {
                liveIterator.remove();
                changed = true;
            }
        }
        Iterator<WirelessLink> knownIterator = known.keySet()
            .iterator();
        while (knownIterator.hasNext()) {
            WirelessLink link = knownIterator.next();
            if (live.containsKey(link)) {
                continue;
            }
            if (worldObj.provider.dimensionId != link.dimension()) {
                continue;
            }
            if (!worldObj.blockExists(link.x(), link.y(), link.z())) {
                continue;
            }
            TileEntity tile = worldObj.getTileEntity(link.x(), link.y(), link.z());
            if (!(tile instanceof TileEntityWirelessReceiver)) {
                knownIterator.remove();
                changed = true;
            } else {
                WirelessLink back = ((TileEntityWirelessReceiver) tile).link();
                if (back == null || !back.matches(xCoord, yCoord, zCoord, worldObj.provider.dimensionId)) {
                    knownIterator.remove();
                    changed = true;
                }
            }
        }
        if (changed) {
            markDirty();
            NetworkCache.invalidate(worldObj);
        }
        boolean nextActive = !live.isEmpty();
        if (nextActive != active) {
            active = nextActive;
            updateActiveMetadata(active);
        }
    }

    private void updateActiveMetadata(boolean on) {
        if (worldObj == null || worldObj.isRemote
            || worldObj.getBlock(xCoord, yCoord, zCoord) != TerminalMod.wirelessTransmitter) {
            return;
        }
        int meta = worldObj.getBlockMetadata(xCoord, yCoord, zCoord);
        int next = on ? (meta | 1) : (meta & ~1);
        if (next != meta) {
            worldObj.setBlockMetadataWithNotify(xCoord, yCoord, zCoord, next, 2);
        }
    }

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        if (worldObj.getTotalWorldTime() % HEARTBEAT_EVERY == 0L) {
            prune();
            if (!bookedKnown) {
                bookedKnown = true;
                WirelessLink here = new WirelessLink(xCoord, yCoord, zCoord, transmitterDimension());
                for (WirelessLink link : known.keySet()) {
                    WirelessReceivers.noteKnown(worldObj, link, here);
                }
            }
        }
    }

    @Override
    public boolean canUpdate() {
        return true;
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        range.writeToNBT(tag);
        NBTTagList list = new NBTTagList();
        for (WirelessLink link : known.keySet()) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setLong("pos", link.packedPosition());
            entry.setInteger("dim", link.dimension());
            list.appendTag(entry);
        }
        if (list.tagCount() > 0) {
            tag.setTag("known", list);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        range.readFromNBT(tag);
        live.clear();
        known.clear();
        NBTTagList list = tag.getTagList("known", 10);
        for (int i = 0; i < list.tagCount() && known.size() < MAX_KNOWN; i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            if (!entry.hasKey("pos", 4) || !entry.hasKey("dim", 3)) {
                continue;
            }
            long packed = entry.getLong("pos");
            int dim = entry.getInteger("dim");
            known.put(
                new WirelessLink(
                    WirelessLink.unpackX(packed),
                    WirelessLink.unpackY(packed),
                    WirelessLink.unpackZ(packed),
                    dim),
                Boolean.TRUE);
        }
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
