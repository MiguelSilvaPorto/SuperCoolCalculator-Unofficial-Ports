/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Facade position tracking adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/FacadeTracker.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.facade;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Positions of loaded cables that carry a facade. Kept in common code so a tile entity never
 * references a client class; the client uses the snapshot to redraw and outline facades when
 * the held wrench changes.
 */
public final class FacadePositions {

    private static final Set<Long> POSITIONS = Collections.newSetFromMap(new ConcurrentHashMap<Long, Boolean>());

    private FacadePositions() {}

    public static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
    }

    public static int x(long key) {
        return (int) (key >> 38);
    }

    public static int y(long key) {
        return (int) (key & 0xFFFL);
    }

    public static int z(long key) {
        int value = (int) ((key >> 12) & 0x3FFFFFFL);
        return value << 6 >> 6;
    }

    public static void set(int x, int y, int z, boolean present) {
        Long key = Long.valueOf(key(x, y, z));
        if (present) {
            POSITIONS.add(key);
        } else {
            POSITIONS.remove(key);
        }
    }

    public static void clear() {
        POSITIONS.clear();
    }

    public static List<Long> snapshot() {
        return new ArrayList<Long>(POSITIONS);
    }
}
