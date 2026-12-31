/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Order lists saved in the network controller adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/OrderBook.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

/**
 * Lists of items with amounts, saved by the Calculator Controller of a network. Every read of
 * untrusted data enforces the original limits: 24 lists, 256 lines each, 32 character names,
 * amounts between 1 and 1,000,000 and at most 4,000 characters in one encoded item key.
 */
public final class OrderBook {

    public static final int MAX_LISTS = 24;
    public static final int MAX_LINES = 256;
    public static final int MAX_NAME = 32;
    public static final long MAX_AMOUNT = 1000000L;
    public static final int MAX_KEY_CHARS = 4000;
    public static final int MAX_ID_CHARS = 64;

    /** One item line of a list; the amount is always in 1..MAX_AMOUNT. */
    public static final class Line {

        private final ItemKey key;
        private final long amount;

        public Line(ItemKey key, long amount) {
            if (key == null) {
                throw new IllegalArgumentException("key");
            }
            this.key = key;
            this.amount = clampAmount(amount);
        }

        public ItemKey key() {
            return key;
        }

        public long amount() {
            return amount;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Line)) {
                return false;
            }
            Line line = (Line) other;
            return amount == line.amount && key.equals(line.key);
        }

        @Override
        public int hashCode() {
            return 31 * key.hashCode() + Long.valueOf(amount)
                .hashCode();
        }
    }

    /** One saved order list. */
    public static final class OrderList {

        private final String id;
        private final String name;
        private final boolean topUp;
        private final List<Line> lines;

        public OrderList(String id, String name, boolean topUp, List<Line> lines) {
            this.id = id == null ? "" : id;
            this.name = normalizeName(name);
            this.topUp = topUp;
            List<Line> copy = new ArrayList<Line>();
            if (lines != null) {
                for (Line line : lines) {
                    if (line != null && copy.size() < MAX_LINES) {
                        copy.add(line);
                    }
                }
            }
            this.lines = Collections.unmodifiableList(copy);
        }

        public String id() {
            return id;
        }

        public String name() {
            return name;
        }

        public boolean topUp() {
            return topUp;
        }

        public List<Line> lines() {
            return lines;
        }

        /** Writes the original NBT shape: id, name, topup and lines of k (key) and n (amount). */
        public NBTTagCompound write() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("id", id);
            tag.setString("name", name);
            tag.setBoolean("topup", topUp);
            NBTTagList list = new NBTTagList();
            for (Line line : lines) {
                String encoded = TerminalItemCodec.encodeKey(line.key);
                if (encoded == null || encoded.isEmpty() || encoded.length() > MAX_KEY_CHARS) {
                    continue;
                }
                NBTTagCompound lineTag = new NBTTagCompound();
                lineTag.setString("k", encoded);
                lineTag.setLong("n", line.amount);
                list.appendTag(lineTag);
            }
            tag.setTag("lines", list);
            return tag;
        }

        /** Reads a list from untrusted NBT, merging duplicates and dropping unusable entries. */
        public static OrderList read(NBTTagCompound tag) {
            if (tag == null) {
                return new OrderList("", "", true, Collections.<Line>emptyList());
            }
            String name = normalizeName(tag.getString("name"));
            String id = tag.getString("id");
            if (id.length() > MAX_ID_CHARS) {
                id = id.substring(0, MAX_ID_CHARS);
            }
            boolean topUp = tag.getBoolean("topup");
            List<Line> lines = new ArrayList<Line>();
            NBTTagList raw = tag.getTagList("lines", 10);
            for (int i = 0; i < raw.tagCount() && lines.size() < MAX_LINES; i++) {
                NBTTagCompound lineTag = raw.getCompoundTagAt(i);
                if (lineTag == null) {
                    continue;
                }
                String encoded = lineTag.getString("k");
                if (encoded.isEmpty() || encoded.length() > MAX_KEY_CHARS) {
                    continue;
                }
                ItemKey key = TerminalItemCodec.decodeKey(encoded);
                if (key == null) {
                    continue;
                }
                long amount = clampAmount(lineTag.getLong("n"));
                int existing = indexOf(lines, key);
                if (existing >= 0) {
                    long merged = lines.get(existing)
                        .amount() + amount;
                    lines.set(existing, new Line(key, Math.min(MAX_AMOUNT, merged)));
                } else {
                    lines.add(new Line(key, amount));
                }
            }
            return new OrderList(id, name, topUp, lines);
        }

        private static int indexOf(List<Line> lines, ItemKey key) {
            for (int i = 0; i < lines.size(); i++) {
                if (lines.get(i)
                    .key()
                    .equals(key)) {
                    return i;
                }
            }
            return -1;
        }
    }

    private final List<OrderList> lists = new ArrayList<OrderList>();
    private int nextId = 1;

    public List<OrderList> lists() {
        return Collections.unmodifiableList(lists);
    }

    public boolean isEmpty() {
        return lists.isEmpty();
    }

    public void clear() {
        lists.clear();
        nextId = 1;
    }

    public OrderList byId(String id) {
        if (id == null) {
            return null;
        }
        for (OrderList list : lists) {
            if (list.id()
                .equals(id)) {
                return list;
            }
        }
        return null;
    }

    /**
     * Adds a new list (assigning the next L<n> id) or replaces the list with the same id. The
     * existing name is kept when the new one is empty. Returns the id, or null when 24 lists
     * are already stored and this would be a new one.
     */
    public String put(OrderList list) {
        if (list == null) {
            return null;
        }
        int existing = -1;
        if (!list.id()
            .isEmpty()) {
            for (int i = 0; i < lists.size(); i++) {
                if (lists.get(i)
                    .id()
                    .equals(list.id())) {
                    existing = i;
                    break;
                }
            }
        }
        if (existing >= 0) {
            OrderList old = lists.get(existing);
            String name = list.name()
                .isEmpty() ? old.name() : list.name();
            lists.set(existing, new OrderList(old.id(), name, list.topUp(), list.lines()));
            return old.id();
        }
        if (lists.size() >= MAX_LISTS) {
            return null;
        }
        String id = "L" + nextId++;
        String name = list.name()
            .isEmpty() ? "List " + (lists.size() + 1) : list.name();
        lists.add(new OrderList(id, name, list.topUp(), list.lines()));
        return id;
    }

    public boolean remove(String id) {
        if (id == null) {
            return false;
        }
        for (int i = 0; i < lists.size(); i++) {
            if (lists.get(i)
                .id()
                .equals(id)) {
                lists.remove(i);
                return true;
            }
        }
        return false;
    }

    /** The original NBT list of lists. */
    public NBTTagList write() {
        NBTTagList out = new NBTTagList();
        for (OrderList list : lists) {
            out.appendTag(list.write());
        }
        return out;
    }

    /** Saves into a controller NBT tag; empty books leave the tag untouched. */
    public void save(NBTTagCompound tag) {
        if (tag == null || lists.isEmpty()) {
            return;
        }
        tag.setTag("orderlists", write());
        tag.setInteger("orderlistnext", nextId);
    }

    /** Loads from a controller NBT tag, replacing the current book; missing keys clear it. */
    public void load(NBTTagCompound tag) {
        lists.clear();
        nextId = 1;
        if (tag == null || !tag.hasKey("orderlists", 9)) {
            return;
        }
        NBTTagList raw = tag.getTagList("orderlists", 10);
        for (int i = 0; i < raw.tagCount() && lists.size() < MAX_LISTS; i++) {
            OrderList list = OrderList.read(raw.getCompoundTagAt(i));
            if (list.id()
                .isEmpty()) {
                continue;
            }
            boolean duplicate = false;
            for (OrderList existing : lists) {
                if (existing.id()
                    .equals(list.id())) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) {
                lists.add(list);
            }
        }
        nextId = Math.max(tag.getInteger("orderlistnext"), lists.size() + 1);
        for (OrderList list : lists) {
            try {
                if (list.id()
                    .charAt(0) == 'L') {
                    int number = Integer.parseInt(
                        list.id()
                            .substring(1));
                    nextId = Math.max(nextId, number + 1);
                }
            } catch (RuntimeException ignored) {
                // An old id that is not L<n> does not influence the counter.
            }
        }
        if (nextId < 1) {
            nextId = 1;
        }
    }

    public static long clampAmount(long amount) {
        return Math.max(1L, Math.min(MAX_AMOUNT, amount));
    }

    public static String normalizeName(String name) {
        String value = name == null ? "" : name.trim();
        if (value.length() > MAX_NAME) {
            value = value.substring(0, MAX_NAME);
        }
        return value;
    }
}
