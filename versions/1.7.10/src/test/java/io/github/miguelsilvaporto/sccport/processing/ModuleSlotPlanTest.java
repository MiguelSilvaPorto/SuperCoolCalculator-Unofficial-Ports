package io.github.miguelsilvaporto.sccport.processing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class ModuleSlotPlanTest {

    @Test
    void emptyWhenNothingInstalled() {
        assertEquals(ModuleSlotPlan.State.EMPTY, ModuleSlotPlan.stateOf(null, false));
        assertEquals(ModuleSlotPlan.State.EMPTY, ModuleSlotPlan.stateOf("", false));
    }

    @Test
    void insertedWhenModulePresent() {
        assertEquals(ModuleSlotPlan.State.INSERTED, ModuleSlotPlan.stateOf("routing", false));
    }

    @Test
    void orderedWhenOnOrder() {
        assertEquals(ModuleSlotPlan.State.ORDERED, ModuleSlotPlan.stateOf(null, true));
    }

    @Test
    void canInstallFromNetwork() {
        assertTrue(ModuleSlotPlan.canInstallFromNetwork(null, 3));
        assertFalse(ModuleSlotPlan.canInstallFromNetwork("routing", 3));
        assertFalse(ModuleSlotPlan.canInstallFromNetwork(null, 0));
    }

    @Test
    void maxInstallableClamps() {
        assertEquals(2, ModuleSlotPlan.maxInstallable(5, 2, 10));
        assertEquals(0, ModuleSlotPlan.maxInstallable(5, 0, 10));
        assertEquals(1, ModuleSlotPlan.maxInstallable(5, 5, 0));
    }

    @Test
    void missingModules() {
        List<String> required = Arrays.asList("a", "b", "c");
        List<String> available = Arrays.asList("a", "c");
        List<String> missing = ModuleSlotPlan.missingModules(required, available);
        assertEquals(1, missing.size());
        assertEquals("b", missing.get(0));
    }
}
