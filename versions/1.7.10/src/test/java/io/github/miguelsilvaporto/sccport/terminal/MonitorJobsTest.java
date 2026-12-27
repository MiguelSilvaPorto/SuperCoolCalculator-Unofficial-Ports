package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.crafter.CrafterJobView;

class MonitorJobsTest {

    static {
        TerminalTestSupport.ensureTileMappings();
    }

    private static final Item ITEM = TerminalTestSupport.registeredItem(64);

    private static CrafterJobView view(int amount, int remaining, int done, int step, int steps, String status) {
        return new CrafterJobView(new ItemStack(ITEM, 1), amount, remaining, 4L, done, step, steps, status, 1L);
    }

    @Test
    void linesUseTheOriginalFormatAndAreCappedAtSix() {
        assertEquals("4x Item - step 1 of 2, Crafting", MonitorLines.format(4, "Item", 1, 2, "Crafting"));
        List<CrafterJobView> jobs = new ArrayList<CrafterJobView>();
        for (int i = 0; i < 8; i++) {
            jobs.add(view(4, 2, 2, 0, 1, ""));
        }
        List<String> lines = MonitorLines.lines(jobs, MonitorLines.MAX_LINES);
        assertEquals(6, lines.size());
        assertTrue(
            lines.get(0)
                .startsWith("4x "));
        assertTrue(
            lines.get(0)
                .contains("step 1 of 1"));
        assertTrue(
            lines.get(0)
                .endsWith("Crafting"));
        assertTrue(
            MonitorLines.lines(null, 6)
                .isEmpty());
        assertTrue(
            MonitorLines.line(view(4, 2, 2, 1, 3, "missing"))
                .contains("step 2 of 3"));
    }

    @Test
    void craftingMonitorSavesSixLinesSamplesAndSyncsItsKind() {
        TileEntityMonitor monitor = new TileEntityMonitor(true);
        assertTrue(monitor.canUpdate());
        assertFalse(new TileEntityMonitor(false).canUpdate());
        monitor.setJobLines(Arrays.asList("one", "two", "three", "four", "five", "six", "seven"));
        assertEquals(
            6,
            monitor.jobLines()
                .size());
        assertEquals(
            "six",
            monitor.jobLines()
                .get(5));
        NBTTagCompound tag = new NBTTagCompound();
        monitor.writeToNBT(tag);
        TileEntityMonitor loaded = new TileEntityMonitor(true);
        loaded.readFromNBT(tag);
        assertEquals(monitor.jobLines(), loaded.jobLines());

        assertNotNull(monitor.getDescriptionPacket());
        assertNull(new TileEntityMonitor(false).getDescriptionPacket());
        TileEntityMonitor synced = new TileEntityMonitor(true);
        S35PacketUpdateTileEntity packet = (S35PacketUpdateTileEntity) monitor.getDescriptionPacket();
        synced.onDataPacket(null, packet);
        assertEquals(monitor.jobLines(), synced.jobLines());

        assertFalse(monitor.sampleNow(null), "no world on this test tile");
    }

    @Test
    void storageMonitorIgnoresJobLines() {
        TileEntityMonitor storage = new TileEntityMonitor(false);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("Crafting", false);
        storage.readFromNBT(tag);
        storage.setJobLines(Arrays.asList("hidden"));
        NBTTagCompound saved = new NBTTagCompound();
        storage.writeToNBT(saved);
        assertFalse(saved.hasKey("JobLines"));
    }
}
