package io.github.miguelsilvaporto.sccport.window;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfirmLayout;
import io.github.miguelsilvaporto.sccport.crafter.GreatCrafterLayout;
import io.github.miguelsilvaporto.sccport.forge.AnvilWindowLayout;
import io.github.miguelsilvaporto.sccport.forge.ForgeWindowLayout;
import io.github.miguelsilvaporto.sccport.order.client.BlueprintLayout;
import io.github.miguelsilvaporto.sccport.order.client.OrderDialogLayout;
import io.github.miguelsilvaporto.sccport.order.client.OrderListLayout;
import io.github.miguelsilvaporto.sccport.parts.PartsLayouts;
import io.github.miguelsilvaporto.sccport.processing.ProcessingCalculatorLayout;
import io.github.miguelsilvaporto.sccport.terminal.CraftingTerminalLayout;
import io.github.miguelsilvaporto.sccport.terminal.MonitorWindowLayout;
import io.github.miguelsilvaporto.sccport.terminal.TerminalLayout;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPlayerData;
import io.github.miguelsilvaporto.sccport.transfer.TransferCalculatorLayout;

/**
 * Measures every repaired window for both languages and two display sizes using a font width
 * table; the layouts themselves contain no Minecraft client classes.
 */
class WindowLayoutTest {

    private static final String[] LANG_DOMAINS = { "scc_unofficial", "scc_processing", "scc_parts", "scc_transfer",
        "scc_terminals", "scc_order", "scc_crafters", "scc_forge", "scc_vault", "scc_window" };
    private static final String[] LANGUAGES = { "en_US", "pt_BR" };
    private static final int[][] SCREENS = { { 854, 480 }, { 1920, 1080 } };

    /** Standard Minecraft font widths for the characters used by the tests. */
    private static final class FontTable implements TextFit.Width {

        private static final String ASCII = " !\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijklmnopqrstuvwxyz{|}~";
        private static final int[] WIDTHS = { 4, 2, 5, 6, 6, 8, 7, 2, 5, 5, 5, 6, 2, 6, 2, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6,
            6, 6, 2, 2, 6, 6, 6, 6, 7, 7, 7, 7, 7, 7, 7, 7, 7, 5, 6, 7, 6, 8, 7, 8, 7, 7, 7, 7, 7, 7, 7, 9, 7, 7, 7, 3,
            5, 3, 7, 6, 3, 6, 6, 6, 6, 6, 5, 6, 6, 3, 4, 6, 3, 7, 6, 6, 6, 6, 5, 6, 5, 6, 6, 7, 6, 6, 6, 5, 3, 5, 7 };

        @Override
        public int of(String text) {
            if (text == null) {
                return 0;
            }
            int width = 0;
            for (int i = 0; i < text.length(); i++) {
                width += charWidth(text.charAt(i));
            }
            return width;
        }

        private int charWidth(char c) {
            if (c == '\u00a7') {
                return 0;
            }
            int index = ASCII.indexOf(c);
            if (index >= 0 && index < WIDTHS.length) {
                return WIDTHS[index];
            }
            if (c == ' ' || Character.isWhitespace(c) || c == '\n') {
                return 4;
            }
            if (c == '\u2192' || c == '\u2190'
                || c == '\u221e'
                || c == '\u00b1'
                || c == '\u00d7'
                || c == '\u2026'
                || c == '%'
                || c == '\u00b0') {
                return 9;
            }
            if (c == '\u00b7' || c == '\u2022') {
                return 4;
            }
            if (c >= 128) {
                return Character.isUpperCase(c) ? 7 : 6;
            }
            return 6;
        }
    }

    private static final class LangText implements TextSource {

        private final Map<String, String> values;

        LangText(Map<String, String> values) {
            this.values = values;
        }

        @Override
        public String text(String key, Object... args) {
            String value = values.get(key);
            if (value == null) {
                value = key;
            }
            if (args == null || args.length == 0) {
                return value;
            }
            try {
                return String.format(Locale.ROOT, value, args);
            } catch (RuntimeException e) {
                String result = value;
                for (Object arg : args) {
                    int at = result.indexOf("%s");
                    if (at < 0) {
                        break;
                    }
                    result = result.substring(0, at) + arg + result.substring(at + 2);
                }
                return result;
            }
        }
    }

