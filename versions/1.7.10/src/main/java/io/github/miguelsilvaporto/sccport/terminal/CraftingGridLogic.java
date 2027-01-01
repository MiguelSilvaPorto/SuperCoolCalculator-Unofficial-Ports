/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Grid clicks, recipe result consumption, refill, clear and recipe transfer rules adapted from
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/CraftingTerminalMenu.java and
 * network/CraftingTerminalBlockEntity.java, using 1.7.10 SlotCrafting container-item rules.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

/**
 * Pure 3x3 crafting grid actions. Every item movement goes through a small number of explicit
 * moves so the tests can prove that no stack is created or lost. All methods mutate the state
 * and the player inventory/cursor passed in, and never touch a world or a client class.
 */
public final class CraftingGridLogic {

    public static final int BUTTON_LEFT = 0;
    public static final int BUTTON_RIGHT = 1;
    public static final int MAX_SHIFT_CRAFTS = 4096;

    /** Seam for the recipe lookup: production uses {@link VanillaCraftingRecipes}. */
    public interface RecipeFinder {

        /** Result for the 9 grid stacks, or null when there is no recipe. */
        ItemStack result(ItemStack[] grid);

        /**
         * Optional richer lookup that also tells whether the crafts of this recipe are all alike.
         * It is asked again whenever the grid changed, so it has to be cheap for similar grids.
         */
        default RecipeMatch match(ItemStack[] grid) {
            return null;
        }

        /** The different results this grid can give; empty when there is nothing to choose. */
        default List<ItemStack> choices(ItemStack[] grid) {
            return java.util.Collections.emptyList();
        }
    }

    /** The recipe found for a grid. */
    public interface RecipeMatch {

        ItemStack result(ItemStack[] grid);

        /** True when match and result depend on nothing but the kinds in the nine slots. */
        boolean repeatable();
    }

    /** Receives the crafting events of the grid without depending on a game or event bus. */
    public interface CraftListener {

        /**
         * Called once per craft, before ingredients are consumed, with the live grid matrix. The
         * stack is the one the player gets, so a listener may change it.
         */
        void crafted(ItemStack result, IInventory matrix);

        /** Called when a container tool breaks on its last use. */
        default void itemDestroyed(ItemStack stack) {}
    }

    /** The listener used outside a player's window (pure tests and internal calls). */
    public static final CraftListener NO_LISTENER = new CraftListener() {

        @Override
        public void crafted(ItemStack result, IInventory matrix) {}

        @Override
        public void itemDestroyed(ItemStack stack) {}
    };

    private static final Container MATRIX_CONTAINER = new Container() {

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return false;
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            return null;
        }

