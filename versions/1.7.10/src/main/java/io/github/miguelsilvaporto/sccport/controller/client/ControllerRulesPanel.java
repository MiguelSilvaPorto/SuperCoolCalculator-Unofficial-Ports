/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Rules tab panel adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/ControllerRulesPanel.java: standing order list, status/tooltips, toggle/delete
 * and the New/Edit rule editor with input, mode, threshold, output, furnace result and jobs.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.controller.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.SccGui;
import io.github.miguelsilvaporto.sccport.controller.ControllerSyncData;
import io.github.miguelsilvaporto.sccport.controller.ControllerTabsLayout;
import io.github.miguelsilvaporto.sccport.controller.StandingOrders;

/** Rules tab: list of standing orders and the editor. */
@SideOnly(Side.CLIENT)
public final class ControllerRulesPanel {

    public interface Sink {

        void sendAction(String action);

        void openItemPicker(ItemPick callback);
    }

    public interface ItemPick {

        void picked(ItemStack stack);
    }

    private static final int ROW = 24;

    private boolean editing;
    private String editId;
    private boolean newRule;
    private String input = "";
    private String output = "";
    private int mode;
    private long threshold = 1000L;
    private int maxJobs = 2;
    private String errorKey;
    private boolean inputFocused;
    private int scroll;

    private String lastOrdersText;
    private List<StandingOrders.Rule> rules = Collections.emptyList();
    private List<String> tooltip = Collections.emptyList();

    public boolean isEditing() {
        return editing;
    }

    public void closeEditor() {
        editing = false;
        inputFocused = false;
        errorKey = null;
    }

    public void startNew() {
        editing = true;
        editId = null;
        newRule = true;
        input = "";
        output = "";
        mode = StandingOrders.MODE_INFLOW;
        threshold = 1000L;
        maxJobs = 2;
        errorKey = null;
        inputFocused = true;
    }

    public void startEdit(StandingOrders.Rule rule, int index) {
        if (rule == null) {
            return;
        }
        editing = true;
        editId = rule.id();
        newRule = false;
        input = rule.input();
        output = rule.output();
        mode = rule.mode();
        threshold = Math.max(0L, rule.threshold());
        maxJobs = Math.max(1, Math.min(StandingOrders.MAX_JOBS, rule.maxJobs()));
        errorKey = null;
        inputFocused = false;
    }

    public List<String> tooltip() {
        return tooltip;
    }

    private List<StandingOrders.Rule> rules(ControllerSyncData data) {
        String text = data == null ? "" : data.getOrdersText();
        if (lastOrdersText == null || !lastOrdersText.equals(text)) {
            lastOrdersText = text;
            rules = StandingOrders.decode(text);
        }
        return rules;
    }

    private static int step(GuiScreen screen) {
        if (GuiScreen.isCtrlKeyDown()) {
            return 64;
        }
        if (GuiScreen.isShiftKeyDown()) {
            return 8;
        }
        return 1;
    }

    private int thresholdStep() {
        return 100 * step(null);
    }

    // ---------------------------------------------------------------------------------------
    // Drawing
    // ---------------------------------------------------------------------------------------

    public void draw(FontRenderer font, int x, int y, int w, int h, int mouseX, int mouseY, ControllerSyncData data,
        long gameTime) {
        tooltip = Collections.emptyList();
        List<StandingOrders.Rule> list = rules(data);
        if (editing) {
            drawEditor(font, x, y, w, h, mouseX, mouseY);
        } else {
            drawList(font, x, y, w, h, mouseX, mouseY, list, gameTime);
        }
    }

