/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Destructor window, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/DestructorScreen.java.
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
import io.github.miguelsilvaporto.sccport.parts.DestructorMenu;
import io.github.miguelsilvaporto.sccport.parts.ItemFilter;
import io.github.miguelsilvaporto.sccport.parts.PartFrontTurn;
import io.github.miguelsilvaporto.sccport.parts.PartWrenchLogic;
import io.github.miguelsilvaporto.sccport.parts.PartsActions;
import io.github.miguelsilvaporto.sccport.parts.PartsNetwork;
import io.github.miguelsilvaporto.sccport.parts.TileEntityDestructor;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;

@SideOnly(Side.CLIENT)
public class GuiDestructor extends SccContainerScreen<DestructorMenu> {

    private static final int IMAGE_W = 176;
    private static final int IMAGE_H = 204;
    private static final int FILTER_X = 8;
    private static final int FILTER_Y = DestructorMenu.FILTER_SLOTS_Y;

    private final DestructorMenu menu;
    private final List<SccButton> controls = new ArrayList<SccButton>();
    private final List<SccButton> railControls = new ArrayList<SccButton>();
    private SccButton listButton;
    private SccButton turnButton;

    public GuiDestructor(DestructorMenu menu, InventoryPlayer inventory) {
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
        return StatCollector.translateToLocal("scc.gui.destructor.title");
    }

    @Override
    protected int frameRgb() {
        return SccGui.ACCENT & 0xFFFFFF;
    }

