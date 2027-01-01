package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

/** The per-item lookup of a network view follows all damage/NBT variants and every change. */
class NetworkViewItemLookupTest {

    private static final class Fixture {

        final Item item = TestItems.item(64);
        final Item other = TestItems.item(64);
        final TileEntityChest chest = new TileEntityChest();
        final FakeStorageWorld storage = new FakeStorageWorld().chest(1, 0, 0, 0, chest)
            .cable(0, 0, 0);
        final NetworkView view;

        Fixture() {
            storage.getCable(0, 0, 0)
                .addPart(ForgeDirection.EAST.ordinal(), new ConnectorState());
            view = NetworkScanner.scan(storage, 0, 0, 0);
        }
    }

    @Test
    void countsAndExtractsEveryDamageAndNbtVariantByItem() {
        Fixture f = new Fixture();
        f.chest.setInventorySlotContents(0, TestItems.stack(f.item, 5));
        f.chest.setInventorySlotContents(1, TestItems.stack(f.item, 7, 3));
        f.chest.setInventorySlotContents(2, TestItems.tagged(f.item, 2, 0, "key", "value"));
        f.chest.setInventorySlotContents(3, TestItems.stack(f.other, 9));

        assertEquals(14L, f.view.countItem(f.item));
        assertEquals(9L, f.view.countItem(f.other));
        assertEquals(0L, f.view.countItem(null));
        assertEquals(0L, f.view.countItem(TestItems.item(64)));
        assertNull(f.view.extractItem(null, 4, false));
        assertNull(f.view.extractItem(f.item, 0, false));

        ItemStack simulated = f.view.extractItem(f.item, 10, true);
        assertNotNull(simulated);
        assertEquals(5, simulated.stackSize, "one variant per call, limited by that variant");
        assertEquals(14L, f.view.countItem(f.item), "simulation changes nothing");

        ItemStack first = f.view.extractItem(f.item, 10, false);
        assertNotNull(first);
        assertEquals(5, first.stackSize);
        assertEquals(9L, f.view.countItem(f.item));

        ItemStack second = f.view.extractItem(f.item, 10, false);
        assertNotNull(second);
        assertEquals(7, second.stackSize);
        assertEquals(3, second.getItemDamage());
        assertEquals(2L, f.view.countItem(f.item));

        ItemStack third = f.view.extractItem(f.item, 10, false);
        assertNotNull(third);
        assertEquals(2, third.stackSize);
        assertEquals(0L, f.view.countItem(f.item));
        assertNull(f.view.extractItem(f.item, 10, false));
        assertEquals(9L, f.view.countItem(f.other));
    }

    /** The search in the world names every chest that holds one of the items, the fullest first. */
    @Test
    void locateNamesTheChestsThatHoldWhatWasLookedFor() {
        Item wanted = TestItems.item(64);
        Item alsoWanted = TestItems.item(64);
        Item other = TestItems.item(64);
        TileEntityChest few = new TileEntityChest();
        TileEntityChest many = new TileEntityChest();
        TileEntityChest none = new TileEntityChest();
        FakeStorageWorld world = new FakeStorageWorld().chest(1, 0, 0, 0, few)
            .chest(0, 1, 0, 0, many)
            .chest(0, 0, 1, 0, none)
            .cable(0, 0, 0);
        for (ForgeDirection side : new ForgeDirection[] { ForgeDirection.EAST, ForgeDirection.UP,
            ForgeDirection.SOUTH }) {
            world.getCable(0, 0, 0)
                .addPart(side.ordinal(), new ConnectorState());
        }
        few.setInventorySlotContents(0, TestItems.stack(wanted, 3));
        many.setInventorySlotContents(4, TestItems.stack(wanted, 40));
        many.setInventorySlotContents(5, TestItems.stack(alsoWanted, 10));
        many.setInventorySlotContents(6, TestItems.stack(other, 64));
        none.setInventorySlotContents(0, TestItems.stack(other, 64));
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);

        java.util.Set<ItemKey> keys = new java.util.HashSet<ItemKey>();
        assertEquals(
            0,
            view.locate(keys)
                .size());
        keys.add(ItemKey.of(TestItems.stack(wanted, 1)));
        keys.add(ItemKey.of(TestItems.stack(alsoWanted, 1)));
        java.util.List<NetworkView.Place> places = view.locate(keys);
        assertEquals(2, places.size());
        assertEquals(50L, places.get(0).count);
        assertEquals(1, places.get(0).storage.targetY());
        assertEquals(3L, places.get(1).count);
        assertEquals(1, places.get(1).storage.targetX());
    }

    @Test
    void indexFollowsInsertExtractNoticesAndEmptySnapshots() {
        Fixture f = new Fixture();
        f.view.list();
        assertEquals(0L, f.view.countItem(f.item));

        f.chest.setInventorySlotContents(0, TestItems.stack(f.item, 3));
        f.view.noticeAt(1, 0, 0);
        f.view.advanceRefresh(1L);
        assertEquals(3L, f.view.countItem(f.item));

        ItemStack remainder = f.view.insert(TestItems.stack(f.item, 6, 1), false);
        assertNull(remainder);
        assertEquals(9L, f.view.countItem(f.item));
        Map<ItemKey, Long> listed = f.view.list();
        assertEquals(2, listed.size(), "two damage variants are listed and counted together by item");

        ItemStack taken = f.view.extractItem(f.item, 20, false);
        assertNotNull(taken);
        assertEquals(3, taken.stackSize, "the first variant is taken first");
        assertEquals(6L, f.view.countItem(f.item));

        ItemStack rest = f.view.extractItem(f.item, 20, false);
        assertNotNull(rest);
        assertEquals(6, rest.stackSize);
        assertEquals(0L, f.view.countItem(f.item));
        assertEquals(
            0,
            f.view.list()
                .size());

        f.view.insert(TestItems.stack(f.item, 4, 7), false);
        assertEquals(4L, f.view.countItem(f.item));
        assertNotNull(f.view.extractItem(f.item, 4, false));
        assertEquals(0L, f.view.countItem(f.item));
    }
}
