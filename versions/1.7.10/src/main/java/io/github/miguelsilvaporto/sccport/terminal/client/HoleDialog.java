/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Throw-into-the-black-hole dialog adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/HoleDialog.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.item.ItemStack;

import org.lwjgl.input.Keyboard;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.HoleRules;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;
import io.github.miguelsilvaporto.sccport.terminal.TerminalTool;
import io.github.miguelsilvaporto.sccport.terminal.network.HoleInfoMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalToolMessage;

/**
 * Overlay of the terminal that throws one item into the network's black hole. It always asks the
 * server first and always needs a confirmation click before anything is destroyed.
 */
@SideOnly(Side.CLIENT)
public final class HoleDialog {

    public static final int W = 216;
    public static final int H = 164;

    private final int terminalX;
    private final int terminalY;
    private final int terminalZ;
    private final List<SccButton> buttons = new ArrayList<SccButton>();
    private boolean open;
    private int screenWidth;
    private int screenHeight;
    private int x;
    private int y;
    private String itemKey = "";
    private boolean carried;
    private ItemStack icon;
    private HoleInfoMessage info;
    private int mode = HoleRules.MODE_STACK;
    private String typed = "";
    private boolean armed;
    private SccButton one;
    private SccButton stack;
    private SccButton all;
    private SccButton confirm;

    public HoleDialog(int terminalX, int terminalY, int terminalZ) {
        this.terminalX = terminalX;
        this.terminalY = terminalY;
        this.terminalZ = terminalZ;
    }

    public boolean isOpen() {
        return open;
    }

    public boolean typing() {
        return open && mode == HoleRules.MODE_TYPED;
    }

    /** Starts on the cursor item (the item the player carries in the window). */
    public void openCarried(ItemStack cursor, int screenWidth, int screenHeight) {
        if (cursor == null || cursor.getItem() == null) {
            openHint(screenWidth, screenHeight);
            return;
        }
        start("", true, cursor.copy(), screenWidth, screenHeight);
    }

    /** Starts without an item: shows what the black hole is and what to do. */
    public void openHint(int screenWidth, int screenHeight) {
        start("", false, null, screenWidth, screenHeight);
    }

    /** Starts on a stored item under the mouse. */
    public void openNetwork(ItemKey key, int screenWidth, int screenHeight) {
        if (key == null) {
            return;
        }
        String encoded = TerminalItemCodec.encodeKey(key);
        if (encoded == null || encoded.isEmpty()) {
            return;
        }
        start(encoded, false, key.toStack(1), screenWidth, screenHeight);
    }

    private void start(String key, boolean carriedItem, ItemStack stack, int width, int height) {
        itemKey = key == null ? "" : key;
        carried = carriedItem;
        icon = stack;
        info = null;
        mode = HoleRules.MODE_STACK;
        typed = "";
        armed = false;
        screenWidth = width;
        screenHeight = height;
        x = Math.max(2, (width - W) / 2);
        y = Math.max(2, (height - H) / 2);
        open = true;
        layout();
        ask();
    }

    public void close() {
        open = false;
        info = null;
        armed = false;
    }

    private boolean hasItem() {
        return carried || !itemKey.isEmpty();
    }

    private void layout() {
        buttons.clear();
        int row = y + 84;
        one = new SccButton(TerminalPanelScreen.tr("scc.gui.hole.one"), new Runnable() {

            @Override
            public void run() {
                pick(HoleRules.MODE_ONE);
            }
        }).bounds(x + 8, row, 30, 14);
        stack = new SccButton(TerminalPanelScreen.tr("scc.gui.hole.stack"), new Runnable() {

            @Override
            public void run() {
                pick(HoleRules.MODE_STACK);
            }
        }).bounds(x + 41, row, 46, 14);
        all = new SccButton(TerminalPanelScreen.tr("scc.gui.hole.all"), new Runnable() {

            @Override
            public void run() {
                pick(HoleRules.MODE_ALL);
            }
        }).bounds(x + 90, row, 40, 14);
        confirm = new SccButton("", new Runnable() {

            @Override
            public void run() {
                fire();
            }
        }).bounds(x + 8, y + H - 22, 140, 16)
            .alert(true);
        SccButton cancel = new SccButton(TerminalPanelScreen.tr("scc.gui.hole.cancel"), new Runnable() {

            @Override
            public void run() {
                close();
            }
        }).bounds(x + W - 64, y + H - 22, 56, 16);
        if (hasItem()) {
            buttons.add(one);
            buttons.add(stack);
            buttons.add(all);
            buttons.add(confirm);
        }
        buttons.add(cancel);
    }

    private void pick(int nextMode) {
        if (nextMode == HoleRules.MODE_TYPED) {
            typed = "";
        }
        mode = nextMode;
        armed = false;
    }

