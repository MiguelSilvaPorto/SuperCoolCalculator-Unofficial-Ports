/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Line format and parsing of the Calculator Monitor report adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), network/CalculatorMonitorBlockEntity.java and
 * client/screen/CalculatorMonitorScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Parses the server report text into calculator rows for the window. */
public final class CalculatorMonitorReport {

    public static final class Entry {

        private final String block;
        private final String tier;
        private final String status;
        private final int load;
        private final int busySlots;
        private final int capacity;
        private final String machine;
        private final String where;

        public Entry(String block, String tier, String status, int load, int busySlots, int capacity, String machine,
            String where) {
            this.block = block == null ? "" : block;
            this.tier = tier == null ? "" : tier;
            this.status = status == null ? "" : status;
            this.load = Math.max(0, Math.min(100, load));
            this.busySlots = busySlots;
            this.capacity = capacity;
            this.machine = machine == null ? "" : machine;
            this.where = where == null ? "" : where;
        }

        public String block() {
            return block;
        }

        public String tier() {
            return tier;
        }

        public String status() {
            return status;
        }

        public int load() {
            return load;
        }

        public int busySlots() {
            return busySlots;
        }

        public int capacity() {
            return capacity;
        }

        public String machine() {
            return machine;
        }

        public String where() {
            return where;
        }
    }

    private CalculatorMonitorReport() {}

    public static List<Entry> parse(String report) {
        if (report == null || report.isEmpty()) {
            return Collections.emptyList();
        }
        List<Entry> entries = new ArrayList<Entry>();
        for (String line : report.split("\n")) {
            if (line == null || line.trim()
                .isEmpty()) {
                continue;
            }
            String[] parts = line.split("\\|", -1);
            if (parts.length < 8 || "!void".equals(parts[0])) {
                continue;
            }
            entries.add(
                new Entry(
                    parts[0],
                    parts[1],
                    parts[2],
                    parseInt(parts[3]),
                    parseInt(parts[4]),
                    parseInt(parts[5]),
                    parts[6],
                    parts[7]));
        }
        entries.sort(new Comparator<Entry>() {

            @Override
            public int compare(Entry a, Entry b) {
                return Integer.compare(b.load, a.load);
            }
        });
        return entries;
    }

    private static int parseInt(String text) {
        try {
            return Integer.parseInt(text == null ? "" : text.trim());
        } catch (RuntimeException e) {
            return 0;
        }
    }
}
