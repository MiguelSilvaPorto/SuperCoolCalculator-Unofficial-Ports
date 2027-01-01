/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Common window chrome adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/screen/SccContainerScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.terminal.TerminalLayout;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;
import io.github.miguelsilvaporto.sccport.tier.client.MachineTierTab;
import io.github.miguelsilvaporto.sccport.window.client.FittedDraw;

/**
 * Base class of the mod's container windows. It owns the shared chrome: moving frame light and
 * corner marks, opening fade and sweep on the window and its rail, left rail of buttons,
 * tooltips with the original colours and the generic button list. The Storage Connector and the
 * controller extend this later just like the terminal does.
 */
@SideOnly(Side.CLIENT)
public abstract class SccContainerScreen<T extends Container> extends GuiContainer implements ScaledWindow {

    protected static final int GRIP = TerminalLayout.GRIP_SIZE;
    protected static final int RAIL_BTN = 16;
    protected static final int RAIL_STEP = 18;
    protected static final int RAIL_W = 22;
    protected static final int RAIL_GAP = 2;
    protected static final int HEADER_H = 15;
    protected static final int PIN = 13;

    protected int titleLabelX = 8;
    protected int titleLabelY = 4;
    protected long openedAt;
    private FittedDraw fittedText;
    private boolean tooltipShown;
    private boolean windowDragging;
    private double windowGrabX;
    private double windowGrabY;
    private boolean sizing;
    private double sizeFromX;
    private double sizeFromY;
    private int sizeFrom;
    private int sizeWant;

    protected final List<SccButton> buttons = new ArrayList<SccButton>();
    private final List<SccButton> railButtons = new ArrayList<SccButton>();

    protected SccContainerScreen(T container) {
        super(container);
        NeiWindowGap.ensure();
    }

    /** Windows that read their own grip (the terminal) draw it and call the sizing helpers themselves. */
    protected boolean ownGrip() {
        return false;
    }

    /** True while a popup or menu hides the chrome hover and tooltips of the window. */
    protected boolean modalOpen() {
        return false;
    }

    /** GUI scale this window wants while open, 0 when the player's own scale fits it. */
    @Override
    public int wantedGuiScale() {
        return SccGuiScale.wanted(
            TerminalClientConfig.get()
                .getWindowGuiScale(windowKey()),
            xSize,
            ySize);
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
        fittedText = new FittedDraw(fontRendererObj);
        if (openedAt <= 0L) {
            openedAt = System.currentTimeMillis();
        }
        applySavedWindowPosition();
    }

    /** Shared fitted-text drawer; cut texts keep their full wording for tooltips. */
    protected FittedDraw text() {
        if (fittedText == null || fittedText.font() != fontRendererObj) {
            fittedText = new FittedDraw(fontRendererObj);
        }
        return fittedText;
    }

    protected void drawTitle() {
        String title = windowTitle();
        if (title == null || title.isEmpty() || fontRendererObj == null) {
            return;
        }
        int maxWidth = Math.max(0, xSize - titleLabelX * 2);
        String badge = starFrame() ? frameBadge() : null;
        if (badge != null && !badge.isEmpty()) {
            maxWidth = Math.max(0, maxWidth - fontRendererObj.getStringWidth(badge) - 6);
        }
        text().text(title, titleLabelX, titleLabelY, maxWidth, SccGui.ACCENT);
    }

    @Override
    protected final void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        drawWindowForeground(mouseX, mouseY);
        // GuiContainer draws the item at the mouse next and expects the item light as it left it.
        ItemLight.gui();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** What a window draws over its slots. */
    protected void drawWindowForeground(int mouseX, int mouseY) {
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
        drawWindowChromeOverlay(mouseX, mouseY);
    }

    /** Header hover/drag wash and the pin glyph of the original window chrome. */
    protected void drawWindowChromeOverlay(int mouseX, int mouseY) {
        boolean overHeader = overHeader(mouseX, mouseY);
        if (windowDragging || overHeader) {
            SccGui.rect(
                guiLeft + 1,
                guiTop + 1,
                guiLeft + xSize - 1,
                guiTop + HEADER_H - 1,
                windowDragging ? SccGui.ROW_HOVER : SccGui.ROW_ALT);
        }
        boolean pinned = TerminalClientConfig.get()
            .isWindowPinned(windowKey());
        boolean overPin = overPin(mouseX, mouseY);
        if (pinned || windowDragging || overHeader) {
            if (overPin) {
                SccGui.rect(pinX() - 1, pinY() - 1, pinX() + PIN + 1, pinY() + PIN + 1, SccGui.ROW_HOVER);
            }
            int color = pinned ? SccGui.ACCENT : (overPin ? SccGui.TEXT : SccGui.MUTED);
            SccGui.glyph("pin_big", pinX(), pinY(), PIN, PIN, color);
        }
    }