    private void drawList(FontRenderer font, int x, int y, int w, int h, int mouseX, int mouseY,
        List<StandingOrders.Rule> list, long gameTime) {
        if (list.isEmpty()) {
            SccGui.fitted(
                font,
                ControllerUi.tr("scc.gui.rules.empty", "No standing orders yet."),
                x + 2,
                y + 6,
                w - 4,
                SccGui.TEXT);
            String tip = ControllerUi.tr(
                "scc.gui.rules.empty.tip",
                "A rule turns what flows into the network into something else, using your autocrafting. Add one with + in the bar on the left.");
            int ty = y + 20;
            for (Object line : font.listFormattedStringToWidth(tip, w - 6)) {
                if (ty > y + h - 10) {
                    break;
                }
                font.drawString((String) line, x + 2, ty, SccGui.MUTED);
                ty += 10;
            }
            return;
        }
        int visible = Math.max(1, h / ROW);
        int max = Math.max(0, list.size() - visible);
        scroll = Math.max(0, Math.min(max, scroll));
        int listW = w - 7;
        for (int i = 0; i < visible && i + scroll < list.size(); i++) {
            StandingOrders.Rule rule = list.get(i + scroll);
            int ry = y + i * ROW;
            boolean hover = mouseX >= x && mouseX < x + listW && mouseY >= ry && mouseY < ry + ROW - 1;
            SccGui.rect(x, ry, x + listW, ry + ROW - 2, hover ? SccGui.ROW_HOVER : SccGui.ROW_ALT);
            drawRuleIcon(font, rule, x + 2, ry + 2);
            SccGui.glyph("arrow_right", x + 21, ry + 7, 8, 8, rule.enabled() ? SccGui.ACCENT : SccGui.MUTED);
            ItemStack out = StandingOrders.iconForOutput(rule);
            SccGui.slot(x + 29, ry + 2);
            ControllerUi.drawItem(font, out, x + 30, ry + 3);
            if (StandingOrders.SMELT.equals(rule.output())) {
                SccGui.glyph("fuel", x + 29, ry + 2, 6, 6, SccGui.WARN);
            }
            String title = StandingOrders.entryDisplayName(rule.input()) + " -> "
                + StandingOrders.entryDisplayName(rule.output());
            title += "  \u00b7  " + (rule.mode() == StandingOrders.MODE_OVERFLOW
                ? ControllerUi.tr("scc.gui.rules.mode.overflow.short", "above %s", Long.valueOf(rule.threshold()))
                : ControllerUi.tr("scc.gui.rules.mode.inflow.short", "on arrival"));
            SccGui.clipped(font, title, x + 50, ry + 2, listW - 86, SccGui.TEXT);
            String state = stateLine(rule, gameTime);
            int stateColour = stateColour(rule);
            SccGui.clipped(font, state, x + 50, ry + 12, listW - 86, stateColour);
            boolean toggleHover = in(mouseX, mouseY, x + listW - 34, ry + 3, 14, 14);
            drawSmallButton(
                x + listW - 34,
                ry + 3,
                toggleHover,
                rule.enabled() ? "stop" : "play",
                rule.enabled() ? SccGui.BAD : SccGui.GOOD);
            boolean delHover = in(mouseX, mouseY, x + listW - 18, ry + 3, 14, 14);
            drawSmallButton(x + listW - 18, ry + 3, delHover, "trash", SccGui.MUTED);
            if (toggleHover) {
                tooltip = java.util.Arrays.asList(
                    "\u00a7f" + ControllerUi.tr("scc.gui.rules.toggle", "Rule on/off"),
                    "\u00a77" + ControllerUi.tr(
                        "scc.gui.rules.toggle.tip",
                        "A rule that is off orders nothing. Jobs it already started keep running."));
            } else if (delHover) {
                tooltip = java.util.Arrays.asList(
                    "\u00a7f" + ControllerUi.tr("scc.gui.rules.delete", "Delete rule"),
                    "\u00a77"
                        + ControllerUi.tr("scc.gui.rules.delete.tip", "Removes the rule. Running jobs still finish."));
            } else if (hover) {
                List<String> lines = new ArrayList<String>();
                lines.add("\u00a7f" + title);
                lines.add("\u00a77" + state);
                if ("busy".equals(rule.status()) && rule.enabled()) {
                    lines.add("\u00a7e" + ControllerUi.tr("scc.gui.rules.status.busy", "Enough jobs running"));
                }
                if (rule.total() > 0L) {
                    lines.add(
                        "\u00a77"
                            + ControllerUi.tr("scc.gui.rules.total", "Ordered so far: %s", Long.valueOf(rule.total())));
                }
                lines.add(
                    "\u00a77" + ControllerUi
                        .tr("scc.gui.rules.jobs", "At most %s job(s) at once", Integer.valueOf(rule.maxJobs())));
                lines.add("\u00a78" + ControllerUi.tr("scc.gui.rules.edit.tip", "Click to edit"));
                tooltip = lines;
            }
        }
        if (list.size() > visible) {
            SccGui.verticalScrollbar(x + w - 5, y, h, list.size(), 1, visible, scroll);
        }
    }

