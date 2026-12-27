/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Requester window layout, rows and interactions adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), client/screen/RequesterScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.parts.PartsActions;
import io.github.miguelsilvaporto.sccport.parts.PartsNetwork;
import io.github.miguelsilvaporto.sccport.parts.RequesterMenu;
import io.github.miguelsilvaporto.sccport.parts.RequesterRow;
import io.github.miguelsilvaporto.sccport.parts.TileEntityRequester;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;
import io.github.miguelsilvaporto.sccport.terminal.TerminalNumbers;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;

@SideOnly(Side.CLIENT)
public class GuiRequester extends SccContainerScreen<RequesterMenu> {

    private static final int IMAGE_W = 240;
    private static final int IMAGE_H = 219;
    private static final int ROW_X = 7;
    private static final int ROW_W = 226;
    private static final int ROW_H = 17;
    private static final int ROW_Y = 19;
    private static final int ROW_STEP = 19;
    private static final int SLOT_X = 23;
    private static final int AMOUNT_X = 78;
    private static final int AMOUNT_W = 40;
    private static final int INTERVAL_X = 145;
    private static final int INTERVAL_W = 24;
    private static final int BATCH_X = 182;
    private static final int BATCH_W = 38;

    private final RequesterMenu menu;
    private final List<SccButton> controls = new ArrayList<SccButton>();
    private final SccButton[] toggles = new SccButton[TileEntityRequester.ROWS];
    private final SccButton[] minuses = new SccButton[TileEntityRequester.ROWS];
    private final SccButton[] pluses = new SccButton[TileEntityRequester.ROWS];
    private final SccButton[] intervalPrevs = new SccButton[TileEntityRequester.ROWS];
    private final SccButton[] intervalNexts = new SccButton[TileEntityRequester.ROWS];
    private final SccButton[] batches = new SccButton[TileEntityRequester.ROWS];
    private SccButton quietButton;
    private final AmountInput amountInput = new AmountInput();
    private int typingRow = -1;

