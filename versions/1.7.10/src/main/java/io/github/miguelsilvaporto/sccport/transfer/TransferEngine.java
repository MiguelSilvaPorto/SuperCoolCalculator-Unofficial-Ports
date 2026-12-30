/*
 * Logic and values ported from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt for the original files.
 */
package io.github.miguelsilvaporto.sccport.transfer;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.inventory.InventoryLargeChest;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.BulkStorage;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

/**
 * Pure item movement for the Transfer Calculator. It works on a container inventory and a list of
 * network inventories, without any world, block, packet or screen class.
 *
 * <p>
 * The engine reuses {@link StorageLogic} for inserting and extracting on bounded in-memory views,
 * keeps changes in memory until the whole call succeeded, and writes them back with rollback on
 * failure. A call reads the container once and at most {@link #getSlotReadBudget()} network slots;
 * the container in front (including a double chest that contains it) is removed from the network
 * side so the same chest can never move items into itself.
 */
public final class TransferEngine {

    public static final int DEFAULT_SLOT_READ_BUDGET = 256;
    private static final int MAX_INSERT_WINDOW = 64;

    private final TransferSettings settings;
    private TransferTier tier;
    private int wormholeCap = TransferTier.DEFAULT_WORMHOLE_CAP;
    private int slotReadBudget = DEFAULT_SLOT_READ_BUDGET;

    private int networkScanCursor;
    private int networkInsertCursor;
    private int nextImportSlot;

    public TransferEngine(TransferSettings settings) {
        this(settings, TransferTier.BASIC);
    }

    public TransferEngine(TransferSettings settings, TransferTier tier) {
        this.settings = settings == null ? new TransferSettings() : settings;
        this.tier = tier == null ? TransferTier.BASIC : tier;
    }

    public TransferSettings getSettings() {
        return settings;
    }

    public TransferTier getTier() {
        return tier;
    }

    public void setTier(TransferTier tier) {
        this.tier = tier == null ? TransferTier.BASIC : tier;
    }

    public int getWormholeCap() {
        return wormholeCap;
    }

    public void setWormholeCap(int wormholeCap) {
        this.wormholeCap = wormholeCap;
    }

    public int getSlotReadBudget() {
        return slotReadBudget;
    }

    public void setSlotReadBudget(int slotReadBudget) {
        this.slotReadBudget = Math.max(1, slotReadBudget);
    }

    public void resetCursors() {
        networkScanCursor = 0;
        networkInsertCursor = 0;
        nextImportSlot = 0;
    }

    /**
     * How many items of the prototype shape fit into the container right now through the touched
     * face, without changing it. Used before ordering a missing export so the calculator never
     * orders items for a container that cannot take them.
     */
    public static int roomInContainer(IInventory container, int face, ItemStack prototype, int limit) {
        return roomInContainer(container, face, prototype, limit, true);
    }

    /** The same; {@code otherFaces} is false when the sides are set by hand, as the export then uses only this one. */
    public static int roomInContainer(IInventory container, int face, ItemStack prototype, int limit,
        boolean otherFaces) {
        if (container == null || prototype == null
            || prototype.getItem() == null
            || limit <= 0
            || prototype.stackSize <= 0) {
            return 0;
        }
        int touched = normalizeFace(face);
        int room = roomOnFace(container, touched, prototype, limit);
        if (room > 0 || !otherFaces
            || !(container instanceof ISidedInventory)
            || sideAcceptsInsert(container, touched, prototype)) {
            return room;
        }
        int best = room;
        for (int alternate = 0; alternate < SideModes.FACES; alternate++) {
            if (alternate == touched) {
                continue;
            }
            int other = roomOnFace(container, alternate, prototype, limit);
            if (other > best) {
                best = other;
            }
        }
        return best;
    }

