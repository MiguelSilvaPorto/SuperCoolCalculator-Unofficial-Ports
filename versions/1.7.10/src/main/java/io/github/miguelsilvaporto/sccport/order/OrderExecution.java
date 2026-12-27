package io.github.miguelsilvaporto.sccport.order;

import net.minecraft.inventory.IInventory;

import io.github.miguelsilvaporto.sccport.craft.CraftExecutor;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.ExecutionResult;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

/** Executes one plan on a store and hands every homeless item to the player delivery. */
public final class OrderExecution {

    private OrderExecution() {}

    public static ExecutionResult execute(CraftPlan plan, ItemStore storage, FluidStore fluids, IInventory inventory,
        OrderDelivery.DropSink drop) {
        ExecutionResult result = CraftExecutor.execute(plan, storage, fluids);
        OrderDelivery.deliver(inventory, result.getHomeless(), drop);
        return result;
    }
}
