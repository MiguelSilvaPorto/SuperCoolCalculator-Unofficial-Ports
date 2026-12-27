package io.github.miguelsilvaporto.sccport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class InfoThrottleTest {

    @Test
    void sendsAtMostTwiceASecondWhileTicking() {
        InfoThrottle throttle = new InfoThrottle();
        int sends = 0;
        long lastSend = Long.MIN_VALUE;
        for (long tick = 0; tick <= 500; tick++) {
            boolean due = throttle.due(tick);
            if (due) {
                sends++;
                if (lastSend != Long.MIN_VALUE) {
                    assertTrue(tick - lastSend >= 10L, "sent again after " + (tick - lastSend) + " ticks");
                }
                lastSend = tick;
            }
        }
        assertEquals(51, sends);
        assertEquals(0L, lastSend % 10L);
    }

    @Test
    void firstCallSendsThenWaitsTenTicks() {
        InfoThrottle throttle = new InfoThrottle();
        assertTrue(throttle.due(100L));
        for (long tick = 101L; tick < 110L; tick++) {
            assertFalse(throttle.due(tick), "tick " + tick);
        }
        assertTrue(throttle.due(110L));
        assertFalse(throttle.due(115L));
        assertTrue(throttle.due(120L));
    }

    @Test
    void timeGoingBackSendsAgainAndResetStartsOver() {
        InfoThrottle throttle = new InfoThrottle();
        assertTrue(throttle.due(50L));
        assertFalse(throttle.due(51L));
        assertTrue(throttle.due(0L));
        assertFalse(throttle.due(1L));
        throttle.reset();
        assertTrue(throttle.due(1L));
    }
}
