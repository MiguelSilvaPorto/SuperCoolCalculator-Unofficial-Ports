package io.github.miguelsilvaporto.sccport.storage;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import com.jaquadro.minecraft.storagedrawers.api.storage.IDrawer;
import com.jaquadro.minecraft.storagedrawers.api.storage.IDrawerGroup;
import com.jaquadro.minecraft.storagedrawers.api.storage.IFractionalDrawer;
import com.jaquadro.minecraft.storagedrawers.api.storage.ISmartGroup;
import com.jaquadro.minecraft.storagedrawers.api.storage.attribute.IVoidable;

/** Bulk view over drawers, a controller or a slave. */
final class DrawerBulkStorage extends BulkInventory implements GuardedStorage {

    private static final ItemStack PROBE = new ItemStack(new Item(), 1);

    private final IDrawerGroup group;
    private final FailureTracker failures;
    private final IDrawer[] drawers;
    private final int[] originalSlots;
    private final int[] localByOriginal;
    private final boolean[] creative;
    private final boolean[] hidden;

    private DrawerBulkStorage(IDrawerGroup group, List<IDrawer> drawerList, List<Integer> slotList,
        List<Boolean> creativeList, List<Boolean> hiddenList, int groupCount) {
        this.group = group;
        this.failures = new FailureTracker(
            group == null ? "drawer"
                : group.getClass()
                    .getName());
        this.drawers = drawerList.toArray(new IDrawer[drawerList.size()]);
        this.originalSlots = new int[slotList.size()];
        this.localByOriginal = new int[groupCount];
        for (int i = 0; i < localByOriginal.length; i++) {
            localByOriginal[i] = -1;
        }
        this.creative = new boolean[creativeList.size()];
        this.hidden = new boolean[hiddenList.size()];
        for (int i = 0; i < slotList.size(); i++) {
            originalSlots[i] = slotList.get(i)
                .intValue();
            localByOriginal[originalSlots[i]] = i;
            creative[i] = creativeList.get(i)
                .booleanValue();
            hidden[i] = hiddenList.get(i)
                .booleanValue();
        }
    }

    static DrawerBulkStorage create(IDrawerGroup group, Set<Object> seenDrawers) {
        return create(group, seenDrawers, null);
    }

    static DrawerBulkStorage create(IDrawerGroup group, Set<Object> seenDrawers,
        StorageAccess.ItemVisibility visibility) {
        if (group == null) {
            return null;
        }
        int count = group.getDrawerCount();
        List<IDrawer> drawers = new ArrayList<IDrawer>();
        List<Integer> slots = new ArrayList<Integer>();
        List<Boolean> creative = new ArrayList<Boolean>();
        List<Boolean> hidden = new ArrayList<Boolean>();
        for (int i = 0; i < count; i++) {
            IDrawer drawer = group.getDrawer(i);
            if (drawer == null) {
                continue;
            }
            if (seenDrawers.contains(drawer)) {
                continue;
            }
            boolean hide = false;
            if (visibility != null) {
                ItemStack prototype = drawer.getStoredItemPrototype();
                hide = prototype != null && prototype.getItem() != null && visibility.hidden(prototype);
            }
            if (!hide) {
                seenDrawers.add(drawer);
            }
            drawers.add(drawer);
            slots.add(Integer.valueOf(i));
            creative.add(Boolean.valueOf(isCreativeDrawer(drawer)));
            hidden.add(Boolean.valueOf(hide));
        }
        if (drawers.isEmpty()) {
            return null;
        }
        return new DrawerBulkStorage(group, drawers, slots, creative, hidden, count);
    }

    boolean hasNonCreativeSlot() {
        for (boolean flag : creative) {
            if (!flag) {
                return true;
            }
        }
        return false;
    }

    private static boolean isCreativeDrawer(IDrawer drawer) {
        if (drawer.isVendingUnlimited()) {
            return true;
        }
        if (drawer.getMaxCapacity() == Integer.MAX_VALUE) {
            return true;
        }
        return drawer.getMaxCapacity(PROBE) == Integer.MAX_VALUE;
    }

