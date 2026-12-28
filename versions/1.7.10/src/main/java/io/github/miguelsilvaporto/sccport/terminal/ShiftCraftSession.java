/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Shift-result crafting: one safe batch for constant recipes, and a budgeted one-by-one
 * fallback for recipes that can change with their ingredients or the grid content.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

/**
 * One shift click on the crafting result. A repeatable recipe is applied in one planned batch:
 * the recipe is asked once, the grid is simulated in memory, and the network/player receive one
 * aggregated operation per kind. Every other recipe asks that one recipe's {@code matches} when
 * the grid could have changed and crafts one by one under the caller's time budget, so the rest
 * of a large job can continue on later ticks or be cancelled cleanly.
 */
public final class ShiftCraftSession {

    private final CraftingGridState state;
    private final CraftingGridLogic.RecipeFinder finder;
    private final IInventory playerMain;
    private final ItemStore network;
    private final List<ItemStack> homeless;
    private final CraftingGridLogic.CraftListener listener;
    private final InventoryCrafting matrix;

    private CraftingGridLogic.RecipeMatch match;
    private boolean done;
    private boolean started;
    private boolean batchMode;
    private int crafts;

    // Slow-path validation: the recipe is only asked again when the grid content changed.
    private boolean validated;
    private ItemKey[] validatedKeys;
    private int[] validatedCounts;

    ShiftCraftSession(CraftingGridState state, CraftingGridLogic.RecipeFinder finder, IInventory playerMain,
        ItemStore network, List<ItemStack> homeless, CraftingGridLogic.CraftListener listener) {
        this.state = state;
        this.finder = finder;
        this.playerMain = playerMain;
        this.network = network;
        this.homeless = homeless;
        this.listener = listener;
        this.matrix = CraftingGridLogic.matrixOf(state == null ? null : state.snapshotGrid());
        if (state == null || finder == null) {
            this.done = true;
            return;
        }
        ItemStack[] initial = CraftingGridLogic.snapshotOf(matrix);
        try {
            this.match = finder.match(initial);
        } catch (RuntimeException e) {
            this.match = null;
        }
        this.batchMode = match != null && match.repeatable();
        this.validated = true;
        this.validatedKeys = keysOf(matrix);
        this.validatedCounts = countsOf(matrix);
    }

    public boolean isDone() {
        return done;
    }

    public int craftsDone() {
        return crafts;
    }

    /**
     * Runs work until the deadline passed after at least one craft of the slow path. The safe
     * batch is completed in one call regardless of the deadline because it is bounded by one
     * player inventory. Returns true when something was crafted or the grid changed.
     */
    public boolean step(long deadlineNanos) {
        if (done) {
            return false;
        }
        int before = crafts;
        if (!started) {
            started = true;
            if (batchMode) {
                runBatch();
                if (done) {
                    return crafts > before;
                }
            }
        }
        if (!done) {
            runSlow(deadlineNanos);
        }
        return crafts > before;
    }

    /** Stops a budgeted job where it is: every craft already done stays done and the grid is saved. */
    public void cancel() {
        if (done) {
            return;
        }
        done = true;
        CraftingGridLogic.writeMatrixToState(state, matrix);
    }

    // ---------------------------------------------------------------------------------------------
    // Safe batch
    // ---------------------------------------------------------------------------------------------

