package io.github.miguelsilvaporto.sccport.controller;

import java.util.Properties;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Server settings of the controller and network energy, same names and defaults as SCC 1.7.3
 * {@code SccServerConfig}: power on by default, 4,000,000 FE buffer, 100,000 FE/t input,
 * power factor 100 %, order patience off by default.
 */
public final class ControllerConfig {

    public static final boolean DEFAULT_POWER = true;
    public static final boolean DEFAULT_REQUIRE_CONTROLLER = true;
    public static final boolean DEFAULT_SECURITY = false;
    public static final int DEFAULT_CONTROLLER_CAPACITY = 4000000;
    public static final int DEFAULT_CONTROLLER_TRANSFER = 100000;
    public static final int DEFAULT_POWER_FACTOR = 100;
    public static final int DEFAULT_ORDER_TIMEOUT = 0;
    public static final int DEFAULT_ORDER_TIMEOUT_MAX = 0;
    public static final int DEFAULT_PARALLEL_STEPS = 8;

    public static final int MIN_CONTROLLER_CAPACITY = 1000;
    public static final int MAX_CONTROLLER_CAPACITY = 100000000;
    public static final int MIN_CONTROLLER_TRANSFER = 1;
    public static final int MAX_CONTROLLER_TRANSFER = 10000000;
    public static final int MIN_POWER_FACTOR = 0;
    public static final int MAX_POWER_FACTOR = 10000;
    public static final int MIN_ORDER_TIMEOUT = -1;
    public static final int MAX_ORDER_TIMEOUT = 604800;
    public static final int MIN_PARALLEL_STEPS = 0;
    public static final int MAX_PARALLEL_STEPS = 32;

    public static final boolean DEFAULT_OVERDRIVE = true;
    public static final int DEFAULT_OVERDRIVE_MAX = 128;
    public static final int DEFAULT_OVERDRIVE_RAMP_SECONDS = 15;
    public static final int MIN_OVERDRIVE_MAX = 1;
    public static final int MAX_OVERDRIVE_MAX = 100000;
    public static final int MIN_OVERDRIVE_RAMP_SECONDS = 0;
    public static final int MAX_OVERDRIVE_RAMP_SECONDS = 3600;
    public static final int MIN_OVERDRIVE_COST = 0;
    public static final int MAX_OVERDRIVE_COST = 10000;
    public static final int MIN_BREAK_BLOCKS = 1;
    public static final int MAX_BREAK_BLOCKS = 1024;
    public static final int MIN_BREAK_TICKS = 1;
    public static final int MAX_BREAK_TICKS = 1200;
    public static final int[] DEFAULT_BREAK_BLOCKS = { 1, 1, 1, 4, 8, 16 };
    public static final int[] DEFAULT_BREAK_TICKS = { 40, 20, 10, 10, 10, 10 };
    public static final long MIN_CALC_TICKS_PER_OPERATION = -1L;
    public static final long MAX_CALC_TICKS_PER_OPERATION = 72000L;
    public static final long MIN_CALC_PARALLEL_JOBS = -1L;
    public static final long MAX_CALC_PARALLEL_JOBS = 4096L;
    public static final long MIN_CALC_ENERGY_PER_TICK = -1L;
    public static final long MAX_CALC_ENERGY_PER_TICK = SccTier.UNLIMITED_ENERGY_RATE;
    public static final long MIN_CALC_RANGE_BONUS = -1L;
    public static final long MAX_CALC_RANGE_BONUS = 1000000L;
    public static final long DEFAULT_CALC_TICKS_PER_OPERATION = -1L;
    public static final long DEFAULT_CALC_PARALLEL_JOBS = -1L;
    public static final long DEFAULT_CALC_ENERGY_PER_TICK = -1L;
    public static final long DEFAULT_CALC_RANGE_BONUS = -1L;
    public static final long[] DEFAULT_CALC_TICKS = { -1L, -1L, -1L, -1L, -1L, -1L };
    public static final long[] DEFAULT_CALC_PARALLEL = { -1L, -1L, -1L, -1L, -1L, -1L };
    public static final long[] DEFAULT_CALC_ENERGY = { -1L, -1L, -1L, -1L, -1L, -1L };
    public static final long[] DEFAULT_CALC_RANGE = { -1L, -1L, -1L, -1L, -1L, -1L };
    public static final int[] DEFAULT_OVERDRIVE_COSTS = { 1, 2, 4, 8 };
    public static final int DEFAULT_WORMHOLE_BASE = 1000;
    public static final int DEFAULT_WORMHOLE_PER_BLOCK = 10;
    public static final int DEFAULT_WORMHOLE_DIMENSION = 50000;
    public static final int DEFAULT_WORMHOLE_COOLDOWN = 5;
    public static final boolean DEFAULT_WORMHOLE_LEASHED = true;
    public static final int DEFAULT_WORMHOLE_REMOTE_COST = 150;
    public static final int DEFAULT_WORMHOLE_REMOTE_COOLDOWN = 30;
    public static final int DEFAULT_WORMHOLE_REMOTE_OPEN = 10;
    public static final boolean DEFAULT_WORMHOLE_REMOTE_SHARED = true;
    public static final boolean DEFAULT_WORMHOLE_PREVIEW = true;
    public static final int[] DEFAULT_WORMHOLE_BLOCKED_DIMENSIONS = { -28, -29, -30, -31, -32 };
    public static final int MIN_WORMHOLE_BASE = 0;
    public static final int MAX_WORMHOLE_BASE = 100000000;
    public static final int MIN_WORMHOLE_PER_BLOCK = 0;
    public static final int MAX_WORMHOLE_PER_BLOCK = 1000000;
    public static final int MIN_WORMHOLE_DIMENSION = 0;
    public static final int MAX_WORMHOLE_DIMENSION = 1000000000;
    public static final int MIN_WORMHOLE_COOLDOWN = 0;
    public static final int MAX_WORMHOLE_COOLDOWN = 3600;
    public static final int MIN_WORMHOLE_REMOTE_COST = 0;
    public static final int MAX_WORMHOLE_REMOTE_COST = 10000;
    public static final int MIN_WORMHOLE_REMOTE_COOLDOWN = 0;
    public static final int MAX_WORMHOLE_REMOTE_COOLDOWN = 3600;
    public static final int MIN_WORMHOLE_REMOTE_OPEN = 2;
    public static final int MAX_WORMHOLE_REMOTE_OPEN = 120;
    public static final int MAX_WORMHOLE_BLOCKED_DIMENSIONS = 64;
    public static final String[] BREAKING_TIERS = { "Basic", "RedDwarf", "YellowStar", "BlueGiant", "NeutronStar",
        "Singularity" };

