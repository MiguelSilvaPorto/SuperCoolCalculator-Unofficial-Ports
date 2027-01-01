/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Per-world manager of asynchronous processing order jobs. Jobs are stored in WorldSavedData
 * (surviving save/load) and ticked once per server tick without blocking.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.storage.MapStorage;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.ControllerRules;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.OrderTimeouts;
import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;
import io.github.miguelsilvaporto.sccport.diagnostics.SccStory;
import io.github.miguelsilvaporto.sccport.jobs.JobIds;
import io.github.miguelsilvaporto.sccport.load.WorkLoad;
import io.github.miguelsilvaporto.sccport.logic.LogicJobLog;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Server manager of processing order jobs (waiting for machines, progress, save/load). */
public final class ProcessingOrders {

    private static final String DATA_NAME = "scc_processing_orders";
    /** Original {@code TerminalBlockEntity.admits()}: main jobs that may run at once. */
    public static final int ADMISSION_LIMIT = 12;
    private static final Map<World, Integer> MODIFY_COUNTERS = new WeakHashMap<World, Integer>();
    private static final Map<World, OrderTurns> TURNS = new WeakHashMap<World, OrderTurns>();
    private static final Set<Long> BROKEN = new HashSet<Long>();
    private static volatile boolean gateChecked;
    private static volatile boolean hasWork = true;

    private ProcessingOrders() {}

    /** WorldSavedData holding the job NBT so the jobs survive reload. */
    public static final class SavedData extends WorldSavedData {

        public final ProcessingOrderStore store = new ProcessingOrderStore();

        public SavedData() {
            super(DATA_NAME);
        }

        public SavedData(String name) {
            super(name);
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            store.readFromNBT(tag);
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            NBTTagCompound written = store.writeToNBT();
            for (Object key : written.func_150296_c()) {
                String name = String.valueOf(key);
                tag.setTag(name, written.getTag(name));
            }
        }
    }

    private static SavedData data(World world) {
        if (world == null) {
            return null;
        }
        // not mapStorage: that one is shared by all dimensions, each of them would work on the same order
        MapStorage storage = world.perWorldStorage;
        if (storage == null) {
            return null;
        }
        SavedData data = (SavedData) storage.loadData(SavedData.class, DATA_NAME);
        if (data == null) {
            data = new SavedData(DATA_NAME);
            storage.setData(DATA_NAME, data);
            data.markDirty();
        }
        return data;
    }

    public static long allocateId() {
        return JobIds.next();
    }

    /**
     * Starts a persistent order job for a plan that has machine steps. Extracts the plan's
     * initial items atomically; returns null when that fails (nothing is taken then).
     */
    public static ProcessingOrderJob start(World world, int anchorX, int anchorY, int anchorZ, EntityPlayerMP player,
        CraftPlan plan) {
        return start(
            world,
            anchorX,
            anchorY,
            anchorZ,
            player,
            plan,
            patienceFor(world, anchorX, anchorY, anchorZ),
            "order");
    }

    public static ProcessingOrderJob start(World world, int anchorX, int anchorY, int anchorZ, EntityPlayerMP player,
        CraftPlan plan, int patienceTicks) {
        return start(world, anchorX, anchorY, anchorZ, player, plan, patienceTicks, "order");
    }

    public static ProcessingOrderJob start(World world, int anchorX, int anchorY, int anchorZ, EntityPlayerMP player,
        CraftPlan plan, String origin) {
        return start(
            world,
            anchorX,
            anchorY,
            anchorZ,
            player,
            plan,
            patienceFor(world, anchorX, anchorY, anchorZ),
            origin);
    }

    /** Starts a persistent job and records which order source owns it. */
    public static ProcessingOrderJob start(World world, int anchorX, int anchorY, int anchorZ, EntityPlayerMP player,
        CraftPlan plan, int patienceTicks, String origin) {
        return startInternal(
            world,
            anchorX,
            anchorY,
            anchorZ,
            player == null ? "" : player.getCommandSenderName(),
            plan,
            patienceTicks,
            origin,
            0L,
            "");
    }

    /** Starts a job with the exact id and rule given by the queue. */
    public static ProcessingOrderJob startWithId(World world, int anchorX, int anchorY, int anchorZ, String playerName,
        CraftPlan plan, String origin, long id, String rule) {
        return startInternal(
            world,
            anchorX,
            anchorY,
            anchorZ,
            playerName,
            plan,
            patienceFor(world, anchorX, anchorY, anchorZ),
            origin,
            id,
            rule);
    }

