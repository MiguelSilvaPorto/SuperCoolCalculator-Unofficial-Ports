/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Shift-result crafting: crafts with plain ingredients run in groups, everything else one by one.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

/**
 * One shift click on the crafting result, worked off in steps under the caller's deadline.
 * <p>
 * A group: when the recipe is one whose result depends only on the kinds in the grid and no
 * ingredient leaves a container behind, the number of crafts that fit is calculated, the
 * ingredients of each kind are really taken from the network with one extract, and only then the
 * crafts are done. Nothing is given out that was not taken before, so a stock that is smaller than
 * announced can only make the group shorter. Everything else is crafted one by one.
 * <p>
 * The session holds no items between two steps: the grid is read from the state at the start of a
 * step and written back at its end. When somebody else changed the grid meanwhile the job ends.
 */
public final class ShiftCraftSession {

    private static final int SLOTS = CraftingGridState.SLOTS;
    private static final int WORKED = 1;
    private static final int NO_RECIPE = 0;
    private static final int NO_ROOM = -1;
    private static final int STOPPED = -2;
    private static final int RECOVER_READY = 1;
    private static final int RECOVER_WAIT = 0;
    private static final int RECOVER_NOTHING = -1;

    private final CraftingGridState state;
    private final CraftingGridLogic.RecipeFinder finder;
    private final IInventory playerMain;
    private final List<ItemStack> homeless;
    private final CraftingGridLogic.CraftListener listener;

    private long expectedRevision;
    private boolean done;
    private boolean stepping;
    private int crafts;
    private int groups;

    private CraftingGridLogic.RecipeMatch match;
    private ItemKey[] matchedKeys;
    private int[] matchedCounts;

    ShiftCraftSession(CraftingGridState state, CraftingGridLogic.RecipeFinder finder, IInventory playerMain,
        List<ItemStack> homeless, CraftingGridLogic.CraftListener listener) {
        this.state = state;
        this.finder = finder;
        this.playerMain = playerMain;
        this.homeless = homeless;
        this.listener = listener == null ? CraftingGridLogic.NO_LISTENER : listener;
        this.done = state == null || finder == null || playerMain == null;
        this.expectedRevision = state == null ? 0L : state.revision();
    }

    public boolean isDone() {
        return done;
    }

    public int craftsDone() {
        return crafts;
    }

    /** How many groups were taken from the network at once; for tests. */
    int groupsDone() {
        return groups;
    }

    /** True when this job still works on the given grid (a replaced block has a new one). */
    public boolean worksOn(CraftingGridState other) {
        return state == other;
    }

    /** Ends the job. Crafts already done stay done; there is nothing to give back. */
    public void cancel() {
        done = true;
    }

    /**
     * Crafts until the deadline has passed, but at least once. The network is given anew for each
     * step because the view of the previous tick may be outdated. Returns true when crafted.
     */
    public boolean step(ItemStore network, long deadlineNanos) {
        if (done || stepping) {
            return false;
        }
        if (state.revision() != expectedRevision) {
            done = true;
            return false;
        }
        int before = crafts;
        InventoryCrafting matrix = CraftingGridLogic.matrixOf(state.snapshotGrid());
        stepping = true;
        try {
            boolean bonusUsed = false;
            while (!done) {
                int outcome = work(matrix, network);
                boolean timeLeft = deadlineNanos == Long.MAX_VALUE || System.nanoTime() < deadlineNanos;
                if (outcome == STOPPED || outcome == NO_ROOM) {
                    done = true;
                    break;
                }
                if (outcome == NO_RECIPE) {
                    int recovered = recover(matrix, network);
                    if (recovered == RECOVER_WAIT) {
                        break;
                    }
                    if (recovered == RECOVER_NOTHING) {
                        done = true;
                        break;
                    }
                    if (!timeLeft) {
                        if (bonusUsed) {
                            done = true;
                            break;
                        }
                        bonusUsed = true;
                    }
                    continue;
                }
                if (crafts >= CraftingGridLogic.MAX_SHIFT_CRAFTS) {
                    done = true;
                    break;
                }
                if (!timeLeft) {
                    ItemStack possible = resultFor(matrix);
                    if (possible != null) {
                        if (roomFor(possible) <= 0) {
                            done = true;
                        }
                        break;
                    }
                    int recovered = recover(matrix, network);
                    if (recovered == RECOVER_WAIT) {
                        break;
                    }
                    if (recovered == RECOVER_NOTHING) {
                        done = true;
                        break;
                    }
                    if (bonusUsed) {
                        done = true;
                        break;
                    }
                    bonusUsed = true;
                }
            }
        } catch (RuntimeException e) {
            done = true;
            throw e;
        } finally {
            stepping = false;
            CraftingGridLogic.writeMatrixToState(state, matrix);
            expectedRevision = state.revision();
        }
        return crafts > before;
    }