    @Test
    void everyWindowFitsInsideItsFrameWithoutOverlapInBothLanguagesAndScreenSizes() throws Exception {
        FontTable font = new FontTable();
        for (String language : LANGUAGES) {
            LangText text = new LangText(loadLanguage(language));
            List<WindowLayout> layouts = layouts(font, text, language);
            for (WindowLayout layout : layouts) {
                for (int[] screen : SCREENS) {
                    int scale = fitScale(screen[0], screen[1], layout.width(), layout.height());
                    assertTrue(
                        scale >= 1 && layout.width() <= screen[0] / scale && layout.height() <= screen[1] / scale,
                        layout.name() + " "
                            + layout.width()
                            + "x"
                            + layout.height()
                            + " does not fit "
                            + screen[0]
                            + "x"
                            + screen[1]
                            + " ("
                            + language
                            + ")");
                }
                List<Rect> boxes = new ArrayList<Rect>();
                for (WindowLayout.Label label : layout.labels()) {
                    String where = layout.name() + " [" + language + "] label '" + label.full + "'";
                    assertTrue(label.x >= 0 && label.y >= 0, where + " starts outside the frame");
                    assertTrue(
                        label.right() <= layout.width() && label.bottom() <= layout.height(),
                        where + " ends outside the frame: "
                            + label.x
                            + ","
                            + label.y
                            + " + "
                            + label.width
                            + "x"
                            + label.height);
                    assertTrue(label.scale >= 0.75F, where + " scaled below 0.75: " + label.scale);
                    if (label.cut) {
                        assertNotNull(label.tooltip, where + " is cut without a tooltip");
                        assertFalse(label.tooltip.isEmpty(), where + " has an empty tooltip");
                    }
                    boxes.add(new Rect(where, label.x, label.y, label.width, label.height));
                }
                for (WindowLayout.ButtonBox button : layout.buttons()) {
                    String where = layout.name() + " [" + language + "] button '" + button.id + "'";
                    assertTrue(button.x >= 0 && button.y >= 0, where + " starts outside the frame");
                    assertTrue(
                        button.right() <= layout.width() && button.bottom() <= layout.height(),
                        where + " ends outside the frame");
                    assertTrue(button.scale >= 0.75F, where + " scaled below 0.75: " + button.scale);
                    if (button.cut) {
                        assertNotNull(button.tooltip, where + " label is cut without a tooltip");
                        assertFalse(button.tooltip.isEmpty(), where + " has an empty tooltip");
                    }
                    boxes.add(new Rect(where, button.x, button.y, button.width, button.height));
                }
                for (int i = 0; i < boxes.size(); i++) {
                    for (int j = i + 1; j < boxes.size(); j++) {
                        assertFalse(
                            boxes.get(i)
                                .overlaps(boxes.get(j)),
                            boxes.get(i).name + " overlaps "
                                + boxes.get(j).name
                                + ": "
                                + boxes.get(i)
                                    .where()
                                + " / "
                                + boxes.get(j)
                                    .where());
                    }
                }
            }
        }
    }

