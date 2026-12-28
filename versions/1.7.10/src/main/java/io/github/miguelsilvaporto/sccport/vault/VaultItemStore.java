package io.github.miguelsilvaporto.sccport.vault;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import io.github.miguelsilvaporto.sccport.storage.BulkInventory;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Item storage of one vault block. Counts are {@code long}; identities reuse
 * {@code storage.ItemKey} (item + damage + NBT) and operations reuse {@code storage.StorageLogic}
 * through {@link BulkInventory}. Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * {@code network/SccItemStore.java}: one entry per distinct item, total capacity in items,
 * unreadable entries kept unchanged in NBT.
 */
public final class VaultItemStore extends BulkInventory {

    /** One stored kind: immutable identity and mutable long count. */
    public static final class Entry {

        private final ItemKey key;
        private long count;
        private int slot;

        Entry(ItemKey key, long count, int slot) {
            this.key = key;
            this.count = count;
            this.slot = slot;
        }

        public ItemKey key() {
            return key;
        }

        public long count() {
            return count;
        }

        /** Current slot number; entries swap when one is removed, so callers must not remember it. */
        public int slot() {
            return slot;
        }
    }

    /** The contents at one moment, made in one short pass; may be read by any thread. */
    static final class Snapshot implements VaultStoreSnapshot {

        private final ItemKey[] keys;
        private final long[] counts;
        private final List<NBTTagCompound> unreadable;
        private final long stored;

        Snapshot(List<Entry> content, List<NBTTagCompound> unreadable, long stored) {
            keys = new ItemKey[content.size()];
            counts = new long[keys.length];
            for (int i = 0; i < keys.length; i++) {
                Entry entry = content.get(i);
                keys[i] = entry.key;
                counts[i] = entry.count;
            }
            // the rows themselves are never changed, only the list
            this.unreadable = new ArrayList<NBTTagCompound>(unreadable);
            this.stored = stored;
        }

        @Override
        public long stored() {
            return stored;
        }

        @Override
        public NBTTagCompound toTag() {
            NBTTagList list = new NBTTagList();
            for (int i = 0; i < keys.length; i++) {
                if (counts[i] > 0L) {
                    list.appendTag(row(keys[i], counts[i]));
                }
            }
            for (NBTTagCompound raw : unreadable) {
                list.appendTag(raw.copy());
            }
            NBTTagCompound target = new NBTTagCompound();
            target.setTag("entries", list);
            return target;
        }
    }

    private static NBTTagCompound row(ItemKey key, long count) {
        NBTTagCompound row = new NBTTagCompound();
        row.setLong("n", count);
        NBTTagCompound item = new NBTTagCompound();
        key.writeToNBTTag(item, 1);
        row.setTag("it", item);
        return row;
    }

    Snapshot snapshot() {
        return new Snapshot(content, unreadable, stored);
    }

    private final Runnable changed;
    private final List<Entry> content = new ArrayList<Entry>();
    private final Map<ItemKey, Entry> byKey = new HashMap<ItemKey, Entry>();
    private final List<NBTTagCompound> unreadable = new ArrayList<NBTTagCompound>();
    private long capacity;
    private long stored;
    private long version;
    private boolean damaged;

    public VaultItemStore(long capacity, Runnable changed) {
        this.capacity = capacity;
        this.changed = changed == null ? NO_CHANGE : changed;
    }

    private static final Runnable NO_CHANGE = new Runnable() {

        @Override
        public void run() {}
    };

    public long capacityLimit() {
        return capacity;
    }

    public void setCapacity(long capacity) {
        this.capacity = capacity;
    }

    public boolean unlimited() {
        return capacity < 0L;
    }

    /** Total capacity clamped for display; {@link Long#MAX_VALUE} when unlimited. */
    public long capacity() {
        return capacity < 0L ? Long.MAX_VALUE : capacity;
    }

    public long room() {
        if (damaged) {
            return 0L;
        }
        if (capacity < 0L) {
            return Long.MAX_VALUE - stored;
        }
        return Math.max(0L, capacity - stored);
    }

    /** True when the backing file was damaged and the vault refuses work without deleting it. */
    public boolean isDamaged() {
        return damaged;
    }

    public boolean damaged() {
        return damaged;
    }

    /** Puts the store into the damaged state: every read and write refuses work from now on. */
    public void markDamaged() {
        damaged = true;
        content.clear();
        byKey.clear();
        unreadable.clear();
        stored = 0L;
        version++;
    }

    public long stored() {
        return stored;
    }

    public int types() {
        return content.size();
    }

    public boolean hasUnreadable() {
        return !unreadable.isEmpty();
    }

