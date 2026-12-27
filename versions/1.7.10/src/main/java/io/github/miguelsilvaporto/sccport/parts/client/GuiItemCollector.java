/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item Collector window, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/ItemCollectorScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Mouse;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.parts.ItemCollectorMenu;
import io.github.miguelsilvaporto.sccport.parts.ItemFilter;
import io.github.miguelsilvaporto.sccport.parts.PartsActions;
import io.github.miguelsilvaporto.sccport.parts.PartsNetwork;
import io.github.miguelsilvaporto.sccport.parts.TileEntityItemCollector;
import io.github.miguelsilvaporto.sccport.terminal.TerminalNumbers;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;

@SideOnly(Side.CLIENT)
public class GuiItemCollector extends SccContainerScreen<ItemCollectorMenu> {

    private static final int IMAGE_W = 176;
    private static final int IMAGE_H = 220;
    private static final int FILTER_X = 8;
    private static final int FILTER_Y = ItemCollectorMenu.FILTER_SLOTS_Y;

    private final ItemCollectorMenu menu;
    private final List<SccButton> controls = new ArrayList<SccButton>();
    private final List<SccButton> railControls = new ArrayList<SccButton>();
    private SccButton listButton;

    public GuiItemCollector(ItemCollectorMenu menu, InventoryPlayer inventory) {
        super(menu);
        this.menu = menu;
        this.xSize = IMAGE_W;
        this.ySize = IMAGE_H;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    @Override
    protected boolean hasRail() {
        return true;
    }

    @Override
    protected String windowTitle() {
        return StatCollector.translateToLocal("scc.gui.collector.title");
    }

    @Override
    protected int frameRgb() {
        return SccGui.ACCENT & 0xFFFFFF;
    }

    private TileEntityItemCollector tile() {
        if (mc == null || mc.theWorld == null) {
            return null;
        }
        try {
            if (!mc.theWorld.blockExists(menu.x(), menu.y(), menu.z())) {
                return null;
            }
            net.minecraft.tileentity.TileEntity tile = mc.theWorld.getTileEntity(menu.x(), menu.y(), menu.z());
            return tile instanceof TileEntityItemCollector ? (TileEntityItemCollector) tile : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Override
    public void initGui() {
        super.initGui();
        controls.clear();
        railControls.clear();
        clearRail();
        final int left = guiLeft;
        final int top = guiTop;
        listButton = rail(new SccButton("", new Runnable() {

            @Override
            public void run() {
                TileEntityItemCollector tile = tile();
                boolean next = tile != null && !tile.filter()
                    .blacklist();
                setBlacklistClient(next);
            }
        }).icon("list_white"));
        railControls.add(listButton);
        int x = left + IMAGE_W - 8 - 30;
        controls.add(
            new SccButton("-", new Runnable() {

                @Override
                public void run() {
                    changeRange(-1);
                }
            }).glyph("minus")
                .bounds(x, top + ItemCollectorMenu.RANGE_Y, 14, 14));
        controls.add(
            new SccButton("+", new Runnable() {

                @Override
                public void run() {
                    changeRange(1);
                }
            }).glyph("plus")
                .bounds(x + 16, top + ItemCollectorMenu.RANGE_Y, 14, 14));
        controls.add(
            new SccButton("-", new Runnable() {

                @Override
                public void run() {
                    changeEvery(-1);
                }
            }).glyph("minus")
                .bounds(x, top + ItemCollectorMenu.EVERY_Y, 14, 14));
        controls.add(
            new SccButton("+", new Runnable() {

                @Override
                public void run() {
                    changeEvery(1);
                }
            }).glyph("plus")
                .bounds(x + 16, top + ItemCollectorMenu.EVERY_Y, 14, 14));
    }

    private void refreshButtons(TileEntityItemCollector tile) {
        boolean blacklist = tile != null && tile.filter()
            .blacklist();
        if (listButton != null) {
            listButton.icon(blacklist ? "list_black" : "list_white")
                .describe(
                    StatCollector.translateToLocal("scc.gui.collector.filter"),
                    StatCollector
                        .translateToLocal(blacklist ? "scc.gui.transfer.blacklist" : "scc.gui.transfer.whitelist"),
                    StatCollector.translateToLocal("scc.gui.collector.filter.tip"));
        }
        String rangeTip = StatCollector.translateToLocal("scc.gui.collector.range.tip");
        String everyTip = StatCollector.translateToLocal("scc.gui.collector.every.tip");
        controls.get(0)
            .describe(StatCollector.translateToLocal("scc.gui.collector.range.less"), "", rangeTip);
        controls.get(1)
            .describe(StatCollector.translateToLocal("scc.gui.collector.range.more"), "", rangeTip);
        controls.get(2)
            .describe(StatCollector.translateToLocal("scc.gui.collector.every.less"), "", everyTip);
        controls.get(3)
            .describe(StatCollector.translateToLocal("scc.gui.collector.every.more"), "", everyTip);
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        TileEntityItemCollector tile = tile();
        refreshButtons(tile);
        int left = guiLeft;
        int top = guiTop;
        SccGui.panel(left, top, IMAGE_W, IMAGE_H, SccGui.BG);
        SccGui.header(left + 1, top + 1, IMAGE_W - 2, 14);
        StarFx.stage(left + 7, top + ItemCollectorMenu.STAGE_Y, IMAGE_W - 14, ItemCollectorMenu.STAGE_H, frameRgb(),
            menu.x() * 31L + menu.y() * 17L + menu.z());
        SccGui.slotGrid(left + FILTER_X, top + FILTER_Y, 9, 1);
        SccGui.slotsAround(left + ItemCollectorMenu.INV_X, top + ItemCollectorMenu.INV_Y, 9, 3);
        SccGui.slotsAround(left + ItemCollectorMenu.INV_X, top + ItemCollectorMenu.HOTBAR_Y, 9, 1);
    }

    private int filterSlotAt(int mouseX, int mouseY) {
        return FilterGridUi.slotAt(mouseX, mouseY, guiLeft + FILTER_X, guiTop + FILTER_Y);
    }

    private boolean overRange(int mouseX, int mouseY) {
        return mouseX >= guiLeft + 8 && mouseX < guiLeft + IMAGE_W - 38
            && mouseY >= guiTop + ItemCollectorMenu.RANGE_Y
            && mouseY < guiTop + ItemCollectorMenu.RANGE_Y + 14;
    }

    private boolean overEvery(int mouseX, int mouseY) {
        return mouseX >= guiLeft + 8 && mouseX < guiLeft + IMAGE_W - 38
            && mouseY >= guiTop + ItemCollectorMenu.EVERY_Y
            && mouseY < guiTop + ItemCollectorMenu.EVERY_Y + 14;
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        TileEntityItemCollector tile = tile();
        refreshButtons(tile);
        int left = guiLeft;
        int top = guiTop;
        int range = tile == null ? TileEntityItemCollector.DEFAULT_RANGE : tile.range();
        int every = tile == null ? TileEntityItemCollector.DEFAULT_EVERY : tile.every();
        long collected = tile == null ? 0L : tile.collected();

        // Stage: a funnel with the amount collected so far.
        SccGui.glyph("funnel", left + 16, top + ItemCollectorMenu.STAGE_Y + 9, 22, 22, frameRgb());
        SccGui.clippedText(
            fontRendererObj,
            StatCollector.translateToLocalFormatted(
                "scc.gui.collector.collected",
                TerminalNumbers.grouped(collected)),
            left + 46,
            top + ItemCollectorMenu.STAGE_Y + 4,
            IMAGE_W - 58,
            SccGui.TEXT);
        SccGui.clippedText(
            fontRendererObj,
            StatCollector.translateToLocalFormatted("scc.gui.collector.range", TerminalNumbers.grouped(range)),
            left + 46,
            top + ItemCollectorMenu.STAGE_Y + 16,
            IMAGE_W - 58,
            SccGui.MUTED);
        SccGui.clippedText(
            fontRendererObj,
            StatCollector.translateToLocalFormatted("scc.gui.collector.every", Integer.toString(every)),
            left + 46,
            top + ItemCollectorMenu.STAGE_Y + 27,
            IMAGE_W - 58,
            SccGui.MUTED);

        SccGui.clippedText(
            fontRendererObj,
            StatCollector.translateToLocalFormatted("scc.gui.collector.range", TerminalNumbers.grouped(range)),
            left + 8,
            top + ItemCollectorMenu.RANGE_Y + 3,
            IMAGE_W - 52,
            SccGui.TEXT);
        SccGui.clippedText(
            fontRendererObj,
            StatCollector.translateToLocalFormatted("scc.gui.collector.every", Integer.toString(every)),
            left + 8,
            top + ItemCollectorMenu.EVERY_Y + 3,
            IMAGE_W - 52,
            SccGui.TEXT);
        SccGui.clippedText(
            fontRendererObj,
            StatCollector.translateToLocal("scc.gui.collector.filter"),
            left + 8,
            top + ItemCollectorMenu.FILTER_Y + 4,
            IMAGE_W - 16,
            SccGui.TEXT);

        FilterGridUi.drawEntries(itemRender, fontRendererObj, tile == null ? null : tile.filter(), left + FILTER_X,
            top + FILTER_Y);

        SccButton.renderAll(controls, fontRendererObj, mouseX, mouseY);

        // Tooltips.
        List<String> tip = SccButton.tooltipAt(controls, mouseX, mouseY);
        if (tip != null && !tip.isEmpty()) {
            SccGui.tooltip(fontRendererObj, tip, mouseX, mouseY, width, height);
            return;
        }
        tip = SccButton.tooltipAt(railControls, mouseX, mouseY);
        if (tip != null && !tip.isEmpty()) {
            SccGui.tooltip(fontRendererObj, tip, mouseX, mouseY, width, height);
            return;
        }
        int slot = filterSlotAt(mouseX, mouseY);
        if (slot >= 0) {
            SccGui.tooltip(
                fontRendererObj,
                FilterGridUi.tooltip(
                    tile == null ? null : tile.filter(),
                    slot,
                    "scc.gui.connector.filter.empty",
                    "scc.gui.collector.filter.tip",
                    "scc.gui.connector.filter.clear"),
                mouseX,
                mouseY,
                width,
                height);
            return;
        }
        if (overRange(mouseX, mouseY)) {
            SccGui.tooltip(
                fontRendererObj,
                tooltipLine("scc.gui.collector.range.tip"),
                mouseX,
                mouseY,
                width,
                height);
        } else if (overEvery(mouseX, mouseY)) {
            SccGui.tooltip(
                fontRendererObj,
                tooltipLine("scc.gui.collector.every.tip"),
                mouseX,
                mouseY,
                width,
                height);
        }
    }

    private static List<String> tooltipLine(String key) {
        List<String> lines = new ArrayList<String>();
        lines.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal(key));
        return lines;
    }

    // ---------------------------------------------------------------------------------------------
    // Actions
    // ---------------------------------------------------------------------------------------------

    private void send(int action, int a, int b, String text) {
        PartsNetwork.sendAction(menu.x(), menu.y(), menu.z(), action, a, b, text == null ? "" : text);
    }

    private void changeRange(int delta) {
        TileEntityItemCollector tile = tile();
        int current = tile == null ? TileEntityItemCollector.DEFAULT_RANGE : tile.range();
        int next = Math.max(TileEntityItemCollector.MIN_RANGE, Math.min(TileEntityItemCollector.MAX_RANGE, current + delta));
        if (tile != null) {
            tile.setRange(next);
        }
        send(PartsActions.COLLECTOR_SET_RANGE, 0, next, "");
    }

    private void changeEvery(int direction) {
        int step = GuiScreen.isCtrlKeyDown() ? 64 : (isShiftKeyDown() ? 8 : 1);
        TileEntityItemCollector tile = tile();
        int current = tile == null ? TileEntityItemCollector.DEFAULT_EVERY : tile.every();
        int next = Math.max(
            TileEntityItemCollector.MIN_EVERY,
            Math.min(TileEntityItemCollector.MAX_EVERY, current + direction * step));
        if (tile != null) {
            tile.setEvery(next);
        }
        send(PartsActions.COLLECTOR_SET_EVERY, 0, next, "");
    }

    private void setBlacklistClient(boolean value) {
        TileEntityItemCollector tile = tile();
        if (tile != null) {
            tile.setFilterBlacklist(value);
        }
        send(PartsActions.COLLECTOR_SET_BLACKLIST, 0, value ? 1 : 0, "");
    }

    private void setFilterClient(int slot, String entry) {
        TileEntityItemCollector tile = tile();
        if (tile != null) {
            tile.setFilterEntry(slot, entry);
        }
        send(PartsActions.COLLECTOR_SET_FILTER, slot, 0, entry == null ? "" : entry);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 0 && SccButton.clicked(controls, mouseX, mouseY)) {
            return;
        }
        int slot = filterSlotAt(mouseX, mouseY);
        if (slot >= 0) {
            if (mouseButton == 1) {
                setFilterClient(slot, null);
                return;
            }
            if (mouseButton == 0) {
                ItemStack carried = mc == null || mc.thePlayer == null ? null
                    : mc.thePlayer.inventory.getItemStack();
                if (carried != null && carried.stackSize > 0 && carried.getItem() != null) {
                    String entry = ItemFilter.entryFor(carried);
                    if (entry != null) {
                        setFilterClient(slot, entry);
                    }
                }
                return;
            }
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && mc != null) {
            int mouseX = Mouse.getEventX() * width / mc.displayWidth;
            int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            if (overRange(mouseX, mouseY)) {
                changeRange(wheel > 0 ? 1 : -1);
                return;
            }
            if (overEvery(mouseX, mouseY)) {
                changeEvery(wheel > 0 ? 1 : -1);
                return;
            }
        }
        super.handleMouseInput();
    }
}
