/*
 * Logic and values ported from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt for the original files.
 */
package io.github.miguelsilvaporto.sccport.iface;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryLargeChest;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.storage.BulkStorage;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;
import io.github.miguelsilvaporto.sccport.transfer.KeyedNetworkInventory;

/**
 * Pure item logic of the Interface: nine template slots with target amounts, nine buffer slots
 * visible to other mods, refilling from and giving back to a network represented by a
 * {@code List<IInventory>}. No world, block, packet or screen class is used here.
 */
public final class InterfaceEngine {

    public static final int SLOTS = 9;
    public static final int MAX_AMOUNT = 99999;
    /** Network slots one template window (or one give-back window) reads per step. */
    public static final int SLOT_WINDOW = 32;
    /** Same cap as SCC 1.7.3 {@code InterfaceBlockEntity.FILL_ROUNDS}. */
    public static final int MAX_REFILL_ROUNDS = 8;
    /** Network slots one outside insert call may read; keeps a full network bounded too. */
    public static final int INSERT_SCAN_BUDGET = 256;

    private static final ThreadLocal<Set<Object>> ACTIVE_NETWORKS = new ThreadLocal<Set<Object>>() {

        @Override
        protected Set<Object> initialValue() {
            return new HashSet<Object>();
        }
    };

    private static final OreLookup DEFAULT_ORE_LOOKUP = new OreLookup() {

        @Override
        public List<String> namesOf(ItemStack stack) {
            List<String> names = new ArrayList<String>();
            try {
                int[] ids = OreDictionary.getOreIDs(stack);
                for (int id : ids) {
                    String name = OreDictionary.getOreName(id);
                    if (name != null && !name.isEmpty()) {
                        names.add(name);
                    }
                }
            } catch (Throwable ignored) {
                // A broken ore entry must not break template matching.
            }
            return names;
        }
    };

    private final Object networkId;
    private List<IInventory> network = Collections.emptyList();
    private final InterfaceTemplate[] templates = new InterfaceTemplate[SLOTS];
    private final int[] amounts = new int[SLOTS];
    private final ItemStack[] bufferPrototypes = new ItemStack[SLOTS];
    private final int[] bufferCounts = new int[SLOTS];
    private final int[] scanCursors = new int[SLOTS];
    private int giveBackCursor;
    private int insertCursor;
    private final InterfaceItemView itemView = new InterfaceItemView(this);
    private OreLookup oreLookup = DEFAULT_ORE_LOOKUP;

    public InterfaceEngine() {
        this(new Object());
    }

    public InterfaceEngine(Object networkId) {
        this.networkId = networkId == null ? this : networkId;
    }

    public Object getNetworkId() {
        return networkId;
    }

    /** The network list the next view or step call works on. */
    public void setNetwork(List<IInventory> network) {
        this.network = network == null ? Collections.<IInventory>emptyList() : network;
    }

    public List<IInventory> getNetwork() {
        return network;
    }

    public InterfaceItemView itemView() {
        return itemView;
    }

    // ---------------------------------------------------------------------------------------------
    // Templates and amounts
    // ---------------------------------------------------------------------------------------------

    public TemplateKind templateKind(int slot) {
        if (!validSlot(slot) || templates[slot] == null) {
            return TemplateKind.EMPTY;
        }
        return templates[slot].kind();
    }

    public boolean hasTemplate(int slot) {
        return validSlot(slot) && templates[slot] != null;
    }

    public boolean setTemplateItem(int slot, ItemStack stack) {
        if (!validSlot(slot)) {
            return false;
        }
        InterfaceTemplate template = InterfaceTemplate.item(stack);
        if (template == null) {
            return false;
        }
        templates[slot] = template;
        scanCursors[slot] = 0;
        return true;
    }

    public boolean setTemplateExact(int slot, ItemStack stack) {
        if (!validSlot(slot)) {
            return false;
        }
        InterfaceTemplate template = InterfaceTemplate.exact(stack);
        if (template == null) {
            return false;
        }
        templates[slot] = template;
        scanCursors[slot] = 0;
        return true;
    }

    public boolean setTemplateOre(int slot, String orePattern, ItemStack icon) {
        if (!validSlot(slot)) {
            return false;
        }
        InterfaceTemplate template = InterfaceTemplate.ore(orePattern, icon);
        if (template == null) {
            return false;
        }
        templates[slot] = template;
        scanCursors[slot] = 0;
        return true;
    }

    public boolean setTemplateFluid(int slot, String fluidName) {
        if (!validSlot(slot)) {
            return false;
        }
        InterfaceTemplate template = InterfaceTemplate.fluid(fluidName);
        if (template == null) {
            return false;
        }
        templates[slot] = template;
        scanCursors[slot] = 0;
        return true;
    }

    public void clearTemplate(int slot) {
        if (validSlot(slot)) {
            templates[slot] = null;
            scanCursors[slot] = 0;
        }
    }

    /** Copy of the icon stack (count 1), or null for an empty or iconless template. */
    public ItemStack templateIcon(int slot) {
        if (!validSlot(slot) || templates[slot] == null) {
            return null;
        }
        return templates[slot].icon();
    }

    public String templateOrePattern(int slot) {
        if (!validSlot(slot) || templates[slot] == null) {
            return null;
        }
        return templates[slot].orePattern();
    }

    public String templateFluidName(int slot) {
        if (!validSlot(slot) || templates[slot] == null) {
            return null;
        }
        return templates[slot].fluidName();
    }

