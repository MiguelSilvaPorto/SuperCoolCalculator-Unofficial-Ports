package io.github.miguelsilvaporto.sccport.controller;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Registry-name item codec for NBT. Upgrade stones carry no NBT in SCC, so name and damage are
 * enough; anything with other NBT still stores its name/damage.
 */
public final class RegistryItemCodec implements ItemCodec {

    public static final RegistryItemCodec INSTANCE = new RegistryItemCodec();

    @Override
    public String encode(ItemKey key) {
        if (key == null || key.getItem() == null) {
            return "";
        }
        String name;
        try {
            name = Item.itemRegistry.getNameForObject(key.getItem());
        } catch (Throwable ignored) {
            name = null;
        }
        if (name == null || name.isEmpty()) {
            return "";
        }
        return name + "|" + key.getDamage();
    }

    @Override
    public ItemKey decode(String encoded) {
        if (encoded == null || encoded.isEmpty()) {
            return null;
        }
        int split = encoded.lastIndexOf('|');
        if (split <= 0) {
            return null;
        }
        String name = encoded.substring(0, split);
        int damage;
        try {
            damage = Integer.parseInt(encoded.substring(split + 1));
        } catch (NumberFormatException exception) {
            return null;
        }
        Object object;
        try {
            object = Item.itemRegistry.getObject(name);
        } catch (Throwable ignored) {
            object = null;
        }
        if (!(object instanceof Item)) {
            return null;
        }
        return ItemKey.of(new ItemStack((Item) object, 1, damage));
    }
}
