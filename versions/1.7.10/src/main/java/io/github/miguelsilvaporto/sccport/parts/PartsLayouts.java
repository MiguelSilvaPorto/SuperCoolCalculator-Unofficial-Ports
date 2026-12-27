/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure layouts of the Interface, Requester, Redstone Emitter and Destructor windows.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.ArrayList;
import java.util.List;

import io.github.miguelsilvaporto.sccport.terminal.TerminalNumbers;
import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.TextSource;
import io.github.miguelsilvaporto.sccport.window.WindowLayout;
import io.github.miguelsilvaporto.sccport.window.WindowNumbers;

/** Testable text/button geometry of the small network part windows. */
public final class PartsLayouts {

    public static final int INTERFACE_W = 176;
    public static final int INTERFACE_H = 190;
    public static final int REQUESTER_W = 240;
    public static final int REQUESTER_H = 219;
    public static final int EMITTER_W = 176;
    public static final int EMITTER_H = 202;
    public static final int DESTRUCTOR_W = 176;
    public static final int DESTRUCTOR_H = 204;
    public static final int CONSTRUCTOR_W = 176;
    public static final int CONSTRUCTOR_H = 190;
    public static final int COLLECTOR_W = 176;
    public static final int COLLECTOR_H = 220;
    public static final int NETWORK_TOOL_W = 300;
    public static final int NETWORK_TOOL_H = 240;

    private PartsLayouts() {}

    /** Interface window: title and its two section captions. */
    public static WindowLayout interfaceWindow(TextFit.Width metrics, TextSource text) {
        WindowLayout layout = new WindowLayout("Interface", INTERFACE_W, INTERFACE_H, metrics);
        layout.label(text.text("scc.gui.interface.title"), 8, 4, INTERFACE_W - 16, true);
        layout.label(text.text("scc.gui.interface.templates"), 20, 21, INTERFACE_W - 28, true);
        layout.label(text.text("scc.gui.interface.slots"), 20, 65, INTERFACE_W - 28, true);
        return layout;
    }

    /** Requester window rows with their buttons and readouts. */
    public static WindowLayout requester(TextFit.Width metrics, TextSource text, String languageCode) {
        WindowLayout layout = new WindowLayout("Requester", REQUESTER_W, REQUESTER_H, metrics);
        layout.label(text.text("scc.gui.requester.title"), 8, 4, REQUESTER_W - 16, true);
        for (int i = 0; i < TileEntityRequester.ROWS; i++) {
            int y = 19 + i * 19;
            layout.button("toggle" + i, "", 8, y + 1, 12, 12);
            String count = TerminalNumbers.shortNumber(12345L + i);
            layout.label(count, 23, y + 6, 16, true);
            layout.centered(WindowNumbers.grouped(1200L, languageCode), 78, y + 3, 40, true);
            layout.button("minus" + i, "", 63, y + 1, 12, 12);
            layout.button("plus" + i, "", 120, y + 1, 12, 12);
            layout.button("prev" + i, "<", 133, y + 1, 11, 12);
            layout.centered("60s", 145, y + 3, 24, true);
            layout.button("next" + i, ">", 170, y + 1, 11, 12);
            layout.button("batch" + i, WindowNumbers.grouped(64L, languageCode), 182, y + 1, 38, 12);
        }
        layout.button("quiet", "", REQUESTER_W - 22, 2, 15, 11);
        return layout;
    }

    /** Redstone Emitter window. */
    public static WindowLayout emitter(TextFit.Width metrics, TextSource text, String languageCode) {
        WindowLayout layout = new WindowLayout("RedstoneEmitter", EMITTER_W, EMITTER_H, metrics);
        layout.label(text.text("scc.gui.emitter.title"), 8, 4, EMITTER_W - 16, true);
        layout.label(text.text("scc.gui.emitter.pick.short"), 40, 22, EMITTER_W - 48, true);
        layout.label(text.text("scc.gui.emitter.have", TerminalNumbers.shortNumber(1000000L)), 40, 47, 82, true);
        layout.label(text.text("scc.gui.emitter.on"), 123, 47, 46, true);
        layout.centered(WindowNumbers.grouped(1000000L, languageCode), 24, 69, EMITTER_W - 48, true);
        layout.button("minus", "-", 8, 66, 14, 14);
        layout.button("plus", "+", EMITTER_W - 22, 66, 14, 14);
        return layout;
    }

    /** Constructor window. */
    public static WindowLayout constructorWindow(TextFit.Width metrics, TextSource text) {
        WindowLayout layout = new WindowLayout("Constructor", CONSTRUCTOR_W, CONSTRUCTOR_H, metrics);
        layout.label(text.text("scc.gui.constructor.title"), 8, 4, CONSTRUCTOR_W - 16, true);
        layout.label(text.text("scc.gui.constructor.mode.place"), 16, 26, 120, true);
        layout.label(text.text("scc.gui.turn.state", text.text("scc.side.down")), 16, 38, 130, true);
        layout.label("100 " + text.text("scc.gui.constructor.placed"), 16, 49, CONSTRUCTOR_W - 32, true);
        layout.label(text.text("scc.gui.constructor.every", "20"), 8, 69, CONSTRUCTOR_W - 84, true);
        layout.button("turn", "", 120, 66, 14, 14);
        layout.button("minus", "-", 138, 66, 14, 14);
        layout.button("plus", "+", 154, 66, 14, 14);
        return layout;
    }