    /** Applies a template line as the Interface window and legacy NBT use it: i:, x:, t: or f:. */
    public boolean setFilterEntry(int slot, String entry) {
        if (!validSlot(slot)) {
            return false;
        }
        if (entry == null || entry.trim()
            .isEmpty()) {
            clearTemplate(slot);
            return true;
        }
        String body = entry.startsWith("!") ? entry.substring(1) : entry;
        if (body.startsWith("i:")) {
            Item item = itemByName(body.substring(2));
            return item != null && setTemplateItem(slot, new ItemStack(item, 1, 0));
        }
        if (body.startsWith("x:")) {
            String rest = body.substring(2);
            int bar = rest.indexOf('|');
            String name = bar < 0 ? rest : rest.substring(0, bar);
            int damage = 0;
            if (bar >= 0) {
                int next = rest.indexOf('|', bar + 1);
                String damageText = next < 0 ? rest.substring(bar + 1) : rest.substring(bar + 1, next);
                try {
                    damage = Math.max(0, Integer.parseInt(damageText));
                } catch (NumberFormatException ignored) {
                    return false;
                }
            }
            Item item = itemByName(name);
            return item != null && setTemplateExact(slot, new ItemStack(item, 1, damage));
        }
        if (body.startsWith("t:")) {
            String rest = body.substring(2);
            int at = rest.indexOf('@');
            String pattern = at < 0 ? rest : rest.substring(0, at);
            ItemStack icon = null;
            if (at >= 0) {
                Item item = itemByName(rest.substring(at + 1));
                if (item != null) {
                    icon = new ItemStack(item, 1, 0);
                }
            }
            return setTemplateOre(slot, pattern, icon);
        }
        if (body.startsWith("f:")) {
            return setTemplateFluid(slot, body.substring(2));
        }
        return false;
    }

    /** Encoded template line of one slot, or null when the slot is empty. */
    public String filterEntry(int slot) {
        if (!validSlot(slot) || templates[slot] == null) {
            return null;
        }
        return templates[slot].encode();
    }

    public boolean templateMatches(int slot, ItemStack stack) {
        return validSlot(slot) && templates[slot] != null && templates[slot].matches(stack, oreLookup);
    }

    public int amount(int slot) {
        return validSlot(slot) ? amounts[slot] : 0;
    }

    public void setAmount(int slot, int amount) {
        if (validSlot(slot)) {
            amounts[slot] = clampAmount(amount);
        }
    }

    /** Amount the slot should hold: explicit amount, otherwise one stack (64 when no icon). */
    public int targetAmount(int slot) {
        if (!validSlot(slot) || templates[slot] == null) {
            return 0;
        }
        int explicit = amounts[slot];
        return explicit > 0 ? explicit : templates[slot].defaultStackSize();
    }

    public int held(int slot) {
        return validSlot(slot) ? bufferCounts[slot] : 0;
    }

    /** Copy of the buffered prototype (count 1), or null when the buffer slot is empty. */
    public ItemStack heldPrototype(int slot) {
        if (!validSlot(slot) || bufferCounts[slot] <= 0 || bufferPrototypes[slot] == null) {
            return null;
        }
        return bufferPrototypes[slot].copy();
    }

    /** Copy of the real buffered stack, its count may be above 64, or null when empty. */
    public ItemStack heldStack(int slot) {
        if (!validSlot(slot) || bufferCounts[slot] <= 0 || bufferPrototypes[slot] == null) {
            return null;
        }
        ItemStack stack = bufferPrototypes[slot].copy();
        stack.stackSize = bufferCounts[slot];
        return stack;
    }

    void setOreLookup(OreLookup lookup) {
        this.oreLookup = lookup == null ? DEFAULT_ORE_LOOKUP : lookup;
    }

    // ---------------------------------------------------------------------------------------------
    // Pipe view helpers
    // ---------------------------------------------------------------------------------------------

    ItemStack viewStack(int slot) {
        if (!validSlot(slot) || bufferCounts[slot] <= 0 || bufferPrototypes[slot] == null) {
            return null;
        }
        ItemStack stack = bufferPrototypes[slot].copy();
        int max = Math.max(1, stack.getMaxStackSize());
        stack.stackSize = Math.min(bufferCounts[slot], max);
        return stack.stackSize <= 0 ? null : stack;
    }

    ItemStack viewTake(int slot, int count) {
        if (!validSlot(slot) || count <= 0 || bufferCounts[slot] <= 0 || bufferPrototypes[slot] == null) {
            return null;
        }
        int max = Math.max(1, bufferPrototypes[slot].getMaxStackSize());
        int take = Math.min(Math.min(count, bufferCounts[slot]), max);
        if (take <= 0) {
            return null;
        }
        ItemStack result = bufferPrototypes[slot].copy();
        result.stackSize = take;
        bufferCounts[slot] -= take;
        if (bufferCounts[slot] <= 0) {
            bufferCounts[slot] = 0;
            bufferPrototypes[slot] = null;
        }
        return result;
    }

    boolean viewCanInsert(int slot, ItemStack stack) {
        if (!validSlot(slot) || isEmpty(stack)) {
            return false;
        }
        return insertExternal(stack, true) == null;
    }

    boolean viewCanExtract(int slot) {
        return validSlot(slot) && bufferCounts[slot] > 0;
    }