    public static ProcessingOrderJob startWithId(World world, int anchorX, int anchorY, int anchorZ, String playerName,
        CraftPlan plan, int patienceTicks, String origin, long id, String rule) {
        return startInternal(world, anchorX, anchorY, anchorZ, playerName, plan, patienceTicks, origin, id, rule);
    }

    private static ProcessingOrderJob startInternal(World world, int anchorX, int anchorY, int anchorZ,
        String playerName, CraftPlan plan, int patienceTicks, String origin, long id, String rule) {
        if (world == null || world.isRemote || plan == null || !plan.isPossible()) {
            return null;
        }
        SavedData data = data(world);
        if (data == null) {
            return null;
        }
        ProcessingOrderJob job = ProcessingOrderJob.create(
            id > 0L ? id : allocateId(),
            anchorX,
            anchorY,
            anchorZ,
            playerName == null ? "" : playerName,
            plan,
            patienceTicks);
        if (job == null) {
            return null;
        }
        ProcessingOrderHost host = new WorldOrderHost(world, anchorX, anchorY, anchorZ);
        if (!job.begin(host)) {
            return null;
        }
        job.setOrigin(origin);
        job.setRule(rule);
        job.setBorn(world.getTotalWorldTime());
        if (activeCount(data.store.jobs()) >= ADMISSION_LIMIT) {
            job.setQueued(true);
        }
        data.store.add(job);
        data.markDirty();
        hasWork = true;
        gateChecked = false;
        SccStory.record(job.networkKey(), SccStory.Kind.ORDER_PLACED, job.id(), job.amount());
        return job;
    }

    /** Running, admitted jobs that occupy one of the order slots. */
    public static int activeCount(List<ProcessingOrderJob> jobs) {
        int active = 0;
        if (jobs == null) {
            return 0;
        }
        for (ProcessingOrderJob job : jobs) {
            if (job != null && !job.isFinished() && !job.isQueued() && !job.isPaused()) {
                active++;
            }
        }
        return active;
    }

    private static void promoteQueued(List<ProcessingOrderJob> jobs) {
        if (jobs == null || jobs.isEmpty()) {
            return;
        }
        int active = activeCount(jobs);
        if (active >= ADMISSION_LIMIT) {
            return;
        }
        for (ProcessingOrderJob job : jobs) {
            if (active >= ADMISSION_LIMIT) {
                break;
            }
            if (job != null && job.isQueued() && !job.isPaused() && !job.isFinished()) {
                job.setQueued(false);
                active++;
            }
        }
    }

    /** Finds a job of this world by its id; loads saved data lazily like the other operations. */
    public static ProcessingOrderJob byId(World world, long id) {
        if (world == null || world.isRemote) {
            return null;
        }
        SavedData data = data(world);
        if (data == null) {
            return null;
        }
        for (ProcessingOrderJob job : data.store.jobs()) {
            if (job != null && job.id() == id) {
                return job;
            }
        }
        return null;
    }

    public static boolean pauseById(World world, long id, boolean paused) {
        ProcessingOrderJob job = byId(world, id);
        if (job == null || !job.setPaused(paused)) {
            return false;
        }
        SavedData data = data(world);
        if (data != null) {
            data.markDirty();
        }
        return true;
    }

    public static boolean cancelById(World world, long id) {
        ProcessingOrderJob job = byId(world, id);
        if (job == null) {
            return false;
        }
        boolean changed = job.cancel(new WorldOrderHost(world, job.anchorX(), job.anchorY(), job.anchorZ()));
        if (changed) {
            SavedData data = data(world);
            if (data != null) {
                data.markDirty();
            }
            hasWork = true;
            gateChecked = false;
        }
        return changed;
    }

    /** Moves a queued job up (-1) or down (+1) among the queued jobs. */
    public static boolean moveQueued(World world, long id, int delta) {
        if (world == null || world.isRemote || delta == 0) {
            return false;
        }
        SavedData data = data(world);
        if (data == null) {
            return false;
        }
        boolean moved = false;
        for (ProcessingOrderJob job : data.store.jobs()) {
            if (job != null && job.id() == id && job.isQueued()) {
                moved = data.store.move(job, delta);
                break;
            }
        }
        if (moved) {
            data.markDirty();
        }
        return moved;
    }