    public List<Entry> entries() {
        List<Entry> copy = new ArrayList<Entry>(content.size());
        for (Entry entry : content) {
            copy.add(new Entry(entry.key, entry.count, entry.slot));
        }
        return Collections.unmodifiableList(copy);
    }

    public long countOf(ItemStack stack) {
        return countOf(ItemKey.of(stack));
    }

    public long countOf(ItemKey key) {
        Entry entry = key == null ? null : byKey.get(key);
        return entry == null ? 0L : entry.count;
    }

    /** Adds up to {@code amount} of one key and returns what was accepted (long). */
    public long insertKey(ItemKey key, long amount, boolean simulate) {
        if (key == null || amount <= 0L || damaged) {
            return 0L;
        }
        long room = room();
        long moved = Math.min(amount, room);
        if (moved <= 0L) {
            return 0L;
        }
        Entry existing = byKey.get(key);
        if (existing != null && existing.count > Long.MAX_VALUE - moved) {
            moved = Long.MAX_VALUE - existing.count;
        }
        if (moved <= 0L) {
            return 0L;
        }
        if (!simulate) {
            if (existing == null) {
                existing = new Entry(key, 0L, content.size());
                content.add(existing);
                byKey.put(key, existing);
            }
            existing.count += moved;
            stored += moved;
            touched();
        }
        return moved;
    }

    /** Removes up to {@code amount} of one key and returns the amount removed (long). */
    public long extractKey(ItemKey key, long amount, boolean simulate) {
        if (key == null || amount <= 0L || damaged) {
            return 0L;
        }
        Entry existing = byKey.get(key);
        if (existing == null || existing.count <= 0L) {
            return 0L;
        }
        long moved = Math.min(amount, existing.count);
        if (moved <= 0L) {
            return 0L;
        }
        if (!simulate) {
            existing.count -= moved;
            stored -= moved;
            if (existing.count <= 0L) {
                removeEntry(existing, key);
            }
            touched();
        }
        return moved;
    }

    /** Removes a kind in constant time by swapping the last entry into its slot. */
    private void removeEntry(Entry entry, ItemKey key) {
        int index = entry.slot;
        int last = content.size() - 1;
        if (index != last) {
            Entry moved = content.get(last);
            content.set(index, moved);
            moved.slot = index;
        }
        content.remove(last);
        byKey.remove(key);
    }

    public void clear() {
        content.clear();
        byKey.clear();
        unreadable.clear();
        stored = 0L;
        version++;
    }

    private void touched() {
        version++;
        changed.run();
    }

    @Override
    public long contentVersion() {
        return version;
    }

    @Override
    public long roomKey(ItemKey key) {
        if (key == null || isDamaged()) {
            return 0L;
        }
        return room();
    }

    @Override
    public boolean isKeyed() {
        return true;
    }

    @Override
    public long countKey(ItemKey key) {
        return countOf(key);
    }

    @Override
    public boolean containsKey(ItemKey key) {
        return key != null && byKey.containsKey(key);
    }

    @Override
    public boolean visitKeys(KeyVisitor visitor) {
        if (visitor == null) {
            return true;
        }
        for (int i = 0; i < content.size(); i++) {
            Entry entry = content.get(i);
            if (entry.count <= 0L) {
                continue;
            }
            if (!visitor.accept(entry.key, entry.count)) {
                break;
            }
        }
        return true;
    }

    @Override
    public int getSlotCount() {
        return content.size() + (room() > 0L ? 1 : 0);
    }

    @Override
    public ItemStack getPrototype(int slot) {
        if (slot < 0 || slot >= content.size()) {
            return null;
        }
        return content.get(slot).key.toStack(1);
    }

    @Override
    public long getCount(int slot) {
        if (slot < 0 || slot >= content.size()) {
            return 0L;
        }
        return content.get(slot).count;
    }

