package io.github.miguelsilvaporto.sccport.controller;

/**
 * Operator command handling for the controller settings, pure so it can be tested without the
 * Minecraft command classes. The command layer calls {@link #handle(ControllerConfig, String[],
 * boolean)} with the words after {@code /scc} and the operator flag (permission level 2 in the
 * original {@code SccCommands}); non-handled commands such as {@code network} return
 * {@code handled = false} so the existing command keeps working.
 */
public final class ControllerCommandLogic {

    public static final class Result {

        private final boolean handled;
        private final boolean ok;
        private final String message;

        private Result(boolean handled, boolean ok, String message) {
            this.handled = handled;
            this.ok = ok;
            this.message = message == null ? "" : message;
        }

        public static Result ignored() {
            return new Result(false, true, "");
        }

        public static Result success(String message) {
            return new Result(true, true, message);
        }

        public static Result failure(String message) {
            return new Result(true, false, message);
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
    }

    private static final String[] NAMES = { "power", "requireController", "controllerCapacity", "controllerTransfer",
        "powerFactor", "orderTimeout", "orderTimeoutMax" };

    private ControllerCommandLogic() {}

    public static Result handle(ControllerConfig config, String[] args, boolean operator) {
        if (config == null || args == null || args.length == 0) {
            return Result.ignored();
        }
        String name = match(args[0]);
        if (name == null) {
            return Result.ignored();
        }
        if (!operator) {
            return Result.failure("You do not have permission to change controller settings.");
        }
        if (args.length == 1 || "status".equalsIgnoreCase(args[1])) {
            return Result.success(config.show(name));
        }
        String value = args[1];
        if (args.length > 2) {
            return Result.failure("Usage: /scc " + name + (isBool(name) ? " [on|off]" : " [value]"));
        }
        if (!config.apply(name, value)) {
            return Result.failure("Invalid value for " + name + ": " + value);
        }
        return Result.success(config.show(name));
    }

    public static boolean isSetting(String word) {
        return match(word) != null;
    }

    private static boolean isBool(String name) {
        return "power".equals(name) || "requireController".equals(name);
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
