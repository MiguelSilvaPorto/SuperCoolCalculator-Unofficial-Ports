package io.github.miguelsilvaporto.sccport.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

/**
 * Checks SkyObject against reference values computed from the original SCC 1.7.3 SkyObject.java formulas:
 * every object at 8 times of day over 10 days, plus visibility, moon phases and constants.
 */
class SkyObjectReferenceTest {

    @Test
    void matchesReferenceTableForAllObjectsAtEightTimesOverTenDays() throws Exception {
        InputStream in = getClass().getResourceAsStream("/sky/sky_objects_reference.csv");
        assertNotNull(in, "missing reference table");
        int rows = 0;
        int[] perObject = new int[SkyObject.values().length];
        int[] perDay = new int[10];
        int[] ticks = { 0, 3000, 6000, 9000, 12000, 15000, 18000, 21000 };
        boolean[][] seen = new boolean[10 * SkyObject.values().length][8];
        double minAltitude = Double.POSITIVE_INFINITY;
        double maxAltitude = Double.NEGATIVE_INFINITY;

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty() || line.startsWith("#") || line.startsWith("object,")) {
                    continue;
                }
                String[] f = line.split(",");
                SkyObject object = SkyObject.byId(f[0]);
                assertNotNull(object, "unknown object in reference row: " + f[0]);
                int day = Integer.parseInt(f[1]);
                int tickOfDay = Integer.parseInt(f[2]);
                long dayTime = Long.parseLong(f[3]);
                float partialTick = Float.parseFloat(f[4]);
                double expectedOrbit = Double.parseDouble(f[5]);
                double expectedX = Double.parseDouble(f[6]);
                double expectedY = Double.parseDouble(f[7]);
                double expectedZ = Double.parseDouble(f[8]);
                double expectedAltitude = Double.parseDouble(f[9]);
                double expectedHeight = Double.parseDouble(f[10]);

                assertEquals(day * 24000L + tickOfDay, dayTime);
                assertEquals(1.0, expectedX * expectedX + expectedY * expectedY + expectedZ * expectedZ, 1e-10);

                double turn = SkyObject.turn(dayTime, partialTick);
                assertEquals(expectedOrbit, object.orbitDegrees(turn), 1e-9, "orbit " + f[0] + " day " + day);
                double[] dir = new double[3];
                object.direction(turn, dir);
                assertEquals(expectedX, dir[0], 1e-12, "dirX " + f[0] + " day " + day);
                assertEquals(expectedY, dir[1], 1e-12, "dirY " + f[0] + " day " + day);
                assertEquals(expectedZ, dir[2], 1e-12, "dirZ " + f[0] + " day " + day);
                assertEquals(expectedAltitude, object.altitude(turn), 1e-9, "altitude " + f[0] + " day " + day);
                assertEquals(expectedHeight, object.heightFactor(turn), 1e-9, "heightFactor " + f[0] + " day " + day);

