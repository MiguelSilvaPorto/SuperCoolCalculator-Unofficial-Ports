package io.github.miguelsilvaporto.sccport.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class SkyDebugStateTest {

    @AfterEach
    void resetFreeze() {
        SkyDebugState.clearFreeze();
    }

    @Test
    void animationTimeUsesTotalWorldTimeModulo240000PlusPartialTick() {
        assertEquals(0.0, SkyDebugState.animationTime(0L, 0.0F), 0.0);
        assertEquals(0.5, SkyDebugState.animationTime(0L, 0.5F), 0.0);
        assertEquals(12345.25, SkyDebugState.animationTime(12345L, 0.25F), 1e-6);
        assertEquals(0.5, SkyDebugState.animationTime(240000L, 0.5F), 0.0);
        assertEquals(1.75, SkyDebugState.animationTime(240001L, 0.75F), 1e-6);
        assertEquals(123.5, SkyDebugState.animationTime(480123L, 0.5F), 1e-6);
        assertEquals(240000L, SkyDebugState.ANIMATION_PERIOD);
    }

    @Test
    void freezingReplacesTheAnimationTimeUntilCleared() {
        assertFalse(SkyDebugState.isFrozen());
        SkyDebugState.freezeAnimationTime(42L);
        assertTrue(SkyDebugState.isFrozen());
        assertEquals(42L, SkyDebugState.getFrozenAnimationTime());
        assertEquals(42.0, SkyDebugState.animationTime(12345L, 0.75F), 0.0);
        assertEquals(42.0, SkyDebugState.animationTime(0L, 0.0F), 0.0);
        SkyDebugState.freezeAnimationTime(240001L);
        assertEquals(240001.0, SkyDebugState.animationTime(12345L, 0.75F), 0.0);
        SkyDebugState.clearFreeze();
        assertFalse(SkyDebugState.isFrozen());
        assertEquals(12345.75, SkyDebugState.animationTime(12345L, 0.75F), 1e-6);
    }
}
