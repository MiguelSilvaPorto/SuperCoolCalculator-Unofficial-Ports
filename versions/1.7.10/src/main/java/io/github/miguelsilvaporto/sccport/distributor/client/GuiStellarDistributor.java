/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Window of the Stellar Distributor, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX)
 * StellarDistributorScreen. 176 x 222 px, four module slots, stage, status line, list and rail.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.distributor.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ItemUnderMouse;
import io.github.miguelsilvaporto.sccport.distributor.BlockStellarDistributor;
import io.github.miguelsilvaporto.sccport.distributor.DistributorConfig;
import io.github.miguelsilvaporto.sccport.distributor.DistributorContainer;
import io.github.miguelsilvaporto.sccport.distributor.DistributorItems;
import io.github.miguelsilvaporto.sccport.distributor.DistributorNetwork;
import io.github.miguelsilvaporto.sccport.distributor.DistributorPos;
import io.github.miguelsilvaporto.sccport.distributor.DistributorRow;
import io.github.miguelsilvaporto.sccport.distributor.DistributorText;
import io.github.miguelsilvaporto.sccport.distributor.TileEntityStellarDistributor;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.TierItems;

@SideOnly(Side.CLIENT)
public final class GuiStellarDistributor extends SccContainerScreen<DistributorContainer> implements ItemUnderMouse {

    private static final int STAGE_X = 88;
    private static final int STAGE_Y = 18;
    private static final int STAGE_W = 81;
    private static final int STAGE_H = 44;
    private static final int STATUS_Y = 66;
    private static final int COUNTS_Y = 80;
    private static final int LIST_X = 8;
    private static final int LIST_Y = 94;
    private static final int LIST_W = 158;
    private static final int LIST_H = 42;
    private static final int ROW_H = 10;
    private static final int ROWS = 4;

    private final TileEntityStellarDistributor tile;
    private final DistributorContainer distributorContainer;
    private int scroll;
    private int hoveredRow = -1;
    private DistributorPos rulePos;
    private SccButton modeButton;
    private SccButton batteriesButton;
    private SccButton reserveButton;
    private SccButton rangeButton;
    private SccButton linksButton;
    private SccButton clearButton;
    private SccButton classButton;
    private boolean buttonsBuilt;

