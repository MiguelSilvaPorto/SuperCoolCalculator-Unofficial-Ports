/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Panel state adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WallTerminalBlock.java, WallCraftingTerminalBlock.java, StorageMonitorBlock.java and
 * CraftingMonitorBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.nbt.NBTTagCompound;

/** State of one panel hosted on a cable side: terminal, crafting terminal or one of the monitors. */
public final class TerminalPanelState {

    public static final int KIND_TERMINAL = 0;
    public static final int KIND_CRAFTING = 1;
    public static final int KIND_STORAGE_MONITOR = 2;
    public static final int KIND_CRAFTING_MONITOR = 3;
    public static final int KIND_CALCULATOR_MONITOR = 4;
    public static final int KIND_SECURITY = 5;

    private final int kind;
    private final CraftingGridState grid;
    private final StorageMonitorState monitor;
    private final CalculatorMonitorState calculator;

    public TerminalPanelState(boolean crafting) {
        this(crafting ? KIND_CRAFTING : KIND_TERMINAL);
    }

    public TerminalPanelState(int kind) {
        this.kind = normalizeKind(kind);
        this.grid = this.kind == KIND_CRAFTING ? new CraftingGridState() : null;
        this.monitor = this.kind == KIND_STORAGE_MONITOR ? new StorageMonitorState() : null;
        this.calculator = this.kind == KIND_CALCULATOR_MONITOR ? new CalculatorMonitorState() : null;
    }

    private static int normalizeKind(int kind) {
        return kind >= KIND_TERMINAL && kind <= KIND_SECURITY ? kind : KIND_TERMINAL;
    }

    public int kind() {
        return kind;
    }

    public boolean crafting() {
        return kind == KIND_CRAFTING;
    }

    public boolean monitor() {
        return kind == KIND_STORAGE_MONITOR || kind == KIND_CRAFTING_MONITOR || kind == KIND_CALCULATOR_MONITOR;
    }

    public boolean storageMonitor() {
        return kind == KIND_STORAGE_MONITOR;
    }

    public boolean craftingMonitor() {
        return kind == KIND_CRAFTING_MONITOR;
    }

    public boolean calculatorMonitor() {
        return kind == KIND_CALCULATOR_MONITOR;
    }

    public boolean security() {
        return kind == KIND_SECURITY;
    }

    public MonitorKind monitorKind() {
        return MonitorKind.byPanelKind(kind);
    }

    /** Null for non-crafting panels; the shared grid for a Crafting Terminal panel. */
    public CraftingGridState gridState() {
        return grid;
    }

    /** Settings only: watched item/fluid and display, or report/slot/display; never counts or rates. */
    public NBTTagCompound captureSettings() {
        if (monitor != null) {
            NBTTagCompound tag = monitor.wallSettings();
            return tag.hasNoTags() ? null : tag;
        }
        if (calculator != null) {
            NBTTagCompound tag = calculator.wallSettings();
            String report = calculator.report();
            if (report != null && !report.isEmpty()) {
                tag.setString("Report", report);
            }
            return tag.hasNoTags() ? null : tag;
        }
        return null;
    }

    /** Applies settings carried by a monitor panel item. */
    public void applySettings(NBTTagCompound settings) {
        if (settings == null) {
            return;
        }
        if (monitor != null) {
            monitor.applyWallSettings(settings);
        } else if (calculator != null) {
            calculator.setReport(settings.getString("Report"));
            calculator.applyWallSettings(settings);
        }
    }

    /** Non-null only for a Storage Monitor panel. */
    public StorageMonitorState monitorState() {
        return monitor;
    }

    /** Non-null only for a Calculator Monitor panel. */
    public CalculatorMonitorState calculatorState() {
        return calculator;
    }

    public void writeToNBT(NBTTagCompound tag, boolean includeGrid) {
        if (tag == null) {
            return;
        }
        tag.setInteger("Kind", kind);
        tag.setBoolean("Crafting", kind == KIND_CRAFTING);
        if (includeGrid && grid != null) {
            NBTTagCompound gridTag = new NBTTagCompound();
            grid.writeToNBT(gridTag);
            tag.setTag("GridState", gridTag);
        }
        if (monitor != null) {
            NBTTagCompound monitorTag = new NBTTagCompound();
            monitor.writeToNBT(monitorTag);
            tag.setTag("Monitor", monitorTag);
        }
        if (calculator != null) {
            NBTTagCompound calculatorTag = new NBTTagCompound();
            calculator.writeToNBT(calculatorTag);
            tag.setTag("Calculator", calculatorTag);
        }
    }

    public static TerminalPanelState readFromNBT(NBTTagCompound tag, boolean includeGrid) {
        if (tag == null) {
            return null;
        }
        int kind;
        if (tag.hasKey("Kind")) {
            kind = tag.getInteger("Kind");
        } else {
            kind = tag.getBoolean("Crafting") ? KIND_CRAFTING : KIND_TERMINAL;
        }
        TerminalPanelState state = new TerminalPanelState(kind);
        if (includeGrid && state.crafting() && state.grid != null && tag.hasKey("GridState", 10)) {
            state.grid.readFromNBT(tag.getCompoundTag("GridState"));
        }
        if (state.monitor != null && tag.hasKey("Monitor", 10)) {
            state.monitor.readFromNBT(tag.getCompoundTag("Monitor"));
        }
        if (state.calculator != null && tag.hasKey("Calculator", 10)) {
            state.calculator.readFromNBT(tag.getCompoundTag("Calculator"));
        }
        return state;
    }
}
