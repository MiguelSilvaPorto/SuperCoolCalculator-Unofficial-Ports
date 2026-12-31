/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server tile changes that an open window shows must reach the client description packet.
 */
package io.github.miguelsilvaporto.sccport.parts;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;

import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import sun.misc.Unsafe;

class WindowSyncTest {

    private static final Unsafe UNSAFE;
    private static final AtomicInteger NEXT_ID = new AtomicInteger(28300);

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static Item item() {
        try {
            Item item = new Item().setMaxStackSize(64);
            int id = NEXT_ID.getAndIncrement();
            String name = "scc_window_sync_test:" + id;
            Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
            objectsField.setAccessible(true);
            ((Map<String, Item>) objectsField.get(Item.itemRegistry)).put(name, item);
            Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            idMapField.setAccessible(true);
            ((ObjectIntIdentityMap) idMapField.get(Item.itemRegistry)).func_148746_a(item, id);
            Field delegateField = Item.class.getField("delegate");
            RegistryDelegate.Delegate<Item> delegate = (RegistryDelegate.Delegate<Item>) delegateField.get(item);
            Field nameField = delegate.getClass()
                .getDeclaredField("name");
            nameField.setAccessible(true);
            nameField.set(delegate, name);
            return item;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static final class TestWorld extends World {

        int updates;
        long time;
        TileEntity tile;

        private TestWorld() {
            super(null, "", (WorldSettings) null, (WorldProvider) null, null);
        }

        static TestWorld create(TileEntity tile) {
            try {
                TestWorld world = (TestWorld) UNSAFE.allocateInstance(TestWorld.class);
                world.tile = tile;
                world.isRemote = false;
                world.rand = new Random(1L);
                tile.setWorldObj(world);
                return world;
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public boolean blockExists(int x, int y, int z) {
            return true;
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            return tile;
        }

        @Override
        public Block getBlock(int x, int y, int z) {
            return net.minecraft.init.Blocks.air;
        }

        @Override
        public int getBlockMetadata(int x, int y, int z) {
            return 0;
        }

        @Override
        public long getTotalWorldTime() {
            return time;
        }

        @Override
        public void markBlockForUpdate(int x, int y, int z) {
            updates++;
        }

        @Override
        public void markTileEntityChunkModified(int x, int y, int z, TileEntity value) {}

        @Override
        protected IChunkProvider createChunkProvider() {
            return null;
        }

        @Override
        protected int func_152379_p() {
            return 0;
        }

        @Override
        public Entity getEntityByID(int id) {
            return null;
        }
    }

    private static TestWorld worldFor(TileEntity tile) {
        return TestWorld.create(tile);
    }

    @Test
    void requesterSendsBlockUpdateOnlyWhenVisibleStateChanges() {
        TileEntityRequester tile = new TileEntityRequester();
        TestWorld world = worldFor(tile);
        tile.xCoord = 1;
        tile.yCoord = 2;
        tile.zCoord = 3;
        ItemKey key = ItemKey.of(new ItemStack(item(), 1));
        RequesterRow changed = tile.row(0);
        changed.item = key;
        changed.enabled = false;
        changed.amount = 64L;
        changed.have = 12L;
        changed.state = "low";
        RequesterRow emptyWithStock = tile.row(1);
        emptyWithStock.have = 5L;
        emptyWithStock.state = "ok";
        world.updates = 0;
        world.time = 0L;

        tile.updateEntity();
        assertEquals(1, world.updates, "one update for two changed rows");
        S35PacketUpdateTileEntity packet = (S35PacketUpdateTileEntity) tile.getDescriptionPacket();
        TileEntityRequester client = new TileEntityRequester();
        client.readFromNBT(packet.func_148857_g());
        assertEquals(0L, client.row(0).have);
        assertEquals("off", client.row(0).state);
        assertEquals(0L, client.row(1).have);
        assertEquals("off", client.row(1).state);

        int afterFirstPass = world.updates;
        world.time = 40L;
        tile.updateEntity();
        assertEquals(afterFirstPass, world.updates, "nothing changed, nothing sent");
    }

    @Test
    void emitterClearedItemSendsZeroHaveToClient() throws Exception {
        TileEntityRedstoneEmitter tile = new TileEntityRedstoneEmitter();
        TestWorld world = worldFor(tile);
        tile.xCoord = 1;
        tile.yCoord = 2;
        tile.zCoord = 3;
        Field have = TileEntityRedstoneEmitter.class.getDeclaredField("have");
        have.setAccessible(true);
        have.setLong(tile, 7L);
        Field lit = TileEntityRedstoneEmitter.class.getDeclaredField("lit");
        lit.setAccessible(true);
        lit.setBoolean(tile, false);
        world.updates = 0;
        world.time = 0L;

        tile.updateEntity();
        assertEquals(1, world.updates, "cleared item must sync the zero stock");
        S35PacketUpdateTileEntity packet = (S35PacketUpdateTileEntity) tile.getDescriptionPacket();
        TileEntityRedstoneEmitter client = new TileEntityRedstoneEmitter();
        client.readFromNBT(packet.func_148857_g());
        assertEquals(0L, client.have());
    }
}
