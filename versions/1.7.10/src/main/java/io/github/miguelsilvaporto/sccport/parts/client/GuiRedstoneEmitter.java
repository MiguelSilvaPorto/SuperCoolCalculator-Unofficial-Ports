/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Redstone Emitter window layout and interactions adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), client/screen/RedstoneEmitterScreen.java.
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
import io.github.miguelsilvaporto.sccport.parts.EmitterMenu;
import io.github.miguelsilvaporto.sccport.parts.PartsActions;
import io.github.miguelsilvaporto.sccport.parts.PartsNetwork;
import io.github.miguelsilvaporto.sccport.parts.RedstoneEmitterLogic;
import io.github.miguelsilvaporto.sccport.parts.TileEntityRedstoneEmitter;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;
import io.github.miguelsilvaporto.sccport.terminal.TerminalNumbers;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;

@SideOnly(Side.CLIENT)
public class GuiRedstoneEmitter extends SccContainerScreen<EmitterMenu> {

    private static final int IMAGE_W = 176;
    private static final int IMAGE_H = 202;
    private static final int STAGE_Y = 18;
    private static final int STAGE_H = 44;
    private static final int SLOT_X = 14;
    private static final int SLOT_Y = 31;
    private static final int BAR_X = 40;
    private static final int BAR_Y = 35;
    private static final int BAR_W = 104;
    private static final int BAR_H = 8;
    private static final int AMOUNT_Y = 66;

    private final EmitterMenu menu;
    private final List<SccButton> controls = new ArrayList<SccButton>();
    private SccButton minusButton;
    private SccButton plusButton;
    private SccButton leastButton;
    private SccButton mostButton;
    private final AmountInput amountInput = new AmountInput();

    public GuiRedstoneEmitter(EmitterMenu menu, InventoryPlayer inventory) {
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
        return StatCollector.translateToLocal("scc.gui.emitter.title");
    }

    @Override
    protected int frameRgb() {
        return SccGui.ACCENT & 0xFFFFFF;
    }

