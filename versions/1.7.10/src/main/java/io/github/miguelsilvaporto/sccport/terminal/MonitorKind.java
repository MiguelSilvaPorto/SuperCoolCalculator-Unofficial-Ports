/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Monitor kinds adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/StorageMonitorBlock.java, CraftingMonitorBlock.java and CalculatorMonitorBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

/** The three monitor blocks that share the same plate, neck and screen. */
public enum MonitorKind {

    STORAGE("storage_monitor"),
    CRAFTING("crafting_monitor"),
    CALCULATOR("calculator_monitor");

    private final String blockName;

    MonitorKind(String blockName) {
        this.blockName = blockName;
    }

    public String blockName() {
        return blockName;
    }

    public boolean storage() {
        return this == STORAGE;
    }

    public boolean crafting() {
        return this == CRAFTING;
    }

    public boolean calculator() {
        return this == CALCULATOR;
    }

    public static MonitorKind byId(int id) {
        MonitorKind[] all = values();
        return id >= 0 && id < all.length ? all[id] : STORAGE;
    }

    public int panelKind() {
        if (this == CRAFTING) {
            return TerminalPanelState.KIND_CRAFTING_MONITOR;
        }
        return this == CALCULATOR ? TerminalPanelState.KIND_CALCULATOR_MONITOR
            : TerminalPanelState.KIND_STORAGE_MONITOR;
    }

    public static MonitorKind byPanelKind(int panelKind) {
        if (panelKind == TerminalPanelState.KIND_CRAFTING_MONITOR) {
            return CRAFTING;
        }
        if (panelKind == TerminalPanelState.KIND_CALCULATOR_MONITOR) {
            return CALCULATOR;
        }
        return panelKind == TerminalPanelState.KIND_STORAGE_MONITOR ? STORAGE : null;
    }
}
