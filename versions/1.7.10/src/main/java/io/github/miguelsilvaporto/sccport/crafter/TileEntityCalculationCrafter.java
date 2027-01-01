/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Calculation Crafter tile entity adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/CalculationCrafterBlockEntity.java: job list, pace, capacity/speed, Singularity
 * instant crafts, orphan cleanup, NBT and sync. In this port a job carries the order plan's
 * net deltas and applies them atomically at the end, so items never rest half-used inside the
 * block and survive block breaks, chunk unloads and restarts exactly once.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.crafter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.accelerator.JobAccelerators;
import io.github.miguelsilvaporto.sccport.craft.ExecutionResult;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.jobs.CraftCredit;
import io.github.miguelsilvaporto.sccport.jobs.JobCatalog;
import io.github.miguelsilvaporto.sccport.jobs.JobDetails;
import io.github.miguelsilvaporto.sccport.jobs.JobNotices;
import io.github.miguelsilvaporto.sccport.jobs.JobView;
import io.github.miguelsilvaporto.sccport.order.NetworkFluidStore;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

public class TileEntityCalculationCrafter extends TileEntity {

    /** Original {@code SccServerConfig.instantCrafts} default (the port has no server setting for it). */
    public static final int INSTANT_CRAFTS = 256;

    private static final AtomicLong NEXT_OWNER = new AtomicLong();

    private SccTier tierHint;
    protected final List<CrafterJob> jobs = new ArrayList<CrafterJob>();
    private long completed;
    private transient double pace;

    /** An order with machine steps that lets this crafter do its crafting-table steps. */
    private static final class Guest {

        long wanted;
        long made;
        int idle;
    }

    /** A guest that has not asked for this many ticks is gone. */
    /** An order of a busy server asks less often; forgotten before its craft is done it would begin anew for ever. */
    private static final int GUEST_TICKS = 5 + io.github.miguelsilvaporto.sccport.load.WorkLoad.MAX_FACTOR;
    private final transient java.util.Map<Long, Guest> guests = new java.util.LinkedHashMap<Long, Guest>();
    /** Shortest time between two messages about the progress. */
    static final int SYNC_TICKS = 10;

    private transient long nextSync;
    private transient long horizonTick = -1L;
    private transient int horizonUsed;
    private transient boolean active;
    private transient long lastSignature = Long.MIN_VALUE;
    private transient long syncedCompleted;
    private final List<CrafterJobView> clientViews = new ArrayList<CrafterJobView>();
    private final List<CrafterJobView> clientViewsView = Collections.unmodifiableList(clientViews);

    public TileEntityCalculationCrafter() {}

    public TileEntityCalculationCrafter(SccTier tier) {
        this.tierHint = tier;
    }

    public SccTier tier() {
        Block block = blockAt();
        if (block instanceof BlockCalculationCrafter) {
            return ((BlockCalculationCrafter) block).tier();
        }
        if (block instanceof BlockGreatCrafter) {
            return ((BlockGreatCrafter) block).tier();
        }
        return tierHint != null ? tierHint : SccTier.BASIC;
    }

    /** Never loads a chunk: asks the world for the block only when its chunk is already loaded. */
    protected Block blockAt() {
        if (blockType != null) {
            return blockType;
        }
        if (worldObj == null) {
            return null;
        }
        if (!worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return null;
        }
        return worldObj.getBlock(xCoord, yCoord, zCoord);
    }

    public int capacity() {
        return Math.max(1, tier().parallelJobs());
    }

    public int speed() {
        return Math.max(1, tier().ticksPerOperation());
    }

    // ---------------------------------------------------------------------------------------------
    // Job queries (same names as the original where it had them)
    // ---------------------------------------------------------------------------------------------

    public List<CrafterJobView> jobInfos() {
        return views();
    }

    public List<CrafterJobView> views() {
        if (worldObj != null && worldObj.isRemote) {
            return Collections.unmodifiableList(new ArrayList<CrafterJobView>(clientViews));
        }
        List<CrafterJobView> result = new ArrayList<CrafterJobView>(jobs.size());
        for (CrafterJob job : jobs) {
            result.add(job.view());
        }
        return Collections.unmodifiableList(result);
    }