    private static int roomOnFace(IInventory container, int face, ItemStack prototype, int limit) {
        try {
            ContainerAccess access = new ContainerAccess(container, face);
            if (access.size <= 0 || access.limit <= 0) {
                return 0;
            }
            ItemStack[] working = new ItemStack[access.size];
            for (int slot = 0; slot < access.size; slot++) {
                working[slot] = copyStack(container.getStackInSlot(slot));
            }
            int maxStack = prototype.getMaxStackSize();
            if (maxStack <= 0) {
                return 0;
            }
            int bound = Math.min(limit, Math.min(access.limit, maxStack));
            if (bound <= 0) {
                return 0;
            }
            ContainerInsertMemory memory = new ContainerInsertMemory(working, container, access);
            ItemStack request = prototype.copy();
            request.stackSize = bound;
            ItemStack remainder = StorageLogic
                .insert(java.util.Collections.<IInventory>singletonList(memory), request, true);
            return Math.max(0, bound - (remainder == null ? 0 : remainder.stackSize));
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                "Transfer engine operation failed",
                ignored);
            return 0;
        }
    }

    /** Counts one exact item key in every slot of a container, as the original countIn helper. */
    public static long countInContainer(IInventory container, ItemKey key) {
        if (container == null || key == null) {
            return 0L;
        }
        try {
            int size = Math.max(0, container.getSizeInventory());
            long total = 0L;
            for (int slot = 0; slot < size; slot++) {
                ItemStack stack = container.getStackInSlot(slot);
                if (stack != null && stack.stackSize > 0 && key.matches(stack)) {
                    total += stack.stackSize;
                }
            }
            return total;
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                "Transfer engine operation failed",
                ignored);
            return 0L;
        }
    }

    /**
     * Moves at most one tier batch of items. {@code face} is the side of the container that the
     * calculator touches (0..5 in ForgeDirection order; its facing opposite). For a manual item
     * side configuration the face's mode decides the direction; on Automatic the main mode does.
     */
    public MoveResult work(List<IInventory> network, IInventory container, int face, boolean powered) {
        if (container == null) {
            return new MoveResult(0, TransferStatus.NO_CONTAINER);
        }
        if (!settings.redstone()
            .allows(powered)) {
            return new MoveResult(0, TransferStatus.REDSTONE);
        }
        int touchedFace = normalizeFace(face);
        TransferMode effective = settings.sides()
            .effectiveMode(settings.mode(), SideModes.ITEMS, touchedFace);
        if (effective == null) {
            return new MoveResult(0, TransferStatus.IDLE);
        }
        List<IInventory> net = prepareNetwork(network, container);
        if (net == null) {
            return new MoveResult(0, TransferStatus.NO_STORAGE);
        }
        if (net.isEmpty()) {
            return new MoveResult(0, TransferStatus.IDLE);
        }

        ContainerAccess access;
        ItemStack[] containerOriginal;
        ItemStack[] containerWorking;
        try {
            access = new ContainerAccess(container, touchedFace);
            int size = access.size;
            containerOriginal = new ItemStack[size];
            containerWorking = new ItemStack[size];
            for (int slot = 0; slot < size; slot++) {
                ItemStack stack = copyStack(container.getStackInSlot(slot));
                containerOriginal[slot] = stack;
                containerWorking[slot] = copyStack(stack);
            }
        } catch (Throwable thrown) {
            return new MoveResult(0, TransferStatus.ERROR);
        }

        List<int[]> networkSizes = new ArrayList<int[]>();
        int totalNetworkSlots;
        try {
            totalNetworkSlots = collectNetworkSizes(net, networkSizes);
        } catch (Throwable thrown) {
            return new MoveResult(0, TransferStatus.ERROR);
        }
        if (totalNetworkSlots <= 0) {
            return new MoveResult(0, TransferStatus.IDLE);
        }

        Call call = new Call(
            net,
            networkSizes,
            totalNetworkSlots,
            container,
            access,
            containerOriginal,
            containerWorking);
        call.remainingReads = slotReadBudget;
        try {
            int budget = Math.max(1, tier.itemsPerPass(wormholeCap));
            boolean exportUsable = settings.exportList()
                .hasPositive();
            boolean doImport = effective.imports();
            boolean doExport = effective.exports() && exportUsable;

            if (effective == TransferMode.BOTH && doImport && doExport) {
                budget = runBoth(call, budget);
            } else {
                if (doExport) {
                    budget = runExport(call, budget);
                }
                if (doImport && budget > 0) {
                    budget = runImport(call, budget, effective == TransferMode.BOTH);
                }
            }
        } catch (Throwable thrown) {
            return new MoveResult(0, TransferStatus.ERROR);
        }

        if (call.moved <= 0) {
            return new MoveResult(0, call.status == null ? TransferStatus.IDLE : call.status);
        }

        try {
            commit(call);
        } catch (Throwable thrown) {
            rollback(call);
            return new MoveResult(0, TransferStatus.ERROR);
        }
        return new MoveResult(call.moved, TransferStatus.WORKING);
    }

    /**
     * Both mode shares one batch between import and export. In the original the import runs first
     * and may consume the whole batch, so a container that is refilled all the time can starve the
     * export. Here half of the batch is held back for the export; whatever either direction does
     * not use goes to the other one, so when only one direction has work the result is exactly the
     * original's.
     */
    private int runBoth(Call call, int budget) throws Throwable {
        int total = budget;
        int reserve = Math.max(1, total / 2);
        int importFirst = Math.max(0, total - reserve);
        int leftAfterImport = runImport(call, importFirst, true);
        int leftAfterExport = runExport(call, reserve + leftAfterImport);
        if (leftAfterExport > 0) {
            leftAfterExport = runImport(call, leftAfterExport, true);
        }
        return leftAfterExport;
    }

    // ---------------------------------------------------------------------------------------------
    // Import (container -> network)
    // ---------------------------------------------------------------------------------------------

    private int runImport(Call call, int budget, boolean bothMode) throws Throwable {
        if (budget <= 0) {
            return budget;
        }
        FilterList importList = settings.importList();
        FilterList exportList = settings.exportList();
        int size = call.access.size;
        if (size <= 0) {
            return budget;
        }
        int start = Math.floorMod(nextImportSlot, size);
        int scanned = 0;
        for (int i = 0; i < size && budget > 0; i++) {
            int slot = (start + i) % size;
            scanned++;
            nextImportSlot = (slot + 1) % size;
            ItemStack current = copyStack(call.containerWorking[slot]);
            if (current == null) {
                continue;
            }
            if (bothMode && exportList.matchesAny(current)) {
                continue;
            }
            if (!importList.accepts(current, settings.importBlacklist())) {
                continue;
            }
            if (!canExtract(call.container, call.access, slot, current)) {
                continue;
            }
            int filterSlot = importList.firstMatchingSlot(current);
            int leave = filterSlot < 0 ? 0 : importList.getKeep(filterSlot);
            int maxTake = Math.min(current.stackSize, budget);
            if (leave > 0) {
                long count = countKey(call.containerWorking, ItemKey.of(current));
                maxTake = (int) Math.min(maxTake, Math.max(0L, count - leave));
            }
            if (maxTake <= 0) {
                continue;
            }
            ItemKey currentKey = ItemKey.of(current);
            if (canUseKeyedNetwork(call.network, currentKey)) {
                KeyedInsertPlan plan = planKeyedInsert(call, currentKey, maxTake);
                int accepted = plan.accepted;
                if (accepted <= 0) {
                    call.storageFull = true;
                    if (call.moved == 0) {
                        call.status = TransferStatus.STORAGE_FULL;
                    }
                    break;
                }
                SlotAfter afterKeyed = extractFromSlot(current, accepted);
                if (!afterKeyed.ok) {
                    continue;
                }
                call.containerWorking[slot] = afterKeyed.stack;
                call.keyedPlans.add(plan);
                call.moved += accepted;
                budget -= accepted;
                if (call.status == null) {
                    call.status = TransferStatus.WORKING;
                }
                continue;
            }
            if (call.remainingReads <= 0) {
                break;
            }
            int maxScan = Math.min(call.remainingReads, call.totalNetworkSlots);
            if (maxScan <= 0) {
                call.storageFull = true;
                if (call.moved == 0) {
                    call.status = TransferStatus.STORAGE_FULL;
                }
                break;
            }
            NetworkWindow window = snapshotWindow(call, networkInsertCursor, MAX_INSERT_WINDOW, maxScan);
            if (window.scannedSlots > 0) {
                networkInsertCursor = Math.floorMod(networkInsertCursor + window.scannedSlots, call.totalNetworkSlots);
                call.remainingReads = Math.max(0, call.remainingReads - window.scannedSlots);
            }
            if (window.entries.isEmpty()) {
                call.storageFull = true;
                if (call.moved == 0) {
                    call.status = TransferStatus.STORAGE_FULL;
                }
                break;
            }

            ItemStack request = current.copy();
            request.stackSize = maxTake;
            List<IInventory> memories = new ArrayList<IInventory>(window.entries.size());
            for (MemorySlot entry : window.entries) {
                memories.add(entry.memory);
            }
            ItemStack remainder = StorageLogic.insert(memories, request, false);
            int accepted = maxTake - (remainder == null ? 0 : remainder.stackSize);
            if (accepted <= 0) {
                call.storageFull = true;
                if (call.moved == 0) {
                    call.status = TransferStatus.STORAGE_FULL;
                }
                break;
            }
            SlotAfter afterExtraction = extractFromSlot(current, accepted);
            if (!afterExtraction.ok) {
                // The memory window was not committed, so the call can simply ignore this attempt.
                continue;
            }
            call.containerWorking[slot] = afterExtraction.stack;
            recordWindowChanges(call, window);
            call.moved += accepted;
            budget -= accepted;
            if (call.status == null) {
                call.status = TransferStatus.WORKING;
            }
        }
        if (scanned == 0) {
            nextImportSlot = 0;
        }
        return budget;
    }

    // ---------------------------------------------------------------------------------------------
    // Export (network -> container)
    // ---------------------------------------------------------------------------------------------

    private int runExport(Call call, int budget) throws Throwable {
        if (budget <= 0) {
            return budget;
        }
        FilterList exportList = settings.exportList();
        if (!exportList.hasPositive()) {
            return budget;
        }
        if (!hasAnyRoomOnAnyFace(call)) {
            call.targetFull = true;
            if (call.moved == 0) {
                call.status = TransferStatus.TARGET_FULL;
            }
            return budget;
        }
        int maxScan = Math.min(call.remainingReads, call.totalNetworkSlots);
        if (maxScan <= 0) {
            return budget;
        }
        int start = Math.floorMod(networkScanCursor, call.totalNetworkSlots);
        int scanned = 0;
        for (int i = 0; i < maxScan && budget > 0 && call.remainingReads > 0; i++) {
            int absolute = Math.floorMod(start + i, call.totalNetworkSlots);
            InventorySlot location = locate(call, absolute);
            IInventory sourceInventory = call.network.get(location.inventoryIndex);
            if (!canExportFrom(sourceInventory)) {
                scanned++;
                continue;
            }
            SlotRef ref = new SlotRef(sourceInventory, location.slot);
            ItemStack current;
            boolean planned = call.networkPlanned.containsKey(ref);
            if (planned) {
                current = copyStack(call.networkPlanned.get(ref));
            } else {
                current = copyStack(sourceInventory.getStackInSlot(location.slot));
                call.remainingReads--;
            }
            scanned++;
            if (current == null) {
                continue;
            }
            if (!exportList.matchesAny(current)) {
                continue;
            }
            int keep = exportList.maxKeepFor(current);
            int allowed = Math.min(current.stackSize, budget);
            if (keep > 0) {
                long count = countKey(call.containerWorking, ItemKey.of(current));
                allowed = (int) Math.min(allowed, Math.max(0L, keep - count));
            }
            if (allowed <= 0) {
                continue;
            }
            if (current.getMaxStackSize() <= 0) {
                continue;
            }
            ContainerAccess itemAccess = insertAccessFor(call, current);
            ContainerInsertMemory containerInsert = new ContainerInsertMemory(
                call.containerWorking,
                call.container,
                itemAccess);
            ItemStack[] containerBackup = copyStacks(call.containerWorking);
            ItemStack input = current.copy();
            input.stackSize = allowed;
            ItemStack remainder = StorageLogic
                .insert(java.util.Collections.<IInventory>singletonList(containerInsert), input, false);
            int accepted = allowed - (remainder == null ? 0 : remainder.stackSize);
            if (accepted <= 0) {
                call.targetFull = true;
                if (call.moved == 0) {
                    call.status = TransferStatus.TARGET_FULL;
                }
                if (!hasAnyRoomOnAnyFace(call)) {
                    break;
                }
                continue;
            }
            SlotAfter afterExtraction = extractFromSlot(current, accepted);
            if (!afterExtraction.ok) {
                restoreStacks(call.containerWorking, containerBackup);
                call.targetFull = true;
                break;
            }
            if (!call.networkOriginal.containsKey(ref)) {
                call.networkOriginal.put(ref, copyStack(current));
            }
            call.networkPlanned.put(ref, afterExtraction.stack);
            call.moved += accepted;
            budget -= accepted;
            if (call.status == null) {
                call.status = TransferStatus.WORKING;
            }
            if (!hasAnyRoomOnAnyFace(call)) {
                call.targetFull = true;
                break;
            }
        }
        networkScanCursor = Math.floorMod(start + scanned, call.totalNetworkSlots);
        return budget;
    }

    // ---------------------------------------------------------------------------------------------
    // Planning, snapshots and network preparation
    // ---------------------------------------------------------------------------------------------

    private List<IInventory> prepareNetwork(List<IInventory> network, IInventory container) {
        if (network == null) {
            return null;
        }
        boolean sawAny = false;
        List<IInventory> result = new ArrayList<IInventory>();
        for (IInventory inventory : network) {
            if (inventory == null) {
                continue;
            }
            sawAny = true;
            if (sameStorage(inventory, container)) {
                continue;
            }
            boolean duplicate = false;
            for (IInventory existing : result) {
                if (sameStorage(existing, inventory)) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) {
                result.add(inventory);
            }
        }
        if (!sawAny) {
            return null;
        }
        return result;
    }

    private static boolean sameStorage(IInventory first, IInventory second) {
        if (first == second) {
            return true;
        }
        if (first instanceof InventoryLargeChest && ((InventoryLargeChest) first).isPartOfLargeChest(second)) {
            return true;
        }
        if (second instanceof InventoryLargeChest && ((InventoryLargeChest) second).isPartOfLargeChest(first)) {
            return true;
        }
        return false;
    }

    private static int collectNetworkSizes(List<IInventory> network, List<int[]> sizes) {
        int total = 0;
        for (IInventory inventory : network) {
            int size;
            try {
                size = Math.max(0, inventory.getSizeInventory());
            } catch (Throwable thrown) {
                throw new RuntimeException(thrown);
            }
            sizes.add(new int[] { total, size });
            total += size;
        }
        return total;
    }

    private static InventorySlot locate(Call call, int absolute) {
        for (int i = 0; i < call.network.size(); i++) {
            int start = call.networkSizes.get(i)[0];
            int size = call.networkSizes.get(i)[1];
            if (absolute >= start && absolute < start + size) {
                return new InventorySlot(i, absolute - start);
            }
        }
        throw new IllegalStateException("Network slot out of range: " + absolute);
    }

    private NetworkWindow snapshotWindow(Call call, int startAbsolute, int maxEntries, int maxScan) throws Throwable {
        NetworkWindow window = new NetworkWindow();
        int total = call.totalNetworkSlots;
        int count = Math.min(maxScan, total);
        for (int i = 0; i < count && window.entries.size() < maxEntries; i++) {
            int absolute = Math.floorMod(startAbsolute + i, total);
            InventorySlot location = locate(call, absolute);
            IInventory inventory = call.network.get(location.inventoryIndex);
            window.scannedSlots++;
            if (!canImportInto(inventory)) {
                continue;
            }
            SlotRef ref = new SlotRef(inventory, location.slot);
            ItemStack original;
            ItemStack current;
            if (call.networkPlanned.containsKey(ref)) {
                original = null;
                current = copyStack(call.networkPlanned.get(ref));
            } else {
                current = copyStack(inventory.getStackInSlot(location.slot));
                original = copyStack(current);
                if (!call.networkOriginal.containsKey(ref)) {
                    call.networkOriginal.put(ref, original);
                }
            }
            int limit = Math.max(0, inventory.getInventoryStackLimit());
            final int realSlot = location.slot;
            final IInventory backing = inventory;
            SlotRule rule = new SlotRule() {

                @Override
                public boolean canInsert(int localSlot, ItemStack stack) {
                    return backing.isItemValidForSlot(realSlot, stack);
                }
            };
            MemoryInventory memory = new MemoryInventory(new ItemStack[] { current }, limit, rule);
            MemorySlot entry = new MemorySlot(memory, inventory, location.slot, original);
            window.entries.add(entry);
        }
        return window;
    }

    private static boolean canImportInto(IInventory inventory) {
        return !(inventory instanceof TransferNetworkInventory)
            || ((TransferNetworkInventory) inventory).canImportInto();
    }

    private static boolean canExportFrom(IInventory inventory) {
        return !(inventory instanceof TransferNetworkInventory)
            || ((TransferNetworkInventory) inventory).canExportFrom();
    }

    private void recordWindowChanges(Call call, NetworkWindow window) {
        for (MemorySlot entry : window.entries) {
            ItemStack after = copyStack(entry.memory.getStackInSlot(0));
            if (sameStack(after, entry.before)) {
                continue;
            }
            SlotRef ref = new SlotRef(entry.inventory, entry.slot);
            if (!call.networkOriginal.containsKey(ref)) {
                call.networkOriginal.put(ref, copyStack(entry.original));
            }
            call.networkPlanned.put(ref, after);
        }
    }

    private boolean hasAnyRoom(Call call) {
        return hasAnyRoom(call, call.access);
    }

    private boolean hasAnyRoom(Call call, ContainerAccess access) {
        if (access.limit <= 0) {
            return false;
        }
        for (int slot = 0; slot < access.size; slot++) {
            if (!access.accessible[slot]) {
                continue;
            }
            ItemStack stack = call.containerWorking[slot];
            if (stack == null) {
                return true;
            }
            int limit = Math.min(access.limit, stack.getMaxStackSize());
            if (limit > 0 && stack.stackSize < limit) {
                return true;
            }
        }
        return false;
    }

    private boolean hasAnyRoomOnAnyFace(Call call) {
        if (hasAnyRoom(call)) {
            return true;
        }
        if (!canFallbackOnSides(call)) {
            return false;
        }
        for (int face = 0; face < SideModes.FACES; face++) {
            if (face == call.access.face) {
                continue;
            }
            try {
                if (hasAnyRoom(call, new ContainerAccess(call.container, face))) {
                    return true;
                }
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer engine operation failed",
                    ignored);
                // An unreadable side cannot accept exports either.
            }
        }
        return false;
    }

    private boolean canFallbackOnSides(Call call) {
        return call.container instanceof ISidedInventory && !settings.sides()
            .manual(SideModes.ITEMS);
    }

    private ContainerAccess insertAccessFor(Call call, ItemStack stack) {
        if (!(call.container instanceof ISidedInventory)
            || sideAcceptsInsert(call.container, call.access.face, stack)) {
            return call.access;
        }
        if (!canFallbackOnSides(call)) {
            return call.access;
        }
        for (int face = 0; face < SideModes.FACES; face++) {
            if (face != call.access.face && sideAcceptsInsert(call.container, face, stack)) {
                return new ContainerAccess(call.container, face);
            }
        }
        return call.access;
    }

    private static boolean sideAcceptsInsert(IInventory container, int face, ItemStack stack) {
        if (!(container instanceof ISidedInventory) || stack == null || stack.getItem() == null) {
            return false;
        }
        try {
            ContainerAccess access = new ContainerAccess(container, face);
            ISidedInventory sided = (ISidedInventory) container;
            for (int slot = 0; slot < access.size; slot++) {
                if (access.accessible[slot] && sided.canInsertItem(slot, stack.copy(), face)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                "Transfer engine operation failed",
                ignored);
            // A throwing side check means this side cannot take the item.
        }
        return false;
    }

    private static void commit(Call call) {
        // Network first, then container; rollback restores both snapshots if any write throws.
        for (KeyedInsertPlan plan : call.keyedPlans) {
            for (int i = 0; i < plan.parts.size(); i++) {
                KeyedPart part = plan.parts.get(i);
                part.inventory.applyDifference(-1, null, part.key.toStack(part.amount));
                call.keyedApplied.add(part);
            }
        }
        for (Map.Entry<SlotRef, ItemStack> entry : call.networkPlanned.entrySet()) {
            SlotRef ref = entry.getKey();
            if (ref.inventory instanceof KeyedNetworkInventory) {
                // All or nothing, so it is only noted for the rollback once it has happened.
                ((KeyedNetworkInventory) ref.inventory)
                    .applyDifference(ref.slot, copyStack(call.networkOriginal.get(ref)), copyStack(entry.getValue()));
                call.networkChanged.add(ref);
                continue;
            }
            call.networkChanged.add(ref);
            ref.inventory.setInventorySlotContents(ref.slot, copyStack(entry.getValue()));
        }
        for (int slot = 0; slot < call.containerWorking.length; slot++) {
            ItemStack after = call.containerWorking[slot];
            if (sameStack(after, call.containerOriginal[slot])) {
                continue;
            }
            call.containerChanged.add(Integer.valueOf(slot));
            call.container.setInventorySlotContents(slot, copyStack(after));
        }
        markDirty(call);
    }

    private static void rollback(Call call) {
        for (int i = call.keyedApplied.size() - 1; i >= 0; i--) {
            KeyedPart part = call.keyedApplied.get(i);
            try {
                part.inventory.undoDifference(-1, null, part.key.toStack(part.amount));
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer engine operation failed",
                    ignored);
                // Best effort, like the slot-addressed rollback below.
            }
        }
        for (SlotRef ref : call.networkChanged) {
            ItemStack original = call.networkOriginal.get(ref);
            try {
                if (ref.inventory instanceof KeyedNetworkInventory) {
                    ((KeyedNetworkInventory) ref.inventory)
                        .undoDifference(ref.slot, copyStack(original), copyStack(call.networkPlanned.get(ref)));
                    continue;
                }
                ref.inventory.setInventorySlotContents(ref.slot, copyStack(original));
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer engine operation failed",
                    ignored);
                // Best effort: an inventory that throws forever cannot be repaired by this call.
            }
        }
        for (int slot : call.containerChanged) {
            try {
                call.container.setInventorySlotContents(slot, copyStack(call.containerOriginal[slot]));
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer engine operation failed",
                    ignored);
                // Best effort.
            }
        }
    }

    private static void markDirty(Call call) {
        IdentityHashMap<IInventory, Boolean> marked = new IdentityHashMap<IInventory, Boolean>();
        if (!call.containerChanged.isEmpty()) {
            marked.put(call.container, Boolean.TRUE);
        }
        for (SlotRef ref : call.networkChanged) {
            marked.put(ref.inventory, Boolean.TRUE);
        }
        for (KeyedInsertPlan plan : call.keyedPlans) {
            for (KeyedPart part : plan.parts) {
                marked.put((IInventory) part.inventory, Boolean.TRUE);
            }
        }
        for (IInventory inventory : marked.keySet()) {
            try {
                inventory.markDirty();
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer engine operation failed",
                    ignored);
                // Marking dirty must not undo a successful transfer.
            }
        }
    }

    private static SlotAfter extractFromSlot(ItemStack source, int amount) {
        if (source == null || amount <= 0) {
            return SlotAfter.failure();
        }
        int maxStack = source.getMaxStackSize();
        if (maxStack <= 0) {
            return SlotAfter.failure();
        }
        MemoryInventory single = new MemoryInventory(
            new ItemStack[] { source.copy() },
            Math.max(maxStack, source.stackSize),
            null);
        int remaining = amount;
        int extracted = 0;
        while (remaining > 0) {
            int chunk = Math.min(remaining, maxStack);
            ItemStack prototype = source.copy();
            prototype.stackSize = 1;
            ItemStack part = StorageLogic
                .extract(java.util.Collections.<IInventory>singletonList(single), prototype, chunk, false);
            if (part == null || part.stackSize <= 0) {
                return SlotAfter.failure();
            }
            extracted += part.stackSize;
            remaining -= part.stackSize;
        }
        if (extracted != amount) {
            return SlotAfter.failure();
        }
        return new SlotAfter(true, copyStack(single.getStackInSlot(0)));
    }

    private static boolean canExtract(IInventory container, ContainerAccess access, int slot, ItemStack stack) {
        if (!access.accessible[slot]) {
            return false;
        }
        if (container instanceof ISidedInventory) {
            return ((ISidedInventory) container).canExtractItem(slot, stack.copy(), access.face);
        }
        return true;
    }

    private static long countKey(ItemStack[] slots, ItemKey key) {
        if (key == null) {
            return 0L;
        }
        long total = 0L;
        for (ItemStack stack : slots) {
            if (stack != null && key.matches(stack)) {
                total += stack.stackSize;
            }
        }
        return total;
    }

    private static boolean sameStack(ItemStack first, ItemStack second) {
        boolean emptyFirst = isEmpty(first);
        boolean emptySecond = isEmpty(second);
        if (emptyFirst || emptySecond) {
            return emptyFirst == emptySecond;
        }
        if (first.stackSize != second.stackSize) {
            return false;
        }
        ItemKey a = ItemKey.of(first);
        ItemKey b = ItemKey.of(second);
        return a != null && a.equals(b);
    }

    private static ItemStack copyStack(ItemStack stack) {
        if (isEmpty(stack)) {
            return null;
        }
        return stack.copy();
    }

    private static ItemStack[] copyStacks(ItemStack[] stacks) {
        ItemStack[] copy = new ItemStack[stacks.length];
        for (int i = 0; i < stacks.length; i++) {
            copy[i] = copyStack(stacks[i]);
        }
        return copy;
    }

    private static void restoreStacks(ItemStack[] target, ItemStack[] source) {
        for (int i = 0; i < target.length; i++) {
            target[i] = copyStack(source[i]);
        }
    }

    private static boolean isEmpty(ItemStack stack) {
        return stack == null || stack.stackSize <= 0 || stack.getItem() == null;
    }

    private static int normalizeFace(int face) {
        return Math.floorMod(face, SideModes.FACES);
    }

    // ---------------------------------------------------------------------------------------------
    // Helpers and small classes
    // ---------------------------------------------------------------------------------------------

    private interface SlotRule {

        boolean canInsert(int slot, ItemStack stack);
    }

    private static final class SlotAfter {

        final boolean ok;
        final ItemStack stack;

        SlotAfter(boolean ok, ItemStack stack) {
            this.ok = ok;
            this.stack = stack;
        }

        static SlotAfter failure() {
            return new SlotAfter(false, null);
        }
    }

    private static final class ContainerAccess {

        final int size;
        final int limit;
        final boolean[] accessible;
        final int face;

        ContainerAccess(IInventory container, int face) {
            this.face = face;
            this.size = Math.max(0, container.getSizeInventory());
            this.limit = container.getInventoryStackLimit();
            this.accessible = new boolean[size];
            if (container instanceof ISidedInventory) {
                int[] slots = ((ISidedInventory) container).getAccessibleSlotsFromSide(face);
                if (slots != null) {
                    for (int slot : slots) {
                        if (slot >= 0 && slot < size) {
                            accessible[slot] = true;
                        }
                    }
                }
            } else {
                for (int i = 0; i < size; i++) {
                    accessible[i] = true;
                }
            }
        }
    }

    private static final class Call {

        final List<IInventory> network;
        final List<int[]> networkSizes;
        final int totalNetworkSlots;
        final IInventory container;
        final ContainerAccess access;
        final ItemStack[] containerOriginal;
        final ItemStack[] containerWorking;
        final Map<SlotRef, ItemStack> networkOriginal = new LinkedHashMap<SlotRef, ItemStack>();
        final Map<SlotRef, ItemStack> networkPlanned = new LinkedHashMap<SlotRef, ItemStack>();
        final List<SlotRef> networkChanged = new ArrayList<SlotRef>();
        final List<Integer> containerChanged = new ArrayList<Integer>();
        final List<KeyedInsertPlan> keyedPlans = new ArrayList<KeyedInsertPlan>();
        final List<KeyedPart> keyedApplied = new ArrayList<KeyedPart>();
        final IdentityHashMap<BulkStorage, Long> keyedReserved = new IdentityHashMap<BulkStorage, Long>();
        int remainingReads = 0;
        int moved;
        boolean storageFull;
        boolean targetFull;
        TransferStatus status = TransferStatus.IDLE;

        Call(List<IInventory> network, List<int[]> networkSizes, int totalNetworkSlots, IInventory container,
            ContainerAccess access, ItemStack[] containerOriginal, ItemStack[] containerWorking) {
            this.network = network;
            this.networkSizes = networkSizes;
            this.totalNetworkSlots = totalNetworkSlots;
            this.container = container;
            this.access = access;
            this.containerOriginal = containerOriginal;
            this.containerWorking = containerWorking;
        }
    }

    private static final class MemorySlot {

        final MemoryInventory memory;
        final IInventory inventory;
        final int slot;
        final ItemStack original;
        final ItemStack before;

        MemorySlot(MemoryInventory memory, IInventory inventory, int slot, ItemStack original) {
            this.memory = memory;
            this.inventory = inventory;
            this.slot = slot;
            this.original = copyStack(original);
            this.before = copyStack(memory.getStackInSlot(0));
        }
    }

    private static final class NetworkWindow {

        final List<MemorySlot> entries = new ArrayList<MemorySlot>();
        int scannedSlots;
        int realReads;
    }

    private static final class InventorySlot {

        final int inventoryIndex;
        final int slot;

        InventorySlot(int inventoryIndex, int slot) {
            this.inventoryIndex = inventoryIndex;
            this.slot = slot;
        }
    }

    private static boolean canUseKeyedNetwork(List<IInventory> network, ItemKey key) {
        if (key == null || network == null || network.isEmpty()) {
            return false;
        }
        for (int i = 0; i < network.size(); i++) {
            IInventory inventory = network.get(i);
            if (!(inventory instanceof BulkStorage) || !(inventory instanceof KeyedNetworkInventory)) {
                return false;
            }
            try {
                BulkStorage bulk = (BulkStorage) inventory;
                if (!bulk.isKeyed() || bulk.roomKey(key) < 0L) {
                    return false;
                }
            } catch (Throwable thrown) {
                return false;
            }
        }
        return true;
    }

    private static long keyedRoom(Call call, BulkStorage bulk, ItemKey key, long limit) {
        long room;
        try {
            room = bulk.roomKey(key);
        } catch (Throwable thrown) {
            return 0L;
        }
        if (room < 0L) {
            return 0L;
        }
        Long reserved = call.keyedReserved.get(bulk);
        long used = reserved == null ? 0L : reserved.longValue();
        long free = room - used;
        if (free <= 0L) {
            return 0L;
        }
        return Math.min(limit, free);
    }

    private static void reserveKeyed(Call call, BulkStorage bulk, int amount) {
        Long old = call.keyedReserved.get(bulk);
        long used = old == null ? 0L : old.longValue();
        long next = used + amount;
        if (next < used) {
            next = Long.MAX_VALUE;
        }
        call.keyedReserved.put(bulk, Long.valueOf(next));
    }

    private static KeyedInsertPlan planKeyedInsert(Call call, ItemKey key, int amount) {
        List<KeyedPart> parts = new ArrayList<KeyedPart>();
        long remaining = amount;
        for (int pass = 0; pass < 2 && remaining > 0L; pass++) {
            for (int i = 0; i < call.network.size() && remaining > 0L; i++) {
                IInventory inventory = call.network.get(i);
                if (!canImportInto(inventory)) {
                    continue;
                }
                BulkStorage bulk = (BulkStorage) inventory;
                boolean contains;
                try {
                    contains = bulk.containsKey(key);
                } catch (Throwable thrown) {
                    continue;
                }
                if ((pass == 0) != contains) {
                    continue;
                }
                long room = keyedRoom(call, bulk, key, remaining);
                if (room <= 0L) {
                    continue;
                }
                long simulated;
                try {
                    simulated = bulk.insertKey(key, room, true);
                } catch (Throwable thrown) {
                    continue;
                }
                if (simulated <= 0L) {
                    continue;
                }
                if (simulated > room) {
                    simulated = room;
                }
                int taken = (int) Math.min(Integer.MAX_VALUE, simulated);
                if (taken <= 0) {
                    continue;
                }
                parts.add(new KeyedPart((KeyedNetworkInventory) inventory, bulk, key, taken));
                reserveKeyed(call, bulk, taken);
                remaining -= taken;
            }
        }
        return new KeyedInsertPlan(key, parts, amount - (int) remaining);
    }

    private static final class KeyedPart {

        final KeyedNetworkInventory inventory;
        final BulkStorage bulk;
        final ItemKey key;
        final int amount;

        KeyedPart(KeyedNetworkInventory inventory, BulkStorage bulk, ItemKey key, int amount) {
            this.inventory = inventory;
            this.bulk = bulk;
            this.key = key;
            this.amount = amount;
        }
    }

    private static final class KeyedInsertPlan {

        final ItemKey key;
        final List<KeyedPart> parts;
        final int accepted;

        KeyedInsertPlan(ItemKey key, List<KeyedPart> parts, int accepted) {
            this.key = key;
            this.parts = parts;
            this.accepted = accepted;
        }
    }

    private static final class SlotRef {

        final IInventory inventory;
        final int slot;

        SlotRef(IInventory inventory, int slot) {
            this.inventory = inventory;
            this.slot = slot;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof SlotRef)) {
                return false;
            }
            SlotRef other = (SlotRef) obj;
            return inventory == other.inventory && slot == other.slot;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(inventory) * 31 + slot;
        }
    }

    private static class MemoryInventory implements IInventory {

        private final ItemStack[] slots;
        private final int limit;
        private final SlotRule rule;

        MemoryInventory(ItemStack[] slots, int limit, SlotRule rule) {
            this.slots = slots;
            this.limit = limit;
            this.rule = rule;
        }

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slots[slot];
        }

        @Override
        public ItemStack decrStackSize(int slot, int count) {
            ItemStack stack = slots[slot];
            if (isEmpty(stack) || count <= 0) {
                return null;
            }
            int taken = Math.min(count, stack.stackSize);
            ItemStack result = stack.copy();
            result.stackSize = taken;
            if (taken >= stack.stackSize) {
                slots[slot] = null;
            } else {
                ItemStack left = stack.copy();
                left.stackSize = stack.stackSize - taken;
                slots[slot] = left;
            }
            return result;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return slots[slot];
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            slots[slot] = isEmpty(stack) ? null : stack.copy();
        }

        @Override
        public String getInventoryName() {
            return "memory";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return limit;
        }

        @Override
        public void markDirty() {}

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return rule == null || rule.canInsert(slot, stack);
        }
    }

    private static final class ContainerInsertMemory extends MemoryInventory {

        private final ContainerAccess access;
        private final IInventory container;

        ContainerInsertMemory(ItemStack[] slots, IInventory container, ContainerAccess access) {
            super(slots, access.limit, null);
            this.container = container;
            this.access = access;
        }

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            if (slot < 0 || slot >= access.size || !access.accessible[slot]) {
                return false;
            }
            if (container instanceof ISidedInventory) {
                if (!((ISidedInventory) container).canInsertItem(slot, stack.copy(), access.face)) {
                    return false;
                }
            }
            return container.isItemValidForSlot(slot, stack.copy());
        }
    }
}
