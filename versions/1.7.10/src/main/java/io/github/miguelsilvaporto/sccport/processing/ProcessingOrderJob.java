/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Asynchronous order job: waits for a machine without blocking the server, drives table and
 * machine steps, exposes progress, survives save/load and returns every item on cancel or when
 * the machine disappears. Adapted from SCC 1.7.3 network/CraftJob.java (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.lang.Localized;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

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
        public final io.github.miguelsilvaporto.sccport.craft.FluidKey outputFluid;
        public final long outputFluidAmount;
        public final Map<ItemKey, Long> tableInputs;
        public final Map<ItemKey, Long> tableOutputs;

        private Step(boolean machine, String machineType, TaughtRecipe recipe, long times, ItemKey output,
            int outputCount, io.github.miguelsilvaporto.sccport.craft.FluidKey outputFluid, long outputFluidAmount,
            Map<ItemKey, Long> tableInputs, Map<ItemKey, Long> tableOutputs) {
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
                io.github.miguelsilvaporto.sccport.craft.FluidKey outputFluid = null;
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
                    Collections.<ItemKey, Long>emptyMap());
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
            addCount(outputs, outputKey, (long) outputStack.stackSize * times);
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
            return new Step(false, "", null, times, outputKey, outputStack.stackSize, null, 0L, inputs, outputs);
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
                    step.recipe.gtDuration());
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
                        step.tableOutputs));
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
            io.github.miguelsilvaporto.sccport.craft.FluidKey outputFluid = null;
            String fluidName = tag.getString("outputFluid");
            long outputFluidAmount = tag.getLong("outputFluidAmount");
            if (!fluidName.isEmpty()) {
                net.minecraftforge.fluids.Fluid found = net.minecraftforge.fluids.FluidRegistry.getFluid(fluidName);
                outputFluid = found == null ? null
                    : io.github.miguelsilvaporto.sccport.craft.FluidKey.of(found, null);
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
                RecipeNbt.readMap(tag.getCompoundTag("tableOutputs")));
        }
    }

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
    private final ProcessingEngine engine;
    private int stepIndex;
    private State state = State.RUNNING;
    private State returnState = State.DONE;
    private boolean cancelRequested;
    private String message = "";
    private int activeX = Integer.MIN_VALUE;
    private int activeY = Integer.MIN_VALUE;
    private int activeZ = Integer.MIN_VALUE;
    private int shownX = Integer.MIN_VALUE;
    private int shownY = Integer.MIN_VALUE;
    private int shownZ = Integer.MIN_VALUE;
    private long lastDelivered;
    private long lastTarget;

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
        this.engine = engine == null ? new ProcessingEngine(this.stock) : engine;
    }

    /**
     * Builds a job from a plan. Returns null when a machine step cannot be reconstructed
     * (which should only happen for a malformed plan).
     */
    public static ProcessingOrderJob create(long id, int anchorX, int anchorY, int anchorZ, String playerName,
        CraftPlan plan) {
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
        return new ProcessingOrderJob(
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
            new ProcessingEngine(stock));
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
        Map<ItemKey, Long> available;
        try {
            available = storage.list();
        } catch (Throwable ignored) {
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
                }
                if (got < needed) {
                    rollback(storage, extracted);
                    stockSetupClear();
                    return false;
                }
            }
        }
        return true;
    }

    private void stockSetupClear() {
        stock.clear();
    }

    private static void rollback(ItemStore storage, Map<ItemKey, Long> extracted) {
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

    public boolean isFinished() {
        return state == State.DONE || state == State.CANCELLED || state == State.FAILED;
    }

    /** True when this job was (or is) displayed on the calculator at these coordinates. */
    public boolean touchesCalculator(int x, int y, int z) {
        if (activeX == x && activeY == y && activeZ == z) {
            return true;
        }
        return shownX == x && shownY == y && shownZ == z;
    }

    public boolean isWaitingForMachine() {
        return state == State.RUNNING && stepIndex < steps.size()
            && steps.get(stepIndex).machine
            && (!engine.isActive() || engine.status() == ProcessingEngine.Status.WAITING_MACHINE);
    }

    public String message() {
        return message == null ? "" : message;
    }

    public int stepIndex() {
        return stepIndex;
    }

    public List<Step> steps() {
        return steps;
    }

    public VirtualItemStore stock() {
        return stock;
    }

    public ProcessingEngine engine() {
        return engine;
    }

    public long delivered() {
        return engine.isActive() ? engine.delivered() : lastDelivered;
    }

    public long currentTarget() {
        return engine.isActive() ? engine.targetAmount() : lastTarget;
    }

    /** Cancels the order and returns everything through the host storage. */
    public boolean cancel(ProcessingOrderHost host) {
        if (isFinished()) {
            return false;
        }
        if (state == State.RETURNING) {
            returnState = State.CANCELLED;
            cancelRequested = true;
            return true;
        }
        cancelRequested = true;
        if (engine.isActive()) {
            engine.cancel();
        } else {
            message = Localized.key("scc_processing.msg.cancelled");
            startReturn(host, State.CANCELLED);
        }
        return true;
    }

    /** One server tick. Never blocks; waiting for a machine or for storage space just returns. */
    public void tick(ProcessingOrderHost host) {
        if (host == null) {
            return;
        }
        engine.setFluidStore(host.fluids());
        if (state == State.RETURNING) {
            flush(host);
            return;
        }
        if (state != State.RUNNING) {
            return;
        }
        List<ProcessingOrderHost.MachineSlot> slots = host.machines();
        if (slots == null) {
            slots = Collections.emptyList();
        }
        if (engine.isActive()) {
            tickEngine(host, slots);
            return;
        }
        while (stepIndex < steps.size()) {
            if (cancelRequested) {
                message = Localized.key("scc_processing.msg.cancelled");
                startReturn(host, State.CANCELLED);
                return;
            }
            Step step = steps.get(stepIndex);
            if (!step.machine) {
                if (!stock.hasAll(step.tableInputs)) {
                    fail(host, Localized.key("scc_processing.msg.missing_table_materials", step.output));
                    return;
                }
                stock.removeAll(step.tableInputs);
                for (Map.Entry<ItemKey, Long> entry : step.tableOutputs.entrySet()) {
                    stock.add(
                        entry.getKey(),
                        entry.getValue()
                            .longValue());
                }
                stepIndex++;
                continue;
            }
            prepareMachineInputs(step, host, slots);
            long netGain = step.recipe.fluidOnly() ? step.recipe.mainFluidAmount()
                : step.recipe.selfConsuming() ? step.recipe.netGainPerRun() : step.recipe.outputCount();
            long want = netGain <= 0L ? 0L : Math.multiplyExact(netGain, step.times);
            if (want <= 0L) {
                fail(host, Localized.key("scc_processing.msg.net_gain_none"));
                return;
            }
            lastTarget = want;
            lastDelivered = 0L;
            engine.reset();
            if (!engine.start(step.recipe, want)) {
                fail(
                    host,
                    engine.message() == null || engine.message()
                        .isEmpty() ? Localized.key("scc_processing.msg.recipe_cannot_start") : engine.message());
                return;
            }
            tickEngine(host, slots);
            return;
        }
        complete(host);
    }

    private void prepareMachineInputs(Step step, ProcessingOrderHost host,
        List<ProcessingOrderHost.MachineSlot> slots) {
        ItemStore storage = host.storage();
        if (storage == null || step.recipe == null) {
            return;
        }
        if (step.recipe.selfConsuming()) {
            long seedNeed = step.recipe.seedPerRun();
            if (seedNeed > 0L && stock.count(step.recipe.output()) < seedNeed) {
                ensureFromNetwork(storage, step.recipe.output(), seedNeed);
            }
        }
        List<ItemKey> needed = new java.util.ArrayList<ItemKey>(step.recipe.toolKeys());
        ItemKey circuit = step.recipe.circuit();
        if (circuit != null) {
            boolean free = false;
            if (step.recipe.circuitGhostable()) {
                for (ProcessingOrderHost.MachineSlot slot : slots) {
                    if (slot == null || slot.target == null) {
                        continue;
                    }
                    try {
                        if (!step.recipe.matchesMachine(slot.target.machineType())) {
                            continue;
                        }
                        if (slot.target.selectableCircuit() && slot.target.acceptsGhostCircuit(circuit)) {
                            free = true;
                            break;
                        }
                    } catch (Throwable ignored) {
                        // optional circuit support
                    }
                }
            }
            if (!free) {
                needed.add(circuit);
            }
        }
        if (step.recipe.specialItem() != null) {
            needed.add(step.recipe.specialItem());
        }
        for (ItemKey tool : needed) {
            if (stock.count(tool) > 0L) {
                continue;
            }
            boolean held = false;
            for (ProcessingOrderHost.MachineSlot slot : slots) {
                if (slot == null || slot.target == null) {
                    continue;
                }
                try {
                    if (!step.recipe.matchesMachine(slot.target.machineType())) {
                        continue;
                    }
                    if (tool.equals(step.recipe.specialItem())) {
                        ItemKey inSlot = slot.target.specialSlotItem();
                        if (tool.equals(inSlot)) {
                            held = true;
                            break;
                        }
                        continue;
                    }
                    if (slot.target.selectableCircuit() && tool.equals(step.recipe.circuit())
                        && slot.target.acceptsGhostCircuit(tool)) {
                        held = true;
                        break;
                    }
                    List<ItemKey> tools = slot.target.heldTools();
                    if (tools != null && tools.contains(tool)) {
                        held = true;
                        break;
                    }
                } catch (Throwable ignored) {
                    // optional tool list
                }
            }
            if (!held) {
                ensureFromNetwork(storage, tool, 1L);
            }
        }
    }

    private void ensureFromNetwork(ItemStore storage, ItemKey key, long atLeast) {
        long have = stock.count(key);
        if (have >= atLeast) {
            return;
        }
        long got = extractFrom(storage, key, atLeast - have);
        if (got > 0L) {
            stock.add(key, got);
        }
    }

    private void tickEngine(ProcessingOrderHost host, List<ProcessingOrderHost.MachineSlot> slots) {
        if (!engine.isActive()) {
            return;
        }
        Map<String, ProcessingOrderHost.MachineSlot> byId = new LinkedHashMap<String, ProcessingOrderHost.MachineSlot>();
        List<ProcessingEngine.Offer> targets = new ArrayList<ProcessingEngine.Offer>();
        for (ProcessingOrderHost.MachineSlot slot : slots) {
            if (slot == null || slot.target == null) {
                continue;
            }
            targets.add(new ProcessingEngine.Offer(slot.target, slot.settings, slot.redstonePowered));
            try {
                String id = slot.target.id();
                if (id != null) {
                    byId.put(id, slot);
                }
            } catch (Throwable ignored) {
                // foreign machine without an id cannot be paired with progress
            }
        }
        // An empty machine list while a machine is bound means its chunk is unloaded (or
        // the network is offline): keep the order waiting instead of cancelling it.
        if (slots.isEmpty() && engine.isActive() && engine.hasMachine()) {
            return;
        }
        // If the calculator that was driving the machine disappeared, cancel and let the
        // engine return what is in the machine.
        int activeBeforeX = activeX;
        int activeBeforeY = activeY;
        int activeBeforeZ = activeZ;
        if (activeBeforeX != Integer.MIN_VALUE) {
            boolean stillThere = false;
            for (ProcessingOrderHost.MachineSlot slot : slots) {
                if (slot != null && slot.x == activeBeforeX && slot.y == activeBeforeY && slot.z == activeBeforeZ) {
                    stillThere = true;
                    break;
                }
            }
            if (!stillThere && !cancelRequested && !slots.isEmpty()) {
                cancelRequested = true;
                engine.cancel();
                message = Localized.key("scc_processing.state.failed_machine_gone");
            }
        }
        try {
            engine.tickOffers(targets);
        } catch (Throwable ignored) {
            // foreign machine failures must never stop the server tick
        }
        String machineId = engine.machineId();
        ProcessingOrderHost.MachineSlot active = machineId == null || machineId.isEmpty() ? null : byId.get(machineId);
        if (active != null) {
            if (active.x != activeX || active.y != activeY || active.z != activeZ) {
                clearProgress(host);
                activeX = active.x;
                activeY = active.y;
                activeZ = active.z;
            }
            shownX = active.x;
            shownY = active.y;
            shownZ = active.z;
            host.progress(
                active.x,
                active.y,
                active.z,
                engine.isActive(),
                engine.status()
                    .name(),
                engine.message(),
                engine.delivered(),
                engine.targetAmount(),
                engine.runsDone(),
                engine.runsPlanned());
        } else if (engine.isActive() && !slots.isEmpty() && !cancelRequested) {
            ProcessingOrderHost.MachineSlot waiting = slots.get(0);
            shownX = waiting.x;
            shownY = waiting.y;
            shownZ = waiting.z;
            host.progress(
                waiting.x,
                waiting.y,
                waiting.z,
                false,
                ProcessingEngine.Status.WAITING_MACHINE.name(),
                Localized.key("scc_processing.msg.waiting_machine"),
                lastDelivered,
                lastTarget,
                0L,
                0L);
        }
        if (engine.isActive()) {
            return;
        }
        clearProgress(host);
        lastDelivered = engine.delivered();
        lastTarget = engine.targetAmount();
        if (cancelRequested || engine.status() == ProcessingEngine.Status.CANCELLED) {
            message = Localized.key("scc_processing.msg.cancelled");
            startReturn(host, State.CANCELLED);
            return;
        }
        if (engine.isSucceeded()) {
            engine.reset();
            stepIndex++;
            if (stepIndex >= steps.size()) {
                complete(host);
            }
            return;
        }
        fail(
            host,
            engine.message() == null || engine.message()
                .isEmpty() ? Localized.key("scc_processing.msg.machine_step_failed", engine.status())
                    : engine.message());
    }

    private void clearProgress(ProcessingOrderHost host) {
        if (activeX != Integer.MIN_VALUE || activeY != Integer.MIN_VALUE || activeZ != Integer.MIN_VALUE) {
            host.clearProgress(activeX, activeY, activeZ);
        }
        activeX = Integer.MIN_VALUE;
        activeY = Integer.MIN_VALUE;
        activeZ = Integer.MIN_VALUE;
    }

    private void complete(ProcessingOrderHost host) {
        engine.reset();
        message = "";
        startReturn(host, State.DONE);
    }

    private void fail(ProcessingOrderHost host, String reason) {
        message = reason == null ? "" : reason;
        engine.reset();
        startReturn(host, State.FAILED);
    }

    private void startReturn(ProcessingOrderHost host, State finalState) {
        if (finalState == State.DONE && cancelRequested) {
            finalState = State.CANCELLED;
        }
        returnState = finalState;
        state = State.RETURNING;
        clearProgress(host);
        flush(host);
    }

    private void flush(ProcessingOrderHost host) {
        clearProgress(host);
        if (stock.isEmpty()) {
            state = returnState;
            return;
        }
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
                    left = stack;
                }
                long moved = chunk - (left == null ? 0 : Math.max(0, left.stackSize));
                if (moved <= 0L) {
                    break;
                }
                stock.take(entry.getKey(), moved);
                remaining -= moved;
            }
        }
        if (stock.isEmpty()) {
            state = returnState;
        }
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
        NBTTagList list = new NBTTagList();
        for (Step step : steps) {
            list.appendTag(step.writeToNBT());
        }
        tag.setTag("steps", list);
        tag.setInteger("stepIndex", stepIndex);
        tag.setString("state", state.name());
        tag.setString("returnState", returnState.name());
        tag.setBoolean("cancelRequested", cancelRequested);
        tag.setString("message", message == null ? "" : message);
        tag.setTag("initialTake", RecipeNbt.writeMap(initialTake));
        tag.setTag("stock", stock.writeToNBT());
        tag.setTag("engine", engine.writeToNBT());
        tag.setInteger("activeX", activeX);
        tag.setInteger("activeY", activeY);
        tag.setInteger("activeZ", activeZ);
        tag.setLong("lastDelivered", lastDelivered);
        tag.setLong("lastTarget", lastTarget);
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
        ProcessingEngine engine = new ProcessingEngine(stock);
        engine.readFromNBT(tag.getCompoundTag("engine"));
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
            engine);
        job.stepIndex = Math.max(0, Math.min(steps.size(), tag.getInteger("stepIndex")));
        try {
            job.state = State.valueOf(tag.getString("state"));
        } catch (RuntimeException ignored) {
            job.state = State.RUNNING;
        }
        try {
            job.returnState = State.valueOf(tag.getString("returnState"));
        } catch (RuntimeException ignored) {
            job.returnState = State.DONE;
        }
        job.cancelRequested = tag.getBoolean("cancelRequested");
        job.message = tag.getString("message");
        job.activeX = tag.getInteger("activeX");
        job.activeY = tag.getInteger("activeY");
        job.activeZ = tag.getInteger("activeZ");
        job.lastDelivered = tag.getLong("lastDelivered");
        job.lastTarget = tag.getLong("lastTarget");
        return job;
    }
}
