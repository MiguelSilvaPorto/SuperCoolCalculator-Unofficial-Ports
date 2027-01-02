/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Processing rules 1-7 (tools and moulds, output slot only, wait for the result, self-consuming
 * recipes, one machine and several machines, cancel), batch loading and lock modes adapted from
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ProcessingCalculatorBlockEntity.java, network/CraftJob.java and
 * compat/ae2/Ae2Inscribers.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.RecipeFlow;
import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;
import io.github.miguelsilvaporto.sccport.lang.Localized;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

/**
 * Drives one taught recipe on a machine list, using only {@link ItemStore} and
 * {@link MachineTarget}. No world, block entity, packet or screen class is referenced.
 *
 * <p>
 * Rules enforced here:
 * <ol>
 * <li>tools are never consumed and at most one is ever sent; a tool already in the machine is
 * left there;</li>
 * <li>before a recipe that needs another tool (or none), old tools are taken back to storage
 * first, using a single machine;</li>
 * <li>results are taken only from output slots, never from tool/input slots;</li>
 * <li>a run counts only after its result came out and storage accepted it;</li>
 * <li>nothing is inserted while {@link MachineTarget#busy()} is true;</li>
 * <li>a self-consuming recipe runs ceil(needed / net gain) times with one seed reserved and
 * counted as returned; net gain &lt;= 0 is refused, a missing seed names the item;</li>
 * <li>with the default settings (batch 1, lock RESULT) at most one run is inside a machine; a
 * batch of N loads N runs of the same recipe at once; the four lock modes keep the original
 * menu meaning;</li>
 * <li>anything put into the machine by hand or a pipe is never taken or credited as the
 * engine's own; it is reported and blocks mixing into a run;</li>
 * <li>a machine stopped in the middle keeps the order with a clear reason and resumes when
 * repaired.</li>
 * </ol>
 */
public final class ProcessingEngine {

    public enum Status {
        IDLE,
        PREPARING,
        WAITING_MACHINE,
        WAITING_BUSY,
        WAITING_REDSTONE,
        WAITING_FLOW,
        WAITING_FOREIGN,
        WAITING_STALLED,
        WAITING_POWER,
        WAITING_VOLTAGE,
        WAITING_OUTPUT_FULL,
        WAITING_MAINTENANCE,
        MACHINE_FULL,
        WAITING_OUTPUT,
        PULLING,
        RETURNING,
        STORAGE_FULL,
        DONE,
        CANCELLING,
        CANCELLED,
        FAILED_NET_GAIN,
        FAILED_NO_SEED,
        FAILED_NO_TOOL,
        FAILED_MISSING,
        FAILED_MISSING_FLUID,
        FAILED_IMPOSSIBLE,
        FAILED_MACHINE_GONE,
        FAILED
    }

    private enum Phase {
        IDLE,
        PREPARE,
        WAITING_OUTPUT,
        CLEANUP,
        STOPPING
    }

    private enum PrepResult {
        OK,
        FULL,
        STORAGE,
        BUSY,
        FOREIGN,
        STALLED,
        MISSING_TOOL,
        NO_SEED,
        MISSING_INGREDIENT,
        MISSING_FLUID,
        IMPOSSIBLE,
        STOPPED
    }

    private static final class Prep {

        final PrepResult result;
        final ItemKey item;
        final long missing;
        final String message;

        Prep(PrepResult result, ItemKey item, long missing, String message) {
            this.result = result;
            this.item = item;
            this.missing = missing;
            this.message = message;
        }

        static Prep ok() {
            return new Prep(PrepResult.OK, null, 0L, "");
        }

        static Prep of(PrepResult result) {
            return new Prep(result, null, 0L, "");
        }

        static Prep missing(PrepResult result, ItemKey item, long missing, String message) {
            return new Prep(result, item, missing, message);
        }
    }

    /** One machine offered to the engine with the Processing Calculator settings in front of it. */
    public static final class Offer {

        public final MachineTarget target;
        public final ProcessingSettings settings;
        public final boolean redstonePowered;

        public Offer(MachineTarget target, ProcessingSettings settings, boolean redstonePowered) {
            this.target = target;
            this.settings = settings;
            this.redstonePowered = redstonePowered;
        }

        private int x = Integer.MIN_VALUE;
        private int y = Integer.MIN_VALUE;
        private int z = Integer.MIN_VALUE;

        /** Where the machine stands. The id only names the calculator, which may be turned to another machine. */
        public Offer at(int machineX, int machineY, int machineZ) {
            x = machineX;
            y = machineY;
            z = machineZ;
            return this;
        }

        Offer at(ProcessingOrderHost.MachineSlot slot) {
            return at(slot.machineX, slot.machineY, slot.machineZ);
        }
    }

    private final ItemStore storage;
    private FluidStore fluidStore = FluidStore.empty();
    private static final String OWNER_PREFIX = UUID.randomUUID()
        .toString();
    private static final AtomicLong OWNER_SEQUENCE = new AtomicLong();
    private String ownerKey = nextOwnerKey();

    private static String nextOwnerKey() {
        return OWNER_PREFIX + ":" + OWNER_SEQUENCE.incrementAndGet();
    }

    private ProcessingSettings settings = new ProcessingSettings();
    private boolean redstonePowered;
    private ProcessingSettings activeSettings;
    private boolean activePowered;

    private TaughtRecipe recipe;
    private boolean simpleRecipe;
    private long targetAmount;
    private long runsPlanned;
    private long runsDone;
    private long runsSent;
    private long totalOutput;
    private long seedsTaken;
    private long delivered;
    private Status status = Status.IDLE;
    private Phase phase = Phase.IDLE;
    private Status stopStatus = Status.IDLE;
    private boolean logicPaused;
    private String message = "";
    private ItemKey problemItem;
    private MachineTarget machine;
    private String restoredMachineId = "";
    /** The ingredients are in the machine, behind the work of another task that still owns it. */
    private boolean behind;
    private int behindWait;
    /** The task behind this one, also while the world was just loaded again and it has not come back yet. */
    private MachineClaims.Behind seenBehind;
    private Object seenClaim;
    /** Where the bound machine stands, {@link Integer#MIN_VALUE} when nobody told. */
    private int machineX = Integer.MIN_VALUE;
    private int machineY = Integer.MIN_VALUE;
    private int machineZ = Integer.MIN_VALUE;
    private boolean cancelRequested;
    /** No new run starts; what is in the machine is finished or taken back. */
    private boolean windingDown;
    private long runOutputTaken;
    private long outputTakenUnits;
    private long outputFlushedUnits;
    private long pendingMainUnits;
    private long pendingMainFluidUnits;
    private long fluidOutputFlushedUnits;
    private String foreignReport = "";

    private final Map<ItemKey, Long> pendingReturns = new LinkedHashMap<ItemKey, Long>();
    private final Map<ItemKey, Long> placedThisRun = new LinkedHashMap<ItemKey, Long>();
    private final Map<FluidKey, Long> pendingFluidReturns = new LinkedHashMap<FluidKey, Long>();
    private final Map<FluidKey, Long> placedFluidsThisRun = new LinkedHashMap<FluidKey, Long>();

    /** Items we put into the machine and have not seen consumed or taken back yet. */
    private final Map<ItemKey, Long> ownedInputs = new LinkedHashMap<ItemKey, Long>();
    /** Fluids we put into the machine and have not seen consumed or taken back yet. */
    private final Map<FluidKey, Long> ownedFluids = new LinkedHashMap<FluidKey, Long>();
    /** Tools/real circuits we put into (or left in) the machine. */
    private final Map<ItemKey, Long> ownedTools = new LinkedHashMap<ItemKey, Long>();
    /** Results of player-taught recipes collected up to their per-run cap. */
    private final Map<ItemKey, Long> collectedByproducts = new LinkedHashMap<ItemKey, Long>();
    /** Fluid results collected up to their per-run cap. */
    private final Map<FluidKey, Long> collectedFluidOutputs = new LinkedHashMap<FluidKey, Long>();

    /** Ownership of tools and the special item left in a machine after a finished task. */
    private final Map<ItemKey, Long> lingeringTools = new LinkedHashMap<ItemKey, Long>();
    private ItemKey lingeringSpecial;
    private String lingeringMachineId = "";
    /** The machines that were in the world at the last look, to find one again by its id. */
    private List<MachineTarget> present = Collections.emptyList();
    /** Exact per-bus/per-hatch ownership for structured multiblocks, saved in NBT. */
    private final StructuredTarget.StructuredLedger structuredLedger = new StructuredTarget.StructuredLedger();
    private boolean savedMachineMode;
    private String savedMachineModeMachineId = "";
    private int savedMachineModeValue;

    private final Set<ItemKey> insertedTools = new LinkedHashSet<ItemKey>();
    private final Set<ItemKey> insertedCircuits = new LinkedHashSet<ItemKey>();
    private ItemKey insertedSpecial;
    private boolean ghostSaved;
    private String ghostMachineId = "";
    private ItemKey savedGhostCircuit;

    private int lastProgress = -1;
    private int progressSameTicks;
    /** Counts up each time the machine is seen further on, so that an order knows it is not stuck. */
    private long machineMoves;
    private String lastStallReason = "";
    /** The machine was found again after a restart and its contents were not looked at yet. */
    private boolean foundAgain;
    /** Tools and special items the current machine lacks and the storage did not have. */
    private final Set<ItemKey> waitingTools = new LinkedHashSet<ItemKey>();
    private FlowHost flowHost = FlowHost.NONE;
    private final List<StagedItem> flowStaged = new ArrayList<StagedItem>();
    private final Map<Integer, Map<ItemKey, Long>> ownedPortItems = new LinkedHashMap<Integer, Map<ItemKey, Long>>();
    private final Map<Integer, Map<FluidKey, Long>> ownedPortFluids = new LinkedHashMap<Integer, Map<FluidKey, Long>>();
    private final List<PlacedItem> flowPlacedThisSet = new ArrayList<PlacedItem>();
    private final List<PlacedItem> flowLastPlaced = new ArrayList<PlacedItem>();
    private final Set<Integer> spreadUsed = new LinkedHashSet<Integer>();
    private long flowLastStart = Long.MIN_VALUE / 4;
    private long flowLastWaveAt = 0L;
    private long flowStuckSince = -1L;
    private int flowDoneWave = 0;
    private boolean flowFirePending;
    private boolean flowHolding;
    private int flowPower;
    private long flowPowerUntil;

    private static final class StagedItem {

        final ItemKey key;
        int count;
        final RecipeFlow.Route route;

        StagedItem(ItemKey key, int count, RecipeFlow.Route route) {
            this.key = key;
            this.count = count;
            this.route = route;
        }
    }

    private static final class PlacedItem {

        /** -1 for the machine, otherwise the 0-based port index. */
        final int port;
        final ItemKey key;

        PlacedItem(int port, ItemKey key) {
            this.port = port;
            this.key = key;
        }
    }

    public void setFlowHost(FlowHost host) {
        flowHost = host == null ? FlowHost.NONE : host;
    }

    public boolean hasStaged() {
        return !flowStaged.isEmpty();
    }

    public boolean hasFlowState() {
        return !flowStaged.isEmpty() || !ownedPortItems.isEmpty() || !ownedPortFluids.isEmpty();
    }

    public ProcessingEngine(ItemStore storage) {
        if (storage == null) {
            throw new IllegalArgumentException("storage");
        }
        this.storage = storage;
    }

    public ItemStore storage() {
        return storage;
    }

    public FluidStore fluidStore() {
        return fluidStore;
    }

    public void setFluidStore(FluidStore value) {
        fluidStore = value == null ? FluidStore.empty() : value;
    }

    /** Settings used when no per-machine settings were supplied. */
    public ProcessingSettings settings() {
        return settings;
    }

    /** Applies the Processing Calculator settings (kept by reference so live edits take effect). */
    public void applySettings(ProcessingSettings value) {
        settings = value == null ? new ProcessingSettings() : value;
    }

    public void setSettings(ProcessingSettings value) {
        applySettings(value);
    }

    private RecipeFlow flow() {
        return recipe == null ? RecipeFlow.NONE : recipe.flow();
    }

    private boolean flowRouted() {
        RecipeFlow flow = flow();
        return flow != null && flow.routed();
    }

    private boolean flowLocks() {
        RecipeFlow flow = flow();
        return flow != null && flow.routed() && flow.locks();
    }

    private int flowBatchLimit() {
        RecipeFlow flow = flow();
        if (flow == null || !flow.routed()) {
            return 0;
        }
        return flow.batchCap();
    }

    private boolean flowGatePasses() {
        RecipeFlow flow = flow();
        if (flow == null || !flow.routed()) {
            return true;
        }
        if (!flowStaged.isEmpty()) {
            int next = Integer.MAX_VALUE;
            for (StagedItem item : flowStaged) {
                next = Math.min(next, item.route.wave());
            }
            status = Status.WAITING_FLOW;
            message = Localized
                .key("scc_processing.msg.flow_wave", Integer.valueOf(next + 1), Integer.valueOf(flow.lastWave() + 1));
            return false;
        }
        long now = flowHost.worldTime();
        if (flow.cycle() > 0 && flowLastStart > Long.MIN_VALUE / 8 && now - flowLastStart < flow.cycle()) {
            long seconds = (flow.cycle() - (now - flowLastStart) + 19L) / 20L;
            status = Status.WAITING_FLOW;
            message = Localized.key("scc_processing.msg.flow_cycle", Long.valueOf(Math.max(0L, seconds)));
            return false;
        }
        if (flow.redstoneIn() != 0) {
            boolean signal = flowHost.neighborRedstone();
            if (flow.redstoneIn() == RecipeFlow.RS_IN_HIGH && !signal) {
                status = Status.WAITING_REDSTONE;
                message = Localized.key("scc_processing.msg.flow_rs_in");
                return false;
            }
            if (flow.redstoneIn() == RecipeFlow.RS_IN_LOW && signal) {
                status = Status.WAITING_REDSTONE;
                message = Localized.key("scc_processing.msg.flow_rs_off");
                return false;
            }
        }
        if (flow.energy() > 0) {
            long stored = flowHost.machineEnergyStored();
            if (stored >= 0L && stored < flow.energy()) {
                status = Status.WAITING_FLOW;
                message = Localized
                    .key("scc_processing.msg.flow_energy", Long.valueOf(stored), Long.valueOf(flow.energy()));
                return false;
            }
        }
        if (flowHolding) {
            status = Status.WAITING_FLOW;
            message = Localized.key("scc_processing.msg.flow_held");
            return false;
        }
        return true;
    }

    private void tickFlow() {
        RecipeFlow flow = flow();
        if (flow == null || !flow.routed()) {
            return;
        }
        long now = flowHost.worldTime();
        if (flowPower > 0 && (!flowHolding || now >= flowPowerUntil) && now >= flowPowerUntil) {
            flowPower = 0;
            flowHost.setFlowPower(0);
        }
        if (flowHolding && now >= flowPowerUntil) {
            flowHolding = false;
            flowPower = 0;
            flowHost.setFlowPower(0);
        }
        if (!flowStaged.isEmpty() && phase != Phase.STOPPING) {
            releaseFlowWaves(now);
        }
        if (flow.resultFrom() > 0 && runsSent > 0 && (phase == Phase.WAITING_OUTPUT || phase == Phase.CLEANUP)) {
            collectFlowItemOutputs(true);
        }
    }

    private void releaseFlowWaves(long now) {
        RecipeFlow flow = flow();
        if (flow == null || flowStaged.isEmpty()) {
            return;
        }
        int nextWave = Integer.MAX_VALUE;
        for (StagedItem item : flowStaged) {
            nextWave = Math.min(nextWave, item.route.wave());
        }
        boolean time = now - flowLastWaveAt >= flow.waveDelay();
        if (time && flow.waitEmpty() && nextWave > flowDoneWave && !flowPreviousGone()) {
            time = flow.maxWait() > 0 && now - flowLastWaveAt >= flow.maxWait() * 20L;
        }
        if (!time) {
            return;
        }
        List<PlacedItem> placed = new ArrayList<PlacedItem>();
        List<PortPlacement> portLog = new ArrayList<PortPlacement>();
        boolean done = true;
        for (int i = 0; i < flowStaged.size();) {
            StagedItem item = flowStaged.get(i);
            if (item.route.wave() != nextWave) {
                i++;
                continue;
            }
            int accepted = flowInsertInto(
                item.route.target(),
                item.route.slot(),
                item.key,
                item.count,
                placed,
                portLog);
            if (accepted > 0) {
                item.count -= accepted;
            }
            if (item.count <= 0) {
                flowStaged.remove(i);
            } else {
                done = false;
                i++;
            }
        }
        addPortOwned(portLog);
        if (!placed.isEmpty()) {
            syncCreditedRuns();
            markDirtyQuietly();
        }
        if (done) {
            if (nextWave != flowDoneWave) {
                flowLastPlaced.clear();
            }
            flowLastPlaced.addAll(placed);
            flowDoneWave = nextWave;
            flowLastWaveAt = now;
            flowStuckSince = -1L;
            if (flowStaged.isEmpty() && flowFirePending) {
                flowFirePending = false;
                flowFire(flow, now);
            }
        } else {
            if (flowStuckSince < 0L) {
                flowStuckSince = now;
            } else if (now - flowStuckSince > 1200L) {
                dropFlowStaged();
            }
        }
    }

    private void markDirtyQuietly() {
        // The bound tile marks itself dirty when the engine state changes; no world class here.
    }

    private boolean flowPreviousGone() {
        for (PlacedItem placed : flowLastPlaced) {
            if (placed.port < 0) {
                if (machine != null && safeCountIngredient(machine, placed.key) > 0) {
                    return false;
                }
            } else if (flowHost.countPortItem(placed.port, placed.key) > 0) {
                return false;
            }
        }
        return true;
    }

    private void dropFlowStaged() {
        for (StagedItem item : flowStaged) {
            addPending(item.key, item.count);
        }
        flowStaged.clear();
        flowFirePending = false;
        flowStuckSince = -1L;
    }

    private void flowAfterSetPlaced() {
        RecipeFlow flow = flow();
        if (flow == null || !flow.routed()) {
            return;
        }
        long now = flowHost.worldTime();
        flowLastStart = now;
        flowLastWaveAt = now;
        flowDoneWave = 0;
        flowStuckSince = -1L;
        flowLastPlaced.clear();
        flowLastPlaced.addAll(flowPlacedThisSet);
        flowPlacedThisSet.clear();
        spreadUsed.clear();
        if (flowStaged.isEmpty()) {
            flowFirePending = false;
            flowFire(flow, now);
        } else {
            flowFirePending = true;
        }
    }

    private void flowFire(RecipeFlow flow, long now) {
        if (flow.redstoneOut() == RecipeFlow.RS_OUT_NONE) {
            return;
        }
        flowHolding = flow.redstoneOut() == RecipeFlow.RS_OUT_HOLD;
        flowPowerUntil = now + (flowHolding ? 6000L : 6L);
        flowPower = 15;
        flowHost.setFlowPower(15);
    }

    private void flowResultArrived() {
        if (flowHolding || flowPower > 0) {
            flowHolding = false;
            flowPower = 0;
            flowHost.setFlowPower(0);
        }
    }

    private void recoverFlowOwned() {
        if (!flowStaged.isEmpty()) {
            for (StagedItem item : flowStaged) {
                addPending(item.key, item.count);
            }
            flowStaged.clear();
        }
        for (Map.Entry<Integer, Map<ItemKey, Long>> port : ownedPortItems.entrySet()) {
            int index = port.getKey()
                .intValue();
            for (Map.Entry<ItemKey, Long> entry : port.getValue()
                .entrySet()) {
                long want = entry.getValue() == null ? 0L
                    : entry.getValue()
                        .longValue();
                if (want <= 0L) {
                    continue;
                }
                FlowHost.ItemStackHolder holder = flowHost
                    .extractPortItem(index, entry.getKey(), (int) Math.min(Integer.MAX_VALUE, want), false);
                if (holder != null && holder.count() > 0) {
                    addPending(entry.getKey(), holder.count());
                }
            }
        }
        ownedPortItems.clear();
        for (Map.Entry<Integer, Map<FluidKey, Long>> port : ownedPortFluids.entrySet()) {
            int index = port.getKey()
                .intValue();
            for (Map.Entry<FluidKey, Long> entry : port.getValue()
                .entrySet()) {
                long want = entry.getValue() == null ? 0L
                    : entry.getValue()
                        .longValue();
                if (want <= 0L) {
                    continue;
                }
                int drained = flowHost
                    .drainPortFluid(index, entry.getKey(), (int) Math.min(Integer.MAX_VALUE, want), false);
                if (drained > 0) {
                    addPendingFluid(entry.getKey(), drained);
                }
            }
        }
        ownedPortFluids.clear();
        flowPlacedThisSet.clear();
        flowFirePending = false;
        if (flowHolding || flowPower > 0) {
            flowHolding = false;
            flowPower = 0;
            flowHost.setFlowPower(0);
        }
    }

    private static final class PortPlacement {

        final int port;
        final ItemKey key;
        final FluidKey fluid;
        int count;

        PortPlacement(int port, ItemKey key, int count) {
            this.port = port;
            this.key = key;
            this.fluid = null;
            this.count = count;
        }

        PortPlacement(int port, FluidKey fluid, int count) {
            this.port = port;
            this.key = null;
            this.fluid = fluid;
            this.count = count;
        }
    }

    private void addPortOwned(List<PortPlacement> log) {
        if (log == null || log.isEmpty()) {
            return;
        }
        for (PortPlacement placement : log) {
            if (placement.count <= 0) {
                continue;
            }
            Integer port = Integer.valueOf(placement.port);
            if (placement.key != null) {
                Map<ItemKey, Long> map = ownedPortItems.get(port);
                if (map == null) {
                    map = new LinkedHashMap<ItemKey, Long>();
                    ownedPortItems.put(port, map);
                }
                Long current = map.get(placement.key);
                map.put(placement.key, Long.valueOf((current == null ? 0L : current.longValue()) + placement.count));
            } else if (placement.fluid != null) {
                Map<FluidKey, Long> map = ownedPortFluids.get(port);
                if (map == null) {
                    map = new LinkedHashMap<FluidKey, Long>();
                    ownedPortFluids.put(port, map);
                }
                Long current = map.get(placement.fluid);
                map.put(placement.fluid, Long.valueOf((current == null ? 0L : current.longValue()) + placement.count));
            }
        }
        log.clear();
    }

    private void rollbackPortPlacements(List<PortPlacement> log) {
        if (log == null || log.isEmpty()) {
            return;
        }
        for (PortPlacement placement : log) {
            if (placement.count <= 0) {
                continue;
            }
            if (placement.key != null) {
                FlowHost.ItemStackHolder holder = flowHost
                    .extractPortItem(placement.port, placement.key, placement.count, false);
                if (holder != null && holder.count() > 0) {
                    addPending(placement.key, holder.count());
                }
            } else if (placement.fluid != null) {
                int drained = flowHost.drainPortFluid(placement.port, placement.fluid, placement.count, false);
                if (drained > 0) {
                    addPendingFluid(placement.fluid, drained);
                }
            }
        }
        log.clear();
    }

    private int flowInsertInto(int target, int slot, ItemKey key, int count, List<PlacedItem> placed,
        List<PortPlacement> portLog) {
        if (key == null || count <= 0) {
            return 0;
        }
        if (target == RecipeFlow.TARGET_MACHINE) {
            int accepted;
            if (slot >= 0) {
                accepted = machine == null ? 0 : machine.insertIngredientAt(slot, key, count);
                if (accepted < 0) {
                    accepted = 0;
                }
            } else if (machine != null) {
                accepted = insertIngredientFully(machine, key, count);
            } else {
                accepted = 0;
            }
            if (accepted > 0 && placed != null) {
                placed.add(new PlacedItem(-1, key));
            }
            return accepted;
        }
        if (target == RecipeFlow.TARGET_SPREAD) {
            int left = count;
            int ports = flowHost.portCount();
            for (int port = 0; port < ports && left > 0; port++) {
                if (spreadUsed.contains(Integer.valueOf(port)) || !flowHost.portEmpty(port)) {
                    continue;
                }
                if (!flowHost.portAcceptsItems(port)) {
                    continue;
                }
                int accepted = flowHost.insertPortItem(port, -1, key, 1, false);
                if (accepted > 0) {
                    spreadUsed.add(Integer.valueOf(port));
                    left -= accepted;
                    if (placed != null) {
                        placed.add(new PlacedItem(port, key));
                    }
                    if (portLog != null) {
                        portLog.add(new PortPlacement(port, key, accepted));
                    }
                }
            }
            return count - left;
        }
        int port = target - 1;
        if (port < 0 || port >= flowHost.portCount() || !flowHost.portAcceptsItems(port)) {
            return 0;
        }
        int accepted = flowHost.insertPortItem(port, slot, key, count, false);
        if (accepted > 0) {
            if (placed != null) {
                placed.add(new PlacedItem(port, key));
            }
            if (portLog != null) {
                portLog.add(new PortPlacement(port, key, accepted));
            }
        }
        return accepted;
    }

    public void setBatchMultiplier(int value) {
        if (settings == null) {
            settings = new ProcessingSettings();
        }
        settings.setBatchMultiplier(value);
    }

    public void setLockMode(ProcessingSettings.LockMode mode) {
        if (settings == null) {
            settings = new ProcessingSettings();
        }
        settings.setLockMode(mode);
    }

    public void setRedstonePowered(boolean powered) {
        redstonePowered = powered;
    }

    public void setOwnerKey(String key) {
        if (key != null && !key.trim()
            .isEmpty()) {
            ownerKey = key.trim();
        }
    }

    public String ownerKey() {
        return ownerKey;
    }

    public TaughtRecipe recipe() {
        return recipe;
    }

    /** Logic Calculator pause: no new batch is prepared, results still come out. */
    public void setLogicPaused(boolean value) {
        logicPaused = value;
    }

    public boolean logicPaused() {
        return logicPaused;
    }

    public Status status() {
        return status;
    }

    public String message() {
        return message;
    }

    public ItemKey problemItem() {
        return problemItem;
    }

    public long targetAmount() {
        return targetAmount;
    }

    public long runsPlanned() {
        return runsPlanned;
    }

    public long machineMoves() {
        return machineMoves;
    }

    public long runsDone() {
        return runsDone;
    }

    /** Number of runs whose ingredients were completely loaded into the current machine. */
    public long runsSent() {
        return runsSent;
    }

    /** Net target items delivered so far (after seed accounting for self-consuming recipes). */
    public long delivered() {
        return delivered;
    }

    /** Tools this task waits for while it keeps its machine; whoever can should put them into the storage. */
    public Set<ItemKey> waitingTools() {
        return waitingTools;
    }

    /** Last report of items/fluids found in the machine that the engine did not put there. */
    public String foreignReport() {
        return foreignReport == null ? "" : foreignReport;
    }

    public String machineId() {
        if (machine == null) {
            return "";
        }
        try {
            return machine.id() == null ? "" : machine.id();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return "";
        }
    }

    /** The machine this task works in, also after a restart when it has not been found again yet. */
    public String reservedMachineId() {
        String id = machineId();
        return !isActive() ? "" : id.isEmpty() ? restoredMachineId : id;
    }

    public boolean hasMachine() {
        return machine != null;
    }

