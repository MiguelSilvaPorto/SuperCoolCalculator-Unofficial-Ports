package io.github.miguelsilvaporto.sccport.crafter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** A fast crafter changes in every tick; the players near it are told at most twice a second. */
class CrafterProgressTest {

    private static final class Crafter extends TileEntityCalculationCrafter {

        long time;
        int messages;
        boolean busyInLastMessage = true;

        Crafter() {
            this(SccTier.values()[4]);
        }

        Crafter(SccTier tier) {
            super(tier);
        }

        @Override
        long clock() {
            return time;
        }

        @Override
        protected void sync() {
            messages++;
            busyInLastMessage = isBusy();
        }
    }

    @Test
    void progressIsToldTwiceASecondAndTheEndAlways() {
        Item input = CrafterTestSupport.registeredItem();
        Item output = CrafterTestSupport.registeredItem();
        Crafter crafter = new Crafter();
        assertTrue(crafter.startPlanJob(CrafterTestSupport.plan(input, output, 1000), "alice"));
        crafter.messages = 0;
        CrafterTestSupport.Store store = new CrafterTestSupport.Store().put(input, 1000);
        int ticks = 0;
        while (crafter.isBusy() && ticks < 5000) {
            crafter.time++;
            ticks++;
            crafter.tickJobs(store, FluidStore.empty(), true);
        }
        assertTrue(ticks > 40 && ticks < 5000, "ticks " + ticks);
        assertTrue(crafter.messages <= ticks / 10 + 2, crafter.messages + " messages in " + ticks + " ticks");
        assertTrue(crafter.messages >= ticks / 40, crafter.messages + " messages in " + ticks + " ticks");
        assertFalse(crafter.busyInLastMessage, "the last message says that nothing is left");
    }

    @Test
    void finishingOneOfTwoJobsIsToldOnThatTick() {
        Item inputA = CrafterTestSupport.registeredItem();
        Item outputA = CrafterTestSupport.registeredItem();
        Item inputB = CrafterTestSupport.registeredItem();
        Item outputB = CrafterTestSupport.registeredItem();
        Crafter crafter = new Crafter();
        assertTrue(crafter.startPlanJob(CrafterTestSupport.plan(inputA, outputA, 16), "alice"));
        assertTrue(crafter.startPlanJob(CrafterTestSupport.plan(inputB, outputB, 1000), "bob"));
        CrafterTestSupport.Store store = new CrafterTestSupport.Store().put(inputA, 16)
            .put(inputB, 1000);
        crafter.messages = 0;
        crafter.time = 0L;
        crafter.tickJobs(store, FluidStore.empty(), true);
        assertTrue(crafter.messages > 0, "the first tick is told");
        assertEquals(0L, crafter.completed());
        int messages = crafter.messages;
        crafter.time = 1L;
        crafter.tickJobs(store, FluidStore.empty(), true);
        assertEquals(1L, crafter.completed(), "one job finishes while another remains");
        assertEquals(1, crafter.busySlots());
        assertTrue(crafter.messages > messages, "the finished job must be told on its tick");
    }
}