    private static void editorSlot(int x, int y) {
        if (ControllerTabsLayout.EDITOR_SLOT_LIGHT) {
            SccGui.slotLight(x, y);
        } else {
            SccGui.slot(x, y);
        }
    }

    private static void drawSmallButton(int x, int y, boolean hover, String glyph, int colour) {
        SccGui.raised(
            x,
            y,
            14,
            14,
            hover ? SccGui.BTN_HOVER_TOP : SccGui.BTN_TOP,
            hover ? SccGui.BTN_HOVER_BOT : SccGui.BTN_BOT,
            hover ? SccGui.ACCENT : SccGui.BORDER);
        SccGui.glyph(glyph, x, y, 14, 14, hover ? SccGui.ACCENT : colour);
    }

    private static void drawRuleIcon(FontRenderer font, StandingOrders.Rule rule, int x, int y) {
        SccGui.slot(x, y);
        ItemStack icon = StandingOrders.iconForInput(rule.input());
        if (icon != null) {
            ControllerUi.drawItem(font, icon, x + 1, y + 1);
        } else {
            font.drawString("#", x + 6, y + 5, SccGui.WARN);
        }
        if (rule.input()
            .startsWith("t:")) {
            font.drawString("#", x + 11, y + 10, SccGui.WARN);
        }
    }

    private static String stateLine(StandingOrders.Rule rule, long gameTime) {
        if (!rule.enabled()) {
            return ControllerUi.tr("scc.gui.rules.status.off", "Off");
        }
        if (rule.lastTime() >= 0L) {
            long elapsed = Math.max(0L, gameTime - rule.lastTime());
            return ControllerUi.tr(
                "scc.gui.rules.last",
                "last %s %s, %s ago",
                Long.valueOf(rule.lastCount()),
                StandingOrders.lastItemDisplayName(rule.lastItem()),
                ControllerUi.duration(elapsed));
        }
        String status = rule.status() == null || rule.status()
            .isEmpty() ? "idle" : rule.status();
        return ControllerUi.tr("scc.gui.rules.status." + status, status);
    }

    private static int stateColour(StandingOrders.Rule rule) {
        if (!rule.enabled()) {
            return SccGui.MUTED;
        }
        if (rule.lastTime() >= 0L) {
            return SccGui.GOOD;
        }
        String status = rule.status() == null ? "" : rule.status();
        if ("ok".equals(status)) {
            return SccGui.GOOD;
        }
        if ("waiting".equals(status) || "busy".equals(status) || "idle".equals(status) || status.isEmpty()) {
            return SccGui.WARN;
        }
        if ("off".equals(status)) {
            return SccGui.MUTED;
        }
        return SccGui.BAD;
    }

