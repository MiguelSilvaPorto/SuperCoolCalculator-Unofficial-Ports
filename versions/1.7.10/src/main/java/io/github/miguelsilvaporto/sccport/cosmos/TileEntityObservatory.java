/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Observatory tile entity adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ObservatoryBlockEntity.java and network/FactoryLog.java (history rings kept here).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.Arrays;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.settings.BlockSettingsHost;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Live network summary plus three persisted history rings (5 min, hour, day). */
public class TileEntityObservatory extends TileEntity implements BlockSettingsHost {

    public static final int[] RING_SIZE = { 12, 24, 30 };
    public static final int SERIES = 6; // util, orders, out, blocked, lead, jobs per hour
    private final int[][][] history = new int[3][SERIES][];
    private NBTTagCompound summary = new NBTTagCompound();
    private long since;
    private boolean active;
    private int ticksUntilRefresh;

    public TileEntityObservatory() {
        for (int window = 0; window < 3; window++) {
            for (int series = 0; series < SERIES; series++) {
                history[window][series] = new int[RING_SIZE[window]];
            }
        }
    }

    public NBTTagCompound summary() {
        return summary == null ? new NBTTagCompound() : summary;
    }

    public boolean active() {
        return active;
    }

    public int slotTicks() {
        return 6000;
    }

    public long since() {
        return since;
    }

    public int coveredSamples(int window) {
        int size = RING_SIZE[Math.max(0, Math.min(2, window))];
        int[] util = history[window][0];
        int count = 0;
        for (int value : util) {
            if (value > 0) {
                count++;
            }
        }
        return count;
    }

    public int[] history(int window, int series) {
        int w = Math.max(0, Math.min(2, window));
        int s = Math.max(0, Math.min(SERIES - 1, series));
        int[] source = history[w][s];
        int[] copy = new int[source.length];
        System.arraycopy(source, 0, copy, 0, source.length);
        return copy;
    }

    /** Shift a ring and append the newest value; visible for pure per-tile tests. */
    static void push(int[] ring, int value) {
        if (ring == null || ring.length == 0) {
            return;
        }
        System.arraycopy(ring, 1, ring, 0, ring.length - 1);
        ring[ring.length - 1] = value;
    }

