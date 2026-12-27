/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Fluid bucket, container and click rules adapted from Super Cool Calculator 1.7.3 by XxRonaldxX
 * (MIT), files network/FluidBuckets.java, network/TerminalMenu.java,
 * network/TerminalItemPayload.java and client/screen/NetworkTerminalScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.fluid;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;
import io.github.miguelsilvaporto.sccport.terminal.TerminalClick;

/**
 * Pure server click logic for fluid rows and fluid containers carried by the cursor. All item
 * movement goes through {@link StorageLogic} and every mutating step is either simulated before
 * it runs or rolled back, so buckets and fluid are conserved even when a later step fails.
 */
public final class TerminalFluidClicks {

    public static final long BUCKET_AMOUNT = 1000L;

    public static final String MSG_NOBUCKET = "scc.msg.fluid.nobucket";
    public static final String MSG_TOOLITTLE = "scc.msg.fluid.toolittle";
    public static final String MSG_NOEMPTY = "scc.msg.fluid.noempty";
    public static final String MSG_HANDFULL = "scc.msg.fluid.handfull";
    public static final String MSG_NOTANK = "scc.msg.fluid.notank";

    public enum Sound {
        NONE,
        STORED,
        TAKEN
    }

    public static final class Result {

        private final ItemStack cursor;
        private final Sound sound;
        private final String messageKey;
        private final boolean itemChanged;
        private final boolean fluidChanged;

        Result(ItemStack cursor, Sound sound, String messageKey, boolean itemChanged, boolean fluidChanged) {
            this.cursor = normalize(cursor);
            this.sound = sound == null ? Sound.NONE : sound;
            this.messageKey = messageKey;
            this.itemChanged = itemChanged;
            this.fluidChanged = fluidChanged;
        }

        public ItemStack getCursor() {
            return cursor;
        }

        public Sound getSound() {
            return sound;
        }

        public String getMessageKey() {
            return messageKey;
        }

        public boolean isItemChanged() {
            return itemChanged;
        }

        public boolean isFluidChanged() {
            return fluidChanged;
        }

        public boolean isChanged() {
            return itemChanged || fluidChanged;
        }
    }

    private static final class Source {

        final int kind;
        final IInventory inventory;

        Source(int kind, IInventory inventory) {
            this.kind = kind;
            this.inventory = inventory;
        }
    }

    private static final int SOURCE_STORAGE = 1;
    private static final int SOURCE_PLAYER = 2;

    private static final int DEST_CURSOR = 1;
    private static final int DEST_PLAYER = 2;
    private static final int DEST_STORAGE = 3;

    private static final class FluidMove {

        final long actual;
        final long reported;
        final boolean measured;
        final boolean threw;

        FluidMove(long actual, long reported, boolean measured, boolean threw) {
            this.actual = actual;
            this.reported = reported;
            this.measured = measured;
            this.threw = threw;
        }
    }

    private static final class InventorySnapshot {

        private final IInventory inventory;
        private final ItemStack[] slots;
        private final boolean[] empty;

        private InventorySnapshot(IInventory inventory, ItemStack[] slots, boolean[] empty) {
            this.inventory = inventory;
            this.slots = slots;
            this.empty = empty;
        }

        static InventorySnapshot capture(IInventory inventory) {
            if (inventory == null) {
                return null;
            }
            try {
                int size = inventory.getSizeInventory();
                if (size < 0 || size > 100000) {
                    return null;
                }
                ItemStack[] slots = new ItemStack[size];
                boolean[] empty = new boolean[size];
                for (int i = 0; i < size; i++) {
                    ItemStack stack = inventory.getStackInSlot(i);
                    if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
                        empty[i] = true;
                    } else {
                        slots[i] = stack.copy();
                    }
                }
                return new InventorySnapshot(inventory, slots, empty);
            } catch (RuntimeException e) {
                return null;
            } catch (LinkageError e) {
                return null;
            }
        }