    @Override
    public boolean canInsert(int slot, ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0 || room() <= 0L) {
            return false;
        }
        if (slot < 0 || slot > content.size()) {
            return false;
        }
        ItemKey key = ItemKey.of(stack);
        if (key == null) {
            return false;
        }
        return slot == content.size() || key.equals(content.get(slot).key);
    }

    @Override
    public long totalCapacity() {
        return capacity();
    }

    @Override
    public long getCapacity(int slot, ItemStack stack) {
        if (slot < 0 || slot > content.size()) {
            return 0L;
        }
        if (slot < content.size()) {
            long current = content.get(slot).count;
            long room = room();
            return room > Long.MAX_VALUE - current ? Long.MAX_VALUE : current + room;
        }
        return Math.min(64L, room());
    }

    @Override
    public long insert(int slot, ItemStack stack, long amount, boolean simulate) {
        if (slot < 0 || slot > content.size() || amount <= 0L) {
            return 0L;
        }
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return 0L;
        }
        ItemKey key = ItemKey.of(stack);
        if (key == null) {
            return 0L;
        }
        if (slot < content.size()) {
            Entry entry = content.get(slot);
            if (!key.equals(entry.key)) {
                return 0L;
            }
            return insertKey(key, amount, simulate);
        }
        // Empty overflow slot: only opens a new entry; an existing key is handled in its own slot.
        if (byKey.containsKey(key) || room() <= 0L) {
            return 0L;
        }
        return insertKey(key, amount, simulate);
    }

    @Override
    public long extract(int slot, ItemStack prototype, long amount, boolean simulate) {
        if (slot < 0 || slot >= content.size() || prototype == null || prototype.getItem() == null || amount <= 0L) {
            return 0L;
        }
        Entry entry = content.get(slot);
        ItemKey key = ItemKey.of(prototype);
        if (key == null || !key.equals(entry.key)) {
            return 0L;
        }
        return extractKey(key, amount, simulate);
    }

    @Override
    public boolean isVoid(int slot) {
        return false;
    }

    @Override
    public boolean isCreative(int slot) {
        return false;
    }

    @Override
    public void markDirty() {
        touched();
    }

    @Override
    public Object getStorageIdentity() {
        return this;
    }

    // ---------------------------------------------------------------------------------------
    // NBT: entries:[{n:<long>, it:<ItemStack NBT with count 1>}, ...], unreadable kept verbatim
    // ---------------------------------------------------------------------------------------

    public void save(NBTTagCompound target) {
        NBTTagList list = new NBTTagList();
        for (Entry entry : content) {
            if (entry.count <= 0L) {
                continue;
            }
            list.appendTag(row(entry.key, entry.count));
        }
        for (NBTTagCompound raw : unreadable) {
            list.appendTag(raw.copy());
        }
        target.setTag("entries", list);
    }

    public void load(NBTTagCompound source) {
        load(source, -1L);
    }

    /**
     * Loads a store whose file version is known, so the next change gets a version newer than
     * the file on disk (the chunk and the external file can then be matched after a crash).
     */
    public void load(NBTTagCompound source, long restoredVersion) {
        content.clear();
        byKey.clear();
        unreadable.clear();
        stored = 0L;
        version = restoredVersion >= 0L ? restoredVersion : version + 1L;
        damaged = false;
        if (source == null) {
            return;
        }
        NBTTagList list = source.getTagList("entries", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound row = list.getCompoundTagAt(i);
            NBTTagCompound item = row.getCompoundTag("it");
            long count = readCount(row);
            ItemStack stack = item.hasKey("id") ? ItemStack.loadItemStackFromNBT(item) : null;
            if (stack == null || stack.getItem() == null) {
                if (item.hasKey("id")) {
                    unreadable.add((NBTTagCompound) row.copy());
                }
                continue;
            }
            if (count <= 0L) {
                count = 1L;
            }
            merge(ItemKey.of(stack), count);
        }
        // Older port/1.7.3-compatible shape: items:[{it:<stack>}, ...].
        NBTTagList legacy = source.getTagList("items", 10);
        for (int i = 0; i < legacy.tagCount(); i++) {
            NBTTagCompound item = legacy.getCompoundTagAt(i)
                .getCompoundTag("it");
            ItemStack stack = item.hasKey("id") ? ItemStack.loadItemStackFromNBT(item) : null;
            if (stack != null && stack.getItem() != null && stack.stackSize > 0) {
                merge(ItemKey.of(stack), stack.stackSize);
            }
        }
    }

    /** Sums the stored counts of a saved store compound without creating entries. */
    public static long storedInTag(NBTTagCompound store) {
        if (store == null) {
            return 0L;
        }
        NBTTagList list = store.getTagList("entries", 10);
        long total = 0L;
        for (int i = 0; i < list.tagCount(); i++) {
            long count = readCount(list.getCompoundTagAt(i));
            if (count <= 0L) {
                continue;
            }
            total = count > Long.MAX_VALUE - total ? Long.MAX_VALUE : total + count;
        }
        return total;
    }

    private static long readCount(NBTTagCompound row) {
        if (row == null) {
            return 0L;
        }
        byte type = row.func_150299_b("n");
        if (type == 4) {
            return row.getLong("n");
        }
        if (type == 3) {
            return row.getInteger("n");
        }
        if (type == 2) {
            return row.getShort("n");
        }
        if (type == 1) {
            return row.getByte("n");
        }
        return 0L;
    }

    private void merge(ItemKey key, long amount) {
        if (key == null || amount <= 0L) {
            return;
        }
        Entry existing = byKey.get(key);
        long add = amount;
        if (existing != null) {
            if (add > Long.MAX_VALUE - existing.count) {
                add = Long.MAX_VALUE - existing.count;
            }
            existing.count += add;
        } else {
            existing = new Entry(key, add, content.size());
            content.add(existing);
            byKey.put(key, existing);
        }
        stored = add > Long.MAX_VALUE - stored ? Long.MAX_VALUE : stored + add;
    }

    /**
     * Splits the store into several NBT compounds each whose wrapped item tag stays below
     * {@code maxCompressedBytes} when compressed, so a 1.7.10 item packet (short length) does not
     * overflow. Normal stores return the single original compound.
     */
    public List<NBTTagCompound> splitStore(int maxCompressedBytes) {
        NBTTagCompound full = new NBTTagCompound();
        save(full);
        List<NBTTagCompound> parts = new ArrayList<NBTTagCompound>();
        NBTTagList rows = full.getTagList("entries", 10);
        int count = rows.tagCount();
        if (count <= 0) {
            parts.add(full);
            return parts;
        }
        // One streaming compression pass with flushes after each row gives a safe upper bound
        // for the compressed size of a part: a finished part stream is never larger than the
        // flushed stream. The level is fast and slightly larger than the default packet
        // compression, and a margin covers the small NBTTagList/gzip header. This makes the
        // whole split linear in the NBT bytes with no per-part recompression.
        int margin = Math.min(1024, Math.max(64, maxCompressedBytes / 4));
        int limit = Math.max(32, maxCompressedBytes - margin);
        Deflater deflater = new Deflater(Deflater.BEST_SPEED, true);
        CountingOutputStream counter = new CountingOutputStream();
        ReusableByteArray rowBytes = new ReusableByteArray(1024);
        DataOutputStream rowOut = new DataOutputStream(rowBytes);
        List<int[]> ranges = new ArrayList<int[]>();
        int start = 0;
        int inPart = 0;
        try {
            DeflaterOutputStream compressed = new DeflaterOutputStream(counter, deflater, 4096, true);
            for (int i = 0; i < count; i++) {
                rowBytes.resetBuffer();
                CompressedStreamTools.write(rows.getCompoundTagAt(i), rowOut);
                rowOut.flush();
                byte[] bytes = rowBytes.buffer();
                int total = rowBytes.length();
                // CompressedStreamTools.write prefixes a root compound with id 10 and an empty
                // name (3 bytes); inside the entries list only the compound payload is written.
                int offset = total > 3 ? 3 : total;
                int length = total - offset;
                compressed.write(bytes, offset, length);
                compressed.flush();
                if (inPart > 0 && counter.count > limit) {
                    ranges.add(new int[] { start, i });
                    deflater.reset();
                    counter.count = 0L;
                    compressed = new DeflaterOutputStream(counter, deflater, 4096, true);
                    compressed.write(bytes, offset, length);
                    compressed.flush();
                    start = i;
                    inPart = 1;
                } else {
                    inPart++;
                }
            }
        } catch (IOException impossible) {
            parts.clear();
            parts.add(full);
            return parts;
        } finally {
            deflater.end();
        }
        if (inPart > 0) {
            ranges.add(new int[] { start, count });
        }
        if (ranges.size() <= 1) {
            parts.add(full);
            return parts;
        }
        for (int r = 0; r < ranges.size(); r++) {
            int[] range = ranges.get(r);
            NBTTagList list = new NBTTagList();
            for (int i = range[0]; i < range[1]; i++) {
                list.appendTag(rows.getCompoundTagAt(i));
            }
            NBTTagCompound part = new NBTTagCompound();
            part.setTag("entries", list);
            parts.add(part);
        }
        return parts;
    }

    private static final class ReusableByteArray extends ByteArrayOutputStream {

        ReusableByteArray(int size) {
            super(size);
        }

        void resetBuffer() {
            count = 0;
        }

        byte[] buffer() {
            return buf;
        }

        int length() {
            return count;
        }
    }

    private static final class CountingOutputStream extends OutputStream {

        long count;

        @Override
        public void write(int value) {
            count++;
        }

        @Override
        public void write(byte[] buffer, int offset, int length) {
            count += length;
        }

        @Override
        public void write(byte[] buffer) {
            count += buffer.length;
        }
    }

    private static int wrappedCompressedSize(NBTTagCompound store) {
        NBTTagCompound wrapper = new NBTTagCompound();
        wrapper.setTag("BlockEntityTag", store);
        try {
            return net.minecraft.nbt.CompressedStreamTools.compress(wrapper).length;
        } catch (java.io.IOException e) {
            return Integer.MAX_VALUE;
        }
    }
}
