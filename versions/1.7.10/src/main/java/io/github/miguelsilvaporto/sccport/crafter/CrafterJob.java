/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Crafting job held by a Calculation Crafter, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/CalculationCrafterBlockEntity.java (Job, craftOnce, NBT) and
 * network/CraftJob.java delegate accounting. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.crafter;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

import io.github.miguelsilvaporto.sccport.craft.CraftExecutor;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.ExecutionResult;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.processing.RecipeNbt;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

/**
 * One order plan assigned to a crafter. Progress is measured in crafts over the plan's steps;
 * the plan's net item/fluid deltas are applied atomically when the last craft is done, so no
 * item ever sits half-consumed in the crafter.
 */
public final class CrafterJob {

    /** The original retries a failed craft on the next tick; there is no retry pause between runs. */
    public static final int RETRY_TICKS = 0;

    private final long owner;
    private final String playerName;
    private final ItemKey resultKey;
    private final int amount;
    private final Map<ItemKey, Long> taken;
    private final Map<ItemKey, Long> left;
    private final Map<FluidKey, Long> fluids;
    private final long[] stepCrafts;
    private ItemKey[] stepOutputs;
    private int[] stepOutputCounts;
    private String[] stepTypes;
    private Map<ItemKey, Long>[] stepInputs;
    private long remaining;
    private long total;
    private long done;
    private int stepIndex;
    private transient long stepStart;
    private String status = "";
    private int retry;
    private boolean paused;
    private long born;
    private String playerId = "";
    private String origin = "order";
    private String rule = "";
    private boolean quiet;

