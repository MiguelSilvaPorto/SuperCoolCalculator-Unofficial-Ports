package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.processing.ManyMachinesTest.MultiHost;
import io.github.miguelsilvaporto.sccport.processing.OneAtATimeTest.FaithfulMachine;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Cost of one tick with 200 machines and 20 orders: no full search per assignment. */
class ManyMachinesCostTest {

    @Test
    void twoHundredMachinesAndTwentyOrdersStayBelowOneMillisecondPerTickAverage() {
        OrderShare.clear();
        Item ingot = item("cost_ingot");
        Item rod = item("cost_rod");
        TaughtRecipe recipe = ManyMachinesTest.recipe("cost_rod", "test:cost_lathe", rod, ingot);
        int machineCount = 200;
        int orderCount = 20;
        int runsPerOrder = 250;
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(ingot), (long) runsPerOrder);
        CraftPlan plan = ManyMachinesTest.plan(stack(rod, 1), runsPerOrder, stock, recipe);
        MultiHost host = new MultiHost();
        host.storage.put(ingot, machineCount * 10 + orderCount * runsPerOrder);
        List<FaithfulMachine> machines = new ArrayList<FaithfulMachine>(machineCount);
        for (int i = 0; i < machineCount; i++) {
            FaithfulMachine machine = new FaithfulMachine("cost_m" + i, "test:cost_lathe");
            machine.cookTicks = 20;
            machine.attach(recipe);
            machines.add(machine);
            host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, i, machine));
        }
        List<ProcessingOrderJob> jobs = new ArrayList<ProcessingOrderJob>(orderCount);
        for (int i = 0; i < orderCount; i++) {
            ProcessingOrderJob job = ProcessingOrderJob.create(3000L + i, 10, 64, 0, "player" + (i % 4), plan);
            assertTrue(job.begin(host));
            jobs.add(job);
        }
        System.gc();
        java.lang.management.ThreadMXBean threads = java.lang.management.ManagementFactory.getThreadMXBean();
        long jobCpu = 0L;
        long jobNanos = 0L;
        long machineNanos = 0L;
        int ticks = 0;
        while (ticks < 2000) {
            boolean any = false;
            host.ticks++;
            long t0 = System.nanoTime();
            long c0 = threads.getCurrentThreadCpuTime();
            for (ProcessingOrderJob job : jobs) {
                if (!job.isFinished()) {
                    any = true;
                    job.tick(host);
                }
            }
            long t1 = System.nanoTime();
            long c1 = threads.getCurrentThreadCpuTime();
            if (!any) {
                break;
            }
            for (FaithfulMachine machine : machines) {
                machine.tick();
            }
            long t2 = System.nanoTime();
            long c2 = threads.getCurrentThreadCpuTime();
            jobCpu += c1 - c0;
            jobNanos += t1 - t0;
            machineNanos += t2 - t1;
            ticks++;
        }
        double wallJobMs = jobNanos / 1_000_000.0D / Math.max(1, ticks);
        double cpuJobMs = jobCpu / 1_000_000.0D / Math.max(1, ticks);
        double wallMachineMs = machineNanos / 1_000_000.0D / Math.max(1, ticks);
        System.out.println(
            "[cost] machines=" + machineCount
                + " orders="
                + orderCount
                + " ticks="
                + ticks
                + " jobMs="
                + wallJobMs
                + " machineMs="
                + wallMachineMs
                + " totalMs="
                + (wallJobMs + wallMachineMs)
                + " cpuJobMs="
                + cpuJobMs);
        for (ProcessingOrderJob job : jobs) {
            assertEquals(ProcessingOrderJob.State.DONE, job.state(), job.message());
        }
        assertEquals((long) orderCount * runsPerOrder, host.storage.count(key(rod)));
        assertTrue(ticks > 20, "the run must last more than a few ticks: " + ticks);
        assertTrue(cpuJobMs < 1.0D, "200 machines and 20 orders took " + cpuJobMs + " ms/tick CPU");
        assertTrue(wallJobMs < 3.0D, "thread starvation protection: " + wallJobMs + " ms/tick wall");
    }
}
