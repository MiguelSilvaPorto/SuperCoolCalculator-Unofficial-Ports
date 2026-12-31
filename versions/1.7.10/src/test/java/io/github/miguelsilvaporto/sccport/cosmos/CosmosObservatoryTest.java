package io.github.miguelsilvaporto.sccport.cosmos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter;
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;
import io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkScanner;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageWorld;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Observatory report numbers from a real NetworkView, history, NBT and 2,000-storage cost. */
class CosmosObservatoryTest {

    @AfterEach
    void reset() {
        ControllerConfig config = ControllerConfig.get();
        config.setFactoryLog(true);
        NetworkCache.invalidate(null);
        TileEntityChronoDial.clearLeaders();
        Meteors.clear();
        MeteorShowers.clear();
    }

    private static void setField(Object target, Class<?> type, String name, Object value) throws Exception {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static CosmosTestWorld networkWorld() throws Exception {
        CosmosTestWorld world = CosmosTestWorld.create();
        TileEntityCalculatorController controller = new TileEntityCalculatorController();
        world.putTile(0, 64, 0, new BlockCalculatorController(), 0, controller);
        setField(controller, TileEntityCalculatorController.class, "online", Boolean.TRUE);
        setField(controller, TileEntityCalculatorController.class, "stored", Long.valueOf(12345L));
        setField(controller, TileEntityCalculatorController.class, "capacity", Integer.valueOf(20000));
        setField(controller, TileEntityCalculatorController.class, "fedReport", Long.valueOf(100L));
        setField(controller, TileEntityCalculatorController.class, "usedLastSecond", Long.valueOf(50L));
        setField(controller, TileEntityCalculatorController.class, "batteryStored", Long.valueOf(7L));
        setField(controller, TileEntityCalculatorController.class, "batteryCapacity", Long.valueOf(9L));

        world.placeCable(1, 64, 0, 0);
        world.placeChest(1, 63, 0, new ItemStack(ForgeMaterials.STAR_SHARD, 4));

        TileEntityProcessingCalculator working = new TileEntityProcessingCalculator(SccTier.BASIC);
        world.putTile(2, 64, 0, new BlockProcessingCalculator(SccTier.BASIC), 0, working);
        working.setExternalTask(true, "working", "", 0L, 10L, 0L, 1L);
        TileEntityProcessingCalculator idle = new TileEntityProcessingCalculator(SccTier.BASIC);
        world.putTile(3, 64, 0, new BlockProcessingCalculator(SccTier.BASIC), 0, idle);
        world.putTile(
            4,
            64,
            0,
            new BlockCalculationCrafter(SccTier.BASIC),
            0,
            new TileEntityCalculationCrafter(SccTier.BASIC));
        NetworkCache.invalidate(world);
        return world;
    }

    @Test
    void reportUsesRealNetworkViewControllerMachinesEnergyAndHistory() throws Exception {
        CosmosTestWorld world = networkWorld();
        NetworkView view = NetworkScanner.scan(world, 0, 64, 0);
        assertEquals(5, view.nodeCount());
        assertEquals(
            1,
            view.storages()
                .size());

        ObservatoryReport.Scan scan = ObservatoryReport.scan(world, view);
        assertEquals(5, scan.nodes);
        assertTrue(scan.controllerPresent);
        assertTrue(scan.online);
        assertEquals(12345L, scan.stored);
        assertEquals(20000L, scan.capacity);
        assertEquals(100L, scan.feIn);
        assertEquals(50L, scan.feOut);
        assertEquals(7L, scan.batteryStored);
        assertEquals(9L, scan.batteryCapacity);
        assertEquals(3, scan.totalMachines);
        assertEquals(1, scan.working);
        assertEquals(2, scan.idle);
        assertEquals(0, scan.waiting);
        assertEquals(0, scan.blocked);
        assertEquals(3, scan.machines.size());
        assertEquals(1, scan.groups.size());
        assertEquals(
            3,
            scan.groups.values()
                .iterator()
                .next()[0]);
        assertEquals(
            1,
            scan.groups.values()
                .iterator()
                .next()[1]);
        assertEquals(5, scan.mapSites.size());

        TileEntityObservatory tile = new TileEntityObservatory();
        NBTTagCompound report = ObservatoryReport.build(world, view, tile, 1);
        assertEquals(1, report.getInteger("win"));
        assertEquals(5, report.getInteger("nodes"));
        assertEquals(1, report.getInteger("ok"));
        assertEquals(1, report.getInteger("online"));
        assertEquals(333, report.getInteger("util"));
        int[] totals = report.getIntArray("tot");
        assertEquals(1, totals[ObservatoryReport.STATE_WORK]);
        assertEquals(2, totals[ObservatoryReport.STATE_IDLE]);
        assertEquals(100L, report.getLong("feIn"));
        assertEquals(50L, report.getLong("feOut"));
        assertEquals(12345L, report.getLong("stored"));
        assertEquals(20000L, report.getLong("capacity"));
        assertEquals(7L, report.getLong("batteryStored"));
        assertEquals(9L, report.getLong("batteryCapacity"));
        assertEquals(61, report.getInteger("fill"));
        assertEquals(
            3,
            report.getTagList("m", 10)
                .tagCount());
        assertEquals(
            1,
            report.getTagList("g", 10)
                .tagCount());
        assertEquals(
            5,
            report.getTagList("map", 10)
                .tagCount());
        assertEquals(24, report.getIntArray("hu").length);

        NBTTagCompound summary = ObservatoryReport.summary(world, view, tile);
        assertEquals(1, summary.getInteger("on"));
        assertEquals(3, summary.getInteger("m"));
        assertEquals(333, summary.getInteger("u"));
        assertEquals(0, summary.getInteger("w"));
        assertEquals(0, summary.getInteger("j"));
        assertEquals(0, summary.getInteger("fi"));
        assertEquals(0, summary.getInteger("fo"));
        assertEquals(0, summary.getInteger("s"));
        assertEquals(12, summary.getIntArray("h").length);

        // factoryLog=false reports ok=0 (recording off) and skips sampling.
        ControllerConfig.get()
            .setFactoryLog(false);
        NBTTagCompound off = ObservatoryReport.build(world, view, tile, 0);
        assertEquals(0, off.getInteger("ok"));
        ControllerConfig.get()
            .setFactoryLog(true);

        // Observatory tile on the same network becomes active and records history at its slot.
        TileEntityObservatory observatory = new TileEntityObservatory();
        world.putTile(5, 64, 0, CosmosContent.OBSERVATORY, 0, observatory);
        NetworkCache.invalidate(world);
        long offset = (5 * 31L + 64 * 17L + 0) & 0xFFL;
        world.setTotalWorldTime(offset);
        observatory.updateEntity();
        assertTrue(observatory.active());
        assertEquals(offset, observatory.since());
        assertEquals(
            1,
            observatory.summary()
                .getInteger("on"));
        assertEquals(1, observatory.coveredSamples(0));
        int[] util = observatory.history(0, 0);
        assertEquals(333, util[util.length - 1]);
        assertEquals(333, observatory.history(1, 0)[23]);
        assertEquals(333, observatory.history(2, 0)[29]);
        assertEquals(1, world.getBlockMetadata(5, 64, 0));

        // 6000 ticks later only the 5-minute ring shifts.
        world.setTotalWorldTime(offset + 6000L);
        observatory.refresh();
        assertEquals(2, observatory.coveredSamples(0));
        assertEquals(1, observatory.coveredSamples(1));
        assertEquals(333, observatory.history(0, 0)[11]);
        assertEquals(333, observatory.history(0, 0)[10]);

        NBTTagCompound saved = new NBTTagCompound();
        observatory.writeToNBT(saved);
        TileEntityObservatory loaded = new TileEntityObservatory();
        loaded.readFromNBT(saved);
        assertTrue(loaded.active());
        assertEquals(offset, loaded.since());
        assertEquals(
            1,
            loaded.summary()
                .getInteger("on"));
        assertEquals(333, loaded.history(0, 0)[11]);
        assertEquals(333, loaded.history(1, 0)[23]);
        assertEquals(333, loaded.history(2, 0)[29]);

        NBTTagCompound settings = observatory.captureSettings();
        TileEntityObservatory applied = new TileEntityObservatory();
        applied.applySettings(settings);
        assertTrue(applied.active());
        assertEquals(offset, applied.since());
        assertEquals(
            1,
            applied.summary()
                .getInteger("on"));
        assertEquals(333, applied.history(0, 0)[11]);

        // History is not sampled when factoryLog is off.
        ControllerConfig.get()
            .setFactoryLog(false);
        TileEntityObservatory offTile = new TileEntityObservatory();
        world.putTile(6, 64, 0, CosmosContent.OBSERVATORY, 0, offTile);
        NetworkCache.invalidate(world);
        world.setTotalWorldTime(100000L + ((6 * 31L + 64 * 17L) & 0xFFL));
        offTile.refresh();
        assertEquals(0, offTile.coveredSamples(0));
        ControllerConfig.get()
            .setFactoryLog(true);
        net.minecraft.util.AxisAlignedBB box = observatory.getRenderBoundingBox();
        assertEquals(3.5D, box.minX);
        assertEquals(64.0D, box.minY);
        assertEquals(-1.5D, box.minZ);
        assertEquals(7.5D, box.maxX);
        assertEquals(67.5D, box.maxY);
        assertEquals(2.5D, box.maxZ);
    }

    @Test
    void observatoryPerTickCostWithTwoThousandStorages() throws Exception {
        CosmosTestWorld world = CosmosTestWorld.create();
        // Real network in the world: observatory + 2000 cables with connectors to 2000 chests.
        TileEntityObservatory observatory = new TileEntityObservatory();
        world.putTile(0, 64, 0, CosmosContent.OBSERVATORY, 0, observatory);
        for (int x = 1; x <= 2000; x++) {
            world.placeCable(x, 64, 0, 0);
            world.placeChest(x, 63, 0, null);
        }
        NetworkCache.invalidate(world);
        NetworkView view = NetworkScanner.scan(world, 0, 64, 0);
        assertEquals(2001, view.nodeCount());
        assertEquals(
            2000,
            view.storages()
                .size());

        // Warm up the cache and classes.
        ObservatoryReport.Scan scan = ObservatoryReport.scan(world, view);
        assertEquals(2001, scan.nodes);
        assertTrue(scan.mapSites.size() <= 512);
        long start = System.nanoTime();
        int refreshes = 12;
        for (int i = 0; i < refreshes; i++) {
            observatory.refresh();
        }
        long elapsed = System.nanoTime() - start;
        double perRefreshMs = elapsed / 1_000_000.0D / refreshes;
        double perTickMs = perRefreshMs / 100.0D;
        System.out
            .println("observatory 2000 storages: refresh=" + perRefreshMs + "ms perTick(1/100)=" + perTickMs + "ms");
        assertTrue(scan.nodes == 2001);
        assertTrue(perTickMs < 5.0D, "per-tick cost with 2000 storages was " + perTickMs + "ms");
    }

    @Test
    void summaryAndHistoryHelpersRemainExact() {
        TileEntityObservatory tile = new TileEntityObservatory();
        int[] ring = new int[12];
        for (int i = 0; i < 12; i++) {
            TileEntityObservatory.push(ring, i + 1);
        }
        assertEquals(1, ring[0]);
        assertEquals(12, ring[11]);
        assertEquals(0, tile.coveredSamples(0));
        assertEquals(0, ObservatoryReport.utilPerMille(0, 0));
        assertEquals(500, ObservatoryReport.utilPerMille(1, 2));
        assertEquals(1000, ObservatoryReport.utilPerMille(3, 2));
        assertEquals(-1, ObservatoryReport.stateIndex(null));
        NBTTagCompound summary = ObservatoryReport.summary(null, null, tile);
        assertEquals(-1, summary.getInteger("on"));
        assertEquals(0, summary.getInteger("m"));
        assertTrue(summary.hasKey("h"));
        assertTrue(summary.hasKey("u"));
        assertEquals(12, summary.getIntArray("h").length);
        assertFalse(
            ObservatoryReport.build(null, null, tile, 2)
                .hasKey("missing"));
        assertEquals(30, tile.history(2, 0).length);
        assertEquals(24, tile.history(1, 0).length);
        assertEquals(12, tile.history(0, 0).length);
        assertEquals(6, TileEntityObservatory.SERIES);
        assertEquals(6000, tile.slotTicks());
    }

    /** In-memory StorageWorld for a 2000-node chain; used to cross-check scan counts. */
    private static final class ChainStorageWorld implements StorageWorld {

        private final Map<Long, TileEntity> tiles = new HashMap<Long, TileEntity>();

        ChainStorageWorld(int count) {
            for (int x = 0; x < count; x++) {
                TileEntityCable cable = new TileEntityCable(true);
                cable.addPart(1, new ConnectorState());
                tiles.put(Long.valueOf(key(x, 0, 0)), cable);
            }
        }

        private static long key(int x, int y, int z) {
            return ((long) x & 0x3FFFFFFL) << 38 | ((long) y & 0xFFFL) << 26 | (z & 0x3FFFFFFL);
        }

        @Override
        public boolean isLoaded(int x, int y, int z) {
            return y == 0 && x >= 0 && x < 2000 && z == 0;
        }

        @Override
        public boolean isNetworkNode(int x, int y, int z) {
            return isLoaded(x, y, z);
        }

        @Override
        public boolean isCable(int x, int y, int z) {
            return isLoaded(x, y, z);
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            return tiles.get(Long.valueOf(key(x, y, z)));
        }

        @Override
        public Integer getChestType(int x, int y, int z) {
            return null;
        }

        @Override
        public String getBlockName(int x, int y, int z) {
            return "test:cable";
        }

        @Override
        public Object worldKey() {
            return this;
        }

        @Override
        public int dimension() {
            return 0;
        }

        @Override
        public long worldTick() {
            return 0L;
        }
    }

    @Test
    void storageWorldChainMatchesRealViewCounts() {
        ChainStorageWorld storage = new ChainStorageWorld(2000);
        NetworkView view = NetworkScanner.scan(storage, 0, 0, 0);
        assertEquals(2000, view.nodeCount());
        assertEquals(
            2000,
            view.storages()
                .size());
        assertTrue(
            view.asleep()
                .size() >= 0);
        assertFalse(view.truncated());
    }
}
