package io.github.miguelsilvaporto.sccport.cosmos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntityChest;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;

/** Chrono Dial costs, leader rules, pauses, daylight cycle, sleeping players and NBT. */
class CosmosChronoDialTest {

    private static final long DAY = 24000L;

    @AfterEach
    void reset() {
        TileEntityChronoDial.clearLeaders();
        TileEntityChronoDial.slowSkip = 0;
        ControllerConfig config = ControllerConfig.get();
        config.setChronoSkipCost(ControllerConfig.DEFAULT_CHRONO_SKIP_COST);
        config.setChronoHoldCost(ControllerConfig.DEFAULT_CHRONO_HOLD_COST);
        config.setChronoWeatherCost(ControllerConfig.DEFAULT_CHRONO_WEATHER_COST);
        Meteors.clear();
        MeteorShowers.clear();
    }

    private static ItemStack chronon(int count) {
        return new ItemStack(ForgeMaterials.CHRONON, count);
    }

    private static int chestCount(TileEntityChest chest) {
        ItemStack stack = chest.getStackInSlot(0);
        return stack == null ? 0 : stack.stackSize;
    }

    @Test
    void skipPaysConfiguredCostAndStillWorksWithDaylightCycleOff() {
        ControllerConfig config = ControllerConfig.get();
        config.setChronoSkipCost(2);
        config.setChronoHoldCost(3);
        config.setChronoWeatherCost(1);
        CosmosTestWorld world = CosmosTestWorld.create();
        world.setWorldTime(4L * DAY + 15000L);
        world.getGameRules()
            .setOrCreateGameRule("doDaylightCycle", "false");
        TileEntityChronoDial dial = world.placeChronoDial(0, 64, 0);
        TileEntityChest chest = world.connectDialToChest(0, 64, 0, chronon(10));
        dial.setOwner(UUID.fromString("00000000-0000-0000-0000-000000000010"), "Owner");
        dial.setTimeMode(TileEntityChronoDial.TIME_DAY);

        dial.updateEntity();
        assertEquals(TileEntityChronoDial.ST_SKIPPING, dial.status());
        assertEquals(60, dial.skipLeft());
        assertEquals(2, dial.chrononUsed());
        assertEquals(8, chestCount(chest));
        assertEquals(1, dial.skips());

        for (int tick = 1; tick <= 60; tick++) {
            world.setTotalWorldTime(tick);
            dial.updateEntity();
        }
        assertEquals(5L * DAY, world.getWorldTime(), "skip must reach the next dawn");
        assertEquals(TileEntityChronoDial.ST_IDLE, dial.status());
        assertEquals(0, dial.skipLeft());
        assertEquals(2, dial.chrononUsed(), "skip is paid once, not per tick");
        assertEquals(8, chestCount(chest));

        // The gamerule is still off, but another skip at the next night must work the same way.
        world.setWorldTime(5L * DAY + 14000L);
        world.setTotalWorldTime(100L);
        dial.updateEntity();
        assertEquals(TileEntityChronoDial.ST_SKIPPING, dial.status());
        assertEquals(4, dial.chrononUsed());
        assertEquals(6, chestCount(chest));
    }

