/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Storage Monitor fluid container gestures adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/StorageMonitorBlockEntity.java (fluidUse, fillBucketFromStorage) and
 * network/FluidBuckets.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.Collections;
import java.util.List;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;
import io.github.miguelsilvaporto.sccport.terminal.fluid.FluidContainerAccess;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluids;

/**
 * Pure fluid gestures of a Storage Monitor: empty a held container into the network, fill an
 * empty container from it, or fill a bucket taken from network storage. Every transfer is
 * simulated first and rolled back on a partial answer; leftovers are returned as overflow so
 * the caller can drop them, never silently delete items or fluid.
 */
public final class MonitorFluidActions {

    public static final long BUCKET_AMOUNT = 1000L;

    private MonitorFluidActions() {}

    private static ItemStack normalize(ItemStack stack) {
        return MonitorClicks.normalize(stack);
    }

    private static ItemStack addToInventory(IInventory inventory, ItemStack stack) {
        ItemStack input = normalize(stack);
        if (input == null) {
            return null;
        }
        if (inventory == null) {
            return input.copy();
        }
        return normalize(StorageLogic.insert(Collections.singletonList(inventory), input.copy(), false));
    }

    private static ItemStack consumeOne(IInventory inventory, int heldSlot, ItemStack result) {
        ItemStack held = normalize(inventory.getStackInSlot(heldSlot));
        if (held == null) {
            return result == null ? null : result.copy();
        }
        if (held.stackSize <= 1) {
            inventory.setInventorySlotContents(heldSlot, result == null ? null : result.copy());
            return null;
        }
        ItemStack rest = held.copy();
        rest.stackSize = held.stackSize - 1;
        inventory.setInventorySlotContents(heldSlot, rest);
        if (result == null || result.getItem() == null) {
            return null;
        }
        ItemStack add = result.copy();
        add.stackSize = 1;
        return addToInventory(inventory, add);
    }

    private static long countFluid(TerminalFluids fluids, TerminalFluidKey key) {
        if (fluids == null || key == null) {
            return 0L;
        }
        try {
            Long value = fluids.list()
                .get(key);
            return value == null ? 0L : Math.max(0L, value.longValue());
        } catch (RuntimeException e) {
            return 0L;
        }
    }

    /**
     * Handles a held fluid container, or an empty container while watching a fluid.
     * Returns null when the held stack is not a fluid container for this monitor and the item
     * storage rules should handle it.
     */
    public static MonitorClicks.Result useHeldContainer(FluidContainerAccess containers, TerminalFluids fluids,
        StorageMonitorState state, IInventory playerInventory, int heldSlot) {
        if (containers == null || fluids == null
            || state == null
            || playerInventory == null
            || heldSlot < 0
            || heldSlot >= playerInventory.getSizeInventory()) {
            return null;
        }
        ItemStack held = normalize(playerInventory.getStackInSlot(heldSlot));
        if (held == null || held.getItem() == null) {
            return null;
        }
        ItemStack unit = held.copy();
        unit.stackSize = 1;
        FluidContainerAccess.ItemFluid content = containers.fluidOf(unit);
        ItemKey heldKey = ItemKey.of(held);
        if (content != null && content.getAmount() > 0L && content.getKey() != null) {
            ItemKey watched = state.watchedKey();
            if (watched != null && watched.equals(heldKey)) {
                return null;
            }
            boolean watchChanged = false;
            if (!state.fluidMode() || !content.getKey()
                .equals(state.watchedFluid())) {
                state.setWatchedFluid(content.getKey());
                watchChanged = true;
            }
            ContainerMove move = emptyIntoNetwork(containers, fluids, unit, content.getKey());
            if (move == null || move.moved <= 0L) {
                if (watchChanged) {
                    MonitorSync.note(state);
                }
                return MonitorClicks.result(watchChanged, MonitorClicks.Sound.NONE, "scc.msg.fluid.notank");
            }
            ItemStack overflow = consumeOne(playerInventory, heldSlot, move.container);
            state.setCount(countFluid(fluids, content.getKey()));
            MonitorSync.note(state);
            return MonitorClicks.result(true, MonitorClicks.Sound.STORED, overflow, null);
        }
        if (state.fluidMode() && containers.isFluidContainer(unit)) {
            TerminalFluidKey key = state.watchedFluid();
            if (key == null) {
                return MonitorClicks.result(false, MonitorClicks.Sound.NONE, "scc.msg.fluid.toolittle");
            }
            FluidContainerAccess.FillResult simulated = containers.fill(unit, key, Integer.MAX_VALUE, true);
            if (simulated == null || simulated.getMoved() <= 0L) {
                return MonitorClicks.result(false, MonitorClicks.Sound.NONE, "scc.msg.fluid.toolittle");
            }
            long available = fluids.drain(key, simulated.getMoved(), true);
            long request = Math.min(simulated.getMoved(), available);
            if (request <= 0L) {
                return MonitorClicks.result(false, MonitorClicks.Sound.NONE, "scc.msg.fluid.toolittle");
            }
            FluidContainerAccess.FillResult filled = containers.fill(unit, key, request, false);
            if (filled == null || filled.getMoved() <= 0L) {
                return MonitorClicks.result(false, MonitorClicks.Sound.NONE, "scc.msg.fluid.toolittle");
            }
            long drained = fluids.drain(key, filled.getMoved(), false);
            if (drained != filled.getMoved()) {
                if (drained > 0L) {
                    fluids.fill(key, drained, false);
                }
                return MonitorClicks.result(false, MonitorClicks.Sound.NONE, "scc.msg.fluid.toolittle");
            }
            ItemStack overflow = consumeOne(playerInventory, heldSlot, filled.getContainer());
            state.setCount(countFluid(fluids, key));
            MonitorSync.note(state);
            return MonitorClicks.result(true, MonitorClicks.Sound.STORED, overflow, null);
        }
        return null;
    }

