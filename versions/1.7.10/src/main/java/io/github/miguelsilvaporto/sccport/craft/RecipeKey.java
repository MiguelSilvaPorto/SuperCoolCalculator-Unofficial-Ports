package io.github.miguelsilvaporto.sccport.craft;

import java.util.Arrays;

/** Immutable recipe fingerprint key, ordered by unsigned bytes for deterministic files. */
final class RecipeKey implements Comparable<RecipeKey> {

    final byte[] bytes;

    RecipeKey(byte[] bytes) {
        this.bytes = bytes.clone();
    }

    @Override
    public int compareTo(RecipeKey other) {
        return RawInput.compareUnsigned(bytes, other.bytes);
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof RecipeKey && Arrays.equals(bytes, ((RecipeKey) obj).bytes);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(bytes);
    }

    @Override
    public String toString() {
        return RecipeSnapshot.hex(bytes);
    }
}
