/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client hooks that common item classes reach without touching any client class, so a dedicated
 * server can load the items safely (same pattern as GearScreens).
 */
package io.github.miguelsilvaporto.sccport.tools;

import java.util.function.Supplier;

/** Static client callbacks set by the sided client proxy. */
public final class ToolsClientHooks {

    public static volatile Runnable OPEN_BRUSH = new Runnable() {

        @Override
        public void run() {}
    };

    public static volatile Supplier<String> POCKET_KEY_NAME = new Supplier<String>() {

        @Override
        public String get() {
            return "G";
        }
    };

    private ToolsClientHooks() {}

    public static void openBrush() {
        Runnable action = OPEN_BRUSH;
        if (action != null) {
            action.run();
        }
    }

    public static String pocketKeyName() {
        Supplier<String> supplier = POCKET_KEY_NAME;
        if (supplier == null) {
            return "G";
        }
        try {
            String name = supplier.get();
            return name == null || name.isEmpty() ? "G" : name;
        } catch (Throwable ignored) {
            return "G";
        }
    }
}