    private static int patienceFor(World world, int x, int y, int z) {
        try {
            NetworkView view = NetworkCache.view(world, x, y, z);
            int controllerSeconds = ControllerRules.orderTimeout(world, view);
            ControllerConfig config = ControllerConfig.get();
            return OrderTimeouts.ticks(controllerSeconds, 0, config.orderTimeout(), config.orderTimeoutMax());
        } catch (Throwable error) {
            SccLog.warning(
                SccLog.Part.ORDER,
                "ProcessingOrders.patienceFor",
                "Could not read the order timeout of the network; using the server default",
                error,
                SccLog.Context.at(world, x, y, z));
            return 0;
        }
    }

    /** Resets the idle gate when a server session starts so persisted jobs are loaded once. */
    public static void serverStarted() {
        gateChecked = false;
        hasWork = true;
        MachineRecipeCatalog.clear();
        OrderShare.clear();
    }

    public static void serverStopping() {
        TURNS.clear();
        BROKEN.clear();
        OutsideCrafters.clear();
        gateChecked = false;
        hasWork = false;
        MachineRecipeCatalog.clear();
        OrderShare.clear();
    }

    /** Ticks every job of a world without blocking; returns the number of active jobs. */
    public static int tickWorld(World world) {
        if (world == null || world.isRemote) {
            return 0;
        }
        SavedData data = data(world);
        if (data == null) {
            return 0;
        }
        List<ProcessingOrderJob> current = new ArrayList<ProcessingOrderJob>(data.store.jobs());
        if (current.isEmpty()) {
            return 0;
        }
        promoteQueued(current);
        boolean removed = false;
        long now = world.getTotalWorldTime();
        int dimension = world.provider == null ? 0 : world.provider.dimensionId;
        Map<NetworkView, List<ProcessingOrderHost.MachineSlot>> machines = new IdentityHashMap<NetworkView, List<ProcessingOrderHost.MachineSlot>>();
        OrderTurns turns = TURNS.get(world);
        if (turns == null) {
            turns = new OrderTurns();
            TURNS.put(world, turns);
        }
        for (ProcessingOrderJob job : turns.due(current, now)) {
            if (job == null || job.isQueued()) {
                continue;
            }
            long start = System.nanoTime();
            WorldOrderHost jobHost = new WorldOrderHost(world, job.anchorX(), job.anchorY(), job.anchorZ(), machines);
            try {
                job.tick(jobHost);
            } catch (RuntimeException e) {
                logBroken(job, e);
            } catch (LinkageError e) {
                logBroken(job, e);
            }
            long spent = System.nanoTime() - start;
            NetworkView network = jobHost.view();
            WorkLoad
                .spent(WorkLoad.Kind.ORDERS, network, dimension, job.anchorX(), job.anchorY(), job.anchorZ(), spent);
            turns.done(job, now, WorkLoad.pause(network, 1L), spent);
            if (job.isFinished()) {
                data.store.remove(job);
                removed = true;
                boolean ok = job.state() == ProcessingOrderJob.State.DONE;
                boolean cancelled = job.state() == ProcessingOrderJob.State.CANCELLED;
                SccStory.record(
                    job.networkKey(),
                    cancelled ? SccStory.Kind.ORDER_CANCELLED : SccStory.Kind.ORDER_FINISHED,
                    job.id(),
                    job.state());
                if (ok) {
                    MinecraftServer server = MinecraftServer.getServer();
                    net.minecraft.entity.player.EntityPlayerMP player = server == null
                        || server.getConfigurationManager() == null ? null
                            : server.getConfigurationManager()
                                .func_152612_a(job.playerName());
                    if (player != null) {
                        io.github.miguelsilvaporto.sccport.achievement.SccAchievements.orderFinished(
                            player,
                            job.steps()
                                .size());
                        io.github.miguelsilvaporto.sccport.cosmos.StarStats
                            .add(player, io.github.miguelsilvaporto.sccport.cosmos.StarStats.ORDERS, 1L);
                        io.github.miguelsilvaporto.sccport.cosmos.StarStats
                            .add(player, io.github.miguelsilvaporto.sccport.cosmos.StarStats.CRAFTED, job.amount());
                        for (ProcessingOrderJob.Step step : job.steps()) {
                            io.github.miguelsilvaporto.sccport.jobs.CraftCredit.made(
                                player,
                                step.machine ? step.machineType
                                    : io.github.miguelsilvaporto.sccport.jobs.CraftCredit.TABLE,
                                step.output,
                                step.times,
                                step.outputCount);
                        }
                    }
                }
                LogicJobLog.note(world, job.anchorX(), job.anchorY(), job.anchorZ(), job.target(), ok, cancelled);
                io.github.miguelsilvaporto.sccport.jobs.JobView view = null;
                String detail = "";
                try {
                    view = io.github.miguelsilvaporto.sccport.jobs.JobCatalog
                        .processingView(world, jobHost.view(), job);
                    if (view != null) {
                        detail = io.github.miguelsilvaporto.sccport.jobs.JobDetails.detailText(view);
                    }
                } catch (RuntimeException e) {
                    SccPort.LOG.warn("Could not build the finished job report", e);
                }
                String status = ok ? "done" : (cancelled ? "cancelled" : "failed");
                String chatReason = ok || cancelled ? status
                    : (job.message()
                        .isEmpty() ? "scc.msg.job.reason.failed" : job.message());
                io.github.miguelsilvaporto.sccport.jobs.JobNotices
                    .finished(world, view, ok, cancelled, job.quiet(), status, chatReason, detail);
            }
        }
        Integer ticks = MODIFY_COUNTERS.get(world);
        int count = ticks == null ? 0 : ticks.intValue();
        if (removed || !data.store.jobs()
            .isEmpty() || (++count % 20) == 0) {
            data.markDirty();
        }
        MODIFY_COUNTERS.put(world, Integer.valueOf(count));
        return data.store.jobs()
            .size();
    }

