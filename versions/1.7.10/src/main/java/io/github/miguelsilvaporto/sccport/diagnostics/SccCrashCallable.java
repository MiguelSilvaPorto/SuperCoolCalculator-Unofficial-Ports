/*
 * Part of Super Cool Calculator (Unofficial Port).
 * The Forge crash report calls SCC to write the rest of the diagnostics log.
 */
package io.github.miguelsilvaporto.sccport.diagnostics;

import cpw.mods.fml.common.ICrashCallable;

/** Crash report section named SCC; never throws. */
public final class SccCrashCallable implements ICrashCallable {

    @Override
    public String getLabel() {
        return "SCC";
    }

    @Override
    public String call() {
        try {
            return SccLog.crashSummary();
        } catch (Throwable error) {
            return "diagnostics unavailable: " + error.getClass()
                .getName();
        }
    }
}
