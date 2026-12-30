package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.ItemFilter;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkScanner;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageAccess;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;

class VaultNetworkTest {

    private static final class TestChest extends TileEntity implements IInventory {

        private final ItemStack[] slots = new ItemStack[27];

        int totalItems() {
            int total = 0;
            for (ItemStack stack : slots) {
                if (stack != null) {
                    total += stack.stackSize;
                }
            }
            return total;
        }

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slots[slot] == null ? null : slots[slot].copy();
        }

        @Override
        public ItemStack decrStackSize(int slot, int count) {
            ItemStack stack = slots[slot];
            if (stack == null || count <= 0) {
                return null;
            }
            int take = Math.min(count, stack.stackSize);
            ItemStack out = stack.copy();
            out.stackSize = take;
            stack.stackSize -= take;
            if (stack.stackSize <= 0) {
                slots[slot] = null;
            }
            return out;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return getStackInSlot(slot);
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            slots[slot] = stack == null || stack.stackSize <= 0 ? null : stack.copy();
        }

        @Override
        public String getInventoryName() {
            return "test";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return 64;
        }

        @Override
        public void markDirty() {}

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return true;
        }
    }

    private Item itemA;
    private Item itemB;

    @BeforeAll
    static void mappings() {
        VaultTestSupport.ensureTileMappings();
    }

    @BeforeEach
    void setUp() {
        itemA = VaultTestSupport.item(64);
        itemB = VaultTestSupport.item(64);
    }

    @Test
    void allVaultBlocksAreNetworkBlocks() {
        for (BlockVaultStorage block : VaultStorage.blocks()) {
            assertTrue(NetworkBlocks.isNetworkBlock(block), block.getUnlocalizedName());
        }
        assertFalse(
            NetworkBlocks.isNetworkBlock(new net.minecraft.block.Block(net.minecraft.block.material.Material.rock) {}));
    }

    @Test
    void vaultItemBlockOnCableIsFoundAndWorksThroughNetworkView() {
        VaultTestSupport.FakeWorld world = new VaultTestSupport.FakeWorld();
        world.putCable(0, 0, 0);
        TileEntityItemVault vault = world.putVault(1, 0, 0, VaultKind.ITEM, StorageTier.BASIC);
        vault.setTierHint(StorageTier.BASIC);
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(2, view.nodeCount());
        assertEquals(
            1,
            view.storages()
                .size());
        ConnectorRef ref = view.storages()
            .get(0);
        assertTrue(ref.targetsSelf());
        assertEquals(1, ref.x());
        assertEquals(1, ref.targetX());
        assertEquals(0, ref.targetY());
        assertEquals(0, ref.targetZ());
        assertEquals(
            1,
            view.counted()
                .size());

        ItemStack stone = VaultTestSupport.stack(itemA, 64);
        assertNull(view.insert(stone, false));
        assertEquals(64L, vault.countOf(ItemKey.of(stone)));
        assertEquals(
            1,
            view.list()
                .size());
        assertEquals(
            Long.valueOf(64L),
            view.list()
                .get(ItemKey.of(stone)));
        ItemStack taken = view.extract(ItemKey.of(stone), 20, false);
        assertNotNull(taken);
        assertEquals(20, taken.stackSize);
        assertEquals(44L, vault.countOf(ItemKey.of(stone)));
        assertEquals(44L, vault.stored());
    }

    @Test
    void vaultWindowDrainWaitsForTheFirstReadingBeforeMovingAnything() {
        VaultTestSupport.FakeWorld world = new VaultTestSupport.FakeWorld();
        TileEntityItemVault vault = world.putVault(0, 1, 0, VaultKind.ITEM, StorageTier.SINGULARITY);
        vault.setTierHint(StorageTier.SINGULARITY);
        ItemKey key = ItemKey.of(VaultTestSupport.stack(itemA, 1));
        vault.itemStore()
            .insertKey(key, 7L, false);
        List<TestChest> chests = new ArrayList<TestChest>();
        Block chestBlock = new Block(Material.rock) {};
        for (int i = 0; i < 256; i++) {
            world.putCable(i, 0, 0);
            world.putBlock(i, 0, 1, new BlockStorageConnector(), new TileEntityStorageConnector(3));
            world.setMetadata(i, 0, 1, 3);
            TestChest chest = new TestChest();
            chests.add(chest);
            world.putBlock(i, 0, 2, chestBlock, chest);
        }
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(
            257,
            view.storages()
                .size());
        ConnectorRef ref = null;
        for (ConnectorRef each : view.storages()) {
            if (each.targetsSelf()) {
                ref = each;
                break;
            }
        }
        assertNotNull(ref, "the vault is its own connector");
        view.advanceRefresh(0L);
        assertTrue(view.isDiscovering(), "the first turn only read part of the 256 chests");

        long moved = VaultDrain.drainItems(null, vault, view, ref);
        assertEquals(0L, moved, "the window may not drain into a half-read network");
        assertEquals(
            7L,
            vault.itemStore()
                .countOf(key));
        int stored = 0;
        for (TestChest chest : chests) {
            stored += chest.totalItems();
        }
        assertEquals(0, stored, "no target chest was written while the network was still being read");
    }

    @Test
    void adjacentVaultBlocksJoinWithoutConnectorAndRespectPriorityFlowAndFilter() {
        VaultTestSupport.FakeWorld world = new VaultTestSupport.FakeWorld();
        TileEntityItemVault first = world.putVault(0, 0, 0, VaultKind.ITEM, StorageTier.BASIC);
        TileEntityItemVault second = world.putVault(1, 0, 0, VaultKind.ITEM, StorageTier.RED_DWARF);
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(2, view.nodeCount());
        assertEquals(
            2,
            view.storages()
                .size());

        second.state()
            .setPriority(10);
        first.state()
            .setPriority(0);
        NetworkView sorted = NetworkScanner.scan(world, 0, 0, 0);
        assertSame(
            second.state(),
            sorted.storages()
                .get(0)
                .state());

        ItemStack stackA = VaultTestSupport.stack(itemA, 32);
        assertNull(sorted.insert(stackA, false));
        assertEquals(32L, second.countOf(ItemKey.of(stackA)));
        assertEquals(0L, first.countOf(ItemKey.of(stackA)));

        // Flow IMPORT means the network takes but never writes; insert falls through to the other block.
        second.state()
            .setFlow(ConnectorState.Flow.IMPORT);
        NetworkView importer = NetworkScanner.scan(world, 0, 0, 0);
        assertNull(importer.insert(VaultTestSupport.stack(itemA, 16), false));
        assertEquals(32L, second.countOf(ItemKey.of(stackA)));
        assertEquals(16L, first.countOf(ItemKey.of(stackA)));

        // Whitelist filter on the only writable block rejects the other item.
        first.state()
            .filter()
            .set(0, ItemFilter.itemEntry(itemA));
        NetworkView filtered = NetworkScanner.scan(world, 0, 0, 0);
        ItemStack dirt = VaultTestSupport.stack(itemB, 5);
        ItemStack remainder = filtered.insert(dirt, false);
        assertNotNull(remainder);
        assertEquals(5, remainder.stackSize);
        assertEquals(0L, first.countOf(ItemKey.of(dirt)));
        assertNull(filtered.insert(VaultTestSupport.stack(itemA, 4), false));
        assertEquals(20L, first.countOf(ItemKey.of(stackA)));
    }

    @Test
    void storageAccessSeesVaultBulkStorageWithLongCounts() {
        VaultTestSupport.FakeWorld world = new VaultTestSupport.FakeWorld();
        TileEntityItemVault vault = world.putVault(0, 0, 0, VaultKind.ITEM, StorageTier.BASIC);
        vault.insertKey(ItemKey.of(VaultTestSupport.stack(itemA, 1)), 1234L, false);
        StorageAccess.Storage storage = StorageAccess.at(world, 0, 0, 0, 0);
        assertNotNull(storage);
        assertEquals(4000L, storage.capacity());
        assertEquals(
            Long.valueOf(1234L),
            storage.list()
                .get(ItemKey.of(VaultTestSupport.stack(itemA, 1))));
        assertEquals(1234L, storage.count(ItemKey.of(VaultTestSupport.stack(itemA, 1))));
        ItemStack left = storage.insert(VaultTestSupport.stack(itemA, 5000), false);
        assertNotNull(left);
        assertEquals(2234, left.stackSize);
        assertEquals(4000L, vault.stored());
    }

    @Test
    void drainMovesEverythingThatFitsAndKeepsRestWithoutDuplication() {
        VaultTestSupport.FakeWorld world = new VaultTestSupport.FakeWorld();
        TileEntityItemVault source = world.putVault(0, 0, 0, VaultKind.ITEM, StorageTier.RED_DWARF);
        TileEntityItemVault target = world.putVault(1, 0, 0, VaultKind.ITEM, StorageTier.BASIC);
        ItemStack stack = VaultTestSupport.stack(itemA, 1);
        source.insertKey(ItemKey.of(stack), 5000L, false);
        source.state()
            .setFlow(ConnectorState.Flow.EXPORT);
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        ConnectorRef ref = source.connectorRef(world, 0, 0, 0);
        long moved = VaultDrain.drainItems(null, source, view, ref);
        assertEquals(4000L, moved);
        assertEquals(1000L, source.stored(), "what did not fit stays in the source");
        assertEquals(4000L, target.stored());
        assertEquals(
            ConnectorState.Flow.EXPORT,
            ref.state()
                .flow(),
            "temporary flow change is restored");
        assertEquals(5000L, source.stored() + target.stored(), "nothing lost or duplicated");
    }

    @Test
    void drainItemsIgnoresAnotherConnectorFacingTheSameVault() {
        VaultTestSupport.FakeWorld world = new VaultTestSupport.FakeWorld();
        TileEntityItemVault source = world.putVault(0, 0, 0, VaultKind.ITEM, StorageTier.RED_DWARF);
        TileEntityCable cable = world.putCable(1, 0, 0);
        ConnectorState external = cable.addPart(ForgeDirection.WEST.ordinal(), new ConnectorState());
        assertNotNull(external);
        TileEntityItemVault target = world.putVault(2, 0, 0, VaultKind.ITEM, StorageTier.BASIC);
        ItemStack stack = VaultTestSupport.stack(itemA, 1);
        source.insertKey(ItemKey.of(stack), 2000L, false);
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(
            3,
            view.storages()
                .size());
        ConnectorRef ref = source.connectorRef(world, 0, 0, 0);
        assertEquals(2000L, VaultDrain.drainItems(null, source, view, ref));
        assertEquals(0L, source.stored(), "the external panel must not put items back into the source");
        assertEquals(2000L, target.stored());
        assertEquals(ConnectorState.Flow.BOTH, external.flow(), "the external panel flow is restored");
    }

    @Test
    void drainFluidsAndEnergyMovesContentsToOtherVaultBlocks() {
        VaultTestSupport.FakeWorld fluidWorld = new VaultTestSupport.FakeWorld();
        fluidWorld.putBlock(
            0,
            0,
            0,
            VaultStorage.block(VaultKind.FLUID, StorageTier.RED_DWARF),
            new TileEntityFluidVault(StorageTier.RED_DWARF, VaultTestFluids.FACTORY));
        fluidWorld.putBlock(
            1,
            0,
            0,
            VaultStorage.block(VaultKind.FLUID, StorageTier.BASIC),
            new TileEntityFluidVault(StorageTier.BASIC, VaultTestFluids.FACTORY));
        TileEntityFluidVault fluidSource = (TileEntityFluidVault) fluidWorld.getTileEntity(0, 0, 0);
        TileEntityFluidVault fluidTarget = (TileEntityFluidVault) fluidWorld.getTileEntity(1, 0, 0);
        FluidStack water = VaultTestFluids.stack(VaultTestFluids.WATER, 10000, null);
        assertEquals(10000, fluidSource.fill(net.minecraftforge.common.util.ForgeDirection.UNKNOWN, water, true));
        NetworkView fluidView = NetworkScanner.scan(fluidWorld, 0, 0, 0);
        ConnectorRef fluidRef = fluidSource.connectorRef(fluidWorld, 0, 0, 0);
        long movedFluid = VaultDrain.drainFluids(fluidSource, fluidView, fluidRef, VaultTestFluids.FACTORY);
        assertEquals(10000L, movedFluid);
        assertEquals(0L, fluidSource.totalAmount());
        assertEquals(10000L, fluidTarget.totalAmount());
        assertEquals(
            ConnectorState.Flow.BOTH,
            fluidRef.state()
                .flow());

        VaultTestSupport.FakeWorld energyWorld = new VaultTestSupport.FakeWorld();
        TileEntityEnergyVault energySource = energyWorld.putVault(0, 0, 0, VaultKind.ENERGY, StorageTier.BASIC);
        TileEntityEnergyVault energyTarget = energyWorld.putVault(1, 0, 0, VaultKind.ENERGY, StorageTier.RED_DWARF);
        energySource.giveEnergy(500000L, false);
        NetworkView energyView = NetworkScanner.scan(energyWorld, 0, 0, 0);
        ConnectorRef energyRef = energySource.connectorRef(energyWorld, 0, 0, 0);
        long movedEnergy = VaultDrain.drainEnergy(energySource, energyView, energyRef);
        assertEquals(500000L, movedEnergy);
        assertEquals(0L, energySource.storedExact());
        assertEquals(500000L, energyTarget.storedExact());
        assertEquals(
            ConnectorState.Flow.BOTH,
            energyRef.state()
                .flow());
    }

    @Test
    void aConnectorOnAVaultCountsItOnce() {
        VaultTestSupport.FakeWorld world = new VaultTestSupport.FakeWorld();
        TileEntityItemVault vault = world.putVault(0, 0, 0, VaultKind.ITEM, StorageTier.RED_DWARF);
        TileEntityCable cable = world.putCable(1, 0, 0);
        assertNotNull(cable.addPart(ForgeDirection.WEST.ordinal(), new ConnectorState()));
        NetworkView view = NetworkScanner.scan(world, 1, 0, 0);
        assertEquals(null, view.insert(VaultTestSupport.stack(itemA, 40), false));
        ItemKey key = ItemKey.of(VaultTestSupport.stack(itemA, 1));
        assertEquals(40L, vault.stored());
        assertEquals(40L, view.count(key), "count");
        assertEquals(
            Long.valueOf(40L),
            view.list()
                .get(key),
            "list");
        assertEquals(10, view.extract(key, 10, false).stackSize);
        assertEquals(30L, view.count(key), "count after taking");
    }
}
