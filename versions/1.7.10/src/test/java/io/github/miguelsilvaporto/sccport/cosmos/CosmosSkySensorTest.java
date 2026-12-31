package io.github.miguelsilvaporto.sccport.cosmos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.sky.Conjunctions;
import io.github.miguelsilvaporto.sccport.sky.SkyConfig;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;

/** Every Sky Sensor mode, inversion, redstone/comparator output, ticking and persistence. */
class CosmosSkySensorTest {

    @AfterEach
    void reset() {
        Meteors.clear();
        MeteorShowers.clear();
    }

    private static long findTimeWhere(java.util.function.LongPredicate predicate) {
        for (long time = 0; time < 8L * 24000L; time += 100L) {
            if (predicate.test(time)) {
                return time;
            }
        }
        throw new AssertionError("no day time matched");
    }

    @Test
    void nightDayInvertDriveRedstoneAndComparatorWithoutDoubleInvert() {
        CosmosTestWorld world = CosmosTestWorld.create();
        TileEntitySkySensor sensor = world.placeSkySensor(0, 64, 0, 0);
        BlockSkySensor block = CosmosContent.SKY_SENSOR;
        long night = 4L * 24000L + 14000L;
        world.setWorldTime(night);

        sensor.setMode(SkySensorMode.NIGHT);
        sensor.update(world, 0, 64, 0);
        assertEquals(15, world.getBlockMetadata(0, 64, 0));
        assertEquals(15, sensor.analog());
        assertEquals(15, block.isProvidingWeakPower(world, 0, 64, 0, 1));
        assertEquals(15, block.isProvidingStrongPower(world, 0, 64, 0, 1));
        assertEquals(15, block.getComparatorInputOverride(world, 0, 64, 0, 0));
        assertEquals(7, block.getLightValue(world, 0, 64, 0));
        assertTrue(block.canProvidePower());
        assertTrue(block.hasComparatorInputOverride());

        // Inversion flips the 0/15 signal but leaves analog/comparator untouched; update must not flip again.
        sensor.setInvert(true);
        sensor.update(world, 0, 64, 0);
        assertEquals(0, world.getBlockMetadata(0, 64, 0));
        assertEquals(0, block.isProvidingWeakPower(world, 0, 64, 0, 1));
        assertEquals(15, sensor.analog(), "analog is not inverted");
        assertEquals(15, block.getComparatorInputOverride(world, 0, 64, 0, 0));

        world.setWorldTime(4L * 24000L + 5000L);
        sensor.setMode(SkySensorMode.DAY);
        sensor.setInvert(false);
        sensor.update(world, 0, 64, 0);
        assertEquals(15, world.getBlockMetadata(0, 64, 0));
        assertEquals(15, sensor.analog());
        sensor.setInvert(true);
        sensor.update(world, 0, 64, 0);
        assertEquals(0, world.getBlockMetadata(0, 64, 0));
        assertEquals(15, sensor.analog());
    }

