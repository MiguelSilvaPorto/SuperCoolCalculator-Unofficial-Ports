package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TerminalSoundThrottleTest {

    @Test
    void atMostOnceEveryFiveTicksPerPlayer() {
        TerminalSoundThrottle throttle = new TerminalSoundThrottle();
        assertTrue(throttle.allows("alice", 100L));
        assertFalse(throttle.allows("alice", 101L));
        assertFalse(throttle.allows("alice", 104L));
        assertTrue(throttle.allows("alice", 105L));
        assertFalse(throttle.allows("alice", 106L));
        assertFalse(throttle.allows("alice", 109L));
        assertTrue(throttle.allows("alice", 110L));
    }

    @Test
    void playersAreThrottledSeparatelyAndSkippedCallsDoNotResetTheGap() {
        TerminalSoundThrottle throttle = new TerminalSoundThrottle();
        assertTrue(throttle.allows("alice", 50L));
        assertTrue(throttle.allows("bob", 50L));
        assertFalse(throttle.allows("bob", 52L));
        assertFalse(throttle.allows("alice", 54L));
        assertTrue(throttle.allows("bob", 55L));
        assertTrue(throttle.allows("alice", 55L));
        assertFalse(throttle.allows(null, 100L));
        throttle.clear();
        assertTrue(throttle.allows("alice", 56L));
    }

    @Test
    void serverSoundNamesAndOriginalVolumeMatchTheResources() {
        assertEquals("scc_unofficial:item_stored", TerminalSounds.ITEM_STORED);
        assertEquals("scc_unofficial:item_taken", TerminalSounds.ITEM_TAKEN);
        assertEquals(0.5F, TerminalSounds.ITEM_VOLUME);
        assertEquals(1.0F, TerminalSounds.ITEM_PITCH);
        assertEquals(5, TerminalSoundThrottle.GAP_TICKS);
    }
}