    private void drawEditor(FontRenderer font, int x, int y, int w, int h, int mouseX, int mouseY) {
        SccGui.fitted(
            font,
            ControllerUi
                .tr(newRule ? "scc.gui.rules.new" : "scc.gui.rules.editing", newRule ? "New rule" : "Edit rule"),
            x + 2,
            y + 1,
            w - 4,
            SccGui.ACCENT);
        int rowY = y + ControllerTabsLayout.EDITOR_INPUT_Y;
        SccGui.clipped(
            font,
            ControllerUi.tr("scc.gui.rules.input", "Input"),
            x + ControllerTabsLayout.EDITOR_LABEL_X,
            rowY + 4,
            ControllerTabsLayout.EDITOR_LABEL_W,
            SccGui.MUTED);
        int inputSlotX = x + ControllerTabsLayout.EDITOR_SLOT_X;
        int inputSlotY = rowY;
        editorSlot(inputSlotX, inputSlotY);
        ItemStack inputIcon = StandingOrders.iconForInput(StandingOrders.inputEntry(input));
        if (inputIcon != null) {
            ControllerUi.drawItem(font, inputIcon, inputSlotX + 1, inputSlotY + 1);
        }
        int fieldX = x + ControllerTabsLayout.EDITOR_FIELD_X;
        int fieldW = w - ControllerTabsLayout.EDITOR_FIELD_X - 2;
        SccGui.textField(fieldX, rowY + 1, fieldW, ControllerTabsLayout.EDITOR_FIELD_H, inputFocused);
        if (input.isEmpty()) {
            SccGui.clipped(
                font,
                ControllerUi.tr("scc.gui.connector.filter.pattern", "tag, item or wildcard"),
                fieldX + 4,
                rowY + 5,
                fieldW - 8,
                SccGui.HINT_TEXT);
        } else {
            SccGui.clipped(font, input, fieldX + 4, rowY + 5, fieldW - 8, SccGui.TEXT);
        }
        if (in(
            mouseX,
            mouseY,
            inputSlotX,
            inputSlotY,
            ControllerTabsLayout.EDITOR_SLOT_SIZE,
            ControllerTabsLayout.EDITOR_SLOT_SIZE)
            || in(
                mouseX,
                mouseY,
                x + ControllerTabsLayout.EDITOR_LABEL_X,
                rowY,
                ControllerTabsLayout.EDITOR_LABEL_W,
                16)) {
            tooltip = wrap(
                font,
                "\u00a7f" + ControllerUi.tr("scc.gui.rules.input", "Input"),
                "\u00a77" + ControllerUi.tr(
                    "scc.gui.rules.input.tip",
                    "What the rule processes. Type an item id, an Ore Dictionary name or a pattern with wildcards, or click the slot to pick an item. Right-click clears."));
        }
        rowY += ControllerTabsLayout.EDITOR_INPUT_STEP;
        SccGui.clipped(
            font,
            ControllerUi.tr("scc.gui.rules.when", "When"),
            x + 2,
            rowY + ControllerTabsLayout.EDITOR_WHEN_LABEL_DY,
            w - 4,
            SccGui.MUTED);
        rowY += ControllerTabsLayout.EDITOR_WHEN_STEP;
        int half = (w - 4) / 2;
        boolean hoverInflow = in(mouseX, mouseY, x, rowY, half, ControllerTabsLayout.EDITOR_MODE_H);
        boolean hoverOverflow = in(mouseX, mouseY, x + half + 2, rowY, half, ControllerTabsLayout.EDITOR_MODE_H);
        ControllerUi.drawButton(
            font,
            x,
            rowY,
            half,
            ControllerTabsLayout.EDITOR_MODE_H,
            ControllerUi.tr("scc.gui.rules.mode.inflow", "It arrives"),
            mode == StandingOrders.MODE_INFLOW,
            true,
            hoverInflow);
        ControllerUi.drawButton(
            font,
            x + half + 2,
            rowY,
            half,
            ControllerTabsLayout.EDITOR_MODE_H,
            ControllerUi.tr("scc.gui.rules.mode.overflow", "Stock above"),
            mode == StandingOrders.MODE_OVERFLOW,
            true,
            hoverOverflow);
        if (hoverInflow) {
            tooltip = wrap(
                font,
                "\u00a7f" + ControllerUi.tr("scc.gui.rules.mode.inflow", "It arrives"),
                "\u00a77" + ControllerUi.tr(
                    "scc.gui.rules.mode.inflow.tip",
                    "Processes only what newly comes into the network. What was there before stays."));
        } else if (hoverOverflow) {
            tooltip = wrap(
                font,
                "\u00a7f" + ControllerUi.tr("scc.gui.rules.mode.overflow", "Stock above"),
                "\u00a77" + ControllerUi.tr(
                    "scc.gui.rules.mode.overflow.tip",
                    "Keeps this many of each matching item and processes everything above."));
        }
        rowY += ControllerTabsLayout.EDITOR_MODE_STEP;
        if (mode == StandingOrders.MODE_OVERFLOW) {
            String keep = ControllerUi.tr("scc.gui.rules.threshold", "Keep %s", Long.valueOf(threshold));
            SccGui.clipped(font, keep, x + 2, rowY + 3, w - 70, SccGui.TEXT);
            boolean lessHover = in(mouseX, mouseY, x + w - 68, rowY, 16, ControllerTabsLayout.EDITOR_OVERFLOW_H);
            boolean moreHover = in(mouseX, mouseY, x + w - 16, rowY, 16, ControllerTabsLayout.EDITOR_OVERFLOW_H);
            drawSmallButton(x + w - 68, rowY, lessHover, "minus", SccGui.TEXT);
            drawSmallButton(x + w - 16, rowY, moreHover, "plus", SccGui.TEXT);
            if (in(mouseX, mouseY, x, rowY, w - 70, 16)) {
                tooltip = wrap(
                    font,
                    "\u00a7f" + keep,
                    "\u00a77"
                        + ControllerUi.tr("scc.gui.rules.threshold.tip", "Steps of 100 - Shift 800, Ctrl 6,400."));
            }
            rowY += ControllerTabsLayout.EDITOR_OVERFLOW_STEP;
        }
        SccGui.clipped(
            font,
            ControllerUi.tr("scc.gui.rules.output", "Result"),
            x + ControllerTabsLayout.EDITOR_LABEL_X,
            rowY + 4,
            ControllerTabsLayout.EDITOR_LABEL_W,
            SccGui.MUTED);
        int outSlotX = x + ControllerTabsLayout.EDITOR_SLOT_X;
        editorSlot(outSlotX, rowY);
        ItemStack outIcon = output.startsWith("i:") ? ControllerUi.stackForEntry(output)
            : (StandingOrders.SMELT.equals(output) ? smeltIcon() : null);
        if (outIcon != null) {
            ControllerUi.drawItem(font, outIcon, outSlotX + 1, rowY + 1);
        }
        int smeltX = x + 64;
        int smeltW = w - 66;
        boolean smeltHover = in(mouseX, mouseY, smeltX, rowY, smeltW, 16);
        ControllerUi.drawButton(
            font,
            smeltX,
            rowY,
            smeltW,
            16,
            ControllerUi.tr("scc.gui.rules.smelt", "Furnace result"),
            StandingOrders.SMELT.equals(output),
            true,
            smeltHover);
        if (in(
            mouseX,
            mouseY,
            outSlotX,
            rowY,
            ControllerTabsLayout.EDITOR_SLOT_SIZE,
            ControllerTabsLayout.EDITOR_SLOT_SIZE)
            || in(
                mouseX,
                mouseY,
                x + ControllerTabsLayout.EDITOR_LABEL_X,
                rowY,
                ControllerTabsLayout.EDITOR_LABEL_W,
                16)) {
            tooltip = wrap(
                font,
                "\u00a7f" + ControllerUi.tr("scc.gui.rules.output", "Result"),
                "\u00a77" + ControllerUi.tr(
                    "scc.gui.rules.output.tip",
                    "What to make out of it. Click to pick an item, right-click clears. The network finds the way itself with your machines - the plan has to use the input."));
        } else if (smeltHover) {
            tooltip = wrap(
                font,
                "\u00a7f" + ControllerUi.tr("scc.gui.rules.smelt", "Furnace result"),
                "\u00a77" + ControllerUi.tr(
                    "scc.gui.rules.smelt.tip",
                    "Whatever a furnace makes from each item - handy for names like ingotIron, where every item is processed on its own."));
        }
        rowY += ControllerTabsLayout.EDITOR_OUTPUT_STEP;
        String maxText = ControllerUi.tr("scc.gui.rules.maxjobs", "Jobs at once: %s", Integer.valueOf(maxJobs));
        SccGui.clipped(font, maxText, x + 2, rowY + 3, w - 70, SccGui.TEXT);
        boolean maxLess = in(mouseX, mouseY, x + w - 68, rowY, 16, ControllerTabsLayout.EDITOR_MAXJOBS_H);
        boolean maxMore = in(mouseX, mouseY, x + w - 16, rowY, 16, ControllerTabsLayout.EDITOR_MAXJOBS_H);
        drawSmallButton(x + w - 68, rowY, maxLess, "minus", SccGui.TEXT);
        drawSmallButton(x + w - 16, rowY, maxMore, "plus", SccGui.TEXT);
        if (in(mouseX, mouseY, x, rowY, w - 70, 16)) {
            tooltip = wrap(
                font,
                "\u00a7f" + maxText,
                "\u00a77" + ControllerUi.tr(
                    "scc.gui.rules.maxjobs.tip",
                    "How many jobs of this rule may run or wait at the same time (1-8)."));
        }
        rowY += ControllerTabsLayout.EDITOR_MAXJOBS_STEP;
        int priorityTop = rowY;
        String priority = ControllerUi.tr(
            "scc.gui.rules.priority",
            "Rule jobs come after your own orders: they never take ingredients a player's job needs, and at most 4 run at once.");
        List<?> priorityLines = font.listFormattedStringToWidth(priority, w - 4);
        int maxPriorityLines = ControllerTabsLayout
            .editorPriorityMaxLines(mode == StandingOrders.MODE_OVERFLOW, errorKey != null, h);
        int drawnPriority = Math.min(priorityLines.size(), maxPriorityLines);
        for (int i = 0; i < drawnPriority; i++) {
            SccGui.clipped(font, (String) priorityLines.get(i), x + 2, rowY, w - 4, SccGui.MUTED);
            rowY += ControllerTabsLayout.EDITOR_PRIORITY_LINE_H;
        }
        if (priorityLines.size() > maxPriorityLines
            && in(mouseX, mouseY, x, priorityTop, w - 4, drawnPriority * ControllerTabsLayout.EDITOR_PRIORITY_LINE_H)) {
            tooltip = wrap(font, "\u00a77" + priority);
        }
        if (errorKey != null) {
            String errorText = ControllerUi.tr("scc.msg.rules." + errorKey, errorKey);
            List<?> errorLines = font.listFormattedStringToWidth(errorText, w - 4);
            int shownErrors = Math.min(2, errorLines.size());
            int errorY = y + h - ControllerTabsLayout.EDITOR_ERROR_DY - (shownErrors - 1) * 10;
            for (int i = 0; i < shownErrors; i++) {
                SccGui.clipped(font, (String) errorLines.get(i), x + 2, errorY + i * 10, w - 4, SccGui.BAD);
            }
        }
        int by = y + h - 17;
        int saveW = 56;
        boolean saveHover = in(mouseX, mouseY, x, by, saveW, 15);
        ControllerUi
            .drawButton(font, x, by, saveW, 15, ControllerUi.tr("scc.gui.rules.save", "Save"), false, true, saveHover);
        boolean cancelHover = in(mouseX, mouseY, x + saveW + 4, by, w - saveW - 4, 15);
        ControllerUi.drawButton(
            font,
            x + saveW + 4,
            by,
            w - saveW - 4,
            15,
            ControllerUi.tr("scc.gui.rules.cancel", "Cancel"),
            false,
            true,
            cancelHover);
    }