    void viewSet(int slot, ItemStack stack) {
        if (!validSlot(slot) || isEmpty(stack)) {
            return;
        }
        if (insertExternal(stack, true) != null) {
            return;
        }
        insertExternal(stack, false);
    }

    int[] accessibleSlots(int side) {
        if (side < 0 || side > 5) {
            return new int[0];
        }
        return new int[] { 0, 1, 2, 3, 4, 5, 6, 7, 8 };
    }

    // ---------------------------------------------------------------------------------------------
    // Outside insert (pipe -> network at once)
    // ---------------------------------------------------------------------------------------------

    /**
     * Inserts an outside stack straight into the network. Returns the remainder (never null when
     * nothing fit, null when all fit). Simulation and the real call scan the same window and make
     * the same decision.
     */
    public ItemStack insertExternal(ItemStack input, boolean simulate) {
        return insertResolved(resolveNetwork(network, networkId), input, simulate);
    }

    public ItemStack insertExternal(List<IInventory> network, ItemStack input, boolean simulate) {
        if (network != null) {
            this.network = network;
        }
        return insertResolved(resolveNetwork(this.network, networkId), input, simulate);
    }

    private ItemStack insertResolved(List<IInventory> resolved, ItemStack input, boolean simulate) {
        if (isEmpty(input)) {
            return null;
        }
        if (allKeyed(resolved)) {
            try {
                ItemStack remainder = StorageLogic.insert(resolved, input.copy(), simulate);
                return remainder == null ? null : remainder.copy();
            } catch (Throwable thrown) {
                return input.copy();
            }
        }
        Call call = new Call(resolved);
        if (call.totalSlots <= 0) {
            return input.copy();
        }
        int start = floorMod(insertCursor, call.totalSlots);
        int maxScan = Math.min(INSERT_SCAN_BUDGET, call.totalSlots);
        int scanned = 0;
        ItemStack remaining = input.copy();
        try {
            while (remaining != null && remaining.stackSize > 0 && scanned < maxScan) {
                int windowSize = Math.min(SLOT_WINDOW, maxScan - scanned);
                Window window = snapshotWindow(call, start + scanned, windowSize);
                if (window.scanned <= 0) {
                    break;
                }
                if (!window.memories.isEmpty()) {
                    remaining = StorageLogic.insert(window.memories, remaining, false);
                    recordWindowChanges(call, window);
                }
                scanned += window.scanned;
            }
            if (!simulate) {
                commit(call);
                if (scanned > 0) {
                    insertCursor = floorMod(start + scanned, call.totalSlots);
                }
            }
        } catch (Throwable thrown) {
            return input.copy();
        }
        return remaining == null ? null : remaining.copy();
    }

    // ---------------------------------------------------------------------------------------------
    // Step: refill and give back
    // ---------------------------------------------------------------------------------------------

    /**
     * One balance pass over all nine templates. Readings stay bounded: each template scans at most
     * one {@link #SLOT_WINDOW} window and each give-back uses at most one window, so work grows with
     * the nine templates, not with network size times nine.
     */
    public InterfaceStepResult step(List<IInventory> network) {
        if (network != null) {
            this.network = network;
        } else {
            this.network = Collections.emptyList();
        }
        List<IInventory> resolved = resolveNetwork(this.network, networkId);
        boolean keyedNetwork = allKeyed(resolved);
        Call call = new Call(resolved);
        ItemStack[] oldPrototypes = new ItemStack[SLOTS];
        for (int i = 0; i < SLOTS; i++) {
            oldPrototypes[i] = bufferPrototypes[i] == null ? null : bufferPrototypes[i].copy();
        }
        int[] oldCounts = bufferCounts.clone();
        int[] localScan = scanCursors.clone();
        int[] localGiveBack = new int[] { giveBackCursor };
        int refilled = 0;
        int returned = 0;
        try {
            for (int slot = 0; slot < SLOTS; slot++) {
                InterfaceTemplate template = templates[slot];
                int held = bufferCounts[slot];
                if (held > 0 && (template == null || !template.matches(bufferPrototypes[slot], oreLookup))) {
                    returned += giveBack(call, resolved, keyedNetwork, slot, held, localGiveBack);
                    continue;
                }
                if (template == null || template.kind() == TemplateKind.FLUID) {
                    continue;
                }
                int target = targetAmount(slot);
                if (held > target) {
                    returned += giveBack(call, resolved, keyedNetwork, slot, held - target, localGiveBack);
                    if (bufferCounts[slot] > target) {
                        continue;
                    }
                }
                if (bufferCounts[slot] < target) {
                    refilled += refill(call, resolved, keyedNetwork, slot, target - bufferCounts[slot], localScan);
                }
            }
            commit(call);
        } catch (Throwable thrown) {
            restoreBuffer(oldPrototypes, oldCounts);
            return new InterfaceStepResult(0, 0, call.realReads, true);
        }
        System.arraycopy(localScan, 0, scanCursors, 0, SLOTS);
        giveBackCursor = localGiveBack[0];
        return new InterfaceStepResult(refilled, returned, call.realReads, false);
    }