    @Test
    void visibleDefectsStayRepairedInBothLanguages() throws Exception {
        FontTable font = new FontTable();
        for (String language : LANGUAGES) {
            LangText text = new LangText(loadLanguage(language));
            for (WindowLayout layout : layouts(font, text, language)) {
                String name = layout.name();
                if ("ProcessingCalculator".equals(name)) {
                    assertNoCut(layout, text.text("scc_processing.gui.title"), language);
                    assertNoCut(
                        layout,
                        text.text("scc_processing.gui.machine", text.text("tile.calculator_controller.name")),
                        language);
                    assertNoCut(layout, text.text("scc_processing.gui.modules"), language);
                    assertNoCut(layout, text.text("scc_processing.gui.page", "4", "4"), language);
                    assertNoCut(layout, text.text("scc_processing.gui.cancel"), language);
                    assertNoCut(layout, text.text("scc_processing.gui.auto_pull"), language);
                    assertNoCut(layout, text.text("scc_processing.gui.auto_drain"), language);
                    assertNoCut(layout, text.text("scc_processing.gui.reverse"), language);
                    assertNoCut(layout, text.text("scc_processing.gui.priority", "0"), language);
                }
                if ("Interface".equals(name)) {
                    assertNoCut(layout, text.text("scc.gui.interface.templates"), language);
                    assertNoCut(layout, text.text("scc.gui.interface.slots"), language);
                }
                if ("RedstoneEmitter".equals(name)) {
                    assertNoCut(layout, text.text("scc.gui.emitter.have", "1M"), language);
                    assertNoCut(layout, text.text("scc.gui.emitter.on"), language);
                }
                if ("Destructor".equals(name)) {
                    assertNoCut(layout, text.text("scc.gui.turn.state", text.text("scc.side.down")), language);
                    assertNoCut(layout, "0 " + text.text("scc.gui.destructor.broken"), language);
                }
                if ("StorageConnector".equals(name)) {
                    assertNoCut(
                        layout,
                        text.text("scc.gui.connector.locked", text.text("scc.gui.connector.any")),
                        language);
                    assertNoCut(layout, touches(text), language);
                }
                if ("VaultStorage".equals(name)) {
                    String expected = "pt_BR".equals(language) ? "4.000 itens" : "4,000 items";
                    assertNoCut(layout, expected, language);
                    assertNoCut(layout, text.text("scc.gui.connector.core.capacity"), language);
                }
                if ("TransferCalculator".equals(name)) {
                    assertNoCut(layout, text.text("scc.gui.transfer.list.import"), language);
                    assertNoCut(layout, text.text("scc.gui.transfer.list.export"), language);
                }
                if ("CalculatorMonitor".equals(name)) {
                    WindowLayout.Label title = findLabel(layout, text.text("scc.gui.monitor.title"));
                    WindowLayout.ButtonBox report = findButton(layout, "report");
                    assertFalse(
                        title.x < report.right() && title.right() > report.x
                            && title.y < report.bottom()
                            && title.bottom() > report.y,
                        "report button covers the title in " + language);
                    assertNoCut(layout, text.text("scc.gui.monitor.report"), language);
                }
                if ("OrderDialog".equals(name)) {
                    WindowLayout.Label label = findLabel(layout, text.text("scc.gui.order.amount"));
                    WindowLayout.Label field = findLabel(layout, "1");
                    assertFalse(label.cut, "order amount label is cut in " + language);
                    assertTrue(label.bottom() <= field.y, "order amount label overlaps its field in " + language);
                    for (WindowLayout.ButtonBox button : layout.buttons()) {
                        assertFalse(button.cut, "order button '" + button.id + "' is cut in " + language);
                    }
                }
                if ("StarAnvil".equals(name)) {
                    assertNoCut(
                        layout,
                        text.text("scc.gear.anvil.needs", text.text("scc.tier.neutron_star")),
                        language);
                }
                if ("GreatCrafter".equals(name)) {
                    assertNoCut(layout, text.text("scc.gui.greatcrafter.formed", "9"), language);
                }
            }
        }
    }

    @Test
    void longTierBadgeNeverRunsIntoTheProcessingTitle() throws Exception {
        FontTable font = new FontTable();
        for (String language : LANGUAGES) {
            LangText text = new LangText(loadLanguage(language));
            ProcessingCalculatorLayout.State state = processingState(text);
            state.badge = text.text("scc.tier.neutron_star");
            WindowLayout layout = ProcessingCalculatorLayout.main(font, text, state);
            WindowLayout.Label title = findLabel(layout, state.title);
            WindowLayout.Label badge = findLabel(layout, state.badge);
            assertFalse(
                title.x < badge.right() && title.right() > badge.x
                    && title.y < badge.bottom()
                    && title.bottom() > badge.y,
                "title runs into tier badge in " + language);
        }
    }

    @Test
    void orderListAndBlueprintCoreTextsAreNotCut() throws Exception {
        FontTable font = new FontTable();
        for (String language : LANGUAGES) {
            LangText text = new LangText(loadLanguage(language));
            WindowLayout order = OrderListLayout.build(font, text);
            assertNoCut(order, text.text("scc.gui.orderlist.title"), language);
            assertNoCut(order, text.text("scc.gui.orderlist.shared"), language);
            for (String id : new String[] { "mode", "clipboard", "blueprint", "new", "delete", "add", "inventory",
                "bookmarks", "order", "back" }) {
                WindowLayout.ButtonBox button = findButton(order, id);
                assertFalse(button.cut, "OrderList button '" + id + "' is cut in " + language);
            }
            WindowLayout watch = OrderListLayout.watch(font, text);
            for (String id : new String[] { "watch.add", "watch.pinned", "watch.range", "back" }) {
                WindowLayout.ButtonBox button = findButton(watch, id);
                assertFalse(button.cut, "FarmWatch button '" + id + "' is cut in " + language);
            }
            WindowLayout blueprint = BlueprintLayout.build(font, text);
            assertNoCut(blueprint, text.text("scc.gui.blueprint.title"), language);
            assertNoCut(blueprint, text.text("scc.gui.blueprint.hint"), language);
            for (String id : new String[] { "paste", "gadget", "folder", "rescan", "save", "order", "back" }) {
                WindowLayout.ButtonBox button = findButton(blueprint, id);
                assertFalse(button.cut, "Blueprint button '" + id + "' is cut in " + language);
            }
            WindowLayout empty = BlueprintLayout.empty(font, text);
            for (String id : new String[] { "paste", "gadget", "folder", "rescan", "save", "order", "back" }) {
                WindowLayout.ButtonBox button = findButton(empty, id);
                assertFalse(button.cut, "BlueprintEmpty button '" + id + "' is cut in " + language);
            }
        }
    }

