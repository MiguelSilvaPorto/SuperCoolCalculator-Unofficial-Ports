/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Finds the right machine adapter for a tile entity (vanilla furnace, AE2 Inscriber, GregTech
 * single block or a plain inventory). Optional mod classes are never loaded unless present.
 */
package io.github.miguelsilvaporto.sccport.processing;

import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraftforge.common.util.ForgeDirection;

/** Factory from a live tile entity to a {@link MachineTarget}. */
public final class MachineTargets {

    private static final boolean GREGTECH = present("gregtech.api.interfaces.tileentity.IGregTechTileEntity");

    private MachineTargets() {}

    private static boolean present(String className) {
        try {
            Class.forName(className, false, MachineTargets.class.getClassLoader());
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Wraps a tile entity. {@code blockName} is the registry name of the block in front, used to
     * match taught recipes for plain inventories; null becomes any machine.
     */
    public static MachineTarget wrap(TileEntity tile, String id, String blockName) {
        return wrap(tile, id, blockName, ForgeDirection.UNKNOWN);
    }

    /** Same as {@link #wrap(TileEntity, String, String)} with the face the calculator touches. */
    public static MachineTarget wrap(TileEntity tile, String id, String blockName, ForgeDirection side) {
        if (tile == null) {
            return null;
        }
        String className = tile.getClass()
            .getName();
        if (className.startsWith("appeng.") && className.contains("Inscriber")) {
            MachineTarget inscriber = Ae2InscriberTarget.wrap(tile, id);
            if (inscriber != null) {
                return inscriber;
            }
        }
        try {
            MachineTarget hatchless = HatchlessMultiblockTarget.wrap(tile, id);
            if (hatchless != null) {
                return hatchless;
            }
        } catch (Throwable ignored) {
            // not a hatchless multiblock
        }
        if (GREGTECH && className.startsWith("gregtech.")) {
            try {
                MachineTarget multi = GregTechMultiTarget.wrap(tile, id);
                if (multi != null) {
                    return multi;
                }
            } catch (Throwable ignored) {
                // not a GregTech multiblock controller or hatch
            }
            try {
                MachineTarget greg = GregTechMachineTarget.wrap(tile, id);
                if (greg != null) {
                    return greg;
                }
            } catch (Throwable ignored) {
                // not a GregTech single block machine
            }
        }
        if (tile instanceof TileEntityFurnace) {
            return new FurnaceMachineTarget((TileEntityFurnace) tile, id);
        }
        if (tile instanceof IInventory) {
            IInventory inventory = (IInventory) tile;
            int size;
            try {
                size = inventory.getSizeInventory();
            } catch (Throwable ignored) {
                return null;
            }
            if (size < 2) {
                return null;
            }
            int[] inputs = new int[size - 1];
            for (int i = 0; i < inputs.length; i++) {
                inputs[i] = i;
            }
            String type = blockName == null || blockName.trim()
                .isEmpty() ? TaughtRecipe.ANY_MACHINE : blockName;
            return new InventoryMachineTarget(
                tile,
                id,
                type,
                inventory,
                inputs,
                new int[0],
                new int[] { size - 1 },
                side);
        }
        return null;
    }
}
