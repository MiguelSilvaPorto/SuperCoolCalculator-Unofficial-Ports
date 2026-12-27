package io.github.miguelsilvaporto.sccport.client.nei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import org.junit.jupiter.api.Test;

class NeiRecipeBridgeTest {

    @Test
    void optionalAdapterExposesTheMethodTheBridgeCalls() throws Exception {
        Method install = Class.forName("io.github.miguelsilvaporto.sccport.client.nei.NeiRecipeAdapter")
            .getMethod("install");
        assertTrue(Modifier.isStatic(install.getModifiers()));
        assertTrue(Modifier.isPublic(install.getModifiers()));
        assertEquals(Boolean.TYPE, install.getReturnType());
    }

    @Test
    void bridgeIsInactiveWithoutNeiInTheTestEnvironment() {
        assertFalse(NeiRecipeBridge.available());
        NeiRecipeBridge.ensure();
        assertFalse(NeiRecipeBridge.installed());
    }
}
