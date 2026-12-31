/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Small single line field for the order list and blueprint windows, using the port's search
 * input model and the SCC palette. Written for this port.
 */
package io.github.miguelsilvaporto.sccport.order.client;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.TerminalSearchInput;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;

/** One single line text field with placeholder, filter and clipboard keys. */
@SideOnly(Side.CLIENT)
public final class OrderTextField {

    public interface Filter {

        boolean allowed(char c);
    }

    private final TerminalSearchInput input;
    private Filter filter;
    private boolean focused;

    public OrderTextField(int maxLength) {
        this.input = new TerminalSearchInput(maxLength);
    }

    public OrderTextField filter(Filter filter) {
        this.filter = filter;
        return this;
    }

    public String getText() {
        return input.getText();
    }

    public void setText(String value) {
        input.setText(value == null ? "" : value);
    }

    public void clear() {
        input.clear();
    }

    public boolean isFocused() {
        return focused;
    }

    public void setFocused(boolean value) {
        focused = value;
    }

    public boolean isBlank() {
        return input.getText()
            .trim()
            .isEmpty();
    }

    /** Handles typing, clipboard and editing keys; returns true when the field consumed the key. */
    public boolean keyTyped(char typed, int keyCode) {
        if (!focused) {
            return false;
        }
        if (keyCode == 14) {
            input.backspace();
            return true;
        }
        if (keyCode == 211) {
            input.delete();
            return true;
        }
        if (GuiScreen.isCtrlKeyDown()) {
            if (keyCode == 30) {
                input.selectAll();
                return true;
            }
            if (keyCode == 46) {
                if (input.hasSelection()) {
                    GuiScreen.setClipboardString(input.getText());
                }
                return true;
            }
            if (keyCode == 47) {
                input.paste(GuiScreen.getClipboardString());
                return true;
            }
            if (keyCode == 45) {
                if (input.hasSelection()) {
                    GuiScreen.setClipboardString(input.getText());
                }
                input.clear();
                return true;
            }
            if (keyCode == 28 || keyCode == 156) {
                return false;
            }
        }
        if (typed < 32 || typed == 127) {
            return false;
        }
        if (filter != null && !filter.allowed(typed)) {
            return true;
        }
        input.typeChar(typed);
        return true;
    }

    /** Draws the field at x,y with the given width and height. */
    public void draw(FontRenderer font, int x, int y, int width, int height, String placeholder, int mouseX,
        int mouseY) {
        SccGui.inset(x, y, width, height);
        if (focused) {
            SccGui.outline(x - 1, y - 1, width + 2, height + 2, SccGui.ACCENT);
        }
        String text = input.getText();
        int color = SccGui.TEXT;
        String shown = text;
        if (shown.isEmpty()) {
            if (placeholder != null && !placeholder.isEmpty()) {
                SccGui.clippedText(font, placeholder, x + 3, y + (height - 8) / 2, width - 6, SccGui.HINT_TEXT);
            }
        } else {
            SccGui.clippedText(font, shown, x + 3, y + (height - 8) / 2, width - 6, color);
        }
        if (focused && (System.currentTimeMillis() / 500L) % 2L == 0L) {
            int textWidth = font == null ? 0 : font.getStringWidth(shown);
            int caretX = x + 3 + Math.min(width - 5, textWidth);
            SccGui.rect(caretX, y + 3, caretX + 1, y + height - 3, SccGui.TEXT);
        }
    }

    /** True when a click at the given point is inside the field. */
    public boolean activated(int x, int y, int width, int height, int mouseX, int mouseY) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }
}
