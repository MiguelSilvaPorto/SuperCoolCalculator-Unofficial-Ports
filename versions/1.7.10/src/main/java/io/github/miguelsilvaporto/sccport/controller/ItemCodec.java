package io.github.miguelsilvaporto.sccport.controller;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Converts an {@link ItemKey} to a stable text key and back, for NBT saves without a world. */
public interface ItemCodec {

    String encode(ItemKey key);

    ItemKey decode(String encoded);
}
