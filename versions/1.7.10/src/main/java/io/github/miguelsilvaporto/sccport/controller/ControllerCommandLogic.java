package io.github.miguelsilvaporto.sccport.controller;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Operator command handling for the controller settings, pure so it can be tested without the
 * Minecraft command classes. The command layer calls {@link #handle(ControllerConfig, String[],
 * boolean)} with the words after {@code /scc} and the operator flag (permission level 2 in the
 * original {@code SccCommands}); non-handled commands such as {@code network} return
 * {@code handled = false} so the existing command keeps working.
 */
public final class ControllerCommandLogic {

    private static final String[] NOTHING = {};

    public static final class Result {

        private final boolean handled;
        private final boolean ok;
        private final String message;
        private final String key;
        private final Object[] keyArgs;

        private Result(boolean handled, boolean ok, String message, String key, Object[] keyArgs) {
            this.handled = handled;
            this.ok = ok;
            this.message = message == null ? "" : message;
            this.key = key;
            this.keyArgs = keyArgs;
        }

        public static Result ignored() {
            return new Result(false, true, "", null, null);
        }

        public static Result success(String message) {
            return new Result(true, true, message, null, null);
        }

        public static Result failure(String message) {
            return new Result(true, false, message, null, null);
        }

        public static Result failureKey(String key, Object... args) {
            return new Result(true, false, key, key, args);
        }

        public boolean handled() {
            return handled;
        }

        public boolean ok() {
            return ok;
        }

        public String message() {
            return message;
        }

        public String key() {
            return key;
        }

        public Object[] keyArgs() {
            return keyArgs == null ? new Object[0] : keyArgs;
        }
    }

    private static final String[] NAMES = { "power", "requireController", "security", "controllerCapacity",
        "controllerTransfer", "powerFactor", "orderTimeout", "orderTimeoutMax", "parallelSteps", "overdrive",
        "overdriveMax", "overdriveRampSeconds", "overdriveCost1", "overdriveCost2", "overdriveCost3", "overdriveCost4",
        "breakBlocksBasic", "breakBlocksRedDwarf", "breakBlocksYellowStar", "breakBlocksBlueGiant",
        "breakBlocksNeutronStar", "breakBlocksSingularity", "breakTicksBasic", "breakTicksRedDwarf",
        "breakTicksYellowStar", "breakTicksBlueGiant", "breakTicksNeutronStar", "breakTicksSingularity", "factoryLog",
        "ae2Provider", "meteors", "meteorChance", "meteorsAvoidClaims", "meteorShowers", "meteorShowerEvery",
        "meteorShowerMeteors", "littleStarLightBlocks", "chronoSkipCost", "chronoHoldCost", "chronoWeatherCost",
        "orbitMagicResistPerStrength", "orbitMagicResistCap", "orbitVisualsEnabled", "wormholeBase", "wormholePerBlock",
        "wormholeDimension", "wormholeCooldown", "wormholeLeashed", "wormholeRemoteCost", "wormholeRemoteCooldown",
        "wormholeRemoteOpen", "wormholeRemoteShared", "wormholePreview", "wormholeBlockedDimensions",
        "calcTicksPerOperationBasic", "calcTicksPerOperationRedDwarf", "calcTicksPerOperationYellowStar",
        "calcTicksPerOperationBlueGiant", "calcTicksPerOperationNeutronStar", "calcTicksPerOperationSingularity",
        "calcParallelJobsBasic", "calcParallelJobsRedDwarf", "calcParallelJobsYellowStar", "calcParallelJobsBlueGiant",
        "calcParallelJobsNeutronStar", "calcParallelJobsSingularity", "calcEnergyPerTickBasic",
        "calcEnergyPerTickRedDwarf", "calcEnergyPerTickYellowStar", "calcEnergyPerTickBlueGiant",
        "calcEnergyPerTickNeutronStar", "calcEnergyPerTickSingularity", "calcRangeBonusBasic", "calcRangeBonusRedDwarf",
        "calcRangeBonusYellowStar", "calcRangeBonusBlueGiant", "calcRangeBonusNeutronStar", "calcRangeBonusSingularity",
        "cradleSpeed", "cradleRange", "cradleHoleMerges", "cradleHoleMergeBonus", "cradleFoodPerChronon", "cradleBlast",
        "quarryLoadsOwnChunk", "quarryLoadsWorkChunk" };

    private ControllerCommandLogic() {}