    @Override
    public boolean canUpdate() {
        return true;
    }

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote || !worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return;
        }
        if (since == 0L) {
            since = worldObj.getTotalWorldTime();
        }
        if (ticksUntilRefresh > 0) {
            ticksUntilRefresh--;
            return;
        }
        ticksUntilRefresh = 99;
        refresh();
    }

    public void refresh() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        World world = worldObj;
        NetworkView view = NetworkCache.view(world, xCoord, yCoord, zCoord);
        if (view != null) {
            view.keepFresh(this);
        }
        NBTTagCompound next = ObservatoryReport.summary(world, view, this);
        if (ControllerConfig.get()
            .factoryLog()) {
            sample(world, view);
        }
        boolean changed = !String.valueOf(next)
            .equals(String.valueOf(summary));
        summary = next;
        boolean nextActive = next.getInteger("on") == 1 || next.getInteger("on") == -1 && next.getInteger("m") > 0;
        if (changed) {
            markDirty();
            if (world.blockExists(xCoord, yCoord, zCoord)) {
                world.markBlockForUpdate(xCoord, yCoord, zCoord);
            }
        }
        if (nextActive != active) {
            active = nextActive;
            if (world.blockExists(xCoord, yCoord, zCoord)
                && world.getBlock(xCoord, yCoord, zCoord) instanceof BlockObservatory) {
                int meta = world.getBlockMetadata(xCoord, yCoord, zCoord);
                int wanted = active ? 1 : 0;
                if ((meta & 1) != wanted) {
                    world.setBlockMetadataWithNotify(xCoord, yCoord, zCoord, wanted, 2);
                }
            }
        }
    }

    private void sample(World world, NetworkView view) {
        long now = world.getTotalWorldTime();
        int[] intervals = { 6000, 72000, 1728000 };
        long offset = (xCoord * 31L + yCoord * 17L + zCoord) & 0xFFL;
        if (view == null || now % intervals[0] != offset % intervals[0]) {
            return;
        }
        ObservatoryReport.Scan scan = ObservatoryReport.scan(world, view);
        int util = ObservatoryReport.utilPerMille(scan.working, scan.totalMachines);
        int out = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, scan.feOut));
        int blocked = scan.blocked;
        int lead = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, scan.leadTicks));
        int jobsPerHour = scan.activeOrders;
        for (int window = 0; window < 3; window++) {
            if (now % intervals[window] != offset % intervals[window]) {
                continue;
            }
            push(history[window][0], util);
            push(history[window][1], jobsPerHour);
            push(history[window][2], out);
            push(history[window][3], blocked);
            push(history[window][4], lead);
            push(history[window][5], jobsPerHour);
            markDirty();
        }
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        return AxisAlignedBB
            .getBoundingBox(xCoord - 1.5D, yCoord, zCoord - 1.5D, xCoord + 2.5D, yCoord + 3.5D, zCoord + 2.5D);
    }

    @Override
    public NBTTagCompound captureSettings() {
        NBTTagCompound obs = new NBTTagCompound();
        if (summary != null && !summary.hasNoTags()) {
            obs.setTag("s", summary.copy());
        }
        if (since != 0L) {
            obs.setLong("since", since);
        }
        if (active) {
            obs.setBoolean("active", true);
        }
        for (int window = 0; window < 3; window++) {
            for (int series = 0; series < SERIES; series++) {
                int[] values = history[window][series];
                boolean any = false;
                for (int value : values) {
                    if (value != 0) {
                        any = true;
                        break;
                    }
                }
                if (any) {
                    obs.setIntArray("h" + window + "_" + series, values.clone());
                }
            }
        }
        NBTTagCompound out = new NBTTagCompound();
        if (!obs.hasNoTags()) {
            out.setTag("Obs", obs);
        }
        return out;
    }

    @Override
    public void applySettings(NBTTagCompound settings) {
        summary = new NBTTagCompound();
        since = 0L;
        active = false;
        for (int window = 0; window < 3; window++) {
            for (int series = 0; series < SERIES; series++) {
                Arrays.fill(history[window][series], 0);
            }
        }
        if (settings != null) {
            NBTTagCompound obs = settings.getCompoundTag("Obs");
            if (obs.hasKey("s", 10)) {
                summary = (NBTTagCompound) obs.getCompoundTag("s")
                    .copy();
            }
            since = obs.getLong("since");
            active = obs.getBoolean("active");
            for (int window = 0; window < 3; window++) {
                for (int series = 0; series < SERIES; series++) {
                    int[] loaded = obs.getIntArray("h" + window + "_" + series);
                    if (loaded != null && loaded.length == RING_SIZE[window]) {
                        System.arraycopy(loaded, 0, history[window][series], 0, RING_SIZE[window]);
                    }
                }
            }
        }
        markDirty();
        if (worldObj != null && !worldObj.isRemote && worldObj.blockExists(xCoord, yCoord, zCoord)) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        NBTTagCompound obs = new NBTTagCompound();
        obs.setTag("s", summary == null ? new NBTTagCompound() : summary);
        obs.setLong("since", since);
        obs.setBoolean("active", active);
        for (int window = 0; window < 3; window++) {
            for (int series = 0; series < SERIES; series++) {
                obs.setIntArray("h" + window + "_" + series, history[window][series]);
            }
        }
        tag.setTag("Obs", obs);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        NBTTagCompound obs = tag.getCompoundTag("Obs");
        summary = obs.getCompoundTag("s");
        since = obs.getLong("since");
        active = obs.getBoolean("active");
        for (int window = 0; window < 3; window++) {
            for (int series = 0; series < SERIES; series++) {
                int[] loaded = obs.getIntArray("h" + window + "_" + series);
                int size = RING_SIZE[window];
                if (loaded != null && loaded.length == size) {
                    System.arraycopy(loaded, 0, history[window][series], 0, size);
                }
            }
        }
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeToNBT(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        if (packet != null && packet.func_148857_g() != null) {
            readFromNBT(packet.func_148857_g());
        }
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