    private void runBatch() {
        if (playerMain == null) {
            done = true;
            return;
        }
        ItemStack prototype = normalize(match.result(CraftingGridLogic.snapshotOf(matrix)));
        if (prototype == null) {
            done = true;
            return;
        }
        VirtualPlayer virtualPlayer = new VirtualPlayer(playerMain);
        NetworkSim virtualNetwork = new NetworkSim(network);
        List<ItemStack> batchHomeless = new ArrayList<ItemStack>();
        int made = 0;
        boolean needValidation = false;
        try {
            while (crafts + made < CraftingGridLogic.MAX_SHIFT_CRAFTS) {
                if (needValidation) {
                    ItemStack[] snap = CraftingGridLogic.snapshotOf(matrix);
                    boolean stillMatches;
                    try {
                        stillMatches = match.matches(snap);
                    } catch (RuntimeException e) {
                        stillMatches = false;
                    }
                    if (!stillMatches) {
                        CraftingGridLogic.RecipeMatch next;
                        try {
                            next = finder.match(snap);
                        } catch (RuntimeException e) {
                            next = null;
                        }
                        if (next == null) {
                            break;
                        }
                        if (!next.repeatable()) {
                            // The grid became something else; finish the batch and continue the
                            // remaining crafts one by one from the next step.
                            commitBatch(virtualPlayer, virtualNetwork, batchHomeless, made);
                            match = next;
                            batchMode = false;
                            validated = false;
                            validatedKeys = null;
                            validatedCounts = null;
                            return;
                        }
                        match = next;
                        prototype = normalize(match.result(CraftingGridLogic.snapshotOf(matrix)));
                        if (prototype == null) {
                            break;
                        }
                    }
                    validatedKeys = keysOf(matrix);
                    validatedCounts = countsOf(matrix);
                    needValidation = false;
                }
                ItemStack simulated = StorageLogic
                    .insert(Collections.singletonList(virtualPlayer), prototype.copy(), true);
                if (simulated != null && simulated.stackSize > 0) {
                    break;
                }
                if (listener != null) {
                    listener.crafted(prototype.copy(), matrix);
                }
                CraftingGridLogic.consumeOnce(matrix, state, virtualPlayer, virtualNetwork, batchHomeless, listener);
                CraftingGridLogic.refillMatrix(matrix, state, virtualNetwork);
                ItemStack leftover = StorageLogic
                    .insert(Collections.singletonList(virtualPlayer), prototype.copy(), false);
                if (leftover != null && leftover.stackSize > 0) {
                    ItemStack rest = virtualNetwork.insert(leftover, false);
                    if (rest != null) {
                        storeInEmptyGrid(matrix, rest, batchHomeless);
                    }
                }
                made++;
                if (!keysEqual(validatedKeys, keysOf(matrix))) {
                    needValidation = true;
                }
            }
        } catch (RuntimeException e) {
            if (made > 0) {
                commitBatch(virtualPlayer, virtualNetwork, batchHomeless, made);
            }
            done = true;
            throw e;
        }
        if (made > 0) {
            if (!commitBatch(virtualPlayer, virtualNetwork, batchHomeless, made)) {
                done = true;
                return;
            }
        }
        done = true;
    }

    private boolean commitBatch(VirtualPlayer virtualPlayer, NetworkSim virtualNetwork, List<ItemStack> batchHomeless,
        int made) {
        if (made <= 0) {
            return true;
        }
        List<ItemStack> extraHomeless = new ArrayList<ItemStack>();
        if (!virtualNetwork.commit(extraHomeless)) {
            appendHomeless(batchHomeless);
            appendHomeless(extraHomeless);
            return false;
        }
        commitPlayer(virtualPlayer, extraHomeless);
        CraftingGridLogic.writeMatrixToState(state, matrix);
        crafts += made;
        appendHomeless(batchHomeless);
        appendHomeless(extraHomeless);
        return true;
    }

    private void appendHomeless(List<ItemStack> stacks) {
        if (homeless == null || stacks == null) {
            return;
        }
        for (ItemStack stack : stacks) {
            if (stack != null && stack.stackSize > 0 && stack.getItem() != null) {
                homeless.add(stack.copy());
            }
        }
    }

