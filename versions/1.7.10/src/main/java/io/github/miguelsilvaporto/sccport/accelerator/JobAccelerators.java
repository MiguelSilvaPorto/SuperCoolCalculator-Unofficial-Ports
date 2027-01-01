/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Numbers and network rules of the Job Accelerator adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/JobAcceleratorBlockEntity.java, network/NetworkView.java
 * (MAX_ACCELERATORS, ACCELERATOR_PERCENT, accelerators(), jobSpeed(), jobSpeedPercent()),
 * network/CraftJob.java (branchLimit) and network/SccPower.java (raw cost 500).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.accelerator;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrderJob;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;
import io.github.miguelsilvaporto.sccport.processing.WorldOrderHost;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageWorld;

/**
 * One place for every rule of the Job Accelerator.
 *
 * <p>
 * Original rules (SCC 1.7.3): at most 8 accelerators count per cable network; each adds 25 %
 * job speed, so the multiplier is 1.0 to 3.0; the raw upkeep is 500 hundredths of FE per tick
 * (5 FE/t); every accelerator adds 2 independent steps of an order; the accelerator glows while
 * a job runs; with no network power it has no effect. The 1.7.10 port keeps all of these.
 */
public final class JobAccelerators {

    /** Original {@code NetworkView.MAX_ACCELERATORS}. */
    public static final int MAX_ACCELERATORS = 8;
    /** Original {@code NetworkView.ACCELERATOR_PERCENT}. */
    public static final int PERCENT_EACH = 25;
    /** Original {@code SccPower.rawCost(JobAcceleratorBlockEntity)} in hundredths of FE per tick. */
    public static final int RAW_COST_HUNDREDTHS = 500;
    /** 500 hundredths of FE/t is shown as 5 FE/t. */
    public static final int FE_PER_TICK = 5;
    /** Original {@code CraftJob.branchLimit}: every accelerator adds 2 independent steps. */
    public static final int STEPS_PER_ACCELERATOR = 2;
    /** Original branch limit cap. */
    public static final int MAX_PARALLEL_STEPS = 32;
    /** Original power group id of {@code SccPowerGrid}. */
    public static final String POWER_GROUP = "accelerators";

    private static final long ACTIVE_CACHE_TICKS = 5L;

    private static final class CountEntry {

        int count = -1;
        long revision = -1L;
    }

    private static final class ActiveEntry {

        long checkedAt = Long.MIN_VALUE;
        long revision = -1L;
        boolean active;
    }

    private static final Object LOCK = new Object();
    private static final Map<NetworkView, CountEntry> COUNTS = new WeakHashMap<NetworkView, CountEntry>();
    private static final Map<NetworkView, ActiveEntry> ACTIVE = new WeakHashMap<NetworkView, ActiveEntry>();
    private static long topologyRevision;

    private JobAccelerators() {}

    // ---------------------------------------------------------------------------------------------
    // Pure rules
    // ---------------------------------------------------------------------------------------------

    /** How many accelerators actually count for one network: at most 8, never negative. */
    public static int effectiveCount(int placed) {
        return Math.max(0, Math.min(MAX_ACCELERATORS, placed));
    }

    /** Original {@code jobSpeedPercent()}: 25 per counted accelerator, 0..200. */
    public static int speedPercent(int placed) {
        return effectiveCount(placed) * PERCENT_EACH;
    }

    /** Original {@code jobSpeed()}: 1.0 + 25 % per counted accelerator, 1.0..3.0. */
    public static double jobSpeed(int placed) {
        return 1.0D + speedPercent(placed) / 100.0D;
    }

    /**
     * Maximum number of independent steps of one order allowed to run at the same time.
     * Every Job Accelerator adds 2; the original branch limit caps this at 32 and treats a
     * configured 0 as "one step after another". Returns at least 1.
     */
    public static int parallelSteps(int configuredParallelSteps, int placed) {
        int configured = Math.max(0, Math.min(MAX_PARALLEL_STEPS, configuredParallelSteps));
        if (configured <= 0) {
            return 1;
        }
        int limit = configured + STEPS_PER_ACCELERATOR * effectiveCount(placed);
        return Math.min(MAX_PARALLEL_STEPS, Math.max(1, limit));
    }

