package io.github.miguelsilvaporto.sccport.jobs;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** 200 running orders read by 8 viewers: report text and compression stay cheap. */
class JobPerformanceTest {

    private static JobView view(long id, ItemKey target, ItemKey stepOutput) {
        JobView view = new JobView();
        view.id = id;
        view.source = JobSource.PROCESSING;
        view.origin = "order";
        view.target = target;
        view.amount = 64L;
        view.state = "processing";
        view.owner = "player" + id % 8;
        view.born = id;
        view.stepIndex = 0;
        view.stepCount = 2;
        view.stepItem = stepOutput;
        view.stepOutputCount = 1;
        view.stepCrafts = 64L;
        view.stepDone = id % 64L;
        view.stepType = "minecraft:crafting";
        view.eta = "120";
        view.machine = "minecraft:furnace";
        List<JobView.Missing> missing = new ArrayList<JobView.Missing>();
        missing.add(new JobView.Missing(stepOutput, 2L, 1L));
        view.missing = missing;
        List<JobView.Step> steps = new ArrayList<JobView.Step>();
        for (int i = 0; i < 2; i++) {
            JobView.Step step = new JobView.Step(
                i,
                stepOutput,
                1,
                64L,
                i == 0 ? id % 64L : 0L,
                "minecraft:crafting",
                i == 0 ? 'r' : 'p');
            step.machines.add(new JobView.Machine('m', "minecraft:furnace", "0", (int) id, 64, 0, true, 1));
            steps.add(step);
        }
        view.steps = steps;
        List<JobView.StackLine> stock = new ArrayList<JobView.StackLine>();
        stock.add(new JobView.StackLine(target, 64L, 32L));
        view.stock = stock;
        return view;
    }

    @Test
    void twoHundredJobsForEightViewersStayBounded() {
        Item item = JobTestSupport.item();
        Item stepItem = JobTestSupport.item();
        ItemKey target = JobTestSupport.key(item);
        ItemKey stepOutput = JobTestSupport.key(stepItem);
        List<JobView> jobs = new ArrayList<JobView>();
        for (int i = 0; i < 200; i++) {
            jobs.add(view(i + 1, target, stepOutput));
        }
        // Warm up the codec and serializer before the measured 8 viewers.
        for (int i = 0; i < 20; i++) {
            String detail = JobDetails.detailText(jobs.get(i));
            JobTextCodec.decompress(
                JobTextCodec.compress(detail, JobTextCodec.MAX_DETAIL_BYTES),
                JobTextCodec.MAX_DETAIL_BYTES);
        }
        long start = System.nanoTime();
        long bytes = 0L;
        for (int viewer = 0; viewer < 8; viewer++) {
            for (JobView job : jobs) {
                String detail = JobDetails.detailText(job);
                byte[] packed = JobTextCodec.compress(detail, JobTextCodec.MAX_DETAIL_BYTES);
                bytes += JobTextCodec.decompress(packed, JobTextCodec.MAX_DETAIL_BYTES)
                    .length();
            }
        }
        long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
        System.out.println("[job-perf] 200 jobs x 8 viewers: " + elapsedMs + " ms, " + bytes + " detail chars");
        assertTrue(bytes > 0L, "details were produced");
        assertTrue(elapsedMs < 2000L, "8 viewers x 200 jobs took " + elapsedMs + " ms");
    }
}