    private void commitPlayer(VirtualPlayer virtualPlayer, List<ItemStack> extraHomeless) {
        if (playerMain == null) {
            return;
        }
        if (virtualPlayer.actualUnchanged()) {
            ItemStack[] initial = virtualPlayer.initial();
            for (int slot = 0; slot < virtualPlayer.size(); slot++) {
                ItemStack now = normalize(virtualPlayer.getStackInSlot(slot));
                if (sameStack(initial[slot], now)) {
                    continue;
                }
                playerMain.setInventorySlotContents(slot, now);
            }
            playerMain.markDirty();
            return;
        }
        // A crafting event changed the real inventory during the batch (for example a mod gives
        // a book on a special craft). Add what the batch produced on top of that state instead of
        // overwriting the event's items.
        for (Map.Entry<ItemKey, Long> entry : virtualPlayer.inserted.entrySet()) {
            long amount = entry.getValue() == null ? 0L
                : entry.getValue()
                    .longValue();
            if (amount <= 0L) {
                continue;
            }
            ItemKey key = entry.getKey();
            ItemStack prototype = key.toStack(1);
            long accepted = StorageLogic.insertBulk(Collections.singletonList(playerMain), prototype, amount, false);
            long left = amount - accepted;
            if (left > 0L) {
                ItemStack rest = key.toStack((int) Math.min(Integer.MAX_VALUE, left));
                ItemStack remainder = network == null ? rest : network.insert(rest, false);
                if (remainder != null && remainder.stackSize > 0) {
                    extraHomeless.add(remainder.copy());
                }
            }
        }
        playerMain.markDirty();
    }

