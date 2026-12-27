package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

class MonitorSyncTest {

    @Test
    void sendsOnlyWhenTheDisplayedSnapshotChanged() {
        MonitorSyncTracker tracker = new MonitorSyncTracker();
        NBTTagCompound first = new NBTTagCompound();
        first.setLong("Count", 10L);
        assertTrue(tracker.note(first));
        assertTrue(tracker.isDirty());
        NBTTagCompound same = new NBTTagCompound();
        same.setLong("Count", 10L);
        assertFalse(tracker.note(same), "the same number must not mark the monitor dirty again");
        NBTTagCompound changed = new NBTTagCompound();
        changed.setLong("Count", 11L);
        assertTrue(tracker.note(changed));
    }

    @Test
    void nobodySeesItMeansNothingIsSentAndTheChangeWaits() {
        MonitorSyncTracker tracker = new MonitorSyncTracker();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setLong("Count", 5L);
        tracker.note(tag);
        assertFalse(tracker.canSend(100L, false), "no visible players: no packet");
        assertTrue(tracker.isDirty(), "the pending change must wait for a viewer");
        assertTrue(tracker.canSend(105L, true), "when somebody arrives the waiting change is sent");
    }

    @Test
    void atMostFourUpdatesPerSecond() {
        MonitorSyncTracker tracker = new MonitorSyncTracker();
        int sent = 0;
        for (int tick = 0; tick < 20; tick++) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setLong("Count", tick);
            if (tracker.note(tag) && tracker.canSend(tick, true)) {
                tracker.sent(tick);
                sent++;
            }
        }
        assertEquals(4, sent, "5 ticks between sends means at most 4 packets in 20 ticks");
    }

    @Test
    void unchangedValueIsNeverSentEvenWithViewers() {
        MonitorSyncTracker tracker = new MonitorSyncTracker();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setLong("Count", 7L);
        tracker.note(tag);
        assertTrue(tracker.canSend(0L, true));
        tracker.sent(0L);
        for (long tick = 5L; tick < 100L; tick += 5L) {
            tracker.note(tag);
            assertFalse(tracker.canSend(tick, true));
        }
    }

    @Test
    void reachUsesTheOriginal32BlockViewDistance() {
        assertTrue(MonitorReach.canSee(0, 0, 0, 0.5D, 0.5D, 32.0D));
        assertFalse(MonitorReach.canSee(0, 0, 0, 0.5D, 0.5D, 32.6D));
        assertFalse(MonitorReach.canSee(0, 0, 0, 100.0D, 0.5D, 0.5D));
        assertTrue(
            MonitorReach.canSee(
                10,
                20,
                30,
                10.5D + 30.0D,
                20.5D,
                30.5D));
    }
}
