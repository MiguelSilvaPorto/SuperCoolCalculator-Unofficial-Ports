/*
 * Part of Super Cool Calculator (Unofficial Port).
 * One common read-only catalog of every job on a network: persistent processing orders,
 * Calculation Crafter jobs and transient planner/order activities.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.jobs;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.crafter.CrafterJob;
import io.github.miguelsilvaporto.sccport.crafter.CrafterNetwork;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter;
import io.github.miguelsilvaporto.sccport.order.OrderQueue;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrderJob;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;
import io.github.miguelsilvaporto.sccport.processing.WorldOrderHost;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Builds the common job view from the engines that run jobs; it never runs a job itself. */
public final class JobCatalog {

    private JobCatalog() {}

    public static List<JobView> list(World world, NetworkView view) {
        return list(world, view, false);
    }

    public static List<JobView> list(World world, NetworkView view, boolean detail) {
        if (world == null || world.isRemote) {
            return Collections.emptyList();
        }
        List<JobView> result = new ArrayList<JobView>();
        String networkKey = WorldOrderHost.networkKeyOf(view);
        long now = world.getTotalWorldTime();
        for (ProcessingOrderJob job : ProcessingOrders.jobs(world)) {
            if (!matchesProcessing(world, view, networkKey, job)) {
                continue;
            }
            result.add(processing(world, view, job, networkKey, detail));
        }
        List<TileEntityCalculationCrafter> crafters;
        try {
            crafters = CrafterNetwork.crafters(world, view);
        } catch (RuntimeException e) {
            crafters = Collections.emptyList();
        }
        for (TileEntityCalculationCrafter tile : crafters) {
            if (tile == null) {
                continue;
            }
            for (CrafterJob job : tile.rawJobs()) {
                if (job != null) {
                    result.add(crafter(world, view, tile, job, networkKey, detail));
                }
            }
        }
        for (OrderQueue.Entry entry : OrderQueue.entries(world)) {
            if (entry != null && entry.matches(world, view)) {
                result.add(entry.view(world, view, detail));
            }
        }
        for (JobActivity.Entry entry : JobActivity.list(world)) {
            if (entry != null && entry.target != null && matchesKey(entry.networkKey, networkKey)) {
                result.add(entry.view());
            }
        }
        int position = 0;
        for (JobView job : result) {
            if (job != null && job.queued) {
                job.queuePosition = ++position;
            }
        }
        return result;
    }

    public static JobView find(World world, NetworkView view, JobSource source, long id) {
        if (world == null || world.isRemote || source == null || id <= 0L) {
            return null;
        }
        String networkKey = WorldOrderHost.networkKeyOf(view);
        OrderQueue.Entry queued = OrderQueue.find(world, id);
        if (queued != null && queued.matches(world, view)) {
            if (source == JobSource.PROCESSING || source == JobSource.CRAFTER) {
                return queued.view(world, view, true);
            }
        }
        if (source == JobSource.PROCESSING) {
            ProcessingOrderJob job = ProcessingOrders.byId(world, id);
            if (job == null || !matchesProcessing(world, view, networkKey, job)) {
                return null;
            }
            return processing(world, view, job, networkKey, true);
        }
        if (source == JobSource.CRAFTER) {
            List<TileEntityCalculationCrafter> crafters;
            try {
                crafters = CrafterNetwork.crafters(world, view);
            } catch (RuntimeException e) {
                crafters = Collections.emptyList();
            }
            for (TileEntityCalculationCrafter tile : crafters) {
                if (tile == null) {
                    continue;
                }
                CrafterJob job = tile.findJob(id);
                if (job != null) {
                    return crafter(world, view, tile, job, networkKey, true);
                }
            }
            return null;
        }
        JobActivity.Entry entry = JobActivity.find(world, id);
        if (entry == null || entry.target == null || !matchesKey(entry.networkKey, networkKey)) {
            return null;
        }
        return entry.view();
    }

    private static boolean matchesKey(String jobKey, String networkKey) {
        if (networkKey == null || networkKey.isEmpty() || jobKey == null || jobKey.isEmpty()) {
            return true;
        }
        return networkKey.equals(jobKey);
    }

