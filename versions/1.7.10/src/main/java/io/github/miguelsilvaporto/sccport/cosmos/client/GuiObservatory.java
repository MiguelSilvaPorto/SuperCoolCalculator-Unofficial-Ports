/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Observatory window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/ObservatoryScreen.java. Six real-data tabs (overview, machines, bottlenecks,
 * energy, history, map); the port draws its own map tab from the report map sites.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.input.Mouse;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.cosmos.ContainerObservatory;
import io.github.miguelsilvaporto.sccport.cosmos.CosmosNetwork;
import io.github.miguelsilvaporto.sccport.cosmos.CosmosText;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;

@SideOnly(Side.CLIENT)
public class GuiObservatory extends SccContainerScreen<ContainerObservatory> {

    private static final String[] TABS = { "overview", "machines", "bottlenecks", "energy", "history", "map" };
    private static final String[] WINDOW_KEYS = { "1h", "24h", "30d" };
    private static final String[] WINDOW_TIPS = { "scc.obs.win.hour", "scc.obs.win.day", "scc.obs.win.month" };
    private static final String[] HISTORY_KEYS = { "util", "jobs", "energy", "blocked", "lead", "jobs" };
    private static final String[] HISTORY_ARRAYS = { "hu", "hi", "ho", "hb", "hl", "hj" };
    private static final String[] SORT_KEYS = { "util", "stuck", "energy", "name" };
    private static final int ROW_H = 22;

    private final ContainerObservatory observatory;
    private final SccButton[] tabButtons = new SccButton[6];
    private final SccButton[] windowButtons = new SccButton[3];
    private final SccButton[] sortButtons = new SccButton[4];
    private SccButton refreshButton;
    private SccButton closeButton;
    private SccButton historyButton;
    private int tab;
    private int window;
    private int sortMode;
    private int historySeries;
    private int scroll;
    private int ticksOpen;
    private List<String> pendingTooltip;

