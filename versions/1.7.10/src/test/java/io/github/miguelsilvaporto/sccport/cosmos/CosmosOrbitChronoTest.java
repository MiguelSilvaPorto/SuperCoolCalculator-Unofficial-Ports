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

/** Pure rules of the Chrono Dial, Star Logbook, Observatory and Orbit Formation. */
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
    void orbitRoleFormulasMatchTheOriginalNumbers() {
        int[] solo = { OrbitRole.COLLECT.ordinal(), -1, -1, -1 };
        int[] full = { OrbitRole.COLLECT.ordinal(), OrbitRole.SHOOT.ordinal(), OrbitRole.HEAL.ordinal(),
            OrbitRole.LIGHT.ordinal() };
        int[] doubled = { OrbitRole.COLLECT.ordinal(), OrbitRole.COLLECT.ordinal(), OrbitRole.SHOOT.ordinal(),
            OrbitRole.HEAL.ordinal() };
        int[] combos = { OrbitRole.SHOOT.ordinal(), OrbitRole.LIGHT.ordinal(), OrbitRole.HEAL.ordinal(),
            OrbitRole.SHIELD.ordinal() };
        int[] plain = { OrbitRole.COLLECT.ordinal(), OrbitRole.REPAIR.ordinal(), OrbitRole.COMET.ordinal(),
            OrbitRole.MAGIC.ordinal() };
        assertEquals(1.0D, OrbitRole.power(solo, OrbitRole.COLLECT), 1.0E-9D);
        assertEquals(0.0D, OrbitRole.power(solo, OrbitRole.SHOOT), 1.0E-9D);
        assertTrue(OrbitRole.full(full));
        assertEquals(1.2D, OrbitRole.power(full, OrbitRole.COLLECT), 1.0E-9D);
        assertEquals(1, OrbitRole.sameNeighbours(doubled, 0));
        assertEquals(2.7D, OrbitRole.power(doubled, OrbitRole.COLLECT), 1.0E-9D);
        assertFalse(OrbitRole.full(doubled));
        assertTrue(OrbitRole.combo(combos, OrbitRole.SHOOT, OrbitRole.LIGHT));
        assertTrue(OrbitRole.combo(combos, OrbitRole.HEAL, OrbitRole.SHIELD));
        assertFalse(OrbitRole.combo(doubled, OrbitRole.SHOOT, OrbitRole.LIGHT));
        assertTrue(OrbitRole.inCombo(combos, 0));
        assertTrue(OrbitRole.inCombo(combos, 2));
        assertFalse(OrbitRole.inCombo(plain, 1));
        assertEquals(6.0D, OrbitRole.collectRadius(1.0D), 1.0E-9D);
        assertEquals(16.0D, OrbitRole.collectRadius(100.0D), 1.0E-9D);
        assertEquals(30, OrbitRole.shootInterval(1.0D));
        assertEquals(8, OrbitRole.shootInterval(10.0D));
        assertEquals(9.0D, OrbitRole.shootRange(1.0D), 1.0E-9D);
        assertEquals(16.0D, OrbitRole.shootRange(10.0D), 1.0E-9D);
        assertEquals(1, OrbitRole.shootTargets(1.9D));
        assertEquals(2, OrbitRole.shootTargets(2.0D));
        assertEquals(60, OrbitRole.healInterval(1.0D));
        assertEquals(20, OrbitRole.healInterval(10.0D));
        assertTrue(OrbitRole.healCleanses(2.0D));
        assertTrue(OrbitRole.healAbsorbs(3.0D));
        assertEquals(11, OrbitRole.lightLevel(1.0D));
        assertEquals(15, OrbitRole.lightLevel(10.0D));
        assertEquals(12.0D, OrbitRole.glowRadius(1.0D), 1.0E-9D);
        assertEquals(27.0D, OrbitRole.glowRadius(10.0D), 1.0E-9D);
        assertEquals(24.0D, OrbitRole.spawnRadius(1.0D), 1.0E-9D);
        assertEquals(32.0D, OrbitRole.spawnRadius(10.0D), 1.0E-9D);
        assertEquals(160, OrbitRole.shieldCooldown(1.0D, false));
        assertEquals(96, OrbitRole.shieldCooldown(1.0D, true));
        assertEquals(20, OrbitRole.shieldCooldown(10.0D, true));
        assertTrue(OrbitRole.shieldAbsorbs(2.0D));
        assertEquals(40, OrbitRole.repairInterval(1.0D));
        assertEquals(5, OrbitRole.repairInterval(10.0D));
        assertEquals(0.08D, OrbitRole.cometSpeed(1.0D), 1.0E-9D);
        assertEquals(0.4D, OrbitRole.cometSpeed(10.0D), 1.0E-9D);
        assertEquals(0.5D, OrbitRole.cometStep(1.0D), 1.0E-9D);
        assertTrue(OrbitRole.magicResist(100.0D) <= 60.0D);
        assertTrue(OrbitRole.magicResist(1.0D) >= 0.0D);
        assertTrue(
            OrbitRole.detail(solo, OrbitRole.SHOOT)
                .isEmpty());
        assertTrue(
            OrbitRole.detail(full, OrbitRole.LIGHT)
                .length() > 0);
        assertFalse(
            OrbitRole.detail(full, OrbitRole.LIGHT)
                .contains("%"));
    }

    @Test
    void orbitFormationNbtAndSatelliteBookkeeping() {
        ItemOrbitFormation item = new ItemOrbitFormation();
        ItemStack stack = new ItemStack(item, 1);
        assertTrue(ItemOrbitFormation.isOn(stack));
        assertEquals(4, ItemOrbitFormation.ring(stack).length);
        assertEquals(0, ItemOrbitFormation.count(stack));
        assertTrue(ItemOrbitFormation.addSatellite(stack, OrbitRole.COLLECT.ordinal(), 6));
        assertTrue(ItemOrbitFormation.addSatellite(stack, OrbitRole.SHOOT.ordinal(), 6));
        assertEquals(2, ItemOrbitFormation.count(stack));
        int[] ring = ItemOrbitFormation.ring(stack);
        assertEquals(OrbitRole.COLLECT.ordinal(), ring[0]);
        assertEquals(OrbitRole.SHOOT.ordinal(), ring[1]);
        assertTrue(ItemOrbitFormation.removeSatellite(stack, 0, 6));
        assertEquals(-1, ItemOrbitFormation.ring(stack)[0]);
        assertFalse(ItemOrbitFormation.removeSatellite(stack, 0, 6));
        boolean off = ItemOrbitFormation.toggle(stack);
        assertFalse(off);
        assertFalse(ItemOrbitFormation.isOn(stack));
        assertTrue(ItemOrbitFormation.toggle(stack));
        assertEquals(ItemOrbitFormation.CAPACITY, ItemOrbitFormation.energy(stack));
        assertTrue(ItemOrbitFormation.pay(stack, 1000));
        assertEquals(ItemOrbitFormation.CAPACITY - 1000, ItemOrbitFormation.energy(stack));
        assertTrue(ItemOrbitFormation.pay(stack, ItemOrbitFormation.CAPACITY - 1000));
        assertEquals(0, ItemOrbitFormation.energy(stack));
        assertFalse(ItemOrbitFormation.pay(stack, 1));
        ItemStack satellite = new ItemStack(new ItemOrbitSatellite(OrbitRole.HEAL), 1);
        assertTrue(ContainerPlanetarium.shows(satellite) == false);
        assertTrue(ContainerPlanetarium.shows(stack));
    }

    @Test
    void packedRingRoundTripsAndVisibleBitIsSeparate() {
        int[] ring = { OrbitRole.COLLECT.ordinal(), OrbitRole.LIGHT.ordinal(), -1, OrbitRole.MAGIC.ordinal() };
        int packed = CosmosNetwork.packRing(ring) | 0x80000000;
        int raw = packed & 0x7FFFFFFF;
        int[] back = CosmosNetwork.unpackRing(raw);
        assertEquals(4, back.length);
        assertEquals(OrbitRole.COLLECT.ordinal(), back[0]);
        assertEquals(OrbitRole.LIGHT.ordinal(), back[1]);
        assertEquals(-1, back[2]);
        assertEquals(OrbitRole.MAGIC.ordinal(), back[3]);
        assertEquals(0, CosmosNetwork.unpackRing(CosmosNetwork.packRing(new int[0])).length);
        int[][] positions = new int[6][];
        for (int i = 0; i < 6; i++) {
            positions[i] = ContainerConstellationPedestal.ringPos(4, i);
            assertNotNull(positions[i]);
        }
        assertEquals(positions[4][0], positions[0][0]);
        assertTrue(positions[0][1] < positions[1][1] || positions[0][0] != positions[1][0]);
        assertEquals(TileEntityConstellationPedestal.MIN_SLOTS, new TileEntityConstellationPedestal().slots());
    }

    @Test
    void meteorLootDefaultResolverNeverThrowsWithoutGameRegistry() {
        // The resolver falls back cleanly in a headless test JVM.
        java.util.List<ItemStack> caught = MeteorLoot.caught(null, SccTier.BASIC, new Random(7L));
        assertNotNull(caught);
    }
}
