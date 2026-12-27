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
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

/**
 * One order plan assigned to a crafter. Progress is measured in crafts over the plan's steps;
 * the plan's net item/fluid deltas are applied atomically when the last craft is done, so no
 * item ever sits half-consumed in the crafter.
 */
public final class CrafterJob {

    public static final int RETRY_TICKS = 20;

    private final long owner;
    private final String playerName;
    private final ItemKey resultKey;
    private final int amount;
    private final Map<ItemKey, Long> taken;
    private final Map<ItemKey, Long> left;
    private final Map<FluidKey, Long> fluids;
    private final long[] stepCrafts;
    private long remaining;
    private long total;
    private long done;
    private int stepIndex;
    private transient long stepStart;
    private String status = "";
    private int retry;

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
        this.stepCrafts = new long[Math.max(
            1,
            plan.getSteps()
                .size())];
        long sum = 0L;
        for (int i = 0; i < plan.getSteps()
            .size(); i++) {
            CraftStep step = plan.getSteps()
                .get(i);
            long times = Math.max(0L, step.getTimes());
            stepCrafts[i] = times;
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
        NBTTagList steps = new NBTTagList();
        for (long count : stepCrafts) {
            NBTTagCompound value = new NBTTagCompound();
            value.setLong("n", count);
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
        return new CrafterJob(
            tag.getLong("Owner"),
            tag.getString("Player"),
            result,
            Math.max(0, tag.getInteger("Amount")),
            readKeyMap(tag.getTagList("Taken", 10), "Item", "n"),
            readKeyMap(tag.getTagList("Left", 10), "Item", "n"),
            readFluidMap(tag.getTagList("Fluids", 10)),
            steps,
            remaining,
            total,
            done,
            tag.getString("Status"),
            Math.max(0, tag.getInteger("Retry")));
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
