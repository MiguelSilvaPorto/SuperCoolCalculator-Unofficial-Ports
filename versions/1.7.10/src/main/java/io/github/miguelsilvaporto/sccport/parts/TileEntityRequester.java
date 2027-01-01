/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Requester block entity rules, states, intervals, batches and NBT adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), network/RequesterBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

import io.github.miguelsilvaporto.sccport.block.TileEntityStorageTerminal;
import io.github.miguelsilvaporto.sccport.jobs.JobEndLog;
import io.github.miguelsilvaporto.sccport.order.OrderQueue;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityCraftingTerminal;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityTerminalPanel;

/** Block entity of the Requester: six rows that keep a target amount in the network. */
public class TileEntityRequester extends TileEntity implements SettingsCardHost {

    public static final int ROWS = 6;
    public static final int[] INTERVALS = new int[] { 5, 10, 30, 60, 120, 300, 600, 1800 };
    public static final int[] BATCHES = new int[] { 0, 8, 16, 32, 64, 128, 256, 512 };
    public static final long MAX_AMOUNT = RequesterRow.MAX_AMOUNT;
    public static final int MAX_ORDER = RequesterOrders.MAX_ORDER;

    private static final long CHECK_BUDGET_NANOS = 1_000_000L;
    private static final Map<NetworkView, Boolean> TERMINAL_CACHE = Collections
        .synchronizedMap(new WeakHashMap<NetworkView, Boolean>());

    private final RequesterRow[] rows = new RequesterRow[ROWS];
    private UUID owner;
    private boolean quiet;
    private long nextCheck;
    private transient int rowTurn;

    public TileEntityRequester() {
        for (int i = 0; i < ROWS; i++) {
            rows[i] = new RequesterRow();
        }
    }

    public RequesterRow row(int index) {
        return rows[Math.max(0, Math.min(ROWS - 1, index))];
    }

    @Override
    public NBTTagCompound captureSettings() {
        if (quiet) {
            return copySettings();
        }
        for (RequesterRow row : rows) {
            if (row.item != null || row.amount != RequesterRow.DEFAULT_AMOUNT
                || row.interval != RequesterRow.DEFAULT_INTERVAL
                || row.batch != 0
                || row.enabled) {
                return copySettings();
            }
        }
        return null;
    }

    @Override
    public NBTTagCompound copySettings() {
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        for (RequesterRow row : rows) {
            NBTTagCompound entry = new NBTTagCompound();
            if (row.item != null) {
                String encoded = TerminalItemCodec.encodeKey(row.item);
                if (encoded != null) {
                    entry.setString("item", encoded);
                }
            }
            entry.setLong("amount", row.amount);
            entry.setInteger("interval", row.interval);
            entry.setInteger("batch", row.batch);
            entry.setBoolean("on", row.enabled);
            list.appendTag(entry);
        }
        tag.setTag("rows", list);
        tag.setBoolean("quiet", quiet);
        return tag;
    }