    /** One group or one craft. */
    private int work(InventoryCrafting matrix, ItemStore network) {
        ItemStack result = resultFor(matrix);
        if (result == null) {
            return NO_RECIPE;
        }
        int room = roomFor(result);
        if (room <= 0) {
            return NO_ROOM;
        }
        if (match != null && match.repeatable()) {
            Group group = Group
                .plan(matrix, state, network, Math.min(room, CraftingGridLogic.MAX_SHIFT_CRAFTS - crafts));
            if (group != null) {
                runGroup(group, matrix, network, result);
                return WORKED;
            }
        }
        if (!craftOne(matrix, network, result)) {
            return STOPPED;
        }
        return WORKED;
    }

    /** Before giving up for a missing recipe or ingredient, fill from the network and read the missing part. */
    private int recover(InventoryCrafting matrix, ItemStore network) {
        if (crafts <= 0 || !(network instanceof NetworkView)) {
            return RECOVER_NOTHING;
        }
        NetworkView view = (NetworkView) network;
        CraftingGridLogic.refillMatrix(matrix, state, network);
        if (workPossible(matrix)) {
            return RECOVER_READY;
        }
        if (!view.isRefreshing()) {
            return RECOVER_NOTHING;
        }
        if (!view.readMissing()) {
            return RECOVER_WAIT;
        }
        CraftingGridLogic.refillMatrix(matrix, state, network);
        return workPossible(matrix) ? RECOVER_READY : RECOVER_NOTHING;
    }

    private ItemStack resultFor(InventoryCrafting matrix) {
        findRecipe(matrix);
        ItemStack[] grid = CraftingGridLogic.snapshotOf(matrix);
        return CraftingGridState.normalize(match != null ? match.result(grid) : finder.result(grid));
    }

    /** True when a click that stopped at its deadline really has nothing left to craft. */
    private boolean workPossible(InventoryCrafting matrix) {
        ItemStack result = resultFor(matrix);
        return result != null && roomFor(result) > 0;
    }

    /** Asks for the recipe again only when something changed that the recipe can see. */
    private void findRecipe(InventoryCrafting matrix) {
        ItemKey[] keys = new ItemKey[SLOTS];
        int[] counts = new int[SLOTS];
        boolean same = matchedKeys != null;
        for (int i = 0; i < SLOTS; i++) {
            ItemStack stack = CraftingGridState.normalize(matrix.getStackInSlot(i));
            keys[i] = ItemKey.of(stack);
            counts[i] = stack == null ? 0 : stack.stackSize;
            if (same && (keys[i] == null ? matchedKeys[i] != null
                : !keys[i].equals(matchedKeys[i])
                    || counts[i] != matchedCounts[i] && (match == null || !match.repeatable()))) {
                same = false;
            }
        }
        if (!same) {
            match = finder.match(CraftingGridLogic.snapshotOf(matrix));
        }
        matchedKeys = keys;
        matchedCounts = counts;
    }

    /** How often the whole result fits into the player's inventory. */
    private int roomFor(ItemStack result) {
        long wanted = (long) (CraftingGridLogic.MAX_SHIFT_CRAFTS - crafts) * result.stackSize;
        long accepted = StorageLogic.insertBulk(Collections.singletonList(playerMain), result.copy(), wanted, true);
        return (int) (accepted / result.stackSize);
    }

    private boolean craftOne(InventoryCrafting matrix, ItemStore network, ItemStack result) {
        CraftingGridLogic.Consume prepared = CraftingGridLogic.prepareConsume(matrix);
        if (prepared == null) {
            // Another mod's item failed before anything was consumed: no event, no result.
            done = true;
            return false;
        }
        ItemStack given = result.copy();
        announce(given, matrix);
        if (!CraftingGridLogic.executeConsume(matrix, prepared, playerMain, network, homeless, listener)) {
            done = true;
            return false;
        }
        // Counted here: from now on the grid has changed and must be written back.
        crafts++;
        CraftingGridLogic.refillMatrix(matrix, state, network);
        give(given, matrix, network);
        return true;
    }

