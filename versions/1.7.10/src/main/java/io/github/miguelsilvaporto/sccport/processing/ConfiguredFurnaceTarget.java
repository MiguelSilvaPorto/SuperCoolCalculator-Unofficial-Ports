/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Furnace target for a block listed in the extraFurnaces config (report 278).
 */
package io.github.miguelsilvaporto.sccport.processing;

import net.minecraft.inventory.IInventory;

/** Inventory machine target typed as a furnace using the configured input/fuel/output slots. */
public final class ConfiguredFurnaceTarget extends InventoryMachineTarget {

    public ConfiguredFurnaceTarget(Object host, String id, IInventory inventory, int input, int fuel, int output) {
        super(host, id, FurnaceMachineTarget.TYPE, inventory, new int[] { input }, new int[0], new int[] { output });
        if (fuel >= 0) {
            fuelSlot(fuel);
        }
    }
}
