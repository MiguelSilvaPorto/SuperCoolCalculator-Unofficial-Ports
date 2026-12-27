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
