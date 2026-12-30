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

    public static final int MIN_CONTROLLER_CAPACITY = 1000;
    public static final int MAX_CONTROLLER_CAPACITY = 100000000;
    public static final int MIN_CONTROLLER_TRANSFER = 1;
    public static final int MAX_CONTROLLER_TRANSFER = 10000000;
    public static final int MIN_POWER_FACTOR = 0;
    public static final int MAX_POWER_FACTOR = 10000;
    public static final int MIN_ORDER_TIMEOUT = -1;
    public static final int MAX_ORDER_TIMEOUT = 604800;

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
    public static final int[] DEFAULT_OVERDRIVE_COSTS = { 1, 2, 4, 8 };
    public static final String[] BREAKING_TIERS = { "Basic", "RedDwarf", "YellowStar", "BlueGiant", "NeutronStar",
        "Singularity" };

    public static final boolean DEFAULT_FACTORY_LOG = true;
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
    private boolean security = DEFAULT_SECURITY;
    private int controllerCapacity = DEFAULT_CONTROLLER_CAPACITY;
    private int controllerTransfer = DEFAULT_CONTROLLER_TRANSFER;
    private int powerFactor = DEFAULT_POWER_FACTOR;
    private int orderTimeout = DEFAULT_ORDER_TIMEOUT;
    private int orderTimeoutMax = DEFAULT_ORDER_TIMEOUT_MAX;
    private int[] breakBlocks = DEFAULT_BREAK_BLOCKS.clone();
    private int[] breakTicks = DEFAULT_BREAK_TICKS.clone();
    private boolean overdrive = DEFAULT_OVERDRIVE;
    private int overdriveMax = DEFAULT_OVERDRIVE_MAX;
    private int overdriveRampSeconds = DEFAULT_OVERDRIVE_RAMP_SECONDS;
    private int[] overdriveCosts = DEFAULT_OVERDRIVE_COSTS.clone();
    private boolean factoryLog = DEFAULT_FACTORY_LOG;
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
    }

    public ControllerConfig copy() {
        ControllerConfig copy = new ControllerConfig();
        copy.power = power;
        copy.requireController = requireController;
        copy.security = security;
        copy.controllerCapacity = controllerCapacity;
        copy.controllerTransfer = controllerTransfer;
        copy.powerFactor = powerFactor;
        copy.orderTimeout = orderTimeout;
        copy.orderTimeoutMax = orderTimeoutMax;
        copy.breakBlocks = breakBlocks.clone();
        copy.breakTicks = breakTicks.clone();
        copy.overdrive = overdrive;
        copy.overdriveMax = overdriveMax;
        copy.overdriveRampSeconds = overdriveRampSeconds;
        copy.overdriveCosts = overdriveCosts.clone();
        copy.factoryLog = factoryLog;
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

    private static int clampTier(int tier) {
        return Math.max(0, Math.min(DEFAULT_BREAK_BLOCKS.length - 1, tier));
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
        properties.setProperty("requireController", Boolean.toString(requireController));
        properties.setProperty("security", Boolean.toString(security));
        properties.setProperty("controllerCapacity", Integer.toString(controllerCapacity));
        properties.setProperty("controllerTransfer", Integer.toString(controllerTransfer));
        properties.setProperty("powerFactor", Integer.toString(powerFactor));
        properties.setProperty("orderTimeout", Integer.toString(orderTimeout));
        properties.setProperty("orderTimeoutMax", Integer.toString(orderTimeoutMax));
        properties.setProperty("overdrive", Boolean.toString(overdrive));
        properties.setProperty("overdriveMax", Integer.toString(overdriveMax));
        properties.setProperty("overdriveRampSeconds", Integer.toString(overdriveRampSeconds));
        properties.setProperty("factoryLog", Boolean.toString(factoryLog));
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
        }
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
            "powerFactor", "orderTimeout", "orderTimeoutMax", "overdrive", "overdriveMax", "overdriveRampSeconds",
            "overdriveCost1", "overdriveCost2", "overdriveCost3", "overdriveCost4", "factoryLog", "meteors",
            "meteorChance", "meteorsAvoidClaims", "meteorShowers", "meteorShowerEvery", "meteorShowerMeteors",
            "littleStarLightBlocks", "chronoSkipCost", "chronoHoldCost", "chronoWeatherCost",
            "orbitMagicResistPerStrength", "orbitMagicResistCap", "orbitVisualsEnabled" };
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
        }
        return config;
    }
}