    /** One order that fails must not stop the others, and must not fill the log either. */
    private static void logBroken(ProcessingOrderJob job, Throwable error) {
        if (BROKEN.add(Long.valueOf(job.id()))) {
            SccStory.record(
                job.networkKey(),
                SccStory.Kind.ORDER_STUCK,
                job.id(),
                "tick failed",
                error.getClass()
                    .getSimpleName());
            SccLog.fault(
                SccLog.Part.PROCESSING,
                "ProcessingOrders.tickWorld",
                "Autocrafting order " + job.id() + " failed in this tick and is tried again",
                error,
                SccLog.Context.at(job.anchorX(), job.anchorY(), job.anchorZ())
                    .network(job.networkKey()));
        }
    }

    /**
     * Items of running jobs of one network that have not reached the network yet; used by the
     * order list to treat them as already on their way.
     */
    public static Map<ItemKey, Long> activeTargets(World world, String networkKey) {
        Map<ItemKey, Long> result = new java.util.LinkedHashMap<ItemKey, Long>();
        if (world == null || world.isRemote || networkKey == null || networkKey.isEmpty()) {
            return result;
        }
        SavedData data = data(world);
        if (data == null) {
            return result;
        }
        for (ProcessingOrderJob job : data.store.jobs()) {
            if (job == null || job.target() == null) {
                continue;
            }
            if (!networkKey.equals(job.networkKey())) {
                continue;
            }
            long remaining = Math.max(0L, job.amount() - job.delivered());
            if (remaining > 0L) {
                Long current = result.get(job.target());
                result.put(job.target(), Long.valueOf((current == null ? 0L : current.longValue()) + remaining));
            }
        }
        return result;
    }