    private static final class ContainerMove {

        final long moved;
        final ItemStack container;

        ContainerMove(long moved, ItemStack container) {
            this.moved = moved;
            this.container = container;
        }
    }

    private static ContainerMove emptyIntoNetwork(FluidContainerAccess containers, TerminalFluids fluids,
        ItemStack unit, TerminalFluidKey key) {
        FluidContainerAccess.DrainResult simulated = containers.drain(unit, Integer.MAX_VALUE, true);
        if (simulated == null || simulated.getMoved() <= 0L) {
            return null;
        }
        long canStore = fluids.fill(key, simulated.getMoved(), true);
        long request = Math.min(simulated.getMoved(), canStore);
        if (request <= 0L) {
            return null;
        }
        FluidContainerAccess.DrainResult limited = containers.drain(unit, request, true);
        if (limited == null || limited.getMoved() <= 0L) {
            return null;
        }
        long wanted = Math.min(request, limited.getMoved());
        FluidContainerAccess.DrainResult real = containers.drain(unit, wanted, false);
        if (real == null || real.getMoved() <= 0L) {
            return null;
        }
        long moved = real.getMoved();
        long accepted = fluids.fill(key, moved, false);
        if (accepted < moved) {
            // Give the part the network accepted back so the untouched held container keeps its fluid.
            if (accepted > 0L) {
                fluids.drain(key, accepted, false);
            }
            return null;
        }
        return new ContainerMove(moved, real.getContainer());
    }

    /**
     * Left click / empty hand in fluid mode: takes an empty bucket from network storage, drains
     * 1000 mB and hands out the filled bucket. Nothing is taken when the fluid is too little or
     * the storage has no empty bucket.
     */
    public static MonitorClicks.Result fillBucketFromStorage(FluidContainerAccess containers, TerminalFluids fluids,
        ItemStore storage, StorageMonitorState state, IInventory playerInventory, ItemStack emptyBucketPrototype) {
        if (containers == null || fluids == null
            || state == null
            || emptyBucketPrototype == null
            || emptyBucketPrototype.getItem() == null) {
            return MonitorClicks.result(false, MonitorClicks.Sound.NONE, null);
        }
        TerminalFluidKey key = state.watchedFluid();
        if (key == null) {
            return MonitorClicks.result(false, MonitorClicks.Sound.NONE, null);
        }
        ItemKey emptyKey = ItemKey.of(emptyBucketPrototype);
        List<FluidContainerAccess.FixedContainer> fixed = containers.fixedContainers(key);
        FluidContainerAccess.FixedContainer pair = null;
        if (fixed != null) {
            for (FluidContainerAccess.FixedContainer candidate : fixed) {
                if (candidate == null || candidate.getEmpty() == null || candidate.getFilled() == null) {
                    continue;
                }
                ItemKey empty = ItemKey.of(candidate.getEmpty());
                if (empty != null && empty.equals(emptyKey) && candidate.getAmount() >= BUCKET_AMOUNT) {
                    pair = candidate;
                    break;
                }
            }
        }
        if (pair == null) {
            return MonitorClicks.result(false, MonitorClicks.Sound.NONE, "scc.msg.fluid.nobucket");
        }
        if (fluids.drain(key, BUCKET_AMOUNT, true) < BUCKET_AMOUNT) {
            return MonitorClicks.result(false, MonitorClicks.Sound.NONE, "scc.msg.fluid.toolittle");
        }
        if (storage == null) {
            return MonitorClicks.result(false, MonitorClicks.Sound.NONE, "scc.msg.fluid.noempty");
        }
        ItemStack simulatedEmpty = storage.extract(emptyKey, 1, true);
        if (simulatedEmpty == null || simulatedEmpty.stackSize < 1) {
            return MonitorClicks.result(false, MonitorClicks.Sound.NONE, "scc.msg.fluid.noempty");
        }
        ItemStack empty = storage.extract(emptyKey, 1, false);
        if (empty == null || empty.stackSize < 1) {
            return MonitorClicks.result(false, MonitorClicks.Sound.NONE, "scc.msg.fluid.noempty");
        }
        long drained = fluids.drain(key, BUCKET_AMOUNT, false);
        if (drained < BUCKET_AMOUNT) {
            if (drained > 0L) {
                fluids.fill(key, drained, false);
            }
            ItemStack returned = empty.copy();
            returned.stackSize = 1;
            ItemStack leftover = storage.insert(returned, false);
            return MonitorClicks.result(false, MonitorClicks.Sound.NONE, leftover, "scc.msg.fluid.toolittle");
        }
        ItemStack filled = pair.getFilled()
            .copy();
        filled.stackSize = 1;
        ItemStack overflow = addToInventory(playerInventory, filled);
        state.setCount(countFluid(fluids, key));
        MonitorSync.note(state);
        return MonitorClicks.result(true, MonitorClicks.Sound.TAKEN, overflow, null);
    }
}
