/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Constructor window, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/ConstructorScreen.java.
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
import io.github.miguelsilvaporto.sccport.parts.ConstructorMenu;
import io.github.miguelsilvaporto.sccport.parts.ItemFilter;
import io.github.miguelsilvaporto.sccport.parts.PartFrontTurn;
import io.github.miguelsilvaporto.sccport.parts.PartWrenchLogic;
import io.github.miguelsilvaporto.sccport.parts.PartsActions;
import io.github.miguelsilvaporto.sccport.parts.PartsNetwork;
import io.github.miguelsilvaporto.sccport.parts.TileEntityConstructor;
import io.github.miguelsilvaporto.sccport.terminal.TerminalNumbers;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;

@SideOnly(Side.CLIENT)
public class GuiConstructor extends SccContainerScreen<ConstructorMenu> {

    private static final int IMAGE_W = 176;
    private static final int IMAGE_H = 190;
    private static final int FILTER_X = 8;
    private static final int FILTER_Y = ConstructorMenu.FILTER_SLOTS_Y;

    private final ConstructorMenu menu;
    private final List<SccButton> controls = new ArrayList<SccButton>();
    private final List<SccButton> railControls = new ArrayList<SccButton>();
    private SccButton modeButton;
    private SccButton orderButton;
    private SccButton turnButton;

    public GuiConstructor(ConstructorMenu menu, InventoryPlayer inventory) {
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
        return StatCollector.translateToLocal("scc.gui.constructor.title");
    }

    @Override
    protected int frameRgb() {
        return SccGui.ACCENT & 0xFFFFFF;
    }

