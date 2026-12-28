package io.github.miguelsilvaporto.sccport.craft;

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;

/** Insertion-ordered map whose small copies are array copies instead of rehashed entries. */
final class SmallMap<K, V> extends AbstractMap<K, V> {

    private static final int LIMIT = 16;

    private Object[] keys;
    private Object[] values;
    private int[] hashes;
    private int[] table;
    private int size;

    SmallMap() {
        keys = new Object[0];
        values = new Object[0];
        hashes = new int[0];
    }

    SmallMap(SmallMap<K, V> source) {
        size = source.size;
        keys = Arrays.copyOf(source.keys, size);
        values = Arrays.copyOf(source.values, size);
        hashes = Arrays.copyOf(source.hashes, size);
        if (source.table != null) {
            table = Arrays.copyOf(source.table, source.table.length);
        }
    }

    SmallMap(Map<? extends K, ? extends V> source) {
        this();
        if (source instanceof SmallMap) {
            SmallMap<?, ?> small = (SmallMap<?, ?>) source;
            size = small.size;
            keys = Arrays.copyOf(small.keys, size);
            values = Arrays.copyOf(small.values, size);
            hashes = Arrays.copyOf(small.hashes, size);
            if (small.table != null) {
                table = Arrays.copyOf(small.table, small.table.length);
            }
            return;
        }
        for (Map.Entry<? extends K, ? extends V> entry : source.entrySet()) {
            put(entry.getKey(), entry.getValue());
        }
    }

    private static int hash(Object key) {
        return key == null ? 0 : key.hashCode();
    }

    private static int slot(int hash, int length) {
        return (hash ^ (hash >>> 16)) & (length - 1);
    }

    private int index(Object key) {
        return index(key, hash(key));
    }

    private int index(Object key, int hash) {
        if (table == null) {
            for (int i = 0; i < size; i++) {
                if (hashes[i] == hash && Objects.equals(keys[i], key)) {
                    return i;
                }
            }
            return -1;
        }
        int at = slot(hash, table.length);
        while (true) {
            int entry = table[at];
            if (entry == 0) {
                return -1;
            }
            int i = entry - 1;
            if (hashes[i] == hash && Objects.equals(keys[i], key)) {
                return i;
            }
            at = (at + 1) & (table.length - 1);
        }
    }

    private void rebuildTable(int length) {
        int[] next = new int[length];
        for (int i = 0; i < size; i++) {
            int at = slot(hashes[i], length);
            while (next[at] != 0) {
                at = (at + 1) & (length - 1);
            }
            next[at] = i + 1;
        }
        table = next;
    }

    private static int tableLength(int entries) {
        int length = 32;
        while (length < entries * 2) {
            length <<= 1;
        }
        return length;
    }

    private void ensureKeys(int capacity) {
        if (capacity <= keys.length) {
            return;
        }
        int next = keys.length == 0 ? 4 : keys.length * 2;
        while (next < capacity) {
            next <<= 1;
        }
        keys = Arrays.copyOf(keys, next);
        values = Arrays.copyOf(values, next);
        hashes = Arrays.copyOf(hashes, next);
    }

    @Override
    public int size() {
        return size;
    }

    @Override
    public boolean isEmpty() {
        return size == 0;
    }

    @Override
    public boolean containsKey(Object key) {
        return index(key) >= 0;
    }

    @Override
    @SuppressWarnings("unchecked")
    public V get(Object key) {
        int at = index(key);
        return at < 0 ? null : (V) values[at];
    }

    @Override
    public V put(K key, V value) {
        int hash = hash(key);
        int existing = index(key, hash);
        if (existing >= 0) {
            @SuppressWarnings("unchecked")
            V old = (V) values[existing];
            values[existing] = value;
            return old;
        }
        ensureKeys(size + 1);
        if (table == null) {
            if (size >= LIMIT) {
                keys[size] = key;
                values[size] = value;
                hashes[size] = hash;
                size++;
                rebuildTable(tableLength(size));
                return null;
            }
            keys[size] = key;
            values[size] = value;
            hashes[size] = hash;
            size++;
            return null;
        }
        int length = table.length;
        while ((size + 1) * 2 > length) {
            length <<= 1;
        }
        if (length != table.length) {
            rebuildTable(length);
        }
        keys[size] = key;
        values[size] = value;
        hashes[size] = hash;
        int at = slot(hash, table.length);
        while (table[at] != 0) {
            at = (at + 1) & (table.length - 1);
        }
        table[at] = size + 1;
        size++;
        return null;
    }

    @Override
    @SuppressWarnings("unchecked")
    public V remove(Object key) {
        int at = index(key);
        if (at < 0) {
            return null;
        }
        V old = (V) values[at];
        int moved = size - at - 1;
        if (moved > 0) {
            System.arraycopy(keys, at + 1, keys, at, moved);
            System.arraycopy(values, at + 1, values, at, moved);
            System.arraycopy(hashes, at + 1, hashes, at, moved);
        }
        size--;
        keys[size] = null;
        values[size] = null;
        if (table != null) {
            if (size <= LIMIT) {
                table = null;
            } else {
                rebuildTable(table.length);
            }
        }
        return old;
    }

    @Override
    public void clear() {
        Arrays.fill(keys, 0, size, null);
        Arrays.fill(values, 0, size, null);
        size = 0;
        table = null;
    }

    private transient Set<Map.Entry<K, V>> entrySet;