    private void announce(ItemStack given, InventoryCrafting matrix) {
        if (listener == CraftingGridLogic.NO_LISTENER) {
            return;
        }
        CraftingGridLogic.announce(listener, given, matrix);
    }

    /** Returns true when the result went into an empty grid slot, so the group must be planned again. */
    private boolean give(ItemStack given, InventoryCrafting matrix, ItemStore network) {
        return CraftingGridLogic.preserveMatrix(matrix, playerMain, network, given, homeless);
    }

    private void runGroup(Group group, InventoryCrafting matrix, ItemStore network, ItemStack result) {
        int before = crafts;
        groups++;
        try {
            int count = group.take(network);
            boolean events = listener != CraftingGridLogic.NO_LISTENER;
            ItemKey resultKey = ItemKey.of(result);
            Receiver receiver = new Receiver(result, matrix, network);
            for (int i = 0; i < count && !done; i++) {
                if (!events) {
                    group.consume(matrix);
                    crafts++;
                    if (receiver.accept()) {
                        group.giveBack(network, matrix, playerMain, homeless);
                        return;
                    }
                    continue;
                }
                ItemStack given = result.copy();
                group.remember(matrix);
                receiver.remember();
                announce(given, matrix);
                boolean untouched = group.unchanged(matrix) && receiver.unchanged();
                if (!untouched) {
                    // A listener changed the grid or the inventory: finish this craft the plain
                    // way with everything back in its place, and calculate again.
                    group.giveBack(network, matrix, playerMain, homeless);
                    CraftingGridLogic.Consume prepared = CraftingGridLogic.prepareConsume(matrix);
                    if (prepared != null && CraftingGridLogic
                        .executeConsume(matrix, prepared, playerMain, network, homeless, listener)) {
                        crafts++;
                        CraftingGridLogic.refillMatrix(matrix, state, network);
                        give(given, matrix, network);
                    } else {
                        done = true;
                    }
                    return;
                }
                group.consume(matrix);
                crafts++;
                if (given.stackSize == result.stackSize && resultKey.matches(given)) {
                    if (receiver.accept()) {
                        group.giveBack(network, matrix, playerMain, homeless);
                        return;
                    }
                } else {
                    group.giveBack(network, matrix, playerMain, homeless);
                    give(given, matrix, network);
                    return;
                }
            }
        } finally {
            group.giveBack(network, matrix, playerMain, homeless);
            if (network instanceof NetworkView) {
                CraftingGridLogic.refillMatrix(matrix, state, network);
            }
            if (crafts > before) {
                playerMain.markDirty();
            }
        }
    }

    /**
     * Gives equal results to the player. The first of a stack goes through the normal insert; the
     * following ones grow the stack that an insert would fill next, which is the first one with
     * room.
     */
    private final class Receiver {

        private final ItemStack result;
        private final ItemKey key;
        private final int limit;
        private final InventoryCrafting matrix;
        private final ItemStore network;
        private ItemStack open;
        private int openSlot;
        private final ItemStack[] slots = new ItemStack[playerMain.getSizeInventory()];
        private final int[] sizes = new int[slots.length];

        Receiver(ItemStack result, InventoryCrafting matrix, ItemStore network) {
            this.result = result;
            this.key = ItemKey.of(result);
            this.limit = Math.min(result.getMaxStackSize(), playerMain.getInventoryStackLimit());
            this.matrix = matrix;
            this.network = network;
        }

        boolean accept() {
            if (open != null && playerMain.getStackInSlot(openSlot) == open
                && open.stackSize + result.stackSize <= limit) {
                open.stackSize += result.stackSize;
                return false;
            }
            boolean placedInGrid = give(result.copy(), matrix, network);
            open = null;
            for (int slot = 0; slot < slots.length; slot++) {
                ItemStack stack = playerMain.getStackInSlot(slot);
                if (stack != null && stack.stackSize < limit && key.matches(stack)) {
                    open = stack;
                    openSlot = slot;
                    break;
                }
            }
            return placedInGrid;
        }