    @Test
    void fixedHourPaysHoldCostSnapsAndRepaysEveryCycle() {
        ControllerConfig.get()
            .setChronoHoldCost(3);
        CosmosTestWorld world = CosmosTestWorld.create();
        TileEntityChronoDial dial = world.placeChronoDial(0, 64, 0);
        TileEntityChest chest = world.connectDialToChest(0, 64, 0, chronon(10));
        dial.setHour(12);
        dial.setTimeMode(TileEntityChronoDial.TIME_FIXED);
        long target = 4L * DAY + TileEntityChronoDial.ticksOfHour(12);
        long nextTarget = target + DAY;
        world.setWorldTime(target + 1000L);
        dial.updateEntity();
        assertEquals(TileEntityChronoDial.ST_SKIPPING, dial.status());
        assertEquals(3, dial.chrononUsed());
        assertEquals(7, chestCount(chest));
        for (int tick = 1; tick <= 60; tick++) {
            world.setTotalWorldTime(tick);
            dial.updateEntity();
        }
        assertEquals(nextTarget, world.getWorldTime());
        assertEquals(TileEntityChronoDial.ST_IDLE, dial.status());
        world.setTotalWorldTime(100L);
        dial.updateEntity();
        assertEquals(TileEntityChronoDial.ST_HOLDING, dial.status());
        assertEquals(3, dial.chrononUsed(), "holding does not charge on the first tick");

        // Small drift is snapped back for free; 24000 held ticks cost one hold charge.
        world.setWorldTime(nextTarget + 5L);
        dial.updateEntity();
        assertEquals(nextTarget, world.getWorldTime());
        assertEquals(TileEntityChronoDial.ST_HOLDING, dial.status());
        assertEquals(3, dial.chrononUsed());
        for (int tick = 0; tick < 24000; tick++) {
            world.setTotalWorldTime(1000L + tick);
            dial.updateEntity();
        }
        assertEquals(6, dial.chrononUsed(), "one hold cost per 24000 ticks");
        assertEquals(4, chestCount(chest));
    }

    @Test
    void weatherCostsAndInsufficientChrononNeverLoseItems() {
        ControllerConfig config = ControllerConfig.get();
        config.setChronoWeatherCost(1);
        config.setChronoSkipCost(2);
        CosmosTestWorld world = CosmosTestWorld.create();
        TileEntityChronoDial dial = world.placeChronoDial(0, 64, 0);
        TileEntityChest chest = world.connectDialToChest(0, 64, 0, chronon(2));
        dial.setWeatherMode(TileEntityChronoDial.WEATHER_RAIN);
        world.getWorldInfo()
            .setRaining(false);
        world.getWorldInfo()
            .setThundering(false);
        for (int i = 0; i < 19; i++) {
            dial.updateEntity();
        }
        assertFalse(
            world.getWorldInfo()
                .isRaining());
        assertEquals(2, chestCount(chest));
        dial.updateEntity();
        assertTrue(
            world.getWorldInfo()
                .isRaining());
        assertFalse(
            world.getWorldInfo()
                .isThundering());
        assertEquals(1, dial.weatherChanges());
        assertEquals(1, chestCount(chest));
        assertEquals(1, dial.chrononUsed());

        // Thunder needs rain + thunder, costs the second Chronon.
        dial.setWeatherMode(TileEntityChronoDial.WEATHER_THUNDER);
        for (int i = 0; i < 20; i++) {
            dial.updateEntity();
        }
        assertTrue(
            world.getWorldInfo()
                .isRaining());
        assertTrue(
            world.getWorldInfo()
                .isThundering());
        assertEquals(2, dial.weatherChanges());
        assertEquals(0, chestCount(chest));
        assertEquals(2, dial.chrononUsed());

        // Clear weather now fails with NO_CHRONON and leaves the weather unchanged.
        dial.setWeatherMode(TileEntityChronoDial.WEATHER_CLEAR);
        for (int i = 0; i < 20; i++) {
            dial.updateEntity();
        }
        assertEquals(TileEntityChronoDial.ST_NO_CHRONON, dial.status());
        assertTrue(
            world.getWorldInfo()
                .isRaining());
        assertEquals(0, chestCount(chest));
        assertEquals(2, dial.chrononUsed());

        // Skip with insufficient Chronon fails cleanly; 1 item stays in the chest.
        CosmosTestWorld poorWorld = CosmosTestWorld.create();
        poorWorld.setWorldTime(4L * DAY + 15000L);
        TileEntityChronoDial poorDial = poorWorld.placeChronoDial(0, 64, 0);
        TileEntityChest poorChest = poorWorld.connectDialToChest(0, 64, 0, chronon(1));
        poorDial.setTimeMode(TileEntityChronoDial.TIME_DAY);
        poorDial.updateEntity();
        assertEquals(TileEntityChronoDial.ST_NO_CHRONON, poorDial.status());
        assertEquals(0, poorDial.chrononUsed());
        assertEquals(1, chestCount(poorChest));
        assertEquals(4L * DAY + 15000L, poorWorld.getWorldTime());

        // Cost zero is free even with an empty chest (network still exists).
        config.setChronoSkipCost(0);
        CosmosTestWorld freeWorld = CosmosTestWorld.create();
        freeWorld.setWorldTime(4L * DAY + 15000L);
        TileEntityChronoDial freeDial = freeWorld.placeChronoDial(0, 64, 0);
        freeWorld.connectDialToChest(0, 64, 0, null);
        freeDial.setTimeMode(TileEntityChronoDial.TIME_DAY);
        freeDial.updateEntity();
        assertEquals(TileEntityChronoDial.ST_SKIPPING, freeDial.status());
        assertEquals(0, freeDial.chrononUsed());
    }