    /**
     * Processing Calculator delay between two insert/collect turns in ticks:
     * {@code max(1, round(ticksPerOperation / 10.0 / jobSpeed))}, exactly the original
     * ProcessingCalculatorBlockEntity rule. Bad input falls back to speed 1.0 and 1 tick.
     */
    public static int processingCooldown(int ticksPerOperation, double jobSpeed) {
        double speed = jobSpeed > 0.0D && !Double.isNaN(jobSpeed) && !Double.isInfinite(jobSpeed) ? jobSpeed : 1.0D;
        return Math.max(1, (int) Math.round(ticksPerOperation / 10.0D / speed));
    }

    // ---------------------------------------------------------------------------------------------
    // Live network
    // ---------------------------------------------------------------------------------------------

    /** Drops every cached count and running state; used on server start/stop and by tests. */
    public static void clearCaches() {
        synchronized (LOCK) {
            COUNTS.clear();
            ACTIVE.clear();
            topologyRevision++;
        }
    }

    /** Called when an accelerator block or its tile changes so cached counts are recomputed. */
    public static void topologyChanged() {
        synchronized (LOCK) {
            topologyRevision++;
        }
    }

    /** Raw number of loaded Job Accelerators on a scanned network, capped at 8. */
    public static int count(NetworkView view) {
        if (view == null) {
            return 0;
        }
        synchronized (LOCK) {
            CountEntry entry = COUNTS.get(view);
            if (entry != null && entry.revision == topologyRevision && entry.count >= 0) {
                return entry.count;
            }
        }
        int counted = countNow(view);
        synchronized (LOCK) {
            CountEntry entry = COUNTS.get(view);
            if (entry == null) {
                entry = new CountEntry();
                COUNTS.put(view, entry);
            }
            entry.count = counted;
            entry.revision = topologyRevision;
            return counted;
        }
    }

    private static int countNow(NetworkView view) {
        int count = 0;
        for (NetworkView.Site site : view.sites()) {
            if (count >= MAX_ACCELERATORS) {
                break;
            }
            TileEntity tile = tileAt(view, site);
            if (tile instanceof TileEntityJobAccelerator) {
                count++;
            }
        }
        return count;
    }

    /**
     * Accelerators that have an effect right now: the raw count (capped at 8) when the network
     * is online, otherwise 0. Missing energy therefore never speeds anything up and never errors.
     */
    public static int activeCount(NetworkView view) {
        int count = count(view);
        if (count <= 0) {
            return 0;
        }
        return !view.isShed(POWER_GROUP) && isNetworkOnline(view) ? count : 0;
    }

    /** Original {@code NetworkView.jobSpeed()}: 1.0 when there is no effect. */
    public static double jobSpeed(NetworkView view) {
        return jobSpeed(activeCount(view));
    }

    /**
     * Same power rule as the crafters: power off means online; otherwise any online controller
     * counts, and a network with no controller is offline unless the server allows that.
     */
    public static boolean isNetworkOnline(NetworkView view) {
        if (view == null) {
            return false;
        }
        ControllerConfig config = ControllerConfig.get();
        if (!config.power()) {
            return true;
        }
        boolean sawController = false;
        for (NetworkView.Site site : view.sites()) {
            TileEntity tile = tileAt(view, site);
            if (!(tile instanceof TileEntityCalculatorController)) {
                continue;
            }
            sawController = true;
            try {
                if (((TileEntityCalculatorController) tile).isOnline()) {
                    return true;
                }
            } catch (Throwable ignored) {
                // A broken foreign state counts as offline, never as an error of this block.
            }
        }
        return !sawController && !config.requireController();
    }

