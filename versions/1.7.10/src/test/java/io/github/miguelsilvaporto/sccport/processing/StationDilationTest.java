package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.block.BlockAnvil;
import net.minecraft.block.BlockEnchantmentTable;
import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Station settings, experience math, time dilation and the new sync snapshot fields. */
class StationDilationTest {

    private static final class TestAnvil extends BlockAnvil {

        TestAnvil() {
            super();
        }
    }

    private static final class TestEnchantTable extends BlockEnchantmentTable {

        TestEnchantTable() {
            super();
        }
    }

    @Test
    void stationSettingsClampRoundTripAndKnowTheirBlocks() {
        assertEquals(TableStation.NONE, TableStation.kindOf(null));
        assertEquals(TableStation.ANVIL, TableStation.kindOf(new TestAnvil()));
        assertEquals(TableStation.ENCHANT, TableStation.kindOf(new TestEnchantTable()));

        TableStation station = new TableStation();
        assertEquals(1, station.keep());
        assertEquals(TableStation.MAX_LEVELS, station.maxLevels());
        assertEquals(TableStation.SLOT_BEST, station.slotMode());
        assertFalse(station.anvilLost());
        assertTrue(station.isEmpty());

        station.setItem(0, key(item("station_item")));
        station.setItem(1, key(item("station_extra")));
        assertFalse(station.isEmpty());
        assertEquals("scc_processing.station.ready", station.statusKey());
        station.adjustKind(false, 1, true, false);
        assertEquals(9, station.keep());
        station.adjustKind(false, -1, false, true);
        assertEquals(0, station.keep());
        station.adjustKind(false, -1, true, true);
        assertEquals(0, station.keep(), "keep never goes below zero");
        station.adjustKind(false, 1, true, true);
        assertEquals(64, station.keep());
        for (int i = 0; i < 200; i++) {
            station.adjustKind(false, 1, false, true);
        }
        assertEquals(TableStation.MAX_KEEP, station.keep(), "keep stops at its maximum");
        station.adjustKind(true, 1, true, false);
        assertEquals(TableStation.MAX_LEVELS, station.maxLevels());
        station.adjustKind(true, -1, true, true);
        assertEquals(1, station.maxLevels());
        for (int i = 0; i < 3; i++) {
            station.adjustKind(false, 1, false, false);
        }
        station.cycleSlot();
        assertEquals(1, station.slotMode());
        station.cycleSlot();
        assertEquals(2, station.slotMode());
        station.cycleSlot();
        station.cycleSlot();
        assertEquals(0, station.slotMode(), "the option cycles through 0..3");
        station.setAnvilLost(true);
        station.setAnvilFacing(4);
        station.say("scc_processing.station.nexp", 2, 17);

        NBTTagCompound tag = station.writeToNBT();
        TableStation loaded = TableStation.readFromNBT(tag);
        assertEquals(station.item(), loaded.item());
        assertEquals(station.extra(), loaded.extra());
        assertEquals(station.keep(), loaded.keep());
        assertEquals(station.maxLevels(), loaded.maxLevels());
        assertEquals(station.slotMode(), loaded.slotMode());
        assertEquals(station.anvilLost(), loaded.anvilLost());
        assertEquals(station.anvilFacing(), loaded.anvilFacing());
        assertEquals(station.statusKey(), loaded.statusKey());
        assertEquals(station.statusLevel(), loaded.statusLevel());
        assertEquals(station.statusArg(), loaded.statusArg());
        assertFalse(loaded.isEmpty());

        NBTTagCompound forged = new NBTTagCompound();
        forged.setInteger("keep", -50);
        forged.setInteger("maxLevels", 999);
        forged.setInteger("slot", -7);
        forged.setInteger("facing", 99);
        forged.setInteger("statusLevel", 99);
        TableStation clamped = TableStation.readFromNBT(forged);
        assertEquals(0, clamped.keep());
        assertEquals(TableStation.MAX_LEVELS, clamped.maxLevels());
        assertEquals(1, clamped.slotMode(), "negative slot wraps into 0..3");
        assertEquals(5, clamped.anvilFacing());
        assertEquals(2, clamped.statusLevel());
        clamped.setLocal(null, null, 99999, -5, 9);
        assertEquals(TableStation.MAX_KEEP, clamped.keep());
        assertEquals(1, clamped.maxLevels());
        assertEquals(1, clamped.slotMode());
        assertNull(clamped.item());
        assertNull(clamped.extra());
        assertFalse(clamped.isEmpty(), "non-default values keep the station persisted");
    }

    @Test
    void experiencePointsAndFluidNamesFollowTheVanillaLevelCurve() {
        assertEquals(0L, StationXp.pointsForLevel(0));
        assertEquals(7L, StationXp.pointsForLevel(1));
        assertEquals(16L, StationXp.pointsForLevel(2));
        assertEquals(315L, StationXp.pointsForLevel(15));
        assertEquals(352L, StationXp.pointsForLevel(16));
        assertEquals(1395L, StationXp.pointsForLevel(30));
        assertEquals(1507L, StationXp.pointsForLevel(31));
        assertEquals(0L, StationXp.mbForPoints(0));
        assertEquals(140L, StationXp.mbForPoints(7));
        assertEquals(0L, StationXp.mbForPoints(-5));
        assertTrue(StationXp.isExperienceName("xpjuice"));
        assertTrue(StationXp.isExperienceName("liquid_experience"));
        assertTrue(StationXp.isExperienceName("LiquidXP"));
        assertTrue(StationXp.isExperienceName("fluid.xp"));
        for (String other : new String[] { "explosive", "liquid_explosive", "molten.expandite", "nitroexplosive" }) {
            assertFalse(StationXp.isExperienceName(other), other);
        }
        assertFalse(StationXp.isExperienceName("water"));
        assertFalse(StationXp.isExperienceName(null));
    }