    public CrafterJob(long owner, String playerName, CraftPlan plan) {
        if (plan == null || !plan.isPossible()) {
            throw new IllegalArgumentException("an executable plan is required");
        }
        this.owner = owner;
        this.playerName = playerName == null ? "" : playerName;
        this.resultKey = plan.getTargetKey();
        if (this.resultKey == null) {
            throw new IllegalArgumentException("target key");
        }
        this.amount = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, plan.getTargetAmount()));
        this.taken = copy(plan.getItemsTaken());
        this.left = copy(plan.getItemsLeft());
        this.fluids = copyFluids(plan.getFluidUsed());
        int count = Math.max(
            1,
            plan.getSteps()
                .size());
        this.stepCrafts = new long[count];
        this.stepOutputs = new ItemKey[count];
        this.stepOutputCounts = new int[count];
        this.stepTypes = new String[count];
        this.stepInputs = new Map[count];
        long sum = 0L;
        for (int i = 0; i < plan.getSteps()
            .size(); i++) {
            CraftStep step = plan.getSteps()
                .get(i);
            long times = Math.max(0L, step.getTimes());
            stepCrafts[i] = times;
            this.stepOutputs[i] = step.getRecipe() == null ? null
                : step.getRecipe()
                    .getOutputKey();
            this.stepOutputCounts[i] = Math.max(
                1,
                step.getRecipe() == null ? 1
                    : step.getRecipe()
                        .getOutputCount());
            this.stepTypes[i] = step.getRecipe() != null && step.getRecipe()
                .isMachineRecipe() ? step.getRecipe()
                    .getMachineType() : "minecraft:crafting";
            Map<ItemKey, Long> perRun = new LinkedHashMap<ItemKey, Long>();
            if (step.getItemsUsed() != null) {
                for (Map.Entry<ItemKey, Long> entry : step.getItemsUsed()
                    .entrySet()) {
                    if (entry.getKey() == null || entry.getValue() == null) {
                        continue;
                    }
                    long value = entry.getValue()
                        .longValue();
                    if (value > 0L) {
                        long each = times > 0L ? (value + times - 1L) / times : value;
                        perRun.put(entry.getKey(), Long.valueOf(Math.max(1L, each)));
                    }
                }
            }
            this.stepInputs[i] = perRun;
            try {
                sum = Math.addExact(sum, times);
            } catch (ArithmeticException overflow) {
                sum = Long.MAX_VALUE;
            }
        }
        if (plan.getSteps()
            .isEmpty()) {
            stepCrafts[0] = 1L;
            sum = 1L;
        }
        if (sum <= 0L) {
            stepCrafts[0] = 1L;
            sum = 1L;
        }
        this.total = sum;
        this.remaining = sum;
        this.done = 0L;
        this.stepIndex = 0;
        this.stepStart = 0L;
        this.fillStepDefaults();
    }

    private void fillStepDefaults() {
        int count = this.stepCrafts.length;
        if (this.stepOutputs == null || this.stepOutputs.length != count) {
            this.stepOutputs = new ItemKey[count];
        }
        if (this.stepOutputCounts == null || this.stepOutputCounts.length != count) {
            this.stepOutputCounts = new int[count];
        }
        if (this.stepTypes == null || this.stepTypes.length != count) {
            this.stepTypes = new String[count];
        }
        if (this.stepInputs == null || this.stepInputs.length != count) {
            this.stepInputs = new Map[count];
        }
        for (int i = 0; i < count; i++) {
            if (this.stepOutputs[i] == null && i == count - 1) {
                this.stepOutputs[i] = this.resultKey;
            }
            if (this.stepOutputCounts[i] <= 0) {
                this.stepOutputCounts[i] = Math.max(1, this.amount);
            }
            if (this.stepTypes[i] == null || this.stepTypes[i].isEmpty()) {
                this.stepTypes[i] = "minecraft:crafting";
            }
            if (this.stepInputs[i] == null) {
                this.stepInputs[i] = new LinkedHashMap<ItemKey, Long>();
            }
        }
    }

    private CrafterJob(long owner, String playerName, ItemKey resultKey, int amount, Map<ItemKey, Long> taken,
        Map<ItemKey, Long> left, Map<FluidKey, Long> fluids, long[] stepCrafts, long remaining, long total, long done,
        String status, int retry) {
        this.owner = owner;
        this.playerName = playerName == null ? "" : playerName;
        this.resultKey = resultKey;
        this.amount = amount;
        this.taken = taken;
        this.left = left;
        this.fluids = fluids;
        this.stepCrafts = stepCrafts;
        this.remaining = remaining;
        this.total = total;
        this.done = done;
        this.status = status == null ? "" : status;
        this.retry = retry;
        syncStep();
    }

    private static Map<ItemKey, Long> copy(Map<ItemKey, Long> source) {
        Map<ItemKey, Long> map = new LinkedHashMap<ItemKey, Long>();
        if (source != null) {
            for (Map.Entry<ItemKey, Long> entry : source.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null
                    && entry.getValue()
                        .longValue() > 0L) {
                    map.put(
                        entry.getKey(),
                        Long.valueOf(
                            entry.getValue()
                                .longValue()));
                }
            }
        }
        return map;
    }

    private static Map<FluidKey, Long> copyFluids(Map<FluidKey, Long> source) {
        Map<FluidKey, Long> map = new LinkedHashMap<FluidKey, Long>();
        if (source != null) {
            for (Map.Entry<FluidKey, Long> entry : source.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null
                    && entry.getValue()
                        .longValue() > 0L) {
                    map.put(
                        entry.getKey(),
                        Long.valueOf(
                            entry.getValue()
                                .longValue()));
                }
            }
        }
        return map;
    }

    public long owner() {
        return owner;
    }

    public String playerName() {
        return playerName;
    }

    public String playerId() {
        return playerId == null ? "" : playerId;
    }

    public void setPlayerId(String value) {
        playerId = value == null ? "" : value;
    }

    public String origin() {
        return origin == null || origin.isEmpty() ? "order" : origin;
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

    public boolean quiet() {
        return quiet;
    }

    public void setQuiet(boolean value) {
        quiet = value;
    }

    public ItemKey resultKey() {
        return resultKey;
    }

    public int amount() {
        return amount;
    }

    public long remaining() {
        return remaining;
    }

    public long total() {
        return total;
    }

    public long done() {
        return done;
    }

    public int stepIndex() {
        return stepIndex;
    }

    public int stepCount() {
        return stepCrafts.length;
    }

    public boolean isPaused() {
        return paused;
    }

    public long born() {
        return born;
    }

    public void setBorn(long value) {
        born = value;
    }

    public boolean setPaused(boolean value) {
        if (paused == value || remaining <= 0L) {
            return false;
        }
        paused = value;
        return true;
    }

    public long stepCrafts(int index) {
        return index >= 0 && index < stepCrafts.length ? stepCrafts[index] : 0L;
    }

    public ItemKey stepOutput(int index) {
        return stepOutputs != null && index >= 0 && index < stepOutputs.length ? stepOutputs[index] : null;
    }

    public int stepOutputCount(int index) {
        return stepOutputCounts != null && index >= 0 && index < stepOutputCounts.length ? stepOutputCounts[index] : 1;
    }

    public String stepType(int index) {
        return stepTypes != null && index >= 0 && index < stepTypes.length && stepTypes[index] != null
            ? stepTypes[index]
            : "minecraft:crafting";
    }

    public Map<ItemKey, Long> stepInputs(int index) {
        return stepInputs != null && index >= 0 && index < stepInputs.length && stepInputs[index] != null
            ? stepInputs[index]
            : java.util.Collections.<ItemKey, Long>emptyMap();
    }

    /** Runs already completed of the step at {@code index}. */
    public long stepDone(int index) {
        if (index < 0 || index >= stepCrafts.length) {
            return 0L;
        }
        long before = 0L;
        for (int i = 0; i < index; i++) {
            before += stepCrafts[i];
        }
        if (index < stepIndex) {
            return stepCrafts[index];
        }
        if (index > stepIndex) {
            return 0L;
        }
        return Math.max(0L, Math.min(stepCrafts[index], done - before));
    }

    /** Current display status, using the original reason names. */
    public String stateKey() {
        if (paused) {
            return "paused";
        }
        return status == null || status.isEmpty() ? "crafting" : status;
    }

    /** Estimated ticks left at the given tier speed and slot count, or -1 when paused. */
    public long estimatedTicks(int speed, int parallelJobs) {
        if (paused || remaining <= 0L) {
            return paused ? -1L : 0L;
        }
        long slots = Math.max(1, parallelJobs);
        long ticks = ((remaining + slots - 1L) / slots) * Math.max(1, speed);
        return ticks > 0L ? ticks : 0L;
    }

    public String status() {
        return status;
    }

    public void setStatus(String value) {
        status = value == null ? "" : value;
    }

    public int retry() {
        return retry;
    }

    public void setRetry(int value) {
        retry = Math.max(0, value);
    }

    public boolean needsRetryTick() {
        return remaining <= 0L && retry > 0;
    }

    public void countRetryDown() {
        if (retry > 0) {
            retry--;
        }
    }

    public boolean waitingForSpaceOrStock() {
        return remaining <= 0L && retry == 0;
    }

    public Map<ItemKey, Long> taken() {
        return taken;
    }

    public Map<ItemKey, Long> left() {
        return left;
    }

    public Map<FluidKey, Long> fluids() {
        return fluids;
    }

    /** Advances progress by {@code crafts} without touching storage. */
    public void advance(long crafts) {
        if (crafts <= 0L) {
            return;
        }
        long step = Math.min(crafts, remaining);
        if (step <= 0L) {
            return;
        }
        remaining -= step;
        done += step;
        while (stepIndex < stepCrafts.length - 1 && done >= stepStart + stepCrafts[stepIndex]) {
            stepStart += stepCrafts[stepIndex];
            stepIndex++;
        }
    }

    private void syncStep() {
        long before = 0L;
        int index = 0;
        while (index < stepCrafts.length - 1 && done >= before + stepCrafts[index]) {
            before += stepCrafts[index];
            index++;
        }
        stepIndex = index;
        stepStart = before;
    }

    /** Net plan deltas for the atomic execution at the end of the job. */
    public CraftPlan toPlan() {
        return CraftPlan.deltas(resultKey, amount, taken, left, fluids);
    }

    /**
     * Applies the stored plan to a store and fluid store, all or nothing. Updates the status and
     * retry delay on failure; the caller removes the job on success.
     */
    public ExecutionResult execute(ItemStore items, FluidStore flush) {
        ExecutionResult result = CraftExecutor.execute(toPlan(), items, flush == null ? FluidStore.empty() : flush);
        if (result.isSuccess()) {
            status = "";
            retry = 0;
        } else {
            status = statusFor(result.getReason());
            retry = RETRY_TICKS;
        }
        return result;
    }

    public static String statusFor(String reason) {
        String text = reason == null ? "" : reason;
        if (text.contains("scc.craft.msg.no_space_item") || text.contains("no space")) {
            return "storagefull";
        }
        if (text.contains("missing")) {
            return "missing";
        }
        return "failed";
    }

    public CrafterJobView view() {
        return new CrafterJobView(
            resultKey.toStack(1),
            amount,
            remaining,
            total,
            done,
            stepIndex,
            stepCrafts.length,
            status,
            owner);
    }

    // ---------------------------------------------------------------------------------------------
    // NBT
    // ---------------------------------------------------------------------------------------------

    public void writeToNBT(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        tag.setLong("Owner", owner);
        tag.setString("Player", playerName);
        NBTTagCompound resultTag = new NBTTagCompound();
        resultKey.toStack(1)
            .writeToNBT(resultTag);
        tag.setTag("Target", resultTag);
        tag.setInteger("Amount", amount);
        tag.setLong("Remaining", remaining);
        tag.setLong("Total", total);
        tag.setLong("Done", done);
        tag.setString("Status", status);
        tag.setInteger("Retry", retry);
        tag.setBoolean("Paused", paused);
        tag.setLong("Born", born);
        tag.setString("PlayerId", playerId == null ? "" : playerId);
        tag.setString("Origin", origin());
        tag.setString("Rule", rule());
        tag.setBoolean("Quiet", quiet);
        NBTTagList steps = new NBTTagList();
        for (int i = 0; i < stepCrafts.length; i++) {
            NBTTagCompound value = new NBTTagCompound();
            value.setLong("n", stepCrafts[i]);
            ItemKey output = stepOutput(i);
            if (output != null) {
                value.setTag("o", RecipeNbt.writeKey(output));
            }
            value.setInteger("c", stepOutputCount(i));
            value.setString("t", stepType(i));
            NBTTagCompound input = new NBTTagCompound();
            Map<ItemKey, Long> perRun = stepInputs(i);
            if (perRun != null && !perRun.isEmpty()) {
                input = RecipeNbt.writeMap(perRun);
            }
            value.setTag("i", input);
            steps.appendTag(value);
        }
        tag.setTag("StepCrafts", steps);
        tag.setTag("Taken", writeKeyMap(taken));
        tag.setTag("Left", writeKeyMap(left));
        tag.setTag("Fluids", writeFluidMap(fluids));
    }

    public static CrafterJob readFromNBT(NBTTagCompound tag) {
        if (tag == null || !tag.hasKey("Target", 10)) {
            return null;
        }
        ItemStack targetStack = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Target"));
        ItemKey result = ItemKey.of(targetStack);
        if (result == null) {
            return null;
        }
        NBTTagList stepsTag = tag.getTagList("StepCrafts", 10);
        long[] steps = new long[Math.max(1, stepsTag.tagCount())];
        for (int i = 0; i < stepsTag.tagCount(); i++) {
            steps[i] = Math.max(
                0L,
                stepsTag.getCompoundTagAt(i)
                    .getLong("n"));
        }
        if (steps.length == 0) {
            steps[0] = 1L;
        }
        long total = Math.max(1L, tag.getLong("Total"));
        long remaining = Math.max(0L, tag.getLong("Remaining"));
        long done = Math.max(0L, tag.getLong("Done"));
        long[] counts = new long[Math.max(1, stepsTag.tagCount())];
        ItemKey[] outputs = new ItemKey[counts.length];
        int[] outputCounts = new int[counts.length];
        String[] types = new String[counts.length];
        Map<ItemKey, Long>[] inputs = new Map[counts.length];
        for (int i = 0; i < stepsTag.tagCount() && i < 64; i++) {
            NBTTagCompound row = stepsTag.getCompoundTagAt(i);
            counts[i] = Math.max(0L, row.getLong("n"));
            if (row.hasKey("o", 10)) {
                outputs[i] = RecipeNbt.readKey(row.getCompoundTag("o"));
            }
            outputCounts[i] = Math.max(1, row.getInteger("c"));
            types[i] = row.hasKey("t") ? row.getString("t") : "";
            inputs[i] = row.hasKey("i", 10) ? RecipeNbt.readMap(row.getCompoundTag("i")) : null;
        }
        CrafterJob job = new CrafterJob(
            tag.getLong("Owner"),
            tag.getString("Player"),
            result,
            Math.max(0, tag.getInteger("Amount")),
            readKeyMap(tag.getTagList("Taken", 10), "Item", "n"),
            readKeyMap(tag.getTagList("Left", 10), "Item", "n"),
            readFluidMap(tag.getTagList("Fluids", 10)),
            counts,
            remaining,
            total,
            done,
            tag.getString("Status"),
            Math.max(0, tag.getInteger("Retry")));
        job.paused = tag.getBoolean("Paused");
        job.born = tag.getLong("Born");
        job.playerId = tag.hasKey("PlayerId") ? tag.getString("PlayerId") : "";
        job.origin = tag.hasKey("Origin") ? tag.getString("Origin") : "order";
        job.rule = tag.hasKey("Rule") ? tag.getString("Rule") : "";
        job.quiet = tag.getBoolean("Quiet");
        job.stepOutputs = outputs;
        job.stepOutputCounts = outputCounts;
        job.stepTypes = types;
        job.stepInputs = inputs;
        job.fillStepDefaults();
        return job;
    }

    private static NBTTagList writeKeyMap(Map<ItemKey, Long> map) {
        NBTTagList list = new NBTTagList();
        for (Map.Entry<ItemKey, Long> entry : map.entrySet()) {
            NBTTagCompound row = new NBTTagCompound();
            NBTTagCompound stack = new NBTTagCompound();
            entry.getKey()
                .toStack(1)
                .writeToNBT(stack);
            row.setTag("Item", stack);
            row.setLong(
                "n",
                entry.getValue()
                    .longValue());
            list.appendTag(row);
        }
        return list;
    }

    private static Map<ItemKey, Long> readKeyMap(NBTTagList list, String stackKey, String countKey) {
        Map<ItemKey, Long> map = new LinkedHashMap<ItemKey, Long>();
        if (list == null) {
            return map;
        }
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound row = list.getCompoundTagAt(i);
            if (!row.hasKey(stackKey, 10)) {
                continue;
            }
            ItemStack stack = ItemStack.loadItemStackFromNBT(row.getCompoundTag(stackKey));
            ItemKey key = ItemKey.of(stack);
            long count = row.getLong(countKey);
            if (key != null && count > 0L) {
                map.put(key, Long.valueOf(count));
            }
        }
        return map;
    }

    private static NBTTagList writeFluidMap(Map<FluidKey, Long> map) {
        NBTTagList list = new NBTTagList();
        for (Map.Entry<FluidKey, Long> entry : map.entrySet()) {
            FluidKey key = entry.getKey();
            String name = null;
            try {
                name = FluidRegistry.getFluidName(key.getFluid());
            } catch (Throwable ignored) {
                name = key.getFluid() == null ? null
                    : key.getFluid()
                        .getName();
            }
            if (name == null || name.isEmpty()) {
                continue;
            }
            NBTTagCompound row = new NBTTagCompound();
            row.setString("Fluid", name);
            NBTTagCompound fluidTag = key.getTag();
            if (fluidTag != null) {
                row.setTag("Tag", fluidTag);
            }
            row.setLong(
                "n",
                entry.getValue()
                    .longValue());
            list.appendTag(row);
        }
        return list;
    }

    private static Map<FluidKey, Long> readFluidMap(NBTTagList list) {
        Map<FluidKey, Long> map = new LinkedHashMap<FluidKey, Long>();
        if (list == null) {
            return map;
        }
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound row = list.getCompoundTagAt(i);
            String name = row.getString("Fluid");
            if (name == null || name.isEmpty()) {
                continue;
            }
            Fluid fluid;
            try {
                fluid = FluidRegistry.getFluid(name);
            } catch (Throwable ignored) {
                fluid = null;
            }
            long count = row.getLong("n");
            if (fluid != null && count > 0L) {
                NBTTagCompound fluidTag = row.hasKey("Tag", 10) ? row.getCompoundTag("Tag") : null;
                map.put(FluidKey.of(fluid, fluidTag), Long.valueOf(count));
            }
        }
        return map;
    }
}
