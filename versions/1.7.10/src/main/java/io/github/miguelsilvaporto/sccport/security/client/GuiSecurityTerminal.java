/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Security Terminal window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/SecurityScreen.java and client/screen/RightGlyphs.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.security.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.client.SizedScreen;
import io.github.miguelsilvaporto.sccport.security.ContainerSecurity;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.security.SecurityActionMessage;
import io.github.miguelsilvaporto.sccport.security.SecurityNetwork;
import io.github.miguelsilvaporto.sccport.security.SecurityView;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGuiScale;
import io.github.miguelsilvaporto.sccport.terminal.client.SccSounds;

/** The 248x202 Security Terminal window: owner, trusted players and the four right boxes. */
@SideOnly(Side.CLIENT)
public final class GuiSecurityTerminal extends SizedScreen {

    private static final int PANEL_W = 248;
    private static final int PANEL_H = 202;
    private static final int HEADER_H = 18;
    private static final int STATUS_Y = 22;
    private static final int OWNER_Y = 44;
    private static final int DIVIDER_Y = 56;
    private static final int COLS_Y = 58;
    private static final int LIST_Y = 72;
    private static final int ROW_H = 14;
    private static final int ROWS = 6;
    private static final int ADD_Y = 162;
    private static final int ADD_H = 14;
    private static final int ADD_W = 178;
    private static final int ADD_BTN_W = 44;
    private static final int FOOT_Y = 182;
    private static final int FOOT_H = 15;
    private static final int NAME_X = 10;
    private static final int NAME_W = 141;
    private static final int RIGHTS_X = 157;
    private static final int REMOVE_X = 220;
    private static final int REMOVE_SIZE = 12;
    private static final int SCROLL_X = 240;
    private static final int BOX = 12;
    private static final int COL_STEP = 15;

    private static final String[] TAKE_GLYPH = { "...##...", "..####..", ".######.", "...##...", "...##...", "........",
        "########", "########" };
    private static final String[] PUT_GLYPH = { "...##...", "...##...", "...##...", ".######.", "..####..", "...##...",
        "########", "########" };
    private static final String[] ORDER_GLYPH = { "##......", "####....", "######..", "########", "########",
        "######..", "####....", "##......" };
    private static final String[] BUILD_GLYPH = { "..#####.", ".######.", "..#####.", "....#...", "....#...",
        "...#....", "...#....", "..#....." };

    private final int cx;
    private final int cy;
    private final int cz;
    private final int side;
    private int left;
    private int top;
    private SecurityView view;
    private GuiTextField nameField;
    private final List<SccButton> buttons = new ArrayList<SccButton>();
    private int scroll;
    private List<String> tipLines = Collections.emptyList();
    private boolean layoutDone;
    private boolean refreshSent;
    private int cursorTicks;

    public GuiSecurityTerminal(ContainerSecurity container) {
        this.cx = container.getX();
        this.cy = container.getY();
        this.cz = container.getZ();
        this.side = container.getSide();
    }

    /** Called from the client packet handler on the client thread. */
    public static void receive(SecurityView incoming) {
        if (incoming == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || !(mc.currentScreen instanceof GuiSecurityTerminal)) {
            return;
        }
        GuiSecurityTerminal screen = (GuiSecurityTerminal) mc.currentScreen;
        if (screen.cx == incoming.x() && screen.cy == incoming.y()
            && screen.cz == incoming.z()
            && screen.side == incoming.side()) {
            screen.apply(incoming);
        }
    }

    private void apply(SecurityView incoming) {
        view = incoming;
        clampScroll();
        if (layoutDone) {
            rebuildButtons();
        }
    }

    @Override
    public int[] windowBounds() {
        return new int[] { left, top, PANEL_W, PANEL_H };
    }

    @Override
    public int wantedGuiScale() {
        return SccGuiScale.wanted(chosenGuiScale(), PANEL_W, PANEL_H);
    }

    @Override
    public void initGui() {
        int wanted = wantedGuiScale();
        if (wanted > 0 && SccGuiScale.apply(wanted)) {
            return;
        }
        super.initGui();
        layout();
        if (!refreshSent) {
            refreshSent = true;
            SecurityNetwork.sendAction(SecurityActionMessage.refresh(cx, cy, cz, side));
        }
    }