    public GuiRequester(RequesterMenu menu, InventoryPlayer inventory) {
        super(menu);
        this.menu = menu;
        this.xSize = IMAGE_W;
        this.ySize = IMAGE_H;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    @Override
    protected String windowTitle() {
        return StatCollector.translateToLocal("scc.gui.requester.title");
    }

    @Override
    protected int frameRgb() {
        return SccGui.ACCENT & 0xFFFFFF;
    }

    private TileEntityRequester tile() {
        if (mc == null || mc.theWorld == null) {
            return null;
        }
        try {
            if (!mc.theWorld.blockExists(menu.x(), menu.y(), menu.z())) {
                return null;
            }
            net.minecraft.tileentity.TileEntity tile = mc.theWorld.getTileEntity(menu.x(), menu.y(), menu.z());
            return tile instanceof TileEntityRequester ? (TileEntityRequester) tile : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Override
    public void initGui() {
        super.initGui();
        controls.clear();
        final int left = guiLeft;
        final int top = guiTop;
        for (int i = 0; i < TileEntityRequester.ROWS; i++) {
            final int row = i;
            int y = top + rowY(i) + 1;
            toggles[i] = addControl(
                new SccButton("", new Runnable() {

                    @Override
                    public void run() {
                        toggleClient(row);
                    }
                }).bounds(left + 8, y, 12, 12));
            minuses[i] = addControl(
                new SccButton("", new Runnable() {

                    @Override
                    public void run() {
                        adjustAmountClient(row, -1);
                    }
                }).glyph("minus")
                    .bounds(left + 63, y, 12, 12));
            pluses[i] = addControl(
                new SccButton("", new Runnable() {

                    @Override
                    public void run() {
                        adjustAmountClient(row, 1);
                    }
                }).glyph("plus")
                    .bounds(left + 120, y, 12, 12));
            intervalPrevs[i] = addControl(
                new SccButton("<", new Runnable() {

                    @Override
                    public void run() {
                        stepIntervalClient(row, -1);
                    }
                }).bounds(left + 133, y, 11, 12));
            intervalNexts[i] = addControl(
                new SccButton(">", new Runnable() {

                    @Override
                    public void run() {
                        stepIntervalClient(row, 1);
                    }
                }).bounds(left + 170, y, 11, 12));
            batches[i] = addControl(
                new SccButton("", new Runnable() {

                    @Override
                    public void run() {
                        stepBatchClient(row, 1);
                    }
                }).bounds(left + BATCH_X, y, BATCH_W, 12));
        }
        quietButton = addControl(
            new SccButton("", new Runnable() {

                @Override
                public void run() {
                    quietClient();
                }
            }).bounds(left + IMAGE_W - 22, top + 2, 15, 11));
    }

    private SccButton addControl(SccButton button) {
        controls.add(button);
        return button;
    }

    private static int rowY(int index) {
        return ROW_Y + index * ROW_STEP;
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        int left = guiLeft;
        int top = guiTop;
        SccGui.panel(left, top, IMAGE_W, IMAGE_H, SccGui.BG);
        SccGui.header(left + 1, top + 1, IMAGE_W - 2, 14);
        for (int i = 0; i < TileEntityRequester.ROWS; i++) {
            int y = top + rowY(i);
            SccGui.inset(left + ROW_X, y - 1, ROW_W, ROW_H + 1);
            int fill = overRow(mouseX, mouseY, i) ? SccGui.ROW_HOVER : SccGui.ROW_ALT;
            SccGui.rect(left + ROW_X + 1, y, left + ROW_X + ROW_W - 1, y + ROW_H - 1, fill);
            int slotX = left + SLOT_X;
            SccGui.rect(slotX, y, slotX + 16, y + 16, SccGui.INSET_BG);
            SccGui.rect(slotX, y, slotX + 16, y + 1, SccGui.BORDER);
            SccGui.rect(slotX, y + 15, slotX + 16, y + 16, SccGui.BORDER);
            SccGui.rect(slotX, y, slotX + 1, y + 16, SccGui.BORDER);
            SccGui.rect(slotX + 15, y, slotX + 16, y + 16, SccGui.BORDER);
        }
        SccGui.slotsAround(left + menu.INV_X, top + menu.INV_Y, 9, 3);
        SccGui.slotsAround(left + menu.INV_X, top + menu.HOTBAR_Y, 9, 1);
    }

    private int rowAt(int mouseX, int mouseY) {
        int relX = mouseX - guiLeft;
        if (relX < ROW_X || relX >= ROW_X + ROW_W) {
            return -1;
        }
        int relY = mouseY - guiTop;
        for (int i = 0; i < TileEntityRequester.ROWS; i++) {
            int y = rowY(i);
            if (relY >= y - 1 && relY < y + ROW_H) {
                return i;
            }
        }
        return -1;
    }

    private boolean overRow(int mouseX, int mouseY, int index) {
        return rowAt(mouseX, mouseY) == index;
    }

    private boolean overSlot(int mouseX, int mouseY, int index) {
        int x = guiLeft + SLOT_X;
        int y = guiTop + rowY(index);
        return mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16;
    }

    private boolean overAmount(int mouseX, int mouseY, int index) {
        int x = guiLeft + AMOUNT_X;
        int y = guiTop + rowY(index) + 2;
        return mouseX >= x && mouseX < x + AMOUNT_W && mouseY >= y && mouseY < y + 10;
    }

    private boolean overInterval(int mouseX, int mouseY, int index) {
        int x = guiLeft + INTERVAL_X;
        int y = guiTop + rowY(index) + 2;
        return mouseX >= x && mouseX < x + INTERVAL_W && mouseY >= y && mouseY < y + 10;
    }

    private boolean overBatch(int mouseX, int mouseY, int index) {
        int x = guiLeft + BATCH_X;
        int y = guiTop + rowY(index) + 2;
        return mouseX >= x && mouseX < x + BATCH_W && mouseY >= y && mouseY < y + 10;
    }

    private static int stateColour(String state) {
        if ("ok".equals(state)) {
            return SccGui.GOOD;
        }
        if ("order".equals(state)) {
            return SccGui.ACCENT;
        }
        if ("low".equals(state) || "missing".equals(state)) {
            return SccGui.WARN;
        }
        if ("norecipe".equals(state) || "jobfailed".equals(state) || "noterminal".equals(state)) {
            return SccGui.BAD;
        }
        return SccGui.MUTED;
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        TileEntityRequester tile = tile();
        FontBox box = new FontBox();
        refreshControls(tile, box);
        int left = guiLeft;
        int top = guiTop;

        for (int i = 0; i < TileEntityRequester.ROWS; i++) {
            RequesterRow row = rowOf(tile, i);
            int y = top + rowY(i);
            int color = stateColour(row.state);
            SccGui.rect(left + ROW_X + 2, y, left + ROW_X + 3, y + 12, color);
            StarFx.disc(left + ROW_X + 5, y + 6, 2, color | 0xFF000000);
            if ("order".equals(row.state)) {
                float pulse = 0.35F + 0.25F * (float) Math.sin(StarFx.time() * 0.2F);
                StarFx.glow(left + ROW_X + 5, y + 6, 5, color & 0xFFFFFF, pulse);
            }
        }

        // Item ghost icons and stored counts.
        RenderHelper.enableGUIStandardItemLighting();
        try {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            for (int i = 0; i < TileEntityRequester.ROWS; i++) {
                RequesterRow row = rowOf(tile, i);
                int x = left + SLOT_X;
                int sy = top + rowY(i);
                if (row.item == null) {
                    if (tile != null) {
                        SccGui.glyph("plus", x + 2, sy + 2, 12, 12, SccGui.MUTED);
                    }
                    continue;
                }
                ItemStack icon = row.item.toStack(1);
                if (icon == null || icon.getItem() == null) {
                    continue;
                }
                itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), icon, x, sy);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                if (row.have > 0L) {
                    SccGui.count(fontRendererObj, x, sy, TerminalNumbers.shortNumber(row.have), true);
                }
            }
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }

        // Amount, interval and batch fields.
        for (int i = 0; i < TileEntityRequester.ROWS; i++) {
            RequesterRow row = rowOf(tile, i);
            int y = top + rowY(i);
            boolean typingThis = amountInput.active() && typingRow == i;
            drawField(
                left + AMOUNT_X,
                y + 2,
                AMOUNT_W,
                10,
                typingThis ? amountInput.text() + "_" : TerminalNumbers.grouped(row.amount),
                typingThis ? SccGui.ACCENT : SccGui.TEXT,
                overAmount(mouseX, mouseY, i));
            drawField(
                left + INTERVAL_X,
                y + 2,
                INTERVAL_W,
                10,
                row.intervalSeconds() + "s",
                SccGui.TEXT,
                overInterval(mouseX, mouseY, i));
            String batchText = row.batch <= 0 ? "-" : TerminalNumbers.grouped(row.batch);
            drawField(left + BATCH_X, y + 2, BATCH_W, 10, batchText, SccGui.TEXT, overBatch(mouseX, mouseY, i));
        }

        // Controls are drawn after the fields and items so they stay readable and above item depth.
        SccButton.renderAll(controls, fontRendererObj, mouseX, mouseY);

        // Tooltips.
        List<String> tip = SccButton.tooltipAt(controls, mouseX, mouseY);
        if (tip != null && !tip.isEmpty()) {
            SccGui.tooltip(fontRendererObj, tip, mouseX, mouseY, width, height);
            return;
        }
        int rowIndex = rowAt(mouseX, mouseY);
        if (rowIndex >= 0 && tile != null) {
            RequesterRow row = rowOf(tile, rowIndex);
            if (overSlot(mouseX, mouseY, rowIndex) || overAmount(mouseX, mouseY, rowIndex)
                || overInterval(mouseX, mouseY, rowIndex) || overBatch(mouseX, mouseY, rowIndex)) {
                SccGui.tooltip(
                    fontRendererObj,
                    rowTooltip(row, rowIndex, overAmount(mouseX, mouseY, rowIndex)),
                    mouseX,
                    mouseY,
                    width,
                    height);
            }
        }
    }

    private static final class FontBox {
        // Placeholder for readability; no state is needed.
    }

    private static RequesterRow rowOf(TileEntityRequester tile, int index) {
        return tile != null ? tile.row(index) : new RequesterRow();
    }

    private static void drawField(int x, int y, int w, int h, String text, int color, boolean hover) {
        SccGui.rect(x, y, x + w, y + h, hover ? SccGui.ROW_HOVER : SccGui.INSET_BG);
        SccGui.rect(x, y, x + w, y + 1, SccGui.BORDER);
        SccGui.rect(x, y + h - 1, x + w, y + h, SccGui.BORDER);
        SccGui.rect(x, y, x + 1, y + h, SccGui.BORDER);
        SccGui.rect(x + w - 1, y, x + w, y + h, SccGui.BORDER);
        net.minecraft.client.gui.FontRenderer font = net.minecraft.client.Minecraft.getMinecraft().fontRenderer;
        if (font != null && text != null) {
            String shown = text;
            if (font.getStringWidth(shown) > w - 4) {
                shown = font.trimStringToWidth(shown, w - 4);
            }
            int tx = x + Math.max(2, (w - font.getStringWidth(shown)) / 2);
            font.drawString(shown, tx, y + 1, color, false);
        }
    }

    private void refreshControls(TileEntityRequester tile, FontBox box) {
        boolean quiet = tile != null && tile.quiet();
        for (int i = 0; i < TileEntityRequester.ROWS; i++) {
            RequesterRow row = rowOf(tile, i);
            toggles[i].icon(row.enabled ? "pause" : "play", row.enabled)
                .describe(
                    StatCollector.translateToLocal("scc.gui.requester.row.toggle"),
                    StatCollector.translateToLocal(row.enabled ? "scc.gui.requester.row.on" : "scc.gui.requester.row.off"),
                    StatCollector.translateToLocal("scc.gui.requester.row.toggle.tip"));
            minuses[i].describe(
                StatCollector.translateToLocal("scc.gui.emitter.less"),
                "",
                StatCollector.translateToLocal("scc.gui.requester.amount.tip"));
            pluses[i].describe(
                StatCollector.translateToLocal("scc.gui.emitter.more"),
                "",
                StatCollector.translateToLocal("scc.gui.requester.amount.tip"));
            intervalPrevs[i].describe(
                StatCollector.translateToLocal("scc.gui.requester.every"),
                row.intervalSeconds() + "s",
                StatCollector.translateToLocal("scc.gui.requester.interval.tip"));
            intervalNexts[i].describe(
                StatCollector.translateToLocal("scc.gui.requester.every"),
                row.intervalSeconds() + "s",
                StatCollector.translateToLocal("scc.gui.requester.interval.tip"));
            batches[i].describe(
                StatCollector.translateToLocalFormatted(
                    "scc.gui.requester.batch",
                    row.batch <= 0 ? "-" : Integer.toString(row.batch)),
                "",
                StatCollector.translateToLocal("scc.gui.requester.batch.tip"));
        }
        if (quietButton != null) {
            quietButton.glyph(quiet ? "sound_off" : "sound")
                .describe(
                    StatCollector.translateToLocal("scc.gui.requester.quiet"),
                    StatCollector.translateToLocal(quiet ? "scc.gui.requester.quiet.on" : "scc.gui.requester.quiet.off"),
                    "");
        }
    }

    private static List<String> rowTooltip(RequesterRow row, int index, boolean overAmount) {
        List<String> lines = new ArrayList<String>();
        if (row.item == null) {
            lines.add(EnumChatFormatting.WHITE + StatCollector.translateToLocal("scc.gui.requester.pick"));
            lines.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("scc.gui.requester.click"));
            return lines;
        }
        ItemStack stack = row.item.toStack(1);
        if (stack != null) {
            lines.add(EnumChatFormatting.AQUA + stack.getDisplayName());
        }
        lines.add(
            EnumChatFormatting.GRAY + StatCollector.translateToLocalFormatted(
                "scc.gui.requester.stock",
                TerminalNumbers.grouped(row.have),
                TerminalNumbers.grouped(row.amount)));
        lines.add(
            EnumChatFormatting.GRAY + StatCollector.translateToLocalFormatted(
                "scc.gui.requester.target",
                TerminalNumbers.grouped(row.amount)));
        lines.add(
            EnumChatFormatting.GOLD + StatCollector.translateToLocal("scc.gui.requester.state." + row.state));
        if (row.lastFail != null && !row.lastFail.isEmpty()) {
            lines.add(EnumChatFormatting.RED + row.lastFail);
        }
        lines.add(EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.gui.requester.click"));
        if (overAmount) {
            lines.add(EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.gui.requester.amount.tip"));
        }
        lines.add(EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.gui.requester.interval.tip"));
        return lines;
    }

    // ---------------------------------------------------------------------------------------------
    // Client actions
    // ---------------------------------------------------------------------------------------------

    private void send(int action, int row, int value, String text) {
        PartsNetwork.sendAction(menu.x(), menu.y(), menu.z(), action, row, value, text == null ? "" : text);
    }

    private void setItemClient(int row, ItemStack stack) {
        ItemKey key = stack == null ? null : ItemKey.of(stack);
        if (stack != null && key == null) {
            return;
        }
        TileEntityRequester tile = tile();
        if (tile != null) {
            tile.setItem(row, key);
        }
        send(PartsActions.REQUESTER_SET_ITEM, row, 0, key == null ? "" : TerminalItemCodec.encodeKey(key));
    }

    private void setAmountClient(int row, long amount) {
        long clamped = Math.max(1L, Math.min(RequesterRow.MAX_AMOUNT, amount));
        TileEntityRequester tile = tile();
        if (tile != null) {
            tile.setAmount(row, clamped);
        }
        send(PartsActions.REQUESTER_SET_AMOUNT, row, (int) clamped, "");
    }

    private void adjustAmountClient(int row, int direction) {
        TileEntityRequester tile = tile();
        RequesterRow data = rowOf(tile, row);
        int step = GuiShiftStep.step(isShiftKeyDown(), isCtrlKeyDown());
        long next = data.amount + (direction >= 0 ? step : -step);
        setAmountClient(row, next);
    }

    private void setIntervalClient(int row, int value) {
        int clamped = Math.max(0, Math.min(TileEntityRequester.INTERVALS.length - 1, value));
        TileEntityRequester tile = tile();
        if (tile != null) {
            tile.setInterval(row, clamped);
        }
        send(PartsActions.REQUESTER_SET_INTERVAL, row, clamped, "");
    }

    private void stepIntervalClient(int row, int direction) {
        RequesterRow data = rowOf(tile(), row);
        setIntervalClient(row, data.interval + direction);
    }

    private void setBatchClient(int row, int value) {
        int clamped = Math.max(0, Math.min(9999, value));
        TileEntityRequester tile = tile();
        if (tile != null) {
            tile.setBatch(row, clamped);
        }
        send(PartsActions.REQUESTER_SET_BATCH, row, clamped, "");
    }

    private void stepBatchClient(int row, int direction) {
        RequesterRow data = rowOf(tile(), row);
        setBatchClient(row, data.nextBatch(direction));
    }

    private void toggleClient(int row) {
        TileEntityRequester tile = tile();
        if (tile != null) {
            tile.toggle(row);
        }
        send(PartsActions.REQUESTER_TOGGLE, row, 0, "");
    }

    private void clearClient(int row) {
        TileEntityRequester tile = tile();
        if (tile != null) {
            tile.clearRow(row);
        }
        send(PartsActions.REQUESTER_CLEAR, row, 0, "");
    }

    private void quietClient() {
        TileEntityRequester tile = tile();
        if (tile != null) {
            tile.toggleQuiet();
        }
        send(PartsActions.REQUESTER_QUIET, 0, 0, "");
    }

    private static final class GuiShiftStep {

        static int step(boolean shift, boolean ctrl) {
            return shift && ctrl ? 1024 : (ctrl ? 64 : (shift ? 16 : 1));
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        int row = rowAt(mouseX, mouseY);
        if (amountInput.active()) {
            commitAmountInput();
            amountInput.cancel();
            typingRow = -1;
        }
        if (mouseButton == 0 && SccButton.clicked(controls, mouseX, mouseY)) {
            return;
        }
        if (row >= 0) {
            if (mouseButton == 1) {
                // Right-click a row clears it, as in the original window.
                clearClient(row);
                return;
            }
            if (overAmount(mouseX, mouseY, row) && mouseButton == 0) {
                setAmountClientFromTypingCancel(row);
                amountInput.begin(rowOf(tile(), row).amount);
                typingRow = row;
                return;
            }
            if (overSlot(mouseX, mouseY, row)) {
                ItemStack carried = mc == null || mc.thePlayer == null ? null
                    : mc.thePlayer.inventory.getItemStack();
                if (carried != null && carried.stackSize > 0 && carried.getItem() != null) {
                    setItemClient(row, carried);
                }
                return;
            }
            if (overBatch(mouseX, mouseY, row)) {
                stepBatchClient(row, -1);
                return;
            }
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    private void setAmountClientFromTypingCancel(int row) {
        // Starting to type on another row commits any previous input first.
        if (amountInput.active() && typingRow >= 0 && typingRow != row) {
            commitAmountInput();
            amountInput.cancel();
            typingRow = -1;
        }
    }

    private void commitAmountInput() {
        if (!amountInput.active() || typingRow < 0) {
            return;
        }
        RequesterRow data = rowOf(tile(), typingRow);
        setAmountClient(typingRow, amountInput.value(1L, RequesterRow.MAX_AMOUNT, data.amount));
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (amountInput.key(typedChar, keyCode, new Runnable() {

            @Override
            public void run() {
                commitAmountInput();
            }
        })) {
            if (!amountInput.active()) {
                typingRow = -1;
            }
            return;
        }
        if (amountInput.active()) {
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && mc != null) {
            if (amountInput.active()) {
                commitAmountInput();
                amountInput.cancel();
                typingRow = -1;
            }
            int mouseX = Mouse.getEventX() * width / mc.displayWidth;
            int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            int row = rowAt(mouseX, mouseY);
            TileEntityRequester tile = tile();
            if (row >= 0 && tile != null) {
                if (overAmount(mouseX, mouseY, row)) {
                    RequesterRow data = rowOf(tile, row);
                    int step = GuiShiftStep.step(isShiftKeyDown(), isCtrlKeyDown());
                    setAmountClient(row, data.amount + (wheel > 0 ? step : -step));
                    return;
                }
                if (overInterval(mouseX, mouseY, row)) {
                    RequesterRow data = rowOf(tile, row);
                    setIntervalClient(row, data.interval + (wheel > 0 ? 1 : -1));
                    return;
                }
                if (overBatch(mouseX, mouseY, row)) {
                    stepBatchClient(row, wheel > 0 ? 1 : -1);
                    return;
                }
            }
        }
        super.handleMouseInput();
    }
}