    private long amount() {
        long free = info == null ? 0L : info.getFree();
        int maxStack = icon == null || icon.getItem() == null ? 1 : Math.max(1, icon.getMaxStackSize());
        return HoleRules.amount(mode, free, maxStack, typed);
    }

    private boolean ready() {
        return info != null && HoleRules.ready(info.isHole(), info.isAllowed(), amount());
    }

    private void ask() {
        Minecraft mc = Minecraft.getMinecraft();
        int source = carried ? TerminalTool.HOLE_CARRIED : TerminalTool.HOLE_NETWORK;
        NetworkMessageGuard.sendToServer(
            SccPort.network,
            TerminalToolMessage.holeAsk(terminalX, terminalY, terminalZ, source, itemKey),
            mc == null ? null : mc.thePlayer);
    }

    private void fire() {
        if (!open || !ready()) {
            return;
        }
        if (!risks().isEmpty() && !armed) {
            armed = true;
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        int source = carried ? TerminalTool.HOLE_CARRIED : TerminalTool.HOLE_NETWORK;
        NetworkMessageGuard.sendToServer(
            SccPort.network,
            TerminalToolMessage.holeDump(terminalX, terminalY, terminalZ, source, carried ? "" : itemKey, amount()),
            mc == null ? null : mc.thePlayer);
        info = null;
        armed = false;
        typed = "";
    }

    private List<String> risks() {
        List<String> lines = new ArrayList<String>(3);
        if (icon == null || icon.getItem() == null) {
            return lines;
        }
        if (icon.isItemEnchanted()) {
            lines.add(TerminalPanelScreen.tr("scc.gui.hole.warn.enchanted"));
        }
        if (icon.hasDisplayName()) {
            lines.add(TerminalPanelScreen.tr("scc.gui.hole.warn.named"));
        }
        return lines;
    }

    /** Receives the server answer for this dialog; a successful throw closes it. */
    public void receive(HoleInfoMessage message) {
        if (!open || message == null || !message.isValid()) {
            return;
        }
        if (message.isCarried() != carried || !message.getKey()
            .equals(carried ? "" : itemKey)) {
            return;
        }
        if (message.getThrown() > 0L) {
            close();
        } else {
            info = message;
            armed = false;
        }
    }

    public void render(FontRenderer font, int mouseX, int mouseY, int screenWidth, int screenHeight) {
        if (!open || font == null) {
            return;
        }
        if (screenWidth != this.screenWidth || screenHeight != this.screenHeight) {
            this.screenWidth = screenWidth;
            this.screenHeight = screenHeight;
            this.x = Math.max(2, (screenWidth - W) / 2);
            this.y = Math.max(2, (screenHeight - H) / 2);
            layout();
        }
        SccGui.rect(0, 0, screenWidth, screenHeight, SccGui.MODAL_VEIL);
        SccGui.panel(x, y, W, H, SccGui.BG);
        SccGui.header(x + 1, y + 1, W - 2, 14);
        String title = TerminalPanelScreen.tr("scc.gui.hole.title");
        font.drawString(title, x + (W - font.getStringWidth(title)) / 2, y + 4, SccGui.BAD, false);
        int line = y + 20;
        if (hasItem() && icon != null) {
            drawIcon(font, icon, x + 8, line);
            SccGui.clippedText(font, icon.getDisplayName(), x + 28, line + 4, 180, SccGui.TEXT);
        }
        line += 20;
        line = status(font, line);
        if (hasItem()) {
            one.selected(mode == HoleRules.MODE_ONE);
            stack.selected(mode == HoleRules.MODE_STACK);
            all.selected(mode == HoleRules.MODE_ALL);
            SccGui.lightInset(x + 134, y + 83, 74, 16);
            if (mode == HoleRules.MODE_TYPED) {
                SccGui.outline(x + 134, y + 83, 74, 16, SccGui.ACCENT);
            }
            String text = typed.isEmpty() ? TerminalPanelScreen.tr("scc.gui.hole.amount.hint") : typed;
            font.drawString(text, x + 136, y + 87, typed.isEmpty() ? SccGui.HINT_TEXT : SccGui.TEXT, false);
            long amount = amount();
            int infoY = y + 102;
            if (info != null && info.isHole()) {
                long fe = saturatedMultiply(amount, info.getPerItem());
                font.drawString(
                    TerminalPanelScreen.tr("scc.gui.hole.fe", SccGui.num(fe)),
                    x + 8,
                    infoY,
                    SccGui.MUTED,
                    false);
            }
            infoY += 10;
            List<String> risks = risks();
            if (!risks.isEmpty()) {
                SccGui.clippedText(font, risks.get(0), x + 8, infoY, 200, SccGui.WARN);
                infoY += 10;
            }
            SccGui.clippedText(font, TerminalPanelScreen.tr("scc.gui.hole.gone"), x + 8, infoY, 200, SccGui.BAD);
            confirm.active(ready());
            confirm.label(
                armed ? TerminalPanelScreen.tr("scc.gui.hole.confirm.again")
                    : TerminalPanelScreen.tr("scc.gui.hole.confirm", SccGui.num(amount)));
        } else {
            wrap(
                font,
                TerminalPanelScreen.tr("scc.gui.hole.noitem", HoleKey.keyName()),
                x + 8,
                line + 4,
                200,
                SccGui.MUTED);
        }
        SccButton.renderAll(buttons, font, mouseX, mouseY);
        if (hasItem() && mouseX >= x + 8 && mouseX < x + W - 8 && mouseY >= y + 102 && mouseY < y + 132) {
            List<String> risks = risks();
            if (!risks.isEmpty()) {
                SccGui.tooltip(font, risks, mouseX, mouseY, screenWidth, screenHeight);
            }
        }
    }

    private int status(FontRenderer font, int line) {
        if (info == null) {
            font.drawString(TerminalPanelScreen.tr("scc.gui.hole.asking"), x + 8, line, SccGui.MUTED, false);
            return line + 10;
        }
        if (!info.isHole()) {
            return wrap(font, TerminalPanelScreen.tr("scc.gui.hole.none"), x + 8, line, 200, SccGui.BAD);
        }
        font.drawString(TerminalPanelScreen.tr("scc.gui.hole.at", info.getWhere()), x + 8, line, SccGui.GOOD, false);
        line += 10;
        if (!info.isAllowed()) {
            font.drawString(TerminalPanelScreen.tr("scc.gui.hole.denied"), x + 8, line, SccGui.BAD, false);
            line += 10;
        }
        if (!hasItem()) {
            return line;
        }
        String freeKey = carried ? "scc.gui.hole.hand" : "scc.gui.hole.free";
        font.drawString(TerminalPanelScreen.tr(freeKey, SccGui.num(info.getFree())), x + 8, line, SccGui.TEXT, false);
        line += 10;
        if (info.getReserved() > 0L) {
            font.drawString(
                TerminalPanelScreen.tr("scc.gui.hole.reserved", SccGui.num(info.getReserved())),
                x + 8,
                line,
                SccGui.RESERVED,
                false);
            line += 10;
        }
        return line;
    }

    private static int wrap(FontRenderer font, String text, int x, int y, int width, int color) {
        int lineY = y;
        for (Object part : font.listFormattedStringToWidth(text, width)) {
            font.drawString(String.valueOf(part), x, lineY, color, false);
            lineY += 10;
        }
        return lineY;
    }

    private static long saturatedMultiply(long count, int perItem) {
        if (count <= 0L || perItem <= 0) {
            return 0L;
        }
        if (count > Long.MAX_VALUE / perItem) {
            return Long.MAX_VALUE;
        }
        return count * perItem;
    }

    private void drawIcon(FontRenderer font, ItemStack stack, int ix, int iy) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            return;
        }
        SccGui.slot(ix - 1, iy - 1);
        ItemLight.gui();
        org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        net.minecraft.client.renderer.entity.RenderItem render = new net.minecraft.client.renderer.entity.RenderItem();
        render.renderItemAndEffectIntoGUI(font, mc.getTextureManager(), stack, ix, iy);
        net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
    }

    public boolean mouseClicked(int mouseX, int mouseY, int mouseButton, int screenWidth, int screenHeight) {
        if (!open) {
            return false;
        }
        if (hasItem() && mouseX >= x + 134 && mouseX < x + W - 8 && mouseY >= y + 83 && mouseY < y + 99) {
            mode = HoleRules.MODE_TYPED;
            armed = false;
            if (mouseButton == 1) {
                typed = "";
            }
            return true;
        }
        for (SccButton button : buttons) {
            if (button.click(mouseX, mouseY)) {
                return true;
            }
        }
        if (mouseX < x || mouseX >= x + W || mouseY < y || mouseY >= y + H) {
            close();
        }
        return true;
    }

    /** Handles keys while the dialog is open; returns false only when it is closed. */
    public boolean keyTyped(char typedChar, int keyCode) {
        if (!open) {
            return false;
        }
        if (keyCode == Keyboard.KEY_ESCAPE) {
            close();
            return true;
        }
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
            fire();
            return true;
        }
        if (keyCode == Keyboard.KEY_BACK) {
            if (mode == HoleRules.MODE_TYPED && !typed.isEmpty()) {
                typed = HoleRules.backspace(typed);
                armed = false;
            }
            return true;
        }
        if (hasItem() && typedChar >= '0' && typedChar <= '9') {
            if (mode != HoleRules.MODE_TYPED) {
                typed = "";
            }
            mode = HoleRules.MODE_TYPED;
            typed = HoleRules.typeDigit(typed, typedChar);
            armed = false;
        }
        return true;
    }
}
