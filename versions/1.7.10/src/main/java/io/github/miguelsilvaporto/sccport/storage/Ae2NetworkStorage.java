/*
 * Part of Super Cool Calculator (Unofficial Port).
 * An Applied Energistics 2 network as one storage, following the rules of
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), compat/ae2/Ae2MeStore.java and Ae2Shared.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.storage;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemStack;

import appeng.api.config.Actionable;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.networking.storage.IBaseMonitor;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.IMEMonitorHandlerReceiver;
import appeng.api.storage.data.IAEItemStack;

/**
 * The whole stock of one ME network behind a Storage Connector. There is one object per ME network,
 * so two connectors on it count it once. It asks AE2 for one kind at a time and lets AE2 say when
 * something changed; the whole list is only read again after such a notice, and not on every tick.
 *
 * <p>
 * While AE2 is being asked, this storage looks empty and refuses everything: AE2 may reach back into
 * this network through a storage bus on an Interface, and without that rule both would call each
 * other for ever or count the same items twice.
 */
final class Ae2NetworkStorage implements BulkStorage, IMEMonitorHandlerReceiver<IAEItemStack> {

    /** What the ME network is asked for; the world side of it lives in {@link Ae2Compat}. */
    interface Link {

        /** The item stock, or null while the network is off or gone. */
        IMEMonitor<IAEItemStack> items();

        /** Makes the AE2 form of an item. */
        IAEItemStack stackOf(ItemKey key, long amount);

        /** Items that reach AE2 only through a storage bus on a storage this network reads itself. */
        Map<ItemKey, Long> sharedWith(Set<Object> direct);

        /** World time in ticks. */
        long now();

        /** Called when the ME network behind the connector is a different one now. */
        void check();
    }

    /** Ticks between two full reads caused by changes on the AE2 side. */
    static final int READ_TICKS = 10;
    /** One more tick of rest for every so many kinds, so that a huge ME network does not cost more often. */
    static final int KINDS_PER_TICK = 1000;
    /** ME cells do not tell their size; the original shows this much room as well. */
    private static final long ROOM = 1L << 61;
    private static final long ASKED_ROOM = 1L << 40;

    private static final ThreadLocal<int[]> BUSY = new ThreadLocal<int[]>() {

        @Override
        protected int[] initialValue() {
            return new int[1];
        }
    };

    private final Link link;
    private final WeakReference<Object> token;
    private final BaseActionSource source = new BaseActionSource();
    private WeakReference<Object> listening = new WeakReference<Object>(null);
    private Set<Object> direct = Collections.emptySet();
    private Map<ItemKey, Long> shared = Collections.emptyMap();
    private List<ItemKey> slots = Collections.emptyList();
    /** The same kinds as {@link #slots}. */
    private Set<ItemKey> kinds = Collections.emptySet();
    private long version = 1L;
    private long readAt = Long.MIN_VALUE;
    private boolean dirty = true;
    private boolean wasOn;
    private boolean own;

    Ae2NetworkStorage(Link link, Object grid) {
        this.link = link;
        this.token = new WeakReference<Object>(grid);
    }

    <T extends Link> T link(Class<T> type) {
        return type.cast(link);
    }

    static boolean busy() {
        return BUSY.get()[0] > 0;
    }

    static void enter() {
        BUSY.get()[0]++;
    }

    static void leave() {
        BUSY.get()[0]--;
    }

    /** The storages this network reads by itself; what AE2 shares of them is not counted again. */
    void readDirectly(Set<Object> identities) {
        if (!identities.equals(direct)) {
            direct = identities;
            dirty = true;
            readAt = Long.MIN_VALUE;
        }
    }

    private IMEMonitor<IAEItemStack> items() {
        IMEMonitor<IAEItemStack> items = link.items();
        if (items != null && listening.get() != items) {
            items.addListener(this, token);
            listening = new WeakReference<Object>(items);
            dirty = true;
            readAt = Long.MIN_VALUE;
        }
        return items;
    }

    // Notices of AE2 ---------------------------------------------------------------------------

    @Override
    public boolean isValid(Object verificationToken) {
        return verificationToken == token && token.get() != null;
    }

    @Override
    public void postChange(IBaseMonitor<IAEItemStack> monitor, Iterable<IAEItemStack> change,
        BaseActionSource actionSource) {
        if (!own) {
            dirty = true;
        }
    }

    @Override
    public void onListUpdate() {
        dirty = true;
    }

    /** Moves on when AE2 changed something, but not more often than {@link #READ_TICKS}. */
    @Override
    public long contentVersion() {
        if (busy()) {
            return version;
        }
        link.check();
        boolean on = items() != null;
        long now = link.now();
        long rest = READ_TICKS + slots.size() / KINDS_PER_TICK;
        boolean due = readAt == Long.MIN_VALUE || now < readAt || now - readAt >= rest;
        if (on != wasOn || dirty && due) {
            wasOn = on;
            dirty = false;
            readAt = now;
            version++;
        }
        return version;
    }

    // By key -----------------------------------------------------------------------------------

    @Override
    public boolean isKeyed() {
        return true;
    }

