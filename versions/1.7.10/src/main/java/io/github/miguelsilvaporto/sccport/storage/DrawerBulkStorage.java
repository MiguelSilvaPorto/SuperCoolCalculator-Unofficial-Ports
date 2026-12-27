package io.github.miguelsilvaporto.sccport.storage;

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
final class DrawerBulkStorage extends BulkInventory {

    private static final ItemStack PROBE = new ItemStack(new Item(), 1);

    private final IDrawerGroup group;
    private final IDrawer[] drawers;
    private final int[] originalSlots;
    private final int[] localByOriginal;
    private final boolean[] creative;

    private DrawerBulkStorage(IDrawerGroup group, List<IDrawer> drawerList, List<Integer> slotList,
        List<Boolean> creativeList, int groupCount) {
        this.group = group;
        this.drawers = drawerList.toArray(new IDrawer[drawerList.size()]);
        this.originalSlots = new int[slotList.size()];
        this.localByOriginal = new int[groupCount];
        for (int i = 0; i < localByOriginal.length; i++) {
            localByOriginal[i] = -1;
        }
        this.creative = new boolean[creativeList.size()];
        for (int i = 0; i < slotList.size(); i++) {
            originalSlots[i] = slotList.get(i)
                .intValue();
            localByOriginal[originalSlots[i]] = i;
            creative[i] = creativeList.get(i)
                .booleanValue();
        }
    }

    static DrawerBulkStorage create(IDrawerGroup group, Set<Object> seenDrawers) {
        if (group == null) {
            return null;
        }
        int count = group.getDrawerCount();
        List<IDrawer> drawers = new ArrayList<IDrawer>();
        List<Integer> slots = new ArrayList<Integer>();
        List<Boolean> creative = new ArrayList<Boolean>();
        for (int i = 0; i < count; i++) {
            IDrawer drawer = group.getDrawer(i);
            if (drawer == null) {
                continue;
            }
            if (seenDrawers.contains(drawer)) {
                continue;
            }
            seenDrawers.add(drawer);
            drawers.add(drawer);
            slots.add(Integer.valueOf(i));
            creative.add(Boolean.valueOf(isCreativeDrawer(drawer)));
        }
        if (drawers.isEmpty()) {
            return null;
        }
        return new DrawerBulkStorage(group, drawers, slots, creative, count);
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
        return group.isDrawerEnabled(originalSlots[slot]);
    }

    @Override
    public int getSlotCount() {
        return drawers.length;
    }

    @Override
    public ItemStack getPrototype(int slot) {
        if (!isEnabled(slot) || creative[slot]) {
            return null;
        }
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
    }

    @Override
    public long getCount(int slot) {
        if (!isEnabled(slot) || creative[slot]) {
            return 0L;
        }
        IDrawer drawer = drawers[slot];
        if (drawer.getStoredItemPrototype() == null) {
            return 0L;
        }
        if (drawer instanceof IFractionalDrawer) {
            return Math.max(0, ((IFractionalDrawer) drawer).getStoredItemRemainder());
        }
        return Math.max(0, drawer.getStoredItemCount());
    }

    @Override
    public boolean isOccupied(int slot) {
        return isEnabled(slot) && !creative[slot] && drawers[slot].getStoredItemPrototype() != null;
    }

    @Override
    public boolean canInsert(int slot, ItemStack stack) {
        if (!isEnabled(slot) || creative[slot] || stack == null || stack.getItem() == null) {
            return false;
        }
        return drawers[slot].canItemBeStored(stack);
    }

    @Override
    public long getCapacity(int slot, ItemStack stack) {
        if (!isEnabled(slot) || creative[slot] || stack == null || stack.getItem() == null) {
            return 0L;
        }
        return Math.max(0, drawers[slot].getMaxCapacity(stack));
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
        boolean hasPrototype = drawer.getStoredItemPrototype() != null;
        long current = hasPrototype ? Math.max(0L, drawer.getStoredItemCount()) : 0L;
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
        if (!simulate) {
            if (!hasPrototype) {
                ItemStack stored = stack.copy();
                stored.stackSize = 1;
                drawer.setStoredItemRedir(stored, (int) Math.min(Integer.MAX_VALUE, accepted));
            } else {
                drawer.setStoredItemCount((int) Math.min(Integer.MAX_VALUE, current + accepted));
            }
        }
        return accepted;
    }

    @Override
    public long extract(int slot, ItemStack prototype, long amount, boolean simulate) {
        if (amount <= 0L || prototype == null || prototype.getItem() == null) {
            return 0L;
        }
        if (!isEnabled(slot) || creative[slot]) {
            return 0L;
        }
        IDrawer drawer = drawer(slot);
        if (drawer.getStoredItemPrototype() == null || !drawer.canItemBeExtracted(prototype)) {
            return 0L;
        }
        long available = Math.max(0L, drawer.getStoredItemCount());
        long taken = Math.min(amount, available);
        if (taken <= 0L) {
            return 0L;
        }
        if (!simulate) {
            drawer.setStoredItemCount((int) Math.min(Integer.MAX_VALUE, available - taken));
        }
        return taken;
    }

    @Override
    public Iterable<Integer> slotsForInsert(ItemStack stack) {
        if (group instanceof ISmartGroup) {
            return mapped(((ISmartGroup) group).enumerateDrawersForInsertion(stack, false));
        }
        return super.slotsForInsert(stack);
    }

    @Override
    public Iterable<Integer> slotsForExtract(ItemStack prototype) {
        if (group instanceof ISmartGroup) {
            return mapped(((ISmartGroup) group).enumerateDrawersForExtraction(prototype, false));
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
        if (slot < 0 || slot >= drawers.length) {
            return false;
        }
        IDrawer drawer = drawers[slot];
        return drawer instanceof IVoidable && ((IVoidable) drawer).isVoid();
    }

    @Override
    public boolean isCreative(int slot) {
        return slot < 0 || slot >= creative.length || creative[slot];
    }

    @Override
    public void markDirty() {
        group.markDirtyIfNeeded();
    }

    @Override
    public Object getStorageIdentity() {
        return group;
    }
}