    private int giveBack(Call call, List<IInventory> resolved, boolean keyedNetwork, int slot, int amount,
        int[] cursorHolder) {
        if (amount <= 0 || call.totalSlots <= 0 || bufferCounts[slot] <= 0 || bufferPrototypes[slot] == null) {
            return 0;
        }
        int requested = Math.min(amount, bufferCounts[slot]);
        if (keyedNetwork) {
            try {
                ItemStack chunk = bufferPrototypes[slot].copy();
                chunk.stackSize = requested;
                ItemStack remainder = StorageLogic.insert(resolved, chunk, false);
                int accepted = requested - (remainder == null ? 0 : remainder.stackSize);
                if (accepted > 0) {
                    subtractBuffer(slot, accepted);
                }
                return Math.max(0, accepted);
            } catch (Throwable thrown) {
                return 0;
            }
        }
        int start = floorMod(cursorHolder[0], call.totalSlots);
        Window window = snapshotWindow(call, start, Math.min(SLOT_WINDOW, call.totalSlots));
        if (window.scanned <= 0) {
            return 0;
        }
        int accepted = 0;
        if (!window.memories.isEmpty()) {
            ItemStack chunk = bufferPrototypes[slot].copy();
            chunk.stackSize = requested;
            ItemStack remainder = StorageLogic.insert(window.memories, chunk, false);
            accepted = requested - (remainder == null ? 0 : remainder.stackSize);
            if (accepted > 0) {
                recordWindowChanges(call, window);
                subtractBuffer(slot, accepted);
            }
        }
        cursorHolder[0] = floorMod(start + window.scanned, call.totalSlots);
        return accepted;
    }

    private int refill(Call call, List<IInventory> resolved, boolean keyedNetwork, int slot, int need,
        int[] localScan) {
        if (need <= 0 || call.totalSlots <= 0 || templates[slot] == null) {
            return 0;
        }
        if (keyedNetwork) {
            ItemKey key = bufferCounts[slot] > 0 && bufferPrototypes[slot] != null ? ItemKey.of(bufferPrototypes[slot])
                : null;
            if (key == null) {
                key = templates[slot].exactKey();
            }
            if (key == null) {
                key = chooseKeyKeyed(resolved, templates[slot]);
            }
            if (key == null) {
                return 0;
            }
            long taken;
            try {
                taken = StorageLogic.extractKey(resolved, key, need, false);
            } catch (Throwable thrown) {
                return 0;
            }
            int total = (int) Math.min(need, Math.max(0L, taken));
            if (total > 0) {
                addToBuffer(slot, key, total);
            }
            return total;
        }
        int start = floorMod(localScan[slot], call.totalSlots);
        Window window = snapshotWindow(call, start, Math.min(SLOT_WINDOW, call.totalSlots));
        if (window.scanned > 0) {
            localScan[slot] = floorMod(start + window.scanned, call.totalSlots);
        }
        if (window.memories.isEmpty()) {
            return 0;
        }
        ItemKey key = bufferCounts[slot] > 0 && bufferPrototypes[slot] != null ? ItemKey.of(bufferPrototypes[slot])
            : null;
        if (key == null) {
            key = chooseKey(window, templates[slot]);
            if (key == null) {
                return 0;
            }
        }
        int maxStack = key.toStack(1)
            .getMaxStackSize();
        if (maxStack <= 0) {
            maxStack = 1;
        }
        ItemStack prototype = key.toStack(1);
        int remaining = need;
        int total = 0;
        int rounds = 0;
        while (remaining > 0 && rounds++ < MAX_REFILL_ROUNDS) {
            int chunk = Math.min(remaining, maxStack);
            ItemStack got;
            try {
                got = StorageLogic.extract(window.memories, prototype, chunk, false);
            } catch (Throwable thrown) {
                break;
            }
            if (got == null || got.stackSize <= 0) {
                break;
            }
            total += got.stackSize;
            remaining -= got.stackSize;
            if (got.stackSize < chunk) {
                break;
            }
        }
        if (total > 0) {
            recordWindowChanges(call, window);
            addToBuffer(slot, key, total);
        }
        return total;
    }

    private static boolean allKeyed(List<IInventory> resolved) {
        if (resolved == null || resolved.isEmpty()) {
            return false;
        }
        for (int i = 0; i < resolved.size(); i++) {
            IInventory inventory = resolved.get(i);
            if (!(inventory instanceof BulkStorage)) {
                return false;
            }
            try {
                if (!((BulkStorage) inventory).isKeyed()) {
                    return false;
                }
            } catch (Throwable thrown) {
                return false;
            }
        }
        return true;
    }

