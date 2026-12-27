package io.github.miguelsilvaporto.sccport.terminal.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import org.junit.jupiter.api.Test;

class NeiSearchTest {

    @Test
    void optionalSyncClassExposesTheMethodTheBridgeCalls() throws Exception {
        // Reflection here mirrors NeiSearch.sync, so a non-public method would fail only in game.
        Method method = Class.forName("io.github.miguelsilvaporto.sccport.terminal.client.NeiSearchSync")
            .getMethod("apply", String.class);
        assertTrue(Modifier.isStatic(method.getModifiers()));
        assertTrue(Modifier.isPublic(method.getModifiers()));
        assertEquals(Void.TYPE, method.getReturnType());
    }

    @Test
    void bridgeIsInactiveWithoutNeiInTheTestEnvironment() {
        assertFalse(NeiSearch.available());
        NeiSearch.sync("iron ingot");
    }
}
