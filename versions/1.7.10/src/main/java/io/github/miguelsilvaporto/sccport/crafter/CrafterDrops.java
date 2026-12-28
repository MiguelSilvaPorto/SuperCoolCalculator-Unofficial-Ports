package io.github.miguelsilvaporto.sccport.crafter;

import java.util.Map;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.parts.WrenchDrops;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Last-resort drop of items a failed rollback could not put back into storage (never voided). */
public final class CrafterDrops {

    private CrafterDrops() {}

    public static void dropAt(World world, int x, int y, int z, Map<ItemKey, Long> items) {
        if (world == null || world.isRemote || items == null || items.isEmpty()) {
            return;
        }
        for (Map.Entry<ItemKey, Long> entry : items.entrySet()) {
            ItemKey key = entry.getKey();
            Long value = entry.getValue();
            if (key == null || value == null || value.longValue() <= 0L) {
                continue;
            }
            long remaining = value.longValue();
            ItemStack probe = key.toStack(1);
            int maxStack = Math.max(1, probe.getMaxStackSize());
            while (remaining > 0L) {
                int size = (int) Math.min(maxStack, remaining);
                remaining -= size;
                ItemStack stack = key.toStack(size);
                if (WrenchDrops.record(stack)) {
                    continue;
                }
                EntityItem entity = new EntityItem(world, x + 0.5D, y + 1.0D, z + 0.5D, stack);
                entity.delayBeforeCanPickup = 10;
                world.spawnEntityInWorld(entity);
            }
        }
    }
}