    private ItemKey chooseKeyKeyed(List<IInventory> resolved, final InterfaceTemplate template) {
        final LinkedHashMap<ItemKey, Long> counts = new LinkedHashMap<ItemKey, Long>();
        for (int i = 0; i < resolved.size(); i++) {
            IInventory inventory = resolved.get(i);
            if (!(inventory instanceof BulkStorage)) {
                continue;
            }
            try {
                ((BulkStorage) inventory).visitKeys(new BulkStorage.KeyVisitor() {

                    @Override
                    public boolean accept(ItemKey key, long count) {
                        if (key == null || count <= 0L || !template.matchesKey(key, oreLookup)) {
                            return true;
                        }
                        Long current = counts.get(key);
                        counts.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + count));
                        return true;
                    }
                });
            } catch (Throwable ignored) {
                // An unreadable keyed storage adds no keys.
            }
        }
        ItemKey best = null;
        long bestCount = -1L;
        for (Map.Entry<ItemKey, Long> entry : counts.entrySet()) {
            long count = entry.getValue()
                .longValue();
            if (count > bestCount) {
                best = entry.getKey();
                bestCount = count;
            }
        }
        return best;
    }

    private ItemKey chooseKey(Window window, InterfaceTemplate template) {
        LinkedHashMap<ItemKey, Long> counts = new LinkedHashMap<ItemKey, Long>();
        for (SlotEntry entry : window.entries) {
            ItemStack stack = entry.memory.getStackInSlot(0);
            if (isEmpty(stack) || !template.matches(stack, oreLookup)) {
                continue;
            }
            ItemKey key = ItemKey.of(stack);
            if (key == null) {
                continue;
            }
            Long current = counts.get(key);
            counts.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + stack.stackSize));
        }
        ItemKey best = null;
        long bestCount = -1L;
        for (Map.Entry<ItemKey, Long> entry : counts.entrySet()) {
            long count = entry.getValue()
                .longValue();
            if (count > bestCount) {
                best = entry.getKey();
                bestCount = count;
            }
        }
        return best;
    }

    private void addToBuffer(int slot, ItemKey key, int amount) {
        if (amount <= 0) {
            return;
        }
        if (bufferCounts[slot] <= 0 || bufferPrototypes[slot] == null) {
            bufferPrototypes[slot] = key.toStack(1);
            bufferCounts[slot] = 0;
        }
        bufferCounts[slot] = Math.min(MAX_AMOUNT, bufferCounts[slot] + amount);
    }

    private void subtractBuffer(int slot, int amount) {
        if (amount <= 0) {
            return;
        }
        bufferCounts[slot] = Math.max(0, bufferCounts[slot] - amount);
        if (bufferCounts[slot] == 0) {
            bufferPrototypes[slot] = null;
        }
    }

    private void restoreBuffer(ItemStack[] prototypes, int[] counts) {
        for (int i = 0; i < SLOTS; i++) {
            bufferPrototypes[i] = prototypes[i] == null ? null : prototypes[i].copy();
            bufferCounts[i] = counts[i];
        }
    }

    /**
     * Puts an outside stack into a buffer slot directly, keeping the item identity and the
     * 99999 cap. Returns how many items were really added. Used only by the block when a pipe
     * writes through the void {@code setInventorySlotContents} setter and the network is full,
     * so the remainder is kept instead of lost; the next balance pass decides about it.
     */
    public int addToBufferDirect(int slot, ItemStack stack) {
        if (!validSlot(slot) || stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return 0;
        }
        ItemStack one = stack.copy();
        one.stackSize = 1;
        ItemKey key = ItemKey.of(one);
        if (key == null) {
            return 0;
        }
        if (bufferCounts[slot] > 0 && bufferPrototypes[slot] != null) {
            ItemKey held = ItemKey.of(bufferPrototypes[slot]);
            if (held == null || !held.equals(key)) {
                return 0;
            }
        } else {
            bufferPrototypes[slot] = one;
            bufferCounts[slot] = 0;
        }
        int add = Math.min(stack.stackSize, MAX_AMOUNT - bufferCounts[slot]);
        if (add <= 0) {
            return 0;
        }
        bufferCounts[slot] += add;
        return add;
    }

    /** Takes all buffers out in normal-stack chunks; used when the block is broken. */
    public List<ItemStack> emptyBuffer() {
        List<ItemStack> out = new ArrayList<ItemStack>();
        for (int slot = 0; slot < SLOTS; slot++) {
            if (bufferCounts[slot] <= 0 || bufferPrototypes[slot] == null) {
                continue;
            }
            int max = Math.max(1, bufferPrototypes[slot].getMaxStackSize());
            int left = bufferCounts[slot];
            while (left > 0) {
                int take = Math.min(max, left);
                ItemStack stack = bufferPrototypes[slot].copy();
                stack.stackSize = take;
                out.add(stack);
                left -= take;
            }
            bufferCounts[slot] = 0;
            bufferPrototypes[slot] = null;
        }
        return out;
    }

    // ---------------------------------------------------------------------------------------------
    // Network resolution, de-duplication and subnet cycle guard
    // ---------------------------------------------------------------------------------------------

    /**
     * Returns the real storage inventories this network may read and write. Interface buffer views
     * are never network storage; a subnet view is expanded to the remote real inventories, unless
     * it points back to a network already on the active chain (a circle), which is skipped.
     */
    public static List<IInventory> resolveNetwork(List<IInventory> input, Object networkId) {
        Set<Object> active = ACTIVE_NETWORKS.get();
        boolean added = networkId != null && active.add(networkId);
        try {
            return resolveInto(input, active);
        } finally {
            if (added) {
                active.remove(networkId);
            }
        }
    }

    private static List<IInventory> resolveInto(List<IInventory> input, Set<Object> active) {
        List<IInventory> result = new ArrayList<IInventory>();
        if (input == null) {
            return result;
        }
        for (IInventory inventory : input) {
            if (inventory == null || inventory instanceof InterfaceItemView) {
                continue;
            }
            if (inventory instanceof SubnetInventory) {
                SubnetInventory subnet = (SubnetInventory) inventory;
                Object targetId = subnet.remoteNetworkId();
                if (targetId != null && active.contains(targetId)) {
                    continue;
                }
                boolean added = targetId != null && active.add(targetId);
                try {
                    for (IInventory resolved : resolveInto(subnet.remoteNetwork(), active)) {
                        addUnique(result, resolved);
                    }
                } finally {
                    if (added) {
                        active.remove(targetId);
                    }
                }
                continue;
            }
            addUnique(result, inventory);
        }
        return result;
    }

    private static void addUnique(List<IInventory> result, IInventory inventory) {
        if (inventory == null) {
            return;
        }
        for (IInventory existing : result) {
            if (sameStorage(existing, inventory)) {
                return;
            }
        }
        result.add(inventory);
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

    // ---------------------------------------------------------------------------------------------
    // NBT
    // ---------------------------------------------------------------------------------------------

    public NBTTagCompound writeToNBT() {
        NBTTagCompound root = new NBTTagCompound();
        NBTTagList filter = new NBTTagList();
        NBTTagList stacks = new NBTTagList();
        int last = -1;
        for (int i = 0; i < SLOTS; i++) {
            if (templates[i] != null) {
                last = i;
            }
        }
        for (int i = 0; i <= last; i++) {
            InterfaceTemplate template = templates[i];
            String encoded = template == null ? null : template.encode();
            filter.appendTag(new NBTTagString(encoded == null ? "" : encoded));
            if (template != null && encoded != null) {
                ItemStack icon = template.icon();
                if (icon != null) {
                    try {
                        icon.stackSize = 1;
                        NBTTagCompound stackTag = icon.writeToNBT(new NBTTagCompound());
                        stackTag.setInteger("slot", i);
                        stacks.appendTag(stackTag);
                    } catch (Throwable ignored) {
                        // The string form still survives.
                    }
                }
            }
        }
        if (last >= 0) {
            root.setTag("filter", filter);
        }
        if (stacks.tagCount() > 0) {
            root.setTag("filterStacks", stacks);
        }
        boolean anyAmount = false;
        for (int value : amounts) {
            if (value > 0) {
                anyAmount = true;
                break;
            }
        }
        if (anyAmount) {
            root.setTag("amounts", new NBTTagIntArray(amounts.clone()));
        }
        NBTTagList items = new NBTTagList();
        for (int i = 0; i < SLOTS; i++) {
            if (bufferCounts[i] <= 0 || bufferPrototypes[i] == null) {
                continue;
            }
            try {
                ItemStack one = bufferPrototypes[i].copy();
                one.stackSize = 1;
                NBTTagCompound stackTag = one.writeToNBT(new NBTTagCompound());
                stackTag.setInteger("slot", i);
                stackTag.setInteger("count", 1);
                stackTag.setInteger("n", bufferCounts[i]);
                items.appendTag(stackTag);
            } catch (Throwable ignored) {
                // One unreadable stack must not lose the others.
            }
        }
        NBTTagCompound buffer = new NBTTagCompound();
        buffer.setTag("Items", items);
        buffer.setInteger("Size", SLOTS);
        root.setTag("buffer", buffer);
        return root;
    }

    public void readFromNBT(NBTTagCompound root) {
        Arrays.fill(templates, null);
        Arrays.fill(amounts, 0);
        Arrays.fill(bufferPrototypes, null);
        Arrays.fill(bufferCounts, 0);
        Arrays.fill(scanCursors, 0);
        giveBackCursor = 0;
        insertCursor = 0;
        if (root == null) {
            return;
        }
        Map<Integer, ItemStack> storedStacks = readStoredStacks(root);
        readFilter(root, storedStacks);
        readAmounts(root);
        readBuffer(root);
    }

    private Map<Integer, ItemStack> readStoredStacks(NBTTagCompound root) {
        Map<Integer, ItemStack> result = new HashMap<Integer, ItemStack>();
        try {
            if (!root.hasKey("filterStacks", 9)) {
                return result;
            }
            NBTTagList list = root.getTagList("filterStacks", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                try {
                    NBTTagCompound entry = list.getCompoundTagAt(i);
                    if (!entry.hasKey("slot", 99)) {
                        continue;
                    }
                    int slot = entry.getInteger("slot");
                    if (!validSlot(slot)) {
                        continue;
                    }
                    ItemStack stack = ItemStack.loadItemStackFromNBT(entry);
                    if (stack != null && stack.getItem() != null) {
                        stack.stackSize = 1;
                        result.put(Integer.valueOf(slot), stack);
                    }
                } catch (Throwable ignored) {
                    // Skip one broken icon stack.
                }
            }
        } catch (Throwable ignored) {
            // Broken list falls back to the readable filter strings.
        }
        return result;
    }

    private void readFilter(NBTTagCompound root, Map<Integer, ItemStack> storedStacks) {
        try {
            if (!root.hasKey("filter", 9)) {
                return;
            }
            NBTTagList list = root.getTagList("filter", 8);
            int count = Math.min(SLOTS, list.tagCount());
            for (int i = 0; i < count; i++) {
                String entry;
                try {
                    entry = list.getStringTagAt(i);
                } catch (Throwable thrown) {
                    continue;
                }
                if (entry == null || entry.isEmpty() || entry.startsWith("!")) {
                    continue;
                }
                InterfaceTemplate template = parseTemplate(entry, storedStacks.get(Integer.valueOf(i)));
                if (template != null) {
                    templates[i] = template;
                }
            }
        } catch (Throwable ignored) {
            // Broken filter leaves templates empty.
        }
    }

    private static InterfaceTemplate parseTemplate(String entry, ItemStack stored) {
        if (entry == null || entry.length() < 3) {
            return null;
        }
        if (entry.startsWith("i:")) {
            Item item = itemByName(entry.substring(2));
            if (item == null) {
                return null;
            }
            ItemStack icon = stored != null && stored.getItem() == item ? stored.copy() : new ItemStack(item, 1, 0);
            return InterfaceTemplate.item(icon);
        }
        if (entry.startsWith("x:")) {
            String body = entry.substring(2);
            int bar = body.indexOf('|');
            String name = bar < 0 ? body : body.substring(0, bar);
            Item item = itemByName(name);
            if (item == null) {
                return null;
            }
            if (stored != null && stored.getItem() == item) {
                return InterfaceTemplate.exact(stored);
            }
            int damage = 0;
            if (bar >= 0) {
                try {
                    damage = Math.max(0, Integer.parseInt(body.substring(bar + 1)));
                } catch (NumberFormatException ignored) {
                    damage = 0;
                }
            }
            return InterfaceTemplate.exact(new ItemStack(item, 1, damage));
        }
        if (entry.startsWith("f:")) {
            return InterfaceTemplate.fluid(entry.substring(2));
        }
        if (entry.startsWith("t:")) {
            String body = entry.substring(2);
            int at = body.indexOf('@');
            String pattern = at < 0 ? body : body.substring(0, at);
            if (pattern.trim()
                .isEmpty()) {
                return null;
            }
            ItemStack icon = stored == null ? null : stored.copy();
            if (icon == null && at >= 0) {
                Item item = itemByName(body.substring(at + 1));
                if (item != null) {
                    icon = new ItemStack(item, 1, 0);
                }
            }
            return InterfaceTemplate.ore(pattern, icon);
        }
        return null;
    }

    private static Item itemByName(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        try {
            Object object = Item.itemRegistry.getObject(name);
            return object instanceof Item ? (Item) object : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void readAmounts(NBTTagCompound root) {
        try {
            if (!root.hasKey("amounts", 11)) {
                return;
            }
            int[] values = root.getIntArray("amounts");
            int length = Math.min(SLOTS, values.length);
            for (int i = 0; i < length; i++) {
                amounts[i] = clampAmount(values[i]);
            }
        } catch (Throwable ignored) {
            // Wrong type falls back to zero amounts.
        }
    }

    private void readBuffer(NBTTagCompound root) {
        try {
            if (!root.hasKey("buffer", 10)) {
                return;
            }
            NBTTagCompound buffer = root.getCompoundTag("buffer");
            NBTTagList items = buffer.getTagList("Items", 10);
            for (int i = 0; i < items.tagCount(); i++) {
                try {
                    NBTTagCompound entry = items.getCompoundTagAt(i);
                    if (!entry.hasKey("slot", 99)) {
                        continue;
                    }
                    int slot = entry.getInteger("slot");
                    if (!validSlot(slot)) {
                        continue;
                    }
                    ItemStack stack = ItemStack.loadItemStackFromNBT(entry);
                    if (stack == null || stack.getItem() == null) {
                        continue;
                    }
                    int count;
                    if (entry.hasKey("n", 99)) {
                        count = entry.getInteger("n");
                    } else {
                        count = stack.stackSize;
                    }
                    if (count <= 0) {
                        count = stack.stackSize > 0 ? stack.stackSize : 1;
                    }
                    count = Math.max(1, Math.min(MAX_AMOUNT, count));
                    stack.stackSize = 1;
                    bufferPrototypes[slot] = stack;
                    bufferCounts[slot] = count;
                } catch (Throwable ignored) {
                    // Skip one broken buffered stack.
                }
            }
        } catch (Throwable ignored) {
            // Broken buffer clears the buffers.
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Windowed network access with planning and rollback
    // ---------------------------------------------------------------------------------------------

    private static Window snapshotWindow(Call call, int startAbsolute, int size) {
        Window window = new Window();
        if (call.totalSlots <= 0 || size <= 0) {
            return window;
        }
        int count = Math.min(size, call.totalSlots);
        for (int i = 0; i < count; i++) {
            int absolute = floorMod(startAbsolute + i, call.totalSlots);
            InventorySlot location = call.locate(absolute);
            if (location == null) {
                window.scanned++;
                continue;
            }
            SlotRef ref = new SlotRef(location.inventory, location.slot);
            ItemStack current;
            if (call.planned.containsKey(ref)) {
                current = copyStack(call.planned.get(ref));
            } else {
                try {
                    current = copyStack(location.inventory.getStackInSlot(location.slot));
                    call.realReads++;
                } catch (Throwable thrown) {
                    call.realReads++;
                    window.scanned++;
                    continue;
                }
                call.originals.put(ref, copyStack(current));
            }
            int limit;
            try {
                limit = Math.max(0, location.inventory.getInventoryStackLimit());
            } catch (Throwable thrown) {
                limit = 0;
            }
            final IInventory backing = location.inventory;
            final int realSlot = location.slot;
            MemoryInventory memory = new MemoryInventory(new ItemStack[] { copyStack(current) }, limit, new SlotRule() {

                @Override
                public boolean canInsert(int localSlot, ItemStack stack) {
                    try {
                        return backing.isItemValidForSlot(realSlot, stack.copy());
                    } catch (Throwable thrown) {
                        return false;
                    }
                }
            });
            window.memories.add(memory);
            window.entries.add(new SlotEntry(ref, memory, copyStack(current)));
            window.scanned++;
        }
        return window;
    }

    private static void recordWindowChanges(Call call, Window window) {
        for (SlotEntry entry : window.entries) {
            ItemStack after = copyStack(entry.memory.getStackInSlot(0));
            if (sameStack(entry.before, after)) {
                continue;
            }
            if (!call.originals.containsKey(entry.ref)) {
                call.originals.put(entry.ref, copyStack(entry.before));
            }
            call.planned.put(entry.ref, after);
        }
    }

    private static void commit(Call call) throws Throwable {
        List<SlotRef> attempted = new ArrayList<SlotRef>();
        IdentityHashMap<IInventory, Boolean> dirty = new IdentityHashMap<IInventory, Boolean>();
        try {
            for (Map.Entry<SlotRef, ItemStack> entry : call.planned.entrySet()) {
                SlotRef ref = entry.getKey();
                ItemStack original = call.originals.get(ref);
                ItemStack after = entry.getValue();
                if (sameStack(original, after)) {
                    continue;
                }
                if (ref.inventory instanceof KeyedNetworkInventory) {
                    ((KeyedNetworkInventory) ref.inventory)
                        .applyDifference(ref.slot, copyStack(original), copyStack(after));
                    attempted.add(ref);
                } else {
                    attempted.add(ref);
                    ref.inventory.setInventorySlotContents(ref.slot, copyStack(after));
                }
                dirty.put(ref.inventory, Boolean.TRUE);
            }
        } catch (Throwable thrown) {
            for (int i = attempted.size() - 1; i >= 0; i--) {
                SlotRef ref = attempted.get(i);
                try {
                    if (ref.inventory instanceof KeyedNetworkInventory) {
                        ((KeyedNetworkInventory) ref.inventory).undoDifference(
                            ref.slot,
                            copyStack(call.originals.get(ref)),
                            copyStack(call.planned.get(ref)));
                        continue;
                    }
                    ref.inventory.setInventorySlotContents(ref.slot, copyStack(call.originals.get(ref)));
                } catch (Throwable ignored) {
                    // Best effort: an inventory that throws forever cannot be rolled back further.
                }
            }
            throw thrown;
        }
        for (IInventory inventory : dirty.keySet()) {
            try {
                inventory.markDirty();
            } catch (Throwable ignored) {
                // Marking dirty must not undo a successful transfer.
            }
        }
    }

    private static boolean validSlot(int slot) {
        return slot >= 0 && slot < SLOTS;
    }

    private static int clampAmount(int amount) {
        return Math.max(0, Math.min(MAX_AMOUNT, amount));
    }

    private static int floorMod(int value, int modulus) {
        int result = value % modulus;
        return result < 0 ? result + modulus : result;
    }

    private static boolean isEmpty(ItemStack stack) {
        return stack == null || stack.stackSize <= 0 || stack.getItem() == null;
    }

    private static ItemStack copyStack(ItemStack stack) {
        return isEmpty(stack) ? null : stack.copy();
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

    private interface SlotRule {

        boolean canInsert(int slot, ItemStack stack);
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

    private static final class InventorySlot {

        final IInventory inventory;
        final int slot;

        InventorySlot(IInventory inventory, int slot) {
            this.inventory = inventory;
            this.slot = slot;
        }
    }

    private static final class SlotEntry {

        final SlotRef ref;
        final MemoryInventory memory;
        final ItemStack before;

        SlotEntry(SlotRef ref, MemoryInventory memory, ItemStack before) {
            this.ref = ref;
            this.memory = memory;
            this.before = before;
        }
    }

    private static final class Window {

        final List<IInventory> memories = new ArrayList<IInventory>();
        final List<SlotEntry> entries = new ArrayList<SlotEntry>();
        int scanned;
    }

    private static final class Call {

        final List<IInventory> inventories = new ArrayList<IInventory>();
        final List<Integer> starts = new ArrayList<Integer>();
        final List<Integer> sizes = new ArrayList<Integer>();
        final Map<SlotRef, ItemStack> originals = new LinkedHashMap<SlotRef, ItemStack>();
        final Map<SlotRef, ItemStack> planned = new LinkedHashMap<SlotRef, ItemStack>();
        int totalSlots;
        int realReads;

        Call(List<IInventory> resolved) {
            for (IInventory inventory : resolved) {
                int size;
                try {
                    size = inventory.getSizeInventory();
                } catch (Throwable thrown) {
                    continue;
                }
                if (size <= 0) {
                    continue;
                }
                inventories.add(inventory);
                starts.add(Integer.valueOf(totalSlots));
                sizes.add(Integer.valueOf(size));
                totalSlots += size;
            }
        }

        InventorySlot locate(int absolute) {
            int low = 0;
            int high = starts.size() - 1;
            while (low <= high) {
                int mid = (low + high) >>> 1;
                int start = starts.get(mid)
                    .intValue();
                int size = sizes.get(mid)
                    .intValue();
                if (absolute < start) {
                    high = mid - 1;
                } else if (absolute >= start + size) {
                    low = mid + 1;
                } else {
                    return new InventorySlot(inventories.get(mid), absolute - start);
                }
            }
            return null;
        }
    }

    private static final class MemoryInventory implements IInventory {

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
            return slot >= 0 && slot < slots.length ? slots[slot] : null;
        }

        @Override
        public ItemStack decrStackSize(int slot, int count) {
            ItemStack stack = getStackInSlot(slot);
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
            return getStackInSlot(slot);
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            if (slot >= 0 && slot < slots.length) {
                slots[slot] = isEmpty(stack) ? null : stack.copy();
            }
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
}