    private IDrawer drawer(int slot) {
        if (slot < 0 || slot >= drawers.length) {
            return null;
        }
        return drawers[slot];
    }

    private boolean isEnabled(int slot) {
        if (slot < 0 || slot >= drawers.length || drawers[slot] == null) {
            return false;
        }
        try {
            return group.isDrawerEnabled(originalSlots[slot]);
        } catch (RuntimeException e) {
            failures.fail(e);
            return false;
        } catch (LinkageError e) {
            failures.fail(e);
            return false;
        }
    }

    @Override
    public int getSlotCount() {
        return drawers.length;
    }

    @Override
    public ItemStack getPrototype(int slot) {
        if (slot < 0 || slot >= hidden.length || hidden[slot]) {
            return null;
        }
        return getRawPrototype(slot);
    }

    @Override
    public ItemStack getRawPrototype(int slot) {
        if (!isEnabled(slot) || creative[slot] || failures.hasFailure()) {
            return null;
        }
        try {
            IDrawer drawer = drawers[slot];
            ItemStack prototype = drawer.getStoredItemPrototype();
            if (prototype == null || prototype.getItem() == null) {
                return null;
            }
            ItemStack copy = prototype.copy();
            if (copy.stackSize <= 0) {
                copy.stackSize = 1;
            }
            return copy;
        } catch (RuntimeException e) {
            failures.fail(e);
            return null;
        } catch (LinkageError e) {
            failures.fail(e);
            return null;
        }
    }

    @Override
    public long getCount(int slot) {
        if (slot < 0 || slot >= hidden.length || hidden[slot]) {
            return 0L;
        }
        return getRawCount(slot);
    }

    @Override
    public long getRawCount(int slot) {
        if (!isEnabled(slot) || creative[slot] || failures.hasFailure()) {
            return 0L;
        }
        try {
            IDrawer drawer = drawers[slot];
            if (drawer.getStoredItemPrototype() == null) {
                return 0L;
            }
            if (drawer instanceof IFractionalDrawer) {
                return Math.max(0, ((IFractionalDrawer) drawer).getStoredItemRemainder());
            }
            return Math.max(0, drawer.getStoredItemCount());
        } catch (RuntimeException e) {
            failures.fail(e);
            return 0L;
        } catch (LinkageError e) {
            failures.fail(e);
            return 0L;
        }
    }

    @Override
    public boolean isSlotHidden(int slot) {
        return slot >= 0 && slot < hidden.length && hidden[slot];
    }

    @Override
    public boolean isOccupied(int slot) {
        if (!isEnabled(slot) || creative[slot] || failures.hasFailure()) {
            return false;
        }
        try {
            return drawers[slot].getStoredItemPrototype() != null;
        } catch (RuntimeException e) {
            failures.fail(e);
            return false;
        } catch (LinkageError e) {
            failures.fail(e);
            return false;
        }
    }

    @Override
    public boolean canInsert(int slot, ItemStack stack) {
        if (!isEnabled(slot) || creative[slot] || failures.hasFailure() || stack == null || stack.getItem() == null) {
            return false;
        }
        try {
            return drawers[slot].canItemBeStored(stack);
        } catch (RuntimeException e) {
            failures.fail(e);
            return false;
        } catch (LinkageError e) {
            failures.fail(e);
            return false;
        }
    }

    @Override
    public long getCapacity(int slot, ItemStack stack) {
        if (!isEnabled(slot) || creative[slot] || failures.hasFailure() || stack == null || stack.getItem() == null) {
            return 0L;
        }
        try {
            return Math.max(0, drawers[slot].getMaxCapacity(stack));
        } catch (RuntimeException e) {
            failures.fail(e);
            return 0L;
        } catch (LinkageError e) {
            failures.fail(e);
            return 0L;
        }
    }

