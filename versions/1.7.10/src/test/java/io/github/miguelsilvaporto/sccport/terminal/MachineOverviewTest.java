package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class MachineOverviewTest {

    private static MachineOverview.Row row(int state, String name, int x) {
        return new MachineOverview.Row(
            state,
            "minecraft:furnace",
            name,
            x,
            64,
            0,
            "scc.machines.state.idle",
            "",
            "",
            0L,
            0L);
    }

    @Test
    void passesMatchesEachStateFilter() {
        MachineOverview.Row idle = row(MachineOverview.FREE, "Idle", 0);
        MachineOverview.Row working = row(MachineOverview.WORKING, "Working", 0);
        MachineOverview.Row blocked = row(MachineOverview.BLOCKED, "Blocked", 0);
        MachineOverview.Row unloaded = row(MachineOverview.UNLOADED, "Unloaded", 0);
        assertTrue(MachineOverview.passes(idle, MachineOverview.FILTER_ALL));
        assertTrue(MachineOverview.passes(blocked, MachineOverview.FILTER_BLOCKED));
        assertFalse(MachineOverview.passes(working, MachineOverview.FILTER_BLOCKED));
        assertTrue(MachineOverview.passes(working, MachineOverview.FILTER_WORKING));
        assertTrue(MachineOverview.passes(idle, MachineOverview.FILTER_FREE));
        assertTrue(MachineOverview.passes(unloaded, MachineOverview.FILTER_UNLOADED));
        assertFalse(MachineOverview.passes(null, MachineOverview.FILTER_ALL));
    }

    @Test
    void countsEveryState() {
        List<MachineOverview.Row> rows = new ArrayList<MachineOverview.Row>();
        rows.add(row(MachineOverview.FREE, "a", 0));
        rows.add(row(MachineOverview.WORKING, "b", 0));
        rows.add(row(MachineOverview.WORKING, "c", 0));
        rows.add(row(MachineOverview.BLOCKED, "d", 0));
        rows.add(row(MachineOverview.UNLOADED, "e", 0));
        int[] counts = MachineOverview.counts(rows);
        assertEquals(1, counts[MachineOverview.FREE]);
        assertEquals(2, counts[MachineOverview.WORKING]);
        assertEquals(1, counts[MachineOverview.BLOCKED]);
        assertEquals(1, counts[MachineOverview.UNLOADED]);
    }

    @Test
    void stateSortPutsBlockedWorkingIdleThenUnloaded() {
        List<MachineOverview.Row> rows = new ArrayList<MachineOverview.Row>();
        rows.add(row(MachineOverview.FREE, "idle", 0));
        rows.add(row(MachineOverview.UNLOADED, "gone", 0));
        rows.add(row(MachineOverview.WORKING, "busy", 0));
        rows.add(row(MachineOverview.BLOCKED, "stuck", 0));
        List<MachineOverview.Row> view = MachineOverview
            .view(rows, MachineOverview.FILTER_ALL, MachineOverview.SORT_STATE, 0.0D, 0.0D, 0.0D);
        assertEquals("stuck", view.get(0).name);
        assertEquals("busy", view.get(1).name);
        assertEquals("gone", view.get(2).name);
        assertEquals("idle", view.get(3).name);
    }

    @Test
    void nameSortIsCaseInsensitiveAndFilterAppliesFirst() {
        List<MachineOverview.Row> rows = new ArrayList<MachineOverview.Row>();
        rows.add(row(MachineOverview.WORKING, "zeta", 0));
        rows.add(row(MachineOverview.BLOCKED, "Beta", 0));
        rows.add(row(MachineOverview.WORKING, "alpha", 0));
        List<MachineOverview.Row> view = MachineOverview
            .view(rows, MachineOverview.FILTER_WORKING, MachineOverview.SORT_NAME, 0.0D, 0.0D, 0.0D);
        assertEquals(2, view.size());
        assertEquals("alpha", view.get(0).name);
        assertEquals("zeta", view.get(1).name);
    }

    @Test
    void nearSortUsesPlayerPositionAsTieBreakerAfterDistance() {
        List<MachineOverview.Row> rows = new ArrayList<MachineOverview.Row>();
        rows.add(new MachineOverview.Row(MachineOverview.FREE, "", "far", 100, 64, 0, "", "", "", 0L, 0L));
        rows.add(new MachineOverview.Row(MachineOverview.FREE, "", "near", 2, 64, 0, "", "", "", 0L, 0L));
        rows.add(new MachineOverview.Row(MachineOverview.FREE, "", "near-b", 1, 64, 0, "", "", "", 0L, 0L));
        List<MachineOverview.Row> view = MachineOverview
            .view(rows, MachineOverview.FILTER_ALL, MachineOverview.SORT_NEAR, 0.0D, 64.0D, 0.0D);
        assertEquals("near-b", view.get(0).name);
        assertEquals("near", view.get(1).name);
        assertEquals("far", view.get(2).name);
    }

    @Test
    void waitingStatesBlockAndActiveStatesWork() {
        assertEquals(MachineOverview.BLOCKED, MachineOverview.stateOf("WAITING_MACHINE"));
        assertEquals(MachineOverview.BLOCKED, MachineOverview.stateOf("WAITING_OUTPUT_FULL"));
        assertEquals(MachineOverview.BLOCKED, MachineOverview.stateOf("MACHINE_FULL"));
        assertEquals(MachineOverview.BLOCKED, MachineOverview.stateOf("STORAGE_FULL"));
        assertEquals(MachineOverview.WORKING, MachineOverview.stateOf("PREPARING"));
        assertEquals(MachineOverview.WORKING, MachineOverview.stateOf("PULLING"));
        assertEquals(MachineOverview.WORKING, MachineOverview.stateOf("IDLE"));
        assertEquals(MachineOverview.WORKING, MachineOverview.stateOf(""));
        assertEquals(MachineOverview.WORKING, MachineOverview.stateOf(null));
    }

    @Test
    void filterAndSortLanguageKeysCoverEveryPosition() {
        for (int i = 0; i < MachineOverview.FILTER_KEYS.length; i++) {
            assertEquals(MachineOverview.FILTER_KEYS[i], MachineOverview.filterKey(i));
        }
        for (int i = 0; i < MachineOverview.SORT_KEYS.length; i++) {
            assertEquals(MachineOverview.SORT_KEYS[i], MachineOverview.sortKey(i));
        }
        assertEquals(MachineOverview.FILTER_KEYS[0], MachineOverview.filterKey(-5));
        assertEquals(
            MachineOverview.FILTER_KEYS[MachineOverview.FILTER_KEYS.length - 1],
            MachineOverview.filterKey(99));
        assertEquals(MachineOverview.SORT_KEYS[0], MachineOverview.sortKey(-5));
        assertEquals(MachineOverview.SORT_KEYS[MachineOverview.SORT_KEYS.length - 1], MachineOverview.sortKey(99));
    }
}