    public static final int DEFAULT_CRADLE_SPEED = 100;
    public static final int DEFAULT_CRADLE_RANGE = 64;
    public static final int DEFAULT_CRADLE_HOLE_MERGES = 1;
    public static final int DEFAULT_CRADLE_HOLE_MERGE_BONUS = 10000;
    public static final int DEFAULT_CRADLE_FOOD_PER_CHRONON = 40;
    public static final boolean DEFAULT_CRADLE_BLAST = false;
    public static final int MIN_CRADLE_SPEED = 1;
    public static final int MAX_CRADLE_SPEED = 100000000;
    public static final int MIN_CRADLE_RANGE = 0;
    public static final int MAX_CRADLE_RANGE = 1024;
    public static final int MIN_CRADLE_HOLE_MERGES = 0;
    public static final int MAX_CRADLE_HOLE_MERGES = 1000;
    public static final int MIN_CRADLE_HOLE_MERGE_BONUS = 0;
    public static final int MAX_CRADLE_HOLE_MERGE_BONUS = 100000000;
    public static final int MIN_CRADLE_FOOD_PER_CHRONON = 0;
    public static final int MAX_CRADLE_FOOD_PER_CHRONON = 1000000;
    public static final boolean DEFAULT_FACTORY_LOG = true;
    public static final boolean DEFAULT_AE2_PROVIDER = true;
    public static final boolean DEFAULT_METEORS = true;
    public static final int DEFAULT_METEOR_CHANCE = 12;
    public static final int MIN_METEOR_CHANCE = 0;
    public static final int MAX_METEOR_CHANCE = 100;
    public static final boolean DEFAULT_METEORS_AVOID_CLAIMS = true;
    public static final boolean DEFAULT_METEOR_SHOWERS = true;
    public static final int DEFAULT_METEOR_SHOWER_EVERY = 1;
    public static final int MIN_METEOR_SHOWER_EVERY = 1;
    public static final int MAX_METEOR_SHOWER_EVERY = 100;
    public static final int DEFAULT_METEOR_SHOWER_METEORS = 4;
    public static final int MIN_METEOR_SHOWER_METEORS = 0;
    public static final int MAX_METEOR_SHOWER_METEORS = 20;
    public static final boolean DEFAULT_LITTLE_STAR_LIGHT_BLOCKS = false;
    public static final int DEFAULT_CHRONO_SKIP_COST = 1;
    public static final int DEFAULT_CHRONO_HOLD_COST = 1;
    public static final int DEFAULT_CHRONO_WEATHER_COST = 1;
    public static final int MIN_CHRONO_COST = 0;
    public static final int MAX_CHRONO_COST = 64;
    public static final int DEFAULT_ORBIT_MAGIC_RESIST_PER_STRENGTH = 15;
    public static final int DEFAULT_ORBIT_MAGIC_RESIST_CAP = 60;
    public static final int MIN_ORBIT_MAGIC_RESIST = 0;
    public static final int MAX_ORBIT_MAGIC_RESIST = 100;
    public static final boolean DEFAULT_ORBIT_VISUALS_ENABLED = true;
    /** Orbit-satellites task names for the same defaults. */
    public static final int DEFAULT_ORBIT_MAGIC_PER_STRENGTH = DEFAULT_ORBIT_MAGIC_RESIST_PER_STRENGTH;
    public static final int DEFAULT_ORBIT_MAGIC_CAP = DEFAULT_ORBIT_MAGIC_RESIST_CAP;
    public static final boolean DEFAULT_ORBIT_VISUALS = DEFAULT_ORBIT_VISUALS_ENABLED;
    public static final int MIN_ORBIT_MAGIC = MIN_ORBIT_MAGIC_RESIST;
    public static final int MAX_ORBIT_MAGIC = MAX_ORBIT_MAGIC_RESIST;

    private static ControllerConfig global = new ControllerConfig();

    private boolean power = DEFAULT_POWER;
    private boolean requireController = DEFAULT_REQUIRE_CONTROLLER;
    private boolean quarryLoadsWorkChunk = true;
    private boolean quarryLoadsOwnChunk = true;
    private boolean security = DEFAULT_SECURITY;
    private int controllerCapacity = DEFAULT_CONTROLLER_CAPACITY;
    private int controllerTransfer = DEFAULT_CONTROLLER_TRANSFER;
    private int powerFactor = DEFAULT_POWER_FACTOR;
    private int orderTimeout = DEFAULT_ORDER_TIMEOUT;
    private int orderTimeoutMax = DEFAULT_ORDER_TIMEOUT_MAX;
    private int parallelSteps = DEFAULT_PARALLEL_STEPS;
    private int[] breakBlocks = DEFAULT_BREAK_BLOCKS.clone();
    private int[] breakTicks = DEFAULT_BREAK_TICKS.clone();
    private long[] calcTicksPerOperation = DEFAULT_CALC_TICKS.clone();
    private long[] calcParallelJobs = DEFAULT_CALC_PARALLEL.clone();
    private long[] calcEnergyPerTick = DEFAULT_CALC_ENERGY.clone();
    private long[] calcRangeBonus = DEFAULT_CALC_RANGE.clone();
    private boolean overdrive = DEFAULT_OVERDRIVE;
    private int overdriveMax = DEFAULT_OVERDRIVE_MAX;
    private int overdriveRampSeconds = DEFAULT_OVERDRIVE_RAMP_SECONDS;
    private int[] overdriveCosts = DEFAULT_OVERDRIVE_COSTS.clone();
    private int wormholeBase = DEFAULT_WORMHOLE_BASE;
    private int wormholePerBlock = DEFAULT_WORMHOLE_PER_BLOCK;
    private int wormholeDimension = DEFAULT_WORMHOLE_DIMENSION;
    private int wormholeCooldown = DEFAULT_WORMHOLE_COOLDOWN;
    private boolean wormholeLeashed = DEFAULT_WORMHOLE_LEASHED;
    private int wormholeRemoteCost = DEFAULT_WORMHOLE_REMOTE_COST;
    private int wormholeRemoteCooldown = DEFAULT_WORMHOLE_REMOTE_COOLDOWN;
    private int wormholeRemoteOpen = DEFAULT_WORMHOLE_REMOTE_OPEN;
    private boolean wormholeRemoteShared = DEFAULT_WORMHOLE_REMOTE_SHARED;
    private boolean wormholePreview = DEFAULT_WORMHOLE_PREVIEW;
    private int[] wormholeBlockedDimensions = DEFAULT_WORMHOLE_BLOCKED_DIMENSIONS.clone();
    private int cradleSpeed = DEFAULT_CRADLE_SPEED;
    private int cradleRange = DEFAULT_CRADLE_RANGE;
    private int cradleHoleMerges = DEFAULT_CRADLE_HOLE_MERGES;
    private int cradleHoleMergeBonus = DEFAULT_CRADLE_HOLE_MERGE_BONUS;
    private int cradleFoodPerChronon = DEFAULT_CRADLE_FOOD_PER_CHRONON;
    private boolean cradleBlast = DEFAULT_CRADLE_BLAST;
    private boolean factoryLog = DEFAULT_FACTORY_LOG;
    private boolean ae2Provider = DEFAULT_AE2_PROVIDER;
    private boolean meteors = DEFAULT_METEORS;
    private int meteorChance = DEFAULT_METEOR_CHANCE;
    private boolean meteorsAvoidClaims = DEFAULT_METEORS_AVOID_CLAIMS;
    private boolean meteorShowers = DEFAULT_METEOR_SHOWERS;
    private int meteorShowerEvery = DEFAULT_METEOR_SHOWER_EVERY;
    private int meteorShowerMeteors = DEFAULT_METEOR_SHOWER_METEORS;
    private boolean littleStarLightBlocks = DEFAULT_LITTLE_STAR_LIGHT_BLOCKS;
    private int chronoSkipCost = DEFAULT_CHRONO_SKIP_COST;
    private int chronoHoldCost = DEFAULT_CHRONO_HOLD_COST;
    private int chronoWeatherCost = DEFAULT_CHRONO_WEATHER_COST;
    private int orbitMagicResistPerStrength = DEFAULT_ORBIT_MAGIC_RESIST_PER_STRENGTH;
    private int orbitMagicResistCap = DEFAULT_ORBIT_MAGIC_RESIST_CAP;
    private boolean orbitVisualsEnabled = DEFAULT_ORBIT_VISUALS_ENABLED;

    public static ControllerConfig get() {
        return global;
    }

    public static void setGlobal(ControllerConfig config) {
        global = config == null ? new ControllerConfig() : config;
        global.applyToTiers();
    }

    /** Pushes the effective per-tier numbers into {@link SccTier} so machines see them at once. */
    public void applyToTiers() {
        for (SccTier tier : SccTier.values()) {
            int index = tier.ordinal();
            tier.applyBalance(
                calcTicksPerOperation[index],
                calcParallelJobs[index],
                calcEnergyPerTick[index],
                calcRangeBonus[index]);
        }
    }

