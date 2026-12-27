/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Button drawing rules adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/screen/SccButton.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.util.EnumChatFormatting;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.SccIcons;

/** Small canvas button shared by every SCC window: raised or tab, hover, alert pulse and tooltip. */
@SideOnly(Side.CLIENT)
public final class SccButton {

    private final String label;
    private final Runnable action;
    private int x;
    private int y;
    private int width;
    private int height;
    private String glyph;
    private String icon;
    private boolean dim;
    private boolean active = true;
    private boolean selected;
    private boolean tabStyle;
    private boolean alert;
    private boolean hidden;
    private List<String> tipLines = Collections.emptyList();

    public SccButton(String label, Runnable action) {
        this.label = label == null ? "" : label;
        this.action = action == null ? new Runnable() {

            @Override
            public void run() {}
        } : action;
    }

    public SccButton bounds(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        return this;
    }

    public SccButton glyph(String glyph) {
        this.glyph = glyph;
        return this;
    }

    /** One of the coloured icons of {@link SccIcons} instead of a glyph. */
    public SccButton icon(String icon) {
        this.icon = icon;
        this.dim = false;
        return this;
    }

    /** Like {@link #icon(String)} for a switch: greyish while it is off. */
    public SccButton icon(String icon, boolean on) {
        this.icon = icon;
        this.dim = !on;
        return this;
    }

    public SccButton selected(boolean selected) {
        this.selected = selected;
        return this;
    }

    public SccButton active(boolean active) {
        this.active = active;
        return this;
    }

    public SccButton tabStyle(boolean tabStyle) {
        this.tabStyle = tabStyle;
        return this;
    }

    public SccButton alert(boolean alert) {
        this.alert = alert;
        return this;
    }

    public SccButton hidden(boolean hidden) {
        this.hidden = hidden;
        return this;
    }

    public SccButton tipLines(List<String> lines) {
        this.tipLines = lines == null ? Collections.<String>emptyList() : new ArrayList<String>(lines);
        return this;
    }

