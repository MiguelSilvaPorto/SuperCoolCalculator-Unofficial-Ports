/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Shared chrome of the terminal's own windows (network check, machines, recent orders, hidden
 * items, settings and the black hole dialog), adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), client/screen/SccPanelScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.ItemStack;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.window.client.FittedDraw;

/**
 * Base of every standalone panel opened from the terminal bar. The terminal stays open behind
 * it; closing returns to the parent screen without closing the player's container.
 */
@SideOnly(Side.CLIENT)
public abstract class TerminalPanelScreen extends SizedScreen {

    protected static final int HEADER_H = 16;
    protected static final int FOOTER_H = 24;

    protected final GuiScreen parent;
    protected final List<SccButton> buttons = new ArrayList<SccButton>();
    protected final RenderItem itemRender = new RenderItem();
    protected int panelW;
    protected int panelH;
    protected int left;
    protected int top;
    protected long openedAt;
    protected FittedDraw fitted;

    protected TerminalPanelScreen(GuiScreen parent) {
        this.parent = parent;
    }

    protected abstract String windowTitle();

    protected abstract int preferredWidth();

    protected abstract int preferredHeight();

    /** Computes all slot and row positions for the current panel rectangle. */
    protected abstract void layout();

    protected abstract void renderBody(int mouseX, int mouseY, float partialTicks);

    /** Body click after the footer buttons; return true when the click was used. */
    protected boolean clickBody(int mouseX, int mouseY, int mouseButton) {
        return false;
    }

    /** Mouse wheel inside the window; direction is +1 for down. */
    protected boolean scrollBody(int direction) {
        return false;
    }

    /** Keyboard after Escape and the text field; return true when the key was used. */
    protected boolean keyBody(char typedChar, int keyCode) {
        return false;
    }

    /** Lines of the extra tooltip at the mouse, or null. */
    protected List<String> tooltipAt(int mouseX, int mouseY) {
        return null;
    }

    /** Extra lines shown beside the buttons' own tooltips (for example a search field hint). */
    protected List<String> customTooltip(List<String> buttonTip, int mouseX, int mouseY) {
        return buttonTip != null ? buttonTip : tooltipAt(mouseX, mouseY);
    }

    protected int contentTop() {
        return top + HEADER_H + 2;
    }

    protected int contentBottom() {
        return top + panelH - FOOTER_H;
    }

    @Override
    public int[] windowBounds() {
        return new int[] { left, top, panelW, panelH };
    }

