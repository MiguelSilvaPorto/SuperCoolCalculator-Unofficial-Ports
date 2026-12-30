package io.github.miguelsilvaporto.sccport.gear;

import java.util.Iterator;
import java.util.List;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/**
 * Network Link module of the drill, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * GearEvents.onDrops network branch. Drops go into the linked network; whatever does not fit
 * stays in the drop list for the player.
 */
public final class GearNetworkDrops {

    private GearNetworkDrops() {}

    /** Inserts as many drops as fit; returns the number of items moved. */
    public static int insertInto(ItemStore store, List<ItemStack> drops) {
        if (store == null || drops == null || drops.isEmpty()) {
            return 0;
        }
        if (store instanceof NetworkView) {
            NetworkView view = (NetworkView) store;
            view.keepFresh(store);
            if (view.isDiscovering() && !view.readMissing()) {
                return 0;
            }
        }
        int moved = 0;
        Iterator<ItemStack> iterator = drops.iterator();
        while (iterator.hasNext()) {
            ItemStack drop = iterator.next();
            if (drop == null || drop.stackSize <= 0) {
                iterator.remove();
                continue;
            }
            int before = drop.stackSize;
            ItemStack remainder;
            try {
                remainder = store.insert(drop.copy(), false);
            } catch (Throwable ignored) {
                // A foreign storage must not eat the drop or crash the server.
                continue;
            }
            int left = remainder == null ? 0 : Math.max(0, Math.min(before, remainder.stackSize));
            int accepted = before - left;
            if (accepted > 0) {
                moved += accepted;
            }
            if (left <= 0) {
                iterator.remove();
            } else {
                drop.stackSize = left;
            }
        }
        return moved;
    }
}
