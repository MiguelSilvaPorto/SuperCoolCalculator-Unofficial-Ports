/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network Tool report window, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/NetworkToolScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Mouse;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.parts.NetworkReport;
import io.github.miguelsilvaporto.sccport.parts.NetworkToolMenu;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;

@SideOnly(Side.CLIENT)
public class GuiNetworkTool extends SccContainerScreen<NetworkToolMenu> {

    private static final int LINE = 10;
    private static final int TOP_PAD = 20;
    private static final int BOTTOM_PAD = 24;

    private final String raw;
    private final List<NetworkReport.Row> rows;
    private final List<SccButton> controls = new ArrayList<SccButton>();
    private int scroll;
    private boolean copied;

    public GuiNetworkTool(String report) {
        super(new NetworkToolMenu());
        this.raw = report == null ? "" : report;
        this.rows = NetworkReport.parseRows(this.raw);
        this.xSize = 300;
        this.ySize = 240;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    @Override
    public void initGui() {
        this.xSize = Math.max(140, Math.min(this.width - 20, 300));
        this.ySize = Math.max(100, Math.min(this.height - 20, 240));
        super.initGui();
        controls.clear();
        final int left = guiLeft;
        final int top = guiTop;
        controls.add(
            new SccButton(StatCollector.translateToLocal("scc.gui.report.copy"), new Runnable() {

                @Override
                public void run() {
                    StringBuilder text = new StringBuilder(raw.length());
                    for (NetworkReport.Row row : rows) {
                        text.append(row.text)
                            .append('\n');
                    }
                    GuiScreen.setClipboardString(text.toString());
                    copied = true;
                    SccButton.clickSound();
                }
            }).icon("copy")
                .describe(
                    StatCollector.translateToLocal("scc.gui.report.copy"),
                    "",
                    StatCollector.translateToLocal("scc.gui.report.copy.tip"))
                .bounds(left + 6, top + ySize - 20, 90, 15));
        controls.add(
            new SccButton(StatCollector.translateToLocal("scc.gui.report.close"), new Runnable() {

                @Override
                public void run() {
                    if (mc != null) {
                        mc.displayGuiScreen(null);
                    }
                }
            }).icon("close")
                .bounds(left + xSize - 66, top + ySize - 20, 60, 15));
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    protected String windowTitle() {
        return StatCollector.translateToLocal("scc.gui.tool.title");
    }

    private int visibleRows() {
        return Math.max(1, (ySize - TOP_PAD - BOTTOM_PAD) / LINE);
    }

    private int maxScroll() {
        return Math.max(0, rows.size() - visibleRows());
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        int left = guiLeft;
        int top = guiTop;
        SccGui.panel(left, top, xSize, ySize, SccGui.BG);
        SccGui.header(left + 1, top + 1, xSize - 2, 14);
        SccGui.inset(left + 4, top + TOP_PAD - 2, xSize - 8, ySize - TOP_PAD - BOTTOM_PAD + 2);
    }

    private static int colorOf(char tone) {
        switch (tone) {
            case 'a':
                return SccGui.ACCENT;
            case 'b':
                return SccGui.BAD;
            case 'g':
                return SccGui.GOOD;
            case 'm':
                return SccGui.MUTED;
            case 't':
                return SccGui.TEXT;
            case 'w':
                return SccGui.WARN;
            default:
                return SccGui.TEXT;
        }
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        int left = guiLeft;
        int top = guiTop;
        scroll = Math.max(0, Math.min(maxScroll(), scroll));
        int visible = visibleRows();
        int y = top + TOP_PAD;
        for (int i = scroll; i < rows.size() && i < scroll + visible; i++) {
            NetworkReport.Row row = rows.get(i);
            SccGui.clippedText(fontRendererObj, row.text, left + 8, y + (i - scroll) * LINE, xSize - 22, colorOf(row.tone));
        }
        if (maxScroll() > 0) {
            SccGui.verticalScrollbar(
                left + xSize - 8,
                top + TOP_PAD,
                ySize - TOP_PAD - BOTTOM_PAD,
                rows.size(),
                1,
                visible,
                scroll);
        }
        SccButton.renderAll(controls, fontRendererObj, mouseX, mouseY);
        if (copied) {
            SccGui.clippedText(
                fontRendererObj,
                StatCollector.translateToLocal("scc.gui.report.copied"),
                left + 100,
                top + ySize - 17,
                xSize - 172,
                SccGui.GOOD);
        }
        List<String> tip = SccButton.tooltipAt(controls, mouseX, mouseY);
        if (tip != null && !tip.isEmpty()) {
            SccGui.tooltip(fontRendererObj, tip, mouseX, mouseY, width, height);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 0 && SccButton.clicked(controls, mouseX, mouseY)) {
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && mc != null) {
            int mouseX = Mouse.getEventX() * width / mc.displayWidth;
            int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            if (mouseX >= guiLeft && mouseX < guiLeft + xSize && mouseY >= guiTop && mouseY < guiTop + ySize) {
                scroll = Math.max(0, Math.min(maxScroll(), scroll - (wheel > 0 ? 3 : -3)));
                return;
            }
        }
        super.handleMouseInput();
    }
}
