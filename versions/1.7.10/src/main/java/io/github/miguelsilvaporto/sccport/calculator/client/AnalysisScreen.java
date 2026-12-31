/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Recipe analysis window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX)
 * client/screen/AnalysisScreen.java. The port prepares and caches the recipe list on the
 * server; this window shows its scan state, progress bar, counters, Start/Re-analyse, Cancel,
 * Clear cache and Close, and reopens the calculator when a pending item becomes ready.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

import org.lwjgl.input.Keyboard;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorActionMessage;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorLayouts;
import io.github.miguelsilvaporto.sccport.craft.RecipeProgress;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.client.ScaledWindow;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGuiScale;

/** Shows and controls the server recipe analysis. */
@SideOnly(Side.CLIENT)
public final class AnalysisScreen extends GuiScreen implements ScaledWindow {

    private final GuiScreen parent;
    private final ItemKey pendingTarget;
    private final List<SccButton> buttons = new ArrayList<SccButton>();
    private int left;
    private int top;
    private int panelW;
    private int panelH;
    private int lastState = -1;
    private boolean autoOpened;
    private boolean refreshSent;

    public AnalysisScreen(GuiScreen parent, ItemKey pendingTarget) {
        this.parent = parent;
        this.pendingTarget = pendingTarget;
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public int wantedGuiScale() {
        return SccGuiScale.wanted(0, CalculatorLayouts.ANALYSIS_W + 8, CalculatorLayouts.ANALYSIS_H + 8);
    }

    @Override
    public void initGui() {
        int wanted = wantedGuiScale();
        if (wanted > 0 && SccGuiScale.apply(wanted)) {
            return;
        }
        super.initGui();
        panelW = Math.max(200, Math.min(width - 20, CalculatorLayouts.ANALYSIS_W));
        panelH = Math.max(160, Math.min(height - 20, CalculatorLayouts.ANALYSIS_H));
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        lastState = CalculatorClientState.progress().state;
        rebuildButtons();
        if (!refreshSent) {
            refreshSent = true;
            CalculatorClientState.action(CalculatorActionMessage.OP_ANALYSIS_REFRESH);
        }
    }

    private void rebuildButtons() {
        buttons.clear();
        int progressState = CalculatorClientState.progress().state;
        int y = top + panelH - 24;
        int width = (panelW - 24) / 3;
        boolean running = progressState == RecipeProgress.RUNNING;
        if (running) {
            buttons.add(
                new SccButton(tr("scc.analysis.cancel"), () -> {
                    CalculatorClientState.action(CalculatorActionMessage.OP_ANALYSIS_CANCEL);
                    rebuildButtons();
                }).icon("stop")
                    .bounds(left + 8, y, width, 16)
                    .describe(tr("scc.analysis.cancel"), null, null));
        } else {
            boolean ready = progressState == RecipeProgress.DONE;
            String label = tr(ready ? "scc.analysis.again" : "scc.analysis.start");
            buttons.add(
                new SccButton(label, () -> {
                    CalculatorClientState.action(CalculatorActionMessage.OP_ANALYSIS_START);
                    rebuildButtons();
                }).icon(ready ? "cycle" : "play")
                    .bounds(left + 8, y, width, 16)
                    .describe(label, null, tr("scc.analysis.tip.start")));
        }
        SccButton clear = new SccButton(tr("scc.analysis.clear"), () -> {
            CalculatorClientState.action(CalculatorActionMessage.OP_ANALYSIS_CLEAR);
            rebuildButtons();
        }).icon("trash")
            .bounds(left + 12 + width, y, width, 16)
            .active(!running)
            .describe(tr("scc.analysis.clear"), null, tr("scc.analysis.tip.clear"));
        buttons.add(clear);
        buttons.add(
            new SccButton(tr("scc.analysis.close"), () -> {
                close();
            }).icon("close")
                .bounds(left + 16 + width * 2, y, width, 16)
                .describe(tr("scc.analysis.close"), null, null));
    }

    private void close() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null) {
            mc.displayGuiScreen(parent);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        RecipeProgress progress = CalculatorClientState.progress();
        if (progress.state != lastState) {
            lastState = progress.state;
            rebuildButtons();
        }
        drawDefaultBackground();
        SccGui.panel(left, top, panelW, panelH, SccGui.BG);
        SccGui.rect(left + 1, top + 1, left + panelW - 1, top + 24, SccGui.HEADER);
        SccGui.rect(left + 1, top + 24, left + panelW - 1, top + 25, SccGui.BORDER);
        SccGui.clippedText(fontRendererObj, tr("scc.analysis.title"), left + 8, top + 9, panelW - 16, SccGui.ACCENT);

        int y = top + 34;
        if (progress.state == RecipeProgress.DONE) {
            y = line(
                tr("scc.analysis.source", tr("scc.analysis.source.server"), CalculatorText.grouped(progress.total)),
                left + 8,
                y,
                SccGui.MUTED);
        } else {
            y = line(tr("scc.analysis.source.waiting"), left + 8, y, SccGui.MUTED);
        }
        if (progress.state == RecipeProgress.RUNNING) {
            y = line(tr("scc.analysis.state.running"), left + 8, y, SccGui.ACCENT);
            String phase = tr(progress.permille < 450 ? "scc.analysis.phase.read" : "scc.analysis.phase.prepare");
            y = line(phase, left + 8, y, SccGui.TEXT);
            if (progress.total > 0) {
                line(
                    tr(
                        "scc.hud.analysis.count",
                        CalculatorText.grouped(progress.done),
                        CalculatorText.grouped(progress.total)),
                    left + 8,
                    y,
                    SccGui.MUTED);
            }
        } else if (progress.state == RecipeProgress.DONE) {
            y = line(tr("scc.analysis.state.ready"), left + 8, y, SccGui.GOOD);
            y = line(
                tr("scc.analysis.stats.port", CalculatorText.grouped(progress.total)),
                left + 8,
                y,
                SccGui.MUTED);
            line(tr("scc.analysis.saved"), left + 8, y, SccGui.MUTED);
        } else if (progress.state == RecipeProgress.FAILED) {
            line(tr("scc.analysis.state.failed"), left + 8, y, SccGui.BAD);
        } else {
            y = line(tr("scc.analysis.state.idle"), left + 8, y, SccGui.WARN);
            y += 4;
            wrap(tr("scc.analysis.explain"), left + 8, y, SccGui.MUTED);
        }

        int barW = panelW - 16;
        int barY = top + panelH - 46;
        SccGui.rect(left + 8, barY, left + 8 + barW, barY + 10, SccGui.BAR_BG);
        double fraction = Math.max(0.0D, Math.min(1.0D, progress.permille / 1000.0D));
        int fill = (int) (barW * fraction);
        if (fill > 0) {
            int color = progress.state == RecipeProgress.DONE ? SccGui.GOOD
                : progress.state == RecipeProgress.FAILED ? SccGui.BAD : SccGui.ACCENT;
            SccGui.rect(left + 8, barY, left + 8 + fill, barY + 10, color);
        }
        SccGui.panel(left + 8, barY, barW, 10, 0);
        String percent = String.format(Locale.ROOT, "%.0f%%", fraction * 100.0D);
        int percentWidth = fontRendererObj.getStringWidth(percent);
        int percentColor = fill >= barW / 2 ? SccGui.BG : SccGui.TEXT;
        fontRendererObj
            .drawString(percent, left + 8 + (barW - percentWidth) / 2, barY + 1, percentColor);

        SccButton.renderAll(buttons, fontRendererObj, mouseX, mouseY);
        List<String> tip = SccButton.tooltipAt(buttons, mouseX, mouseY);
        if (tip != null && !tip.isEmpty()) {
            SccGui.tooltip(fontRendererObj, tip, mouseX, mouseY, width, height);
        }

        if (progress.state == RecipeProgress.DONE && pendingTarget != null && !autoOpened) {
            autoOpened = true;
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null) {
                mc.displayGuiScreen(new CalculatorScreen(pendingTarget.toStack(1), parent));
            }
        }
    }

    private int line(String text, int x, int y, int color) {
        SccGui.clippedText(fontRendererObj, text, x, y, panelW - 16, color);
        return y + 11;
    }

    private void wrap(String text, int x, int y, int color) {
        int limit = top + panelH - 50;
        List<String> lines = fontRendererObj.listFormattedStringToWidth(text, panelW - 16);
        if (lines == null) {
            return;
        }
        int current = y;
        for (String line : lines) {
            if (current + 8 > limit) {
                break;
            }
            fontRendererObj.drawString(line, x, current, color);
            current += 10;
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            close();
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        for (SccButton each : buttons) {
            if (each != null && each.click(mouseX, mouseY)) {
                return;
            }
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    private static String tr(String key, Object... args) {
        return CalculatorText.tr(key, args);
    }
}
