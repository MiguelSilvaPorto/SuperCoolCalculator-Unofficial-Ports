/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Finds the right machine adapter for a tile entity (vanilla furnace, AE2 Inscriber, GregTech
 * single block or a plain inventory). Optional mod classes are never loaded unless present.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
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

    /** Machine type key for a block and its metadata; old name-only recipes match the base. */
    public static String typeFor(String blockName, int meta) {
        if (blockName == null || blockName.trim()
            .isEmpty()) {
            return TaughtRecipe.ANY_MACHINE;
        }
        return blockName.trim() + "@" + meta;
    }

    /** Same with the metadata of the block in front, so machines sharing a block id differ. */
    public static MachineTarget wrap(TileEntity tile, String id, String blockName, int meta, ForgeDirection side) {
        if (tile == null) {
            return null;
        }
        String className = tile.getClass()
            .getName();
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
        if (GREGTECH && className.startsWith("gregtech.")) {
            try {
                MachineTarget greg = GregTechMachineTarget.wrap(tile, id);
                if (greg != null) {
                    return greg;
                }
            } catch (Throwable ignored) {
                // not a GregTech single block machine
            }
            try {
                MachineTarget multi = GregTechMultiTarget.wrap(tile, id);
                if (multi != null) {
                    return multi;
                }
            } catch (Throwable ignored) {
                // not a GregTech multiblock controller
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
                int[] inputs;
                int[] outputs;
                if (inventory instanceof ISidedInventory) {
                    SidedLayout layout = sidedLayout(inventory, (ISidedInventory) inventory, size, side);
                    inputs = layout.inputs;
                    outputs = layout.outputs;
                } else {
                    inputs = new int[size - 1];
                    for (int i = 0; i < inputs.length; i++) {
                        inputs[i] = i;
                    }
                    outputs = new int[] { size - 1 };
                }
                String type = typeFor(blockName, meta);
                return new InventoryMachineTarget(tile, id, type, inventory, inputs, new int[0], outputs, side);
            }
        }
        if (tile instanceof IFluidHandler) {
            return new FluidOnlyMachineTarget(tile, id, typeFor(blockName, meta), side);
        }
        return null;
    }

    private static final class SidedLayout {

        final int[] inputs;
        final int[] outputs;

        SidedLayout(int[] inputs, int[] outputs) {
            this.inputs = inputs;
            this.outputs = outputs;
        }
    }

    private static SidedLayout sidedLayout(IInventory inventory, ISidedInventory sided, int size, ForgeDirection side) {
        boolean[] accessible = new boolean[size];
        int[] masks = new int[size];
        int fixedFace = side != null && side.ordinal() >= 0 && side.ordinal() < 6 ? side.ordinal() : -1;
        if (fixedFace >= 0) {
            markAccessible(sided, fixedFace, size, accessible, masks);
        } else {
            for (int face = 0; face < 6; face++) {
                markAccessible(sided, face, size, accessible, masks);
            }
        }
        List<Integer> inputs = new ArrayList<Integer>();
        List<Integer> outputs = new ArrayList<Integer>();
        for (int slot = 0; slot < size; slot++) {
            if (!accessible[slot]) {
                continue;
            }
            if (canExtract(sided, inventory, slot, masks[slot])) {
                outputs.add(Integer.valueOf(slot));
            } else {
                inputs.add(Integer.valueOf(slot));
            }
        }
        return new SidedLayout(toArray(inputs), toArray(outputs));
    }

    private static void markAccessible(ISidedInventory sided, int face, int size, boolean[] accessible, int[] masks) {
        try {
            int[] slots = sided.getAccessibleSlotsFromSide(face);
            if (slots == null) {
                return;
            }
            for (int slot : slots) {
                if (slot >= 0 && slot < size) {
                    accessible[slot] = true;
                    masks[slot] |= 1 << face;
                }
            }
        } catch (Throwable ignored) {
            // A throwing side exposes no slots.
        }
    }

    private static boolean canExtract(ISidedInventory sided, IInventory inventory, int slot, int faceMask) {
        ItemStack current = null;
        try {
            current = inventory.getStackInSlot(slot);
        } catch (Throwable ignored) {
            current = null;
        }
        for (int face = 0; face < 6; face++) {
            if ((faceMask & (1 << face)) == 0) {
                continue;
            }
            try {
                if (sided.canExtractItem(slot, current == null ? null : current.copy(), face)) {
                    return true;
                }
            } catch (Throwable ignored) {
                // A throwing slot check means this slot is not extractable.
            }
        }
        return false;
    }

    private static int[] toArray(List<Integer> slots) {
        int[] result = new int[slots.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = slots.get(i)
                .intValue();
        }
        return result;
    }
}
