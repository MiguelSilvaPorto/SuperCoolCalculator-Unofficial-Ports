/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Finds the right machine adapter for a tile entity (vanilla furnace, AE2 Inscriber, GregTech
 * single block or a plain inventory). Optional mod classes are never loaded unless present.
 */
package io.github.miguelsilvaporto.sccport.processing;

import net.minecraft.block.Block;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.IFluidHandler;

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
        return wrap(tile, id, blockName, 0, ForgeDirection.UNKNOWN);
    }

    /** Same as {@link #wrap(TileEntity, String, String)} with the face the calculator touches. */
    public static MachineTarget wrap(TileEntity tile, String id, String blockName, ForgeDirection side) {
        return wrap(tile, id, blockName, 0, side);
    }

    /** Machine type key for a block and its kind; old name-only recipes match the base. */
    public static String typeFor(String blockName, int meta) {
        if (blockName == null || blockName.trim()
            .isEmpty()) {
            return TaughtRecipe.ANY_MACHINE;
        }
        return blockName.trim() + "@" + meta;
    }

    /**
     * What tells a machine from the others with the same block id: the damage of the item it drops, because the
     * metadata may also hold facing and state, or the meta tile id of a GregTech machine, which has one block.
     */
    public static int kindOf(Block block, int metadata, TileEntity tile) {
        try {
            if (tile != null && tile.getClass()
                .getName()
                .startsWith("gregtech.")) {
                Object id = GregTechRecipes.invoke(tile, "getMetaTileID");
                if (id instanceof Number) {
                    return ((Number) id).intValue();
                }
            }
            return block.damageDropped(metadata);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    /** Same with the kind of the block in front ({@link #kindOf}), so machines sharing a block id differ. */
    public static MachineTarget wrap(TileEntity tile, String id, String blockName, int meta, ForgeDirection side) {
        if (tile == null) {
            return null;
        }
        if (tile instanceof io.github.miguelsilvaporto.sccport.forge.TileEntityStarForge) {
            return new io.github.miguelsilvaporto.sccport.forge.StarForgeTarget(
                (io.github.miguelsilvaporto.sccport.forge.TileEntityStarForge) tile,
                id);
        }
        String className = tile.getClass()
            .getName();
        if (KitchenOvenTarget.TILE.equals(className)) {
            MachineTarget oven = KitchenOvenTarget.wrap(tile, id);
            if (oven != null) {
                return oven;
            }
        }
        if (className.startsWith("crazypants.enderio.machine.")) {
            return EnderIoMachineTarget.wrap(tile, id);
        }
        if (className.startsWith("mods.railcraft.common.blocks.machine.")) {
            return RailcraftMachineTarget.wrap(tile, id);
        }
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
            FurnaceConfig.Rule furnace = FurnaceConfig.match(blockName);
            if (furnace != null) {
                return new ConfiguredFurnaceTarget(tile, id, inventory, furnace.input, furnace.fuel, furnace.output);
            }
            int size;
            try {
                size = inventory.getSizeInventory();
            } catch (Throwable ignored) {
                size = -1;
            }
            if (size >= 2) {
                String type = typeFor(blockName, meta);
                if (inventory instanceof ISidedInventory) {
                    return SidedMachineTarget.wrap(tile, id, type, (ISidedInventory) inventory, size, side)
                        .unrecognised();
                }
                int[] inputs = new int[size - 1];
                for (int i = 0; i < inputs.length; i++) {
                    inputs[i] = i;
                }
                int[] outputs = new int[] { size - 1 };
                return new InventoryMachineTarget(tile, id, type, inventory, inputs, new int[0], outputs, side)
                    .unrecognised();
            }
        }
        if (tile instanceof IFluidHandler) {
            return new FluidOnlyMachineTarget(tile, id, typeFor(blockName, meta), side).unrecognised();
        }
        return null;
    }
}
