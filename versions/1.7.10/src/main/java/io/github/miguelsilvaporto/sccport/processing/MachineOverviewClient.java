/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client-side cache of the machine overview reply; kept free of Minecraft client classes so
 * both message handlers and tests can use it.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Last machine overview answer received from the server. */
public final class MachineOverviewClient {

    /** One Processing Calculator and its front machine. */
    public static final class Entry {

        public final int px;
        public final int py;
        public final int pz;
        public final int mx;
        public final int my;
        public final int mz;
        public final int state;
        public final String machineType;
        public final String machineName;
        public final String statusKey;

        public Entry(int px, int py, int pz, int mx, int my, int mz, int state, String machineType,
            String machineName, String statusKey) {
            this.px = px;
            this.py = py;
            this.pz = pz;
            this.mx = mx;
            this.my = my;
            this.mz = mz;
            this.state = state;
            this.machineType = machineType == null ? "" : machineType;
            this.machineName = machineName == null ? "" : machineName;
            this.statusKey = statusKey == null ? "" : statusKey;
        }
    }

    private static int requestX;
    private static int requestY;
    private static int requestZ;
    private static boolean answered;
    private static boolean online = true;
    private static boolean truncated;
    private static List<Entry> entries = Collections.emptyList();

    private MachineOverviewClient() {}

    public static void receive(int x, int y, int z, boolean isOnline, boolean isTruncated,
        List<Entry> received) {
        requestX = x;
        requestY = y;
        requestZ = z;
        answered = true;
        online = isOnline;
        truncated = isTruncated;
        entries = received == null ? Collections.<Entry>emptyList()
            : Collections.unmodifiableList(new ArrayList<Entry>(received));
    }

    public static void clear() {
        requestX = 0;
        requestY = 0;
        requestZ = 0;
        answered = false;
        online = true;
        truncated = false;
        entries = Collections.emptyList();
    }

    public static int requestX() {
        return requestX;
    }

    public static int requestY() {
        return requestY;
    }

    public static int requestZ() {
        return requestZ;
    }

    public static boolean answered() {
        return answered;
    }

    public static boolean online() {
        return online;
    }

    public static boolean truncated() {
        return truncated;
    }

    public static List<Entry> entries() {
        return entries;
    }
}