    /** Called from the server tick event; no work when no jobs exist. */
    public static void tickServer() {
        if (gateChecked && !hasWork) {
            return;
        }
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || server.worldServers == null) {
            return;
        }
        boolean any = false;
        for (World world : server.worldServers) {
            try {
                any |= tickWorld(world) > 0;
            } catch (Throwable error) {
                // a bad job must never stop the server tick
                SccLog.fault(
                    SccLog.Part.PROCESSING,
                    "ProcessingOrders.tickServer",
                    "A processing order tick failed; the server tick goes on",
                    error);
            }
        }
        hasWork = any;
        gateChecked = true;
    }

    /** Cancels every job whose active calculator is at this position (or all jobs of the world if all). */
    public static boolean cancelAtCalculator(World world, int x, int y, int z) {
        if (world == null || world.isRemote) {
            return false;
        }
        SavedData data = data(world);
        if (data == null) {
            return false;
        }
        boolean changed = false;
        for (ProcessingOrderJob job : new ArrayList<ProcessingOrderJob>(data.store.jobs())) {
            if (job.touchesCalculator(x, y, z)) {
                ProcessingOrderHost host = new WorldOrderHost(world, job.anchorX(), job.anchorY(), job.anchorZ());
                if (job.cancel(host)) {
                    changed = true;
                }
            }
        }
        if (changed) {
            data.markDirty();
        }
        return changed;
    }

    /** Cancels all jobs of the world; jobs return their items on later ticks. */
    public static boolean cancelAll(World world) {
        if (world == null || world.isRemote) {
            return false;
        }
        SavedData data = data(world);
        if (data == null) {
            return false;
        }
        boolean changed = false;
        for (ProcessingOrderJob job : new ArrayList<ProcessingOrderJob>(data.store.jobs())) {
            ProcessingOrderHost host = new WorldOrderHost(world, job.anchorX(), job.anchorY(), job.anchorZ());
            if (job.cancel(host)) {
                changed = true;
            }
        }
        if (changed) {
            data.markDirty();
        }
        return changed;
    }

    /**
     * True when an order has its work in the machine at this place, also when it has not been there again
     * since the restart. Loads no chunk: a calculator that is not loaded counts as still facing the machine.
     */
    public static boolean holdsMachine(World world, int x, int y, int z) {
        for (ProcessingOrderJob job : jobs(world)) {
            List<ProcessingOrderJob.MachineUseView> uses = job.machineUses();
            if (uses != null) {
                for (ProcessingOrderJob.MachineUseView use : uses) {
                    if (use != null && facesMachine(world, calculatorOf(use.machineId), x, y, z)) {
                        return true;
                    }
                }
            }
            if (facesMachine(
                world,
                calculatorOf(
                    job.engine()
                        .reservedMachineId()),
                x,
                y,
                z)) {
                return true;
            }
        }
        return false;
    }

    private static boolean facesMachine(World world, int[] at, int x, int y, int z) {
        if (at != null && at[0] == x && at[1] == y && at[2] == z) {
            return true; // a forge working for the network by itself
        }
        if (at == null || Math.abs(at[0] - x) + Math.abs(at[1] - y) + Math.abs(at[2] - z) != 1) {
            return false;
        }
        if (!world.blockExists(at[0], at[1], at[2])) {
            return true;
        }
        TileEntity tile = world.getTileEntity(at[0], at[1], at[2]);
        return tile instanceof TileEntityProcessingCalculator && ((TileEntityProcessingCalculator) tile).faces(x, y, z);
    }

    /** Reads the place out of "calculator:x,y,z:block", the id a calculator gives to the machine it faces. */
    private static int[] calculatorOf(String machineId) {
        String[] parts = machineId.split(":", 3);
        String[] place = parts.length < 2 || !"calculator".equals(parts[0]) ? new String[0] : parts[1].split(",");
        if (place.length != 3) {
            return null;
        }
        try {
            return new int[] { Integer.parseInt(place[0]), Integer.parseInt(place[1]), Integer.parseInt(place[2]) };
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public static List<ProcessingOrderJob> jobs(World world) {
        SavedData data = data(world);
        return data == null ? Collections.<ProcessingOrderJob>emptyList() : data.store.jobs();
    }

    /** All live processing orders across the server worlds, for {@code /scc report}. */
    public static List<ProcessingOrderJob> reportJobs() {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || server.worldServers == null) {
            return Collections.emptyList();
        }
        List<ProcessingOrderJob> result = new ArrayList<ProcessingOrderJob>();
        Set<ProcessingOrderJob> seen = Collections.newSetFromMap(new IdentityHashMap<ProcessingOrderJob, Boolean>());
        for (World world : server.worldServers) {
            if (world == null || world.isRemote) {
                continue;
            }
            try {
                for (ProcessingOrderJob job : existingJobs(world)) {
                    if (job != null && seen.add(job)) {
                        result.add(job);
                    }
                }
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.ORDER,
                    "Processing orders world could not be read",
                    ignored);
                // a world without saved data simply has no orders
            }
        }
        return result;
    }

    private static List<ProcessingOrderJob> existingJobs(World world) {
        if (world == null || world.perWorldStorage == null) {
            return Collections.emptyList();
        }
        SavedData data = (SavedData) world.perWorldStorage.loadData(SavedData.class, DATA_NAME);
        return data == null ? Collections.<ProcessingOrderJob>emptyList() : data.store.jobs();
    }

    /** Visible for tests: loads the saved data without a running server. */
    public static SavedData savedDataForTests() {
        return new SavedData(DATA_NAME);
    }
}
