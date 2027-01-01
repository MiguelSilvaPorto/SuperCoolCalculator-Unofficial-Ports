/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Furnace slots: 0 input, 1 fuel (never touched), 2 output. Adapted from vanilla
 * net.minecraft.tileentity.TileEntityFurnace and Super Cool Calculator 1.7.3 (MIT, XxRonaldxX)
 * network/ProcessingCalculatorBlockEntity.java push/pull rules.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.tileentity.TileEntityFurnace;

/** Machine target for a vanilla furnace (smoker/blast furnace in 1.7.10 are the same block class). */
public final class FurnaceMachineTarget extends InventoryMachineTarget {

    public static final String TYPE = "minecraft:furnace";
    private final TileEntityFurnace furnace;

    public FurnaceMachineTarget(final TileEntityFurnace furnace, String id) {
        super(furnace, id, TYPE, furnace, new int[] { 0 }, new int[] {}, new int[] { 2 });
        this.furnace = furnace;
        strictSlots(true);
        fuelSlot(1);
        running(new RunningCheck() {

            @Override
            public boolean running() {
                // A fire without anything to cook is no work: a cancelled order would wait until the fuel is gone.
                return furnace.furnaceCookTime > 0 || furnace.isBurning() && furnace.getStackInSlot(0) != null;
            }
        });
    }

    @Override
    public int progress() {
        return furnace.furnaceCookTime;
    }

    @Override
    public String stallReason(TaughtRecipe recipe) {
        ItemStack input = furnace.getStackInSlot(0);
        if (input == null) {
            return null;
        }
        if (!furnace.isBurning()) {
            ItemStack fuel = furnace.getStackInSlot(1);
            if (fuel == null) {
                return "scc.machine.status.nofuel";
            }
        }
        ItemStack output = furnace.getStackInSlot(2);
        ItemStack result = FurnaceRecipes.smelting()
            .getSmeltingResult(input);
        if (output != null && result != null
            && output.getItem() == result.getItem()
            && output.getItemDamage() == result.getItemDamage()) {
            int add = Math.max(1, result.stackSize);
            if (output.stackSize + add > Math.max(1, output.getMaxStackSize())) {
                return "Furnace output is full";
            }
        }
        return null;
    }
}