    @Test
    void statusesNoNetworkNoSkyPauseAndOneLeaderPerDimension() {
        CosmosTestWorld world = CosmosTestWorld.create();
        world.setWorldTime(4L * DAY + 15000L);
        TileEntityChronoDial dial = world.placeChronoDial(0, 64, 0);
        dial.setTimeMode(TileEntityChronoDial.TIME_DAY);
        dial.updateEntity();
        assertEquals(TileEntityChronoDial.ST_NO_NETWORK, dial.status());

        TileEntityChest chest = world.connectDialToChest(0, 64, 0, chronon(20));
        world.provider.hasNoSky = true;
        dial.updateEntity();
        assertEquals(TileEntityChronoDial.ST_NO_SKY, dial.status());
        assertFalse(TileEntityChronoDial.ownSky(world));
        assertFalse(TileEntityChronoDial.ownSky(null));
        world.provider.hasNoSky = false;
        assertTrue(TileEntityChronoDial.ownSky(world));

        world.setPoweredAt(0, 64, 0, true);
        dial.updateEntity();
        assertEquals(TileEntityChronoDial.ST_PAUSED, dial.status());
        assertEquals(20, chestCount(chest), "paused dial spends nothing");
        world.setPoweredAt(0, 64, 0, false);
        dial.updateEntity();
        assertEquals(TileEntityChronoDial.ST_SKIPPING, dial.status());
        assertEquals(19, chestCount(chest));
        // Finish the skip so the leader's seen tick is current.
        for (int tick = 1; tick <= 60; tick++) {
            world.setTotalWorldTime(tick);
            dial.updateEntity();
        }
        assertNull(TileEntityChronoDial.leaderOf(world, 0, 64, 0));

        // Second dial in the same dimension is OTHER and reports the leader owner/position.
        world.setWorldTime(4L * DAY + 15000L);
        world.setTotalWorldTime(61L);
        TileEntityChronoDial second = world.placeChronoDial(40, 64, 0);
        second.setOwner(UUID.fromString("00000000-0000-0000-0000-000000000011"), "Second");
        TileEntityChest secondChest = world.connectDialToChest(40, 64, 0, chronon(20));
        dial.setOwner(UUID.fromString("00000000-0000-0000-0000-000000000010"), "Leader");
        second.setTimeMode(TileEntityChronoDial.TIME_DAY);
        // Establish leader fresh on tick 61.
        dial.updateEntity();
        assertEquals(TileEntityChronoDial.ST_SKIPPING, dial.status());
        second.updateEntity();
        assertEquals(TileEntityChronoDial.ST_OTHER, second.status());
        assertEquals(TileEntityChronoDial.packPos(0, 64, 0), second.otherPos());
        assertEquals("Leader", second.otherOwner());
        assertEquals(20, chestCount(secondChest));
        assertNotNull(TileEntityChronoDial.leaderOf(world, 40, 64, 0));

        // After 40 ticks without a leader tick, leadership expires and the second dial takes over.
        world.setTotalWorldTime(200L);
        second.updateEntity();
        assertEquals(TileEntityChronoDial.ST_SKIPPING, second.status());
        assertEquals(19, chestCount(secondChest));
        assertSame(second, TileEntityChronoDial.leaderOf(world, 0, 64, 0));
    }

