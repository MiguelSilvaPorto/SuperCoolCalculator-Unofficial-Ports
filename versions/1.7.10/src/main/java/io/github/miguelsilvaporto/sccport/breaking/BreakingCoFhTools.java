/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Optional CoFH RF container bridge (EnderIO Dark Steel tools); loaded only when
 * cofh.api.energy.IEnergyContainerItem is present.
 */
package io.github.miguelsilvaporto.sccport.breaking;

import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import cofh.api.energy.IEnergyContainerItem;
import io.github.miguelsilvaporto.sccport.gear.GearNetworkEnergy;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Charges RF-powered tools from the SCC network with exact simulate/charge/give-back accounting. */
final class BreakingCoFhTools {

    private BreakingCoFhTools() {}

    static boolean isContainer(ItemStack stack) {
        return stack != null && stack.getItem() instanceof IEnergyContainerItem;
    }

    static int stored(ItemStack stack) {
        return isContainer(stack) ? ((IEnergyContainerItem) stack.getItem()).getEnergyStored(stack) : 0;
    }

    static int capacity(ItemStack stack) {
        return isContainer(stack) ? ((IEnergyContainerItem) stack.getItem()).getMaxEnergyStored(stack) : 0;
    }

    static void charge(ItemStack stack, World world, NetworkView view) {
        if (!isContainer(stack) || world == null || view == null) {
            return;
        }
        IEnergyContainerItem container = (IEnergyContainerItem) stack.getItem();
        int room = container.getMaxEnergyStored(stack) - container.getEnergyStored(stack);
        if (room <= 0) {
            return;
        }
        long available = GearNetworkEnergy
            .draw(world, view, room, true, io.github.miguelsilvaporto.sccport.controller.PowerGroups.MACHINES);
        int canAccept = container.receiveEnergy(stack, (int) Math.min(Integer.MAX_VALUE, available), true);
        if (canAccept <= 0) {
            return;
        }
        long drawn = GearNetworkEnergy
            .draw(world, view, canAccept, false, io.github.miguelsilvaporto.sccport.controller.PowerGroups.MACHINES);
        if (drawn <= 0L) {
            return;
        }
        int accepted = container.receiveEnergy(stack, (int) Math.min(Integer.MAX_VALUE, drawn), false);
        if (accepted < drawn) {
            GearNetworkEnergy.giveBack(
                world,
                view,
                drawn - accepted,
                io.github.miguelsilvaporto.sccport.controller.PowerGroups.MACHINES);
        }
    }
}