    /** True while a task is running or its items are still being returned. */
    public boolean isActive() {
        return phase != Phase.IDLE;
    }

    /** True after the task finished and its items are all back in storage. */
    public boolean isFinished() {
        return phase == Phase.IDLE && (status == Status.DONE || status == Status.CANCELLED || isFailure(status));
    }

    public boolean isSucceeded() {
        return phase == Phase.IDLE && status == Status.DONE;
    }

    public static boolean isFailure(Status value) {
        return value == Status.FAILED || value == Status.FAILED_NET_GAIN
            || value == Status.FAILED_NO_SEED
            || value == Status.FAILED_NO_TOOL
            || value == Status.FAILED_MISSING
            || value == Status.FAILED_MISSING_FLUID
            || value == Status.FAILED_IMPOSSIBLE
            || value == Status.FAILED_MACHINE_GONE;
    }

    /** True while a stopped or cancelled task collects what still lies in the machine. */
    public boolean isStopping() {
        return phase == Phase.STOPPING;
    }

    public boolean pendingReturns() {
        return !pendingReturns.isEmpty() || !pendingFluidReturns.isEmpty();
    }

    /** Tools left in the machine by a finished task, copied for the job ledger. */
    public Map<ItemKey, Long> lingeringTools() {
        return new LinkedHashMap<ItemKey, Long>(lingeringTools);
    }

    /** Special item left in the machine by a finished task, or null. */
    public ItemKey lingeringSpecial() {
        return lingeringSpecial;
    }

    /** Machine id the lingering tools belong to, or an empty string. */
    public String lingeringMachineId() {
        return lingeringMachineId == null ? "" : lingeringMachineId;
    }

    /** Drops the lingering record after the job ledger adopted it. */
    public void clearLingering() {
        lingeringTools.clear();
        lingeringSpecial = null;
        lingeringMachineId = "";
    }

    /**
     * Records a tool that is already in the current machine as owned by this engine, so a
     * later cleanup, cancel or repair returns it to the network exactly once.
     */
    public void adoptOwnedTool(ItemKey key, long count) {
        if (key == null || count <= 0L) {
            return;
        }
        addOwnerTool(key, count);
    }

    /** Records the special item already in the current machine as owned by this engine. */
    public void adoptOwnedSpecial(ItemKey key) {
        if (key == null) {
            return;
        }
        if (insertedSpecial == null) {
            insertedSpecial = key;
        }
    }

    /** Copy of fluids waiting to go back to the fluid store/world. */
    public Map<FluidKey, Long> pendingFluidItems() {
        return new LinkedHashMap<FluidKey, Long>(pendingFluidReturns);
    }

    public void clearPendingFluidReturns() {
        pendingFluidReturns.clear();
    }

    /** Removes delivered fluid from the pending returns; keeps only what is still owed. */
    public void setPendingFluidReturn(FluidKey key, long amount) {
        if (key == null) {
            return;
        }
        if (amount <= 0L) {
            pendingFluidReturns.remove(key);
        } else {
            pendingFluidReturns.put(key, Long.valueOf(amount));
        }
    }

    /** Copy of items waiting to go back to storage (used when a block drops them instead). */
    public Map<ItemKey, Long> pendingItems() {
        return new LinkedHashMap<ItemKey, Long>(pendingReturns);
    }

    /** Clears pending returns after the caller took responsibility for dropping them. */
    public void clearPendingReturns() {
        pendingReturns.clear();
    }

    public int pendingReturnCount() {
        int count = 0;
        for (Long value : pendingReturns.values()) {
            count += value == null ? 0 : value.intValue();
        }
        return count;
    }

    // ---------------------------------------------------------------------------------------------
    // Start and cancel
    // ---------------------------------------------------------------------------------------------

    /**
     * Starts a recipe and target amount. Refuses a self-consuming recipe whose net gain is 0 or
     * less. Returns false when another task is still active or the recipe is invalid.
     */
    public boolean start(TaughtRecipe newRecipe, long amount) {
        if (newRecipe == null || amount <= 0L) {
            return false;
        }
        if (phase != Phase.IDLE) {
            return false;
        }
        if (machine != null) {
            releaseMachine();
        }
        clearTaskState();
        recipe = newRecipe;
        simpleRecipe = isSimpleRecipe(newRecipe);
        targetAmount = amount;
        runsPlanned = newRecipe.runsFor(amount);
        runsDone = 0L;
        runsSent = 0L;
        totalOutput = 0L;
        seedsTaken = 0L;
        delivered = 0L;
        outputTakenUnits = 0L;
        outputFlushedUnits = 0L;
        pendingMainUnits = 0L;
        pendingMainFluidUnits = 0L;
        fluidOutputFlushedUnits = 0L;
        runOutputTaken = 0L;
        placedThisRun.clear();
        placedFluidsThisRun.clear();
        ownedInputs.clear();
        ownedFluids.clear();
        ownedTools.clear();
        collectedByproducts.clear();
        collectedFluidOutputs.clear();
        insertedTools.clear();
        insertedCircuits.clear();
        insertedSpecial = null;
        ghostSaved = false;
        ghostMachineId = "";
        savedGhostCircuit = null;
        structuredLedger.clear();
        savedMachineMode = false;
        savedMachineModeMachineId = "";
        savedMachineModeValue = 0;
        message = "";
        foreignReport = "";
        problemItem = null;
        cancelRequested = false;
        windingDown = false;
        stopStatus = Status.IDLE;
        lastProgress = -1;
        progressSameTicks = 0;
        lastStallReason = "";
        if (!newRecipe.usable() || runsPlanned <= 0L) {
            message = Localized.key(
                "scc_processing.msg.net_gain_item",
                newRecipe.output() == null ? describeFluid(newRecipe.mainFluid()) : describe(newRecipe.output()));
            problemItem = newRecipe.output();
            status = Status.FAILED_NET_GAIN;
            phase = Phase.IDLE;
            return false;
        }
        status = Status.PREPARING;
        phase = Phase.PREPARE;
        return true;
    }

    /**
     * Records a refusal for a recipe the target cannot run (for example an unformed GT
     * multiblock or missing bus) without touching storage or the machine.
     */
    public void fail(String text) {
        if (machine != null) {
            releaseMachine();
        }
        clearTaskState();
        recipe = null;
        message = text == null ? "" : text;
        problemItem = null;
        cancelRequested = false;
        status = Status.FAILED_IMPOSSIBLE;
        phase = Phase.IDLE;
    }

    /** Requests cancel; items already in the machine are collected and returned on later ticks. */
    public boolean cancel() {
        if (recipe == null || phase == Phase.IDLE) {
            return false;
        }
        if (phase == Phase.STOPPING) {
            return stopStatus == Status.CANCELLED;
        }
        cancelRequested = true;
        stopStatus = Status.CANCELLED;
        message = "";
        problemItem = null;
        status = Status.CANCELLED;
        phase = Phase.STOPPING;
        return true;
    }

    /** Tells which machines are in the world now. Without it the ones of the last tick count. */
    public void setPresentMachines(List<MachineTarget> machines) {
        present = machines == null ? Collections.<MachineTarget>emptyList() : machines;
    }

    /**
     * The calculator of this machine is gone. The run that works is finished and counted, one that did not start is
     * taken back, then the task ends with fewer runs than planned and nothing left in the machine.
     */
    public void windDown() {
        if (phase != Phase.IDLE && phase != Phase.STOPPING) {
            windingDown = true;
        }
    }

    /** The machine was removed while this task could not see it; its block dropped what was inside. */
    public void machineLost() {
        if (phase == Phase.IDLE) {
            return;
        }
        if (machine == null && restoredMachineId.isEmpty()) {
            windDown();
            return;
        }
        if (machine != null && !safeAvailable(machine)) {
            return; // the next tick sees that itself
        }
        releaseMachine();
        restoredMachineId = "";
        forgetPlace();
        ownedInputs.clear();
        ownedFluids.clear();
        ownedTools.clear();
        insertedTools.clear();
        insertedCircuits.clear();
        insertedSpecial = null;
        if (phase != Phase.STOPPING) {
            beginStop(
                Status.FAILED_MACHINE_GONE,
                Localized.key("scc_processing.msg.machine_gone", recipe.machineType()),
                null);
        }
    }

    /** Id of the machine this task works in or waits for, or an empty string. */
    String boundMachineId() {
        return machine == null ? restoredMachineId : safeId(machine);
    }

    /** True when the task has a machine and this is not its place. */
    boolean worksElsewhere(int x, int y, int z) {
        return machineX != Integer.MIN_VALUE && !boundMachineId().isEmpty()
            && (machineX != x || machineY != y || machineZ != z);
    }

    int[] machinePlace() {
        return new int[] { machineX, machineY, machineZ };
    }

    /** Drops the finished state so the window shows Idle again. What still has to go back to storage is kept. */
    public void reset() {
        if (phase != Phase.IDLE) {
            return;
        }
        restoredMachineId = "";
        forgetPlace();
        if (machine != null) {
            releaseMachine();
        }
        returnLingeringToStorage();
        clearTaskState();
        recipe = null;
        targetAmount = 0L;
        runsPlanned = 0L;
        runsDone = 0L;
        runsSent = 0L;
        totalOutput = 0L;
        seedsTaken = 0L;
        delivered = 0L;
        outputTakenUnits = 0L;
        outputFlushedUnits = 0L;
        pendingMainUnits = 0L;
        pendingMainFluidUnits = 0L;
        fluidOutputFlushedUnits = 0L;
        runOutputTaken = 0L;
        placedThisRun.clear();
        placedFluidsThisRun.clear();
        ownedInputs.clear();
        ownedFluids.clear();
        ownedTools.clear();
        collectedByproducts.clear();
        collectedFluidOutputs.clear();
        insertedTools.clear();
        insertedCircuits.clear();
        insertedSpecial = null;
        ghostSaved = false;
        ghostMachineId = "";
        savedGhostCircuit = null;
        structuredLedger.clear();
        savedMachineMode = false;
        savedMachineModeMachineId = "";
        savedMachineModeValue = 0;
        message = "";
        foreignReport = "";
        problemItem = null;
        cancelRequested = false;
        windingDown = false;
        status = Status.IDLE;
        lastProgress = -1;
        progressSameTicks = 0;
        lastStallReason = "";
    }

    private void clearTaskState() {
        behind = false;
        behindWait = 0;
        foreignReport = "";
        flowStaged.clear();
        ownedPortItems.clear();
        ownedPortFluids.clear();
        flowPlacedThisSet.clear();
        flowLastPlaced.clear();
        spreadUsed.clear();
        flowStuckSince = -1L;
        flowDoneWave = 0;
        flowFirePending = false;
        flowHolding = false;
        flowPower = 0;
        flowPowerUntil = 0L;
        flowLastStart = Long.MIN_VALUE / 4;
        flowLastWaveAt = 0L;
        flowHost.setFlowPower(0);
    }

    // ---------------------------------------------------------------------------------------------
    // Tick
    // ---------------------------------------------------------------------------------------------

    /** One engine step with the engine's own settings. Extra ticks are harmless. */
    public void tick(List<MachineTarget> machines) {
        if (machines == null || machines.isEmpty()) {
            tickOffers(Collections.<Offer>emptyList());
            return;
        }
        List<Offer> offers = new ArrayList<Offer>(machines.size());
        for (MachineTarget target : machines) {
            if (target != null) {
                offers.add(new Offer(target, settings, redstonePowered));
            }
        }
        tickOffers(offers);
    }

    private final List<Offer> singleOffer = new ArrayList<Offer>(1);

    /** Hot-path variant for a bound engine that is offered exactly one machine slot. */
    public void tickOffer(Offer offer) {
        if (offer != null && offer.target != null && (present == null || present.isEmpty())) {
            present = Collections.singletonList(offer.target);
        }
        if (recipe == null || phase == Phase.IDLE) {
            return;
        }
        if (machine != null && offer != null && offer.target == machine) {
            activeSettings = offer.settings == null ? settings : offer.settings;
            activePowered = offer.redstonePowered;
            singleOffer.clear();
            singleOffer.add(offer);
            tickBound(singleOffer);
            return;
        }
        singleOffer.clear();
        if (offer != null) {
            singleOffer.add(offer);
        }
        tickOffers(singleOffer);
    }

    /**
     * One engine step with per-machine calculator settings. No world time is read here.
     */
    public void tickOffers(List<Offer> offersInput) {
        List<Offer> offers = offersInput == null ? Collections.<Offer>emptyList() : new ArrayList<Offer>(offersInput);
        if (offers.size() > 1) {
            Collections.sort(offers, PRIORITY_DESCENDING);
        }
        List<MachineTarget> seen = new ArrayList<MachineTarget>(offers.size());
        for (Offer offer : offers) {
            if (offer != null && offer.target != null) {
                seen.add(offer.target);
            }
        }
        present = seen;
        if (recipe == null || phase == Phase.IDLE) {
            tickIdleOffers(offers);
            return;
        }
        if (machine != null) {
            Offer matching = offerFor(offers, machine);
            if (matching != null) {
                if (matching.target != machine && !followMachine(matching.target)) {
                    status = Status.WAITING_MACHINE;
                    message = "Waiting for the machine to load";
                    return;
                }
                rememberPlace(matching);
                activeSettings = matching.settings == null ? settings : matching.settings;
                activePowered = matching.redstonePowered;
            } else if (safeAvailable(machine)) {
                if (missingOfferMeansUnloaded(machine)) {
                    // The machine/chunk is temporarily not offered (unloaded): do not touch it and
                    // do not give up the order; it resumes when the block exists again.
                    status = Status.WAITING_MACHINE;
                    message = "Waiting for the machine to load";
                    return;
                }
                // Every chunk is loaded but the front block is no longer offered: the block the
                // calculator faced is gone. Reconcile what we left by coordinates and stop.
                stopBoundGone();
                return;
            }
        }
        tickBound(offers);
    }

    /**
     * A chunk that was unloaded and loaded again has new tile entities. The old one still answers like a living
     * machine,
     * but what is taken from it stays in the real one. So go on with the machine that is offered now. False when it has
     * to wait: the new one is not ready yet or another order was faster.
     */
    private boolean followMachine(MachineTarget next) {
        if (behind) {
            if (machine.sharedClaim() != next.sharedClaim()) {
                // The chunk was loaded again: wait there until the other task is back as well.
                leaveBehind();
                machine.release(ownerKey);
                behind = true;
                behindWait = 0;
                restoredMachineId = safeId(next);
                machine = null;
                return true;
            }
            machine = next;
            return true;
        }
        Object owner = safeOwner(next);
        if (Objects.equals(owner, ownerKey) && Objects.equals(safeIdentity(machine), safeIdentity(next))) {
            return true;
        }
        if (!safeAvailable(machine) && !safeSalvageAfterGone(machine)) {
            return true; // broken, not unloaded: tickBound ends the task
        }
        if (!safeAvailable(next) || !safeClaim(next)) {
            return false;
        }
        Object claim = machine.sharedClaim();
        if (claim == null || claim != next.sharedClaim()) {
            // Only another block: to give back the same one would hand it to the task behind.
            try {
                machine.release(ownerKey);
            } catch (Throwable ignored) {
                SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
                // foreign machine
            }
            safeClaim(next);
        }
        machine = next;
        lastProgress = -1;
        progressSameTicks = 0;
        return true;
    }

    private void rememberPlace(Offer offer) {
        if (offer.x != Integer.MIN_VALUE) {
            machineX = offer.x;
            machineY = offer.y;
            machineZ = offer.z;
        }
    }

    private void forgetPlace() {
        machineX = Integer.MIN_VALUE;
        machineY = Integer.MIN_VALUE;
        machineZ = Integer.MIN_VALUE;
    }

    /** False when the calculator with this id was turned to another machine. */
    private boolean samePlace(Offer offer) {
        return machineX == Integer.MIN_VALUE || offer.x == Integer.MIN_VALUE
            || machineX == offer.x && machineY == offer.y && machineZ == offer.z;
    }

    private boolean missingOfferMeansUnloaded(MachineTarget target) {
        StructuredTarget structured = structuredOf(target);
        if (structured != null) {
            return !structured.fullyLoaded() || !structuredLedgerLoaded(structured);
        }
        return true;
    }

    private boolean structuredLedgerLoaded(StructuredTarget structured) {
        if (structured == null || structuredLedger.isEmpty()) {
            return true;
        }
        for (StructuredTarget.LedgerEntry entry : structuredLedger.entries) {
            if (entry != null && !structured.chunkLoadedAt(entry.x, entry.y, entry.z)) {
                return false;
            }
        }
        return true;
    }

    private void stopBoundGone() {
        if (safeSalvageAfterGone(machine)) {
            salvage(machine);
        } else if (structuredOf(machine) != null) {
            reconcileStructuredLedger(structuredOf(machine));
            takeAllStructuredLedger(structuredOf(machine));
        }
        releaseMachine();
        if (phase != Phase.STOPPING) {
            beginStop(
                Status.FAILED_MACHINE_GONE,
                Localized.key("scc_processing.msg.machine_gone", recipe.machineType()),
                null);
        }
        tickStopping();
    }

    private void tickBound(List<Offer> offers) {
        if (!waitingTools.isEmpty()) {
            waitingTools.clear();
        }
        if (behind && !tickBehind(offers)) {
            return;
        }
        seeBehind();
        tickOwned(offers);
        if (machine != null && !behind) {
            seeBehind();
            boolean allSent = phase == Phase.WAITING_OUTPUT && runsSent >= runsPlanned;
            MachineClaims.open(
                machine.sharedClaim(),
                ownerKey,
                allSent && seenBehind == null && !windingDown && !logicPaused && !flowRouted() && pipelineAllowed()
                    ? pileOf(recipe)
                    : null);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Two tasks in one machine without a lock
    // ---------------------------------------------------------------------------------------------

    private static final int BEHIND_WAIT_TICKS = 100;
    /** For a task ahead whose own part of the world stays unloaded. */
    private static final int BEHIND_GIVE_UP_TICKS = 1200;

    /** What has to be equal so that the ingredients of two tasks may lie in one pile; null when they never may. */
    private static Object pileOf(TaughtRecipe recipe) {
        if (!isSimpleRecipe(recipe) || recipe.output() == null
            || recipe.consumedPerRun()
                .size() != 1) {
            return null;
        }
        return Arrays.<Object>asList(
            recipe.machineType(),
            new ArrayList<Object>(
                recipe.consumedPerRun()
                    .entrySet()),
            recipe.output(),
            recipe.outputCount());
    }

    static boolean mayStartBehind(MachineTarget target, TaughtRecipe recipe) {
        try {
            return target != null && MachineClaims.mayJoin(target.sharedClaim(), pileOf(recipe));
        } catch (Throwable broken) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", broken);
            return false;
        }
    }

    /**
     * Starts a task whose ingredients go into a machine that still works for another one with the same recipe. False
     * when nothing fitted in; then nothing was taken either.
     */
    boolean startBehind(MachineTarget target, TaughtRecipe newRecipe, long amount) {
        if (!mayStartBehind(target, newRecipe) || !start(newRecipe, amount)) {
            return false;
        }
        Map.Entry<ItemKey, Long> one = newRecipe.consumedPerRun()
            .entrySet()
            .iterator()
            .next();
        ItemKey key = one.getKey();
        int perRun = (int) Math.min(
            Integer.MAX_VALUE,
            one.getValue()
                .longValue());
        int room = Math.max(0, maxStack(key) - safeCountIngredient(target, key));
        int want = (int) Math.min(runsPlanned, room / perRun) * perRun;
        int got = stackCount(extractQuietly(key, want));
        int placed = safeInsertIngredient(target, key, got - got % perRun);
        int odd = placed % perRun;
        if (odd > 0) {
            placed -= safeTakeIngredient(target, key, odd);
        }
        addPending(key, got - placed);
        if (placed < perRun || placed % perRun != 0
            || !MachineClaims.join(target.sharedClaim(), ownerKey, key, placed)) {
            addPending(key, safeTakeIngredient(target, key, placed));
            beginStop(Status.CANCELLED, "", null);
            tickStopping();
            return phase != Phase.IDLE;
        }
        machine = target;
        behind = true;
        runsSent = placed / perRun;
        addOwnerInput(key, placed);
        placedThisRun.clear();
        placedThisRun.put(key, Long.valueOf(placed));
        phase = Phase.WAITING_OUTPUT;
        status = Status.WAITING_BUSY;
        return true;
    }

    /** True when the machine is ours now and the task goes on as any other. */
    private boolean tickBehind(List<Offer> offers) {
        if (machine == null && !findBehind(offers)) {
            status = phase == Phase.STOPPING ? stoppingStatus() : Status.WAITING_MACHINE;
            return false;
        }
        if (!behind) {
            return true;
        }
        if (!safeAvailable(machine)) {
            leaveBehind();
            return true;
        }
        if (Objects.equals(safeOwner(machine), ownerKey)) {
            behind = false;
            foundAgain = true; // should nothing of ours be in there any more, the order goes on without it
            return true;
        }
        if (phase == Phase.STOPPING) {
            Map.Entry<ItemKey, Long> mine = ownedInputs.isEmpty() ? null
                : ownedInputs.entrySet()
                    .iterator()
                    .next();
            if (mine != null && safeCountIngredient(machine, mine.getKey()) >= mine.getValue()) {
                int taken = safeTakeIngredient(machine, mine.getKey(), (int) (long) mine.getValue());
                addPending(mine.getKey(), taken);
                subtractOwnerInput(mine.getKey(), taken);
                releaseMachine();
                return true;
            }
            // The machine works on ours already: it is given back when the machine is ours.
            status = stoppingStatus();
            return false;
        }
        status = Status.WAITING_BUSY;
        message = "";
        return false;
    }

    /** After loading: the other task has to come back first, or its results would be taken for ours. */
    private boolean findBehind(List<Offer> offers) {
        for (Offer offer : offers) {
            if (offer == null || offer.target == null
                || !safeAvailable(offer.target)
                || !restoredMachineId.equals(safeId(offer.target))
                || !samePlace(offer)) {
                continue;
            }
            Object owner = safeOwner(offer.target);
            if (owner == null || owner == MachineClaims.KEPT) {
                MachineClaims.keep(offer.target.sharedClaim());
                if (++behindWait < (onlyOursIn(offer.target) ? BEHIND_WAIT_TICKS : BEHIND_GIVE_UP_TICKS)) {
                    return false;
                }
                MachineClaims.giveUp(offer.target.sharedClaim());
                behind = false; // the other one was finished; the usual way takes the machine
                foundAgain = true;
                return true;
            }
            if (Objects.equals(owner, ownerKey)) {
                behind = false; // it became ours just before
                return true;
            }
            if (ownedInputs.isEmpty()) {
                return false;
            }
            Map.Entry<ItemKey, Long> mine = ownedInputs.entrySet()
                .iterator()
                .next();
            if (!MachineClaims
                .join(offer.target.sharedClaim(), ownerKey, mine.getKey(), (int) (long) mine.getValue())) {
                return false;
            }
            machine = offer.target;
            restoredMachineId = "";
            rememberPlace(offer);
            activeSettings = offer.settings == null ? settings : offer.settings;
            activePowered = offer.redstonePowered;
            return true;
        }
        return false;
    }

    /** False while the machine still holds work of the task that was ahead. */
    private boolean onlyOursIn(MachineTarget target) {
        if (ownedInputs.isEmpty() || recipe == null) {
            return true;
        }
        Map.Entry<ItemKey, Long> mine = ownedInputs.entrySet()
            .iterator()
            .next();
        long perRun = Math.max(1L, recipe.consumedPerRun(mine.getKey()));
        Integer made = safeOutputContents(target).get(recipe.output());
        long inside = safeCountIngredient(target, mine.getKey())
            + perRun * ((made == null ? 0L : made) / Math.max(1, recipe.outputCount()));
        return inside + (safeRunning(target) ? perRun : 0L) <= mine.getValue();
    }

    private void leaveBehind() {
        if (behind && machine != null) {
            MachineClaims.leave(machine.sharedClaim(), ownerKey);
        }
        behind = false;
    }

    private void seeBehind() {
        if (machine == null || behind) {
            return;
        }
        Object claim = machine.sharedClaim();
        MachineClaims.Behind other = MachineClaims.behind(claim);
        if (other != null && !Objects.equals(other.task, ownerKey)) {
            seenBehind = other;
            seenClaim = claim;
        } else if (claim == seenClaim || seenBehind != null && standsEmpty(machine)) {
            seenBehind = null; // it took its ingredients and went, or another machine stands here now
        }
    }

    private boolean standsEmpty(MachineTarget target) {
        try {
            return !target.running() && target.outputContents()
                .isEmpty()
                && target.storedItemContents()
                    .isEmpty();
        } catch (Throwable broken) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", broken);
            return false;
        }
    }

    /** What another task has waiting behind this one in the machine, or null. */
    private MachineClaims.Behind behindMe(MachineTarget target) {
        return target == null || behind || target != machine ? null : seenBehind;
    }

    private int notMine(MachineTarget target, ItemKey key) {
        MachineClaims.Behind other = behindMe(target);
        return other == null || !other.key.equals(key) ? 0
            : Math.min(other.count, Math.max(0, target.countIngredient(key)));
    }

    /** The machine has gone on to the ingredients of the task behind; what it does now is not our work. */
    private boolean worksForOther(MachineTarget target) {
        MachineClaims.Behind other = behindMe(target);
        return other != null && (target.countIngredient(other.key) < other.count
            || runsSent >= runsPlanned && mainOutputsTaken(runsSent));
    }

    private Map<ItemKey, Integer> onlyMine(MachineTarget target, Map<ItemKey, Integer> contents) {
        MachineClaims.Behind other = behindMe(target);
        if (other == null || !contents.containsKey(other.key)) {
            return contents;
        }
        Map<ItemKey, Integer> mine = new LinkedHashMap<ItemKey, Integer>(contents);
        int left = mine.get(other.key) - notMine(target, other.key);
        if (left > 0) {
            mine.put(other.key, left);
        } else {
            mine.remove(other.key);
        }
        return mine;
    }

