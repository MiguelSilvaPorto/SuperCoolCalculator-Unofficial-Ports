package io.github.miguelsilvaporto.sccport.diagnostics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SccLogTest {

    @TempDir
    Path temp;

    private final AtomicLong clock = new AtomicLong(1_700_000_000_000L);

    @BeforeEach
    void setUp() {
        SccLog.resetForTests();
        DiagnosticsConfig.setFaultMessageForTests(true);
        SccLog.setClockForTests(() -> clock.get());
        SccLog.setSideForTests("SERVER");
        SccLog.configureForTests(
            temp.resolve("logs")
                .resolve("scc")
                .toFile(),
            1024 * 1024,
            5,
            128);
    }

    @AfterEach
    void tearDown() {
        SccLog.resetForTests();
        DiagnosticsConfig.setFaultMessageForTests(true);
    }

    private List<String> readLines() throws Exception {
        File file = SccLog.file();
        assertTrue(file.isFile(), "log file must exist at " + file);
        return Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
    }

    @Test
    void entriesKeepTheirOrderAndCarryEveryContextField() throws Exception {
        SccLog.setTickForTests(1234L);
        SccLog.note(SccLog.Part.NETWORK, "first note");
        SccLog.warning(SccLog.Part.STORAGE, "order", "second warning", new IllegalArgumentException("bad value"));
        SccStory.record("net-1", SccStory.Kind.ORDER_PLACED, 5L, 3L);
        SccStory.record("net-1", SccStory.Kind.ENERGY_OUT, 1, 64, 2);
        SccLog.Context context = SccLog.Context.at(-3, 1, 64, 2)
            .block("scc_unofficial:cable")
            .item("minecraft:stone")
            .player("Steve")
            .network("net-1");
        SccLog.fault(SccLog.Part.ORDER, "planning", "third fault", new IllegalStateException("boom"), context);
        SccLog.flushForTests(2000L);

        List<String> lines = readLines();
        String all = String.join("\n", lines);
        int first = all.indexOf("first note");
        int second = all.indexOf("second warning");
        int third = all.indexOf("third fault");
        assertTrue(first >= 0 && second > first && third > second, "entries must keep FIFO order");
        assertTrue(
            lines.get(0)
                .contains("NOTE"));
        assertTrue(all.contains("mod=" + SccLog.modVersion()));
        assertTrue(all.contains("side=SERVER"));
        assertTrue(
            all.contains(
                "thread=" + Thread.currentThread()
                    .getName()));
        assertTrue(all.contains("tick=1234"));
        assertTrue(all.contains("part=order"));
        assertTrue(all.contains("place=planning"));
        assertTrue(all.contains("dim=-3"));
        assertTrue(all.contains("pos=1,64,2"));
        assertTrue(all.contains("block=scc_unofficial:cable"));
        assertTrue(all.contains("item=minecraft:stone"));
        assertTrue(all.contains("player=Steve"));
        assertTrue(all.contains("exception: java.lang.IllegalStateException: boom"));
        assertTrue(all.contains("at io.github.miguelsilvaporto.sccport.diagnostics.SccLogTest"));
        assertTrue(all.contains("story net-1"));
        assertTrue(all.contains("order placed 5 3"));
        assertTrue(all.contains("energy ran out 1 64 2"));
        assertTrue(all.contains("second warning"));
    }

    @Test
    void oneFaultInEveryMainPartGetsItsOwnEntry() throws Exception {
        for (SccLog.Part part : SccLog.Part.values()) {
            SccLog.fault(
                part,
                "part-" + part.id(),
                "a fault in " + part.id(),
                new UnsupportedOperationException("broken " + part.id()),
                SccLog.Context.at(0, 10, 20, 30));
        }
        SccLog.flushForTests(2000L);
        String all = String.join("\n", readLines());
        for (SccLog.Part part : SccLog.Part.values()) {
            assertTrue(all.contains("part=" + part.id()), "missing entry for part " + part.id());
            assertTrue(all.contains("a fault in " + part.id()));
            assertTrue(all.contains("exception: java.lang.UnsupportedOperationException: broken " + part.id()));
        }
    }

    @Test
    void storyKeepsTheLastTwoHundredEventsAndAFaultCarriesThem() throws Exception {
        for (int i = 0; i < 250; i++) {
            SccStory.record("story-net", SccStory.Kind.STEP_STARTED, i);
        }
        List<SccStory.Event> events = SccStory.events("story-net");
        assertEquals(200, events.size());
        assertEquals(
            50,
            events.get(0)
                .args()[0]);
        assertEquals(
            249,
            events.get(199)
                .args()[0]);
        SccLog.fault(
            SccLog.Part.ORDER,
            "story-test",
            "with story",
            new IllegalStateException("boom"),
            SccLog.Context.at(0, 1, 2, 3)
                .network("story-net"));
        SccLog.flushForTests(2000L);
        String all = String.join("\n", readLines());
        assertTrue(all.contains("story story-net (last 200):"), all);
        assertTrue(all.contains("step started 249"));
        assertFalse(all.contains("step started 49\n"));
    }

    @Test
    void floodIsWrittenOnceAndSummedUpAtMostOncePerMinute() throws Exception {
        for (int i = 0; i < 5; i++) {
            SccLog.fault(
                SccLog.Part.STORAGE,
                "StorageFailures.logOnce",
                "same failure",
                new IllegalStateException("same"),
                SccLog.Context.at(0, 1, 2, 3));
        }
        SccLog.flushForTests(2000L);
        String first = String.join("\n", readLines());
        assertEquals(
            1,
            occurrences(first, " same failure\n") + occurrences(first, "\nsame failure\n"),
            "only the full entry is written before a minute passes");
        assertEquals(
            5L,
            SccLog.recentFaults(1)
                .get(0)
                .total());

        clock.addAndGet(SccLog.SUMMARY_INTERVAL_MILLIS + 1L);
        SccLog.tick(0L);
        SccLog.flushForTests(2000L);
        String afterMinute = String.join("\n", readLines());
        assertTrue(afterMinute.contains("[repeated 4 times] same failure"), afterMinute);
        SccLog.fault(
            SccLog.Part.STORAGE,
            "StorageFailures.logOnce",
            "same failure",
            new IllegalStateException("same"),
            SccLog.Context.at(0, 1, 2, 3));
        SccLog.flushForTests(2000L);
        assertEquals(
            6L,
            SccLog.recentFaults(1)
                .get(0)
                .total());
        String withinMinute = String.join("\n", readLines());
        assertEquals(1, occurrences(withinMinute, "[repeated 4 times] same failure"));
        assertEquals(0, occurrences(withinMinute, "[repeated 1 times] same failure"));

        clock.addAndGet(SccLog.SUMMARY_INTERVAL_MILLIS + 1L);
        SccLog.tick(0L);
        SccLog.flushForTests(2000L);
        String nextMinute = String.join("\n", readLines());
        assertEquals(1, occurrences(nextMinute, "[repeated 1 times] same failure"));
    }

    private static int occurrences(String text, String needle) {
        int count = 0;
        int at = 0;
        while ((at = text.indexOf(needle, at)) >= 0) {
            count++;
            at += needle.length();
        }
        return count;
    }

    @Test
    void differentPositionsDoNotCountAsTheSameFault() throws Exception {
        SccLog.fault(
            SccLog.Part.STORAGE,
            "StorageFailures.logOnce",
            "broken",
            new IllegalStateException("x"),
            SccLog.Context.at(0, 1, 2, 3));
        SccLog.fault(
            SccLog.Part.STORAGE,
            "StorageFailures.logOnce",
            "broken",
            new IllegalStateException("x"),
            SccLog.Context.at(0, 4, 5, 6));
        SccLog.flushForTests(2000L);
        String all = String.join("\n", readLines());
        assertTrue(all.contains("pos=1,2,3"));
        assertTrue(all.contains("pos=4,5,6"));
        assertEquals(
            2L,
            SccLog.recentFaults(10)
                .size());
    }

    @Test
    void rotationKeepsAtMostTheConfiguredOlderFiles() throws Exception {
        SccLog.configureForTests(
            temp.resolve("rotate")
                .toFile(),
            600,
            3,
            128);
        for (int i = 0; i < 80; i++) {
            SccLog.note(SccLog.Part.NETWORK, "entry number " + i + " with some text to fill the file");
        }
        SccLog.flushForTests(3000L);
        File folder = temp.resolve("rotate")
            .toFile();
        File[] files = folder.listFiles();
        assertNotNull(files);
        int older = 0;
        for (File file : files) {
            String name = file.getName();
            if (name.equals("scc-latest.log")) {
                continue;
            }
            assertTrue(name.matches("scc-[1-3]\\.log"), "unexpected file " + name);
            older++;
            assertTrue(file.length() <= 600L, name + " was " + file.length() + " bytes");
        }
        assertTrue(older >= 1 && older <= 3, "older files: " + older);
        File latest = new File(folder, "scc-latest.log");
        assertTrue(latest.isFile());
        String newest = new String(Files.readAllBytes(latest.toPath()), StandardCharsets.UTF_8);
        assertTrue(newest.contains("entry number 79"));
    }

    @Test
    void fullQueueCountsWhatItDroppedAndSaysSo() throws Exception {
        SccLog.configureForTests(
            temp.resolve("full")
                .toFile(),
            1024 * 1024,
            5,
            4);
        SccLog.pauseWriterForTests(true);
        for (int i = 0; i < 10; i++) {
            SccLog.note(SccLog.Part.NETWORK, "queued " + i);
        }
        assertTrue(SccLog.droppedCount() >= 5L, "expected drops, got " + SccLog.droppedCount());
        assertEquals(4, SccLog.queueSizeForTests());
        SccLog.pauseWriterForTests(false);
        SccLog.flushForTests(3000L);
        String all = String.join("\n", readLines());
        assertTrue(all.contains("queue full: dropped " + SccLog.droppedCount()), all);
        assertTrue(all.contains("queued 0"));
        assertTrue(all.contains("queued 3"));
    }

    @Test
    void unwritableFolderNeverStopsTheGame() throws Exception {
        File blocker = temp.resolve("blocker")
            .toFile();
        assertTrue(blocker.createNewFile() || blocker.isFile());
        SccLog.configureForTests(new File(blocker, "scc"), 1024, 5, 32);
        SccLog.fault(SccLog.Part.VAULT, "save", "cannot write", new IllegalStateException("no folder"));
        SccLog.flushForTests(1000L);
        assertFalse(
            SccLog.file()
                .exists());
        assertEquals(
            1,
            SccLog.recentFaults(10)
                .size());
        SccReport.Result result = SccReport.writeNowForTests(new SccReport.Data(), new File(blocker, "scc"));
        assertFalse(result.ok());
        assertNull(result.file());
    }

    @Test
    void unreadableNamesStayOnOneLineAndInValidUtf8() throws Exception {
        SccLog.fault(
            SccLog.Part.TERMINAL,
            "bad\nplace",
            "message\nwith\u0000controls",
            new IllegalStateException("detail\r\nline"),
            SccLog.Context.at(0, 1, 2, 3)
                .block("weird\u0000block")
                .item("Æther\titem")
                .player("Steve\nFAKE"));
        SccLog.flushForTests(2000L);
        byte[] bytes = Files.readAllBytes(
            SccLog.file()
                .toPath());
        String all = new String(bytes, StandardCharsets.UTF_8);
        assertFalse(all.contains("player=Steve\nFAKE"));
        assertTrue(all.contains("player=Steve FAKE"));
        assertTrue(all.contains("place=bad place"));
        assertTrue(all.contains("item=Æther item"));
        assertFalse(all.contains("\u0000"));
        for (String line : all.split("\n")) {
            assertFalse(line.equals("FAKE"), "a name broke out of its line");
        }
    }

    @Test
    void crashCallableFlushesTheRestAndNamesTheFile() throws Exception {
        SccCrashCallable callable = new SccCrashCallable();
        assertEquals("SCC", callable.getLabel());
        SccLog.fault(SccLog.Part.PROCESSING, "crash-test", "before the crash", new IllegalStateException("boom"));
        String report = callable.call();
        assertNotNull(report);
        assertTrue(report.contains("scc-latest.log"), report);
        assertTrue(report.contains("last fault: processing crash-test"), report);
        assertTrue(
            SccLog.file()
                .isFile());
    }

    @Test
    void writerIsOneDaemonThreadAndLoggingDoesNotWaitForTheDisk() throws Exception {
        SccLog.pauseWriterForTests(true);
        long start = System.nanoTime();
        for (int i = 0; i < 20; i++) {
            SccLog.note(SccLog.Part.NETWORK, "quick " + i);
        }
        long spentMillis = (System.nanoTime() - start) / 1_000_000L;
        assertTrue(spentMillis < 250L, "logging waited " + spentMillis + " ms with the writer paused");
        Thread writer = SccLog.writerThreadForTests();
        assertNotNull(writer);
        assertTrue(writer.isDaemon());
        assertEquals("scc-diagnostics-writer", writer.getName());
        assertFalse(writer == Thread.currentThread());
        SccLog.pauseWriterForTests(false);
        SccLog.flushForTests(2000L);
    }

    @Test
    void concurrentThreadsWriteCompleteEntriesInOneFile() throws Exception {
        SccLog.configureForTests(
            temp.resolve("threads")
                .toFile(),
            1024 * 1024,
            5,
            4096);
        Thread[] threads = new Thread[8];
        for (int t = 0; t < threads.length; t++) {
            final int id = t;
            threads[t] = new Thread(new Runnable() {

                @Override
                public void run() {
                    for (int i = 0; i < 50; i++) {
                        SccLog.note(SccLog.Part.NETWORK, "thread-" + id + "-entry-" + i);
                    }
                }
            }, "scc-test-" + t);
            threads[t].start();
        }
        for (Thread thread : threads) {
            thread.join();
        }
        SccLog.flushForTests(15000L);
        List<String> lines = readLines();
        String all = String.join("\n", lines);
        for (int t = 0; t < threads.length; t++) {
            for (int i = 0; i < 50; i++) {
                assertTrue(all.contains("thread-" + t + "-entry-" + i), "missing thread-" + t + "-entry-" + i);
            }
        }
        for (String line : lines) {
            if (line.startsWith("thread-")) {
                assertTrue(line.matches("thread-\\d+-entry-\\d+"), "torn line: " + line);
            }
        }
    }

    @Test
    void faultChatIsAtMostEveryTenMinutesAndTheSettingTurnsItOff() {
        SccLog.setFaultMessageOverrideForTests(Boolean.TRUE);
        SccLog.fault(SccLog.Part.ORDER, "chat", "fault", null);
        assertTrue(SccLog.faultChatDueForTests(clock.get()));
        SccLog.fault(SccLog.Part.ORDER, "chat", "fault", null);
        assertFalse(SccLog.faultChatDueForTests(clock.get()));
        clock.addAndGet(SccLog.FAULT_CHAT_INTERVAL_MILLIS);
        assertTrue(SccLog.faultChatDueForTests(clock.get()));
        SccLog.setFaultMessageOverrideForTests(Boolean.FALSE);
        SccLog.fault(SccLog.Part.ORDER, "chat", "fault", null);
        assertFalse(SccLog.faultChatDueForTests(clock.get() + SccLog.FAULT_CHAT_INTERVAL_MILLIS * 2L));
    }

    @Test
    void diagnosticsConfigDefaultsToOnAndReadsOff() throws Exception {
        DiagnosticsConfig.load(null);
        assertTrue(DiagnosticsConfig.faultMessage());
        File file = temp.resolve("scc.cfg")
            .toFile();
        Files.write(
            file.toPath(),
            ("[diagnostics]\n" + DiagnosticsConfig.FAULT_MESSAGE_KEY + "=false\n").getBytes(StandardCharsets.UTF_8));
        DiagnosticsConfig.load(file);
        assertFalse(DiagnosticsConfig.faultMessage());
    }

    @Test
    void timingFloodOfThousandBlocksDoesNotSlowTheTick() {
        int blocks = 1000;
        long[] positions = new long[blocks];
        for (int i = 0; i < blocks; i++) {
            positions[i] = ((long) i << 20) | ((i & 15) << 8) | (i & 7);
        }
        IllegalStateException error = new IllegalStateException("broken");
        for (int i = 0; i < blocks; i++) {
            int x = (int) (positions[i] >> 20);
            int y = (int) (positions[i] >> 8);
            int z = (int) (positions[i] & 0xFF);
            SccLog.fault(SccLog.Part.STORAGE, "floodBench", "broken block", error, SccLog.Context.at(0, x, y, z));
        }
        SccLog.flushForTests(5000L);
        long start = System.nanoTime();
        int rounds = 10;
        for (int round = 0; round < rounds; round++) {
            for (int i = 0; i < blocks; i++) {
                int x = (int) (positions[i] >> 20);
                int y = (int) (positions[i] >> 8);
                int z = (int) (positions[i] & 0xFF);
                SccLog.fault(SccLog.Part.STORAGE, "floodBench", "broken block", error, SccLog.Context.at(0, x, y, z));
            }
        }
        long millis = (System.nanoTime() - start) / 1_000_000L;
        assertTrue(millis < 750L, "10,000 suppressed faults took " + millis + " ms");
    }
}