    private ItemStack smeltIcon() {
        ItemStack inputIcon = StandingOrders.iconForInput(StandingOrders.inputEntry(input));
        if (inputIcon != null) {
            try {
                ItemStack result = net.minecraft.item.crafting.FurnaceRecipes.smelting()
                    .getSmeltingResult(inputIcon);
                if (result != null && result.getItem() != null) {
                    return new ItemStack(result.getItem(), 1, result.getItemDamage());
                }
            } catch (Throwable ignored) {
                // furnace recipes are not available outside the game
            }
        }
        return new ItemStack(net.minecraft.init.Blocks.furnace);
    }

    private static List<String> wrap(FontRenderer font, String... lines) {
        List<String> result = new ArrayList<String>();
        for (String line : lines) {
            for (Object part : font.listFormattedStringToWidth(line, 190)) {
                result.add((String) part);
            }
        }
        return result;
    }

    // ---------------------------------------------------------------------------------------
    // Input
    // ---------------------------------------------------------------------------------------

    public boolean mouseClicked(int mouseX, int mouseY, int button, int x, int y, int w, int h,
        ControllerSyncData data) {
        if (editing) {
            return editorClick(mouseX, mouseY, button, x, y, w, h);
        }
        List<StandingOrders.Rule> list = rules(data);
        if (list.isEmpty()) {
            return false;
        }
        int visible = Math.max(1, h / ROW);
        scroll = Math.max(0, Math.min(Math.max(0, list.size() - visible), scroll));
        int listW = w - 7;
        for (int i = 0; i < visible && i + scroll < list.size(); i++) {
            StandingOrders.Rule rule = list.get(i + scroll);
            int ry = y + i * ROW;
            if (mouseX >= x + listW - 34 && mouseX < x + listW - 20 && mouseY >= ry + 3 && mouseY < ry + 17) {
                if (button == 0) {
                    sink.sendAction("rule:!" + rule.id());
                }
                return true;
            }
            if (mouseX >= x + listW - 18 && mouseX < x + listW - 4 && mouseY >= ry + 3 && mouseY < ry + 17) {
                if (button == 0) {
                    sink.sendAction("rule:-" + rule.id());
                }
                return true;
            }
            if (mouseX >= x && mouseX < x + listW && mouseY >= ry && mouseY < ry + ROW - 2) {
                if (button == 0) {
                    startEdit(rule, i + scroll);
                }
                return true;
            }
        }
        return false;
    }