        @Override
        public void onCraftMatrixChanged(IInventory inventory) {
            // The terminal owns the grid revision; an InventoryCrafting change is not a window refresh.
        }
    };

    private CraftingGridLogic() {}

    private static ItemStack normalize(ItemStack stack) {
        return CraftingGridState.normalize(stack);
    }

    private static boolean sameItem(ItemStack a, ItemStack b) {
        ItemKey ka = ItemKey.of(a);
        ItemKey kb = ItemKey.of(b);
        return ka != null && ka.equals(kb);
    }

    private static int maxStack(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return 0;
        }
        return Math.max(0, stack.getMaxStackSize());
    }

    /** Builds a real InventoryCrafting from nine grid stacks, copying each stack once. */
    static InventoryCrafting matrixOf(ItemStack[] grid) {
        InventoryCrafting matrix = new InventoryCrafting(MATRIX_CONTAINER, 3, 3);
        for (int i = 0; i < CraftingGridState.SLOTS; i++) {
            ItemStack stack = grid == null || i >= grid.length ? null : normalize(grid[i]);
            if (stack != null) {
                matrix.setInventorySlotContents(i, stack.copy());
            }
        }
        return matrix;
    }

    /** Nine copies of the matrix contents, used for recipe lookups that expect a snapshot. */
    static ItemStack[] snapshotOf(InventoryCrafting matrix) {
        ItemStack[] stacks = new ItemStack[CraftingGridState.SLOTS];
        for (int i = 0; i < stacks.length; i++) {
            ItemStack stack = normalize(matrix.getStackInSlot(i));
            stacks[i] = stack == null ? null : stack.copy();
        }
        return stacks;
    }

    /** Tells the listener about a craft. A failing listener of another mod does not stop the craft. */
    static void announce(CraftListener listener, ItemStack given, InventoryCrafting matrix) {
        if (listener == null) {
            return;
        }
        try {
            listener.crafted(given, matrix);
        } catch (RuntimeException e) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.TERMINAL,
                "A listener failed while an item was crafted in a terminal",
                e);
        }
    }

    static void writeMatrixToState(CraftingGridState state, InventoryCrafting matrix) {
        if (state == null || matrix == null) {
            return;
        }
        state.replaceGrid(snapshotOf(matrix));
    }

    private static ItemStack addToPlayer(IInventory playerMain, ItemStack stack) {
        if (playerMain == null || stack == null) {
            return stack;
        }
        ItemStack remainder = StorageLogic.insert(Collections.singletonList(playerMain), stack.copy(), false);
        return normalize(remainder);
    }

    private static ItemStack addToNetwork(ItemStore network, ItemStack stack) {
        if (network == null || stack == null) {
            return stack;
        }
        return normalize(network.insert(stack.copy(), false));
    }

    /**
     * Puts a leftover into the player inventory, then the network, then any empty grid slot.
     * Returns true when an item was put into the grid.
     */
    static boolean preserveMatrix(InventoryCrafting matrix, IInventory playerMain, ItemStore network,
        ItemStack leftover, List<ItemStack> homeless) {
        ItemStack rest = normalize(leftover);
        if (rest == null) {
            return false;
        }
        rest = addToPlayer(playerMain, rest);
        if (rest == null) {
            return false;
        }
        rest = addToNetwork(network, rest);
        if (rest == null) {
            return false;
        }
        boolean placedInGrid = false;
        for (int slot = 0; slot < CraftingGridState.SLOTS && rest != null; slot++) {
            if (matrix.getStackInSlot(slot) != null) {
                continue;
            }
            int limit = maxStack(rest);
            int amount = Math.min(limit, rest.stackSize);
            if (amount <= 0) {
                break;
            }
            ItemStack placed = rest.copy();
            placed.stackSize = amount;
            matrix.setInventorySlotContents(slot, placed);
            placedInGrid = true;
            if (amount >= rest.stackSize) {
                rest = null;
            } else {
                rest.stackSize -= amount;
            }
        }
        if (rest != null && homeless != null) {
            homeless.add(rest.copy());
        }
        return placedInGrid;
    }

    /**
     * Container items of a grid, asked before the crafting event so that a failing ingredient stops
     * the craft before anything is announced, consumed or given out.
     */
    static final class Consume {

        private final ItemKey[] keys = new ItemKey[CraftingGridState.SLOTS];
        private final ItemStack[] containers = new ItemStack[CraftingGridState.SLOTS];
        private final boolean[] leaves = new boolean[CraftingGridState.SLOTS];
    }

    /**
     * Asks every non-empty slot for its container item. Returns null (after logging) when an
     * ingredient of another mod fails; nothing has been changed or announced in that case.
     */
    static Consume prepareConsume(InventoryCrafting matrix) {
        Consume prepared = new Consume();
        try {
            for (int slot = 0; slot < CraftingGridState.SLOTS; slot++) {
                ItemStack input = normalize(matrix.getStackInSlot(slot));
                if (input == null) {
                    continue;
                }
                prepared.keys[slot] = ItemKey.of(input);
                if (!input.getItem()
                    .hasContainerItem(input)) {
                    continue;
                }
                prepared.containers[slot] = normalize(
                    input.getItem()
                        .getContainerItem(input.copy()));
                prepared.leaves[slot] = input.getItem()
                    .doesContainerItemLeaveCraftingGrid(input);
            }
        } catch (RuntimeException e) {
            logContainerFailure(e);
            return null;
        }
        return prepared;
    }

    private static void logContainerFailure(RuntimeException e) {
        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.TERMINAL,
            "An ingredient failed to tell what remains of it; nothing was crafted",
            e);
    }

    private static boolean sameKey(ItemKey first, ItemKey second) {
        return first == null ? second == null : first.equals(second);
    }

    /**
     * Consumes one ingredient from every non-empty matrix slot and keeps container items (buckets,
     * tools) following {@code SlotCrafting.onPickupFromSlot}: an empty slot receives its container
     * item; other leftovers go to the player inventory, the network or an empty grid slot. The
     * container items were asked by {@link #prepareConsume} before the crafting event; a slot the
     * listener changed afterwards is asked again first, so a failure still consumes nothing.
     */
    static boolean executeConsume(InventoryCrafting matrix, Consume prepared, IInventory playerMain, ItemStore network,
        List<ItemStack> homeless, CraftListener listener) {
        ItemStack[] containers = new ItemStack[CraftingGridState.SLOTS];
        boolean[] leaves = new boolean[CraftingGridState.SLOTS];
        for (int slot = 0; slot < CraftingGridState.SLOTS; slot++) {
            ItemStack input = normalize(matrix.getStackInSlot(slot));
            if (input == null) {
                continue;
            }
            ItemKey key = ItemKey.of(input);
            if (prepared != null && sameKey(prepared.keys[slot], key)) {
                containers[slot] = prepared.containers[slot];
                leaves[slot] = prepared.leaves[slot];
                continue;
            }
            if (!input.getItem()
                .hasContainerItem(input)) {
                continue;
            }
            try {
                containers[slot] = normalize(
                    input.getItem()
                        .getContainerItem(input.copy()));
                leaves[slot] = input.getItem()
                    .doesContainerItemLeaveCraftingGrid(input);
            } catch (RuntimeException e) {
                logContainerFailure(e);
                return false;
            }
        }
        for (int slot = 0; slot < CraftingGridState.SLOTS; slot++) {
            ItemStack input = normalize(matrix.getStackInSlot(slot));
            if (input == null) {
                continue;
            }
            if (input.stackSize <= 1) {
                matrix.setInventorySlotContents(slot, null);
            } else {
                ItemStack rest = input.copy();
                rest.stackSize = input.stackSize - 1;
                matrix.setInventorySlotContents(slot, rest);
            }
            ItemStack container = containers[slot];
            containers[slot] = null;
            if (container == null) {
                continue;
            }
            if (container.isItemStackDamageable() && container.getItemDamage() > container.getMaxDamage()) {
                // Standard crafting destroys a tool whose last use broke it.
                if (listener != null) {
                    try {
                        listener.itemDestroyed(container.copy());
                    } catch (RuntimeException e) {
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.TERMINAL,
                            "A listener failed while a crafting tool broke",
                            e);
                    }
                }
                continue;
            }
            if (leaves[slot]) {
                // Buckets and alike go to the player first; tools stay in the grid.
                container = addToPlayer(playerMain, container);
                if (container == null) {
                    continue;
                }
            }
            if (matrix.getStackInSlot(slot) == null) {
                matrix.setInventorySlotContents(slot, container.copy());
            } else {
                preserveMatrix(matrix, playerMain, network, container, homeless);
            }
        }
        return true;
    }

    /** Fills empty slots from their patterns; equal kinds are taken from the network together. */
    static void refillMatrix(InventoryCrafting matrix, CraftingGridState state, ItemStore network) {
        if (matrix == null || state == null || network == null) {
            return;
        }
        ItemKey[] wanted = new ItemKey[CraftingGridState.SLOTS];
        for (int slot = 0; slot < CraftingGridState.SLOTS; slot++) {
            wanted[slot] = matrix.getStackInSlot(slot) != null ? null : state.patternKey(slot);
        }
        for (int slot = 0; slot < CraftingGridState.SLOTS; slot++) {
            ItemKey key = wanted[slot];
            if (key == null) {
                continue;
            }
            int amount = 0;
            for (int other = slot; other < CraftingGridState.SLOTS; other++) {
                if (key.equals(wanted[other])) {
                    amount++;
                }
            }
            ItemStack taken = normalize(network.extract(key, amount, false));
            int left = taken == null ? 0 : taken.stackSize;
            for (int other = slot; other < CraftingGridState.SLOTS; other++) {
                if (!key.equals(wanted[other])) {
                    continue;
                }
                wanted[other] = null;
                if (left > 0) {
                    left--;
                    ItemStack one = taken.copy();
                    one.stackSize = 1;
                    matrix.setInventorySlotContents(other, one);
                }
            }
        }
    }

    /**
     * Puts a returned leftover into the grid while it has room: matching pattern slots first,
     * then any empty slot. Returns the part that did not fit.
     */
    static ItemStack putIntoGrid(InventoryCrafting matrix, CraftingGridState state, ItemStack stack) {
        ItemStack rest = normalize(stack);
        if (rest == null || matrix == null) {
            return rest;
        }
        ItemKey key = ItemKey.of(rest);
        for (int pass = 0; pass < 2 && rest != null; pass++) {
            for (int slot = 0; slot < CraftingGridState.SLOTS && rest != null; slot++) {
                if (matrix.getStackInSlot(slot) != null) {
                    continue;
                }
                if (pass == 0 && (key == null || state == null || !key.equals(state.patternKey(slot)))) {
                    continue;
                }
                int limit = maxStack(rest);
                int amount = Math.min(limit, rest.stackSize);
                if (amount <= 0) {
                    return rest;
                }
                ItemStack placed = rest.copy();
                placed.stackSize = amount;
                matrix.setInventorySlotContents(slot, placed);
                if (amount >= rest.stackSize) {
                    rest = null;
                } else {
                    rest.stackSize -= amount;
                }
            }
        }
        return rest;
    }

    private static boolean hasEmptyPattern(InventoryCrafting matrix, CraftingGridState state) {
        if (state == null) {
            return false;
        }
        for (int slot = 0; slot < CraftingGridState.SLOTS; slot++) {
            if (matrix.getStackInSlot(slot) == null && state.patternKey(slot) != null) {
                return true;
            }
        }
        return false;
    }

    /** Pulls one pattern item for every empty grid slot that remembers one. */
    public static void refillFromNetwork(CraftingGridState state, ItemStore network) {
        if (state == null || network == null) {
            return;
        }
        for (int slot = 0; slot < CraftingGridState.SLOTS; slot++) {
            if (state.stack(slot) != null) {
                continue;
            }
            ItemKey patternKey = state.patternKey(slot);
            if (patternKey == null) {
                continue;
            }
            ItemStack taken = network.extract(patternKey, 1, false);
            if (taken == null || taken.stackSize <= 0 || taken.getItem() == null) {
                continue;
            }
            ItemStack one = taken.copy();
            one.stackSize = 1;
            state.setStack(slot, one);
        }
    }

    /** True when a drag with the held stack may also cover this slot. */
    public static boolean takesSpread(ItemStack held, ItemStack inSlot) {
        if (held == null || held.getItem() == null) {
            return false;
        }
        return inSlot == null || sameItem(held, inSlot) && inSlot.stackSize < maxStack(held);
    }

    /**
     * The held stack dragged over several slots, as in the game's own crafting table: the left button divides it
     * evenly, the right one puts a single item into each. Returns what stays on the cursor.
     */
    public static ItemStack spread(CraftingGridState state, ItemStack cursor, int slots, int button) {
        ItemStack held = normalize(cursor);
        if (state == null || held == null || button < BUTTON_LEFT || button > BUTTON_RIGHT) {
            return held;
        }
        List<Integer> targets = new ArrayList<Integer>();
        for (int slot = 0; slot < CraftingGridState.SLOTS; slot++) {
            if ((slots & 1 << slot) != 0 && targets.size() < held.stackSize && takesSpread(held, state.stack(slot))) {
                targets.add(Integer.valueOf(slot));
            }
        }
        if (targets.isEmpty()) {
            return held;
        }
        int each = button == BUTTON_RIGHT ? 1 : held.stackSize / targets.size();
        int limit = maxStack(held);
        int left = held.stackSize;
        for (Integer target : targets) {
            ItemStack inSlot = state.stack(target.intValue());
            int before = inSlot == null ? 0 : inSlot.stackSize;
            int amount = Math.min(each, limit - before);
            if (amount <= 0) {
                continue;
            }
            ItemStack placed = inSlot == null ? held.copy() : inSlot.copy();
            placed.stackSize = before + amount;
            state.setStackAndPattern(target.intValue(), placed);
            left -= amount;
        }
        if (left <= 0) {
            return null;
        }
        ItemStack rest = held.copy();
        rest.stackSize = left;
        return rest;
    }

    /** What {@link #spread} would do to these nine slots, for drawing; nothing given in is changed. */
    public static ItemStack previewSpread(ItemStack[] slots, ItemStack cursor, int chosen, int button) {
        CraftingGridState state = new CraftingGridState();
        for (int slot = 0; slot < CraftingGridState.SLOTS && slot < slots.length; slot++) {
            if (slots[slot] != null) {
                state.setStackAndPattern(slot, slots[slot].copy());
            }
        }
        ItemStack rest = spread(state, cursor == null ? null : cursor.copy(), chosen, button);
        for (int slot = 0; slot < CraftingGridState.SLOTS && slot < slots.length; slot++) {
            slots[slot] = state.stack(slot);
        }
        return rest;
    }

    /** One click on a crafting grid slot. Returns the cursor stack after the click. */
    public static ItemStack clickGridSlot(CraftingGridState state, ItemStack cursor, int slot, int button,
        boolean shift, IInventory playerMain, ItemStore network) {
        if (state == null || slot < 0
            || slot >= CraftingGridState.SLOTS
            || button < BUTTON_LEFT
            || button > BUTTON_RIGHT) {
            return normalize(cursor);
        }
        ItemStack held = normalize(cursor);
        ItemStack inSlot = state.stack(slot);
        if (shift && held == null) {
            if (inSlot == null) {
                return null;
            }
            ItemStack remainder = playerMain == null ? inSlot.copy() : addToPlayer(playerMain, inSlot);
            state.setStackAndPattern(slot, remainder);
            return null;
        }
        if (inSlot == null) {
            if (held == null) {
                return null;
            }
            int limit = maxStack(held);
            if (limit <= 0) {
                return held;
            }
            int amount = button == BUTTON_RIGHT ? 1 : Math.min(limit, held.stackSize);
            if (amount <= 0) {
                return held;
            }
            ItemStack placed = held.copy();
            placed.stackSize = amount;
            state.setStackAndPattern(slot, placed);
            if (amount >= held.stackSize) {
                return null;
            }
            ItemStack rest = held.copy();
            rest.stackSize = held.stackSize - amount;
            return rest;
        }
        if (held == null) {
            if (button == BUTTON_LEFT) {
                state.setStackAndPattern(slot, null);
                return inSlot.copy();
            }
            int take = (inSlot.stackSize + 1) / 2;
            ItemStack taken = inSlot.copy();
            taken.stackSize = take;
            int left = inSlot.stackSize - take;
            if (left <= 0) {
                state.setStackAndPattern(slot, null);
            } else {
                ItemStack rest = inSlot.copy();
                rest.stackSize = left;
                state.setStackAndPattern(slot, rest);
            }
            return taken;
        }
        if (sameItem(held, inSlot)) {
            int limit = Math.min(maxStack(held), maxStack(inSlot));
            int space = limit - inSlot.stackSize;
            if (space <= 0) {
                return held;
            }
            int amount = button == BUTTON_RIGHT ? 1 : Math.min(space, held.stackSize);
            if (amount <= 0) {
                return held;
            }
            ItemStack merged = inSlot.copy();
            merged.stackSize += amount;
            state.setStackAndPattern(slot, merged);
            if (amount >= held.stackSize) {
                return null;
            }
            ItemStack rest = held.copy();
            rest.stackSize = held.stackSize - amount;
            return rest;
        }
        if (button == BUTTON_LEFT) {
            state.setStackAndPattern(slot, held.copy());
            return inSlot.copy();
        }
        return held;
    }

    /**
     * Clicks the recipe result. A normal click crafts once into the cursor (if it can hold the
     * result); a shift click crafts repeatedly while the full result fits in the player inventory.
     * The grid is refilled from the network as if after every craft. Returns the cursor stack.
     */
    public static ItemStack clickResult(CraftingGridState state, RecipeFinder finder, ItemStack cursor, boolean shift,
        IInventory playerMain, ItemStore network, List<ItemStack> homeless) {
        return clickResult(state, finder, cursor, shift, playerMain, network, homeless, null);
    }

    /** Same as the plain call, with the crafting event/statistics listener of the player window. */
    public static ItemStack clickResult(CraftingGridState state, RecipeFinder finder, ItemStack cursor, boolean shift,
        IInventory playerMain, ItemStore network, List<ItemStack> homeless, CraftListener listener) {
        if (state == null || finder == null) {
            return normalize(cursor);
        }
        if (!shift) {
            ItemStack[] grid = state.snapshotGrid();
            RecipeMatch match = finder.match(grid);
            ItemStack result = normalize(match != null ? match.result(grid) : finder.result(grid));
            if (result == null) {
                return normalize(cursor);
            }
            ItemStack held = normalize(cursor);
            if (held != null) {
                if (!sameItem(held, result)) {
                    return held;
                }
                if (held.stackSize + result.stackSize > maxStack(held)) {
                    return held;
                }
            }
            InventoryCrafting matrix = matrixOf(grid);
            Consume prepared = prepareConsume(matrix);
            if (prepared == null) {
                return held;
            }
            ItemStack given = result.copy();
            announce(listener, given, matrix);
            if (!executeConsume(matrix, prepared, playerMain, network, homeless, listener)) {
                return held;
            }
            refillMatrix(matrix, state, network);
            if (network instanceof NetworkView && hasEmptyPattern(matrix, state)) {
                NetworkView view = (NetworkView) network;
                if (view.isRefreshing() && view.readMissing()) {
                    refillMatrix(matrix, state, network);
                }
            }
            given = normalize(given);
            if (given != null && held != null) {
                if (sameItem(held, given) && held.stackSize + given.stackSize <= maxStack(held)) {
                    held = held.copy();
                    held.stackSize += given.stackSize;
                } else {
                    // A listener changed the stack so that the cursor cannot take it anymore.
                    preserveMatrix(matrix, playerMain, network, given, homeless);
                }
            } else if (given != null) {
                held = given;
            }
            writeMatrixToState(state, matrix);
            return held;
        }
        ShiftCraftSession session = startShiftCraft(state, finder, playerMain, homeless, listener);
        while (!session.isDone()) {
            session.step(network, Long.MAX_VALUE);
        }
        return normalize(cursor);
    }

    /** Starts a shift-crafting session; the server window gives it a few milliseconds in each tick. */
    public static ShiftCraftSession startShiftCraft(CraftingGridState state, RecipeFinder finder, IInventory playerMain,
        List<ItemStack> homeless, CraftListener listener) {
        return new ShiftCraftSession(state, finder, playerMain, homeless, listener);
    }

    /**
     * Clear button: moves the grid back into the network and forgets every pattern. Anything the
     * network does not take is stored in the player inventory or left in the grid; nothing is lost.
     */
    public static void clearToNetwork(CraftingGridState state, ItemStore network, IInventory playerMain,
        List<ItemStack> homeless) {
        if (state == null) {
            return;
        }
        state.clearPatterns();
        for (int slot = 0; slot < CraftingGridState.SLOTS; slot++) {
            ItemStack stack = state.stack(slot);
            if (stack == null) {
                continue;
            }
            state.setStack(slot, null);
            ItemStack rest = addToNetwork(network, stack);
            rest = addToPlayer(playerMain, rest);
            if (rest != null) {
                if (state.stack(slot) == null) {
                    state.setStack(slot, rest);
                } else {
                    InventoryCrafting matrix = matrixOf(state.snapshotGrid());
                    preserveMatrix(matrix, playerMain, network, rest, homeless);
                    writeMatrixToState(state, matrix);
                }
            }
        }
    }

    /**
     * NEI recipe transfer: puts the nine target ingredients into the pattern/grid, taking one of
     * each from the network. Old grid items go back to the network first. Missing ingredients
     * simply keep their pattern slot empty until the network has them (refill can fill later).
     */
    public static void applyRecipeTransfer(CraftingGridState state, ItemStack[] targets, ItemStore network,
        IInventory playerMain, List<ItemStack> homeless) {
        if (state == null || targets == null) {
            return;
        }
        clearToNetwork(state, network, playerMain, homeless);
        for (int slot = 0; slot < CraftingGridState.SLOTS; slot++) {
            ItemStack target = slot < targets.length ? normalize(targets[slot]) : null;
            if (target == null) {
                continue;
            }
            ItemStack one = target.copy();
            one.stackSize = 1;
            state.setPattern(slot, one);
            ItemKey key = ItemKey.of(one);
            if (key == null) {
                continue;
            }
            ItemStack taken = network == null ? null : network.extract(key, 1, false);
            if (isNothing(taken)) {
                taken = takeFromPlayer(playerMain, key, one);
            }
            if (isNothing(taken) && network != null) {
                ItemKey other = GridFill.substitute(
                    network.list()
                        .keySet(),
                    one);
                taken = other == null ? null : network.extract(other, 1, false);
            }
            if (!isNothing(taken)) {
                ItemStack placed = taken.copy();
                placed.stackSize = 1;
                state.setStack(slot, placed);
            }
        }
    }

    private static boolean isNothing(ItemStack stack) {
        return stack == null || stack.stackSize <= 0 || stack.getItem() == null;
    }

    /** One piece out of the player's inventory: exactly this, otherwise what can stand in for it. */
    private static ItemStack takeFromPlayer(IInventory player, ItemKey key, ItemStack wanted) {
        if (player == null) {
            return null;
        }
        int found = -1;
        for (int slot = 0; slot < player.getSizeInventory(); slot++) {
            ItemStack stack = player.getStackInSlot(slot);
            if (isNothing(stack)) {
                continue;
            }
            if (key.equals(ItemKey.of(stack))) {
                found = slot;
                break;
            }
            if (found < 0 && io.github.miguelsilvaporto.sccport.craft.ToolLogic.fits(wanted, stack)) {
                found = slot;
            }
        }
        return found < 0 ? null : player.decrStackSize(found, 1);
    }

    /** Collects grid stacks into a fresh list (for callers that drop them). */
    public static List<ItemStack> drainForDrop(CraftingGridState state) {
        if (state == null) {
            return new ArrayList<ItemStack>();
        }
        return state.drainAndForgetPatterns();
    }
}
