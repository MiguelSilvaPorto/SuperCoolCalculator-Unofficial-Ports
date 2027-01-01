/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Load shedding: group order and classification, as the original.
 */
package io.github.miguelsilvaporto.sccport.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

/** The network groups match the original's sheddable order and names. */
class PowerGroupsTest {

    @Test
    void defaultOrderListsOnlySheddableGroupsInRankOrder() {
        List<String> order = PowerGroups.defaultOrder();
        assertEquals(
            Arrays.asList(
                "harvesters",
                "distributor",
                "charging",
                "export",
                "forge",
                "accelerators",
                "machines",
                "crafters"),
            order);
    }

    @Test
    void coreGroupsAreKnownButNotSheddable() {
        for (String id : Arrays.asList("cables", "storage", "terminals", "wireless", "logistics", "other", "defense")) {
            PowerGroups.Group group = PowerGroups.groupById(id);
            assertNotNull(group, id);
            assertFalse(group.sheddable(), id);
            assertFalse(
                PowerGroups.defaultOrder()
                    .contains(id),
                id);
        }
    }

    @Test
    void sheddableGroupsAreKnown() {
        for (String id : PowerGroups.defaultOrder()) {
            PowerGroups.Group group = PowerGroups.groupById(id);
            assertNotNull(group, id);
            assertTrue(group.sheddable(), id);
        }
    }

    @Test
    void groupColoursAreStable() {
        assertEquals(
            0xFF9B99C0,
            PowerGroups.groupById("crafters")
                .colour());
        assertEquals(
            0xFF9BE066,
            PowerGroups.groupById("cables")
                .colour());
        assertEquals(
            0xFFFF8A2A,
            PowerGroups.groupById("machines")
                .colour());
    }

    @Test
    void sourceColoursFallBackForUnknown() {
        assertEquals(0xFF93B1C4, PowerGroups.sourceColour("other"));
        assertTrue((PowerGroups.sourceColour("transfer@minecraft:furnace") & 0xFF000000) == 0xFF000000);
    }
}