        void forget() {
            open = null;
        }

        void remember() {
            for (int slot = 0; slot < slots.length; slot++) {
                slots[slot] = playerMain.getStackInSlot(slot);
                sizes[slot] = slots[slot] == null ? 0 : slots[slot].stackSize;
            }
        }

        boolean unchanged() {
            for (int slot = 0; slot < slots.length; slot++) {
                ItemStack now = playerMain.getStackInSlot(slot);
                if (now != slots[slot] || now != null && now.stackSize != sizes[slot]) {
                    return false;
                }
            }
            return true;
        }
    }

    /** Ingredients of a number of equal crafts, taken from the network before the first one. */
    private static final class Group {

        private final ItemKey[] keys = new ItemKey[SLOTS];
        private final int[] counts = new int[SLOTS];
        private final boolean[] refills = new boolean[SLOTS];
        private final Map<ItemKey, int[]> held = new LinkedHashMap<ItemKey, int[]>();
        private int takenFromNetwork;
        private int consumedFromNetwork;
        private int returnedFromHeld;
        private final ItemStack[] seen = new ItemStack[SLOTS];
        private final int[] seenSizes = new int[SLOTS];
        private final int[] seenDamage = new int[SLOTS];
        private int wanted;
        private CraftingGridState gridState;

        /** Null when these crafts are not all alike and have to be done one by one. */
        static Group plan(InventoryCrafting matrix, CraftingGridState state, ItemStore network, int limit) {
            Group group = new Group();
            group.gridState = state;
            for (int i = 0; i < SLOTS; i++) {
                ItemStack stack = CraftingGridState.normalize(matrix.getStackInSlot(i));
                ItemKey pattern = network == null ? null : state.patternKey(i);
                if (stack == null) {
                    if (pattern != null && network.extract(pattern, 1, true) != null) {
                        return null; // The first refill changes the kinds in the grid.
                    }
                    continue;
                }
                if (stack.getItem()
                    .hasContainerItem(stack)) {
                    return null;
                }
                group.keys[i] = ItemKey.of(stack);
                group.counts[i] = stack.stackSize;
                if (pattern != null) {
                    if (!pattern.equals(group.keys[i])) {
                        return null;
                    }
                    group.refills[i] = true;
                    if (!group.held.containsKey(pattern)) {
                        group.held.put(pattern, new int[1]);
                    }
                }
            }
            int crafts = limit;
            for (int i = 0; i < SLOTS; i++) {
                if (group.keys[i] != null && !group.refills[i]) {
                    crafts = Math.min(crafts, group.counts[i]);
                }
            }
            Map<ItemKey, int[]> stock = new LinkedHashMap<ItemKey, int[]>();
            for (ItemKey key : group.held.keySet()) {
                int most = group.need(key, crafts) + group.lastRefills(key, crafts);
                ItemStack available = most <= 0 ? null : network.extract(key, most, true);
                stock.put(key, new int[] { available == null ? 0 : available.stackSize });
            }
            group.wanted = group.possible(crafts, stock);
            for (ItemKey key : group.held.keySet()) {
                int need = group.need(key, group.wanted);
                stock.get(key)[0] = Math.min(stock.get(key)[0], need + group.lastRefills(key, group.wanted));
            }
            group.request = stock;
            return group;
        }

        private Map<ItemKey, int[]> request;

        /** Pieces of this kind that must come from the network so that all the crafts can happen. */
        private int need(ItemKey key, int crafts) {
            int need = 0;
            for (int i = 0; i < SLOTS; i++) {
                if (refills[i] && key.equals(keys[i])) {
                    need += Math.max(0, crafts - counts[i]);
                }
            }
            return need;
        }

        /** Slots of this kind that are empty after the last craft and are filled once more. */
        private int lastRefills(ItemKey key, int crafts) {
            int refilled = 0;
            for (int i = 0; i < SLOTS; i++) {
                if (refills[i] && key.equals(keys[i]) && crafts >= counts[i]) {
                    refilled++;
                }
            }
            return refilled;
        }