    @Override
    public long insert(int slot, ItemStack stack, long amount, boolean simulate) {
        if (amount <= 0L || !canInsert(slot, stack)) {
            return 0L;
        }
        IDrawer drawer = drawer(slot);
        long capacity = getCapacity(slot, stack);
        if (capacity <= 0L) {
            return 0L;
        }
        ItemStack beforePrototype;
        long current;
        try {
            beforePrototype = drawer.getStoredItemPrototype();
            current = beforePrototype != null ? Math.max(0L, drawer.getStoredItemCount()) : 0L;
        } catch (RuntimeException e) {
            failures.fail(e);
            return 0L;
        } catch (LinkageError e) {
            failures.fail(e);
            return 0L;
        }
        boolean hasPrototype = beforePrototype != null;
        long room = capacity - current;
        if (room <= 0L) {
            return 0L;
        }
        long accepted = Math.min(amount, room);
        if (accepted == room && drawer instanceof IFractionalDrawer && !((IFractionalDrawer) drawer).isSmallestUnit()) {
            // A compacting drawer can already have a lower-tier remainder, which would make the
            // mod clamp the pooled count and silently lose items. Leave one slot-unit of headroom.
            accepted--;
        }
        if (accepted <= 0L) {
            return 0L;
        }
        if (simulate) {
            return accepted;
        }
        ItemKey key = ItemKey.of(stack);
        long beforeTotal = hasPrototype && key != null && beforePrototype != null && key.matches(beforePrototype)
            ? current
            : 0L;
        Throwable caught = null;
        try {
            if (!hasPrototype) {
                ItemStack stored = stack.copy();
                stored.stackSize = 1;
                drawer.setStoredItemRedir(stored, (int) Math.min(Integer.MAX_VALUE, accepted));
            } else {
                drawer.setStoredItemCount((int) Math.min(Integer.MAX_VALUE, current + accepted));
            }
        } catch (RuntimeException e) {
            caught = e;
            failures.fail(e);
        } catch (LinkageError e) {
            caught = e;
            failures.fail(e);
        }
        long afterTotal;
        try {
            ItemStack storedPrototype = drawer.getStoredItemPrototype();
            afterTotal = storedPrototype != null && key != null && key.matches(storedPrototype)
                ? Math.max(0L, drawer.getStoredItemCount())
                : 0L;
        } catch (RuntimeException e) {
            if (caught == null) {
                failures.fail(e);
            }
            return 0L;
        } catch (LinkageError e) {
            if (caught == null) {
                failures.fail(e);
            }
            return 0L;
        }
        if (caught == null && !failures.hasFailure() && afterTotal == beforeTotal + accepted) {
            return accepted;
        }
        long delta = afterTotal - beforeTotal;
        if (delta < 0L || delta > accepted) {
            if (caught == null) {
                failures.fail(new IllegalStateException("drawer insert changed " + delta + " items"));
            }
            return delta < 0L ? 0L : Math.min(delta, accepted);
        }
        return delta;
    }

    @Override
    public long extract(int slot, ItemStack prototype, long amount, boolean simulate) {
        if (amount <= 0L || prototype == null || prototype.getItem() == null) {
            return 0L;
        }
        if (!isEnabled(slot) || creative[slot] || failures.hasFailure()) {
            return 0L;
        }
        IDrawer drawer = drawer(slot);
        long available;
        try {
            if (drawer.getStoredItemPrototype() == null || !drawer.canItemBeExtracted(prototype)) {
                return 0L;
            }
            available = Math.max(0L, drawer.getStoredItemCount());
        } catch (RuntimeException e) {
            failures.fail(e);
            return 0L;
        } catch (LinkageError e) {
            failures.fail(e);
            return 0L;
        }
        long taken = Math.min(amount, available);
        if (taken <= 0L) {
            return 0L;
        }
        if (simulate) {
            return taken;
        }
        Throwable caught = null;
        try {
            drawer.setStoredItemCount((int) Math.min(Integer.MAX_VALUE, available - taken));
        } catch (RuntimeException e) {
            caught = e;
            failures.fail(e);
        } catch (LinkageError e) {
            caught = e;
            failures.fail(e);
        }
        long after;
        try {
            after = Math.max(0L, drawer.getStoredItemCount());
        } catch (RuntimeException e) {
            if (caught == null) {
                failures.fail(e);
            }
            return 0L;
        } catch (LinkageError e) {
            if (caught == null) {
                failures.fail(e);
            }
            return 0L;
        }
        long removed = available - after;
        if (caught == null && !failures.hasFailure() && removed == taken) {
            return taken;
        }
        if (removed < 0L || removed > taken) {
            if (caught == null) {
                failures.fail(new IllegalStateException("drawer extract changed " + removed + " items"));
            }
            return removed < 0L ? 0L : Math.min(removed, taken);
        }
        return removed;
    }