    @Test
    void allNineModesMatchPureRulesAndUpdateMetadata() {
        CosmosTestWorld world = CosmosTestWorld.create();
        TileEntitySkySensor sensor = world.placeSkySensor(0, 64, 0, 0);
        SkyObject star = SkyObject.YELLOW_STAR;
        sensor.setStar(star);
        long dayTime = 4L * 24000L + 14000L;
        world.setWorldTime(dayTime);
        double turn = SkyObject.turn(dayTime, 0.0F);
        double altitude = star.altitude(turn);
        sensor.setThreshold(45);

        // STAR_ABOVE threshold boundary.
        sensor.setMode(SkySensorMode.STAR_ABOVE);
        sensor.setThreshold((int) Math.floor(altitude) - 1);
        sensor.update(world, 0, 64, 0);
        assertEquals(15, world.getBlockMetadata(0, 64, 0));
        assertEquals(SkySensorRules.starAnalog(altitude), sensor.analog());
        sensor.setThreshold((int) Math.ceil(altitude) + 1);
        sensor.update(world, 0, 64, 0);
        assertEquals(0, world.getBlockMetadata(0, 64, 0));
        assertEquals(SkySensorRules.starAnalog(altitude), sensor.analog());

        // STAR_PEAK at the star's maximum altitude.
        long peakTime = findTimeWhere(time -> {
            double alt = star.altitude(SkyObject.turn(time, 0.0F));
            return SkySensorRules.starAtPeak(alt, star);
        });
        world.setWorldTime(peakTime);
        sensor.setMode(SkySensorMode.STAR_PEAK);
        sensor.update(world, 0, 64, 0);
        assertEquals(15, world.getBlockMetadata(0, 64, 0));
        double peakAlt = star.altitude(SkyObject.turn(peakTime, 0.0F));
        assertTrue(peakAlt >= 45.0D + star.polarDistance - 3.0D);

        // CONJUNCTION: use a time where an event is active.
        ControllerConfig config = ControllerConfig.get();
        boolean oldEnabled = SkyConfig.conjunctions();
        try {
            SkyConfig.setConjunctions(true);
            long conjunctionTime = findTimeWhere(
                time -> !Conjunctions.active(time)
                    .isEmpty());
            world.setWorldTime(conjunctionTime);
            sensor.setMode(SkySensorMode.CONJUNCTION);
            sensor.update(world, 0, 64, 0);
            int expectedAnalog = SkySensorRules.conjunctionAnalog(conjunctionTime);
            assertTrue(expectedAnalog > 0);
            assertEquals(15, world.getBlockMetadata(0, 64, 0));
            assertEquals(expectedAnalog, sensor.analog());
            int[] pure = SkySensorRules.evaluate(
                SkySensorMode.CONJUNCTION,
                star,
                45,
                false,
                conjunctionTime,
                star.altitude(SkyObject.turn(conjunctionTime, 0.0F)),
                0,
                true);
            assertEquals(pure[1], sensor.analog());
        } finally {
            SkyConfig.setConjunctions(oldEnabled);
        }

        // METEOR: counts only live meteors within 128 blocks; analog count*5 capped 15.
        world.setWorldTime(dayTime);
        sensor.setMode(SkySensorMode.METEOR);
        sensor.update(world, 0, 64, 0);
        assertEquals(0, world.getBlockMetadata(0, 64, 0));
        MeteorEntity one = new MeteorEntity(world);
        one.setPosition(10.0D, 80.0D, 0.0D);
        world.addEntity(one);
        sensor.update(world, 0, 64, 0);
        assertEquals(15, world.getBlockMetadata(0, 64, 0));
        assertEquals(5, sensor.analog());
        MeteorEntity two = new MeteorEntity(world);
        two.setPosition(-20.0D, 70.0D, 15.0D);
        world.addEntity(two);
        sensor.update(world, 0, 64, 0);
        assertEquals(10, sensor.analog());
        MeteorEntity far = new MeteorEntity(world);
        far.setPosition(200.0D, 70.0D, 0.0D);
        world.addEntity(far);
        sensor.update(world, 0, 64, 0);
        assertEquals(10, sensor.analog(), "meteor beyond 128 blocks must not count");
        two.setDead();
        sensor.update(world, 0, 64, 0);
        assertEquals(5, sensor.analog(), "dead meteor must not count");

        // SHOWER: active 15/15, tonight 0/7, otherwise 0/0.
        boolean oldShowers = config.meteorShowers();
        boolean oldMeteors = config.meteors();
        int oldEvery = config.meteorShowerEvery();
        try {
            config.setMeteors(true);
            config.setMeteorShowers(true);
            config.setMeteorShowerEvery(1);
            sensor.setMode(SkySensorMode.SHOWER);
            world.setWorldTime(4L * 24000L + 14000L);
            sensor.update(world, 0, 64, 0);
            assertEquals(15, world.getBlockMetadata(0, 64, 0));
            assertEquals(15, sensor.analog());
            world.setWorldTime(4L * 24000L + 12500L);
            sensor.update(world, 0, 64, 0);
            assertEquals(0, world.getBlockMetadata(0, 64, 0));
            assertEquals(7, sensor.analog());
            world.setWorldTime(5L * 24000L + 14000L);
            sensor.update(world, 0, 64, 0);
            assertEquals(0, world.getBlockMetadata(0, 64, 0));
            assertEquals(0, sensor.analog());
        } finally {
            config.setMeteorShowers(oldShowers);
            config.setMeteors(oldMeteors);
            config.setMeteorShowerEvery(oldEvery);
        }

        // NEW_MOON: phase 4 signal 15 analog 0; full moon phase 0 signal 0 analog 15.
        sensor.setMode(SkySensorMode.NEW_MOON);
        long newMoon = 4L * 24000L + 1000L;
        world.setWorldTime(newMoon);
        sensor.update(world, 0, 64, 0);
        assertEquals(15, world.getBlockMetadata(0, 64, 0));
        assertEquals(0, sensor.analog());
        world.setWorldTime(0L);
        sensor.update(world, 0, 64, 0);
        assertEquals(0, world.getBlockMetadata(0, 64, 0));
        assertEquals(15, sensor.analog());

        // HARVEST: signal == analog == clamp(round(factor*5)); invert does not change it.
        sensor.setMode(SkySensorMode.HARVEST);
        world.setWorldTime(dayTime);
        sensor.setInvert(false);
        sensor.update(world, 0, 64, 0);
        double factor = SkySensorRules.harvestFactor(world, star, dayTime);
        int expected = SkySensorRules.harvestSignal(factor);
        assertEquals(expected, world.getBlockMetadata(0, 64, 0));
        assertEquals(expected, sensor.analog());
        sensor.setInvert(true);
        sensor.update(world, 0, 64, 0);
        assertEquals(expected, world.getBlockMetadata(0, 64, 0));
        assertEquals(expected, sensor.analog());

        // No sky world gives all zeros and does not write metadata.
        world.provider.hasNoSky = true;
        sensor.setMode(SkySensorMode.NIGHT);
        sensor.setInvert(false);
        world.setWorldTime(dayTime);
        world.setBlockMetadataWithNotify(0, 64, 0, 0, 3);
        sensor.update(world, 0, 64, 0);
        assertEquals(0, world.getBlockMetadata(0, 64, 0));
        assertEquals(0, sensor.analog());
        assertFalse(sensor.altitudeTenths() != 0);
    }

