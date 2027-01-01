package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.NetworkView;

class NetCheckTest {

    private static class FakeSource implements NetCheck.Source {

        boolean truncated;
        int nodes = 10;
        List<NetworkView.Asleep> asleep = new ArrayList<NetworkView.Asleep>();
        long[] usage = new long[] { 0L, 100L };
        int loose;
        List<NetCheck.Processor> processors = new ArrayList<NetCheck.Processor>();
        List<NetCheck.Controller> controllers = new ArrayList<NetCheck.Controller>();
        boolean terminal = true;
        boolean crafter = true;

        @Override
        public boolean truncated() {
            return truncated;
        }

        @Override
        public int nodeCount() {
            return nodes;
        }

        @Override
        public List<NetworkView.Asleep> asleep() {
            return asleep;
        }

        @Override
        public long[] slotUsage() {
            return usage;
        }

        @Override
        public int looseConnectors() {
            return loose;
        }

        @Override
        public List<NetCheck.Processor> processors() {
            return processors;
        }

        @Override
        public List<NetCheck.Controller> controllers() {
            return controllers;
        }

        @Override
        public boolean hasTerminal() {
            return terminal;
        }

        @Override
        public boolean hasCrafter() {
            return crafter;
        }
    }

    private static List<NetCheck.Entry> collect(NetCheck.Source source) {
        return NetCheck.collect(source);
    }

    private static NetCheck.Entry only(List<NetCheck.Entry> entries, String headKey) {
        for (NetCheck.Entry entry : entries) {
            if (headKey.equals(entry.headKey)) {
                return entry;
            }
        }
        throw new AssertionError("missing entry " + headKey + " in " + entries.size());
    }

    @Test
    void cleanNetworkReportsNothing() {
        FakeSource source = new FakeSource();
        assertTrue(collect(source).isEmpty());
    }

    @Test
    void offlineControllerIsAnErrorAtItsPosition() {
        FakeSource source = new FakeSource();
        source.controllers.add(new NetCheck.Controller(4, 64, -2, false, true, 0L, 1000L, 10L));
        List<NetCheck.Entry> entries = collect(source);
        NetCheck.Entry offline = only(entries, "scc.netcheck.offline.head");
        assertEquals(NetCheck.ERROR, offline.severity);
        assertTrue(offline.hasPos);
        assertEquals(4, offline.x);
        assertEquals(64, offline.y);
        assertEquals(-2, offline.z);
        assertTrue(offline.detailKey.startsWith("scc.netcheck.offline."));
        assertEquals("4 64 -2", offline.detailArgs[0]);
    }

    @Test
    void extraControllersWarnAndCapWithASummary() {
        FakeSource source = new FakeSource();
        source.controllers.add(new NetCheck.Controller(0, 64, 0, true, true, 500L, 1000L, 2L));
        for (int i = 1; i <= 30; i++) {
            source.controllers.add(new NetCheck.Controller(i, 64, 0, true, true, 500L, 1000L, 2L));
        }
        List<NetCheck.Entry> entries = collect(source);
        int extras = 0;
        for (NetCheck.Entry entry : entries) {
            if ("scc.netcheck.extra.head".equals(entry.headKey)) {
                extras++;
                assertEquals(NetCheck.WARN, entry.severity);
                assertEquals("31", entry.headArg);
            }
        }
        assertEquals(NetCheck.MAX_PER_KIND, extras);
        NetCheck.Entry more = only(entries, "scc.netcheck.more.head");
        assertEquals("30", more.headArg);
    }

    @Test
    void emptyAndLowPowerAreReportedOnlyWhenStorageExists() {
        FakeSource source = new FakeSource();
        source.controllers.add(new NetCheck.Controller(1, 2, 3, true, true, 0L, 1000L, 12L));
        NetCheck.Entry empty = only(collect(source), "scc.netcheck.emptypower.head");
        assertEquals(NetCheck.ERROR, empty.severity);
        assertEquals("12", empty.detailArgs[0]);

        FakeSource low = new FakeSource();
        low.controllers.add(new NetCheck.Controller(1, 2, 3, true, true, 50L, 1000L, 5L));
        NetCheck.Entry lowEntry = only(collect(low), "scc.netcheck.lowpower.head");
        assertEquals(NetCheck.WARN, lowEntry.severity);
        assertEquals("5", lowEntry.headArg);

        FakeSource healthy = new FakeSource();
        healthy.controllers.add(new NetCheck.Controller(1, 2, 3, true, true, 900L, 1000L, 5L));
        assertTrue(collect(healthy).isEmpty());
    }

