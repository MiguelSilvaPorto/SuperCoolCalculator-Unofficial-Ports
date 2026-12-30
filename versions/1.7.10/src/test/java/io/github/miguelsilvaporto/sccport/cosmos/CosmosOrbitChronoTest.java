package io.github.miguelsilvaporto.sccport.cosmos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.UUID;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Pure rules of the Chrono Dial, Star Logbook and Observatory. */
class CosmosOrbitChronoTest {

    @Test
    void chronoDialTimeMathAndNbtRoundTrip() {
        assertEquals(6000, TileEntityChronoDial.ticksOfHour(12));
        assertEquals(0, TileEntityChronoDial.ticksOfHour(6));
        assertEquals(6000, TileEntityChronoDial.ticksOfHour(36));
        assertEquals(0.0D, TileEntityChronoDial.smoothstep(0.0D), 1.0E-9D);
        assertEquals(1.0D, TileEntityChronoDial.smoothstep(1.0D), 1.0E-9D);
        assertEquals(0.5D, TileEntityChronoDial.smoothstep(0.5D), 1.0E-9D);
        assertFalse(TileEntityChronoDial.ownSky(null));
        long packed = TileEntityChronoDial.packPos(-1234, 64, 5678);
        assertEquals(-1234, TileEntityChronoDial.unpackX(packed));
        assertEquals(64, TileEntityChronoDial.unpackY(packed));
        assertEquals(5678, TileEntityChronoDial.unpackZ(packed));
        TileEntityChronoDial dial = new TileEntityChronoDial();
        dial.setOwner(UUID.fromString("00000000-0000-0000-0000-000000000001"), "Tester");
        dial.setTimeMode(9);
        dial.setWeatherMode(-4);
        dial.setHour(27);
        assertEquals(3, dial.timeMode());
        assertEquals(0, dial.weatherMode());
        assertEquals(3, dial.hour());
        net.minecraft.tileentity.TileEntity.addMapping(TileEntityChronoDial.class, "scc_cosmos:chrono_dial");
        NBTTagCompound tag = new NBTTagCompound();
        dial.writeToNBT(tag);
        TileEntityChronoDial loaded = new TileEntityChronoDial();
        loaded.readFromNBT(tag);
        assertEquals(3, loaded.timeMode());
        assertEquals(3, loaded.hour());
        assertEquals("Tester", loaded.ownerName());
        assertTrue(loaded.skipping() == false);
    }

    @Test
    void starlogStoreRecordsOnceAndRoundTrips() {
        UUID player = UUID.fromString("00000000-0000-0000-0000-000000000002");
        UUID other = UUID.fromString("00000000-0000-0000-0000-000000000003");
        StarLogStore store = new StarLogStore("test");
        assertTrue(store.record(player, "meteor", 12));
        assertFalse(store.record(player, "meteor", 13));
        assertFalse(store.record(player, "not_a_real_milestone", 1));
        assertTrue(store.record(other, "sky_sensor", 5));
        assertEquals(
            12,
            store.log(player)
                .get("meteor")
                .intValue());
        assertFalse(
            store.log(other)
                .containsKey("meteor"));
        store.addStat(player, StarStats.METEORS, 2L);
        store.addStat(player, StarStats.METEORS, 3L);
        assertEquals(
            5L,
            store.stats(player)
                .get(StarStats.METEORS)
                .longValue());
        String logText = store.logText(player);
        String statsText = store.statsText(player);
        assertEquals("meteor:12", logText);
        assertEquals("meteors:5", statsText);
        assertEquals(
            Integer.valueOf(12),
            StarLogStore.parseLog(logText)
                .get("meteor"));
        assertEquals(
            Long.valueOf(5L),
            StarLogStore.parseStats(statsText)
                .get("meteors"));
        NBTTagCompound tag = new NBTTagCompound();
        store.writeToNBT(tag);
        StarLogStore loaded = new StarLogStore("test");
        loaded.readFromNBT(tag);
        assertEquals(
            Integer.valueOf(12),
            loaded.log(player)
                .get("meteor"));
        assertEquals(
            Long.valueOf(5L),
            loaded.stats(player)
                .get(StarStats.METEORS));
        assertTrue(StarLog.ALL.size() >= 30);
        assertNotNull(StarLog.find("meteor"));
        assertNotNull(StarLog.iconStack("scc_unofficial:star_shard"));
        assertEquals(8, StarStats.ALL.size());
    }

    @Test
    void observatorySummaryAndRingHelpers() {
        assertEquals(0, ObservatoryReport.utilPerMille(0, 0));
        assertEquals(500, ObservatoryReport.utilPerMille(1, 2));
        assertEquals(1000, ObservatoryReport.utilPerMille(4, 3));
        assertEquals(-1, ObservatoryReport.stateIndex(null));
        int[] ring = new int[5];
        for (int i = 0; i < 5; i++) {
            TileEntityObservatory.push(ring, i + 1);
        }
        assertEquals(1, ring[0]);
        assertEquals(5, ring[4]);
        TileEntityObservatory tile = new TileEntityObservatory();
        assertEquals(12, tile.history(0, 0).length);
        assertEquals(24, tile.history(1, 0).length);
        assertEquals(30, tile.history(2, 0).length);
        NBTTagCompound summary = ObservatoryReport.summary(null, null, tile);
        assertEquals(-1, summary.getInteger("on"));
        assertTrue(summary.hasKey("h"));
        assertTrue(summary.hasKey("u"));
        assertEquals(12, summary.getIntArray("h").length);
        NBTTagCompound report = ObservatoryReport.build(null, null, tile, 2);
        assertEquals(2, report.getInteger("win"));
        assertEquals(-1, report.getInteger("ok"));
        assertTrue(report.hasKey("m"));
        assertTrue(report.hasKey("hu"));
    }

    @Test
    void meteorLootDefaultResolverNeverThrowsWithoutGameRegistry() {
        // The resolver falls back cleanly in a headless test JVM.
        java.util.List<ItemStack> caught = MeteorLoot.caught(null, SccTier.BASIC, new Random(7L));
        assertNotNull(caught);
    }
}
