package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Scale guard for the terminal's own windows: 200 orders' worth of machine rows and a large
 * network scan are sorted, filtered and serialized many times per second without slowing the
 * server tick. A timing failure under load is named so it can be run alone.
 */
class TerminalToolsPerformanceTest {

    @Test
    void sortingAndFilteringTwoHundredMachineRowsStaysCheap() {
        List<MachineOverview.Row> rows = new ArrayList<MachineOverview.Row>();
        for (int i = 0; i < 200; i++) {
            rows.add(
                new MachineOverview.Row(
                    i % 4,
                    "scc_unofficial:processing_calculator",
                    "Machine " + i,
                    i,
                    64,
                    -i,
                    "scc.machines.state.working",
                    "",
                    "Result " + i,
                    3L,
                    10L));
        }
        long start = System.nanoTime();
        int total = 0;
        for (int i = 0; i < 200; i++) {
            total += MachineOverview.view(rows, MachineOverview.FILTER_ALL, i % 3, 0.0D, 64.0D, 0.0D)
                .size();
            total += MachineOverview
                .view(rows, MachineOverview.FILTER_BLOCKED, MachineOverview.SORT_STATE, 0.0D, 64.0D, 0.0D)
                .size();
        }
        long nanos = System.nanoTime() - start;
        assertEquals(200 * (200 + 50), total);
        assertTrue(nanos < 2_000_000_000L, "200 sorts of 200 rows took " + (nanos / 1_000_000L) + " ms");
    }

    @Test
    void collectingFindingsOfAFullNetworkIsBoundedAndFast() {
        NetCheck.Source source = new NetCheck.Source() {

            @Override
            public boolean truncated() {
                return true;
            }

            @Override
            public int nodeCount() {
                return 4096;
            }

            @Override
            public List<io.github.miguelsilvaporto.sccport.storage.NetworkView.Asleep> asleep() {
                List<io.github.miguelsilvaporto.sccport.storage.NetworkView.Asleep> list = new ArrayList<io.github.miguelsilvaporto.sccport.storage.NetworkView.Asleep>();
                for (int i = 0; i < 4096; i++) {
                    list.add(new io.github.miguelsilvaporto.sccport.storage.NetworkView.Asleep(i, 64, 0, "cable"));
                }
                return list;
            }

            @Override
            public long[] slotUsage() {
                return new long[] { 999L, 1000L };
            }

            @Override
            public int looseConnectors() {
                return 12;
            }

            @Override
            public List<NetCheck.Processor> processors() {
                List<NetCheck.Processor> list = new ArrayList<NetCheck.Processor>();
                for (int i = 0; i < 500; i++) {
                    list.add(new NetCheck.Processor(i, 64, 0, i % 2 == 0, i % 3 == 0));
                }
                return list;
            }

            @Override
            public List<NetCheck.Controller> controllers() {
                List<NetCheck.Controller> list = new ArrayList<NetCheck.Controller>();
                list.add(new NetCheck.Controller(0, 64, 0, true, true, 50L, 1000L, 5L));
                for (int i = 1; i < 50; i++) {
                    list.add(new NetCheck.Controller(i, 64, 0, true, true, 50L, 1000L, 5L));
                }
                return list;
            }

            @Override
            public boolean hasTerminal() {
                return false;
            }

            @Override
            public boolean hasCrafter() {
                return false;
            }
        };
        long start = System.nanoTime();
        int count = 0;
        for (int round = 0; round < 200; round++) {
            List<NetCheck.Entry> entries = NetCheck.collect(source);
            count += entries.size();
            assertTrue(entries.size() <= NetCheck.MAX_ENTRIES);
        }
        long nanos = System.nanoTime() - start;
        assertTrue(count > 0);
        assertTrue(nanos < 2_000_000_000L, "200 full network checks took " + (nanos / 1_000_000L) + " ms");
    }
}