    @Test
    void tickOffsetNotifiesComparatorAndPersistsSettingsAndNbt() {
        CosmosTestWorld world = CosmosTestWorld.create();
        TileEntitySkySensor sensor = world.placeSkySensor(3, 64, 1, 0);
        world.setWorldTime(4L * 24000L + 14000L);
        sensor.setMode(SkySensorMode.NIGHT);
        // setMode updates immediately; reset metadata so only the tick-offset update can change it.
        world.setBlockMetadataWithNotify(3, 64, 1, 0, 3);
        // Offset for (3,64,1): 3*31 + 64*17 + 1 = 93 + 1088 + 1 = 1182; next tick % 10 == 0 at total 8.
        world.setTotalWorldTime(7L);
        sensor.updateEntity();
        assertEquals(0, world.getBlockMetadata(3, 64, 1));
        world.setTotalWorldTime(8L);
        sensor.updateEntity();
        assertEquals(15, world.getBlockMetadata(3, 64, 1));

        // Analog-only change notifies neighbors (e.g. invert changes signal? no, analog change via threshold/alt).
        world.setWorldTime(4L * 24000L + 14000L);
        sensor.setMode(SkySensorMode.STAR_ABOVE);
        sensor.setThreshold(0);
        sensor.update(world, 3, 64, 1);
        int before = world.notifications;
        // Changing altitude while signal stays 15 changes analog and must notify comparator.
        world.setWorldTime(4L * 24000L + 16000L);
        sensor.update(world, 3, 64, 1);
        assertTrue(world.notifications > before, "analog change must notify neighbors");

        sensor.setMode(SkySensorMode.HARVEST);
        sensor.setStar(SkyObject.NEUTRON_STAR);
        sensor.setThreshold(999);
        assertEquals(90, sensor.threshold());
        sensor.setThreshold(-5);
        assertEquals(0, sensor.threshold());
        sensor.setInvert(true);
        sensor.setThreshold(30);
        NBTTagCompound settings = sensor.captureSettings();
        TileEntitySkySensor copy = new TileEntitySkySensor();
        copy.applySettings(settings);
        assertEquals(sensor.mode(), copy.mode());
        assertEquals(sensor.star(), copy.star());
        assertEquals(sensor.threshold(), copy.threshold());
        assertEquals(sensor.inverted(), copy.inverted());

        NBTTagCompound tag = new NBTTagCompound();
        sensor.writeToNBT(tag);
        TileEntitySkySensor loaded = new TileEntitySkySensor();
        loaded.readFromNBT(tag);
        assertEquals(sensor.mode(), loaded.mode());
        assertEquals(sensor.star(), loaded.star());
        assertEquals(sensor.threshold(), loaded.threshold());
        assertEquals(sensor.inverted(), loaded.inverted());
        assertEquals(sensor.analog(), loaded.analog());
        assertEquals(sensor.altitudeTenths(), loaded.altitudeTenths());
        NBTTagCompound empty = new TileEntitySkySensor().captureSettings();
        assertTrue(empty.hasNoTags());
        assertEquals(SkySensorMode.HARVEST, SkySensorMode.byId(-1));
        assertEquals(9, SkySensorMode.values().length);
        assertTrue(new Random(1L) != null);
    }
}