    private void tickOwned(List<Offer> offers) {
        StructuredTarget bound = structuredOf(machine);
        if (bound != null && bound.replaced()) {
            unbindReplaced();
        } else
            if (bound != null && safeAvailable(machine) && (!bound.fullyLoaded() || !structuredLedgerLoaded(bound))) {
                // Nothing may be moved while a part is unloaded: what is remembered of it is a copy.
                message = Localized.key("scc_processing.refusal.chunk_unloaded");
                status = phase == Phase.STOPPING ? stoppingStatus() : classifyStall(message);
                return;
            }
        if (bound != null && safeAvailable(machine) && !bound.hasController()) {
            // The controller is gone; every remaining ledger entry is looked up by its
            // coordinates so items in the old buses and hatches still come back.
            stopBoundGone();
            return;
        }
        if (machine != null && !safeAvailable(machine)) {
            StructuredTarget gone = structuredOf(machine);
            if (gone != null && !structuredLedger.isEmpty()) {
                // The controller is gone, its buses are not: each entry is looked up in the world.
                reconcileStructuredLedger(gone);
                if (!takeAllStructuredLedger(gone)) {
                    // An entry lies in an unloaded chunk: keep the ledger and wait for it.
                    message = Localized.key("scc_processing.refusal.chunk_unloaded");
                    status = phase == Phase.STOPPING ? stoppingStatus() : classifyStall(message);
                    return;
                }
            }
            if (safeSalvageAfterGone(machine)) {
                salvage(machine);
            } else if (gone != null) {
                reconcileStructuredLedger(gone);
                takeAllStructuredLedger(gone);
            }
            releaseMachine();
            if (phase != Phase.STOPPING) {
                beginStop(
                    Status.FAILED_MACHINE_GONE,
                    Localized.key("scc_processing.msg.machine_gone", recipe.machineType()),
                    null);
            }
            tickStopping();
            return;
        }
        if (machine == null && !restoredMachineId.isEmpty()) {
            Offer rebound = null;
            for (Offer offer : offers) {
                if (offer == null || offer.target == null || !safeAvailable(offer.target)) {
                    continue;
                }
                if (restoredMachineId.equals(safeId(offer.target)) && samePlace(offer)
                    && (safeMatches(offer.target) || recoverableUnknownType(offer.target))) {
                    Object currentOwner = safeOwner(offer.target);
                    if (currentOwner == null || currentOwner == MachineClaims.KEPT
                        || Objects.equals(currentOwner, ownerKey)) {
                        if (safeClaim(offer.target)) {
                            rebound = offer;
                            break;
                        }
                    }
                }
            }
            if (rebound != null) {
                machine = rebound.target;
                rememberPlace(rebound);
                foundAgain = true;
                activeSettings = rebound.settings == null ? settings : rebound.settings;
                activePowered = rebound.redstonePowered;
                restoredMachineId = "";
                adoptLingering(machine);
            } else if (isStructuredStoppingPending()) {
                // Cancelling an order restored from NBT: wait with the ledger intact until the
                // multiblock chunk is loaded and the exact inputs can be taken back.
                status = stoppingStatus();
                message = Localized.key("scc_processing.refusal.chunk_unloaded");
                return;
            } else {
                // Unloaded chunk, or the machine is temporarily held by its own previous
                // engine; keep the order and wait instead of losing it. A cancel waits too:
                // what was put into the machine is still in there.
                status = phase == Phase.STOPPING && stopStatus == Status.CANCELLED ? Status.CANCELLING
                    : Status.WAITING_MACHINE;
                message = "Waiting for the machine to load";
                return;
            }
        }
        if (machine != null && lingeringMachineId != null && !lingeringMachineId.isEmpty()) {
            adoptLingering(machine);
        }
        if (phase != Phase.STOPPING && recipe != null && phase != Phase.IDLE) {
            tickFlow();
        }
        if (logicPaused && phase == Phase.PREPARE) {
            if (machine != null) {
                refreshOwnership(machine);
                collectOutputs(machine, true);
            }
            if (!pendingReturns.isEmpty() || !pendingFluidReturns.isEmpty()) {
                if (!flushPending()) {
                    status = Status.STORAGE_FULL;
                    return;
                }
            }
            status = Status.WAITING_MACHINE;
            message = "Paused by Logic Calculator";
            return;
        }
        switch (phase) {
            case PREPARE:
                tickPrepare(offers);
                break;
            case WAITING_OUTPUT:
                tickWaiting();
                break;
            case CLEANUP:
                tickCleanup();
                break;
            case STOPPING:
                tickStopping();
                break;
            default:
                break;
        }
    }

    /**
     * Idle calculator behavior (reports 53 and 154): pull finished output items when Pull is
     * enabled, and drain output tanks plus unused input fluids when Drain is enabled. An active
     * task, a busy/running machine or a machine owned by another calculator is never touched.
     */
    private void tickIdleOffers(List<Offer> offers) {
        if (offers == null || offers.isEmpty() || !flushPending()) {
            return;
        }
        for (Offer offer : offers) {
            if (offer == null || offer.target == null) {
                continue;
            }
            MachineTarget target = offer.target;
            if (!safeAvailable(target) || safeBusy(target) || safeRunning(target)) {
                continue;
            }
            Object owner = safeOwner(target);
            if (owner != null && !Objects.equals(owner, ownerKey)) {
                continue;
            }
            ProcessingSettings current = offer.settings == null ? settings : offer.settings;
            if (current == null) {
                continue;
            }
            boolean known = safeRecognised(target);
            boolean moved = false;
            if (known ? current.autoPull() : current.pullsFromAny()) {
                moved |= pullIdleOutputs(target);
            }
            if (known ? current.autoDrain() : current.drainsFromAny()) {
                moved |= drainIdleFluids(target);
            }
            if (moved && (!pendingReturns.isEmpty() || !pendingFluidReturns.isEmpty())) {
                flushPending();
            }
        }
    }

    private boolean pullIdleOutputs(MachineTarget target) {
        Map<ItemKey, Integer> outputs = safeOutputContents(target);
        if (outputs.isEmpty()) {
            return false;
        }
        boolean moved = false;
        for (Map.Entry<ItemKey, Integer> entry : outputs.entrySet()) {
            ItemKey key = entry.getKey();
            int remaining = entry.getValue() == null ? 0
                : entry.getValue()
                    .intValue();
            if (key == null || remaining <= 0) {
                continue;
            }
            while (remaining > 0) {
                int chunk = Math.min(remaining, maxStack(key));
                ItemStack offered = key.toStack(chunk);
                ItemStack simulated = insertStorage(offered, true);
                int accepted = chunk - stackCount(simulated);
                if (accepted <= 0) {
                    break;
                }
                int taken = safeTakeOutput(target, key, accepted);
                if (taken <= 0) {
                    break;
                }
                ItemStack leftover = insertStorage(key.toStack(taken), false);
                int leftoverCount = stackCount(leftover);
                if (leftoverCount > 0) {
                    addPending(key, leftoverCount);
                }
                moved = true;
                remaining -= taken;
                if (leftoverCount > 0) {
                    break;
                }
            }
        }
        return moved;
    }

    private boolean drainIdleFluids(MachineTarget target) {
        boolean moved = false;
        Map<FluidKey, Integer> outputFluids = safeOutputFluids(target);
        for (Map.Entry<FluidKey, Integer> entry : outputFluids.entrySet()) {
            moved |= drainIdleFluid(target, entry.getKey(), entry.getValue(), true);
        }
        Map<FluidKey, Integer> inputFluids = safeInputFluids(target);
        for (Map.Entry<FluidKey, Integer> entry : inputFluids.entrySet()) {
            moved |= drainIdleFluid(target, entry.getKey(), entry.getValue(), false);
        }
        return moved;
    }

    private boolean drainIdleFluid(MachineTarget target, FluidKey key, Integer amountValue, boolean output) {
        if (key == null || amountValue == null || amountValue.intValue() <= 0) {
            return false;
        }
        long amount = amountValue.intValue();
        long simulated;
        try {
            simulated = fluidStore.fill(key, amount, true);
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            simulated = 0L;
        }
        long accepted = Math.max(0L, Math.min(amount, simulated));
        if (accepted <= 0L) {
            return false;
        }
        int want = (int) Math.min(Integer.MAX_VALUE, accepted);
        int taken = output ? safeTakeOutputFluid(target, key, want) : safeTakeFluid(target, key, want);
        if (taken <= 0) {
            return false;
        }
        long filled;
        try {
            filled = fluidStore.fill(key, taken, false);
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            filled = 0L;
        }
        long moved = Math.max(0L, Math.min(taken, filled));
        if (moved < taken) {
            addPendingFluid(key, taken - moved);
        }
        return true;
    }

    private ItemStack insertStorage(ItemStack stack, boolean simulate) {
        try {
            return storage.insert(stack, simulate);
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return stack;
        }
    }

    private static int stackCount(ItemStack stack) {
        return stack == null ? 0 : Math.max(0, stack.stackSize);
    }

    private static final Comparator<Offer> PRIORITY_DESCENDING = new Comparator<Offer>() {

        @Override
        public int compare(Offer first, Offer second) {
            return Integer.compare(priorityOf(second), priorityOf(first));
        }
    };

    private static int priorityOf(Offer offer) {
        if (offer == null || offer.settings == null) {
            return 0;
        }
        return offer.settings.priority();
    }

    /**
     * The chunk was loaded again and the world has a new tile entity in this place. The order goes
     * on exactly as after a restart of the server: the ledger stays, the new object is claimed.
     */
    private boolean recoverableUnknownType(MachineTarget target) {
        if (structuredLedger.isEmpty() || !(target instanceof StructuredTarget)) {
            return false;
        }
        try {
            String type = target.machineType();
            return type == null || type.isEmpty();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return false;
        }
    }

    private void unbindReplaced() {
        String id = safeId(machine);
        try {
            machine.release(ownerKey);
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            // the old object is not used any more
        }
        machine = null;
        activeSettings = null;
        activePowered = false;
        restoredMachineId = id;
    }

    private Status stoppingStatus() {
        return stopStatus == Status.CANCELLED ? Status.CANCELLING : stopStatus;
    }

    private Offer offerFor(List<Offer> offers, MachineTarget target) {
        if (target == null || offers == null) {
            return null;
        }
        if (offers.size() == 1) {
            Offer only = offers.get(0);
            if (only == null || !samePlace(only)) {
                return null;
            }
            if (only.target == target) {
                return only;
            }
            if (only.target != null) {
                try {
                    String onlyId = target.id();
                    if (onlyId != null && !onlyId.isEmpty() && onlyId.equals(only.target.id())) {
                        return only;
                    }
                } catch (Throwable ignored) {
                    SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
                    // fall through to the full scan
                }
            }
            return null;
        }
        for (Offer offer : offers) {
            if (offer != null && offer.target == target) {
                return offer;
            }
        }
        String id = safeId(target);
        if (id.isEmpty()) {
            return null;
        }
        for (Offer offer : offers) {
            if (offer != null && offer.target != null && samePlace(offer) && id.equals(safeId(offer.target))) {
                return offer;
            }
        }
        return null;
    }

    private boolean reverseInsertEnabled() {
        ProcessingSettings current = currentSettings();
        return current != null && current.reverseInsert();
    }

    private ProcessingSettings currentSettings() {
        ProcessingSettings current = activeSettings != null ? activeSettings : settings;
        return current == null ? settings : current;
    }

    private boolean currentPowered() {
        return activeSettings != null ? activePowered : redstonePowered;
    }

    private ProcessingSettings.LockMode lockMode() {
        ProcessingSettings current = currentSettings();
        return current == null ? ProcessingSettings.LockMode.RESULT : current.lockMode();
    }

    /** Without a lock the machine is filled up: one stack of runs, or as much as it takes. */
    static final int UNLOCKED_RUNS = 64;

    private int batchSize() {
        ProcessingSettings current = currentSettings();
        int set = Math.max(1, current == null ? 1 : current.batchMultiplier());
        return pipelineAllowed() ? Math.max(set, UNLOCKED_RUNS) : set;
    }

    private boolean redstoneBlocks() {
        return lockMode() == ProcessingSettings.LockMode.REDSTONE && currentPowered();
    }

    private boolean pipelineAllowed() {
        if (flowLocks()) {
            return false;
        }
        ProcessingSettings.LockMode mode = lockMode();
        return mode == ProcessingSettings.LockMode.OFF
            || mode == ProcessingSettings.LockMode.REDSTONE && !currentPowered();
    }

    // ---------------------------------------------------------------------------------------------
    // Preparing a batch
    // ---------------------------------------------------------------------------------------------

    private void tickPrepare(List<Offer> offers) {
        if (machine != null) {
            refreshOwnership(machine);
            collectOutputs(machine, true);
            if (!pendingReturns.isEmpty() || !pendingFluidReturns.isEmpty()) {
                if (!flushPending()) {
                    status = Status.STORAGE_FULL;
                    message = storageFullMessage();
                    return;
                }
            }
        } else if (!pendingReturns.isEmpty() || !pendingFluidReturns.isEmpty()) {
            if (!flushPending()) {
                status = Status.STORAGE_FULL;
                message = storageFullMessage();
                return;
            }
        }
        if (windingDown) {
            runsPlanned = runsSent;
            if (mainOutputsTaken(runsSent)) {
                phase = Phase.CLEANUP;
                tickCleanup();
            } else {
                phase = Phase.WAITING_OUTPUT;
                status = Status.WAITING_OUTPUT;
            }
            return;
        }
        if (machine != null && redstoneBlocks()) {
            status = Status.WAITING_REDSTONE;
            message = "Redstone signal blocks the calculator";
            return;
        }
        if (flowRouted() && !flowGatePasses()) {
            return;
        }
        Set<MachineTarget> tried = null;
        ItemKey missingTool = null;
        String missingToolMessage = null;
        String foreignMessage = null;
        String stallMessage = null;
        boolean sawOtherFailure = false;
        while (true) {
            if (machine == null) {
                if (tried == null) {
                    tried = new HashSet<MachineTarget>();
                }
                boolean[] sawBusy = new boolean[1];
                boolean[] sawRedstone = new boolean[1];
                String[] refusal = new String[1];
                Offer picked = pick(offers, tried, sawBusy, refusal, sawRedstone);
                if (picked == null) {
                    if (missingTool != null) {
                        String missingText = missingToolMessage == null || missingToolMessage.trim()
                            .isEmpty() ? Localized.key("scc_processing.msg.missing_tool", describe(missingTool))
                                : missingToolMessage;
                        beginStop(Status.FAILED_NO_TOOL, missingText, missingTool);
                        tickStopping();
                    } else if (foreignMessage != null && !sawOtherFailure) {
                        status = Status.WAITING_FOREIGN;
                        message = foreignMessage;
                    } else if (sawRedstone[0] && refusal[0] == null && tried.isEmpty()) {
                        status = Status.WAITING_REDSTONE;
                        message = "Redstone signal blocks the calculator";
                    } else if (!tried.isEmpty()) {
                        status = Status.MACHINE_FULL;
                        message = "";
                    } else if (stallMessage != null) {
                        status = classifyStall(stallMessage);
                        message = stallMessage;
                    } else if (refusal[0] != null) {
                        beginStop(Status.FAILED_IMPOSSIBLE, refusal[0], null);
                        tickStopping();
                    } else {
                        status = sawBusy[0] ? Status.WAITING_BUSY : Status.WAITING_MACHINE;
                        message = "";
                    }
                    return;
                }
                machine = picked.target;
                forgetPlace();
                rememberPlace(picked);
                activeSettings = picked.settings == null ? settings : picked.settings;
                activePowered = picked.redstonePowered;
                restoredMachineId = "";
                adoptLingering(machine);
            }
            Prep prep = prepareBatch(machine);
            if (prep.result == PrepResult.OK) {
                flowAfterSetPlaced();
                phase = Phase.WAITING_OUTPUT;
                status = Status.WAITING_OUTPUT;
                message = "";
                lastProgress = -1;
                progressSameTicks = 0;
                lastStallReason = "";
                return;
            }
            if (prep.result == PrepResult.STORAGE) {
                status = Status.STORAGE_FULL;
                message = storageFullMessage();
                return;
            }
            if (prep.result == PrepResult.STALLED) {
                String reason = prep.message == null || prep.message.trim()
                    .isEmpty() ? "Machine stopped" : prep.message;
                status = classifyStall(reason);
                message = reason;
                return;
            }
            if (prep.result == PrepResult.FOREIGN) {
                foreignMessage = prep.message == null ? "" : prep.message;
                foreignReport = foreignMessage;
                if (runsSent > 0 || hasLoadedWork()) {
                    status = Status.WAITING_FOREIGN;
                    message = foreignMessage;
                    return;
                }
                if (tried == null) {
                    tried = new HashSet<MachineTarget>();
                }
                machine = releaseAndTryAgain(machine, tried);
                if (!pendingReturns.isEmpty() && !flushPending()) {
                    status = Status.STORAGE_FULL;
                    message = storageFullMessage();
                    return;
                }
                continue;
            }
            if (prep.result == PrepResult.BUSY) {
                if (runsSent > 0 || hasLoadedWork()) {
                    status = Status.WAITING_BUSY;
                    message = "";
                    return;
                }
                releaseMachine();
                status = Status.WAITING_BUSY;
                message = "";
                return;
            }
            if (prep.result == PrepResult.FULL) {
                if (runsSent > 0 || hasLoadedWork()) {
                    status = Status.MACHINE_FULL;
                    message = "";
                    return;
                }
                MachineTarget failed = machine;
                releaseMachine();
                if (tried == null) {
                    tried = new HashSet<MachineTarget>();
                }
                if (failed != null) {
                    tried.add(failed);
                }
                sawOtherFailure = true;
                if (!pendingReturns.isEmpty() || !pendingFluidReturns.isEmpty()) {
                    if (!flushPending()) {
                        status = Status.STORAGE_FULL;
                        message = storageFullMessage();
                        return;
                    }
                }
                continue;
            }
            if (prep.result == PrepResult.MISSING_TOOL) {
                if (runsSent > 0 && (hasLoadedWork() || !mainOutputsTaken(runsSent))) {
                    // A tool for a later batch went missing while this task already owns a
                    // machine; keep the order and report instead of losing what is loaded.
                    status = Status.WAITING_STALLED;
                    message = prep.message == null ? "" : prep.message;
                    layDownTools(machine);
                    return;
                }
                missingTool = prep.item;
                missingToolMessage = prep.message;
                MachineTarget failed = machine;
                // what is ours in there goes back before the machine is given up
                recoverOwnedAndCheckEmpty(machine);
                releaseMachine();
                if (tried == null) {
                    tried = new HashSet<MachineTarget>();
                }
                if (failed != null) {
                    tried.add(failed);
                }
                if (!pendingReturns.isEmpty() || !pendingFluidReturns.isEmpty()) {
                    if (!flushPending()) {
                        status = Status.STORAGE_FULL;
                        message = storageFullMessage();
                        return;
                    }
                }
                continue;
            }
            if (prep.result == PrepResult.NO_SEED) {
                beginStop(Status.FAILED_NO_SEED, prep.message, prep.item);
                tickStopping();
                return;
            }
            if (prep.result == PrepResult.MISSING_INGREDIENT) {
                beginStop(Status.FAILED_MISSING, prep.message, prep.item);
                tickStopping();
                return;
            }
            if (prep.result == PrepResult.MISSING_FLUID) {
                beginStop(Status.FAILED_MISSING_FLUID, prep.message, null);
                tickStopping();
                return;
            }
            if (prep.result == PrepResult.IMPOSSIBLE) {
                beginStop(
                    Status.FAILED_IMPOSSIBLE,
                    prep.message == null || prep.message.isEmpty() ? Localized.key("scc_processing.msg.machine_refused")
                        : prep.message,
                    prep.item);
                tickStopping();
                return;
            }
            beginStop(
                Status.FAILED,
                prep.message == null || prep.message.isEmpty() ? Localized.key("scc_processing.msg.machine_refused")
                    : prep.message,
                prep.item);
            tickStopping();
            return;
        }
    }

    private MachineTarget releaseAndTryAgain(MachineTarget failed, Set<MachineTarget> tried) {
        MachineTarget old = machine;
        releaseMachine();
        if (old != null) {
            tried.add(old);
        }
        return null;
    }

    private boolean hasLoadedWork() {
        return ownedInputsCount() > 0 || ownedFluidsCount() > 0
            || outputTakenUnits > 0
            || pendingMainFluidUnits > 0L
            || fluidOutputFlushedUnits > 0L
            || !ownedTools.isEmpty()
            || insertedSpecial != null;
    }

    private Offer pick(List<Offer> offers, Set<MachineTarget> tried, boolean[] sawBusy, String[] refusal,
        boolean[] sawRedstone) {
        if (offers == null) {
            return null;
        }
        for (Offer offer : offers) {
            if (offer == null || offer.target == null) {
                continue;
            }
            MachineTarget candidate = offer.target;
            if (tried.contains(candidate)) {
                continue;
            }
            if (!safeMatches(candidate)) {
                continue;
            }
            ProcessingSettings offerSettings = offer.settings == null ? settings : offer.settings;
            if (offerSettings.lockMode() == ProcessingSettings.LockMode.REDSTONE && offer.redstonePowered) {
                if (sawRedstone != null) {
                    sawRedstone[0] = true;
                }
                continue;
            }
            Object current = safeOwner(candidate);
            if (current != null && !Objects.equals(current, ownerKey)) {
                continue;
            }
            if (!safeAvailable(candidate)) {
                String unavailable = safeRefusal(candidate);
                if (unavailable != null && refusal != null && refusal[0] == null) {
                    refusal[0] = unavailable;
                }
                continue;
            }
            if (safeBusy(candidate)) {
                sawBusy[0] = true;
                continue;
            }
            String rejected = safeRefusal(candidate);
            if (rejected != null) {
                if (refusal != null && refusal[0] == null) {
                    refusal[0] = rejected;
                }
                continue;
            }
            if (!safeClaim(candidate)) {
                continue;
            }
            return offer;
        }
        return null;
    }