    private static void storeInEmptyGrid(InventoryCrafting matrix, ItemStack stack, List<ItemStack> homeless) {
        ItemStack rest = normalize(stack);
        for (int slot = 0; slot < CraftingGridState.SLOTS && rest != null; slot++) {
            if (matrix.getStackInSlot(slot) != null) {
                continue;
            }
            int limit = rest.getMaxStackSize();
            if (limit <= 0) {
                break;
            }
            int amount = Math.min(limit, rest.stackSize);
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

    // ---------------------------------------------------------------------------------------------
    // One-by-one fallback with validation and a time budget
    // ---------------------------------------------------------------------------------------------

    private void runSlow(long deadlineNanos) {
        if (playerMain == null) {
            done = true;
            return;
        }
        boolean any = false;
        try {
            while (!done) {
                if (any && deadlineNanos != Long.MAX_VALUE && System.nanoTime() >= deadlineNanos) {
                    break;
                }
                if (!craftOneSlow()) {
                    break;
                }
                any = true;
                if (crafts >= CraftingGridLogic.MAX_SHIFT_CRAFTS) {
                    done = true;
                    break;
                }
            }
        } finally {
            if (any || !validated) {
                CraftingGridLogic.writeMatrixToState(state, matrix);
            }
        }
    }

    private boolean craftOneSlow() {
        ItemKey[] keys = keysOf(matrix);
        int[] counts = countsOf(matrix);
        ItemStack[] grid = CraftingGridLogic.liveStacksOf(matrix);
        if (match != null) {
            boolean sameContent = validated && keysEqual(validatedKeys, keys) && countsEqual(validatedCounts, counts);
            if (!sameContent) {
                boolean stillMatches;
                try {
                    stillMatches = match.matches(CraftingGridLogic.snapshotOf(matrix));
                } catch (RuntimeException e) {
                    stillMatches = false;
                }
                if (!stillMatches) {
                    CraftingGridLogic.RecipeMatch next;
                    try {
                        next = finder.match(CraftingGridLogic.snapshotOf(matrix));
                    } catch (RuntimeException e) {
                        next = null;
                    }
                    if (next == null) {
                        done = true;
                        return false;
                    }
                    match = next;
                }
                validatedKeys = keys;
                validatedCounts = counts;
                validated = true;
            }
        }
        ItemStack result;
        if (match != null) {
            result = normalize(match.result(CraftingGridLogic.snapshotOf(matrix)));
        } else {
            result = normalize(finder.result(CraftingGridLogic.snapshotOf(matrix)));
        }
        if (result == null) {
            done = true;
            return false;
        }
        if (playerMain == null) {
            done = true;
            return false;
        }
        ItemStack simulated = StorageLogic.insert(Collections.singletonList(playerMain), result.copy(), true);
        int simulatedLeft = simulated == null ? 0 : simulated.stackSize;
        if (simulatedLeft > 0) {
            done = true;
            return false;
        }
        if (listener != null) {
            listener.crafted(result.copy(), matrix);
        }
        CraftingGridLogic.consumeOnce(matrix, state, playerMain, network, homeless, listener);
        CraftingGridLogic.refillMatrix(matrix, state, network);
        ItemStack leftover = StorageLogic.insert(Collections.singletonList(playerMain), result.copy(), false);
        if (leftover != null && leftover.stackSize > 0) {
            ItemStack rest = network == null ? leftover : normalize(network.insert(leftover.copy(), false));
            if (rest != null) {
                storeInEmptyGrid(matrix, rest, homeless);
            }
        }
        crafts++;
        validated = false;
        return true;
    }

    // ---------------------------------------------------------------------------------------------
    // Virtual player and network used by the batch
    // ---------------------------------------------------------------------------------------------

    private static final class VirtualPlayer implements IInventory {

        private final IInventory actual;
        private final ItemStack[] slots;
        private final ItemStack[] initial;
        private final ItemKey[] initialKeys;
        private final int[] initialCounts;
        private final LinkedHashMap<ItemKey, Long> inserted = new LinkedHashMap<ItemKey, Long>();

        VirtualPlayer(IInventory actual) {
            this.actual = actual;
            int size = Math.max(0, actual.getSizeInventory());
            this.slots = new ItemStack[size];
            this.initial = new ItemStack[size];
            this.initialKeys = new ItemKey[size];
            this.initialCounts = new int[size];
            for (int i = 0; i < size; i++) {
                ItemStack stack = normalize(actual.getStackInSlot(i));
                slots[i] = stack;
                initial[i] = stack;
                initialKeys[i] = stack == null ? null : ItemKey.of(stack);
                initialCounts[i] = stack == null ? 0 : stack.stackSize;
            }
        }

        int size() {
            return slots.length;
        }

        ItemStack[] initial() {
            return initial;
        }

        boolean actualUnchanged() {
            if (actual.getSizeInventory() != slots.length) {
                return false;
            }
            for (int i = 0; i < slots.length; i++) {
                ItemStack current = normalize(actual.getStackInSlot(i));
                ItemKey key = current == null ? null : ItemKey.of(current);
                int count = current == null ? 0 : current.stackSize;
                if (key == null ? initialKeys[i] != null : !key.equals(initialKeys[i])) {
                    return false;
                }
                if (count != initialCounts[i]) {
                    return false;
                }
            }
            return true;
        }

        private void recordInsertion(ItemStack oldStack, ItemStack next) {
            if (next == null) {
                return;
            }
            ItemKey nextKey = ItemKey.of(next);
            if (nextKey == null) {
                return;
            }
            ItemKey oldKey = oldStack == null ? null : ItemKey.of(oldStack);
            long added;
            if (oldKey == null) {
                added = next.stackSize;
            } else if (oldKey.equals(nextKey)) {
                added = next.stackSize - (oldStack == null ? 0 : oldStack.stackSize);
            } else {
                return;
            }
            if (added <= 0L) {
                return;
            }
            Long current = inserted.get(nextKey);
            inserted.put(nextKey, Long.valueOf((current == null ? 0L : current.longValue()) + added));
        }

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public ItemStack getStackInSlot(int index) {
            if (index < 0 || index >= slots.length) {
                return null;
            }
            return slots[index];
        }

        @Override
        public ItemStack decrStackSize(int index, int count) {
            if (index < 0 || index >= slots.length || count <= 0) {
                return null;
            }
            ItemStack stack = slots[index];
            if (stack == null) {
                return null;
            }
            ItemStack result;
            if (stack.stackSize <= count) {
                result = stack;
                slots[index] = null;
            } else {
                result = stack.splitStack(count);
                if (stack.stackSize <= 0) {
                    slots[index] = null;
                }
            }
            return result;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int index) {
            ItemStack stack = getStackInSlot(index);
            if (index >= 0 && index < slots.length) {
                slots[index] = null;
            }
            return stack;
        }

        @Override
        public void setInventorySlotContents(int index, ItemStack stack) {
            if (index < 0 || index >= slots.length) {
                return;
            }
            ItemStack next = normalize(stack);
            recordInsertion(slots[index], next);
            slots[index] = next;
        }

        @Override
        public String getInventoryName() {
            return actual.getInventoryName();
        }

        @Override
        public boolean hasCustomInventoryName() {
            return actual.hasCustomInventoryName();
        }

        @Override
        public int getInventoryStackLimit() {
            return actual.getInventoryStackLimit();
        }

        @Override
        public void markDirty() {}

        @Override
        public boolean isUseableByPlayer(net.minecraft.entity.player.EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int index, ItemStack stack) {
            return index >= 0 && index < slots.length && actual.isItemValidForSlot(index, stack);
        }
    }

    private static final class NetworkSim implements ItemStore {

        private final ItemStore actual;
        private final Map<ItemKey, Long> remaining = new LinkedHashMap<ItemKey, Long>();
        private final LinkedHashMap<ItemKey, Long> delta = new LinkedHashMap<ItemKey, Long>();

        NetworkSim(ItemStore actual) {
            this.actual = actual;
        }

        private long available(ItemKey key) {
            if (key == null) {
                return 0L;
            }
            Long known = remaining.get(key);
            if (known != null) {
                return known.longValue();
            }
            long count = 0L;
            if (actual != null) {
                try {
                    count = actual.count(key);
                } catch (RuntimeException e) {
                    count = 0L;
                }
            }
            remaining.put(key, Long.valueOf(count));
            return count;
        }

        private void addDelta(ItemKey key, long change) {
            if (key == null || change == 0L) {
                return;
            }
            Long old = delta.get(key);
            long next = (old == null ? 0L : old.longValue()) + change;
            if (next == 0L) {
                delta.remove(key);
            } else {
                delta.put(key, Long.valueOf(next));
            }
        }

        @Override
        public Map<ItemKey, Long> list() {
            return Collections.emptyMap();
        }

        @Override
        public long count(ItemKey key) {
            return available(key);
        }

        @Override
        public ItemStack insert(ItemStack input, boolean simulate) {
            if (input == null || input.getItem() == null || input.stackSize <= 0) {
                return null;
            }
            ItemStack remainder;
            if (actual == null) {
                remainder = input.copy();
            } else {
                try {
                    remainder = actual.insert(input.copy(), true);
                } catch (RuntimeException e) {
                    remainder = input.copy();
                }
            }
            int accepted = input.stackSize - (remainder == null ? 0 : remainder.stackSize);
            if (accepted > 0) {
                ItemKey key = ItemKey.of(input);
                if (!simulate) {
                    remaining.put(key, Long.valueOf(available(key) + accepted));
                    addDelta(key, -accepted);
                }
            }
            return remainder == null ? null : remainder.copy();
        }

        @Override
        public ItemStack extract(ItemKey key, int amount, boolean simulate) {
            if (key == null || amount <= 0) {
                return null;
            }
            long have = available(key);
            int taken = (int) Math.min((long) amount, have);
            if (taken <= 0) {
                return null;
            }
            if (!simulate) {
                remaining.put(key, Long.valueOf(have - taken));
                addDelta(key, taken);
            }
            return key.toStack(taken);
        }

        /** Applies the net changes to the real network in one operation per kind. */
        boolean commit(List<ItemStack> extraHomeless) {
            if (actual == null || delta.isEmpty()) {
                return true;
            }
            List<ItemStack> extracted = new ArrayList<ItemStack>();
            for (Map.Entry<ItemKey, Long> entry : delta.entrySet()) {
                long amount = entry.getValue() == null ? 0L
                    : entry.getValue()
                        .longValue();
                if (amount <= 0L) {
                    continue;
                }
                int need = (int) Math.min(Integer.MAX_VALUE, amount);
                ItemStack got;
                try {
                    got = actual.extract(entry.getKey(), need, false);
                } catch (RuntimeException e) {
                    got = null;
                }
                int taken = got == null ? 0 : got.stackSize;
                if (taken < need) {
                    if (got != null && got.stackSize > 0) {
                        extracted.add(got);
                    }
                    rollback(extracted, extraHomeless);
                    return false;
                }
                if (got != null) {
                    extracted.add(got);
                }
            }
            for (Map.Entry<ItemKey, Long> entry : delta.entrySet()) {
                long amount = entry.getValue() == null ? 0L
                    : entry.getValue()
                        .longValue();
                if (amount >= 0L) {
                    continue;
                }
                int give = (int) Math.min(Integer.MAX_VALUE, -amount);
                ItemStack stack = entry.getKey()
                    .toStack(give);
                ItemStack rest;
                try {
                    rest = actual.insert(stack, false);
                } catch (RuntimeException e) {
                    rest = stack;
                }
                if (rest != null && rest.stackSize > 0) {
                    extraHomeless.add(rest.copy());
                }
            }
            return true;
        }

        private void rollback(List<ItemStack> extracted, List<ItemStack> extraHomeless) {
            for (ItemStack stack : extracted) {
                if (stack == null || stack.stackSize <= 0) {
                    continue;
                }
                ItemStack rest;
                try {
                    rest = actual.insert(stack.copy(), false);
                } catch (RuntimeException e) {
                    rest = stack;
                }
                if (rest != null && rest.stackSize > 0) {
                    extraHomeless.add(rest.copy());
                    SccPort.LOG.warn(
                        "Could not put back {} items after a failed batch extract",
                        Integer.valueOf(rest.stackSize));
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Small grid comparisons
    // ---------------------------------------------------------------------------------------------

    private static ItemKey[] keysOf(InventoryCrafting matrix) {
        ItemKey[] keys = new ItemKey[CraftingGridState.SLOTS];
        for (int i = 0; i < keys.length; i++) {
            ItemStack stack = normalize(matrix.getStackInSlot(i));
            keys[i] = stack == null ? null : ItemKey.of(stack);
        }
        return keys;
    }

    private static int[] countsOf(InventoryCrafting matrix) {
        int[] counts = new int[CraftingGridState.SLOTS];
        for (int i = 0; i < counts.length; i++) {
            ItemStack stack = normalize(matrix.getStackInSlot(i));
            counts[i] = stack == null ? 0 : stack.stackSize;
        }
        return counts;
    }

    private static boolean keysEqual(ItemKey[] first, ItemKey[] second) {
        if (first == null || second == null) {
            return first == second;
        }
        for (int i = 0; i < first.length; i++) {
            if (first[i] == null ? second[i] != null : !first[i].equals(second[i])) {
                return false;
            }
        }
        return true;
    }

    private static boolean countsEqual(int[] first, int[] second) {
        if (first == null || second == null) {
            return first == second;
        }
        for (int i = 0; i < first.length; i++) {
            if (first[i] != second[i]) {
                return false;
            }
        }
        return true;
    }

    private static boolean sameStack(ItemStack first, ItemStack second) {
        ItemStack a = normalize(first);
        ItemStack b = normalize(second);
        if (a == null || b == null) {
            return a == b;
        }
        if (a.stackSize != b.stackSize) {
            return false;
        }
        ItemKey ka = ItemKey.of(a);
        ItemKey kb = ItemKey.of(b);
        return ka != null && ka.equals(kb);
    }

    private static ItemStack normalize(ItemStack stack) {
        return CraftingGridState.normalize(stack);
    }
}
