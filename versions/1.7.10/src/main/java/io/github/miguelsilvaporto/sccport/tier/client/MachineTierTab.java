/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), client/screen/MachineTierClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tier.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.ModNetwork;
import io.github.miguelsilvaporto.sccport.client.SccIcons;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.tier.MachineTierInfo;
import io.github.miguelsilvaporto.sccport.tier.MachineTierMessage;
import io.github.miguelsilvaporto.sccport.tier.MachineTiers;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** The tab left of a machine window that shows the tiers the machine can reach, and raises or orders them. */
@SideOnly(Side.CLIENT)
public final class MachineTierTab {

    private static final int TAB_W = 20;
    private static final int TAB_H = 22;
    private static final int PANEL_MAX = 176;
    private static final int PANEL_MIN = 128;
    private static final int HEAD_H = 16;
    private static final int ROW_H = 26;
    private static final int FOOT_H = 12;
    private static final long ASK_MILLIS = 2500L;
    private static final long FIRST_ASK_MILLIS = 600L;

    private final GuiContainer screen;
    private final RenderItem items = new RenderItem();
    private MachineTierInfo info;
    private boolean expanded;
    private long askedAt;
    private int looks;
    private int tabX;
    private int tabY;

    public MachineTierTab(GuiContainer screen) {
        this.screen = screen;
    }

    public void receive(MachineTierInfo message) {
        if (message.window != screen.inventorySlots.windowId) {
            return;
        }
        info = message;
    }

    /** x, y, width and height of the tab, null when this window has none. */
    public int[] tabBounds() {
        return info == null ? null : new int[] { tabX, tabY, TAB_W, TAB_H };
    }

    /** x, y, width and height of the open panel, or null. */
    public int[] panelBounds() {
        return info == null || !expanded ? null : new int[] { panelX(), panelY(), panelW(), panelH() };
    }

    private int panelW() {
        return Math.max(PANEL_MIN, Math.min(PANEL_MAX, tabX - 4));
    }

    private int panelH() {
        return HEAD_H + Math.max(1, info.rows.size()) * ROW_H + FOOT_H;
    }

    private boolean below() {
        return tabX - 4 < PANEL_MIN;
    }

    private int panelX() {
        return Math.max(2, below() ? Math.min(tabX, screen.width - panelW() - 2) : tabX - panelW() - 2);
    }

    private int panelY() {
        return Math.max(2, Math.min(below() ? tabY + TAB_H + 2 : tabY, screen.height - panelH() - 2));
    }

    private static boolean inside(int[] area, int x, int y) {
        return area != null && x >= area[0] && x < area[0] + area[2] && y >= area[1] && y < area[1] + area[3];
    }

    private MachineTierInfo.Row rowAt(int x, int y) {
        if (!inside(panelBounds(), x, y)) {
            return null;
        }
        int row = y < panelY() + HEAD_H ? -1 : (y - panelY() - HEAD_H) / ROW_H;
        return row >= 0 && row < info.rows.size() ? info.rows.get(row) : null;
    }

    private void ask(int action, int tier) {
        askedAt = System.currentTimeMillis();
        ModNetwork.askTiers(screen.inventorySlots.windowId, action, tier);
    }

    public void toggle() {
        expanded = !expanded;
        if (expanded) {
            ask(MachineTierMessage.INFO, 0);
        }
    }

    /** @return true when the click was for the tab or its panel */
    public boolean mouseClicked(int x, int y, int button) {
        if (info == null) {
            return false;
        }
        if (button == 0 && inside(tabBounds(), x, y)) {
            SccButton.clickSound();
            toggle();
            return true;
        }
        if (!expanded) {
            return false;
        }
        MachineTierInfo.Row row = rowAt(x, y);
        if (row != null && button == 0) {
            SccButton.clickSound();
            if (row.state != MachineTiers.State.UNKNOWN) {
                boolean ready = row.state == MachineTiers.State.READY;
                ask(ready ? MachineTierMessage.RAISE : MachineTierMessage.ORDER, row.tier.ordinal());
                expanded = !ready || info.lens;
            }
            return true;
        }
        if (inside(panelBounds(), x, y)) {
            return true;
        }
        expanded = false;
        return false;
    }