    @Override
    public boolean pasteSettings(NBTTagCompound settings) {
        if (settings == null) {
            return false;
        }
        NBTTagList list = settings.getTagList("rows", 10);
        for (int i = 0; i < ROWS; i++) {
            RequesterRow row = rows[i];
            row.item = null;
            row.fluid = null;
            row.amount = RequesterRow.DEFAULT_AMOUNT;
            row.interval = RequesterRow.DEFAULT_INTERVAL;
            row.batch = 0;
            row.enabled = false;
            row.gap = "";
            row.fails = 0;
            row.jobFails = 0;
            row.lastFail = "";
            row.have = 0L;
            row.state = "off";
            row.resetOrderState();
            if (i >= list.tagCount()) {
                continue;
            }
            NBTTagCompound entry = list.getCompoundTagAt(i);
            String encoded = entry.getString("item");
            if (encoded != null && !encoded.isEmpty()) {
                try {
                    row.item = TerminalItemCodec.decodeKey(encoded);
                } catch (Throwable ignored) {
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                        "Requester operation failed",
                        ignored);
                    row.item = null;
                }
            }
            if (entry.hasKey("fluidName")) {
                String fname = entry.getString("fluidName");
                if (fname != null && !fname.isEmpty()) {
                    net.minecraftforge.fluids.Fluid f = net.minecraftforge.fluids.FluidRegistry.getFluid(fname);
                    if (f != null) {
                        net.minecraft.nbt.NBTTagCompound ftag = entry.hasKey("fluidTag")
                            ? entry.getCompoundTag("fluidTag")
                            : null;
                        row.fluid = io.github.miguelsilvaporto.sccport.craft.FluidKey.of(f, ftag);
                    }
                }
            }
            row.amount = Math.max(1L, Math.min(row.maxAmount(), entry.getLong("amount")));
            row.interval = Math.max(0, Math.min(INTERVALS.length - 1, entry.getInteger("interval")));
            row.batch = Math.max(0, Math.min(9999, entry.getInteger("batch")));
            row.enabled = !entry.hasKey("on") || entry.getBoolean("on");
            row.state = row.enabled && row.item != null ? "low" : "off";
        }
        quiet = settings.getBoolean("quiet");
        markSync();
        return true;
    }

    public UUID owner() {
        return owner;
    }

    public void setOwner(UUID value) {
        owner = value;
        markSync();
    }

    public EntityPlayer ownerPlayer() {
        if (owner == null || worldObj == null || worldObj.playerEntities == null) {
            return null;
        }
        for (Object object : worldObj.playerEntities) {
            if (object instanceof EntityPlayer && owner.equals(((EntityPlayer) object).getUniqueID())) {
                return (EntityPlayer) object;
            }
        }
        return null;
    }

    public boolean quiet() {
        return quiet;
    }

    public void toggleQuiet() {
        quiet = !quiet;
        markSync();
    }

    public void setItem(int index, ItemKey key) {
        if (index < 0 || index >= ROWS) {
            return;
        }
        RequesterRow row = rows[index];
        if (key == null ? row.item != null : !key.equals(row.item)) {
            row.resetOrderState();
            row.item = key;
            if (key == null) {
                row.state = "off";
            }
            row.gap = "";
            row.fails = 0;
            row.jobFails = 0;
            row.lastFail = "";
            row.have = 0L;
        }
        markSync();
    }

    public void setAmount(int index, long amount) {
        if (index < 0 || index >= ROWS) {
            return;
        }
        RequesterRow row = rows[index];
        row.amount = Math.max(1L, Math.min(row.maxAmount(), amount));
        row.resetOrderState();
        markSync();
    }

    public void setInterval(int index, int value) {
        if (index < 0 || index >= ROWS) {
            return;
        }
        RequesterRow row = rows[index];
        row.interval = Math.max(0, Math.min(INTERVALS.length - 1, value));
        row.resetOrderState();
        markSync();
    }

    public void setBatch(int index, int value) {
        if (index < 0 || index >= ROWS) {
            return;
        }
        RequesterRow row = rows[index];
        row.batch = Math.max(0, Math.min(9999, value));
        row.resetOrderState();
        markSync();
    }

    public void toggle(int index) {
        if (index < 0 || index >= ROWS) {
            return;
        }
        RequesterRow row = rows[index];
        row.enabled = !row.enabled;
        row.resetOrderState();
        row.state = row.enabled ? "low" : "off";
        markSync();
    }

    public void toggleFluid(int index) {
        // 1.7.10 item rows only; kept as a documented no-op so a stale click changes nothing.
    }

    public void clearRow(int index) {
        if (index < 0 || index >= ROWS) {
            return;
        }
        RequesterRow row = rows[index];
        row.item = null;
        row.amount = 64L;
        row.interval = RequesterRow.DEFAULT_INTERVAL;
        row.batch = 0;
        row.enabled = false;
        row.state = "off";
        row.have = 0L;
        row.gap = "";
        row.fails = 0;
        row.jobFails = 0;
        row.lastFail = "";
        row.resetOrderState();
        markSync();
    }

    public void markSync() {
        markDirty();
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    public NetworkView orderView() {
        if (worldObj == null || worldObj.isRemote) {
            return null;
        }
        try {
            return NetworkCache.view(worldObj, xCoord, yCoord, zCoord);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                "Requester operation failed",
                ignored);
            return null;
        }
    }

    public boolean hasTerminal(NetworkView view) {
        if (view == null) {
            return false;
        }
        synchronized (TERMINAL_CACHE) {
            Boolean cached = TERMINAL_CACHE.get(view);
            if (cached != null) {
                return cached.booleanValue();
            }
        }
        boolean found = false;
        for (NetworkView.Site site : view.sites()) {
            try {
                if (!view.world()
                    .isLoaded(site.x(), site.y(), site.z())) {
                    continue;
                }
                Object tile = view.world()
                    .getTileEntity(site.x(), site.y(), site.z());
                if (tile instanceof TileEntityStorageTerminal || tile instanceof TileEntityCraftingTerminal
                    || tile instanceof TileEntityTerminalPanel) {
                    found = true;
                    break;
                }
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                    "Requester operation failed",
                    ignored);
                // An unreadable site is not a terminal.
            }
        }
        synchronized (TERMINAL_CACHE) {
            Boolean cached = TERMINAL_CACHE.get(view);
            if (cached != null) {
                return cached.booleanValue();
            }
            TERMINAL_CACHE.put(view, Boolean.valueOf(found));
        }
        return found;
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
        if (now < nextCheck) {
            return;
        }
        nextCheck = now + 20L;
        boolean anyItem = false;
        for (RequesterRow row : rows) {
            if (row.item != null) {
                anyItem = true;
                break;
            }
        }
        if (!anyItem) {
            return;
        }
        NetworkView view = orderView();
        boolean terminal = view != null && hasTerminal(view);
        Map<ItemKey, Long> stock = null;
        if (view != null) {
            view.keepFresh(this);
            try {
                stock = view.list();
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                    "Requester operation failed",
                    ignored);
                stock = null;
            }
        }
        long deadline = System.nanoTime() + CHECK_BUDGET_NANOS;
        int start = Math.floorMod(rowTurn, ROWS);
        int processed = 0;
        boolean moreRows = false;
        boolean changed = false;
        try {
            for (int index = 0; index < ROWS; index++) {
                if (processed > 0 && System.nanoTime() >= deadline) {
                    moreRows = true;
                    break;
                }
                int rowIndex = (start + index) % ROWS;
                processed++;
                RequesterRow row = rows[rowIndex];
                if (row.item == null) {
                    if (row.have != 0L) {
                        row.have = 0L;
                        changed = true;
                    }
                    if (!"off".equals(row.state)) {
                        row.state = "off";
                        changed = true;
                    }
                    continue;
                }
                long have = 0L;
                if (stock != null) {
                    Long value = stock.get(row.item);
                    have = value == null ? 0L : value.longValue();
                }
                if (have != row.have) {
                    row.have = have;
                    changed = true;
                }
                if (!row.enabled) {
                    if (!"off".equals(row.state)) {
                        row.state = "off";
                        changed = true;
                    }
                    continue;
                }
                if (row.jobId > 0L) {
                    if (OrderQueue.alive(worldObj, view, row.jobId)) {
                        if (!"order".equals(row.state)) {
                            row.state = "order";
                            changed = true;
                        }
                        continue;
                    }
                    long endedId = row.jobId;
                    row.jobId = 0L;
                    JobEndLog.End end = JobEndLog.find(endedId, null);
                    if (end != null && !end.ok() && !end.cancelled()) {
                        row.jobFails = Math.min(row.jobFails + 1, 30);
                        row.state = "jobfailed";
                        String reason = end.reason();
                        row.lastFail = reason == null || reason.isEmpty() ? "failed" : reason;
                        int backoff = RequesterOrders.backoffSeconds(row, true) * 20;
                        row.nextAt = now + backoff;
                        row.period = backoff;
                        if (!quiet) {
                            RequesterOrders.jobEndedFailed(this, row, row.item);
                        }
                    } else {
                        row.clearJobFails();
                        row.clearGap();
                        row.have = have;
                        row.state = have >= row.amount ? "ok" : "low";
                        int ticks = Math.max(1, row.intervalSeconds()) * 20;
                        row.nextAt = now + ticks;
                        row.period = ticks;
                    }
                    markSync();
                    changed = true;
                    continue;
                }
                if (row.inFlight) {
                    if (!"order".equals(row.state)) {
                        row.state = "order";
                        changed = true;
                    }
                    continue;
                }
                if (!terminal || view == null) {
                    if (!"noterminal".equals(row.state)) {
                        row.state = "noterminal";
                        changed = true;
                    }
                    row.nextAt = now + 100L;
                    row.period = 100;
                    continue;
                }
                if (row.have >= row.amount) {
                    if (!"ok".equals(row.state)) {
                        row.state = "ok";
                        changed = true;
                    }
                    if (!row.gap.isEmpty() || row.fails != 0 || row.jobFails != 0 || !row.lastFail.isEmpty()) {
                        row.clearGap();
                        row.clearJobFails();
                        changed = true;
                    }
                    int ticks = Math.max(1, row.intervalSeconds()) * 20;
                    row.nextAt = now + ticks;
                    row.period = ticks;
                    continue;
                }
                if (now < row.nextAt) {
                    continue;
                }
                long missing = row.roundedMissing(row.amount - row.have);
                if (missing <= 0L) {
                    continue;
                }
                String beforeState = row.state;
                boolean submitted = RequesterOrders.request(this, rowIndex, row, missing, quiet);
                if (submitted) {
                    row.state = "order";
                    int ticks = Math.max(1, row.intervalSeconds()) * 20;
                    row.period = ticks;
                    row.nextAt = now + ticks;
                    changed = true;
                } else if (!equalsState(beforeState, row.state)) {
                    changed = true;
                }
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                "Requester operation failed",
                ignored);
            // A broken row or inventory never stops the server tick.
        }
        rowTurn = (start + processed) % ROWS;
        if (moreRows) {
            nextCheck = now + 1L;
        }
        if (changed) {
            markSync();
        }
    }

    private static boolean equalsState(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    // ---------------------------------------------------------------------------------------------
    // NBT and client sync
    // ---------------------------------------------------------------------------------------------

    private void writeState(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        NBTTagList list = new NBTTagList();
        for (RequesterRow row : rows) {
            NBTTagCompound entry = new NBTTagCompound();
            String encoded = row.item == null ? "" : TerminalItemCodec.encodeKey(row.item);
            entry.setString("item", encoded == null ? "" : encoded);
            if (row.fluid != null && row.fluid.getFluid() != null) {
                entry.setString(
                    "fluidName",
                    row.fluid.getFluid()
                        .getName());
                if (row.fluid.getTag() != null) {
                    entry.setTag("fluidTag", row.fluid.getTag());
                }
            }
            entry.setLong("amount", row.amount);
            entry.setInteger("interval", row.interval);
            entry.setInteger("batch", row.batch);
            entry.setBoolean("on", row.enabled);
            entry.setString("state", row.state == null ? "off" : row.state);
            entry.setLong("have", row.have);
            entry.setLong("next", row.nextAt);
            entry.setInteger("period", row.period);
            entry.setString("gap", row.gap == null ? "" : row.gap);
            entry.setInteger("fails", row.fails);
            entry.setInteger("jobFails", row.jobFails);
            entry.setString("lastFail", row.lastFail == null ? "" : row.lastFail);
            entry.setLong("jobId", row.jobId);
            list.appendTag(entry);
        }
        tag.setTag("rows", list);
        if (quiet) {
            tag.setBoolean("quiet", true);
        }
        if (owner != null) {
            tag.setString("owner", owner.toString());
        }
    }

    private void readState(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        quiet = tag.getBoolean("quiet");
        owner = null;
        if (tag.hasKey("owner")) {
            try {
                String text = tag.getString("owner");
                if (text != null && !text.isEmpty()) {
                    owner = UUID.fromString(text);
                }
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                    "Requester operation failed",
                    ignored);
                owner = null;
            }
        }
        NBTTagList list = tag.getTagList("rows", 10);
        for (int i = 0; i < ROWS; i++) {
            RequesterRow row = rows[i];
            if (row == null) {
                rows[i] = row = new RequesterRow();
            }
            row.item = null;
            row.fluid = null;
            row.amount = RequesterRow.DEFAULT_AMOUNT;
            row.interval = RequesterRow.DEFAULT_INTERVAL;
            row.batch = 0;
            row.enabled = false;
            row.state = "off";
            row.have = 0L;
            row.nextAt = 0L;
            row.period = 0;
            row.gap = "";
            row.fails = 0;
            row.jobFails = 0;
            row.lastFail = "";
            row.resetOrderState();
            if (i >= list.tagCount()) {
                continue;
            }
            NBTTagCompound entry = list.getCompoundTagAt(i);
            String encoded = entry.getString("item");
            if (encoded != null && !encoded.isEmpty()) {
                try {
                    row.item = TerminalItemCodec.decodeKey(encoded);
                } catch (Throwable ignored) {
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                        "Requester operation failed",
                        ignored);
                    row.item = null;
                }
            }
            if (entry.hasKey("fluidName")) {
                String fname = entry.getString("fluidName");
                if (fname != null && !fname.isEmpty()) {
                    net.minecraftforge.fluids.Fluid f = net.minecraftforge.fluids.FluidRegistry.getFluid(fname);
                    if (f != null) {
                        net.minecraft.nbt.NBTTagCompound ftag = entry.hasKey("fluidTag")
                            ? entry.getCompoundTag("fluidTag")
                            : null;
                        row.fluid = io.github.miguelsilvaporto.sccport.craft.FluidKey.of(f, ftag);
                    }
                }
            }
            row.amount = Math.max(1L, Math.min(row.maxAmount(), entry.getLong("amount")));
            row.interval = Math.max(0, Math.min(INTERVALS.length - 1, entry.getInteger("interval")));
            row.batch = Math.max(0, Math.min(9999, entry.getInteger("batch")));
            row.enabled = !entry.hasKey("on") || entry.getBoolean("on");
            String state = entry.getString("state");
            row.state = state == null || state.isEmpty() ? "off" : state;
            row.have = Math.max(0L, entry.getLong("have"));
            row.nextAt = entry.getLong("next");
            row.period = Math.max(0, entry.getInteger("period"));
            row.gap = entry.getString("gap");
            row.fails = Math.max(0, entry.getInteger("fails"));
            row.jobFails = Math.max(0, entry.getInteger("jobFails"));
            row.lastFail = entry.getString("lastFail");
            row.jobId = Math.max(0L, entry.getLong("jobId"));
        }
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
