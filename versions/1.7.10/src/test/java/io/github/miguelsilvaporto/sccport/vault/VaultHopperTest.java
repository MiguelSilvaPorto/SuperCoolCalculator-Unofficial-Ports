package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Random;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityHopper;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;

/** Minecraft's own hopper code against a vault: it raised a copy of the shown stack and the item was gone. */
class VaultHopperTest {

    private final Item[] items = { VaultTestSupport.item(64), VaultTestSupport.item(16), VaultTestSupport.item(1) };

    private static TileEntityItemVault vault(StorageTier tier) {
        TileEntityItemVault vault = new VaultTestSupport.FakeWorld().putVault(0, 0, 0, VaultKind.ITEM, tier);
        vault.setTierHint(tier);
        return vault;
    }

    /** Hands over like a hopper: one item at a time, and what comes back stays in the hopper. */
    private static int push(IInventory target, ItemStack one) {
        ItemStack rest = TileEntityHopper.func_145889_a(target, one, 1);
        return rest == null ? 0 : rest.stackSize;
    }

    @Test
    void everyItemOfAHopperArrives() {
        TileEntityItemVault vault = vault(StorageTier.SINGULARITY);
        for (int i = 0; i < 100; i++) {
            assertEquals(0, push(vault, new ItemStack(items[0], 1)));
            assertEquals(i + 1L, vault.countOf(ItemKey.of(new ItemStack(items[0], 1))));
        }
    }

    @Test
    void mixedHopperTrafficNeverLosesOrDoublesAnItem() {
        for (int seed = 0; seed < 30; seed++) {
            Random random = new Random(seed);
            TileEntityItemVault vault = vault(seed % 2 == 0 ? StorageTier.SINGULARITY : StorageTier.BASIC);
            vault.insertKey(ItemKey.of(new ItemStack(items[0], 1)), seed % 2 == 0 ? 3000000000L : 3900L, false);
            long[] total = { vault.stored(), 0L, 0L };
            for (int step = 0; step < 400; step++) {
                int kind = random.nextInt(items.length);
                if (random.nextInt(4) > 0) {
                    total[kind] += 1 - push(vault, new ItemStack(items[kind], 1));
                } else {
                    int slot = random.nextInt(vault.getSizeInventory());
                    ItemStack taken = vault.decrStackSize(slot, 1);
                    for (int i = 0; taken != null && i < items.length; i++) {
                        if (taken.getItem() == items[i]) {
                            total[i] -= taken.stackSize;
                        }
                    }
                }
                for (int i = 0; i < items.length; i++) {
                    assertEquals(total[i], vault.countOf(ItemKey.of(new ItemStack(items[i], 1))), "seed " + seed);
                }
            }
        }
    }

    @Test
    void aPipeThatWritesAStackBackChangesOnlyTheDifference() {
        TileEntityItemVault vault = vault(StorageTier.SINGULARITY);
        ItemKey key = ItemKey.of(new ItemStack(items[0], 1));
        vault.insertKey(key, 5000000000L, false);
        ItemStack shown = vault.getStackInSlot(0);
        shown.stackSize -= 64;
        vault.setInventorySlotContents(0, shown);
        assertEquals(4999999936L, vault.countOf(key));
        assertNull(vault.getStackInSlot(1));
        vault.setInventorySlotContents(1, new ItemStack(items[0], 64));
        assertEquals(5000000000L, vault.countOf(key), "the empty slot takes a kind that is there already");
    }
}