    private boolean editorClick(int mouseX, int mouseY, int button, int x, int y, int w, int h) {
        int rowY = y + ControllerTabsLayout.EDITOR_INPUT_Y;
        int inputSlotX = x + ControllerTabsLayout.EDITOR_SLOT_X;
        int fieldX = x + ControllerTabsLayout.EDITOR_FIELD_X;
        int fieldW = w - ControllerTabsLayout.EDITOR_FIELD_X - 2;
        if (in(mouseX, mouseY, fieldX, rowY + 1, fieldW, 16)) {
            inputFocused = true;
            return true;
        }
        if (in(mouseX, mouseY, inputSlotX, rowY, 18, 18)) {
            if (button == 0) {
                inputFocused = false;
                sink.openItemPicker(new ItemPick() {

                    @Override
                    public void picked(ItemStack stack) {
                        String entry = StandingOrders.outputEntry(stack);
                        if (entry != null) {
                            input = entry;
                            errorKey = null;
                        }
                    }
                });
            } else if (button == 1) {
                input = "";
            }
            return true;
        }
        rowY += ControllerTabsLayout.EDITOR_INPUT_STEP + ControllerTabsLayout.EDITOR_WHEN_STEP;
        int half = (w - 4) / 2;
        if (in(mouseX, mouseY, x, rowY, half, ControllerTabsLayout.EDITOR_MODE_H)) {
            mode = StandingOrders.MODE_INFLOW;
            return true;
        }
        if (in(mouseX, mouseY, x + half + 2, rowY, half, ControllerTabsLayout.EDITOR_MODE_H)) {
            mode = StandingOrders.MODE_OVERFLOW;
            return true;
        }
        rowY += ControllerTabsLayout.EDITOR_MODE_STEP;
        if (mode == StandingOrders.MODE_OVERFLOW) {
            if (in(mouseX, mouseY, x + w - 68, rowY, 16, ControllerTabsLayout.EDITOR_OVERFLOW_H)) {
                threshold = Math.max(0L, threshold - thresholdStep());
                return true;
            }
            if (in(mouseX, mouseY, x + w - 16, rowY, 16, ControllerTabsLayout.EDITOR_OVERFLOW_H)) {
                threshold = Math.min(1000000000L, threshold + thresholdStep());
                return true;
            }
            rowY += ControllerTabsLayout.EDITOR_OVERFLOW_STEP;
        }
        int outSlotX = x + ControllerTabsLayout.EDITOR_SLOT_X;
        int smeltX = x + ControllerTabsLayout.EDITOR_FIELD_X;
        int smeltW = w - ControllerTabsLayout.EDITOR_FIELD_X - 2;
        if (in(
            mouseX,
            mouseY,
            outSlotX,
            rowY,
            ControllerTabsLayout.EDITOR_SLOT_SIZE,
            ControllerTabsLayout.EDITOR_SLOT_SIZE)) {
            if (button == 0) {
                inputFocused = false;
                sink.openItemPicker(new ItemPick() {

                    @Override
                    public void picked(ItemStack stack) {
                        String entry = StandingOrders.outputEntry(stack);
                        if (entry != null) {
                            output = entry;
                            errorKey = null;
                        }
                    }
                });
            } else if (button == 1) {
                output = "";
            }
            return true;
        }
        if (in(mouseX, mouseY, smeltX, rowY, smeltW, 16)) {
            output = StandingOrders.SMELT.equals(output) ? "" : StandingOrders.SMELT;
            errorKey = null;
            return true;
        }
        rowY += ControllerTabsLayout.EDITOR_OUTPUT_STEP;
        if (in(mouseX, mouseY, x + w - 68, rowY, 16, ControllerTabsLayout.EDITOR_MAXJOBS_H)) {
            maxJobs = Math.max(1, maxJobs - 1);
            return true;
        }
        if (in(mouseX, mouseY, x + w - 16, rowY, 16, ControllerTabsLayout.EDITOR_MAXJOBS_H)) {
            maxJobs = Math.min(StandingOrders.MAX_JOBS, maxJobs + 1);
            return true;
        }
        int by = y + h - 17;
        int saveW = 56;
        if (in(mouseX, mouseY, x, by, saveW, 15)) {
            save();
            return true;
        }
        if (in(mouseX, mouseY, x + saveW + 4, by, w - saveW - 4, 15)) {
            closeEditor();
            return true;
        }
        return false;
    }

