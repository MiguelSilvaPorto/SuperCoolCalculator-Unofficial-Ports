/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network check window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/NetCheckScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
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
import io.github.miguelsilvaporto.sccport.terminal.NetCheck;
import io.github.miguelsilvaporto.sccport.terminal.network.NetCheckReplyMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalToolMessage;

/** Lists every problem of the network with its place; the server finds them, the client draws. */
@SideOnly(Side.CLIENT)
public final class NetCheckScreen extends TerminalPanelScreen {

    private static final int ROW_H = 26;
    private static final int TOP_PAD = 38;
    private static final int BOTTOM_PAD = 24;
    private static final long REFRESH_MS = 5000L;

    private final int terminalX;
    private final int terminalY;
    private final int terminalZ;
    private List<NetCheck.Entry> entries = Collections.emptyList();
    private int nodes = -2;
    private long askedAt;
    private long gotAt;
    private long nextRefreshAt;
    private int scroll;
    private int listX;
    private int listY;
    private int listW;
    private int listH;

    private NetCheckScreen(GuiScreen parent, int x, int y, int z) {
        super(parent);
        this.terminalX = x;
        this.terminalY = y;
        this.terminalZ = z;
    }

    public static void openFromTerminal(GuiScreen parent, int x, int y, int z) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null) {
            mc.displayGuiScreen(new NetCheckScreen(parent, x, y, z));
        }
    }

    /** Called through the client proxy when the server's answer arrives. */
    public static void receive(NetCheckReplyMessage message) {
        if (message == null || !message.isValid()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || !(mc.currentScreen instanceof NetCheckScreen)) {
            return;
        }
        NetCheckScreen screen = (NetCheckScreen) mc.currentScreen;
        if (screen.terminalX == message.getX() && screen.terminalY == message.getY()
            && screen.terminalZ == message.getZ()) {
            screen.apply(message);
        }
    }

    private void apply(NetCheckReplyMessage message) {
        nodes = message.getNodes();
        List<NetCheck.Entry> sorted = new ArrayList<NetCheck.Entry>(message.getEntries());
        final double px = playerX();
        final double py = playerY();
        final double pz = playerZ();
        Collections.sort(sorted, new Comparator<NetCheck.Entry>() {

            @Override
            public int compare(NetCheck.Entry first, NetCheck.Entry second) {
                int sev = Integer.compare(second.severity, first.severity);
                if (sev != 0) {
                    return sev;
                }
                return Double.compare(distance(first, px, py, pz), distance(second, px, py, pz));
            }
        });
        entries = sorted;
        gotAt = System.currentTimeMillis();
        clampScroll();
    }

    private double playerX() {
        return mc == null || mc.thePlayer == null ? 0.0D : mc.thePlayer.posX;
    }

    private double playerY() {
        return mc == null || mc.thePlayer == null ? 0.0D : mc.thePlayer.posY;
    }

    private double playerZ() {
        return mc == null || mc.thePlayer == null ? 0.0D : mc.thePlayer.posZ;
    }

    private static double distance(NetCheck.Entry entry, double px, double py, double pz) {
        if (!entry.hasPos) {
            return Double.MAX_VALUE;
        }
        double dx = entry.x + 0.5D - px;
        double dy = entry.y + 0.5D - py;
        double dz = entry.z + 0.5D - pz;
        return dx * dx + dy * dy + dz * dz;
    }

    @Override
    protected String windowTitle() {
        return TerminalPanelScreen.tr("scc.netcheck.title");
    }

    @Override
    protected int preferredWidth() {
        return 340;
    }

    @Override
    protected int preferredHeight() {
        return 260;
    }

    @Override
    protected void layout() {
        listX = left + 6;
        listY = top + TOP_PAD;
        listW = panelW - 12;
        listH = Math.max(20, panelH - TOP_PAD - BOTTOM_PAD);
        int footY = top + panelH - 20;
        buttons.add(new SccButton(TerminalPanelScreen.tr("scc.netcheck.refresh"), new Runnable() {

            @Override
            public void run() {
                ask();
            }
        }).bounds(left + 6, footY, 70, 15)
            .icon("cycle"));
        buttons.add(new SccButton(TerminalPanelScreen.tr("scc.gui.report.copy"), new Runnable() {

            @Override
            public void run() {
                copy();
            }
        }).bounds(left + 80, footY, 70, 15)
            .icon("copy"));
        buttons.add(new SccButton(TerminalPanelScreen.tr("scc.gui.report.close"), new Runnable() {

            @Override
            public void run() {
                closeScreen();
            }
        }).bounds(left + panelW - 66, footY, 60, 15)
            .icon("close"));
        if (askedAt == 0L) {
            ask();
        }
    }

    private void ask() {
        askedAt = System.currentTimeMillis();
        nextRefreshAt = askedAt + REFRESH_MS;
        NetworkMessageGuard.sendToServer(
            SccPort.network,
            TerminalToolMessage.netCheck(terminalX, terminalY, terminalZ),
            mc == null ? null : mc.thePlayer);
        clampScroll();
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (askedAt > 0L && System.currentTimeMillis() >= nextRefreshAt) {
            ask();
        }
    }

    private int visibleRows() {
        return Math.max(1, listH / ROW_H);
    }

    private int maxScroll() {
        return Math.max(0, entries.size() - visibleRows());
    }

    private void clampScroll() {
        scroll = Math.max(0, Math.min(maxScroll(), scroll));
    }

    private int rowAt(int mouseX, int mouseY) {
        if (!inside(mouseX, mouseY, listX, listY, listW, listH)) {
            return -1;
        }
        int index = scroll + (mouseY - listY) / ROW_H;
        return index >= 0 && index < entries.size() ? index : -1;
    }

    private static int sevColor(int severity) {
        switch (severity) {
            case NetCheck.OK:
                return SccGui.GOOD;
            case NetCheck.ERROR:
                return SccGui.BAD;
            case NetCheck.WARN:
                return SccGui.WARN;
            default:
                return SccGui.ACCENT;
        }
    }

    private static String sevKey(int severity) {
        switch (severity) {
            case NetCheck.OK:
                return "scc.diag.sev.ok";
            case NetCheck.ERROR:
                return "scc.diag.sev.error";
            case NetCheck.WARN:
                return "scc.diag.sev.warn";
            default:
                return "scc.diag.sev.info";
        }
    }

    /** Formats plain integer arguments with the client's number grouping. */
    private static String argText(String value) {
        if (value == null || value.isEmpty() || value.length() > 18) {
            return value == null ? "" : value;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < '0' || c > '9') {
                return value;
            }
        }
        try {
            return SccGui.num(Long.parseLong(value));
        } catch (RuntimeException ignored) {
            return value;
        }
    }

    static String headText(NetCheck.Entry entry) {
        return TerminalPanelScreen.tr(entry.headKey, argText(entry.headArg));
    }

    static String detailText(NetCheck.Entry entry) {
        String[] args = new String[entry.detailArgs.length];
        for (int i = 0; i < args.length; i++) {
            args[i] = argText(entry.detailArgs[i]);
        }
        return TerminalPanelScreen.tr(entry.detailKey, args);
    }

    static String fixText(NetCheck.Entry entry) {
        return TerminalPanelScreen.tr(entry.fixKey);
    }

    private static String whereText(NetCheck.Entry entry) {
        if (!entry.hasPos) {
            return "";
        }
        return entry.x + " " + entry.y + " " + entry.z;
    }

    private static String distanceText(NetCheck.Entry entry) {
        if (!entry.hasPos) {
            return "";
        }
        Minecraft mc = Minecraft.getMinecraft();
        double px = mc == null || mc.thePlayer == null ? 0.0D : mc.thePlayer.posX;
        double py = mc == null || mc.thePlayer == null ? 0.0D : mc.thePlayer.posY;
        double pz = mc == null || mc.thePlayer == null ? 0.0D : mc.thePlayer.posZ;
        double distance = Math.sqrt(distance(entry, px, py, pz));
        return distance < 6.0D ? TerminalPanelScreen.tr("scc.netcheck.here") : Math.round(distance) + " m";
    }

    private String summaryText() {
        if (nodes == -2) {
            return TerminalPanelScreen.tr("scc.netcheck.loading");
        }
        if (nodes == -1) {
            return TerminalPanelScreen.tr("scc.netcheck.nonet");
        }
        int errors = 0;
        int warnings = 0;
        int notes = 0;
        for (NetCheck.Entry entry : entries) {
            if (entry.severity == NetCheck.ERROR) {
                errors++;
            } else if (entry.severity == NetCheck.WARN) {
                warnings++;
            } else if (entry.severity == NetCheck.INFO || entry.severity == NetCheck.OK) {
                notes++;
            }
        }
        if (entries.isEmpty()) {
            return TerminalPanelScreen.tr("scc.netcheck.ok.head");
        }
        return TerminalPanelScreen.tr("scc.netcheck.sum", SccGui.num(errors), SccGui.num(warnings), SccGui.num(notes));
    }

    private void copy() {
        StringBuilder out = new StringBuilder();
        out.append(windowTitle())
            .append('\n');
        for (NetCheck.Entry entry : entries) {
            out.append('[')
                .append(TerminalPanelScreen.tr(sevKey(entry.severity)))
                .append("] ")
                .append(headText(entry));
            if (entry.hasPos) {
                out.append(" @ ")
                    .append(whereText(entry));
            }
            out.append("\n  ")
                .append(detailText(entry))
                .append("\n  > ")
                .append(fixText(entry))
                .append('\n');
        }
        GuiScreen.setClipboardString(out.toString());
    }

    @Override
    protected void renderBody(int mouseX, int mouseY, float partialTicks) {
        if (nodes >= 0) {
            String blocks = TerminalPanelScreen.tr("scc.netcheck.blocks", SccGui.num(nodes));
            fitted.right(blocks, left + panelW - 8, top + 4, panelW - 16, SccGui.MUTED);
        }
        fitted.text(
            summaryText(),
            listX + 2,
            listY - 13,
            listW - 4,
            nodes == -1 ? SccGui.BAD : (entries.isEmpty() && nodes >= 0 ? SccGui.GOOD : SccGui.MUTED));
        SccGui.inset(listX, listY - 2, listW, listH + 4);
        clampScroll();
        int hovered = rowAt(mouseX, mouseY);
        if (nodes == -2) {
            fitted.text(TerminalPanelScreen.tr("scc.netcheck.loading"), listX + 8, listY + 6, listW - 16, SccGui.MUTED);
            return;
        }
        if (nodes == -1) {
            fitted.text(TerminalPanelScreen.tr("scc.netcheck.nonet"), listX + 8, listY + 6, listW - 16, SccGui.MUTED);
            return;
        }
        if (entries.isEmpty()) {
            fitted.text(TerminalPanelScreen.tr("scc.netcheck.ok.head"), listX + 8, listY + 6, listW - 16, SccGui.GOOD);
            fitted.text(
                TerminalPanelScreen.tr("scc.netcheck.ok.why", nodes >= 0 ? SccGui.num(nodes) : "0"),
                listX + 8,
                listY + 18,
                listW - 16,
                SccGui.MUTED);
            return;
        }
        boolean scissored = beginScissor(listX, listY, listW, listH);
        for (int i = 0; i < visibleRows(); i++) {
            int index = scroll + i;
            if (index >= entries.size()) {
                break;
            }
            NetCheck.Entry entry = entries.get(index);
            int rowY = listY + i * ROW_H;
            if (index == hovered) {
                SccGui.rectAmongItems(listX + 1, rowY, listX + listW - 1, rowY + ROW_H - 2, SccGui.ROW_HOVER);
            }
            int color = sevColor(entry.severity);
            SccGui.rectAmongItems(listX + 1, rowY + 2, listX + 3, rowY + ROW_H - 4, color);
            ItemStack icon = TerminalPanelScreen.stackOf(entry.icon);
            if (icon != null) {
                drawItemStack(icon, listX + 5, rowY + 3);
            } else {
                SccGui.rectAmongItems(listX + 5, rowY + 3, listX + 19, rowY + 17, SccGui.BORDER);
            }
            int textX = listX + 23;
            String where = whereText(entry);
            int whereW = 0;
            if (!where.isEmpty()) {
                String right = where + "  " + distanceText(entry);
                whereW = fontRendererObj.getStringWidth(right);
                fontRendererObj.drawString(right, listX + listW - 6 - whereW, rowY + 3, SccGui.MUTED, false);
            }
            fitted.text(headText(entry), textX, rowY + 3, listW - 30 - whereW, SccGui.TEXT);
            fitted.text(detailText(entry), textX, rowY + 13, listW - 34, color);
        }
        if (scissored) {
            endScissor();
        }
        drawScroll(listX + listW - 6, listY, listH, entries.size(), visibleRows(), scroll);
    }

    @Override
    protected boolean clickBody(int mouseX, int mouseY, int mouseButton) {
        int index = rowAt(mouseX, mouseY);
        if (index < 0) {
            return false;
        }
        NetCheck.Entry entry = entries.get(index);
        SccButton.clickSound();
        if (entry.hasPos && mouseButton == 0 && mc != null && mc.thePlayer != null) {
            String message = TerminalPanelScreen.tr("scc.netcheck.marked", headText(entry), whereText(entry));
            mc.thePlayer.addChatMessage(new ChatComponentText(EnumChatFormatting.AQUA.toString() + message));
            closeScreen();
        }
        return true;
    }

    @Override
    protected boolean scrollBody(int direction) {
        scroll = Math.max(0, Math.min(maxScroll(), scroll + direction));
        return maxScroll() > 0;
    }

    @Override
    protected List<String> tooltipAt(int mouseX, int mouseY) {
        int index = rowAt(mouseX, mouseY);
        if (index < 0) {
            return null;
        }
        NetCheck.Entry entry = entries.get(index);
        List<String> lines = new ArrayList<String>(5);
        lines.add(
            sevColor(entry.severity) == SccGui.WARN ? EnumChatFormatting.GOLD + headText(entry)
                : (entry.severity == NetCheck.ERROR ? EnumChatFormatting.RED + headText(entry)
                    : EnumChatFormatting.AQUA + headText(entry)));
        lines.add(EnumChatFormatting.GRAY + detailText(entry));
        if (!fixText(entry).isEmpty()) {
            lines.add(EnumChatFormatting.GRAY + fixText(entry));
        }
        if (entry.hasPos) {
            lines.add(
                EnumChatFormatting.GRAY
                    + TerminalPanelScreen.tr("scc.diag.at", whereText(entry) + " (" + distanceText(entry) + ")"));
            lines.add(EnumChatFormatting.DARK_GRAY + TerminalPanelScreen.tr("scc.netcheck.mark.tip"));
        }
        return lines;
    }
}