    public GuiStellarDistributor(DistributorContainer container, InventoryPlayer inventory) {
        super(container);
        this.distributorContainer = container;
        this.tile = container == null ? null : container.tile();
        this.xSize = DistributorContainer.WIDTH;
        this.ySize = DistributorContainer.HEIGHT;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    @Override
    protected boolean hasRail() {
        return true;
    }

    @Override
    protected String windowKey() {
        return "stellar_distributor";
    }

    @Override
    protected String windowTitle() {
        return DistributorText.tr("scc.gui.distributor.title");
    }

    @Override
    protected int frameRgb() {
        return tile == null ? SccGui.ACCENT & 0xFFFFFF
            : tile.tier()
                .color() & 0xFFFFFF;
    }

    @Override
    protected String frameBadge() {
        if (tile == null) {
            return null;
        }
        return DistributorText.tr(
            "scc.tier." + tile.tier()
                .id());
    }

    @Override
    public void initGui() {
        super.initGui();
        if (tile != null) {
            DistributorClientState.open(tile);
        }
        scroll = 0;
        hoveredRow = -1;
        rulePos = null;
        buttonsBuilt = false;
        buildRail();
    }

    @Override
    public void onGuiClosed() {
        DistributorClientState.close(tile);
        super.onGuiClosed();
    }

    private void buildRail() {
        clearRail();
        modeButton = rail(new SccButton("", new Runnable() {

            @Override
            public void run() {
                send(DistributorContainer.ACTION_MODE, 0, 0);
            }
        }).icon("area"));
        batteriesButton = rail(new SccButton("", new Runnable() {

            @Override
            public void run() {
                send(DistributorContainer.ACTION_BATTERIES, 0, 0);
            }
        }).icon("battery"));
        reserveButton = rail(new SccButton("", new Runnable() {

            @Override
            public void run() {
                send(DistributorContainer.ACTION_RESERVE, 0, 0);
            }
        }).icon("lock"));
        railGap();
        rangeButton = rail(new SccButton("", new Runnable() {

            @Override
            public void run() {
                if (tile != null) {
                    SccButton.clickSound();
                    DistributorClientState.togglePinnedRange(tile);
                }
            }
        }).icon("eye"));
        linksButton = rail(new SccButton("", new Runnable() {

            @Override
            public void run() {
                if (tile != null) {
                    SccButton.clickSound();
                    DistributorClientState.togglePinnedLinks(tile);
                }
            }
        }).icon("beams"));
        clearButton = rail(new SccButton("", new Runnable() {

            @Override
            public void run() {
                if (tile != null) {
                    send(
                        tile.linkedMode() ? DistributorContainer.ACTION_CLEAR_LINKS
                            : DistributorContainer.ACTION_CLEAR_EXCLUDED,
                        0,
                        0);
                }
            }
        }).icon("trash"));
        classButton = rail(new SccButton("", new Runnable() {

            @Override
            public void run() {
                clickClassRule();
            }
        }).glyph("category"));
        buttonsBuilt = true;
    }

    private void send(int action, int a, int b) {
        if (tile == null) {
            return;
        }
        DistributorNetwork.sendAction(tile.xCoord, tile.yCoord, tile.zCoord, action, a, b);
    }

    private void clickClassRule() {
        if (tile == null || rulePos == null) {
            return;
        }
        List<DistributorRow> rows = tile.shown();
        int index = -1;
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i)
                .pos()
                .equals(rulePos)) {
                index = i;
                break;
            }
        }
        if (index < 0) {
            return;
        }
        DistributorRow row = rows.get(index);
        boolean mod = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
        send(mod ? DistributorContainer.ACTION_RULE_MOD : DistributorContainer.ACTION_RULE_BLOCK, index, row.check);
    }

    private void syncButtons() {
        if (!buttonsBuilt || tile == null) {
            return;
        }
        boolean linked = tile.linkedMode();
        if (modeButton != null) {
            modeButton.icon(linked ? "link" : "area", linked);
            modeButton.selected(linked);
            List<String> lines = new ArrayList<String>();
            lines.add(EnumChatFormatting.WHITE + DistributorText.tr("scc.gui.distributor.mode.title"));
            lines.add(
                EnumChatFormatting.AQUA
                    + DistributorText.tr(linked ? "scc.gui.distributor.mode.linked" : "scc.gui.distributor.mode.area"));
            lines.add(
                EnumChatFormatting.GRAY + DistributorText
                    .tr(linked ? "scc.gui.distributor.mode.linked.tip" : "scc.gui.distributor.mode.area.tip"));
            modeButton.tipLines(lines);
        }
        if (batteriesButton != null) {
            boolean on = tile.includeBatteries();
            batteriesButton.icon("battery", on);
            batteriesButton.selected(on);
            List<String> lines = new ArrayList<String>();
            lines.add(EnumChatFormatting.WHITE + DistributorText.tr("scc.gui.distributor.batteries"));
            lines.add(
                (on ? EnumChatFormatting.GREEN : EnumChatFormatting.GRAY)
                    + DistributorText.tr(on ? "scc.gui.distributor.on" : "scc.gui.distributor.off"));
            lines.add(EnumChatFormatting.GRAY + DistributorText.tr("scc.gui.distributor.batteries.tip"));
            batteriesButton.tipLines(lines);
        }
        if (reserveButton != null) {
            int reserve = tile.reserve();
            reserveButton.icon("lock", reserve > 0);
            reserveButton.selected(reserve > 0);
            List<String> lines = new ArrayList<String>();
            lines.add(EnumChatFormatting.WHITE + DistributorText.tr("scc.gui.distributor.reserve"));
            lines.add(
                EnumChatFormatting.AQUA
                    + (reserve > 0 ? DistributorText.tr("scc.gui.distributor.reserve.on", Integer.valueOf(reserve))
                        : DistributorText.tr("scc.gui.distributor.off")));
            lines.add(EnumChatFormatting.GRAY + DistributorText.tr("scc.gui.distributor.reserve.tip"));
            reserveButton.tipLines(lines);
        }
        if (rangeButton != null) {
            boolean pinned = DistributorClientState.pinnedRange(tile);
            rangeButton.icon("eye", pinned);
            rangeButton.selected(pinned);
            List<String> lines = new ArrayList<String>();
            lines.add(EnumChatFormatting.WHITE + DistributorText.tr("scc.gui.distributor.show"));
            lines.add(
                EnumChatFormatting.AQUA
                    + DistributorText.tr(pinned ? "scc.gui.distributor.on" : "scc.gui.distributor.off"));
            lines.add(EnumChatFormatting.GRAY + DistributorText.tr("scc.gui.distributor.show.tip"));
            rangeButton.tipLines(lines);
        }
        if (linksButton != null) {
            boolean pinned = DistributorClientState.pinnedLinks(tile);
            linksButton.icon("beams", pinned);
            linksButton.selected(pinned);
            List<String> lines = new ArrayList<String>();
            lines.add(EnumChatFormatting.WHITE + DistributorText.tr("scc.gui.distributor.links"));
            lines.add(
                EnumChatFormatting.AQUA
                    + DistributorText.tr(pinned ? "scc.gui.distributor.on" : "scc.gui.distributor.off"));
            lines.add(EnumChatFormatting.GRAY + DistributorText.tr("scc.gui.distributor.links.tip"));
            linksButton.tipLines(lines);
        }
        if (clearButton != null) {
            int count = linked ? tile.linkCount() : tile.excludedCount();
            clearButton.icon("trash", count > 0);
            clearButton.active(count > 0);
            List<String> lines = new ArrayList<String>();
            lines.add(
                EnumChatFormatting.WHITE
                    + DistributorText.tr(linked ? "scc.gui.distributor.clear" : "scc.gui.distributor.clear.excluded"));
            lines.add(
                EnumChatFormatting.GRAY + DistributorText.tr(
                    linked ? "scc.gui.distributor.clear.tip" : "scc.gui.distributor.clear.excluded.tip",
                    Integer.valueOf(count)));
            clearButton.tipLines(lines);
        }
        if (classButton != null) {
            DistributorRow selected = null;
            if (rulePos != null) {
                for (DistributorRow each : tile.shown()) {
                    if (each.pos()
                        .equals(rulePos)) {
                        selected = each;
                        break;
                    }
                }
            }
            boolean hasRow = selected != null;
            classButton.active(hasRow);
            List<String> lines = new ArrayList<String>();
            lines.add(EnumChatFormatting.WHITE + DistributorText.tr("scc.gui.distributor.classify"));
            if (hasRow) {
                DistributorRow row = selected;
                String blockKey = "block:" + row.blockName + ":" + row.meta;
                String mod = modOf(row.blockName);
                lines.add(
                    EnumChatFormatting.AQUA + DistributorText.tr("scc.gui.distributor.classify.block")
                        + ": "
                        + DistributorText.ruleName(DistributorConfig.currentBlockRuleText(blockKey)));
                if (!mod.isEmpty()) {
                    lines.add(
                        EnumChatFormatting.AQUA + DistributorText.tr("scc.gui.distributor.classify.mod")
                            + ": "
                            + DistributorText.ruleName(DistributorConfig.currentModRuleText(mod)));
                }
            } else {
                lines.add(EnumChatFormatting.GRAY + DistributorText.tr("scc.gui.distributor.classify.hover"));
            }
            lines.add(EnumChatFormatting.GRAY + DistributorText.tr("scc.gui.distributor.classify.tip"));
            classButton.tipLines(lines);
        }
    }

    private static String modOf(String blockName) {
        if (blockName == null) {
            return "";
        }
        int split = blockName.indexOf(':');
        if (split <= 0) {
            return "";
        }
        String mod = blockName.substring(0, split);
        return "minecraft".equals(mod) ? "" : mod;
    }

    private String rangeText() {
        if (tile == null) {
            return "";
        }
        int range = tile.range();
        if (range == -2) {
            return DistributorText.tr("scc.gui.distributor.range.everywhere");
        }
        if (range == -1) {
            return DistributorText.tr("scc.gui.distributor.range.dimension");
        }
        return DistributorText.tr("scc.gui.distributor.range.blocks", Integer.valueOf(range));
    }

    private String statusText() {
        if (tile == null) {
            return "";
        }
        int state = tile.state();
        if (state == DistributorRow.STATE_WORKING) {
            return DistributorText.tr(
                "scc.gui.distributor.state.working",
                Long.valueOf(tile.deliveredPerTick()),
                Long.valueOf(tile.drawnPerTick()));
        }
        if (state == DistributorRow.STATE_OFFLINE) {
            return DistributorText.tr("scc.gui.distributor.state.offline");
        }
        if (state == DistributorRow.STATE_RESERVE) {
            return DistributorText.tr("scc.gui.distributor.state.reserve", Integer.valueOf(tile.reserve()));
        }
        if (state == DistributorRow.STATE_NO_POWER) {
            return DistributorText.tr("scc.gui.distributor.state.nopower");
        }
        if (state == DistributorRow.STATE_NO_MODULE) {
            return DistributorText.tr("scc.gui.distributor.state.nomodule");
        }
        if (state == DistributorRow.STATE_NO_TARGETS) {
            return DistributorText.tr("scc.gui.distributor.state.notargets");
        }
        return DistributorText.tr("scc.gui.distributor.state.idle");
    }

    private String countsText() {
        if (tile == null) {
            return "";
        }
        if (tile.overLimit()) {
            return DistributorText.tr(
                "scc.gui.distributor.counts.limit",
                Integer.valueOf(tile.feTargets()),
                Integer.valueOf(tile.maxTargets()));
        }
        return DistributorText.tr(
            "scc.gui.distributor.counts",
            Integer.valueOf(tile.feTargets()),
            Integer.valueOf(tile.sourceCount()),
            Integer.valueOf(tile.playersCharged()));
    }

    private static int stateColor(int state) {
        switch (state) {
            case DistributorRow.STATE_WORKING:
                return SccGui.GOOD;
            case DistributorRow.STATE_IDLE:
                return SccGui.ACCENT;
            case DistributorRow.STATE_RESERVE:
                return SccGui.WARN;
            case DistributorRow.STATE_NO_MODULE:
            case DistributorRow.STATE_NO_TARGETS:
                return SccGui.MUTED;
            default:
                return SccGui.BAD;
        }
    }

    private static int statusColor(int status) {
        switch (status) {
            case DistributorRow.ST_SUPPLIED:
                return SccGui.GOOD;
            case DistributorRow.ST_FULL:
                return SccGui.ACCENT;
            case DistributorRow.ST_BATTERY:
            case DistributorRow.ST_LIMIT:
            case DistributorRow.ST_SOURCE:
                return SccGui.WARN;
            case DistributorRow.ST_EXCLUDED:
                return SccGui.MUTED;
            default:
                return SccGui.BAD;
        }
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        if (tile == null) {
            return;
        }
        int left = guiLeft;
        int top = guiTop;
        SccGui.panel(left, top, xSize, ySize, SccGui.BG);
        SccGui.header(left + 1, top + 1, xSize - 2, 14);
        for (int i = 0; i < TileEntityStellarDistributor.SLOTS; i++) {
            SccGui.slotsAround(left + DistributorContainer.SLOT_X[i], top + DistributorContainer.SLOT_Y, 1, 1);
        }
        SccGui.slotsAround(left + 8, top + DistributorContainer.INV_Y, 9, 3);
        SccGui.slotsAround(left + 8, top + DistributorContainer.HOTBAR_Y, 9, 1);
        drawGhostModules();
        text().text(rangeText(), 8, 46, 76, SccGui.ACCENT);
        drawStage(left, top);
        drawStatus(left, top);
        drawList(left, top, mouseX, mouseY);
        updateHover(mouseX, mouseY);
        syncButtons();
    }

    private void drawGhostModules() {
        ItemStack[] ghosts = { new ItemStack(TierItems.RANGE_UPGRADE, 1), new ItemStack(DistributorItems.FE_MODULE, 1),
            new ItemStack(DistributorItems.SOURCE_MODULE, 1), new ItemStack(DistributorItems.CHARGING_MODULE, 1) };
        RenderHelper.enableGUIStandardItemLighting();
        try {
            GL11.glEnable(GL11.GL_BLEND);
            for (int i = 0; i < ghosts.length; i++) {
                Slot slot = distributorContainer != null && i < distributorContainer.inventorySlots.size()
                    ? (Slot) distributorContainer.inventorySlots.get(i)
                    : null;
                if (slot != null && slot.getHasStack()) {
                    continue;
                }
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 0.22F);
                itemRender.renderItemAndEffectIntoGUI(
                    fontRendererObj,
                    mc.getTextureManager(),
                    ghosts[i],
                    guiLeft + DistributorContainer.SLOT_X[i] + 1,
                    guiTop + DistributorContainer.SLOT_Y + 1);
            }
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private void drawStage(int left, int top) {
        int sx = left + STAGE_X;
        int sy = top + STAGE_Y;
        int rgb = tile.tier()
            .color() & 0xFFFFFF;
        StarFx.stage(sx, sy, STAGE_W, STAGE_H, rgb, ((long) left * 73856093L) ^ ((long) top * 19349663L));
        int cx = sx + 18;
        int cy = sy + STAGE_H / 2;
        float time = StarFx.time();
        boolean working = tile.state() == DistributorRow.STATE_WORKING;
        StarFx.glow(cx, cy, 14, rgb, working ? 0.95F : 0.45F);
        StarFx.disc(cx, cy, 9, 0xC0000000 | SccGui.BG);
        StarFx.ring(cx, cy, 9, StarFx.argb(rgb, 0.65F));
        if (working) {
            StarFx.arc(cx, cy, 10, time * 0.02F % 1.0F, time * 0.02F % 1.0F + 0.3F, rgb, 0.9F);
        }
        List<DistributorRow> rows = tile.shown();
        int shown = Math.min(5, rows.size());
        RenderHelper.enableGUIStandardItemLighting();
        try {
            GL11.glEnable(GL11.GL_BLEND);
            for (int i = 0; i < shown; i++) {
                DistributorRow row = rows.get(i);
                double angle = -1.0D + (i + 0.5D) * 2.0D / Math.max(1, shown);
                int px = sx + 50 + (int) Math.round(Math.cos(angle * 1.1D) * 8.0D);
                int py = cy + (int) Math.round(angle * 12.0D);
                drawStageLine(cx, cy, px, py, statusColor(row.status));
                int color = statusColor(row.status);
                SccGui.rect(px - 2, py - 2, px + 2, py + 2, color);
                ItemStack icon = DistributorIcons.stack(row.blockName, row.meta);
                drawScaledItem(icon, px + 2, py - 5, 0.5F, 1.0F);
            }
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
        if (rows.size() > 5) {
            fontRendererObj.drawString("+" + (rows.size() - 5), sx + STAGE_W - 15, sy + STAGE_H - 10, SccGui.MUTED);
        }
    }

    private static void drawStageLine(int x1, int y1, int x2, int y2, int color) {
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        if (steps <= 0) {
            return;
        }
        int rgb = color & 0xFFFFFF | 0x99000000;
        for (int i = 0; i <= steps; i += 2) {
            int x = x1 + (x2 - x1) * i / steps;
            int y = y1 + (y2 - y1) * i / steps;
            SccGui.rect(x, y, x + 1, y + 1, rgb);
        }
    }

    @Override
    public ItemStack itemUnderMouse(int mouseX, int mouseY) {
        if (tile == null) {
            return null;
        }
        int row = rowAt(mouseX, mouseY);
        int index = scroll + row;
        if (row >= 0 && index >= 0
            && index < tile.shown()
                .size()) {
            DistributorRow entry = tile.shown()
                .get(index);
            ItemStack icon = DistributorIcons.stack(entry.blockName, entry.meta);
            return icon != null && icon.getItem() != null ? icon : null;
        }
        if (mouseX >= guiLeft + STAGE_X && mouseX < guiLeft + STAGE_X + STAGE_W
            && mouseY >= guiTop + STAGE_Y
            && mouseY < guiTop + STAGE_Y + STAGE_H) {
            List<DistributorRow> rows = tile.shown();
            if (!rows.isEmpty()) {
                DistributorRow first = rows.get(0);
                ItemStack icon = DistributorIcons.stack(first.blockName, first.meta);
                return icon != null && icon.getItem() != null ? icon : null;
            }
        }
        return null;
    }

    private void drawStatus(int left, int top) {
        int y = top + STATUS_Y;
        int color = stateColor(tile.state());
        SccGui.rect(left + 8, y + 2, left + 13, y + 7, color);
        text().text(statusText(), 16, y, xSize - 22, SccGui.TEXT);
        text().text(countsText(), 8, top + COUNTS_Y, xSize - 16, SccGui.MUTED);
    }

    private void drawList(int left, int top, int mouseX, int mouseY) {
        int lx = left + LIST_X;
        int ly = top + LIST_Y;
        SccGui.inset(left + 6, ly - 3, LIST_W + 6, LIST_H + 6);
        List<DistributorRow> rows = tile.shown();
        if (rows.isEmpty()) {
            String key = tile.linkedMode() ? "scc.gui.distributor.list.emptylinked" : "scc.gui.distributor.list.empty";
            drawWrapped(DistributorText.tr(key), lx + 2, ly + 6, LIST_W - 6, SccGui.MUTED);
        } else {
            int maxScroll = Math.max(0, rows.size() - ROWS);
            if (scroll > maxScroll) {
                scroll = maxScroll;
            }
            RenderHelper.enableGUIStandardItemLighting();
            try {
                GL11.glEnable(GL11.GL_BLEND);
                for (int i = 0; i < ROWS; i++) {
                    int index = scroll + i;
                    if (index >= rows.size()) {
                        break;
                    }
                    DistributorRow row = rows.get(index);
                    int ry = ly + i * ROW_H;
                    if (mouseX >= lx && mouseX < lx + LIST_W && mouseY >= ry && mouseY < ry + ROW_H) {
                        SccGui.rect(lx - 1, ry, lx + LIST_W, ry + ROW_H - 1, SccGui.ROW_HOVER);
                    }
                    ItemStack icon = DistributorIcons.stack(row.blockName, row.meta);
                    drawScaledItem(icon, lx, ry, 0.625F, 1.0F);
                    String name = blockName(row);
                    String status = DistributorText.tr("scc.gui.distributor.st." + row.status);
                    FontRenderer font = fontRendererObj;
                    int statusWidth = font.getStringWidth(status);
                    boolean hasButton = row.linkedRow || row.canToggleExclude();
                    int buttonWidth = hasButton ? 10 : 0;
                    int nameWidth = LIST_W - 14 - buttonWidth - statusWidth - 4;
                    text().text(name, lx + 13, ry + 1, Math.max(8, nameWidth), SccGui.TEXT);
                    font.drawStringWithShadow(
                        status,
                        lx + LIST_W - buttonWidth - statusWidth - 1,
                        ry + 1,
                        statusColor(row.status));
                    if (hasButton) {
                        int bx = lx + LIST_W - 10;
                        SccGui.rect(bx, ry + 1, bx + 9, ry + 9, SccGui.ROW_BTN);
                        boolean plus = !row.linkedRow && row.status == DistributorRow.ST_EXCLUDED;
                        String glyph = plus ? "plus" : "cross";
                        SccGui.glyph(
                            glyph,
                            bx + 1,
                            ry + 2,
                            7,
                            7,
                            mouseX >= bx && mouseX < bx + 9 && mouseY >= ry + 1 && mouseY < ry + 9 ? SccGui.BAD_HOVER
                                : SccGui.TEXT);
                    }
                }
            } finally {
                RenderHelper.disableStandardItemLighting();
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            }
            if (maxScroll > 0) {
                int trackX = left + LIST_X + LIST_W + 3;
                int trackY = ly;
                int trackH = ROWS * ROW_H - 2;
                SccGui.rect(trackX, trackY, trackX + 2, trackY + trackH, SccGui.SCROLL_TRACK);
                int thumbH = Math.max(6, trackH * ROWS / rows.size());
                int thumbY = trackY + (trackH - thumbH) * scroll / maxScroll;
                SccGui.rect(trackX, thumbY, trackX + 2, thumbY + thumbH, SccGui.SCROLL_THUMB);
            }
        }
    }

    private static String blockName(DistributorRow row) {
        if (row == null) {
            return "";
        }
        if ("minecraft:air".equals(row.blockName)) {
            return DistributorText.tr("scc.gui.distributor.notloaded");
        }
        try {
            Object object = Block.blockRegistry.getObject(row.blockName);
            if (object instanceof Block) {
                return ((Block) object).getLocalizedName();
            }
        } catch (Throwable ignored) {
            // fall through
        }
        return row.blockName;
    }

    private void drawScaledItem(ItemStack stack, int x, int y, float scale, float alpha) {
        if (stack == null) {
            return;
        }
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0.0F);
        GL11.glScalef(scale, scale, 1.0F);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, alpha);
        itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, 0, 0);
        GL11.glPopMatrix();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void drawWrapped(String text, int x, int y, int width, int color) {
        if (text == null) {
            return;
        }
        @SuppressWarnings("unchecked")
        List<String> lines = fontRendererObj.listFormattedStringToWidth(text, Math.max(20, width));
        int lineY = y;
        for (int i = 0; i < lines.size() && i < 3; i++) {
            fontRendererObj.drawString(lines.get(i), x, lineY, color);
            lineY += 10;
        }
    }

    private void updateHover(int mouseX, int mouseY) {
        hoveredRow = rowAt(mouseX, mouseY);
        if (hoveredRow >= 0 && hoveredRow < tile.shown()
            .size()) {
            rulePos = tile.shown()
                .get(hoveredRow)
                .pos();
        }
    }

    private int rowAt(int mouseX, int mouseY) {
        if (tile == null) {
            return -1;
        }
        int lx = guiLeft + LIST_X;
        int ly = guiTop + LIST_Y;
        if (mouseX < lx || mouseX >= lx + LIST_W || mouseY < ly || mouseY >= ly + ROWS * ROW_H) {
            return -1;
        }
        int index = scroll + (mouseY - ly) / ROW_H;
        return index >= 0 && index < tile.shown()
            .size() ? index : -1;
    }

    private int moduleAt(double mouseX, double mouseY) {
        for (int i = 0; i < TileEntityStellarDistributor.SLOTS; i++) {
            int x = guiLeft + DistributorContainer.SLOT_X[i];
            int y = guiTop + DistributorContainer.SLOT_Y;
            if (mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18) {
                return i;
            }
        }
        return -1;
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        if (drawRailTooltip(mouseX, mouseY) || drawButtonTooltip(mouseX, mouseY)) {
            return;
        }
        if (tile == null) {
            return;
        }
        int module = moduleAt(mouseX, mouseY);
        if (module >= 0) {
            drawTooltip(moduleTooltip(module), mouseX, mouseY);
            return;
        }
        int sx = guiLeft + STAGE_X;
        int sy = guiTop + STAGE_Y;
        if (mouseX >= sx && mouseX < sx + STAGE_W && mouseY >= sy && mouseY < sy + STAGE_H) {
            List<String> lines = new ArrayList<String>();
            SccTier tier = tile.tier();
            lines.add(EnumChatFormatting.WHITE + DistributorText.tr("scc.gui.distributor.title"));
            lines.add(
                EnumChatFormatting.AQUA + DistributorText.tr(
                    "scc.tip.distributor.tier",
                    DistributorText.tr("tile." + BlockStellarDistributor.blockName(tier) + ".name"),
                    Integer.valueOf(tile.maxTargets())));
            lines.add(EnumChatFormatting.GRAY + rangeText() + " - " + statusText());
            drawTooltip(lines, mouseX, mouseY);
            return;
        }
        if (hoveredRow >= 0 && hoveredRow < tile.shown()
            .size()) {
            DistributorRow row = tile.shown()
                .get(hoveredRow);
            drawTooltip(rowTooltip(row), mouseX, mouseY);
        }
    }

    private List<String> moduleTooltip(int module) {
        List<String> lines = new ArrayList<String>();
        lines.add(EnumChatFormatting.WHITE + DistributorText.tr("scc.gui.distributor.slot." + module));
        lines.add(EnumChatFormatting.GRAY + DistributorText.tr("scc.gui.distributor.slot." + module + ".tip"));
        if (module == TileEntityStellarDistributor.SLOT_SOURCE) {
            lines.add(EnumChatFormatting.DARK_RED + DistributorText.tr("scc.tip.source_module.requires"));
        }
        return lines;
    }

    private List<String> rowTooltip(DistributorRow row) {
        List<String> lines = new ArrayList<String>();
        lines.add(EnumChatFormatting.WHITE + blockName(row));
        String pos = RowPos.text(row);
        lines.add(EnumChatFormatting.GRAY + pos);
        lines.add(EnumChatFormatting.AQUA + DistributorText.tr("scc.gui.distributor.st." + row.status));
        lines.add(EnumChatFormatting.GRAY + DistributorText.tr("scc.gui.distributor.st." + row.status + ".tip"));
        if (row.loss > 0) {
            lines.add(
                EnumChatFormatting.GOLD + DistributorText.tr("scc.gui.distributor.loss", Integer.valueOf(row.loss)));
        }
        String reason = DistributorText.reason(row.reason);
        if (!reason.isEmpty()) {
            lines.add(EnumChatFormatting.GRAY + reason);
        }
        return lines;
    }

    @Override
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && mc != null && tile != null) {
            int mx = Mouse.getEventX() * width / mc.displayWidth;
            int my = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            int lx = guiLeft + LIST_X;
            int ly = guiTop + LIST_Y;
            if (mx >= lx && mx < lx + LIST_W && my >= ly && my < ly + LIST_H) {
                int max = Math.max(
                    0,
                    tile.shown()
                        .size() - ROWS);
                scroll = Math.max(0, Math.min(max, scroll + (wheel > 0 ? -1 : 1)));
                return;
            }
        }
        super.handleMouseInput();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 0 && handleListButton(mouseX, mouseY)) {
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    private boolean handleListButton(int mouseX, int mouseY) {
        int index = rowAt(mouseX, mouseY);
        if (index < 0 || tile == null) {
            return false;
        }
        DistributorRow row = tile.shown()
            .get(index);
        boolean hasButton = row.linkedRow || row.canToggleExclude();
        if (!hasButton) {
            return false;
        }
        int bx = guiLeft + LIST_X + LIST_W - 10;
        int ry = guiTop + LIST_Y + (index - scroll) * ROW_H;
        int by = ry + 1;
        if (mouseX < bx || mouseX >= bx + 9 || mouseY < by || mouseY >= by + 9) {
            return false;
        }
        SccButton.clickSound();
        if (row.linkedRow) {
            send(DistributorContainer.ACTION_UNLINK, row.linkIndex, row.check);
        } else {
            send(DistributorContainer.ACTION_EXCLUDE, index, row.check);
        }
        return true;
    }

    /** Position text used by the row tooltip, kept separate to avoid a window/client import cycle. */
    static final class RowPos {

        private RowPos() {}

        static String text(DistributorRow row) {
            String position = row.x + ", " + row.y + ", " + row.z;
            if (net.minecraft.client.Minecraft.getMinecraft().theWorld != null
                && net.minecraft.client.Minecraft.getMinecraft().theWorld.provider != null
                && net.minecraft.client.Minecraft.getMinecraft().theWorld.provider.dimensionId != row.dim) {
                return position + " (DIM " + row.dim + ")";
            }
            return position;
        }
    }
}
