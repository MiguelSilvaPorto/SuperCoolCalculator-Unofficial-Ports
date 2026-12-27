/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Slot roles of a machine that only tells through its six faces what may go in and out.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * A slot is an input when the machine takes the item there, and an output when the item may be taken out but
 * not put in. The machine is asked about the item in question, because an empty slot says nothing. When it
 * throws an exception the answer is unknown: such a slot is neither filled nor emptied.
 */
final class SidedMachineTarget extends InventoryMachineTarget {

    private enum Answer {
        YES,
        NO,
        UNKNOWN
    }

    private final ISidedInventory sided;
    private final int[] facesOfSlot;
    /** What this target put into a slot, which stays an input even if the machine takes no more of it. */
    private final Map<Integer, ItemKey> filled = new HashMap<Integer, ItemKey>();

    private SidedMachineTarget(TileEntity tile, String id, String machineType, ISidedInventory sided, int[] slots,
        int[] facesOfSlot, ForgeDirection fluidSide) {
        super(tile, id, machineType, sided, slots, new int[0], slots, fluidSide);
        this.sided = sided;
        this.facesOfSlot = facesOfSlot;
    }

    static SidedMachineTarget wrap(TileEntity tile, String id, String machineType, ISidedInventory sided, int size,
        ForgeDirection fluidSide) {
        int[] facesOfSlot = new int[size];
        for (int face = 0; face < 6; face++) {
            try {
                int[] reached = sided.getAccessibleSlotsFromSide(face);
                if (reached == null) {
                    continue;
                }
                for (int slot : reached) {
                    if (slot >= 0 && slot < size) {
                        facesOfSlot[slot] |= 1 << face;
                    }
                }
            } catch (Throwable ignored) {
                // a face that throws an exception reaches nothing
            }
        }
        int count = 0;
        int[] slots = new int[size];
        for (int slot = 0; slot < size; slot++) {
            if (facesOfSlot[slot] != 0) {
                slots[count++] = slot;
            }
        }
        return new SidedMachineTarget(
            tile,
            id,
            machineType,
            sided,
            java.util.Arrays.copyOf(slots, count),
            facesOfSlot,
            fluidSide);
    }

    @Override
    protected boolean isInput(int slot, ItemStack stack) {
        ItemKey own = filled.get(Integer.valueOf(slot));
        if (own != null && own.matches(stack)) {
            return true;
        }
        return ask(slot, stack, true) == Answer.YES;
    }

    /** An upgrade that no pipe may move is shown, but it neither stops an order nor is it ever taken. */
    @Override
    protected boolean isContent(int slot, ItemStack stack) {
        return isInput(slot, stack)
            || ask(slot, stack, true) == Answer.NO && ask(slot, stack, false) == Answer.NO;
    }

    @Override
    protected boolean isOutput(int slot, ItemStack stack) {
        ItemKey own = filled.get(Integer.valueOf(slot));
        return (own == null || !own.matches(stack)) && ask(slot, stack, true) == Answer.NO
            && ask(slot, stack, false) == Answer.YES;
    }

    @Override
    protected boolean acceptsInput(int slot, ItemKey key, int count) {
        return ask(slot, key.toStack(count), true) == Answer.YES;
    }

    @Override
    protected void putIn(int slot, ItemKey key) {
        filled.put(Integer.valueOf(slot), key);
    }

    private Answer ask(int slot, ItemStack stack, boolean insert) {
        boolean unknown = false;
        if (insert) {
            try {
                if (!sided.isItemValidForSlot(slot, stack.copy())) {
                    return Answer.NO;
                }
            } catch (Throwable ignored) {
                return Answer.UNKNOWN;
            }
        }
        for (int face = 0; face < 6; face++) {
            if ((facesOfSlot[slot] & 1 << face) == 0) {
                continue;
            }
            try {
                if (insert ? sided.canInsertItem(slot, stack.copy(), face)
                    : sided.canExtractItem(slot, stack.copy(), face)) {
                    return Answer.YES;
                }
            } catch (Throwable ignored) {
                unknown = true;
            }
        }
        return unknown ? Answer.UNKNOWN : Answer.NO;
    }
}
