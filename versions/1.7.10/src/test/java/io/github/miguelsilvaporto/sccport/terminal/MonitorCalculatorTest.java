package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

class MonitorCalculatorTest {

    @Test
    void reportLinesAreParsedAndSortedByLoad() {
        String report = "scc_unofficial:transfer_calculator|basic|busy|90|0|0||1,2,3\n" + "!void|chest|4|5,6,7\n"
            + "scc_unofficial:transfer_calculator|advanced|cold|120|2|9||-4,5,-6\n"
            + "garbage\n"
            + "scc_unofficial:transfer_calculator|singularity|idle|5|0|0||7,8,9";
        List<CalculatorMonitorReport.Entry> entries = CalculatorMonitorReport.parse(report);
        assertEquals(3, entries.size());
        assertEquals(
            "cold",
            entries.get(0)
                .status());
        assertEquals(
            100,
            entries.get(0)
                .load(),
            "loads are clamped to 0..100");
        assertEquals(
            "advanced",
            entries.get(0)
                .tier());
        assertEquals(
            2,
            entries.get(0)
                .busySlots());
        assertEquals(
            9,
            entries.get(0)
                .capacity());
        assertEquals(
            "-4,5,-6",
            entries.get(0)
                .where());
        assertEquals(
            "busy",
            entries.get(1)
                .status());
        assertEquals(
            90,
            entries.get(1)
                .load());
        assertEquals(
            "1,2,3",
            entries.get(1)
                .where());
        assertEquals(
            5,
            entries.get(2)
                .load());
        assertTrue(
            CalculatorMonitorReport.parse(null)
                .isEmpty());
        assertTrue(
            CalculatorMonitorReport.parse("")
                .isEmpty());
    }

    @Test
    void calculatorStateSavesReportSlotAndDisplay() {
        CalculatorMonitorState state = new CalculatorMonitorState();
        state.setReport("a|b|c|1|0|0||1,2,3");
        state.setSlot(9);
        state.setSlot(42);
        assertEquals(9, state.slot(), "slots are clamped to auto plus 1..9");
        state.setSlot(-3);
        assertEquals(0, state.slot());
        state.setSlot(4);
        state.setDisplay3d(true);
        NBTTagCompound tag = new NBTTagCompound();
        state.writeToNBT(tag);
        CalculatorMonitorState loaded = new CalculatorMonitorState();
        loaded.readFromNBT(tag);
        assertEquals(state.report(), loaded.report());
        assertEquals(4, loaded.slot());
        assertTrue(loaded.display3d());
    }

    @Test
    void displayTagExcludesWallBookkeepingAndAppliesWithoutTouchingSync() {
        CalculatorMonitorState state = new CalculatorMonitorState();
        state.setReport("a|b|c|1|0|0||1,2,3");
        state.setSlot(3);
        NBTTagCompound display = state.displayTag();
        assertFalse(display.hasKey("wallStamp"));
        assertFalse(display.hasKey("wallKey"));
        CalculatorMonitorState other = new CalculatorMonitorState();
        other.readFromNBT(display);
        assertEquals(state.report(), other.report());
        assertEquals(3, other.slot());
        assertFalse(
            other.syncTracker()
                .isDirty());
    }

    @Test
    void wallSettingsMergeSlotAndDisplayOnly() {
        CalculatorMonitorState state = new CalculatorMonitorState();
        state.setSlot(5);
        state.setDisplay3d(true);
        NBTTagCompound settings = state.wallSettings();
        CalculatorMonitorState other = new CalculatorMonitorState();
        other.setReport("different");
        other.applyWallSettings(settings);
        assertEquals(5, other.slot());
        assertTrue(other.display3d());
        assertEquals("different", other.report(), "the report is live data and must not be copied");
    }

    @Test
    void loadsUseSixtySamplesAndGoColdAfterIdle() {
        MonitorLoads loads = new MonitorLoads();
        MonitorLoads.Load load = null;
        for (int i = 0; i < 30; i++) {
            load = loads.note("a", true);
        }
        assertEquals(30, load.seen());
        assertEquals(100, load.percent());
        for (int i = 0; i < 30; i++) {
            load = loads.note("a", false);
        }
        assertEquals(60, load.seen());
        assertEquals(50, load.percent());
        assertEquals("idle", MonitorLoads.status(false, load));
        for (int i = 0; i < 61; i++) {
            load = loads.note("a", false);
        }
        assertEquals(MonitorLoads.WINDOW, load.seen());
        assertEquals(48, load.percent(), "the original decays one busy sample per full window");
        assertEquals("cold", MonitorLoads.status(false, load));
        assertEquals("busy", MonitorLoads.status(true, load));
        loads.note("b", true);
        loads.retain(new HashSet<String>(Arrays.asList("a")));
        assertEquals(null, loads.peek("b"));
        assertEquals(load, loads.peek("a"));
        loads.note("a", true);
        assertEquals(0, load.idleSince());
    }

    @Test
    void slotCycleGoesFromAutoThroughNineAndBackToAuto() {
        int slot = 0;
        for (int expected = 1; expected <= 9; expected++) {
            slot = MonitorSlotGesture.next(slot);
            assertEquals(expected, slot);
        }
        assertEquals(0, MonitorSlotGesture.next(slot));
        assertEquals(1, MonitorSlotGesture.next(-4), "negative slots clamp to auto before advancing");
        assertEquals(0, MonitorSlotGesture.next(MonitorSlots.MAX_SLOT));
    }

    @Test
    void wallCapacityUsesTheOriginalSlotFormulas() {
        assertEquals(1.0F, MonitorSlots.scale(1, 1));
        assertEquals(3, MonitorSlots.rows(1, 1));
        assertEquals(1, MonitorSlots.columns(1, 1));
        assertEquals(3, MonitorSlots.capacity(1, 1));
        assertEquals(2.0F, MonitorSlots.scale(4, 4));
        assertEquals(7, MonitorSlots.rows(4, 4));
        assertEquals(1, MonitorSlots.columns(4, 4));
        assertEquals(7, MonitorSlots.capacity(4, 4));
        assertTrue(MonitorSlots.capacity(8, 8) <= 64);
    }
}