    private static boolean matchesProcessing(World world, NetworkView view, String networkKey, ProcessingOrderJob job) {
        if (job == null) {
            return false;
        }
        String key = job.networkKeyView();
        if (networkKey != null && !networkKey.isEmpty() && key != null && !key.isEmpty()) {
            if (networkKey.equals(key)) {
                return true;
            }
        }
        if (view != null && view.hasSite(world, job.anchorX(), job.anchorY(), job.anchorZ())) {
            return true;
        }
        return networkKey == null || networkKey.isEmpty();
    }

    private static String dimension(World world) {
        return world == null || world.provider == null ? "" : String.valueOf(world.provider.dimensionId);
    }

    private static String blockName(TileEntityCalculationCrafter tile) {
        if (tile == null || tile.getWorldObj() == null) {
            return "scc:calculation_crafter";
        }
        try {
            Block block = tile.getBlockType();
            if (block == null) {
                return "scc:calculation_crafter";
            }
            Object name = Block.blockRegistry.getNameForObject(block);
            return name == null ? "scc:calculation_crafter" : String.valueOf(name);
        } catch (Throwable ignored) {
            return "scc:calculation_crafter";
        }
    }

    private static String clean(String value) {
        return value == null ? ""
            : value.replace('|', '/')
                .replace('\n', ' ')
                .replace('\r', ' ');
    }

    private static String etaFromTicks(long ticks, String blockedReason) {
        if (blockedReason != null && !blockedReason.isEmpty()) {
            return "w|" + blockedReason;
        }
        if (ticks < 0L) {
            return "?";
        }
        if (ticks <= 0L) {
            return "0";
        }
        long seconds = (ticks + 19L) / 20L;
        long step = seconds < 60L ? 5L : (seconds < 600L ? 15L : (seconds < 3600L ? 60L : 300L));
        long rounded = (seconds + step - 1L) / step * step;
        return String.valueOf(rounded);
    }

    private static boolean isBlockedState(String state) {
        return "missing".equals(state) || "nomachine".equals(state)
            || "nocrafter".equals(state)
            || "machinefull".equals(state)
            || "storagefull".equals(state)
            || "locked".equals(state)
            || "failed".equals(state)
            || "cancelling".equals(state)
            || "returning".equals(state);
    }

    private static String engineStatus(String status) {
        if (status == null || status.isEmpty() || "IDLE".equals(status)) {
            return "";
        }
        if (status.startsWith("WAITING_OUTPUT_FULL") || status.startsWith("MACHINE_FULL")
            || status.startsWith("STORAGE_FULL")) {
            return "storagefull";
        }
        if (status.startsWith("WAITING_POWER") || status.startsWith("WAITING_VOLTAGE")) {
            return "nopower";
        }
        if (status.startsWith("WAITING_REDSTONE")) {
            return "redstonewait";
        }
        if (status.startsWith("WAITING_MACHINE") || status.startsWith("WAITING_BUSY")
            || status.startsWith("WAITING_STALLED")
            || status.startsWith("WAITING_FOREIGN")
            || status.startsWith("WAITING_MAINTENANCE")
            || status.startsWith("WAITING_OUTPUT")) {
            return "locked";
        }
        if (status.startsWith("FAILED")) {
            return "failed";
        }
        return "processing";
    }

    private static String processingState(ProcessingOrderJob job, int current, List<JobView.Missing> missing) {
        if (job.isQueued()) {
            return "queued";
        }
        if (job.isPaused()) {
            return "paused";
        }
        ProcessingOrderJob.State state = job.state();
        if (state == ProcessingOrderJob.State.DONE) {
            return "done";
        }
        if (state == ProcessingOrderJob.State.CANCELLED) {
            return "cancelled";
        }
        if (state == ProcessingOrderJob.State.FAILED) {
            return "failed";
        }
        if (state == ProcessingOrderJob.State.RETURNING) {
            return "returning";
        }
        if (job.isCancelling()) {
            return "cancelling";
        }
        if (job.isAborting()) {
            return "failed";
        }
        if (missing != null && !missing.isEmpty()) {
            return "missing";
        }
        if (current < 0 || current >= job.steps()
            .size()) {
            return "start";
        }
        String result = "";
        for (ProcessingOrderJob.MachineUseView use : job.machineUses()) {
            String mapped = engineStatus(use == null ? null : use.status);
            if (mapped.isEmpty()) {
                continue;
            }
            if (result.isEmpty() || "processing".equals(result)) {
                result = mapped;
            }
        }
        if (!result.isEmpty()) {
            return result;
        }
        ProcessingOrderJob.Step step = job.steps()
            .get(current);
        return step.machine ? "nomachine" : job.waitsForCrafter() ? "nocrafter" : "processing";
    }

