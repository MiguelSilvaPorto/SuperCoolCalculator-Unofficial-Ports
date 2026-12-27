package io.github.miguelsilvaporto.sccport.storage;

import java.util.Iterator;
import java.util.NoSuchElementException;

/** Iterates over slot indexes 0..count-1 without allocating a list. */
final class SlotRange implements Iterable<Integer> {

    private final int count;

    SlotRange(int count) {
        this.count = count;
    }

    @Override
    public Iterator<Integer> iterator() {
        return new Iterator<Integer>() {

            private int next = 0;

            @Override
            public boolean hasNext() {
                return next < count;
            }

            @Override
            public Integer next() {
                if (!hasNext()) {
                    throw new NoSuchElementException();
                }
                return Integer.valueOf(next++);
            }

            @Override
            public void remove() {
                throw new UnsupportedOperationException();
            }
        };
    }
}