    @Override
    public Set<Map.Entry<K, V>> entrySet() {
        if (entrySet == null) {
            entrySet = new AbstractSet<Map.Entry<K, V>>() {

                @Override
                public int size() {
                    return size;
                }

                @Override
                public Iterator<Map.Entry<K, V>> iterator() {
                    return new Iterator<Map.Entry<K, V>>() {

                        private int next = 0;
                        private int last = -1;

                        @Override
                        public boolean hasNext() {
                            return next < size;
                        }

                        @Override
                        public Map.Entry<K, V> next() {
                            if (next >= size) {
                                throw new NoSuchElementException();
                            }
                            last = next++;
                            return new AbstractMap.SimpleImmutableEntry<K, V>(key(last), value(last));
                        }

                        @Override
                        public void remove() {
                            if (last < 0) {
                                throw new IllegalStateException();
                            }
                            SmallMap.this.remove(key(last));
                            next = last;
                            last = -1;
                        }
                    };
                }
            };
        }
        return entrySet;
    }

    K keyAt(int index) {
        return key(index);
    }

    V valueAt(int index) {
        return value(index);
    }

    @SuppressWarnings("unchecked")
    private K key(int index) {
        return (K) keys[index];
    }

    @SuppressWarnings("unchecked")
    private V value(int index) {
        return (V) values[index];
    }

    static <K, V> SmallMap<K, V> copyOf(Map<K, V> source) {
        if (source instanceof SmallMap) {
            return new SmallMap<K, V>((SmallMap<K, V>) source);
        }
        return new SmallMap<K, V>(source);
    }
}

/** Insertion-ordered set whose small copies are array copies instead of rehashed entries. */
final class SmallSet<E> extends AbstractSet<E> {

    private static final int LIMIT = 24;

    private Object[] items;
    private int[] hashes;
    private int size;
    private LinkedHashSet<E> delegate;

    SmallSet() {
        items = new Object[0];
        hashes = new int[0];
    }

    SmallSet(SmallSet<E> source) {
        if (source.delegate != null) {
            delegate = new LinkedHashSet<E>(source.delegate);
        } else {
            size = source.size;
            items = Arrays.copyOf(source.items, size);
            hashes = Arrays.copyOf(source.hashes, size);
        }
    }

    private static int hash(Object key) {
        return key == null ? 0 : key.hashCode();
    }

    private int index(Object item) {
        int hash = hash(item);
        for (int i = 0; i < size; i++) {
            if (hashes[i] == hash && Objects.equals(items[i], item)) {
                return i;
            }
        }
        return -1;
    }

    private void convert() {
        LinkedHashSet<E> set = new LinkedHashSet<E>((size * 4) / 3 + 4);
        for (int i = 0; i < size; i++) {
            @SuppressWarnings("unchecked")
            E item = (E) items[i];
            set.add(item);
        }
        delegate = set;
        items = null;
        hashes = null;
        size = 0;
    }

    @Override
    public int size() {
        return delegate != null ? delegate.size() : size;
    }

    @Override
    public boolean isEmpty() {
        return delegate != null ? delegate.isEmpty() : size == 0;
    }

    @Override
    public boolean contains(Object item) {
        if (delegate != null) {
            return delegate.contains(item);
        }
        return index(item) >= 0;
    }

    @Override
    public boolean add(E item) {
        if (delegate != null) {
            return delegate.add(item);
        }
        int hash = hash(item);
        for (int i = 0; i < size; i++) {
            if (hashes[i] == hash && Objects.equals(items[i], item)) {
                return false;
            }
        }
        if (size >= LIMIT) {
            convert();
            return delegate.add(item);
        }
        if (size == items.length) {
            int capacity = size == 0 ? 4 : size * 2;
            items = Arrays.copyOf(items, capacity);
            hashes = Arrays.copyOf(hashes, capacity);
        }
        items[size] = item;
        hashes[size] = hash;
        size++;
        return true;
    }

    @Override
    public boolean remove(Object item) {
        if (delegate != null) {
            return delegate.remove(item);
        }
        int at = index(item);
        if (at < 0) {
            return false;
        }
        int moved = size - at - 1;
        if (moved > 0) {
            System.arraycopy(items, at + 1, items, at, moved);
            System.arraycopy(hashes, at + 1, hashes, at, moved);
        }
        size--;
        items[size] = null;
        return true;
    }

    @Override
    public void clear() {
        if (delegate != null) {
            delegate.clear();
            return;
        }
        Arrays.fill(items, 0, size, null);
        size = 0;
    }

    E itemAt(int index) {
        if (delegate != null) {
            int at = 0;
            for (E item : delegate) {
                if (at++ == index) {
                    return item;
                }
            }
            throw new IndexOutOfBoundsException("index " + index);
        }
        @SuppressWarnings("unchecked")
        E item = (E) items[index];
        return item;
    }

    @Override
    public Iterator<E> iterator() {
        if (delegate != null) {
            return delegate.iterator();
        }
        return new Iterator<E>() {

            private int next = 0;
            private int last = -1;

            @Override
            public boolean hasNext() {
                return next < size;
            }

            @Override
            @SuppressWarnings("unchecked")
            public E next() {
                if (next >= size) {
                    throw new NoSuchElementException();
                }
                last = next++;
                return (E) items[last];
            }

            @Override
            public void remove() {
                if (last < 0) {
                    throw new IllegalStateException();
                }
                SmallSet.this.remove(items[last]);
                next = last;
                last = -1;
            }
        };
    }

    static <E> SmallSet<E> copyOf(Set<E> source) {
        if (source instanceof SmallSet) {
            return new SmallSet<E>((SmallSet<E>) source);
        }
        SmallSet<E> copy = new SmallSet<E>();
        for (E item : source) {
            copy.add(item);
        }
        return copy;
    }
}
