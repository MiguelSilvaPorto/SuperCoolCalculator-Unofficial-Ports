/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tests of Wrench metadata rules, dismantle NBT conservation, Settings Card hooks and the
 * Network Tool report.
 */
package io.github.miguelsilvaporto.sccport.parts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;

import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkScanner;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageWorld;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

public class WrenchToolsTest {

    private static final AtomicInteger NEXT_ID = new AtomicInteger(29000);

    static {
        map(TileEntityInterface.class);
        map(TileEntityRequester.class);
        map(TileEntityRedstoneEmitter.class);
    }

    private static void map(Class<? extends TileEntity> type) {
        try {
            TileEntity.addMapping(type, "scc_test_" + type.getSimpleName());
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
            String name = "scc_parts_wrench_test:" + id;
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

    private static String itemName(Item item) {
        return Item.itemRegistry.getNameForObject(item);
    }

    private static NBTTagCompound emitterState(ItemKey key, long amount, int mode, long have, boolean lit) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("item", TerminalItemCodec.encodeKey(key));
        tag.setLong("amount", amount);
        tag.setInteger("mode", mode);
        tag.setLong("have", have);
        tag.setBoolean("lit", lit);
        return tag;
    }

    @Test
    public void wrenchTurnsOnlyTheDirectionalPartBlocks() {
        BlockInterface iface = new BlockInterface();
        BlockRequester requester = new BlockRequester();
        BlockWallRedstoneEmitter wall = new BlockWallRedstoneEmitter();
        BlockRedstoneEmitter emitter = new BlockRedstoneEmitter();
        BlockToggleBus toggle = new BlockToggleBus();

        assertTrue(PartWrenchLogic.canTurn(iface));
        assertTrue(PartWrenchLogic.canTurn(requester));
        assertTrue(PartWrenchLogic.canTurn(wall));
        assertFalse(PartWrenchLogic.canTurn(emitter));
        assertFalse(PartWrenchLogic.canTurn(toggle));
        assertTrue(PartWrenchLogic.isPartBlock(iface));
        assertTrue(PartWrenchLogic.isPartBlock(requester));
        assertTrue(PartWrenchLogic.isPartBlock(wall));
        assertTrue(PartWrenchLogic.isPartBlock(emitter));
        assertTrue(PartWrenchLogic.isPartBlock(toggle));

        assertEquals(3, PartWrenchLogic.turnedMeta(iface, 2));
        assertEquals(4, PartWrenchLogic.turnedMeta(iface, 3));
        assertEquals(5, PartWrenchLogic.turnedMeta(iface, 4));
        assertEquals(2, PartWrenchLogic.turnedMeta(iface, 5));
        assertEquals(3, PartWrenchLogic.turnedMeta(requester, 2));
        // The wall emitter turns through all six faces and keeps its lit bit.
        assertEquals(3, PartWrenchLogic.turnedMeta(wall, 2));
        assertEquals(0, PartWrenchLogic.turnedMeta(wall, 5));
        assertEquals(
            3 | BlockWallRedstoneEmitter.META_WALL_LIT,
            PartWrenchLogic.turnedMeta(wall, 2 | BlockWallRedstoneEmitter.META_WALL_LIT));
        assertEquals(-1, PartWrenchLogic.turnedMeta(emitter, 0));
        assertEquals(-1, PartWrenchLogic.turnedMeta(toggle, 1));
        assertEquals("scc.side.north", PartWrenchLogic.sideName(2));
        assertEquals("scc.side.down", PartWrenchLogic.sideName(0));
        assertEquals("scc.side.east", PartWrenchLogic.sideName(5));
    }

    @Test
    public void dismantleNbtKeepsInterfaceContentsAndSettings() {
        Item item = item();
        TileEntityInterface source = new TileEntityInterface();
        source.setFilterEntry(0, "i:" + itemName(item));
        source.setAmount(0, 1234);
        int added = source.addToBuffer(0, new ItemStack(item, 7, 0));
        assertEquals(7, added);
        UUID owner = UUID.randomUUID();
        source.setPlacedBy(owner);

        NBTTagCompound data = PartBlockData.capture(source);
        assertNotNull(data);
        TileEntityInterface restored = new TileEntityInterface();
        assertTrue(PartBlockData.restore(restored, data));
        assertTrue(
            restored.engine()
                .hasTemplate(0));
        assertEquals(
            1234,
            restored.engine()
                .amount(0));
        assertEquals(
            7,
            restored.engine()
                .held(0));
        assertEquals(owner, restored.placedBy());
        assertEquals(
            ItemKey.of(new ItemStack(item, 1, 0)),
            ItemKey.of(
                restored.engine()
                    .heldPrototype(0)));
        // Restoring twice never doubles anything.
        TileEntityInterface second = new TileEntityInterface();
        assertTrue(PartBlockData.restore(second, data));
        assertEquals(
            7,
            second.engine()
                .held(0));
    }

    @Test
    public void itemStackTagCarriesTheTileData() {
        Item item = item();
        TileEntityInterface source = new TileEntityInterface();
        source.setFilterEntry(0, "i:" + itemName(item));
        source.setAmount(0, 99);
        source.addToBuffer(0, new ItemStack(item, 5, 0));
        BlockInterface block = new BlockInterface();
        ItemStack stack = PartBlockData.withTile(block, source);
        assertTrue(stack.hasTagCompound());
        NBTTagCompound data = PartBlockData.tagOf(stack);
        assertNotNull(data);
        TileEntityInterface loaded = new TileEntityInterface();
        assertTrue(PartBlockData.restore(loaded, data));
        assertEquals(
            99,
            loaded.engine()
                .amount(0));
        assertEquals(
            5,
            loaded.engine()
                .held(0));
        assertTrue(
            loaded.engine()
                .hasTemplate(0));
        assertNull(PartBlockData.tagOf(new ItemStack(item, 1, 0)));
    }

    @Test
    public void settingsCardHookCopiesConfigurationButKeepsStock() {
        Item item = item();
        TileEntityInterface source = new TileEntityInterface();
        source.setFilterEntry(0, "i:" + itemName(item));
        source.setAmount(0, 321);
        source.addToBuffer(0, new ItemStack(item, 9, 0));
        NBTTagCompound copied = source.copySettings();
        assertFalse(copied.hasKey("buffer"));

        TileEntityInterface destination = new TileEntityInterface();
        destination.addToBuffer(0, new ItemStack(item, 4, 0));
        assertTrue(destination.pasteSettings(copied));
        assertTrue(
            destination.engine()
                .hasTemplate(0));
        assertEquals(
            321,
            destination.engine()
                .amount(0));
        assertEquals(
            4,
            destination.engine()
                .held(0));
        assertEquals(
            ItemKey.of(new ItemStack(item, 1, 0)),
            ItemKey.of(
                destination.engine()
                    .heldPrototype(0)));
        assertFalse(destination.pasteSettings(null));
        assertEquals(
            4,
            destination.engine()
                .held(0));

        TileEntityRequester requester = new TileEntityRequester();
        requester.setItem(0, ItemKey.of(new ItemStack(item, 1, 0)));
        requester.setAmount(0, 777);
        requester.setInterval(0, 2);
        requester.setBatch(0, 64);
        requester.toggle(0);
        requester.toggleQuiet();
        UUID owner = UUID.randomUUID();
        requester.setOwner(owner);
        NBTTagCompound requesterSettings = requester.copySettings();
        assertFalse(requesterSettings.hasKey("owner"));
        TileEntityRequester other = new TileEntityRequester();
        UUID otherOwner = UUID.randomUUID();
        other.setOwner(otherOwner);
        assertTrue(other.pasteSettings(requesterSettings));
        assertEquals(requester.row(0).item, other.row(0).item);
        assertEquals(777L, other.row(0).amount);
        assertEquals(2, other.row(0).interval);
        assertEquals(64, other.row(0).batch);
        assertTrue(other.row(0).enabled);
        assertTrue(other.quiet());
        assertEquals(otherOwner, other.owner());

        TileEntityRedstoneEmitter emitter = new TileEntityRedstoneEmitter();
        emitter.readFromNBT(emitterState(ItemKey.of(new ItemStack(item, 1, 0)), 512L, 1, 88L, true));
        NBTTagCompound emitterSettings = emitter.copySettings();
        assertFalse(emitterSettings.hasKey("have"));
        assertFalse(emitterSettings.hasKey("lit"));
        TileEntityRedstoneEmitter target = new TileEntityRedstoneEmitter();
        target.readFromNBT(emitterState(ItemKey.of(new ItemStack(item, 1, 0)), 1L, 0, 33L, false));
        assertTrue(target.pasteSettings(emitterSettings));
        assertEquals(512L, target.amount());
        assertEquals(1, target.mode());
        assertEquals(33L, target.have());
        assertFalse(target.lit());
        assertEquals(emitter.item(), target.item());
    }

    @Test
    public void networkReportRowsHaveTonesAndCoreFacts() {
        Block block = new BlockRedstoneEmitter();
        TinyWorld world = new TinyWorld(block, "scc_parts:redstone_emitter");
        world.put(1, 2, 3, new TileEntityRedstoneEmitter());
        world.put(2, 2, 3, new TileEntityRedstoneEmitter());
        NetworkView view = NetworkScanner.scan(world, 1, 2, 3);
        String report = NetworkReport.report(view, 1, 2, 3);
        List<NetworkReport.Row> rows = NetworkReport.parseRows(report);
        assertFalse(rows.isEmpty());
        assertEquals('t', rows.get(0).tone);
        boolean coords = false;
        boolean nodes = false;
        boolean storage = false;
        boolean blocks = false;
        for (NetworkReport.Row row : rows) {
            if ("1 / 2 / 3".equals(row.text)) {
                coords = true;
            }
            if (row.tone == 'n' && (row.text.contains("scc.gui.tool.nodes") || row.text.contains("2"))) {
                nodes = true;
            }
            if (row.text.contains("scc.gui.tool.storage.head")) {
                storage = true;
            }
            if (row.text.contains("scc.gui.tool.blocks.head")) {
                blocks = true;
            }
        }
        assertTrue(coords);
        assertTrue(nodes);
        assertTrue(storage);
        assertTrue(blocks);
        String failed = NetworkReport.report((NetworkView) null, 0, 0, 0);
        boolean hasFailed = false;
        for (NetworkReport.Row row : NetworkReport.parseRows(failed)) {
            if (row.tone == 'b') {
                hasFailed = true;
            }
        }
        assertTrue(hasFailed);
        assertEquals(
            1,
            NetworkReport.parseRows("bad line")
                .size());
    }

    private static final class TinyWorld implements StorageWorld {

        private final Map<String, TileEntity> nodes = new HashMap<String, TileEntity>();
        private final Block block;
        private final String blockName;

        TinyWorld(Block block, String blockName) {
            this.block = block;
            this.blockName = blockName;
        }

        void put(int x, int y, int z, TileEntity tile) {
            nodes.put(x + "," + y + "," + z, tile);
        }

        @Override
        public boolean isLoaded(int x, int y, int z) {
            return nodes.containsKey(x + "," + y + "," + z);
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
            return blockName;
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
}
