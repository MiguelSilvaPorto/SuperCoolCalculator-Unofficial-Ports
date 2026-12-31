/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item id helpers for the cradle filter NBT.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import net.minecraft.item.Item;

/** Stable item names for the diet filter in NBT and in action messages. */
public final class CradleItems {

    private CradleItems() {}

    public static String id(Item item) {
        if (item == null) {
            return "";
        }
        try {
            if (Item.itemRegistry != null) {
                String name = Item.itemRegistry.getNameForObject(item);
                if (name != null && !name.isEmpty()) {
                    return name;
                }
            }
        } catch (Throwable ignored) {
            // Headless tests or early lifecycle: fall through to the numeric id.
        }
        int numeric = Item.getIdFromItem(item);
        return numeric > 0 ? "id:" + numeric : "";
    }

    public static Item byId(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        try {
            if (id.startsWith("id:")) {
                int numeric = Integer.parseInt(id.substring(3));
                return numeric > 0 ? Item.getItemById(numeric) : null;
            }
            if (Item.itemRegistry != null) {
                Object found = Item.itemRegistry.getObject(id);
                return found instanceof Item ? (Item) found : null;
            }
        } catch (Throwable ignored) {
            return null;
        }
        return null;
    }
}