    private TileEntityDestructor tile() {
        if (mc == null || mc.theWorld == null) {
            return null;
        }
        try {
            if (!mc.theWorld.blockExists(menu.x(), menu.y(), menu.z())) {
                return null;
            }
            net.minecraft.tileentity.TileEntity tile = mc.theWorld.getTileEntity(menu.x(), menu.y(), menu.z());
            return tile instanceof TileEntityDestructor ? (TileEntityDestructor) tile : null;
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
                TileEntityDestructor tile = tile();
                boolean next = tile != null && !tile.filter()
                    .blacklist();
                setBlacklistClient(next);
            }
        }).icon("list_white"));
        railControls.add(listButton);
        int x = left + IMAGE_W - 8 - 30;
        int y = top + DestructorMenu.EVERY_Y;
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

    private void refreshButtons(TileEntityDestructor tile) {
        boolean blacklist = tile != null && tile.filter()
            .blacklist();
        if (listButton != null) {
            listButton.icon(blacklist ? "list_black" : "list_white")
                .describe(
                    StatCollector.translateToLocal("scc.gui.destructor.title"),
                    StatCollector
                        .translateToLocal(blacklist ? "scc.gui.transfer.blacklist" : "scc.gui.transfer.whitelist"),
                    StatCollector.translateToLocal("scc.gui.destructor.filter.tip"));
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
                    StatCollector.translateToLocal("scc.gui.turn.tip"));
        }
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        TileEntityDestructor tile = tile();
        refreshButtons(tile);
        int left = guiLeft;
        int top = guiTop;
        SccGui.panel(left, top, IMAGE_W, IMAGE_H, SccGui.BG);
        SccGui.header(left + 1, top + 1, IMAGE_W - 2, 14);
        StarFx.stage(left + 7, top + DestructorMenu.STAGE_Y, IMAGE_W - 14, DestructorMenu.STAGE_H, frameRgb(),
            menu.x() * 31L + menu.y() * 17L + menu.z());
        SccGui.slotGrid(left + DestructorMenu.TOOL_X, top + DestructorMenu.TOOL_Y, 1, 1);
        SccGui.slotGrid(left + FILTER_X, top + FILTER_Y, 9, 1);
        SccGui.inset(left + 7, top + DestructorMenu.STATUS_Y - 3, IMAGE_W - 14, 14);
        SccGui.slotsAround(left + DestructorMenu.INV_X, top + DestructorMenu.INV_Y, 9, 3);
        SccGui.slotsAround(left + DestructorMenu.INV_X, top + DestructorMenu.HOTBAR_Y, 9, 1);
    }

    private int filterSlotAt(int mouseX, int mouseY) {
        return FilterGridUi.slotAt(mouseX, mouseY, guiLeft + FILTER_X, guiTop + FILTER_Y);
    }

    private boolean overToolSlot(int mouseX, int mouseY) {
        return mouseX >= guiLeft + DestructorMenu.TOOL_X && mouseX < guiLeft + DestructorMenu.TOOL_X + 18
            && mouseY >= guiTop + DestructorMenu.TOOL_Y
            && mouseY < guiTop + DestructorMenu.TOOL_Y + 18;
    }

    private boolean overEvery(int mouseX, int mouseY) {
        int rowY = guiTop + DestructorMenu.EVERY_Y;
        int rightX = guiLeft + IMAGE_W - 8 - 30;
        return mouseY >= rowY && mouseY < rowY + 14 && mouseX >= guiLeft + 8 && mouseX < rightX;
    }

    private static int colorOf(String status) {
        if ("working".equals(status)) {
            return SccGui.ACCENT;
        }
        if ("redstone".equals(status) || "protected".equals(status) || "own".equals(status)
            || "offline".equals(status)) {
            return SccGui.BAD;
        }
        if ("filtered".equals(status) || "full".equals(status) || "tool".equals(status)
            || "spent".equals(status) || "unbreakable".equals(status) || "inventory".equals(status)) {
            return SccGui.WARN;
        }
        return SccGui.MUTED;
    }

    private String statusText(TileEntityDestructor tile) {
        String status = tile == null ? "" : tile.status();
        if (status == null || status.isEmpty() || "idle".equals(status)) {
            return StatCollector.translateToLocalFormatted(
                "scc.gui.destructor.status.idle.facing",
                StatCollector.translateToLocal(PartWrenchLogic.sideName(facing())));
        }
        return StatCollector.translateToLocal("scc.gui.destructor.status." + status);
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        TileEntityDestructor tile = tile();
        refreshButtons(tile);
        int left = guiLeft;
        int top = guiTop;
        int every = tile == null ? TileEntityDestructor.DEFAULT_EVERY : tile.every();
        long broken = tile == null ? 0L : tile.broken();
        String status = tile == null ? "" : tile.status();

        SccGui.clippedText(
            fontRendererObj,
            StatCollector.translateToLocalFormatted(
                "scc.gui.turn.state",
                StatCollector.translateToLocal(PartWrenchLogic.sideName(facing()))),
            left + 40,
            top + DestructorMenu.STAGE_Y + 6,
            124,
            SccGui.TEXT);
        SccGui.clippedText(
            fontRendererObj,
            Long.toString(broken) + " " + StatCollector.translateToLocal("scc.gui.destructor.broken"),
            left + 40,
            top + DestructorMenu.STAGE_Y + 18,
            124,
            SccGui.MUTED);
        ItemStack toolStack = tile == null ? null : tile.tool();
        SccGui.clippedText(
            fontRendererObj,
            toolStack == null ? "" : toolStack.getDisplayName(),
            left + 40,
            top + DestructorMenu.STAGE_Y + 30,
            124,
            SccGui.MUTED);

        SccGui.clippedText(
            fontRendererObj,
            StatCollector.translateToLocalFormatted("scc.gui.constructor.every", Integer.toString(every)),
            left + 8,
            top + DestructorMenu.EVERY_Y + 3,
            IMAGE_W - 84,
            SccGui.TEXT);

        FilterGridUi.drawEntries(itemRender, fontRendererObj, tile == null ? null : tile.filter(), left + FILTER_X,
            top + FILTER_Y);

        SccGui.clippedText(
            fontRendererObj,
            statusText(tile),
            left + 10,
            top + DestructorMenu.STATUS_Y,
            IMAGE_W - 20,
            colorOf(status));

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
                    "scc.gui.destructor.slot.tip",
                    "scc.gui.connector.filter.clear"),
                mouseX,
                mouseY,
                width,
                height);
            return;
        }
        if (overToolSlot(mouseX, mouseY) && (mc == null || mc.thePlayer == null
            || mc.thePlayer.inventory.getItemStack() == null)) {
            List<String> lines = new ArrayList<String>();
            lines.add(
                EnumChatFormatting.GRAY + StatCollector.translateToLocal("scc.gui.destructor.tool.tip"));
            SccGui.tooltip(fontRendererObj, lines, mouseX, mouseY, width, height);
            return;
        }
        if (overEvery(mouseX, mouseY)) {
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
        TileEntityDestructor tile = tile();
        int current = tile == null ? TileEntityDestructor.DEFAULT_EVERY : tile.every();
        int next = Math.max(
            TileEntityDestructor.MIN_EVERY,
            Math.min(TileEntityDestructor.MAX_EVERY, current + delta));
        if (tile != null) {
            tile.setEvery(next);
        }
        send(PartsActions.DESTRUCTOR_SET_EVERY, 0, next, "");
    }

    private void turnClient(boolean reverse) {
        send(PartsActions.DESTRUCTOR_TURN, 0, reverse ? 1 : 0, "");
    }

    private void setBlacklistClient(boolean value) {
        TileEntityDestructor tile = tile();
        if (tile != null) {
            tile.setBlacklist(value);
        }
        send(PartsActions.DESTRUCTOR_SET_BLACKLIST, 0, value ? 1 : 0, "");
    }

    private void setFilterClient(int slot, String entry) {
        TileEntityDestructor tile = tile();
        if (tile != null) {
            tile.setFilterEntry(slot, entry);
        }
        send(PartsActions.DESTRUCTOR_SET_FILTER, slot, 0, entry == null ? "" : entry);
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
            if (overEvery(mouseX, mouseY)) {
                changeEvery(wheel > 0 ? 1 : -1);
                return;
            }
        }
        super.handleMouseInput();
    }
}
