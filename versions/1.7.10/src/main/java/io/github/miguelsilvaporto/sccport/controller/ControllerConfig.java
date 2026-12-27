package io.github.miguelsilvaporto.sccport.controller;

import java.util.Properties;

/**
 * Server settings of the controller and network energy, same names and defaults as SCC 1.7.3
 * {@code SccServerConfig}: power on by default, 4,000,000 FE buffer, 100,000 FE/t input,
 * power factor 100 %, order patience off by default.
 */
public final class ControllerConfig {

    public static final boolean DEFAULT_POWER = true;
    public static final boolean DEFAULT_REQUIRE_CONTROLLER = true;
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

    private static ControllerConfig global = new ControllerConfig();

    private boolean power = DEFAULT_POWER;
    private boolean requireController = DEFAULT_REQUIRE_CONTROLLER;
    private int controllerCapacity = DEFAULT_CONTROLLER_CAPACITY;
    private int controllerTransfer = DEFAULT_CONTROLLER_TRANSFER;
    private int powerFactor = DEFAULT_POWER_FACTOR;
    private int orderTimeout = DEFAULT_ORDER_TIMEOUT;
    private int orderTimeoutMax = DEFAULT_ORDER_TIMEOUT_MAX;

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
        copy.controllerCapacity = controllerCapacity;
        copy.controllerTransfer = controllerTransfer;
        copy.powerFactor = powerFactor;
        copy.orderTimeout = orderTimeout;
        copy.orderTimeoutMax = orderTimeoutMax;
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
        return false;
    }

    public String show(String name) {
        if ("power".equalsIgnoreCase(name)) {
            return "power = " + (power ? "on" : "off");
        }
        if ("requireController".equalsIgnoreCase(name)) {
            return "requireController = " + (requireController ? "on" : "off");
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
        properties.setProperty("controllerCapacity", Integer.toString(controllerCapacity));
        properties.setProperty("controllerTransfer", Integer.toString(controllerTransfer));
        properties.setProperty("powerFactor", Integer.toString(powerFactor));
        properties.setProperty("orderTimeout", Integer.toString(orderTimeout));
        properties.setProperty("orderTimeoutMax", Integer.toString(orderTimeoutMax));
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
        String[] names = { "power", "requireController", "controllerCapacity", "controllerTransfer", "powerFactor",
            "orderTimeout", "orderTimeoutMax" };
        for (String name : names) {
            String value = properties.getProperty(name);
            if (value != null) {
                config.apply(name, value);
            }
        }
        return config;
    }
}