    @Override
    public int wantedGuiScale() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.displayWidth <= 0 || mc.displayHeight <= 0) {
            return 0;
        }
        int chosen = chosenGuiScale();
        return chosen > 0 ? SccGuiScale.wanted(chosen, 0, 0)
            : wantedGuiScaleFor(
                mc.displayWidth,
                mc.displayHeight,
                preferredWidth(),
                preferredHeight(),
                SccGuiScale.base());
    }

    /** Scale wanted by a child panel; the original panels use the player's scale unless they ask for one. */
    static int wantedGuiScaleFor(int displayWidth, int displayHeight, int preferredWidth, int preferredHeight,
        int base) {
        return SccGuiScale.wantedFor(displayWidth, displayHeight, 0, 0, base);
    }

    @Override
    public final void initGui() {
        int wanted = wantedGuiScale();
        if (wanted > 0 && SccGuiScale.apply(wanted)) {
            return;
        }
        super.initGui();
        panelW = Math.max(120, Math.min(width - 8, preferredWidth()));
        panelH = Math.max(80, Math.min(height - 8, preferredHeight()));
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        fitted = new FittedDraw(fontRendererObj);
        openedAt = System.currentTimeMillis();
        buttons.clear();
        layout();
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
    }

    @Override
    public final void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        if (fitted == null || panelW <= 0) {
            initGui();
            if (fitted == null) {
                return;
            }
        }
        SccGui.panel(left, top, panelW, panelH, SccGui.BG);
        SccGui.header(left + 1, top + 1, panelW - 2, HEADER_H - 2);
        fitted.reset();
        String title = windowTitle();
        if (title != null && !title.isEmpty()) {
            fitted.text(title, left + 8, top + 4, panelW - 16, SccGui.ACCENT);
        }
        renderBody(mouseX, mouseY, partialTicks);
        SccButton.renderAll(buttons, fontRendererObj, mouseX, mouseY);
        WindowFade.render(openedAt, left, top, panelW, panelH);
        drawTooltips(mouseX, mouseY);
    }

    private void drawTooltips(int mouseX, int mouseY) {
        List<String> tip = customTooltip(SccButton.tooltipAt(buttons, mouseX, mouseY), mouseX, mouseY);
        if (tip == null || tip.isEmpty()) {
            String cut = fitted == null ? null : fitted.cutTooltipAt(mouseX, mouseY);
            if (cut != null && !cut.isEmpty()) {
                tip = java.util.Collections.singletonList(cut);
            }
        }
        if (tip != null && !tip.isEmpty()) {
            SccGui.tooltip(fontRendererObj, tip, mouseX, mouseY, width, height);
        }
    }

    @Override
    public final void handleMouseInput() {
        int wheel = org.lwjgl.input.Mouse.getEventDWheel();
        if (wheel != 0) {
            int direction = wheel > 0 ? -1 : 1;
            if (scrollBody(direction)) {
                return;
            }
        }
        super.handleMouseInput();
    }

    @Override
    protected final void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (SccButton.clicked(buttons, mouseX, mouseY)) {
            return;
        }
        if (clickBody(mouseX, mouseY, mouseButton)) {
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == 1) {
            closeScreen();
            return;
        }
        if (keyBody(typedChar, keyCode)) {
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    /** Returns to the terminal without closing its container. */
    protected void closeScreen() {
        if (mc != null) {
            mc.displayGuiScreen(parent);
        }
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    protected static boolean inside(int mouseX, int mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    /** Localizes a key, using its arguments only when at least one is present. */
    public static String tr(String key, String... args) {
        if (key == null || key.isEmpty()) {
            return "";
        }
        if (args != null) {
            for (String arg : args) {
                if (arg != null && !arg.isEmpty()) {
                    return net.minecraft.client.resources.I18n.format(key, (Object[]) args);
                }
            }
        }
        return net.minecraft.client.resources.I18n.format(key);
    }

    /** Resolves a registry name into an item stack for list icons, or null. */
    protected static ItemStack stackOf(String registryName) {
        if (registryName == null || registryName.isEmpty()) {
            return null;
        }
        try {
            Object block = net.minecraft.block.Block.blockRegistry.getObject(registryName);
            net.minecraft.item.Item item = block instanceof net.minecraft.block.Block
                ? net.minecraft.item.Item.getItemFromBlock((net.minecraft.block.Block) block)
                : null;
            if (item == null) {
                Object found = net.minecraft.item.Item.itemRegistry.getObject(registryName);
                if (found instanceof net.minecraft.item.Item) {
                    item = (net.minecraft.item.Item) found;
                }
            }
            return item == null ? null : new net.minecraft.item.ItemStack(item);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /** Draws an item into the window with the GUI light on and restores the GL state after. */
    protected void drawItemStack(ItemStack stack, int x, int y) {
        if (stack == null || stack.getItem() == null) {
            return;
        }
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        ItemLight.gui();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
        this.zLevel = 200.0F;
        this.itemRender.zLevel = 200.0F;
        this.itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x, y);
        this.zLevel = 0.0F;
        this.itemRender.zLevel = 0.0F;
        RenderHelper.disableStandardItemLighting();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        if (!depth) {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
        }
    }

    /** Clips drawing to a rectangle; returns false when the scissor box could not be set. */
    protected boolean beginScissor(int x, int y, int w, int h) {
        try {
            net.minecraft.client.gui.ScaledResolution resolution = new net.minecraft.client.gui.ScaledResolution(
                mc,
                mc.displayWidth,
                mc.displayHeight);
            int scale = Math.max(1, resolution.getScaleFactor());
            GL11.glPushAttrib(GL11.GL_SCISSOR_BIT);
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(x * scale, mc.displayHeight - (y + h) * scale, w * scale, h * scale);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    protected void endScissor() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glPopAttrib();
    }

    /** Draws a vertical scrollbar when the list needs more rows than fit. */
    protected void drawScroll(int x, int y, int height, int count, int visible, int scroll) {
        if (count <= visible || visible <= 0 || count <= 0) {
            return;
        }
        int thumbH = Math.max(10, height * visible / count);
        int max = count - visible;
        int thumbY = y + (height - thumbH) * Math.min(scroll, max) / max;
        SccGui.rect(x, y, x + 4, y + height, SccGui.SCROLL_TRACK);
        SccGui.rect(x + 1, thumbY + 1, x + 3, thumbY + thumbH - 1, SccGui.SCROLL_THUMB);
    }

    protected FontRenderer font() {
        return fontRendererObj;
    }
}