    public SccButton describe(String title, String state, String help) {
        List<String> lines = new ArrayList<String>(3);
        lines.add(EnumChatFormatting.WHITE + (title == null ? "" : title));
        if (state != null && !state.isEmpty()) {
            lines.add((selected ? EnumChatFormatting.GOLD : EnumChatFormatting.AQUA) + state);
        }
        if (help != null && !help.isEmpty()) {
            lines.add(EnumChatFormatting.GRAY + help);
        }
        return tipLines(lines);
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isSelected() {
        return selected;
    }

    public boolean isHidden() {
        return hidden;
    }

    public List<String> tooltipLines() {
        return tipLines;
    }

    public boolean isOver(int mouseX, int mouseY) {
        return !hidden && mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    public boolean click(int mouseX, int mouseY) {
        if (!active || !isOver(mouseX, mouseY)) {
            return false;
        }
        clickSound();
        action.run();
        return true;
    }

    public static void clickSound() {
        SccSounds.uiClick();
    }

    public static void renderAll(List<SccButton> buttons, FontRenderer font, int mouseX, int mouseY) {
        if (buttons == null) {
            return;
        }
        for (SccButton button : buttons) {
            if (button != null) {
                button.render(font, mouseX, mouseY);
            }
        }
    }

    public static List<String> tooltipAt(List<SccButton> buttons, int mouseX, int mouseY) {
        if (buttons == null) {
            return null;
        }
        for (SccButton button : buttons) {
            if (button != null && button.isOver(mouseX, mouseY)) {
                if (!button.tipLines.isEmpty()) {
                    return button.tipLines;
                }
                return null;
            }
        }
        return null;
    }

    public static boolean clicked(List<SccButton> buttons, int mouseX, int mouseY) {
        if (buttons == null) {
            return false;
        }
        for (SccButton button : buttons) {
            if (button != null && button.click(mouseX, mouseY)) {
                return true;
            }
        }
        return false;
    }

    public void render(FontRenderer font, int mouseX, int mouseY) {
        if (hidden) {
            return;
        }
        boolean hover = isOver(mouseX, mouseY);
        if (tabStyle) {
            SccGui.tab(x, y, width, height, selected, hover);
            int color = !active ? SccGui.GLYPH_OFF : (selected ? SccGui.GLYPH_ON : SccGui.GLYPH);
            if (SccGui.hasGlyph(glyph)) {
                SccGui.glyph(glyph, x, y, width, height, color);
            } else if (font != null) {
                SccGui.clippedText(font, label, x + 2, y + 3, width - 4, color);
            }
            return;
        }
        int top = selected ? SccGui.BTN_SEL_TOP : SccGui.BTN_TOP;
        int bottom = selected ? SccGui.BTN_SEL_BOT : SccGui.BTN_BOT;
        if (!active) {
            top = SccGui.BTN_OFF_TOP;
            bottom = SccGui.BTN_OFF_BOT;
        } else if (hover) {
            top = selected ? SccGui.BTN_SEL_HOVER_TOP : SccGui.BTN_HOVER_TOP;
            bottom = selected ? SccGui.BTN_SEL_HOVER_BOT : SccGui.BTN_HOVER_BOT;
        }
        if (alert && active) {
            top = alertColor(top);
            bottom = alertColor(bottom);
        }
        SccGui.raised(x, y, width, height, top, bottom, selected ? SccGui.ACCENT : SccGui.BORDER);
        int color = !active ? SccGui.MUTED : (selected ? SccGui.BTN_SEL_TEXT : SccGui.TEXT);
        if (alert && active) {
            color = SccGui.BTN_SEL_TEXT;
        }
        if (SccIcons.has(icon)) {
            SccIcons.Look look = !active ? SccIcons.Look.DISABLED
                : dim ? SccIcons.Look.DIM : SccIcons.Look.NORMAL;
            if (font != null && !label.isEmpty() && width >= 40) {
                drawIconWithLabel(font, look, color);
            } else {
                SccIcons.draw(icon, x, y, width, height, look);
            }
        } else if (SccGui.hasGlyph(glyph)) {
            SccGui.glyph(glyph, x, y, width, height, color);
        } else if (font != null && !label.isEmpty()) {
            int textWidth = width - 4;
            SccGui.clippedText(font, label, x + 2, y + (height - 8) / 2, textWidth, color);
        }
    }

    /** Icon on the left and the centred label on the right, as in the original wide buttons. */
    private void drawIconWithLabel(FontRenderer font, SccIcons.Look look, int color) {
        int size = Math.min(height, 16);
        SccIcons.draw(icon, x + 2, y + (height - size) / 2, size, size, look);
        int offset = size + 2;
        int maxWidth = width - 6 - offset;
        if (maxWidth <= 0) {
            return;
        }
        int raw = font.getStringWidth(label);
        float scale = raw <= maxWidth ? 1.0F : Math.max(0.7F, (float) maxWidth / raw);
        int allowed = (int) (maxWidth / scale);
        String shown = raw > allowed ? font.trimStringToWidth(label, allowed) : label;
        if (shown.isEmpty()) {
            return;
        }
        float drawn = font.getStringWidth(shown) * scale;
        float centerX = x + offset + (width - offset) / 2.0F;
        org.lwjgl.opengl.GL11.glPushMatrix();
        try {
            org.lwjgl.opengl.GL11.glTranslatef(
                centerX - drawn / 2.0F,
                y + (height - 8) / 2.0F + 8.0F * (1.0F - scale) / 2.0F,
                0.0F);
            org.lwjgl.opengl.GL11.glScalef(scale, scale, 1.0F);
            font.drawString(shown, 0, 0, color, true);
        } finally {
            org.lwjgl.opengl.GL11.glPopMatrix();
        }
    }

    private static float pulse() {
        double value = (System.currentTimeMillis() % 1400L) / 1400.0D;
        return (float) (0.5D - 0.5D * Math.cos(value * Math.PI * 2.0D));
    }

    private static int alertColor(int color) {
        float amount = 0.35F + 0.45F * pulse();
        int red = mix(color >> 16 & 0xFF, SccGui.BAD >> 16 & 0xFF, amount);
        int green = mix(color >> 8 & 0xFF, SccGui.BAD >> 8 & 0xFF, amount);
        int blue = mix(color & 0xFF, SccGui.BAD & 0xFF, amount);
        return 0xFF000000 | red << 16 | green << 8 | blue;
    }

    private static int mix(int from, int to, float amount) {
        return Math.round(from + (to - from) * amount);
    }
}
