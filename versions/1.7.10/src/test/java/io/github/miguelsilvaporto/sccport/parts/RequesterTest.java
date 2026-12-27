/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tests of Requester rows, limits, state encoding and the shared order service.
 */
package io.github.miguelsilvaporto.sccport.parts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;

import cpw.mods.fml.common.registry.RegistryDelegate;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

public class RequesterTest {

    private static final AtomicInteger NEXT_ID = new AtomicInteger(33000);

    static {
        try {
            TileEntity.addMapping(TileEntityRequester.class, "scc_test_requester");
        } catch (IllegalArgumentException alreadyThere) {
            // another test was faster
        }
    }

    private static Item item(int maxStack) {
        Item item = new Item().setMaxStackSize(maxStack);
        int id = NEXT_ID.getAndIncrement();
        try {
            RegistryNamespaced registry = Item.itemRegistry;
            Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
            objectsField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<String, Item> objects = (Map<String, Item>) objectsField.get(registry);
            String name = "scc_parts_requester_test:" + id;
            objects.put(name, item);
            Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            idMapField.setAccessible(true);
            ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) idMapField.get(registry);
            idMap.func_148746_a(item, id);
            Field delegateField = Item.class.getField("delegate");
            @SuppressWarnings("unchecked")
            RegistryDelegate.Delegate<Item> delegate = (RegistryDelegate.Delegate<Item>) delegateField.get(item);
            Field nameField = delegate.getClass()
                .getDeclaredField("name");
            nameField.setAccessible(true);
            nameField.set(delegate, name);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
        return item;
    }

    private static ItemKey key(Item item, int damage) {
        ItemKey key = ItemKey.of(new ItemStack(item, 1, damage));
        assertNotNull(key);
        return key;
    }

    @Test
    public void rowDefaultsAndBatchesMatchTheOriginalLimits() {
        RequesterRow row = new RequesterRow();
        assertEquals(64L, row.amount);
        assertEquals(3, row.interval);
        assertEquals(60, row.intervalSeconds());
        assertEquals("off", row.state);
        assertFalse(row.enabled);
        assertFalse(row.inFlight);
        assertEquals(0L, row.roundedMissing(0L));
        assertEquals(0L, row.roundedMissing(-5L));
        assertEquals(1L, row.roundedMissing(1L));
        row.batch = 64;
        assertEquals(64L, row.roundedMissing(1L));
        assertEquals(64L, row.roundedMissing(64L));
        assertEquals(128L, row.roundedMissing(65L));
        assertEquals(RequesterOrders.MAX_ORDER, row.roundedMissing(1000000L));
        row.batch = 0;
        assertEquals(RequesterOrders.MAX_ORDER, row.roundedMissing(1000000L));
        assertEquals(999999999L, row.maxAmount());
        row.interval = -50;
        assertEquals(5, row.intervalSeconds());
        row.interval = 500;
        assertEquals(1800, row.intervalSeconds());
    }

    @Test
    public void batchPresetsWrapInBothDirections() {
        RequesterRow row = new RequesterRow();
        assertEquals(8, row.nextBatch(1));
        row.batch = 512;
        assertEquals(0, row.nextBatch(1));
        row.batch = 0;
        assertEquals(512, row.nextBatch(-1));
        row.batch = 32;
        assertEquals(16, row.nextBatch(-1));
        assertEquals(64, row.nextBatch(1));
        row.batch = 99999;
        assertEquals(0, row.nextBatch(1));
    }

    @Test
    public void tileSettersClampAndClearResetsTheRow() {
        TileEntityRequester tile = new TileEntityRequester();
        assertEquals(TileEntityRequester.ROWS, 6);
        assertNotNull(tile.row(-5));
        assertNotNull(tile.row(50));
        assertFalse(tile.quiet());
        assertNull(tile.owner());
        assertNull(tile.ownerPlayer());
        assertFalse(tile.hasTerminal(null));

        ItemKey iron = key(item(64), 0);
        tile.setItem(0, iron);
        assertEquals(iron, tile.row(0).item);
        tile.setAmount(0, 0L);
        assertEquals(1L, tile.row(0).amount);
        tile.setAmount(0, 5_000_000_000L);
        assertEquals(TileEntityRequester.MAX_AMOUNT, tile.row(0).amount);
        tile.setInterval(0, 99);
        assertEquals(TileEntityRequester.INTERVALS.length - 1, tile.row(0).interval);
        tile.setBatch(0, -4);
        assertEquals(0, tile.row(0).batch);
        tile.setBatch(0, 9999);
        assertEquals(9999, tile.row(0).batch);
        tile.toggle(0);
        assertTrue(tile.row(0).enabled);
        tile.toggleQuiet();
        assertTrue(tile.quiet());

        UUID owner = UUID.randomUUID();
        tile.setOwner(owner);
        assertEquals(owner, tile.owner());

        tile.clearRow(0);
        assertEquals(null, tile.row(0).item);
        assertEquals(64L, tile.row(0).amount);
        assertEquals(3, tile.row(0).interval);
        assertEquals(0, tile.row(0).batch);
        assertFalse(tile.row(0).enabled);
        assertEquals("off", tile.row(0).state);
        assertEquals(0L, tile.row(0).have);
    }

