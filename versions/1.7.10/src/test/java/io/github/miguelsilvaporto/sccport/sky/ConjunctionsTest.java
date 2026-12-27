package io.github.miguelsilvaporto.sccport.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Checks conjunction pairs, peaks, windows and factors against values calculated from the SCC 1.7.3
 * Conjunctions.java formulas (nextOf, active, factor).
 */
class ConjunctionsTest {

    @Test
    void pairsMatchOriginalSelection() {
        assertEquals(5, Conjunctions.pairCount());
        List<SkyObject[]> pairs = Conjunctions.pairs();
        assertEquals(5, pairs.size());
        assertPair(pairs.get(0), SkyObject.RED_DWARF, SkyObject.YELLOW_STAR);
        assertPair(pairs.get(1), SkyObject.YELLOW_STAR, SkyObject.BLUE_GIANT);
        assertPair(pairs.get(2), SkyObject.YELLOW_STAR, SkyObject.NEUTRON_STAR);
        assertPair(pairs.get(3), SkyObject.BLUE_GIANT, SkyObject.NEUTRON_STAR);
        assertPair(pairs.get(4), SkyObject.BLUE_GIANT, SkyObject.SINGULARITY);
        for (int i = 0; i < pairs.size(); i++) {
            assertEquals(Conjunctions.pairA(i), pairs.get(i)[0]);
            assertEquals(Conjunctions.pairB(i), pairs.get(i)[1]);
        }
        assertEquals(12.0, Conjunctions.MAX_SEPARATION, 0.0);
        assertEquals(12000L, Conjunctions.WINDOW);
        assertEquals(6000L, Conjunctions.HALF_WINDOW);
        assertEquals(2.0, Conjunctions.BONUS, 0.0);
    }

    private static void assertPair(SkyObject[] pair, SkyObject a, SkyObject b) {
        assertEquals(a, pair[0]);
        assertEquals(b, pair[1]);
    }

    @Test
    void firstPeaksAndNextPeaksMatchOriginalNextOf() {
        Object[][] expected = {
            // a, b, first peak from day 0, next peak after that window
            { SkyObject.RED_DWARF, SkyObject.YELLOW_STAR, 432000L, 1152000L },
            { SkyObject.YELLOW_STAR, SkyObject.BLUE_GIANT, 164571L, 576000L },
            { SkyObject.YELLOW_STAR, SkyObject.NEUTRON_STAR, 410667L, 890667L },
            { SkyObject.BLUE_GIANT, SkyObject.NEUTRON_STAR, 56615L, 278154L },
            { SkyObject.BLUE_GIANT, SkyObject.SINGULARITY, 436000L, 1156000L } };
        for (Object[] row : expected) {
            SkyObject a = (SkyObject) row[0];
            SkyObject b = (SkyObject) row[1];
            long first = ((Long) row[2]).longValue();
            long next = ((Long) row[3]).longValue();
            assertEquals(first, Conjunctions.nextPeak(a, b, 0L), a.id() + "+" + b.id());
            assertEquals(first, Conjunctions.nextPeak(a, b, first - 6000L), a.id() + "+" + b.id());
            assertEquals(first, Conjunctions.nextPeak(a, b, first + 5999L), a.id() + "+" + b.id());
            assertEquals(next, Conjunctions.nextPeak(a, b, first + 6000L), a.id() + "+" + b.id());
            assertEquals(
                first,
                Conjunctions.nextOf(a, b, 0L)
                    .peak());
        }
    }