    private static List<JobView.Missing> missingFor(ProcessingOrderJob job, NetworkView view, int stepIndex, int cap) {
        if (stepIndex < 0 || stepIndex >= job.steps()
            .size()) {
            return Collections.emptyList();
        }
        ProcessingOrderJob.Step step = job.steps()
            .get(stepIndex);
        Map<ItemKey, Long> inputs = step.reportPerRunInputs();
        if (inputs == null || inputs.isEmpty()) {
            return Collections.emptyList();
        }
        List<JobView.Missing> result = new ArrayList<JobView.Missing>();
        for (Map.Entry<ItemKey, Long> entry : inputs.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            long need = entry.getValue()
                .longValue();
            if (need <= 0L) {
                continue;
            }
            long have = job.stock()
                .count(entry.getKey()) + (view == null ? 0L : view.count(entry.getKey()));
            if (have < need) {
                result.add(new JobView.Missing(entry.getKey(), need, Math.max(0L, have)));
                if (result.size() >= cap) {
                    break;
                }
            }
        }
        return result;
    }

    private static int machineLage(String status, boolean paused, String jobState) {
        if (paused) {
            return 8;
        }
        if (status != null && !status.isEmpty()) {
            if (status.contains("OUTPUT_FULL") || status.contains("MACHINE_FULL") || status.contains("STORAGE_FULL")) {
                return 7;
            }
            if (status.contains("WAITING_MACHINE") || status.contains("WAITING_REDSTONE")) {
                return 6;
            }
            if (status.contains("WAITING_POWER") || status.contains("WAITING_VOLTAGE")) {
                return 5;
            }
            if (status.startsWith("FAILED")) {
                return 2;
            }
            if ("IDLE".equals(status)) {
                return 9;
            }
            return 1;
        }
        if ("missing".equals(jobState)) {
            return 5;
        }
        if ("storagefull".equals(jobState)) {
            return 7;
        }
        if ("locked".equals(jobState) || "nomachine".equals(jobState)) {
            return 2;
        }
        return 9;
    }

    public static JobView processingView(World world, NetworkView view, ProcessingOrderJob job) {
        return processing(world, view, job, WorldOrderHost.networkKeyOf(view), true);
    }

    public static JobView crafterView(World world, NetworkView view, TileEntityCalculationCrafter tile,
        CrafterJob job) {
        return crafter(world, view, tile, job, WorldOrderHost.networkKeyOf(view), true);
    }

