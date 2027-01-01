/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Packed orbit ring of a player for the clients,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/OrbitSyncPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Four bits per satellite role (role + 1, 0 = empty) and the ring size in the high byte. */
public final class OrbitSync {

    /** Client-side rings by entity id, filled by {@code OrbitSyncMessage}. */
    public static final Map<Integer, Integer> CLIENT = new ConcurrentHashMap<Integer, Integer>();

    private OrbitSync() {}

    public static int pack(List<Integer> ring) {
        if (ring == null || ring.isEmpty()) {
            return 0;
        }
        int packed = 0;
        int count = Math.min(6, ring.size());
        for (int i = 0; i < count; i++) {
            Integer value = ring.get(i);
            int role = value == null ? -1 : value.intValue();
            packed |= ((role < 0 ? 0 : role + 1) & 15) << i * 4;
        }
        return packed == 0 ? 0 : packed | Math.min(7, ring.size()) << 24;
    }

    public static int role(int packed, int index) {
        return (packed >> index * 4 & 15) - 1;
    }

    public static int size(int packed) {
        int size = packed >> 24 & 7;
        return size < 1 ? 4 : Math.min(6, size);
    }

    public static int[] ring(int packed) {
        int size = size(packed);
        int[] roles = new int[size];
        for (int i = 0; i < size; i++) {
            roles[i] = role(packed, i);
        }
        return roles;
    }
}
