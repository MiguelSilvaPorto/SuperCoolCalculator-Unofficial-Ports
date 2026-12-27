package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.Random;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.ConnectorInventory;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkScanner;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;
import io.github.miguelsilvaporto.sccport.transfer.MoveResult;
import io.github.miguelsilvaporto.sccport.transfer.TransferEngine;
import io.github.miguelsilvaporto.sccport.transfer.TransferMode;
import io.github.miguelsilvaporto.sccport.transfer.TransferSettings;
import io.github.miguelsilvaporto.sccport.transfer.TransferStatus;
import io.github.miguelsilvaporto.sccport.transfer.TransferTier;

/**
 * A vault has one slot for each kind and drops a slot with its last item. The Transfer Calculator wrote planned slot
 * contents back by number and so deleted whole kinds, and everything above the range of an int.
 */
class VaultTransferLossTest {

    private final Item[] items = { VaultTestSupport.item(64), VaultTestSupport.item(64), VaultTestSupport.item(16),
        VaultTestSupport.item(64) };
    private final InventoryBasic chest = new InventoryBasic("chest", false, 27);
    private VaultItemStore store;
    private IInventory network;

    private void vault(StorageTier tier, long... counts) {
        NetworkCache.clear();
        VaultTestSupport.FakeWorld world = new VaultTestSupport.FakeWorld();
        TileEntityItemVault vault = world.putVault(0, 0, 0, VaultKind.ITEM, tier);
        vault.setTierHint(tier);
        store = vault.itemStore();
        for (int i = 0; i < counts.length; i++) {
            store.insertKey(key(i), counts[i], false);
        }
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(
            1,
            view.storages()
                .size());
        network = new ConnectorInventory(
            view.storages()
                .get(0));
    }

    private ItemKey key(int item) {
        return ItemKey.of(new ItemStack(items[item], 1));
    }

    private long inChest(int item) {
        long total = 0L;
        for (int slot = 0; slot < chest.getSizeInventory(); slot++) {
            ItemStack stack = chest.getStackInSlot(slot);
            if (stack != null && stack.getItem() == items[item]) {
                total += stack.stackSize;
            }
        }
        return total;
    }

    private TransferEngine engine(TransferMode mode, int... exported) {
        TransferSettings settings = new TransferSettings();
        settings.setMode(mode);
        for (int i = 0; i < exported.length; i++) {
            settings.exportList()
                .setFilter(i, new ItemStack(items[exported[i]], 1));
        }
        return new TransferEngine(settings, TransferTier.SINGULARITY);
    }

    private MoveResult work(TransferEngine engine, IInventory container) {
        return engine.work(Collections.singletonList(network), container, 0, false);
    }

    @Test
    void takingTheLastOfAKindKeepsItAndEveryKindBehindIt() {
        vault(StorageTier.SINGULARITY, 10L, 20L, 1000L, 5000L);
        TransferEngine engine = engine(TransferMode.EXPORT, 0, 1);
        for (int pass = 0; pass < 6; pass++) {
            assertTrue(work(engine, chest).getStatus() != TransferStatus.ERROR, "pass " + pass);
        }
        assertEquals(10L, inChest(0));
        assertEquals(20L, inChest(1));
        assertEquals(0L, store.countOf(key(0)));
        assertEquals(1000L, store.countOf(key(2)));
        assertEquals(5000L, store.countOf(key(3)));
    }

    @Test
    void billionsOfOneItemStayBillions() {
        vault(StorageTier.SINGULARITY, 5000000000L);
        work(engine(TransferMode.EXPORT, 0), chest);
        assertTrue(inChest(0) > 0L);
        assertEquals(5000000000L, store.countOf(key(0)) + inChest(0));

        long before = store.countOf(key(0));
        long loose = inChest(0);
        assertEquals(TransferStatus.WORKING, work(engine(TransferMode.IMPORT), chest).getStatus());
        assertTrue(store.countOf(key(0)) > before, "a pile above the range of an int can still grow");
        assertEquals(before + loose, store.countOf(key(0)) + inChest(0));
    }

    @Test
    void containerThatFailsGivesEverythingBack() {
        vault(StorageTier.SINGULARITY, 10L, 20L, 5000000000L);
        IInventory broken = new InventoryBasic("broken", false, 27) {

            @Override
            public void setInventorySlotContents(int slot, ItemStack stack) {
                if (stack != null) {
                    throw new IllegalStateException("no");
                }
            }
        };
        assertEquals(TransferStatus.ERROR, work(engine(TransferMode.EXPORT, 0, 1, 2), broken).getStatus());
        assertEquals(10L, store.countOf(key(0)));
        assertEquals(20L, store.countOf(key(1)));
        assertEquals(5000000000L, store.countOf(key(2)));
    }

    @Test
    void nothingIsLostOrDoubledInRandomTraffic() {
        for (int seed = 0; seed < 60; seed++) {
            Random random = new Random(seed);
            for (int slot = 0; slot < chest.getSizeInventory(); slot++) {
                chest.setInventorySlotContents(slot, null);
            }
            // A small vault too: there the last places before it is full matter.
            vault(
                seed % 2 == 0 ? StorageTier.SINGULARITY : StorageTier.BASIC,
                random.nextInt(40),
                random.nextInt(200),
                random.nextInt(30),
                seed % 2 == 0 ? 3000000000L : 3700L);
            long[] total = new long[items.length];
            for (int i = 0; i < items.length; i++) {
                total[i] = store.countOf(key(i));
            }
            TransferEngine[] engines = { engine(TransferMode.EXPORT, 0, 2), engine(TransferMode.IMPORT),
                engine(TransferMode.BOTH, 1, 3), engine(TransferMode.EXPORT, 3, 1, 0) };
            for (int step = 0; step < 80; step++) {
                if (random.nextInt(3) == 0) {
                    int slot = random.nextInt(chest.getSizeInventory());
                    if (chest.getStackInSlot(slot) == null) {
                        int item = random.nextInt(items.length);
                        int count = 1 + random.nextInt(items[item].getItemStackLimit());
                        chest.setInventorySlotContents(slot, new ItemStack(items[item], count));
                        total[item] += count;
                    }
                }
                work(engines[random.nextInt(engines.length)], chest);
                for (int i = 0; i < items.length; i++) {
                    assertEquals(
                        total[i],
                        store.countOf(key(i)) + inChest(i),
                        "seed " + seed + " step " + step + " item " + i);
                }
            }
        }
    }
}