    @Override
    public boolean visitKeys(KeyVisitor visitor) {
        if (visitor == null || busy()) {
            return true;
        }
        IMEMonitor<IAEItemStack> items = items();
        if (items == null) {
            slots = Collections.emptyList();
            kinds = Collections.emptySet();
            shared = Collections.emptyMap();
            return true;
        }
        List<ItemKey> found = new ArrayList<ItemKey>();
        List<Long> counts = new ArrayList<Long>();
        enter();
        try {
            shared = direct.isEmpty() ? Collections.<ItemKey, Long>emptyMap()
                : new HashMap<ItemKey, Long>(link.sharedWith(direct));
            for (IAEItemStack stack : items.getStorageList()) {
                if (stack == null || stack.getStackSize() <= 0L) {
                    continue;
                }
                ItemKey key = ItemKey.of(stack.getItemStack());
                long count = key == null ? 0L : withoutShared(key, stack.getStackSize());
                if (count > 0L) {
                    found.add(key);
                    counts.add(Long.valueOf(count));
                }
            }
        } finally {
            leave();
        }
        slots = found;
        kinds = new HashSet<ItemKey>(found);
        for (int i = 0; i < found.size(); i++) {
            if (!visitor.accept(found.get(i), counts.get(i))) {
                break;
            }
        }
        return true;
    }

    private long withoutShared(ItemKey key, long count) {
        Long twice = shared.get(key);
        return twice == null ? count : Math.max(0L, count - twice);
    }

    @Override
    public long countKey(ItemKey key) {
        if (key == null || busy()) {
            return 0L;
        }
        IMEMonitor<IAEItemStack> items = items();
        if (items == null) {
            return 0L;
        }
        enter();
        try {
            IAEItemStack found = items.getStorageList()
                .findPrecise(link.stackOf(key, 1L));
            return found == null ? 0L : withoutShared(key, Math.max(0L, found.getStackSize()));
        } finally {
            leave();
        }
    }

    @Override
    public long insertKey(ItemKey key, long amount, boolean simulate) {
        if (key == null || amount <= 0L || busy()) {
            return 0L;
        }
        IMEMonitor<IAEItemStack> items = items();
        if (items == null) {
            return 0L;
        }
        enter();
        own = true;
        long moved;
        try {
            IAEItemStack rest = items.injectItems(link.stackOf(key, amount), action(simulate), source);
            moved = amount - (rest == null ? 0L : Math.max(0L, Math.min(amount, rest.getStackSize())));
        } finally {
            own = false;
            leave();
        }
        if (moved > 0L && !simulate) {
            version++;
        }
        return moved;
    }

    @Override
    public long extractKey(ItemKey key, long amount, boolean simulate) {
        if (key == null || amount <= 0L || busy()) {
            return 0L;
        }
        IMEMonitor<IAEItemStack> items = items();
        long wanted = items == null ? 0L : Math.min(amount, countKey(key));
        if (wanted <= 0L) {
            return 0L;
        }
        enter();
        own = true;
        long moved;
        try {
            IAEItemStack taken = items.extractItems(link.stackOf(key, wanted), action(simulate), source);
            moved = taken == null ? 0L : Math.max(0L, taken.getStackSize());
        } finally {
            own = false;
            leave();
        }
        if (moved > 0L && !simulate) {
            version++;
        }
        return moved;
    }

    private static Actionable action(boolean simulate) {
        return simulate ? Actionable.SIMULATE : Actionable.MODULATE;
    }

    @Override
    public long roomKey(ItemKey key) {
        return insertKey(key, ASKED_ROOM, true);
    }

    @Override
    public long totalCapacity() {
        return ROOM;
    }

    // By slot: every kind of the last reading, and one empty slot for a new kind ------------------

    private ItemKey kindAt(int slot) {
        return slot < 0 || slot >= slots.size() ? null : slots.get(slot);
    }

    @Override
    public int getSlotCount() {
        return slots.size() + 1;
    }

    @Override
    public ItemStack getPrototype(int slot) {
        ItemKey key = kindAt(slot);
        return key == null ? null : key.toStack(1);
    }

    @Override
    public long getCount(int slot) {
        return countKey(kindAt(slot));
    }

    @Override
    public boolean canInsert(int slot, ItemStack stack) {
        ItemKey key = ItemKey.of(stack);
        return key != null && fits(slot, key) && insertKey(key, 1L, true) > 0L;
    }

    private boolean fits(int slot, ItemKey key) {
        ItemKey there = kindAt(slot);
        return there == null ? slot == slots.size() && !kinds.contains(key) : there.equals(key);
    }

    @Override
    public long getCapacity(int slot, ItemStack stack) {
        ItemKey key = ItemKey.of(stack);
        return key == null || !fits(slot, key) ? 0L : getCount(slot) + roomKey(key);
    }

    @Override
    public long insert(int slot, ItemStack stack, long amount, boolean simulate) {
        ItemKey key = ItemKey.of(stack);
        return key == null || !fits(slot, key) ? 0L : insertKey(key, amount, simulate);
    }

    @Override
    public long extract(int slot, ItemStack prototype, long amount, boolean simulate) {
        ItemKey key = ItemKey.of(prototype);
        return key == null || !key.equals(kindAt(slot)) ? 0L : extractKey(key, amount, simulate);
    }

    @Override
    public boolean isVoid(int slot) {
        return false;
    }

    @Override
    public boolean isCreative(int slot) {
        return false;
    }

    /** AE2 saves its cells by itself. */
    @Override
    public void contentChanged() {}
}
