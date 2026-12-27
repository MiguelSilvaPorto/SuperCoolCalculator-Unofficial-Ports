package io.github.miguelsilvaporto.sccport.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;

/** Small flat button of the SCC look; modelled after SccButton of Super Cool Calculator 1.7.3 (MIT, XxRonaldxX). */
public final class SccButton {

    public int x;
    public int y;
    public int w;
    public int h;
    public String glyph;
    public String icon;
    public String label;
    public String role;
    public boolean selected;
    public boolean alert;
    private final Runnable action;

    public SccButton(String role, Runnable action) {
        this.role = role;
        this.action = action;
    }

    public SccButton icon(String icon) {
        this.icon = icon;
        return this;
    }

    public SccButton bounds(int x, int y, int w, int h) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        return this;
    }

    public boolean isOver(int mouseX, int mouseY) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    public boolean click(int mouseX, int mouseY) {
        if (isOver(mouseX, mouseY)) {
            Minecraft minecraft = Minecraft.getMinecraft();
            if (minecraft.thePlayer != null) {
                minecraft.thePlayer.playSound("gui.button.click", 0.7F, 1.0F);
            }
            action.run();
            return true;
        }
        return false;
    }

    public void render(FontRenderer font, int mouseX, int mouseY) {
        boolean hover = isOver(mouseX, mouseY);
        int top = selected ? SccGui.BTN_SEL_TOP : SccGui.BTN_TOP;
        int bottom = selected ? SccGui.BTN_SEL_BOT : SccGui.BTN_BOT;
        if (hover) {
            top = selected ? SccGui.BTN_SEL_HOVER_TOP : SccGui.BTN_HOVER_TOP;
            bottom = selected ? SccGui.BTN_SEL_HOVER_BOT : SccGui.BTN_HOVER_BOT;
        }
        int border = selected ? SccGui.ACCENT : (hover ? SccGui.ACCENT : SccGui.BORDER);
        SccGui.raised(x, y, w, h, top, bottom, border);
        int textColor = selected ? SccGui.BTN_SEL_TEXT : SccGui.TEXT;
        if (icon != null && SccIcons.has(icon)) {
            SccIcons.draw(icon, x, y, w, h);
        } else if (glyph != null && SccGui.hasGlyph(glyph)) {
            SccGui.glyph(glyph, x, y, w, h, textColor);
        } else if (label != null && !label.isEmpty()) {
            int width = font.getStringWidth(label);
            int drawX = x + (w - width) / 2;
            int drawY = y + (h - 8) / 2 + 1;
            if (width > w - 2) {
                drawX = x + 1;
            }
            font.drawStringWithShadow(label, drawX, drawY, textColor);
        }
    }
}
