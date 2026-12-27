/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Calculator Monitor window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/CalculatorMonitorScreen.java and client/screen/SccContainerScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.CalculatorMonitorReport;
import io.github.miguelsilvaporto.sccport.terminal.CalculatorMonitorState;
import io.github.miguelsilvaporto.sccport.terminal.ContainerCalculatorMonitor;
import io.github.miguelsilvaporto.sccport.terminal.MonitorTerminalText;
import io.github.miguelsilvaporto.sccport.terminal.network.CraftingTerminalNetwork;

/** Client window of the Calculator Monitor: list of calculators with load, tooltips and report. */
@SideOnly(Side.CLIENT)
public class GuiCalculatorMonitor extends SccContainerScreen<ContainerCalculatorMonitor> {

    private static final int LIST_Y = 30;
    private static final int ROW_H = 18;
    private static final int ROWS = 9;
    private static final int LIST_H = 162;

    private static final class Row {

        final CalculatorMonitorReport.Entry entry;
        final ItemStack icon;
        final String name;

        Row(CalculatorMonitorReport.Entry entry, ItemStack icon, String name) {
            this.entry = entry;
            this.icon = icon;
            this.name = name;
        }
    }

    private final ContainerCalculatorMonitor monitorContainer;
    private final List<Row> rows = new ArrayList<Row>();
    private String parsed = "\u0000";
    private int scroll;
    private SccButton reportButton;

    public GuiCalculatorMonitor(EntityPlayer player, World world, int x, int y, int z, int side) {
        this(new ContainerCalculatorMonitor(player, world, x, y, z, side));
    }