    public static Result handle(ControllerConfig config, String[] args, boolean operator) {
        if (config == null || args == null || args.length == 0) {
            return Result.ignored();
        }
        if ("list".equalsIgnoreCase(args[0])) {
            return operator ? Result.success(list(config))
                : Result.failure("You do not have permission to change controller settings.");
        }
        String name = match(args[0]);
        if (name == null) {
            return Result.ignored();
        }
        if (!operator) {
            return Result.failureKey("scc.cmd.controller.nopermission");
        }
        if (args.length == 1 || "status".equalsIgnoreCase(args[1])) {
            return Result.success(config.show(name));
        }
        String value = args[1];
        if (args.length > 2) {
            return Result
                .failureKey(isBool(name) ? "scc.cmd.controller.usage.bool" : "scc.cmd.controller.usage.value", name);
        }
        if (!config.apply(name, value)) {
            return Result.failureKey("scc.cmd.controller.invalid", name, value);
        }
        config.applyToTiers();
        return Result.success(config.show(name));
    }

    /** Words that may stand where the cursor is; the command layer keeps those that match what was typed. */
    public static String[] suggestions(String[] args, boolean operator) {
        if (args == null || args.length == 0) {
            return NOTHING;
        }
        if (args.length == 1) {
            List<String> words = new ArrayList<String>();
            words.add("help");
            words.add("network");
            if (operator) {
                words.add("list");
                words.add("report");
                words.add("relatorio");
                Collections.addAll(words, NAMES);
            }
            return words.toArray(new String[0]);
        }
        String name = match(args[0]);
        if (!operator || name == null || args.length > 2) {
            return NOTHING;
        }
        return isBool(name) ? new String[] { "on", "off", "status" } : new String[] { "status" };
    }

    private static String list(ControllerConfig config) {
        StringBuilder text = new StringBuilder();
        for (String name : NAMES) {
            text.append(text.length() == 0 ? "" : "\n")
                .append(config.show(name));
        }
        return text.toString();
    }

    public static String[] names() {
        return NAMES.clone();
    }

    public static String value(ControllerConfig config, String name) {
        if (config != null && name != null) {
            String shown = config.show(name);
            if (shown != null) {
                int split = shown.indexOf(" = ");
                return split < 0 ? shown : shown.substring(split + 3);
            }
        }
        return "?";
    }