    @Test
    void dilationStepsFactorsAndCostsAreMonotonicAndWrap() {
        assertEquals(0, ProcessingDilation.OFF);
        assertEquals(1, ProcessingDilation.factor(0));
        assertEquals(2, ProcessingDilation.factor(1));
        assertEquals(4, ProcessingDilation.factor(2));
        assertEquals(8, ProcessingDilation.factor(3));
        assertEquals(8, ProcessingDilation.factor(99));
        assertEquals(0, ProcessingDilation.chrononPerSecond(0));
        assertEquals(1, ProcessingDilation.chrononPerSecond(1));
        assertEquals(4, ProcessingDilation.chrononPerSecond(2));
        assertEquals(16, ProcessingDilation.chrononPerSecond(3));
        assertEquals(0, ProcessingDilation.chrononPerSecond(-5));
        assertEquals(16, ProcessingDilation.chrononPerSecond(99));
        assertEquals(0, ProcessingDilation.clamp(-1));
        assertEquals(3, ProcessingDilation.clamp(99));
        assertEquals(1, ProcessingDilation.next(0));
        assertEquals(0, ProcessingDilation.next(3), "next wraps back to off");
        assertEquals(3, ProcessingDilation.previous(0), "previous wraps to 8x");
        assertEquals(1, ProcessingDilation.previous(2));
    }

    @Test
    void tileOnlyLetsSingularityCycleDilationAndPersistsItWithStationAndManualPick() {
        TileEntityProcessingCalculator basic = new TileEntityProcessingCalculator(SccTier.BASIC);
        assertFalse(basic.cycleDilation(1));
        assertEquals(0, basic.dilation());

        TileEntityProcessingCalculator tile = new TileEntityProcessingCalculator(SccTier.SINGULARITY);
        assertTrue(tile.cycleDilation(1));
        assertEquals(1, tile.dilation());
        assertTrue(tile.cycleDilation(1));
        assertTrue(tile.cycleDilation(1));
        assertEquals(3, tile.dilation());
        assertTrue(tile.cycleDilation(1));
        assertEquals(0, tile.dilation(), "cycling wraps to off");
        assertTrue(tile.cycleDilation(-1));
        assertEquals(3, tile.dilation());
        tile.cycleDilation(-1);
        assertEquals(2, tile.dilation());

        tile.setManualPick("minecraft:furnace", "minecraft:furnace");
        assertTrue(tile.manualPick());
        assertEquals("minecraft:furnace", tile.manualMachine());
        assertEquals("minecraft:furnace", tile.manualCategory());
        Item stationItem = item("tile_station_item");
        Item stationExtra = item("tile_station_extra");
        ItemKey stationKey = key(stationItem);
        ItemKey extraKey = key(stationExtra);
        tile.station()
            .setLocal(stationKey, extraKey, 12, 20, 2);

        NBTTagCompound state = tile.captureState();
        TileEntityProcessingCalculator copy = new TileEntityProcessingCalculator(SccTier.SINGULARITY);
        copy.applyState(state);
        assertEquals(2, copy.dilation());
        assertTrue(copy.manualPick());
        assertEquals("minecraft:furnace", copy.manualMachine());
        assertEquals("minecraft:furnace", copy.manualCategory());
        assertEquals(
            stationKey,
            copy.station()
                .item());
        assertEquals(
            extraKey,
            copy.station()
                .extra());
        assertEquals(
            12,
            copy.station()
                .keep());
        assertEquals(
            20,
            copy.station()
                .maxLevels());
        assertEquals(
            2,
            copy.station()
                .slotMode());

        NBTTagCompound sync = tile.syncTag();
        assertEquals(2, sync.getInteger("dilation"));
        assertFalse(sync.getBoolean("chrononStarved"));
        assertEquals(0, sync.getInteger("chrononCost"));
        assertEquals("minecraft:furnace", sync.getString("manualMachine"));
        assertEquals("minecraft:furnace", sync.getString("manualCategory"));
        assertTrue(sync.hasKey("station", 10));
        assertEquals(0, sync.getInteger("stationKind"));

        ProcessingClientState.clear();
        ProcessingClientState.put(new ProcessingSyncMessage(0, 1, 2, 3, sync));
        ProcessingClientState.Snapshot snapshot = ProcessingClientState.get(0, 1, 2, 3);
        assertNotNull(snapshot);
        assertEquals(2, snapshot.dilation());
        assertFalse(snapshot.chrononStarved());
        assertEquals(0, snapshot.chrononCost());
        assertEquals("minecraft:furnace", snapshot.manualMachine());
        assertEquals("minecraft:furnace", snapshot.manualCategory());
        assertEquals(0, snapshot.stationKind());
        assertEquals(
            stationKey,
            snapshot.station()
                .item());
        assertEquals(
            12,
            snapshot.station()
                .keep());

        tile.setManualPick("", "");
        assertFalse(tile.manualPick());
        assertEquals(null, tile.manualMachine());
        assertEquals(null, tile.manualCategory());
    }

}