    @Test
    void sleepingPlayersDoNotBlockDialAndNbtRoundTrips() {
        CosmosTestWorld world = CosmosTestWorld.create();
        CosmosTestWorld.TestPlayerMP sleeper = world.playerMP("Sleeper", 0.5D, 65.0D, 0.5D);
        sleeper.sleeping = true;
        TileEntityChronoDial dial = world.placeChronoDial(0, 64, 0);
        world.connectDialToChest(0, 64, 0, chronon(10));
        dial.setHour(12);
        dial.setTimeMode(TileEntityChronoDial.TIME_FIXED);
        long target = 4L * DAY + TileEntityChronoDial.ticksOfHour(12);
        world.setWorldTime(target + 5L);
        dial.updateEntity();
        assertEquals(TileEntityChronoDial.ST_HOLDING, dial.status());
        assertEquals(target, world.getWorldTime(), "a sleeping player does not stop the dial holding its hour");
        assertTrue(sleeper.sleeping);
        // And a day/night skip still starts while a player sleeps.
        world.setWorldTime(4L * DAY + 15000L);
        dial.setTimeMode(TileEntityChronoDial.TIME_DAY);
        dial.updateEntity();
        assertEquals(TileEntityChronoDial.ST_SKIPPING, dial.status());
        assertTrue(sleeper.sleeping);

        dial.setOwner(UUID.fromString("00000000-0000-0000-0000-000000000012"), "Nbt");
        dial.setHour(3);
        dial.setWeatherMode(TileEntityChronoDial.WEATHER_RAIN);
        NBTTagCompound tag = new NBTTagCompound();
        dial.writeToNBT(tag);
        TileEntityChronoDial loaded = new TileEntityChronoDial();
        loaded.readFromNBT(tag);
        assertEquals(TileEntityChronoDial.TIME_DAY, loaded.timeMode());
        assertEquals(TileEntityChronoDial.WEATHER_RAIN, loaded.weatherMode());
        assertEquals(3, loaded.hour());
        assertEquals(TileEntityChronoDial.ST_SKIPPING, loaded.status());
        assertEquals(60, loaded.skipLeft());
        assertEquals("Nbt", loaded.ownerName());
        assertEquals(dial.otherPos(), loaded.otherPos());
        assertEquals(dial.otherOwner(), loaded.otherOwner());

        NBTTagCompound settings = dial.captureSettings();
        TileEntityChronoDial applied = new TileEntityChronoDial();
        applied.applySettings(settings);
        assertEquals(dial.timeMode(), applied.timeMode());
        assertEquals(dial.weatherMode(), applied.weatherMode());
        assertEquals(dial.hour(), applied.hour());
        assertTrue(
            new TileEntityChronoDial().captureSettings()
                .hasNoTags());
        assertEquals(0, TileEntityChronoDial.ticksOfHour(6));
        assertEquals(6000, TileEntityChronoDial.ticksOfHour(12));
        assertEquals(0.5D, TileEntityChronoDial.smoothstep(0.5D), 1.0E-9D);
        assertEquals(0.0D, TileEntityChronoDial.smoothstep(-1.0D), 1.0E-9D);
        assertEquals(1.0D, TileEntityChronoDial.smoothstep(2.0D), 1.0E-9D);
        assertEquals(-1234, TileEntityChronoDial.unpackX(TileEntityChronoDial.packPos(-1234, 64, 5678)));
        assertEquals(64, TileEntityChronoDial.unpackY(TileEntityChronoDial.packPos(-1234, 64, 5678)));
        assertEquals(5678, TileEntityChronoDial.unpackZ(TileEntityChronoDial.packPos(-1234, 64, 5678)));
    }
}