    @Test
    public void nbtRoundTripKeepsRowsSettingsAndOwner() {
        TileEntityRequester tile = new TileEntityRequester();
        ItemKey damaged = key(item(1), 17);
        UUID owner = UUID.randomUUID();
        tile.setOwner(owner);
        tile.setItem(2, damaged);
        tile.setAmount(2, 1234L);
        tile.setInterval(2, 5);
        tile.setBatch(2, 64);
        tile.toggle(2);
        tile.toggleQuiet();
        RequesterRow row = tile.row(2);
        row.have = 99L;
        row.state = "low";
        row.nextAt = 4321L;
        row.period = 600;
        row.fails = 2;
        row.jobFails = 1;
        row.gap = "iron";
        row.lastFail = "missing";

        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);

        TileEntityRequester loaded = new TileEntityRequester();
        loaded.readFromNBT(tag);
        assertTrue(loaded.quiet());
        assertEquals(owner, loaded.owner());
        RequesterRow restored = loaded.row(2);
        assertEquals(damaged, restored.item);
        assertEquals(1234L, restored.amount);
        assertEquals(5, restored.interval);
        assertEquals(64, restored.batch);
        assertTrue(restored.enabled);
        assertEquals(99L, restored.have);
        assertEquals("low", restored.state);
        assertEquals(4321L, restored.nextAt);
        assertEquals(600, restored.period);
        assertEquals(2, restored.fails);
        assertEquals(1, restored.jobFails);
        assertEquals("iron", restored.gap);
        assertEquals("missing", restored.lastFail);
        assertNull(loaded.row(0).item);
        assertFalse(loaded.row(0).enabled);
    }

    @Test
    public void clientSyncPacketCarriesStateWithoutWorldAccess() {
        TileEntityRequester tile = new TileEntityRequester();
        tile.setItem(1, key(item(64), 0));
        tile.setAmount(1, 512L);
        tile.toggle(1);
        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);
        TileEntityRequester client = new TileEntityRequester();
        client.readFromNBT(tag);
        assertEquals(tile.row(1).item, client.row(1).item);
        assertEquals(512L, client.row(1).amount);
        assertTrue(client.row(1).enabled);
    }

    @Test
    public void menuActionsUseOriginalEncoding() {
        Item iron = item(64);
        int id = Item.getIdFromItem(iron);
        assertEquals(
            RequesterMenu.ACTION_ITEM_BASE + 2 * RequesterMenu.ITEM_STRIDE + id,
            RequesterMenu.itemButton(2, iron));
        assertEquals(
            RequesterMenu.ACTION_AMOUNT_BASE + 4 * RequesterMenu.AMOUNT_STRIDE + 9999,
            RequesterMenu.amountButton(4, 50000));
        assertEquals(
            RequesterMenu.ACTION_INTERVAL_BASE + 3 * RequesterMenu.INTERVAL_STRIDE + 7,
            RequesterMenu.intervalButton(3, 7));
        assertEquals(
            RequesterMenu.ACTION_BATCH_BASE + 1 * RequesterMenu.BATCH_STRIDE + 256,
            RequesterMenu.batchButton(1, 256));
        assertTrue(RequesterMenu.fitsButton(iron));
        assertTrue(RequesterMenu.fitsButton(null));
    }

    @Test
    public void orderServiceIsSafeWithoutJobs() {
        RequesterOrders.shutdown();
        assertFalse(RequesterOrders.hasPending());
        RequesterOrders.tickServer();
        assertFalse(RequesterOrders.request(null, 0, new RequesterRow(), 1L, true));
        assertFalse(RequesterOrders.request(new TileEntityRequester(), 0, new RequesterRow(), 1L, true));
        RequesterOrders.shutdown();
    }
}
