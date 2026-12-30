package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;

import org.junit.jupiter.api.Test;

import gregtech.test.FakeHatchless.FakeBaseMetaTileEntity;
import gregtech.test.FakeHatchless.FakeMTECokeOvenMeta;
import gregtech.test.FakeMultiTile;
import gregtech.test.FakeMultiTile.FakeBus;
import gregtech.test.FakeMultiTile.FakeHatch;
import gregtech.test.FakeMultiTile.FakePartTile;
import gregtech.test.TestMultiTarget;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import sun.misc.Unsafe;

/** Controller-or-hatch resolution, shared/orphan refusal, structure sync, Info data and probe. */
class MultiblockStructureAndInfoTest {

    private static final String TYPE = "gregtech:gt.recipe.chemical_reactor";
    private static final String TEST_BLOCK_NAME = "scc_processing_test:structure_block";
    private static final Block TEST_BLOCK = registerBlock(TEST_BLOCK_NAME, 24150);

    @SuppressWarnings("unchecked")
    private static Block registerBlock(String name, int id) {
        try {
            Block block = new Block(Material.rock) {};
            block.setBlockName(name);
            RegistryNamespaced registry = Block.blockRegistry;
            Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
            objectsField.setAccessible(true);
            Map<String, Block> objects = (Map<String, Block>) objectsField.get(registry);
            objects.put(name, block);
            Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            idMapField.setAccessible(true);
            ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) idMapField.get(registry);
            idMap.func_148746_a(block, id);
            return block;
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static TaughtRecipe itemRecipe(Item output, Item input) {
        return new TaughtRecipe(
            "info-recipe",
            TYPE,
            key(output),
            1,
            Collections.singletonList(new RecipeIngredient(key(input), 2, false)));
    }

    private static FakeMultiTile readyTile(FakeBus bus, FakeBus output, FakeHatch inHatch, FakeHatch outHatch) {
        FakeMultiTile tile = new FakeMultiTile();
        tile.meta.mInputBusses.add(bus);
        tile.meta.mOutputBusses.add(output);
        tile.meta.mInputHatches.add(inHatch);
        tile.meta.mOutputHatches.add(outHatch);
        tile.meta.mEnergyHatches.add(new Object());
        bus.watchers.add(tile.meta);
        inHatch.watchers.add(tile.meta);
        outHatch.watchers.add(tile.meta);
        return tile;
    }

    @Test
    void unchangedFlagsAndListsDoNotProbeTilesOnEveryRefresh() {
        FakeBus input = new FakeBus(2);
        FakeBus output = new FakeBus(2);
        FakeHatch inHatch = new FakeHatch(8000);
        FakeHatch outHatch = new FakeHatch(8000);
        FakeMultiTile tile = readyTile(input, output, inHatch, outHatch);
        FakePartTile inputTile = new FakePartTile(input);
        FakePartTile outputTile = new FakePartTile(output);
        FakePartTile inHatchTile = new FakePartTile(inHatch);
        FakePartTile outHatchTile = new FakePartTile(outHatch);
        input.tile = inputTile;
        output.tile = outputTile;
        inHatch.tile = inHatchTile;
        outHatch.tile = outHatchTile;
        tile.meta.tile = tile;
        TestMultiTarget target = TestMultiTarget.wrap(tile, "probe-count");
        MultiblockStructure structure = target.structure();
        assertNotNull(structure);
        tile.metaProbes = 0;
        inputTile.metaProbes = 0;
        outputTile.metaProbes = 0;
        inHatchTile.metaProbes = 0;
        outHatchTile.metaProbes = 0;
        for (int i = 0; i < 5; i++) {
            assertTrue(structure.refresh(tile));
        }
        assertEquals(0, tile.metaProbes, "controller is not probed while flags and lists are unchanged");
        assertEquals(
            0,
            inputTile.metaProbes + outputTile.metaProbes + inHatchTile.metaProbes + outHatchTile.metaProbes,
            "parts are not probed while flags and lists are unchanged");

        FakeBus added = new FakeBus(1);
        FakePartTile addedTile = new FakePartTile(added);
        added.tile = addedTile;
        added.watchers.add(tile.meta);
        tile.meta.mInputBusses.add(added);
        tile.meta.mUpdate++;
        assertTrue(structure.refresh(tile));
        assertEquals(2, structure.numberOf(MultiblockStructure.Role.INPUT_BUS, added));
    }

    @Test
    void controllerAndHatchResolveTheSameNumberedStructureAndRefreshLists() {
        FakeBus input = new FakeBus(2);
        FakeBus output = new FakeBus(2);
        FakeHatch inHatch = new FakeHatch(8000);
        FakeHatch outHatch = new FakeHatch(8000);
        FakeMultiTile tile = readyTile(input, output, inHatch, outHatch);
        TestMultiTarget fromController = TestMultiTarget.wrap(tile, "controller");
        assertNull(fromController.refusal(itemRecipe(item("info_out_a"), item("info_in_a"))));
        MultiblockStructure structure = fromController.structure();
        assertNotNull(structure);
        assertTrue(structure.formed());
        assertEquals(tile.meta, structure.controllerMeta());
        assertEquals(1, structure.numberOf(MultiblockStructure.Role.INPUT_BUS, input));
        assertEquals(1, structure.numberOf(MultiblockStructure.Role.OUTPUT_BUS, output));
        assertEquals(1, structure.numberOf(MultiblockStructure.Role.INPUT_HATCH, inHatch));
        assertEquals(1, structure.numberOf(MultiblockStructure.Role.OUTPUT_HATCH, outHatch));
        assertEquals(1, structure.numberOf(MultiblockStructure.Role.ENERGY_HATCH, tile.meta.mEnergyHatches.get(0)));

        FakePartTile partTile = new FakePartTile(input);
        TestMultiTarget fromBus = TestMultiTarget.wrapPart(partTile, "bus-side", TYPE, tile.map);
        assertNotNull(fromBus.structure());
        assertEquals(tile.meta, fromBus.machineIdentity());
        assertEquals(TYPE, fromBus.machineType());
        assertTrue(fromController.claim("owner-a"));
        assertFalse(fromBus.claim("owner-b"), "controller and hatch claim the same multiblock owner");
        assertTrue(fromBus.claim("owner-a"));
        fromBus.release("owner-a");
        assertNull(fromController.owner());

        // A new bus appears only when the controller list/update signature changes.
        FakeBus secondBus = new FakeBus(1);
        secondBus.watchers.add(tile.meta);
        tile.meta.mInputBusses.add(secondBus);
        tile.meta.mUpdate++;
        assertTrue(structure.refresh(tile));
        assertEquals(2, structure.numberOf(MultiblockStructure.Role.INPUT_BUS, secondBus));
        assertEquals(1, structure.numberOf(MultiblockStructure.Role.INPUT_BUS, input));
        List<StructuredTarget.StructureLine> lines = fromController.structureLines();
        assertTrue(lines.size() >= 6);
        assertTrue(
            lines.stream()
                .anyMatch(line -> line.role == MultiblockStructure.Role.INPUT_BUS && line.number == 2));

        String state = fromController.structureStateKey();
        assertEquals("scc_processing.structure.formed", state);
        tile.meta.mMachine = false;
        assertEquals("scc_processing.refusal.not_formed", fromController.structureStateKey());
        tile.meta.mMachine = true;
        assertEquals("scc_processing.structure.formed", fromController.structureStateKey());
    }

    @Test
    void orphanAndSharedHatchesAreRefusedAndNeverFallBackToAChest() {
        FakeBus sharedBus = new FakeBus(2);
        FakeBus output = new FakeBus(2);
        FakeHatch inHatch = new FakeHatch(8000);
        FakeHatch outHatch = new FakeHatch(8000);
        FakeMultiTile first = readyTile(sharedBus, output, inHatch, outHatch);
        TestMultiTarget firstTarget = TestMultiTarget.wrap(first, "first");
        assertNotNull(firstTarget);
        MultiblockStructure.clearCache();
        // Rebuild registrations after clearing the cache.
        firstTarget = TestMultiTarget.wrap(first, "first");
        FakeMultiTile second = new FakeMultiTile();
        second.meta.mInputBusses.add(sharedBus);
        second.meta.mOutputBusses.add(new FakeBus(2));
        second.meta.mEnergyHatches.add(new Object());
        TestMultiTarget secondTarget = TestMultiTarget.wrap(second, "second");
        assertNotNull(secondTarget);

        FakePartTile sharedTile = new FakePartTile(sharedBus);
        TestMultiTarget shared = TestMultiTarget.wrapPart(sharedTile, "shared", TYPE, first.map);
        assertNotNull(shared);
        String refused = shared.refusal(itemRecipe(item("shared_out"), item("shared_in")));
        assertNotNull(refused);
        assertTrue(refused.contains("refusal.shared_hatch"), refused);
        MachineTarget wrapped = MachineTargets.wrap(sharedTile, "shared-hint", "gregtech:gt.blockmachines");
        assertTrue(wrapped instanceof GregTechMultiTarget, "shared hatch is not treated as a chest");

        FakeBus orphanBus = new FakeBus(2);
        FakePartTile orphanTile = new FakePartTile(orphanBus);
        TestMultiTarget orphan = TestMultiTarget.wrapPart(orphanTile, "orphan", TYPE, first.map);
        assertNotNull(orphan);
        String orphanRefusal = orphan.refusal(itemRecipe(item("orphan_out"), item("orphan_in")));
        assertNotNull(orphanRefusal);
        assertTrue(orphanRefusal.contains("refusal.hatch_not_attached"), orphanRefusal);
        assertTrue(
            MachineTargets.wrap(orphanTile, "orphan-hint", "gregtech:gt.blockmachines") instanceof GregTechMultiTarget,
            "orphan hatch is not treated as a chest");
    }

    @Test
    void hatchlessInfoUsesTheWorldTileForAPlainMetaObject() {
        FakeMTECokeOvenMeta meta = new FakeMTECokeOvenMeta();
        FakeBaseMetaTileEntity tile = new FakeBaseMetaTileEntity(meta);
        MapWorld world = MapWorld.create();
        world.put(3, 6, 5, TEST_BLOCK, tile);
        HatchlessMultiblockTarget target = HatchlessMultiblockTarget.wrap(tile, "real-coke-oven");
        assertNotNull(target);
        assertEquals(TEST_BLOCK_NAME, target.structureBlockName());
        List<StructuredTarget.StructureLine> lines = target.structureLines();
        assertEquals(1, lines.size());
        assertEquals(MultiblockStructure.Role.CONTROLLER, lines.get(0).role);
        assertEquals(1, lines.get(0).number);
        assertEquals(3, lines.get(0).x);
        assertEquals(6, lines.get(0).y);
        assertEquals(5, lines.get(0).z);
        assertTrue(lines.get(0).usable);
        assertEquals("scc_processing.structure.formed", target.structureStateKey());
    }

    @Test
    void sharedBusIsRefusedWhenWrappingTheControllerToo() {
        FakeBus sharedBus = new FakeBus(2);
        FakeMultiTile first = new FakeMultiTile();
        first.meta.mInputBusses.add(sharedBus);
        first.meta.mOutputBusses.add(new FakeBus(2));
        first.meta.mEnergyHatches.add(new Object());
        sharedBus.watchers.add(first.meta);
        FakeMultiTile second = new FakeMultiTile();
        second.meta.mInputBusses.add(sharedBus);
        second.meta.mOutputBusses.add(new FakeBus(2));
        second.meta.mEnergyHatches.add(new Object());
        sharedBus.watchers.add(second.meta);

        TestMultiTarget target = TestMultiTarget.wrap(first, "first-shared");
        assertNotNull(target);
        String refusal = target.refusal(itemRecipe(item("shared_ctrl_out"), item("shared_ctrl_in")));
        assertNotNull(refusal);
        assertTrue(refusal.contains("shared_hatch"), refusal);
        assertNotNull(
            TestMultiTarget.wrapPart(new FakePartTile(sharedBus), "shared-bus", TYPE, first.map)
                .refusal(itemRecipe(item("shared_ctrl_out2"), item("shared_ctrl_in2"))));
    }

    @Test
    void syncSnapshotRepeatSettingProbeMessageAndProbeResolverWork() {
        MapWorld world = MapWorld.create();
        FakeBus input = new FakeBus(2);
        FakeBus output = new FakeBus(2);
        FakeHatch inHatch = new FakeHatch(8000);
        FakeHatch outHatch = new FakeHatch(8000);
        FakeMultiTile controller = readyTile(input, output, inHatch, outHatch);
        world.put(0, 0, 0, TEST_BLOCK, controller);
        FakePartTile busTile = new FakePartTile(input);
        world.put(1, 0, 0, TEST_BLOCK, busTile);

        TileEntityProcessingCalculator calc = new TileEntityProcessingCalculator(SccTier.BASIC);
        world.put(0, 1, 0, TEST_BLOCK, calc);
        assertEquals(world, calc.getWorldObj());
        assertEquals(controller, world.getTileEntity(0, 0, 0));
        assertEquals(TEST_BLOCK, world.getBlock(0, 0, 0));
        assertEquals(0, calc.xCoord);
        assertEquals(1, calc.yCoord);
        assertEquals(0, calc.zCoord);
        assertTrue(world.blockExists(0, 1, 0));
        assertTrue(world.blockExists(0, 0, 0));
        assertEquals(0, calc.facing());
        assertEquals(0, calc.targetX());
        assertEquals(0, calc.targetY());
        assertEquals(0, calc.targetZ());
        String stoneName = Block.blockRegistry.getNameForObject(TEST_BLOCK);
        assertEquals(TEST_BLOCK_NAME, stoneName);
        assertNotNull(
            MachineTargets.wrap(controller, "direct-2", stoneName, net.minecraftforge.common.util.ForgeDirection.UP),
            "direct wrap with the registry name");
        assertNotNull(
            MachineTargets.wrap(
                controller,
                "direct-wrap",
                "minecraft:stone",
                net.minecraftforge.common.util.ForgeDirection.NORTH),
            "direct wrap of the fake controller");
        MachineTarget directCalcId = MachineTargets.wrap(
            controller,
            "calculator:0,1,0:" + stoneName,
            stoneName,
            net.minecraftforge.common.util.ForgeDirection.UP);
        assertNotNull(directCalcId, "direct wrap with the calculator id");
        assertNotNull(calc.machineInFront(), "calculator must see the fake multiblock in front");
        NBTTagCompound sync = calc.syncTag();
        assertEquals(TEST_BLOCK_NAME, sync.getString("structureBlock"));
        assertEquals("scc_processing.structure.formed", sync.getString("structureState"));
        NBTTagList parts = sync.getTagList("structureParts", 10);
        assertEquals(5, parts.tagCount());
        Set<String> roles = new HashSet<String>();
        for (int i = 0; i < parts.tagCount(); i++) {
            NBTTagCompound one = parts.getCompoundTagAt(i);
            roles.add(one.getString("role"));
            assertTrue(one.hasKey("number"));
            assertTrue(one.hasKey("usable"));
        }
        assertTrue(roles.contains("in_bus"));
        assertTrue(roles.contains("out_bus"));
        assertTrue(roles.contains("in_hatch"));
        assertTrue(roles.contains("out_hatch"));
        assertTrue(roles.contains("energy"));

        ProcessingClientState.clear();
        ProcessingClientState.put(new ProcessingSyncMessage(0, 0, 1, 0, sync));
        ProcessingClientState.Snapshot snapshot = ProcessingClientState.get(0, 0, 1, 0);
        assertNotNull(snapshot);
        assertEquals(TEST_BLOCK_NAME, snapshot.structureBlock());
        assertEquals("scc_processing.structure.formed", snapshot.structureState());
        assertEquals(
            5,
            snapshot.structureParts()
                .size());
        assertFalse(
            snapshot.settings()
                .repeatSame());
        ProcessingSettings settings = new ProcessingSettings();
        settings.setRepeatSame(true);
        assertTrue(
            settings.copy()
                .repeatSame());
        ProcessingSettings loaded = new ProcessingSettings();
        loaded.readFromNBT(settings.writeToNBT());
        assertTrue(loaded.repeatSame());
        loaded.reset();
        assertFalse(loaded.repeatSame());

        MultiblockProbe.Result controllerResult = MultiblockProbe.resolve(world, 0, 0, 0);
        assertNotNull(controllerResult);
        assertEquals("controller", controllerResult.roleId);
        assertEquals(0, controllerResult.number);
        assertEquals("", controllerResult.stateKey);

        MultiblockProbe.Result busResult = MultiblockProbe.resolve(world, 1, 0, 0);
        assertNotNull(busResult);
        assertEquals("in_bus", busResult.roleId);
        assertEquals(1, busResult.number);
        assertEquals("", busResult.stateKey);

        // Unloaded chunk is not read by the probe.
        world.unload(0, 0, 0);
        assertNull(MultiblockProbe.resolve(world, 0, 0, 0));
        world.load(0, 0, 0);

        MultiblockProbeReplyMessage reply = new MultiblockProbeReplyMessage(0, 1, 0, 0, "in_bus", 1, "");
        io.netty.buffer.ByteBuf buf = io.netty.buffer.Unpooled.buffer();
        reply.toBytes(buf);
        MultiblockProbeReplyMessage decoded = new MultiblockProbeReplyMessage();
        decoded.fromBytes(buf);
        assertTrue(decoded.isValid());
        assertEquals(0, decoded.dimension());
        assertEquals(1, decoded.x());
        assertEquals("in_bus", decoded.roleId());
        assertEquals(1, decoded.number());
        assertEquals("", decoded.stateKey());
        ProcessingClientState.putProbe(
            decoded.dimension(),
            decoded.x(),
            decoded.y(),
            decoded.z(),
            decoded.roleId(),
            decoded.number(),
            decoded.stateKey());
        ProcessingClientState.Probe probe = ProcessingClientState.probe(0, 1, 0, 0);
        assertNotNull(probe);
        assertEquals("in_bus", probe.roleId);
        assertEquals(1, probe.number);
        ProcessingClientState.removeProbe(0, 1, 0, 0);
        assertNull(ProcessingClientState.probe(0, 1, 0, 0));
        ProcessingClientState.clear();
    }

    private static final class MapWorld extends World {

        private static final Unsafe UNSAFE;

        static {
            try {
                Field field = Unsafe.class.getDeclaredField("theUnsafe");
                field.setAccessible(true);
                UNSAFE = (Unsafe) field.get(null);
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }

        private Map<Long, Block> blocks;
        private Map<Long, Integer> metadata;
        private Map<Long, TileEntity> tiles;
        private Set<Long> unloaded;
        private GameRules rules;
        private long time;

        private MapWorld() {
            super(null, "", (WorldSettings) null, (WorldProvider) null, null);
        }

        static MapWorld create() {
            try {
                MapWorld world = (MapWorld) UNSAFE.allocateInstance(MapWorld.class);
                world.blocks = new HashMap<Long, Block>();
                world.metadata = new HashMap<Long, Integer>();
                world.tiles = new HashMap<Long, TileEntity>();
                world.unloaded = new HashSet<Long>();
                world.rules = new GameRules();
                world.isRemote = false;
                world.rand = new Random(11L);
                return world;
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }

        private static long key(int x, int y, int z) {
            return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
        }

        void put(int x, int y, int z, Block block, TileEntity tile) {
            time++;
            long key = key(x, y, z);
            blocks.put(Long.valueOf(key), block);
            metadata.put(Long.valueOf(key), Integer.valueOf(0));
            unloaded.remove(Long.valueOf(key));
            if (tile != null) {
                tiles.put(Long.valueOf(key), tile);
                tile.xCoord = x;
                tile.yCoord = y;
                tile.zCoord = z;
                tile.blockType = block;
                tile.setWorldObj(this);
            }
        }

        void unload(int x, int y, int z) {
            time++;
            unloaded.add(Long.valueOf(key(x, y, z)));
        }

        void load(int x, int y, int z) {
            time++;
            unloaded.remove(Long.valueOf(key(x, y, z)));
        }

        @Override
        public boolean blockExists(int x, int y, int z) {
            return !unloaded.contains(Long.valueOf(key(x, y, z)));
        }

        @Override
        public Block getBlock(int x, int y, int z) {
            return blocks.get(Long.valueOf(key(x, y, z)));
        }

        @Override
        public int getBlockMetadata(int x, int y, int z) {
            Integer value = metadata.get(Long.valueOf(key(x, y, z)));
            return value == null ? 0 : value.intValue();
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            return tiles.get(Long.valueOf(key(x, y, z)));
        }

        @Override
        public boolean setBlockMetadataWithNotify(int x, int y, int z, int meta, int flags) {
            long at = key(x, y, z);
            if (!blocks.containsKey(Long.valueOf(at))) {
                return false;
            }
            metadata.put(Long.valueOf(at), Integer.valueOf(meta));
            return true;
        }

        @Override
        public void markBlockForUpdate(int x, int y, int z) {}

        @Override
        public void markTileEntityChunkModified(int x, int y, int z, TileEntity tile) {}

        @Override
        public void func_147453_f(int x, int y, int z, Block block) {}

        @Override
        public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {}

        @Override
        public void playSoundEffect(double x, double y, double z, String sound, float volume, float pitch) {}

        @Override
        public long getTotalWorldTime() {
            return time;
        }

        @Override
        public long getWorldTime() {
            return time;
        }

        @Override
        public GameRules getGameRules() {
            return rules;
        }

        @Override
        public boolean spawnEntityInWorld(Entity entity) {
            return false;
        }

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
}