        void restore() {
            try {
                for (int i = 0; i < slots.length; i++) {
                    inventory.setInventorySlotContents(i, empty[i] ? null : slots[i].copy());
                }
            } catch (RuntimeException e) {
                // Best effort; the caller has no better place to keep the items.
            } catch (LinkageError e) {
                // Best effort.
            }
        }
    }

    private TerminalFluidClicks() {}

    public static ItemStack normalize(ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return null;
        }
        return stack;
    }

    private static Result noChange(ItemStack cursor) {
        return new Result(cursor, Sound.NONE, null, false, false);
    }

    private static Result failure(ItemStack cursor, String message) {
        return new Result(cursor, Sound.NONE, message, false, false);
    }

    public static Result applyRow(List<IInventory> storage, IInventory playerMain, ItemStack cursor,
        TerminalFluids fluids, TerminalFluidKey fluid, int button, boolean shift, boolean ctrl) {
        return applyRow(
            storage,
            playerMain,
            cursor,
            fluids,
            fluid,
            button,
            shift,
            ctrl,
            ForgeFluidContainerAccess.INSTANCE);
    }

    public static Result applyRow(List<IInventory> storage, IInventory playerMain, ItemStack cursor,
        TerminalFluids fluids, TerminalFluidKey fluid, int button, boolean shift, boolean ctrl,
        FluidContainerAccess containers) {
        ItemStack current = normalize(cursor);
        if (fluid == null || fluid.getFluid() == null
            || fluids == null
            || storage == null
            || playerMain == null
            || containers == null
            || (button != TerminalClick.BUTTON_LEFT && button != TerminalClick.BUTTON_RIGHT)) {
            return noChange(current);
        }
        try {
            if (current != null) {
                Result filledCarried = tryFillCarried(playerMain, current, fluids, fluid, button, containers);
                if (filledCarried != null) {
                    return filledCarried;
                }
                if (safeIsFluidContainer(containers, current)) {
                    // As in the original: left click stores the carried container, right click
                    // empties it (or stores one item when it is not a filled fluid container).
                    return applyCarried(storage, playerMain, current, fluids, null, button, shift, ctrl, containers);
                }
                if (!shift) {
                    return failure(current, MSG_HANDFULL);
                }
                // Shift ignores the cursor item and puts the filled container into the inventory;
                // keep the cursor stack exactly as it was.
                Result shifted = fillBucketFromNetwork(storage, playerMain, fluids, fluid, true, containers);
                if (shifted.getCursor() == null) {
                    return new Result(
                        current,
                        shifted.getSound(),
                        shifted.getMessageKey(),
                        shifted.isItemChanged(),
                        shifted.isFluidChanged());
                }
                return shifted;
            }
            return fillBucketFromNetwork(storage, playerMain, fluids, fluid, shift, containers);
        } catch (RuntimeException e) {
            return noChange(current);
        } catch (LinkageError e) {
            return noChange(current);
        }
    }

    /**
     * Fills one unit of a container on the cursor from the fluid row, as the original
     * fillCarried: left click fills up to the container capacity, right click at most one bucket.
     * Returns null when the cursor item cannot take this fluid, so the click falls through to the
     * normal carried-item rule.
     */
    private static Result tryFillCarried(IInventory playerMain, ItemStack cursor, TerminalFluids fluids,
        TerminalFluidKey fluid, int button, FluidContainerAccess containers) {
        ItemStack unit = unit(cursor);
        if (unit == null) {
            return null;
        }
        long maxRequest = button == TerminalClick.BUTTON_RIGHT ? BUCKET_AMOUNT : Long.MAX_VALUE;
        FluidContainerAccess.FillResult planned = safeFill(containers, unit, fluid, maxRequest, true);
        if (planned == null || planned.getMoved() <= 0L || planned.getContainer() == null) {
            return null;
        }
        long plannedMoved = planned.getMoved();
        if (plannedMoved <= 0L) {
            return null;
        }
        // Fill simulated on a copy; verify network can supply it before changing anything.
        long beforeCount = countFluid(fluids, fluid);
        long simulatedDrain = simulateDrain(fluids, fluid, plannedMoved);
        if (beforeCount < 0L || simulatedDrain < plannedMoved) {
            return failure(cursor, MSG_TOOLITTLE);
        }
        int dest = DEST_CURSOR;
        if (cursor.stackSize > 1) {
            dest = DEST_PLAYER;
            if (!canInsertIntoInventory(playerMain, planned.getContainer())) {
                dest = DEST_STORAGE;
            }
            if (dest == DEST_STORAGE) {
                // tryFillCarried has no access to the network item storages; when the cursor has
                // a stack, put the result in the inventory as the original tray does (the result
                // stack is placed by the caller's cursor update only if there is room).
                return failure(cursor, MSG_HANDFULL);
            }
        }
        FluidMove drained = drainFluid(fluids, fluid, plannedMoved);
        long actualDrained = drained.actual;
        if (drained.threw) {
            if (actualDrained > 0L) {
                returnFluid(fluids, fluid, actualDrained);
            }
            return failure(cursor, MSG_TOOLITTLE);
        }
        if (actualDrained <= 0L) {
            return failure(cursor, MSG_TOOLITTLE);
        }
        if (actualDrained > plannedMoved) {
            returnFluid(fluids, fluid, actualDrained - plannedMoved);
            actualDrained = plannedMoved;
        }
        if (actualDrained < plannedMoved) {
            returnFluid(fluids, fluid, actualDrained);
            return failure(cursor, MSG_TOOLITTLE);
        }
        FluidContainerAccess.FillResult real = safeFill(containers, unit, fluid, plannedMoved, false);
        long realMoved = real == null ? 0L : real.getMoved();
        ItemStack resultContainer = real == null ? null : real.getContainer();
        if (realMoved <= 0L || resultContainer == null) {
            returnFluid(fluids, fluid, plannedMoved);
            return failure(cursor, MSG_TOOLITTLE);
        }
        if (realMoved > plannedMoved) {
            // A lying container claims more than the network gave; keep the original item and
            // return all drained fluid.
            returnFluid(fluids, fluid, plannedMoved);
            return failure(cursor, MSG_TOOLITTLE);
        }
        if (realMoved < plannedMoved) {
            returnFluid(fluids, fluid, plannedMoved - realMoved);
        }
        if (dest == DEST_CURSOR) {
            return new Result(resultContainer, Sound.TAKEN, null, true, true);
        }
        ItemStack rest = safeInsertIntoInventory(playerMain, resultContainer);
        if (rest != null) {
            returnFluid(fluids, fluid, realMoved);
            return failure(cursor, MSG_HANDFULL);
        }
        ItemStack remaining = cursor.copy();
        remaining.stackSize = cursor.stackSize - 1;
        return new Result(remaining, Sound.TAKEN, null, true, true);
    }

    private static Result fillBucketFromNetwork(List<IInventory> storage, IInventory playerMain, TerminalFluids fluids,
        TerminalFluidKey fluid, boolean shift, FluidContainerAccess containers) {
        List<FluidContainerAccess.FixedContainer> fixed = safeFixedContainers(containers, fluid);
        boolean sawFillableButNoRoom = false;
        // 1. Registered containers (vanilla bucket first): take an empty container out of the
        // network, or the one the player carries in the inventory, fill it and put it back.
        for (FluidContainerAccess.FixedContainer container : fixed) {
            if (container == null || container.getEmpty() == null || container.getFilled() == null) {
                continue;
            }
            long amount = container.getAmount();
            if (amount <= 0L) {
                continue;
            }
            Source source = findEmptyContainer(storage, playerMain, container.getEmpty());
            if (source == null) {
                continue;
            }
            if (shift && !canInsertIntoInventory(playerMain, container.getFilled())) {
                sawFillableButNoRoom = true;
                continue;
            }
            long listCount = countFluid(fluids, fluid);
            long simulatedDrain = simulateDrain(fluids, fluid, amount);
            if (listCount < amount || simulatedDrain < amount) {
                return failure(null, MSG_TOOLITTLE);
            }
            Result result = takeFixedContainer(
                storage,
                playerMain,
                fluids,
                fluid,
                container,
                source,
                shift,
                containers);
            if (result != null) {
                return result;
            }
            // Extraction failed between simulation and execution (another player took it).
            return failure(null, MSG_NOEMPTY);
        }
        // 2. Other registered containers and IFluidContainerItem tanks the player holds.
        Result held = fillHeldContainer(playerMain, fluids, fluid, shift, containers);
        if (held != null) {
            return held;
        }
        if (sawFillableButNoRoom) {
            return noChange(null);
        }
        return failure(null, fixed.isEmpty() ? MSG_NOBUCKET : MSG_NOEMPTY);
    }

    private static Result fillHeldContainer(IInventory playerMain, TerminalFluids fluids, TerminalFluidKey fluid,
        boolean shift, FluidContainerAccess containers) {
        int size = safeSize(playerMain);
        for (int slot = 0; slot < size; slot++) {
            ItemStack stack = safeGet(playerMain, slot);
            if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
                continue;
            }
            ItemStack unit = unit(stack);
            if (unit == null) {
                continue;
            }
            FluidContainerAccess.FillResult planned = safeFill(containers, unit, fluid, BUCKET_AMOUNT, true);
            if (planned == null || planned.getMoved() <= 0L || planned.getContainer() == null) {
                continue;
            }
            long moved = planned.getMoved();
            if (moved <= 0L) {
                continue;
            }
            boolean single = stack.stackSize == 1;
            if (!single && !canInsertIntoInventory(playerMain, planned.getContainer())) {
                return noChange(null);
            }
            if (single && !canReplaceSlot(playerMain, slot, planned.getContainer())) {
                return noChange(null);
            }
            long listCount = countFluid(fluids, fluid);
            long simulated = simulateDrain(fluids, fluid, BUCKET_AMOUNT);
            if (listCount < BUCKET_AMOUNT || simulated < BUCKET_AMOUNT) {
                return failure(null, MSG_TOOLITTLE);
            }
            long available = Math.min(moved, BUCKET_AMOUNT);
            if (simulated < available || listCount < available) {
                return failure(null, MSG_TOOLITTLE);
            }
            // Take the unit container out of the player's inventory first.
            ItemStack taken = extractUnitFromInventory(playerMain, unit);
            if (taken == null) {
                return noChange(null);
            }
            FluidMove drained = drainFluid(fluids, fluid, available);
            if (drained.threw) {
                if (drained.actual > 0L) {
                    returnFluid(fluids, fluid, drained.actual);
                }
                return failureKeepingTaken(playerMain, taken, MSG_TOOLITTLE);
            }
            if (drained.actual <= 0L) {
                return failureKeepingTaken(playerMain, taken, MSG_TOOLITTLE);
            }
            long actual = drained.actual;
            if (actual > available) {
                returnFluid(fluids, fluid, actual - available);
                actual = available;
            }
            if (actual < available) {
                returnFluid(fluids, fluid, actual);
                return failureKeepingTaken(playerMain, taken, MSG_TOOLITTLE);
            }
            FluidContainerAccess.FillResult real = safeFill(containers, taken, fluid, actual, false);
            long realMoved = real == null ? 0L : real.getMoved();
            ItemStack result = real == null ? null : real.getContainer();
            if (realMoved <= 0L || result == null) {
                returnFluid(fluids, fluid, actual);
                return failureKeepingTaken(playerMain, taken, MSG_TOOLITTLE);
            }
            if (realMoved > actual) {
                returnFluid(fluids, fluid, actual);
                return failureKeepingTaken(playerMain, taken, MSG_TOOLITTLE);
            }
            if (realMoved < actual) {
                returnFluid(fluids, fluid, actual - realMoved);
            }
            if (single) {
                if (!safeSetSlot(playerMain, slot, result)) {
                    returnFluid(fluids, fluid, realMoved);
                    return failureKeepingTaken(playerMain, taken, MSG_HANDFULL);
                }
                return new Result(null, Sound.TAKEN, null, true, true);
            }
            ItemStack rest = safeInsertIntoInventory(playerMain, result);
            if (rest != null) {
                // Roll the fluid back and discard the filled copy; the original unit container
                // must come back, not the filled one (which would duplicate the fluid).
                returnFluid(fluids, fluid, realMoved);
                return failureKeepingTaken(playerMain, taken, MSG_HANDFULL);
            }
            return new Result(null, Sound.TAKEN, null, true, true);
        }
        return null;
    }

    private static Result takeFixedContainer(List<IInventory> storage, IInventory playerMain, TerminalFluids fluids,
        TerminalFluidKey fluid, FluidContainerAccess.FixedContainer container, Source source, boolean shift,
        FluidContainerAccess containers) {
        ItemStack empty = extractUnit(source, container.getEmpty());
        if (empty == null) {
            return null;
        }
        long required = container.getAmount();
        FluidMove drained = drainFluid(fluids, fluid, required);
        long actual = drained.actual;
        if (drained.threw) {
            if (actual > 0L) {
                returnFluid(fluids, fluid, actual);
            }
            return leftOver(storage, playerMain, empty, source, MSG_TOOLITTLE);
        }
        if (actual <= 0L) {
            return leftOver(storage, playerMain, empty, source, MSG_TOOLITTLE);
        }
        if (actual > required) {
            returnFluid(fluids, fluid, actual - required);
            actual = required;
        }
        if (actual < required) {
            returnFluid(fluids, fluid, actual);
            return leftOver(storage, playerMain, empty, source, MSG_TOOLITTLE);
        }
        FluidContainerAccess.FillResult made = safeFill(containers, empty, fluid, required, false);
        long moved = made == null ? 0L : made.getMoved();
        ItemStack filled = made == null ? null : made.getContainer();
        if (moved != required || filled == null) {
            returnFluid(fluids, fluid, required);
            return leftOver(storage, playerMain, empty, source, MSG_TOOLITTLE);
        }
        if (shift) {
            ItemStack rest = safeInsertIntoInventory(playerMain, filled);
            if (rest != null) {
                returnFluid(fluids, fluid, required);
                ItemStack leftover = restoreEmpty(storage, playerMain, empty, source);
                // Try to keep the filled container rather than lose it; if the fluid went back
                // and the filled item stayed, putting it on the cursor would duplicate fluid.
                // The empty container was restored, so nothing was consumed here.
                if (leftover != null) {
                    return new Result(leftover, Sound.NONE, MSG_HANDFULL, true, false);
                }
                return failure(null, MSG_HANDFULL);
            }
            return new Result(null, Sound.TAKEN, null, true, true);
        }
        return new Result(filled, Sound.TAKEN, null, true, true);
    }

    private static Result leftOver(List<IInventory> storage, IInventory playerMain, ItemStack empty, Source source,
        String message) {
        ItemStack rest = restoreEmpty(storage, playerMain, empty, source);
        if (rest != null) {
            return new Result(rest, Sound.NONE, message, true, false);
        }
        return failure(null, message);
    }

    private static ItemStack restoreEmpty(List<IInventory> storage, IInventory playerMain, ItemStack empty,
        Source source) {
        if (empty == null) {
            return null;
        }
        if (source != null && source.inventory != null) {
            ItemStack rest = safeInsertIntoInventory(source.inventory, empty);
            if (rest == null) {
                return null;
            }
        }
        if (storage != null) {
            ItemStack rest = safeInsertIntoStorage(storage, empty);
            if (rest == null) {
                return null;
            }
            empty = rest;
        }
        if (playerMain != null) {
            ItemStack rest = safeInsertIntoInventory(playerMain, empty);
            if (rest == null) {
                return null;
            }
            empty = rest;
        }
        return empty;
    }

    public static Result applyCarried(List<IInventory> storage, IInventory playerMain, ItemStack cursor,
        TerminalFluids fluids, TerminalFluidKey expectedFluid, int button, boolean shift, boolean ctrl) {
        return applyCarried(
            storage,
            playerMain,
            cursor,
            fluids,
            expectedFluid,
            button,
            shift,
            ctrl,
            ForgeFluidContainerAccess.INSTANCE);
    }

    /**
     * Original rule with a carried item on the grid: left click stores the item stack, right click
     * tries to empty one fluid container into the network (Shift: at most one bucket, Ctrl: the
     * empty container goes to storage) and otherwise stores one item.
     */
    public static Result applyCarried(List<IInventory> storage, IInventory playerMain, ItemStack cursor,
        TerminalFluids fluids, TerminalFluidKey expectedFluid, int button, boolean shift, boolean ctrl,
        FluidContainerAccess containers) {
        ItemStack current = normalize(cursor);
        if (current == null || storage == null
            || playerMain == null
            || fluids == null
            || containers == null
            || (button != TerminalClick.BUTTON_LEFT && button != TerminalClick.BUTTON_RIGHT)) {
            return noChange(current);
        }
        try {
            if (button == TerminalClick.BUTTON_LEFT) {
                return storeCarried(storage, current);
            }
            return emptyCarried(storage, playerMain, current, fluids, shift, ctrl, containers);
        } catch (RuntimeException e) {
            return noChange(current);
        } catch (LinkageError e) {
            return noChange(current);
        }
    }

    private static Result storeCarried(List<IInventory> storage, ItemStack cursor) {
        ItemStack remainder = safeInsertIntoStorage(storage, cursor);
        int remaining = remainder == null ? 0 : remainder.stackSize;
        if (remaining == cursor.stackSize) {
            return noChange(cursor);
        }
        return new Result(remainder, Sound.STORED, null, true, false);
    }

    private static Result emptyCarried(List<IInventory> storage, IInventory playerMain, ItemStack cursor,
        TerminalFluids fluids, boolean shift, boolean ctrl, FluidContainerAccess containers) {
        ItemStack unit = unit(cursor);
        if (unit == null) {
            return storeOneFallback(storage, cursor, null);
        }
        FluidContainerAccess.ItemFluid content = safeFluidOf(containers, unit);
        if (content == null || content.getAmount() <= 0L || content.getKey() == null) {
            return storeOneFallback(storage, cursor, null);
        }
        long limit = shift && !ctrl ? BUCKET_AMOUNT : Long.MAX_VALUE;
        long target = Math.min(content.getAmount(), limit);
        FluidContainerAccess.DrainResult planned = safeDrain(containers, unit, target, true);
        if (planned == null || planned.getMoved() <= 0L || planned.getKey() == null || planned.getContainer() == null) {
            return storeOneFallback(storage, cursor, MSG_NOTANK);
        }
        long plannedMoved = planned.getMoved();
        TerminalFluidKey fluid = planned.getKey();
        long simulated = simulateFill(fluids, fluid, plannedMoved);
        if (simulated < plannedMoved) {
            // The tanks can take only a part (or none): do not pour partially and do not store
            // the item; the click does nothing.
            return failure(cursor, MSG_NOTANK);
        }
        int destination = chooseCarriedDestination(storage, playerMain, cursor.stackSize, ctrl, planned.getContainer());
        if (destination == 0) {
            return failure(cursor, MSG_NOTANK);
        }
        FluidContainerAccess.DrainResult drained = safeDrain(containers, unit, target, false);
        if (drained == null || drained.getMoved() <= 0L || drained.getContainer() == null) {
            return failure(cursor, MSG_NOTANK);
        }
        long move = drained.getMoved();
        TerminalFluidKey movedFluid = drained.getKey() == null ? fluid : drained.getKey();
        if (!movedFluid.equals(fluid)) {
            return failure(cursor, MSG_NOTANK);
        }
        if (move > plannedMoved) {
            return failure(cursor, MSG_NOTANK);
        }
        ItemStack resultContainer = drained.getContainer();
        // Re-check network space with the amount the item really drained.
        if (simulateFill(fluids, fluid, move) < move) {
            return failure(cursor, MSG_NOTANK);
        }
        FluidMove added = fillFluid(fluids, fluid, move);
        long addedAmount = added.actual;
        if (added.threw) {
            if (addedAmount > 0L) {
                removeFluid(fluids, fluid, addedAmount);
            }
            return failure(cursor, MSG_NOTANK);
        }
        if (addedAmount > move) {
            removeFluid(fluids, fluid, addedAmount - move);
            addedAmount = move;
        }
        if (addedAmount < move) {
            if (addedAmount > 0L) {
                removeFluid(fluids, fluid, addedAmount);
            }
            return failure(cursor, MSG_NOTANK);
        }
        // The fluid is in the network now; put the result container where the original rule says.
        if (destination == DEST_CURSOR) {
            return new Result(resultContainer, Sound.STORED, null, true, true);
        }
        ItemStack rest;
        if (destination == DEST_PLAYER) {
            rest = safeInsertIntoInventory(playerMain, resultContainer);
        } else {
            rest = safeInsertIntoStorage(storage, resultContainer);
        }
        if (rest != null) {
            // The destination changed between the simulation and the real insert. Take the
            // fluid back out and leave the cursor untouched.
            FluidMove removed = drainFluid(fluids, fluid, move);
            if (removed.actual >= move) {
                return failure(cursor, MSG_NOTANK);
            }
            // If taking it back failed, never drop the original cursor item.
            return new Result(resultContainer, Sound.STORED, MSG_NOTANK, true, true);
        }
        if (cursor.stackSize <= 1) {
            return new Result(null, Sound.STORED, null, true, true);
        }
        ItemStack remaining = cursor.copy();
        remaining.stackSize = cursor.stackSize - 1;
        return new Result(remaining, Sound.STORED, null, true, true);
    }

    private static Result storeOneFallback(List<IInventory> storage, ItemStack cursor, String message) {
        ItemStack one = cursor.copy();
        one.stackSize = 1;
        ItemStack rest = safeInsertIntoStorage(storage, one);
        if (rest == null) {
            if (cursor.stackSize <= 1) {
                return new Result(null, Sound.STORED, message, true, false);
            }
            ItemStack remaining = cursor.copy();
            remaining.stackSize = cursor.stackSize - 1;
            return new Result(remaining, Sound.STORED, message, true, false);
        }
        return new Result(cursor, Sound.NONE, message, false, false);
    }

    private static int chooseCarriedDestination(List<IInventory> storage, IInventory playerMain, int cursorCount,
        boolean ctrl, ItemStack resultContainer) {
        if (cursorCount <= 1 && !ctrl) {
            return DEST_CURSOR;
        }
        if (ctrl) {
            if (canInsertIntoStorage(storage, resultContainer)) {
                return DEST_STORAGE;
            }
            if (canInsertIntoInventory(playerMain, resultContainer)) {
                return DEST_PLAYER;
            }
            return 0;
        }
        if (canInsertIntoInventory(playerMain, resultContainer)) {
            return DEST_PLAYER;
        }
        if (canInsertIntoStorage(storage, resultContainer)) {
            return DEST_STORAGE;
        }
        return 0;
    }

    private static List<FluidContainerAccess.FixedContainer> safeFixedContainers(FluidContainerAccess containers,
        TerminalFluidKey fluid) {
        try {
            List<FluidContainerAccess.FixedContainer> list = containers.fixedContainers(fluid);
            return list == null ? Collections.<FluidContainerAccess.FixedContainer>emptyList() : list;
        } catch (RuntimeException e) {
            return Collections.emptyList();
        } catch (LinkageError e) {
            return Collections.emptyList();
        }
    }

    private static boolean safeIsFluidContainer(FluidContainerAccess containers, ItemStack stack) {
        try {
            return containers.isFluidContainer(stack);
        } catch (RuntimeException e) {
            return false;
        } catch (LinkageError e) {
            return false;
        }
    }

    private static FluidContainerAccess.ItemFluid safeFluidOf(FluidContainerAccess containers, ItemStack stack) {
        try {
            return containers.fluidOf(stack);
        } catch (RuntimeException e) {
            return null;
        } catch (LinkageError e) {
            return null;
        }
    }

    private static FluidContainerAccess.FillResult safeFill(FluidContainerAccess containers, ItemStack stack,
        TerminalFluidKey fluid, long maxAmount, boolean simulate) {
        try {
            return containers.fill(stack, fluid, maxAmount, simulate);
        } catch (RuntimeException e) {
            return null;
        } catch (LinkageError e) {
            return null;
        }
    }

    private static FluidContainerAccess.DrainResult safeDrain(FluidContainerAccess containers, ItemStack stack,
        long maxAmount, boolean simulate) {
        try {
            return containers.drain(stack, maxAmount, simulate);
        } catch (RuntimeException e) {
            return null;
        } catch (LinkageError e) {
            return null;
        }
    }

    private static Source findEmptyContainer(List<IInventory> storage, IInventory playerMain, ItemStack empty) {
        if (storage != null) {
            for (IInventory inventory : storage) {
                if (canExtractOne(inventory, empty)) {
                    return new Source(SOURCE_STORAGE, inventory);
                }
            }
        }
        if (canExtractOne(playerMain, empty)) {
            return new Source(SOURCE_PLAYER, playerMain);
        }
        return null;
    }

    private static boolean canExtractOne(IInventory inventory, ItemStack prototype) {
        if (inventory == null || prototype == null) {
            return false;
        }
        try {
            return StorageLogic.extract(Collections.singletonList(inventory), prototype, 1, true) != null;
        } catch (RuntimeException e) {
            return false;
        } catch (LinkageError e) {
            return false;
        }
    }

    private static ItemStack extractUnit(Source source, ItemStack prototype) {
        if (source == null || source.inventory == null) {
            return null;
        }
        return extractUnitFromInventory(source.inventory, prototype);
    }

    private static ItemStack extractUnitFromInventory(IInventory inventory, ItemStack prototype) {
        if (inventory == null || prototype == null) {
            return null;
        }
        InventorySnapshot snapshot = InventorySnapshot.capture(inventory);
        if (snapshot == null) {
            return null;
        }
        try {
            ItemStack taken = StorageLogic.extract(Collections.singletonList(inventory), prototype, 1, false);
            if (taken == null) {
                return null;
            }
            return taken;
        } catch (RuntimeException e) {
            snapshot.restore();
            return null;
        } catch (LinkageError e) {
            snapshot.restore();
            return null;
        }
    }

    private static boolean canInsertIntoInventory(IInventory inventory, ItemStack stack) {
        if (inventory == null || stack == null) {
            return false;
        }
        try {
            return StorageLogic.insert(Collections.singletonList(inventory), stack, true) == null;
        } catch (RuntimeException e) {
            return false;
        } catch (LinkageError e) {
            return false;
        }
    }

    private static boolean canInsertIntoStorage(List<IInventory> storage, ItemStack stack) {
        if (storage == null || stack == null) {
            return false;
        }
        ItemStack remaining = stack.copy();
        for (IInventory inventory : storage) {
            if (remaining == null) {
                return true;
            }
            if (inventory == null) {
                continue;
            }
            try {
                remaining = StorageLogic.insert(Collections.singletonList(inventory), remaining, true);
            } catch (RuntimeException e) {
                // Try the next storage.
            } catch (LinkageError e) {
                // Try the next storage.
            }
        }
        return remaining == null;
    }

    private static boolean canReplaceSlot(IInventory inventory, int slot, ItemStack result) {
        if (inventory == null || result == null) {
            return false;
        }
        try {
            return inventory.isItemValidForSlot(slot, result.copy());
        } catch (RuntimeException e) {
            return false;
        } catch (LinkageError e) {
            return false;
        }
    }

    private static boolean safeSetSlot(IInventory inventory, int slot, ItemStack stack) {
        if (inventory == null || stack == null) {
            return false;
        }
        InventorySnapshot snapshot = InventorySnapshot.capture(inventory);
        if (snapshot == null) {
            return false;
        }
        try {
            inventory.setInventorySlotContents(slot, stack.copy());
            ItemStack readBack = inventory.getStackInSlot(slot);
            if (readBack == null || readBack.getItem() != stack.getItem() || readBack.stackSize != stack.stackSize) {
                snapshot.restore();
                return false;
            }
            ItemKey expectedKey = ItemKey.of(stack);
            ItemKey readKey = ItemKey.of(readBack);
            if (expectedKey == null || !expectedKey.equals(readKey)) {
                snapshot.restore();
                return false;
            }
            try {
                inventory.markDirty();
            } catch (RuntimeException e) {
                // The item is in place; a throwing markDirty must not undo it.
            } catch (LinkageError e) {
                // Same.
            }
            return true;
        } catch (RuntimeException e) {
            snapshot.restore();
            return false;
        } catch (LinkageError e) {
            snapshot.restore();
            return false;
        }
    }

    private static ItemStack safeInsertIntoInventory(IInventory inventory, ItemStack input) {
        if (inventory == null || input == null || input.stackSize <= 0) {
            return null;
        }
        InventorySnapshot snapshot = InventorySnapshot.capture(inventory);
        if (snapshot == null) {
            return input.copy();
        }
        try {
            ItemStack rest = StorageLogic.insert(Collections.singletonList(inventory), input.copy(), false);
            if (rest != null && rest.stackSize == input.stackSize) {
                snapshot.restore();
                return rest;
            }
            return rest;
        } catch (RuntimeException e) {
            snapshot.restore();
            return input.copy();
        } catch (LinkageError e) {
            snapshot.restore();
            return input.copy();
        }
    }

    private static ItemStack safeInsertIntoStorage(List<IInventory> storage, ItemStack input) {
        ItemStack remaining = input == null ? null : input.copy();
        if (remaining == null || remaining.stackSize <= 0 || storage == null) {
            return remaining;
        }
        for (IInventory inventory : storage) {
            if (remaining == null) {
                return null;
            }
            if (inventory == null) {
                continue;
            }
            InventorySnapshot snapshot = InventorySnapshot.capture(inventory);
            if (snapshot == null) {
                continue;
            }
            try {
                int before = remaining.stackSize;
                ItemStack rest = StorageLogic.insert(Collections.singletonList(inventory), remaining.copy(), false);
                int after = rest == null ? 0 : rest.stackSize;
                if (after > before) {
                    snapshot.restore();
                    continue;
                }
                remaining = rest;
            } catch (RuntimeException e) {
                snapshot.restore();
            } catch (LinkageError e) {
                snapshot.restore();
            }
        }
        return remaining;
    }

    private static ItemStack restoreIntoPlayer(IInventory playerMain, ItemStack stack) {
        if (stack == null || playerMain == null) {
            return stack;
        }
        return safeInsertIntoInventory(playerMain, stack);
    }

    private static Result failureKeepingTaken(IInventory playerMain, ItemStack taken, String message) {
        ItemStack leftover = restoreIntoPlayer(playerMain, taken);
        if (leftover != null) {
            return new Result(leftover, Sound.NONE, message, true, false);
        }
        return failure(null, message);
    }

    private static int safeSize(IInventory inventory) {
        try {
            int size = inventory.getSizeInventory();
            return size < 0 ? 0 : size;
        } catch (RuntimeException e) {
            return 0;
        } catch (LinkageError e) {
            return 0;
        }
    }

    private static ItemStack safeGet(IInventory inventory, int slot) {
        try {
            return normalize(inventory.getStackInSlot(slot));
        } catch (RuntimeException e) {
            return null;
        } catch (LinkageError e) {
            return null;
        }
    }

    private static ItemStack unit(ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return null;
        }
        ItemStack copy = stack.copy();
        copy.stackSize = 1;
        return copy;
    }

    private static long countFluid(TerminalFluids fluids, TerminalFluidKey fluid) {
        try {
            Map<TerminalFluidKey, Long> list = fluids.list();
            if (list == null) {
                return 0L;
            }
            Long amount = list.get(fluid);
            return amount == null ? 0L : Math.max(0L, amount.longValue());
        } catch (RuntimeException e) {
            return -1L;
        } catch (LinkageError e) {
            return -1L;
        }
    }

    private static long simulateDrain(TerminalFluids fluids, TerminalFluidKey fluid, long amount) {
        if (amount <= 0L) {
            return 0L;
        }
        try {
            return Math.min(amount, Math.max(0L, fluids.drain(fluid, amount, true)));
        } catch (RuntimeException e) {
            return -1L;
        } catch (LinkageError e) {
            return -1L;
        }
    }

    private static long simulateFill(TerminalFluids fluids, TerminalFluidKey fluid, long amount) {
        if (amount <= 0L) {
            return 0L;
        }
        try {
            return Math.min(amount, Math.max(0L, fluids.fill(fluid, amount, true)));
        } catch (RuntimeException e) {
            return -1L;
        } catch (LinkageError e) {
            return -1L;
        }
    }

    private static FluidMove drainFluid(TerminalFluids fluids, TerminalFluidKey fluid, long amount) {
        long before = countFluid(fluids, fluid);
        long reported = 0L;
        boolean threw = false;
        try {
            reported = fluids.drain(fluid, amount, false);
        } catch (RuntimeException e) {
            threw = true;
        } catch (LinkageError e) {
            threw = true;
        }
        long after = countFluid(fluids, fluid);
        if (before >= 0L && after >= 0L) {
            long actual = Math.max(0L, before - after);
            return new FluidMove(actual, reported, true, threw);
        }
        long fallback = threw ? 0L : Math.max(0L, Math.min(amount, reported));
        return new FluidMove(fallback, reported, false, threw);
    }

    private static FluidMove fillFluid(TerminalFluids fluids, TerminalFluidKey fluid, long amount) {
        long before = countFluid(fluids, fluid);
        long reported = 0L;
        boolean threw = false;
        try {
            reported = fluids.fill(fluid, amount, false);
        } catch (RuntimeException e) {
            threw = true;
        } catch (LinkageError e) {
            threw = true;
        }
        long after = countFluid(fluids, fluid);
        if (before >= 0L && after >= 0L) {
            long actual = Math.max(0L, after - before);
            return new FluidMove(actual, reported, true, threw);
        }
        long fallback = threw ? 0L : Math.max(0L, Math.min(amount, reported));
        return new FluidMove(fallback, reported, false, threw);
    }

    private static long removeFluid(TerminalFluids fluids, TerminalFluidKey fluid, long amount) {
        long remaining = amount;
        for (int attempt = 0; attempt < 3 && remaining > 0L; attempt++) {
            long before = countFluid(fluids, fluid);
            long reported = 0L;
            boolean threw = false;
            try {
                reported = fluids.drain(fluid, remaining, false);
            } catch (RuntimeException e) {
                threw = true;
            } catch (LinkageError e) {
                threw = true;
            }
            long after = countFluid(fluids, fluid);
            long moved;
            if (before >= 0L && after >= 0L) {
                moved = Math.max(0L, before - after);
            } else {
                moved = threw ? 0L : Math.max(0L, Math.min(remaining, reported));
            }
            if (moved <= 0L) {
                if (!threw && reported <= 0L) {
                    break;
                }
                continue;
            }
            remaining -= Math.min(moved, remaining);
        }
        return amount - remaining;
    }

    private static long returnFluid(TerminalFluids fluids, TerminalFluidKey fluid, long amount) {
        long remaining = amount;
        for (int attempt = 0; attempt < 3 && remaining > 0L; attempt++) {
            long before = countFluid(fluids, fluid);
            long reported = 0L;
            boolean threw = false;
            try {
                reported = fluids.fill(fluid, remaining, false);
            } catch (RuntimeException e) {
                threw = true;
            } catch (LinkageError e) {
                threw = true;
            }
            long after = countFluid(fluids, fluid);
            long added;
            if (before >= 0L && after >= 0L) {
                added = Math.max(0L, after - before);
            } else {
                added = threw ? 0L : Math.max(0L, Math.min(remaining, reported));
            }
            if (added <= 0L) {
                if (!threw && reported <= 0L) {
                    break;
                }
                continue;
            }
            remaining -= Math.min(added, remaining);
        }
        return amount - remaining;
    }

}
