/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Common window chrome adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/screen/SccContainerScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.inventory.Container;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.TerminalLayout;

/**
 * Base class of the mod's container windows. It owns the shared chrome: moving frame light and
 * corner marks, opening fade and sweep on the window and its rail, left rail of buttons,
 * tooltips with the original colours and the generic button list. The Storage Connector and the
 * controller extend this later just like the terminal does.
 */
@SideOnly(Side.CLIENT)
public abstract class SccContainerScreen<T extends Container> extends GuiContainer {

    protected static final int GRIP = TerminalLayout.GRIP_SIZE;
    protected static final int RAIL_BTN = 16;
    protected static final int RAIL_STEP = 18;
    protected static final int RAIL_W = 22;
    protected static final int RAIL_GAP = 2;

    protected int titleLabelX = 8;
    protected int titleLabelY = 4;
    protected long openedAt;

    protected final List<SccButton> buttons = new ArrayList<SccButton>();
    private final List<SccButton> railButtons = new ArrayList<SccButton>();

    protected SccContainerScreen(T container) {
        super(container);
    }

    protected String windowKey() {
        return getClass().getSimpleName();
    }

    protected String windowTitle() {
        return "";
    }

    protected boolean starFrame() {
        return true;
    }

    protected int frameRgb() {
        return SccGui.ACCENT & 0xFFFFFF;
    }

    protected String frameBadge() {
        return null;
    }

    protected boolean hasRail() {
        return false;
    }

    protected int leftGutter() {
        return hasRail() ? 24 : 0;
    }

    protected int railLeft() {
        return guiLeft - 2 - RAIL_W;
    }

    protected SccButton rail(SccButton button) {
        if (button != null) {
            button.bounds(railLeft() + 3, guiTop + 3 + railButtons.size() * RAIL_STEP, RAIL_BTN, RAIL_BTN);
            railButtons.add(button);
        }
        return button;
    }

    protected void clearRail() {
        railButtons.clear();
    }

    protected void railGap() {
        railButtons.add(null);
    }

    protected int railHeight() {
        int size = railButtons.size();
        while (size > 0 && railButtons.get(size - 1) == null) {
            size--;
        }
        return size == 0 ? 0 : size * RAIL_STEP + 4;
    }

    /** Rectangle covered by the opening fade's rail band; null when there is no rail. */
    protected int[] railFadeBounds() {
        int height = railHeight();
        return height <= 0 ? null : new int[] { railLeft(), guiTop, RAIL_W, height };
    }

    protected SccButton addButton(SccButton button) {
        if (button != null) {
            buttons.add(button);
        }
        return button;
    }

    protected void clearButtons() {
        buttons.clear();
    }

    protected void renderButtons(int mouseX, int mouseY) {
        if (fontRendererObj != null) {
            SccButton.renderAll(buttons, fontRendererObj, mouseX, mouseY);
        }
    }

    protected boolean clickButtons(int mouseX, int mouseY, int mouseButton) {
        return mouseButton == 0 && SccButton.clicked(buttons, mouseX, mouseY);
    }

    protected boolean drawButtonTooltip(int mouseX, int mouseY) {
        List<String> lines = SccButton.tooltipAt(buttons, mouseX, mouseY);
        if (lines != null && !lines.isEmpty()) {
            drawTooltip(lines, mouseX, mouseY);
            return true;
        }
        return false;
    }

    protected boolean clickRail(int mouseX, int mouseY, int mouseButton) {
        return mouseButton == 0 && SccButton.clicked(railButtons, mouseX, mouseY);
    }

    protected boolean drawRailTooltip(int mouseX, int mouseY) {
        List<String> lines = SccButton.tooltipAt(railButtons, mouseX, mouseY);
        if (lines != null && !lines.isEmpty()) {
            drawTooltip(lines, mouseX, mouseY);
            return true;
        }
        return false;
    }

    @Override
    public void initGui() {
        super.initGui();
        openedAt = System.currentTimeMillis();
    }

    protected void drawTitle() {
        String title = windowTitle();
        if (title == null || title.isEmpty() || fontRendererObj == null) {
            return;
        }
        int maxWidth = xSize - titleLabelX * 2;
        String badge = starFrame() ? frameBadge() : null;
        if (badge != null && !badge.isEmpty()) {
            maxWidth -= fontRendererObj.getStringWidth(badge) + 6;
        }
        SccGui.clippedText(fontRendererObj, title, titleLabelX, titleLabelY, Math.max(0, maxWidth), SccGui.ACCENT);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        drawTitle();
    }