    @Test
    void partButtonGlyphsAndIconsArePresent() {
        assertTrue(io.github.miguelsilvaporto.sccport.terminal.client.SccGui.hasGlyph("minus"));
        assertTrue(io.github.miguelsilvaporto.sccport.terminal.client.SccGui.hasGlyph("plus"));
        assertTrue(io.github.miguelsilvaporto.sccport.terminal.client.SccGui.hasGlyph("sound"));
        assertTrue(io.github.miguelsilvaporto.sccport.terminal.client.SccGui.hasGlyph("sound_off"));
        assertTrue(io.github.miguelsilvaporto.sccport.client.SccIcons.has("play"));
        assertTrue(io.github.miguelsilvaporto.sccport.client.SccIcons.has("pause"));
        assertTrue(io.github.miguelsilvaporto.sccport.client.SccIcons.has("minus"));
        assertTrue(io.github.miguelsilvaporto.sccport.client.SccIcons.has("plus"));
    }

    @Test
    void numbersFollowTheGameLanguage() {
        assertEquals("4,000", WindowNumbers.grouped(4000L, "en_US"));
        assertEquals("4.000", WindowNumbers.grouped(4000L, "pt_BR"));
        assertEquals("1.234.567", WindowNumbers.grouped(1234567L, "pt_BR"));
    }

    @Test
    void craftingTerminalUsesThreeRowsAndIsNotDrawnTinyAt854x480() {
        assertEquals(3, CraftingTerminalLayout.DEFAULT_ROWS);
        int[] layout = TerminalPlayerData.readCraftingLayout(new NBTTagCompound());
        assertEquals(9, layout[0]);
        assertEquals(3, layout[1]);
        int height = CraftingTerminalLayout.windowHeight(layout[1]);
        int width = TerminalLayout.windowWidth(layout[0]);
        assertEquals(232, height);
        assertTrue(height <= 480 / 2, "crafting terminal must fit at GUI scale 2 on 854x480");
        assertTrue(width <= 854 / 2, "crafting terminal width must fit at GUI scale 2 on 854x480");
    }

    private static String touches(LangText text) {
        return text.text("scc.gui.connector.touches", text.text("tile.calculator_controller.name"), "12", "64", "3");
    }

    private static WindowLayout.Label findLabel(WindowLayout layout, String full) {
        for (WindowLayout.Label label : layout.labels()) {
            if (label.full.equals(full)) {
                return label;
            }
        }
        throw new AssertionError("No label '" + full + "' in " + layout.name() + ": " + labels(layout));
    }

    private static WindowLayout.ButtonBox findButton(WindowLayout layout, String id) {
        for (WindowLayout.ButtonBox button : layout.buttons()) {
            if (button.id.equals(id)) {
                return button;
            }
        }
        throw new AssertionError("No button '" + id + "' in " + layout.name());
    }

    private static String labels(WindowLayout layout) {
        StringBuilder out = new StringBuilder();
        for (WindowLayout.Label label : layout.labels()) {
            out.append('[')
                .append(label.full)
                .append(']');
        }
        return out.toString();
    }

    private static void assertNoCut(WindowLayout layout, String full, String language) {
        for (WindowLayout.Label label : layout.labels()) {
            if (label.full.equals(full)) {
                assertFalse(
                    label.cut,
                    layout.name() + " cuts '" + full + "' in " + language + " -> '" + label.shown + "'");
                return;
            }
        }
        for (WindowLayout.ButtonBox button : layout.buttons()) {
            if (button.label.equals(full)) {
                assertFalse(
                    button.cut,
                    layout.name() + " cuts button '" + full + "' in " + language + " -> '" + button.shown + "'");
                return;
            }
        }
        throw new AssertionError("No label or button '" + full + "' in " + layout.name() + ": " + labels(layout));
    }

