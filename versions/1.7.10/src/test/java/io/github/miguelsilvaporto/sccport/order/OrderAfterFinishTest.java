package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;

import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;

/** A finished order frees its slot, and stock already in the network does not refuse a new order. */
class OrderAfterFinishTest {

    @Test
    void finishedJobFreesTheSlotAndTwentyChestsInStockDoNotRefuseEightMore() throws Exception {
        OrderQueueTestSupport support = new OrderQueueTestSupport().start();
        try {
            support.requestOrder(support.chestItem, 20);
            assertEquals(
                OrderResultData.Kind.ORDERED,
                support.lastResult()
                    .getKind());
            support.tickCrafter(5000);
            assertEquals(
                0,
                support.crafter()
                    .busySlots(),
                "the finished job no longer holds the slot");
            assertEquals(20L, support.count(support.chestItem));

            CraftPlan plan = OrderPlanning.planCraft(
                new ItemStack(support.chestItem, 1),
                8,
                support.view()
                    .list(),
                support.source(),
                FluidStore.empty(),
                FluidOption.AUTO,
                support.view()
                    .list(),
                Collections.<io.github.miguelsilvaporto.sccport.storage.ItemKey>emptySet(),
                Collections.<String>emptySet(),
                RecipeChoices.NONE,
                RecipeRules.EMPTY);
            assertTrue(plan.isPossible(), "8 more chests can be planned while 20 are in stock");
            assertEquals(8L, plan.getTargetAmount());

            support.requestOrder(support.chestItem, 8);
            assertEquals(
                OrderResultData.Kind.ORDERED,
                support.lastResult()
                    .getKind(),
                "the order after the finished one is accepted");
            assertEquals(
                1,
                support.crafter()
                    .busySlots());
            support.tickCrafter(5000);
            assertEquals(28L, support.count(support.chestItem));

            support.requestOrder(support.table, 8);
            assertEquals(
                OrderResultData.Kind.ORDERED,
                support.lastResult()
                    .getKind());
            support.tickCrafter(5000);
            assertEquals(8L, support.count(support.table));
        } finally {
            support.close();
        }
    }
}
