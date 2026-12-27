/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pinned item order and limits adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files client/PinStore.java and client/screen/PinRow.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Pinned storage items of the terminal, in the order of the original PinStore: the newest pin is
 * added at the end, at most 18 are kept and the oldest is dropped first. The row shows the last
 * {@code columns} items, as the original PinRow does.
 */
public final class TerminalPins {

    public static final int MAX = 18;

    /** Persistent text encoding of an item identity. */
    public interface KeyCodec {

        String encode(ItemKey key);

        ItemKey decode(String encoded);
    }

    public static final KeyCodec REGISTRY = new KeyCodec() {

        @Override
        public String encode(ItemKey key) {
            return TerminalItemCodec.encodeKey(key);
        }

        @Override
        public ItemKey decode(String encoded) {
            return TerminalItemCodec.decodeKey(encoded);
        }
    };

    private final KeyCodec codec;
    private final List<String> encoded = new ArrayList<String>();

    public TerminalPins() {
        this(REGISTRY);
    }

    public TerminalPins(KeyCodec codec) {
        if (codec == null) {
            throw new IllegalArgumentException("codec");
        }
        this.codec = codec;
    }

    /** Replaces the stored ids, keeping their order, without duplicates and at most 18. */
    public void setEncoded(List<String> values) {
        encoded.clear();
        if (values == null) {
            return;
        }
        Set<String> seen = new LinkedHashSet<String>();
        for (String value : values) {
            if (value == null) {
                continue;
            }
            String trimmed = value.trim();
            if (!trimmed.isEmpty() && seen.add(trimmed)) {
                encoded.add(trimmed);
            }
        }
        while (encoded.size() > MAX) {
            encoded.remove(encoded.size() - 1);
        }
    }

    public List<String> getEncoded() {
        return new ArrayList<String>(encoded);
    }

    public boolean contains(ItemKey key) {
        if (key == null) {
            return false;
        }
        String value = codec.encode(key);
        return value != null && !value.isEmpty() && encoded.contains(value);
    }

    /** Adds the key at the end or removes it when already pinned; returns whether it is pinned now. */
    public boolean toggle(ItemKey key) {
        if (key == null) {
            return false;
        }
        String value = codec.encode(key);
        if (value == null || value.isEmpty()) {
            return false;
        }
        if (encoded.remove(value)) {
            return false;
        }
        encoded.add(value);
        while (encoded.size() > MAX) {
            encoded.remove(0);
        }
        return true;
    }

    public boolean remove(ItemKey key) {
        if (key == null) {
            return false;
        }
        String value = codec.encode(key);
        return value != null && !value.isEmpty() && encoded.remove(value);
    }

    /** All decodable pinned keys in stored order, without doubles or unusable entries. */
    public List<ItemKey> decoded() {
        List<ItemKey> result = new ArrayList<ItemKey>();
        for (String value : encoded) {
            ItemKey key = codec.decode(value);
            if (key != null && !result.contains(key)) {
                result.add(key);
            }
        }
        return result;
    }

    /** The pinned row view: the last {@code columns} decodable entries, at least one column. */
    public List<ItemKey> view(int columns) {
        return lastColumns(decoded(), columns);
    }

    /** The last {@code columns} of the given visible keys, at least one column. */
    public static List<ItemKey> lastColumns(List<ItemKey> keys, int columns) {
        List<ItemKey> all = keys == null ? Collections.<ItemKey>emptyList() : keys;
        int width = Math.max(1, columns);
        if (all.size() <= width) {
            return new ArrayList<ItemKey>(all);
        }
        return new ArrayList<ItemKey>(all.subList(all.size() - width, all.size()));
    }
}
