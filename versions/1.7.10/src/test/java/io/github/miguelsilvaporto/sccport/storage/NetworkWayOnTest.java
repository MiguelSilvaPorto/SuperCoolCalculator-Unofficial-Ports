package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.TileEntityCable;

/** Consumers waiting for full stock can never be held by a changing, broken or huge network. */
class NetworkWayOnTest {

    @BeforeEach
    @AfterEach
    void clear() {
        NetworkCache.clear();
    }

    @Test
    void aConnectorChangingEveryTickDoesNotStarveReadMissing() {
        SpreadChestFixture fixture = SpreadChestFixture.logsAndKindsToPlanks(512, 512);
        NetworkView view = fixture.view;
        ConnectorState state = view.takeOrder()
            .get(0)
            .state();
        view.keepFresh("order");
        boolean fresh = false;
        int turns = 0;
        while (!fresh && turns < 300) {
            state.setFilterReads((turns & 1) == 0);
            fresh = view.readMissing();
            turns++;
        }
        assertTrue(fresh, "the waiting read finished after " + turns + " turns despite connector changes");
        assertTrue(turns <= 100, "bounded turns: " + turns);
    }

    @Test
    void chunksLoadingAndUnloadingEveryTickDoNotStarveReadMissing() {
        SpreadChestFixture fixture = SpreadChestFixture.logsAndKindsToPlanks(512, 512);
        NetworkView view = fixture.view;
        SpreadChestFixture.ExternalChest spot = fixture.spots.get(0);
        view.keepFresh("order");
        boolean fresh = false;
        int turns = 0;
        while (!fresh && turns < 300) {
            if ((turns & 1) == 0) {
                fixture.world.unload(spot.x, 0, spot.z);
            } else {
                fixture.world.chest(spot.x, 0, spot.z, 0, spot.chest);
            }
            fresh = view.readMissing();
            turns++;
        }
        assertTrue(fresh, "the waiting read finished after " + turns + " turns despite chunk churn");
        assertTrue(turns <= 100, "bounded turns: " + turns);
    }

    @Test
    void tenThousandConnectorsFinishDiscoveryInBoundedTurns() {
        FakeStorageWorld world = new FakeStorageWorld();
        int cables = 1667;
        for (int x = 0; x < cables; x++) {
            world.cable(x, 0, 0);
            TileEntityCable cable = world.getCable(x, 0, 0);
            for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
                cable.addPart(side.ordinal(), new ConnectorState());
            }
        }
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertTrue(
            view.storages()
                .size() >= 10000,
            "connectors: " + view.storages()
                .size());
        view.advanceRefresh(0L);
        int ticks = 0;
        while (view.isDiscovering() && ticks < 1000) {
            ticks++;
            view.advanceRefresh(ticks);
        }
        assertFalse(view.isDiscovering(), "discovery finished after " + ticks + " ticks");
        assertTrue(ticks < 1000);
    }

    @Test
    void aThrowingStorageDoesNotBlockDiscoveryOrAnotherStorage() {
        Item item = new Item().setMaxStackSize(64);
        FakeStorageWorld world = new FakeStorageWorld().cable(0, 0, 0);
        TileEntityCable cable = world.getCable(0, 0, 0);
        cable.addPart(ForgeDirection.EAST.ordinal(), new ConnectorState());
        cable.addPart(ForgeDirection.WEST.ordinal(), new ConnectorState());
        cable.addPart(ForgeDirection.SOUTH.ordinal(), new ConnectorState());
        SilentStorageScheduleTest.SilentTile good = new SilentStorageScheduleTest.SilentTile(27);
        good.put(0, new ItemStack(item, 10));
        world.tile(1, 0, 0, new FakeSpecialInventories.ThrowingReadInventory(27, 64));
        world.tile(-1, 0, 0, good);
        world.tile(0, 0, 1, new FakeSpecialInventories.ThrowingReadInventory(27, 64));
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        view.advanceRefresh(0L);
        int ticks = 0;
        while (view.isDiscovering() && ticks < 100) {
            ticks++;
            view.advanceRefresh(ticks);
        }
        assertFalse(view.isDiscovering(), "discovery finished despite throwing storages");
        assertEquals(
            Long.valueOf(10L),
            view.list()
                .get(ItemKey.of(new ItemStack(item, 1))));
        assertTrue(view.readMissing(), "the throwing storages do not block a full read");
    }

    @Test
    void joiningTwoCachedNetworksGivesTheMergedStock() {
        Item item = new Item().setMaxStackSize(64);
        FakeStorageWorld world = new FakeStorageWorld().cable(0, 0, 0);
        world.getCable(0, 0, 0)
            .addPart(ForgeDirection.NORTH.ordinal(), new ConnectorState());
        SilentStorageScheduleTest.SilentTile first = new SilentStorageScheduleTest.SilentTile(27);
        first.put(0, new ItemStack(item, 3));
        world.tile(0, 0, -1, first);
        world.cable(2, 0, 0);
        world.getCable(2, 0, 0)
            .addPart(ForgeDirection.NORTH.ordinal(), new ConnectorState());
        SilentStorageScheduleTest.SilentTile second = new SilentStorageScheduleTest.SilentTile(27);
        second.put(0, new ItemStack(item, 7));
        world.tile(2, 0, -1, second);
        NetworkView left = NetworkCache.view(world, 0, 0, 0);
        NetworkView right = NetworkCache.view(world, 2, 0, 0);
        assertEquals(
            1,
            left.storages()
                .size());
        assertEquals(
            1,
            right.storages()
                .size());

        world.cable(1, 0, 0);
        NetworkCache.invalidate(world);
        NetworkView joined = NetworkCache.view(world, 0, 0, 0);
        assertEquals(
            2,
            joined.storages()
                .size());
        assertEquals(
            Long.valueOf(10L),
            joined.list()
                .get(ItemKey.of(new ItemStack(item, 1))));
    }
}
