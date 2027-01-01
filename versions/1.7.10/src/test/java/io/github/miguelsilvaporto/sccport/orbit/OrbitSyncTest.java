package io.github.miguelsilvaporto.sccport.orbit;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

class OrbitSyncTest {

    @Test
    void emptyRingsPackToZero() {
        assertEquals(0, OrbitSync.pack(null));
        assertEquals(0, OrbitSync.pack(Collections.<Integer>emptyList()));
        assertEquals(0, OrbitSync.pack(Arrays.asList(-1, -1, -1, -1)));
        assertEquals(0, OrbitSync.pack(Arrays.asList((Integer) null, -1, null, -1)));
        assertEquals(4, OrbitSync.size(0));
        assertArrayEquals(new int[] { -1, -1, -1, -1 }, OrbitSync.ring(0));
    }

    @Test
    void roleNibblesAndSizeFollowTheOriginalPacking() {
        List<Integer> ring = Arrays.asList(0, 1, 2, 3);
        int packed = OrbitSync.pack(ring);
        int expected = (4 << 24) | 1 | (2 << 4) | (3 << 8) | (4 << 12);
        assertEquals(expected, packed);
        assertEquals(4, OrbitSync.size(packed));
        for (int i = 0; i < 4; i++) {
            assertEquals(i, OrbitSync.role(packed, i));
        }
        assertArrayEquals(new int[] { 0, 1, 2, 3 }, OrbitSync.ring(packed));

        List<Integer> six = Arrays.asList(7, -1, 4, 4, 0, 2);
        int sixPacked = OrbitSync.pack(six);
        assertEquals(6, OrbitSync.size(sixPacked));
        assertArrayEquals(new int[] { 7, -1, 4, 4, 0, 2 }, OrbitSync.ring(sixPacked));

        List<Integer> five = new ArrayList<Integer>(six);
        five.remove(5);
        int fivePacked = OrbitSync.pack(five);
        assertEquals(5, OrbitSync.size(fivePacked));
        assertArrayEquals(new int[] { 7, -1, 4, 4, 0 }, OrbitSync.ring(fivePacked));
    }

    @Test
    void sizesOutsideFourToSixAreNormalised() {
        int packed = (0 << 24);
        assertEquals(4, OrbitSync.size(packed));
        packed = (7 << 24);
        assertEquals(6, OrbitSync.size(packed));
        packed = (2 << 24);
        assertEquals(2, OrbitSync.size(packed));
        int seven = OrbitSync.pack(Arrays.asList(0, 1, 2, 3, 4, 5, 6));
        assertEquals(6, OrbitSync.size(seven));
        assertEquals(5, OrbitSync.role(seven, 5));
    }

    @Test
    void randomRingsSurvivePackingInBothDirections() {
        Random random = new Random(314159L);
        for (int iteration = 0; iteration < 2000; iteration++) {
            int size = 4 + random.nextInt(3);
            Integer[] roles = new Integer[size];
            boolean any = false;
            for (int i = 0; i < size; i++) {
                int role = random.nextInt(10) - 1;
                if (role < 0 || role >= OrbitRole.values().length) {
                    role = -1;
                }
                roles[i] = Integer.valueOf(role);
                any |= role >= 0;
            }
            int packed = OrbitSync.pack(Arrays.asList(roles));
            if (!any) {
                assertEquals(0, packed);
            } else {
                assertEquals(size, OrbitSync.size(packed));
                assertArrayEquals(
                    Arrays.stream(roles)
                        .mapToInt(Integer::intValue)
                        .toArray(),
                    OrbitSync.ring(packed));
            }
            int maxRole = OrbitSync.role(packed, 0);
            assertTrue(maxRole >= -1 && maxRole < OrbitRole.values().length);
        }
    }
}