    /** Item Collector window. */
    public static WindowLayout collector(TextFit.Width metrics, TextSource text, String languageCode) {
        WindowLayout layout = new WindowLayout("ItemCollector", COLLECTOR_W, COLLECTOR_H, metrics);
        layout.label(text.text("scc.gui.collector.title"), 8, 4, COLLECTOR_W - 16, true);
        String collected = text.text("scc.gui.collector.collected", WindowNumbers.grouped(100000L, languageCode));
        String range = text.text("scc.gui.collector.range", "16");
        String every = text.text("scc.gui.collector.every", "20");
        layout.label(collected, 46, 22, COLLECTOR_W - 58, true);
        layout.label(range, 46, 34, COLLECTOR_W - 58, true);
        layout.label(every, 46, 45, COLLECTOR_W - 58, true);
        layout.label(range, 8, 67, COLLECTOR_W - 52, true);
        layout.label(every, 8, 83, COLLECTOR_W - 52, true);
        layout.label(text.text("scc.gui.collector.filter"), 8, 100, COLLECTOR_W - 16, true);
        layout.button("range-", "-", 138, 64, 14, 14);
        layout.button("range+", "+", 154, 64, 14, 14);
        layout.button("every-", "-", 138, 80, 14, 14);
        layout.button("every+", "+", 154, 80, 14, 14);
        return layout;
    }

    /** Network Tool report window with sample report rows. */
    public static WindowLayout networkTool(TextFit.Width metrics, TextSource text, String languageCode) {
        WindowLayout layout = new WindowLayout("NetworkTool", NETWORK_TOOL_W, NETWORK_TOOL_H, metrics);
        layout.label(text.text("scc.gui.tool.title"), 8, 4, NETWORK_TOOL_W - 16, true);
        List<String> sample = new ArrayList<String>();
        sample.add(text.text("scc.gui.tool.nodes", WindowNumbers.grouped(1234L, languageCode)));
        sample.add(text.text("scc.gui.tool.storages", WindowNumbers.grouped(16L, languageCode)));
        sample.add(
            text.text(
                "scc.gui.tool.slots",
                WindowNumbers.grouped(1000L, languageCode),
                WindowNumbers.grouped(2000L, languageCode),
                WindowNumbers.grouped(50L, languageCode)));
        sample.add(
            text.text(
                "scc.gui.tool.energy",
                WindowNumbers.grouped(1000000L, languageCode),
                WindowNumbers.grouped(2000000L, languageCode),
                WindowNumbers.grouped(320L, languageCode)));
        for (int i = 0; i < 19; i++) {
            String row = i < sample.size() ? sample.get(i) : text.text("scc.gui.tool.nojobs");
            layout.label(row, 8, 20 + i * 10, NETWORK_TOOL_W - 22, true);
        }
        layout.label(text.text("scc.gui.report.copied"), 100, NETWORK_TOOL_H - 17, NETWORK_TOOL_W - 172, true);
        layout.button("copy", text.text("scc.gui.report.copy"), 6, NETWORK_TOOL_H - 20, 90, 15);
        layout.button("close", text.text("scc.gui.report.close"), NETWORK_TOOL_W - 66, NETWORK_TOOL_H - 20, 60, 15);
        return layout;
    }

    /** Destructor window. */
    public static WindowLayout destructor(TextFit.Width metrics, TextSource text) {
        WindowLayout layout = new WindowLayout("Destructor", DESTRUCTOR_W, DESTRUCTOR_H, metrics);
        layout.label(text.text("scc.gui.destructor.title"), 8, 4, DESTRUCTOR_W - 16, true);
        String side = text.text("scc.side.down");
        layout.label(text.text("scc.gui.turn.state", side), 40, 24, DESTRUCTOR_W - 48, true);
        layout.label("0 " + text.text("scc.gui.destructor.broken"), 40, 36, DESTRUCTOR_W - 48, true);
        layout.label(text.text("scc.gui.destructor.status.inventory"), 40, 48, DESTRUCTOR_W - 48, true);
        layout.label(text.text("scc.gui.constructor.every", "20"), 8, 69, DESTRUCTOR_W - 84, true);
        layout.label(text.text("scc.gui.destructor.status.idle.facing", side), 10, 107, DESTRUCTOR_W - 20, true);
        layout.button("turn", "", 120, 66, 14, 14);
        layout.button("minus", "-", 138, 66, 14, 14);
        layout.button("plus", "+", 154, 66, 14, 14);
        return layout;
    }
}