    @Test
    void activeWindowUsesInclusiveStartAndExclusiveEnd() {
        long[] peaks = { 432000L, 164571L, 410667L, 56615L, 436000L };
        for (long peak : peaks) {
            assertTrue(Conjunctions.isActive(peak, peak - 6000L));
            assertTrue(Conjunctions.isActive(peak, peak - 1L));
            assertTrue(Conjunctions.isActive(peak, peak));
            assertTrue(Conjunctions.isActive(peak, peak + 5999L));
            assertFalse(Conjunctions.isActive(peak, peak + 6000L));
            assertFalse(Conjunctions.isActive(peak, peak - 6001L));
        }
        Conjunctions.Event event = new Conjunctions.Event(SkyObject.RED_DWARF, SkyObject.YELLOW_STAR, 432000L);
        assertEquals(426000L, event.start());
        assertEquals(438000L, event.end());
        assertEquals("red_dwarf+yellow_star@432000", event.key());
        assertTrue(event.activeAt(426000L));
        assertFalse(event.activeAt(438000L));
        assertTrue(event.involves(SkyObject.RED_DWARF));
        assertTrue(event.involves(SkyObject.YELLOW_STAR));
        assertFalse(event.involves(SkyObject.BLUE_GIANT));
        assertEquals(11.0, event.separation(), 1e-12);
    }

    @Test
    void activeListsAndFactorsMatchOriginal() {
        List<Conjunctions.Event> none = Conjunctions.active(144000L);
        assertTrue(none.isEmpty());
        for (SkyObject object : SkyObject.values()) {
            assertEquals(1.0, Conjunctions.factor(object, 0L), 0.0);
            assertEquals(1.0, Conjunctions.factor(object, 144000L), 0.0);
        }

        List<Conjunctions.Event> at432000 = Conjunctions.active(432000L);
        assertEquals(2, at432000.size());
        boolean hasRedYellow = false;
        boolean hasBlueSingularity = false;
        for (Conjunctions.Event event : at432000) {
            assertTrue(event.activeAt(432000L));
            if (event.a() == SkyObject.RED_DWARF && event.b() == SkyObject.YELLOW_STAR) {
                assertEquals(432000L, event.peak());
                hasRedYellow = true;
            }
            if (event.a() == SkyObject.BLUE_GIANT && event.b() == SkyObject.SINGULARITY) {
                assertEquals(436000L, event.peak());
                hasBlueSingularity = true;
            }
        }
        assertTrue(hasRedYellow);
        assertTrue(hasBlueSingularity);
        assertEquals(2.0, Conjunctions.factor(SkyObject.RED_DWARF, 432000L), 0.0);
        assertEquals(2.0, Conjunctions.factor(SkyObject.YELLOW_STAR, 432000L), 0.0);
        assertEquals(2.0, Conjunctions.factor(SkyObject.BLUE_GIANT, 432000L), 0.0);
        assertEquals(2.0, Conjunctions.factor(SkyObject.SINGULARITY, 432000L), 0.0);
        assertEquals(1.0, Conjunctions.factor(SkyObject.NEUTRON_STAR, 432000L), 0.0);

        List<Conjunctions.Event> onlyBlueNeutron = Conjunctions.active(56615L);
        assertEquals(1, onlyBlueNeutron.size());
        assertEquals(
            SkyObject.BLUE_GIANT,
            onlyBlueNeutron.get(0)
                .a());
        assertEquals(
            SkyObject.NEUTRON_STAR,
            onlyBlueNeutron.get(0)
                .b());
        assertEquals(2.0, Conjunctions.factor(SkyObject.BLUE_GIANT, 56615L), 0.0);
        assertEquals(2.0, Conjunctions.factor(SkyObject.NEUTRON_STAR, 56615L), 0.0);
        assertEquals(1.0, Conjunctions.factor(SkyObject.RED_DWARF, 56615L), 0.0);
        assertEquals(1.0, Conjunctions.factor(SkyObject.YELLOW_STAR, 56615L), 0.0);
        assertEquals(1.0, Conjunctions.factor(SkyObject.SINGULARITY, 56615L), 0.0);

        Conjunctions.Event next = Conjunctions.next(0L);
        assertNotNull(next);
        assertEquals(SkyObject.BLUE_GIANT, next.a());
        assertEquals(SkyObject.NEUTRON_STAR, next.b());
        assertEquals(56615L, next.peak());

        Conjunctions.Event after432000 = Conjunctions.next(432000L);
        assertNotNull(after432000);
        assertEquals(SkyObject.BLUE_GIANT, after432000.a());
        assertEquals(SkyObject.NEUTRON_STAR, after432000.b());
        assertEquals(499692L, after432000.peak());
    }
}
