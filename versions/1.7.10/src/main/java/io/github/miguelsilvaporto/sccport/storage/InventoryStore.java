package io.github.miguelsilvaporto.sccport.storage;

import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

/** {@link ItemStore} over plain inventories, such as the pockets of a player. */
public final class InventoryStore implements ItemStore {

    private final List<IInventory> inventories;

    public InventoryStore(List<IInventory> inventories) {
        this.inventories = inventories;
    }

    @Override
    public Map<ItemKey, Long> list() {
        return StorageLogic.list(inventories);
    }

    @Override
    public long count(ItemKey key) {
        Long amount = list().get(key);
        return amount == null ? 0L : amount.longValue();
    }

    @Override
    public ItemStack insert(ItemStack input, boolean simulate) {
        return StorageLogic.insert(inventories, input, simulate);
    }

    @Override
    public ItemStack extract(ItemKey key, int amount, boolean simulate) {
        ItemStack prototype = key == null || amount <= 0 ? null : key.toStack(1);
        if (prototype == null) {
            return null;
        }
        long taken = StorageLogic.extractBulk(inventories, prototype, amount, simulate);
        return taken <= 0L ? null : key.toStack((int) taken);
    }
}