                minAltitude = Math.min(minAltitude, expectedAltitude);
                maxAltitude = Math.max(maxAltitude, expectedAltitude);
                rows++;
                perObject[object.ordinal()]++;
                perDay[day]++;
                int tickIndex = -1;
                for (int t = 0; t < ticks.length; t++) {
                    if (ticks[t] == tickOfDay) {
                        tickIndex = t;
                    }
                }
                assertTrue(tickIndex >= 0, "unexpected tick of day " + tickOfDay);
                assertTrue(!seen[day * SkyObject.values().length + object.ordinal()][tickIndex], "duplicate row");
                seen[day * SkyObject.values().length + object.ordinal()][tickIndex] = true;
            }
        }

        assertEquals(400, rows);
        for (int i = 0; i < perObject.length; i++) {
            assertEquals(80, perObject[i]);
        }
        for (int day = 0; day < 10; day++) {
            assertEquals(40, perDay[day]);
        }
        for (boolean[] daySeen : seen) {
            for (boolean value : daySeen) {
                assertTrue(value, "missing reference combination");
            }
        }
        assertTrue(maxAltitude - minAltitude > 80.0, "reference table should span the sky");
    }

    @Test
    void turnAndOrbitFollowOriginalFormulas() {
        assertEquals(0.0, SkyObject.turn(0L, 0.0F), 0.0);
        assertEquals(1.0, SkyObject.turn(24000L, 0.0F), 0.0);
        assertEquals(6000.5 / 24000.0, SkyObject.turn(6000L, 0.5F), 0.0);
        assertEquals(-1.0, SkyObject.turn(-24000L, 0.0F), 0.0);

        assertEquals(360.0, SkyObject.RED_DWARF.orbitDegrees(1.0), 1e-12);
        assertEquals(516.0, SkyObject.YELLOW_STAR.orbitDegrees(1.0), 1e-12);
        assertEquals(639.0, SkyObject.BLUE_GIANT.orbitDegrees(1.0), 1e-12);
        assertEquals(586.0, SkyObject.NEUTRON_STAR.orbitDegrees(1.0), 1e-12);
        assertEquals(433.0, SkyObject.SINGULARITY.orbitDegrees(1.0), 1e-12);
        assertEquals(144.0, SkyObject.YELLOW_STAR.orbitDegrees(0.0), 1e-12);
    }

    @Test
    void constantsMatchOriginalEnum() {
        assertEquals(13.0, SkyObject.RED_DWARF.polarDistance, 0.0);
        assertEquals(0.0, SkyObject.RED_DWARF.phase, 0.0);
        assertEquals(5.0F, SkyObject.RED_DWARF.size, 0.0F);
        assertEquals(16738894, SkyObject.RED_DWARF.color);
        assertEquals(0.0, SkyObject.RED_DWARF.drift, 0.0);

        assertEquals(24.0, SkyObject.YELLOW_STAR.polarDistance, 0.0);
        assertEquals(144.0, SkyObject.YELLOW_STAR.phase, 0.0);
        assertEquals(6.5F, SkyObject.YELLOW_STAR.size, 0.0F);
        assertEquals(16765514, SkyObject.YELLOW_STAR.color);
        assertEquals(12.0, SkyObject.YELLOW_STAR.drift, 0.0);

        assertEquals(34.0, SkyObject.BLUE_GIANT.polarDistance, 0.0);
        assertEquals(288.0, SkyObject.BLUE_GIANT.phase, 0.0);
        assertEquals(9.0F, SkyObject.BLUE_GIANT.size, 0.0F);
        assertEquals(7316223, SkyObject.BLUE_GIANT.color);
        assertEquals(-9.0, SkyObject.BLUE_GIANT.drift, 0.0);

        assertEquals(27.0, SkyObject.NEUTRON_STAR.polarDistance, 0.0);
        assertEquals(196.0, SkyObject.NEUTRON_STAR.phase, 0.0);
        assertEquals(3.5F, SkyObject.NEUTRON_STAR.size, 0.0F);
        assertEquals(15135999, SkyObject.NEUTRON_STAR.color);
        assertEquals(30.0, SkyObject.NEUTRON_STAR.drift, 0.0);

        assertEquals(43.0, SkyObject.SINGULARITY.polarDistance, 0.0);
        assertEquals(70.0, SkyObject.SINGULARITY.phase, 0.0);
        assertEquals(11.0F, SkyObject.SINGULARITY.size, 0.0F);
        assertEquals(16754768, SkyObject.SINGULARITY.color);
        assertEquals(3.0, SkyObject.SINGULARITY.drift, 0.0);

        assertEquals("red_dwarf", SkyObject.RED_DWARF.id());
        assertEquals("yellow_star", SkyObject.YELLOW_STAR.id());
        assertEquals("blue_giant", SkyObject.BLUE_GIANT.id());
        assertEquals("neutron_star", SkyObject.NEUTRON_STAR.id());
        assertEquals("singularity", SkyObject.SINGULARITY.id());
    }

    @Test
    void moonPhaseMatchesOriginalFormula() {
        assertEquals(0, SkyObject.moonPhase(0L));
        assertEquals(1, SkyObject.moonPhase(24000L));
        assertEquals(7, SkyObject.moonPhase(168000L));
        assertEquals(0, SkyObject.moonPhase(192000L));
        assertEquals(7, SkyObject.moonPhase(-24000L));
        assertEquals(0, SkyObject.moonPhase(12345L));
    }

    @Test
    void visibilityMatchesOriginalFormula() {
        float[] times = { 0.0F, 0.25F, 0.375F, 0.5F, 0.75F, 0.875F };
        float[] rains = { 0.0F, 0.5F, 1.0F };
        float[][] expected = { { 0.42F, 0.294F, 0.16799998F }, { 0.7462501F, 0.52237505F, 0.29850003F },
            { 1.0F, 0.7F, 0.39999998F }, { 1.0F, 0.7F, 0.39999998F }, { 0.74625F, 0.522375F, 0.29849997F },
            { 0.42F, 0.294F, 0.16799998F } };
        for (int i = 0; i < times.length; i++) {
            for (int r = 0; r < rains.length; r++) {
                assertEquals(
                    expected[i][r],
                    SkyObject.visibility(times[i], rains[r]),
                    1e-6F,
                    "visibility at time " + times[i] + " rain " + rains[r]);
            }
        }
    }

    @Test
    void byIdAcceptsIdsEnumNamesAndDashes() {
        for (SkyObject object : SkyObject.values()) {
            assertEquals(object, SkyObject.byId(object.id()));
            assertEquals(object, SkyObject.byId(object.name()));
            assertEquals(object, SkyObject.byId(" " + object.name() + " "));
            assertEquals(
                object,
                SkyObject.byId(
                    object.id()
                        .replace('_', '-')));
        }
        assertNull(SkyObject.byId(null));
        assertNull(SkyObject.byId(""));
        assertNull(SkyObject.byId("black_hole"));
        assertNull(SkyObject.byId("red dwarf"));
    }
}
