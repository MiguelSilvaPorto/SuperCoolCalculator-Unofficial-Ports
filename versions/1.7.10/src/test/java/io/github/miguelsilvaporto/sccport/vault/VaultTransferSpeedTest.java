package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.ConnectorInventory;
import io.github.miguelsilvaporto.sccport.controller.BatteryPool;
import io.github.miguelsilvaporto.sccport.iface.InterfaceEngine;
import io.github.miguelsilvaporto.sccport.iface.InterfaceStepResult;
import io.github.miguelsilvaporto.sccport.parts.InterfaceNetwork;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkScanner;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageWorld;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;
import io.github.miguelsilvaporto.sccport.transfer.MoveResult;
import io.github.miguelsilvaporto.sccport.transfer.TransferEngine;
import io.github.miguelsilvaporto.sccport.transfer.TransferMode;
import io.github.miguelsilvaporto.sccport.transfer.TransferSettings;
import io.github.miguelsilvaporto.sccport.transfer.TransferStatus;
import io.github.miguelsilvaporto.sccport.transfer.TransferTier;

/** One-pass transfer and interface paths over a vault with many kinds, plus cached network lists. */
class VaultTransferSpeedTest {

    private static final int KINDS = 2000;

    @BeforeAll
    static void mappings() {
        VaultTestSupport.ensureTileMappings();
    }

    private static TileEntityItemVault vaultWithKinds(VaultTestSupport.FakeWorld world) {
        TileEntityItemVault vault = world.putVault(0, 0, 0, VaultKind.ITEM, StorageTier.SINGULARITY);
        vault.setTierHint(StorageTier.SINGULARITY);
        Item item = VaultTestSupport.item(64);
        for (int i = 0; i < KINDS; i++) {
            ItemStack stack = VaultTestSupport.stack(item, 1, i % 1000, "kind", i);
            vault.insertKey(ItemKey.of(stack), 100L, false);
        }
        return vault;
    }

    @Test
    void importingOneStackTakesOnePassWhateverTheNumberOfKinds() {
        VaultTestSupport.FakeWorld world = new VaultTestSupport.FakeWorld();
        TileEntityItemVault vault = vaultWithKinds(world);
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        ConnectorInventory inventory = new ConnectorInventory(
            view.storages()
                .get(0));
        Item fresh = VaultTestSupport.item(64);
        ItemKey key = ItemKey.of(VaultTestSupport.stack(fresh, 1, 0, "new", 1));
        InventoryBasic chest = new InventoryBasic("chest", false, 27);
        chest.setInventorySlotContents(0, VaultTestSupport.stack(fresh, 64, 0, "new", 1));
        TransferSettings settings = new TransferSettings();
        settings.setMode(TransferMode.IMPORT);
        TransferEngine engine = new TransferEngine(settings, TransferTier.SINGULARITY);
        MoveResult result = engine.work(Collections.<IInventory>singletonList(inventory), chest, 0, false);
        assertEquals(TransferStatus.WORKING, result.getStatus());
        assertEquals(64, result.getMoved(), "one work call imports the whole stack");
        assertEquals(null, chest.getStackInSlot(0));
        assertEquals(64L, vault.countOf(key));
    }

    @Test
    void interfaceKeyedPathRefillsInsertsAndCachesTheInventoryList() {
        VaultTestSupport.FakeWorld world = new VaultTestSupport.FakeWorld();
        TileEntityItemVault vault = vaultWithKinds(world);
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        List<IInventory> inventories = InterfaceNetwork.inventories(view);
        assertSame(inventories, InterfaceNetwork.inventories(view), "slot questions must reuse the list");
        ItemStack exact = vault.itemStore()
            .entries()
            .get(42)
            .key()
            .toStack(1);
        ItemKey key = ItemKey.of(exact);
        InterfaceEngine engine = new InterfaceEngine();
        assertTrue(engine.setTemplateExact(0, exact));
        engine.setAmount(0, 64);
        long before = vault.countOf(key);
        InterfaceStepResult step = engine.step(inventories);
        assertFalse(step.hasError());
        assertEquals(64, engine.held(0));
        assertEquals(before - 64L, vault.countOf(key));
        assertEquals(0, step.getSlotReads(), "keyed interface used no slot scan");

        Item fresh = VaultTestSupport.item(64);
        ItemStack input = VaultTestSupport.stack(fresh, 32, 0, "fresh", 7);
        ItemStack remainder = engine.insertExternal(inventories, input, false);
        assertEquals(null, remainder);
        assertEquals(32L, vault.countOf(ItemKey.of(input)));
    }

    private static final class CountingWorld implements StorageWorld {

        final VaultTestSupport.FakeWorld delegate;
        int reads;

        CountingWorld(VaultTestSupport.FakeWorld delegate) {
            this.delegate = delegate;
        }

        @Override
        public boolean isLoaded(int x, int y, int z) {
            return delegate.isLoaded(x, y, z);
        }

        @Override
        public net.minecraft.tileentity.TileEntity getTileEntity(int x, int y, int z) {
            reads++;
            return delegate.getTileEntity(x, y, z);
        }

        @Override
        public Integer getChestType(int x, int y, int z) {
            return delegate.getChestType(x, y, z);
        }

        @Override
        public boolean isNetworkNode(int x, int y, int z) {
            return delegate.isNetworkNode(x, y, z);
        }

        @Override
        public boolean isCable(int x, int y, int z) {
            return delegate.isCable(x, y, z);
        }

        @Override
        public Object worldKey() {
            return delegate.worldKey();
        }

        @Override
        public int dimension() {
            return delegate.dimension();
        }
    }

    @Test
    void batteryListIsBuiltOncePerViewAndWorldNotOncePerMachine() {
        VaultTestSupport.FakeWorld world = new VaultTestSupport.FakeWorld();
        TileEntityEnergyVault energy = world.putVault(0, 0, 0, VaultKind.ENERGY, StorageTier.BASIC);
        world.putVault(1, 0, 0, VaultKind.ITEM, StorageTier.BASIC);
        energy.giveEnergy(1234L, false);
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        CountingWorld counting = new CountingWorld(world);
        VaultStorage.Batteries provider = new VaultStorage.Batteries();
        counting.reads = 0;
        List<BatteryPool.Entry> first = provider.batteries(counting, view, 0);
        assertEquals(1, first.size());
        int readsAfterFirst = counting.reads;
        assertTrue(readsAfterFirst > 0);
        for (int machine = 0; machine < 20; machine++) {
            List<BatteryPool.Entry> again = provider.batteries(counting, view, 0);
            assertSame(first, again);
        }
        assertEquals(readsAfterFirst, counting.reads, "later machines must not scan the network for batteries");
        assertNotNull(
            first.get(0)
                .endpoint());
        assertEquals(
            1234L,
            first.get(0)
                .endpoint()
                .stored());
    }
}