    private void save() {
        String normalizedInput = StandingOrders.inputEntry(input);
        if (normalizedInput == null || !StandingOrders.validInput(normalizedInput)) {
            errorKey = "input";
            return;
        }
        String normalizedOutput = output == null ? "" : output.trim();
        if (!StandingOrders.validOutput(normalizedOutput)) {
            errorKey = "output";
            return;
        }
        String body = normalizedInput + "\t" + normalizedOutput + "\t" + mode + "\t" + threshold + "\t" + maxJobs;
        String op = newRule ? "+" + body : "=" + editId + "\t" + body;
        StandingOrders checker = new StandingOrders();
        checker.loadEncoded(lastOrdersText);
        String error = checker.apply(op);
        if (error != null) {
            errorKey = error;
            return;
        }
        sink.sendAction("rule:" + op);
        closeEditor();
    }

    public boolean keyTyped(char typedChar, int keyCode) {
        if (!editing) {
            return false;
        }
        if (keyCode == 1) {
            closeEditor();
            return true;
        }
        if (keyCode == 15 || keyCode == 28) {
            inputFocused = false;
            return true;
        }
        if (!inputFocused) {
            return true;
        }
        if (keyCode == 14) {
            if (!input.isEmpty()) {
                input = input.substring(0, input.length() - 1);
                errorKey = null;
            }
            return true;
        }
        if (typedChar >= 32 && typedChar != 127
            && input.length() < 200
            && keyCode != 29
            && keyCode != 42
            && keyCode != 54
            && keyCode != 56
            && keyCode != 184) {
            input += typedChar;
            errorKey = null;
            return true;
        }
        return true;
    }

    public boolean mouseScrolled(int wheel) {
        if (wheel == 0 || editing) {
            return false;
        }
        scroll -= (wheel > 0 ? 1 : -1);
        scroll = Math.max(0, scroll);
        return true;
    }

    public void setSink(Sink sink) {
        this.sink = sink;
    }

    private Sink sink;

    private static boolean in(double x, double y, int rx, int ry, int rw, int rh) {
        return x >= rx && x < rx + rw && y >= ry && y < ry + rh;
    }
}