    @Override
    public Iterable<Integer> slotsForInsert(ItemStack stack) {
        if (group instanceof ISmartGroup) {
            try {
                return mapped(((ISmartGroup) group).enumerateDrawersForInsertion(stack, false));
            } catch (RuntimeException e) {
                failures.fail(e);
            } catch (LinkageError e) {
                failures.fail(e);
            }
        }
        return super.slotsForInsert(stack);
    }

    @Override
    public Iterable<Integer> slotsForExtract(ItemStack prototype) {
        if (group instanceof ISmartGroup) {
            try {
                return mapped(((ISmartGroup) group).enumerateDrawersForExtraction(prototype, false));
            } catch (RuntimeException e) {
                failures.fail(e);
            } catch (LinkageError e) {
                failures.fail(e);
            }
        }
        return super.slotsForExtract(prototype);
    }

    private Iterable<Integer> mapped(final Iterable<Integer> originalIndexes) {
        if (originalIndexes == null) {
            return new SlotRange(0);
        }
        final int[] mapping = localByOriginal;
        return new Iterable<Integer>() {

            @Override
            public Iterator<Integer> iterator() {
                final Iterator<Integer> iterator = originalIndexes.iterator();
                return new Iterator<Integer>() {

                    private int next = -1;
                    private boolean ready;

                    @Override
                    public boolean hasNext() {
                        if (ready) {
                            return next >= 0;
                        }
                        ready = true;
                        next = -1;
                        while (iterator.hasNext()) {
                            Integer value = iterator.next();
                            if (value == null) {
                                continue;
                            }
                            int original = value.intValue();
                            if (original >= 0 && original < mapping.length) {
                                int local = mapping[original];
                                if (local >= 0) {
                                    next = local;
                                    break;
                                }
                            }
                        }
                        return next >= 0;
                    }

                    @Override
                    public Integer next() {
                        if (!hasNext()) {
                            throw new NoSuchElementException();
                        }
                        ready = false;
                        return Integer.valueOf(next);
                    }

                    @Override
                    public void remove() {
                        throw new UnsupportedOperationException();
                    }
                };
            }
        };
    }

    @Override
    public boolean isVoid(int slot) {
        if (slot < 0 || slot >= drawers.length || failures.hasFailure()) {
            return false;
        }
        try {
            IDrawer drawer = drawers[slot];
            return drawer instanceof IVoidable && ((IVoidable) drawer).isVoid();
        } catch (RuntimeException e) {
            failures.fail(e);
            return false;
        } catch (LinkageError e) {
            failures.fail(e);
            return false;
        }
    }

    @Override
    public boolean isCreative(int slot) {
        return slot < 0 || slot >= creative.length || creative[slot];
    }

    @Override
    public void markDirty() {
        try {
            group.markDirtyIfNeeded();
        } catch (RuntimeException e) {
            failures.fail(e);
        } catch (LinkageError e) {
            failures.fail(e);
        }
    }

    @Override
    public Object getStorageIdentity() {
        Object identity = group;
        try {
            Method method = group.getClass()
                .getMethod("getController");
            if (method.getParameterTypes().length == 0) {
                if (!Modifier.isPublic(
                    method.getDeclaringClass()
                        .getModifiers())) {
                    try {
                        method.setAccessible(true);
                    } catch (RuntimeException ignored) {
                        // Invocation below decides.
                    }
                }
                Object controller = method.invoke(group);
                if (controller != null) {
                    identity = controller;
                }
            }
        } catch (Throwable ignored) {
            // A normal drawer group has no controller.
        }
        return identity;
    }

    @Override
    public void beginOperation() {
        failures.clear();
    }

    @Override
    public Throwable takeFailure() {
        return failures.take();
    }

    @Override
    public String getStorageTypeName() {
        return failures.typeName();
    }
}