    private void layout() {
        left = (width - PANEL_W) / 2;
        top = (height - PANEL_H) / 2;
        String previous = nameField == null ? "" : nameField.getText();
        if (nameField == null) {
            nameField = new GuiTextField(fontRendererObj, left + NAME_X, top + ADD_Y, ADD_W, ADD_H);
        }
        nameField.xPosition = left + NAME_X;
        nameField.yPosition = top + ADD_Y;
        nameField.width = ADD_W;
        nameField.height = ADD_H;
        nameField.setMaxStringLength(SecurityView.MAX_NAME);
        if (!previous.equals(nameField.getText())) {
            nameField.setText(previous);
        }
        nameField.setFocused(true);
        layoutDone = true;
        rebuildButtons();
    }

    private void rebuildButtons() {
        buttons.clear();
        int addW = Math.max(ADD_BTN_W, Math.min(80, fontRendererObj.getStringWidth(tr("scc.gui.security.add")) + 24));
        buttons.add(new SccButton(tr("scc.gui.security.add"), new Runnable() {

            @Override
            public void run() {
                addTyped();
            }
        }).bounds(left + PANEL_W - 10 - addW, top + ADD_Y, addW, ADD_H)
            .icon("add")
            .tipLines(Collections.singletonList(tr("scc.gui.security.add.tip"))));
        buttons.add(new SccButton(tr("scc.gui.security.refresh"), new Runnable() {

            @Override
            public void run() {
                SecurityNetwork.sendAction(SecurityActionMessage.refresh(cx, cy, cz, side));
            }
        }).bounds(left + 6, top + FOOT_Y, 52, FOOT_H)
            .icon("cycle")
            .tipLines(Collections.singletonList(tr("scc.gui.security.refresh.tip"))));
        buttons.add(new SccButton(tr("scc.gui.tags.title"), new Runnable() {

            @Override
            public void run() {
                io.github.miguelsilvaporto.sccport.tag.client.GuiTagEditor.open(cx, cy, cz);
            }
        }).bounds(left + 62, top + FOOT_Y, 42, FOOT_H)
            .icon("list")
            .tipLines(Collections.singletonList(tr("scc.gui.tags.open.tip"))));
        buttons.add(new SccButton(tr("scc.gui.report.close"), new Runnable() {

            @Override
            public void run() {
                mc.displayGuiScreen(null);
            }
        }).bounds(left + PANEL_W - 56, top + FOOT_Y, 50, FOOT_H)
            .icon("close"));
        if (view != null && view.owner()
            .isEmpty()) {
            buttons.add(new SccButton(tr("scc.gui.security.claim"), new Runnable() {

                @Override
                public void run() {
                    SecurityNetwork.sendAction(SecurityActionMessage.claim(cx, cy, cz, side));
                }
            }).bounds(left + 108, top + FOOT_Y, 74, FOOT_H)
                .icon("flag")
                .alert(true)
                .tipLines(Collections.singletonList(tr("scc.gui.security.claim.tip"))));
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        cursorTicks++;
        if (nameField != null) {
            nameField.updateCursorCounter();
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        if (!layoutDone) {
            layout();
        }
        tipLines = Collections.emptyList();
        SccGui.panel(left, top, PANEL_W, PANEL_H, SccGui.BG);
        SccGui.header(left, top, PANEL_W, HEADER_H);
        fontRendererObj.drawStringWithShadow(tr("scc.gui.security.title"), left + 10, top + 5, SccGui.ACCENT);
        drawStatus();
        String ownerValue = view == null || view.owner()
            .isEmpty() ? tr("scc.gui.security.owner.none") : view.owner();
        fontRendererObj
            .drawStringWithShadow(trf("scc.gui.security.owner", ownerValue), left + 10, top + OWNER_Y, SccGui.TEXT);
        SccGui.rect(left + 6, top + DIVIDER_Y, left + PANEL_W - 6, top + DIVIDER_Y + 1, SccGui.BORDER);
        drawColumns(mouseX, mouseY);
        drawList(mouseX, mouseY);
        drawField();
        SccButton.renderAll(buttons, fontRendererObj, mouseX, mouseY);
        List<String> buttonTip = SccButton.tooltipAt(buttons, mouseX, mouseY);
        if (buttonTip != null && !buttonTip.isEmpty()) {
            tipLines = buttonTip;
        }
        if (!tipLines.isEmpty()) {
            SccGui.tooltip(fontRendererObj, tipLines, mouseX, mouseY, width, height);
        }
    }

    private void drawStatus() {
        if (view == null) {
            return;
        }
        String key = view.enabled() ? "scc.gui.security.on" : "scc.gui.security.off";
        int color = view.enabled() ? SccGui.GOOD : SccGui.WARN;
        fontRendererObj.drawSplitString(tr(key), left + 10, top + STATUS_Y, PANEL_W - 20, color);
    }

    private void drawColumns(int mouseX, int mouseY) {
        fontRendererObj.drawStringWithShadow(tr("scc.gui.security.players"), left + 10, top + COLS_Y + 2, SccGui.MUTED);
        for (SccSecurity.Right right : SccSecurity.Right.values()) {
            int bx = left + RIGHTS_X + right.ordinal() * COL_STEP;
            int by = top + COLS_Y;
            boolean hover = over(mouseX, mouseY, bx, by, BOX, BOX);
            drawGlyph(right, bx + 2, by + 2, hover ? SccGui.GLYPH : SccGui.MUTED);
            if (hover) {
                tipLines = Collections.singletonList(tr("scc.gui.security.right." + right.id()));
            }
        }
    }

    private void drawList(int mouseX, int mouseY) {
        List<SccSecurity.Trusted> entries = view == null ? Collections.<SccSecurity.Trusted>emptyList()
            : view.entries();
        if (entries.isEmpty()) {
            fontRendererObj
                .drawSplitString(tr("scc.gui.security.empty"), left + 10, top + LIST_Y + 4, PANEL_W - 20, SccGui.MUTED);
            return;
        }
        for (int row = 0; row < ROWS; row++) {
            int index = scroll + row;
            if (index >= entries.size()) {
                break;
            }
            SccSecurity.Trusted entry = entries.get(index);
            int rowY = top + LIST_Y + row * ROW_H;
            if ((index & 1) == 1) {
                SccGui.rect(left + 6, rowY, left + PANEL_W - 6, rowY + ROW_H, SccGui.ROW_ALT);
            }
            String name = entry.name()
                .isEmpty()
                    ? entry.id()
                        .toString()
                    : entry.name();
            boolean cut = SccGui.clippedText(
                fontRendererObj,
                name,
                left + 10,
                rowY + 3,
                NAME_W,
                entry.name()
                    .isEmpty() ? SccGui.MUTED : SccGui.TEXT);
            if (cut && over(mouseX, mouseY, left + 10, rowY + 2, NAME_W, 10)) {
                tipLines = Collections.singletonList(name);
            }
            for (SccSecurity.Right right : SccSecurity.Right.values()) {
                int bx = left + RIGHTS_X + right.ordinal() * COL_STEP;
                int by = rowY + 1;
                boolean hover = over(mouseX, mouseY, bx, by, BOX, BOX);
                boolean set = (entry.bits() & right.bit()) != 0;
                boolean enabled = view != null && view.enabled();
                SccGui.inset(bx, by, BOX, BOX);
                if (set) {
                    SccGui
                        .rect(bx + 1, by + 1, bx + BOX - 1, by + BOX - 1, enabled ? SccGui.CHECK_ON : SccGui.CHECK_OFF);
                }
                if (hover) {
                    SccGui.rect(bx + 1, by + 1, bx + BOX - 1, by + BOX - 1, SccGui.ROW_HOVER);
                }
                int glyphColor = !enabled ? SccGui.GLYPH_OFF : (set ? SccGui.GLYPH_ON : SccGui.GLYPH_OFF);
                drawGlyph(right, bx + 2, by + 2, glyphColor);
                if (set && enabled) {
                    SccGui.outline(bx, by, BOX, BOX, SccGui.ACCENT);
                }
                if (hover) {
                    tipLines = Collections.singletonList(tr("scc.gui.security.right." + right.id()));
                }
            }
            int rx = left + REMOVE_X;
            int ry = rowY + 1;
            boolean removeHover = over(mouseX, mouseY, rx, ry, REMOVE_SIZE, REMOVE_SIZE);
            SccGui.inset(rx, ry, REMOVE_SIZE, REMOVE_SIZE);
            drawCross(rx, ry, REMOVE_SIZE, removeHover ? SccGui.BAD : SccGui.MUTED);
            if (removeHover) {
                tipLines = Collections.singletonList(trf("scc.gui.security.remove", name));
            }
        }
        SccGui.verticalScrollbar(left + SCROLL_X, top + LIST_Y, 84, entries.size(), 1, ROWS, scroll);
    }

    private void drawField() {
        int x = left + NAME_X;
        int y = top + ADD_Y;
        SccGui.inset(x, y, ADD_W, ADD_H);
        String text = nameField == null ? "" : nameField.getText();
        if (text == null || text.isEmpty()) {
            fontRendererObj.drawStringWithShadow(tr("scc.gui.security.addhint"), x + 4, y + 3, SccGui.MUTED);
        } else {
            SccGui.clippedText(fontRendererObj, text, x + 4, y + 3, ADD_W - 8, SccGui.TEXT);
        }
        if (nameField != null && nameField.isFocused() && cursorTicks / 6 % 2 == 0) {
            int caretX = x + 4;
            String shown = text == null ? "" : text;
            int maxWidth = ADD_W - 8;
            while (shown.length() > 0 && fontRendererObj.getStringWidth(shown) > maxWidth) {
                shown = shown.substring(1);
            }
            caretX += fontRendererObj.getStringWidth(shown);
            SccGui.rect(caretX, y + 4, caretX + 1, y + ADD_H - 4, SccGui.ACCENT);
        }
    }

    private static void drawGlyph(SccSecurity.Right right, int x, int y, int color) {
        String[] art = right == SccSecurity.Right.TAKE ? TAKE_GLYPH
            : right == SccSecurity.Right.PUT ? PUT_GLYPH : right == SccSecurity.Right.ORDER ? ORDER_GLYPH : BUILD_GLYPH;
        for (int row = 0; row < art.length; row++) {
            String line = art[row];
            for (int col = 0; col < line.length(); col++) {
                if (line.charAt(col) == '#') {
                    SccGui.rect(x + col, y + row, x + col + 1, y + row + 1, color);
                }
            }
        }
    }

    private static void drawCross(int x, int y, int size, int color) {
        for (int i = 2; i < size - 2; i++) {
            SccGui.rect(x + i, y + i, x + i + 1, y + i + 1, color);
            SccGui.rect(x + size - 1 - i, y + i, x + size - i, y + i + 1, color);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (!layoutDone) {
            return;
        }
        if (SccButton.clicked(buttons, mouseX, mouseY)) {
            return;
        }
        if (nameField != null) {
            boolean wasFocused = nameField.isFocused();
            nameField.mouseClicked(mouseX, mouseY, mouseButton);
            if (!wasFocused && nameField.isFocused()) {
                return;
            }
        }
        if (clickedList(mouseX, mouseY)) {
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    private boolean clickedList(int mouseX, int mouseY) {
        List<SccSecurity.Trusted> entries = view == null ? Collections.<SccSecurity.Trusted>emptyList()
            : view.entries();
        for (int row = 0; row < ROWS; row++) {
            int index = scroll + row;
            if (index >= entries.size()) {
                break;
            }
            SccSecurity.Trusted entry = entries.get(index);
            int rowY = top + LIST_Y + row * ROW_H + 1;
            for (SccSecurity.Right right : SccSecurity.Right.values()) {
                int bx = left + RIGHTS_X + right.ordinal() * COL_STEP;
                if (over(mouseX, mouseY, bx, rowY, BOX, BOX)) {
                    SccSounds.uiClick();
                    int next = entry.bits() ^ right.bit();
                    SecurityNetwork.sendAction(SecurityActionMessage.set(cx, cy, cz, side, entry.id(), next));
                    return true;
                }
            }
            if (over(mouseX, mouseY, left + REMOVE_X, rowY, REMOVE_SIZE, REMOVE_SIZE)) {
                SccSounds.uiClick();
                SecurityNetwork.sendAction(SecurityActionMessage.remove(cx, cy, cz, side, entry.id()));
                return true;
            }
        }
        return false;
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (nameField != null && nameField.isFocused()) {
            if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
                addTyped();
                return;
            }
            if (nameField.textboxKeyTyped(typedChar, keyCode)) {
                return;
            }
        }
        super.keyTyped(typedChar, keyCode);
    }

    private void addTyped() {
        if (nameField == null) {
            return;
        }
        String name = nameField.getText() == null ? ""
            : nameField.getText()
                .trim();
        if (!name.isEmpty()) {
            SecurityNetwork.sendAction(SecurityActionMessage.add(cx, cy, cz, side, name, 0));
            nameField.setText("");
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            int max = view == null ? 0
                : Math.max(
                    0,
                    view.entries()
                        .size() - ROWS);
            scroll = Math.max(0, Math.min(max, scroll - (wheel > 0 ? 1 : -1)));
        }
    }

    private void clampScroll() {
        int max = view == null ? 0
            : Math.max(
                0,
                view.entries()
                    .size() - ROWS);
        scroll = Math.max(0, Math.min(max, scroll));
    }

    private static boolean over(int mouseX, int mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private static String tr(String key) {
        return StatCollector.translateToLocal(key);
    }

    private static String trf(String key, Object... args) {
        return StatCollector.translateToLocalFormatted(key, args);
    }
}
