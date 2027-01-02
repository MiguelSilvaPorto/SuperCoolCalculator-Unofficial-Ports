/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Asynchronous order job: drives table and machine steps as a dependency graph, hands runs
 * of one step to every free machine of the right kind, one use per machine with its own
 * ProcessingEngine sharing the job stock and ledger, exposes progress, survives save/load
 * and returns every item on cancel or when a machine disappears. Adapted from SCC 1.7.3
 * network/CraftJob.java (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.accelerator.JobAccelerators;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.OrderTimeouts;
import io.github.miguelsilvaporto.sccport.craft.ToolKind;
import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;
import io.github.miguelsilvaporto.sccport.diagnostics.SccStory;
import io.github.miguelsilvaporto.sccport.lang.Localized;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** One persistent asynchronous order: table steps plus taught-machine steps. */
public final class ProcessingOrderJob {

    public enum State {
        RUNNING,
        RETURNING,
        DONE,
        CANCELLED,
        FAILED
    }

    /** One planned step, ready to execute without the original CraftPlan at hand. */
    public static final class Step {

        public final boolean machine;
        public final String machineType;
        public final TaughtRecipe recipe;
        public final long times;
        public final ItemKey output;
        public final int outputCount;
        public final FluidKey outputFluid;
        public final long outputFluidAmount;
        public final Map<ItemKey, Long> tableInputs;
        public final Map<ItemKey, Long> tableOutputs;
        final Map<ToolKind, Long> toolUses;
        private final Map<ItemKey, Long> consumedPerRun;
        private final boolean selfConsuming;
        private final long seedPerRun;
        private final Map<ItemKey, Long> tablePerRunInputs;
        private final Map<ItemKey, Long> tablePerRunOutputs;
        private final boolean tableAtomic;

        private Step(boolean machine, String machineType, TaughtRecipe recipe, long times, ItemKey output,
            int outputCount, FluidKey outputFluid, long outputFluidAmount, Map<ItemKey, Long> tableInputs,
            Map<ItemKey, Long> tableOutputs, Map<ToolKind, Long> toolUses) {
            this.machine = machine;
            this.machineType = machineType == null ? "" : machineType;
            this.recipe = recipe;
            this.times = times;
            this.output = output;
            this.outputCount = outputCount;
            this.outputFluid = outputFluid;
            this.outputFluidAmount = outputFluidAmount;
            this.tableInputs = Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Long>(tableInputs));
            this.tableOutputs = Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Long>(tableOutputs));
            this.toolUses = machine || toolUses == null || toolUses.isEmpty() ? Collections.<ToolKind, Long>emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<ToolKind, Long>(toolUses));
            if (machine && recipe != null) {
                this.consumedPerRun = Collections.unmodifiableMap(recipe.consumedPerRun());
                this.selfConsuming = recipe.selfConsuming();
                this.seedPerRun = recipe.seedPerRun();
            } else {
                this.consumedPerRun = Collections.emptyMap();
                this.selfConsuming = false;
                this.seedPerRun = 0L;
            }
            Map<ItemKey, Long> perIn = null;
            Map<ItemKey, Long> perOut = null;
            boolean atomic = false;
            if (!machine) {
                perIn = divide(tableInputs, times);
                perOut = divide(tableOutputs, times);
                if (perIn == null || perOut == null) {
                    perIn = null;
                    perOut = null;
                    atomic = true;
                }
            }
            this.tablePerRunInputs = perIn == null ? null
                : Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Long>(perIn));
            this.tablePerRunOutputs = perOut == null ? null
                : Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Long>(perOut));
            this.tableAtomic = atomic;
        }

        private static Map<ItemKey, Long> divide(Map<ItemKey, Long> source, long times) {
            if (source == null) {
                return new LinkedHashMap<ItemKey, Long>();
            }
            if (times <= 0L) {
                return null;
            }
            Map<ItemKey, Long> result = new LinkedHashMap<ItemKey, Long>();
            for (Map.Entry<ItemKey, Long> entry : source.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) {
                    continue;
                }
                long value = entry.getValue()
                    .longValue();
                if (value < 0L || value % times != 0L) {
                    return null;
                }
                if (value > 0L) {
                    result.put(entry.getKey(), Long.valueOf(value / times));
                }
            }
            return result;
        }

        Map<ItemKey, Long> consumedPerRun() {
            return consumedPerRun;
        }

        long consumedPerRun(ItemKey key) {
            Long value = consumedPerRun.get(key);
            return value == null ? 0L : value.longValue();
        }

        boolean selfConsuming() {
            return selfConsuming;
        }

        long seedPerRun() {
            return seedPerRun;
        }

        Map<ItemKey, Long> tablePerRunInputs() {
            return tablePerRunInputs;
        }

        Map<ItemKey, Long> tablePerRunOutputs() {
            return tablePerRunOutputs;
        }

        boolean tableAtomic() {
            return tableAtomic;
        }

        /** Public read-only per-run inputs for the job list report. */
        public Map<ItemKey, Long> reportPerRunInputs() {
            if (machine) {
                return recipe == null ? Collections.<ItemKey, Long>emptyMap() : recipe.consumedPerRun();
            }
            return tablePerRunInputs == null ? tableInputs : tablePerRunInputs;
        }

        static Step fromCraftStep(CraftStep step) {
            if (step == null || step.getRecipe() == null || step.getTimes() <= 0L) {
                return null;
            }
            CraftRecipe recipe = step.getRecipe();
            ItemStack outputStack = recipe.getOutput();
            ItemKey outputKey = ItemKey.of(outputStack);
            if (recipe.isMachineRecipe()) {
                TaughtRecipe taught = MachineRecipes.fromCraftRecipe(recipe);
                if (taught == null) {
                    return null;
                }
                FluidKey outputFluid = null;
                long outputFluidAmount = 0L;
                if (outputKey == null) {
                    outputFluid = taught.mainFluid();
                    if (outputFluid == null) {
                        return null;
                    }
                    outputFluidAmount = Math.multiplyExact(taught.mainFluidAmount(), step.getTimes());
                }
                return new Step(
                    true,
                    recipe.getMachineType(),
                    taught,
                    step.getTimes(),
                    outputKey,
                    outputStack == null ? 0 : outputStack.stackSize,
                    outputFluid,
                    outputFluidAmount,
                    Collections.<ItemKey, Long>emptyMap(),
                    Collections.<ItemKey, Long>emptyMap(),
                    Collections.<ToolKind, Long>emptyMap());
            }
            if (outputKey == null) {
                return null;
            }
            Map<ItemKey, Long> inputs = new LinkedHashMap<ItemKey, Long>();
            for (Map.Entry<ItemKey, Long> entry : step.getItemsUsed()
                .entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null
                    && entry.getValue()
                        .longValue() > 0L) {
                    inputs.put(entry.getKey(), entry.getValue());
                }
            }
            Map<ItemKey, Long> outputs = new LinkedHashMap<ItemKey, Long>();
            long times = step.getTimes();
            // What a run takes of its own output is not in the used items, so only the gain is new.
            addCount(outputs, outputKey, recipe.netGainPerRun() * times);
            for (ItemStack leftover : recipe.getLeftovers()) {
                if (leftover != null && leftover.stackSize > 0 && leftover.getItem() != null) {
                    ItemKey key = ItemKey.of(leftover);
                    if (key != null) {
                        addCount(outputs, key, (long) leftover.stackSize * times);
                    }
                }
            }
            for (CraftRecipe.ItemOutput extra : recipe.getChanceOutputs()) {
                if (extra.getChance() >= RecipeByproduct.FULL_CHANCE) {
                    addCount(outputs, extra.getItem(), (long) extra.getCount() * times);
                }
            }
            return new Step(
                false,
                "",
                null,
                times,
                outputKey,
                outputStack.stackSize,
                null,
                0L,
                inputs,
                outputs,
                step.getToolUses());
        }

        /**
         * A recipe may say "sand of any kind" (damage 32767, nearly every furnace recipe). The machine needs the real
         * item, so the step is split by what the plan takes. Null when a run would have to mix kinds in one slot.
         */
        static List<Step> withRealItems(Step step, CraftStep planned) {
            if (step == null) {
                return null;
            }
            if (!step.machine || !hasAnyKind(step.recipe)) {
                return Collections.singletonList(step);
            }
            Map<ItemKey, Long> left = new LinkedHashMap<ItemKey, Long>(planned.getItemsUsed());
            for (RecipeIngredient ingredient : step.recipe.ingredients()) {
                if (!ingredient.isTool() && !anyKind(ingredient)) {
                    Long have = left.get(ingredient.item());
                    if (have != null) {
                        left.put(ingredient.item(), Long.valueOf(have.longValue() - ingredient.count() * step.times));
                    }
                }
            }
            List<Step> parts = new ArrayList<Step>();
            long open = step.times;
            while (open > 0L) {
                List<RecipeIngredient> real = new ArrayList<RecipeIngredient>();
                Map<ItemKey, Long> perRun = new LinkedHashMap<ItemKey, Long>();
                for (RecipeIngredient ingredient : step.recipe.ingredients()) {
                    if (ingredient.isTool() || !anyKind(ingredient)) {
                        real.add(ingredient);
                        continue;
                    }
                    ItemKey found = null;
                    for (Map.Entry<ItemKey, Long> entry : left.entrySet()) {
                        Long taken = perRun.get(entry.getKey());
                        if (entry.getKey()
                            .getItem()
                            == ingredient.item()
                                .getItem()
                            && entry.getValue()
                                .longValue() - (taken == null ? 0L : taken.longValue()) >= ingredient.count()) {
                            found = entry.getKey();
                            break;
                        }
                    }
                    if (found == null) {
                        return null;
                    }
                    addCount(perRun, found, ingredient.count());
                    real.add(new RecipeIngredient(found, ingredient.count(), false));
                }
                long runs = open;
                for (Map.Entry<ItemKey, Long> entry : perRun.entrySet()) {
                    runs = Math.min(
                        runs,
                        left.get(entry.getKey())
                            .longValue()
                            / entry.getValue()
                                .longValue());
                }
                for (Map.Entry<ItemKey, Long> entry : perRun.entrySet()) {
                    left.put(
                        entry.getKey(),
                        Long.valueOf(
                            left.get(entry.getKey())
                                .longValue()
                                - entry.getValue()
                                    .longValue() * runs));
                }
                TaughtRecipe recipe = new TaughtRecipe(
                    step.recipe.id(),
                    step.recipe.machineType(),
                    step.recipe.output(),
                    step.recipe.outputCount(),
                    real,
                    step.recipe.fluidIngredients(),
                    step.recipe.byproducts(),
                    step.recipe.fluidOutputs(),
                    step.recipe.reversed(),
                    step.recipe.circuit(),
                    step.recipe.specialItem(),
                    step.recipe.gtEut(),
                    step.recipe.gtDuration(),
                    step.recipe.gtSpecialValue(),
                    step.recipe.flow());
                parts.add(
                    new Step(
                        true,
                        step.machineType,
                        recipe,
                        runs,
                        step.output,
                        step.outputCount,
                        step.outputFluid,
                        step.outputFluidAmount,
                        step.tableInputs,
                        step.tableOutputs,
                        step.toolUses));
                open -= runs;
            }
            return parts;
        }

        private static boolean anyKind(RecipeIngredient ingredient) {
            return ingredient.item()
                .getDamage() == OreDictionary.WILDCARD_VALUE;
        }

        private static boolean hasAnyKind(TaughtRecipe recipe) {
            for (RecipeIngredient ingredient : recipe.ingredients()) {
                if (!ingredient.isTool() && anyKind(ingredient)) {
                    return true;
                }
            }
            return false;
        }

        private static void addCount(Map<ItemKey, Long> map, ItemKey key, long amount) {
            if (key == null || amount <= 0L) {
                return;
            }
            Long current = map.get(key);
            map.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + amount));
        }

        NBTTagCompound writeToNBT() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setBoolean("machine", machine);
            tag.setString("machineType", machineType);
            tag.setLong("times", times);
            tag.setTag("output", RecipeNbt.writeKey(output));
            tag.setInteger("outputCount", outputCount);
            tag.setString("outputFluid", outputFluid == null ? "" : outputFluid.getName());
            tag.setLong("outputFluidAmount", outputFluidAmount);
            tag.setTag("tableInputs", RecipeNbt.writeMap(tableInputs));
            tag.setTag("tableOutputs", RecipeNbt.writeMap(tableOutputs));
            if (!toolUses.isEmpty()) {
                tag.setTag("toolUses", RecipeNbt.writeToolUses(toolUses));
            }
            if (recipe != null) {
                tag.setTag("recipe", RecipeNbt.writeRecipe(recipe));
            }
            return tag;
        }

        static Step readFromNBT(NBTTagCompound tag) {
            if (tag == null) {
                return null;
            }
            ItemKey output = RecipeNbt.readKey(tag.getCompoundTag("output"));
            int outCount = tag.getInteger("outputCount");
            long times = tag.getLong("times");
            if (times <= 0L) {
                return null;
            }
            boolean machine = tag.getBoolean("machine");
            TaughtRecipe recipe = machine ? RecipeNbt.readRecipe(tag.getCompoundTag("recipe")) : null;
            if (machine && recipe == null) {
                return null;
            }
            FluidKey outputFluid = null;
            String fluidName = tag.getString("outputFluid");
            long outputFluidAmount = tag.getLong("outputFluidAmount");
            if (!fluidName.isEmpty()) {
                net.minecraftforge.fluids.Fluid found = net.minecraftforge.fluids.FluidRegistry.getFluid(fluidName);
                outputFluid = found == null ? null : FluidKey.of(found, null);
                if (outputFluid == null) {
                    return null;
                }
            }
            if (machine) {
                if (output == null && outputFluid == null) {
                    return null;
                }
            } else if (output == null || outCount <= 0 || outputFluid != null) {
                return null;
            }
            return new Step(
                machine,
                tag.getString("machineType"),
                recipe,
                times,
                output,
                outCount,
                outputFluid,
                outputFluidAmount,
                RecipeNbt.readMap(tag.getCompoundTag("tableInputs")),
                RecipeNbt.readMap(tag.getCompoundTag("tableOutputs")),
                RecipeNbt.readToolUses(tag.getCompoundTag("toolUses")));
        }
    }

    /** One active machine use: one engine bound to at most one machine and one step. */
    private static final class MachineUse {

        final int stepIndex;
        final ProcessingEngine engine;
        long observedRuns;
        String machineId;
        String machineName = "";
        Object machineIdentity;
        int calcX = Integer.MIN_VALUE;
        int calcY = Integer.MIN_VALUE;
        int calcZ = Integer.MIN_VALUE;
        int machineX = Integer.MIN_VALUE;
        int machineY = Integer.MIN_VALUE;
        int machineZ = Integer.MIN_VALUE;
        int runTicks = 20;
        int progress = -1;
        int maxProgress = -1;
        boolean stepHasFluids;
        /** False while its machine is not among those of the network, so it takes no share of them. */
        boolean offered = true;
        ProcessingEngine.Offer offer;
        ProcessingOrderHost.MachineSlot boundSlot;
        ProcessingOrderHost.MachineSlot seenSlot;
        /** False while it lacks a tool nobody could give it; then the others of the set may go to another order. */
        boolean toolsReady = true;

        MachineUse(int stepIndex, ProcessingEngine engine, long observedRuns, String machineId) {
            this.stepIndex = stepIndex;
            this.engine = engine;
            this.observedRuns = observedRuns;
            this.machineId = machineId == null ? "" : machineId;
        }

        void remember(ProcessingOrderHost.MachineSlot slot) {
            calcX = slot.x;
            calcY = slot.y;
            calcZ = slot.z;
            if (slot.machineX != Integer.MIN_VALUE) {
                machineX = slot.machineX;
                machineY = slot.machineY;
                machineZ = slot.machineZ;
            }
        }

        boolean isElsewhere(ProcessingOrderHost.MachineSlot slot) {
            return machineX != Integer.MIN_VALUE && slot.machineX != Integer.MIN_VALUE
                && (machineX != slot.machineX || machineY != slot.machineY || machineZ != slot.machineZ);
        }

        boolean hasCalculator() {
            return calcX != Integer.MIN_VALUE && calcY != Integer.MIN_VALUE && calcZ != Integer.MIN_VALUE;
        }
    }

    private static final class SlotInfo {

        final ProcessingOrderHost.MachineSlot slot;
        final MachineTarget target;
        final String id;
        final Object identity;
        final String type;
        final String key;

        SlotInfo(ProcessingOrderHost.MachineSlot slot) {
            this.slot = slot;
            this.target = slot.target;
            this.id = safeId(target);
            Object identityValue;
            try {
                identityValue = target.machineIdentity();
            } catch (Throwable ignored) {
                SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
                identityValue = id;
            }
            this.identity = identityValue == null ? id : identityValue;
            String typeValue;
            try {
                typeValue = target.machineType();
            } catch (Throwable ignored) {
                SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
                typeValue = "";
            }
            this.type = typeValue == null ? "" : typeValue;
            this.key = id.isEmpty() ? String.valueOf(System.identityHashCode(identity)) : id;
        }
    }

    private static final class Candidate {

        final SlotInfo info;
        final int priority;
        final int ticks;

        Candidate(SlotInfo info, int priority, int ticks) {
            this.info = info;
            this.priority = priority;
            this.ticks = ticks;
        }
    }

    private static final class StepCandidates {

        final List<Candidate> free = new ArrayList<Candidate>();
        final Set<Object> identities = new HashSet<Object>();
        int tierCapacity = Integer.MAX_VALUE;
        int slotCount;
        long builtAt = Long.MIN_VALUE;
        int cursor;
        int tickMin = Integer.MAX_VALUE;
        int tickMax = Integer.MIN_VALUE;

        boolean uniformTicks() {
            return tickMin == tickMax;
        }
    }

    private static final int LEDGER_WAIT_LIMIT = 200;
    private static final long SKIP_TICKS = 20L;
    private static final long FETCH_RETRY_TICKS = 20L;

    private final long id;
    private final int anchorX;
    private final int anchorY;
    private final int anchorZ;
    private final String playerName;
    private final ItemKey target;
    private final long amount;
    private final List<Step> steps;
    private final Map<ItemKey, Long> initialTake;
    private final VirtualItemStore stock;
    private ProcessingEngine facadeEngine;
    private final long[] stepRunsDone;
    private final List<MachineUse> uses = new ArrayList<MachineUse>();
    private final OrderLedger ledger = new OrderLedger();
    private State state = State.RUNNING;
    private State returnState = State.DONE;
    private State abortState = State.FAILED;
    private String abortMessage = "";
    private String abortStatus = "";
    private boolean aborting;
    private boolean cancelRequested;
    private boolean paused;
    private boolean queued;
    private String origin = "order";
    private boolean quiet;
    private String rule = "";
    private String message = "";
    private final Set<String> touched = new LinkedHashSet<String>();
    private final Map<String, int[]> reported = new LinkedHashMap<String, int[]>();
    private final transient Map<String, Long> skipUntil = new HashMap<String, Long>();
    private final transient Map<ItemKey, Long> fetchFailedUntil = new HashMap<ItemKey, Long>();
    /** Tools this order could not get, with the tick until which that counts. */
    private final transient Map<ItemKey, Long> wantedTools = new HashMap<ItemKey, Long>();
    private transient Set<ItemKey> toolKeys;
    private int ledgerMissingTicks;
    private long lastDelivered;
    private long lastTarget;
    private long born;
    /** Steps that an ME network builds. */
    private final OutsideSteps outside = new OutsideSteps();
    private int patienceTicks;
    private int idleTicks;
    private int lastSeenStep = -1;
    private long lastSeenDelivered = -1L;
    private long lastSeenRuns = -1L;
    /** Target items already handed to storage by this order, across all runs and machines. */
    private long targetDelivered;
    private long initialTakenTotal;
    private long returnedTotal;
    private transient String shareKey = "";
    private transient long etaTicks = -1L;
    private transient List<ProcessingOrderHost.MachineSlot> lastSlots = Collections.emptyList();
    private transient List<ProcessingOrderHost.MachineSlot> indexedSlots = Collections.emptyList();
    private transient Map<String, ProcessingOrderHost.MachineSlot> slotsByIdCache = new HashMap<String, ProcessingOrderHost.MachineSlot>();
    private transient Map<Integer, StepCandidates> candidateCache = new HashMap<Integer, StepCandidates>();
    private transient FluidStore tickFluids;
    private transient String networkKey = "";
    private transient Set<String> readyKinds = new HashSet<String>();
    private transient Set<String> nextReadyKinds = new HashSet<String>();
    private transient List<MachineTarget> cachedPresentMachines;
    private transient boolean hasTicked;
    private transient long lastReportStamp;
    private transient boolean reportedOnce;
    private transient long tickSeq;
    private transient long etaAt = -1L;
    private transient int lastStoryStep = -1;
    private transient String lastStoryStatus = "";
    private transient String lastRecordedStuck = "";
    private transient State lastStoryState;

    private ProcessingOrderJob(long id, int anchorX, int anchorY, int anchorZ, String playerName, ItemKey target,
        long amount, List<Step> steps, Map<ItemKey, Long> initialTake, VirtualItemStore stock,
        ProcessingEngine engine) {
        this.initialTake = initialTake == null ? new LinkedHashMap<ItemKey, Long>() : initialTake;
        this.id = id;
        this.anchorX = anchorX;
        this.anchorY = anchorY;
        this.anchorZ = anchorZ;
        this.playerName = playerName == null ? "" : playerName;
        this.target = target;
        this.amount = amount;
        this.steps = Collections.unmodifiableList(new ArrayList<Step>(steps));
        this.stock = stock == null ? new VirtualItemStore() : stock;
        this.facadeEngine = engine == null ? new ProcessingEngine(this.stock) : engine;
        this.stepRunsDone = new long[this.steps.size()];
    }

    /**
     * Builds a job from a plan. Returns null when a machine step cannot be reconstructed
     * (which should only happen for a malformed plan).
     */
    public static ProcessingOrderJob create(long id, int anchorX, int anchorY, int anchorZ, String playerName,
        CraftPlan plan) {
        return create(id, anchorX, anchorY, anchorZ, playerName, plan, 0);
    }

    public static ProcessingOrderJob create(long id, int anchorX, int anchorY, int anchorZ, String playerName,
        CraftPlan plan, int patienceTicks) {
        if (plan == null || !plan.isPossible()
            || plan.getSteps()
                .isEmpty()) {
            return null;
        }
        List<Step> steps = new ArrayList<Step>();
        for (CraftStep craftStep : plan.getSteps()) {
            List<Step> parts = Step.withRealItems(Step.fromCraftStep(craftStep), craftStep);
            if (parts == null) {
                return null;
            }
            steps.addAll(parts);
        }
        VirtualItemStore stock = new VirtualItemStore();
        Map<ItemKey, Long> take = new LinkedHashMap<ItemKey, Long>();
        for (Map.Entry<ItemKey, Long> entry : plan.getItemsTaken()
            .entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                take.put(entry.getKey(), entry.getValue());
            }
        }
        ProcessingOrderJob job = new ProcessingOrderJob(
            id,
            anchorX,
            anchorY,
            anchorZ,
            playerName,
            plan.getTargetKey(),
            plan.getTargetAmount(),
            steps,
            take,
            stock,
            null);
        job.patienceTicks = Math.max(0, patienceTicks);
        return job;
    }

    /** Extracts the plan's initial items from storage into the job pool, all or nothing. */
    public boolean begin(ProcessingOrderHost host) {
        return begin(host, initialTake);
    }

    /** Extracts the items listed by the plan from network storage into the job pool. */
    public boolean begin(ProcessingOrderHost host, Map<ItemKey, Long> initialTake) {
        if (host == null || state != State.RUNNING) {
            return false;
        }
        ItemStore storage = host.storage();
        if (storage == null) {
            return false;
        }
        if (!prepareNetwork(storage, this)) {
            return false;
        }
        Map<ItemKey, Long> available;
        try {
            available = storage.list();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            available = Collections.emptyMap();
        }
        if (initialTake != null) {
            for (Map.Entry<ItemKey, Long> entry : initialTake.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null
                    || entry.getValue()
                        .longValue() <= 0L) {
                    continue;
                }
                Long have = available.get(entry.getKey());
                if (have == null || have.longValue() < entry.getValue()
                    .longValue()) {
                    return false;
                }
            }
        }
        Map<ItemKey, Long> extracted = new LinkedHashMap<ItemKey, Long>();
        if (initialTake != null) {
            for (Map.Entry<ItemKey, Long> entry : initialTake.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null
                    || entry.getValue()
                        .longValue() <= 0L) {
                    continue;
                }
                long needed = entry.getValue()
                    .longValue();
                long got = extractFrom(storage, entry.getKey(), needed);
                if (got > 0L) {
                    extracted.put(entry.getKey(), Long.valueOf(got));
                    stock.add(entry.getKey(), got);
                    initialTakenTotal = saturatedAdd(initialTakenTotal, got);
                }
                if (got < needed) {
                    rollback(storage, extracted);
                    if (stock.isEmpty()) {
                        return false;
                    }
                    // The storage does not take everything back: the order goes on as a failed one
                    // that returns its items as soon as there is room.
                    message = Localized.key("scc_processing.msg.missing_table_materials", entry.getKey());
                    startReturn(host, State.FAILED);
                    return true;
                }
            }
        }
        String key = "";
        try {
            key = host.networkKey();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            key = "";
        }
        if (key != null && !key.isEmpty()) {
            networkKey = key;
        } else if (networkKey == null || networkKey.isEmpty()) {
            networkKey = anchorX + "," + anchorY + "," + anchorZ;
        }
        OrderShare.start(this);
        recordStory(true);
        return true;
    }

    private void rollback(ItemStore storage, Map<ItemKey, Long> extracted) {
        if (storage == null) {
            return;
        }
        for (Map.Entry<ItemKey, Long> entry : extracted.entrySet()) {
            long remaining = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            while (remaining > 0L) {
                int chunk = (int) Math.min(Integer.MAX_VALUE, remaining);
                ItemStack stack = entry.getKey()
                    .toStack(chunk);
                ItemStack left = storage.insert(stack, false);
                long moved = chunk - (left == null ? 0 : left.stackSize);
                if (moved <= 0L) {
                    break;
                }
                remaining -= moved;
                stock.take(entry.getKey(), moved);
                returnedTotal = saturatedAdd(returnedTotal, moved);
            }
        }
    }

    private static long extractFrom(ItemStore storage, ItemKey key, long amount) {
        long done = 0L;
        while (done < amount) {
            int chunk = (int) Math.min(Integer.MAX_VALUE, amount - done);
            ItemStack got;
            try {
                got = storage.extract(key, chunk, false);
            } catch (Throwable ignored) {
                SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
                got = null;
            }
            if (got == null || got.stackSize <= 0) {
                break;
            }
            done += got.stackSize;
        }
        return done;
    }

    public long id() {
        return id;
    }

    public int anchorX() {
        return anchorX;
    }

    public int anchorY() {
        return anchorY;
    }

    public int anchorZ() {
        return anchorZ;
    }

    public String playerName() {
        return playerName;
    }

    public ItemKey target() {
        return target;
    }

    public long amount() {
        return amount;
    }

    public State state() {
        return state;
    }

    /** Resolved patience in ticks; 0 means no timeout. */
    public int patienceTicks() {
        return patienceTicks;
    }

    public int idleTicks() {
        return idleTicks;
    }

    public boolean isFinished() {
        return state == State.DONE || state == State.CANCELLED || state == State.FAILED;
    }

    /** Paused jobs keep their reservations and continue when set to false. */
    public boolean isPaused() {
        return paused;
    }

    public boolean setPaused(boolean value) {
        if (isFinished() || state == State.RETURNING || cancelRequested || aborting) {
            return false;
        }
        if (paused == value) {
            return false;
        }
        paused = value;
        idleTicks = 0;
        return true;
    }

    /** Queued jobs hold their reserved items and start in queue order once a slot is free. */
    public boolean isQueued() {
        return queued;
    }

    void setQueued(boolean value) {
        queued = value;
    }

    /** Order source that placed this job: order, standing, logic, requester or transfer. */
    public String origin() {
        return origin == null || origin.isEmpty() ? "order" : origin;
    }

    /** True when nobody wants to be told about the end of this order. */
    public boolean quiet() {
        return quiet;
    }

    public void setQuiet(boolean value) {
        quiet = value;
    }

    public void setOrigin(String value) {
        origin = value == null || value.isEmpty() ? "order" : value;
    }

    public String rule() {
        return rule == null ? "" : rule;
    }

    public void setRule(String value) {
        rule = value == null ? "" : value;
    }

    public List<Step> stepList() {
        return steps;
    }

    public long stepRunsDone(int index) {
        return index >= 0 && index < stepRunsDone.length ? stepRunsDone[index] : 0L;
    }

    public Map<ItemKey, Long> initialTake() {
        return Collections.unmodifiableMap(initialTake);
    }

    public String networkKeyView() {
        return effectiveNetworkKey();
    }

    public long deliveredTarget() {
        return targetDelivered;
    }

    public boolean isCancelling() {
        return cancelRequested;
    }

    public boolean isAborting() {
        return aborting;
    }

    public String abortStatusCode() {
        return abortStatus == null ? "" : abortStatus;
    }

    /** Engine-level reason for the current wait, or the last abort text. */
    public String waitText() {
        if (aborting && abortMessage != null && !abortMessage.isEmpty()) {
            return abortMessage;
        }
        for (MachineUse use : uses) {
            String text = use.engine.message();
            if (text != null && !text.trim()
                .isEmpty()) {
                return text;
            }
        }
        return outside.message();
    }

    void setShareKey(String key) {
        shareKey = key == null ? "" : key;
    }

    boolean wantsMachineType(String network, String machineType) {
        if (state != State.RUNNING || cancelRequested || aborting) {
            return false;
        }
        String net = network == null ? "" : network;
        String own = effectiveNetworkKey();
        if (!own.equals(net)) {
            return false;
        }
        if (hasTicked) {
            if (machineType != null && readyKinds.contains(machineType)) {
                return true;
            }
            for (MachineUse use : uses) {
                if (use.offered && use.stepIndex >= 0 && use.stepIndex < steps.size()) {
                    Step step = steps.get(use.stepIndex);
                    if (step.machine && machineType != null && machineType.equals(step.machineType)) {
                        return true;
                    }
                }
            }
            return false;
        }
        for (Step step : steps) {
            if (step.machine && step.times > 0L && machineType != null && machineType.equals(step.machineType)) {
                return true;
            }
        }
        return false;
    }

    private String effectiveNetworkKey() {
        if (networkKey == null || networkKey.isEmpty()) {
            return anchorX + "," + anchorY + "," + anchorZ;
        }
        return networkKey;
    }

    /** True when this job was (or is) displayed on the calculator at these coordinates. */
    public boolean touchesCalculator(int x, int y, int z) {
        return touched.contains(x + "," + y + "," + z);
    }

    public boolean isWaitingForMachine() {
        if (state != State.RUNNING || cancelRequested || aborting || !hasIncompleteMachineStep()) {
            return false;
        }
        if (outside.working() || tableWorks) {
            return false;
        }
        if (uses.isEmpty()) {
            return true;
        }
        for (MachineUse use : uses) {
            if (use.engine.isActive() && use.engine.status() != ProcessingEngine.Status.WAITING_MACHINE) {
                return false;
            }
        }
        return true;
    }

    public String message() {
        return message == null ? "" : message;
    }

    public int stepIndex() {
        for (int i = 0; i < steps.size(); i++) {
            if (stepRunsDone[i] < steps.get(i).times) {
                return i;
            }
        }
        return steps.size();
    }

    public List<Step> steps() {
        return steps;
    }

    public VirtualItemStore stock() {
        return stock;
    }

    /** The first active machine engine, or the idle facade engine when none is active. */
    public ProcessingEngine engine() {
        if (!uses.isEmpty()) {
            return uses.get(0).engine;
        }
        return facadeEngine;
    }

    /** All pending item returns across every active machine engine. */
    public Map<ItemKey, Long> pendingItems() {
        Map<ItemKey, Long> result = new LinkedHashMap<ItemKey, Long>();
        for (MachineUse use : uses) {
            for (Map.Entry<ItemKey, Long> entry : use.engine.pendingItems()
                .entrySet()) {
                addCount(
                    result,
                    entry.getKey(),
                    entry.getValue() == null ? 0L
                        : entry.getValue()
                            .longValue());
            }
        }
        for (Map.Entry<ItemKey, Long> entry : facadeEngine.pendingItems()
            .entrySet()) {
            addCount(
                result,
                entry.getKey(),
                entry.getValue() == null ? 0L
                    : entry.getValue()
                        .longValue());
        }
        return result;
    }

    private static void addCount(Map<ItemKey, Long> map, ItemKey key, long amount) {
        if (map == null || key == null || amount <= 0L) {
            return;
        }
        Long current = map.get(key);
        map.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + amount));
    }

    public long pendingReturnCount() {
        long total = 0L;
        for (Map.Entry<ItemKey, Long> entry : pendingItems().entrySet()) {
            total += entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
        }
        return total;
    }

    /** All pending fluid returns across every active machine engine. */
    public Map<FluidKey, Long> pendingFluids() {
        Map<FluidKey, Long> result = new LinkedHashMap<FluidKey, Long>();
        for (MachineUse use : uses) {
            for (Map.Entry<FluidKey, Long> entry : use.engine.pendingFluidItems()
                .entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    Long current = result.get(entry.getKey());
                    result.put(
                        entry.getKey(),
                        Long.valueOf(
                            (current == null ? 0L : current.longValue()) + entry.getValue()
                                .longValue()));
                }
            }
        }
        for (Map.Entry<FluidKey, Long> entry : facadeEngine.pendingFluidItems()
            .entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                Long current = result.get(entry.getKey());
                result.put(
                    entry.getKey(),
                    Long.valueOf(
                        (current == null ? 0L : current.longValue()) + entry.getValue()
                            .longValue()));
            }
        }
        return result;
    }

    public long delivered() {
        return lastDelivered;
    }

    public long born() {
        return born;
    }

    public void setBorn(long value) {
        born = value;
    }

    public long currentTarget() {
        return lastTarget;
    }

    /** Estimates ticks left for the remaining steps with the machines seen so far, -1 if unknown. */
    public long estimatedTicksRemaining() {
        return etaTicks;
    }

    /** Active machine uses of this job, for progress, ETA and the job window. */
    public List<MachineUseView> machineUses() {
        List<MachineUseView> result = new ArrayList<MachineUseView>(uses.size());
        for (MachineUse use : uses) {
            result.add(viewOf(use));
        }
        return result;
    }

    private MachineUseView viewOf(MachineUse use) {
        Step step = use.stepIndex >= 0 && use.stepIndex < steps.size() ? steps.get(use.stepIndex) : null;
        return new MachineUseView(
            use.stepIndex,
            step == null ? null : step.output,
            step == null ? "" : step.recipe == null ? step.machineType : step.recipe.id(),
            use.machineId,
            use.machineName,
            use.calcX,
            use.calcY,
            use.calcZ,
            use.engine.runsDone(),
            use.engine.runsPlanned(),
            use.engine.status()
                .name());
    }

    /** Network identity used by the job window and Network Tool report. */
    public String networkKey() {
        return effectiveNetworkKey();
    }

    /** Active machine uses of one step (for the job window). */
    public List<MachineUseView> stepMachineUses(int stepIndex) {
        List<MachineUseView> result = new ArrayList<MachineUseView>();
        for (MachineUseView use : machineUses()) {
            if (use.stepIndex == stepIndex) {
                result.add(use);
            }
        }
        return result;
    }

    /** Public read-only view of one active machine use. */
    public static final class MachineUseView {

        public final int stepIndex;
        public final ItemKey stepOutput;
        public final String recipeId;
        public final String machineId;
        public final String machineName;
        public final String machineType;
        public final String place;
        public final int calculatorX;
        public final int calculatorY;
        public final int calculatorZ;
        public final long runsDone;
        public final long runsPlanned;
        public final String status;

        MachineUseView(int stepIndex, ItemKey stepOutput, String recipeId, String machineId, String machineName,
            int calculatorX, int calculatorY, int calculatorZ, long runsDone, long runsPlanned, String status) {
            this.stepIndex = stepIndex;
            this.stepOutput = stepOutput;
            this.recipeId = recipeId == null ? "" : recipeId;
            this.machineId = machineId == null ? "" : machineId;
            this.machineName = machineName == null || machineName.isEmpty() ? "" : machineName;
            this.machineType = this.machineName;
            this.calculatorX = calculatorX;
            this.calculatorY = calculatorY;
            this.calculatorZ = calculatorZ;
            this.place = calculatorX == Integer.MIN_VALUE || calculatorY == Integer.MIN_VALUE
                || calculatorZ == Integer.MIN_VALUE ? "" : calculatorX + " / " + calculatorY + " / " + calculatorZ;
            this.runsDone = runsDone;
            this.runsPlanned = runsPlanned;
            this.status = status == null ? "" : status;
        }
    }

    /** Cancels the order and returns everything through the host storage. */
    public boolean cancel(ProcessingOrderHost host) {
        if (isFinished()) {
            return false;
        }
        paused = false;
        queued = false;
        if (state == State.RETURNING) {
            returnState = State.CANCELLED;
            cancelRequested = true;
            return true;
        }
        cancelRequested = true;
        aborting = true;
        abortState = State.CANCELLED;
        abortStatus = "CANCELLED";
        abortMessage = "";
        if (uses.isEmpty()) {
            message = Localized.key("scc_processing.msg.cancelled");
            OrderShare.forget(this);
            startReturn(host, State.CANCELLED);
        } else {
            cancelAllEngines();
        }
        return true;
    }

    /** One server tick. Never blocks; waiting for a machine or for storage space just returns. */
    public void tick(ProcessingOrderHost host) {
        if (host == null) {
            return;
        }
        if (!prepareNetwork(host.storage(), this)) {
            return;
        }
        if (lastStoryState == null) {
            recordStory(true);
        }
        if (state == State.RETURNING) {
            List<ProcessingOrderHost.MachineSlot> slots = host.machines();
            recoverLedger(host, slots == null ? Collections.<ProcessingOrderHost.MachineSlot>emptyList() : slots);
            flush(host);
            return;
        }
        if (state != State.RUNNING) {
            return;
        }
        if (queued) {
            return;
        }
        if (paused && !cancelRequested && !aborting) {
            return;
        }
        if (patienceTicks > 0 && !OrderTimeouts.never(patienceTicks)) {
            long runs = 0L;
            for (int i = 0; i < stepRunsDone.length; i++) {
                runs += Math.max(0L, stepRunsDone[i]);
            }
            // A long step reports nothing for many minutes while its machine works on; that is no reason to give up.
            for (MachineUse use : uses) {
                runs += use.engine.machineMoves() + use.engine.delivered();
            }
            int step = stepIndex();
            if (step != lastSeenStep || lastDelivered != lastSeenDelivered || runs != lastSeenRuns) {
                lastSeenStep = step;
                lastSeenDelivered = lastDelivered;
                lastSeenRuns = runs;
                idleTicks = 0;
            } else if (++idleTicks > patienceTicks) {
                requestAbort(State.FAILED, Localized.key("scc_processing.msg.timeout"), "TIMEOUT");
            }
        }
        long now = host.worldTicks();
        if (now < 0L) {
            OrderShare.advanceClock();
            now = OrderShare.clock();
        }
        List<ProcessingOrderHost.MachineSlot> slots = host.machines();
        if (slots == null) {
            slots = Collections.emptyList();
        }
        boolean slotsStable = sameSlots(indexedSlots, slots);
        if (!slotsStable || cachedPresentMachines == null) {
            List<MachineTarget> present = new ArrayList<MachineTarget>(slots.size());
            for (ProcessingOrderHost.MachineSlot slot : slots) {
                if (slot != null && slot.target != null) {
                    present.add(slot.target);
                }
            }
            cachedPresentMachines = present;
        }
        facadeEngine.setPresentMachines(cachedPresentMachines);
        for (MachineUse use : uses) {
            if (use.engine != null) {
                use.engine.setPresentMachines(cachedPresentMachines);
            }
        }
        lastSlots = slots;
        tickFluids = null;
        tickSeq++;
        if (!slotsStable) {
            Map<String, ProcessingOrderHost.MachineSlot> rebuilt = new HashMap<String, ProcessingOrderHost.MachineSlot>();
            for (ProcessingOrderHost.MachineSlot slot : slots) {
                if (slot == null || slot.target == null) {
                    continue;
                }
                String slotId = safeId(slot.target);
                if (!slotId.isEmpty()) {
                    rebuilt.put(slotId, slot);
                }
            }
            if (!sameMachines(indexedSlots, slots)) {
                candidateCache.clear();
            }
            indexedSlots = new ArrayList<ProcessingOrderHost.MachineSlot>(slots);
            slotsByIdCache = rebuilt;
        }
        Map<String, ProcessingOrderHost.MachineSlot> slotsById = slotsByIdCache;
        nextReadyKinds.clear();
        try {
            tickRunning(host, slots, slotsById, slotsStable, now);
        } finally {
            readyKinds.clear();
            readyKinds.addAll(nextReadyKinds);
            hasTicked = true;
        }
    }

    /** Records only changes of step, status or state, never one event per tick or per item. */
    private void recordStory(boolean checkStatus) {
        try {
            boolean changed = false;
            String key = effectiveNetworkKey();
            int step = stepIndex();
            if (step != lastStoryStep) {
                if (lastStoryStep >= 0 && lastStoryStep < steps.size()
                    && stepRunsDone[lastStoryStep] >= steps.get(lastStoryStep).times) {
                    SccStory.record(key, SccStory.Kind.STEP_FINISHED, lastStoryStep, stepRunsDone[lastStoryStep]);
                }
                if (step < steps.size()) {
                    Step next = steps.get(step);
                    SccStory.record(
                        key,
                        SccStory.Kind.STEP_STARTED,
                        step,
                        next.machine ? next.machineType : "table",
                        next.times);
                }
                lastStoryStep = step;
                lastRecordedStuck = "";
                changed = true;
            }
            if (state != lastStoryState) {
                if (state == State.DONE) {
                    SccStory.record(key, SccStory.Kind.ORDER_FINISHED, id, lastDelivered);
                } else if (state == State.CANCELLED) {
                    SccStory.record(key, SccStory.Kind.ORDER_CANCELLED, id);
                } else if (state == State.FAILED) {
                    SccStory.record(key, SccStory.Kind.ORDER_STUCK, id, "FAILED", message);
                }
                lastStoryState = state;
                changed = true;
            }
            // A running order's status is checked only at events and rare polls: new slot objects
            // every tick must not turn a status check into a per-tick scan of every machine.
            if (checkStatus && state == State.RUNNING) {
                String status = storyStatus();
                if (!status.equals(lastStoryStatus)) {
                    if ((status.startsWith("WAITING") || status.startsWith("FAILED") || status.startsWith("MACHINE"))
                        && !status.equals(lastRecordedStuck)) {
                        SccStory.record(
                            key,
                            SccStory.Kind.ORDER_STUCK,
                            id,
                            status,
                            message == null || message.isEmpty() ? status : message);
                        lastRecordedStuck = status;
                    }
                    lastStoryStatus = status;
                }
            }
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            // the story must never stop an order
        }
    }

    private String storyStatus() {
        if (state != State.RUNNING) {
            return state.name();
        }
        if (!uses.isEmpty()) {
            ProcessingEngine.Status first = null;
            ProcessingEngine.Status firstWaiting = null;
            for (MachineUse use : uses) {
                ProcessingEngine.Status status = use.engine.status();
                if (first == null) {
                    first = status;
                }
                if (ProcessingEngine.isFailure(status) || status == ProcessingEngine.Status.FAILED_MACHINE_GONE) {
                    return status.name();
                }
                if (firstWaiting == null && status.name()
                    .startsWith("WAITING")) {
                    firstWaiting = status;
                }
            }
            if (firstWaiting != null) {
                return firstWaiting.name();
            }
            return first == null ? ProcessingEngine.Status.IDLE.name() : first.name();
        }
        if (!message.isEmpty()) {
            return message;
        }
        return isWaitingForMachine() ? "WAITING_MACHINE" : "RUNNING";
    }

    private static boolean sameSlots(List<ProcessingOrderHost.MachineSlot> first,
        List<ProcessingOrderHost.MachineSlot> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (int i = 0; i < first.size(); i++) {
            if (first.get(i) != second.get(i)) {
                return false;
            }
        }
        return true;
    }

    /**
     * The game makes new slot objects every tick. The choice of machines stays good as long as the same machines stand
     * at the same places with the same settings.
     */
    private static boolean sameMachines(List<ProcessingOrderHost.MachineSlot> first,
        List<ProcessingOrderHost.MachineSlot> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (int i = 0; i < first.size(); i++) {
            ProcessingOrderHost.MachineSlot a = first.get(i);
            ProcessingOrderHost.MachineSlot b = second.get(i);
            if (a == b) {
                continue;
            }
            if (a == null || b == null
                || a.x != b.x
                || a.y != b.y
                || a.z != b.z
                || a.machineX != b.machineX
                || a.machineY != b.machineY
                || a.machineZ != b.machineZ
                || a.settings != b.settings
                || a.tier != b.tier
                || a.redstonePowered != b.redstonePowered
                || a.target == null
                || b.target == null
                || !safeIdentity(a.target, "").equals(safeIdentity(b.target, ""))) {
                return false;
            }
        }
        return true;
    }

    private void tickRunning(ProcessingOrderHost host, List<ProcessingOrderHost.MachineSlot> slots,
        Map<String, ProcessingOrderHost.MachineSlot> slotsById, boolean slotsStable, long now) {
        try {
            String key = host.networkKey();
            if (key != null && !key.isEmpty()) {
                networkKey = key;
            } else if (networkKey == null || networkKey.isEmpty()) {
                networkKey = anchorX + "," + anchorY + "," + anchorZ;
            }
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            // world-free host
        }
        if (cancelRequested) {
            aborting = true;
            abortState = State.CANCELLED;
            abortStatus = "CANCELLED";
            abortMessage = "";
            cancelAllEngines();
        } else if (aborting) {
            cancelAllEngines();
        }
        for (int index = uses.size() - 1; index >= 0; index--) {
            if (index >= uses.size()) {
                continue;
            }
            tickUse(host, uses.get(index), slots, slotsById, slotsStable, now);
        }
        if (cancelRequested && uses.isEmpty()) {
            message = Localized.key("scc_processing.msg.cancelled");
            clearAllReports(host);
            OrderShare.forget(this);
            startReturn(host, State.CANCELLED);
            return;
        }
        if (aborting && uses.isEmpty()) {
            if (abortState == State.CANCELLED) {
                message = Localized.key("scc_processing.msg.cancelled");
            } else {
                message = abortMessage == null || abortMessage.isEmpty()
                    ? Localized.key("scc_processing.msg.machine_step_failed", "FAILED")
                    : abortMessage;
            }
            clearAllReports(host);
            OrderShare.forget(this);
            startReturn(host, abortState);
            return;
        }
        if (aborting || cancelRequested) {
            cancelAllEngines();
            reportProgress(host, slots, now);
            return;
        }
        runTableSteps(host);
        runOutsideSteps(host, now);
        scheduleMachines(host, slots, slotsById, now);
        if (!ledger.isEmpty() || !stock.isEmpty() && !toolKeys().isEmpty()) {
            shareIdleTools(host, slots, now);
        }
        if (aborting) {
            if (uses.isEmpty()) {
                message = abortMessage == null ? "" : abortMessage;
                clearAllReports(host);
                OrderShare.forget(this);
                startReturn(host, abortState);
                return;
            }
            cancelAllEngines();
            reportProgress(host, slots, now);
            return;
        }
        deliverTarget(host);
        updateDelivered();
        if (allStepsComplete()) {
            message = "";
            lastTarget = amount;
            lastDelivered = deliveredTargets();
            clearAllReports(host);
            OrderShare.forget(this);
            startReturn(host, State.DONE);
            return;
        }
        if (etaTicks < 0L || etaAt < 0L || tickSeq - etaAt >= 4L) {
            updateEta(slots);
            etaAt = tickSeq;
        }
        if (aborting || cancelRequested || uses.isEmpty() || (tickSeq & 1L) == 1L) {
            reportProgress(host, slots, now);
        }
    }

    private void cancelAllEngines() {
        outside.cancelAll();
        for (MachineUse use : uses) {
            try {
                if (use.engine.isActive()) {
                    use.engine.cancel();
                }
            } catch (Throwable ignored) {
                SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
                // foreign engine must never break the tick
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Active machine uses
    // ---------------------------------------------------------------------------------------------

    private void tickUse(ProcessingOrderHost host, MachineUse use, List<ProcessingOrderHost.MachineSlot> slots,
        Map<String, ProcessingOrderHost.MachineSlot> slotsById, boolean slotsStable, long now) {
        ProcessingEngine engine = use.engine;
        if (engine == null) {
            removeUse(host, use);
            return;
        }
        if (use.stepHasFluids) {
            try {
                engine.setFluidStore(fluidsFor(host));
            } catch (Throwable ignored) {
                SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
                // foreign fluid store
            }
        }
        ProcessingOrderHost.MachineSlot matched = null;
        List<ProcessingEngine.Offer> allOffers = null;
        if (use.machineId != null && !use.machineId.isEmpty()) {
            if (slotsStable && use.boundSlot != null && use.boundSlot.target != null) {
                matched = use.boundSlot;
            } else {
                matched = slotsById.get(use.machineId);
                if (matched != null && use.isElsewhere(matched)) {
                    matched = null; // the calculator was turned to another machine
                }
                use.boundSlot = matched;
            }
            if (matched != null && matched.target != null) {
                if (use.boundSlot == null || use.runTicks <= 0 || use.runTicks == 20 && use.offer == null) {
                    if (use.stepIndex >= 0 && use.stepIndex < steps.size()) {
                        TaughtRecipe reloadedRecipe = steps.get(use.stepIndex).recipe;
                        if (reloadedRecipe != null) {
                            use.runTicks = estimatedTicks(matched.target, reloadedRecipe);
                        }
                    }
                }
                ProcessingEngine.Offer offer = use.offer;
                if (offer == null || offer.target != matched.target
                    || offer.settings != matched.settings
                    || offer.redstonePowered != matched.redstonePowered) {
                    offer = new ProcessingEngine.Offer(matched.target, matched.settings, matched.redstonePowered)
                        .at(matched);
                    use.offer = offer;
                }
            } else {
                matched = null;
                use.offer = null;
                tickWithoutCalculator(host, use);
            }
        } else {
            allOffers = new ArrayList<ProcessingEngine.Offer>();
            for (ProcessingOrderHost.MachineSlot slot : slots) {
                if (slot == null || slot.target == null) {
                    continue;
                }
                allOffers.add(new ProcessingEngine.Offer(slot.target, slot.settings, slot.redstonePowered).at(slot));
                if (matched == null) {
                    matched = slot;
                }
            }
        }
        use.offered = matched != null;
        if (matched != null && use.machineId != null && !use.machineId.isEmpty()) {
            if (use.seenSlot != matched || use.machineIdentity == null) {
                use.seenSlot = matched;
                use.remember(matched);
                use.machineIdentity = safeIdentity(matched.target, use.machineId);
            }
            if (use.stepIndex >= 0 && use.stepIndex < steps.size() && (use.maxProgress <= 0 || (tickSeq & 3L) == 0L)) {
                TaughtRecipe useRecipe = steps.get(use.stepIndex).recipe;
                if (useRecipe != null) {
                    try {
                        use.progress = matched.target.progress();
                        use.maxProgress = matched.target.maxProgress();
                    } catch (Throwable ignored) {
                        SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
                        use.progress = -1;
                        use.maxProgress = -1;
                    }
                }
            }
        }
        try {
            if (allOffers != null) {
                engine.tickOffers(allOffers);
            } else {
                engine.tickOffer(use.offer);
            }
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            // foreign machine failures must never stop the server tick
        }
        long done = engine.runsDone();
        if (done > use.observedRuns && use.stepIndex >= 0 && use.stepIndex < steps.size()) {
            long add = done - use.observedRuns;
            long have = stepRunsDone[use.stepIndex];
            long max = steps.get(use.stepIndex).times;
            long updated = Math.min(max, have + add);
            stepRunsDone[use.stepIndex] = updated;
            use.observedRuns = done;
            if (updated >= max) {
                recordStory(false);
            }
        }
        if (engine.isActive()) {
            use.toolsReady = true;
            if (!engine.waitingTools()
                .isEmpty() && !aborting && !cancelRequested) {
                // They may well be parked in another machine of this very order.
                for (ItemKey key : engine.waitingTools()) {
                    use.toolsReady &= obtainTool(host, key, null, slots, now);
                }
            }
            return;
        }
        handleInactiveUse(host, use, now);
    }

    /**
     * The calculator does not offer the machine any more. When that is only an unloaded chunk, the use waits. When the
     * calculator was broken, turned or cut off while the machine still stands, the use ends through the machine itself,
     * and the runs that are left go to other machines or wait for the calculator.
     */
    private void tickWithoutCalculator(ProcessingOrderHost host, MachineUse use) {
        ProcessingOrderHost.MachineLook look = lookFor(
            host,
            use.machineId,
            use.calcX,
            use.calcY,
            use.calcZ,
            use.machineX,
            use.machineY,
            use.machineZ);
        if (look.place == ProcessingOrderHost.MachineLook.Place.GONE) {
            SccStory.record(
                effectiveNetworkKey(),
                SccStory.Kind.MACHINE_LOST,
                use.machineId,
                use.calcX,
                use.calcY,
                use.calcZ);
            use.engine.machineLost();
        } else if (look.place == ProcessingOrderHost.MachineLook.Place.STANDING) {
            use.engine.windDown();
            use.offer = new ProcessingEngine.Offer(look.target, null, false)
                .at(use.machineX, use.machineY, use.machineZ);
        }
    }

    private void handleInactiveUse(ProcessingOrderHost host, MachineUse use, long now) {
        ProcessingEngine engine = use.engine;
        ledger.capture(engine, use.calcX, use.calcY, use.calcZ, use.machineX, use.machineY, use.machineZ);
        ProcessingEngine.Status status = engine.status();
        boolean success = engine.isSucceeded();
        boolean cancelled = status == ProcessingEngine.Status.CANCELLED;
        String engineMessage = engine.message();
        removeUse(host, use);
        if (cancelRequested || aborting || success || cancelled) {
            return;
        }
        switch (status) {
            case FAILED_MACHINE_GONE:
                String goneText = engineMessage == null || engineMessage.trim()
                    .isEmpty() ? Localized.key("scc_processing.msg.machine_gone", machineTypeOf(use.stepIndex))
                        : engineMessage;
                requestAbort(State.FAILED, goneText, "FAILED_MACHINE_GONE");
                return;
            case FAILED_IMPOSSIBLE:
            case FAILED_NO_TOOL:
            case FAILED_MISSING_FLUID:
                // everything is back; the runs that are left are tried again later or in another machine
                if (!use.machineId.isEmpty()) {
                    skipUntil.put(use.machineId, Long.valueOf(now + SKIP_TICKS));
                }
                return;
            default:
                String text = engineMessage == null || engineMessage.trim()
                    .isEmpty() ? Localized.key("scc_processing.msg.machine_step_failed", status.name()) : engineMessage;
                requestAbort(State.FAILED, text, status.name());
                return;
        }
    }

    private String machineTypeOf(int stepIndex) {
        if (stepIndex < 0 || stepIndex >= steps.size()) {
            return "";
        }
        Step step = steps.get(stepIndex);
        return step.machineType == null ? "" : step.machineType;
    }

    private void requestAbort(State finalState, String text, String status) {
        if (aborting && abortState == State.CANCELLED) {
            return;
        }
        if (!aborting) {
            aborting = true;
            abortState = finalState;
            abortMessage = text == null ? "" : text;
            abortStatus = status == null ? "" : status;
            recordStory(true);
        }
        cancelAllEngines();
    }

    private void removeUse(ProcessingOrderHost host, MachineUse use) {
        uses.remove(use);
        if (use.hasCalculator()) {
            clearReport(host, use.calcX, use.calcY, use.calcZ, use);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Table steps
    // ---------------------------------------------------------------------------------------------

    /** Lets the ME networks build their steps and takes what they finished. */
    private void runOutsideSteps(final ProcessingOrderHost host, long now) {
        OutsideCrafter crafter = null;
        for (int i = 0; i < steps.size(); i++) {
            Step step = steps.get(i);
            if (!OutsideSteps.isOutside(step.machineType)) {
                continue;
            }
            if (stepRunsDone[i] >= step.times) {
                outside.finished(i);
                continue;
            }
            if (crafter == null) {
                crafter = host.outside();
            }
            long arrived = outside
                .tick(i, step.output, step.times - stepRunsDone[i], crafter, new OutsideSteps.Collector() {

                    @Override
                    public long collect(ItemKey key, long amount) {
                        ItemStore storage = host.storage();
                        long got = storage == null ? 0L : extractFrom(storage, key, amount);
                        if (got > 0L) {
                            stock.add(key, got);
                        }
                        return got;
                    }
                }, now);
            if (arrived > 0L) {
                stepRunsDone[i] += arrived;
                recordStory(false);
            }
        }
    }

    /** Crafts the Calculation Crafters have done towards a step that can only be finished as a whole. */
    private final Map<Integer, Long> tableWork = new HashMap<Integer, Long>();
    /** Crafts the Calculation Crafters have done and no step has used yet. */
    private long tableBudget;
    private boolean noCrafter;
    /** A Calculation Crafter is at work for this order, which has to ask it in every tick. */
    private boolean tableWorks;

    /** Ingredients for a crafting-table step are there, but nothing on the network can craft. */
    public boolean waitsForCrafter() {
        return noCrafter;
    }

    /** Crafts of all crafting-table steps whose ingredients are there. */
    private long readyTableCrafts() {
        long ready = 0L;
        for (int i = 0; i < steps.size(); i++) {
            Step step = steps.get(i);
            if (step.machine || stepRunsDone[i] >= step.times) {
                continue;
            }
            long runs = readyRuns(step, i);
            if (runs > 0L && step.tableAtomic()) {
                Long done = tableWork.get(Integer.valueOf(i));
                runs -= done == null ? 0L : done.longValue();
            }
            ready += Math.min(Math.max(0L, runs), Integer.MAX_VALUE);
        }
        return ready;
    }

    private long readyRuns(Step step, int index) {
        if (step.tableAtomic()) {
            if (stepRunsDone[index] > 0L) {
                return 0L;
            }
            for (Map.Entry<ItemKey, Long> entry : step.tableInputs.entrySet()) {
                if (entry.getValue() != null && availableForTable(entry.getKey()) < entry.getValue()
                    .longValue()) {
                    return 0L;
                }
            }
            return step.times;
        }
        long runs = step.times - stepRunsDone[index];
        for (Map.Entry<ItemKey, Long> entry : step.tablePerRunInputs()
            .entrySet()) {
            long per = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (per > 0L) {
                runs = Math.min(runs, availableForTable(entry.getKey()) / per);
            }
        }
        return runs;
    }

    private void runTableSteps(ProcessingOrderHost host) {
        long ready = readyTableCrafts();
        long made = host.tableCrafts(id, ready);
        noCrafter = made < 0L && ready > 0L;
        tableWorks = made >= 0L && ready > 0L;
        tableBudget = Math.max(0L, made);
        if (tableBudget <= 0L) {
            return;
        }
        boolean changed = true;
        int passes = 0;
        while (changed && passes++ <= steps.size() + 2) {
            changed = false;
            for (int i = 0; i < steps.size(); i++) {
                if (aborting || cancelRequested) {
                    return;
                }
                Step step = steps.get(i);
                if (step.machine || stepRunsDone[i] >= step.times) {
                    continue;
                }
                if (runTableStep(step, i)) {
                    changed = true;
                }
            }
        }
    }

    private boolean runTableStep(Step step, int index) {
        long remaining = step.times - stepRunsDone[index];
        if (remaining <= 0L) {
            return false;
        }
        if (!step.tableAtomic()) {
            Map<ItemKey, Long> inputs = step.tablePerRunInputs();
            Map<ItemKey, Long> outputs = step.tablePerRunOutputs();
            long runs = remaining;
            for (Map.Entry<ItemKey, Long> entry : inputs.entrySet()) {
                long per = entry.getValue() == null ? 0L
                    : entry.getValue()
                        .longValue();
                if (per <= 0L) {
                    continue;
                }
                long available = availableForTable(entry.getKey());
                runs = Math.min(runs, available / per);
            }
            runs = Math.min(runs, tableBudget);
            if (runs <= 0L) {
                return false;
            }
            Map<ItemKey, Long> afterTools = null;
            if (!step.toolUses.isEmpty()) {
                runs = maxRunsWithTools(step, runs);
                if (runs <= 0L) {
                    return false;
                }
                afterTools = toolsAfter(step, runs);
                if (afterTools == null) {
                    return false;
                }
            }
            if (afterTools != null) {
                replaceStock(afterTools);
            }
            tableBudget -= runs;
            for (Map.Entry<ItemKey, Long> entry : inputs.entrySet()) {
                long per = entry.getValue() == null ? 0L
                    : entry.getValue()
                        .longValue();
                if (per > 0L) {
                    stock.take(entry.getKey(), saturatedMultiply(per, runs));
                }
            }
            for (Map.Entry<ItemKey, Long> entry : outputs.entrySet()) {
                long per = entry.getValue() == null ? 0L
                    : entry.getValue()
                        .longValue();
                if (per > 0L) {
                    stock.add(entry.getKey(), saturatedMultiply(per, runs));
                }
            }
            stepRunsDone[index] += runs;
            recordStory(false);
            return true;
        }
        if (stepRunsDone[index] > 0L) {
            return false;
        }
        Map<ItemKey, Long> afterTools = null;
        if (!step.toolUses.isEmpty()) {
            afterTools = toolsAfter(step, step.times);
            if (afterTools == null) {
                return false;
            }
        }
        for (Map.Entry<ItemKey, Long> entry : step.tableInputs.entrySet()) {
            long need = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (availableForTable(entry.getKey()) < need) {
                return false;
            }
        }
        Integer place = Integer.valueOf(index);
        long before = tableWork.containsKey(place) ? tableWork.get(place)
            .longValue() : 0L;
        long work = Math.min(tableBudget, step.times - before);
        tableBudget -= work;
        if (before + work < step.times) {
            tableWork.put(place, Long.valueOf(before + work));
            return false;
        }
        tableWork.remove(place);
        if (afterTools != null) {
            replaceStock(afterTools);
        }
        for (Map.Entry<ItemKey, Long> entry : step.tableInputs.entrySet()) {
            long need = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (need > 0L) {
                stock.take(entry.getKey(), need);
            }
        }
        for (Map.Entry<ItemKey, Long> entry : step.tableOutputs.entrySet()) {
            long add = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (add > 0L) {
                stock.add(entry.getKey(), add);
            }
        }
        stepRunsDone[index] = step.times;
        recordStory(false);
        return true;
    }

    /** Largest number of runs up to {@code materialRuns} that the tools currently in stock can pay for. */
    private long maxRunsWithTools(Step step, long materialRuns) {
        boolean unlimited = true;
        for (ToolKind kind : step.toolUses.keySet()) {
            if (kind != null && kind.getMode() != ToolKind.WearMode.REUSABLE) {
                unlimited = false;
                break;
            }
        }
        if (unlimited) {
            return toolsAfter(step, materialRuns) == null ? 0L : materialRuns;
        }
        long low = 0L;
        long high = materialRuns;
        while (low < high) {
            long middle = low + (high - low + 1L) / 2L;
            if (toolsAfter(step, middle) != null) {
                low = middle;
            } else {
                high = middle - 1L;
            }
        }
        return low;
    }

    private static Map<ToolKind, Long> toolUsesForRuns(Step step, long runs) {
        if (step == null || step.toolUses.isEmpty() || runs <= 0L) {
            return Collections.emptyMap();
        }
        Map<ToolKind, Long> result = new LinkedHashMap<ToolKind, Long>();
        for (Map.Entry<ToolKind, Long> entry : step.toolUses.entrySet()) {
            ToolKind kind = entry.getKey();
            long total = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (kind == null || total <= 0L) {
                continue;
            }
            long uses;
            if (runs >= step.times) {
                uses = total;
            } else {
                long whole = total / step.times;
                long rest = total % step.times;
                long perRun = whole + (rest > 0L ? 1L : 0L);
                uses = Math.min(total, saturatedMultiply(perRun, runs));
            }
            if (uses > 0L) {
                result.put(kind, Long.valueOf(uses));
            }
        }
        return result;
    }

    private Map<ItemKey, Long> toolsAfter(Step step, long runs) {
        Map<ToolKind, Long> uses = toolUsesForRuns(step, runs);
        if (uses.isEmpty()) {
            return new LinkedHashMap<ItemKey, Long>(stock.list());
        }
        Map<ItemKey, Long> pool = new LinkedHashMap<ItemKey, Long>(stock.list());
        Map<ItemKey, Long> budgets = new LinkedHashMap<ItemKey, Long>();
        if (!consumeToolUses(pool, budgets, uses)) {
            return null;
        }
        return pool;
    }

    private void replaceStock(Map<ItemKey, Long> pool) {
        stock.clear();
        if (pool == null) {
            return;
        }
        for (Map.Entry<ItemKey, Long> entry : pool.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L) {
                stock.add(
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
        }
    }

    private boolean consumeToolUses(Map<ItemKey, Long> pool, Map<ItemKey, Long> budgets, Map<ToolKind, Long> uses) {
        for (Map.Entry<ToolKind, Long> entry : uses.entrySet()) {
            ToolKind kind = entry.getKey();
            long left = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (kind == null || left <= 0L) {
                continue;
            }
            if (kind.getMode() == ToolKind.WearMode.REUSABLE) {
                if (!hasUsableTool(pool, budgets, kind)) {
                    return false;
                }
                continue;
            }
            while (left > 0L) {
                ItemKey chosen = pickUsableTool(pool, budgets, kind);
                if (chosen == null) {
                    return false;
                }
                long count = pool.get(chosen) == null ? 0L
                    : pool.get(chosen)
                        .longValue();
                if (count <= 1L) {
                    pool.remove(chosen);
                } else {
                    pool.put(chosen, Long.valueOf(count - 1L));
                }
                long budget = toolBudget(pool, budgets, chosen);
                budgets.put(chosen, Long.valueOf(Math.max(0L, budget - 1L)));
                ItemStack current = chosen.toStack(1);
                current.stackSize = 1;
                while (left > 0L) {
                    ItemStack next;
                    try {
                        next = kind.afterUse(current);
                    } catch (RuntimeException e) {
                        return false;
                    }
                    left--;
                    if (next == null) {
                        current = null;
                        break;
                    }
                    current = next;
                    current.stackSize = 1;
                }
                if (current != null) {
                    ItemKey nextKey = ItemKey.of(current);
                    if (nextKey != null) {
                        long nextCount = pool.get(nextKey) == null ? 0L
                            : pool.get(nextKey)
                                .longValue();
                        pool.put(nextKey, Long.valueOf(nextCount + 1L));
                        Long known = budgets.get(nextKey);
                        long base = known != null ? known.longValue() : availableForTable(nextKey);
                        budgets.put(nextKey, Long.valueOf(base + 1L));
                    }
                }
            }
        }
        return true;
    }

    private boolean hasUsableTool(Map<ItemKey, Long> pool, Map<ItemKey, Long> budgets, ToolKind kind) {
        return pickUsableTool(pool, budgets, kind) != null;
    }

    private ItemKey pickUsableTool(Map<ItemKey, Long> pool, Map<ItemKey, Long> budgets, ToolKind kind) {
        for (ItemKey key : new ArrayList<ItemKey>(pool.keySet())) {
            if (key == null || toolBudget(pool, budgets, key) <= 0L) {
                continue;
            }
            try {
                if (kind.matches(key.toStack(1))) {
                    return key;
                }
            } catch (RuntimeException ignored) {
                // an item that cannot answer asks to be skipped
            }
        }
        return null;
    }

    private long toolBudget(Map<ItemKey, Long> pool, Map<ItemKey, Long> budgets, ItemKey key) {
        Long known = budgets.get(key);
        if (known != null) {
            return known.longValue();
        }
        long inPool = pool.get(key) == null ? 0L
            : pool.get(key)
                .longValue();
        long budget = Math.min(inPool, availableForTable(key));
        budgets.put(key, Long.valueOf(budget));
        return budget;
    }

    private static long saturatedMultiply(long first, long second) {
        if (first <= 0L || second <= 0L) {
            return 0L;
        }
        if (first > Long.MAX_VALUE / second) {
            return Long.MAX_VALUE;
        }
        return first * second;
    }

    // ---------------------------------------------------------------------------------------------
    // Machine scheduling
    // ---------------------------------------------------------------------------------------------

    private static final long CANDIDATE_REFRESH_TICKS = 10L;
    private static final long MAX_CHUNK_RUNS = 16L;

    private int stepLimit(ProcessingOrderHost host) {
        int configured = ControllerConfig.DEFAULT_PARALLEL_STEPS;
        try {
            configured = ControllerConfig.get()
                .parallelSteps();
        } catch (Throwable ignored) {
            SccLog.warning(
                SccLog.Part.PROCESSING,
                "Could not read controller parallel steps; using the default",
                ignored);
        }
        int accelerators = 0;
        try {
            accelerators = host.accelerators();
        } catch (Throwable ignored) {
            SccLog.warning(
                SccLog.Part.PROCESSING,
                "Could not read network accelerators for a processing order; using none",
                ignored);
        }
        return JobAccelerators.parallelSteps(configured, accelerators);
    }

    private void scheduleMachines(ProcessingOrderHost host, List<ProcessingOrderHost.MachineSlot> slots,
        Map<String, ProcessingOrderHost.MachineSlot> slotsById, long now) {
        int stepLimit = stepLimit(host);
        Set<Integer> activeSteps = new HashSet<Integer>();
        for (MachineUse use : uses) {
            if (use != null && use.stepIndex >= 0) {
                activeSteps.add(Integer.valueOf(use.stepIndex));
            }
        }
        List<SlotInfo> allSlots = null;
        Map<String, List<SlotInfo>> byType = null;
        Map<String, Integer> quotaCache = new HashMap<String, Integer>();
        Set<Object> usedIdentities = null;
        boolean progress = true;
        int guard = 0;
        while (progress && guard++ < 8192) {
            progress = false;
            for (int i = 0; i < steps.size(); i++) {
                if (aborting || cancelRequested) {
                    return;
                }
                Step step = steps.get(i);
                if (!step.machine || stepRunsDone[i] >= step.times) {
                    continue;
                }
                if (!activeSteps.contains(Integer.valueOf(i)) && activeSteps.size() >= stepLimit) {
                    continue;
                }
                StepCandidates earlyCandidates = candidateCache.get(Integer.valueOf(i));
                if (earlyCandidates != null && !earlyCandidates.free.isEmpty()
                    && !earlyCandidates.identities.isEmpty()
                    && earlyCandidates.slotCount == slotsById.size()) {
                    int heldEarly = heldForShareKey(step);
                    if (heldEarly > 0) {
                        int quotaEarly = OrderShare
                            .quota(shareKeyFor(host, step), this, playerName, earlyCandidates.identities.size(), now);
                        if (earlyCandidates.tierCapacity < quotaEarly) {
                            quotaEarly = earlyCandidates.tierCapacity;
                        }
                        if (heldEarly >= quotaEarly) {
                            continue;
                        }
                    }
                }
                String key = shareKeyFor(host, step);
                long remaining = step.times - stepRunsDone[i] - inFlightRuns(i);
                if (remaining <= 0L) {
                    continue;
                }
                if (step.selfConsuming() && stock.count(step.recipe.output()) < step.seedPerRun()) {
                    ensureFromNetwork(host.storage(), step.recipe.output(), step.seedPerRun(), now);
                }
                long stockRuns = maxRunsByStock(i);
                if (stockRuns <= 0L) {
                    continue;
                }
                long fluidRuns = step.recipe.fluidIngredients()
                    .isEmpty() ? Long.MAX_VALUE : maxRunsByFluid(step, fluidsFor(host));
                if (fluidRuns <= 0L) {
                    continue;
                }
                StepCandidates candidates = candidateCache.get(Integer.valueOf(i));
                boolean missing = candidates == null;
                if (missing) {
                    if (allSlots == null) {
                        allSlots = indexSlots(slots);
                        byType = groupByType(allSlots);
                    }
                    candidates = findCandidates(step, allSlots, byType, slotsById.size(), now);
                    candidateCache.put(Integer.valueOf(i), candidates);
                }
                int kindCount = candidates.identities.size();
                if (kindCount <= 0) {
                    if (slotsById.size() != candidates.slotCount
                        || now - candidates.builtAt >= CANDIDATE_REFRESH_TICKS) {
                        if (allSlots == null) {
                            allSlots = indexSlots(slots);
                            byType = groupByType(allSlots);
                        }
                        candidates = findCandidates(step, allSlots, byType, slotsById.size(), now);
                        candidateCache.put(Integer.valueOf(i), candidates);
                        kindCount = candidates.identities.size();
                    }
                    if (kindCount <= 0) {
                        continue;
                    }
                }
                if (step.machineType != null) {
                    // only an order that has a machine for its work takes a share of that kind
                    nextReadyKinds.add(step.machineType);
                }
                int held = heldForShareKey(step);
                OrderShare.ready(key, this, playerName, now);
                Integer cachedQuota = quotaCache.get(key);
                int quota;
                if (cachedQuota == null) {
                    quota = OrderShare.quota(key, this, playerName, kindCount, now);
                    if (candidates.tierCapacity < quota) {
                        quota = candidates.tierCapacity;
                    }
                    quotaCache.put(key, Integer.valueOf(quota));
                } else {
                    quota = cachedQuota.intValue();
                }
                // No machine is left for this order, but it may still wait inside one that does the same work.
                boolean onlyBehind = held == 0 && quota == 0 && candidates.tierCapacity > 0;
                if (held >= quota && !onlyBehind) {
                    continue;
                }
                if (candidates.free.isEmpty() || slotsById.isEmpty()) {
                    continue;
                }
                if (slotsById.size() != candidates.slotCount || now - candidates.builtAt >= CANDIDATE_REFRESH_TICKS) {
                    if (allSlots == null) {
                        allSlots = indexSlots(slots);
                        byType = groupByType(allSlots);
                    }
                    candidates = findCandidates(step, allSlots, byType, slotsById.size(), now);
                    candidateCache.put(Integer.valueOf(i), candidates);
                    kindCount = candidates.identities.size();
                    if (kindCount <= 0) {
                        continue;
                    }
                    quota = OrderShare.quota(key, this, playerName, kindCount, now);
                    if (candidates.tierCapacity < quota) {
                        quota = candidates.tierCapacity;
                    }
                    quotaCache.put(key, Integer.valueOf(quota));
                    onlyBehind = held == 0 && quota == 0 && candidates.tierCapacity > 0;
                    if (held >= quota && !onlyBehind) {
                        continue;
                    }
                }
                int total = candidates.free.size();
                if (total <= 0) {
                    continue;
                }
                int start = candidates.uniformTicks() ? candidates.cursor % total : 0;
                ProcessingOrderHost.MachineSlot behindSlot = null;
                List<ProcessingOrderHost.MachineSlot> joinable = Collections.emptyList();
                boolean started = false;
                for (int stepCursor = 0; stepCursor < total; stepCursor++) {
                    if (aborting || cancelRequested) {
                        return;
                    }
                    int index = (start + stepCursor) % total;
                    Candidate candidate = candidates.free.get(index);
                    SlotInfo cached = candidate.info;
                    ProcessingOrderHost.MachineSlot liveSlot = slotsById.get(cached.id);
                    if (liveSlot == null || liveSlot.target == null) {
                        continue;
                    }
                    if (usedIdentities == null) {
                        usedIdentities = new HashSet<Object>();
                        for (MachineUse use : uses) {
                            if (use.machineIdentity != null) {
                                usedIdentities.add(use.machineIdentity);
                            }
                            if (use.machineId != null && !use.machineId.isEmpty()) {
                                usedIdentities.add(use.machineId);
                            }
                        }
                    }
                    if (usedIdentities.contains(cached.id) || usedIdentities.contains(cached.identity)) {
                        continue;
                    }
                    Long until = skipUntil.get(cached.key);
                    if (until != null && until.longValue() > now) {
                        continue;
                    }
                    MachineTarget liveTarget = liveSlot.target;
                    boolean usable = !onlyBehind && isUsable(liveTarget, step.recipe);
                    if (!usable && !onlyBehind) {
                        // maybe only because a mould of an earlier step of this order is still in there
                        OrderLedger.Parked own = ledger.find(liveSlot);
                        MachineTarget idle = own == null ? null : idleMachineOf(host, own, slots);
                        if (idle != null) {
                            ledger.recover(own, idle, stock);
                            usable = isUsable(liveTarget, step.recipe);
                        }
                    }
                    if (!usable) {
                        if (behindSlot == null && unlocked(liveSlot)
                            && ProcessingEngine.mayStartBehind(liveTarget, step.recipe)) {
                            behindSlot = liveSlot;
                        }
                        continue;
                    }
                    if (!ensureTools(host, liveTarget, step, slots, now)) {
                        skipUntil.put(cached.key, Long.valueOf(now + SKIP_TICKS));
                        continue;
                    }
                    long chunk = Math.min(remaining, Math.min(stockRuns, fluidRuns));
                    boolean unlocked = unlocked(liveSlot);
                    if (candidates.uniformTicks() && candidates.tickMin > 1) {
                        // Divided by the machines that are there: the tier allows far more jobs than there are
                        // furnaces.
                        int idle = 0;
                        for (Candidate each : candidates.free) {
                            if (!usedIdentities.contains(each.info.id)
                                && !usedIdentities.contains(each.info.identity)) {
                                idle++;
                            }
                        }
                        long across = Math.max(1L, Math.min((long) quota - held, idle));
                        if (across == 1L && unlocked && remaining > 1L) {
                            // The last one that is free: the others work on the same and can take their part too.
                            joinable = joinable(candidates, slotsById, usedIdentities, cached, step);
                            across += joinable.size();
                        }
                        long most = unlocked && total == 1 ? ProcessingEngine.UNLOCKED_RUNS : MAX_CHUNK_RUNS;
                        long share = Math.min(most, (remaining + across - 1L) / across);
                        chunk = Math.min(chunk, Math.max(1L, share));
                    } else {
                        int batch = 1;
                        if (liveSlot.settings != null) {
                            batch = Math.max(1, liveSlot.settings.batchMultiplier());
                        }
                        if (unlocked) {
                            // Several machines share the work, so that a slow one does not hoard it.
                            batch = Math.max(batch, total == 1 ? ProcessingEngine.UNLOCKED_RUNS : 8);
                        }
                        chunk = Math.min(chunk, (long) batch);
                    }
                    if (chunk <= 0L) {
                        break;
                    }
                    if (shouldWaitForFastActive(i, step, candidate.ticks, remaining)) {
                        if (candidates.uniformTicks()) {
                            candidates.cursor = index;
                        }
                        break;
                    }
                    SlotInfo info = new SlotInfo(liveSlot);
                    if (startMachineUse(host, info, i, chunk, false, slots, slotsById, now)) {
                        started = true;
                        startBehindAll(host, i, joinable, usedIdentities, slots, slotsById, now);
                        if (candidates.uniformTicks()) {
                            candidates.cursor = (index + 1) % total;
                        }
                        if (usedIdentities != null) {
                            usedIdentities.add(info.identity);
                            usedIdentities.add(info.id);
                        }
                        activeSteps.add(Integer.valueOf(i));
                        progress = true;
                        break;
                    }
                }
                if (!started && behindSlot != null) {
                    // Every machine works, these on the same: our ingredients wait in them already, in equal parts.
                    if (startBehindAll(
                        host,
                        i,
                        joinable(candidates, slotsById, usedIdentities, null, step),
                        usedIdentities,
                        slots,
                        slotsById,
                        now)) {
                        activeSteps.add(Integer.valueOf(i));
                        progress = true;
                    }
                }
            }
        }
    }

    /** Machines of others that work on the same recipe and take our ingredients behind theirs. */
    private List<ProcessingOrderHost.MachineSlot> joinable(StepCandidates candidates,
        Map<String, ProcessingOrderHost.MachineSlot> slotsById, Set<Object> usedIdentities, SlotInfo except,
        Step step) {
        List<ProcessingOrderHost.MachineSlot> found = new ArrayList<ProcessingOrderHost.MachineSlot>();
        Set<Object> seen = new HashSet<Object>();
        for (Candidate each : candidates.free) {
            SlotInfo info = each.info;
            ProcessingOrderHost.MachineSlot live = slotsById.get(info.id);
            if (live == null || live.target == null
                || info == except
                || usedIdentities.contains(info.id)
                || usedIdentities.contains(info.identity)
                || !unlocked(live)
                || !ProcessingEngine.mayStartBehind(live.target, step.recipe)
                || !seen.add(info.identity == null ? info.id : info.identity)) {
                continue;
            }
            found.add(live);
        }
        return found;
    }

    private boolean startBehindAll(ProcessingOrderHost host, int stepIndex,
        List<ProcessingOrderHost.MachineSlot> behind, Set<Object> usedIdentities,
        List<ProcessingOrderHost.MachineSlot> slots, Map<String, ProcessingOrderHost.MachineSlot> slotsById, long now) {
        Step step = steps.get(stepIndex);
        boolean started = false;
        for (int i = 0; i < behind.size(); i++) {
            long remaining = step.times - stepRunsDone[stepIndex] - inFlightRuns(stepIndex);
            long fluidRuns = step.recipe.fluidIngredients()
                .isEmpty() ? Long.MAX_VALUE : maxRunsByFluid(step, fluidsFor(host));
            long possible = Math.min(remaining, Math.min(maxRunsByStock(stepIndex), fluidRuns));
            int left = behind.size() - i;
            long runs = Math.min(possible, Math.min(ProcessingEngine.UNLOCKED_RUNS, (remaining + left - 1L) / left));
            if (runs <= 0L) {
                break;
            }
            SlotInfo info = new SlotInfo(behind.get(i));
            if (startMachineUse(host, info, stepIndex, runs, true, slots, slotsById, now)) {
                usedIdentities.add(info.identity);
                usedIdentities.add(info.id);
                started = true;
            }
        }
        return started;
    }

    private Map<String, List<SlotInfo>> groupByType(List<SlotInfo> allSlots) {
        Map<String, List<SlotInfo>> byType = new HashMap<String, List<SlotInfo>>();
        for (SlotInfo info : allSlots) {
            for (String type : StructuredTarget.typesOf(info.target)) {
                List<SlotInfo> list = byType.get(type);
                if (list == null) {
                    list = new ArrayList<SlotInfo>();
                    byType.put(type, list);
                }
                list.add(info);
            }
        }
        return byType;
    }

    private boolean shouldWaitForFastActive(int stepIndex, Step step, int slowTicks, long remaining) {
        if (remaining > 2L) {
            return false;
        }
        for (MachineUse use : uses) {
            if (use.stepIndex != stepIndex || use.engine == null || !use.engine.isActive()) {
                continue;
            }
            ProcessingEngine.Status status = use.engine.status();
            if (status == ProcessingEngine.Status.WAITING_MACHINE || status == ProcessingEngine.Status.WAITING_BUSY
                || status == ProcessingEngine.Status.WAITING_STALLED
                || status == ProcessingEngine.Status.WAITING_POWER
                || status == ProcessingEngine.Status.WAITING_VOLTAGE
                || status == ProcessingEngine.Status.WAITING_OUTPUT_FULL
                || status == ProcessingEngine.Status.WAITING_MAINTENANCE
                || status == ProcessingEngine.Status.WAITING_FOREIGN
                || status == ProcessingEngine.Status.WAITING_REDSTONE) {
                continue;
            }
            int fast = use.runTicks > 0 ? use.runTicks : 20;
            if (fast >= slowTicks) {
                continue;
            }
            long wait = estimatedTicks(use, step) + remaining * (long) fast;
            if (wait < slowTicks) {
                return true;
            }
        }
        return false;
    }

    private static boolean unlocked(ProcessingOrderHost.MachineSlot slot) {
        ProcessingSettings.LockMode lock = slot.settings == null ? ProcessingSettings.LockMode.RESULT
            : slot.settings.lockMode();
        return lock == ProcessingSettings.LockMode.OFF
            || lock == ProcessingSettings.LockMode.REDSTONE && !slot.redstonePowered;
    }

    private boolean startMachineUse(ProcessingOrderHost host, SlotInfo info, int stepIndex, long runs, boolean behind,
        List<ProcessingOrderHost.MachineSlot> slots, Map<String, ProcessingOrderHost.MachineSlot> slotsById, long now) {
        Step step = steps.get(stepIndex);
        ProcessingEngine engine = new ProcessingEngine(stock);
        try {
            engine.setFluidStore(host.fluids());
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            // foreign fluid store
        }
        Object owner = engine.ownerKey();
        if (!behind && !safeClaim(info.target, owner)) {
            return false;
        }
        long gain = step.recipe.fluidOnly() ? step.recipe.mainFluidAmount()
            : step.selfConsuming() ? step.recipe.netGainPerRun() : step.recipe.outputCount();
        long amount = gain <= 0L ? 0L : saturatedMultiply(runs, gain);
        if (behind) {
            if (!engine.startBehind(info.target, step.recipe, amount)) {
                return false;
            }
        } else {
            if (!engine.start(step.recipe, amount)) {
                safeRelease(info.target, owner);
                return false;
            }
            ledger.adopt(info.slot, engine);
        }
        MachineUse use = new MachineUse(stepIndex, engine, 0L, info.id);
        use.machineIdentity = info.identity;
        use.machineName = info.type == null ? "" : info.type;
        use.boundSlot = info.slot;
        use.remember(info.slot);
        use.runTicks = estimatedTicks(info.target, step.recipe);
        use.stepHasFluids = step.recipe != null && (!step.recipe.fluidIngredients()
            .isEmpty()
            || !step.recipe.fluidOutputs()
                .isEmpty());
        uses.add(use);
        tickUse(host, use, slots, slotsById, true, now);
        return true;
    }

    private long inFlightRuns(int stepIndex) {
        long total = 0L;
        for (MachineUse use : uses) {
            if (use.stepIndex != stepIndex) {
                continue;
            }
            long planned = use.engine.runsPlanned();
            long done = use.engine.runsDone();
            total += Math.max(0L, planned - done);
        }
        return total;
    }

    private boolean machineInUse(SlotInfo info) {
        for (MachineUse use : uses) {
            if (info.id.equals(use.machineId)) {
                return true;
            }
            try {
                if (use.machineIdentity != null && use.machineIdentity.equals(info.identity)) {
                    return true;
                }
            } catch (Throwable ignored) {
                SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
                // fall back to id
            }
        }
        return false;
    }

    private StepCandidates findCandidates(Step step, List<SlotInfo> allSlots, Map<String, List<SlotInfo>> byType,
        int slotCount, long now) {
        StepCandidates result = new StepCandidates();
        result.slotCount = slotCount;
        result.builtAt = now;
        Map<Object, SlotInfo> best = new LinkedHashMap<Object, SlotInfo>();
        List<SlotInfo> matching;
        if (TaughtRecipe.ANY_MACHINE.equals(step.recipe.machineType())) {
            matching = allSlots;
        } else {
            matching = byType.get(step.machineType);
            if (matching == null) {
                return result;
            }
        }
        for (SlotInfo info : matching) {
            if (!recipeMatches(step, info.target)) {
                continue;
            }
            if (!safeAvailable(info.target)) {
                continue;
            }
            if (safeRefusal(info.target, step.recipe) != null) {
                continue;
            }
            SlotInfo current = best.get(info.identity);
            if (current == null || betterSlot(info, current)) {
                best.put(info.identity, info);
            }
        }
        int tierBudget = 0;
        for (SlotInfo info : best.values()) {
            result.identities.add(info.identity);
            int priority = info.slot.settings == null ? 0 : info.slot.settings.priority();
            int ticks = estimatedTicks(info.target, step.recipe);
            result.free.add(new Candidate(info, priority, ticks));
            if (ticks < result.tickMin) {
                result.tickMin = ticks;
            }
            if (ticks > result.tickMax) {
                result.tickMax = ticks;
            }
            int parallel = info.slot.tier == null ? 1 : Math.max(1, info.slot.tier.parallelJobs());
            tierBudget = tierBudget > Integer.MAX_VALUE - parallel ? Integer.MAX_VALUE : tierBudget + parallel;
        }
        if (!best.isEmpty()) {
            result.tierCapacity = Math.max(1, tierBudget);
        }
        Collections.sort(result.free, new Comparator<Candidate>() {

            @Override
            public int compare(Candidate first, Candidate second) {
                if (first.priority != second.priority) {
                    return second.priority - first.priority;
                }
                if (first.ticks != second.ticks) {
                    return Integer.compare(first.ticks, second.ticks);
                }
                int firstCalc = first.info.slot.tier == null ? 40 : first.info.slot.tier.ticksPerOperation();
                int secondCalc = second.info.slot.tier == null ? 40 : second.info.slot.tier.ticksPerOperation();
                if (firstCalc != secondCalc) {
                    return Integer.compare(firstCalc, secondCalc);
                }
                return first.info.id.compareTo(second.info.id);
            }
        });
        return result;
    }

    private static boolean betterSlot(SlotInfo info, SlotInfo current) {
        int first = info.slot.settings == null ? 0 : info.slot.settings.priority();
        int second = current.slot.settings == null ? 0 : current.slot.settings.priority();
        if (first != second) {
            return first > second;
        }
        return info.slot.redstonePowered == false && current.slot.redstonePowered == true;
    }

    private static int estimatedTicks(MachineTarget target, TaughtRecipe recipe) {
        try {
            int value = target.estimatedTicks(recipe);
            return value > 0 ? value : 20;
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return 20;
        }
    }

    private boolean recipeMatches(Step step, MachineTarget target) {
        try {
            return step.recipe != null && target != null && StructuredTarget.matches(step.recipe, target);
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return false;
        }
    }

    private static boolean contentsUsable(MachineTarget target, TaughtRecipe recipe) {
        if (recipe == null) {
            return false;
        }
        boolean hasSpecialSlot = safeHasSpecialSlot(target);
        Set<ItemKey> allowedTools = null;
        List<ItemKey> recipeTools = recipe.toolKeys();
        ItemKey circuit = recipe.circuit();
        ItemKey special = recipe.specialItem();
        if (!recipeTools.isEmpty() || circuit != null || (special != null && !hasSpecialSlot)) {
            boolean ghostable = circuit != null && recipe.circuitGhostable()
                && safeSelectableCircuit(target)
                && safeAcceptsGhostCircuit(target, circuit);
            allowedTools = new HashSet<ItemKey>();
            for (ItemKey key : recipeTools) {
                allowedTools.add(key);
            }
            if (circuit != null && !ghostable) {
                allowedTools.add(circuit);
            }
            if (special != null && !hasSpecialSlot) {
                allowedTools.add(special);
            }
        }
        Map<ItemKey, Integer> stored = safeStoredItemContents(target);
        if (!stored.isEmpty()) {
            for (Map.Entry<ItemKey, Integer> entry : stored.entrySet()) {
                ItemKey key = entry.getKey();
                Integer value = entry.getValue();
                if (key == null || value == null || value.intValue() <= 0) {
                    continue;
                }
                if (allowedTools == null || !allowedTools.contains(key)) {
                    return false;
                }
                if (value.intValue() > 1) {
                    return false;
                }
            }
        }
        for (Integer amount : safeInputFluids(target).values()) {
            if (amount != null && amount.intValue() > 0) {
                return false;
            }
        }
        for (Integer amount : safeOutputContents(target).values()) {
            if (amount != null && amount.intValue() > 0) {
                return false;
            }
        }
        for (Integer amount : safeOutputFluids(target).values()) {
            if (amount != null && amount.intValue() > 0) {
                return false;
            }
        }
        if (hasSpecialSlot) {
            ItemKey current = safeSpecialSlotItem(target);
            if (current != null && !current.equals(special)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isUsable(MachineTarget target, TaughtRecipe recipe) {
        try {
            return safeAvailable(target) && !safeBusy(target)
                && !safeRunning(target)
                && safeOwner(target) == null
                && safeRefusal(target, recipe) == null
                && safeStallReason(target, recipe) == null
                && contentsUsable(target, recipe);
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return false;
        }
    }

    private static boolean hasTools(MachineTarget target, TaughtRecipe recipe) {
        for (ItemKey key : toolsOf(recipe)) {
            if (safeCountTool(target, key) <= 0 && !key.equals(safeSpecialSlotItem(target))) {
                return false;
            }
        }
        return true;
    }

    private boolean ensureTools(ProcessingOrderHost host, MachineTarget target, Step step,
        List<ProcessingOrderHost.MachineSlot> slots, long now) {
        TaughtRecipe recipe = step.recipe;
        if (recipe == null) {
            return false;
        }
        if (recipe.toolKeys()
            .isEmpty() && recipe.circuit() == null
            && recipe.specialItem() == null) {
            return true;
        }
        boolean ghostable = recipe.circuit() != null && recipe.circuitGhostable()
            && safeSelectableCircuit(target)
            && safeAcceptsGhostCircuit(target, recipe.circuit());
        Set<ItemKey> required = new LinkedHashSet<ItemKey>();
        for (ItemKey key : recipe.toolKeys()) {
            required.add(key);
        }
        if (recipe.circuit() != null && !ghostable) {
            required.add(recipe.circuit());
        }
        if (recipe.specialItem() != null && !safeHasSpecialSlot(target)) {
            required.add(recipe.specialItem());
        }
        for (ItemKey key : required) {
            if (safeCountTool(target, key) > 0) {
                continue;
            }
            if (!obtainTool(host, key, step, slots, now)) {
                return false;
            }
        }
        if (recipe.specialItem() != null && safeHasSpecialSlot(target)) {
            ItemKey wanted = recipe.specialItem();
            ItemKey current = safeSpecialSlotItem(target);
            if (current == null || !wanted.equals(current)) {
                if (!obtainTool(host, wanted, step, slots, now)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean prepareNetwork(ItemStore storage, Object owner) {
        if (!(storage instanceof NetworkView)) {
            return true;
        }
        NetworkView view = (NetworkView) storage;
        view.keepFresh(owner);
        return !view.isDiscovering() || view.readMissing();
    }

    private boolean ensureFromNetwork(ItemStore storage, ItemKey key, long atLeast, long now) {
        if (key == null || atLeast <= 0L) {
            return true;
        }
        if (storage instanceof NetworkView && !prepareNetwork(storage, this)) {
            return false;
        }
        long have = stock.count(key);
        if (have >= atLeast) {
            return true;
        }
        Long failedUntil = fetchFailedUntil.get(key);
        if (failedUntil != null && failedUntil.longValue() > now) {
            return false;
        }
        long got = 0L;
        if (storage != null) {
            got = extractFrom(storage, key, atLeast - have);
            if (got > 0L) {
                stock.add(key, got);
            }
        }
        if (stock.count(key) < atLeast) {
            fetchFailedUntil.put(key, Long.valueOf(now + FETCH_RETRY_TICKS));
            return false;
        }
        fetchFailedUntil.remove(key);
        return true;
    }

    private long availableForTable(ItemKey key) {
        long have = stock.count(key);
        long reserved = reservedForActiveEngines(key) + reservedSeeds(-1, key);
        return Math.max(0L, have - reserved);
    }

    private long availableForStep(int stepIndex, ItemKey key) {
        long have = stock.count(key);
        long reserved = reservedForActiveEngines(key) + reservedSeeds(stepIndex, key);
        return Math.max(0L, have - reserved);
    }

    private long reservedForActiveEngines(ItemKey key) {
        if (key == null || uses.isEmpty()) {
            return 0L;
        }
        long total = 0L;
        for (MachineUse use : uses) {
            ProcessingEngine engine = use.engine;
            if (engine == null || use.stepIndex < 0 || use.stepIndex >= steps.size()) {
                continue;
            }
            Step step = steps.get(use.stepIndex);
            long perRun = step.consumedPerRun(key);
            if (perRun <= 0L) {
                continue;
            }
            long notLoaded = Math.max(0L, engine.runsPlanned() - engine.runsSent());
            total += saturatedMultiply(notLoaded, perRun);
        }
        return total;
    }

    private long reservedSeeds(int exceptStep, ItemKey key) {
        if (key == null) {
            return 0L;
        }
        long total = 0L;
        for (int i = 0; i < steps.size(); i++) {
            if (i == exceptStep) {
                continue;
            }
            Step step = steps.get(i);
            if (!step.machine || !step.selfConsuming()) {
                continue;
            }
            if (stepRunsDone[i] >= step.times) {
                continue;
            }
            if (key.equals(step.recipe.output())) {
                total += step.seedPerRun();
            }
        }
        return total;
    }

    private long reservedFluid(FluidKey fluid) {
        if (fluid == null || uses.isEmpty()) {
            return 0L;
        }
        long total = 0L;
        for (MachineUse use : uses) {
            ProcessingEngine engine = use.engine;
            if (engine == null || use.stepIndex < 0 || use.stepIndex >= steps.size()) {
                continue;
            }
            Step step = steps.get(use.stepIndex);
            long perRun = 0L;
            for (RecipeFluid ingredient : step.recipe.fluidIngredients()) {
                if (ingredient != null && fluid.equals(ingredient.fluid())) {
                    perRun += ingredient.amount();
                }
            }
            if (perRun <= 0L) {
                continue;
            }
            long notLoaded = Math.max(0L, engine.runsPlanned() - engine.runsSent());
            total += saturatedMultiply(notLoaded, perRun);
        }
        return total;
    }

    private long maxRunsByStock(int stepIndex) {
        Step step = steps.get(stepIndex);
        long runs = Long.MAX_VALUE;
        boolean any = false;
        for (Map.Entry<ItemKey, Long> entry : step.consumedPerRun()
            .entrySet()) {
            long per = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (per <= 0L) {
                continue;
            }
            any = true;
            long available = availableForStep(stepIndex, entry.getKey());
            runs = Math.min(runs, available / per);
        }
        return any ? runs : Long.MAX_VALUE;
    }

    private FluidStore fluidsFor(ProcessingOrderHost host) {
        if (tickFluids == null) {
            try {
                FluidStore store = host.fluids();
                tickFluids = store == null ? FluidStore.empty() : store;
            } catch (Throwable ignored) {
                SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
                tickFluids = FluidStore.empty();
            }
        }
        return tickFluids;
    }

    private long maxRunsByFluid(Step step, FluidStore fluids) {
        if (step.recipe.fluidIngredients()
            .isEmpty()) {
            return Long.MAX_VALUE;
        }
        long runs = Long.MAX_VALUE;
        for (RecipeFluid ingredient : step.recipe.fluidIngredients()) {
            if (ingredient == null || ingredient.fluid() == null || ingredient.amount() <= 0) {
                continue;
            }
            long available;
            try {
                available = fluids == null ? 0L
                    : Math.max(0L, fluids.getAmount(ingredient.fluid()) - reservedFluid(ingredient.fluid()));
            } catch (Throwable ignored) {
                SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
                available = 0L;
            }
            runs = Math.min(runs, available / ingredient.amount());
        }
        return runs;
    }

    private int heldForShareKey(Step step) {
        if (step == null) {
            return 0;
        }
        int held = 0;
        for (MachineUse use : uses) {
            if (use.stepIndex >= 0 && use.stepIndex < steps.size()
                && use.engine != null
                && use.offered
                && use.engine.isActive()
                && sameShareKind(steps.get(use.stepIndex), step)) {
                held++;
            }
        }
        return held;
    }

    private static boolean sameShareKind(Step first, Step second) {
        if (first == null || second == null) {
            return false;
        }
        String a = first.machineType == null ? "" : first.machineType;
        String b = second.machineType == null ? "" : second.machineType;
        return a.equals(b);
    }

    private String shareKeyFor(ProcessingOrderHost host, Step step) {
        String network;
        try {
            network = host.networkKey();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            network = null;
        }
        if (network != null && !network.isEmpty()) {
            networkKey = network;
        } else if (networkKey == null || networkKey.isEmpty()) {
            networkKey = anchorX + "," + anchorY + "," + anchorZ;
        }
        return effectiveNetworkKey() + "|" + (step.machineType == null ? "" : step.machineType);
    }

    // ---------------------------------------------------------------------------------------------
    // Progress, completion and returns
    // ---------------------------------------------------------------------------------------------

    private boolean hasIncompleteMachineStep() {
        for (int i = 0; i < steps.size(); i++) {
            if (steps.get(i).machine && stepRunsDone[i] < steps.get(i).times) {
                return true;
            }
        }
        return false;
    }

    private boolean allStepsComplete() {
        if (!uses.isEmpty()) {
            return false;
        }
        for (int i = 0; i < steps.size(); i++) {
            if (stepRunsDone[i] < steps.get(i).times) {
                return false;
            }
        }
        return true;
    }

    private long deliveredTargets() {
        if (target == null) {
            return 0L;
        }
        long handed = saturatedAdd(targetDelivered, stock.count(target));
        // Keep what the order still needs out of the progress count: seeds held in the stock while a
        // self-consuming recipe waits for its next run, and target reserved for a later run or step.
        long held = Math.min(Math.max(0L, targetKeep()), stock.count(target));
        if (selfConsumingTarget()) {
            held = Math.max(held, Math.min(stock.count(target), selfConsumingSeed()));
        }
        long have = Math.max(0L, handed - held);
        return Math.min(amount, have);
    }

    private boolean selfConsumingTarget() {
        for (Step step : steps) {
            if (target != null && target.equals(step.output) && step.machine && step.selfConsuming()) {
                return true;
            }
        }
        return false;
    }

    private long selfConsumingSeed() {
        long seed = 0L;
        for (int i = 0; i < steps.size(); i++) {
            Step step = steps.get(i);
            if (step.machine && step.selfConsuming()
                && stepRunsDone[i] < step.times
                && target != null
                && target.equals(step.recipe.output())) {
                seed = Math.max(seed, step.seedPerRun());
            }
        }
        return seed;
    }

    /**
     * Target items that must stay in the order stock: the seed of an unfinished self-consuming recipe whose product
     * is the target, and the target that still-needed runs of any step will consume as an ingredient.
     */
    private long targetKeep() {
        if (target == null) {
            return 0L;
        }
        long keep = 0L;
        for (int i = 0; i < steps.size(); i++) {
            Step step = steps.get(i);
            if (stepRunsDone[i] >= step.times) {
                continue;
            }
            if (step.machine) {
                if (step.recipe == null) {
                    continue;
                }
                if (step.selfConsuming() && target.equals(step.recipe.output())) {
                    if (!hasRunInFlight(i)) {
                        keep = saturatedAdd(keep, step.seedPerRun());
                    }
                    continue;
                }
                long perRun = step.consumedPerRun(target);
                if (perRun <= 0L) {
                    continue;
                }
                long remaining = step.times - stepRunsDone[i];
                long loadedNotDone = 0L;
                for (MachineUse use : uses) {
                    if (use.stepIndex != i || use.engine == null) {
                        continue;
                    }
                    loadedNotDone += Math.max(0L, use.engine.runsSent() - use.engine.runsDone());
                }
                long needRuns = Math.max(0L, remaining - loadedNotDone);
                keep = saturatedAdd(keep, saturatedMultiply(perRun, needRuns));
                continue;
            }
            if (step.tableAtomic()) {
                Long need = step.tableInputs.get(target);
                if (need != null && need.longValue() > 0L) {
                    keep = saturatedAdd(keep, need.longValue());
                }
            } else {
                Map<ItemKey, Long> perRun = step.tablePerRunInputs();
                Long need = perRun == null ? null : perRun.get(target);
                if (need != null && need.longValue() > 0L) {
                    long remaining = step.times - stepRunsDone[i];
                    keep = saturatedAdd(keep, saturatedMultiply(need.longValue(), remaining));
                }
            }
        }
        return keep;
    }

    private boolean hasRunInFlight(int stepIndex) {
        for (MachineUse use : uses) {
            if (use.stepIndex == stepIndex && use.engine != null && use.engine.runsSent() > use.engine.runsDone()) {
                return true;
            }
        }
        return false;
    }

    private static long saturatedAdd(long first, long second) {
        if (second <= 0L) {
            return first;
        }
        if (first > Long.MAX_VALUE - second) {
            return Long.MAX_VALUE;
        }
        return first + second;
    }

    /**
     * Hands finished target pieces from the order stock to the network storage as soon as a run of the final step
     * delivers them. What the order still needs stays, and what does not fit stays and is tried again.
     */
    private void deliverTarget(ProcessingOrderHost host) {
        if (target == null || stock.count(target) <= 0L) {
            return;
        }
        long spare = stock.count(target) - targetKeep();
        if (spare <= 0L) {
            return;
        }
        ItemStore storage = host.storage();
        if (storage == null) {
            return;
        }
        long remaining = spare;
        while (remaining > 0L) {
            int chunk = (int) Math.min(Integer.MAX_VALUE, remaining);
            ItemStack stack = target.toStack(chunk);
            ItemStack left;
            try {
                left = storage.insert(stack, false);
            } catch (Throwable ignored) {
                SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
                left = stack;
            }
            long moved = chunk - (left == null ? 0L : Math.max(0L, left.stackSize));
            if (moved <= 0L) {
                break;
            }
            stock.take(target, moved);
            targetDelivered = saturatedAdd(targetDelivered, moved);
            remaining -= moved;
        }
    }

    private void updateDelivered() {
        lastTarget = amount;
        lastDelivered = deliveredTargets();
    }

    private void reportProgress(ProcessingOrderHost host, List<ProcessingOrderHost.MachineSlot> slots, long now) {
        String status;
        String text = "";
        boolean working = false;
        if (cancelRequested) {
            status = "CANCELLING";
        } else if (aborting) {
            status = abortStatus == null || abortStatus.isEmpty() ? "FAILED" : abortStatus;
            text = abortMessage == null ? "" : abortMessage;
        } else if (!uses.isEmpty()) {
            working = true;
            status = "";
            for (MachineUse use : uses) {
                ProcessingEngine.Status engineStatus = use.engine.status();
                if (status.isEmpty() || status.equals(ProcessingEngine.Status.WAITING_MACHINE.name())) {
                    if (engineStatus != ProcessingEngine.Status.WAITING_MACHINE) {
                        status = engineStatus.name();
                    } else if (status.isEmpty()) {
                        status = ProcessingEngine.Status.WAITING_MACHINE.name();
                    }
                }
                if (text.isEmpty() && use.engine.message() != null) {
                    text = use.engine.message();
                }
            }
            if (status.isEmpty()) {
                status = ProcessingEngine.Status.PREPARING.name();
            }
        } else if (outside.working()) {
            working = true;
            status = ProcessingEngine.Status.WAITING_OUTPUT.name();
            text = outside.message();
        } else if (hasIncompleteMachineStep()) {
            status = ProcessingEngine.Status.WAITING_MACHINE.name();
            text = Localized.key("scc_processing.msg.waiting_machine");
        } else {
            status = ProcessingEngine.Status.PREPARING.name();
        }
        long done = 0L;
        long planned = 0L;
        for (int i = 0; i < steps.size(); i++) {
            planned += steps.get(i).times;
            done += Math.min(stepRunsDone[i], steps.get(i).times);
        }
        long stamp = 1469598103934665603L;
        stamp = (stamp ^ (working ? 1L : 2L)) * 1099511628211L;
        stamp = (stamp ^ status.hashCode()) * 1099511628211L;
        stamp = (stamp ^ text.hashCode()) * 1099511628211L;
        stamp = (stamp ^ etaTicks) * 1099511628211L;
        stamp = (stamp ^ lastDelivered) * 1099511628211L;
        stamp = (stamp ^ lastTarget) * 1099511628211L;
        stamp = (stamp ^ done) * 1099511628211L;
        stamp = (stamp ^ planned) * 1099511628211L;
        boolean anyActive = false;
        for (MachineUse use : uses) {
            if (use.calcX == Integer.MIN_VALUE) {
                continue;
            }
            anyActive = true;
            stamp = (stamp ^ use.stepIndex) * 1099511628211L;
            stamp = (stamp ^ use.calcX) * 1099511628211L;
            stamp = (stamp ^ use.calcY) * 1099511628211L;
            stamp = (stamp ^ use.calcZ) * 1099511628211L;
        }
        ProcessingOrderHost.MachineSlot waiting = null;
        if (!anyActive) {
            waiting = firstWaitingSlot(slots);
            if (waiting != null) {
                stamp = (stamp ^ waiting.x) * 1099511628211L;
                stamp = (stamp ^ waiting.y) * 1099511628211L;
                stamp = (stamp ^ waiting.z) * 1099511628211L;
            }
        }
        if (reportedOnce && stamp == lastReportStamp) {
            return;
        }
        lastReportStamp = stamp;
        reportedOnce = true;
        if (anyActive) {
            Map<Integer, List<MachineUseView>> byStep = new HashMap<Integer, List<MachineUseView>>();
            for (MachineUse use : uses) {
                MachineUseView view = viewOf(use);
                List<MachineUseView> list = byStep.get(Integer.valueOf(use.stepIndex));
                if (list == null) {
                    list = new ArrayList<MachineUseView>();
                    byStep.put(Integer.valueOf(use.stepIndex), list);
                }
                list.add(view);
            }
            for (MachineUse use : uses) {
                if (use.calcX == Integer.MIN_VALUE) {
                    continue;
                }
                reportTo(
                    host,
                    use.calcX,
                    use.calcY,
                    use.calcZ,
                    working,
                    status,
                    text,
                    lastDelivered,
                    lastTarget,
                    done,
                    planned);
                List<MachineUseView> stepMachines = byStep.get(Integer.valueOf(use.stepIndex));
                progressJobFor(
                    host,
                    use.calcX,
                    use.calcY,
                    use.calcZ,
                    etaTicks,
                    stepMachines == null ? Collections.<MachineUseView>emptyList() : stepMachines);
                try {
                    host.progressRecipe(use.calcX, use.calcY, use.calcZ, steps.get(use.stepIndex).recipe);
                } catch (RuntimeException failed) {
                    SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", failed);
                }
            }
        } else if (waiting != null) {
            reportTo(
                host,
                waiting.x,
                waiting.y,
                waiting.z,
                false,
                status,
                text,
                lastDelivered,
                lastTarget,
                done,
                planned);
            progressJobFor(host, waiting.x, waiting.y, waiting.z, etaTicks, Collections.<MachineUseView>emptyList());
        }
    }

    private static void progressJobFor(ProcessingOrderHost host, int x, int y, int z, long etaTicks,
        List<MachineUseView> machines) {
        if (host == null) {
            return;
        }
        try {
            host.progressJob(x, y, z, etaTicks, machines.size(), machines);
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            // foreign host
        }
    }

    private ProcessingOrderHost.MachineSlot firstWaitingSlot(List<ProcessingOrderHost.MachineSlot> slots) {
        if (slots == null || slots.isEmpty()) {
            return null;
        }
        for (int i = 0; i < steps.size(); i++) {
            Step step = steps.get(i);
            if (!step.machine || stepRunsDone[i] >= step.times) {
                continue;
            }
            for (ProcessingOrderHost.MachineSlot slot : slots) {
                if (slot != null && slot.target != null && recipeMatches(step, slot.target)) {
                    return slot;
                }
            }
        }
        return slots.get(0);
    }

    private void reportTo(ProcessingOrderHost host, int x, int y, int z, boolean working, String status, String text,
        long delivered, long target, long runsDone, long runsPlanned) {
        if (host == null) {
            return;
        }
        String key = x + "," + y + "," + z;
        reportSafely(host, x, y, z, working, status, text, delivered, target, runsDone, runsPlanned);
        reported.put(key, new int[] { x, y, z });
        touched.add(key);
    }

    private static void reportSafely(ProcessingOrderHost host, int x, int y, int z, boolean working, String status,
        String text, long delivered, long target, long runsDone, long runsPlanned) {
        try {
            host.progress(x, y, z, working, status, text, delivered, target, runsDone, runsPlanned);
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            // foreign host
        }
    }

    private void clearReport(ProcessingOrderHost host, int x, int y, int z, MachineUse except) {
        reportedOnce = false;
        lastReportStamp = 0L;
        String key = x + "," + y + "," + z;
        for (MachineUse use : uses) {
            if (use != except && use.calcX == x && use.calcY == y && use.calcZ == z) {
                return;
            }
        }
        if (reported.remove(key) != null) {
            try {
                host.clearProgress(x, y, z);
            } catch (Throwable ignored) {
                SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
                // foreign host
            }
        }
    }

    private void clearAllReports(ProcessingOrderHost host) {
        if (host != null) {
            for (int[] coords : new ArrayList<int[]>(reported.values())) {
                try {
                    host.clearProgress(coords[0], coords[1], coords[2]);
                } catch (Throwable ignored) {
                    SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
                    // foreign host
                }
            }
        }
        reported.clear();
    }

    private ProcessingOrderHost.MachineSlot slotOf(OrderLedger.Parked parked,
        List<ProcessingOrderHost.MachineSlot> slots) {
        for (ProcessingOrderHost.MachineSlot slot : slots) {
            if (slot != null && slot.target != null
                && (parked.machineX == Integer.MIN_VALUE ? parked.machineId.equals(safeId(slot.target))
                    : parked.at(slot))) {
                return slot;
            }
        }
        return null;
    }

    /**
     * The machine something of this order is parked in, if it may be touched now: nobody uses it, not even the player.
     */
    private MachineTarget idleMachineOf(ProcessingOrderHost host, OrderLedger.Parked parked,
        List<ProcessingOrderHost.MachineSlot> slots) {
        MachineTarget target = lookAt(host, parked, slots).target;
        if (target == null || safeOwner(target) != null
            || !safeAvailable(target)
            || safeBusy(target)
            || safeRunning(target)) {
            return null;
        }
        return target;
    }

    /** Takes a parked tool out of a machine that stands idle, unless this step can run right there. */
    private boolean recoverTool(ProcessingOrderHost host, ItemKey key, Step step,
        List<ProcessingOrderHost.MachineSlot> slots) {
        for (OrderLedger.Parked parked : ledger.parked()) {
            if (!parked.holds(key)) {
                continue;
            }
            MachineTarget idle = idleMachineOf(host, parked, slots);
            if (idle == null) {
                continue;
            }
            if (step != null && recipeMatches(step, idle)
                && isUsable(idle, step.recipe)
                && hasTools(idle, step.recipe)) {
                return false;
            }
            ledger.recover(parked, idle, stock);
            if (stock.count(key) > 0L) {
                return true;
            }
        }
        return false;
    }

    /** Gets a tool into the stock of the order: from an idle machine of its own first, then from the network. */
    private boolean obtainTool(ProcessingOrderHost host, ItemKey key, Step step,
        List<ProcessingOrderHost.MachineSlot> slots, long now) {
        if (stock.count(key) > 0L || recoverTool(host, key, step, slots)
            || ensureFromNetwork(host.storage(), key, 1L, now)) {
            wantedTools.remove(key);
            return true;
        }
        wantedTools.put(key, Long.valueOf(now + FETCH_RETRY_TICKS + 5L));
        return false;
    }

    boolean wantsTool(String network, ItemKey key, long now) {
        Long until = wantedTools.get(key);
        return until != null && until.longValue() >= now
            && state == State.RUNNING
            && effectiveNetworkKey().equals(network);
    }

    /**
     * Gives up what lies idle and another order waits for: a mould parked in a machine of a kind that is wanted, and a
     * tool in the stock. Without this, two orders with the tools of each other would wait for ever.
     */
    private void shareIdleTools(ProcessingOrderHost host, List<ProcessingOrderHost.MachineSlot> slots, long now) {
        String network = effectiveNetworkKey();
        for (OrderLedger.Parked parked : ledger.parked()) {
            MachineTarget idle = idleMachineOf(host, parked, slots);
            if (idle == null) {
                continue;
            }
            boolean wanted = OrderShare.wantedByOthers(this, network, safeType(idle), parked.special, now);
            for (ItemKey key : new ArrayList<ItemKey>(parked.tools.keySet())) {
                wanted = wanted || OrderShare.wantedByOthers(this, network, null, key, now);
            }
            if (wanted) {
                ledger.recover(parked, idle, stock);
            }
        }
        if (stock.isEmpty()) {
            return;
        }
        for (ItemKey key : toolKeys()) {
            long have = stock.count(key);
            if (have <= 0L || toolInUse(key) || !OrderShare.wantedByOthers(this, network, null, key, now)) {
                continue;
            }
            ItemStore storage = host.storage();
            if (storage == null) {
                return;
            }
            int offered = (int) Math.min(Integer.MAX_VALUE, have);
            ItemStack left;
            try {
                left = storage.insert(key.toStack(offered), false);
            } catch (Throwable ignored) {
                SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
                continue;
            }
            stock.take(key, offered - (left == null ? 0 : Math.max(0, left.stackSize)));
        }
    }

    private boolean toolInUse(ItemKey key) {
        for (MachineUse use : uses) {
            TaughtRecipe recipe = steps.get(use.stepIndex).recipe;
            if (use.toolsReady && recipe != null && toolsOf(recipe).contains(key)) {
                return true;
            }
        }
        return false;
    }

    private static Set<ItemKey> toolsOf(TaughtRecipe recipe) {
        Set<ItemKey> keys = new LinkedHashSet<ItemKey>(recipe.toolKeys());
        if (recipe.circuit() != null) {
            keys.add(recipe.circuit());
        }
        if (recipe.specialItem() != null) {
            keys.add(recipe.specialItem());
        }
        return keys;
    }

    /** Tools of all steps, without those the order also makes or uses up. */
    private Set<ItemKey> toolKeys() {
        if (toolKeys == null) {
            Set<ItemKey> keys = new LinkedHashSet<ItemKey>();
            for (Step step : steps) {
                if (step.recipe != null) {
                    keys.addAll(toolsOf(step.recipe));
                }
            }
            for (Step step : steps) {
                keys.remove(step.output);
                keys.removeAll(step.consumedPerRun.keySet());
                keys.removeAll(step.tableInputs.keySet());
                keys.removeAll(step.tableOutputs.keySet());
            }
            toolKeys = keys;
        }
        return toolKeys;
    }

    private void recoverLedger(ProcessingOrderHost host, List<ProcessingOrderHost.MachineSlot> slots) {
        if (ledger.isEmpty()) {
            ledgerMissingTicks = 0;
            return;
        }
        List<OrderLedger.Parked> unknown = null;
        for (OrderLedger.Parked parked : ledger.parked()) {
            ProcessingOrderHost.MachineLook look = lookAt(host, parked, slots);
            switch (look.place) {
                case STANDING:
                    if (safeOwner(look.target) != null) {
                        // Another order works in this machine, maybe with our tool. It is taken when that order is
                        // done.
                        break;
                    }
                    if (safeAvailable(look.target) || safeSalvageAfterGone(look.target)) {
                        ledger.recover(parked, look.target, stock);
                    } else {
                        ledger.forgetMissing(parked, look.target);
                    }
                    break;
                case GONE:
                    SccStory.record(
                        effectiveNetworkKey(),
                        SccStory.Kind.MACHINE_LOST,
                        parked.machineId,
                        parked.calcX,
                        parked.calcY,
                        parked.calcZ);
                    ledger.forget(parked);
                    break;
                case UNLOADED:
                    break;
                default:
                    if (unknown == null) {
                        unknown = new ArrayList<OrderLedger.Parked>();
                    }
                    unknown.add(parked);
                    break;
            }
        }
        if (unknown == null) {
            ledgerMissingTicks = 0;
        } else if (host.storage() != null && ++ledgerMissingTicks > LEDGER_WAIT_LIMIT) {
            for (OrderLedger.Parked parked : unknown) {
                ledger.forget(parked);
            }
            ledgerMissingTicks = 0;
        }
    }

    private ProcessingOrderHost.MachineLook lookAt(ProcessingOrderHost host, OrderLedger.Parked parked,
        List<ProcessingOrderHost.MachineSlot> slots) {
        ProcessingOrderHost.MachineSlot found = slotOf(parked, slots);
        return found != null ? ProcessingOrderHost.MachineLook.standing(found.target)
            : lookFor(
                host,
                parked.machineId,
                parked.calcX,
                parked.calcY,
                parked.calcZ,
                parked.machineX,
                parked.machineY,
                parked.machineZ);
    }

    private static ProcessingOrderHost.MachineLook lookFor(ProcessingOrderHost host, String machineId, int calcX,
        int calcY, int calcZ, int machineX, int machineY, int machineZ) {
        try {
            ProcessingOrderHost.MachineLook look = host
                .lookForMachine(machineId, calcX, calcY, calcZ, machineX, machineY, machineZ);
            return look == null ? ProcessingOrderHost.MachineLook.UNKNOWN : look;
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return ProcessingOrderHost.MachineLook.UNKNOWN;
        }
    }

    private void startReturn(ProcessingOrderHost host, State finalState) {
        outside.cancelAll();
        if (host == null) {
            state = finalState;
            recordStory(true);
            return;
        }
        if (finalState == State.DONE && cancelRequested) {
            finalState = State.CANCELLED;
        }
        returnState = finalState;
        state = State.RETURNING;
        clearAllReports(host);
        if (state == State.RETURNING) {
            List<ProcessingOrderHost.MachineSlot> slots = host.machines();
            recoverLedger(host, slots == null ? Collections.<ProcessingOrderHost.MachineSlot>emptyList() : slots);
            flush(host);
        }
    }

    private void flush(ProcessingOrderHost host) {
        clearAllReports(host);
        if (stock.isEmpty() && ledger.isEmpty()) {
            state = returnState;
            if (state == State.CANCELLED) {
                message = Localized.key("scc_processing.msg.cancelled");
            }
            recordStory(true);
            return;
        }
        if (!stock.isEmpty()) {
            ItemStore storage = host.storage();
            if (storage == null) {
                return;
            }
            Map<ItemKey, Long> snapshot = stock.list();
            for (Map.Entry<ItemKey, Long> entry : snapshot.entrySet()) {
                long remaining = entry.getValue() == null ? 0L
                    : entry.getValue()
                        .longValue();
                while (remaining > 0L) {
                    int chunk = (int) Math.min(Integer.MAX_VALUE, remaining);
                    ItemStack stack = entry.getKey()
                        .toStack(chunk);
                    ItemStack left;
                    try {
                        left = storage.insert(stack, false);
                    } catch (Throwable ignored) {
                        SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
                        left = stack;
                    }
                    long moved = chunk - (left == null ? 0 : Math.max(0, left.stackSize));
                    if (moved <= 0L) {
                        break;
                    }
                    stock.take(entry.getKey(), moved);
                    returnedTotal = saturatedAdd(returnedTotal, moved);
                    if (target != null && target.equals(entry.getKey())) {
                        targetDelivered = saturatedAdd(targetDelivered, moved);
                    }
                    remaining -= moved;
                }
            }
        }
        if (stock.isEmpty() && ledger.isEmpty()) {
            state = returnState;
            if (state == State.CANCELLED) {
                message = Localized.key("scc_processing.msg.cancelled");
            }
            checkFinishedCount();
            recordStory(true);
        }
    }

    /** A finished DONE order must have delivered its target; all numbers are already at hand. */
    private void checkFinishedCount() {
        if (returnState != State.DONE || target == null) {
            return;
        }
        long delivered = deliveredTargets();
        if (delivered < amount) {
            SccLog.fault(
                SccLog.Part.PROCESSING,
                "ProcessingOrderJob.checkFinishedCount",
                "Order finished short: requested=" + amount
                    + " delivered="
                    + delivered
                    + " targetDelivered="
                    + targetDelivered
                    + " taken="
                    + initialTakenTotal
                    + " returned="
                    + returnedTotal
                    + " stock="
                    + stock.count(target),
                null,
                SccLog.Context.at(anchorX, anchorY, anchorZ)
                    .network(effectiveNetworkKey()));
        }
    }

    private void updateEta(List<ProcessingOrderHost.MachineSlot> slots) {
        if (slots == null || slots.isEmpty()) {
            etaTicks = -1L;
            return;
        }
        long total = 0L;
        boolean known = false;
        for (int i = 0; i < steps.size(); i++) {
            Step step = steps.get(i);
            if (stepRunsDone[i] >= step.times) {
                continue;
            }
            long remaining = step.times - stepRunsDone[i];
            if (!step.machine) {
                continue;
            }
            long speed = 0L; // runs per tick * 1000 to stay integer
            long fallback = 20L;
            for (MachineUse use : uses) {
                if (use.stepIndex != i) {
                    continue;
                }
                int ticks = estimatedTicks(use, step);
                fallback = ticks;
                speed += Math.max(1L, 1000L / Math.max(1, ticks));
            }
            if (speed <= 0L) {
                int count = 0;
                int best = Integer.MAX_VALUE;
                for (ProcessingOrderHost.MachineSlot slot : lastSlots) {
                    if (slot == null || slot.target == null) {
                        continue;
                    }
                    if (recipeMatches(step, slot.target) && safeAvailable(slot.target)
                        && safeRefusal(slot.target, step.recipe) == null) {
                        count++;
                        int ticks = estimatedTicks(slot.target, step.recipe);
                        best = Math.min(best, ticks);
                    }
                }
                if (count > 0 && best != Integer.MAX_VALUE) {
                    speed = (long) count * Math.max(1L, 1000L / Math.max(1, best));
                    fallback = best;
                }
            }
            if (speed <= 0L) {
                continue;
            }
            known = true;
            long runsTicks = (long) Math.ceil(remaining * 1000.0D / (double) speed);
            total += Math.max(fallback, runsTicks);
        }
        etaTicks = known ? total : -1L;
    }

    private int estimatedTicks(MachineUse use, Step step) {
        int perRun = use.runTicks > 0 ? use.runTicks : 20;
        if (use.maxProgress > 0 && use.progress >= 0) {
            int left = Math.max(1, use.maxProgress - use.progress);
            long remainingRuns = Math.max(1L, use.engine.runsPlanned() - use.engine.runsDone());
            return (int) Math.min(Integer.MAX_VALUE, left + Math.max(0L, remainingRuns - 1L) * (long) perRun);
        }
        long remainingRuns = Math.max(1L, use.engine.runsPlanned() - use.engine.runsDone());
        return (int) Math.min(Integer.MAX_VALUE, remainingRuns * (long) perRun);
    }

    // ---------------------------------------------------------------------------------------------
    // NBT
    // ---------------------------------------------------------------------------------------------

    public NBTTagCompound writeToNBT() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setLong("id", id);
        tag.setInteger("anchorX", anchorX);
        tag.setInteger("anchorY", anchorY);
        tag.setInteger("anchorZ", anchorZ);
        tag.setString("player", playerName);
        tag.setTag("target", target == null ? new NBTTagCompound() : RecipeNbt.writeKey(target));
        tag.setLong("amount", amount);
        tag.setLong("born", born);
        NBTTagList list = new NBTTagList();
        for (Step step : steps) {
            list.appendTag(step.writeToNBT());
        }
        tag.setTag("steps", list);
        tag.setInteger("stepIndex", stepIndex());
        NBTTagList progress = new NBTTagList();
        for (int i = 0; i < stepRunsDone.length; i++) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setInteger("i", i);
            entry.setLong("d", stepRunsDone[i]);
            progress.appendTag(entry);
        }
        tag.setTag("stepDone", progress);
        NBTTagList usesTag = new NBTTagList();
        for (MachineUse use : uses) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setInteger("step", use.stepIndex);
            entry.setString("machineId", use.machineId == null ? "" : use.machineId);
            entry.setInteger("calcX", use.calcX);
            entry.setInteger("calcY", use.calcY);
            entry.setInteger("calcZ", use.calcZ);
            if (use.machineX != Integer.MIN_VALUE) {
                entry.setIntArray("machinePlace", new int[] { use.machineX, use.machineY, use.machineZ });
            }
            entry.setString("machineName", use.machineName == null ? "" : use.machineName);
            entry.setTag("engine", use.engine.writeToNBT());
            usesTag.appendTag(entry);
        }
        tag.setTag("uses", usesTag);
        tag.setTag("ledger", ledger.writeToNBT());
        tag.setBoolean("aborting", aborting);
        tag.setString("abortState", abortState.name());
        tag.setString("abortMessage", abortMessage == null ? "" : abortMessage);
        tag.setString("abortStatus", abortStatus == null ? "" : abortStatus);
        tag.setString("state", state.name());
        tag.setString("returnState", returnState.name());
        tag.setBoolean("cancelRequested", cancelRequested);
        tag.setString("message", message == null ? "" : message);
        tag.setBoolean("paused", paused);
        tag.setBoolean("queued", queued);
        tag.setString("origin", origin());
        tag.setBoolean("quiet", quiet);
        tag.setString("rule", rule());
        tag.setTag("initialTake", RecipeNbt.writeMap(initialTake));
        tag.setTag("stock", stock.writeToNBT());
        NBTTagList touchedTag = new NBTTagList();
        for (String key : touched) {
            touchedTag.appendTag(new NBTTagString(key));
        }
        tag.setTag("touched", touchedTag);
        int firstX = Integer.MIN_VALUE;
        int firstY = Integer.MIN_VALUE;
        int firstZ = Integer.MIN_VALUE;
        for (int[] coords : reported.values()) {
            firstX = coords[0];
            firstY = coords[1];
            firstZ = coords[2];
            break;
        }
        tag.setInteger("activeX", firstX);
        tag.setInteger("activeY", firstY);
        tag.setInteger("activeZ", firstZ);
        tag.setLong("lastDelivered", lastDelivered);
        tag.setLong("lastTarget", lastTarget);
        tag.setInteger("patience", patienceTicks);
        tag.setInteger("idle", idleTicks);
        tag.setLong("targetDelivered", targetDelivered);
        tag.setString("networkKey", effectiveNetworkKey());
        return tag;
    }

    public static ProcessingOrderJob readFromNBT(NBTTagCompound tag) {
        if (tag == null) {
            return null;
        }
        List<Step> steps = new ArrayList<Step>();
        NBTTagList list = tag.getTagList("steps", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            Step step = Step.readFromNBT(list.getCompoundTagAt(i));
            if (step == null) {
                return null;
            }
            steps.add(step);
        }
        VirtualItemStore stock = new VirtualItemStore();
        stock.readFromNBT(tag.getCompoundTag("stock"));
        ProcessingOrderJob job = new ProcessingOrderJob(
            tag.getLong("id"),
            tag.getInteger("anchorX"),
            tag.getInteger("anchorY"),
            tag.getInteger("anchorZ"),
            tag.getString("player"),
            RecipeNbt.readKey(tag.getCompoundTag("target")),
            tag.getLong("amount"),
            steps,
            RecipeNbt.readMap(tag.getCompoundTag("initialTake")),
            stock,
            null);
        job.lastDelivered = tag.getLong("lastDelivered");
        job.lastTarget = tag.getLong("lastTarget");
        job.born = tag.getLong("born");
        job.targetDelivered = Math.max(0L, tag.getLong("targetDelivered"));
        job.touched.clear();
        NBTTagList touchedTag = tag.getTagList("touched", 8);
        for (int i = 0; i < touchedTag.tagCount(); i++) {
            job.touched.add(touchedTag.getStringTagAt(i));
        }
        int activeX = tag.getInteger("activeX");
        int activeY = tag.getInteger("activeY");
        int activeZ = tag.getInteger("activeZ");
        if (activeX != Integer.MIN_VALUE && activeY != Integer.MIN_VALUE && activeZ != Integer.MIN_VALUE) {
            job.touched.add(activeX + "," + activeY + "," + activeZ);
        }
        if (tag.hasKey("uses", 9)) {
            job.aborting = tag.getBoolean("aborting");
            try {
                job.abortState = State.valueOf(tag.getString("abortState"));
            } catch (RuntimeException ignored) {
                SccLog.warning(SccLog.Part.PROCESSING, "Could not read processing abort state; using failed", ignored);
                job.abortState = State.FAILED;
            }
            job.abortMessage = tag.getString("abortMessage");
            job.abortStatus = tag.getString("abortStatus");
            job.ledger.readFromNBT(tag.getCompoundTag("ledger"));
            NBTTagList progress = tag.getTagList("stepDone", 10);
            for (int i = 0; i < progress.tagCount(); i++) {
                NBTTagCompound entry = progress.getCompoundTagAt(i);
                int index = entry.getInteger("i");
                if (index >= 0 && index < job.stepRunsDone.length) {
                    job.stepRunsDone[index] = Math.max(0L, entry.getLong("d"));
                }
            }
            NBTTagList usesTag = tag.getTagList("uses", 10);
            for (int i = 0; i < usesTag.tagCount(); i++) {
                NBTTagCompound entry = usesTag.getCompoundTagAt(i);
                int stepIndex = entry.getInteger("step");
                if (stepIndex < 0 || stepIndex >= steps.size()) {
                    continue;
                }
                ProcessingEngine engine = new ProcessingEngine(stock);
                engine.readFromNBT(entry.getCompoundTag("engine"));
                String machineId = entry.getString("machineId");
                MachineUse use = new MachineUse(stepIndex, engine, engine.runsDone(), machineId);
                use.calcX = entry.getInteger("calcX");
                use.calcY = entry.getInteger("calcY");
                use.calcZ = entry.getInteger("calcZ");
                int[] place = entry.getIntArray("machinePlace");
                if (place.length == 3) {
                    use.machineX = place[0];
                    use.machineY = place[1];
                    use.machineZ = place[2];
                }
                use.machineName = entry.hasKey("machineName") ? entry.getString("machineName") : "";
                Step step = steps.get(stepIndex);
                if (use.machineName.isEmpty() && step.machineType != null) {
                    use.machineName = step.machineType;
                }
                use.stepHasFluids = step.recipe != null && (!step.recipe.fluidIngredients()
                    .isEmpty()
                    || !step.recipe.fluidOutputs()
                        .isEmpty());
                job.uses.add(use);
            }
        } else {
            loadLegacyEngine(tag, job, stock, steps);
        }
        try {
            job.state = State.valueOf(tag.getString("state"));
        } catch (RuntimeException ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Could not read processing order state; using running", ignored);
            job.state = State.RUNNING;
        }
        try {
            job.returnState = State.valueOf(tag.getString("returnState"));
        } catch (RuntimeException ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Could not read processing return state; using done", ignored);
            job.returnState = State.DONE;
        }
        job.cancelRequested = tag.getBoolean("cancelRequested");
        job.paused = tag.getBoolean("paused");
        job.queued = tag.getBoolean("queued");
        job.origin = tag.hasKey("origin") ? tag.getString("origin") : "order";
        job.quiet = tag.getBoolean("quiet");
        job.rule = tag.hasKey("rule") ? tag.getString("rule") : "";
        job.message = tag.getString("message");
        job.patienceTicks = Math.max(0, tag.getInteger("patience"));
        job.idleTicks = Math.max(0, tag.getInteger("idle"));
        job.networkKey = tag.getString("networkKey");
        if (job.state == State.RUNNING) {
            OrderShare.start(job);
        }
        for (MachineUse use : job.uses) {
            if (use.hasCalculator()) {
                job.touched.add(use.calcX + "," + use.calcY + "," + use.calcZ);
            }
        }
        return job;
    }

    /** Reads an order saved by the single-engine version and keeps it running. */
    private static void loadLegacyEngine(NBTTagCompound tag, ProcessingOrderJob job, VirtualItemStore stock,
        List<Step> steps) {
        int legacyIndex = Math.max(0, Math.min(steps.size(), tag.getInteger("stepIndex")));
        for (int i = 0; i < legacyIndex && i < steps.size(); i++) {
            job.stepRunsDone[i] = steps.get(i).times;
        }
        if (legacyIndex >= steps.size()) {
            return;
        }
        ProcessingEngine engine = new ProcessingEngine(stock);
        if (tag.hasKey("engine", 10)) {
            engine.readFromNBT(tag.getCompoundTag("engine"));
        }
        Step step = steps.get(legacyIndex);
        if (!step.machine || engine.recipe() == null) {
            return;
        }
        if (engine.isActive()) {
            job.stepRunsDone[legacyIndex] = Math.min(step.times, engine.runsDone());
            MachineUse use = new MachineUse(legacyIndex, engine, engine.runsDone(), engine.machineId());
            use.machineName = step.machineType == null ? "" : step.machineType;
            use.stepHasFluids = step.recipe != null && (!step.recipe.fluidIngredients()
                .isEmpty()
                || !step.recipe.fluidOutputs()
                    .isEmpty());
            int activeX = tag.getInteger("activeX");
            int activeY = tag.getInteger("activeY");
            int activeZ = tag.getInteger("activeZ");
            if (activeX != Integer.MIN_VALUE && activeY != Integer.MIN_VALUE && activeZ != Integer.MIN_VALUE) {
                use.calcX = activeX;
                use.calcY = activeY;
                use.calcZ = activeZ;
            }
            job.uses.add(use);
        } else if (engine.isSucceeded()) {
            job.stepRunsDone[legacyIndex] = step.times;
        } else if (ProcessingEngine.isFailure(engine.status())) {
            job.aborting = true;
            job.abortState = State.FAILED;
            job.abortMessage = engine.message() == null ? "" : engine.message();
            job.abortStatus = engine.status()
                .name();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Safe machine calls
    // ---------------------------------------------------------------------------------------------

    private static String safeId(MachineTarget target) {
        if (target == null) {
            return "";
        }
        try {
            String id = target.id();
            return id == null ? "" : id;
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return "";
        }
    }

    private static Object safeIdentity(MachineTarget target, String fallback) {
        try {
            Object identity = target.machineIdentity();
            return identity == null ? fallback : identity;
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return fallback;
        }
    }

    private static String safeType(MachineTarget target) {
        try {
            return target.machineType();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return null;
        }
    }

    private static boolean safeAvailable(MachineTarget target) {
        try {
            return target != null && target.available();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return false;
        }
    }

    private static boolean safeSalvageAfterGone(MachineTarget target) {
        try {
            return target != null && target.salvageAfterGone();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return false;
        }
    }

    private static boolean safeBusy(MachineTarget target) {
        try {
            return target.busy();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return true;
        }
    }

    private static boolean safeRunning(MachineTarget target) {
        try {
            return target.running();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return false;
        }
    }

    private static String safeRefusal(MachineTarget target, TaughtRecipe recipe) {
        try {
            String reason = target.refusal(recipe);
            return reason == null || reason.trim()
                .isEmpty() ? null : reason;
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return "Machine refused";
        }
    }

    private static String safeStallReason(MachineTarget target, TaughtRecipe recipe) {
        try {
            String reason = target.stallReason(recipe);
            return reason == null || reason.trim()
                .isEmpty() ? null : reason;
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return null;
        }
    }

    private static Object safeOwner(MachineTarget target) {
        try {
            return target.owner();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return null;
        }
    }

    private boolean safeClaim(MachineTarget target, Object owner) {
        try {
            return target.claim(owner);
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return false;
        }
    }

    private static void safeRelease(MachineTarget target, Object owner) {
        try {
            target.release(owner);
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            // foreign machine
        }
    }

    private static int safeCountTool(MachineTarget target, ItemKey key) {
        try {
            return Math.max(0, target.countTool(key));
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return 0;
        }
    }

    private static Map<ItemKey, Integer> safeStoredItemContents(MachineTarget target) {
        try {
            Map<ItemKey, Integer> map = target.storedItemContents();
            return map == null ? Collections.<ItemKey, Integer>emptyMap() : map;
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return Collections.emptyMap();
        }
    }

    private static Map<FluidKey, Integer> safeInputFluids(MachineTarget target) {
        try {
            Map<FluidKey, Integer> map = target.inputFluids();
            return map == null ? Collections.<FluidKey, Integer>emptyMap() : map;
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return Collections.emptyMap();
        }
    }

    private static Map<ItemKey, Integer> safeOutputContents(MachineTarget target) {
        try {
            Map<ItemKey, Integer> map = target.outputContents();
            return map == null ? Collections.<ItemKey, Integer>emptyMap() : map;
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return Collections.emptyMap();
        }
    }

    private static Map<FluidKey, Integer> safeOutputFluids(MachineTarget target) {
        try {
            Map<FluidKey, Integer> map = target.outputFluids();
            return map == null ? Collections.<FluidKey, Integer>emptyMap() : map;
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return Collections.emptyMap();
        }
    }

    private static boolean safeSelectableCircuit(MachineTarget target) {
        try {
            return target.selectableCircuit();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return false;
        }
    }

    private static boolean safeAcceptsGhostCircuit(MachineTarget target, ItemKey key) {
        try {
            return target.acceptsGhostCircuit(key);
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return false;
        }
    }

    private static boolean safeHasSpecialSlot(MachineTarget target) {
        try {
            return target.hasSpecialSlot();
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return false;
        }
    }

    private static ItemKey safeSpecialSlotItem(MachineTarget target) {
        try {
            return target.hasSpecialSlot() ? target.specialSlotItem() : null;
        } catch (Throwable ignored) {
            SccLog.warning(SccLog.Part.PROCESSING, "Processing order call failed", ignored);
            return null;
        }
    }

    private List<SlotInfo> indexSlots(List<ProcessingOrderHost.MachineSlot> slots) {
        List<SlotInfo> result = new ArrayList<SlotInfo>();
        if (slots == null) {
            return result;
        }
        for (ProcessingOrderHost.MachineSlot slot : slots) {
            if (slot == null || slot.target == null) {
                continue;
            }
            result.add(new SlotInfo(slot));
        }
        return result;
    }
}