    private static int fitScale(int displayWidth, int displayHeight, int width, int height) {
        int max = 1;
        while (displayWidth / (max + 1) >= 320 && displayHeight / (max + 1) >= 240) {
            max++;
        }
        for (int scale = max; scale > 1; scale--) {
            if (displayWidth / scale >= width && displayHeight / scale >= height) {
                return scale;
            }
        }
        return 1;
    }

    private static List<WindowLayout> layouts(FontTable font, LangText text, String language) {
        List<WindowLayout> layouts = new ArrayList<WindowLayout>();
        ProcessingCalculatorLayout.State main = processingState(text);
        layouts.add(ProcessingCalculatorLayout.main(font, text, main));
        ProcessingCalculatorLayout.State station = processingState(text);
        station.station = true;
        station.stationItem = text.text("scc_processing.gui.station.item");
        station.stationExtra = text.text("scc_processing.gui.station.extra");
        station.stationValue = "9999";
        station.stationSlot = text.text("scc_processing.gui.station.slot.0");
        station.message = text.text("scc_processing.station.enchant.idle");
        layouts.add(ProcessingCalculatorLayout.main(font, text, station, "ProcessingCalculatorStation"));
        ProcessingCalculatorLayout.State anvil = processingState(text);
        anvil.station = true;
        anvil.stationItem = station.stationItem;
        anvil.stationExtra = station.stationExtra;
        anvil.stationValue = "39";
        anvil.message = text.text("scc_processing.station.anvil.idle");
        layouts.add(ProcessingCalculatorLayout.main(font, text, anvil, "ProcessingCalculatorAnvil"));
        ProcessingCalculatorLayout.State routing = processingState(text);
        routing.routingTitle = text.text("scc_processing.gui.routing.title");
        routing.routingItems = text.text("scc_processing.gui.routing.items");
        routing.routingFluids = text.text("scc_processing.gui.routing.fluids");
        routing.routeShort = new String[] { text.text("scc_processing.gui.routing.short.auto"),
            text.text("scc_processing.gui.routing.short.in"), text.text("scc_processing.gui.routing.short.out"),
            text.text("scc_processing.gui.routing.short.both"), text.text("scc_processing.gui.routing.short.fuel"),
            text.text("scc_processing.gui.routing.short.off") };
        routing.routeToggle = new String[] { text.text("scc_processing.gui.routing.all_cycle"),
            text.text("scc_processing.gui.routing.all_off"), text.text("scc_processing.gui.routing.all_auto") };
        routing.routingHint = text.text("scc_processing.gui.routing.hint");
        layouts.add(ProcessingCalculatorLayout.routing(font, text, routing));
        ProcessingCalculatorLayout.State supply = processingState(text);
        supply.supplyTitle = text.text("scc_processing.gui.supply.title");
        supply.supplyFuel = text.text("scc_processing.gui.supply.fuel");
        supply.supplyName = text.text("scc_processing.gui.supply.nofuel");
        supply.supplyFe = text.text("scc_processing.gui.supply.fe");
        supply.supplyNoFe = text.text("scc_processing.gui.supply.fe.none");
        supply.supplyHint = text.text("scc_processing.gui.supply.hint");
        layouts.add(ProcessingCalculatorLayout.supply(font, text, supply));
        ProcessingCalculatorLayout.State pattern = processingState(text);
        pattern.patternTitle = text.text("scc_processing.gui.proc.recipes.title", "2", "6");
        pattern.patternRows = new String[] { text.text("tile.processing_calculator.name"),
            text.text("tile.calculation_crafter.name"), text.text("scc_processing.gui.custom.new") };
        pattern.newRecipe = text.text("scc_processing.gui.custom.new");
        layouts.add(ProcessingCalculatorLayout.pattern(font, text, pattern));

        layouts.add(PartsLayouts.interfaceWindow(font, text));
        layouts.add(PartsLayouts.requester(font, text, language));
        layouts.add(PartsLayouts.emitter(font, text, language));
        layouts.add(PartsLayouts.destructor(font, text));
        layouts.add(PartsLayouts.constructorWindow(font, text));
        layouts.add(PartsLayouts.collector(font, text, language));
        layouts.add(PartsLayouts.networkTool(font, text, language));
        layouts.add(ForgeWindowLayout.build(font, text, text.text("scc.tier.basic"), "scc.gui.forge.state.nonetwork"));
        String status = touches(text);
        layouts.add(StorageWindowLayout.connector(font, text, language, status));
        layouts.add(
            StorageWindowLayout
                .vault(font, text, language, text.text("tile.item_storage.name"), text.text("scc.tier.basic"), status));
        layouts.add(
            TransferCalculatorLayout
                .filters(font, text, language, text.text("scc.tier.basic"), "scc.gui.transfer.state.working"));
        layouts.add(TransferCalculatorLayout.sides(font, text, text.text("scc.tier.basic"), true));
        layouts.add(MonitorWindowLayout.build(font, text, text.text("tile.calculator_controller.name")));
        layouts.add(OrderDialogLayout.build(font, text, text.text("tile.item_storage.name")));
        layouts.add(OrderListLayout.build(font, text));
        layouts.add(OrderListLayout.watch(font, text));
        layouts.add(BlueprintLayout.build(font, text));
        layouts.add(BlueprintLayout.empty(font, text));
        layouts.add(
            AnvilWindowLayout.build(
                font,
                text,
                text.text("scc.tier.red_dwarf"),
                text.text("scc.tier.red_dwarf"),
                true,
                2,
                text.text("scc.gear.anvil.needs", text.text("scc.tier.neutron_star"))));
        layouts.add(GreatCrafterLayout.build(font, text, text.text("scc.tier.basic"), 9));
        layouts.add(
            ControllerConfirmLayout.build(font, text, text.text("scc.gui.upgrade.confirm.limited", "12", "20"), 4));
        return layouts;
    }

