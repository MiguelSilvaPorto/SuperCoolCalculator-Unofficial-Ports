package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.RegistrySimple;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeDrawerTile;

/**
 * Filter, priority and flow changes between planning and taking must keep the shared stock
 * and the slot index in agreement, so no item is lost, doubled or hidden from the player.
 */
class NetworkVisibilityChangeTest {

    private static ConnectorRef connectorFor(SpreadChestFixture fixture, int chestIndex) {
        SpreadChestFixture.ExternalChest spot = fixture.spots.get(chestIndex);
        for (ConnectorRef ref : fixture.view.storages()) {
            if (ref.targetX() == spot.x && ref.targetY() == 0 && ref.targetZ() == spot.z) {
                return ref;
            }
        }
        throw new AssertionError("no connector points at chest " + chestIndex);
    }

    private static SpreadChestFixture.ExternalChest chestFor(SpreadChestFixture fixture, ConnectorRef ref) {
        for (SpreadChestFixture.ExternalChest spot : fixture.spots) {
            if (spot.x == ref.targetX() && spot.z == ref.targetZ()) {
                return spot;
            }
        }
        throw new AssertionError("no fixture chest behind connector " + ref.targetX() + "," + ref.targetZ());
    }

    private static int logsInChests(SpreadChestFixture fixture) {
        int total = 0;
        for (SpreadChestFixture.ExternalChest spot : fixture.spots) {
            for (int slot = 0; slot < spot.chest.getSizeInventory(); slot++) {
                ItemStack stack = spot.chest.getStackInSlot(slot);
                if (stack != null && stack.getItem() == fixture.log) {
                    total += stack.stackSize;
                }
            }
        }
        return total;
    }

    private static Map<String, Object> itemRegistryObjects() throws Exception {
        Field field = RegistrySimple.class.getDeclaredField("registryObjects");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, Object> objects = (Map<String, Object>) field.get(Item.itemRegistry);
        return objects;
    }

    @Test
    void aFilterThatHidesThenShowsAKindBetweenPlanningAndTakingUpdatesTheSlotIndex() throws Exception {
        SpreadChestFixture fixture = SpreadChestFixture.logsToPlanks(128);
        ConnectorRef ref = fixture.view.storages()
            .get(fixture.view.storages()
                .size() - 1);
        SpreadChestFixture.ExternalChest spot = chestFor(fixture, ref);
        int chestIndex = fixture.spots.indexOf(spot);
        Item target = fixture.kinds.get(chestIndex * SpreadChestFixture.KINDS_PER_CHEST + 5);
        Item other = fixture.kinds.get(chestIndex * SpreadChestFixture.KINDS_PER_CHEST + 6);
        Map<String, Object> registry = itemRegistryObjects();
        String base = "sccport_visibility:" + System.nanoTime();
        String targetName = base + ":target";
        String otherName = base + ":other";
        registry.put(targetName, target);
        registry.put(otherName, other);
        try {
            ItemKey targetKey = ItemKey.of(new ItemStack(target, 1));
            ItemKey otherKey = ItemKey.of(new ItemStack(other, 1));
            ConnectorState state = ref.state();
            state.setFilterReads(true);
            state.filter()
                .set(0, "i:" + otherName);
            fixture.view.list();
            assertNull(
                fixture.view.list()
                    .get(targetKey),
                "the filter hides the target kind from the planned stock");
            assertEquals(0L, fixture.view.count(targetKey));
            assertNull(fixture.view.extract(targetKey, 1, false), "a hidden slot must not be taken from");
            assertEquals(
                5,
                spot.chest.getStackInSlot(5)
                    .stackSize,
                "taking a hidden kind must leave the chest alone");

            state.filter()
                .set(0, "i:" + targetName);
            ItemStack taken = fixture.view.extract(targetKey, 3, false);
            assertNotNull(taken, "a kind the filter shows again must be found by the index");
            assertEquals(3, taken.stackSize);
            assertEquals(
                2,
                spot.chest.getStackInSlot(5)
                    .stackSize,
                "the taken items came out of the shown slot");
            assertEquals(
                5,
                spot.chest.getStackInSlot(6)
                    .stackSize,
                "the other slot stayed untouched");
            assertEquals(
                Long.valueOf(2L),
                fixture.view.list()
                    .get(targetKey),
                "the planned stock follows the extraction");
            assertNull(
                fixture.view.list()
                    .get(otherKey),
                "the other kind is hidden by the changed filter");
            assertEquals(5, spot.chest.getStackInSlot(6).stackSize);
        } finally {
            registry.remove(targetName);
            registry.remove(otherName);
        }
    }