    public ControllerConfig copy() {
        ControllerConfig copy = new ControllerConfig();
        copy.power = power;
        copy.requireController = requireController;
        copy.quarryLoadsWorkChunk = quarryLoadsWorkChunk;
        copy.quarryLoadsOwnChunk = quarryLoadsOwnChunk;
        copy.security = security;
        copy.controllerCapacity = controllerCapacity;
        copy.controllerTransfer = controllerTransfer;
        copy.powerFactor = powerFactor;
        copy.orderTimeout = orderTimeout;
        copy.orderTimeoutMax = orderTimeoutMax;
        copy.parallelSteps = parallelSteps;
        copy.breakBlocks = breakBlocks.clone();
        copy.breakTicks = breakTicks.clone();
        copy.calcTicksPerOperation = calcTicksPerOperation.clone();
        copy.calcParallelJobs = calcParallelJobs.clone();
        copy.calcEnergyPerTick = calcEnergyPerTick.clone();
        copy.calcRangeBonus = calcRangeBonus.clone();
        copy.overdrive = overdrive;
        copy.overdriveMax = overdriveMax;
        copy.overdriveRampSeconds = overdriveRampSeconds;
        copy.overdriveCosts = overdriveCosts.clone();
        copy.wormholeBase = wormholeBase;
        copy.wormholePerBlock = wormholePerBlock;
        copy.wormholeDimension = wormholeDimension;
        copy.wormholeCooldown = wormholeCooldown;
        copy.wormholeLeashed = wormholeLeashed;
        copy.wormholeRemoteCost = wormholeRemoteCost;
        copy.wormholeRemoteCooldown = wormholeRemoteCooldown;
        copy.wormholeRemoteOpen = wormholeRemoteOpen;
        copy.wormholeRemoteShared = wormholeRemoteShared;
        copy.wormholePreview = wormholePreview;
        copy.wormholeBlockedDimensions = wormholeBlockedDimensions.clone();
        copy.cradleSpeed = cradleSpeed;
        copy.cradleRange = cradleRange;
        copy.cradleHoleMerges = cradleHoleMerges;
        copy.cradleHoleMergeBonus = cradleHoleMergeBonus;
        copy.cradleFoodPerChronon = cradleFoodPerChronon;
        copy.cradleBlast = cradleBlast;
        copy.factoryLog = factoryLog;
        copy.ae2Provider = ae2Provider;
        copy.meteors = meteors;
        copy.meteorChance = meteorChance;
        copy.meteorsAvoidClaims = meteorsAvoidClaims;
        copy.meteorShowers = meteorShowers;
        copy.meteorShowerEvery = meteorShowerEvery;
        copy.meteorShowerMeteors = meteorShowerMeteors;
        copy.littleStarLightBlocks = littleStarLightBlocks;
        copy.chronoSkipCost = chronoSkipCost;
        copy.chronoHoldCost = chronoHoldCost;
        copy.chronoWeatherCost = chronoWeatherCost;
        copy.orbitMagicResistPerStrength = orbitMagicResistPerStrength;
        copy.orbitMagicResistCap = orbitMagicResistCap;
        copy.orbitVisualsEnabled = orbitVisualsEnabled;
        return copy;
    }

    public boolean power() {
        return power;
    }

    public void setPower(boolean value) {
        power = value;
    }

    /** A running Star Quarry keeps its own chunk loaded. */
    public boolean quarryLoadsOwnChunk() {
        return quarryLoadsOwnChunk;
    }

    /** A running Star Quarry keeps the chunk it digs in loaded. */
    public boolean quarryLoadsWorkChunk() {
        return quarryLoadsWorkChunk;
    }

    public boolean requireController() {
        return requireController;
    }

    public void setRequireController(boolean value) {
        requireController = value;
    }

    public boolean security() {
        return security;
    }

    public void setSecurity(boolean value) {
        security = value;
    }

    public int controllerCapacity() {
        return controllerCapacity;
    }

    public void setControllerCapacity(int value) {
        controllerCapacity = Math.max(MIN_CONTROLLER_CAPACITY, Math.min(MAX_CONTROLLER_CAPACITY, value));
    }

    public int controllerTransfer() {
        return controllerTransfer;
    }

    public void setControllerTransfer(int value) {
        controllerTransfer = Math.max(MIN_CONTROLLER_TRANSFER, Math.min(MAX_CONTROLLER_TRANSFER, value));
    }

    public int powerFactor() {
        return powerFactor;
    }

    public void setPowerFactor(int value) {
        powerFactor = Math.max(MIN_POWER_FACTOR, Math.min(MAX_POWER_FACTOR, value));
    }

    public int orderTimeout() {
        return orderTimeout;
    }

    public void setOrderTimeout(int value) {
        orderTimeout = Math.max(MIN_ORDER_TIMEOUT, Math.min(MAX_ORDER_TIMEOUT, value));
    }

    public int orderTimeoutMax() {
        return orderTimeoutMax;
    }

    /** Simultaneous independent steps of one order; every Job Accelerator adds 2. */
    public int parallelSteps() {
        return parallelSteps;
    }

    public void setParallelSteps(int value) {
        parallelSteps = Math.max(MIN_PARALLEL_STEPS, Math.min(MAX_PARALLEL_STEPS, value));
    }

    public void setOrderTimeoutMax(int value) {
        orderTimeoutMax = Math.max(0, Math.min(MAX_ORDER_TIMEOUT, value));
    }

    public int breakBlocks(int tier) {
        return breakBlocks[clampTier(tier)];
    }

    public int breakBlocks(SccTier tier) {
        return breakBlocks(tier == null ? 0 : tier.ordinal());
    }

    public void setBreakBlocks(int tier, int value) {
        breakBlocks[clampTier(tier)] = Math.max(MIN_BREAK_BLOCKS, Math.min(MAX_BREAK_BLOCKS, value));
    }

    public int breakTicks(int tier) {
        return breakTicks[clampTier(tier)];
    }

    public int breakTicks(SccTier tier) {
        return breakTicks(tier == null ? 0 : tier.ordinal());
    }

    public void setBreakTicks(int tier, int value) {
        breakTicks[clampTier(tier)] = Math.max(MIN_BREAK_TICKS, Math.min(MAX_BREAK_TICKS, value));
    }

    public long calcTicksPerOperation(int tier) {
        return calcTicksPerOperation[clampTier(tier)];
    }

    public long calcTicksPerOperation(SccTier tier) {
        return calcTicksPerOperation(tier == null ? 0 : tier.ordinal());
    }

    public void setCalcTicksPerOperation(int tier, long value) {
        calcTicksPerOperation[clampTier(tier)] = clampLong(
            value,
            MIN_CALC_TICKS_PER_OPERATION,
            MAX_CALC_TICKS_PER_OPERATION);
    }

    public void setCalcTicksPerOperation(SccTier tier, long value) {
        setCalcTicksPerOperation(tier == null ? 0 : tier.ordinal(), value);
    }

    public long calcParallelJobs(int tier) {
        return calcParallelJobs[clampTier(tier)];
    }

    public long calcParallelJobs(SccTier tier) {
        return calcParallelJobs(tier == null ? 0 : tier.ordinal());
    }

    public void setCalcParallelJobs(int tier, long value) {
        calcParallelJobs[clampTier(tier)] = clampLong(value, MIN_CALC_PARALLEL_JOBS, MAX_CALC_PARALLEL_JOBS);
    }

    public void setCalcParallelJobs(SccTier tier, long value) {
        setCalcParallelJobs(tier == null ? 0 : tier.ordinal(), value);
    }

    public long calcEnergyPerTick(int tier) {
        return calcEnergyPerTick[clampTier(tier)];
    }

    public long calcEnergyPerTick(SccTier tier) {
        return calcEnergyPerTick(tier == null ? 0 : tier.ordinal());
    }

    public void setCalcEnergyPerTick(int tier, long value) {
        calcEnergyPerTick[clampTier(tier)] = clampLong(value, MIN_CALC_ENERGY_PER_TICK, MAX_CALC_ENERGY_PER_TICK);
    }

    public void setCalcEnergyPerTick(SccTier tier, long value) {
        setCalcEnergyPerTick(tier == null ? 0 : tier.ordinal(), value);
    }

    public long calcRangeBonus(int tier) {
        return calcRangeBonus[clampTier(tier)];
    }

    public long calcRangeBonus(SccTier tier) {
        return calcRangeBonus(tier == null ? 0 : tier.ordinal());
    }

    public void setCalcRangeBonus(int tier, long value) {
        calcRangeBonus[clampTier(tier)] = clampLong(value, MIN_CALC_RANGE_BONUS, MAX_CALC_RANGE_BONUS);
    }

    public void setCalcRangeBonus(SccTier tier, long value) {
        setCalcRangeBonus(tier == null ? 0 : tier.ordinal(), value);
    }

    private static long clampLong(long value, long min, long max) {
        return Math.max(min, Math.min(max, value));
    }

    public boolean overdrive() {
        return overdrive;
    }

    public void setOverdrive(boolean value) {
        overdrive = value;
    }

    public int overdriveMax() {
        return overdriveMax;
    }

    public void setOverdriveMax(int value) {
        overdriveMax = Math.max(MIN_OVERDRIVE_MAX, Math.min(MAX_OVERDRIVE_MAX, value));
    }

    public int overdriveRampSeconds() {
        return overdriveRampSeconds;
    }

    public void setOverdriveRampSeconds(int value) {
        overdriveRampSeconds = Math.max(MIN_OVERDRIVE_RAMP_SECONDS, Math.min(MAX_OVERDRIVE_RAMP_SECONDS, value));
    }