    /**
     * True while a job runs on this network: a Calculation Crafter job or a persistent
     * Processing Order whose anchor or calculator belongs to this network. Never loads chunks.
     */
    public static boolean anyJobRunning(World anchorWorld, NetworkView view) {
        if (view == null) {
            return false;
        }
        long tick = view.world() == null ? -1L
            : view.world()
                .worldTick();
        long now = tick < 0L ? -1L : tick;
        synchronized (LOCK) {
            if (now >= 0L) {
                ActiveEntry cached = ACTIVE.get(view);
                if (cached != null && cached.revision == topologyRevision
                    && cached.checkedAt != Long.MIN_VALUE
                    && now >= cached.checkedAt
                    && now - cached.checkedAt < ACTIVE_CACHE_TICKS) {
                    return cached.active;
                }
            }
        }
        boolean running = anyJobRunningNow(anchorWorld, view);
        if (now >= 0L) {
            synchronized (LOCK) {
                ActiveEntry entry = ACTIVE.get(view);
                if (entry == null) {
                    entry = new ActiveEntry();
                    ACTIVE.put(view, entry);
                }
                entry.checkedAt = now;
                entry.revision = topologyRevision;
                entry.active = running;
            }
        }
        return running;
    }

    private static boolean anyJobRunningNow(World anchorWorld, NetworkView view) {
        for (NetworkView.Site site : view.sites()) {
            TileEntity tile = tileAt(view, site);
            if (tile instanceof TileEntityCalculationCrafter) {
                try {
                    if (((TileEntityCalculationCrafter) tile).isBusy()) {
                        return true;
                    }
                } catch (Throwable ignored) {
                    // A foreign failure must not stop the accelerator tick.
                }
            }
        }
        String key = networkKey(view);
        Set<World> worlds = Collections.newSetFromMap(new IdentityHashMap<World, Boolean>());
        if (anchorWorld != null) {
            worlds.add(anchorWorld);
        }
        for (NetworkView.Site site : view.sites()) {
            if (site.worldKey() instanceof World) {
                worlds.add((World) site.worldKey());
            }
        }
        for (World world : worlds) {
            if (world == null) {
                continue;
            }
            try {
                for (ProcessingOrderJob job : ProcessingOrders.jobs(world)) {
                    if (job == null || job.isFinished()) {
                        continue;
                    }
                    if (!key.isEmpty() && key.equals(job.networkKey())) {
                        return true;
                    }
                    if (view.hasSite(world, job.anchorX(), job.anchorY(), job.anchorZ())) {
                        return true;
                    }
                    for (NetworkView.Site site : view.sites()) {
                        if (job.touchesCalculator(site.x(), site.y(), site.z())) {
                            return true;
                        }
                    }
                }
            } catch (Throwable ignored) {
                // An unreadable order list is not a reason to stop the block.
            }
        }
        return false;
    }

    private static String networkKey(NetworkView view) {
        try {
            String key = WorldOrderHost.networkKeyOf(view);
            return key == null ? "" : key;
        } catch (Throwable ignored) {
            // A fake world without a WorldProvider; use the same shape with dimension 0.
            NetworkView.Site first = null;
            for (NetworkView.Site site : view.sites()) {
                if (first == null || site.x() < first.x()
                    || site.x() == first.x()
                        && (site.y() < first.y() || site.y() == first.y() && site.z() < first.z())) {
                    first = site;
                }
            }
            return first == null ? "" : "0:" + first.x() + "," + first.y() + "," + first.z();
        }
    }

    private static TileEntity tileAt(NetworkView view, NetworkView.Site site) {
        if (view == null || site == null) {
            return null;
        }
        Object key = site.worldKey();
        try {
            if (key instanceof World) {
                World world = (World) key;
                if (world == null || !world.blockExists(site.x(), site.y(), site.z())) {
                    return null;
                }
                return world.getTileEntity(site.x(), site.y(), site.z());
            }
            StorageWorld anchor = view.world();
            if (anchor != null) {
                if (Objects.equals(key, anchor.worldKey())) {
                    if (!anchor.isLoaded(site.x(), site.y(), site.z())) {
                        return null;
                    }
                    return anchor.getTileEntity(site.x(), site.y(), site.z());
                }
                if (key instanceof StorageWorld) {
                    StorageWorld other = (StorageWorld) key;
                    if (other.isLoaded(site.x(), site.y(), site.z())) {
                        return other.getTileEntity(site.x(), site.y(), site.z());
                    }
                }
            }
        } catch (Throwable ignored) {
            // Never load a chunk or turn a broken tile into an error.
        }
        return null;
    }
}