    private Prep prepareBatch(MachineTarget target) {
        refreshOwnership(target);
        if (safeBusy(target)) {
            return Prep.of(PrepResult.BUSY);
        }
        boolean useGhost = usesGhostCircuit(target);
        Set<ItemKey> requiredTools = requiredToolKeys(target, useGhost);
        ItemKey desiredSpecial = safeHasSpecialSlot(target) ? recipe.specialItem() : null;
        String foreign = foreignSummary(target, requiredTools, desiredSpecial);
        if (foreign != null) {
            foreignReport = foreign;
            return Prep.missing(PrepResult.FOREIGN, null, 0L, foreign);
        }
        String refusal = safeRefusal(target);
        if (refusal != null) {
            if (runsSent > 0 || hasLoadedWork()) {
                return Prep.missing(PrepResult.STALLED, null, 0L, refusal);
            }
            return Prep.missing(PrepResult.IMPOSSIBLE, null, 0L, refusal);
        }
        Prep cleanup = cleanupOurs(target, requiredTools, desiredSpecial);
        if (cleanup != null) {
            return cleanup;
        }
        if (target instanceof StructuredTarget && !safeHasSpecialSlot(target)) {
            return prepareStructuredBatch((StructuredTarget) target, target, useGhost, requiredTools);
        }
        String begin = safeBeginRecipe(target, recipe);
        if (begin != null) {
            return runsSent > 0 || hasLoadedWork() ? Prep.missing(PrepResult.STALLED, null, 0L, begin)
                : Prep.missing(PrepResult.IMPOSSIBLE, null, 0L, begin);
        }
        useGhost = usesGhostCircuit(target);
        requiredTools = requiredToolKeys(target, useGhost);
        String ghostFailure = prepareGhostCircuit(target, useGhost);
        if (ghostFailure != null) {
            return Prep.missing(PrepResult.IMPOSSIBLE, null, 0L, ghostFailure);
        }

        ItemKey lacking = lackingTool(target, requiredTools, desiredSpecial);
        if (lacking != null) {
            return Prep.missing(
                PrepResult.MISSING_TOOL,
                lacking,
                1L,
                lacking.equals(desiredSpecial) ? "Missing special item: " + describe(lacking)
                    : missingToolMessage(lacking, useGhost));
        }

        List<ItemKey> addedTools = null;
        ItemKey addedSpecial = null;
        if (desiredSpecial != null && safeHasSpecialSlot(target)) {
            ItemKey current = safeSpecialSlotItem(target);
            if (!desiredSpecial.equals(current)) {
                if (current != null) {
                    if (current.equals(insertedSpecial)) {
                        int stale = safeTakeSpecialItem(target, current, Integer.MAX_VALUE);
                        if (stale > 0) {
                            addPending(current, stale);
                        }
                        if (current.equals(insertedSpecial) && safeSpecialSlotItem(target) == null) {
                            insertedSpecial = null;
                        }
                    } else {
                        return Prep.missing(
                            PrepResult.FOREIGN,
                            current,
                            1L,
                            "Foreign item in special slot: " + describe(current));
                    }
                    current = safeSpecialSlotItem(target);
                }
                if (!desiredSpecial.equals(current)) {
                    ItemStack got = extractQuietly(desiredSpecial, 1);
                    int moved = got == null ? 0 : got.stackSize;
                    if (moved < 1) {
                        prependMissingSpecial(desiredSpecial, moved);
                        rollbackSetup(target, addedTools, addedSpecial);
                        return Prep.missing(
                            PrepResult.MISSING_TOOL,
                            desiredSpecial,
                            1L,
                            "Missing special item: " + describe(desiredSpecial));
                    }
                    int accepted = safeInsertSpecialItem(target, desiredSpecial, moved);
                    if (accepted < moved) {
                        if (accepted > 0) {
                            int back = safeTakeSpecialItem(target, desiredSpecial, accepted);
                            addPending(desiredSpecial, back);
                        }
                        addPending(desiredSpecial, moved - accepted);
                        rollbackSetup(target, addedTools, addedSpecial);
                        return Prep.of(PrepResult.FULL);
                    }
                    addedSpecial = desiredSpecial;
                    insertedSpecial = desiredSpecial;
                }
            }
        }
        for (ItemKey key : requiredTools) {
            int have = safeCountTool(target, key);
            if (have > 0) {
                long owned = ownedTools.get(key) == null ? 0L
                    : ownedTools.get(key)
                        .longValue();
                if (owned <= 0L && have > 1) {
                    // foreign extra tool copy: reported by foreignSummary before, defensive
                    rollbackSetup(target, addedTools, addedSpecial);
                    return Prep.missing(
                        PrepResult.FOREIGN,
                        key,
                        have - 1,
                        "Foreign extra tool in machine: " + (have - 1) + "x " + describe(key));
                }
                continue;
            }
            ItemStack got = extractQuietly(key, 1);
            int moved = got == null ? 0 : got.stackSize;
            if (moved < 1) {
                rollbackSetup(target, addedTools, addedSpecial);
                return Prep.missing(PrepResult.MISSING_TOOL, key, 1L, missingToolMessage(key, useGhost));
            }
            int accepted = safeInsertTool(target, key, 1);
            if (accepted < moved) {
                if (accepted > 0) {
                    int back = safeTakeTool(target, key, accepted);
                    addPending(key, back);
                }
                addPending(key, moved - accepted);
                rollbackSetup(target, addedTools, addedSpecial);
                return Prep.of(PrepResult.FULL);
            }
            if (addedTools == null) {
                addedTools = new ArrayList<ItemKey>();
            }
            addedTools.add(key);
            addOwnerTool(key, 1L);
            if (key.equals(recipe.circuit()) && !useGhost) {
                insertedCircuits.add(key);
            }
        }

        long remainingPlanned = runsPlanned - runsSent;
        if (remainingPlanned <= 0L) {
            rollbackSetup(target, addedTools, addedSpecial);
            return Prep.of(PrepResult.FULL);
        }
        if (flowRouted()) {
            return prepareFlowBatch(target, addedTools, addedSpecial, remainingPlanned);
        }
        int want = (int) Math.min(Math.max(1, batchSize()), Math.min(Integer.MAX_VALUE, remainingPlanned));
        if (want == 1 && recipe.fluidIngredients()
            .isEmpty()
            && !recipe.selfConsuming()
            && recipe.consumedPerRun()
                .size() == 1) {
            Map.Entry<ItemKey, Long> only = recipe.consumedPerRun()
                .entrySet()
                .iterator()
                .next();
            ItemKey key = only.getKey();
            long needLong = only.getValue() == null ? 0L
                : only.getValue()
                    .longValue();
            if (key != null && needLong > 0L) {
                int need = (int) Math.min(Integer.MAX_VALUE, needLong);
                ItemStack got = extractQuietly(key, need);
                int moved = got == null ? 0 : Math.min(got.stackSize, need);
                if (moved < need) {
                    if (moved > 0) {
                        addPending(key, moved);
                    }
                    rollbackSetup(target, addedTools, addedSpecial);
                    return Prep.missing(
                        PrepResult.MISSING_INGREDIENT,
                        key,
                        need - moved,
                        Localized
                            .key("scc_processing.msg.missing_item_count", Long.valueOf(need - moved), describe(key)));
                }
                int accepted = insertIngredientFully(target, key, moved);
                if (accepted < moved) {
                    addPending(key, moved - accepted);
                    if (accepted > 0) {
                        int back = safeTakeIngredient(target, key, accepted);
                        if (back < accepted) {
                            addOwnerInput(key, accepted - back);
                        }
                        if (back > 0) {
                            addPending(key, back);
                        }
                    }
                    rollbackSetup(target, addedTools, addedSpecial);
                    return Prep.of(PrepResult.FULL);
                }
                addOwnerInput(key, accepted);
                placedThisRun.clear();
                placedThisRun.put(key, Long.valueOf(accepted));
                placedFluidsThisRun.clear();
                runOutputTaken = 0L;
                runsSent++;
                return Prep.ok();
            }
        }
        int loaded = 0;
        Map<ItemKey, Long> batchItems = null;
        Map<FluidKey, Long> batchFluids = null;
        for (int i = 0; i < want; i++) {
            if (recipe.selfConsuming()) {
                long seedNeed = recipe.seedPerRun();
                long available = safeStorageCount(recipe.output());
                if (available < seedNeed) {
                    if (loaded == 0) {
                        rollbackSetup(target, addedTools, addedSpecial);
                        return Prep.missing(
                            PrepResult.NO_SEED,
                            recipe.output(),
                            seedNeed - available,
                            Localized.key("scc_processing.msg.needs_seed", describe(recipe.output())));
                    }
                    break;
                }
            }
            Map<ItemKey, Long> runItems = null;
            Map<FluidKey, Long> runFluids = null;
            Prep runFailure = null;
            for (RecipeFluid fluid : recipe.fluidIngredients()) {
                FluidKey fluidKey = fluid.fluid();
                int need = fluid.amount();
                long drained = drainFluid(fluidKey, need);
                if (drained < need) {
                    if (drained > 0L) {
                        addPendingFluid(fluidKey, drained);
                    }
                    rollbackRun(target, runItems, runFluids);
                    runFailure = Prep.missing(
                        PrepResult.MISSING_FLUID,
                        null,
                        need - drained,
                        Localized.key("scc_processing.msg.missing_fluid", describeFluid(fluidKey)));
                    break;
                }
                int accepted = insertFluidFully(target, fluidKey, need);
                if (accepted > 0) {
                    if (runFluids == null) {
                        runFluids = new LinkedHashMap<FluidKey, Long>();
                    }
                    runFluids.put(fluidKey, Long.valueOf(accepted));
                }
                if (accepted < need) {
                    if (need - accepted > 0) {
                        addPendingFluid(fluidKey, need - accepted);
                    }
                    rollbackRun(target, runItems, runFluids);
                    runFailure = Prep.of(PrepResult.FULL);
                    break;
                }
            }
            if (runFailure == null) {
                List<Map.Entry<ItemKey, Long>> consumed = new ArrayList<Map.Entry<ItemKey, Long>>(
                    recipe.consumedPerRun()
                        .entrySet());
                if (recipe.reversed() || reverseInsertEnabled()) {
                    Collections.reverse(consumed);
                }
                for (Map.Entry<ItemKey, Long> entry : consumed) {
                    ItemKey key = entry.getKey();
                    long needLong = entry.getValue() == null ? 0L
                        : entry.getValue()
                            .longValue();
                    if (needLong <= 0L) {
                        continue;
                    }
                    int need = (int) Math.min(Integer.MAX_VALUE, needLong);
                    ItemStack got = extractQuietly(key, need);
                    int moved = got == null ? 0 : Math.min(got.stackSize, need);
                    if (moved < need) {
                        if (moved > 0) {
                            addPending(key, moved);
                        }
                        rollbackRun(target, runItems, runFluids);
                        if (recipe.selfConsuming() && key.equals(recipe.output())) {
                            runFailure = Prep.missing(
                                PrepResult.NO_SEED,
                                key,
                                need - moved,
                                Localized.key("scc_processing.msg.needs_seed", describe(key)));
                        } else {
                            runFailure = Prep.missing(
                                PrepResult.MISSING_INGREDIENT,
                                key,
                                need - moved,
                                Localized.key(
                                    "scc_processing.msg.missing_item_count",
                                    Long.valueOf(need - moved),
                                    describe(key)));
                        }
                        break;
                    }
                    int accepted = insertIngredientFully(target, key, moved);
                    if (accepted > 0) {
                        if (runItems == null) {
                            runItems = new LinkedHashMap<ItemKey, Long>();
                        }
                        runItems.put(key, Long.valueOf(accepted));
                    }
                    if (accepted < moved) {
                        if (moved - accepted > 0) {
                            addPending(key, moved - accepted);
                        }
                        rollbackRun(target, runItems, runFluids);
                        runFailure = Prep.of(PrepResult.FULL);
                        break;
                    }
                }
            }
            if (runFailure != null) {
                if (loaded == 0) {
                    rollbackSetup(target, addedTools, addedSpecial);
                    return runFailure;
                }
                // A full machine or a later run whose material ran out ends the set early;
                // the loaded runs still proceed and nothing already accepted is lost.
                break;
            }
            loaded++;
            runsSent++;
            if (runItems != null) {
                if (batchItems == null) {
                    batchItems = new LinkedHashMap<ItemKey, Long>();
                }
                for (Map.Entry<ItemKey, Long> entry : runItems.entrySet()) {
                    addOwnerInput(
                        entry.getKey(),
                        entry.getValue()
                            .longValue());
                    Long current = batchItems.get(entry.getKey());
                    batchItems.put(
                        entry.getKey(),
                        Long.valueOf(
                            (current == null ? 0L : current.longValue()) + entry.getValue()
                                .longValue()));
                }
            }
            if (runFluids != null) {
                if (batchFluids == null) {
                    batchFluids = new LinkedHashMap<FluidKey, Long>();
                }
                for (Map.Entry<FluidKey, Long> entry : runFluids.entrySet()) {
                    addOwnerFluid(
                        entry.getKey(),
                        entry.getValue()
                            .longValue());
                    Long current = batchFluids.get(entry.getKey());
                    batchFluids.put(
                        entry.getKey(),
                        Long.valueOf(
                            (current == null ? 0L : current.longValue()) + entry.getValue()
                                .longValue()));
                }
            }
        }
        if (loaded == 0) {
            rollbackSetup(target, addedTools, addedSpecial);
            return Prep.of(PrepResult.FULL);
        }
        placedThisRun.clear();
        if (batchItems != null) {
            placedThisRun.putAll(batchItems);
        }
        placedFluidsThisRun.clear();
        if (batchFluids != null) {
            placedFluidsThisRun.putAll(batchFluids);
        }
        runOutputTaken = 0L;
        return Prep.ok();
    }