    private TileEntityConstructor tile() {
        if (mc == null || mc.theWorld == null) {
            return null;
        }
        try {
            if (!mc.theWorld.blockExists(menu.x(), menu.y(), menu.z())) {
                return null;
            }
            net.minecraft.tileentity.TileEntity tile = mc.theWorld.getTileEntity(menu.x(), menu.y(), menu.z());
            return tile instanceof TileEntityConstructor ? (TileEntityConstructor) tile : null;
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
        modeButton = rail(new SccButton("", new Runnable() {

            @Override
            public void run() {
                cycleModeClient();
            }
        }).icon("place"));
        orderButton = rail(new SccButton("", new Runnable() {

            @Override
            public void run() {
                cycleOrderClient();
            }
        }).icon("order_first"));
        railControls.add(modeButton);
        railControls.add(orderButton);
        int x = left + IMAGE_W - 8 - 30;
        int y = top + ConstructorMenu.EVERY_Y;
        controls.add(
            new SccButton("-1", new Runnable() {

                @Override
                public void run() {
                    changeEvery(-(isShiftKeyDown() ? 10 : 1));
                }
            }).glyph("minus")
                .bounds(x, y, 14, 14));
        controls.add(
            new SccButton("+1", new Runnable() {

                @Override
                public void run() {
                    changeEvery(isShiftKeyDown() ? 10 : 1);
                }
            }).glyph("plus")
                .bounds(x + 16, y, 14, 14));
        turnButton = new SccButton("", new Runnable() {

            @Override
            public void run() {
                turnClient(isShiftKeyDown());
            }
        }).icon("cycle");
        controls.add(turnButton.bounds(x - 18, y, 14, 14));
    }

    private static String modeLabel(TileEntityConstructor tile) {
        int mode = tile == null ? TileEntityConstructor.MODE_PLACE : tile.mode();
        return StatCollector.translateToLocal(
            "scc.gui.constructor.mode." + TileEntityConstructor.modeId(mode));
    }

    private static String orderLabel(TileEntityConstructor tile) {
        int order = tile == null ? TileEntityConstructor.ORDER_FIRST : tile.order();
        return StatCollector.translateToLocal(
            "scc.gui.constructor.order." + TileEntityConstructor.orderId(order));
    }

    private int facing() {
        if (mc == null || mc.theWorld == null) {
            return 2;
        }
        try {
            if (!mc.theWorld.blockExists(menu.x(), menu.y(), menu.z())) {
                return 2;
            }
            return PartFrontTurn.facingOf(mc.theWorld.getBlockMetadata(menu.x(), menu.y(), menu.z()));
        } catch (Throwable ignored) {
            return 2;
        }
    }

    private void refreshButtons(TileEntityConstructor tile) {
        int mode = tile == null ? TileEntityConstructor.MODE_PLACE : tile.mode();
        int order = tile == null ? TileEntityConstructor.ORDER_FIRST : tile.order();
        if (modeButton != null) {
            modeButton.icon(mode == TileEntityConstructor.MODE_DROP ? "drop" : "place")
                .describe(
                    StatCollector.translateToLocal("scc.gui.constructor.mode.title"),
                    modeLabel(tile),
                    StatCollector.translateToLocal("scc.gui.constructor.mode.tip"));
        }
        if (orderButton != null) {
            String orderIcon = order == TileEntityConstructor.ORDER_ROUND ? "cycle"
                : (order == TileEntityConstructor.ORDER_RANDOM ? "order_random" : "order_first");
            orderButton.icon(orderIcon)
                .describe(
                    StatCollector.translateToLocal("scc.gui.constructor.order.title"),
                    orderLabel(tile),
                    StatCollector.translateToLocal("scc.gui.constructor.order.tip"));
        }
        String everyTip = StatCollector.translateToLocal("scc.gui.constructor.every.tip");
        controls.get(0)
            .describe(StatCollector.translateToLocal("scc.gui.constructor.every.less"), "", everyTip);
        controls.get(1)
            .describe(StatCollector.translateToLocal("scc.gui.constructor.every.more"), "", everyTip);
        if (turnButton != null) {
            turnButton.icon("cycle")
                .describe(
                    StatCollector.translateToLocal("scc.gui.turn.title"),
                    StatCollector.translateToLocalFormatted(
                        "scc.gui.turn.state",
                        StatCollector.translateToLocal(PartWrenchLogic.sideName(facing()))),
                    StatCollector.translateToLocal("scc.gui.turn.tip.constructor"));
        }
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        TileEntityConstructor tile = tile();
        refreshButtons(tile);
        int left = guiLeft;
        int top = guiTop;
        SccGui.panel(left, top, IMAGE_W, IMAGE_H, SccGui.BG);
        SccGui.header(left + 1, top + 1, IMAGE_W - 2, 14);
        StarFx.stage(left + 7, top + ConstructorMenu.STAGE_Y, IMAGE_W - 14, ConstructorMenu.STAGE_H, frameRgb(),
            menu.x() * 31L + menu.y() * 17L + menu.z());
        SccGui.slotGrid(left + FILTER_X, top + FILTER_Y, 9, 1);
        SccGui.slotsAround(left + ConstructorMenu.INV_X, top + ConstructorMenu.INV_Y, 9, 3);
        SccGui.slotsAround(left + ConstructorMenu.INV_X, top + ConstructorMenu.HOTBAR_Y, 9, 1);
    }

    private int everyAt(int mouseX, int mouseY) {
        int rowY = guiTop + ConstructorMenu.EVERY_Y;
        int rightX = guiLeft + IMAGE_W - 8 - 30;
        if (mouseY >= rowY && mouseY < rowY + 14 && mouseX >= guiLeft + 8 && mouseX < rightX) {
            return 1;
        }
        return -1;
    }

    private int filterSlotAt(int mouseX, int mouseY) {
        return FilterGridUi.slotAt(mouseX, mouseY, guiLeft + FILTER_X, guiTop + FILTER_Y);
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        TileEntityConstructor tile = tile();
        refreshButtons(tile);
        int left = guiLeft;
        int top = guiTop;
        int every = tile == null ? TileEntityConstructor.DEFAULT_EVERY : tile.every();
        long placed = tile == null ? 0L : tile.placed();
        int facing = facing();

        SccGui.clippedText(
            fontRendererObj,
            modeLabel(tile),
            left + 16,
            top + ConstructorMenu.STAGE_Y + 8,
            120,
            SccGui.TEXT);
        SccGui.clippedText(
            fontRendererObj,
            StatCollector.translateToLocalFormatted(
                "scc.gui.turn.state",
                StatCollector.translateToLocal(PartWrenchLogic.sideName(facing))),
            left + 16,
            top + ConstructorMenu.STAGE_Y + 20,
            130,
            SccGui.MUTED);
        SccGui.clippedText(
            fontRendererObj,
            TerminalNumbers.grouped(placed) + " " + StatCollector.translateToLocal("scc.gui.constructor.placed"),
            left + 16,
            top + ConstructorMenu.STAGE_Y + 31,
            IMAGE_W - 32,
            SccGui.ACCENT);

        SccGui.clippedText(
            fontRendererObj,
            StatCollector.translateToLocalFormatted("scc.gui.constructor.every", Integer.toString(every)),
            left + 8,
            top + ConstructorMenu.EVERY_Y + 3,
            IMAGE_W - 84,
            SccGui.TEXT);

        FilterGridUi.drawEntries(itemRender, fontRendererObj, tile == null ? null : tile.filter(), left + FILTER_X,
            top + FILTER_Y);

        SccButton.renderAll(controls, fontRendererObj, mouseX, mouseY);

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
                    "scc.gui.constructor.slot.tip",
                    "scc.gui.connector.filter.clear"),
                mouseX,
                mouseY,
                width,
                height);
            return;
        }
        if (everyAt(mouseX, mouseY) >= 0) {
            List<String> lines = new ArrayList<String>();
            lines.add(
                EnumChatFormatting.GRAY + StatCollector.translateToLocal("scc.gui.constructor.every.tip"));
            SccGui.tooltip(fontRendererObj, lines, mouseX, mouseY, width, height);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Actions
    // ---------------------------------------------------------------------------------------------

    private void send(int action, int a, int b, String text) {
        PartsNetwork.sendAction(menu.x(), menu.y(), menu.z(), action, a, b, text == null ? "" : text);
    }

    private void changeEvery(int delta) {
        TileEntityConstructor tile = tile();
        int current = tile == null ? TileEntityConstructor.DEFAULT_EVERY : tile.every();
        int next = Math.max(
            TileEntityConstructor.MIN_EVERY,
            Math.min(TileEntityConstructor.MAX_EVERY, current + delta));
        if (tile != null) {
            tile.setEvery(next);
        }
        send(PartsActions.CONSTRUCTOR_SET_EVERY, 0, next, "");
    }

    private void cycleModeClient() {
        TileEntityConstructor tile = tile();
        if (tile != null) {
            tile.cycleMode();
        }
        send(PartsActions.CONSTRUCTOR_CYCLE_MODE, 0, 0, "");
    }

    private void cycleOrderClient() {
        TileEntityConstructor tile = tile();
        if (tile != null) {
            tile.cycleOrder();
        }
        send(PartsActions.CONSTRUCTOR_CYCLE_ORDER, 0, 0, "");
    }

    private void turnClient(boolean reverse) {
        send(PartsActions.CONSTRUCTOR_TURN, 0, reverse ? 1 : 0, "");
    }

    private void setFilterClient(int slot, String entry) {
        TileEntityConstructor tile = tile();
        if (tile != null) {
            tile.setFilterEntry(slot, entry);
        }
        send(PartsActions.CONSTRUCTOR_SET_FILTER, slot, 0, entry == null ? "" : entry);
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
            if (everyAt(mouseX, mouseY) >= 0) {
                changeEvery(wheel > 0 ? 1 : -1);
                return;
            }
        }
        super.handleMouseInput();
    }
}
