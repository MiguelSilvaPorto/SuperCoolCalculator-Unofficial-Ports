/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Busy/idle load history adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/CalculatorMonitorBlockEntity.java (Load, note, statusOf, line).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Rolling 60-sample busy percentage of each calculator on a network. */
public final class MonitorLoads {

    public static final int WINDOW = 60;

    public static final class Load {

        int seen;
        int busy;
        int idleSince;

        public int seen() {
            return seen;
        }

        public int busy() {
            return busy;
        }

        public int idleSince() {
            return idleSince;
        }

        public int percent() {
            return seen <= 0 ? 0 : Math.round(busy * 100.0F / seen);
        }
    }

    private final Map<String, Load> loads = new HashMap<String, Load>();

    public Load note(String key, boolean busy) {
        Load load = loads.get(key);
        if (load == null) {
            load = new Load();
            loads.put(key, load);
        }
        if (load.seen >= WINDOW) {
            load.busy = load.busy - Math.round((float) load.busy / load.seen);
            load.seen--;
        }
        load.seen++;
        if (busy) {
            load.busy++;
            load.idleSince = 0;
        } else {
            load.idleSince++;
        }
        return load;
    }

    public Load peek(String key) {
        return loads.get(key);
    }

    public void retain(Set<String> keys) {
        loads.keySet()
            .retainAll(keys);
    }

    public void clear() {
        loads.clear();
    }

    public static String status(boolean busy, Load load) {
        if (busy) {
            return "busy";
        }
        return load != null && load.idleSince > WINDOW ? "cold" : "idle";
    }
}