    /** Chronon per second for step 1..4. */
    public int overdriveCost(int step) {
        int index = Math.max(0, Math.min(overdriveCosts.length - 1, step - 1));
        return overdriveCosts[index];
    }

    public void setOverdriveCost(int step, int value) {
        int index = Math.max(0, Math.min(overdriveCosts.length - 1, step - 1));
        overdriveCosts[index] = Math.max(MIN_OVERDRIVE_COST, Math.min(MAX_OVERDRIVE_COST, value));
    }

    public int wormholeBase() {
        return wormholeBase;
    }

    public void setWormholeBase(int value) {
        wormholeBase = Math.max(MIN_WORMHOLE_BASE, Math.min(MAX_WORMHOLE_BASE, value));
    }

    public int wormholePerBlock() {
        return wormholePerBlock;
    }

    public void setWormholePerBlock(int value) {
        wormholePerBlock = Math.max(MIN_WORMHOLE_PER_BLOCK, Math.min(MAX_WORMHOLE_PER_BLOCK, value));
    }

    public int wormholeDimension() {
        return wormholeDimension;
    }

    public void setWormholeDimension(int value) {
        wormholeDimension = Math.max(MIN_WORMHOLE_DIMENSION, Math.min(MAX_WORMHOLE_DIMENSION, value));
    }

    public int wormholeCooldown() {
        return wormholeCooldown;
    }

    public void setWormholeCooldown(int value) {
        wormholeCooldown = Math.max(MIN_WORMHOLE_COOLDOWN, Math.min(MAX_WORMHOLE_COOLDOWN, value));
    }

    public boolean wormholeLeashed() {
        return wormholeLeashed;
    }

    public void setWormholeLeashed(boolean value) {
        wormholeLeashed = value;
    }

    public int wormholeRemoteCost() {
        return wormholeRemoteCost;
    }

    public void setWormholeRemoteCost(int value) {
        wormholeRemoteCost = Math.max(MIN_WORMHOLE_REMOTE_COST, Math.min(MAX_WORMHOLE_REMOTE_COST, value));
    }

    public int wormholeRemoteCooldown() {
        return wormholeRemoteCooldown;
    }

    public void setWormholeRemoteCooldown(int value) {
        wormholeRemoteCooldown = Math.max(MIN_WORMHOLE_REMOTE_COOLDOWN, Math.min(MAX_WORMHOLE_REMOTE_COOLDOWN, value));
    }

    public int wormholeRemoteOpen() {
        return wormholeRemoteOpen;
    }

    public void setWormholeRemoteOpen(int value) {
        wormholeRemoteOpen = Math.max(MIN_WORMHOLE_REMOTE_OPEN, Math.min(MAX_WORMHOLE_REMOTE_OPEN, value));
    }

    public boolean wormholeRemoteShared() {
        return wormholeRemoteShared;
    }

    public void setWormholeRemoteShared(boolean value) {
        wormholeRemoteShared = value;
    }

    public boolean wormholePreview() {
        return wormholePreview;
    }

    public void setWormholePreview(boolean value) {
        wormholePreview = value;
    }

    /** Blocked dimensions, sorted in insertion order; an empty array means none. */
    public int[] wormholeBlockedDimensions() {
        return wormholeBlockedDimensions.clone();
    }

    public boolean wormholeDimensionBlocked(int dimension) {
        for (int each : wormholeBlockedDimensions) {
            if (each == dimension) {
                return true;
            }
        }
        return false;
    }

    public void setWormholeBlockedDimensions(int[] values) {
        int[] clean = values == null ? new int[0] : values;
        int count = 0;
        int[] unique = new int[Math.min(clean.length, MAX_WORMHOLE_BLOCKED_DIMENSIONS)];
        for (int value : clean) {
            boolean seen = false;
            for (int i = 0; i < count; i++) {
                if (unique[i] == value) {
                    seen = true;
                    break;
                }
            }
            if (!seen && count < unique.length) {
                unique[count++] = value;
            }
        }
        wormholeBlockedDimensions = java.util.Arrays.copyOf(unique, count);
    }