    private TileEntityRedstoneEmitter tile() {
        if (mc == null || mc.theWorld == null) {
            return null;
        }
        try {
            if (!mc.theWorld.blockExists(menu.x(), menu.y(), menu.z())) {
                return null;
            }
            net.minecraft.tileentity.TileEntity tile = mc.theWorld.getTileEntity(menu.x(), menu.y(), menu.z());
            return tile instanceof TileEntityRedstoneEmitter ? (TileEntityRedstoneEmitter) tile : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Override
    public void initGui() {
        super.initGui();
        controls.clear();
        clearRail();
        final int left = guiLeft;
        final int top = guiTop;
        leastButton = rail(new SccButton(StatCollector.translateToLocal("scc.gui.emitter.mode.least"), new Runnable() {

            @Override
            public void run() {
                setModeClient(RedstoneEmitterLogic.MODE_AT_LEAST);
            }
        }).icon("at_least"));
        mostButton = rail(new SccButton(StatCollector.translateToLocal("scc.gui.emitter.mode.most"), new Runnable() {

            @Override
            public void run() {
                setModeClient(RedstoneEmitterLogic.MODE_AT_MOST);
            }
        }).icon("at_most"));
        minusButton = addControl(
            new SccButton("-", new Runnable() {

                @Override
                public void run() {
                    changeAmountClient(-AmountInput.step(isShiftKeyDown(), isCtrlKeyDown()));
                }
            }).glyph("minus")
                .bounds(left + 8, top + AMOUNT_Y, 14, 14));
        plusButton = addControl(
            new SccButton("+", new Runnable() {

                @Override
                public void run() {
                    changeAmountClient(AmountInput.step(isShiftKeyDown(), isCtrlKeyDown()));
                }
            }).glyph("plus")
                .bounds(left + IMAGE_W - 22, top + AMOUNT_Y, 14, 14));
    }

    private SccButton addControl(SccButton button) {
        controls.add(button);
        return button;
    }

    private void refreshButtons(TileEntityRedstoneEmitter tile) {
        int mode = tile == null ? 0 : tile.mode();
        if (leastButton != null) {
            leastButton.selected(mode == RedstoneEmitterLogic.MODE_AT_LEAST)
                .describe(
                    StatCollector.translateToLocal("scc.gui.emitter.mode"),
                    StatCollector.translateToLocal("scc.gui.emitter.mode.least"),
                    StatCollector.translateToLocal("scc.gui.emitter.mode.tip"));
        }
        if (mostButton != null) {
            mostButton.selected(mode == RedstoneEmitterLogic.MODE_AT_MOST)
                .describe(
                    StatCollector.translateToLocal("scc.gui.emitter.mode"),
                    StatCollector.translateToLocal("scc.gui.emitter.mode.most"),
                    StatCollector.translateToLocal("scc.gui.emitter.mode.tip"));
        }
        String stepTip = StatCollector.translateToLocal("scc.gui.emitter.step.tip");
        if (minusButton != null) {
            minusButton.describe(StatCollector.translateToLocal("scc.gui.emitter.less"), "", stepTip);
        }
        if (plusButton != null) {
            plusButton.describe(StatCollector.translateToLocal("scc.gui.emitter.more"), "", stepTip);
        }
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        refreshButtons(tile());
        int left = guiLeft;
        int top = guiTop;
        SccGui.panel(left, top, IMAGE_W, IMAGE_H, SccGui.BG);
        SccGui.header(left + 1, top + 1, IMAGE_W - 2, 14);
        StarFx.stage(left + 7, top + STAGE_Y, IMAGE_W - 14, STAGE_H, frameRgb(), menu.x() * 31L + menu.y() * 17L + menu.z());
        SccGui.inset(left + SLOT_X - 1, top + SLOT_Y - 1, 18, 18);
        SccGui.rect(left + SLOT_X, top + SLOT_Y, left + SLOT_X + 16, top + SLOT_Y + 16, SccGui.INSET_BG);
        drawBarFrame(left, top);
        SccGui.inset(left + 24, top + AMOUNT_Y, IMAGE_W - 48, 14);
        SccGui.slotsAround(left + EmitterMenu.INV_X, top + EmitterMenu.INV_Y, 9, 3);
        SccGui.slotsAround(left + EmitterMenu.INV_X, top + EmitterMenu.HOTBAR_Y, 9, 1);
    }

    private static void drawBarFrame(int left, int top) {
        SccGui.inset(left + BAR_X, top + BAR_Y, BAR_W, BAR_H);
    }

    private boolean overStage(int mouseX, int mouseY) {
        return mouseX >= guiLeft + 7 && mouseX < guiLeft + IMAGE_W - 7
            && mouseY >= guiTop + STAGE_Y
            && mouseY < guiTop + STAGE_Y + STAGE_H;
    }

    private boolean overSlot(int mouseX, int mouseY) {
        return mouseX >= guiLeft + SLOT_X - 1 && mouseX < guiLeft + SLOT_X + 17
            && mouseY >= guiTop + SLOT_Y - 1
            && mouseY < guiTop + SLOT_Y + 17;
    }

    private boolean overAmountField(int mouseX, int mouseY) {
        return mouseX >= guiLeft + 24 && mouseX < guiLeft + IMAGE_W - 24
            && mouseY >= guiTop + AMOUNT_Y
            && mouseY < guiTop + AMOUNT_Y + 14;
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        TileEntityRedstoneEmitter tile = tile();
        refreshButtons(tile);
        int left = guiLeft;
        int top = guiTop;
        ItemKey key = tile == null ? null : tile.item();
        long amount = tile == null ? RedstoneEmitterLogic.DEFAULT_AMOUNT : tile.amount();
        long have = tile == null ? 0L : tile.have();
        int mode = tile == null ? RedstoneEmitterLogic.MODE_AT_LEAST : tile.mode();
        boolean lit = tile != null && tile.lit();

        // Slot contents.
        RenderHelper.enableGUIStandardItemLighting();
        try {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            if (key != null) {
                ItemStack icon = key.toStack(1);
                if (icon != null && icon.getItem() != null) {
                    itemRender.renderItemAndEffectIntoGUI(
                        fontRendererObj,
                        mc.getTextureManager(),
                        icon,
                        left + SLOT_X,
                        top + SLOT_Y);
                }
            } else {
                SccGui.glyph("plus", left + SLOT_X + 2, top + SLOT_Y + 2, 12, 12, SccGui.MUTED);
            }
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }

        // Item name and signal state.
        String name;
        if (key != null) {
            ItemStack stack = key.toStack(1);
            name = stack == null ? "?" : stack.getDisplayName();
        } else {
            name = StatCollector.translateToLocal("scc.gui.emitter.pick.short");
        }
        SccGui.clippedText(
            fontRendererObj,
            name,
            left + BAR_X,
            top + STAGE_Y + 4,
            BAR_W + 4,
            key == null ? SccGui.MUTED : SccGui.TEXT);

        // Stock bar: the actual stock is filled, the target is a vertical marker; the active side
        // of the threshold is shaded.
        long scale = Math.max(1L, Math.max(amount, have) * 5L / 4L);
        float haveRatio = Math.max(0.0F, Math.min(1.0F, (float) have / (float) scale));
        float targetRatio = Math.max(0.0F, Math.min(1.0F, (float) amount / (float) scale));
        int innerX = left + BAR_X + 1;
        int innerY = top + BAR_Y + 1;
        int innerW = BAR_W - 2;
        int innerH = BAR_H - 2;
        int activeRgb = (lit ? SccGui.GOOD : SccGui.ACCENT) & 0xFFFFFF;
        int targetX = innerX + Math.round(innerW * targetRatio);
        if (mode == RedstoneEmitterLogic.MODE_AT_LEAST) {
            SccGui.rect(innerX, innerY, targetX, innerY + innerH, StarFx.argb(activeRgb, 0.16F));
        } else {
            SccGui.rect(targetX, innerY, innerX + innerW, innerY + innerH, StarFx.argb(activeRgb, 0.16F));
        }
        if (haveRatio > 0.0F) {
            StarFx.glassBar(innerX, innerY, innerW, innerH, haveRatio, activeRgb);
        }
        SccGui.rect(targetX - 1, top + BAR_Y - 1, targetX + 1, top + BAR_Y + BAR_H + 1, SccGui.ACCENT);
        SccGui.rect(targetX - 2, top + BAR_Y - 2, targetX + 2, top + BAR_Y - 1, SccGui.ACCENT);

        String haveText = StatCollector.translateToLocalFormatted(
            "scc.gui.emitter.have",
            TerminalNumbers.grouped(have));
        SccGui.clippedText(fontRendererObj, haveText, left + BAR_X, top + BAR_Y + BAR_H + 4, BAR_W - 30, SccGui.MUTED);
        String signalText = StatCollector.translateToLocal(lit ? "scc.gui.emitter.on" : "scc.gui.emitter.off");
        SccGui.clippedText(
            fontRendererObj,
            signalText,
            left + BAR_X + BAR_W - 28,
            top + BAR_Y + BAR_H + 4,
            30,
            lit ? SccGui.GOOD : SccGui.MUTED);

        // Amount field.
        String amountText = amountInput.active() ? amountInput.text() + "_" : TerminalNumbers.grouped(amount);
        int color = amountInput.active() ? SccGui.ACCENT : SccGui.TEXT;
        if (fontRendererObj != null) {
            String shown = amountText;
            if (fontRendererObj.getStringWidth(shown) > IMAGE_W - 54) {
                shown = fontRendererObj.trimStringToWidth(shown, IMAGE_W - 54);
            }
            fontRendererObj.drawString(
                shown,
                left + (IMAGE_W - fontRendererObj.getStringWidth(shown)) / 2,
                top + AMOUNT_Y + 3,
                color,
                false);
        }

        SccButton.renderAll(controls, fontRendererObj, mouseX, mouseY);

        // Tooltips.
        List<String> tip = SccButton.tooltipAt(controls, mouseX, mouseY);
        if (tip != null && !tip.isEmpty()) {
            SccGui.tooltip(fontRendererObj, tip, mouseX, mouseY, width, height);
            return;
        }
        if (overAmountField(mouseX, mouseY)) {
            SccGui.tooltip(
                fontRendererObj,
                java.util.Collections.singletonList(StatCollector.translateToLocal("scc.gui.emitter.wheel.tip")),
                mouseX,
                mouseY,
                width,
                height);
            return;
        }
        if (overSlot(mouseX, mouseY) || overStage(mouseX, mouseY)) {
            List<String> lines = new ArrayList<String>();
            if (key == null) {
                lines.add(EnumChatFormatting.WHITE + StatCollector.translateToLocal("scc.gui.emitter.pick"));
            } else {
                ItemStack stack = key.toStack(1);
                if (stack != null) {
                    lines.add(EnumChatFormatting.WHITE + stack.getDisplayName());
                }
                lines.add(EnumChatFormatting.GRAY + haveText);
                String threshold = StatCollector.translateToLocalFormatted(
                    mode == RedstoneEmitterLogic.MODE_AT_LEAST ? "scc.gui.emitter.atleast"
                        : "scc.gui.emitter.atmost",
                    TerminalNumbers.grouped(amount));
                lines.add(EnumChatFormatting.GOLD + threshold);
                lines.add(EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.gui.emitter.clear"));
            }
            SccGui.tooltip(fontRendererObj, lines, mouseX, mouseY, width, height);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Actions
    // ---------------------------------------------------------------------------------------------

    private void send(int action, int a, int b, String text) {
        PartsNetwork.sendAction(menu.x(), menu.y(), menu.z(), action, a, b, text == null ? "" : text);
    }

    private void setItemClient(ItemStack stack) {
        ItemKey key = stack == null ? null : ItemKey.of(stack);
        if (stack != null && key == null) {
            return;
        }
        TileEntityRedstoneEmitter tile = tile();
        if (tile != null) {
            tile.setItem(key);
        }
        send(PartsActions.EMITTER_SET_ITEM, 0, 0, key == null ? "" : TerminalItemCodec.encodeKey(key));
    }

    private void setAmountClient(long value) {
        long clamped = RedstoneEmitterLogic.clampAmount(value);
        TileEntityRedstoneEmitter tile = tile();
        if (tile != null) {
            tile.setAmount(clamped);
        }
        send(PartsActions.EMITTER_SET_AMOUNT, 0, (int) clamped, "");
    }

    private void changeAmountClient(long delta) {
        TileEntityRedstoneEmitter tile = tile();
        long current = tile == null ? RedstoneEmitterLogic.DEFAULT_AMOUNT : tile.amount();
        setAmountClient(current + delta);
    }

    private void commitAmountInput() {
        TileEntityRedstoneEmitter tile = tile();
        long fallback = tile == null ? RedstoneEmitterLogic.DEFAULT_AMOUNT : tile.amount();
        setAmountClient(amountInput.value(0L, RedstoneEmitterLogic.MAX_AMOUNT, fallback));
    }

    private void setModeClient(int mode) {
        int normalized = RedstoneEmitterLogic.normalizeMode(mode);
        TileEntityRedstoneEmitter tile = tile();
        if (tile != null) {
            tile.setMode(normalized);
        }
        send(PartsActions.EMITTER_SET_MODE, normalized, 0, "");
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (amountInput.active() && !overAmountField(mouseX, mouseY)) {
            commitAmountInput();
            amountInput.cancel();
        }
        if (mouseButton == 0 && SccButton.clicked(controls, mouseX, mouseY)) {
            return;
        }
        if (overAmountField(mouseX, mouseY) && mouseButton == 0) {
            TileEntityRedstoneEmitter tile = tile();
            amountInput.begin(tile == null ? RedstoneEmitterLogic.DEFAULT_AMOUNT : tile.amount());
            return;
        }
        if (overSlot(mouseX, mouseY)) {
            if (mouseButton == 1) {
                setItemClient(null);
                return;
            }
            if (mouseButton == 0) {
                ItemStack carried = mc == null || mc.thePlayer == null ? null
                    : mc.thePlayer.inventory.getItemStack();
                if (carried != null && carried.stackSize > 0 && carried.getItem() != null) {
                    setItemClient(carried);
                }
                return;
            }
        }
        if (mouseButton == 1 && overStage(mouseX, mouseY)) {
            setItemClient(null);
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && mc != null) {
            int mouseX = Mouse.getEventX() * width / mc.displayWidth;
            int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            if (overAmountField(mouseX, mouseY) || overStage(mouseX, mouseY) && !overSlot(mouseX, mouseY)) {
                if (amountInput.active()) {
                    commitAmountInput();
                    amountInput.cancel();
                }
                int step = AmountInput.step(isShiftKeyDown(), isCtrlKeyDown());
                changeAmountClient(wheel > 0 ? step : -step);
                return;
            }
        }
        super.handleMouseInput();
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (amountInput.key(typedChar, keyCode, new Runnable() {

            @Override
            public void run() {
                commitAmountInput();
            }
        })) {
            return;
        }
        if (amountInput.active()) {
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }
}