    protected boolean drawWindowChromeTooltip(int mouseX, int mouseY) {
        boolean pinned = TerminalClientConfig.get()
            .isWindowPinned(windowKey());
        if (overPin(mouseX, mouseY) && (pinned || windowDragging || overHeader(mouseX, mouseY))) {
            drawTooltip(
                Collections.singletonList(I18n.format(pinned ? "scc.gui.window.unpin" : "scc.gui.window.pin")),
                mouseX,
                mouseY);
            return true;
        }
        return false;
    }

    protected boolean overHeader(double mouseX, double mouseY) {
        return mouseX >= guiLeft && mouseX < guiLeft + xSize && mouseY >= guiTop && mouseY < guiTop + HEADER_H;
    }

    protected int pinX() {
        return guiLeft + xSize - PIN - 2;
    }

    protected int pinY() {
        return guiTop + 1;
    }

    protected boolean overPin(double mouseX, double mouseY) {
        return mouseX >= pinX() && mouseX < pinX() + PIN && mouseY >= pinY() && mouseY < pinY() + PIN;
    }

    /** Places the window centred, applying its saved offset when pinned and clamping it on screen. */
    protected void applySavedWindowPosition() {
        TerminalPreferences preferences = TerminalClientConfig.get();
        int centerX = TerminalLayout.windowCenterX(xSize, width);
        int centerY = TerminalLayout.windowCenterY(ySize, height);
        int x = centerX;
        int y = centerY;
        if (preferences.isWindowPinned(windowKey())) {
            int[] offset = preferences.getWindowOffset(windowKey());
            x += offset[0];
            y += offset[1];
        }
        guiLeft = TerminalLayout.clampWindowX(x, xSize, width, leftGutter());
        guiTop = TerminalLayout.clampWindowY(y, ySize, height);
    }

    protected void onWindowMoved() {}

    protected void toggleWindowPin() {
        SccButton.clickSound();
        TerminalPreferences preferences = TerminalClientConfig.get();
        preferences.setWindowPinned(windowKey(), !preferences.isWindowPinned(windowKey()));
        applySavedWindowPosition();
        onWindowMoved();
        TerminalClientConfig.save();
    }

    protected void resetWindow() {
        SccButton.clickSound();
        TerminalClientConfig.get()
            .resetWindow(windowKey());
        TerminalClientConfig.save();
        applySavedWindowPosition();
        onWindowMoved();
    }