    /** Allowed numbers, or null for a switch. */
    public static String range(String name) {
        switch (name) {
            case "controllerCapacity":
                return ControllerConfig.MIN_CONTROLLER_CAPACITY + "-" + ControllerConfig.MAX_CONTROLLER_CAPACITY;
            case "controllerTransfer":
                return ControllerConfig.MIN_CONTROLLER_TRANSFER + "-" + ControllerConfig.MAX_CONTROLLER_TRANSFER;
            case "powerFactor":
                return ControllerConfig.MIN_POWER_FACTOR + "-" + ControllerConfig.MAX_POWER_FACTOR;
            case "orderTimeout":
            case "orderTimeoutMax":
                return ControllerConfig.MIN_ORDER_TIMEOUT + "-" + ControllerConfig.MAX_ORDER_TIMEOUT;
            case "parallelSteps":
                return ControllerConfig.MIN_PARALLEL_STEPS + "-" + ControllerConfig.MAX_PARALLEL_STEPS;
            case "overdriveMax":
                return ControllerConfig.MIN_OVERDRIVE_MAX + "-" + ControllerConfig.MAX_OVERDRIVE_MAX;
            case "overdriveRampSeconds":
                return ControllerConfig.MIN_OVERDRIVE_RAMP_SECONDS + "-" + ControllerConfig.MAX_OVERDRIVE_RAMP_SECONDS;
            case "overdriveCost1":
            case "overdriveCost2":
            case "overdriveCost3":
            case "overdriveCost4":
                return ControllerConfig.MIN_OVERDRIVE_COST + "-" + ControllerConfig.MAX_OVERDRIVE_COST;
            case "wormholeBase":
                return ControllerConfig.MIN_WORMHOLE_BASE + "-" + ControllerConfig.MAX_WORMHOLE_BASE;
            case "wormholePerBlock":
                return ControllerConfig.MIN_WORMHOLE_PER_BLOCK + "-" + ControllerConfig.MAX_WORMHOLE_PER_BLOCK;
            case "wormholeDimension":
                return ControllerConfig.MIN_WORMHOLE_DIMENSION + "-" + ControllerConfig.MAX_WORMHOLE_DIMENSION;
            case "wormholeCooldown":
                return ControllerConfig.MIN_WORMHOLE_COOLDOWN + "-" + ControllerConfig.MAX_WORMHOLE_COOLDOWN;
            case "wormholeRemoteCost":
                return ControllerConfig.MIN_WORMHOLE_REMOTE_COST + "-" + ControllerConfig.MAX_WORMHOLE_REMOTE_COST;
            case "wormholeRemoteCooldown":
                return ControllerConfig.MIN_WORMHOLE_REMOTE_COOLDOWN + "-"
                    + ControllerConfig.MAX_WORMHOLE_REMOTE_COOLDOWN;
            case "wormholeRemoteOpen":
                return ControllerConfig.MIN_WORMHOLE_REMOTE_OPEN + "-" + ControllerConfig.MAX_WORMHOLE_REMOTE_OPEN;
            case "wormholeBlockedDimensions":
                return "comma-separated ids";
            case "cradleSpeed":
                return ControllerConfig.MIN_CRADLE_SPEED + "-" + ControllerConfig.MAX_CRADLE_SPEED;
            case "cradleRange":
                return ControllerConfig.MIN_CRADLE_RANGE + "-" + ControllerConfig.MAX_CRADLE_RANGE;
            case "cradleHoleMerges":
                return ControllerConfig.MIN_CRADLE_HOLE_MERGES + "-" + ControllerConfig.MAX_CRADLE_HOLE_MERGES;
            case "cradleHoleMergeBonus":
                return ControllerConfig.MIN_CRADLE_HOLE_MERGE_BONUS + "-"
                    + ControllerConfig.MAX_CRADLE_HOLE_MERGE_BONUS;
            case "cradleFoodPerChronon":
                return ControllerConfig.MIN_CRADLE_FOOD_PER_CHRONON + "-"
                    + ControllerConfig.MAX_CRADLE_FOOD_PER_CHRONON;
            case "meteorChance":
                return ControllerConfig.MIN_METEOR_CHANCE + "-" + ControllerConfig.MAX_METEOR_CHANCE;
            case "meteorShowerEvery":
                return ControllerConfig.MIN_METEOR_SHOWER_EVERY + "-" + ControllerConfig.MAX_METEOR_SHOWER_EVERY;
            case "meteorShowerMeteors":
                return ControllerConfig.MIN_METEOR_SHOWER_METEORS + "-" + ControllerConfig.MAX_METEOR_SHOWER_METEORS;
            case "chronoSkipCost":
            case "chronoHoldCost":
            case "chronoWeatherCost":
                return ControllerConfig.MIN_CHRONO_COST + "-" + ControllerConfig.MAX_CHRONO_COST;
            case "orbitMagicResistPerStrength":
            case "orbitMagicResistCap":
                return ControllerConfig.MIN_ORBIT_MAGIC_RESIST + "-" + ControllerConfig.MAX_ORBIT_MAGIC_RESIST;
            default:
                if (name.startsWith("breakBlocks")) {
                    return ControllerConfig.MIN_BREAK_BLOCKS + "-" + ControllerConfig.MAX_BREAK_BLOCKS;
                }
                if (name.startsWith("breakTicks")) {
                    return ControllerConfig.MIN_BREAK_TICKS + "-" + ControllerConfig.MAX_BREAK_TICKS;
                }
                if (name.startsWith("calcTicksPerOperation")) {
                    return ControllerConfig.MIN_CALC_TICKS_PER_OPERATION + "-"
                        + ControllerConfig.MAX_CALC_TICKS_PER_OPERATION;
                }
                if (name.startsWith("calcParallelJobs")) {
                    return ControllerConfig.MIN_CALC_PARALLEL_JOBS + "-" + ControllerConfig.MAX_CALC_PARALLEL_JOBS;
                }
                if (name.startsWith("calcEnergyPerTick")) {
                    return ControllerConfig.MIN_CALC_ENERGY_PER_TICK + "-" + ControllerConfig.MAX_CALC_ENERGY_PER_TICK;
                }
                if (name.startsWith("calcRangeBonus")) {
                    return ControllerConfig.MIN_CALC_RANGE_BONUS + "-" + ControllerConfig.MAX_CALC_RANGE_BONUS;
                }
                return null;
        }
    }

    public static boolean isSetting(String word) {
        return match(word) != null;
    }

    private static boolean isBool(String name) {
        return "power".equals(name) || "requireController".equals(name)
            || "quarryLoadsOwnChunk".equals(name)
            || "quarryLoadsWorkChunk".equals(name)
            || "security".equals(name)
            || "overdrive".equals(name)
            || "wormholeLeashed".equals(name)
            || "wormholeRemoteShared".equals(name)
            || "wormholePreview".equals(name)
            || "cradleBlast".equals(name)
            || "factoryLog".equals(name)
            || "ae2Provider".equals(name)
            || "meteors".equals(name)
            || "meteorsAvoidClaims".equals(name)
            || "meteorShowers".equals(name)
            || "littleStarLightBlocks".equals(name)
            || "orbitVisualsEnabled".equals(name);
    }

    private static String match(String word) {
        if (word == null) {
            return null;
        }
        for (String name : NAMES) {
            if (name.equalsIgnoreCase(word)) {
                return name;
            }
        }
        return null;
    }
}