    private static JobView processing(World world, NetworkView view, ProcessingOrderJob job, String networkKey,
        boolean detail) {
        JobView result = new JobView();
        result.id = job.id();
        result.source = JobSource.PROCESSING;
        result.origin = job.origin();
        result.target = job.target();
        result.amount = job.amount();
        result.owner = clean(job.playerName());
        result.born = job.born();
        result.paused = job.isPaused();
        result.queued = job.isQueued();
        result.anchorX = job.anchorX();
        result.anchorY = job.anchorY();
        result.anchorZ = job.anchorZ();
        result.networkKey = job.networkKeyView();
        result.online = true;
        result.speedPercent = 0;

        int stepCount = job.steps()
            .size();
        int current = job.isQueued() || job.isPaused() ? (job.isQueued() ? -1 : job.stepIndex()) : job.stepIndex();
        List<JobView.Missing> currentMissing = current >= 0 ? missingFor(job, view, current, 8)
            : Collections.<JobView.Missing>emptyList();
        result.state = processingState(job, current, currentMissing);
        result.missing = currentMissing;
        result.stepIndex = current;
        result.stepCount = stepCount;
        if (current >= 0 && current < stepCount) {
            ProcessingOrderJob.Step step = job.steps()
                .get(current);
            result.stepItem = step.output;
            result.stepOutputCount = Math.max(1, step.outputCount);
            result.stepCrafts = step.times;
            result.stepDone = Math.min(step.times, job.stepRunsDone(current));
            result.stepType = step.machine ? clean(step.machineType) : "minecraft:crafting";
        }
        result.hint = clean(job.waitText());
        if ("paused".equals(result.state)) {
            result.eta = "w|paused";
        } else if ("queued".equals(result.state)) {
            result.eta = "w|queued";
        } else if ("returning".equals(result.state) || "cancelling".equals(result.state)) {
            result.eta = "w|" + result.state;
        } else if (isBlockedState(result.state)) {
            result.eta = "w|" + result.state;
        } else {
            result.eta = etaFromTicks(job.estimatedTicksRemaining(), null);
        }
        List<ProcessingOrderJob.MachineUseView> uses = job.machineUses();
        if (!uses.isEmpty() && uses.get(0) != null) {
            result.machine = clean(
                uses.get(0).machineName == null || uses.get(0).machineName.isEmpty() ? uses.get(0).machineId
                    : uses.get(0).machineName);
        }
        if (!detail) {
            return result;
        }
        String dim = dimension(world);
        List<JobView.Step> stepViews = new ArrayList<JobView.Step>(Math.min(200, stepCount));
        for (int i = 0; i < stepCount && i < 200; i++) {
            ProcessingOrderJob.Step step = job.steps()
                .get(i);
            long crafts = step.times;
            long done = Math.min(crafts, job.stepRunsDone(i));
            String type = step.machine ? clean(step.machineType) : "minecraft:crafting";
            char status;
            if (done >= crafts) {
                status = 'd';
            } else if (i == current) {
                if (!currentMissing.isEmpty() && "missing".equals(result.state)) {
                    status = 'x';
                } else if (job.isPaused() || isBlockedState(result.state) || "start".equals(result.state)) {
                    status = 'w';
                } else {
                    status = 'r';
                }
            } else {
                status = 'p';
            }
            JobView.Step sv = new JobView.Step(
                i,
                step.output,
                Math.max(1, step.outputCount),
                crafts,
                done,
                type,
                status);
            if (i == current && !currentMissing.isEmpty()) {
                sv.missing.addAll(currentMissing);
            }
            if (step.machine) {
                boolean any = false;
                for (ProcessingOrderJob.MachineUseView use : uses) {
                    if (use == null || use.stepIndex != i) {
                        continue;
                    }
                    boolean hasPos = use.calculatorX != Integer.MIN_VALUE && use.calculatorY != Integer.MIN_VALUE
                        && use.calculatorZ != Integer.MIN_VALUE;
                    String block = clean(
                        use.machineName == null || use.machineName.isEmpty() ? use.machineId : use.machineName);
                    sv.machines.add(
                        new JobView.Machine(
                            'm',
                            block,
                            dim,
                            use.calculatorX,
                            use.calculatorY,
                            use.calculatorZ,
                            hasPos,
                            machineLage(use.status, job.isPaused(), result.state)));
                    any = true;
                }
                if (!any && i == current) {
                    sv.machines.add(new JobView.Machine('n', type, dim, 0, 0, 0, false, 0));
                }
            }
            stepViews.add(sv);
        }
        result.steps = Collections.unmodifiableList(stepViews);
        List<JobView.StackLine> stock = new ArrayList<JobView.StackLine>();
        for (Map.Entry<ItemKey, Long> entry : job.initialTake()
            .entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null
                || entry.getValue()
                    .longValue() <= 0L) {
                continue;
            }
            long have = job.stock()
                .count(entry.getKey());
            stock.add(new JobView.StackLine(entry.getKey(), entry.getValue(), Math.max(0L, have)));
            if (stock.size() >= 64) {
                break;
            }
        }
        result.stock = Collections.unmodifiableList(stock);
        List<JobView.StackLine> inMachine = new ArrayList<JobView.StackLine>();
        for (Map.Entry<ItemKey, Long> entry : job.stock()
            .list()
            .entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null
                || entry.getValue()
                    .longValue() <= 0L) {
                continue;
            }
            if (entry.getKey()
                .equals(job.target())) {
                continue;
            }
            inMachine.add(new JobView.StackLine(entry.getKey(), entry.getValue(), entry.getValue()));
            if (inMachine.size() >= 8) {
                break;
            }
        }
        result.inMachine = Collections.unmodifiableList(inMachine);
        result.made = job.deliveredTarget();
        result.madeOf = job.amount();
        result.released = result.made > 0L;
        return result;
    }

    private static List<JobView.Missing> missingFor(CrafterJob job, NetworkView view, int stepIndex, int cap) {
        Map<ItemKey, Long> inputs = job.stepInputs(stepIndex);
        if (inputs == null || inputs.isEmpty()) {
            return Collections.emptyList();
        }
        List<JobView.Missing> result = new ArrayList<JobView.Missing>();
        for (Map.Entry<ItemKey, Long> entry : inputs.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            long need = entry.getValue()
                .longValue();
            if (need <= 0L) {
                continue;
            }
            long have = view == null ? 0L : view.count(entry.getKey());
            if (have < need) {
                result.add(new JobView.Missing(entry.getKey(), need, Math.max(0L, have)));
                if (result.size() >= cap) {
                    break;
                }
            }
        }
        return result;
    }

    private static JobView crafter(World world, NetworkView view, TileEntityCalculationCrafter tile, CrafterJob job,
        String networkKey, boolean detail) {
        JobView result = new JobView();
        result.id = job.owner();
        result.source = JobSource.CRAFTER;
        result.origin = job.origin();
        result.target = job.resultKey();
        result.amount = job.amount();
        result.owner = clean(job.playerName());
        result.born = job.born();
        result.paused = job.isPaused();
        result.queued = false;
        result.anchorX = tile.xCoord;
        result.anchorY = tile.yCoord;
        result.anchorZ = tile.zCoord;
        result.networkKey = networkKey == null ? "" : networkKey;
        result.online = true;
        result.speedPercent = 0;
        int stepCount = job.stepCount();
        int current = job.stepIndex();
        result.state = job.stateKey();
        result.stepIndex = current;
        result.stepCount = stepCount;
        List<JobView.Missing> currentMissing = missingFor(job, view, current, 8);
        result.missing = currentMissing;
        result.stepItem = job.stepOutput(current);
        result.stepOutputCount = job.stepOutputCount(current);
        result.stepCrafts = job.stepCrafts(current);
        result.stepDone = job.stepDone(current);
        result.stepType = clean(job.stepType(current));
        if (job.isPaused()) {
            result.eta = "w|paused";
        } else
            if ("missing".equals(job.status()) || "storagefull".equals(job.status()) || "failed".equals(job.status())) {
                result.eta = "w|" + job.status();
            } else {
                result.eta = etaFromTicks(job.estimatedTicks(tile.speed(), tile.capacity()), null);
            }
        if (!detail) {
            return result;
        }
        String dim = dimension(world);
        String block = blockName(tile);
        int lage = job.isPaused() ? 8
            : ("missing".equals(job.status()) ? 5
                : ("storagefull".equals(job.status()) ? 7 : ("failed".equals(job.status()) ? 2 : 1)));
        List<JobView.Step> stepViews = new ArrayList<JobView.Step>(Math.min(200, stepCount));
        for (int i = 0; i < stepCount && i < 200; i++) {
            long crafts = job.stepCrafts(i);
            long done = job.stepDone(i);
            char status;
            if (done >= crafts) {
                status = 'd';
            } else if (i == current) {
                if (job.isPaused() || "storagefull".equals(job.status()) || "failed".equals(job.status())) {
                    status = 'w';
                } else if (!currentMissing.isEmpty() && "missing".equals(job.status())) {
                    status = 'x';
                } else {
                    status = 'r';
                }
            } else {
                status = 'p';
            }
            JobView.Step sv = new JobView.Step(
                i,
                job.stepOutput(i),
                job.stepOutputCount(i),
                crafts,
                done,
                job.stepType(i),
                status);
            if (i == current) {
                sv.missing.addAll(currentMissing);
            }
            if (done < crafts) {
                sv.machines
                    .add(new JobView.Machine('c', block, dim, tile.xCoord, tile.yCoord, tile.zCoord, true, lage));
            }
            stepViews.add(sv);
        }
        result.steps = Collections.unmodifiableList(stepViews);
        List<JobView.StackLine> stock = new ArrayList<JobView.StackLine>();
        for (Map.Entry<ItemKey, Long> entry : job.taken()
            .entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null
                || entry.getValue()
                    .longValue() <= 0L) {
                continue;
            }
            long have = view == null ? 0L : view.count(entry.getKey());
            stock.add(new JobView.StackLine(entry.getKey(), entry.getValue(), Math.max(0L, have)));
            if (stock.size() >= 64) {
                break;
            }
        }
        result.stock = Collections.unmodifiableList(stock);
        result.inMachine = Collections.emptyList();
        result.made = 0L;
        result.madeOf = job.amount();
        result.released = false;
        return result;
    }
}