        /** The largest number of crafts this stock is enough for; at least one, the grid is full. */
        private int possible(int limit, Map<ItemKey, int[]> stock) {
            int low = 1;
            int high = Math.max(1, limit);
            while (low < high) {
                int middle = low + (high - low + 1) / 2;
                boolean enough = true;
                for (Map.Entry<ItemKey, int[]> entry : stock.entrySet()) {
                    if (need(entry.getKey(), middle) > entry.getValue()[0]) {
                        enough = false;
                        break;
                    }
                }
                if (enough) {
                    low = middle;
                } else {
                    high = middle - 1;
                }
            }
            return low;
        }

        /** Really takes the ingredients, one extract for each kind, and tells how many crafts they allow. */
        int take(ItemStore network) {
            for (Map.Entry<ItemKey, int[]> entry : request.entrySet()) {
                int amount = entry.getValue()[0];
                if (amount <= 0) {
                    continue;
                }
                ItemStack taken = network.extract(entry.getKey(), amount, false);
                held.get(entry.getKey())[0] = taken == null ? 0 : Math.max(0, taken.stackSize);
                takenFromNetwork += held.get(entry.getKey())[0];
            }
            return possible(wanted, held);
        }

        /** One craft: one piece from each slot, and emptied slots are filled again. */
        void consume(InventoryCrafting matrix) {
            for (int i = 0; i < SLOTS; i++) {
                if (keys[i] == null) {
                    continue;
                }
                ItemStack stack = matrix.getStackInSlot(i);
                if (stack.stackSize > 1) {
                    ItemStack rest = stack.copy();
                    rest.stackSize--;
                    matrix.setInventorySlotContents(i, rest);
                } else {
                    matrix.setInventorySlotContents(i, null);
                }
            }
            for (int i = 0; i < SLOTS; i++) {
                if (!refills[i] || matrix.getStackInSlot(i) != null) {
                    continue;
                }
                int[] left = held.get(keys[i]);
                if (left[0] > 0) {
                    left[0]--;
                    consumedFromNetwork++;
                    matrix.setInventorySlotContents(i, keys[i].toStack(1));
                }
            }
        }

        void remember(InventoryCrafting matrix) {
            for (int i = 0; i < SLOTS; i++) {
                seen[i] = matrix.getStackInSlot(i);
                seenSizes[i] = seen[i] == null ? 0 : seen[i].stackSize;
                seenDamage[i] = seen[i] == null ? 0 : seen[i].getItemDamage();
            }
        }

        boolean unchanged(InventoryCrafting matrix) {
            for (int i = 0; i < SLOTS; i++) {
                ItemStack now = matrix.getStackInSlot(i);
                if (now != seen[i] || now != null && (keys[i] == null || now.stackSize != seenSizes[i]
                    || now.getItemDamage() != seenDamage[i]
                    || !keys[i].matches(now))) {
                    return false;
                }
            }
            return true;
        }

        /** Returns what an interrupted group did not use. Normally there is nothing. */
        void giveBack(ItemStore network, InventoryCrafting matrix, IInventory playerMain, List<ItemStack> homeless) {
            for (Map.Entry<ItemKey, int[]> entry : held.entrySet()) {
                int amount = entry.getValue()[0];
                if (amount <= 0) {
                    continue;
                }
                entry.getValue()[0] = 0;
                returnedFromHeld += amount;
                ItemStack left = entry.getKey()
                    .toStack(amount);
                try {
                    left = network instanceof NetworkView ? ((NetworkView) network).insertReadable(left, false)
                        : network.insert(left, false);
                } catch (RuntimeException e) {
                    SccLog.warning(SccLog.Part.TERMINAL, "Could not put crafting ingredients back into the network", e);
                }
                left = CraftingGridState.normalize(left);
                if (left != null) {
                    left = CraftingGridLogic.putIntoGrid(matrix, gridState, left);
                }
                if (left != null) {
                    left = CraftingGridState
                        .normalize(StorageLogic.insert(Collections.singletonList(playerMain), left, false));
                }
                if (left != null && homeless != null) {
                    homeless.add(left);
                }
            }
            int accounted = consumedFromNetwork + returnedFromHeld;
            if (takenFromNetwork != accounted) {
                SccLog.fault(
                    SccLog.Part.TERMINAL,
                    "ShiftCraftSession.Group.giveBack",
                    "Shift crafting ingredient count changed: taken=" + takenFromNetwork + " consumed="
                        + consumedFromNetwork
                        + " returned="
                        + returnedFromHeld
                        + " crafts="
                        + wanted,
                    null);
            }
        }
    }
}