    private static ProcessingCalculatorLayout.State processingState(LangText text) {
        ProcessingCalculatorLayout.State state = new ProcessingCalculatorLayout.State();
        state.title = text.text("scc_processing.gui.title");
        state.badge = text.text("scc.tier.basic");
        state.visibleTabs = 4;
        state.tabLabels = new String[] { text.text("scc_processing.tab.main"), text.text("scc_processing.tab.routing"),
            text.text("scc_processing.tab.supply"), text.text("scc_processing.tab.pattern") };
        state.machine = text.text("scc_processing.gui.machine", text.text("tile.calculator_controller.name"));
        state.status = text.text("scc_processing.state.waiting_machine");
        state.page = text.text("scc_processing.gui.page", "4", "4");
        state.modules = text.text("scc_processing.gui.modules");
        state.moduleSlots = new String[3];
        state.batch = text.text("scc_processing.gui.batch", "1");
        state.priority = text.text("scc_processing.gui.priority", "0");
        state.dilation = text.text("scc_processing.gui.dilation.short", "8");
        state.message = text.text("scc_processing.gui.progress", "0", "64");
        state.actions = new String[] { text.text("scc_processing.gui.start"), text.text("scc_processing.gui.cancel"),
            text.text("scc_processing.gui.forget") };
        state.toggles = new String[] { text.text("scc_processing.gui.auto_pull"),
            text.text("scc_processing.gui.auto_drain"), text.text("scc_processing.gui.lock"),
            text.text("scc_processing.gui.reverse") };
        return state;
    }

    private static Map<String, String> loadLanguage(String language) throws Exception {
        Map<String, String> values = new HashMap<String, String>();
        for (String domain : LANG_DOMAINS) {
            String resource = "assets/" + domain + "/lang/" + language + ".lang";
            InputStream stream = WindowLayoutTest.class.getClassLoader()
                .getResourceAsStream(resource);
            assertNotNull(stream, "missing resource " + resource);
            String content;
            try {
                content = read(stream);
            } finally {
                stream.close();
            }
            for (String line : content.replace("\r\n", "\n")
                .split("\n")) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                int equals = trimmed.indexOf('=');
                if (equals > 0) {
                    values.put(trimmed.substring(0, equals), trimmed.substring(equals + 1));
                }
            }
        }
        return values;
    }

    private static String read(InputStream stream) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int read;
        while ((read = stream.read(buffer)) >= 0) {
            out.write(buffer, 0, read);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static final class Rect {

        final String name;
        final int x;
        final int y;
        final int width;
        final int height;

        Rect(String name, int x, int y, int width, int height) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        boolean overlaps(Rect other) {
            if (width <= 0 || height <= 0 || other.width <= 0 || other.height <= 0) {
                return false;
            }
            return x < other.x + other.width && x + width > other.x
                && y < other.y + other.height
                && y + height > other.y;
        }

        String where() {
            return x + "," + y + " " + width + "x" + height;
        }
    }
}