    public GuiCalculatorMonitor(ContainerCalculatorMonitor container) {
        super(container);
        this.monitorContainer = container;
        this.xSize = 230;
        this.ySize = 250;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    protected String windowTitle() {
        return MonitorTerminalText.translate("scc.gui.monitor.title", "Calculator Monitor");
    }

    @Override
    protected int frameRgb() {
        return SccGui.ACCENT & 0xFFFFFF;
    }

    @Override
    public void initGui() {
        super.initGui();
        clearButtons();
        reportButton = new SccButton(
            MonitorTerminalText.translate("scc.gui.monitor.report", "Network report"),
            new Runnable() {

                @Override
                public void run() {
                    CraftingTerminalNetwork.requestMonitorReport(
                        monitorContainer.getX(),
                        monitorContainer.getY(),
                        monitorContainer.getZ(),
                        monitorContainer.getSide());
                }
            });
        reportButton.bounds(guiLeft + xSize - 116, guiTop + 2, 96, 12)
            .icon("chart")
            .tipLines(
                Collections.singletonList(
                    EnumChatFormatting.GRAY + MonitorTerminalText.translate(
                        "scc.gui.monitor.report.tip",
                        "What is attached to this network.")));
        addButton(reportButton);
    }

    private CalculatorMonitorState monitorState() {
        return monitorContainer.monitorState();
    }

    private void refresh() {
        CalculatorMonitorState state = monitorState();
        String report = state == null ? "" : state.report();
        if (report.equals(parsed)) {
            return;
        }
        parsed = report;
        rows.clear();
        for (CalculatorMonitorReport.Entry entry : CalculatorMonitorReport.parse(report)) {
            Block block = resolveBlock(entry.block());
            ItemStack icon = block == null ? null : new ItemStack(block, 1, 0);
            String name = block == null ? entry.block() : block.getLocalizedName();
            rows.add(new Row(entry, icon, name));
        }
        scroll = Math.max(0, Math.min(scroll, Math.max(0, rows.size() - ROWS)));
    }

    private static Block resolveBlock(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        try {
            Object value = Block.blockRegistry.getObject(name);
            return value instanceof Block ? (Block) value : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        SccGui.panel(guiLeft, guiTop, xSize, ySize, SccGui.BG);
        SccGui.header(guiLeft + 1, guiTop + 1, xSize - 2, 14);
        SccGui.inset(guiLeft + 5, guiTop + LIST_Y - 2, xSize - 10, 165);
        refresh();
        if (fontRendererObj == null) {
            return;
        }
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        if (rows.isEmpty()) {
            StarFx.emptyState(
                fontRendererObj,
                guiLeft + 6,
                guiTop + LIST_Y - 4,
                xSize - 12,
                LIST_H,
                MonitorTerminalText.translate("scc.gui.monitor.empty", "No calculator on the network."),
                SccGui.ACCENT & 0xFFFFFF);
        } else {
            int busy = 0;
            for (Row row : rows) {
                if ("busy".equals(row.entry.status())) {
                    busy++;
                }
            }
            int dot = (busy > 0 ? SccGui.GOOD : SccGui.MUTED) & 0xFFFFFF;
            StarFx.disc(guiLeft + 8, guiTop + 20, 2, 0xFF000000 | dot);
            if (busy > 0) {
                StarFx.glow(guiLeft + 8, guiTop + 20, 5, dot, 0.35F);
            }
            fontRendererObj.drawString(
                MonitorTerminalText.translate(
                    "scc.gui.monitor.summary",
                    "%s calculators, %s busy",
                    Integer.valueOf(rows.size()),
                    Integer.valueOf(busy)),
                guiLeft + 18,
                guiTop + 18,
                SccGui.MUTED,
                false);
            for (int i = 0; i < ROWS; i++) {
                int index = scroll + i;
                if (index >= rows.size()) {
                    break;
                }
                drawRow(rows.get(index), i);
            }
            if (rows.size() > ROWS) {
                SccGui.verticalScrollbar(
                    guiLeft + xSize - 8,
                    guiTop + LIST_Y,
                    LIST_H,
                    rows.size(),
                    1,
                    ROWS,
                    scroll);
            }
        }
        SccGui.section(guiLeft + 6, guiTop + LIST_Y + LIST_H + 6 - 7, guiLeft + xSize - 10, frameRgb());
        fontRendererObj.drawString(
            MonitorTerminalText.translate("scc.gui.monitor.clean", "Nothing unusual about this network."),
            guiLeft + 10,
            guiTop + LIST_Y + LIST_H + 9,
            SccGui.MUTED,
            false);
    }

    private void drawRow(Row row, int displayedRow) {
        int rowY = guiTop + LIST_Y + displayedRow * ROW_H;
        if (displayedRow % 2 == 1) {
            SccGui.rect(guiLeft + 6, rowY, guiLeft + xSize - 10, rowY + ROW_H - 1, SccGui.ROW_ALT);
        }
        int statusColor = colorOf(row.entry.status());
        StarFx.disc(guiLeft + 7, rowY + 6, 2, 0xFF000000 | (statusColor & 0xFFFFFF));
        if ("busy".equals(row.entry.status())) {
            StarFx.glow(guiLeft + 7, rowY + 6, 5, statusColor & 0xFFFFFF, 0.35F);
        }
        if (row.icon != null && row.icon.getItem() != null) {
            drawItemIcon(row.icon, guiLeft + 14, rowY);
        }
        int nameColor = "cold".equals(row.entry.status()) ? SccGui.MUTED : SccGui.TEXT;
        String load = row.entry.load() + "%";
        int percentRight = guiLeft + xSize - 14;
        int percentX = percentRight - fontRendererObj.getStringWidth(load);
        int barX = guiLeft + 152;
        int nameWidth = Math.max(20, barX - (guiLeft + 32) - 4);
        SccGui.clippedText(fontRendererObj, row.name, guiLeft + 32, rowY + 5, nameWidth, nameColor);
        StarFx.glassBar(
            barX,
            rowY + 4,
            36,
            9,
            Math.max(0, Math.min(100, row.entry.load())) / 100.0F,
            loadColor(row.entry.load()) & 0xFFFFFF);
        fontRendererObj.drawString(load, percentX, rowY + 5, SccGui.MUTED, false);
    }

    private void drawItemIcon(ItemStack stack, int x, int y) {
        if (stack == null || stack.getItem() == null || itemRender == null) {
            return;
        }
        RenderHelper.enableGUIStandardItemLighting();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
        this.zLevel = 200.0F;
        itemRender.zLevel = 200.0F;
        itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x, y);
        itemRender.zLevel = 0.0F;
        this.zLevel = 0.0F;
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static int colorOf(String status) {
        if ("busy".equals(status)) {
            return SccGui.GOOD;
        }
        if ("nomachine".equals(status)) {
            return SccGui.BAD;
        }
        if ("cold".equals(status)) {
            return SccGui.BORDER;
        }
        return SccGui.WARN;
    }

    private static int loadColor(int load) {
        if (load >= 80) {
            return SccGui.BAD;
        }
        return load >= 40 ? SccGui.WARN : SccGui.GOOD;
    }

    private int rowAt(double mouseX, double mouseY) {
        if (mouseX < guiLeft + 6 || mouseX >= guiLeft + xSize - 10) {
            return -1;
        }
        int local = (int) (mouseY - (guiTop + LIST_Y));
        if (local < 0 || local >= LIST_H) {
            return -1;
        }
        int index = scroll + local / ROW_H;
        return index >= 0 && index < rows.size() ? index : -1;
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        if (drawButtonTooltip(mouseX, mouseY)) {
            return;
        }
        int index = rowAt(mouseX, mouseY);
        if (index < 0) {
            return;
        }
        Row row = rows.get(index);
        List<String> lines = new ArrayList<String>(6);
        lines.add(EnumChatFormatting.WHITE + row.name);
        lines.add(
            EnumChatFormatting.GRAY + MonitorTerminalText.translate(
                "scc.gui.monitor.status." + row.entry.status(),
                row.entry.status()));
        lines.add(
            EnumChatFormatting.GRAY + MonitorTerminalText.translate(
                "scc.gui.monitor.load",
                "Load over the last minute: %s%%",
                Integer.valueOf(row.entry.load())));
        if (row.entry.capacity() > 0) {
            lines.add(
                EnumChatFormatting.GRAY + MonitorTerminalText.translate(
                    "scc.gui.monitor.slots",
                    "Slots in use: %s of %s",
                    Integer.valueOf(row.entry.busySlots()),
                    Integer.valueOf(row.entry.capacity())));
        }
        String tier = MonitorTerminalText.translate("scc.tier." + row.entry.tier(), row.entry.tier());
        lines.add(EnumChatFormatting.GRAY + MonitorTerminalText.translate("scc.gui.monitor.tier", "Tier: %s", tier));
        lines.add(
            EnumChatFormatting.DARK_GRAY + MonitorTerminalText.translate(
                "scc.gui.monitor.where",
                "Location: %s",
                row.entry.where()));
        drawTooltip(lines, mouseX, mouseY);
    }

    @Override
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            int mouseX = Mouse.getEventX() * this.width / this.mc.displayWidth;
            int mouseY = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
            if (mouseX >= guiLeft && mouseX < guiLeft + xSize && mouseY >= guiTop + LIST_Y
                && mouseY < guiTop + LIST_Y + LIST_H) {
                int max = Math.max(0, rows.size() - ROWS);
                scroll = Math.max(0, Math.min(max, scroll + (wheel > 0 ? -1 : 1)));
            }
        }
        super.handleMouseInput();
    }
}
