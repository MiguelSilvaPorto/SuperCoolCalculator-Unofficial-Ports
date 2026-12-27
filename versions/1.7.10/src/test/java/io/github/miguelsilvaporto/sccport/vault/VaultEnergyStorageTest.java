package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.BatteryPool;
import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;
import io.github.miguelsilvaporto.sccport.controller.EnergyPolicy;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.NetworkScanner;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;

class VaultEnergyStorageTest {

    @BeforeAll
    static void mappings() {
        VaultTestSupport.ensureTileMappings();
    }

    @Test
    void storeFollowsOriginalGiveTakeAndIntegerGetters() {
        VaultEnergyStore store = new VaultEnergyStore(1000000L, null);
        assertEquals(1000000L, store.give(2000000L, true));
        assertEquals(0L, store.storedExact());
        assertEquals(1000000L, store.give(2000000L, false));
        assertEquals(1000000L, store.storedExact());
        assertEquals(0L, store.room());
        assertEquals(0L, store.give(1L, false));
        assertEquals(500000L, store.take(500000L, true));
        assertEquals(1000000L, store.storedExact());
        assertEquals(500000L, store.take(500000L, false));
        assertEquals(500000L, store.storedExact());
        assertEquals(500000L, store.take(2000000L, false));
        assertEquals(0L, store.storedExact());
        assertEquals(100, store.receiveEnergy(100, false));
        assertEquals(200, store.receiveEnergy(200, false));
        assertEquals(100, store.extractEnergy(100, true));
        assertEquals(300, store.storedExact());
        assertEquals(100, store.extractEnergy(100, false));
        assertEquals(200, store.storedExact());
        assertEquals(200, store.getEnergyStored());
        assertEquals(1000000, store.getMaxEnergyStored());
        assertTrue(store.canReceive());
        assertTrue(store.canExtract());
        assertFalse(store.unlimited());
        assertEquals(999800L, store.give(1000400L, false));
        assertEquals(1000000L, store.storedExact());

        VaultEnergyStore savedStore = new VaultEnergyStore(2000000L, null);
        assertEquals(1000400L, savedStore.give(1000400L, false));
        NBTTagCompound saved = new NBTTagCompound();
        savedStore.save(saved);
        assertEquals(1000400L, saved.getLong("fe"));
        VaultEnergyStore loaded = new VaultEnergyStore(2000000L, null);
        loaded.load(saved);
        assertEquals(1000400L, loaded.storedExact());
        NBTTagCompound negative = new NBTTagCompound();
        negative.setLong("fe", -5L);
        loaded.load(negative);
        assertEquals(0L, loaded.storedExact());
    }

    @Test
    void singularityIsUnlimitedAndDoesNotOverflowLongs() {
        VaultEnergyStore store = new VaultEnergyStore(-1L, null);
        assertTrue(store.unlimited());
        assertEquals(Long.MAX_VALUE, store.capacityExact());
        assertEquals(Integer.MAX_VALUE, store.getMaxEnergyStored());
        assertEquals(Long.MAX_VALUE, store.give(Long.MAX_VALUE, true));
        assertEquals(0L, store.storedExact());
        long accepted = store.give(Long.MAX_VALUE - 5L, false);
        assertEquals(Long.MAX_VALUE - 5L, accepted);
        assertEquals(5L, store.give(100L, false));
        assertEquals(Long.MAX_VALUE, store.storedExact());
        assertEquals(0L, store.give(1L, false));
        assertEquals(10L, store.take(10L, false));
        assertEquals(Long.MAX_VALUE - 10L, store.storedExact());
        // Exact original getEnergyStored rule for capacities above int range: the room is 10, so
        // the int getter reports Integer.MAX_VALUE - 10 rather than the 1073741823 cap.
        assertEquals(Integer.MAX_VALUE - 10, store.getEnergyStored());
        store.take(Long.MAX_VALUE, false);
        assertEquals(0L, store.storedExact());
        assertEquals(0, store.getEnergyStored());
    }

    @Test
    void energyTileIsRfOneToOneAndSavesWithoutPuttingStoreInPacket() {
        TileEntityEnergyVault tile = new TileEntityEnergyVault(StorageTier.BASIC);
        tile.xCoord = 4;
        tile.yCoord = 5;
        tile.zCoord = 6;
        assertEquals(5000, tile.receiveEnergy(5000, true));
        assertEquals(0L, tile.storedExact());
        assertEquals(5000, tile.receiveEnergy(5000, false));
        assertEquals(5000L, tile.storedExact());
        assertEquals(2000, tile.extractEnergy(2000, false));
        assertEquals(3000L, tile.storedExact());
        assertEquals(1000, tile.receiveEnergy(ForgeDirection.UP, 1000, true));
        assertEquals(1000, tile.receiveEnergy(ForgeDirection.DOWN, 1000, false));
        assertEquals(1000, tile.extractEnergy(ForgeDirection.NORTH, 1000, false));
        assertEquals(3000L, tile.storedExact());
        assertTrue(tile.canConnectEnergy(ForgeDirection.UP));
        assertEquals(tile.getEnergyStored(), tile.getEnergyStored(ForgeDirection.UP));
        assertEquals(tile.getMaxEnergyStored(), tile.getMaxEnergyStored(ForgeDirection.DOWN));
        assertEquals(3000, tile.getEnergyStored());
        assertEquals(1000000, tile.getMaxEnergyStored());
        assertEquals(1000000L, tile.fillTotal());
        assertEquals(3000L, tile.fillUsed());
        tile.afterStoreLoaded();

        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);
        assertTrue(tag.hasKey("store"));
        assertEquals(
            3000L,
            tag.getCompoundTag("store")
                .getLong("fe"));
        S35PacketUpdateTileEntity packet = (S35PacketUpdateTileEntity) tile.getDescriptionPacket();
        assertFalse(
            packet.func_148857_g()
                .hasKey("store"));
        assertEquals(
            3000L,
            packet.func_148857_g()
                .getLong("fillUsed"));

