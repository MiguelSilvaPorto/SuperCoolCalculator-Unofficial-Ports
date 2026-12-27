package io.github.miguelsilvaporto.sccport.crafter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;

import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

class CrafterRoutingTest {

    @Test
    void noWorkingCrafterKeepsTheFallbackPath() {
        Item input = CrafterTestSupport.registeredItem();
        Item output = CrafterTestSupport.registeredItem();
        CraftPlan plan = CrafterTestSupport.plan(input, output, 1);
        CrafterOrderRouting.Result none = CrafterOrderRouting
            .routeCrafters(Collections.<TileEntityCalculationCrafter>emptyList(), plan, "alice");
        assertEquals(CrafterOrderRouting.Outcome.NO_CRAFTER, none.outcome());
        assertNull(none.tile());

        TileEntityGreatCrafter unformed = new TileEntityGreatCrafter(SccTier.BASIC, 3);
        CrafterOrderRouting.Result blocked = CrafterOrderRouting
            .routeCrafters(Collections.<TileEntityCalculationCrafter>singletonList(unformed), plan, "alice");
        assertEquals(CrafterOrderRouting.Outcome.NO_CRAFTER, blocked.outcome());
        assertFalse(unformed.isBusy());
    }

    @Test
    void freeCrafterReceivesThePlanAndFullCrafterReportsBusy() {
        Item input = CrafterTestSupport.registeredItem();
        Item output = CrafterTestSupport.registeredItem();
        CraftPlan plan = CrafterTestSupport.plan(input, output, 2);
        TileEntityCalculationCrafter first = new TileEntityCalculationCrafter(SccTier.BASIC);
        CrafterOrderRouting.Result assigned = CrafterOrderRouting
            .routeCrafters(Collections.<TileEntityCalculationCrafter>singletonList(first), plan, "alice");
        assertTrue(assigned.assigned());
        assertSame(first, assigned.tile());
        assertEquals(1, first.busySlots());
        assertEquals(
            "alice",
            first.rawJobs()
                .get(0)
                .playerName());

        CrafterOrderRouting.Result full = CrafterOrderRouting
            .routeCrafters(Collections.<TileEntityCalculationCrafter>singletonList(first), plan, "bob");
        assertEquals(CrafterOrderRouting.Outcome.FULL, full.outcome());
        assertEquals(1, first.busySlots());

        TileEntityCalculationCrafter second = new TileEntityCalculationCrafter(SccTier.RED_DWARF);
        CrafterOrderRouting.Result secondAssigned = CrafterOrderRouting
            .routeCrafters(Arrays.asList(first, second), plan, "bob");
        assertTrue(secondAssigned.assigned());
        assertSame(second, secondAssigned.tile());
        assertEquals(1, second.busySlots());
    }

    @Test
    void formedGreatCrafterAddsItsUnitsToTheJobCapacity() {
        TileEntityGreatCrafter great = new TileEntityGreatCrafter(SccTier.RED_DWARF, 3);
        assertEquals(0, great.capacity(), "unformed multiblock accepts no jobs");
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Tier", "red_dwarf");
        tag.setBoolean("gcComplete", true);
        TileEntityGreatCrafter loaded = new TileEntityGreatCrafter();
        loaded.readFromNBT(tag);
        assertEquals(SccTier.RED_DWARF, loaded.tier());
        assertEquals(2 * 9, loaded.capacity());
        assertTrue(loaded.isComplete());
        assertEquals(9, loaded.units());
    }
}
