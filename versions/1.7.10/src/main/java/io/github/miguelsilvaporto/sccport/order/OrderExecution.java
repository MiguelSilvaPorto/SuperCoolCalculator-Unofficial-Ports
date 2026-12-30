/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Order execution against storage adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files network/CraftJob.java and network/CraftOrders.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;

import io.github.miguelsilvaporto.sccport.craft.CraftExecutor;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.ExecutionResult;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.sparks.SccSparks;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;

/** Executes one plan on a store and hands every homeless item to the player delivery. */
public final class OrderExecution {

    private OrderExecution() {}

    public static ExecutionResult execute(CraftPlan plan, ItemStore storage, FluidStore fluids, IInventory inventory,
        OrderDelivery.DropSink drop) {
        ExecutionResult result = CraftExecutor.execute(plan, storage, fluids);
        OrderDelivery.deliver(inventory, result.getHomeless(), drop);
        if (result.isSuccess() && drop instanceof OrderDelivery.PlayerDropSink) {
            sparkDone(result, ((OrderDelivery.PlayerDropSink) drop).player());
        }
        return result;
    }

    /** Executes one plan and hands every homeless item to the player through PlayerItems. */
    public static ExecutionResult executeToPlayer(CraftPlan plan, ItemStore storage, FluidStore fluids,
        EntityPlayer player) {
        ExecutionResult result = CraftExecutor.execute(plan, storage, fluids);
        OrderDelivery.deliverToPlayer(player, result.getHomeless());
        if (result.isSuccess()) {
            sparkDone(result, player);
        }
        return result;
    }

    private static void sparkDone(ExecutionResult result, EntityPlayer player) {
        if (!result.isSuccess() || player == null
            || player.worldObj == null
            || player.worldObj.isRemote
            || !(player.openContainer instanceof ContainerTerminal)) {
            return;
        }
        ContainerTerminal terminal = (ContainerTerminal) player.openContainer;
        SccSparks.done(player.worldObj, terminal.getX(), terminal.getY(), terminal.getZ());
    }
}
