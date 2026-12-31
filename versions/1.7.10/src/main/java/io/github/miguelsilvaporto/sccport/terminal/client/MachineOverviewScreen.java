/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Machine overview window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/MachineOverviewScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.terminal.MachineOverview;
import io.github.miguelsilvaporto.sccport.terminal.network.MachineOverviewReplyMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalToolMessage;

/** All processing calculators of the network: what each does, its state and its place. */
@SideOnly(Side.CLIENT)
public final class MachineOverviewScreen extends TerminalPanelScreen {

    private static final int ROW_H = 24;
    private static final int TOP_PAD = 42;
    private static final int BOTTOM_PAD = 26;
    private static final long POLL_MS = 500L;

    private static int filter = MachineOverview.FILTER_ALL;
    private static int sort = MachineOverview.SORT_STATE;

    private final int terminalX;
    private final int terminalY;
    private final int terminalZ;
    private List<MachineOverview.Row> rows = Collections.emptyList();
    private boolean online;
    private boolean truncated;
    private boolean answered;
    private long lastAsk;
    private int scroll;
    private int listX;
    private int listY;
    private int listW;
    private int listH;

    private MachineOverviewScreen(GuiScreen parent, int x, int y, int z) {
        super(parent);
        this.terminalX = x;
        this.terminalY = y;
        this.terminalZ = z;
    }