    /** Handles the pin glyph, the header drag start and the header right-click reset. */
    protected boolean handleWindowChromeClick(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 0 && overPin(mouseX, mouseY)) {
            toggleWindowPin();
            return true;
        }
        if (!ownGrip() && mouseButton == 0 && slotUnderMouse(mouseX, mouseY) == null && overGrip(mouseX, mouseY)) {
            beginSizing(mouseX, mouseY);
            return true;
        }
        if (overHeader(mouseX, mouseY)) {
            if (mouseButton == 1) {
                resetWindow();
                return true;
            }
            if (mouseButton == 0) {
                windowDragging = true;
                windowGrabX = mouseX - guiLeft;
                windowGrabY = mouseY - guiTop;
                return true;
            }
        }
        return false;
    }

    protected boolean dragWindow(int mouseX, int mouseY, int mouseButton) {
        if (!windowDragging || mouseButton != 0) {
            return false;
        }
        moveWindowTo(mouseX - windowGrabX, mouseY - windowGrabY);
        return true;
    }

    protected boolean releaseWindowDrag(int mouseX, int mouseY, int state) {
        if (!windowDragging || state != 0) {
            return false;
        }
        windowDragging = false;
        TerminalClientConfig.save();
        return true;
    }

    private void moveWindowTo(double targetX, double targetY) {
        TerminalPreferences preferences = TerminalClientConfig.get();
        int centerX = TerminalLayout.windowCenterX(xSize, width);
        int centerY = TerminalLayout.windowCenterY(ySize, height);
        int maxX = Math.max(0, width - xSize);
        int maxY = Math.max(0, height - ySize);
        int x = TerminalLayout.clampWindowX(
            TerminalLayout.snapWindow((int) Math.round(targetX), centerX, maxX),
            xSize,
            width,
            leftGutter());
        int y = TerminalLayout
            .clampWindowY(TerminalLayout.snapWindow((int) Math.round(targetY), centerY, maxY), ySize, height);
        int[] stored = preferences.getWindowOffset(windowKey());
        if (guiLeft != x || guiTop != y
            || stored[0] != x - centerX
            || stored[1] != y - centerY
            || !preferences.isWindowPinned(windowKey())) {
            guiLeft = x;
            guiTop = y;
            preferences.setWindowOffset(windowKey(), x - centerX, y - centerY);
            preferences.setWindowPinned(windowKey(), true);
            onWindowMoved();
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        try {
            text().reset();
            tooltipShown = false;
            super.drawScreen(mouseX, mouseY, partialTicks);
            // GuiContainer ends with the item light switched on, which darkens every text and rectangle drawn after it.
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            drawOverlay(mouseX, mouseY);
            if (!modalOpen()) {
                int rail = railHeight();
                tierTab().draw(railLeft(), guiTop + (rail > 0 ? rail + 4 : 4), fontRendererObj, mouseX, mouseY);
            }
            if (!modalOpen() && !tooltipShown) {
                String cut = text().cutTooltipAt(mouseX, mouseY);
                if (cut != null) {
                    drawTooltip(Collections.singletonList("\u00a7f" + cut), mouseX, mouseY);
                }
            }
            if (!ownGrip()) {
                drawSizeGrip(mouseX, mouseY);
            }
            if (!modalOpen()) {
                drawWindowChromeTooltip(mouseX, mouseY);
            }
            drawSizeTooltip(mouseX, mouseY);
            drawOpeningFade();
            GL11.glEnable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            RenderHelper.enableStandardItemLighting();
        } catch (RuntimeException e) {
            SccGuiScale.restore();
            throw e;
        } catch (Error e) {
            SccGuiScale.restore();
            throw e;
        }
    }

    private MachineTierTab tierTab;

    /** The tab left of the window of a block that has tiers. */
    public MachineTierTab tierTab() {
        if (tierTab == null) {
            tierTab = new MachineTierTab(this);
        }
        return tierTab;
    }

    @Override
    public void handleMouseInput() {
        if (Mouse.getEventButtonState() && mc != null && !modalOpen()) {
            int x = Mouse.getEventX() * width / mc.displayWidth;
            int y = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            if (tierTab().mouseClicked(x, y, Mouse.getEventButton())) {
                return;
            }
        }
        super.handleMouseInput();
    }

    @Override
    public void handleKeyboardInput() {
        if (Keyboard.getEventKeyState() && Keyboard.getEventKey() == Keyboard.KEY_ESCAPE
            && !modalOpen()
            && tierTab().escape()) {
            return;
        }
        super.handleKeyboardInput();
    }

    @Override
    public void onGuiClosed() {
        sizing = false;
        windowDragging = false;
        SccGuiScale.restore();
        super.onGuiClosed();
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        if (dragSizing(mouseX, mouseY, clickedMouseButton) || dragWindow(mouseX, mouseY, clickedMouseButton)) {
            return;
        }
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int state) {
        if (releaseSizing(state)) {
            return;
        }
        if (releaseWindowDrag(mouseX, mouseY, state)) {
            return;
        }
        super.mouseMovedOrUp(mouseX, mouseY, state);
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
        tooltipShown = true;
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

    protected boolean isSizing() {
        return sizing;
    }

    protected int sizeWant() {
        return sizeWant;
    }

    protected int sizeFrom() {
        return sizeFrom;
    }

    /** Starts the general GUI scale drag of the corner grip. */
    protected void beginSizing(double mouseX, double mouseY) {
        sizing = true;
        sizeFromX = mouseX;
        sizeFromY = mouseY;
        sizeFrom = SccGuiScale.current();
        sizeWant = sizeFrom;
    }

    protected void sizeTo(double mouseX, double mouseY) {
        int delta = SccGuiScale.scaleDeltaForDrag(mouseX - sizeFromX, mouseY - sizeFromY);
        sizeWant = SccGuiScale.clamp(sizeFrom + delta);
    }

    protected void endSizing() {
        sizing = false;
        if (sizeWant != SccGuiScale.current()) {
            SccButton.clickSound();
            TerminalClientConfig.get()
                .setWindowGuiScale(windowKey(), sizeWant);
            TerminalClientConfig.save();
        }
    }

    protected boolean dragSizing(int mouseX, int mouseY, int mouseButton) {
        if (!sizing || mouseButton != 0) {
            return false;
        }
        sizeTo(mouseX, mouseY);
        return true;
    }

    protected boolean releaseSizing(int mouseButton) {
        if (!sizing || mouseButton != 0) {
            return false;
        }
        endSizing();
        return true;
    }

    protected void drawSizeGrip(int mouseX, int mouseY) {
        boolean active = sizing || !modalOpen() && slotUnderMouse(mouseX, mouseY) == null && overGrip(mouseX, mouseY);
        renderGripDots(active);
        if (sizing) {
            float factor = (float) sizeWant / Math.max(1, SccGuiScale.current());
            renderSizePreview(guiLeft, guiTop, Math.round(xSize * factor), Math.round(ySize * factor), "x" + sizeWant);
        }
    }

    protected boolean drawSizeTooltip(int mouseX, int mouseY) {
        if (ownGrip() || modalOpen() || sizing || slotUnderMouse(mouseX, mouseY) != null || !overGrip(mouseX, mouseY)) {
            return false;
        }
        drawTooltip(
            Collections.singletonList(
                I18n.format(
                    "scc.gui.window.size",
                    Integer.valueOf(SccGuiScale.current()),
                    Integer.valueOf(SccGuiScale.max()))),
            mouseX,
            mouseY);
        return true;
    }

    /** The slot under the mouse, computed from the slot positions actually drawn. */
    protected Slot slotUnderMouse(int mouseX, int mouseY) {
        if (inventorySlots == null || inventorySlots.inventorySlots == null) {
            return null;
        }
        for (int i = 0; i < inventorySlots.inventorySlots.size(); i++) {
            Slot slot = (Slot) inventorySlots.inventorySlots.get(i);
            int x = guiLeft + slot.xDisplayPosition;
            int y = guiTop + slot.yDisplayPosition;
            if (mouseX >= x - 1 && mouseX < x + 17 && mouseY >= y - 1 && mouseY < y + 17) {
                return slot;
            }
        }
        return null;
    }

    /**
     * Screen rectangle of the window and its side rail, used by the optional NEI bridge so the
     * item list never draws over the window or takes a click from its grip.
     */
    public boolean hidesNeiArea(int x, int y, int width, int height) {
        for (int[] tier : new int[][] { tierTab().tabBounds(), tierTab().panelBounds() }) {
            if (tier != null && TerminalLayout.overlaps(tier[0], tier[1], tier[2], tier[3], x, y, width, height)) {
                return true;
            }
        }
        if (TerminalLayout.overlaps(guiLeft, guiTop, xSize, ySize, x, y, width, height)) {
            return true;
        }
        int[] rail = railFadeBounds();
        if (rail == null && hasRail() && railHeight() > 0) {
            rail = new int[] { railLeft(), guiTop, RAIL_W, railHeight() };
        }
        if (rail == null && leftGutter() > 0) {
            rail = new int[] { guiLeft - leftGutter(), guiTop, leftGutter(), ySize };
        }
        return rail != null && TerminalLayout.overlaps(rail[0], rail[1], rail[2], rail[3], x, y, width, height);
    }

    /** True when this window covers NEI's right item panel or left bookmark panel. */
    public boolean hidesNeiPanel() {
        return TerminalLayout.overlapsNeiRightPanel(guiLeft, guiTop, xSize, ySize, width, height)
            || TerminalLayout.overlapsNeiLeftPanel(guiLeft, guiTop, xSize, ySize, width, height);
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
        if (clickRail(mouseX, mouseY, mouseButton) || clickButtons(mouseX, mouseY, mouseButton)
            || handleWindowChromeClick(mouseX, mouseY, mouseButton)) {
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }
}