    /** Parses a comma/space separated list of dimension ids; null when invalid or too long. */
    public static int[] parseDimensions(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty() || "none".equalsIgnoreCase(trimmed) || "off".equalsIgnoreCase(trimmed)) {
            return new int[0];
        }
        String[] parts = trimmed.split("[,;\\s]+");
        if (parts.length > MAX_WORMHOLE_BLOCKED_DIMENSIONS) {
            return null;
        }
        int[] values = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                values[i] = Integer.parseInt(parts[i].trim());
            } catch (NumberFormatException exception) {
                return null;
            }
        }
        return values;
    }

    public static String showDimensions(int[] values) {
        if (values == null || values.length == 0) {
            return "none";
        }
        StringBuilder text = new StringBuilder();
        for (int value : values) {
            if (text.length() > 0) {
                text.append(',');
            }
            text.append(value);
        }
        return text.toString();
    }

    public int cradleSpeed() {
        return cradleSpeed;
    }

    public void setCradleSpeed(int value) {
        cradleSpeed = value < MIN_CRADLE_SPEED ? DEFAULT_CRADLE_SPEED : Math.min(MAX_CRADLE_SPEED, value);
    }

    public int cradleRange() {
        return cradleRange;
    }

    public void setCradleRange(int value) {
        cradleRange = value < MIN_CRADLE_RANGE ? DEFAULT_CRADLE_RANGE : Math.min(MAX_CRADLE_RANGE, value);
    }

    public int cradleHoleMerges() {
        return cradleHoleMerges;
    }

    public void setCradleHoleMerges(int value) {
        cradleHoleMerges = value < MIN_CRADLE_HOLE_MERGES ? DEFAULT_CRADLE_HOLE_MERGES
            : Math.min(MAX_CRADLE_HOLE_MERGES, value);
    }

    public int cradleHoleMergeBonus() {
        return cradleHoleMergeBonus;
    }

    public void setCradleHoleMergeBonus(int value) {
        cradleHoleMergeBonus = value < MIN_CRADLE_HOLE_MERGE_BONUS ? DEFAULT_CRADLE_HOLE_MERGE_BONUS
            : Math.min(MAX_CRADLE_HOLE_MERGE_BONUS, value);
    }

    public int cradleFoodPerChronon() {
        return cradleFoodPerChronon;
    }

    public void setCradleFoodPerChronon(int value) {
        cradleFoodPerChronon = value < MIN_CRADLE_FOOD_PER_CHRONON ? DEFAULT_CRADLE_FOOD_PER_CHRONON
            : Math.min(MAX_CRADLE_FOOD_PER_CHRONON, value);
    }

    public boolean cradleBlast() {
        return cradleBlast;
    }

    public void setCradleBlast(boolean value) {
        cradleBlast = value;
    }

    private static int clampTier(int tier) {
        return Math.max(0, Math.min(DEFAULT_BREAK_BLOCKS.length - 1, tier));
    }

    /** Does the Network Antenna offer what SCC can build to an ME network next to it? */
    public boolean ae2Provider() {
        return ae2Provider;
    }

    public void setAe2Provider(boolean value) {
        ae2Provider = value;
    }

    public boolean factoryLog() {
        return factoryLog;
    }

    public void setFactoryLog(boolean value) {
        factoryLog = value;
    }

    public boolean meteors() {
        return meteors;
    }

    public void setMeteors(boolean value) {
        meteors = value;
    }

    public int meteorChance() {
        return meteorChance;
    }

    public void setMeteorChance(int value) {
        meteorChance = Math.max(MIN_METEOR_CHANCE, Math.min(MAX_METEOR_CHANCE, value));
    }

    public boolean meteorsAvoidClaims() {
        return meteorsAvoidClaims;
    }

    public void setMeteorsAvoidClaims(boolean value) {
        meteorsAvoidClaims = value;
    }

    public boolean meteorShowers() {
        return meteorShowers;
    }

    public void setMeteorShowers(boolean value) {
        meteorShowers = value;
    }

    public int meteorShowerEvery() {
        return meteorShowerEvery;
    }

    public void setMeteorShowerEvery(int value) {
        meteorShowerEvery = Math.max(MIN_METEOR_SHOWER_EVERY, Math.min(MAX_METEOR_SHOWER_EVERY, value));
    }

    public int meteorShowerMeteors() {
        return meteorShowerMeteors;
    }

    public void setMeteorShowerMeteors(int value) {
        meteorShowerMeteors = Math.max(MIN_METEOR_SHOWER_METEORS, Math.min(MAX_METEOR_SHOWER_METEORS, value));
    }

    public boolean littleStarLightBlocks() {
        return littleStarLightBlocks;
    }

    public void setLittleStarLightBlocks(boolean value) {
        littleStarLightBlocks = value;
    }

    public int chronoSkipCost() {
        return chronoSkipCost;
    }

    public void setChronoSkipCost(int value) {
        chronoSkipCost = Math.max(MIN_CHRONO_COST, Math.min(MAX_CHRONO_COST, value));
    }

    public int chronoHoldCost() {
        return chronoHoldCost;
    }

    public void setChronoHoldCost(int value) {
        chronoHoldCost = Math.max(MIN_CHRONO_COST, Math.min(MAX_CHRONO_COST, value));
    }

    public int chronoWeatherCost() {
        return chronoWeatherCost;
    }

    public void setChronoWeatherCost(int value) {
        chronoWeatherCost = Math.max(MIN_CHRONO_COST, Math.min(MAX_CHRONO_COST, value));
    }

    public int orbitMagicResistPerStrength() {
        return orbitMagicResistPerStrength;
    }

    public void setOrbitMagicResistPerStrength(int value) {
        orbitMagicResistPerStrength = Math.max(MIN_ORBIT_MAGIC_RESIST, Math.min(MAX_ORBIT_MAGIC_RESIST, value));
    }

    public int orbitMagicResistCap() {
        return orbitMagicResistCap;
    }

    public void setOrbitMagicResistCap(int value) {
        orbitMagicResistCap = Math.max(MIN_ORBIT_MAGIC_RESIST, Math.min(MAX_ORBIT_MAGIC_RESIST, value));
    }

    public boolean orbitVisualsEnabled() {
        return orbitVisualsEnabled;
    }

    public void setOrbitVisualsEnabled(boolean value) {
        orbitVisualsEnabled = value;
    }

    /** Reads a named setting from its text value; false when the name or value is not valid. */
    public boolean apply(String name, String value) {
        if (name == null || value == null) {
            return false;
        }
        String key = name.trim();
        String text = value.trim();
        if ("power".equalsIgnoreCase(key)) {
            Boolean bool = bool(text);
            if (bool == null) {
                return false;
            }
            power = bool.booleanValue();
            return true;
        }
        if ("quarryLoadsOwnChunk".equalsIgnoreCase(key)) {
            Boolean bool = bool(text);
            if (bool == null) {
                return false;
            }
            quarryLoadsOwnChunk = bool.booleanValue();
            return true;
        }
        if ("quarryLoadsWorkChunk".equalsIgnoreCase(key)) {
            Boolean bool = bool(text);
            if (bool == null) {
                return false;
            }
            quarryLoadsWorkChunk = bool.booleanValue();
            return true;
        }
        if ("requireController".equalsIgnoreCase(key)) {
            Boolean bool = bool(text);
            if (bool == null) {
                return false;
            }
            requireController = bool.booleanValue();
            return true;
        }
        if ("security".equalsIgnoreCase(key)) {
            Boolean bool = bool(text);
            if (bool == null) {
                return false;
            }
            security = bool.booleanValue();
            return true;
        }
        if ("overdrive".equalsIgnoreCase(key)) {
            Boolean bool = bool(text);
            if (bool == null) {
                return false;
            }
            overdrive = bool.booleanValue();
            return true;
        }
        if ("wormholeLeashed".equalsIgnoreCase(key)) {
            Boolean bool = bool(text);
            if (bool == null) {
                return false;
            }
            wormholeLeashed = bool.booleanValue();
            return true;
        }
        if ("wormholeRemoteShared".equalsIgnoreCase(key)) {
            Boolean bool = bool(text);
            if (bool == null) {
                return false;
            }
            wormholeRemoteShared = bool.booleanValue();
            return true;
        }
        if ("wormholePreview".equalsIgnoreCase(key)) {
            Boolean bool = bool(text);
            if (bool == null) {
                return false;
            }
            wormholePreview = bool.booleanValue();
            return true;
        }
        if ("wormholeBlockedDimensions".equalsIgnoreCase(key)) {
            int[] parsed = parseDimensions(text);
            if (parsed == null) {
                return false;
            }
            setWormholeBlockedDimensions(parsed);
            return true;
        }
        if ("cradleBlast".equalsIgnoreCase(key)) {
            Boolean bool = bool(text);
            if (bool == null) {
                return false;
            }
            cradleBlast = bool.booleanValue();
            return true;
        }
        if ("cradleSpeed".equalsIgnoreCase(key)) {
            int number = parseInt(text);
            if (number < MIN_CRADLE_SPEED || number > MAX_CRADLE_SPEED) {
                return false;
            }
            cradleSpeed = number;
            return true;
        }
        if ("cradleRange".equalsIgnoreCase(key)) {
            int number = parseInt(text);
            if (number < MIN_CRADLE_RANGE || number > MAX_CRADLE_RANGE) {
                return false;
            }
            cradleRange = number;
            return true;
        }
        if ("cradleHoleMerges".equalsIgnoreCase(key)) {
            int number = parseInt(text);
            if (number < MIN_CRADLE_HOLE_MERGES || number > MAX_CRADLE_HOLE_MERGES) {
                return false;
            }
            cradleHoleMerges = number;
            return true;
        }
        if ("cradleHoleMergeBonus".equalsIgnoreCase(key)) {
            int number = parseInt(text);
            if (number < MIN_CRADLE_HOLE_MERGE_BONUS || number > MAX_CRADLE_HOLE_MERGE_BONUS) {
                return false;
            }
            cradleHoleMergeBonus = number;
            return true;
        }
        if ("cradleFoodPerChronon".equalsIgnoreCase(key)) {
            int number = parseInt(text);
            if (number < MIN_CRADLE_FOOD_PER_CHRONON || number > MAX_CRADLE_FOOD_PER_CHRONON) {
                return false;
            }
            cradleFoodPerChronon = number;
            return true;
        }
        if ("ae2Provider".equalsIgnoreCase(key)) {
            Boolean bool = bool(text);
            if (bool == null) {
                return false;
            }
            ae2Provider = bool.booleanValue();
            return true;
        }
        if ("factoryLog".equalsIgnoreCase(key)) {
            Boolean bool = bool(text);
            if (bool == null) {
                return false;
            }
            factoryLog = bool.booleanValue();
            return true;
        }
        if ("meteors".equalsIgnoreCase(key)) {
            Boolean bool = bool(text);
            if (bool == null) {
                return false;
            }
            meteors = bool.booleanValue();
            return true;
        }
        if ("meteorsAvoidClaims".equalsIgnoreCase(key)) {
            Boolean bool = bool(text);
            if (bool == null) {
                return false;
            }
            meteorsAvoidClaims = bool.booleanValue();
            return true;
        }
        if ("meteorShowers".equalsIgnoreCase(key)) {
            Boolean bool = bool(text);
            if (bool == null) {
                return false;
            }
            meteorShowers = bool.booleanValue();
            return true;
        }
        if ("littleStarLightBlocks".equalsIgnoreCase(key)) {
            Boolean bool = bool(text);
            if (bool == null) {
                return false;
            }
            littleStarLightBlocks = bool.booleanValue();
            return true;
        }
        if ("orbitVisualsEnabled".equalsIgnoreCase(key)) {
            Boolean bool = bool(text);
            if (bool == null) {
                return false;
            }
            orbitVisualsEnabled = bool.booleanValue();
            return true;
        }
        int tier = breakingTierOf(key, "breakBlocks");
        if (tier >= 0) {
            int number = parseInt(text);
            if (number < MIN_BREAK_BLOCKS || number > MAX_BREAK_BLOCKS) {
                return false;
            }
            setBreakBlocks(tier, number);
            return true;
        }
        tier = breakingTierOf(key, "breakTicks");
        if (tier >= 0) {
            int number = parseInt(text);
            if (number < MIN_BREAK_TICKS || number > MAX_BREAK_TICKS) {
                return false;
            }
            setBreakTicks(tier, number);
            return true;
        }
        tier = breakingTierOf(key, "calcTicksPerOperation");
        if (tier >= 0) {
            long number = parseLong(text);
            if (number < MIN_CALC_TICKS_PER_OPERATION || number > MAX_CALC_TICKS_PER_OPERATION) {
                return false;
            }
            setCalcTicksPerOperation(tier, number);
            return true;
        }
        tier = breakingTierOf(key, "calcParallelJobs");
        if (tier >= 0) {
            long number = parseLong(text);
            if (number < MIN_CALC_PARALLEL_JOBS || number > MAX_CALC_PARALLEL_JOBS) {
                return false;
            }
            setCalcParallelJobs(tier, number);
            return true;
        }
        tier = breakingTierOf(key, "calcEnergyPerTick");
        if (tier >= 0) {
            long number = parseLong(text);
            if (number < MIN_CALC_ENERGY_PER_TICK || number > MAX_CALC_ENERGY_PER_TICK) {
                return false;
            }
            setCalcEnergyPerTick(tier, number);
            return true;
        }
        tier = breakingTierOf(key, "calcRangeBonus");
        if (tier >= 0) {
            long number = parseLong(text);
            if (number < MIN_CALC_RANGE_BONUS || number > MAX_CALC_RANGE_BONUS) {
                return false;
            }
            setCalcRangeBonus(tier, number);
            return true;
        }
        int step = overdriveCostStep(key);
        if (step > 0) {
            int number = parseInt(text);
            if (number < MIN_OVERDRIVE_COST || number > MAX_OVERDRIVE_COST) {
                return false;
            }
            setOverdriveCost(step, number);
            return true;
        }
        int number;
        try {
            number = Integer.parseInt(text);
        } catch (NumberFormatException exception) {
            return false;
        }
        if ("controllerCapacity".equalsIgnoreCase(key)) {
            if (number < MIN_CONTROLLER_CAPACITY || number > MAX_CONTROLLER_CAPACITY) {
                return false;
            }
            controllerCapacity = number;
            return true;
        }
        if ("controllerTransfer".equalsIgnoreCase(key)) {
            if (number < MIN_CONTROLLER_TRANSFER || number > MAX_CONTROLLER_TRANSFER) {
                return false;
            }
            controllerTransfer = number;
            return true;
        }
        if ("powerFactor".equalsIgnoreCase(key)) {
            if (number < MIN_POWER_FACTOR || number > MAX_POWER_FACTOR) {
                return false;
            }
            powerFactor = number;
            return true;
        }
        if ("orderTimeout".equalsIgnoreCase(key)) {
            if (number < MIN_ORDER_TIMEOUT || number > MAX_ORDER_TIMEOUT) {
                return false;
            }
            orderTimeout = number;
            return true;
        }
        if ("orderTimeoutMax".equalsIgnoreCase(key)) {
            if (number < 0 || number > MAX_ORDER_TIMEOUT) {
                return false;
            }
            orderTimeoutMax = number;
            return true;
        }
        if ("parallelSteps".equalsIgnoreCase(key)) {
            if (number < MIN_PARALLEL_STEPS || number > MAX_PARALLEL_STEPS) {
                return false;
            }
            parallelSteps = number;
            return true;
        }
        if ("overdriveMax".equalsIgnoreCase(key)) {
            if (number < MIN_OVERDRIVE_MAX || number > MAX_OVERDRIVE_MAX) {
                return false;
            }
            overdriveMax = number;
            return true;
        }
        if ("overdriveRampSeconds".equalsIgnoreCase(key)) {
            if (number < MIN_OVERDRIVE_RAMP_SECONDS || number > MAX_OVERDRIVE_RAMP_SECONDS) {
                return false;
            }
            overdriveRampSeconds = number;
            return true;
        }
        if ("wormholeBase".equalsIgnoreCase(key)) {
            if (number < MIN_WORMHOLE_BASE || number > MAX_WORMHOLE_BASE) {
                return false;
            }
            wormholeBase = number;
            return true;
        }
        if ("wormholePerBlock".equalsIgnoreCase(key)) {
            if (number < MIN_WORMHOLE_PER_BLOCK || number > MAX_WORMHOLE_PER_BLOCK) {
                return false;
            }
            wormholePerBlock = number;
            return true;
        }
        if ("wormholeDimension".equalsIgnoreCase(key)) {
            if (number < MIN_WORMHOLE_DIMENSION || number > MAX_WORMHOLE_DIMENSION) {
                return false;
            }
            wormholeDimension = number;
            return true;
        }
        if ("wormholeCooldown".equalsIgnoreCase(key)) {
            if (number < MIN_WORMHOLE_COOLDOWN || number > MAX_WORMHOLE_COOLDOWN) {
                return false;
            }
            wormholeCooldown = number;
            return true;
        }
        if ("wormholeRemoteCost".equalsIgnoreCase(key)) {
            if (number < MIN_WORMHOLE_REMOTE_COST || number > MAX_WORMHOLE_REMOTE_COST) {
                return false;
            }
            wormholeRemoteCost = number;
            return true;
        }
        if ("wormholeRemoteCooldown".equalsIgnoreCase(key)) {
            if (number < MIN_WORMHOLE_REMOTE_COOLDOWN || number > MAX_WORMHOLE_REMOTE_COOLDOWN) {
                return false;
            }
            wormholeRemoteCooldown = number;
            return true;
        }
        if ("wormholeRemoteOpen".equalsIgnoreCase(key)) {
            if (number < MIN_WORMHOLE_REMOTE_OPEN || number > MAX_WORMHOLE_REMOTE_OPEN) {
                return false;
            }
            wormholeRemoteOpen = number;
            return true;
        }
        if ("meteorChance".equalsIgnoreCase(key)) {
            if (number < MIN_METEOR_CHANCE || number > MAX_METEOR_CHANCE) {
                return false;
            }
            meteorChance = number;
            return true;
        }
        if ("meteorShowerEvery".equalsIgnoreCase(key)) {
            if (number < MIN_METEOR_SHOWER_EVERY || number > MAX_METEOR_SHOWER_EVERY) {
                return false;
            }
            meteorShowerEvery = number;
            return true;
        }
        if ("meteorShowerMeteors".equalsIgnoreCase(key)) {
            if (number < MIN_METEOR_SHOWER_METEORS || number > MAX_METEOR_SHOWER_METEORS) {
                return false;
            }
            meteorShowerMeteors = number;
            return true;
        }
        if ("chronoSkipCost".equalsIgnoreCase(key)) {
            if (number < MIN_CHRONO_COST || number > MAX_CHRONO_COST) {
                return false;
            }
            chronoSkipCost = number;
            return true;
        }
        if ("chronoHoldCost".equalsIgnoreCase(key)) {
            if (number < MIN_CHRONO_COST || number > MAX_CHRONO_COST) {
                return false;
            }
            chronoHoldCost = number;
            return true;
        }
        if ("chronoWeatherCost".equalsIgnoreCase(key)) {
            if (number < MIN_CHRONO_COST || number > MAX_CHRONO_COST) {
                return false;
            }
            chronoWeatherCost = number;
            return true;
        }
        if ("orbitMagicResistPerStrength".equalsIgnoreCase(key)) {
            if (number < MIN_ORBIT_MAGIC_RESIST || number > MAX_ORBIT_MAGIC_RESIST) {
                return false;
            }
            orbitMagicResistPerStrength = number;
            return true;
        }
        if ("orbitMagicResistCap".equalsIgnoreCase(key)) {
            if (number < MIN_ORBIT_MAGIC_RESIST || number > MAX_ORBIT_MAGIC_RESIST) {
                return false;
            }
            orbitMagicResistCap = number;
            return true;
        }
        return false;
    }

    private static int parseInt(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException exception) {
            return Integer.MIN_VALUE;
        }
    }

    private static long parseLong(String text) {
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException exception) {
            return Long.MIN_VALUE;
        }
    }

    private static int breakingTierOf(String key, String prefix) {
        if (!startsWithIgnoreCase(key, prefix)) {
            return -1;
        }
        String suffix = key.substring(prefix.length());
        for (int i = 0; i < BREAKING_TIERS.length; i++) {
            if (BREAKING_TIERS[i].equalsIgnoreCase(suffix)) {
                return i;
            }
        }
        return -1;
    }

    private static int overdriveCostStep(String key) {
        if (!startsWithIgnoreCase(key, "overdriveCost") || key.length() != "overdriveCost".length() + 1) {
            return -1;
        }
        char digit = key.charAt(key.length() - 1);
        if (digit < '1' || digit > '4') {
            return -1;
        }
        return digit - '0';
    }

    private static boolean startsWithIgnoreCase(String text, String prefix) {
        return text != null && prefix != null
            && text.length() >= prefix.length()
            && text.regionMatches(true, 0, prefix, 0, prefix.length());
    }

    public String show(String name) {
        if ("power".equalsIgnoreCase(name)) {
            return "power = " + (power ? "on" : "off");
        }
        if ("quarryLoadsOwnChunk".equalsIgnoreCase(name)) {
            return "quarryLoadsOwnChunk = " + (quarryLoadsOwnChunk ? "on" : "off");
        }
        if ("quarryLoadsWorkChunk".equalsIgnoreCase(name)) {
            return "quarryLoadsWorkChunk = " + (quarryLoadsWorkChunk ? "on" : "off");
        }
        if ("requireController".equalsIgnoreCase(name)) {
            return "requireController = " + (requireController ? "on" : "off");
        }
        if ("security".equalsIgnoreCase(name)) {
            return "security = " + (security ? "on" : "off");
        }
        if ("controllerCapacity".equalsIgnoreCase(name)) {
            return "controllerCapacity = " + controllerCapacity;
        }
        if ("controllerTransfer".equalsIgnoreCase(name)) {
            return "controllerTransfer = " + controllerTransfer;
        }
        if ("powerFactor".equalsIgnoreCase(name)) {
            return "powerFactor = " + powerFactor;
        }
        if ("orderTimeout".equalsIgnoreCase(name)) {
            return "orderTimeout = " + orderTimeout;
        }
        if ("orderTimeoutMax".equalsIgnoreCase(name)) {
            return "orderTimeoutMax = " + orderTimeoutMax;
        }
        if ("parallelSteps".equalsIgnoreCase(name)) {
            return "parallelSteps = " + parallelSteps;
        }
        if ("overdrive".equalsIgnoreCase(name)) {
            return "overdrive = " + (overdrive ? "on" : "off");
        }
        int tier = breakingTierOf(name, "breakBlocks");
        if (tier >= 0) {
            return "breakBlocks" + BREAKING_TIERS[tier] + " = " + breakBlocks[tier];
        }
        tier = breakingTierOf(name, "breakTicks");
        if (tier >= 0) {
            return "breakTicks" + BREAKING_TIERS[tier] + " = " + breakTicks[tier];
        }
        tier = breakingTierOf(name, "calcTicksPerOperation");
        if (tier >= 0) {
            return "calcTicksPerOperation" + BREAKING_TIERS[tier] + " = " + calcTicksPerOperation[tier];
        }
        tier = breakingTierOf(name, "calcParallelJobs");
        if (tier >= 0) {
            return "calcParallelJobs" + BREAKING_TIERS[tier] + " = " + calcParallelJobs[tier];
        }
        tier = breakingTierOf(name, "calcEnergyPerTick");
        if (tier >= 0) {
            return "calcEnergyPerTick" + BREAKING_TIERS[tier] + " = " + calcEnergyPerTick[tier];
        }
        tier = breakingTierOf(name, "calcRangeBonus");
        if (tier >= 0) {
            return "calcRangeBonus" + BREAKING_TIERS[tier] + " = " + calcRangeBonus[tier];
        }
        int step = overdriveCostStep(name);
        if (step > 0) {
            return "overdriveCost" + step + " = " + overdriveCost(step);
        }
        if ("overdriveMax".equalsIgnoreCase(name)) {
            return "overdriveMax = " + overdriveMax;
        }
        if ("overdriveRampSeconds".equalsIgnoreCase(name)) {
            return "overdriveRampSeconds = " + overdriveRampSeconds;
        }
        if ("wormholeBase".equalsIgnoreCase(name)) {
            return "wormholeBase = " + wormholeBase;
        }
        if ("wormholePerBlock".equalsIgnoreCase(name)) {
            return "wormholePerBlock = " + wormholePerBlock;
        }
        if ("wormholeDimension".equalsIgnoreCase(name)) {
            return "wormholeDimension = " + wormholeDimension;
        }
        if ("wormholeCooldown".equalsIgnoreCase(name)) {
            return "wormholeCooldown = " + wormholeCooldown;
        }
        if ("wormholeLeashed".equalsIgnoreCase(name)) {
            return "wormholeLeashed = " + (wormholeLeashed ? "on" : "off");
        }
        if ("wormholeRemoteCost".equalsIgnoreCase(name)) {
            return "wormholeRemoteCost = " + wormholeRemoteCost;
        }
        if ("wormholeRemoteCooldown".equalsIgnoreCase(name)) {
            return "wormholeRemoteCooldown = " + wormholeRemoteCooldown;
        }
        if ("wormholeRemoteOpen".equalsIgnoreCase(name)) {
            return "wormholeRemoteOpen = " + wormholeRemoteOpen;
        }
        if ("wormholeRemoteShared".equalsIgnoreCase(name)) {
            return "wormholeRemoteShared = " + (wormholeRemoteShared ? "on" : "off");
        }
        if ("wormholePreview".equalsIgnoreCase(name)) {
            return "wormholePreview = " + (wormholePreview ? "on" : "off");
        }
        if ("wormholeBlockedDimensions".equalsIgnoreCase(name)) {
            return "wormholeBlockedDimensions = " + showDimensions(wormholeBlockedDimensions);
        }
        if ("cradleBlast".equalsIgnoreCase(name)) {
            return "cradleBlast = " + (cradleBlast ? "on" : "off");
        }
        if ("cradleSpeed".equalsIgnoreCase(name)) {
            return "cradleSpeed = " + cradleSpeed;
        }
        if ("cradleRange".equalsIgnoreCase(name)) {
            return "cradleRange = " + cradleRange;
        }
        if ("cradleHoleMerges".equalsIgnoreCase(name)) {
            return "cradleHoleMerges = " + cradleHoleMerges;
        }
        if ("cradleHoleMergeBonus".equalsIgnoreCase(name)) {
            return "cradleHoleMergeBonus = " + cradleHoleMergeBonus;
        }
        if ("cradleFoodPerChronon".equalsIgnoreCase(name)) {
            return "cradleFoodPerChronon = " + cradleFoodPerChronon;
        }
        if ("ae2Provider".equalsIgnoreCase(name)) {
            return "ae2Provider = " + (ae2Provider ? "on" : "off");
        }
        if ("factoryLog".equalsIgnoreCase(name)) {
            return "factoryLog = " + (factoryLog ? "on" : "off");
        }
        if ("meteors".equalsIgnoreCase(name)) {
            return "meteors = " + (meteors ? "on" : "off");
        }
        if ("meteorChance".equalsIgnoreCase(name)) {
            return "meteorChance = " + meteorChance;
        }
        if ("meteorsAvoidClaims".equalsIgnoreCase(name)) {
            return "meteorsAvoidClaims = " + (meteorsAvoidClaims ? "on" : "off");
        }
        if ("meteorShowers".equalsIgnoreCase(name)) {
            return "meteorShowers = " + (meteorShowers ? "on" : "off");
        }
        if ("meteorShowerEvery".equalsIgnoreCase(name)) {
            return "meteorShowerEvery = " + meteorShowerEvery;
        }
        if ("meteorShowerMeteors".equalsIgnoreCase(name)) {
            return "meteorShowerMeteors = " + meteorShowerMeteors;
        }
        if ("littleStarLightBlocks".equalsIgnoreCase(name)) {
            return "littleStarLightBlocks = " + (littleStarLightBlocks ? "on" : "off");
        }
        if ("chronoSkipCost".equalsIgnoreCase(name)) {
            return "chronoSkipCost = " + chronoSkipCost;
        }
        if ("chronoHoldCost".equalsIgnoreCase(name)) {
            return "chronoHoldCost = " + chronoHoldCost;
        }
        if ("chronoWeatherCost".equalsIgnoreCase(name)) {
            return "chronoWeatherCost = " + chronoWeatherCost;
        }
        if ("orbitMagicResistPerStrength".equalsIgnoreCase(name)) {
            return "orbitMagicResistPerStrength = " + orbitMagicResistPerStrength;
        }
        if ("orbitMagicResistCap".equalsIgnoreCase(name)) {
            return "orbitMagicResistCap = " + orbitMagicResistCap;
        }
        if ("orbitVisualsEnabled".equalsIgnoreCase(name)) {
            return "orbitVisualsEnabled = " + (orbitVisualsEnabled ? "on" : "off");
        }
        return null;
    }

    private static Boolean bool(String text) {
        if ("on".equalsIgnoreCase(text) || "true".equalsIgnoreCase(text) || "1".equals(text)) {
            return Boolean.TRUE;
        }
        if ("off".equalsIgnoreCase(text) || "false".equalsIgnoreCase(text) || "0".equals(text)) {
            return Boolean.FALSE;
        }
        return null;
    }

    public void save(Properties properties) {
        if (properties == null) {
            return;
        }
        properties.setProperty("power", Boolean.toString(power));
        properties.setProperty("quarryLoadsOwnChunk", Boolean.toString(quarryLoadsOwnChunk));
        properties.setProperty("quarryLoadsWorkChunk", Boolean.toString(quarryLoadsWorkChunk));
        properties.setProperty("requireController", Boolean.toString(requireController));
        properties.setProperty("security", Boolean.toString(security));
        properties.setProperty("controllerCapacity", Integer.toString(controllerCapacity));
        properties.setProperty("controllerTransfer", Integer.toString(controllerTransfer));
        properties.setProperty("powerFactor", Integer.toString(powerFactor));
        properties.setProperty("orderTimeout", Integer.toString(orderTimeout));
        properties.setProperty("orderTimeoutMax", Integer.toString(orderTimeoutMax));
        properties.setProperty("parallelSteps", Integer.toString(parallelSteps));
        properties.setProperty("overdrive", Boolean.toString(overdrive));
        properties.setProperty("overdriveMax", Integer.toString(overdriveMax));
        properties.setProperty("overdriveRampSeconds", Integer.toString(overdriveRampSeconds));
        properties.setProperty("factoryLog", Boolean.toString(factoryLog));
        properties.setProperty("ae2Provider", Boolean.toString(ae2Provider));
        properties.setProperty("meteors", Boolean.toString(meteors));
        properties.setProperty("meteorChance", Integer.toString(meteorChance));
        properties.setProperty("meteorsAvoidClaims", Boolean.toString(meteorsAvoidClaims));
        properties.setProperty("meteorShowers", Boolean.toString(meteorShowers));
        properties.setProperty("meteorShowerEvery", Integer.toString(meteorShowerEvery));
        properties.setProperty("meteorShowerMeteors", Integer.toString(meteorShowerMeteors));
        properties.setProperty("littleStarLightBlocks", Boolean.toString(littleStarLightBlocks));
        properties.setProperty("chronoSkipCost", Integer.toString(chronoSkipCost));
        properties.setProperty("chronoHoldCost", Integer.toString(chronoHoldCost));
        properties.setProperty("chronoWeatherCost", Integer.toString(chronoWeatherCost));
        properties.setProperty("orbitMagicResistPerStrength", Integer.toString(orbitMagicResistPerStrength));
        properties.setProperty("orbitMagicResistCap", Integer.toString(orbitMagicResistCap));
        properties.setProperty("orbitVisualsEnabled", Boolean.toString(orbitVisualsEnabled));
        for (int step = 1; step <= 4; step++) {
            properties.setProperty("overdriveCost" + step, Integer.toString(overdriveCost(step)));
        }
        for (int tier = 0; tier < BREAKING_TIERS.length; tier++) {
            properties.setProperty("breakBlocks" + BREAKING_TIERS[tier], Integer.toString(breakBlocks[tier]));
            properties.setProperty("breakTicks" + BREAKING_TIERS[tier], Integer.toString(breakTicks[tier]));
            properties.setProperty(
                "calcTicksPerOperation" + BREAKING_TIERS[tier],
                Long.toString(calcTicksPerOperation[tier]));
            properties.setProperty("calcParallelJobs" + BREAKING_TIERS[tier], Long.toString(calcParallelJobs[tier]));
            properties.setProperty("calcEnergyPerTick" + BREAKING_TIERS[tier], Long.toString(calcEnergyPerTick[tier]));
            properties.setProperty("calcRangeBonus" + BREAKING_TIERS[tier], Long.toString(calcRangeBonus[tier]));
        }
        properties.setProperty("wormholeBase", Integer.toString(wormholeBase));
        properties.setProperty("wormholePerBlock", Integer.toString(wormholePerBlock));
        properties.setProperty("wormholeDimension", Integer.toString(wormholeDimension));
        properties.setProperty("wormholeCooldown", Integer.toString(wormholeCooldown));
        properties.setProperty("wormholeLeashed", Boolean.toString(wormholeLeashed));
        properties.setProperty("wormholeRemoteCost", Integer.toString(wormholeRemoteCost));
        properties.setProperty("wormholeRemoteCooldown", Integer.toString(wormholeRemoteCooldown));
        properties.setProperty("wormholeRemoteOpen", Integer.toString(wormholeRemoteOpen));
        properties.setProperty("wormholeRemoteShared", Boolean.toString(wormholeRemoteShared));
        properties.setProperty("wormholePreview", Boolean.toString(wormholePreview));
        properties.setProperty("wormholeBlockedDimensions", showDimensions(wormholeBlockedDimensions));
        properties.setProperty("cradleSpeed", Integer.toString(cradleSpeed));
        properties.setProperty("cradleRange", Integer.toString(cradleRange));
        properties.setProperty("cradleHoleMerges", Integer.toString(cradleHoleMerges));
        properties.setProperty("cradleHoleMergeBonus", Integer.toString(cradleHoleMergeBonus));
        properties.setProperty("cradleFoodPerChronon", Integer.toString(cradleFoodPerChronon));
        properties.setProperty("cradleBlast", Boolean.toString(cradleBlast));
    }

    public static ControllerConfig load(Properties properties) {
        ControllerConfig config = new ControllerConfig();
        if (properties == null) {
            return config;
        }
        // Old defaults from SCC 1.7.3's migration: 200k buffer / 5k transfer were replaced by 4M / 100k.
        if ("200000".equals(properties.getProperty("controllerCapacity"))) {
            properties.setProperty("controllerCapacity", Integer.toString(DEFAULT_CONTROLLER_CAPACITY));
        }
        if ("5000".equals(properties.getProperty("controllerTransfer"))) {
            properties.setProperty("controllerTransfer", Integer.toString(DEFAULT_CONTROLLER_TRANSFER));
        }
        String[] names = { "power", "requireController", "security", "controllerCapacity", "controllerTransfer",
            "powerFactor", "orderTimeout", "orderTimeoutMax", "parallelSteps", "overdrive", "overdriveMax",
            "overdriveRampSeconds", "overdriveCost1", "overdriveCost2", "overdriveCost3", "overdriveCost4",
            "wormholeBase", "wormholePerBlock", "wormholeDimension", "wormholeCooldown", "wormholeLeashed",
            "wormholeRemoteCost", "wormholeRemoteCooldown", "wormholeRemoteOpen", "wormholeRemoteShared",
            "wormholePreview", "wormholeBlockedDimensions", "cradleSpeed", "cradleRange", "cradleHoleMerges",
            "cradleHoleMergeBonus", "cradleFoodPerChronon", "cradleBlast", "factoryLog", "ae2Provider", "meteors",
            "meteorChance", "meteorsAvoidClaims", "meteorShowers", "meteorShowerEvery", "meteorShowerMeteors",
            "littleStarLightBlocks", "chronoSkipCost", "chronoHoldCost", "chronoWeatherCost",
            "orbitMagicResistPerStrength", "orbitMagicResistCap", "orbitVisualsEnabled", "quarryLoadsOwnChunk",
            "quarryLoadsWorkChunk" };
        for (String name : names) {
            String value = properties.getProperty(name);
            if (value != null) {
                config.apply(name, value);
            }
        }
        for (String tier : BREAKING_TIERS) {
            String blocks = properties.getProperty("breakBlocks" + tier);
            if (blocks != null) {
                config.apply("breakBlocks" + tier, blocks);
            }
            String ticks = properties.getProperty("breakTicks" + tier);
            if (ticks != null) {
                config.apply("breakTicks" + tier, ticks);
            }
            for (String prefix : new String[] { "calcTicksPerOperation", "calcParallelJobs", "calcEnergyPerTick",
                "calcRangeBonus" }) {
                String value = properties.getProperty(prefix + tier);
                if (value != null) {
                    config.apply(prefix + tier, value);
                }
            }
        }
        return config;
    }
}