    /**
     * Draws the screen-specific background first, then the shared frame light, rail panel and
     * buttons. The opening fade is laid over everything by {@link #drawScreen}.
     */
    @Override
    protected final void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        drawWindowBackground(partialTicks, mouseX, mouseY);
        drawWindowChrome(mouseX, mouseY);
    }

    protected abstract void drawWindowBackground(float partialTicks, int mouseX, int mouseY);

    protected void drawWindowChrome(int mouseX, int mouseY) {
        if (fontRendererObj == null) {
            return;
        }
        if (starFrame()) {
            int rgb = frameRgb();
            StarFx.frame(guiLeft, guiTop, xSize, ySize, rgb);
            StarFx.badge(fontRendererObj, frameBadge(), guiLeft + xSize - 8, guiTop + 4, rgb);
        }
        int height = railHeight();
        if (hasRail() && height > 0) {
            SccGui.panel(railLeft(), guiTop, RAIL_W, height, SccGui.BG);
            SccButton.renderAll(railButtons, fontRendererObj, mouseX, mouseY);
        }
        renderButtons(mouseX, mouseY);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        super.drawScreen(mouseX, mouseY, partialTicks);
        // GuiContainer ends with the item light switched on, which darkens every text and rectangle drawn after it.
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        drawOverlay(mouseX, mouseY);
        drawOpeningFade();
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        RenderHelper.enableStandardItemLighting();
    }

    /** Subclasses draw popups and their own tooltips here, after the slots and before the fade. */
    protected void drawOverlay(int mouseX, int mouseY) {}

    protected boolean windowFadeEnabled() {
        try {
            return TerminalClientConfig.get()
                .isWindowFade();
        } catch (Throwable ignored) {
            return true;
        }
    }

    private void drawOpeningFade() {
        if (openedAt <= 0L || !windowFadeEnabled()) {
            return;
        }
        long now = System.currentTimeMillis();
        WindowFade.render(true, openedAt, now, guiLeft, guiTop, xSize, ySize);
        int[] rail = railFadeBounds();
        if (rail != null) {
            WindowFade.render(true, openedAt, now, rail[0], rail[1], rail[2], rail[3]);
        }
    }

    protected void drawTooltip(List<String> lines, int mouseX, int mouseY) {
        SccGui.tooltip(fontRendererObj, lines, mouseX, mouseY, width, height);
    }

    @Override
    protected void drawHoveringText(List<String> lines, int mouseX, int mouseY, FontRenderer font) {
        SccGui.tooltip(font, lines, mouseX, mouseY, width, height);
    }

    protected int gripX() {
        return guiLeft + xSize - GRIP;
    }

    protected int gripY() {
        return guiTop + ySize - GRIP;
    }

    protected boolean overGrip(double mouseX, double mouseY) {
        return mouseX >= gripX() && mouseX < gripX() + GRIP && mouseY >= gripY() && mouseY < gripY() + GRIP;
    }

    /** Three 2x2 dots of the lower-right resize grip as in the original. */
    public static int[][] gripDots(int gripX, int gripY) {
        return TerminalLayout.gripDots(gripX, gripY);
    }

    protected void renderGripDots(boolean active) {
        int color = active ? SccGui.ACCENT : SccGui.BORDER;
        for (int[] dot : gripDots(gripX(), gripY())) {
            SccGui.rect(dot[0], dot[1], dot[0] + 2, dot[1] + 2, color);
        }
    }

    protected void renderSizePreview(int left, int top, int width, int height, String label) {
        int color = SccGui.ACCENT;
        SccGui.rect(left, top, left + width, top + 1, color);
        SccGui.rect(left, top + height - 1, left + width, top + height, color);
        SccGui.rect(left, top, left + 1, top + height, color);
        SccGui.rect(left + width - 1, top, left + width, top + height, color);
        if (label != null && !label.isEmpty() && fontRendererObj != null) {
            int labelWidth = fontRendererObj.getStringWidth(label);
            SccGui.rect(
                left + width - labelWidth - 7,
                top + height - 13,
                left + width - 2,
                top + height - 2,
                SccGui.PLATE_BG);
            fontRendererObj.drawString(label, left + width - labelWidth - 4, top + height - 11, color);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (clickRail(mouseX, mouseY, mouseButton) || clickButtons(mouseX, mouseY, mouseButton)) {
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }
}
