/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Processing rules 1-7 (tools and moulds, output slot only, wait for the result, self-consuming
 * recipes, one machine and several machines, cancel) adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/ProcessingCalculatorBlockEntity.java, network/CraftJob.java and
 * compat/ae2/Ae2Inscribers.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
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
 * <li>a run counts only after its result came out and all consumed inputs are gone from the
 * machine;</li>
 * <li>nothing is inserted while {@link MachineTarget#busy()} is true;</li>
 * <li>a tool already in the machine counts as available;</li>
 * <li>a self-consuming recipe runs ceil(needed / net gain) times with one seed reserved and
 * counted as returned; net gain <= 0 is refused, a missing seed names the item.</li>
 * </ol>
 */
public final class ProcessingEngine {

    public enum Status {
        IDLE,
        PREPARING,
        WAITING_MACHINE,
        WAITING_BUSY,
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

    private final ItemStore storage;
    private FluidStore fluidStore = FluidStore.empty();
    private final Object owner = new Object();

    private TaughtRecipe recipe;
    private long targetAmount;
    private long runsPlanned;
    private long runsDone;
    private long totalOutput;
    private long seedsTaken;
    private long delivered;
    private Status status = Status.IDLE;
    private Phase phase = Phase.IDLE;
    private Status stopStatus = Status.IDLE;
    private String message = "";
    private ItemKey problemItem;
    private MachineTarget machine;
    private String restoredMachineId = "";
    private boolean cancelRequested;
    private long runOutputTaken;
    private final Map<ItemKey, Long> pendingReturns = new LinkedHashMap<ItemKey, Long>();
    private final Map<ItemKey, Long> placedThisRun = new LinkedHashMap<ItemKey, Long>();
    private final Map<FluidKey, Long> pendingFluidReturns = new LinkedHashMap<FluidKey, Long>();
    private final Map<FluidKey, Long> placedFluidsThisRun = new LinkedHashMap<FluidKey, Long>();
    private final Set<ItemKey> insertedTools = new LinkedHashSet<ItemKey>();
    private final Set<ItemKey> insertedCircuits = new LinkedHashSet<ItemKey>();
    private ItemKey insertedSpecial;
    private boolean ghostSaved;
    private String ghostMachineId = "";
    private ItemKey savedGhostCircuit;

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

    public TaughtRecipe recipe() {
        return recipe;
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

    public long runsDone() {
        return runsDone;
    }

    /** Net target items delivered so far (after seed accounting for self-consuming recipes). */
    public long delivered() {
        return delivered;
    }

    public String machineId() {
        if (machine == null) {
            return "";
        }
        try {
            return machine.id() == null ? "" : machine.id();
        } catch (Throwable ignored) {
            return "";
        }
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

    public boolean pendingReturns() {
        return !pendingReturns.isEmpty() || !pendingFluidReturns.isEmpty();
    }

    /** Copy of fluids waiting to go back to the fluid store/world. */
    public Map<FluidKey, Long> pendingFluidItems() {
        return new LinkedHashMap<FluidKey, Long>(pendingFluidReturns);
    }

    public void clearPendingFluidReturns() {
        pendingFluidReturns.clear();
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
        recipe = newRecipe;
        targetAmount = amount;
        runsPlanned = newRecipe.runsFor(amount);
        runsDone = 0L;
        totalOutput = 0L;
        seedsTaken = 0L;
        delivered = 0L;
        runOutputTaken = 0L;
        pendingReturns.clear();
        placedThisRun.clear();
        pendingFluidReturns.clear();
        placedFluidsThisRun.clear();
        insertedTools.clear();
        insertedCircuits.clear();
        insertedSpecial = null;
        ghostSaved = false;
        ghostMachineId = "";
        savedGhostCircuit = null;
        message = "";
        problemItem = null;
        cancelRequested = false;
        stopStatus = Status.IDLE;
        if (!newRecipe.usable() || runsPlanned <= 0L) {
            message = "Recipe has no net gain: " + describe(newRecipe.output());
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
        recipe = null;
        targetAmount = 0L;
        runsPlanned = 0L;
        runsDone = 0L;
        totalOutput = 0L;
        seedsTaken = 0L;
        delivered = 0L;
        runOutputTaken = 0L;
        pendingReturns.clear();
        placedThisRun.clear();
        pendingFluidReturns.clear();
        placedFluidsThisRun.clear();
        insertedTools.clear();
        insertedCircuits.clear();
        insertedSpecial = null;
        ghostSaved = false;
        ghostMachineId = "";
        savedGhostCircuit = null;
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

    /** Drops the finished state so the window shows Idle again. */
    public void reset() {
        if (phase != Phase.IDLE) {
            return;
        }
        restoredMachineId = "";
        if (machine != null) {
            releaseMachine();
        }
        recipe = null;
        targetAmount = 0L;
        runsPlanned = 0L;
        runsDone = 0L;
        totalOutput = 0L;
        seedsTaken = 0L;
        delivered = 0L;
        runOutputTaken = 0L;
        pendingReturns.clear();
        placedThisRun.clear();
        pendingFluidReturns.clear();
        placedFluidsThisRun.clear();
        insertedTools.clear();
        insertedCircuits.clear();
        insertedSpecial = null;
        ghostSaved = false;
        ghostMachineId = "";
        savedGhostCircuit = null;
        message = "";
        problemItem = null;
        cancelRequested = false;
        status = Status.IDLE;
    }

    // ---------------------------------------------------------------------------------------------
    // Tick
    // ---------------------------------------------------------------------------------------------

    /** One engine step. Extra ticks are harmless; no world time is read here. */
    public void tick(List<MachineTarget> machines) {
        if (recipe == null || phase == Phase.IDLE) {
            return;
        }
        List<MachineTarget> list = machines == null ? Collections.<MachineTarget>emptyList() : machines;
        if (machine == null && !restoredMachineId.isEmpty()) {
            MachineTarget rebound = null;
            for (MachineTarget candidate : list) {
                if (candidate != null && safeAvailable(candidate) && restoredMachineId.equals(safeId(candidate))) {
                    rebound = candidate;
                    break;
                }
            }
            if (rebound != null) {
                machine = rebound;
                restoredMachineId = "";
            } else if (phase != Phase.STOPPING && phase != Phase.PREPARE) {
                restoredMachineId = "";
                beginStop(Status.FAILED_MACHINE_GONE, "Machine is gone: " + recipe.machineType(), null);
                tickStopping();
                return;
            } else if (phase == Phase.STOPPING) {
                restoredMachineId = "";
            }
        }
        if (machine != null && !safeAvailable(machine)) {
            if (safeSalvageAfterGone(machine)) {
                salvage(machine);
            }
            releaseMachine();
            beginStop(Status.FAILED_MACHINE_GONE, "Machine is gone: " + recipe.machineType(), null);
            tickStopping();
            return;
        }
        switch (phase) {
            case PREPARE:
                tickPrepare(list);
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

    private void tickPrepare(List<MachineTarget> list) {
        if (!pendingReturns.isEmpty() && !flushPending()) {
            status = Status.STORAGE_FULL;
            return;
        }
        Set<MachineTarget> tried = new HashSet<MachineTarget>();
        ItemKey missingTool = null;
        String missingToolMessage = null;
        while (true) {
            if (machine == null) {
                boolean[] sawBusy = new boolean[1];
                String[] refusal = new String[1];
                machine = pick(list, tried, sawBusy, refusal);
                if (machine == null) {
                    if (missingTool != null) {
                        String missingText = missingToolMessage == null || missingToolMessage.trim()
                            .isEmpty() ? "Missing tool: " + describe(missingTool) : missingToolMessage;
                        beginStop(Status.FAILED_NO_TOOL, missingText, missingTool);
                        tickStopping();
                    } else if (!tried.isEmpty()) {
                        status = Status.MACHINE_FULL;
                    } else if (refusal[0] != null) {
                        beginStop(Status.FAILED_IMPOSSIBLE, refusal[0], null);
                        tickStopping();
                    } else {
                        status = sawBusy[0] ? Status.WAITING_BUSY : Status.WAITING_MACHINE;
                    }
                    return;
                }
            }
            Prep prep = prepare(machine);
            if (prep.result == PrepResult.OK) {
                phase = Phase.WAITING_OUTPUT;
                status = Status.WAITING_OUTPUT;
                return;
            }
            if (prep.result == PrepResult.STORAGE) {
                status = Status.STORAGE_FULL;
                return;
            }
            if (prep.result == PrepResult.BUSY) {
                releaseMachine();
                status = Status.WAITING_BUSY;
                return;
            }
            if (prep.result == PrepResult.FULL) {
                MachineTarget failed = machine;
                releaseMachine();
                if (failed != null) {
                    tried.add(failed);
                }
                if (!pendingReturns.isEmpty() && !flushPending()) {
                    status = Status.STORAGE_FULL;
                    return;
                }
                continue;
            }
            if (prep.result == PrepResult.MISSING_TOOL) {
                missingTool = prep.item;
                missingToolMessage = prep.message;
                MachineTarget failed = machine;
                releaseMachine();
                if (failed != null) {
                    tried.add(failed);
                }
                if (!pendingReturns.isEmpty() && !flushPending()) {
                    status = Status.STORAGE_FULL;
                    return;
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
                    prep.message == null || prep.message.isEmpty() ? "Machine refused the recipe" : prep.message,
                    prep.item);
                tickStopping();
                return;
            }
            // STOPPED or unknown: clean up and fail clearly.
            beginStop(
                Status.FAILED,
                prep.message == null || prep.message.isEmpty() ? "Machine refused the recipe" : prep.message,
                prep.item);
            tickStopping();
            return;
        }
    }

    private MachineTarget pick(List<MachineTarget> list, Set<MachineTarget> tried, boolean[] sawBusy,
        String[] refusal) {
        for (MachineTarget candidate : list) {
            if (candidate == null || tried.contains(candidate)) {
                continue;
            }
            if (!safeMatches(candidate)) {
                continue;
            }
            Object current = safeOwner(candidate);
            if (current != null && current != owner) {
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
            return candidate;
        }
        return null;
    }

    private String safeRefusal(MachineTarget target) {
        try {
            String reason = target.refusal(recipe);
            return reason == null || reason.trim()
                .isEmpty() ? null : reason;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private Prep prepare(MachineTarget target) {
        if (safeBusy(target)) {
            return Prep.of(PrepResult.BUSY);
        }
        String refusal = safeRefusal(target);
        if (refusal != null) {
            return Prep.missing(PrepResult.IMPOSSIBLE, null, 0L, refusal);
        }
        boolean useGhost = usesGhostCircuit(target);
        Prep cleanup = cleanupLeftovers(target, requiredToolKeys(target, useGhost));
        if (cleanup != null) {
            return cleanup;
        }
        String begin = safeBeginRecipe(target, recipe);
        if (begin != null) {
            return Prep.missing(PrepResult.IMPOSSIBLE, null, 0L, begin);
        }
        useGhost = usesGhostCircuit(target);
        Prep ghost = prepareGhostCircuit(target, useGhost);
        if (ghost != null) {
            return ghost;
        }
        Set<ItemKey> requiredTools = requiredToolKeys(target, useGhost);
        Set<ItemKey> addedTools = new LinkedHashSet<ItemKey>();
        ItemKey addedSpecial = null;
        Map<ItemKey, Long> inserted = new LinkedHashMap<ItemKey, Long>();
        Map<FluidKey, Long> insertedFluids = new LinkedHashMap<FluidKey, Long>();
        if (recipe.specialItem() != null && safeHasSpecialSlot(target)) {
            ItemKey desired = recipe.specialItem();
            ItemKey current = safeSpecialSlotItem(target);
            if (!desired.equals(current)) {
                if (current != null) {
                    int stale = safeTakeSpecialItem(target, current, Integer.MAX_VALUE);
                    if (stale > 0) {
                        addPending(current, stale);
                    }
                    if (desired.equals(safeSpecialSlotItem(target))) {
                        current = desired;
                    }
                }
                if (!desired.equals(current)) {
                    ItemStack got = extractQuietly(desired, 1);
                    int moved = got == null ? 0 : got.stackSize;
                    if (moved < 1) {
                        rollbackPrepared(target, addedTools, addedSpecial, inserted, insertedFluids);
                        return Prep.missing(
                            PrepResult.MISSING_TOOL,
                            desired,
                            1L,
                            "Missing special item: " + describe(desired));
                    }
                    int accepted = safeInsertSpecialItem(target, desired, moved);
                    if (accepted < moved) {
                        if (accepted > 0) {
                            int back = safeTakeSpecialItem(target, desired, accepted);
                            addPending(desired, back);
                        }
                        addPending(desired, moved - accepted);
                        rollbackPrepared(target, addedTools, addedSpecial, inserted, insertedFluids);
                        return Prep.of(PrepResult.FULL);
                    }
                    addedSpecial = desired;
                    insertedSpecial = desired;
                }
            }
        }
        for (ItemKey key : requiredTools) {
            if (safeCountTool(target, key) >= 1) {
                continue;
            }
            ItemStack got = extractQuietly(key, 1);
            int moved = got == null ? 0 : got.stackSize;
            if (moved < 1) {
                rollbackPrepared(target, addedTools, addedSpecial, inserted, insertedFluids);
                return Prep.missing(PrepResult.MISSING_TOOL, key, 1L, missingToolMessage(key, useGhost));
            }
            int accepted = safeInsertTool(target, key, 1);
            if (accepted < moved) {
                if (accepted > 0) {
                    int back = safeTakeTool(target, key, accepted);
                    addPending(key, back);
                }
                addPending(key, moved - accepted);
                rollbackPrepared(target, addedTools, addedSpecial, inserted, insertedFluids);
                return Prep.of(PrepResult.FULL);
            }
            addedTools.add(key);
            insertedTools.add(key);
            if (key.equals(recipe.circuit()) && !useGhost) {
                insertedCircuits.add(key);
            }
        }
        if (recipe.selfConsuming()) {
            long seedNeed = recipe.seedPerRun();
            long available = safeStorageCount(recipe.output()) + safeCountIngredient(target, recipe.output());
            if (available < seedNeed) {
                rollbackPrepared(target, addedTools, addedSpecial, inserted, insertedFluids);
                return Prep.missing(
                    PrepResult.NO_SEED,
                    recipe.output(),
                    seedNeed,
                    "Needs " + describe(recipe.output()) + " as a seed");
            }
        }
        for (RecipeFluid fluid : recipe.fluidIngredients()) {
            FluidKey fluidKey = fluid.fluid();
            int need = fluid.amount();
            long drained = drainFluid(fluidKey, need);
            if (drained < need) {
                if (drained > 0L) {
                    addPendingFluid(fluidKey, drained);
                }
                rollbackPrepared(target, addedTools, addedSpecial, inserted, insertedFluids);
                return Prep.missing(
                    PrepResult.MISSING_FLUID,
                    null,
                    need - drained,
                    "Missing fluid: " + describeFluid(fluidKey));
            }
            int acceptedFluid = safeInsertFluid(target, fluidKey, need);
            if (acceptedFluid > 0) {
                Long current = insertedFluids.get(fluidKey);
                insertedFluids
                    .put(fluidKey, Long.valueOf((current == null ? 0L : current.longValue()) + acceptedFluid));
            }
            if (acceptedFluid < need) {
                if (need - acceptedFluid > 0) {
                    addPendingFluid(fluidKey, need - acceptedFluid);
                }
                rollbackPrepared(target, addedTools, addedSpecial, inserted, insertedFluids);
                return Prep.of(PrepResult.FULL);
            }
        }
        Map<ItemKey, Long> consumed = recipe.consumedPerRun();
        for (Map.Entry<ItemKey, Long> entry : consumed.entrySet()) {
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
                rollbackPrepared(target, addedTools, addedSpecial, inserted, insertedFluids);
                if (recipe.selfConsuming() && key.equals(recipe.output())) {
                    return Prep.missing(PrepResult.NO_SEED, key, need - moved, "Needs " + describe(key) + " as a seed");
                }
                return Prep.missing(
                    PrepResult.MISSING_INGREDIENT,
                    key,
                    need - moved,
                    "Missing " + (need - moved) + "x " + describe(key));
            }
            int accepted = safeInsertIngredient(target, key, moved);
            if (accepted > 0) {
                Long current = inserted.get(key);
                inserted.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + accepted));
            }
            if (accepted < moved) {
                if (moved - accepted > 0) {
                    addPending(key, moved - accepted);
                }
                rollbackPrepared(target, addedTools, addedSpecial, inserted, insertedFluids);
                return Prep.of(PrepResult.FULL);
            }
        }
        placedThisRun.clear();
        placedThisRun.putAll(inserted);
        placedFluidsThisRun.clear();
        placedFluidsThisRun.putAll(insertedFluids);
        runOutputTaken = 0L;
        return Prep.ok();
    }

    private Set<ItemKey> requiredToolKeys(MachineTarget target, boolean useGhost) {
        Set<ItemKey> required = new LinkedHashSet<ItemKey>(recipe.toolKeys());
        if (recipe.circuit() != null && !useGhost) {
            required.add(recipe.circuit());
        }
        if (recipe.specialItem() != null && !safeHasSpecialSlot(target)) {
            required.add(recipe.specialItem());
        }
        return required;
    }

    private boolean usesGhostCircuit(MachineTarget target) {
        if (recipe == null || recipe.circuit() == null || !recipe.circuitGhostable()) {
            return false;
        }
        return safeSelectableCircuit(target) && safeAcceptsGhostCircuit(target, recipe.circuit());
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
        return "Missing tool: " + describe(key);
    }

    private Prep cleanupLeftovers(MachineTarget target, Set<ItemKey> requiredTools) {
        Set<ItemKey> seen = new LinkedHashSet<ItemKey>();
        for (ItemKey held : safeHeldTools(target)) {
            if (held != null) {
                seen.add(held);
            }
        }
        seen.addAll(requiredTools);
        for (ItemKey key : seen) {
            int keep = requiredTools.contains(key) ? 1 : 0;
            int have = safeCountTool(target, key);
            if (have > keep) {
                int removed = safeTakeTool(target, key, have - keep);
                if (removed > 0) {
                    addPending(key, removed);
                }
                if (safeCountTool(target, key) > keep) {
                    return Prep.missing(PrepResult.MISSING_TOOL, key, 1L, "Cannot take tool back: " + describe(key));
                }
            }
        }
        Map<ItemKey, Integer> inputs = safeInputContents(target);
        boolean clearAll = safeClearsLeftovers(target);
        Map<ItemKey, Long> consumed = recipe.consumedPerRun();
        for (Map.Entry<ItemKey, Integer> entry : inputs.entrySet()) {
            ItemKey key = entry.getKey();
            Integer value = entry.getValue();
            if (key == null || value == null || value.intValue() <= 0) {
                continue;
            }
            if (requiredTools.contains(key)) {
                continue;
            }
            if (!clearAll && consumed.containsKey(key)) {
                continue;
            }
            int remaining = value.intValue();
            int tookTool = safeTakeTool(target, key, remaining);
            if (tookTool > 0) {
                addPending(key, tookTool);
                remaining -= tookTool;
            }
            if (remaining > 0) {
                int tookIngredient = safeTakeIngredient(target, key, remaining);
                if (tookIngredient > 0) {
                    addPending(key, tookIngredient);
                    remaining -= tookIngredient;
                }
            }
            if (remaining > 0) {
                return Prep
                    .missing(PrepResult.MISSING_TOOL, key, remaining, "Cannot clear leftover input: " + describe(key));
            }
        }
        if (safeHasSpecialSlot(target)) {
            ItemKey desired = recipe.specialItem();
            ItemKey current = safeSpecialSlotItem(target);
            while (current != null && !current.equals(desired)) {
                int removed = safeTakeSpecialItem(target, current, Integer.MAX_VALUE);
                if (removed > 0) {
                    addPending(current, removed);
                }
                ItemKey next = safeSpecialSlotItem(target);
                if (removed <= 0 || Objects.equals(next, current)) {
                    return Prep.missing(
                        PrepResult.MISSING_TOOL,
                        current,
                        1L,
                        "Cannot clear special slot: " + describe(current));
                }
                current = next;
            }
        }
        Set<FluidKey> recipeFluids = new LinkedHashSet<FluidKey>();
        for (RecipeFluid fluid : recipe.fluidIngredients()) {
            if (fluid != null && fluid.fluid() != null) {
                recipeFluids.add(fluid.fluid());
            }
        }
        boolean clearAllFluids = safeClearsInputFluids(target);
        Map<FluidKey, Integer> inputFluids = safeInputFluids(target);
        for (Map.Entry<FluidKey, Integer> entry : inputFluids.entrySet()) {
            FluidKey key = entry.getKey();
            Integer value = entry.getValue();
            if (key == null || value == null || value.intValue() <= 0) {
                continue;
            }
            if (!clearAllFluids && recipeFluids.contains(key)) {
                continue;
            }
            int remaining = value.intValue();
            while (remaining > 0) {
                int removed = safeTakeFluid(target, key, remaining);
                if (removed <= 0) {
                    break;
                }
                addPendingFluid(key, removed);
                remaining -= removed;
            }
            if (remaining > 0 && clearAllFluids) {
                return Prep
                    .missing(PrepResult.IMPOSSIBLE, null, 0L, "Cannot clear leftover fluid: " + describeFluid(key));
            }
        }
        if (pendingReturns() && !flushPending()) {
            return Prep.of(PrepResult.STORAGE);
        }
        return null;
    }

    private Prep prepareGhostCircuit(MachineTarget target, boolean useGhost) {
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
            return Prep.missing(
                PrepResult.IMPOSSIBLE,
                null,
                0L,
                desired == null ? "Cannot clear GregTech circuit slot"
                    : "Cannot select GregTech circuit: " + describe(desired));
        }
        if (!Objects.equals(safeSelectedCircuit(target), desired)) {
            return Prep.missing(
                PrepResult.IMPOSSIBLE,
                null,
                0L,
                desired == null ? "GregTech circuit slot did not clear"
                    : "GregTech rejected circuit: " + describe(desired));
        }
        return null;
    }

    private void rollbackPrepared(MachineTarget target, Set<ItemKey> addedTools, ItemKey addedSpecial,
        Map<ItemKey, Long> inserted, Map<FluidKey, Long> insertedFluids) {
        rollbackInserts(target, inserted);
        rollbackFluidInserts(target, insertedFluids);
        if (addedSpecial != null) {
            int count = safeTakeSpecialItem(target, addedSpecial, Integer.MAX_VALUE);
            if (count > 0) {
                addPending(addedSpecial, count);
            }
            if (addedSpecial.equals(insertedSpecial) && safeSpecialSlotItem(target) == null) {
                insertedSpecial = null;
            }
        }
        for (ItemKey key : new ArrayList<ItemKey>(addedTools)) {
            int count = safeCountTool(target, key);
            if (count > 0) {
                int taken = safeTakeTool(target, key, count);
                if (taken > 0) {
                    addPending(key, taken);
                }
            }
            if (safeCountTool(target, key) <= 0) {
                insertedTools.remove(key);
                insertedCircuits.remove(key);
            }
        }
    }

    private void rollbackFluidInserts(MachineTarget target, Map<FluidKey, Long> inserted) {
        for (Map.Entry<FluidKey, Long> entry : inserted.entrySet()) {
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
        }
    }

    private void rollbackInserts(MachineTarget target, Map<ItemKey, Long> inserted) {
        for (Map.Entry<ItemKey, Long> entry : inserted.entrySet()) {
            long amount = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (amount <= 0L) {
                continue;
            }
            int want = (int) Math.min(Integer.MAX_VALUE, amount);
            int back = safeTakeIngredient(target, entry.getKey(), want);
            if (back > 0) {
                addPending(entry.getKey(), back);
            }
        }
    }

    private void tickWaiting() {
        if (machine == null) {
            phase = Phase.PREPARE;
            return;
        }
        if (!safeAvailable(machine)) {
            salvage(machine);
            releaseMachine();
            beginStop(Status.FAILED_MACHINE_GONE, "Machine is gone: " + recipe.machineType(), null);
            tickStopping();
            return;
        }
        if (safeBusy(machine)) {
            status = Status.WAITING_OUTPUT;
            return;
        }
        int got = safeTakeOutput(machine, recipe.output(), Integer.MAX_VALUE);
        if (got > 0) {
            addPending(recipe.output(), got);
            runOutputTaken = got;
            // Byproducts in other output slots are stored too, but only the recipe output counts.
            Map<ItemKey, Integer> extras = safeOutputContents(machine);
            for (Map.Entry<ItemKey, Integer> entry : extras.entrySet()) {
                if (entry.getKey() == null || entry.getKey()
                    .equals(recipe.output())
                    || entry.getValue() == null
                    || entry.getValue()
                        .intValue() <= 0) {
                    continue;
                }
                int extra = safeTakeOutput(
                    machine,
                    entry.getKey(),
                    entry.getValue()
                        .intValue());
                if (extra > 0) {
                    addPending(entry.getKey(), extra);
                }
            }
            collectOutputFluids(machine);
            phase = Phase.CLEANUP;
            status = Status.PULLING;
            tickCleanup();
            return;
        }
        if (safeRunning(machine)) {
            status = Status.WAITING_OUTPUT;
            return;
        }
        // A wrong item in an output slot is stored, but never credited as the result.
        Map<ItemKey, Integer> outputs = safeOutputContents(machine);
        boolean drained = false;
        for (Map.Entry<ItemKey, Integer> entry : outputs.entrySet()) {
            if (entry.getKey() == null || entry.getKey()
                .equals(recipe.output())) {
                continue;
            }
            int count = entry.getValue() == null ? 0
                : entry.getValue()
                    .intValue();
            if (count <= 0) {
                continue;
            }
            int taken = safeTakeOutput(machine, entry.getKey(), count);
            if (taken > 0) {
                addPending(entry.getKey(), taken);
                drained = true;
            }
        }
        if (drained) {
            flushPending();
        }
        status = Status.WAITING_OUTPUT;
    }

    private void tickCleanup() {
        if (machine != null && !safeAvailable(machine)) {
            salvage(machine);
            releaseMachine();
            beginStop(Status.FAILED_MACHINE_GONE, "Machine is gone: " + recipe.machineType(), null);
            tickStopping();
            return;
        }
        if (machine != null) {
            if (safeBusy(machine)) {
                status = Status.RETURNING;
                return;
            }
            collectOutputFluids(machine);
            Set<ItemKey> keys = new LinkedHashSet<ItemKey>(placedThisRun.keySet());
            keys.addAll(
                recipe.consumedPerRun()
                    .keySet());
            for (ItemKey key : keys) {
                int remaining = safeCountIngredient(machine, key);
                if (remaining <= 0) {
                    continue;
                }
                int removed = safeTakeIngredient(machine, key, remaining);
                if (removed > 0) {
                    addPending(key, removed);
                }
            }
            for (ItemKey key : keys) {
                if (safeCountIngredient(machine, key) > 0) {
                    status = Status.RETURNING;
                    return;
                }
            }
            Set<FluidKey> fluidKeys = new LinkedHashSet<FluidKey>(placedFluidsThisRun.keySet());
            for (RecipeFluid fluid : recipe.fluidIngredients()) {
                fluidKeys.add(fluid.fluid());
            }
            for (FluidKey key : fluidKeys) {
                int remaining = safeCountFluid(machine, key);
                if (remaining <= 0) {
                    continue;
                }
                int removed = safeTakeFluid(machine, key, remaining);
                if (removed > 0) {
                    addPendingFluid(key, removed);
                }
            }
            for (FluidKey key : fluidKeys) {
                if (safeCountFluid(machine, key) > 0) {
                    status = Status.RETURNING;
                    return;
                }
            }
        }
        boolean finalRun = runsDone + 1L >= runsPlanned;
        if (machine != null && finalRun && !returnInsertedRealCircuits(machine)) {
            status = Status.RETURNING;
            return;
        }
        if (!flushPending()) {
            status = Status.STORAGE_FULL;
            return;
        }
        runsDone++;
        totalOutput += runOutputTaken;
        if (recipe.selfConsuming()) {
            Long used = placedThisRun.get(recipe.output());
            seedsTaken += used == null ? recipe.seedPerRun() : used.longValue();
        }
        delivered = recipe.selfConsuming() ? Math.max(0L, totalOutput - seedsTaken) : totalOutput;
        runOutputTaken = 0L;
        placedThisRun.clear();
        placedFluidsThisRun.clear();
        if (runsDone >= runsPlanned) {
            releaseMachine();
            status = Status.DONE;
            phase = Phase.IDLE;
            message = "";
            return;
        }
        phase = Phase.PREPARE;
        status = Status.PREPARING;
    }

    private boolean returnInsertedRealCircuits(MachineTarget target) {
        if (target == null || insertedCircuits.isEmpty()) {
            return true;
        }
        for (ItemKey key : new ArrayList<ItemKey>(insertedCircuits)) {
            int count = safeCountTool(target, key);
            if (count > 0) {
                int taken = safeTakeTool(target, key, count);
                if (taken > 0) {
                    addPending(key, taken);
                }
            }
            if (safeCountTool(target, key) > 0) {
                return false;
            }
            insertedCircuits.remove(key);
            insertedTools.remove(key);
        }
        return true;
    }

    private void tickStopping() {
        if (machine != null) {
            boolean available = safeAvailable(machine);
            if (available && (safeBusy(machine) || safeRunning(machine))) {
                status = stopStatus == Status.CANCELLED ? Status.CANCELLING : stopStatus;
                return;
            }
            if (available) {
                collectOutputFluids(machine);
            }
            Map<ItemKey, Integer> outputs = safeOutputContents(machine);
            for (Map.Entry<ItemKey, Integer> entry : outputs.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null
                    || entry.getValue()
                        .intValue() <= 0) {
                    continue;
                }
                int taken = safeTakeOutput(
                    machine,
                    entry.getKey(),
                    entry.getValue()
                        .intValue());
                if (taken > 0) {
                    addPending(entry.getKey(), taken);
                }
            }
            Set<ItemKey> inputKeys = new LinkedHashSet<ItemKey>(placedThisRun.keySet());
            inputKeys.addAll(
                recipe.consumedPerRun()
                    .keySet());
            for (ItemKey key : inputKeys) {
                int count = safeCountIngredient(machine, key);
                if (count > 0) {
                    int taken = safeTakeIngredient(machine, key, count);
                    if (taken > 0) {
                        addPending(key, taken);
                    }
                }
            }
            for (ItemKey key : new ArrayList<ItemKey>(insertedTools)) {
                int count = safeCountTool(machine, key);
                if (count > 0) {
                    int taken = safeTakeTool(machine, key, count);
                    if (taken > 0) {
                        addPending(key, taken);
                    }
                    if (safeCountTool(machine, key) <= 0) {
                        insertedTools.remove(key);
                        insertedCircuits.remove(key);
                    }
                } else {
                    insertedTools.remove(key);
                    insertedCircuits.remove(key);
                }
            }
            if (insertedSpecial != null) {
                int count = safeTakeSpecialItem(machine, insertedSpecial, Integer.MAX_VALUE);
                if (count > 0) {
                    addPending(insertedSpecial, count);
                }
                if (safeSpecialSlotItem(machine) == null) {
                    insertedSpecial = null;
                }
            }
            Set<FluidKey> fluidKeys = new LinkedHashSet<FluidKey>(placedFluidsThisRun.keySet());
            if (recipe != null) {
                for (RecipeFluid fluid : recipe.fluidIngredients()) {
                    fluidKeys.add(fluid.fluid());
                }
            }
            for (FluidKey key : fluidKeys) {
                int count = safeCountFluid(machine, key);
                if (count > 0) {
                    int taken = safeTakeFluid(machine, key, count);
                    if (taken > 0) {
                        addPendingFluid(key, taken);
                    }
                }
            }
            if (safeAvailable(machine)) {
                boolean remains = false;
                Map<ItemKey, Integer> leftOutputs = safeOutputContents(machine);
                for (Integer value : leftOutputs.values()) {
                    if (value != null && value.intValue() > 0) {
                        remains = true;
                        break;
                    }
                }
                if (!remains) {
                    for (ItemKey key : inputKeys) {
                        if (safeCountIngredient(machine, key) > 0) {
                            remains = true;
                            break;
                        }
                    }
                }
                if (!remains) {
                    for (FluidKey key : fluidKeys) {
                        if (safeCountFluid(machine, key) > 0) {
                            remains = true;
                            break;
                        }
                    }
                }
                if (!remains) {
                    for (ItemKey key : insertedTools) {
                        if (safeCountTool(machine, key) > 0) {
                            remains = true;
                            break;
                        }
                    }
                }
                if (!remains && insertedSpecial != null && safeSpecialSlotItem(machine) != null) {
                    remains = true;
                }
                if (remains) {
                    status = stopStatus == Status.CANCELLED ? Status.CANCELLING : stopStatus;
                    return;
                }
            }
            releaseMachine();
        }
        if (!flushPending()) {
            status = Status.STORAGE_FULL;
            return;
        }
        phase = Phase.IDLE;
        status = stopStatus;
        placedFluidsThisRun.clear();
        if (status == Status.CANCELLED) {
            message = "";
            problemItem = null;
        }
    }

    private void beginStop(Status finalStatus, String text, ItemKey item) {
        stopStatus = finalStatus;
        status = finalStatus;
        message = text == null ? "" : text;
        problemItem = item;
        phase = Phase.STOPPING;
    }

    // ---------------------------------------------------------------------------------------------
    // Pending returns and storage
    // ---------------------------------------------------------------------------------------------

    private void addPending(ItemKey key, long amount) {
        if (key == null || amount <= 0L) {
            return;
        }
        Long current = pendingReturns.get(key);
        long updated = (current == null ? 0L : current.longValue()) + amount;
        pendingReturns.put(key, Long.valueOf(updated));
    }

    private void addPendingFluid(FluidKey key, long amount) {
        if (key == null || amount <= 0L) {
            return;
        }
        Long current = pendingFluidReturns.get(key);
        long updated = (current == null ? 0L : current.longValue()) + amount;
        pendingFluidReturns.put(key, Long.valueOf(updated));
    }

    /** Tries to put all pending items and fluids back into storage; false while something remains. */
    public boolean flushPending() {
        if (pendingReturns.isEmpty() && pendingFluidReturns.isEmpty()) {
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
                    left = offered;
                }
                int leftCount = left == null ? 0 : Math.max(0, left.stackSize);
                int moved = chunk - leftCount;
                if (moved <= 0) {
                    break;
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
            } catch (Throwable ignored) {
                // storage unavailable: keep the rest for the next tick
            }
            if (remaining > 0L) {
                pendingFluidReturns.put(key, Long.valueOf(remaining));
            } else {
                pendingFluidReturns.remove(key);
            }
        }
        return pendingReturns.isEmpty() && pendingFluidReturns.isEmpty();
    }

    private ItemStack extractQuietly(ItemKey key, int amount) {
        if (key == null || amount <= 0) {
            return null;
        }
        try {
            return storage.extract(key, amount, false);
        } catch (Throwable ignored) {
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
            return 0L;
        }
    }

    public NBTTagCompound writeToNBT() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("recipe", recipe == null ? new NBTTagCompound() : RecipeNbt.writeRecipe(recipe));
        tag.setLong("targetAmount", targetAmount);
        tag.setLong("runsPlanned", runsPlanned);
        tag.setLong("runsDone", runsDone);
        tag.setLong("totalOutput", totalOutput);
        tag.setLong("seedsTaken", seedsTaken);
        tag.setLong("delivered", delivered);
        tag.setString("status", status == null ? Status.IDLE.name() : status.name());
        tag.setString("phase", phase == null ? Phase.IDLE.name() : phase.name());
        tag.setString("stopStatus", stopStatus == null ? Status.IDLE.name() : stopStatus.name());
        tag.setString("message", message == null ? "" : message);
        tag.setTag("problemItem", problemItem == null ? new NBTTagCompound() : RecipeNbt.writeKey(problemItem));
        tag.setBoolean("cancelRequested", cancelRequested);
        tag.setLong("runOutputTaken", runOutputTaken);
        tag.setTag("pendingReturns", RecipeNbt.writeMap(pendingReturns));
        tag.setTag("placedThisRun", RecipeNbt.writeMap(placedThisRun));
        tag.setTag("pendingFluidReturns", RecipeNbt.writeFluidMap(pendingFluidReturns));
        tag.setTag("placedFluidsThisRun", RecipeNbt.writeFluidMap(placedFluidsThisRun));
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
        tag.setBoolean("ghostSaved", ghostSaved);
        if (ghostSaved) {
            tag.setString("ghostMachineId", ghostMachineId == null ? "" : ghostMachineId);
            tag.setTag(
                "savedGhost",
                savedGhostCircuit == null ? new NBTTagCompound() : RecipeNbt.writeKey(savedGhostCircuit));
        }
        String id = machine == null ? restoredMachineId : safeId(machine);
        tag.setString("machineId", id == null ? "" : id);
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
        targetAmount = tag.getLong("targetAmount");
        runsPlanned = tag.getLong("runsPlanned");
        runsDone = tag.getLong("runsDone");
        totalOutput = tag.getLong("totalOutput");
        seedsTaken = tag.getLong("seedsTaken");
        delivered = tag.getLong("delivered");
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
        runOutputTaken = tag.getLong("runOutputTaken");
        pendingReturns.clear();
        pendingReturns.putAll(RecipeNbt.readMap(tag.getCompoundTag("pendingReturns")));
        placedThisRun.clear();
        placedThisRun.putAll(RecipeNbt.readMap(tag.getCompoundTag("placedThisRun")));
        pendingFluidReturns.clear();
        pendingFluidReturns.putAll(RecipeNbt.readFluidMap(tag.getCompoundTag("pendingFluidReturns")));
        placedFluidsThisRun.clear();
        placedFluidsThisRun.putAll(RecipeNbt.readFluidMap(tag.getCompoundTag("placedFluidsThisRun")));
        insertedTools.clear();
        NBTTagList tools = tag.getTagList("insertedTools", 10);
        for (int i = 0; i < tools.tagCount(); i++) {
            ItemKey key = RecipeNbt.readKey(tools.getCompoundTagAt(i));
            if (key != null) {
                insertedTools.add(key);
            }
        }
        insertedCircuits.clear();
        NBTTagList circuits = tag.getTagList("insertedCircuits", 10);
        for (int i = 0; i < circuits.tagCount(); i++) {
            ItemKey key = RecipeNbt.readKey(circuits.getCompoundTagAt(i));
            if (key != null) {
                insertedCircuits.add(key);
            }
        }
        insertedSpecial = tag.hasKey("insertedSpecial", 10) ? RecipeNbt.readKey(tag.getCompoundTag("insertedSpecial"))
            : null;
        ghostSaved = tag.getBoolean("ghostSaved");
        ghostMachineId = ghostSaved ? tag.getString("ghostMachineId") : "";
        savedGhostCircuit = ghostSaved ? RecipeNbt.readKey(tag.getCompoundTag("savedGhost")) : null;
        restoredMachineId = tag.getString("machineId");
        machine = null;
    }

    private static String safeId(MachineTarget target) {
        try {
            return target.id() == null ? "" : target.id();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static boolean safeSalvageAfterGone(MachineTarget target) {
        try {
            return target.salvageAfterGone();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static int maxStack(ItemKey key) {
        try {
            ItemStack stack = key.toStack(1);
            int size = stack.getMaxStackSize();
            return size > 0 ? size : 64;
        } catch (Throwable ignored) {
            return 64;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Safe machine calls
    // ---------------------------------------------------------------------------------------------

    private boolean safeMatches(MachineTarget target) {
        try {
            return recipe.matchesMachine(target.machineType());
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean safeAvailable(MachineTarget target) {
        try {
            return target.available();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean safeBusy(MachineTarget target) {
        try {
            return target.busy();
        } catch (Throwable ignored) {
            return true;
        }
    }

    private boolean safeRunning(MachineTarget target) {
        try {
            return target.running();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private Object safeOwner(MachineTarget target) {
        try {
            return target.owner();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private boolean safeClaim(MachineTarget target) {
        try {
            return target.claim(owner);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private List<ItemKey> safeHeldTools(MachineTarget target) {
        try {
            List<ItemKey> held = target.heldTools();
            return held == null ? Collections.<ItemKey>emptyList() : held;
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    private int safeCountTool(MachineTarget target, ItemKey key) {
        try {
            return Math.max(0, target.countTool(key));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private int safeInsertTool(MachineTarget target, ItemKey key, int count) {
        try {
            return Math.max(0, Math.min(count, target.insertTool(key, count)));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private int safeTakeTool(MachineTarget target, ItemKey key, int count) {
        try {
            return Math.max(0, Math.min(count, target.takeTool(key, count)));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private int safeCountIngredient(MachineTarget target, ItemKey key) {
        try {
            return Math.max(0, target.countIngredient(key));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private int safeInsertIngredient(MachineTarget target, ItemKey key, int count) {
        try {
            return Math.max(0, Math.min(count, target.insertIngredient(key, count)));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private int safeTakeIngredient(MachineTarget target, ItemKey key, int count) {
        try {
            return Math.max(0, Math.min(count, target.takeIngredient(key, count)));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private Map<ItemKey, Integer> safeOutputContents(MachineTarget target) {
        try {
            Map<ItemKey, Integer> map = target.outputContents();
            return map == null ? Collections.<ItemKey, Integer>emptyMap() : map;
        } catch (Throwable ignored) {
            return Collections.emptyMap();
        }
    }

    private int safeTakeOutput(MachineTarget target, ItemKey key, int count) {
        try {
            return Math.max(0, Math.min(count, target.takeOutput(key, count)));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private int safeCountFluid(MachineTarget target, FluidKey key) {
        try {
            return Math.max(0, target.countFluid(key));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private int safeInsertFluid(MachineTarget target, FluidKey key, int amount) {
        try {
            return Math.max(0, Math.min(amount, target.insertFluid(key, amount)));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private int safeTakeFluid(MachineTarget target, FluidKey key, int amount) {
        try {
            return Math.max(0, Math.min(amount, target.takeFluid(key, amount)));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private Map<ItemKey, Integer> safeInputContents(MachineTarget target) {
        try {
            Map<ItemKey, Integer> map = target.inputContents();
            return map == null ? Collections.<ItemKey, Integer>emptyMap() : map;
        } catch (Throwable ignored) {
            return Collections.emptyMap();
        }
    }

    private Map<FluidKey, Integer> safeInputFluids(MachineTarget target) {
        try {
            Map<FluidKey, Integer> map = target.inputFluids();
            return map == null ? Collections.<FluidKey, Integer>emptyMap() : map;
        } catch (Throwable ignored) {
            return Collections.emptyMap();
        }
    }

    private boolean safeClearsLeftovers(MachineTarget target) {
        try {
            return target.clearsLeftovers();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean safeClearsInputFluids(MachineTarget target) {
        try {
            return target.clearsInputFluids();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private String safeBeginRecipe(MachineTarget target, TaughtRecipe value) {
        try {
            String reason = target.beginRecipe(value);
            return reason == null || reason.trim()
                .isEmpty() ? null : reason;
        } catch (Throwable ignored) {
            return "Cannot prepare machine: " + ignored.getClass()
                .getSimpleName();
        }
    }

    private boolean safeSelectableCircuit(MachineTarget target) {
        try {
            return target.selectableCircuit();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private ItemKey safeSelectedCircuit(MachineTarget target) {
        try {
            return target.selectedCircuit();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private boolean safeAcceptsGhostCircuit(MachineTarget target, ItemKey key) {
        try {
            return target.acceptsGhostCircuit(key);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean safeSelectGhostCircuit(MachineTarget target, ItemKey key) {
        try {
            return target.selectGhostCircuit(key);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean safeHasSpecialSlot(MachineTarget target) {
        try {
            return target.hasSpecialSlot();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private ItemKey safeSpecialSlotItem(MachineTarget target) {
        try {
            return target.specialSlotItem();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private int safeInsertSpecialItem(MachineTarget target, ItemKey key, int count) {
        try {
            return Math.max(0, Math.min(count, target.insertSpecialItem(key, count)));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private int safeTakeSpecialItem(MachineTarget target, ItemKey key, int count) {
        try {
            return Math.max(0, Math.min(count, target.takeSpecialItem(key, count)));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private void collectOutputFluids(MachineTarget target) {
        if (target == null || recipe == null) {
            return;
        }
        for (RecipeFluid fluid : recipe.fluidOutputs()) {
            if (fluid == null) {
                continue;
            }
            int got = safeTakeOutputFluid(target, fluid.fluid(), fluid.amount());
            if (got > 0) {
                addPendingFluid(fluid.fluid(), got);
            }
        }
    }

    private int safeTakeOutputFluid(MachineTarget target, FluidKey key, int amount) {
        if (target == null || key == null || amount <= 0) {
            return 0;
        }
        try {
            return Math.max(0, Math.min(amount, target.takeOutputFluid(key, amount)));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private void releaseMachine() {
        if (machine == null) {
            return;
        }
        restoreGhostSelection(machine);
        try {
            machine.release(owner);
        } catch (Throwable ignored) {
            // foreign machine
        }
        machine = null;
        restoredMachineId = "";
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

    /** Best-effort recovery of everything we put into a machine that is about to disappear. */
    private void salvage(MachineTarget target) {
        if (target == null) {
            return;
        }
        try {
            collectOutputFluids(target);
            Map<ItemKey, Integer> outputs = target.outputContents();
            if (outputs != null) {
                for (Map.Entry<ItemKey, Integer> entry : outputs.entrySet()) {
                    if (entry.getKey() == null || entry.getValue() == null
                        || entry.getValue()
                            .intValue() <= 0) {
                        continue;
                    }
                    int taken = safeTakeOutput(
                        target,
                        entry.getKey(),
                        entry.getValue()
                            .intValue());
                    if (taken > 0) {
                        addPending(entry.getKey(), taken);
                    }
                }
            }
        } catch (Throwable ignored) {
            // gone machine
        }
        Set<ItemKey> keys = new LinkedHashSet<ItemKey>(placedThisRun.keySet());
        if (recipe != null) {
            keys.addAll(
                recipe.consumedPerRun()
                    .keySet());
        }
        for (ItemKey key : keys) {
            int count = safeCountIngredient(target, key);
            if (count > 0) {
                int taken = safeTakeIngredient(target, key, count);
                if (taken > 0) {
                    addPending(key, taken);
                }
            }
        }
        for (ItemKey key : new ArrayList<ItemKey>(insertedTools)) {
            int count = safeCountTool(target, key);
            if (count > 0) {
                int taken = safeTakeTool(target, key, count);
                if (taken > 0) {
                    addPending(key, taken);
                }
            }
        }
        if (insertedSpecial != null) {
            int count = safeTakeSpecialItem(target, insertedSpecial, Integer.MAX_VALUE);
            if (count > 0) {
                addPending(insertedSpecial, count);
            }
            if (safeSpecialSlotItem(target) == null) {
                insertedSpecial = null;
            }
        }
        Set<FluidKey> fluidKeys = new LinkedHashSet<FluidKey>(placedFluidsThisRun.keySet());
        if (recipe != null) {
            for (RecipeFluid fluid : recipe.fluidIngredients()) {
                fluidKeys.add(fluid.fluid());
            }
        }
        for (FluidKey key : fluidKeys) {
            int count = safeCountFluid(target, key);
            if (count > 0) {
                int taken = safeTakeFluid(target, key, count);
                if (taken > 0) {
                    addPendingFluid(key, taken);
                }
            }
        }
        flushPending();
    }

    private static String describeFluid(FluidKey key) {
        if (key == null) {
            return "unknown fluid";
        }
        return key.getName();
    }

    private static String describe(ItemKey key) {
        if (key == null) {
            return "unknown item";
        }
        try {
            ItemStack stack = key.toStack(1);
            String name = stack.getDisplayName();
            if (name != null && !name.trim()
                .isEmpty()) {
                return name;
            }
        } catch (Throwable ignored) {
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
            // fall through
        }
        return key.toString();
    }
}