        TileEntityEnergyVault loaded = new TileEntityEnergyVault(StorageTier.RED_DWARF);
        loaded.readFromNBT(tag);
        assertEquals(3000L, loaded.storedExact());
        assertEquals(4000000L, loaded.capacityExact());
        List<ItemStack> drops = VaultStorage
            .dropStacks(VaultStorage.block(VaultKind.ENERGY, StorageTier.RED_DWARF), loaded);
        assertEquals(1, drops.size());
        TileEntityEnergyVault placed = new TileEntityEnergyVault(StorageTier.RED_DWARF);
        assertTrue(VaultStorage.applyItemStore(drops.get(0), placed));
        assertEquals(3000L, placed.storedExact());
        TileEntityEnergyVault empty = new TileEntityEnergyVault(StorageTier.BASIC);
        assertEquals(
            1,
            VaultStorage.dropStacks(VaultStorage.block(VaultKind.ENERGY, StorageTier.BASIC), empty)
                .size());
    }

    @Test
    void batteryProviderFeedsControllerPoolAndHonoursFlow() {
        VaultTestSupport.FakeWorld world = new VaultTestSupport.FakeWorld();
        TileEntityEnergyVault energy = world.putVault(0, 0, 0, VaultKind.ENERGY, StorageTier.BASIC);
        world.putVault(1, 0, 0, VaultKind.ITEM, StorageTier.BASIC);
        energy.giveEnergy(500000L, false);
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        VaultStorage.Batteries provider = new VaultStorage.Batteries();
        List<BatteryPool.Entry> entries = provider.batteries(world, view, 0);
        assertEquals(1, entries.size(), "only energy storages become batteries");
        BatteryPool.Entry entry = entries.get(0);
        assertNotNull(entry.endpoint());
        assertEquals(
            EnergyEndpoint.Kind.BATTERY,
            entry.endpoint()
                .kind());
        assertEquals(
            500000L,
            entry.endpoint()
                .stored());
        assertEquals(
            1000000L,
            entry.endpoint()
                .capacity());
        EnergyPolicy policy = new EnergyPolicy();
        assertTrue(policy.isBattery(entry.endpoint(), entry.blockKey(), entry.typeKey()));
        assertFalse(policy.shouldFeed(entry.endpoint(), entry.blockKey(), entry.typeKey()));

        BatteryPool pool = new BatteryPool(entries, policy);
        assertEquals(
            100000L,
            entry.endpoint()
                .extract(100000L, true));
        assertEquals(500000L, energy.storedExact());
        assertEquals(100000L, pool.drawBattery(100000L, false));
        assertEquals(400000L, energy.storedExact());
        pool.giveBack(50000L);
        assertEquals(450000L, energy.storedExact());

        // The network flow option gates what the controller battery endpoint may take or give.
        energy.state()
            .setFlow(ConnectorState.Flow.IMPORT);
        assertEquals(
            0L,
            entry.endpoint()
                .insert(1000L, false));
        assertEquals(
            1000L,
            entry.endpoint()
                .extract(1000L, false));
        energy.state()
            .setFlow(ConnectorState.Flow.EXPORT);
        assertEquals(
            0L,
            entry.endpoint()
                .extract(1000L, false));
        assertEquals(
            1000L,
            entry.endpoint()
                .insert(1000L, false));
        // Direct RF in/out remains open like the original capability, regardless of flow.
        assertEquals(100, energy.receiveEnergy(100, false));
        assertEquals(100, energy.extractEnergy(100, false));
    }

    @Test
    void optionalRfBridgeGeneratesAWorkingSubclassWithoutCoFHAtRuntime() {
        Class<? extends TileEntityEnergyVault> type = RfEnergyBridge.tileClass();
        assertNotNull(type);
        assertTrue(TileEntityEnergyVault.class.isAssignableFrom(type));
        assertTrue(RfEnergyBridge.tileClass() == type, "generated class is cached");
        TileEntityEnergyVault tile = RfEnergyBridge.newTile(StorageTier.YELLOW_STAR);
        assertNotNull(tile);
        assertTrue(TileEntityEnergyVault.class.isAssignableFrom(tile.getClass()));
        assertEquals(StorageTier.YELLOW_STAR, tile.tier());
        assertEquals(16_000_000L, tile.capacityExact());
        assertEquals(1234, tile.receiveEnergy(1234, false));
        assertEquals(1234L, tile.storedExact());
        // Without the CoFH API on the test classpath, no CoFH interface may be implemented.
        assertFalse(RfEnergyBridge.rfAvailable());
        for (Class<?> iface : tile.getClass()
            .getInterfaces()) {
            assertFalse(
                iface.getName()
                    .startsWith("cofh.api.energy"),
                "unexpected CoFH interface " + iface);
        }
    }
}
