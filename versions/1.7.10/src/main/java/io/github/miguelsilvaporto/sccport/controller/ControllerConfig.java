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
    private int cradleSpeed = DEFAULT_CRADLE_SPEED;
    private int cradleRange = DEFAULT_CRADLE_RANGE;
    private int cradleHoleMerges = DEFAULT_CRADLE_HOLE_MERGES;
    private int cradleHoleMergeBonus = DEFAULT_CRADLE_HOLE_MERGE_BONUS;
    private int cradleFoodPerChronon = DEFAULT_CRADLE_FOOD_PER_CHRONON;
    private boolean cradleBlast = DEFAULT_CRADLE_BLAST;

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
        copy.cradleSpeed = cradleSpeed;
        copy.cradleRange = cradleRange;
        copy.cradleHoleMerges = cradleHoleMerges;
        copy.cradleHoleMergeBonus = cradleHoleMergeBonus;
        copy.cradleFoodPerChronon = cradleFoodPerChronon;
        copy.cradleBlast = cradleBlast;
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
        for (int step = 1; step <= 4; step++) {
            properties.setProperty("overdriveCost" + step, Integer.toString(overdriveCost(step)));
        }
        for (int tier = 0; tier < BREAKING_TIERS.length; tier++) {
            properties.setProperty("breakBlocks" + BREAKING_TIERS[tier], Integer.toString(breakBlocks[tier]));
            properties.setProperty("breakTicks" + BREAKING_TIERS[tier], Integer.toString(breakTicks[tier]));
        }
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
            "powerFactor", "orderTimeout", "orderTimeoutMax", "overdrive", "overdriveMax", "overdriveRampSeconds",
            "overdriveCost1", "overdriveCost2", "overdriveCost3", "overdriveCost4", "cradleSpeed", "cradleRange",
            "cradleHoleMerges", "cradleHoleMergeBonus", "cradleFoodPerChronon", "cradleBlast" };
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
