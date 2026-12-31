/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Machine overview window, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/MachineOverviewScreen.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.processing.MachineOverviewClient;
import io.github.miguelsilvaporto.sccport.processing.ProcessingNetwork;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;

/** Live list of the Processing Calculators in one network with their machine state. */
@SideOnly(Side.CLIENT)
public final class MachineOverviewScreen extends GuiScreen {

    private static final String[] FILTERS = { "all", "blocked", "working", "free", "unloaded" };
    private static final String[] SORTS = { "state", "name", "near" };
    private static int lastFilter;
    private static int lastSort;
    private static final int ROW = 24;

    private final ProcessingCalculatorScreen parent;
    private final int x;
    private final int y;
    private final int z;
    private final List<MachineOverviewClient.Entry> shown = new ArrayList<MachineOverviewClient.Entry>();
    private final List<SccButton> buttons = new ArrayList<SccButton>();
    private int panelW;
    private int panelH;
    private int left;
    private int top;
    private int listX;
    private int listY;
    private int listW;
    private int listH;
    private int scroll;
    private int filter = lastFilter;
    private int sort = lastSort;
    private long lastAsk;
    private boolean asked;

    public MachineOverviewScreen(ProcessingCalculatorScreen parent, int x, int y, int z) {
        this.parent = parent;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    private static String tr(String key) {
        return StatCollector.translateToLocal(key);
    }

    private static String tr(String key, Object... args) {
        return StatCollector.translateToLocalFormatted(key, args);
    }

    @Override
    public void initGui() {
        panelW = Math.min(width - 16, 380);
        panelH = Math.min(height - 16, 280);
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        listX = left + 6;
        listY = top + 42;
        listW = panelW - 12;
        listH = panelH - 42 - 26;
        buttons.clear();
        SccButton sortButton = new SccButton(tr("scc_processing.machines.sort." + SORTS[sort]), new Runnable() {

            @Override
            public void run() {
                sort = (sort + 1) % SORTS.length;
                lastSort = sort;
            }
        });
        sortButton.bounds(left + 8, top + 22, 110, 14);
        sortButton.describe(
            tr("scc_processing.machines.sort"),
            tr("scc_processing.machines.sort." + SORTS[sort]),
            tr("scc_processing.machines.sort.tip"));
        buttons.add(sortButton);
        SccButton filterButton = new SccButton(tr("scc_processing.machines.filter." + FILTERS[this.filter]),
            new Runnable() {

                @Override
                public void run() {
                    filter = (filter + 1) % FILTERS.length;
                    lastFilter = filter;
                    scroll = 0;
                }
            });
        filterButton.selected(this.filter != 0);
        filterButton.bounds(left + 122, top + 22, 120, 14);
        filterButton.describe(
            tr("scc_processing.machines.filter"),
            tr("scc_processing.machines.filter." + FILTERS[this.filter]),
            tr("scc_processing.machines.filter.tip"));
        buttons.add(filterButton);
        SccButton done = new SccButton(tr("scc_processing.machines.done"), new Runnable() {

            @Override
            public void run() {
                close();
            }
        });
        done.bounds(left + panelW - 68, top + panelH - 20, 60, 16);
        buttons.add(done);
        rebuild();
        poll();
    }

    private void close() {
        mc.displayGuiScreen(parent);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void updateScreen() {
        poll();
    }

    private void poll() {
        long now = System.currentTimeMillis();
        if (!asked || now - lastAsk >= 1000L) {
            asked = true;
            lastAsk = now;
            ProcessingNetwork.sendMachineOverviewRequest(x, y, z, mc.thePlayer);
        }
        rebuild();
    }

    private boolean matchesRequest() {
        return MachineOverviewClient.answered() && MachineOverviewClient.requestX() == x
            && MachineOverviewClient.requestY() == y
            && MachineOverviewClient.requestZ() == z;
    }

    private boolean passes(MachineOverviewClient.Entry entry) {
        switch (filter) {
            case 1:
                return entry.state == 2;
            case 2:
                return entry.state == 1;
            case 3:
                return entry.state == 0;
            case 4:
                return entry.state == 3;
            default:
                return true;
        }
    }

    private double distance(MachineOverviewClient.Entry entry) {
        if (mc == null || mc.thePlayer == null) {
            return 0.0D;
        }
        return mc.thePlayer.getDistanceSq(entry.mx + 0.5D, entry.my + 0.5D, entry.mz + 0.5D);
    }

    private static int stateRank(int state) {
        switch (state) {
            case 2:
                return 0;
            case 1:
                return 1;
            case 3:
                return 2;
            default:
                return 3;
        }
    }

    private void rebuild() {
        shown.clear();
        if (matchesRequest()) {
            for (MachineOverviewClient.Entry entry : MachineOverviewClient.entries()) {
                if (passes(entry)) {
                    shown.add(entry);
                }
            }
            Comparator<MachineOverviewClient.Entry> byName = new Comparator<MachineOverviewClient.Entry>() {

                @Override
                public int compare(MachineOverviewClient.Entry first, MachineOverviewClient.Entry second) {
                    return first.machineName.toLowerCase(Locale.ROOT)
                        .compareTo(second.machineName.toLowerCase(Locale.ROOT));
                }
            };
            if (sort == 1) {
                Collections.sort(shown, new Comparator<MachineOverviewClient.Entry>() {

                    @Override
                    public int compare(MachineOverviewClient.Entry first, MachineOverviewClient.Entry second) {
                        int name = byName.compare(first, second);
                        return name != 0 ? name : Integer.compare(stateRank(first.state), stateRank(second.state));
                    }
                });
            } else if (sort == 2) {
                Collections.sort(shown, new Comparator<MachineOverviewClient.Entry>() {

                    @Override
                    public int compare(MachineOverviewClient.Entry first, MachineOverviewClient.Entry second) {
                        return Double.compare(distance(first), distance(second));
                    }
                });
            } else {
                Collections.sort(shown, new Comparator<MachineOverviewClient.Entry>() {

                    @Override
                    public int compare(MachineOverviewClient.Entry first, MachineOverviewClient.Entry second) {
                        int rank = Integer.compare(stateRank(first.state), stateRank(second.state));
                        return rank != 0 ? rank : byName.compare(first, second);
                    }
                });
            }
        }
        int rows = Math.max(1, listH / ROW);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, shown.size() - rows)));
    }

    private int rowAt(int mouseX, int mouseY) {
        if (mouseX < listX || mouseX >= listX + listW || mouseY < listY || mouseY >= listY + listH) {
            return -1;
        }
        int index = scroll + (mouseY - listY) / ROW;
        return index >= 0 && index < shown.size() ? index : -1;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 0) {
            int beforeSort = sort;
            int beforeFilter = filter;
            if (SccButton.clicked(buttons, mouseX, mouseY)) {
                if (beforeSort != sort || beforeFilter != filter) {
                    initGui();
                }
                return;
            }
        }
        if (mouseButton == 0) {
            int row = rowAt(mouseX, mouseY);
            if (row >= 0) {
                MachineOverviewClient.Entry entry = shown.get(row);
                SccButton.clickSound();
                if (mc.thePlayer != null) {
                    mc.thePlayer.addChatMessage(
                        new ChatComponentText(
                            tr(
                                "scc_processing.machines.clicked",
                                tr("scc_processing.machines.status." + entry.statusKey),
                                Integer.valueOf(entry.mx),
                                Integer.valueOf(entry.my),
                                Integer.valueOf(entry.mz))));
                }
                return;
            }
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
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
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            int rows = Math.max(1, listH / ROW);
            scroll = Math.max(0, Math.min(Math.max(0, shown.size() - rows), scroll + (wheel > 0 ? -1 : 1)));
            return;
        }
        super.handleMouseInput();
    }

    private static int stateColor(int state) {
        switch (state) {
            case 1:
                return SccGui.GOOD;
            case 2:
                return SccGui.BAD;
            case 3:
                return SccGui.WARN;
            default:
                return SccGui.MUTED;
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        SccGui.panel(left, top, panelW, panelH, SccGui.BG);
        SccGui.header(left + 1, top + 1, panelW - 2, 18);
        SccGui.clippedText(
            fontRendererObj,
            tr("scc_processing.machines.title"),
            left + 8,
            top + 6,
            panelW - 16,
            SccGui.ACCENT);
        int free = 0;
        int working = 0;
        int blocked = 0;
        int unloaded = 0;
        boolean answered = matchesRequest();
        if (answered) {
            for (MachineOverviewClient.Entry entry : MachineOverviewClient.entries()) {
                if (entry.state == 0) {
                    free++;
                } else if (entry.state == 1) {
                    working++;
                } else if (entry.state == 2) {
                    blocked++;
                } else if (entry.state == 3) {
                    unloaded++;
                }
            }
        }
        String summary = answered
            ? tr(
                "scc_processing.machines.summary",
                Integer.valueOf(working),
                Integer.valueOf(blocked),
                Integer.valueOf(free))
                + (unloaded > 0 ? " \u00b7 " + tr("scc_processing.machines.summary.unloaded", Integer.valueOf(unloaded))
                    : "")
            : tr("scc_processing.machines.loading");
        SccGui.clippedText(
            fontRendererObj,
            summary,
            left + 8,
            top + 36,
            panelW - 16,
            SccGui.MUTED);
        SccGui.inset(listX - 2, listY - 2, listW + 4, listH + 4);
        int mouseRow = rowAt(mouseX, mouseY);
        if (!answered) {
            SccGui.clippedText(
                fontRendererObj,
                tr("scc_processing.machines.loading"),
                listX + 4,
                listY + 4,
                listW - 8,
                SccGui.MUTED);
        } else if (!MachineOverviewClient.online()) {
            SccGui.clippedText(
                fontRendererObj,
                tr("scc_processing.machines.offline"),
                listX + 4,
                listY + 4,
                listW - 8,
                SccGui.WARN);
        } else if (MachineOverviewClient.entries()
            .isEmpty()) {
            SccGui.clippedText(
                fontRendererObj,
                tr("scc_processing.machines.none"),
                listX + 4,
                listY + 4,
                listW - 8,
                SccGui.MUTED);
        } else if (shown.isEmpty()) {
            SccGui.clippedText(
                fontRendererObj,
                tr("scc_processing.machines.none.filter"),
                listX + 4,
                listY + 4,
                listW - 8,
                SccGui.MUTED);
        }
        int rows = Math.max(1, listH / ROW);
        for (int i = 0; i < rows; i++) {
            int index = scroll + i;
            if (index >= shown.size() || !answered) {
                break;
            }
            MachineOverviewClient.Entry entry = shown.get(index);
            int rowY = listY + i * ROW;
            if (index == mouseRow) {
                SccGui.rect(listX, rowY, listX + listW, rowY + ROW, SccGui.ROW_HOVER);
            }
            SccGui.rect(listX + 4, rowY + 6, listX + 8, rowY + 16, stateColor(entry.state));
            String name = entry.machineName.isEmpty() ? entry.machineType : entry.machineName;
            String label = entry.machineType.isEmpty() || entry.machineType.equals(entry.machineName) ? name
                : name + " \u00b7 " + entry.machineType;
            SccGui.clippedText(fontRendererObj, label, listX + 12, rowY + 3, listW - 80, SccGui.TEXT);
            SccGui.clippedText(
                fontRendererObj,
                tr("scc_processing.machines.status." + entry.statusKey),
                listX + 12,
                rowY + 13,
                listW - 80,
                stateColor(entry.state));
            String pos = entry.mx + " " + entry.my + " " + entry.mz;
            int posWidth = fontRendererObj.getStringWidth(pos);
            SccGui.clippedText(
                fontRendererObj,
                pos,
                listX + listW - 4 - posWidth,
                rowY + 8,
                posWidth + 2,
                SccGui.MUTED);
        }
        String helper = MachineOverviewClient.truncated() ? tr("scc_processing.machines.truncated")
            : tr("scc_processing.machines.help");
        SccGui.clippedText(
            fontRendererObj,
            helper,
            left + 8,
            top + panelH - 16,
            panelW - 84,
            SccGui.MUTED);
        SccButton.renderAll(buttons, fontRendererObj, mouseX, mouseY);
        if (mouseRow >= 0 && answered) {
            MachineOverviewClient.Entry entry = shown.get(mouseRow);
            List<String> lines = new ArrayList<String>();
            lines.add("\u00a7b" + (entry.machineName.isEmpty() ? entry.machineType : entry.machineName));
            if (!entry.machineType.isEmpty()) {
                lines.add("\u00a77" + entry.machineType);
            }
            lines.add(
                "\u00a77" + tr(
                    "scc_processing.machines.pos",
                    entry.mx + " / " + entry.my + " / " + entry.mz));
            lines.add(
                "\u00a77" + tr(
                    "scc_processing.machines.calculator",
                    entry.px + " / " + entry.py + " / " + entry.pz));
            lines.add("\u00a7f" + tr("scc_processing.machines.status." + entry.statusKey));
            SccGui.tooltip(fontRendererObj, lines, mouseX, mouseY, width, height);
        } else {
            List<String> lines = SccButton.tooltipAt(buttons, mouseX, mouseY);
            if (lines != null && !lines.isEmpty()) {
                SccGui.tooltip(fontRendererObj, lines, mouseX, mouseY, width, height);
            }
        }
    }
}