    /** Read-only job list for the renderer: no copy or per-frame allocation on the client. */
    public List<CrafterJobView> jobViews() {
        if (worldObj != null && worldObj.isRemote) {
            return clientViewsView;
        }
        return views();
    }

    public List<CrafterJob> rawJobs() {
        return Collections.unmodifiableList(jobs);
    }

    public CrafterJob findJob(long owner) {
        for (CrafterJob job : jobs) {
            if (job.owner() == owner) {
                return job;
            }
        }
        return null;
    }

    /** Pauses or resumes one job; paused jobs keep their slot and their progress. */
    public boolean pauseJob(long owner, boolean paused) {
        CrafterJob job = findJob(owner);
        if (job == null || !job.setPaused(paused)) {
            return false;
        }
        lastSignature = Long.MIN_VALUE;
        sync();
        return true;
    }

    /** Cancels one job by owner. Nothing was taken from storage, so nothing has to be returned. */
    public boolean cancelJob(long owner) {
        CrafterJob job = findJob(owner);
        if (job == null) {
            return false;
        }
        NetworkView view = networkQuietly();
        jobs.remove(job);
        afterJobsChanged();
        sync();
        noteEnded(job, false, true, "cancelled", "cancelled", view);
        return true;
    }

    private NetworkView networkQuietly() {
        if (worldObj == null || worldObj.isRemote) {
            return null;
        }
        try {
            return network();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private void noteEnded(CrafterJob job, boolean ok, boolean cancelled, String reason, String chatReason,
        NetworkView view) {
        if (worldObj == null || worldObj.isRemote || job == null) {
            return;
        }
        JobView snapshot = null;
        String detail = "";
        try {
            snapshot = JobCatalog.crafterView(worldObj, view, this, job);
            if (snapshot != null) {
                snapshot.state = ok ? "done" : (cancelled ? "cancelled" : "failed");
                snapshot.finishedAtMillis = System.currentTimeMillis();
                detail = JobDetails.detailText(snapshot);
            }
        } catch (RuntimeException ignored) {
            // A notification must never break the crafter tick.
        }
        JobNotices.finished(worldObj, snapshot, ok, cancelled, job.quiet(), reason, chatReason, detail);
    }

    public boolean isBusy() {
        return !jobs.isEmpty();
    }

    public int busySlots() {
        return jobs.size();
    }

    public int freeSlots() {
        return Math.max(0, capacity() - jobs.size());
    }

    public boolean hasFreeSlot() {
        return jobs.size() < capacity();
    }

    public long remaining() {
        long sum = 0L;
        for (CrafterJob job : jobs) {
            sum += Math.max(0L, job.remaining());
        }
        return sum;
    }

    public long completed() {
        return completed;
    }

    public String status() {
        if (jobs.isEmpty()) {
            return "";
        }
        CrafterJob first = jobs.get(0);
        return first.status();
    }

    public io.github.miguelsilvaporto.sccport.storage.ItemKey resultItem() {
        return jobs.isEmpty() ? null
            : jobs.get(0)
                .resultKey();
    }

    public boolean releaseJob(long owner) {
        for (int i = 0; i < jobs.size(); i++) {
            if (jobs.get(i)
                .owner() == owner) {
                jobs.remove(i);
                afterJobsChanged();
                sync();
                return true;
            }
        }
        return false;
    }

    public int cancelJobs() {
        int size = jobs.size();
        if (size == 0) {
            return 0;
        }
        jobs.clear();
        afterJobsChanged();
        sync();
        return size;
    }

    /** Removes jobs whose owner is not in {@code liveOwners} (owner 0 is kept). */
    public int releaseOrphans(java.util.Set<Long> liveOwners) {
        int before = jobs.size();
        for (int i = jobs.size() - 1; i >= 0; i--) {
            long owner = jobs.get(i)
                .owner();
            if (owner != 0L && (liveOwners == null || !liveOwners.contains(Long.valueOf(owner)))) {
                jobs.remove(i);
            }
        }
        int removed = before - jobs.size();
        if (removed > 0) {
            afterJobsChanged();
            sync();
        }
        return removed;
    }

    private void afterJobsChanged() {
        if (jobs.isEmpty()) {
            pace = 0.0D;
            setActive(false);
        }
        lastSignature = Long.MIN_VALUE;
    }

    // ---------------------------------------------------------------------------------------------
    // Starting jobs
    // ---------------------------------------------------------------------------------------------

    /** Singularity Event Horizon allowance for one tick: up to {@link #INSTANT_CRAFTS} crafts. */
    public static long horizonCrafts(long remaining, int usedThisTick) {
        return Math.max(0L, Math.min(Math.max(0L, remaining), (long) INSTANT_CRAFTS - Math.max(0, usedThisTick)));
    }

    public static long nextOwner() {
        return NEXT_OWNER.incrementAndGet();
    }

    public boolean startPlanJob(io.github.miguelsilvaporto.sccport.craft.CraftPlan plan, String playerName) {
        return startPlanJob(plan, playerName, nextOwner());
    }

    public boolean startPlanJob(io.github.miguelsilvaporto.sccport.craft.CraftPlan plan, String playerName,
        long owner) {
        return startPlanJob(plan, playerName, owner, "order", "", false, 0L, "");
    }

    public boolean startPlanJob(io.github.miguelsilvaporto.sccport.craft.CraftPlan plan, String playerName, long owner,
        String origin, String rule, boolean quiet, long born, String playerId) {
        if (plan == null || !plan.isPossible() || plan.getTargetKey() == null) {
            return false;
        }
        if (capacity() <= 0 || !hasFreeSlot()) {
            return false;
        }
        for (CrafterJob existing : jobs) {
            if (existing.owner() == owner) {
                return false;
            }
        }
        CrafterJob job;
        try {
            job = new CrafterJob(owner, playerName, plan);
        } catch (IllegalArgumentException e) {
            return false;
        }
        if (jobs.isEmpty()) {
            pace = 1.0D;
        }
        job.setBorn(born > 0L ? born : (worldObj == null ? 0L : worldObj.getTotalWorldTime()));
        job.setOrigin(origin);
        job.setRule(rule);
        job.setQuiet(quiet);
        job.setPlayerId(playerId);
        jobs.add(job);
        horizon(job);
        sync();
        return true;
    }

    /** Removes every job without creating endings; the block was broken and the queue takes them again. */
    public List<CrafterJob> drainJobsForRequeue() {
        if (jobs.isEmpty()) {
            return Collections.emptyList();
        }
        List<CrafterJob> taken = new ArrayList<CrafterJob>(jobs);
        jobs.clear();
        afterJobsChanged();
        sync();
        return taken;
    }

    /** Singularity Event Horizon: the first 256 crafts per game tick finish immediately. */
    private void horizon(CrafterJob job) {
        if (worldObj == null || worldObj.isRemote || tier() != SccTier.SINGULARITY) {
            return;
        }
        if (!jobs.contains(job) || job.remaining() <= 0L) {
            return;
        }
        NetworkView view = network();
        if (view == null || !CrafterPower.powered(worldObj, view)) {
            return;
        }
        long now = worldObj.getTotalWorldTime();
        if (now != horizonTick) {
            horizonTick = now;
            horizonUsed = 0;
        }
        long step = horizonCrafts(job.remaining(), horizonUsed);
        if (step <= 0L) {
            return;
        }
        job.advance(step);
        horizonUsed += (int) step;
        if (job.remaining() <= 0L) {
            tryFinish(job, view, new NetworkFluidStore(new NetworkFluids(view)));
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Crafting-table steps of machine orders
    // ---------------------------------------------------------------------------------------------

    /**
     * An order asks in every tick for the crafts it could do now.
     *
     * @return the crafts finished for it since it asked last, never more than it wants now
     */
    public long craftFor(long order, long wanted) {
        Long key = Long.valueOf(order);
        if (wanted <= 0L) {
            guests.remove(key);
            return 0L;
        }
        Guest guest = guests.get(key);
        if (guest == null) {
            guest = new Guest();
            guests.put(key, guest);
        }
        long made = Math.min(guest.made, wanted);
        guest.made = 0L;
        guest.idle = 0;
        guest.wanted = wanted - made;
        return made;
    }

    /** The other crafters of the network, asked anew in every tick, so one placed later helps at once. */
    private List<TileEntityCalculationCrafter> others = Collections.emptyList();

    void workWith(List<TileEntityCalculationCrafter> crafters) {
        others = crafters == null ? Collections.<TileEntityCalculationCrafter>emptyList() : crafters;
    }

    /** Crafts of the step at hand made by the other crafters since the last tick. */
    private boolean takeHelp() {
        boolean helped = false;
        for (CrafterJob job : jobs) {
            if (job.isPaused()) {
                continue;
            }
            for (TileEntityCalculationCrafter other : others) {
                if (other == this || other == null || other.capacity() <= 0) {
                    continue;
                }
                long open = Math.min(job.remaining(), job.stepCrafts(job.stepIndex()) - job.stepDone(job.stepIndex()));
                if (open <= 0L) {
                    break;
                }
                long made = other.craftFor(job.owner(), open);
                if (made > 0L) {
                    job.advance(made);
                    helped = true;
                }
            }
        }
        return helped;
    }

    private boolean guestsWait() {
        boolean wait = false;
        for (java.util.Iterator<Guest> all = guests.values()
            .iterator(); all.hasNext();) {
            Guest guest = all.next();
            if (++guest.idle > GUEST_TICKS) {
                all.remove();
            } else {
                wait |= guest.wanted > guest.made;
            }
        }
        return wait;
    }

    // ---------------------------------------------------------------------------------------------
    // Ticking
    // ---------------------------------------------------------------------------------------------

    public NetworkView network() {
        if (worldObj == null) {
            return null;
        }
        if (!worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return null;
        }
        try {
            return NetworkCache.view(worldObj, xCoord, yCoord, zCoord);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Override
    public boolean canUpdate() {
        return true;
    }

    @Override
    public boolean shouldRefresh(Block oldBlock, Block newBlock, int oldMeta, int newMeta, World world, int x, int y,
        int z) {
        return oldBlock != newBlock;
    }

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        if (jobs.isEmpty() && guests.isEmpty()) {
            if (active) {
                setActive(false);
            }
            return;
        }
        NetworkView view = network();
        if (view == null) {
            setActive(false);
            return;
        }
        boolean powered = CrafterPower.powered(worldObj, view);
        workWith(
            jobs.isEmpty() ? Collections.<TileEntityCalculationCrafter>emptyList()
                : CrafterNetwork.crafters(worldObj, view));
        tickJobs(view, new NetworkFluidStore(new NetworkFluids(view)), powered);
    }

    /**
     * Advances all jobs by one server tick against the given store; public so tests can run the
     * exact production logic without a running world. Returns true when job state changed.
     */
    public boolean tickJobs(ItemStore items, FluidStore fluids, boolean powered) {
        double jobSpeed = items instanceof NetworkView ? JobAccelerators.jobSpeed((NetworkView) items) : 1.0D;
        return tickJobs(items, fluids, powered, jobSpeed);
    }

    /**
     * Same tick with an explicit job speed multiplier (1.0 normal, up to 3.0 with 8 Job
     * Accelerators); public so tests can run the exact production pace rule without a world.
     */
    public boolean tickJobs(ItemStore items, FluidStore fluids, boolean powered, double jobSpeed) {
        double paceSpeed = jobSpeed > 0.0D && !Double.isNaN(jobSpeed) && !Double.isInfinite(jobSpeed) ? jobSpeed : 1.0D;
        boolean guestsWait = guestsWait();
        if (jobs.isEmpty() && !guestsWait) {
            pace = 0.0D;
            if (active) {
                setActive(false);
            }
            return false;
        }
        if (capacity() <= 0) {
            setActive(false);
            syncIfChanged();
            return false;
        }
        if (!powered) {
            setActive(false);
            syncIfChanged();
            return false;
        }
        if (items instanceof NetworkView) {
            ((NetworkView) items).keepFresh(this);
        }
        boolean anyUnpaused = guestsWait;
        for (CrafterJob job : jobs) {
            if (!job.isPaused()) {
                anyUnpaused = true;
                break;
            }
        }
        if (!anyUnpaused) {
            setActive(false);
            syncIfChanged();
            return false;
        }
        boolean changed = takeHelp();

        // Retry jobs that are waiting for storage room / missing ingredients.
        for (int i = jobs.size() - 1; i >= 0; i--) {
            CrafterJob job = jobs.get(i);
            if (job.isPaused() || job.remaining() > 0L) {
                continue;
            }
            if (job.retry() > 0) {
                job.countRetryDown();
                changed = true;
                continue;
            }
            if (tryFinish(job, items, fluids)) {
                changed = true;
            } else {
                changed = true;
            }
        }
        if (jobs.isEmpty() && !guestsWait) {
            afterJobsChanged();
            syncIfChanged();
            return true;
        }
        setActive(true);

        pace = Math.min(pace + paceSpeed / (double) speed(), 64.0D);
        int rounds = (int) (pace + 1.0E-9D); // ten times a tenth is a little less than one
        if (rounds > 0) {
            pace = Math.max(0.0D, pace - rounds);
            int budget = capacity() * rounds;
            int passes = budget;
            for (int pass = 0; pass < passes && budget > 0; pass++) {
                boolean crafted = false;
                for (int i = 0; i < jobs.size();) {
                    CrafterJob job = jobs.get(i);
                    if (job.isPaused() || job.remaining() <= 0L) {
                        i++;
                        continue;
                    }
                    job.advance(1L);
                    budget--;
                    crafted = true;
                    changed = true;
                    if (job.remaining() <= 0L) {
                        if (tryFinish(job, items, fluids)) {
                            continue;
                        }
                    }
                    i++;
                }
                for (Guest guest : guests.values()) {
                    if (budget > 0 && guest.wanted > guest.made) {
                        guest.made++;
                        budget--;
                        crafted = true;
                    }
                }
                if (!crafted) {
                    break;
                }
            }
        }
        if (changed) {
            markDirty();
        }
        syncIfChanged();
        return changed;
    }

    private boolean tryFinish(CrafterJob job, ItemStore items, FluidStore fluids) {
        if (items == null) {
            job.setStatus("missing");
            job.setRetry(CrafterJob.RETRY_TICKS);
            return false;
        }
        String beforeStatus = job.status();
        ExecutionResult result = job.execute(items, fluids);
        if (result.isSuccess()) {
            NetworkView view = items instanceof NetworkView ? (NetworkView) items : null;
            jobs.remove(job);
            completed++;
            if (jobs.isEmpty() && guests.isEmpty()) {
                pace = 0.0D;
            }
            noteEnded(job, true, false, "done", "done", view);
            EntityPlayer player = CraftCredit.playerNamed(job.playerName());
            for (int i = 0; player != null && i < job.stepCount(); i++) {
                CraftCredit.made(player, job.stepType(i), job.stepOutput(i), job.stepCrafts(i), job.stepOutputCount(i));
            }
            return true;
        }
        if ("failed".equals(job.status()) && !"failed".equals(beforeStatus)) {
            NetworkView view = items instanceof NetworkView ? (NetworkView) items : null;
            noteEnded(job, false, false, "failed", "scc.msg.job.reason.failed", view);
        }
        if (result.getHomeless() != null && !result.getHomeless()
            .isEmpty()) {
            CrafterDrops.dropAt(worldObj, xCoord, yCoord, zCoord, result.getHomeless());
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------
    // Active metadata
    // ---------------------------------------------------------------------------------------------

    protected void setActive(boolean value) {
        if (active == value) {
            return;
        }
        active = value;
        if (worldObj == null || worldObj.isRemote || !worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return;
        }
        Block block = worldObj.getBlock(xCoord, yCoord, zCoord);
        if (!(block instanceof BlockCalculationCrafter) && !(block instanceof BlockGreatCrafter)) {
            return;
        }
        int meta = worldObj.getBlockMetadata(xCoord, yCoord, zCoord);
        int next = value ? meta | CrafterMeta.ACTIVE : meta & ~CrafterMeta.ACTIVE;
        if (next != meta) {
            worldObj.setBlockMetadataWithNotify(xCoord, yCoord, zCoord, next, 2);
        }
    }

    public boolean isActive() {
        return active;
    }

    // ---------------------------------------------------------------------------------------------
    // Sync
    // ---------------------------------------------------------------------------------------------

    private long signature() {
        long hash = 17L;
        for (CrafterJob job : jobs) {
            hash = hash * 31L + job.remaining();
            hash = hash * 31L + job.done();
            hash = hash * 31L + job.stepIndex();
            hash = hash * 31L + job.status()
                .hashCode();
            hash = hash * 31L + job.owner();
            hash = hash * 31L + (job.isPaused() ? 1L : 0L);
        }
        return hash;
    }

    private void syncIfChanged() {
        long now = signature();
        if (now == lastSignature) {
            return;
        }
        // The progress of a fast crafter changes in every tick; the players see it twice a second.
        // A job that finished must be shown at once, even while another job goes on.
        long time = clock();
        boolean finished = completed != syncedCompleted;
        if (time >= 0L && !finished && !jobs.isEmpty() && time < nextSync && nextSync - time <= SYNC_TICKS) {
            markDirty();
            return;
        }
        nextSync = time + SYNC_TICKS;
        lastSignature = now;
        syncedCompleted = completed;
        sync();
    }

    /** World time, or -1 without a world. */
    long clock() {
        return worldObj == null ? -1L : worldObj.getTotalWorldTime();
    }

    protected void sync() {
        markDirty();
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeSync(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
        if (pkt != null) {
            readSync(pkt.func_148857_g());
            if (worldObj != null && worldObj.isRemote) {
                worldObj.markBlockRangeForRenderUpdate(
                    xCoord - 1,
                    yCoord - 1,
                    zCoord - 1,
                    xCoord + 1,
                    yCoord + 1,
                    zCoord + 1);
            }
        }
    }

    public void writeSync(NBTTagCompound tag) {
        tag.setString("Tier", tier().id());
        tag.setLong("Completed", completed);
        NBTTagList list = new NBTTagList();
        for (CrafterJob job : jobs) {
            NBTTagCompound row = new NBTTagCompound();
            NBTTagCompound stack = new NBTTagCompound();
            job.resultKey()
                .toStack(1)
                .writeToNBT(stack);
            row.setTag("Result", stack);
            row.setInteger("Amount", job.amount());
            row.setLong("Remaining", job.remaining());
            row.setLong("Total", job.total());
            row.setLong("Done", job.done());
            row.setInteger("Step", job.stepIndex());
            row.setInteger("Steps", job.stepCount());
            row.setString("Status", job.status());
            row.setLong("Owner", job.owner());
            list.appendTag(row);
        }
        tag.setTag("Views", list);
    }

    public void readSync(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        SccTier synced = SccTier.byId(tag.getString("Tier"));
        if (synced != null) {
            tierHint = synced;
        }
        completed = tag.getLong("Completed");
        clientViews.clear();
        NBTTagList list = tag.getTagList("Views", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound row = list.getCompoundTagAt(i);
            ItemStack result = row.hasKey("Result", 10) ? ItemStack.loadItemStackFromNBT(row.getCompoundTag("Result"))
                : null;
            clientViews.add(
                new CrafterJobView(
                    result,
                    row.getInteger("Amount"),
                    row.getLong("Remaining"),
                    row.getLong("Total"),
                    row.getLong("Done"),
                    row.getInteger("Step"),
                    row.getInteger("Steps"),
                    row.getString("Status"),
                    row.getLong("Owner")));
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Save/load
    // ---------------------------------------------------------------------------------------------

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setString("Tier", tier().id());
        tag.setLong("Completed", completed);
        NBTTagList list = new NBTTagList();
        for (CrafterJob job : jobs) {
            NBTTagCompound row = new NBTTagCompound();
            job.writeToNBT(row);
            list.appendTag(row);
        }
        tag.setTag("Jobs", list);
    }

    private void readTier(NBTTagCompound tag) {
        if (tierHint != null) {
            return;
        }
        SccTier saved = SccTier.byId(tag.getString("Tier"));
        if (saved != null) {
            tierHint = saved;
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        if (tag == null) {
            return;
        }
        // The tier must be known before any content is read or validated.
        readTier(tag);
        completed = tag.getLong("Completed");
        jobs.clear();
        clientViews.clear();
        NBTTagList list = tag.getTagList("Jobs", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            CrafterJob job = CrafterJob.readFromNBT(list.getCompoundTagAt(i));
            if (job != null) {
                jobs.add(job);
            }
        }
        budgetedJobsChanged();
    }

    private void budgetedJobsChanged() {
        if (jobs.isEmpty()) {
            pace = 0.0D;
            active = false;
        }
        lastSignature = Long.MIN_VALUE;
    }
}
