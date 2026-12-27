package io.github.miguelsilvaporto.sccport.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ConjunctionsTest {

    @AfterEach
    void reset() {
        SkyConfig.reset();
    }

    @Test
    void pairsAndParametersMatchTheOriginal() {
        List<SkyObject[]> pairs = Conjunctions.pairs();
        assertEquals(5, pairs.size());
        Set<String> keys = new HashSet<String>();
        for (SkyObject[] pair : pairs) {
            keys.add(pair[0].id() + "+" + pair[1].id());
            assertTrue(Math.abs(pair[0].polarDistance - pair[1].polarDistance) <= 12.0D);
            assertTrue(pair[0].drift != pair[1].drift);
        }
        assertTrue(keys.contains("red_dwarf+yellow_star"));
        assertTrue(keys.contains("yellow_star+blue_giant"));
        assertTrue(keys.contains("yellow_star+neutron_star"));
        assertTrue(keys.contains("blue_giant+neutron_star"));
        assertTrue(keys.contains("blue_giant+singularity"));
        assertFalse(keys.contains("red_dwarf+blue_giant"));
    }

    @Test
    void conjunctionWindowIsTenMinutesAroundTheAlignment() {
        // Red Dwarf (phase 0, drift 0) and Yellow Star (phase 144, drift 12) align every 30 days:
        // 144 / 12 = 12 days; the first peak from day 0 is day 18 = 432,000 ticks.
        Conjunctions.Event event = Conjunctions.nextOf(SkyObject.RED_DWARF, SkyObject.YELLOW_STAR, 0L);
        assertEquals(432000L, event.peak());
        assertEquals(426000L, event.start());
        assertEquals(438000L, event.end());
        assertTrue(event.activeAt(432000L));
        assertTrue(event.activeAt(426000L));
        assertFalse(event.activeAt(425999L));
        assertFalse(event.activeAt(438000L));
        assertTrue(event.involves(SkyObject.RED_DWARF));
        assertTrue(event.involves(SkyObject.YELLOW_STAR));
        assertFalse(event.involves(SkyObject.BLUE_GIANT));
        assertEquals(11.0D, event.separation(), 0.0D);
        assertEquals("red_dwarf+yellow_star@432000", event.key());

        Conjunctions.Event active = Conjunctions.nextOf(SkyObject.BLUE_GIANT, SkyObject.NEUTRON_STAR, 48000L);
        // Blue Giant (288, -9) and Neutron Star (196, +30): 360/39 days = 9.2308 d; first peak 56,615.
        assertEquals(56615L, active.peak());
        assertEquals(50615L, active.start());
        assertEquals(62615L, active.end());
        assertTrue(active.activeAt(56615L));
        assertTrue(active.activeAt(50615L));
        assertFalse(active.activeAt(50614L));
        assertFalse(active.activeAt(62615L));
        assertEquals(
            1,
            Conjunctions.active(56615L)
                .size());
        assertEquals(2.0D, Conjunctions.factor(SkyObject.BLUE_GIANT, 56615L), 0.0D);
        assertEquals(2.0D, Conjunctions.factor(SkyObject.NEUTRON_STAR, 56615L), 0.0D);
        assertEquals(1.0D, Conjunctions.factor(SkyObject.RED_DWARF, 56615L), 0.0D);
        assertTrue(
            Conjunctions.active(50614L)
                .isEmpty());
        assertEquals(
            56615L,
            Conjunctions.next(0L)
                .peak());
        assertEquals(
            432000L,
            Conjunctions.next(425999L)
                .peak());

        // The next window after the Blue Giant + Neutron Star peak is one period later.
        Conjunctions.Event following = Conjunctions.nextOf(SkyObject.BLUE_GIANT, SkyObject.NEUTRON_STAR, 62615L);
        assertEquals(278154L, following.peak());
        assertEquals(272154L, following.start());
    }

    @Test
    void conjunctionCanBeSwitchedOffAndClockFormats() {
        assertTrue(Conjunctions.enabled());
        SkyConfig.setConjunctions(false);
        assertFalse(Conjunctions.enabled());
        assertTrue(
            Conjunctions.active(48000L)
                .isEmpty());
        assertNull(Conjunctions.next(0L));
        assertEquals(1.0D, Conjunctions.factor(SkyObject.RED_DWARF, 432000L), 0.0D);
        assertEquals("0:00", Conjunctions.clock(-5L));
        assertEquals("0:00", Conjunctions.clock(0L));
        assertEquals("1:00", Conjunctions.clock(1200L));
        assertEquals("1:00:00", Conjunctions.clock(72000L));
        assertEquals("1:01:01", Conjunctions.clock(73220L));
        assertNotNull(new Object());
    }
}
