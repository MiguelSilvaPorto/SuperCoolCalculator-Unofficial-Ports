/*
 * Part of Super Cool Calculator (Unofficial Port).
 * SCC settings window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/SccSettingsScreen.java, keeping the settings that exist in this port.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.List;

import net.minecraft.client.gui.GuiScreen;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.SettingsModel;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;

/** Every setting of the port that makes sense in one scrolling window; changes save at once. */
@SideOnly(Side.CLIENT)
public final class SettingsScreen extends TerminalPanelScreen {

    private static final int ROW = 20;
    private static final int HEAD = 22;
    private static final int FOOT = 40;

    private final TerminalPreferences preferences = TerminalClientConfig.get();
    private List<SettingsModel.Row> rows;
    private int scroll;
    private int listX;
    private int listY;
    private int listW;
    private int listH;

    public SettingsScreen(GuiScreen parent) {
        super(parent);
        this.rows = SettingsModel.build(preferences, new SettingsModel.Op() {

            @Override
            public void run() {
                HiddenItemsScreen.open(SettingsScreen.this);
            }
        });
    }

    public static void open(GuiScreen parent) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        if (mc != null) {
            mc.displayGuiScreen(new SettingsScreen(parent));
        }
    }

    @Override
    protected String windowTitle() {
        return TerminalPanelScreen.tr("scc.settings.title");
    }

    @Override
    protected int preferredWidth() {
        return 300;
    }

    @Override
    protected int preferredHeight() {
        return Math.min(320, HEAD + Math.max(1, rows == null ? 1 : rows.size()) * ROW + FOOT + 8);
    }

    @Override
    protected void layout() {
        rows = SettingsModel.build(preferences, new SettingsModel.Op() {

            @Override
            public void run() {
                HiddenItemsScreen.open(SettingsScreen.this);
            }
        });
        listX = left + 6;
        listY = top + HEAD + 4;
        listW = panelW - 12;
        listH = Math.max(20, panelH - HEAD - FOOT - 4);
        buttons.add(new SccButton(TerminalPanelScreen.tr("gui.done"), new Runnable() {

            @Override
            public void run() {
                TerminalClientConfig.save();
                closeScreen();
            }
        }).bounds(left + panelW - 68, top + panelH - 20, 60, 16));
        clampScroll();
    }

    private int visibleRows() {
        return Math.max(1, listH / ROW);
    }

    private int maxScrollRows() {
        return Math.max(0, rows.size() - visibleRows());
    }

    private void clampScroll() {
        scroll = Math.max(0, Math.min(maxScrollRows(), scroll));
    }

    private int rowAt(int mouseX, int mouseY) {
        if (!inside(mouseX, mouseY, listX, listY, listW, listH)) {
            return -1;
        }
        int index = scroll + (mouseY - listY) / ROW;
        return index >= 0 && index < rows.size() ? index : -1;
    }

    private void activate(SettingsModel.Row row) {
        if (row == null || !SettingsModel.isActive(row, preferences)) {
            return;
        }
        if (row.kind == SettingsModel.TOGGLE) {
            SettingsModel.toggle(row, preferences);
            TerminalClientConfig.save();
        } else if (row.kind == SettingsModel.CHOICE) {
            SettingsModel.cycle(row, preferences);
            TerminalClientConfig.save();
            if ("sccLanguage".equals(row.id)) {
                SccLanguage.changed();
            }
        } else if (row.kind == SettingsModel.ACTION) {
            if (row.action != null) {
                row.action.run();
            }
            return;
        }
    }

    @Override
    protected void renderBody(int mouseX, int mouseY, float partialTicks) {
        clampScroll();
        SccGui.inset(listX, listY - 2, listW, listH + 4);
        int hovered = rowAt(mouseX, mouseY);
        boolean scissored = beginScissor(listX, listY, listW, listH);
        int toggleX = listX + listW - 30;
        for (int i = 0; i < visibleRows() + 1; i++) {
            int index = scroll + i;
            if (index >= rows.size()) {
                break;
            }
            SettingsModel.Row row = rows.get(index);
            int rowY = listY + i * ROW;
            if (rowY + ROW < listY || rowY > listY + listH) {
                continue;
            }
            boolean clickable = row.kind != SettingsModel.SECTION && SettingsModel.isActive(row, preferences);
            boolean hover = index == hovered && clickable;
            if (hover) {
                SccGui.rectAmongItems(listX + 1, rowY, listX + listW - 1, rowY + ROW, SccGui.ROW_HOVER);
            }
            String label = TerminalPanelScreen.tr(row.labelKey, row.labelArgs);
            if (row.kind == SettingsModel.SECTION) {
                SccGui.rectAmongItems(listX + 4, rowY + 14, listX + listW - 4, rowY + 15, SccGui.BORDER);
                fontRendererObj.drawStringWithShadow(label, listX + 5, rowY + 3, SccGui.ACCENT);
                continue;
            }
            int color = clickable ? SccGui.TEXT : SccGui.MUTED;
            if (row.kind == SettingsModel.TOGGLE) {
                fitted.text(label, listX + 5, rowY + 6, listW - 42, color);
                boolean on = SettingsModel.isOn(row, preferences);
                int track = !clickable ? 0xFF1B2029 : (on ? (hover ? 0xFF3A8FB5 : 0xFF2B6F8E) : 0xFF242C38);
                SccGui.rectAmongItems(toggleX, rowY + 5, toggleX + 22, rowY + 15, track);
                SccGui.rectAmongItems(toggleX + 1, rowY + 4, toggleX + 21, rowY + 16, track);
                int knob = on ? toggleX + 13 : toggleX + 2;
                int knobColor = !clickable ? 0xFF59606C : (on ? 0xFFE8EDF5 : 0xFF8D97AB);
                SccGui.rectAmongItems(knob, rowY + 6, knob + 7, rowY + 14, knobColor);
                SccGui.rectAmongItems(knob + 1, rowY + 5, knob + 6, rowY + 15, knobColor);
            } else {
                String state = "";
                if (row.kind == SettingsModel.CHOICE) {
                    state = TerminalPanelScreen.tr(SettingsModel.choiceKey(row, preferences));
                } else if (row.kind == SettingsModel.ACTION) {
                    state = ">";
                }
                int maxState = Math.max(24, Math.min(140, listW * 2 / 5));
                int stateW = state.isEmpty() ? 0 : Math.min(fontRendererObj.getStringWidth(state), maxState);
                int labelWidth = listW - 10 - (state.isEmpty() ? 0 : stateW + 6);
                fitted.text(label, listX + 5, rowY + 6, labelWidth, color);
                if (!state.isEmpty()) {
                    fitted.right(state, listX + listW - 6, rowY + 6, stateW, clickable ? SccGui.ACCENT : SccGui.MUTED);
                }
            }
        }
        if (scissored) {
            endScissor();
        }
        drawScroll(listX + listW - 4, listY, listH, rows.size(), visibleRows(), scroll);
        fitted
            .text(TerminalPanelScreen.tr("scc.settings.hint"), left + 8, top + panelH - 16, panelW - 84, SccGui.MUTED);
    }

    @Override
    protected boolean clickBody(int mouseX, int mouseY, int mouseButton) {
        int index = rowAt(mouseX, mouseY);
        if (index < 0) {
            return false;
        }
        SettingsModel.Row row = rows.get(index);
        if (row.kind == SettingsModel.SECTION || !SettingsModel.isActive(row, preferences)) {
            return true;
        }
        SccButton.clickSound();
        activate(row);
        return true;
    }

    @Override
    protected boolean scrollBody(int direction) {
        int max = maxScrollRows();
        if (max > 0) {
            scroll = Math.max(0, Math.min(max, scroll + direction));
            return true;
        }
        return false;
    }

    @Override
    protected List<String> tooltipAt(int mouseX, int mouseY) {
        return null;
    }
}
