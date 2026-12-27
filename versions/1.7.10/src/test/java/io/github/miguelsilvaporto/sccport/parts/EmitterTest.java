/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tests of the redstone emitter thresholds, limits, NBT and the Toggle Bus conduction rule.
 */
package io.github.miguelsilvaporto.sccport.parts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;

import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.storage.ConductiveNode;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkScanner;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageWorld;

public class EmitterTest {

    private static final AtomicInteger NEXT_ID = new AtomicInteger(35000);

    static {
        try {
            TileEntity.addMapping(TileEntityRedstoneEmitter.class, "scc_test_emitter");
            TileEntity.addMapping(TileEntityToggleBus.class, "scc_test_toggle_bus");
        } catch (IllegalArgumentException alreadyThere) {
            // another test was faster
        }
    }

    private static Item item() {
        Item item = new Item().setMaxStackSize(64);
        int id = NEXT_ID.getAndIncrement();
        try {
            RegistryNamespaced registry = Item.itemRegistry;
            Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
            objectsField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<String, Item> objects = (Map<String, Item>) objectsField.get(registry);
            String name = "scc_parts_emitter_test:" + id;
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

    @Test
    public void thresholdsFollowAtLeastAndAtMostIncludingTheLimit() {
        assertFalse(RedstoneEmitterLogic.shouldSignal(false, 0, 0, 0));
        assertFalse(RedstoneEmitterLogic.shouldSignal(false, 1, 0, 0));
        assertFalse(RedstoneEmitterLogic.shouldSignal(true, 0, 63, 64));
        assertTrue(RedstoneEmitterLogic.shouldSignal(true, 0, 64, 64));
        assertTrue(RedstoneEmitterLogic.shouldSignal(true, 0, 65, 64));
        assertFalse(RedstoneEmitterLogic.shouldSignal(true, 1, 65, 64));
        assertTrue(RedstoneEmitterLogic.shouldSignal(true, 1, 64, 64));
        assertTrue(RedstoneEmitterLogic.shouldSignal(true, 1, 1, 64));
        assertTrue(RedstoneEmitterLogic.shouldSignal(true, 99, 64, 64));
        assertEquals(1, RedstoneEmitterLogic.normalizeMode(1));
        assertEquals(0, RedstoneEmitterLogic.normalizeMode(2));
        assertEquals(0L, RedstoneEmitterLogic.clampAmount(-5L));
        assertEquals(999999L, RedstoneEmitterLogic.clampAmount(5_000_000L));
        assertEquals(250L, RedstoneEmitterLogic.clampAmount(250L));
    }

    @Test
    public void emitterTileDefaultsClampAndRoundTripNbt() {
        TileEntityRedstoneEmitter tile = new TileEntityRedstoneEmitter();
        assertEquals(64L, tile.amount());
        assertEquals(0, tile.mode());
        assertEquals(0L, tile.have());
        assertFalse(tile.lit());
        tile.setAmount(2_000_000L);
        assertEquals(999999L, tile.amount());
        tile.setAmount(-1L);
        assertEquals(0L, tile.amount());
        tile.setMode(1);
        assertEquals(1, tile.mode());
        tile.setMode(99);
        assertEquals(0, tile.mode());
        ItemKey key = ItemKey.of(new ItemStack(item(), 1, 0));
        assertNotNull(key);
        tile.setItem(key);
        assertEquals(key, tile.item());
        NBTTagCompound source = new NBTTagCompound();
        source.setString("item", io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec.encodeKey(key));
        source.setLong("amount", 512L);
        source.setInteger("mode", 1);
        source.setLong("have", 77L);
        source.setBoolean("lit", true);
        TileEntityRedstoneEmitter loaded = new TileEntityRedstoneEmitter();
        loaded.readFromNBT(source);
        assertEquals(key, loaded.item());
        assertEquals(512L, loaded.amount());
        assertEquals(1, loaded.mode());
        assertEquals(77L, loaded.have());
        assertTrue(loaded.lit());
        NBTTagCompound written = new NBTTagCompound();
        loaded.writeToNBT(written);
        TileEntityRedstoneEmitter reloaded = new TileEntityRedstoneEmitter();
        reloaded.readFromNBT(written);
        assertEquals(key, reloaded.item());
        assertEquals(512L, reloaded.amount());
        assertEquals(1, reloaded.mode());
        assertEquals(77L, reloaded.have());
        assertTrue(reloaded.lit());
        reloaded.updateEntity();
        reloaded.setItem(null);
    }

    @Test
    public void emitterBlockMetadataHelpersPreserveOtherBits() {
        BlockRedstoneEmitter normal = new BlockRedstoneEmitter();
        assertFalse(normal.litFromMeta(0));
        assertEquals(1, normal.metaWithLit(0, true));
        assertTrue(normal.litFromMeta(1));
        assertEquals(0, normal.metaWithLit(1, false));

        BlockWallRedstoneEmitter wall = new BlockWallRedstoneEmitter();
        assertEquals(3, BlockWallRedstoneEmitter.facingOf(3));
        assertEquals(3, BlockWallRedstoneEmitter.facingOf(3 | BlockWallRedstoneEmitter.META_WALL_LIT));
        assertEquals(3 | BlockWallRedstoneEmitter.META_WALL_LIT, wall.metaWithLit(3, true));
        assertTrue(wall.litFromMeta(3 | BlockWallRedstoneEmitter.META_WALL_LIT));
        assertFalse(wall.litFromMeta(3));
        assertEquals(3, wall.metaWithLit(3 | BlockWallRedstoneEmitter.META_WALL_LIT, false));
        assertEquals(3, wall.facingFromMeta(3 | BlockWallRedstoneEmitter.META_WALL_LIT));
    }

    @Test
    public void toggleBusMetadataControlsConductionAndDropsOneItem() {
        assertTrue(BlockToggleBus.isPoweredMeta(BlockToggleBus.META_POWERED));
        assertFalse(BlockToggleBus.isPoweredMeta(BlockToggleBus.META_CABLE));
        assertTrue(BlockToggleBus.conductsMeta(BlockToggleBus.metaFor(false)));
        assertFalse(BlockToggleBus.conductsMeta(BlockToggleBus.metaFor(true)));
        assertTrue(BlockToggleBus.conductsMeta(1));
        BlockToggleBus block = new BlockToggleBus();
        assertTrue(
            block.getDrops(null, 0, 0, 0, 0, 0)
                .size() == 1);
        assertTrue(TileEntityToggleBus.class.getInterfaces().length >= 0);
        assertTrue(ConductiveNode.class.isAssignableFrom(TileEntityToggleBus.class));
    }

    @Test
    public void emitterMenuEncodesLegacyActions() {
        Item item = item();
        int id = Item.getIdFromItem(item);
        assertEquals(EmitterMenu.ACTION_ITEM_BASE + id, EmitterMenu.itemButton(item));
        assertEquals(EmitterMenu.ACTION_AMOUNT_BASE + 999999, EmitterMenu.amountButton(5_000_000L));
        assertEquals(EmitterMenu.ACTION_AMOUNT_BASE + 12, EmitterMenu.amountButton(12L));
        assertEquals(EmitterMenu.ACTION_MODE, 2000000);
    }

    // ---------------------------------------------------------------------------------------------
    // Scanner conduction
    // ---------------------------------------------------------------------------------------------

    private static final class BlockedTile extends TileEntity implements ConductiveNode {

        private final boolean conducts;

        BlockedTile(boolean conducts) {
            this.conducts = conducts;
        }

        @Override
        public boolean conducts() {
            return conducts;
        }
    }

    private static final class TinyWorld implements StorageWorld {

        private final Map<String, TileEntity> nodes = new HashMap<String, TileEntity>();
        private final Set<String> loaded = new HashSet<String>();

        void put(int x, int y, int z, TileEntity tile) {
            String key = x + "," + y + "," + z;
            nodes.put(key, tile);
            loaded.add(key);
        }

        @Override
        public boolean isLoaded(int x, int y, int z) {
            return loaded.contains(x + "," + y + "," + z);
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            return nodes.get(x + "," + y + "," + z);
        }

        @Override
        public Integer getChestType(int x, int y, int z) {
            return null;
        }

        @Override
        public String getBlockName(int x, int y, int z) {
            return "test:node";
        }

        @Override
        public boolean isNetworkNode(int x, int y, int z) {
            return nodes.containsKey(x + "," + y + "," + z);
        }

        @Override
        public boolean isCable(int x, int y, int z) {
            return false;
        }

        @Override
        public Object worldKey() {
            return this;
        }

        @Override
        public int dimension() {
            return 0;
        }
    }

    @Test
    public void aNonConductingNodeSplitsTheNetworkLikeAPoweredToggleBus() {
        TinyWorld world = new TinyWorld();
        world.put(0, 0, 0, new BlockedTile(true));
        world.put(1, 0, 0, new BlockedTile(false));
        world.put(2, 0, 0, new BlockedTile(true));
        NetworkView left = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(1, left.nodeCount());
        assertFalse(
            left.sites()
                .contains(new NetworkView.Site(world.worldKey(), 2, 0, 0)));
        NetworkView right = NetworkScanner.scan(world, 2, 0, 0);
        assertEquals(1, right.nodeCount());
        NetworkView blocked = NetworkScanner.scan(world, 1, 0, 0);
        assertEquals(0, blocked.nodeCount());
    }
}