    /**
     * Places one set of a routed recipe: every ingredient follows its own target, slot and
     * wave, fluids follow their target, and the per-recipe batch cap limits the runs loaded at
     * once. Nothing is lost: what cannot be placed comes straight back to storage.
     */
    private Prep prepareFlowBatch(MachineTarget target, List<ItemKey> addedTools, ItemKey addedSpecial,
        long remainingPlanned) {
        RecipeFlow flow = flow();
        int cap = flowBatchLimit();
        int want = cap > 0 ? (int) Math.min(cap, Math.min(Integer.MAX_VALUE, remainingPlanned))
            : (int) Math.min(Math.max(1, batchSize()), Math.min(Integer.MAX_VALUE, remainingPlanned));
        spreadUsed.clear();
        int loaded = 0;
        Map<ItemKey, Long> batchItems = null;
        Map<FluidKey, Long> batchFluids = null;
        for (int run = 0; run < want; run++) {
            if (recipe.selfConsuming()) {
                long seedNeed = recipe.seedPerRun();
                long available = safeStorageCount(recipe.output());
                if (available < seedNeed) {
                    if (loaded == 0) {
                        rollbackSetup(target, addedTools, addedSpecial);
                        return Prep.missing(
                            PrepResult.NO_SEED,
                            recipe.output(),
                            seedNeed - available,
                            Localized.key("scc_processing.msg.needs_seed", describe(recipe.output())));
                    }
                    break;
                }
            }
            Map<ItemKey, Long> runItems = null;
            Map<FluidKey, Long> runFluids = null;
            List<PortPlacement> runPorts = new ArrayList<PortPlacement>();
            List<StagedItem> runStaged = new ArrayList<StagedItem>();
            List<PlacedItem> runPlaced = new ArrayList<PlacedItem>();
            Prep runFailure = null;
            List<RecipeFluid> fluidList = recipe.fluidIngredients();
            for (int fi = 0; fi < fluidList.size() && runFailure == null; fi++) {
                RecipeFluid fluid = fluidList.get(fi);
                FluidKey fluidKey = fluid.fluid();
                int need = fluid.amount();
                long drained = drainFluid(fluidKey, need);
                if (drained < need) {
                    if (drained > 0L) {
                        addPendingFluid(fluidKey, drained);
                    }
                    runFailure = Prep.missing(
                        PrepResult.MISSING_FLUID,
                        null,
                        need - drained,
                        Localized.key("scc_processing.msg.missing_fluid", describeFluid(fluidKey)));
                    break;
                }
                int fluidTarget = flow.fluidTarget(fi);
                int accepted;
                if (fluidTarget > 0) {
                    accepted = flowHost.fillPortFluid(fluidTarget - 1, fluidKey, need, false);
                    if (accepted > 0) {
                        runPorts.add(new PortPlacement(fluidTarget - 1, fluidKey, accepted));
                    }
                } else {
                    accepted = insertFluidFully(target, fluidKey, need);
                    if (accepted > 0) {
                        if (runFluids == null) {
                            runFluids = new LinkedHashMap<FluidKey, Long>();
                        }
                        runFluids.put(fluidKey, Long.valueOf(accepted));
                    }
                }
                if (accepted < need) {
                    if (need - accepted > 0) {
                        addPendingFluid(fluidKey, need - accepted);
                    }
                    runFailure = Prep.of(PrepResult.FULL);
                    break;
                }
            }
            if (runFailure == null) {
                List<RecipeIngredient> ingredients = recipe.ingredients();
                List<Integer> order = new ArrayList<Integer>();
                for (int i = 0; i < ingredients.size(); i++) {
                    RecipeIngredient ingredient = ingredients.get(i);
                    if (ingredient != null && !ingredient.isTool()) {
                        order.add(Integer.valueOf(i));
                    }
                }
                if (recipe.reversed() || reverseInsertEnabled()) {
                    Collections.reverse(order);
                }
                for (Integer index : order) {
                    RecipeIngredient ingredient = ingredients.get(index.intValue());
                    ItemKey key = ingredient.item();
                    int need = ingredient.count();
                    ItemStack got = extractQuietly(key, need);
                    int moved = got == null ? 0 : Math.min(got.stackSize, need);
                    if (moved < need) {
                        if (moved > 0) {
                            addPending(key, moved);
                        }
                        runFailure = recipe.selfConsuming() && key.equals(recipe.output())
                            ? Prep.missing(
                                PrepResult.NO_SEED,
                                key,
                                need - moved,
                                Localized.key("scc_processing.msg.needs_seed", describe(key)))
                            : Prep.missing(
                                PrepResult.MISSING_INGREDIENT,
                                key,
                                need - moved,
                                Localized.key(
                                    "scc_processing.msg.missing_item_count",
                                    Long.valueOf(need - moved),
                                    describe(key)));
                        break;
                    }
                    RecipeFlow.Route route = flow.route(index.intValue());
                    int accepted;
                    if (route.wave() > 0) {
                        runStaged.add(new StagedItem(key, moved, route));
                        accepted = moved;
                    } else {
                        accepted = flowInsertInto(route.target(), route.slot(), key, moved, runPlaced, runPorts);
                        if (accepted > 0 && route.target() == RecipeFlow.TARGET_MACHINE) {
                            if (runItems == null) {
                                runItems = new LinkedHashMap<ItemKey, Long>();
                            }
                            Long current = runItems.get(key);
                            runItems.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + accepted));
                        }
                    }
                    if (accepted < moved) {
                        if (moved - accepted > 0) {
                            addPending(key, moved - accepted);
                        }
                        runFailure = Prep.of(PrepResult.FULL);
                        break;
                    }
                }
            }
            if (runFailure != null) {
                if (runItems != null) {
                    for (Map.Entry<ItemKey, Long> entry : runItems.entrySet()) {
                        int back = safeTakeIngredient(target, entry.getKey(), toInt(entry.getValue()));
                        if (back > 0) {
                            addPending(entry.getKey(), back);
                        }
                    }
                }
                if (runFluids != null) {
                    for (Map.Entry<FluidKey, Long> entry : runFluids.entrySet()) {
                        int back = safeTakeFluid(target, entry.getKey(), toInt(entry.getValue()));
                        if (back > 0) {
                            addPendingFluid(entry.getKey(), back);
                        }
                    }
                }
                rollbackPortPlacements(runPorts);
                if (loaded == 0) {
                    rollbackSetup(target, addedTools, addedSpecial);
                    return runFailure;
                }
                break;
            }
            if (runItems != null) {
                if (batchItems == null) {
                    batchItems = new LinkedHashMap<ItemKey, Long>();
                }
                for (Map.Entry<ItemKey, Long> entry : runItems.entrySet()) {
                    addOwnerInput(
                        entry.getKey(),
                        entry.getValue()
                            .longValue());
                    Long current = batchItems.get(entry.getKey());
                    batchItems.put(
                        entry.getKey(),
                        Long.valueOf(
                            (current == null ? 0L : current.longValue()) + entry.getValue()
                                .longValue()));
                }
            }
            if (runFluids != null) {
                if (batchFluids == null) {
                    batchFluids = new LinkedHashMap<FluidKey, Long>();
                }
                for (Map.Entry<FluidKey, Long> entry : runFluids.entrySet()) {
                    addOwnerFluid(
                        entry.getKey(),
                        entry.getValue()
                            .longValue());
                    Long current = batchFluids.get(entry.getKey());
                    batchFluids.put(
                        entry.getKey(),
                        Long.valueOf(
                            (current == null ? 0L : current.longValue()) + entry.getValue()
                                .longValue()));
                }
            }
            addPortOwned(runPorts);
            flowStaged.addAll(runStaged);
            flowPlacedThisSet.addAll(runPlaced);
            loaded++;
            runsSent++;
        }
        if (loaded == 0) {
            rollbackSetup(target, addedTools, addedSpecial);
            return Prep.of(PrepResult.FULL);
        }
        placedThisRun.clear();
        if (batchItems != null) {
            placedThisRun.putAll(batchItems);
        }
        placedFluidsThisRun.clear();
        if (batchFluids != null) {
            placedFluidsThisRun.putAll(batchFluids);
        }
        runOutputTaken = 0L;
        return Prep.ok();
    }

    private static int toInt(Long value) {
        return value == null ? 0 : (int) Math.min(Integer.MAX_VALUE, value.longValue());
    }

    /**
     * One structured multiblock round: all stock, fluids, buses and hatches are checked before
     * anything moves, then placed into their exact parts with all-or-nothing rollback and an
     * exact ledger entry for every bus/hatch.
     */
    private Prep prepareStructuredBatch(StructuredTarget structured, MachineTarget target, boolean useGhost,
        Set<ItemKey> requiredTools) {
        if (safeBusy(target)) {
            return Prep.of(PrepResult.BUSY);
        }
        int requiredMode = structured.requiredMachineMode(recipe);
        if (requiredMode >= 0 && structured.currentMachineMode() != requiredMode) {
            String modeName = structured.machineModeName(requiredMode);
            if (!structured.supportsMachineModeSwitch()) {
                return Prep.missing(
                    PrepResult.IMPOSSIBLE,
                    null,
                    0L,
                    Localized.key("scc_processing.refusal.needs_mode", modeName));
            }
            if (!savedMachineMode || !safeId(target).equals(savedMachineModeMachineId)) {
                savedMachineMode = true;
                savedMachineModeMachineId = safeId(target);
                savedMachineModeValue = structured.currentMachineMode();
            }
            if (!structured.applyMachineMode(requiredMode)) {
                return Prep.missing(
                    PrepResult.STALLED,
                    null,
                    0L,
                    Localized.key("scc_processing.refusal.needs_mode", modeName));
            }
        }
        long remainingPlanned = runsPlanned - runsSent;
        if (remainingPlanned <= 0L) {
            return Prep.of(PrepResult.FULL);
        }
        // Unlocked it is filled up to what the machine does at once; locked it gets the batch of the window.
        ProcessingSettings current = currentSettings();
        long most = pipelineAllowed() ? Long.MAX_VALUE : Math.max(1, current == null ? 1 : current.batchMultiplier());
        long parallel = Math.max(1L, structured.structuredParallel(recipe));
        int want = (int) Math.min(Integer.MAX_VALUE, Math.min(remainingPlanned, Math.min(parallel, most)));
        StructuredTarget.RoundPlan plan = structured.planStructured(recipe, want, useGhost, requiredTools);
        if (plan == null) {
            return Prep.missing(PrepResult.IMPOSSIBLE, null, 0L, Localized.key("scc_processing.msg.machine_refused"));
        }
        if (plan.refusal != null) {
            if (!plan.structural) {
                return Prep.missing(PrepResult.STALLED, null, 0L, plan.refusal);
            }
            return runsSent > 0 || hasLoadedWork() ? Prep.missing(PrepResult.STALLED, null, 0L, plan.refusal)
                : Prep.missing(PrepResult.IMPOSSIBLE, null, 0L, plan.refusal);
        }
        if (plan.runs <= 0) {
            return Prep.of(PrepResult.FULL);
        }
        String ghostFailure = prepareGhostCircuit(target, useGhost);
        if (ghostFailure != null) {
            return Prep.missing(
                runsSent > 0 || hasLoadedWork() ? PrepResult.STALLED : PrepResult.IMPOSSIBLE,
                null,
                0L,
                ghostFailure);
        }
        Map<ItemKey, Long> demand = new LinkedHashMap<ItemKey, Long>();
        List<ItemKey> chosenKeys = new ArrayList<ItemKey>(plan.items.size());
        for (StructuredTarget.ItemRequest request : plan.items) {
            ItemKey pick = null;
            for (ItemKey candidate : request.acceptable) {
                int perRun = request.countFor(candidate);
                if (perRun <= 0) {
                    continue;
                }
                long total = request.tool ? perRun : (long) perRun * plan.runs;
                if (total <= 0L) {
                    continue;
                }
                Long already = demand.get(candidate);
                long need = (already == null ? 0L : already.longValue()) + total;
                if (need > 0L && safeStorageCount(candidate) >= need) {
                    pick = candidate;
                    break;
                }
            }
            if (pick == null) {
                ItemKey missing = request.acceptable.isEmpty() ? null : request.acceptable.get(0);
                int perRun = missing == null ? 0 : request.countFor(missing);
                long need = missing == null ? 0L : (request.tool ? perRun : (long) perRun * plan.runs);
                long have = missing == null ? 0L : safeStorageCount(missing);
                if (request.tool) {
                    return Prep.missing(
                        PrepResult.MISSING_TOOL,
                        missing,
                        Math.max(1L, need - have),
                        missingToolMessage(missing, useGhost));
                }
                return Prep.missing(
                    PrepResult.MISSING_INGREDIENT,
                    missing,
                    Math.max(1L, need - have),
                    Localized.key(
                        "scc_processing.msg.missing_item_count",
                        Long.valueOf(Math.max(1L, need - have)),
                        describe(missing)));
            }
            int perRun = request.countFor(pick);
            long total = request.tool ? perRun : (long) perRun * plan.runs;
            Long already = demand.get(pick);
            demand.put(pick, Long.valueOf((already == null ? 0L : already.longValue()) + total));
            chosenKeys.add(pick);
        }
        Map<FluidKey, Long> fluidDemand = new LinkedHashMap<FluidKey, Long>();
        for (StructuredTarget.FluidRequest request : plan.fluids) {
            if (request.fluid == null || request.amount <= 0) {
                continue;
            }
            Long already = fluidDemand.get(request.fluid);
            fluidDemand.put(request.fluid, Long.valueOf((already == null ? 0L : already.longValue()) + request.amount));
        }
        for (Map.Entry<FluidKey, Long> entry : fluidDemand.entrySet()) {
            long total = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            long have = availableFluid(entry.getKey(), total);
            if (have < total) {
                return Prep.missing(
                    PrepResult.MISSING_FLUID,
                    null,
                    total - have,
                    Localized.key("scc_processing.msg.missing_fluid", describeFluid(entry.getKey())));
            }
        }
        Map<ItemKey, Long> extracted = new LinkedHashMap<ItemKey, Long>();
        for (Map.Entry<ItemKey, Long> entry : demand.entrySet()) {
            long total = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (total <= 0L) {
                continue;
            }
            int wantInt = (int) Math.min(Integer.MAX_VALUE, total);
            ItemStack got = extractQuietly(entry.getKey(), wantInt);
            int moved = got == null ? 0 : Math.max(0, got.stackSize);
            if (moved > 0) {
                extracted.put(entry.getKey(), Long.valueOf(moved));
            }
            if (moved < total) {
                returnAll(extracted, Collections.<FluidKey, Long>emptyMap());
                return Prep.missing(
                    PrepResult.MISSING_INGREDIENT,
                    entry.getKey(),
                    total - moved,
                    Localized.key(
                        "scc_processing.msg.missing_item_count",
                        Long.valueOf(total - moved),
                        describe(entry.getKey())));
            }
        }
        Map<FluidKey, Long> drainedFluids = new LinkedHashMap<FluidKey, Long>();
        for (Map.Entry<FluidKey, Long> entry : fluidDemand.entrySet()) {
            long total = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (total <= 0L) {
                continue;
            }
            long drained = drainFluidLong(entry.getKey(), total);
            if (drained > 0L) {
                drainedFluids.put(entry.getKey(), Long.valueOf(drained));
            }
            if (drained < total) {
                returnAll(extracted, drainedFluids);
                return Prep.missing(
                    PrepResult.MISSING_FLUID,
                    null,
                    total - drained,
                    Localized.key("scc_processing.msg.missing_fluid", describeFluid(entry.getKey())));
            }
        }
        List<StructuredTarget.ItemPlacement> itemPlacements = new ArrayList<StructuredTarget.ItemPlacement>();
        for (int i = 0; i < plan.items.size() && i < chosenKeys.size(); i++) {
            StructuredTarget.ItemRequest request = plan.items.get(i);
            ItemKey key = chosenKeys.get(i);
            int perRun = request.countFor(key);
            long total = request.tool ? perRun : (long) perRun * plan.runs;
            itemPlacements
                .add(new StructuredTarget.ItemPlacement(request, key, (int) Math.min(Integer.MAX_VALUE, total)));
        }
        List<StructuredTarget.FluidPlacement> fluidPlacements = new ArrayList<StructuredTarget.FluidPlacement>();
        for (StructuredTarget.FluidRequest request : plan.fluids) {
            if (request.fluid == null || request.amount <= 0) {
                continue;
            }
            fluidPlacements.add(new StructuredTarget.FluidPlacement(request, request.fluid, request.amount));
        }
        int before = structuredLedger.entries.size();
        String placedError = structured.placeStructured(plan, itemPlacements, fluidPlacements, structuredLedger);
        for (int i = before; i < structuredLedger.entries.size(); i++) {
            StructuredTarget.LedgerEntry entry = structuredLedger.entries.get(i);
            if (entry.fluid != null) {
                addOwnerFluid(entry.fluid, entry.amount);
            } else if (entry.tool) {
                addOwnerTool(entry.item, entry.amount);
                if (entry.item.equals(recipe.circuit())) {
                    insertedCircuits.add(entry.item);
                }
            } else {
                addOwnerInput(entry.item, entry.amount);
            }
        }
        if (placedError != null) {
            // What the machine did not give back is still in it and must not be returned twice.
            for (int i = before; i < structuredLedger.entries.size(); i++) {
                StructuredTarget.LedgerEntry kept = structuredLedger.entries.get(i);
                if (kept.fluid != null) {
                    drainedFluids.put(kept.fluid, Long.valueOf(drainedFluids.get(kept.fluid) - kept.amount));
                } else {
                    extracted.put(kept.item, Long.valueOf(extracted.get(kept.item) - kept.amount));
                }
            }
            returnAll(extracted, drainedFluids);
            if (!flushPending()) {
                return Prep.of(PrepResult.STORAGE);
            }
            return Prep.missing(PrepResult.STALLED, null, 0L, placedError);
        }
        placedThisRun.clear();
        placedFluidsThisRun.clear();
        for (Map.Entry<ItemKey, Long> entry : extracted.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                placedThisRun.put(entry.getKey(), entry.getValue());
            }
        }
        for (Map.Entry<FluidKey, Long> entry : drainedFluids.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                placedFluidsThisRun.put(entry.getKey(), entry.getValue());
            }
        }
        runOutputTaken = 0L;
        runsSent += plan.runs;
        return Prep.ok();
    }

    private long availableFluid(FluidKey key, long amount) {
        if (key == null || amount <= 0L) {
            return 0L;
        }
        try {
            long got = fluidStore.drain(key, amount, true);
            return Math.max(0L, Math.min(amount, got));
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return 0L;
        }
    }

    private long drainFluidLong(FluidKey key, long amount) {
        if (key == null || amount <= 0L) {
            return 0L;
        }
        try {
            long got = fluidStore.drain(key, amount, false);
            return Math.max(0L, Math.min(amount, got));
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return 0L;
        }
    }

    private void returnAll(Map<ItemKey, Long> items, Map<FluidKey, Long> fluids) {
        if (items != null) {
            for (Map.Entry<ItemKey, Long> entry : items.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    addPending(
                        entry.getKey(),
                        entry.getValue()
                            .longValue());
                }
            }
        }
        if (fluids != null) {
            for (Map.Entry<FluidKey, Long> entry : fluids.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    addPendingFluid(
                        entry.getKey(),
                        entry.getValue()
                            .longValue());
                }
            }
        }
    }

    private void prependMissingSpecial(ItemKey key, int moved) {
        if (moved > 0) {
            addPending(key, moved);
        }
    }

    private void rollbackSetup(MachineTarget target, List<ItemKey> addedTools, ItemKey addedSpecial) {
        if (addedTools == null) {
            addedTools = Collections.emptyList();
        }
        for (ItemKey key : new ArrayList<ItemKey>(addedTools)) {
            int count = safeCountTool(target, key);
            long owned = ownedTools.get(key) == null ? 0L
                : ownedTools.get(key)
                    .longValue();
            int want = (int) Math.min(count, Math.max(0L, owned));
            if (want > 0) {
                int taken = safeTakeTool(target, key, want);
                if (taken > 0) {
                    addPending(key, taken);
                    subtractOwnerTool(key, taken);
                }
            }
            if (ownedTools.get(key) == null) {
                insertedTools.remove(key);
                insertedCircuits.remove(key);
            }
        }
        if (addedSpecial != null) {
            if (addedSpecial.equals(safeSpecialSlotItem(target))) {
                int count = safeTakeSpecialItem(target, addedSpecial, Integer.MAX_VALUE);
                if (count > 0) {
                    addPending(addedSpecial, count);
                }
            }
            if (addedSpecial.equals(insertedSpecial)) {
                insertedSpecial = null;
            }
        }
    }

    private void rollbackRun(MachineTarget target, Map<ItemKey, Long> acceptedItems,
        Map<FluidKey, Long> acceptedFluids) {
        if (acceptedFluids != null) {
            for (Map.Entry<FluidKey, Long> entry : acceptedFluids.entrySet()) {
                long amount = entry.getValue() == null ? 0L
                    : entry.getValue()
                        .longValue();
                if (amount <= 0L) {
                    continue;
                }
                int want = (int) Math.min(Integer.MAX_VALUE, amount);
                int back = safeTakeFluid(target, entry.getKey(), want);
                if (back > 0) {
                    addPendingFluid(entry.getKey(), back);
                }
                if (back < want) {
                    // The target did not return everything; keep ownership so a later cleanup can.
                    addOwnerFluid(entry.getKey(), want - back);
                }
            }
        }
        if (acceptedItems == null) {
            return;
        }
        for (Map.Entry<ItemKey, Long> entry : acceptedItems.entrySet()) {
            long amount = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (amount <= 0L) {
                continue;
            }
            int want = (int) Math.min(Integer.MAX_VALUE, amount);
            int back = safeTakeIngredient(target, entry.getKey(), want);
            if (back < want) {
                int more = safeTakeTool(target, entry.getKey(), want - back);
                back += more;
            }
            if (back > 0) {
                addPending(entry.getKey(), back);
            }
            if (back < want) {
                addOwnerInput(entry.getKey(), want - back);
            }
        }
    }

    private int insertIngredientFully(MachineTarget target, ItemKey key, int need) {
        int accepted = 0;
        int guard = 0;
        while (accepted < need && guard++ < 128) {
            int got = safeInsertIngredient(target, key, need - accepted);
            if (got <= 0) {
                break;
            }
            accepted += got;
        }
        return accepted;
    }

    private int insertFluidFully(MachineTarget target, FluidKey key, int need) {
        int accepted = 0;
        int guard = 0;
        while (accepted < need && guard++ < 128) {
            int got = safeInsertFluid(target, key, need - accepted);
            if (got <= 0) {
                break;
            }
            accepted += got;
        }
        return accepted;
    }

    // ---------------------------------------------------------------------------------------------
    // Waiting for output
    // ---------------------------------------------------------------------------------------------

    private static boolean isSimpleRecipe(TaughtRecipe recipe) {
        return recipe != null && recipe.fluidIngredients()
            .isEmpty()
            && recipe.fluidOutputs()
                .isEmpty()
            && recipe.byproducts()
                .isEmpty()
            && recipe.toolKeys()
                .isEmpty()
            && recipe.circuit() == null
            && recipe.specialItem() == null
            && !recipe.selfConsuming();
    }

    /** Main output units of one run: items for an item recipe, main fluid mB for a fluid-only one. */
    private long mainUnitsPerRun() {
        if (recipe == null) {
            return 0L;
        }
        if (recipe.fluidOnly()) {
            return Math.max(0L, recipe.mainFluidAmount());
        }
        return Math.max(0L, recipe.outputCount());
    }

    /**
     * Main output units already taken from the machine. For a fluid-only recipe the main
     * output is the fluid in the pending returns plus the part already flushed to storage.
     */
    private long mainUnitsTaken() {
        if (recipe == null) {
            return 0L;
        }
        if (recipe.fluidOnly()) {
            return pendingMainFluidUnits + fluidOutputFlushedUnits;
        }
        return outputTakenUnits;
    }

    private long expectedMainUnits(long runs) {
        long perRun = mainUnitsPerRun();
        if (runs <= 0L || perRun <= 0L) {
            return 0L;
        }
        if (runs > Long.MAX_VALUE / perRun) {
            return Long.MAX_VALUE;
        }
        return runs * perRun;
    }

    private long remainingMainUnits(long runs) {
        return Math.max(0L, expectedMainUnits(runs) - mainUnitsTaken());
    }

    private boolean mainOutputsTaken(long runs) {
        return mainUnitsTaken() >= expectedMainUnits(runs);
    }

    /**
     * After a restart another machine of the same kind may stand there, because the old one was broken while the order
     * slept. Then nothing of the run is left, and waiting for its result would never end.
     */
    private boolean runVanished() {
        if (!foundAgain) {
            return false;
        }
        foundAgain = false;
        if (safeProgress(machine) < 0 || safeBusy(machine)
            || safeRunning(machine)
            || !ownedInputs.isEmpty()
            || !ownedFluids.isEmpty()
            || insertedSpecial != null
            || mainOutputsTaken(runsSent)
            || safeHasStoredItemContents(machine)
            || safeHasOutputItemContents(machine)
            || safeHasInputFluidContents(machine)
            || safeHasOutputFluidContents(machine)) {
            return false;
        }
        machineLost();
        tickStopping();
        return true;
    }

    /**
     * What was taken out of the machine goes to the storage at once, so that the next step of an order and the player
     * see it. What finds no room is kept and tried again.
     */
    private void sendHome() {
        if (!pendingReturns.isEmpty() || !pendingFluidReturns.isEmpty()) {
            flushPending();
        }
    }

    private void tickWaitingSimple() {
        if (runVanished()) {
            return;
        }
        if (windingDown) {
            runsPlanned = runsSent;
        }
        long remainingMain = remainingMainUnits(runsSent);
        if (flowRouted() && flow().resultFrom() > 0) {
            collectFlowItemOutputs(true);
        } else if (remainingMain > 0L && safeHasOutputItemContents(machine)) {
            int want = (int) Math.min(Integer.MAX_VALUE, remainingMain);
            int got = safeTakeOutput(machine, recipe.output(), want);
            if (got > 0) {
                addPending(recipe.output(), got);
                outputTakenUnits += got;
                runOutputTaken += got;
                pendingMainUnits += got;
                flowResultArrived();
            }
        }
        sendHome();
        boolean busy = safeBusy(machine);
        boolean running = safeRunning(machine);
        boolean working = busy || running;
        int progress = safeProgress(machine);
        if (progress >= 0) {
            if (progress == lastProgress) {
                progressSameTicks++;
            } else {
                lastProgress = progress;
                machineMoves++;
                progressSameTicks = 0;
            }
        } else {
            lastProgress = -1;
            progressSameTicks = 0;
        }
        String stall = safeStallReason(machine, recipe);
        if ((stall == null || stall.trim()
            .isEmpty()) && working && progress >= 0 && progressSameTicks >= 20) {
            stall = "Machine is not making progress";
        }
        if (stall != null && stall.trim()
            .isEmpty()) {
            stall = null;
        }
        lastStallReason = stall == null ? "" : stall;
        String foreign = simpleForeignSummary(machine);
        if (foreign != null) {
            foreignReport = foreign;
        } else if (!foreignReport.isEmpty()) {
            foreignReport = "";
        }
        boolean outputsComplete = mainOutputsTaken(runsSent);
        if (outputsComplete && !working) {
            phase = Phase.CLEANUP;
            status = Status.PULLING;
            message = foreign == null ? "" : foreign;
            tickCleanup();
            return;
        }
        if (pipelineAllowed() && !busy && runsSent < runsPlanned && foreign == null && stall == null && working) {
            phase = Phase.PREPARE;
            status = Status.PREPARING;
            message = "";
            return;
        }
        if (foreign != null) {
            status = Status.WAITING_FOREIGN;
            message = foreign;
            return;
        }
        if (stall != null) {
            status = classifyStall(stall);
            message = stall;
            return;
        }
        if (!outputsComplete && !working) {
            status = Status.WAITING_STALLED;
            message = "Machine stopped before producing the result";
            return;
        }
        status = Status.WAITING_OUTPUT;
        message = "";
    }

    private String simpleForeignSummary(MachineTarget target) {
        StringBuilder report = null;
        if (safeHasStoredItemContents(target)) {
            for (Map.Entry<ItemKey, Integer> entry : safeStoredItemContents(target).entrySet()) {
                ItemKey key = entry.getKey();
                Integer value = entry.getValue();
                if (key != null && value != null && value.intValue() > 0) {
                    if (report == null) {
                        report = new StringBuilder();
                    }
                    appendForeign(report, value.intValue() + "x " + describe(key));
                }
            }
        }
        if (safeHasSpecialSlot(target)) {
            ItemKey current = safeSpecialSlotItem(target);
            if (current != null) {
                if (report == null) {
                    report = new StringBuilder();
                }
                appendForeign(report, "1x " + describe(current) + " in the special slot");
            }
        }
        if (safeHasInputFluidContents(target)) {
            for (Map.Entry<FluidKey, Integer> entry : safeInputFluids(target).entrySet()) {
                FluidKey key = entry.getKey();
                Integer value = entry.getValue();
                if (key != null && value != null && value.intValue() > 0) {
                    if (report == null) {
                        report = new StringBuilder();
                    }
                    appendForeign(report, value.intValue() + " mB " + describeFluid(key));
                }
            }
        }
        if (safeHasOutputItemContents(target)) {
            long mainRemaining = remainingMainUnits(runsSent);
            for (Map.Entry<ItemKey, Integer> entry : safeOutputContents(target).entrySet()) {
                ItemKey key = entry.getKey();
                Integer value = entry.getValue();
                if (key == null || value == null || value.intValue() <= 0) {
                    continue;
                }
                long allowed = key.equals(recipe.output()) ? mainRemaining : 0L;
                if (value.intValue() > allowed) {
                    if (report == null) {
                        report = new StringBuilder();
                    }
                    appendForeign(report, (value.intValue() - allowed) + "x " + describe(key) + " in output");
                }
            }
        }
        if (safeHasOutputFluidContents(target)) {
            for (Map.Entry<FluidKey, Integer> entry : safeOutputFluids(target).entrySet()) {
                FluidKey key = entry.getKey();
                Integer value = entry.getValue();
                if (key != null && value != null && value.intValue() > 0) {
                    if (report == null) {
                        report = new StringBuilder();
                    }
                    appendForeign(report, value.intValue() + " mB " + describeFluid(key) + " in output");
                }
            }
        }
        return report == null ? null : "Foreign in machine: " + report;
    }

    private void tickWaiting() {
        if (machine == null) {
            phase = Phase.PREPARE;
            return;
        }
        if (simpleRecipe && ownedInputs.isEmpty()
            && ownedTools.isEmpty()
            && ownedFluids.isEmpty()
            && insertedSpecial == null) {
            tickWaitingSimple();
            return;
        }
        refreshOwnership(machine);
        collectOutputs(machine, true);
        sendHome();
        if (runVanished()) {
            return;
        }

        boolean busy = safeBusy(machine);
        boolean running = safeRunning(machine);
        boolean working = busy || running;
        int progress = safeProgress(machine);
        if (progress >= 0) {
            if (progress == lastProgress) {
                progressSameTicks++;
            } else {
                lastProgress = progress;
                machineMoves++;
                progressSameTicks = 0;
            }
        } else {
            lastProgress = -1;
            progressSameTicks = 0;
        }
        String stall = safeStallReason(machine, recipe);
        if ((stall == null || stall.trim()
            .isEmpty()) && working && progress >= 0 && progressSameTicks >= 20) {
            stall = "Machine is not making progress";
        }
        if (stall != null && stall.trim()
            .isEmpty()) {
            stall = null;
        }
        lastStallReason = stall == null ? "" : stall;

        if (windingDown) {
            if (!working) {
                takeBackUnstarted(machine);
            }
            runsPlanned = runsSent;
        }
        boolean useGhost = usesGhostCircuit(machine);
        Set<ItemKey> requiredTools = requiredToolKeys(machine, useGhost);
        boolean hasSpecialSlot = safeHasSpecialSlot(machine);
        ItemKey desiredSpecial = hasSpecialSlot ? recipe.specialItem() : null;
        String foreign = foreignSummary(machine, requiredTools, desiredSpecial, hasSpecialSlot);
        if (foreign != null) {
            foreignReport = foreign;
        } else if (!foreignReport.isEmpty()) {
            foreignReport = "";
        }

        boolean outputsComplete = mainOutputsTaken(runsSent);

        if (outputsComplete && !working) {
            phase = Phase.CLEANUP;
            status = Status.PULLING;
            message = foreign == null ? "" : foreign;
            tickCleanup();
            return;
        }

        if (pipelineAllowed() && !logicPaused
            && !busy
            && runsSent < runsPlanned
            && foreign == null
            && stall == null
            && working
            && ownedInputsCount() == 0L
            && ownedFluidsCount() == 0L) {
            // OFF (and REDSTONE while unpowered): as soon as the machine has taken the
            // previous batch's inputs, the next batch may wait in its input slots while the
            // previous progress is still running. Same recipe only; the claim stays ours.
            phase = Phase.PREPARE;
            status = Status.PREPARING;
            message = "";
            return;
        }

        if (!outputsComplete && !working
            && stall == null
            && (foreign == null ? ownedInputsCount() > 0L || ownedFluidsCount() > 0L : hasInputsOfARun(machine))) {
            String missing = replaceLostTools(machine, requiredTools, desiredSpecial, useGhost);
            if (missing != null) {
                status = Status.WAITING_STALLED;
                message = missing;
                return;
            }
        }
        if (foreign != null) {
            status = Status.WAITING_FOREIGN;
            message = foreign;
            return;
        }
        if (stall != null) {
            status = classifyStall(stall);
            message = stall;
            return;
        }
        if (!outputsComplete && !working && ownedInputsCount() == 0L && ownedFluidsCount() == 0L) {
            status = Status.WAITING_STALLED;
            message = "Machine stopped before producing the result";
            return;
        }
        status = Status.WAITING_OUTPUT;
        message = "";
    }

    /**
     * The ingredients are in the machine but it cannot start, because somebody took the tool out. Puts one from the
     * storage in again. Returns what is missing, or null.
     */
    private String replaceLostTools(MachineTarget target, Set<ItemKey> requiredTools, ItemKey desiredSpecial,
        boolean useGhost) {
        ItemKey lacking = lackingTool(target, requiredTools, desiredSpecial);
        if (lacking != null) {
            layDownTools(target);
            return lacking.equals(desiredSpecial) ? "Missing special item: " + describe(lacking)
                : missingToolMessage(lacking, useGhost);
        }
        for (ItemKey key : requiredTools) {
            if (safeCountTool(target, key) > 0) {
                continue;
            }
            ItemStack got = extractQuietly(key, 1);
            if (got == null || got.stackSize < 1) {
                continue;
            }
            if (safeInsertTool(target, key, 1) > 0) {
                addOwnerTool(key, 1L);
                if (key.equals(recipe.circuit()) && !useGhost) {
                    insertedCircuits.add(key);
                }
            } else {
                addPending(key, 1L);
            }
        }
        if (desiredSpecial != null && safeSpecialSlotItem(target) == null) {
            ItemStack got = extractQuietly(desiredSpecial, 1);
            if (got != null && got.stackSize > 0) {
                if (safeInsertSpecialItem(target, desiredSpecial, 1) > 0) {
                    insertedSpecial = desiredSpecial;
                } else {
                    addPending(desiredSpecial, 1L);
                }
            }
        }
        flushPending();
        return null;
    }

    /**
     * True when the ingredients of a whole run are in the machine, whoever put them there. The player may have taken
     * them out and put them back; they count as his then, but the run only needs its tool to go on.
     */
    private boolean hasInputsOfARun(MachineTarget target) {
        for (Map.Entry<ItemKey, Long> entry : recipe.consumedPerRun()
            .entrySet()) {
            if (safeCountIngredient(target, entry.getKey()) < entry.getValue()
                .longValue()) {
                return false;
            }
        }
        for (RecipeFluid fluid : recipe.fluidIngredients()) {
            if (safeCountFluid(target, fluid.fluid()) < fluid.amount()) {
                return false;
            }
        }
        return true;
    }

    /** Notes every tool that is neither in the machine nor in the storage. Returns the first one, or null. */
    private ItemKey lackingTool(MachineTarget target, Set<ItemKey> requiredTools, ItemKey desiredSpecial) {
        if (desiredSpecial != null && !desiredSpecial.equals(safeSpecialSlotItem(target))
            && safeStorageCount(desiredSpecial) < 1L) {
            waitingTools.add(desiredSpecial);
        }
        for (ItemKey key : requiredTools) {
            if (safeCountTool(target, key) <= 0 && safeStorageCount(key) < 1L) {
                waitingTools.add(key);
            }
        }
        return waitingTools.isEmpty() ? null
            : waitingTools.iterator()
                .next();
    }

    /**
     * One of several tools is missing, so the others are of no use here. Two tasks that each kept a part of the same
     * set would wait for each other for ever.
     */
    private void layDownTools(MachineTarget target) {
        if (!safeBusy(target) && !safeRunning(target)) {
            returnOwnedToolsAndSpecial(target);
            flushPending();
        }
    }

    private void collectOutputs(MachineTarget target, boolean creditMain) {
        if (target == null || recipe == null) {
            return;
        }
        long expectedMain = expectedMainUnits(runsSent);
        if (flowRouted() && flow().resultFrom() > 0) {
            collectFlowItemOutputs(creditMain);
        } else {
            long remainingMain = remainingMainUnits(runsSent);
            if (remainingMain > 0L && safeHasOutputItemContents(target)) {
                int want = (int) Math.min(Integer.MAX_VALUE, remainingMain);
                int got = safeTakeOutput(target, recipe.output(), want);
                if (got > 0) {
                    addPending(recipe.output(), got);
                    outputTakenUnits += got;
                    runOutputTaken += got;
                    if (creditMain) {
                        pendingMainUnits += got;
                    }
                    flowResultArrived();
                }
            }
            if (!recipe.byproducts()
                .isEmpty() && safeHasOutputItemContents(target)) {
                Map<ItemKey, Integer> outputs = safeOutputContents(target);
                for (Map.Entry<ItemKey, Integer> entry : outputs.entrySet()) {
                    ItemKey key = entry.getKey();
                    Integer value = entry.getValue();
                    if (key == null || value == null
                        || value.intValue() <= 0
                        || (key.equals(recipe.output()) && outputTakenUnits < expectedMain)) {
                        continue;
                    }
                    long limit = byproductLimit(key);
                    long haveTaken = collectedByproducts.get(key) == null ? 0L
                        : collectedByproducts.get(key)
                            .longValue();
                    long remaining = limit - haveTaken;
                    if (remaining <= 0L) {
                        continue;
                    }
                    int want = (int) Math.min(value.intValue(), Math.min(Integer.MAX_VALUE, remaining));
                    int got = safeTakeOutput(target, key, want);
                    if (got > 0) {
                        addPending(key, got);
                        collectedByproducts.put(
                            key,
                            Long.valueOf(
                                (collectedByproducts.get(key) == null ? 0L
                                    : collectedByproducts.get(key)
                                        .longValue())
                                    + got));
                    }
                }
            }
        }
        if (recipe.fluidOutputs()
            .isEmpty() || !safeHasOutputFluidContents(target)) {
            return;
        }
        Set<FluidKey> fluidKeys = new LinkedHashSet<FluidKey>();
        for (RecipeFluid fluid : recipe.fluidOutputs()) {
            if (fluid != null && fluid.fluid() != null) {
                fluidKeys.add(fluid.fluid());
            }
        }
        if (!fluidKeys.isEmpty()) {
            Map<FluidKey, Integer> current = safeOutputFluids(target);
            for (FluidKey key : fluidKeys) {
                long limit = fluidOutputLimit(key);
                long haveTaken = collectedFluidOutputs.get(key) == null ? 0L
                    : collectedFluidOutputs.get(key)
                        .longValue();
                long remaining = limit - haveTaken;
                if (remaining <= 0L) {
                    continue;
                }
                int want = (int) Math.min(Integer.MAX_VALUE, remaining);
                int got = safeTakeOutputFluid(target, key, want);
                if (got > 0) {
                    addPendingFluid(key, got);
                    if (recipe.fluidOnly() && key.equals(recipe.mainFluid())) {
                        pendingMainFluidUnits += got;
                    }
                    collectedFluidOutputs.put(
                        key,
                        Long.valueOf(
                            (collectedFluidOutputs.get(key) == null ? 0L
                                : collectedFluidOutputs.get(key)
                                    .longValue())
                                + got));
                }
            }
        }
    }

    private void collectFlowItemOutputs(boolean creditMain) {
        RecipeFlow flow = flow();
        if (flow == null || flow.resultFrom() <= 0) {
            return;
        }
        int port = flow.resultFrom() - 1;
        long expectedMain = runsSent * (long) recipe.outputCount();
        long remainingMain = Math.max(0L, expectedMain - outputTakenUnits);
        if (remainingMain > 0L) {
            FlowHost.ItemStackHolder holder = flowHost
                .extractPortItem(port, recipe.output(), (int) Math.min(Integer.MAX_VALUE, remainingMain), false);
            int got = holder == null ? 0 : holder.count();
            if (got > 0) {
                addPending(recipe.output(), got);
                outputTakenUnits += got;
                runOutputTaken += got;
                if (creditMain) {
                    pendingMainUnits += got;
                }
                flowResultArrived();
            }
        }
        for (RecipeByproduct byproduct : recipe.byproducts()) {
            if (byproduct == null || byproduct.item() == null) {
                continue;
            }
            ItemKey key = byproduct.item();
            long limit = byproductLimit(key);
            long haveTaken = collectedByproducts.get(key) == null ? 0L
                : collectedByproducts.get(key)
                    .longValue();
            long remaining = limit - haveTaken;
            if (remaining <= 0L) {
                continue;
            }
            FlowHost.ItemStackHolder holder = flowHost
                .extractPortItem(port, key, (int) Math.min(Integer.MAX_VALUE, remaining), false);
            int got = holder == null ? 0 : holder.count();
            if (got > 0) {
                addPending(key, got);
                collectedByproducts.put(
                    key,
                    Long.valueOf(
                        (collectedByproducts.get(key) == null ? 0L
                            : collectedByproducts.get(key)
                                .longValue())
                            + got));
            }
        }
        for (RecipeFluid fluid : recipe.fluidOutputs()) {
            if (fluid == null || fluid.fluid() == null) {
                continue;
            }
            FluidKey key = fluid.fluid();
            long limit = fluidOutputLimit(key);
            long haveTaken = collectedFluidOutputs.get(key) == null ? 0L
                : collectedFluidOutputs.get(key)
                    .longValue();
            long remaining = limit - haveTaken;
            if (remaining <= 0L) {
                continue;
            }
            int drained = flowHost.drainPortFluid(port, key, (int) Math.min(Integer.MAX_VALUE, remaining), false);
            if (drained > 0) {
                addPendingFluid(key, drained);
                collectedFluidOutputs.put(
                    key,
                    Long.valueOf(
                        (collectedFluidOutputs.get(key) == null ? 0L
                            : collectedFluidOutputs.get(key)
                                .longValue())
                            + drained));
            }
        }
    }

    private long byproductLimit(ItemKey key) {
        if (key == null || recipe == null || runsSent <= 0L) {
            return 0L;
        }
        long perRun = 0L;
        for (RecipeByproduct byproduct : recipe.byproducts()) {
            if (byproduct != null && key.equals(byproduct.item())) {
                perRun += byproduct.count();
            }
        }
        if (perRun <= 0L) {
            return 0L;
        }
        if (perRun > Long.MAX_VALUE / runsSent) {
            return Long.MAX_VALUE;
        }
        return perRun * runsSent;
    }

    private long fluidOutputLimit(FluidKey key) {
        if (key == null || recipe == null || runsSent <= 0L) {
            return 0L;
        }
        long perRun = 0L;
        for (RecipeFluid fluid : recipe.fluidOutputs()) {
            if (fluid != null && key.equals(fluid.fluid())) {
                perRun += fluid.amount();
            }
        }
        if (perRun <= 0L) {
            return 0L;
        }
        if (perRun > Long.MAX_VALUE / runsSent) {
            return Long.MAX_VALUE;
        }
        return perRun * runsSent;
    }

    // ---------------------------------------------------------------------------------------------
    // Cleanup and completion
    // ---------------------------------------------------------------------------------------------

    private void tickCleanup() {
        if (machine != null && !safeAvailable(machine)) {
            salvage(machine);
            releaseMachine();
            beginStop(
                Status.FAILED_MACHINE_GONE,
                Localized.key("scc_processing.msg.machine_gone", recipe.machineType()),
                null);
            tickStopping();
            return;
        }
        if (machine != null) {
            refreshOwnership(machine);
            collectOutputs(machine, true);
            if (safeBusy(machine) || safeRunning(machine)) {
                status = Status.RETURNING;
                return;
            }
            if (!takeBackOwnedLeftovers(machine)) {
                status = Status.RETURNING;
                return;
            }
        }

        boolean finalBatch = runsSent >= runsPlanned && mainOutputsTaken(runsPlanned) && flowStaged.isEmpty();
        if (finalBatch && machine != null && !returnInsertedRealCircuits(machine)) {
            status = Status.RETURNING;
            return;
        }
        if (machine != null && (windingDown || lockMode() == ProcessingSettings.LockMode.EMPTY)) {
            if (!returnOwnedToolsAndSpecial(machine)) {
                status = Status.RETURNING;
                return;
            }
        } else if (!finalBatch && machine != null
            && lockMode() == ProcessingSettings.LockMode.RESULT
            && insertedSpecial != null) {
                // The task requires the special slot of the finished batch to be empty before the
                // next run's ingredients go in; it is kept in storage while the next batch starts.
                if (!returnOwnedSpecial(machine)) {
                    status = Status.RETURNING;
                    return;
                }
            }
        if (finalBatch) {
            recoverFlowOwned();
        }
        if (!flushPending()) {
            status = Status.STORAGE_FULL;
            message = storageFullMessage();
            return;
        }
        syncCreditedRuns();
        if (finalBatch) {
            rememberLingeringTools();
            releaseMachine();
            status = Status.DONE;
            phase = Phase.IDLE;
            message = foreignReport == null || foreignReport.isEmpty() ? "" : foreignReport;
            return;
        }
        if (foreignReport != null && !foreignReport.isEmpty()) {
            phase = Phase.PREPARE;
            status = Status.WAITING_FOREIGN;
            message = foreignReport;
            return;
        }
        phase = Phase.PREPARE;
        status = Status.PREPARING;
        message = "";
    }

    /** Takes loaded runs the machine did not start out again and does not count them as sent any more. */
    private void takeBackUnstarted(MachineTarget target) {
        if (ownedInputs.isEmpty() && ownedFluids.isEmpty()) {
            return;
        }
        long perRun = mainUnitsPerRun();
        if (perRun <= 0L) {
            return;
        }
        long runs = runsSent - mainUnitsTaken() / perRun;
        for (Map.Entry<ItemKey, Long> entry : recipe.consumedPerRun()
            .entrySet()) {
            Long owned = ownedInputs.get(entry.getKey());
            runs = Math.min(
                runs,
                (owned == null ? 0L : owned.longValue()) / Math.max(
                    1L,
                    entry.getValue()
                        .longValue()));
        }
        for (RecipeFluid fluid : recipe.fluidIngredients()) {
            Long owned = ownedFluids.get(fluid.fluid());
            runs = Math.min(runs, (owned == null ? 0L : owned.longValue()) / Math.max(1, fluid.amount()));
        }
        if (runs <= 0L) {
            return;
        }
        takeBackOwnedLeftovers(target); // what does not come out now is tried again in the cleanup
        runsSent -= runs;
    }

    private boolean takeBackOwnedLeftovers(MachineTarget target) {
        StructuredTarget structured = structuredOf(target);
        if (structured != null) {
            reconcileStructuredLedger(structured);
            for (int i = structuredLedger.entries.size() - 1; i >= 0; i--) {
                StructuredTarget.LedgerEntry entry = structuredLedger.entries.get(i);
                if (entry.amount <= 0L) {
                    structuredLedger.entries.remove(i);
                    continue;
                }
                if (entry.tool) {
                    // Tools stay in the machine between rounds unless final cleanup returns them.
                    continue;
                }
                takeStructuredEntry(structured, entry, entry.amount);
                if (entry.amount > 0L) {
                    return false;
                }
            }
            if (insertedSpecial != null) {
                ItemKey current = safeHasSpecialSlot(target) ? safeSpecialSlotItem(target) : null;
                if (current == null || !insertedSpecial.equals(current)) {
                    insertedSpecial = null;
                }
            }
            for (StructuredTarget.LedgerEntry entry : structuredLedger.entries) {
                if (!entry.tool && entry.amount > 0L) {
                    return false;
                }
            }
            return true;
        }
        if (ownedInputs.isEmpty() && ownedFluids.isEmpty() && insertedSpecial == null) {
            return true;
        }
        for (ItemKey key : new ArrayList<ItemKey>(ownedInputs.keySet())) {
            long amount = ownedInputs.get(key) == null ? 0L
                : ownedInputs.get(key)
                    .longValue();
            if (amount <= 0L) {
                ownedInputs.remove(key);
                continue;
            }
            int want = (int) Math.min(Integer.MAX_VALUE, amount);
            int removed = safeTakeIngredient(target, key, want);
            if (removed < want) {
                removed += safeTakeTool(target, key, want - removed);
            }
            if (removed > 0) {
                addPending(key, removed);
                subtractOwnerInput(key, removed);
            }
            long left = ownedInputs.get(key) == null ? 0L
                : ownedInputs.get(key)
                    .longValue();
            if (left > 0L) {
                return false;
            }
            ownedInputs.remove(key);
        }
        for (FluidKey key : new ArrayList<FluidKey>(ownedFluids.keySet())) {
            long amount = ownedFluids.get(key) == null ? 0L
                : ownedFluids.get(key)
                    .longValue();
            if (amount <= 0L) {
                ownedFluids.remove(key);
                continue;
            }
            int want = (int) Math.min(Integer.MAX_VALUE, amount);
            int removed = safeTakeFluid(target, key, want);
            if (removed > 0) {
                addPendingFluid(key, removed);
                subtractOwnerFluid(key, removed);
            }
            long left = ownedFluids.get(key) == null ? 0L
                : ownedFluids.get(key)
                    .longValue();
            if (left > 0L) {
                return false;
            }
            ownedFluids.remove(key);
        }
        if (insertedSpecial != null) {
            ItemKey current = safeHasSpecialSlot(target) ? safeSpecialSlotItem(target) : null;
            if (current == null) {
                insertedSpecial = null;
            } else if (!insertedSpecial.equals(current)) {
                // Ours disappeared or was replaced by a foreign item; never take theirs.
                insertedSpecial = null;
            }
        }
        return true;
    }

    private boolean returnInsertedRealCircuits(MachineTarget target) {
        if (target == null || insertedCircuits.isEmpty()) {
            return true;
        }
        StructuredTarget structured = structuredOf(target);
        if (structured != null) {
            reconcileStructuredLedger(structured);
            for (ItemKey key : new ArrayList<ItemKey>(insertedCircuits)) {
                if (!takeLedgerToolKey(structured, key)) {
                    return false;
                }
                insertedCircuits.remove(key);
                insertedTools.remove(key);
            }
            return true;
        }
        for (ItemKey key : new ArrayList<ItemKey>(insertedCircuits)) {
            long owned = ownedTools.get(key) == null ? 0L
                : ownedTools.get(key)
                    .longValue();
            if (owned <= 0L) {
                insertedCircuits.remove(key);
                insertedTools.remove(key);
                continue;
            }
            int want = (int) Math.min(Integer.MAX_VALUE, owned);
            int taken = safeTakeTool(target, key, want);
            if (taken < want) {
                taken += safeTakeIngredient(target, key, want - taken);
            }
            if (taken > 0) {
                addPending(key, taken);
                subtractOwnerTool(key, taken);
            }
            if (ownedTools.get(key) != null) {
                return false;
            }
            insertedCircuits.remove(key);
            insertedTools.remove(key);
        }
        return true;
    }

    private boolean returnOwnedSpecial(MachineTarget target) {
        if (insertedSpecial == null) {
            return true;
        }
        ItemKey current = safeHasSpecialSlot(target) ? safeSpecialSlotItem(target) : null;
        if (current != null && insertedSpecial.equals(current)) {
            int taken = safeTakeSpecialItem(target, insertedSpecial, Integer.MAX_VALUE);
            if (taken > 0) {
                addPending(insertedSpecial, taken);
            }
            if (insertedSpecial.equals(safeSpecialSlotItem(target))) {
                return false;
            }
        }
        insertedSpecial = null;
        return true;
    }

    private boolean returnOwnedToolsAndSpecial(MachineTarget target) {
        StructuredTarget structured = structuredOf(target);
        if (structured != null) {
            reconcileStructuredLedger(structured);
            for (int i = structuredLedger.entries.size() - 1; i >= 0; i--) {
                StructuredTarget.LedgerEntry entry = structuredLedger.entries.get(i);
                if (!entry.tool || entry.item == null) {
                    continue;
                }
                takeStructuredEntry(structured, entry, entry.amount);
                if (entry.amount > 0L) {
                    return false;
                }
            }
            for (ItemKey key : new ArrayList<ItemKey>(ownedTools.keySet())) {
                long owned = ownedTools.get(key) == null ? 0L
                    : ownedTools.get(key)
                        .longValue();
                if (owned <= 0L) {
                    ownedTools.remove(key);
                    continue;
                }
                int want = (int) Math.min(Integer.MAX_VALUE, owned);
                int taken = safeTakeTool(target, key, want);
                if (taken < want) {
                    taken += safeTakeIngredient(target, key, want - taken);
                }
                if (taken > 0) {
                    addPending(key, taken);
                    subtractOwnerTool(key, taken);
                }
                if (ownedTools.get(key) != null) {
                    return false;
                }
                insertedTools.remove(key);
                insertedCircuits.remove(key);
            }
            insertedTools.clear();
            insertedCircuits.clear();
            return true;
        }
        for (ItemKey key : new ArrayList<ItemKey>(ownedTools.keySet())) {
            long owned = ownedTools.get(key) == null ? 0L
                : ownedTools.get(key)
                    .longValue();
            if (owned <= 0L) {
                ownedTools.remove(key);
                continue;
            }
            int want = (int) Math.min(Integer.MAX_VALUE, owned);
            int taken = safeTakeTool(target, key, want);
            if (taken < want) {
                taken += safeTakeIngredient(target, key, want - taken);
            }
            if (taken > 0) {
                addPending(key, taken);
                subtractOwnerTool(key, taken);
            }
            if (ownedTools.get(key) != null) {
                return false;
            }
            insertedTools.remove(key);
            insertedCircuits.remove(key);
        }
        if (insertedSpecial != null) {
            ItemKey current = safeHasSpecialSlot(target) ? safeSpecialSlotItem(target) : null;
            if (current != null && insertedSpecial.equals(current)) {
                int taken = safeTakeSpecialItem(target, insertedSpecial, Integer.MAX_VALUE);
                if (taken > 0) {
                    addPending(insertedSpecial, taken);
                }
                if (insertedSpecial.equals(safeSpecialSlotItem(target))) {
                    return false;
                }
            }
            insertedSpecial = null;
        }
        return true;
    }

    private void rememberLingeringTools() {
        lingeringTools.clear();
        lingeringSpecial = null;
        lingeringMachineId = "";
        if (lockMode() == ProcessingSettings.LockMode.EMPTY) {
            return;
        }
        if ((ownedTools.isEmpty() || ownedToolsCount() == 0L) && insertedSpecial == null) {
            return;
        }
        StructuredTarget structured = structuredOf(machine);
        if (structured != null) {
            for (int i = structuredLedger.entries.size() - 1; i >= 0; i--) {
                StructuredTarget.LedgerEntry entry = structuredLedger.entries.get(i);
                if (entry.tool) {
                    structuredLedger.entries.remove(i);
                }
            }
        }
        String id = machine == null ? "" : safeId(machine);
        lingeringMachineId = id == null ? "" : id;
        for (Map.Entry<ItemKey, Long> entry : ownedTools.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                lingeringTools.put(entry.getKey(), entry.getValue());
            }
        }
        lingeringSpecial = insertedSpecial;
        ownedTools.clear();
        insertedTools.clear();
        insertedCircuits.clear();
        insertedSpecial = null;
    }

    private void adoptLingering(MachineTarget target) {
        if (target == null || lingeringMachineId == null || lingeringMachineId.isEmpty()) {
            return;
        }
        String id = safeId(target);
        if (!lingeringMachineId.equals(id)) {
            return;
        }
        for (Map.Entry<ItemKey, Long> entry : lingeringTools.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                addOwnerTool(
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
                insertedTools.add(entry.getKey());
            }
        }
        if (lingeringSpecial != null && insertedSpecial == null) {
            insertedSpecial = lingeringSpecial;
        }
        lingeringTools.clear();
        lingeringSpecial = null;
        lingeringMachineId = "";
    }

    /**
     * Returns lingering tools/special items to storage when the task that owned them ends
     * (reports 173 and 182). Storage acceptance is simulated first, so a full network leaves
     * everything in the machine and keeps the ownership for a later reset. The machine is looked up by its id:
     * when it is gone, or its chunk is, the tools are its own and nothing is taken.
     */
    private boolean returnLingeringToStorage() {
        if (lingeringTools.isEmpty() && lingeringSpecial == null) {
            lingeringMachineId = "";
            return true;
        }
        MachineTarget target = null;
        for (MachineTarget candidate : present) {
            if (candidate != null && safeAvailable(candidate) && safeId(candidate).equals(lingeringMachineId)) {
                target = candidate;
                break;
            }
        }
        if (target == null) {
            lingeringTools.clear();
            lingeringSpecial = null;
            lingeringMachineId = "";
            return true;
        }
        Object owner = safeOwner(target);
        if (owner != null && !Objects.equals(owner, ownerKey)) {
            return false; // another task works there and may be using the tool
        }
        for (Map.Entry<ItemKey, Long> entry : lingeringTools.entrySet()) {
            ItemKey key = entry.getKey();
            long amount = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (key == null || amount <= 0L) {
                continue;
            }
            if (!storageAccepts(key, amount)) {
                return false;
            }
        }
        if (lingeringSpecial != null && !storageAccepts(lingeringSpecial, 1L)) {
            return false;
        }
        Map<ItemKey, Long> extracted = new LinkedHashMap<ItemKey, Long>();
        for (ItemKey key : new ArrayList<ItemKey>(lingeringTools.keySet())) {
            long amount = lingeringTools.get(key) == null ? 0L
                : lingeringTools.get(key)
                    .longValue();
            if (key == null || amount <= 0L) {
                lingeringTools.remove(key);
                continue;
            }
            int want = (int) Math.min(Integer.MAX_VALUE, amount);
            int taken = safeTakeTool(target, key, want);
            if (taken < want) {
                taken += safeTakeIngredient(target, key, want - taken);
            }
            if (taken > 0) {
                addPending(key, taken);
                extracted.put(key, Long.valueOf(taken));
                long left = amount - taken;
                if (left > 0L) {
                    lingeringTools.put(key, Long.valueOf(left));
                } else {
                    lingeringTools.remove(key);
                }
            } else {
                lingeringTools.remove(key);
            }
        }
        boolean extractedSpecial = false;
        ItemKey extractedSpecialKey = null;
        if (lingeringSpecial != null) {
            ItemKey current = safeHasSpecialSlot(target) ? safeSpecialSlotItem(target) : null;
            if (lingeringSpecial.equals(current)) {
                int taken = safeTakeSpecialItem(target, lingeringSpecial, Integer.MAX_VALUE);
                if (taken > 0) {
                    addPending(lingeringSpecial, taken);
                    extractedSpecial = true;
                    extractedSpecialKey = lingeringSpecial;
                }
                if (!lingeringSpecial.equals(safeSpecialSlotItem(target))) {
                    lingeringSpecial = null;
                }
            } else {
                lingeringSpecial = null;
            }
        }
        if (flushPending() && lingeringTools.isEmpty() && lingeringSpecial == null) {
            lingeringMachineId = "";
            return true;
        }
        for (Map.Entry<ItemKey, Long> entry : extracted.entrySet()) {
            ItemKey key = entry.getKey();
            long amount = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            long pending = pendingReturns.get(key) == null ? 0L
                : pendingReturns.get(key)
                    .longValue();
            long toRestore = Math.min(amount, pending);
            if (toRestore <= 0L) {
                continue;
            }
            int wanted = (int) Math.min(Integer.MAX_VALUE, toRestore);
            int restored = safeInsertTool(target, key, wanted);
            if (restored < wanted) {
                restored += safeInsertIngredient(target, key, wanted - restored);
            }
            int done = Math.max(0, Math.min(restored, wanted));
            if (done > 0) {
                subtractPending(key, done);
                long current = lingeringTools.get(key) == null ? 0L
                    : lingeringTools.get(key)
                        .longValue();
                lingeringTools.put(key, Long.valueOf(current + done));
            }
        }
        if (extractedSpecial && extractedSpecialKey != null) {
            long pending = pendingReturns.get(extractedSpecialKey) == null ? 0L
                : pendingReturns.get(extractedSpecialKey)
                    .longValue();
            int toRestore = (int) Math.min(Integer.MAX_VALUE, pending);
            if (toRestore > 0) {
                int restored = safeInsertSpecialItem(target, extractedSpecialKey, toRestore);
                if (restored > 0) {
                    subtractPending(extractedSpecialKey, restored);
                    lingeringSpecial = extractedSpecialKey;
                }
            }
        }
        return false;
    }

    private boolean storageAccepts(ItemKey key, long amount) {
        long remaining = amount;
        while (remaining > 0L) {
            int chunk = (int) Math.min(remaining, maxStack(key));
            ItemStack left = insertStorage(key.toStack(chunk), true);
            if (stackCount(left) > 0) {
                return false;
            }
            remaining -= chunk;
        }
        return true;
    }

    private void subtractPending(ItemKey key, long amount) {
        Long current = pendingReturns.get(key);
        long left = (current == null ? 0L : current.longValue()) - amount;
        if (left > 0L) {
            pendingReturns.put(key, Long.valueOf(left));
        } else {
            pendingReturns.remove(key);
        }
    }

    private void syncCreditedRuns() {
        if (recipe == null) {
            return;
        }
        if (recipe.fluidOnly()) {
            long perRun = recipe.mainFluidAmount();
            if (perRun <= 0L) {
                return;
            }
            long done = fluidOutputFlushedUnits / perRun;
            if (done > runsPlanned) {
                done = runsPlanned;
            }
            if (done < 0L) {
                done = 0L;
            }
            runsDone = done;
            totalOutput = fluidOutputFlushedUnits;
            seedsTaken = 0L;
            delivered = fluidOutputFlushedUnits;
            return;
        }
        if (recipe.outputCount() <= 0) {
            return;
        }
        long done = outputFlushedUnits / recipe.outputCount();
        if (done > runsPlanned) {
            done = runsPlanned;
        }
        if (done < 0L) {
            done = 0L;
        }
        runsDone = done;
        totalOutput = outputFlushedUnits;
        if (recipe.selfConsuming()) {
            seedsTaken = runsDone * recipe.seedPerRun();
            delivered = Math.max(0L, totalOutput - seedsTaken);
        } else {
            seedsTaken = 0L;
            delivered = totalOutput;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Foreign items and ownership
    // ---------------------------------------------------------------------------------------------

    private String foreignSummary(MachineTarget target, Set<ItemKey> requiredTools, ItemKey desiredSpecial) {
        return foreignSummary(target, requiredTools, desiredSpecial, safeHasSpecialSlot(target));
    }

    private String foreignSummary(MachineTarget target, Set<ItemKey> requiredTools, ItemKey desiredSpecial,
        boolean hasSpecialSlot) {
        if (target == null) {
            return null;
        }
        StringBuilder report = null;
        if (safeHasStoredItemContents(target)) {
            Map<ItemKey, Integer> stored = safeStoredItemContents(target);
            for (Map.Entry<ItemKey, Integer> entry : stored.entrySet()) {
                ItemKey key = entry.getKey();
                Integer storedValue = entry.getValue();
                if (key == null || storedValue == null || storedValue.intValue() <= 0) {
                    continue;
                }
                long ownedIn = ownedInputs.get(key) == null ? 0L
                    : ownedInputs.get(key)
                        .longValue();
                long ownedTool = ownedTools.get(key) == null ? 0L
                    : ownedTools.get(key)
                        .longValue();
                long allowed = ownedIn + ownedTool;
                if (requiredTools != null && requiredTools.contains(key) && ownedTool < 1L) {
                    // One matching kept tool already in the machine may be borrowed (never taken).
                    allowed += 1L;
                }
                int have = storedValue.intValue();
                if (have > allowed) {
                    if (report == null) {
                        report = new StringBuilder();
                    }
                    appendForeign(report, (have - allowed) + "x " + describe(key));
                }
            }
        }
        if (hasSpecialSlot) {
            ItemKey current = safeSpecialSlotItem(target);
            if (current != null) {
                boolean ours = insertedSpecial != null && insertedSpecial.equals(current);
                boolean desired = desiredSpecial != null && desiredSpecial.equals(current);
                if (!ours && !desired) {
                    if (report == null) {
                        report = new StringBuilder();
                    }
                    appendForeign(report, "1x " + describe(current) + " in the special slot");
                }
            }
        }
        if (safeHasInputFluidContents(target)) {
            Map<FluidKey, Integer> inputFluids = safeInputFluids(target);
            for (Map.Entry<FluidKey, Integer> entry : inputFluids.entrySet()) {
                FluidKey key = entry.getKey();
                Integer fluidValue = entry.getValue();
                if (key == null || fluidValue == null || fluidValue.intValue() <= 0) {
                    continue;
                }
                long owned = ownedFluids.get(key) == null ? 0L
                    : ownedFluids.get(key)
                        .longValue();
                int have = fluidValue.intValue();
                if (have > owned) {
                    if (report == null) {
                        report = new StringBuilder();
                    }
                    appendForeign(report, (have - owned) + " mB " + describeFluid(key));
                }
            }
        }
        if (safeHasOutputItemContents(target)) {
            Map<ItemKey, Integer> outputs = safeOutputContents(target);
            long mainRemaining = remainingMainUnits(runsSent);
            for (Map.Entry<ItemKey, Integer> entry : outputs.entrySet()) {
                ItemKey key = entry.getKey();
                Integer value = entry.getValue();
                if (key == null || value == null || value.intValue() <= 0) {
                    continue;
                }
                long allowed = 0L;
                if (key.equals(recipe.output())) {
                    allowed += mainRemaining;
                }
                long byproduct = byproductLimit(key);
                long collected = collectedByproducts.get(key) == null ? 0L
                    : collectedByproducts.get(key)
                        .longValue();
                allowed += Math.max(0L, byproduct - collected);
                if (value.intValue() > allowed) {
                    if (report == null) {
                        report = new StringBuilder();
                    }
                    appendForeign(report, (value.intValue() - allowed) + "x " + describe(key) + " in output");
                }
            }
        }
        if (safeHasOutputFluidContents(target)) {
            Map<FluidKey, Integer> outFluids = safeOutputFluids(target);
            for (Map.Entry<FluidKey, Integer> entry : outFluids.entrySet()) {
                FluidKey key = entry.getKey();
                Integer value = entry.getValue();
                if (key == null || value == null || value.intValue() <= 0) {
                    continue;
                }
                long limit = fluidOutputLimit(key);
                long collected = collectedFluidOutputs.get(key) == null ? 0L
                    : collectedFluidOutputs.get(key)
                        .longValue();
                long allowed = Math.max(0L, limit - collected);
                if (value.intValue() > allowed) {
                    if (report == null) {
                        report = new StringBuilder();
                    }
                    appendForeign(report, (value.intValue() - allowed) + " mB " + describeFluid(key) + " in output");
                }
            }
        }
        return report == null ? null : "Foreign in machine: " + report;
    }

    private static void appendForeign(StringBuilder report, String text) {
        if (report.length() > 0) {
            report.append(", ");
        }
        report.append(text);
    }

    private static StructuredTarget structuredOf(MachineTarget target) {
        return target instanceof StructuredTarget ? (StructuredTarget) target : null;
    }

    /** Reconciles the exact ledger with what is still in each bus/hatch and the owned maps. */
    private void reconcileStructuredLedger(StructuredTarget structured) {
        if (structured == null || structuredLedger.isEmpty()) {
            return;
        }
        for (int i = structuredLedger.entries.size() - 1; i >= 0; i--) {
            StructuredTarget.LedgerEntry entry = structuredLedger.entries.get(i);
            if (entry == null || entry.amount <= 0L) {
                structuredLedger.entries.remove(i);
                continue;
            }
            if (structured.ledgerPresence(entry) == StructuredTarget.Presence.UNKNOWN) {
                continue;
            }
            int present = entry.isFluid() ? structured.ledgerFluidPresent(entry) : structured.ledgerItemPresent(entry);
            long have = Math.max(0L, Math.min(entry.amount, present));
            if (have >= entry.amount) {
                continue;
            }
            long gone = entry.amount - have;
            if (entry.isFluid()) {
                subtractOwnerFluid(entry.fluid, gone);
            } else if (entry.tool) {
                subtractOwnerTool(entry.item, gone);
                if (ownedTools.get(entry.item) == null) {
                    insertedTools.remove(entry.item);
                    insertedCircuits.remove(entry.item);
                }
            } else {
                subtractOwnerInput(entry.item, gone);
            }
            if (have <= 0L) {
                structuredLedger.entries.remove(i);
            } else {
                entry.amount = have;
            }
        }
    }

    /** Takes up to {@code limit} of one exact ledger entry back into pending returns. */
    private long takeStructuredEntry(StructuredTarget structured, StructuredTarget.LedgerEntry entry, long limit) {
        if (structured == null || entry == null
            || entry.amount <= 0L
            || limit <= 0L
            || structured.ledgerPresence(entry) != StructuredTarget.Presence.HERE) {
            return 0L;
        }
        int want = (int) Math.min(Integer.MAX_VALUE, Math.min(entry.amount, limit));
        int taken = entry.isFluid() ? structured.takeLedgerFluid(entry, want) : structured.takeLedgerItem(entry, want);
        if (taken <= 0) {
            return 0L;
        }
        long moved = Math.min(entry.amount, taken);
        entry.amount -= moved;
        if (entry.isFluid()) {
            addPendingFluid(entry.fluid, moved);
            subtractOwnerFluid(entry.fluid, moved);
        } else {
            addPending(entry.item, moved);
            if (entry.tool) {
                subtractOwnerTool(entry.item, moved);
                if (ownedTools.get(entry.item) == null) {
                    insertedTools.remove(entry.item);
                    insertedCircuits.remove(entry.item);
                }
            } else {
                subtractOwnerInput(entry.item, moved);
            }
        }
        if (entry.amount <= 0L) {
            structuredLedger.entries.remove(entry);
        }
        return moved;
    }

    /** Tools kept from an earlier order have no ledger entry; a player may have taken them out. */
    private void forgetMissingTools(StructuredTarget structured, MachineTarget target) {
        if (!structured.fullyLoaded()) {
            return;
        }
        for (ItemKey key : new ArrayList<ItemKey>(ownedTools.keySet())) {
            long recorded = 0L;
            for (StructuredTarget.LedgerEntry entry : structuredLedger.entries) {
                if (entry.tool && key.equals(entry.item)) {
                    recorded += entry.amount;
                }
            }
            long unrecorded = ownedTools.get(key)
                .longValue() - recorded;
            long present = unrecorded <= 0L ? 0L : Math.max(0L, safeCountTool(target, key) - recorded);
            if (unrecorded > present) {
                subtractOwnerTool(key, unrecorded - present);
                if (ownedTools.get(key) == null) {
                    insertedTools.remove(key);
                    insertedCircuits.remove(key);
                }
            }
        }
    }

    private boolean takeAllStructuredLedger(StructuredTarget structured) {
        if (structured == null) {
            return true;
        }
        for (int i = structuredLedger.entries.size() - 1; i >= 0; i--) {
            StructuredTarget.LedgerEntry entry = structuredLedger.entries.get(i);
            if (entry.amount <= 0L) {
                structuredLedger.entries.remove(i);
                continue;
            }
            takeStructuredEntry(structured, entry, entry.amount);
            if (entry.amount > 0L) {
                return false;
            }
        }
        return structuredLedger.isEmpty();
    }

    private boolean takeLedgerToolKey(StructuredTarget structured, ItemKey key) {
        if (key == null) {
            return true;
        }
        for (int i = structuredLedger.entries.size() - 1; i >= 0; i--) {
            StructuredTarget.LedgerEntry entry = structuredLedger.entries.get(i);
            if (entry == null || entry.isFluid() || !entry.tool || !key.equals(entry.item)) {
                continue;
            }
            takeStructuredEntry(structured, entry, entry.amount);
            if (entry.amount > 0L) {
                return false;
            }
        }
        return true;
    }

    private void refreshOwnership(MachineTarget target) {
        if (target == null) {
            return;
        }
        StructuredTarget structured = structuredOf(target);
        if (structured != null) {
            if (structuredLedger.isEmpty() && ownedInputs.isEmpty() && ownedTools.isEmpty() && ownedFluids.isEmpty()) {
                return;
            }
            reconcileStructuredLedger(structured);
            forgetMissingTools(structured, target);
            return;
        }
        if (ownedInputs.isEmpty() && ownedTools.isEmpty() && ownedFluids.isEmpty() && insertedSpecial == null) {
            return;
        }
        if (!ownedInputs.isEmpty() || !ownedTools.isEmpty()) {
            if (!safeHasStoredItemContents(target)) {
                ownedInputs.clear();
                ownedTools.clear();
                insertedTools.clear();
                insertedCircuits.clear();
            } else {
                Map<ItemKey, Integer> stored = safeStoredItemContents(target);
                Set<ItemKey> keys = new LinkedHashSet<ItemKey>();
                keys.addAll(stored.keySet());
                keys.addAll(ownedInputs.keySet());
                keys.addAll(ownedTools.keySet());
                for (ItemKey key : keys) {
                    if (key == null) {
                        continue;
                    }
                    long ownedIn = ownedInputs.get(key) == null ? 0L
                        : ownedInputs.get(key)
                            .longValue();
                    long ownedTool = ownedTools.get(key) == null ? 0L
                        : ownedTools.get(key)
                            .longValue();
                    long total = ownedIn + ownedTool;
                    if (total <= 0L) {
                        continue;
                    }
                    int have = stored.get(key) == null ? 0
                        : stored.get(key)
                            .intValue();
                    if (have >= total) {
                        continue;
                    }
                    long missing = total - have;
                    long fromIn = Math.min(ownedIn, missing);
                    if (fromIn > 0L) {
                        subtractOwnerInput(key, fromIn);
                        missing -= fromIn;
                    }
                    if (missing > 0L) {
                        subtractOwnerTool(key, missing);
                        if (ownedTools.get(key) == null) {
                            insertedTools.remove(key);
                            insertedCircuits.remove(key);
                        }
                    }
                }
            }
        }
        if (!ownedFluids.isEmpty()) {
            Map<FluidKey, Integer> fluids = safeInputFluids(target);
            for (FluidKey key : new ArrayList<FluidKey>(ownedFluids.keySet())) {
                long owned = ownedFluids.get(key) == null ? 0L
                    : ownedFluids.get(key)
                        .longValue();
                int have = fluids.get(key) == null ? 0
                    : fluids.get(key)
                        .intValue();
                if (have < owned) {
                    if (have <= 0) {
                        ownedFluids.remove(key);
                    } else {
                        ownedFluids.put(key, Long.valueOf(have));
                    }
                }
            }
        }
        if (insertedSpecial != null) {
            ItemKey current = safeHasSpecialSlot(target) ? safeSpecialSlotItem(target) : null;
            if (current == null || !insertedSpecial.equals(current)) {
                insertedSpecial = null;
            }
        }
    }

    private Prep cleanupOurs(MachineTarget target, Set<ItemKey> requiredTools, ItemKey desiredSpecial) {
        StructuredTarget structured = structuredOf(target);
        if (structured != null) {
            reconcileStructuredLedger(structured);
            for (int i = structuredLedger.entries.size() - 1; i >= 0; i--) {
                StructuredTarget.LedgerEntry entry = structuredLedger.entries.get(i);
                if (entry.amount <= 0L) {
                    structuredLedger.entries.remove(i);
                    continue;
                }
                if (entry.tool && requiredTools.contains(entry.item)) {
                    continue;
                }
                takeStructuredEntry(structured, entry, entry.amount);
                if (entry.amount > 0L) {
                    return Prep.missing(
                        entry.tool ? PrepResult.MISSING_TOOL : PrepResult.IMPOSSIBLE,
                        entry.item,
                        entry.amount,
                        entry.tool ? Localized.key("scc_processing.msg.cannot_take_tool", describe(entry.item))
                            : Localized.key(
                                "scc_processing.msg.cannot_clear",
                                entry.isFluid() ? describeFluid(entry.fluid) : describe(entry.item)));
                }
            }
            for (ItemKey key : new ArrayList<ItemKey>(ownedTools.keySet())) {
                if (requiredTools.contains(key)) {
                    continue;
                }
                long owned = ownedTools.get(key) == null ? 0L
                    : ownedTools.get(key)
                        .longValue();
                if (owned <= 0L) {
                    ownedTools.remove(key);
                    continue;
                }
                int want = (int) Math.min(Integer.MAX_VALUE, owned);
                int removed = safeTakeTool(target, key, want);
                if (removed < want) {
                    removed += safeTakeIngredient(target, key, want - removed);
                }
                if (removed > 0) {
                    addPending(key, removed);
                    subtractOwnerTool(key, removed);
                }
                if (ownedTools.get(key) != null) {
                    return Prep.missing(
                        PrepResult.MISSING_TOOL,
                        key,
                        1L,
                        Localized.key("scc_processing.msg.cannot_take_tool", describe(key)));
                }
                insertedTools.remove(key);
                insertedCircuits.remove(key);
            }
            if ((!pendingReturns.isEmpty() || !pendingFluidReturns.isEmpty()) && !flushPending()) {
                return Prep.of(PrepResult.STORAGE);
            }
            return null;
        }
        if (ownedTools.isEmpty() && ownedInputs.isEmpty() && ownedFluids.isEmpty() && insertedSpecial == null) {
            if ((!pendingReturns.isEmpty() || !pendingFluidReturns.isEmpty()) && !flushPending()) {
                return Prep.of(PrepResult.STORAGE);
            }
            return null;
        }
        for (ItemKey key : new ArrayList<ItemKey>(ownedTools.keySet())) {
            if (requiredTools.contains(key)) {
                continue;
            }
            long owned = ownedTools.get(key) == null ? 0L
                : ownedTools.get(key)
                    .longValue();
            if (owned <= 0L) {
                ownedTools.remove(key);
                continue;
            }
            int want = (int) Math.min(Integer.MAX_VALUE, owned);
            int removed = safeTakeTool(target, key, want);
            if (removed < want) {
                removed += safeTakeIngredient(target, key, want - removed);
            }
            if (removed > 0) {
                addPending(key, removed);
                subtractOwnerTool(key, removed);
            }
            if (ownedTools.get(key) != null) {
                return Prep.missing(
                    PrepResult.MISSING_TOOL,
                    key,
                    1L,
                    Localized.key("scc_processing.msg.cannot_take_tool", describe(key)));
            }
            insertedTools.remove(key);
            insertedCircuits.remove(key);
        }
        for (ItemKey key : new ArrayList<ItemKey>(ownedInputs.keySet())) {
            long owned = ownedInputs.get(key) == null ? 0L
                : ownedInputs.get(key)
                    .longValue();
            if (owned <= 0L) {
                ownedInputs.remove(key);
                continue;
            }
            int want = (int) Math.min(Integer.MAX_VALUE, owned);
            int removed = safeTakeIngredient(target, key, want);
            if (removed < want) {
                removed += safeTakeTool(target, key, want - removed);
            }
            if (removed > 0) {
                addPending(key, removed);
                subtractOwnerInput(key, removed);
            }
            if (ownedInputs.get(key) != null) {
                return Prep
                    .missing(PrepResult.MISSING_TOOL, key, 1L, "Cannot clear our leftover input: " + describe(key));
            }
            ownedInputs.remove(key);
        }
        for (FluidKey key : new ArrayList<FluidKey>(ownedFluids.keySet())) {
            long owned = ownedFluids.get(key) == null ? 0L
                : ownedFluids.get(key)
                    .longValue();
            if (owned <= 0L) {
                ownedFluids.remove(key);
                continue;
            }
            int want = (int) Math.min(Integer.MAX_VALUE, owned);
            int removed = safeTakeFluid(target, key, want);
            if (removed > 0) {
                addPendingFluid(key, removed);
                subtractOwnerFluid(key, removed);
            }
            if (ownedFluids.get(key) != null) {
                return Prep
                    .missing(PrepResult.IMPOSSIBLE, null, 0L, "Cannot take our fluid back: " + describeFluid(key));
            }
            ownedFluids.remove(key);
        }
        if (insertedSpecial != null && !insertedSpecial.equals(desiredSpecial)) {
            ItemKey current = safeHasSpecialSlot(target) ? safeSpecialSlotItem(target) : null;
            if (current != null && insertedSpecial.equals(current)) {
                int taken = safeTakeSpecialItem(target, insertedSpecial, Integer.MAX_VALUE);
                if (taken > 0) {
                    addPending(insertedSpecial, taken);
                }
                if (insertedSpecial.equals(safeSpecialSlotItem(target))) {
                    return Prep.missing(
                        PrepResult.MISSING_TOOL,
                        insertedSpecial,
                        1L,
                        "Cannot take our special item back: " + describe(insertedSpecial));
                }
            }
            insertedSpecial = null;
        }
        if ((!pendingReturns.isEmpty() || !pendingFluidReturns.isEmpty()) && !flushPending()) {
            return Prep.of(PrepResult.STORAGE);
        }
        return null;
    }

    private void addOwnerInput(ItemKey key, long amount) {
        if (key == null || amount <= 0L) {
            return;
        }
        Long current = ownedInputs.get(key);
        ownedInputs.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + amount));
    }

    private void subtractOwnerInput(ItemKey key, long amount) {
        Long current = ownedInputs.get(key);
        if (current == null) {
            return;
        }
        long left = current.longValue() - amount;
        if (left <= 0L) {
            ownedInputs.remove(key);
        } else {
            ownedInputs.put(key, Long.valueOf(left));
        }
    }

    private void addOwnerFluid(FluidKey key, long amount) {
        if (key == null || amount <= 0L) {
            return;
        }
        Long current = ownedFluids.get(key);
        ownedFluids.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + amount));
    }

    private void subtractOwnerFluid(FluidKey key, long amount) {
        Long current = ownedFluids.get(key);
        if (current == null) {
            return;
        }
        long left = current.longValue() - amount;
        if (left <= 0L) {
            ownedFluids.remove(key);
        } else {
            ownedFluids.put(key, Long.valueOf(left));
        }
    }

    private void addOwnerTool(ItemKey key, long amount) {
        if (key == null || amount <= 0L) {
            return;
        }
        Long current = ownedTools.get(key);
        ownedTools.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + amount));
        insertedTools.add(key);
    }

    private void subtractOwnerTool(ItemKey key, long amount) {
        Long current = ownedTools.get(key);
        if (current == null) {
            return;
        }
        long left = current.longValue() - amount;
        if (left <= 0L) {
            ownedTools.remove(key);
        } else {
            ownedTools.put(key, Long.valueOf(left));
        }
    }

    private long ownedInputsCount() {
        long total = 0L;
        for (Long value : ownedInputs.values()) {
            total += value == null ? 0L : value.longValue();
        }
        return total;
    }

    private long ownedFluidsCount() {
        long total = 0L;
        for (Long value : ownedFluids.values()) {
            total += value == null ? 0L : value.longValue();
        }
        return total;
    }

    private long ownedToolsCount() {
        long total = 0L;
        for (Long value : ownedTools.values()) {
            total += value == null ? 0L : value.longValue();
        }
        return total;
    }

    private boolean usesGhostCircuit(MachineTarget target) {
        if (recipe == null || recipe.circuit() == null || !recipe.circuitGhostable()) {
            return false;
        }
        return safeSelectableCircuit(target) && safeAcceptsGhostCircuit(target, recipe.circuit());
    }

    private Set<ItemKey> requiredToolKeys(MachineTarget target, boolean useGhost) {
        List<ItemKey> tools = recipe.toolKeys();
        ItemKey circuit = recipe.circuit();
        ItemKey special = recipe.specialItem();
        boolean needCircuit = circuit != null && !useGhost;
        boolean needSpecial = special != null && !safeHasSpecialSlot(target);
        if (tools.isEmpty() && !needCircuit && !needSpecial) {
            return Collections.emptySet();
        }
        Set<ItemKey> required = new LinkedHashSet<ItemKey>(tools);
        if (needCircuit) {
            required.add(circuit);
        }
        if (needSpecial) {
            required.add(special);
        }
        return required;
    }

    private String prepareGhostCircuit(MachineTarget target, boolean useGhost) {
        if (!safeSelectableCircuit(target)) {
            return null;
        }
        String id = safeId(target);
        if (!ghostSaved || !ghostMachineId.equals(id)) {
            savedGhostCircuit = safeSelectedCircuit(target);
            ghostMachineId = id;
            ghostSaved = true;
        }
        ItemKey desired = useGhost ? recipe.circuit() : null;
        if (Objects.equals(safeSelectedCircuit(target), desired)) {
            return null;
        }
        if (!safeSelectGhostCircuit(target, desired)) {
            return "Cannot " + (desired == null ? "clear" : "select")
                + " GregTech circuit"
                + (desired == null ? "" : ": " + describe(desired));
        }
        if (!Objects.equals(safeSelectedCircuit(target), desired)) {
            return desired == null ? "GregTech circuit slot did not clear"
                : "GregTech rejected circuit: " + describe(desired);
        }
        return null;
    }

    private String missingToolMessage(ItemKey key, boolean useGhost) {
        if (key != null && key.equals(recipe.circuit()) && !useGhost) {
            String name = describe(key);
            if (key.getDamage() != 0) {
                name = name + " #" + key.getDamage();
            }
            return "Missing circuit: " + name;
        }
        if (key != null && key.equals(recipe.specialItem())) {
            return "Missing special item: " + describe(key);
        }
        return Localized.key("scc_processing.msg.missing_tool", describe(key));
    }

    // ---------------------------------------------------------------------------------------------
    // Stopping, salvage and pending returns
    // ---------------------------------------------------------------------------------------------

    private void tickStopping() {
        recoverFlowOwned();
        if (behind) {
            status = stoppingStatus(); // tickBehind takes ours out of the pile
            return;
        }
        if (machine != null) {
            boolean available = safeAvailable(machine);
            if (available) {
                refreshOwnership(machine);
                if (safeBusy(machine) || safeRunning(machine)) {
                    status = stopStatus == Status.CANCELLED ? Status.CANCELLING : stopStatus;
                    return;
                }
                // Only a cancel throws the count away. After every other stop the order may go on elsewhere, and a run
                // that is not counted would be made twice, with ingredients the order does not have.
                collectOutputs(machine, stopStatus != Status.CANCELLED);
                if (!recoverOwnedAndCheckEmpty(machine)) {
                    status = stopStatus == Status.CANCELLED ? Status.CANCELLING : stopStatus;
                    return;
                }
            } else if (!safeSalvageAfterGone(machine)) {
                // Broken controller: its buses still exist in the world; do not take from them.
            }
            releaseMachine();
        }
        if (!flushPending()) {
            status = Status.STORAGE_FULL;
            message = storageFullMessage();
            return;
        }
        syncCreditedRuns();
        phase = Phase.IDLE;
        status = stopStatus;
        placedFluidsThisRun.clear();
        ownedInputs.clear();
        ownedFluids.clear();
        ownedTools.clear();
        insertedTools.clear();
        insertedCircuits.clear();
        insertedSpecial = null;
        structuredLedger.clear();
        if (status == Status.CANCELLED) {
            message = "";
            problemItem = null;
        }
    }

    private boolean isStructuredStoppingPending() {
        return phase == Phase.STOPPING && restoredMachineId != null
            && !restoredMachineId.isEmpty()
            && !structuredLedger.isEmpty();
    }

    private boolean recoverOwnedAndCheckEmpty(MachineTarget target) {
        StructuredTarget structured = structuredOf(target);
        if (structured != null) {
            reconcileStructuredLedger(structured);
            if (!takeAllStructuredLedger(structured)) {
                return false;
            }
            if (insertedSpecial != null) {
                ItemKey current = safeHasSpecialSlot(target) ? safeSpecialSlotItem(target) : null;
                if (current != null && insertedSpecial.equals(current)) {
                    int removed = safeTakeSpecialItem(target, insertedSpecial, Integer.MAX_VALUE);
                    if (removed > 0) {
                        addPending(insertedSpecial, removed);
                    }
                    if (insertedSpecial.equals(safeSpecialSlotItem(target))) {
                        return false;
                    }
                }
                insertedSpecial = null;
            }
            return true;
        }
        for (ItemKey key : new ArrayList<ItemKey>(ownedInputs.keySet())) {
            long owned = ownedInputs.get(key) == null ? 0L
                : ownedInputs.get(key)
                    .longValue();
            if (owned <= 0L) {
                ownedInputs.remove(key);
                continue;
            }
            int want = (int) Math.min(Integer.MAX_VALUE, owned);
            int removed = safeTakeIngredient(target, key, want);
            if (removed < want) {
                removed += safeTakeTool(target, key, want - removed);
            }
            if (removed > 0) {
                addPending(key, removed);
                subtractOwnerInput(key, removed);
            }
            if (ownedInputs.get(key) != null) {
                return false;
            }
        }
        for (FluidKey key : new ArrayList<FluidKey>(ownedFluids.keySet())) {
            long owned = ownedFluids.get(key) == null ? 0L
                : ownedFluids.get(key)
                    .longValue();
            if (owned <= 0L) {
                ownedFluids.remove(key);
                continue;
            }
            int want = (int) Math.min(Integer.MAX_VALUE, owned);
            int removed = safeTakeFluid(target, key, want);
            if (removed > 0) {
                addPendingFluid(key, removed);
                subtractOwnerFluid(key, removed);
            }
            if (ownedFluids.get(key) != null) {
                return false;
            }
        }
        for (ItemKey key : new ArrayList<ItemKey>(ownedTools.keySet())) {
            long owned = ownedTools.get(key) == null ? 0L
                : ownedTools.get(key)
                    .longValue();
            if (owned <= 0L) {
                ownedTools.remove(key);
                continue;
            }
            int want = (int) Math.min(Integer.MAX_VALUE, owned);
            int removed = safeTakeTool(target, key, want);
            if (removed < want) {
                removed += safeTakeIngredient(target, key, want - removed);
            }
            if (removed > 0) {
                addPending(key, removed);
                subtractOwnerTool(key, removed);
            }
            if (ownedTools.get(key) != null) {
                return false;
            }
            insertedTools.remove(key);
            insertedCircuits.remove(key);
        }
        if (insertedSpecial != null) {
            ItemKey current = safeHasSpecialSlot(target) ? safeSpecialSlotItem(target) : null;
            if (current != null && insertedSpecial.equals(current)) {
                int removed = safeTakeSpecialItem(target, insertedSpecial, Integer.MAX_VALUE);
                if (removed > 0) {
                    addPending(insertedSpecial, removed);
                }
                if (insertedSpecial.equals(safeSpecialSlotItem(target))) {
                    return false;
                }
            }
            insertedSpecial = null;
        }
        return true;
    }

    private void beginStop(Status finalStatus, String text, ItemKey item) {
        stopStatus = finalStatus;
        status = finalStatus;
        message = text == null ? "" : text;
        problemItem = item;
        phase = Phase.STOPPING;
    }

    private void addPending(ItemKey key, long amount) {
        if (key == null || amount <= 0L) {
            return;
        }
        Long current = pendingReturns.get(key);
        long updated = (current == null ? 0L : current.longValue()) + amount;
        pendingReturns.put(key, Long.valueOf(updated));
    }

    private String storageFullMessage() {
        if (!pendingFluidReturns.isEmpty()) {
            return Localized.key("scc_processing.msg.waiting_fluid_room");
        }
        return "";
    }

    private void addPendingFluid(FluidKey key, long amount) {
        if (key == null || amount <= 0L) {
            return;
        }
        Long current = pendingFluidReturns.get(key);
        long updated = (current == null ? 0L : current.longValue()) + amount;
        pendingFluidReturns.put(key, Long.valueOf(updated));
    }

    /**
     * Pushes pending fluid returns into the given store; removes only what was accepted.
     * Used when the own fluid store is unavailable (for example while breaking the block).
     */
    public void flushPendingFluidsTo(FluidStore sink) {
        if (pendingFluidReturns.isEmpty() || sink == null) {
            return;
        }
        for (FluidKey key : new ArrayList<FluidKey>(pendingFluidReturns.keySet())) {
            Long value = pendingFluidReturns.get(key);
            long remaining = value == null ? 0L : value.longValue();
            if (remaining <= 0L) {
                pendingFluidReturns.remove(key);
                continue;
            }
            try {
                long filled = sink.fill(key, remaining, false);
                long moved = Math.max(0L, Math.min(remaining, filled));
                remaining -= moved;
                if (moved > 0L && recipe != null
                    && recipe.fluidOnly()
                    && key.equals(recipe.mainFluid())
                    && pendingMainFluidUnits > 0L) {
                    long credited = Math.min(moved, pendingMainFluidUnits);
                    pendingMainFluidUnits -= credited;
                    fluidOutputFlushedUnits += credited;
                }
            } catch (Throwable ignored) {
                // storage unavailable: keep the rest for the next tick
            }
            if (remaining > 0L) {
                pendingFluidReturns.put(key, Long.valueOf(remaining));
            } else {
                pendingFluidReturns.remove(key);
            }
        }
        if (pendingReturns.isEmpty() && pendingFluidReturns.isEmpty()) {
            syncCreditedRuns();
        }
    }

    /** Tries to put all pending items and fluids back into storage; false while something remains. */
    public boolean flushPending() {
        if (pendingReturns.isEmpty() && pendingFluidReturns.isEmpty()) {
            return true;
        }
        if (pendingFluidReturns.isEmpty() && pendingReturns.size() == 1) {
            Map.Entry<ItemKey, Long> only = pendingReturns.entrySet()
                .iterator()
                .next();
            ItemKey key = only.getKey();
            Long value = only.getValue();
            long remaining = value == null ? 0L : value.longValue();
            if (remaining <= 0L) {
                pendingReturns.remove(key);
            } else {
                while (remaining > 0L) {
                    int stackSize = maxStack(key);
                    int chunk = (int) Math.min(remaining, stackSize);
                    ItemStack offered = key.toStack(chunk);
                    ItemStack left;
                    try {
                        left = storage.insert(offered, false);
                    } catch (Throwable ignored) {
                        SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
                        left = offered;
                    }
                    int leftCount = left == null ? 0 : Math.max(0, left.stackSize);
                    int moved = chunk - leftCount;
                    if (moved <= 0) {
                        break;
                    }
                    if (recipe != null && key.equals(recipe.output()) && pendingMainUnits > 0L) {
                        long credited = Math.min(moved, pendingMainUnits);
                        pendingMainUnits -= credited;
                        outputFlushedUnits += credited;
                    }
                    remaining -= moved;
                }
                if (remaining > 0L) {
                    pendingReturns.put(key, Long.valueOf(remaining));
                } else {
                    pendingReturns.remove(key);
                }
            }
            if (!pendingReturns.isEmpty() || !pendingFluidReturns.isEmpty()) {
                return false;
            }
            syncCreditedRuns();
            return true;
        }
        List<ItemKey> keys = new ArrayList<ItemKey>(pendingReturns.keySet());
        for (ItemKey key : keys) {
            Long value = pendingReturns.get(key);
            long remaining = value == null ? 0L : value.longValue();
            if (remaining <= 0L) {
                pendingReturns.remove(key);
                continue;
            }
            while (remaining > 0L) {
                int stackSize = maxStack(key);
                int chunk = (int) Math.min(remaining, stackSize);
                ItemStack offered = key.toStack(chunk);
                ItemStack left;
                try {
                    left = storage.insert(offered, false);
                } catch (Throwable ignored) {
                    SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
                    left = offered;
                }
                int leftCount = left == null ? 0 : Math.max(0, left.stackSize);
                int moved = chunk - leftCount;
                if (moved <= 0) {
                    break;
                }
                if (recipe != null && key.equals(recipe.output()) && pendingMainUnits > 0L) {
                    long credited = Math.min(moved, pendingMainUnits);
                    pendingMainUnits -= credited;
                    outputFlushedUnits += credited;
                }
                remaining -= moved;
            }
            if (remaining > 0L) {
                pendingReturns.put(key, Long.valueOf(remaining));
            } else {
                pendingReturns.remove(key);
            }
        }
        for (FluidKey key : new ArrayList<FluidKey>(pendingFluidReturns.keySet())) {
            Long value = pendingFluidReturns.get(key);
            long remaining = value == null ? 0L : value.longValue();
            if (remaining <= 0L) {
                pendingFluidReturns.remove(key);
                continue;
            }
            try {
                long filled = fluidStore.fill(key, remaining, false);
                long moved = Math.max(0L, Math.min(remaining, filled));
                remaining -= moved;
                if (moved > 0L && recipe != null
                    && recipe.fluidOnly()
                    && key.equals(recipe.mainFluid())
                    && pendingMainFluidUnits > 0L) {
                    long credited = Math.min(moved, pendingMainFluidUnits);
                    pendingMainFluidUnits -= credited;
                    fluidOutputFlushedUnits += credited;
                }
            } catch (Throwable ignored) {
                SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
                // storage unavailable: keep the rest for the next tick
            }
            if (remaining > 0L) {
                pendingFluidReturns.put(key, Long.valueOf(remaining));
            } else {
                pendingFluidReturns.remove(key);
            }
        }
        if (!pendingReturns.isEmpty() || !pendingFluidReturns.isEmpty()) {
            return false;
        }
        syncCreditedRuns();
        return true;
    }

    private ItemStack extractQuietly(ItemKey key, int amount) {
        if (key == null || amount <= 0) {
            return null;
        }
        try {
            return storage.extract(key, amount, false);
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return null;
        }
    }

    private long drainFluid(FluidKey key, int amount) {
        if (key == null || amount <= 0) {
            return 0L;
        }
        try {
            long drained = fluidStore.drain(key, amount, false);
            return Math.max(0L, Math.min(amount, drained));
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return 0L;
        }
    }

    private long safeStorageCount(ItemKey key) {
        if (key == null) {
            return 0L;
        }
        try {
            return Math.max(0L, storage.count(key));
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return 0L;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // NBT
    // ---------------------------------------------------------------------------------------------

    public NBTTagCompound writeToNBT() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("recipe", recipe == null ? new NBTTagCompound() : RecipeNbt.writeRecipe(recipe));
        tag.setLong("targetAmount", targetAmount);
        tag.setLong("runsPlanned", runsPlanned);
        tag.setLong("runsDone", runsDone);
        tag.setLong("runsSent", runsSent);
        tag.setLong("totalOutput", totalOutput);
        tag.setLong("seedsTaken", seedsTaken);
        tag.setLong("delivered", delivered);
        tag.setString("status", status == null ? Status.IDLE.name() : status.name());
        tag.setString("phase", phase == null ? Phase.IDLE.name() : phase.name());
        tag.setString("stopStatus", stopStatus == null ? Status.IDLE.name() : stopStatus.name());
        tag.setString("message", message == null ? "" : message);
        tag.setTag("problemItem", problemItem == null ? new NBTTagCompound() : RecipeNbt.writeKey(problemItem));
        tag.setBoolean("cancelRequested", cancelRequested);
        tag.setBoolean("windingDown", windingDown);
        if (seenBehind != null) {
            NBTTagCompound other = new NBTTagCompound();
            seenBehind.key.toStack(1)
                .writeToNBT(other);
            tag.setTag("behindItem", other);
            tag.setInteger("behindCount", seenBehind.count);
        }
        if (behind) {
            tag.setBoolean("behind", true);
        }
        tag.setLong("runOutputTaken", runOutputTaken);
        tag.setLong("outputTakenUnits", outputTakenUnits);
        tag.setLong("outputFlushedUnits", outputFlushedUnits);
        tag.setLong("pendingMainUnits", pendingMainUnits);
        tag.setLong("pendingMainFluidUnits", pendingMainFluidUnits);
        tag.setLong("fluidOutputFlushedUnits", fluidOutputFlushedUnits);
        tag.setString("foreignReport", foreignReport == null ? "" : foreignReport);
        tag.setString("ownerKey", ownerKey == null ? "" : ownerKey);
        tag.setTag("pendingReturns", RecipeNbt.writeMap(pendingReturns));
        tag.setTag("placedThisRun", RecipeNbt.writeMap(placedThisRun));
        tag.setTag("pendingFluidReturns", RecipeNbt.writeFluidMap(pendingFluidReturns));
        tag.setTag("placedFluidsThisRun", RecipeNbt.writeFluidMap(placedFluidsThisRun));
        tag.setTag("ownedInputs", RecipeNbt.writeMap(ownedInputs));
        tag.setTag("ownedFluids", RecipeNbt.writeFluidMap(ownedFluids));
        tag.setTag("ownedTools", RecipeNbt.writeMap(ownedTools));
        tag.setTag("collectedByproducts", RecipeNbt.writeMap(collectedByproducts));
        tag.setTag("collectedFluidOutputs", RecipeNbt.writeFluidMap(collectedFluidOutputs));
        tag.setTag("lingeringTools", RecipeNbt.writeMap(lingeringTools));
        if (lingeringSpecial != null) {
            tag.setTag("lingeringSpecial", RecipeNbt.writeKey(lingeringSpecial));
        }
        tag.setString("lingeringMachineId", lingeringMachineId == null ? "" : lingeringMachineId);
        NBTTagList tools = new NBTTagList();
        for (ItemKey key : insertedTools) {
            tools.appendTag(RecipeNbt.writeKey(key));
        }
        tag.setTag("insertedTools", tools);
        NBTTagList circuits = new NBTTagList();
        for (ItemKey key : insertedCircuits) {
            circuits.appendTag(RecipeNbt.writeKey(key));
        }
        tag.setTag("insertedCircuits", circuits);
        if (insertedSpecial != null) {
            tag.setTag("insertedSpecial", RecipeNbt.writeKey(insertedSpecial));
        }
        NBTTagList ledger = new NBTTagList();
        for (StructuredTarget.LedgerEntry entry : structuredLedger.entries) {
            if (entry == null || entry.amount <= 0L) {
                continue;
            }
            NBTTagCompound one = new NBTTagCompound();
            one.setString("role", entry.role.name());
            one.setInteger("number", entry.number);
            one.setInteger("x", entry.x);
            one.setInteger("y", entry.y);
            one.setInteger("z", entry.z);
            one.setBoolean("tool", entry.tool);
            one.setLong("amount", entry.amount);
            if (entry.item != null) {
                one.setTag("item", RecipeNbt.writeKey(entry.item));
            }
            if (entry.fluid != null) {
                one.setTag("fluid", RecipeNbt.writeFluidKey(entry.fluid));
            }
            ledger.appendTag(one);
        }
        tag.setTag("structuredLedger", ledger);
        tag.setBoolean("savedMachineMode", savedMachineMode);
        tag.setString("savedMachineModeMachineId", savedMachineModeMachineId == null ? "" : savedMachineModeMachineId);
        tag.setInteger("savedMachineModeValue", savedMachineModeValue);
        tag.setBoolean("ghostSaved", ghostSaved);
        if (ghostSaved) {
            tag.setString("ghostMachineId", ghostMachineId == null ? "" : ghostMachineId);
            tag.setTag(
                "savedGhost",
                savedGhostCircuit == null ? new NBTTagCompound() : RecipeNbt.writeKey(savedGhostCircuit));
        }
        String id = machine == null ? restoredMachineId : safeId(machine);
        tag.setString("machineId", id == null ? "" : id);
        if (machineX != Integer.MIN_VALUE) {
            tag.setIntArray("machinePlace", new int[] { machineX, machineY, machineZ });
        }
        NBTTagList stagedList = new NBTTagList();
        for (StagedItem staged : flowStaged) {
            if (staged == null || staged.key == null || staged.count <= 0) {
                continue;
            }
            NBTTagCompound one = new NBTTagCompound();
            one.setTag("key", RecipeNbt.writeKey(staged.key));
            one.setInteger("count", staged.count);
            one.setInteger("t", staged.route.target());
            one.setInteger("s", staged.route.slot());
            one.setInteger("w", staged.route.wave());
            stagedList.appendTag(one);
        }
        if (stagedList.tagCount() > 0) {
            tag.setTag("flowStaged", stagedList);
        }
        NBTTagList portItems = new NBTTagList();
        for (Map.Entry<Integer, Map<ItemKey, Long>> port : ownedPortItems.entrySet()) {
            for (Map.Entry<ItemKey, Long> entry : port.getValue()
                .entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null
                    || entry.getValue()
                        .longValue() <= 0L) {
                    continue;
                }
                NBTTagCompound one = new NBTTagCompound();
                one.setInteger(
                    "port",
                    port.getKey()
                        .intValue());
                one.setTag("key", RecipeNbt.writeKey(entry.getKey()));
                one.setLong(
                    "count",
                    entry.getValue()
                        .longValue());
                portItems.appendTag(one);
            }
        }
        if (portItems.tagCount() > 0) {
            tag.setTag("flowPortItems", portItems);
        }
        NBTTagList portFluids = new NBTTagList();
        for (Map.Entry<Integer, Map<FluidKey, Long>> port : ownedPortFluids.entrySet()) {
            for (Map.Entry<FluidKey, Long> entry : port.getValue()
                .entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null
                    || entry.getValue()
                        .longValue() <= 0L) {
                    continue;
                }
                NBTTagCompound one = new NBTTagCompound();
                one.setInteger(
                    "port",
                    port.getKey()
                        .intValue());
                one.setTag("fluid", RecipeNbt.writeFluidKey(entry.getKey()));
                one.setLong(
                    "count",
                    entry.getValue()
                        .longValue());
                portFluids.appendTag(one);
            }
        }
        if (portFluids.tagCount() > 0) {
            tag.setTag("flowPortFluids", portFluids);
        }
        return tag;
    }

    public void readFromNBT(NBTTagCompound tag) {
        reset();
        if (tag == null) {
            status = Status.IDLE;
            phase = Phase.IDLE;
            return;
        }
        recipe = RecipeNbt.readRecipe(tag.getCompoundTag("recipe"));
        simpleRecipe = isSimpleRecipe(recipe);
        targetAmount = tag.getLong("targetAmount");
        runsPlanned = tag.getLong("runsPlanned");
        runsDone = tag.getLong("runsDone");
        runsSent = tag.hasKey("runsSent") ? tag.getLong("runsSent") : runsDone;
        totalOutput = tag.getLong("totalOutput");
        seedsTaken = tag.getLong("seedsTaken");
        delivered = tag.getLong("delivered");
        outputTakenUnits = tag.getLong("outputTakenUnits");
        outputFlushedUnits = tag.getLong("outputFlushedUnits");
        pendingMainUnits = tag.getLong("pendingMainUnits");
        pendingMainFluidUnits = tag.getLong("pendingMainFluidUnits");
        fluidOutputFlushedUnits = tag.getLong("fluidOutputFlushedUnits");
        runOutputTaken = tag.getLong("runOutputTaken");
        foreignReport = tag.getString("foreignReport");
        String key = tag.getString("ownerKey");
        if (key != null && !key.trim()
            .isEmpty()) {
            ownerKey = key;
        }
        try {
            status = Status.valueOf(tag.getString("status"));
        } catch (RuntimeException ignored) {
            status = Status.IDLE;
        }
        try {
            phase = Phase.valueOf(tag.getString("phase"));
        } catch (RuntimeException ignored) {
            phase = Phase.IDLE;
        }
        try {
            stopStatus = Status.valueOf(tag.getString("stopStatus"));
        } catch (RuntimeException ignored) {
            stopStatus = Status.IDLE;
        }
        message = tag.getString("message");
        problemItem = RecipeNbt.readKey(tag.getCompoundTag("problemItem"));
        cancelRequested = tag.getBoolean("cancelRequested");
        windingDown = tag.getBoolean("windingDown");
        pendingReturns.clear();
        pendingReturns.putAll(RecipeNbt.readMap(tag.getCompoundTag("pendingReturns")));
        placedThisRun.clear();
        placedThisRun.putAll(RecipeNbt.readMap(tag.getCompoundTag("placedThisRun")));
        pendingFluidReturns.clear();
        pendingFluidReturns.putAll(RecipeNbt.readFluidMap(tag.getCompoundTag("pendingFluidReturns")));
        placedFluidsThisRun.clear();
        placedFluidsThisRun.putAll(RecipeNbt.readFluidMap(tag.getCompoundTag("placedFluidsThisRun")));
        ownedInputs.clear();
        ownedInputs.putAll(RecipeNbt.readMap(tag.getCompoundTag("ownedInputs")));
        ownedFluids.clear();
        ownedFluids.putAll(RecipeNbt.readFluidMap(tag.getCompoundTag("ownedFluids")));
        ownedTools.clear();
        ownedTools.putAll(RecipeNbt.readMap(tag.getCompoundTag("ownedTools")));
        collectedByproducts.clear();
        collectedByproducts.putAll(RecipeNbt.readMap(tag.getCompoundTag("collectedByproducts")));
        collectedFluidOutputs.clear();
        collectedFluidOutputs.putAll(RecipeNbt.readFluidMap(tag.getCompoundTag("collectedFluidOutputs")));
        lingeringTools.clear();
        lingeringTools.putAll(RecipeNbt.readMap(tag.getCompoundTag("lingeringTools")));
        lingeringSpecial = tag.hasKey("lingeringSpecial", 10)
            ? RecipeNbt.readKey(tag.getCompoundTag("lingeringSpecial"))
            : null;
        lingeringMachineId = tag.getString("lingeringMachineId");
        if (ownedInputs.isEmpty() && !placedThisRun.isEmpty()) {
            ownedInputs.putAll(placedThisRun);
        }
        if (ownedFluids.isEmpty() && !placedFluidsThisRun.isEmpty()) {
            ownedFluids.putAll(placedFluidsThisRun);
        }
        insertedTools.clear();
        NBTTagList tools = tag.getTagList("insertedTools", 10);
        for (int i = 0; i < tools.tagCount(); i++) {
            ItemKey tool = RecipeNbt.readKey(tools.getCompoundTagAt(i));
            if (tool != null) {
                insertedTools.add(tool);
                if (!ownedTools.containsKey(tool)) {
                    addOwnerTool(tool, 1L);
                }
            }
        }
        insertedCircuits.clear();
        NBTTagList circuits = tag.getTagList("insertedCircuits", 10);
        for (int i = 0; i < circuits.tagCount(); i++) {
            ItemKey circuit = RecipeNbt.readKey(circuits.getCompoundTagAt(i));
            if (circuit != null) {
                insertedCircuits.add(circuit);
            }
        }
        insertedSpecial = tag.hasKey("insertedSpecial", 10) ? RecipeNbt.readKey(tag.getCompoundTag("insertedSpecial"))
            : null;
        structuredLedger.clear();
        NBTTagList ledger = tag.getTagList("structuredLedger", 10);
        for (int i = 0; i < ledger.tagCount(); i++) {
            NBTTagCompound one = ledger.getCompoundTagAt(i);
            if (one == null) {
                continue;
            }
            MultiblockStructure.Role role = null;
            String roleName = one.getString("role");
            try {
                role = MultiblockStructure.Role.valueOf(roleName);
            } catch (RuntimeException ignored) {
                for (MultiblockStructure.Role candidate : MultiblockStructure.Role.values()) {
                    if (candidate.id()
                        .equals(roleName)) {
                        role = candidate;
                        break;
                    }
                }
            }
            if (role == null) {
                continue;
            }
            ItemKey item = one.hasKey("item", 10) ? RecipeNbt.readKey(one.getCompoundTag("item")) : null;
            FluidKey fluid = one.hasKey("fluid", 10) ? RecipeNbt.readFluidKey(one.getCompoundTag("fluid")) : null;
            long amount = one.getLong("amount");
            if (amount <= 0L || (item == null && fluid == null)) {
                continue;
            }
            structuredLedger.entries.add(
                new StructuredTarget.LedgerEntry(
                    role,
                    one.getInteger("number"),
                    one.getInteger("x"),
                    one.getInteger("y"),
                    one.getInteger("z"),
                    item,
                    fluid,
                    one.getBoolean("tool"),
                    amount));
        }
        savedMachineMode = tag.getBoolean("savedMachineMode");
        savedMachineModeMachineId = savedMachineMode ? tag.getString("savedMachineModeMachineId") : "";
        savedMachineModeValue = savedMachineMode ? tag.getInteger("savedMachineModeValue") : 0;
        ghostSaved = tag.getBoolean("ghostSaved");
        ghostMachineId = ghostSaved ? tag.getString("ghostMachineId") : "";
        savedGhostCircuit = ghostSaved ? RecipeNbt.readKey(tag.getCompoundTag("savedGhost")) : null;
        restoredMachineId = tag.getString("machineId");
        behind = tag.getBoolean("behind") && !restoredMachineId.isEmpty();
        seenClaim = null;
        ItemStack waiting = tag.hasKey("behindItem") ? ItemStack.loadItemStackFromNBT(tag.getCompoundTag("behindItem"))
            : null;
        seenBehind = waiting == null || restoredMachineId.isEmpty() ? null
            : new MachineClaims.Behind(null, ItemKey.of(waiting), tag.getInteger("behindCount"));
        behindWait = 0;
        int[] place = tag.getIntArray("machinePlace");
        if (place.length == 3) {
            machineX = place[0];
            machineY = place[1];
            machineZ = place[2];
        }
        machine = null;
        activeSettings = null;
        activePowered = false;
        lastProgress = -1;
        progressSameTicks = 0;
        lastStallReason = "";
        flowStaged.clear();
        NBTTagList stagedList = tag.getTagList("flowStaged", 10);
        for (int i = 0; i < stagedList.tagCount() && i < 4096; i++) {
            NBTTagCompound one = stagedList.getCompoundTagAt(i);
            if (one == null) {
                continue;
            }
            ItemKey stagedKey = RecipeNbt.readKey(one.getCompoundTag("key"));
            int count = one.getInteger("count");
            if (stagedKey != null && count > 0) {
                flowStaged.add(
                    new StagedItem(
                        stagedKey,
                        count,
                        new RecipeFlow.Route(one.getInteger("t"), one.getInteger("s"), one.getInteger("w"))));
            }
        }
        ownedPortItems.clear();
        NBTTagList portItems = tag.getTagList("flowPortItems", 10);
        for (int i = 0; i < portItems.tagCount() && i < 4096; i++) {
            NBTTagCompound one = portItems.getCompoundTagAt(i);
            ItemKey portItemKey = RecipeNbt.readKey(one.getCompoundTag("key"));
            long count = one.getLong("count");
            if (portItemKey == null || count <= 0L) {
                continue;
            }
            Integer port = Integer.valueOf(Math.max(0, one.getInteger("port")));
            Map<ItemKey, Long> map = ownedPortItems.get(port);
            if (map == null) {
                map = new LinkedHashMap<ItemKey, Long>();
                ownedPortItems.put(port, map);
            }
            Long current = map.get(portItemKey);
            map.put(portItemKey, Long.valueOf((current == null ? 0L : current.longValue()) + count));
        }
        ownedPortFluids.clear();
        NBTTagList portFluids = tag.getTagList("flowPortFluids", 10);
        for (int i = 0; i < portFluids.tagCount() && i < 4096; i++) {
            NBTTagCompound one = portFluids.getCompoundTagAt(i);
            FluidKey portFluidKey = RecipeNbt.readFluidKey(one.getCompoundTag("fluid"));
            long count = one.getLong("count");
            if (portFluidKey == null || count <= 0L) {
                continue;
            }
            Integer port = Integer.valueOf(Math.max(0, one.getInteger("port")));
            Map<FluidKey, Long> map = ownedPortFluids.get(port);
            if (map == null) {
                map = new LinkedHashMap<FluidKey, Long>();
                ownedPortFluids.put(port, map);
            }
            Long current = map.get(portFluidKey);
            map.put(portFluidKey, Long.valueOf((current == null ? 0L : current.longValue()) + count));
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Salvage and machine release
    // ---------------------------------------------------------------------------------------------

    /** Best-effort recovery of everything we put into a machine that is about to disappear. */
    private void salvage(MachineTarget target) {
        if (target == null) {
            return;
        }
        refreshOwnership(target);
        collectOutputs(target, false);
        recoverOwnedAndCheckEmpty(target);
        flushPending();
    }

    private void releaseMachine() {
        if (machine == null) {
            return;
        }
        leaveBehind();
        seenBehind = null;
        seenClaim = null;
        restoreMachineMode(machine);
        restoreGhostSelection(machine);
        try {
            machine.release(ownerKey);
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            // foreign machine
        }
        machine = null;
        restoredMachineId = "";
        forgetPlace();
        activeSettings = null;
        activePowered = false;
    }

    private void restoreMachineMode(MachineTarget target) {
        if (!savedMachineMode || target == null) {
            return;
        }
        StructuredTarget structured = structuredOf(target);
        if (structured == null) {
            return;
        }
        String id = safeId(target);
        if (savedMachineModeMachineId != null && !savedMachineModeMachineId.isEmpty()
            && !savedMachineModeMachineId.equals(id)) {
            return;
        }
        if (!structured.supportsMachineModeSwitch()) {
            savedMachineMode = false;
            savedMachineModeMachineId = "";
            return;
        }
        if (structured.currentMachineMode() != savedMachineModeValue) {
            if (!structured.applyMachineMode(savedMachineModeValue)) {
                return;
            }
        }
        if (structured.currentMachineMode() == savedMachineModeValue) {
            savedMachineMode = false;
            savedMachineModeMachineId = "";
        }
    }

    private void restoreGhostSelection(MachineTarget target) {
        if (!ghostSaved || target == null) {
            return;
        }
        if (!ghostMachineId.isEmpty() && !ghostMachineId.equals(safeId(target))) {
            return;
        }
        if (!safeSelectableCircuit(target)) {
            return;
        }
        if (safeSelectGhostCircuit(target, savedGhostCircuit)) {
            ghostSaved = false;
            ghostMachineId = "";
            savedGhostCircuit = null;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Safe machine calls
    // ---------------------------------------------------------------------------------------------

    private static Status classifyStall(String reason) {
        if (reason == null) {
            return Status.WAITING_STALLED;
        }
        String lower = reason.toLowerCase(Locale.ROOT);
        if (lower.contains("foreign")) {
            return Status.WAITING_FOREIGN;
        }
        if (lower.contains("maintenance") || lower.contains("repair")) {
            return Status.WAITING_MAINTENANCE;
        }
        if (lower.contains("voltage") || lower.contains("tier")) {
            return Status.WAITING_VOLTAGE;
        }
        if (lower.contains("power") || lower.contains("energy") || lower.contains("fuel")) {
            return Status.WAITING_POWER;
        }
        if (lower.contains("output")
            && (lower.contains("full") || lower.contains("room") || lower.contains("blocked"))) {
            return Status.WAITING_OUTPUT_FULL;
        }
        if (lower.contains("redstone") || lower.contains("signal")) {
            return Status.WAITING_REDSTONE;
        }
        return Status.WAITING_STALLED;
    }

    private static String safeId(MachineTarget target) {
        try {
            return target.id() == null ? "" : target.id();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return "";
        }
    }

    private static Object safeIdentity(MachineTarget target) {
        try {
            return target.machineIdentity();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return target;
        }
    }

    private static boolean safeSalvageAfterGone(MachineTarget target) {
        try {
            return target.salvageAfterGone();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return false;
        }
    }

    private static int maxStack(ItemKey key) {
        try {
            ItemStack stack = key.toStack(1);
            int size = stack.getMaxStackSize();
            return size > 0 ? size : 64;
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return 64;
        }
    }

    private boolean safeMatches(MachineTarget target) {
        try {
            return StructuredTarget.matches(recipe, target);
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return false;
        }
    }

    private boolean safeAvailable(MachineTarget target) {
        try {
            return target.available();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return false;
        }
    }

    private boolean safeBusy(MachineTarget target) {
        try {
            return target.busy() && !worksForOther(target);
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return true;
        }
    }

    private boolean safeRecognised(MachineTarget target) {
        try {
            return target.recognised();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return false;
        }
    }

    private boolean safeRunning(MachineTarget target) {
        try {
            return target.running() && !worksForOther(target);
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return false;
        }
    }

    private int safeProgress(MachineTarget target) {
        try {
            return worksForOther(target) ? -1 : target.progress();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return -1;
        }
    }

    private String safeStallReason(MachineTarget target, TaughtRecipe value) {
        try {
            String reason = worksForOther(target) ? null : target.stallReason(value);
            return reason == null || reason.trim()
                .isEmpty() ? null : reason;
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return null;
        }
    }

    private Object safeOwner(MachineTarget target) {
        try {
            return target.owner();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return null;
        }
    }

    private boolean safeClaim(MachineTarget target) {
        try {
            return target.claim(ownerKey);
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return false;
        }
    }

    private int safeCountTool(MachineTarget target, ItemKey key) {
        try {
            return Math.max(0, target.countTool(key) - notMine(target, key));
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return 0;
        }
    }

    private int safeInsertTool(MachineTarget target, ItemKey key, int count) {
        try {
            return Math.max(0, Math.min(count, target.insertTool(key, count)));
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return 0;
        }
    }

    private int safeTakeTool(MachineTarget target, ItemKey key, int count) {
        try {
            int most = behindMe(target) == null ? count : Math.min(count, safeCountTool(target, key));
            return most <= 0 ? 0 : Math.max(0, Math.min(most, target.takeTool(key, most)));
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return 0;
        }
    }

    private int safeCountIngredient(MachineTarget target, ItemKey key) {
        try {
            return Math.max(0, target.countIngredient(key) - notMine(target, key));
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return 0;
        }
    }

    private int safeInsertIngredient(MachineTarget target, ItemKey key, int count) {
        try {
            return Math.max(0, Math.min(count, target.insertIngredient(key, count)));
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return 0;
        }
    }

    private int safeTakeIngredient(MachineTarget target, ItemKey key, int count) {
        try {
            int most = behindMe(target) == null ? count : Math.min(count, safeCountIngredient(target, key));
            return most <= 0 ? 0 : Math.max(0, Math.min(most, target.takeIngredient(key, most)));
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return 0;
        }
    }

    private Map<ItemKey, Integer> safeOutputContents(MachineTarget target) {
        try {
            Map<ItemKey, Integer> map = target.outputContents();
            return map == null ? Collections.<ItemKey, Integer>emptyMap() : map;
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return Collections.emptyMap();
        }
    }

    private int safeTakeOutput(MachineTarget target, ItemKey key, int count) {
        try {
            return Math.max(0, Math.min(count, target.takeOutput(key, count)));
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return 0;
        }
    }

    private int safeCountFluid(MachineTarget target, FluidKey key) {
        try {
            return Math.max(0, target.countFluid(key));
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return 0;
        }
    }

    private int safeInsertFluid(MachineTarget target, FluidKey key, int amount) {
        try {
            return Math.max(0, Math.min(amount, target.insertFluid(key, amount)));
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return 0;
        }
    }

    private int safeTakeFluid(MachineTarget target, FluidKey key, int amount) {
        try {
            return Math.max(0, Math.min(amount, target.takeFluid(key, amount)));
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return 0;
        }
    }

    private Map<ItemKey, Integer> safeInputContents(MachineTarget target) {
        try {
            Map<ItemKey, Integer> map = target.inputContents();
            return map == null ? Collections.<ItemKey, Integer>emptyMap() : onlyMine(target, map);
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return Collections.emptyMap();
        }
    }

    private Map<ItemKey, Integer> safeStoredItemContents(MachineTarget target) {
        try {
            Map<ItemKey, Integer> map = target.storedItemContents();
            return map == null ? Collections.<ItemKey, Integer>emptyMap() : onlyMine(target, map);
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return Collections.emptyMap();
        }
    }

    private boolean safeHasStoredItemContents(MachineTarget target) {
        try {
            return target != null && target.hasStoredItemContents()
                && (behindMe(target) == null || !safeStoredItemContents(target).isEmpty());
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return false;
        }
    }

    private static boolean safeHasInputFluidContents(MachineTarget target) {
        try {
            return target != null && target.hasInputFluidContents();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return false;
        }
    }

    private static boolean safeHasOutputItemContents(MachineTarget target) {
        try {
            return target != null && target.hasOutputItemContents();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return false;
        }
    }

    private static boolean safeHasOutputFluidContents(MachineTarget target) {
        try {
            return target != null && target.hasOutputFluidContents();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return false;
        }
    }

    private Map<FluidKey, Integer> safeInputFluids(MachineTarget target) {
        try {
            Map<FluidKey, Integer> map = target.inputFluids();
            return map == null ? Collections.<FluidKey, Integer>emptyMap() : map;
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return Collections.emptyMap();
        }
    }

    private Map<FluidKey, Integer> safeOutputFluids(MachineTarget target) {
        try {
            Map<FluidKey, Integer> map = target.outputFluids();
            return map == null ? Collections.<FluidKey, Integer>emptyMap() : map;
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return Collections.emptyMap();
        }
    }

    private int safeTakeOutputFluid(MachineTarget target, FluidKey key, int amount) {
        if (target == null || key == null || amount <= 0) {
            return 0;
        }
        try {
            return Math.max(0, Math.min(amount, target.takeOutputFluid(key, amount)));
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return 0;
        }
    }

    private String safeBeginRecipe(MachineTarget target, TaughtRecipe value) {
        try {
            String reason = target.beginRecipe(value);
            return reason == null || reason.trim()
                .isEmpty() ? null : reason;
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return "Cannot prepare machine: " + ignored.getClass()
                .getSimpleName();
        }
    }

    private boolean safeSelectableCircuit(MachineTarget target) {
        try {
            return target.selectableCircuit();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return false;
        }
    }

    private ItemKey safeSelectedCircuit(MachineTarget target) {
        try {
            return target.selectedCircuit();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return null;
        }
    }

    private boolean safeAcceptsGhostCircuit(MachineTarget target, ItemKey key) {
        try {
            return target.acceptsGhostCircuit(key);
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return false;
        }
    }

    private boolean safeSelectGhostCircuit(MachineTarget target, ItemKey key) {
        try {
            return target.selectGhostCircuit(key);
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return false;
        }
    }

    private boolean safeHasSpecialSlot(MachineTarget target) {
        try {
            return target.hasSpecialSlot();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return false;
        }
    }

    private ItemKey safeSpecialSlotItem(MachineTarget target) {
        try {
            return target.specialSlotItem();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return null;
        }
    }

    private int safeInsertSpecialItem(MachineTarget target, ItemKey key, int count) {
        try {
            return Math.max(0, Math.min(count, target.insertSpecialItem(key, count)));
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return 0;
        }
    }

    private int safeTakeSpecialItem(MachineTarget target, ItemKey key, int count) {
        try {
            return Math.max(0, Math.min(count, target.takeSpecialItem(key, count)));
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return 0;
        }
    }

    private String safeRefusal(MachineTarget target) {
        try {
            String reason = target.refusal(recipe);
            return reason == null || reason.trim()
                .isEmpty() ? null : reason;
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            return null;
        }
    }

    private static String describeFluid(FluidKey key) {
        if (key == null) {
            return Localized.key("scc_processing.msg.unknown_fluid");
        }
        return key.getName();
    }

    private static String describe(ItemKey key) {
        if (key == null) {
            return Localized.key("scc_processing.msg.unknown_item");
        }
        try {
            ItemStack stack = key.toStack(1);
            String name = stack.getDisplayName();
            if (name != null && !name.trim()
                .isEmpty()) {
                return name;
            }
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            // fall through
        }
        try {
            String name = key.getItem()
                .getUnlocalizedName();
            if (name != null && !name.trim()
                .isEmpty()) {
                return name;
            }
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "ProcessingEngine call failed", ignored);
            // fall through
        }
        return key.toString();
    }
}