    /** @return true when Escape closed the panel */
    public boolean escape() {
        boolean was = expanded;
        expanded = false;
        return was;
    }

    private String key(String name) {
        return (info.lens ? "scc.gui.lensup." : "scc.gui.machinetier.") + name;
    }

    private static int rgb(SccTier tier) {
        return tier == SccTier.BASIC ? 0xFFE0A63A : 0xFF000000 | tier.color();
    }

    private static String name(SccTier tier) {
        return I18n.format("scc.tier." + tier.id());
    }

    public void draw(int left, int top, FontRenderer font, int mouseX, int mouseY) {
        tabX = left;
        tabY = top;
        long now = System.currentTimeMillis();
        if (info == null) {
            // The window can be on the screen a moment before the server knows it is open.
            if (looks < 3 && now - askedAt > FIRST_ASK_MILLIS) {
                looks++;
                ask(MachineTierMessage.LOOK, 0);
            }
            return;
        }
        if (expanded && now - askedAt > (checking() ? FIRST_ASK_MILLIS : ASK_MILLIS)) {
            ask(MachineTierMessage.INFO, 0);
        }
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glTranslatef(0.0F, 0.0F, 320.0F);
            drawTab(inside(tabBounds(), mouseX, mouseY));
            if (expanded) {
                drawPanel(font, mouseX, mouseY);
            }
            List<String> tip = tooltip(mouseX, mouseY);
            if (tip != null) {
                GL11.glDisable(GL11.GL_LIGHTING);
                SccGui.tooltip(font, tip, mouseX, mouseY, screen.width, screen.height);
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private boolean checking() {
        for (MachineTierInfo.Row row : info.rows) {
            if (row.state == MachineTiers.State.UNKNOWN) {
                return true;
            }
        }
        return false;
    }

    private void drawTab(boolean hover) {
        boolean top = info.rows.isEmpty();
        SccGui.tab(tabX, tabY, TAB_W, TAB_H, expanded, hover);
        boolean ready = false;
        for (MachineTierInfo.Row row : info.rows) {
            ready |= row.state == MachineTiers.State.READY;
        }
        if (ready && !expanded) {
            float wave = 0.5F + 0.5F * (float) Math.sin(System.currentTimeMillis() / 300.0D);
            int next = rgb(info.rows.get(0).tier);
            SccGui.outline(tabX, tabY, TAB_W, TAB_H, (int) (60.0F + 120.0F * wave) << 24 | next & 0xFFFFFF);
        }
        SccGui.rect(tabX + 3, tabY + TAB_H - 4, tabX + TAB_W - 3, tabY + TAB_H - 2, rgb(info.now));
        SccIcons.draw("tier_up", tabX, tabY, TAB_W, TAB_H - 3, top ? SccIcons.Look.DIM : SccIcons.Look.NORMAL);
    }

    private void drawPanel(FontRenderer font, int mouseX, int mouseY) {
        int x = panelX();
        int y = panelY();
        int w = panelW();
        SccGui.panel(x, y, w, panelH(), SccGui.BG);
        font.drawString(I18n.format(key("title")), x + 6, y + 4, SccGui.WARN);
        String now = name(info.now);
        font.drawString(now, x + w - 6 - font.getStringWidth(now), y + 4, rgb(info.now));
        SccGui.rect(x + 4, y + HEAD_H - 2, x + w - 4, y + HEAD_H - 1, SccGui.HEADER_LINE);
        if (info.rows.isEmpty()) {
            font.drawString(I18n.format(key("max")), x + 8, y + HEAD_H + 9, SccGui.MUTED);
        }
        MachineTierInfo.Row over = rowAt(mouseX, mouseY);
        for (int i = 0; i < info.rows.size(); i++) {
            MachineTierInfo.Row row = info.rows.get(i);
            drawRow(
                font,
                row,
                x,
                y + HEAD_H + i * ROW_H,
                w,
                row == over ? SccGui.ROW_HOVER : i % 2 == 1 ? SccGui.ROW_ALT : 0);
        }
        SccGui.fittedText(font, I18n.format(key("hint")), x + 6, y + panelH() - FOOT_H + 1, w - 12, SccGui.MUTED);
    }

    private void drawRow(FontRenderer font, MachineTierInfo.Row row, int x, int y, int w, int back) {
        int color = rgb(row.tier);
        if (back != 0) {
            SccGui.rect(x + 2, y, x + w - 2, y + ROW_H - 1, back);
        }
        SccGui.rect(x + 3, y + 2, x + 6, y + ROW_H - 3, color);
        SccGui.rect(x + 4, y + 3, x + 5, y + ROW_H - 4, 0x60FFFFFF);
        int iconX = x + w - 16;
        SccIcons.draw(
            icon(row.state),
            iconX,
            y + 6,
            12,
            12,
            row.state == MachineTiers.State.UNKNOWN ? SccIcons.Look.DIM : SccIcons.Look.NORMAL);
        int stoneX = iconX - 2 - row.stones.size() * 17;
        int textW = Math.max(30, stoneX - (x + 10) - 2);
        SccGui.fittedText(font, name(row.tier), x + 10, y + 4, textW, color);
        SccGui.fittedText(
            font,
            I18n.format("scc.gui.machinetier." + word(row.state)),
            x + 10,
            y + 14,
            textW,
            tone(row.state));
        Minecraft mc = Minecraft.getMinecraft();
        for (MachineTierInfo.Stone stone : row.stones) {
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            SccGui.item(items, font, mc.getTextureManager(), stone.stack, stoneX, y + 5);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_LIGHTING);
            if (stone.need > 1) {
                SccGui.count(font, stoneX, y + 5, String.valueOf(stone.need), false);
            }
            if (row.state != MachineTiers.State.UNKNOWN && stone.have < stone.need) {
                SccGui.rect(stoneX, y + 5, stoneX + 16, y + 21, 0x88101822);
            }
            stoneX += 17;
        }
    }

    private static String icon(MachineTiers.State state) {
        switch (state) {
            case READY:
                return "check";
            case CRAFT:
                return "craft";
            case MISSING:
                return "close";
            default:
                return "clock";
        }
    }

    private static String word(MachineTiers.State state) {
        switch (state) {
            case READY:
                return "ready";
            case CRAFT:
                return "craft";
            case MISSING:
                return "missing";
            case ORDERED:
                return "ordered";
            default:
                return "checking";
        }
    }

    private static int tone(MachineTiers.State state) {
        switch (state) {
            case READY:
                return SccGui.GOOD;
            case CRAFT:
                return SccGui.WARN;
            case MISSING:
                return SccGui.BAD;
            case ORDERED:
                return SccGui.ACCENT;
            default:
                return SccGui.MUTED;
        }
    }

    private List<String> tooltip(int mouseX, int mouseY) {
        List<String> lines = new ArrayList<String>();
        if (inside(tabBounds(), mouseX, mouseY)) {
            lines.add(EnumChatFormatting.GOLD + I18n.format(key("tab")));
            lines.add(EnumChatFormatting.GRAY + I18n.format("scc.gui.machinetier.now", name(info.now)));
            lines.add(EnumChatFormatting.DARK_GRAY + I18n.format(key(info.rows.isEmpty() ? "max" : "tab.click")));
            return lines;
        }
        MachineTierInfo.Row row = rowAt(mouseX, mouseY);
        if (row == null) {
            return null;
        }
        lines.add(EnumChatFormatting.WHITE + I18n.format("scc.gui.machinetier.row", name(info.now), name(row.tier)));
        for (MachineTierInfo.Stone stone : row.stones) {
            lines.add(
                EnumChatFormatting.GRAY + I18n.format(
                    "scc.gui.machinetier.stone",
                    stone.need,
                    stone.stack.getDisplayName(),
                    row.state == MachineTiers.State.UNKNOWN ? "?" : Long.toString(stone.have)));
        }
        String click = row.state == MachineTiers.State.READY ? "click.now"
            : row.state == MachineTiers.State.ORDERED ? "click.ordered"
                : row.state == MachineTiers.State.UNKNOWN ? "checking" : "click.order";
        lines.add(
            (row.state == MachineTiers.State.READY ? EnumChatFormatting.GREEN : EnumChatFormatting.DARK_GRAY)
                + I18n.format(key(click)));
        return lines;
    }
}