    public GuiObservatory(ContainerObservatory container) {
        super(container);
        this.observatory = container;
        this.xSize = 430;
        this.ySize = 290;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    @Override
    public int wantedGuiScale() {
        return 0;
    }

    @Override
    protected String windowTitle() {
        return CosmosText.tr("block.scc.stellar_observatory", "Stellar Observatory");
    }

    @Override
    protected boolean starFrame() {
        return true;
    }

    @Override
    protected int frameRgb() {
        NBTTagCompound data = current();
        if (data == null) {
            return 0xFF5FC9F8;
        }
        int util = data.getIntArray("tot")[0];
        int total = 0;
        for (int value : data.getIntArray("tot")) {
            total += value;
        }
        if (data.getInteger("ok") < 0 || data.getInteger("offline") > 0) {
            return 0xFFF07178;
        }
        if (total > 0 && util * 1000 / total < 400) {
            return 0xFFF2C14E;
        }
        return 0xFF5FD97F;
    }

    private NBTTagCompound current() {
        if (observatory == null) {
            return null;
        }
        NBTTagCompound data = ObservatoryClient.data(observatory.x(), observatory.y(), observatory.z(), window);
        if (data == null || data.getInteger("win") != window) {
            return null;
        }
        return data;
    }

    private void request() {
        if (observatory != null) {
            CosmosNetwork.sendRequest(
                CosmosNetwork.REQUEST_OBSERVATORY,
                observatory.x(),
                observatory.y(),
                observatory.z(),
                window);
        }
    }

    @Override
    public void initGui() {
        super.initGui();
        clearButtons();
        for (int i = 0; i < 6; i++) {
            final int index = i;
            tabButtons[i] = addButton(new SccButton(CosmosText.tr("scc.obs.tab." + TABS[i], TABS[i]), new Runnable() {

                @Override
                public void run() {
                    tab = index;
                    scroll = 0;
                }
            }).bounds(guiLeft + 8 + i * ((xSize - 16) / 6), guiTop + 20, (xSize - 16) / 6, 14)
                .tabStyle(true)
                .describe(
                    CosmosText.tr("scc.obs.tab." + TABS[i], TABS[i]),
                    null,
                    CosmosText.tr("scc.obs.tab." + TABS[i] + ".tip", "")));
        }
        for (int i = 0; i < 3; i++) {
            final int index = i;
            windowButtons[i] = addButton(new SccButton(WINDOW_KEYS[i], new Runnable() {

                @Override
                public void run() {
                    window = index;
                    request();
                }
            }).bounds(guiLeft + xSize - 8 - (3 - i) * 26, guiTop + 3, 24, 12)
                .describe(WINDOW_KEYS[i], null, CosmosText.tr(WINDOW_TIPS[i], "")));
        }
        for (int i = 0; i < 4; i++) {
            final int index = i;
            sortButtons[i] = addButton(
                new SccButton(CosmosText.tr("scc.obs.sort." + SORT_KEYS[i], SORT_KEYS[i]), new Runnable() {

                    @Override
                    public void run() {
                        sortMode = index;
                        scroll = 0;
                    }
                }).bounds(guiLeft + 110 + i * 54, guiTop + 41, 52, 13));
        }
        historyButton = addButton(new SccButton(CosmosText.tr("scc.obs.chart", "Chart"), new Runnable() {

            @Override
            public void run() {
                historySeries = (historySeries + 1) % HISTORY_ARRAYS.length;
            }
        }).bounds(guiLeft + xSize - 8 - 110, guiTop + 41, 102, 13));
        refreshButton = addButton(new SccButton(CosmosText.tr("scc.obs.refresh", "Refresh"), new Runnable() {

            @Override
            public void run() {
                request();
            }
        }).bounds(guiLeft + xSize - 8 - 60 - 6 - 64, guiTop + ySize - 20, 64, 15));
        closeButton = addButton(new SccButton(CosmosText.tr("gui.done", "Done"), new Runnable() {

            @Override
            public void run() {
                Minecraft.getMinecraft()
                    .displayGuiScreen(null);
            }
        }).bounds(guiLeft + xSize - 8 - 60, guiTop + ySize - 20, 60, 15));
        request();
    }

    private void refreshButtonVisibility() {
        for (int i = 0; i < 6; i++) {
            tabButtons[i].selected(tab == i);
            tabButtons[i].hidden(false);
        }
        for (int i = 0; i < 3; i++) {
            windowButtons[i].selected(window == i);
        }
        for (int i = 0; i < 4; i++) {
            sortButtons[i].hidden(tab != 1);
            sortButtons[i].selected(sortMode == i);
        }
        historyButton.hidden(tab != 4);
        historyButton.selected(false);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        ticksOpen++;
        if (ticksOpen >= 100) {
            ticksOpen = 0;
            request();
        }
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        refreshButtonVisibility();
        pendingTooltip = null;
        SccGui.panel(guiLeft, guiTop, xSize, ySize, SccGui.BG);
        SccGui.header(guiLeft + 1, guiTop + 1, xSize - 2, 14);
        int bx = guiLeft + 6;
        int by = guiTop + 40;
        int bw = xSize - 12;
        int bh = ySize - 64;
        SccGui.inset(bx, by, bw, bh);
        NBTTagCompound data = current();
        if (data == null) {
            StarFx.emptyState(
                fontRendererObj,
                bx,
                by,
                bw,
                bh,
                CosmosText.tr("scc.obs.waiting", "Charting the factory..."),
                0xFF5FC9F8);
        } else if (tab == 0) {
            drawOverview(data, bx, by, bw, bh, mouseX, mouseY);
        } else if (tab == 1) {
            drawMachines(data, bx, by, bw, bh, mouseX, mouseY);
        } else if (tab == 2) {
            drawBottlenecks(data, bx, by, bw, bh);
        } else if (tab == 3) {
            drawEnergy(data, bx, by, bw, bh);
        } else if (tab == 4) {
            drawHistory(data, bx, by, bw, bh);
        } else {
            drawMap(data, bx, by, bw, bh, mouseX, mouseY);
        }
        // Refresh / close at footer; covered time left of them.
        String covered = CosmosText.trf(
            "scc.obs.covered",
            "data: %s",
            CosmosText.tr("scc.obs.win." + WINDOW_KEYS[window], WINDOW_KEYS[window]))
            + "  "
            + CosmosText.trf(
                "scc.obs.updated",
                "updated %ss ago",
                Integer
                    .valueOf((int) Math.max(0L, (Minecraft.getSystemTime() - ObservatoryClient.receivedAt()) / 1000L)));
        SccGui.fittedText(fontRendererObj, covered, guiLeft + 8, guiTop + ySize - 15, 280, SccGui.MUTED);
    }

    private void drawOverview(NBTTagCompound data, int bx, int by, int bw, int bh, int mouseX, int mouseY) {
        int ok = data.getInteger("ok");
        if (ok < 0) {
            drawWrapped(
                CosmosText.tr("scc.obs.nocontroller", "No Calculator Controller on this network."),
                bx + 8,
                by + 8,
                bw - 16,
                SccGui.WARN);
            return;
        }
        if (ok == 0) {
            drawWrapped(
                CosmosText.tr("scc.obs.nodata", "Recording is switched off."),
                bx + 8,
                by + 8,
                bw - 16,
                SccGui.WARN);
            return;
        }
        int[] totals = data.getIntArray("tot");
        int working = totals.length > 0 ? totals[0] : 0;
        int waiting = totals.length > 1 ? totals[1] : 0;
        int blocked = totals.length > 2 ? totals[2] : 0;
        int totalMachines = working + waiting + blocked + (totals.length > 3 ? totals[3] : 0);
        int util = data.getInteger("util");
        int tileW = (bw - 20) / 4;
        int tileY = by + 6;
        drawTile(
            bx + 4,
            tileY,
            tileW,
            40,
            CosmosText.tr("scc.obs.t.util", "Load"),
            util / 10 + "%",
            CosmosText.trf(
                "scc.obs.t.util.sub",
                "waiting %s - blocked %s",
                Integer.valueOf(waiting),
                Integer.valueOf(blocked)),
            SccGui.ACCENT);
        drawTile(
            bx + 8 + tileW,
            tileY,
            tileW,
            40,
            CosmosText.tr("scc.obs.t.jobs", "Orders done"),
            String.valueOf(data.getInteger("jobs")),
            CosmosText.trf("scc.obs.t.jobs.sub", "%s per hour", Integer.valueOf(data.getInteger("jobs"))),
            SccGui.GOOD);
        drawTile(
            bx + 12 + tileW * 2,
            tileY,
            tileW,
            40,
            CosmosText.tr("scc.obs.t.lead", "Lead time"),
            time(data.getInteger("lead")),
            CosmosText.trf("scc.obs.t.lead.sub", "longest %s", time(data.getInteger("leadMax"))),
            SccGui.WARN);
        long feIn = data.getLong("feIn");
        long feOut = data.getLong("feOut");
        drawTile(
            bx + 16 + tileW * 3,
            tileY,
            tileW,
            40,
            CosmosText.tr("scc.obs.t.energy", "Power balance"),
            (feIn - feOut >= 0 ? "+" : "") + (feIn - feOut),
            CosmosText.trf("scc.obs.t.energy.sub", "in %s - out %s", String.valueOf(feIn), String.valueOf(feOut)),
            feIn >= feOut ? SccGui.GOOD : SccGui.BAD);

        int listY = by + 52;
        int leftW = bw / 2 - 8;
        SccGui.fittedText(
            fontRendererObj,
            CosmosText.tr("scc.obs.groups", "Machine types by load"),
            bx + 8,
            listY,
            leftW,
            SccGui.MUTED);
        NBTTagList groups = data.getTagList("g", 10);
        List<NBTTagCompound> sorted = new ArrayList<NBTTagCompound>();
        for (int i = 0; i < groups.tagCount(); i++) {
            NBTTagCompound group = groups.getCompoundTagAt(i);
            if (group.getInteger("n") > 0) {
                sorted.add(group);
            }
        }
        Collections.sort(sorted, new Comparator<NBTTagCompound>() {

            @Override
            public int compare(NBTTagCompound a, NBTTagCompound b) {
                return Integer.compare(b.getInteger("util"), a.getInteger("util"));
            }
        });
        int rowY = listY + 12;
        int maxRows = Math.max(1, (bh - (listY - by) - 16) / 14);
        for (int i = 0; i < Math.min(maxRows, sorted.size()); i++) {
            NBTTagCompound group = sorted.get(i);
            String label = group.getString("l");
            int groupUtil = group.getInteger("util");
            fitted(label, bx + 8, rowY, leftW - 80, SccGui.TEXT);
            SccGui.fittedRight(
                fontRendererObj,
                group.getInteger("n") + " - " + groupUtil / 10 + "%",
                bx + 8 + leftW,
                rowY,
                56,
                SccGui.MUTED);
            SccGui.rect(bx + 8, rowY + 10, bx + 8 + leftW, rowY + 12, SccGui.BAR_BG);
            if (groupUtil > 0) {
                SccGui.rect(
                    bx + 8,
                    rowY + 10,
                    bx + 8 + Math.min(leftW, leftW * groupUtil / 1000),
                    rowY + 12,
                    SccGui.BAR_FILL);
            }
            rowY += 14;
        }
        if (sorted.isEmpty()) {
            drawWrapped(
                CosmosText.tr("scc.obs.nomachines", "No machines in this network yet."),
                bx + 8,
                listY + 12,
                leftW,
                SccGui.MUTED);
        }
        int rightX = bx + bw / 2 + 6;
        SccGui.fittedText(
            fontRendererObj,
            CosmosText.tr("scc.obs.hints", "Hints"),
            rightX,
            listY,
            bw / 2 - 12,
            SccGui.MUTED);
        int hintY = listY + 14;
        List<String> hints = new ArrayList<String>();
        if (blocked > 0) {
            hints.add(CosmosText.trf("scc.obs.holo.blocked", "%s machine(s) blocked", Integer.valueOf(blocked)));
        }
        if (totalMachines > 0 && util < 350) {
            hints.add(CosmosText.trf("scc.obs.s.idle", "%s idle %s%% of the time", "Machines", "65"));
        }
        if (data.getInteger("offline") > 0) {
            hints.add(CosmosText.tr("scc.obs.holo.offline", "Network offline"));
        }
        if (hints.isEmpty()) {
            hints.add(CosmosText.tr("scc.obs.allgood", "No bottlenecks - everything runs smoothly."));
        }
        for (String line : hints) {
            hintY = drawWrapped(line, rightX, hintY, bw / 2 - 12, SccGui.TEXT) + 6;
        }
        SccGui.fittedText(
            fontRendererObj,
            CosmosText.trf("scc.obs.nodes", "Nodes: %s", Integer.valueOf(data.getInteger("nodes"))),
            rightX,
            Math.min(by + bh - 12, hintY + 6),
            bw / 2 - 12,
            SccGui.MUTED);
    }

    private void drawTile(int x, int y, int width, int height, String label, String value, String sub, int accent) {
        SccGui.panel(x, y, width, height, SccGui.PANEL);
        SccGui.outline(x, y, width, height, SccGui.BORDER);
        fitted(label, x + 4, y + 4, width - 8, SccGui.MUTED);
        fitted(value, x + 4, y + 15, width - 8, accent);
        fitted(sub, x + 4, y + 27, width - 8, SccGui.MUTED);
    }

    private void drawMachines(NBTTagCompound data, int bx, int by, int bw, int bh, int mouseX, int mouseY) {
        NBTTagList list = data.getTagList("m", 10);
        if (list.tagCount() == 0) {
            drawWrapped(
                CosmosText.tr("scc.obs.nomachines", "No machines in this network yet."),
                bx + 8,
                by + 30,
                bw - 16,
                SccGui.MUTED);
            return;
        }
        List<NBTTagCompound> machines = new ArrayList<NBTTagCompound>();
        for (int i = 0; i < list.tagCount(); i++) {
            machines.add(list.getCompoundTagAt(i));
        }
        Collections.sort(machines, new Comparator<NBTTagCompound>() {

            @Override
            public int compare(NBTTagCompound a, NBTTagCompound b) {
                if (sortMode == 0) {
                    return Integer.compare(stateCount(b, 0), stateCount(a, 0));
                }
                if (sortMode == 1) {
                    return Integer.compare(stateCount(b, 2) + stateCount(b, 1), stateCount(a, 2) + stateCount(a, 1));
                }
                if (sortMode == 2) {
                    return a.getString("g")
                        .compareTo(b.getString("g"));
                }
                return a.getString("l")
                    .compareToIgnoreCase(b.getString("l"));
            }
        });
        int listTop = by + 24;
        int visible = Math.max(1, (bh - 28) / ROW_H);
        int maxScroll = Math.max(0, machines.size() - visible);
        scroll = Math.max(0, Math.min(maxScroll, scroll));
        for (int i = 0; i < visible && i + scroll < machines.size(); i++) {
            NBTTagCompound machine = machines.get(i + scroll);
            int y = listTop + i * ROW_H;
            boolean hover = mouseX >= bx + 2 && mouseX < bx + bw - 2 && mouseY >= y && mouseY < y + ROW_H;
            if (hover) {
                SccGui.rect(bx + 2, y, bx + bw - 2, y + ROW_H, SccGui.ROW_HOVER);
            }
            int[] states = machine.getIntArray("s");
            int work = states.length > 0 ? states[0] : 0;
            int wait = states.length > 1 ? states[1] : 0;
            int block = states.length > 2 ? states[2] : 0;
            int total = Math.max(1, work + wait + block + (states.length > 3 ? states[3] : 0));
            fitted(machine.getString("l"), bx + 6, y + 4, bw - 126, SccGui.TEXT);
            String bar = CosmosText.trf(
                "scc.obs.machine.line",
                "%s - working %s%% - blocked %s%%",
                machine.getString("ls"),
                Integer.valueOf(work * 100 / total),
                Integer.valueOf(block * 100 / total));
            fitted(bar, bx + 6, y + 13, bw - 126, SccGui.MUTED);
            drawStateBar(bx + bw - 110, y + 5, 100, 6, work, wait, block, total);
            if (hover) {
                List<String> tip = new ArrayList<String>();
                tip.add(EnumChatFormatting.GOLD + machine.getString("l"));
                tip.add(EnumChatFormatting.GRAY + machine.getString("ls"));
                tip.add(
                    EnumChatFormatting.AQUA + CosmosText.trf(
                        "scc.obs.st.work",
                        "Working %s (%s)",
                        Integer.valueOf(work),
                        Integer.valueOf(work * 100 / total) + "%"));
                tip.add(
                    EnumChatFormatting.YELLOW + CosmosText.trf(
                        "scc.obs.st.wait",
                        "Waiting %s (%s)",
                        Integer.valueOf(wait),
                        Integer.valueOf(wait * 100 / total) + "%"));
                tip.add(
                    EnumChatFormatting.RED + CosmosText.trf(
                        "scc.obs.st.block",
                        "Blocked %s (%s)",
                        Integer.valueOf(block),
                        Integer.valueOf(block * 100 / total) + "%"));
                pendingTooltip = tip;
            }
        }
        if (machines.size() > visible) {
            String footer = (scroll + 1) + "-" + Math.min(machines.size(), scroll + visible) + " / " + machines.size();
            SccGui.fittedRight(fontRendererObj, footer, bx + bw - 8, by + bh - 12, bw - 16, SccGui.MUTED);
        }
    }

    private static int stateCount(NBTTagCompound machine, int state) {
        int[] states = machine.getIntArray("s");
        return states.length > state ? states[state] : 0;
    }

    private void drawStateBar(int x, int y, int width, int height, int work, int wait, int block, int total) {
        SccGui.rect(x, y, x + width, y + height, SccGui.BAR_BG);
        int w = width * work / total;
        int wa = width * wait / total;
        int b = width * block / total;
        if (w > 0) {
            SccGui.rect(x, y, x + w, y + height, SccGui.GOOD);
        }
        if (wa > 0) {
            SccGui.rect(x + w, y, x + w + wa, y + height, SccGui.WARN);
        }
        if (b > 0) {
            SccGui.rect(x + w + wa, y, x + w + wa + b, y + height, SccGui.BAD);
        }
    }

    private void drawBottlenecks(NBTTagCompound data, int bx, int by, int bw, int bh) {
        NBTTagList groups = data.getTagList("g", 10);
        List<NBTTagCompound> sorted = new ArrayList<NBTTagCompound>();
        for (int i = 0; i < groups.tagCount(); i++) {
            NBTTagCompound group = groups.getCompoundTagAt(i);
            if (group.getInteger("n") > 0) {
                sorted.add(group);
            }
        }
        Collections.sort(sorted, new Comparator<NBTTagCompound>() {

            @Override
            public int compare(NBTTagCompound a, NBTTagCompound b) {
                return Integer.compare(b.getInteger("util"), a.getInteger("util"));
            }
        });
        if (sorted.isEmpty()) {
            drawWrapped(
                CosmosText.tr("scc.obs.nomachines", "No machines in this network yet."),
                bx + 8,
                by + 8,
                bw - 16,
                SccGui.MUTED);
            return;
        }
        int y = by + 8;
        SccGui.fittedText(
            fontRendererObj,
            CosmosText.tr("scc.obs.groups", "Machine types by load"),
            bx + 8,
            y,
            bw - 16,
            SccGui.MUTED);
        y += 14;
        for (int i = 0; i < sorted.size() && i < 7; i++) {
            NBTTagCompound group = sorted.get(i);
            int util = group.getInteger("util");
            fitted(
                CosmosText.trf("scc.obs.g.count", "%s machine(s) of this type", Integer.valueOf(group.getInteger("n")))
                    + " - "
                    + group.getString("l"),
                bx + 8,
                y,
                bw - 16,
                SccGui.TEXT);
            SccGui.rect(bx + 8, y + 11, bx + bw - 8, y + 16, SccGui.BAR_BG);
            SccGui.rect(bx + 8, y + 11, bx + 8 + (bw - 16) * util / 1000, y + 16, SccGui.BAR_FILL);
            SccGui.fittedRight(fontRendererObj, util / 10 + "%", bx + bw - 8, y, 48, SccGui.WARN);
            y += 24;
        }
        y += 6;
        SccGui.fittedText(
            fontRendererObj,
            CosmosText.tr("scc.obs.suggestions", "Suggestions"),
            bx + 8,
            y,
            bw - 16,
            SccGui.MUTED);
        y += 14;
        int[] totals = data.getIntArray("tot");
        int blocked = totals.length > 2 ? totals[2] : 0;
        if (blocked > 0) {
            y = drawWrapped(
                CosmosText.trf("scc.obs.holo.blocked", "%s machine(s) blocked", Integer.valueOf(blocked)),
                bx + 8,
                y,
                bw - 16,
                SccGui.WARN) + 6;
        }
        if (sorted.get(0)
            .getInteger("util") >= 800) {
            y = drawWrapped(
                CosmosText.trf(
                    "scc.obs.s.busy",
                    "%s at %s%% load",
                    sorted.get(0)
                        .getString("l"),
                    Integer.valueOf(
                        sorted.get(0)
                            .getInteger("util") / 10)),
                bx + 8,
                y,
                bw - 16,
                SccGui.TEXT) + 6;
        }
        if (blocked == 0 && sorted.get(0)
            .getInteger("util") < 800) {
            drawWrapped(
                CosmosText.tr("scc.obs.allgood", "No bottlenecks - everything runs smoothly."),
                bx + 8,
                y,
                bw - 16,
                SccGui.GOOD);
        }
    }

    private void drawEnergy(NBTTagCompound data, int bx, int by, int bw, int bh) {
        int tileW = (bw - 20) / 4;
        int y = by + 6;
        long feIn = data.getLong("feIn");
        long feOut = data.getLong("feOut");
        long stored = data.getLong("stored");
        long capacity = data.getLong("capacity");
        drawTile(bx + 4, y, tileW, 40, CosmosText.tr("scc.obs.e.in", "Generation"), feIn + " FE/s", "", SccGui.GOOD);
        drawTile(
            bx + 8 + tileW,
            y,
            tileW,
            40,
            CosmosText.tr("scc.obs.e.out", "Use"),
            feOut + " FE/s",
            "",
            SccGui.ACCENT);
        drawTile(
            bx + 12 + tileW * 2,
            y,
            tileW,
            40,
            CosmosText.tr("scc.obs.e.bal", "Balance"),
            (feIn - feOut) + " FE/s",
            "",
            feIn >= feOut ? SccGui.GOOD : SccGui.BAD);
        drawTile(
            bx + 16 + tileW * 3,
            y,
            tileW,
            40,
            CosmosText.tr("scc.obs.e.fill", "Storage"),
            data.getInteger("fill") + "%",
            stored + " / " + capacity + " FE",
            SccGui.WARN);
        int infoY = y + 52;
        SccGui.fittedText(
            fontRendererObj,
            CosmosText.trf(
                "scc.obs.e.battery",
                "Battery: %s / %s FE",
                String.valueOf(data.getLong("batteryStored")),
                String.valueOf(data.getLong("batteryCapacity"))),
            bx + 8,
            infoY,
            bw - 16,
            SccGui.TEXT);
        infoY += 16;
        SccGui.fittedText(
            fontRendererObj,
            CosmosText.tr("scc.obs.e.top", "Biggest consumers (machines)"),
            bx + 8,
            infoY,
            bw - 16,
            SccGui.MUTED);
        infoY += 14;
        NBTTagList machines = data.getTagList("m", 10);
        if (machines.tagCount() == 0) {
            drawWrapped(
                CosmosText.tr("scc.obs.e.none", "No consumption measured yet."),
                bx + 8,
                infoY,
                bw - 16,
                SccGui.MUTED);
        } else {
            for (int i = 0; i < Math.min(8, machines.tagCount()); i++) {
                NBTTagCompound machine = machines.getCompoundTagAt(i);
                fitted(machine.getString("l"), bx + 8, infoY, bw - 16, SccGui.TEXT);
                infoY += 12;
            }
        }
    }

    private void drawHistory(NBTTagCompound data, int bx, int by, int bw, int bh) {
        int[] values = data.getIntArray(HISTORY_ARRAYS[historySeries]);
        int chartX = bx + 12;
        int chartY = by + 24;
        int chartW = bw - 24;
        int chartH = bh - 46;
        if (values.length == 0) {
            drawWrapped(
                CosmosText.tr("scc.obs.nodata", "Recording has just started."),
                bx + 8,
                chartY,
                bw - 16,
                SccGui.MUTED);
            return;
        }
        int max = 1;
        for (int value : values) {
            max = Math.max(max, value);
        }
        SccGui.rect(chartX, chartY + chartH, chartX + chartW, chartY + chartH + 1, SccGui.BORDER);
        int bars = values.length;
        int gap = 2;
        int barW = Math.max(2, (chartW - gap * (bars - 1)) / bars);
        for (int i = 0; i < bars; i++) {
            int h = Math.max(0, chartH * values[i] / max);
            int x = chartX + i * (barW + gap);
            SccGui.rect(x, chartY + chartH - h, x + barW, chartY + chartH, SccGui.BAR_FILL);
            if (values[i] == max && max > 0) {
                SccGui.rect(x, chartY + chartH - h, x + barW, chartY + chartH - h + 1, 0xFFF2C14E);
            }
        }
        SccGui.fittedText(fontRendererObj, String.valueOf(max), chartX, chartY - 2, chartW, SccGui.MUTED);
        SccGui.fittedText(fontRendererObj, "0", chartX, chartY + chartH + 4, chartW, SccGui.MUTED);
        String info = CosmosText.tr("scc.obs.c." + HISTORY_KEYS[historySeries], HISTORY_KEYS[historySeries]) + " - "
            + values.length
            + " pts";
        SccGui.fittedText(fontRendererObj, info, chartX + 16, chartY - 2, chartW, SccGui.MUTED);
    }

    private void drawMap(NBTTagCompound data, int bx, int by, int bw, int bh, int mouseX, int mouseY) {
        NBTTagList sites = data.getTagList("map", 10);
        if (sites.tagCount() == 0) {
            drawWrapped(
                CosmosText.tr("scc.obs.map.empty", "No network blocks in this dimension."),
                bx + 8,
                by + 8,
                bw - 16,
                SccGui.MUTED);
            return;
        }
        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (int i = 0; i < sites.tagCount(); i++) {
            NBTTagCompound site = sites.getCompoundTagAt(i);
            minX = Math.min(minX, site.getInteger("x"));
            maxX = Math.max(maxX, site.getInteger("x"));
            minZ = Math.min(minZ, site.getInteger("z"));
            maxZ = Math.max(maxZ, site.getInteger("z"));
        }
        int pad = 16;
        int mapX = bx + pad;
        int mapY = by + pad;
        int mapW = bw - pad * 2;
        int mapH = bh - pad * 2 - 14;
        SccGui.inset(mapX, mapY, mapW, mapH);
        int spanX = Math.max(1, maxX - minX);
        int spanZ = Math.max(1, maxZ - minZ);
        for (int i = 0; i < sites.tagCount(); i++) {
            NBTTagCompound site = sites.getCompoundTagAt(i);
            int px = mapX + 4 + (site.getInteger("x") - minX) * (mapW - 8) / spanX;
            int py = mapY + 4 + (site.getInteger("z") - minZ) * (mapH - 8) / spanZ;
            int color = mapColour(site.getString("k"));
            SccGui.rect(px - 2, py - 2, px + 2, py + 2, color);
            if (mouseX >= px - 3 && mouseX <= px + 3 && mouseY >= py - 3 && mouseY <= py + 3) {
                List<String> tip = new ArrayList<String>();
                tip.add(EnumChatFormatting.GOLD + site.getString("n"));
                tip.add(
                    EnumChatFormatting.GRAY + "x "
                        + site.getInteger("x")
                        + " y "
                        + site.getInteger("y")
                        + " z "
                        + site.getInteger("z"));
                pendingTooltip = tip;
            }
        }
        int ly = by + bh - 12;
        SccGui.fittedText(
            fontRendererObj,
            CosmosText.tr("scc.obs.map.hint", "Drag to move, scroll to zoom, click a machine to mark it"),
            bx + 8,
            ly,
            bw - 16,
            SccGui.MUTED);
    }

    private static int mapColour(String kind) {
        String id = kind == null ? "" : kind.toLowerCase(Locale.ROOT);
        if (id.contains("controller")) {
            return SccGui.GOOD;
        }
        if (id.contains("storage")) {
            return SccGui.ACCENT;
        }
        if (id.contains("terminal")) {
            return SccGui.WARN;
        }
        if (id.contains("observatory")) {
            return 0xFFE07BF0;
        }
        if (id.contains("cable")) {
            return SccGui.MUTED;
        }
        return SccGui.TEXT;
    }

    private String time(int ticks) {
        int seconds = ticks / 20;
        if (seconds < 60) {
            return seconds + "s";
        }
        int minutes = seconds / 60;
        if (minutes < 60) {
            return minutes + "m " + seconds % 60 + "s";
        }
        return minutes / 60 + "h " + minutes % 60 + "m";
    }

    private void clipped(String text, int x, int y, int maxWidth, int color) {
        SccGui.clippedText(fontRendererObj, text, x, y, maxWidth, color);
    }

    private void fitted(String text, int x, int y, int maxWidth, int color) {
        SccGui.fittedText(fontRendererObj, text, x, y, maxWidth, color);
    }

    private int drawWrapped(String text, int x, int y, int maxWidth, int color) {
        if (text == null) {
            return y;
        }
        List<String> lines = fontRendererObj.listFormattedStringToWidth(text, Math.max(20, maxWidth));
        for (String line : lines) {
            fontRendererObj.drawString(line, x, y, color);
            y += 10;
        }
        return y;
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        if (drawButtonTooltip(mouseX, mouseY)) {
            return;
        }
        if (pendingTooltip != null && !pendingTooltip.isEmpty()) {
            drawTooltip(pendingTooltip, mouseX, mouseY);
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        if (tab == 1) {
            int wheel = Mouse.getEventDWheel();
            if (wheel != 0) {
                scroll += (wheel > 0 ? -1 : 1);
                NBTTagCompound data = current();
                if (data != null) {
                    int count = data.getTagList("m", 10)
                        .tagCount();
                    int visible = Math.max(1, (ySize - 64 - 28) / ROW_H);
                    scroll = Math.max(0, Math.min(Math.max(0, count - visible), scroll));
                }
            }
        }
    }
}