    @Test
    void aFlowThatStopsAndResumesReadingBetweenPlanningAndTakingKeepsTheIndexHonest() {
        SpreadChestFixture fixture = SpreadChestFixture.logsToPlanks(128);
        ConnectorRef ref = fixture.view.storages()
            .get(fixture.view.storages()
                .size() - 1);
        SpreadChestFixture.ExternalChest spot = chestFor(fixture, ref);
        int chestIndex = fixture.spots.indexOf(spot);
        Item target = fixture.kinds.get(chestIndex * SpreadChestFixture.KINDS_PER_CHEST + 4);
        ItemKey targetKey = ItemKey.of(new ItemStack(target, 1));
        ConnectorState state = ref.state();

        state.setFlow(ConnectorState.Flow.EXPORT);
        fixture.view.list();
        assertEquals(0L, fixture.view.count(targetKey), "an export-only connector hides its stock");
        assertNull(fixture.view.extract(targetKey, 1, false), "an export-only connector cannot be taken from");
        assertEquals(5, spot.chest.getStackInSlot(4).stackSize);

        state.setFlow(ConnectorState.Flow.BOTH);
        ItemStack taken = fixture.view.extract(targetKey, 3, false);
        assertNotNull(taken, "a connector that reads again must find the slot it kept");
        assertEquals(3, taken.stackSize);
        assertEquals(2, spot.chest.getStackInSlot(4).stackSize);
        assertEquals(
            Long.valueOf(2L),
            fixture.view.list()
                .get(targetKey),
            "the planned stock follows the flow change and extraction");
    }

    @Test
    void aPriorityChangeBetweenPlanningAndTakingOrdersTakingAndInsertion() {
        SpreadChestFixture fixture = SpreadChestFixture.logsToPlanks(128);
        ItemKey logKey = ItemKey.of(new ItemStack(fixture.log, 1));
        ConnectorRef first = fixture.view.takeOrder()
            .get(0);
        ConnectorRef chosen = connectorFor(fixture, 111);
        SpreadChestFixture.ExternalChest firstSpot = chestFor(fixture, first);
        SpreadChestFixture.ExternalChest chosenSpot = chestFor(fixture, chosen);
        assertTrue(firstSpot != chosenSpot, "the chosen chest must differ from the first one taken");

        chosen.state()
            .setPriority(999);
        ItemStack taken = fixture.view.extract(logKey, 4, false);
        assertNotNull(taken);
        assertEquals(4, taken.stackSize);
        assertEquals(
            6,
            chosenSpot.chest.getStackInSlot(20)
                .stackSize,
            "the newly higher store priority chest is taken from first");
        assertEquals(
            10,
            firstSpot.chest.getStackInSlot(20)
                .stackSize,
            "the formerly first chest keeps its logs");

        ItemStack left = fixture.view.insert(new ItemStack(fixture.log, 3), false);
        assertNull(left);
        assertEquals(
            9,
            chosenSpot.chest.getStackInSlot(20)
                .stackSize,
            "the newly higher store priority chest receives the insert");
        assertEquals(10, firstSpot.chest.getStackInSlot(20).stackSize);

        chosen.state()
            .setPriority(0);
        first.state()
            .setExtractPriority(999);
        ItemStack second = fixture.view.extract(logKey, 2, false);
        assertNotNull(second);
        assertEquals(2, second.stackSize);
        assertEquals(
            8,
            firstSpot.chest.getStackInSlot(20)
                .stackSize,
            "the connector with its own take priority is used first");
        assertEquals(9, chosenSpot.chest.getStackInSlot(20).stackSize);
        assertEquals(logsInChests(fixture), fixture.view.count(logKey));
    }

    @Test
    void drawersWithHiddenSlotsKeepTheirRawContentsAndServeThemWhenShownAgain() {
        Item itemA = TestItems.item(64);
        Item itemB = TestItems.item(64);
        FakeDrawerTile drawers = new FakeDrawerTile(3, 10_000);
        drawers.drawer(0)
            .put(TestItems.stack(itemA, 1), 1000);
        drawers.drawer(1)
            .put(TestItems.stack(itemB, 1), 500);
        drawers.drawer(2)
            .put(TestItems.stack(itemA, 1), 2000);
        FakeStorageWorld world = new FakeStorageWorld();
        world.cable(0, 0, 0);
        world.tile(1, 0, 0, drawers);
        ItemFilter filter = new ItemFilter(27, TestItems.lookup(), TestItems.oreLookup());
        ConnectorState state = new ConnectorState(filter);
        state.setFilterReads(true);
        filter.set(0, "i:" + TestItems.id(itemB));
        world.getCable(0, 0, 0)
            .addPart(ForgeDirection.EAST.ordinal(), state);
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        ItemKey keyA = ItemKey.of(TestItems.stack(itemA, 1));
        ItemKey keyB = ItemKey.of(TestItems.stack(itemB, 1));

        assertEquals(
            Long.valueOf(500L),
            view.list()
                .get(keyB));
        assertNull(
            view.list()
                .get(keyA),
            "the hidden drawers stay out of the planned stock");
        assertEquals(0L, view.count(keyA));
        assertNull(view.extract(keyA, 1, false), "a hidden drawer slot must not be taken from");
        assertEquals(1000, drawers.drawer(0).getStoredItemCount());
        assertEquals(2000, drawers.drawer(2).getStoredItemCount());

        filter.set(0, "i:" + TestItems.id(itemA));
        ItemStack taken = view.extract(keyA, 1200, false);
        assertNotNull(taken, "a drawer shown again must be found without rereading its storage");
        assertEquals(1200, taken.stackSize);
        assertNull(drawers.drawer(0).getStoredItemPrototype(), "the first drawer was emptied");
        assertEquals(1800, drawers.drawer(2).getStoredItemCount());
        assertEquals(500, drawers.drawer(1).getStoredItemCount());
        assertEquals(
            Long.valueOf(1800L),
            view.list()
                .get(keyA),
            "the planned stock follows the hidden drawer's release");
        assertNull(
            view.list()
                .get(keyB),
            "the drawer hidden by the changed filter left the planned stock");
    }
}
