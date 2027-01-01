package io.github.miguelsilvaporto.sccport.jobs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;
import io.github.miguelsilvaporto.sccport.terminal.client.JobStrip;

/** The strip parses the same job/step/miss/end lines that JobDetails sends. */
class JobStripParsingTest {

    @Test
    void anItemOrderedAgainHasOneEntryAndNotTwo() {
        String key = TerminalItemCodec.encodeKey(JobTestSupport.key(JobTestSupport.item()));
        String end = "end|" + key + "|8|1|done|0\n";
        JobStrip strip = new JobStrip();
        strip.update(end);
        assertEquals(1, strip.size(), "finished");
        strip.update("job|" + key + "|8|1|2|crafting|11|alice|10|0|0||0|0|0|order\n" + end);
        assertEquals(1, strip.size(), "the new order replaces the finished one");
        strip.update(end);
        assertEquals(1, strip.size(), "finished again");
    }

    @Test
    void runningQueuedMissingAndFinishedLinesBecomeStripCells() {
        Item first = JobTestSupport.item();
        Item second = JobTestSupport.item();
        String firstKey = TerminalItemCodec.encodeKey(JobTestSupport.key(first));
        String secondKey = TerminalItemCodec.encodeKey(JobTestSupport.key(second));
        String report = "job|" + firstKey
            + "|4|1|2|processing|11|alice|10|0|0||0|0|0|order\n"
            + "eta|120\n"
            + "step|"
            + secondKey
            + "|1|4|2|minecraft:crafting\n"
            + "why|waiting for input\n"
            + "miss|"
            + secondKey
            + "|2|1\n"
            + "q|"
            + secondKey
            + "|8|12|bob|11|0|0|0|standing\n"
            + "end|"
            + firstKey
            + "|4|1|done|0\n";
        JobStrip strip = new JobStrip();
        strip.update(report);
        assertEquals(2, strip.size(), "one running job and one queued job are shown in the strip");
        assertNotNull(strip.stepIcon());
        assertNull(JobStrip.etaText(null, "processing", null));
        assertNull(strip.tooltip(-1, -1));
        assertNull(strip.finishedAt(-1, -1));
        strip.update(report);
        assertEquals(2, strip.size(), "the same report is idempotent");
        strip.update("");
        assertEquals(0, strip.size());
    }
}
