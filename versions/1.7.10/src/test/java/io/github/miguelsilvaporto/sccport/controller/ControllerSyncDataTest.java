package io.github.miguelsilvaporto.sccport.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

class ControllerSyncDataTest {

    @Test
    void payloadRoundTripsRulesOrdersSettingsMapAndRecipeTypes() {
        List<ControllerSyncData.MapSite> sites = Arrays.asList(
            new ControllerSyncData.MapSite(1, 64, 2, "controller", "Calculator Controller"),
            new ControllerSyncData.MapSite(1, 64, 3, "cable", "Cable"));
        ControllerSyncData original = new ControllerSyncData(
            "line1\nline2",
            "rule-line",
            3,
            -1,
            Arrays.asList("minecraft:crafting", "test:furnace"),
            sites,
            2,
            true);
        ControllerSyncData decoded = ControllerSyncData.fromBytes(original.toBytes());
        assertNotNull(decoded);
        assertEquals("line1\nline2", decoded.getRulesText());
        assertEquals("rule-line", decoded.getOrdersText());
        assertEquals(3, decoded.getCompressMode());
        assertEquals(-1, decoded.getOrderTimeout());
        assertEquals(Arrays.asList("minecraft:crafting", "test:furnace"), decoded.getRecipeTypes());
        assertEquals(
            2,
            decoded.getMapSites()
                .size());
        assertEquals(
            1,
            decoded.getMapSites()
                .get(0)
                .x());
        assertEquals(
            64,
            decoded.getMapSites()
                .get(0)
                .y());
        assertEquals(
            2,
            decoded.getMapSites()
                .get(0)
                .z());
        assertEquals(
            "controller",
            decoded.getMapSites()
                .get(0)
                .kind());
        assertEquals(
            "Calculator Controller",
            decoded.getMapSites()
                .get(0)
                .name());
        assertEquals(2, decoded.getAsleepCount());
        assertTrue(decoded.isTruncated());
        assertTrue(original.sameState(decoded));
    }

    @Test
    void corruptOrOversizedPayloadsAreRejectedAndSameStateChecksContent() {
        assertNull(ControllerSyncData.fromBytes(null));
        assertNull(ControllerSyncData.fromBytes(new byte[0]));
        assertNull(ControllerSyncData.fromBytes(new byte[] { 1, 2, 3 }));
        assertNull(ControllerSyncData.fromBytes(new byte[ControllerSyncData.MAX_PAYLOAD_BYTES + 1]));
        ControllerSyncData base = new ControllerSyncData(
            "rules",
            "orders",
            0,
            0,
            Collections.<String>emptyList(),
            Collections.<ControllerSyncData.MapSite>emptyList(),
            0,
            false);
        assertTrue(base.sameState(base));
        assertFalse(base.sameState(null));
        ControllerSyncData other = new ControllerSyncData(
            "rules2",
            "orders",
            0,
            0,
            Collections.<String>emptyList(),
            Collections.<ControllerSyncData.MapSite>emptyList(),
            0,
            false);
        assertFalse(base.sameState(other));
        assertFalse(
            base.sameState(
                new ControllerSyncData(
                    "rules",
                    "orders",
                    1,
                    0,
                    Collections.<String>emptyList(),
                    Collections.<ControllerSyncData.MapSite>emptyList(),
                    0,
                    false)));
    }
}