    @Test
    void asleepAreasAreReportedAndCapped() {
        FakeSource source = new FakeSource();
        for (int i = 0; i < 26; i++) {
            source.asleep.add(new NetworkView.Asleep(i, 70, 0, "cable"));
        }
        List<NetCheck.Entry> entries = collect(source);
        int asleep = 0;
        for (NetCheck.Entry entry : entries) {
            if ("scc.netcheck.asleep.head".equals(entry.headKey)) {
                asleep++;
                assertEquals(NetCheck.WARN, entry.severity);
                assertFalse(entry.hasPos, "the spot is not loaded, so it cannot be marked as a live block");
            }
        }
        assertEquals(NetCheck.MAX_PER_KIND, asleep);
        assertEquals("26", only(entries, "scc.netcheck.more.head").headArg);
    }

    @Test
    void nearlyFullStorageWarnsAtNinetyPercentOnly() {
        FakeSource full = new FakeSource();
        full.usage = new long[] { 90L, 100L };
        NetCheck.Entry entry = only(collect(full), "scc.netcheck.full.head");
        assertEquals(NetCheck.WARN, entry.severity);
        assertEquals("90", entry.headArg);
        assertEquals("90", entry.detailArgs[0]);
        assertEquals("100", entry.detailArgs[1]);

        FakeSource almost = new FakeSource();
        almost.usage = new long[] { 89L, 100L };
        assertTrue(collect(almost).isEmpty());
    }

    @Test
    void looseConnectorWarnsWithItsCount() {
        FakeSource source = new FakeSource();
        source.loose = 3;
        NetCheck.Entry entry = only(collect(source), "scc.netcheck.loose.head");
        assertEquals(NetCheck.WARN, entry.severity);
        assertEquals("3", entry.detailArgs[0]);
    }

    @Test
    void processorsWithoutMachineOrInventoryAreReported() {
        FakeSource source = new FakeSource();
        source.processors.add(new NetCheck.Processor(10, 64, 0, false, false));
        source.processors.add(new NetCheck.Processor(11, 64, 0, true, false));
        source.processors.add(new NetCheck.Processor(12, 64, 0, true, true));
        List<NetCheck.Entry> entries = collect(source);
        NetCheck.Entry blind = only(entries, "scc.netcheck.blind.head");
        assertEquals(NetCheck.WARN, blind.severity);
        assertEquals(10, blind.x);
        assertEquals("10 64 0", blind.detailArgs[0]);
        NetCheck.Entry noinv = only(entries, "scc.netcheck.noinv.head");
        assertEquals(NetCheck.ERROR, noinv.severity);
        assertEquals(11, noinv.x);
        assertEquals(1, noinv.mark);
    }

    @Test
    void terminalCrafterAndTruncatedRules() {
        FakeSource source = new FakeSource();
        source.terminal = false;
        source.crafter = false;
        source.processors.add(new NetCheck.Processor(1, 2, 3, true, true));
        source.truncated = true;
        List<NetCheck.Entry> entries = collect(source);
        only(entries, "scc.netcheck.noterminal.head");
        only(entries, "scc.netcheck.nocrafter.head");
        only(entries, "scc.netcheck.truncated.head");

        FakeSource noMachines = new FakeSource();
        noMachines.crafter = false;
        assertTrue(collect(noMachines).isEmpty(), "without processors a missing crafter is not reported");
    }

    @Test
    void resultNeverExceedsTheEntryLimit() {
        FakeSource source = new FakeSource();
        for (int i = 0; i < 100; i++) {
            source.processors.add(new NetCheck.Processor(i, 64, 0, false, false));
        }
        source.loose = 5;
        source.truncated = true;
        source.terminal = false;
        assertTrue(collect(source).size() <= NetCheck.MAX_ENTRIES);
    }

    @Test
    void nullSourceAndNullListsAreSafe() {
        assertTrue(
            NetCheck.collect(null)
                .isEmpty());
        FakeSource source = new FakeSource() {

            @Override
            public List<NetworkView.Asleep> asleep() {
                return null;
            }

            @Override
            public long[] slotUsage() {
                return null;
            }
        };
        source.controllers = null;
        source.processors = null;
        assertNotNull(collect(source));
        assertTrue(collect(source).isEmpty());
    }
}
