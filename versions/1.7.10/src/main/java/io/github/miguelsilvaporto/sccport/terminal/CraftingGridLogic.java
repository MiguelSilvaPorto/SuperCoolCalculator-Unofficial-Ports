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
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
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

    /** Budget for the one-by-one fallback of a shift click in one server tick. */
    public static final long SHIFT_CRAFT_BUDGET_NANOS = 2_000_000L;

    /** Seam for the recipe lookup: production uses {@link VanillaCraftingRecipes}. */
    public interface RecipeFinder {

        /** Result for the 9 grid stacks, or null when there is no recipe. */
        ItemStack result(ItemStack[] grid);

        /**
         * Optional richer lookup that remembers the found recipe so a shift click does not scan
         * the whole recipe list again. A finder that returns null keeps the legacy one-by-one loop.
         */
        default RecipeMatch match(ItemStack[] grid) {
            return null;
        }
    }

    /** One recipe remembered for a grid; {@code matches} asks only that recipe. */
    public interface RecipeMatch {

        boolean matches(ItemStack[] grid);

        ItemStack result(ItemStack[] grid);

        /** True when the result is constant and the recipe is safe to apply in a batch. */
        boolean repeatable();
    }

    /** Receives the crafting events of the grid without depending on a game or event bus. */
    public interface CraftListener {

        /** Called once per craft, before ingredients are consumed, with the live grid matrix. */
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

    /** Nine live slot references of a matrix, without copying NBT. */
    static ItemStack[] liveStacksOf(InventoryCrafting matrix) {
        ItemStack[] stacks = new ItemStack[CraftingGridState.SLOTS];
        for (int i = 0; i < stacks.length; i++) {
            stacks[i] = normalize(matrix.getStackInSlot(i));
        }
        return stacks;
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

    static void writeMatrixToState(CraftingGridState state, InventoryCrafting matrix) {
        if (state == null || matrix == null) {
            return;
        }
        state.replaceGrid(liveStacksOf(matrix));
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

    /** Puts a leftover into the player inventory, then the network, then any empty grid slot. */
    private static void preserveMatrix(InventoryCrafting matrix, IInventory playerMain, ItemStore network,
        ItemStack leftover, List<ItemStack> homeless) {
        ItemStack rest = normalize(leftover);
        if (rest == null) {
            return;
        }
        rest = addToPlayer(playerMain, rest);
        if (rest == null) {
            return;
        }
        rest = addToNetwork(network, rest);
        if (rest == null) {
            return;
        }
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
            if (amount >= rest.stackSize) {
                rest = null;
            } else {
                rest.stackSize -= amount;
            }
        }
        if (rest != null && homeless != null) {
            homeless.add(rest.copy());
        }
    }

    /**
     * Consumes one ingredient from every non-empty matrix slot and keeps container items (buckets,
     * tools) following {@code SlotCrafting.onPickupFromSlot}: an empty slot receives its container
     * item; other leftovers go to the player inventory, the network or an empty grid slot.
     */
    static void consumeOnce(InventoryCrafting matrix, CraftingGridState state, IInventory playerMain, ItemStore network,
        List<ItemStack> homeless, CraftListener listener) {
        for (int slot = 0; slot < CraftingGridState.SLOTS; slot++) {
            ItemStack input = normalize(matrix.getStackInSlot(slot));
            if (input == null) {
                continue;
            }
            Item item = input.getItem();
            if (input.stackSize <= 1) {
                matrix.setInventorySlotContents(slot, null);
            } else {
                ItemStack rest = input.copy();
                rest.stackSize = input.stackSize - 1;
                matrix.setInventorySlotContents(slot, rest);
            }
            if (item == null || !item.hasContainerItem(input)) {
                continue;
            }
            ItemStack container;
            try {
                container = normalize(item.getContainerItem(input.copy()));
            } catch (RuntimeException e) {
                container = null;
            }
            if (container == null || container.getItem() == null || container.stackSize <= 0) {
                continue;
            }
            if (container.isItemStackDamageable() && container.getItemDamage() > container.getMaxDamage()) {
                // Standard crafting destroys a tool whose last use broke it.
                if (listener != null) {
                    listener.itemDestroyed(container.copy());
                }
                continue;
            }
            boolean leaves;
            try {
                leaves = item.doesContainerItemLeaveCraftingGrid(input);
            } catch (RuntimeException e) {
                leaves = true;
            }
            if (!leaves) {
                // Tools and alike stay in the crafting grid when the slot became empty.
                if (matrix.getStackInSlot(slot) == null) {
                    matrix.setInventorySlotContents(slot, container.copy());
                } else {
                    preserveMatrix(matrix, playerMain, network, container, homeless);
                }
            } else {
                // Buckets and alike go to the player first, then back into the emptied slot,
                // or through the network and player before being reported as homeless.
                ItemStack outside = addToPlayer(playerMain, container);
                if (outside == null) {
                    continue;
                }
                if (matrix.getStackInSlot(slot) == null) {
                    matrix.setInventorySlotContents(slot, outside.copy());
                } else {
                    preserveMatrix(matrix, playerMain, network, outside, homeless);
                }
            }
        }
    }

    static void refillMatrix(InventoryCrafting matrix, CraftingGridState state, ItemStore network) {
        if (matrix == null || state == null || network == null) {
            return;
        }
        for (int slot = 0; slot < CraftingGridState.SLOTS; slot++) {
            if (matrix.getStackInSlot(slot) != null) {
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
            matrix.setInventorySlotContents(slot, one);
        }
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
     * The grid is refilled from the network after every craft. Returns the cursor stack.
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
            if (listener != null) {
                listener.crafted(result.copy(), matrix);
            }
            consumeOnce(matrix, state, playerMain, network, homeless, listener);
            refillMatrix(matrix, state, network);
            writeMatrixToState(state, matrix);
            ItemStack next = held == null ? result.copy() : held.copy();
            if (held != null) {
                next.stackSize = held.stackSize + result.stackSize;
            }
            return normalize(next);
        }
        ShiftCraftSession session = startShiftCraft(state, finder, playerMain, network, homeless, listener);
        while (!session.isDone()) {
            session.step(Long.MAX_VALUE);
        }
        return normalize(cursor);
    }

    /** Starts a shift-crafting session; the server window ticks it with a 2 ms budget each tick. */
    public static ShiftCraftSession startShiftCraft(CraftingGridState state, RecipeFinder finder,
        IInventory playerMain, ItemStore network, List<ItemStack> homeless, CraftListener listener) {
        return new ShiftCraftSession(state, finder, playerMain, network, homeless, listener);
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
            if (taken != null && taken.stackSize > 0 && taken.getItem() != null) {
                ItemStack placed = taken.copy();
                placed.stackSize = 1;
                state.setStack(slot, placed);
            }
        }
    }

    /** Collects grid stacks into a fresh list (for callers that drop them). */
    public static List<ItemStack> drainForDrop(CraftingGridState state) {
        if (state == null) {
            return new ArrayList<ItemStack>();
        }
        return state.drainAndForgetPatterns();
    }
}