    public static void open(GuiScreen parent, int x, int y, int z) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null) {
            mc.displayGuiScreen(new MachineOverviewScreen(parent, x, y, z));
        }
    }

    /** Called through the client proxy when the server's answer arrives. */
    public static void receive(MachineOverviewReplyMessage message) {
        if (message == null || !message.isValid()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || !(mc.currentScreen instanceof MachineOverviewScreen)) {
            return;
        }
        MachineOverviewScreen screen = (MachineOverviewScreen) mc.currentScreen;
        if (screen.terminalX == message.getX() && screen.terminalY == message.getY()
            && screen.terminalZ == message.getZ()) {
            screen.apply(message);
        }
    }

    private void apply(MachineOverviewReplyMessage message) {
        rows = new ArrayList<MachineOverview.Row>(message.getRows());
        online = message.isOnline();
        truncated = message.isTruncated();
        answered = true;
        clampScroll();
    }

    @Override
    protected String windowTitle() {
        return TerminalPanelScreen.tr("scc.gui.machines.title");
    }

    @Override
    protected int preferredWidth() {
        return 380;
    }

    @Override
    protected int preferredHeight() {
        return 280;
    }

    @Override
    protected void layout() {
        listX = left + 6;
        listY = top + TOP_PAD;
        listW = panelW - 12;
        listH = Math.max(20, panelH - TOP_PAD - BOTTOM_PAD);
        buttons.add(new SccButton(TerminalPanelScreen.tr(MachineOverview.sortKey(sort)), new Runnable() {

            @Override
            public void run() {
                sort = (sort + 1) % MachineOverview.SORT_KEYS.length;
                refreshControls();
            }
        }).bounds(left + 8, top + 22, 110, 14)
            .glyph("sort")
            .tipLines(Collections.singletonList(TerminalPanelScreen.tr("scc.gui.machines.sort.tip"))));
        buttons.add(new SccButton(TerminalPanelScreen.tr(MachineOverview.filterKey(filter)), new Runnable() {

            @Override
            public void run() {
                filter = (filter + 1) % MachineOverview.FILTER_KEYS.length;
                scroll = 0;
                refreshControls();
            }
        }).bounds(left + 122, top + 22, 120, 14)
            .glyph("funnel")
            .selected(filter != MachineOverview.FILTER_ALL)
            .tipLines(Collections.singletonList(TerminalPanelScreen.tr("scc.gui.machines.filter.tip"))));
        buttons.add(new SccButton(TerminalPanelScreen.tr("gui.done"), new Runnable() {

            @Override
            public void run() {
                closeScreen();
            }
        }).bounds(left + panelW - 68, top + panelH - 20, 60, 16));
        if (lastAsk == 0L) {
            ask();
        }
    }

    private void refreshControls() {
        buttons.clear();
        layout();
    }

    private void ask() {
        lastAsk = System.currentTimeMillis();
        NetworkMessageGuard.sendToServer(
            SccPort.network,
            TerminalToolMessage.machineOverview(terminalX, terminalY, terminalZ),
            mc == null ? null : mc.thePlayer);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (lastAsk > 0L && System.currentTimeMillis() - lastAsk >= POLL_MS) {
            ask();
        }
    }

    private List<MachineOverview.Row> shown() {
        double px = mc == null || mc.thePlayer == null ? 0.0D : mc.thePlayer.posX;
        double py = mc == null || mc.thePlayer == null ? 0.0D : mc.thePlayer.posY;
        double pz = mc == null || mc.thePlayer == null ? 0.0D : mc.thePlayer.posZ;
        return MachineOverview.view(rows, filter, sort, px, py, pz);
    }

    private int visibleRows() {
        return Math.max(1, listH / ROW_H);
    }

    private void clampScroll() {
        scroll = Math.max(0, Math.min(Math.max(0, shown().size() - visibleRows()), scroll));
    }

    private int rowAt(int mouseX, int mouseY, List<MachineOverview.Row> list) {
        if (!inside(mouseX, mouseY, listX, listY, listW, listH)) {
            return -1;
        }
        int index = scroll + (mouseY - listY) / ROW_H;
        return index >= 0 && index < list.size() ? index : -1;
    }

    private static int stateColor(int state) {
        switch (state) {
            case MachineOverview.WORKING:
                return SccGui.GOOD;
            case MachineOverview.BLOCKED:
                return SccGui.WARN;
            case MachineOverview.FREE:
                return SccGui.MUTED;
            default:
                return SccGui.BAD;
        }
    }

    private static String statusText(MachineOverview.Row row) {
        String status = TerminalPanelScreen.tr(row.statusKey);
        if (row.statusArg != null && !row.statusArg.isEmpty()) {
            String extra = row.statusArg.indexOf('.') >= 0 ? TerminalPanelScreen.tr(row.statusArg) : row.statusArg;
            if (!extra.isEmpty()) {
                status = status + " \u00b7 " + extra;
            }
        }
        return status;
    }

    @Override
    protected void renderBody(int mouseX, int mouseY, float partialTicks) {
        List<MachineOverview.Row> list = shown();
        clampScroll();
        int[] counts = MachineOverview.counts(rows);
        String summary = TerminalPanelScreen.tr(
            "scc.gui.machines.summary",
            SccGui.num(counts[MachineOverview.WORKING]),
            SccGui.num(counts[MachineOverview.BLOCKED]),
            SccGui.num(counts[MachineOverview.FREE]));
        if (counts[MachineOverview.UNLOADED] > 0) {
            summary = summary + " \u00b7 "
                + TerminalPanelScreen
                    .tr("scc.gui.machines.summary.unloaded", SccGui.num(counts[MachineOverview.UNLOADED]));
        }
        fitted.right(summary, left + panelW - 8, top + 4, panelW - 16, SccGui.MUTED);
        SccGui.inset(listX, listY - 2, listW, listH + 4);
        if (!answered) {
            fitted.text(TerminalPanelScreen.tr("scc.machines.loading"), listX + 8, listY + 6, listW - 16, SccGui.MUTED);
            return;
        }
        if (!online) {
            fitted
                .text(TerminalPanelScreen.tr("scc.gui.machines.offline"), listX + 8, listY + 6, listW - 16, SccGui.BAD);
            return;
        }
        if (rows.isEmpty()) {
            fitted
                .text(TerminalPanelScreen.tr("scc.gui.machines.none"), listX + 8, listY + 6, listW - 16, SccGui.MUTED);
            return;
        }
        if (list.isEmpty()) {
            fitted.text(
                TerminalPanelScreen.tr("scc.gui.machines.none.filter"),
                listX + 8,
                listY + 6,
                listW - 16,
                SccGui.MUTED);
            return;
        }
        int hovered = rowAt(mouseX, mouseY, list);
        boolean scissored = beginScissor(listX, listY, listW, listH);
        for (int i = 0; i < visibleRows(); i++) {
            int index = scroll + i;
            if (index >= list.size()) {
                break;
            }
            MachineOverview.Row row = list.get(index);
            int rowY = listY + i * ROW_H;
            if (index == hovered) {
                SccGui.rectAmongItems(listX + 1, rowY, listX + listW - 1, rowY + ROW_H, SccGui.ROW_HOVER);
            }
            int color = stateColor(row.state);
            SccGui.rectAmongItems(listX + 1, rowY + 2, listX + 3, rowY + ROW_H - 2, color);
            ItemStack icon = TerminalPanelScreen.stackOf(row.icon);
            if (icon != null) {
                drawItemStack(icon, listX + 6, rowY + 4);
            } else {
                SccGui.rectAmongItems(listX + 6, rowY + 4, listX + 22, rowY + 20, SccGui.BORDER);
            }
            String place = row.x + " " + row.y + " " + row.z;
            int placeW = fontRendererObj.getStringWidth(place);
            fontRendererObj.drawString(place, listX + listW - 6 - placeW, rowY + 3, SccGui.MUTED, false);
            String name = row.name.isEmpty() ? row.icon : row.name;
            fitted.text(name, listX + 26, rowY + 3, listW - 26 - placeW - 12, SccGui.TEXT);
            String status = statusText(row);
            if (row.hasOrder() && row.runsPlanned > 0L) {
                status = status + " \u00b7 "
                    + row.orderName
                    + " "
                    + SccGui.num(row.runsDone)
                    + "/"
                    + SccGui.num(row.runsPlanned);
            }
            fitted.text(status, listX + 26, rowY + 13, listW - 32, color);
        }
        if (scissored) {
            endScissor();
        }
        drawScroll(listX + listW - 6, listY, listH, list.size(), visibleRows(), scroll);
        String help = truncated ? TerminalPanelScreen.tr("scc.gui.machines.truncated")
            : TerminalPanelScreen.tr("scc.gui.machines.help");
        fitted.text(help, left + 8, top + panelH - 16, panelW - 84, SccGui.MUTED);
    }

    @Override
    protected boolean clickBody(int mouseX, int mouseY, int mouseButton) {
        List<MachineOverview.Row> list = shown();
        int index = rowAt(mouseX, mouseY, list);
        if (index < 0) {
            return false;
        }
        MachineOverview.Row row = list.get(index);
        SccButton.clickSound();
        if (mouseButton == 0 && mc != null && mc.thePlayer != null) {
            String place = row.x + " " + row.y + " " + row.z;
            String message = TerminalPanelScreen
                .tr("scc.netcheck.marked", row.name.isEmpty() ? row.icon : row.name, place);
            mc.thePlayer.addChatMessage(new ChatComponentText(EnumChatFormatting.AQUA + message));
            closeScreen();
        }
        return true;
    }

    @Override
    protected boolean scrollBody(int direction) {
        int max = Math.max(0, shown().size() - visibleRows());
        scroll = Math.max(0, Math.min(max, scroll + direction));
        return max > 0;
    }

    @Override
    protected List<String> tooltipAt(int mouseX, int mouseY) {
        List<MachineOverview.Row> list = shown();
        int index = rowAt(mouseX, mouseY, list);
        if (index < 0) {
            return null;
        }
        MachineOverview.Row row = list.get(index);
        List<String> lines = new ArrayList<String>(5);
        lines.add(EnumChatFormatting.WHITE + (row.name.isEmpty() ? row.icon : row.name));
        String status = statusText(row);
        lines.add(
            (row.state == MachineOverview.BLOCKED ? EnumChatFormatting.GOLD
                : (row.state == MachineOverview.WORKING ? EnumChatFormatting.GREEN : EnumChatFormatting.GRAY))
                + status);
        if (row.hasOrder()) {
            String order = row.orderName
                + (row.runsPlanned > 0L ? " " + SccGui.num(row.runsDone) + "/" + SccGui.num(row.runsPlanned) : "");
            lines.add(EnumChatFormatting.AQUA + TerminalPanelScreen.tr("scc.gui.machines.order", order));
        }
        lines.add(
            EnumChatFormatting.GRAY
                + TerminalPanelScreen.tr("scc.gui.machines.pos", row.x + " " + row.y + " " + row.z));
        lines.add(EnumChatFormatting.DARK_GRAY + TerminalPanelScreen.tr("scc.machines.row.mark"));
        return lines;
    }
}
