/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Rail layout, menus, pinning and tooltips adapted from Super Cool Calculator 1.7.3
 * by XxRonaldxX (MIT), file client/screen/TerminalBar.java (and button drawing rules of
 * client/screen/SccButton.java).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.EnumChatFormatting;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** The rail of 14x14 buttons at the left of the terminal window and its More menu. */
@SideOnly(Side.CLIENT)
public final class TerminalBar {

    public static final String MORE = "more";
    public static final String RADIO = "radio";

    private static final int TAB_SIZE = 14;
    private static final int STEP = 15;
    private static final int MENU_ROW = 14;
    private static final int MENU_FOOT = 12;
    private static final int MENU_MIN_WIDTH = 120;

    public interface PinHandler {

        List<String> pinnedIds();

        void togglePinned(String id);
    }

    public static final class Entry {

        private final String id;
        private final String glyph;
        private final String title;
        private final Runnable action;
        private final boolean reserved;
        private String state;
        private String help;
        private boolean selected;
        private boolean active = true;
        private boolean keepOpen;
        private boolean radio;

        private Entry(String id, String glyph, String title, Runnable action, boolean reserved) {
            this.id = id;
            this.glyph = glyph;
            this.title = title;
            this.action = action;
            this.reserved = reserved;
        }

        public Entry state(String state) {
            this.state = state;
            return this;
        }

        public Entry help(String help) {
            this.help = help;
            return this;
        }

        public Entry selected(boolean selected) {
            this.selected = selected;
            return this;
        }

        public Entry active(boolean active) {
            this.active = active;
            return this;
        }

        public Entry keepOpen() {
            this.keepOpen = true;
            return this;
        }

        /** Entries of the wireless terminal sit in their own radio group, as in the original. */
        public Entry radio() {
            this.radio = true;
            return this;
        }
    }

    private static final class Button {

        private final String id;
        private final int x;
        private final int y;
        private final int width;
        private final int height;

        private Button(String id, int x, int y, int width, int height) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        private boolean isOver(int mouseX, int mouseY) {
            return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        }
    }

    private final List<Button> buttons = new ArrayList<Button>();
    private final Map<Button, Entry> entryOf = new IdentityHashMap<Button, Entry>();
    private final Map<Button, String> groupOf = new IdentityHashMap<Button, String>();
    private final Map<String, Button> buttonOf = new HashMap<String, Button>();
    private final List<Entry> moreMenu = new ArrayList<Entry>();
    private final List<Entry> radioMenu = new ArrayList<Entry>();
    private final Set<String> overflow = new HashSet<String>();
    private String open;
    private Runnable rebuild = new Runnable() {

        @Override
        public void run() {}
    };
    private PinHandler pinHandler;
    private FontRenderer font;
    private int screenWidth;
    private int screenHeight;
    private int menuX;
    private int menuY;
    private int menuWidth;
    private int menuHeight;

    public static Entry entry(String id, String glyph, String title, Runnable action) {
        return new Entry(id, glyph, title, action, false);
    }

    public static Entry reserved(String id) {
        return new Entry(id, "", "", null, true);
    }

    public static String onOff(boolean on) {
        return I18n.format(on ? "scc.settings.on" : "scc.settings.off");
    }

    public void layout(List<Entry> entries, FontRenderer font, int railX, int startY, int bottomY, int screenWidth,
        int screenHeight, Runnable rebuild, PinHandler pinHandler) {
        this.font = font;
        this.screenWidth = screenWidth;
        this.screenHeight = screenHeight;
        this.rebuild = rebuild;
        this.pinHandler = pinHandler;
        buttons.clear();
        entryOf.clear();
        groupOf.clear();
        buttonOf.clear();
        moreMenu.clear();
        radioMenu.clear();
        overflow.clear();

        LinkedHashMap<String, Entry> byId = new LinkedHashMap<String, Entry>();
        for (Entry entry : entries) {
            if (entry != null && !byId.containsKey(entry.id)) {
                byId.put(entry.id, entry);
            }
        }

        List<Entry> pinned = new ArrayList<Entry>();
        if (pinHandler != null) {
            for (String id : pinHandler.pinnedIds()) {
                Entry entry = byId.get(id);
                if (entry != null && !pinned.contains(entry)) {
                    pinned.add(entry);
                }
            }
        }
        for (Entry entry : byId.values()) {
            if (!pinned.contains(entry) && !entry.reserved) {
                (entry.radio ? radioMenu : moreMenu).add(entry);
            }
        }

        while (true) {
            int totalSlots = Math.max(1, (bottomY - startY + STEP - 1) / STEP);
            int groups = (radioMenu.isEmpty() ? 0 : 1) + (moreMenu.isEmpty() ? 0 : 1);
            int capacity = Math.max(1, totalSlots - groups);
            if (pinned.size() <= capacity) {
                break;
            }
            Entry overflowed = pinned.remove(pinned.size() - 1);
            if (!overflowed.reserved) {
                overflow.add(overflowed.id);
                (overflowed.radio ? radioMenu : moreMenu).add(0, overflowed);
            }
        }

        int y = startY;
        for (Entry entry : pinned) {
            if (entry.reserved) {
                y += STEP;
                continue;
            }
            Button button = new Button(entry.id, railX, y, TAB_SIZE, TAB_SIZE);
            buttons.add(button);
            entryOf.put(button, entry);
            buttonOf.put(entry.id, button);
            y += STEP;
        }
        if (!radioMenu.isEmpty()) {
            Button radio = new Button(RADIO, railX, y, TAB_SIZE, TAB_SIZE);
            buttons.add(radio);
            groupOf.put(radio, RADIO);
            buttonOf.put(RADIO, radio);
            y += STEP;
        }
        if (!moreMenu.isEmpty()) {
            Button more = new Button(MORE, railX, y, TAB_SIZE, TAB_SIZE);
            buttons.add(more);
            groupOf.put(more, MORE);
            buttonOf.put(MORE, more);
        }
        if (open != null && !buttonOf.containsKey(open)) {
            open = null;
        }
    }

    public boolean isOpen() {
        return open != null;
    }

    /** Screen rectangle covered by the rail buttons, used for the opening fade. */
    public int[] fadeBounds() {
        if (buttons.isEmpty()) {
            return null;
        }
        int left = Integer.MAX_VALUE;
        int top = Integer.MAX_VALUE;
        int right = Integer.MIN_VALUE;
        int bottom = Integer.MIN_VALUE;
        for (Button button : buttons) {
            left = Math.min(left, button.x);
            top = Math.min(top, button.y);
            right = Math.max(right, button.x + button.width);
            bottom = Math.max(bottom, button.y + button.height);
        }
        return new int[] { left, top, right - left, bottom - top };
    }

    public void close() {
        if (open != null) {
            open = null;
            rebuild.run();
        }
    }

    public void render(int mouseX, int mouseY) {
        for (Button button : buttons) {
            String group = groupOf.get(button);
            boolean selected;
            boolean active = true;
            String glyph;
            if (group != null) {
                selected = group.equals(open) || (RADIO.equals(group) && radioSelected());
                glyph = RADIO.equals(group) ? "flow_both" : "more";
            } else {
                Entry entry = entryOf.get(button);
                if (entry == null) {
                    continue;
                }
                selected = entry.selected;
                active = entry.active;
                glyph = entry.glyph;
            }
            boolean hover = button.isOver(mouseX, mouseY);
            SccGui.tab(button.x, button.y, button.width, button.height, selected, hover);
            int color = !active ? SccGui.GLYPH_OFF : (selected ? SccGui.GLYPH_ON : SccGui.GLYPH);
            if (SccGui.hasGlyph(glyph)) {
                SccGui.glyph(glyph, button.x, button.y, button.width, button.height, color);
            } else {
                SccGui
                    .clippedText(font, glyph == null ? "" : glyph, button.x + 2, button.y + 3, button.width - 4, color);
            }
        }
    }

    private boolean radioSelected() {
        for (Entry entry : radioMenu) {
            if (entry.selected) {
                return true;
            }
        }
        return false;
    }

    private List<Entry> menuList() {
        if (MORE.equals(open)) {
            return moreMenu;
        }
        return RADIO.equals(open) ? radioMenu : java.util.Collections.<Entry>emptyList();
    }

    private boolean measure() {
        if (open == null || font == null) {
            return false;
        }
        Button groupButton = buttonOf.get(open);
        List<Entry> list = menuList();
        if (groupButton == null || list.isEmpty()) {
            return false;
        }
        int width = Math.max(MENU_MIN_WIDTH, font.getStringWidth(I18n.format("scc.gui.terminal.bar.pinhint")) + 8);
        for (Entry entry : list) {
            int rowWidth = 21 + font.getStringWidth(entry.title) + 6;
            if (entry.state != null) {
                rowWidth += 10 + font.getStringWidth(entry.state);
            }
            width = Math.max(width, rowWidth);
        }
        width = Math.min(width, Math.max(MENU_MIN_WIDTH, screenWidth - 4));
        int height = list.size() * MENU_ROW + 4 + MENU_FOOT;
        int x = groupButton.x + groupButton.width + 1;
        if (x + width > screenWidth - 2) {
            x = Math.max(2, screenWidth - 2 - width);
        }
        int y = groupButton.y - 2;
        if (y + height > screenHeight - 2) {
            y = screenHeight - 2 - height;
        }
        y = Math.max(2, y);
        menuX = x;
        menuY = y;
        menuWidth = width;
        menuHeight = height;
        return true;
    }

    private int rowAt(int mouseX, int mouseY) {
        if (!measure()) {
            return -1;
        }
        if (mouseX < menuX || mouseX >= menuX + menuWidth || mouseY < menuY + 2 || mouseY >= menuY + menuHeight) {
            return -1;
        }
        int row = (int) Math.floor((mouseY - menuY - 2.0) / MENU_ROW);
        return row >= 0 && row < menuList().size() ? row : -1;
    }

    private boolean overMenu(int mouseX, int mouseY) {
        return measure() && mouseX >= menuX
            && mouseX < menuX + menuWidth
            && mouseY >= menuY
            && mouseY < menuY + menuHeight;
    }

    public void renderMenu(int mouseX, int mouseY) {
        if (!measure()) {
            return;
        }
        List<Entry> list = menuList();
        SccGui.panel(menuX, menuY, menuWidth, menuHeight, SccGui.PANEL);
        int hoveredRow = rowAt(mouseX, mouseY);
        for (int i = 0; i < list.size(); i++) {
            Entry entry = list.get(i);
            int rowY = menuY + 2 + i * MENU_ROW;
            if (i == hoveredRow && entry.active) {
                SccGui.rect(menuX + 1, rowY, menuX + menuWidth - 1, rowY + MENU_ROW, SccGui.ROW_HOVER);
            }
            if (entry.selected) {
                SccGui.rect(menuX + 1, rowY, menuX + menuWidth - 1, rowY + MENU_ROW, SccGui.ROW_SELECTED);
                SccGui.rect(menuX + 1, rowY + 2, menuX + 3, rowY + MENU_ROW - 2, SccGui.ACCENT);
            }
            int glyphColor = !entry.active ? SccGui.MUTED : (entry.selected ? SccGui.ACCENT : SccGui.TEXT);
            if (SccGui.hasGlyph(entry.glyph)) {
                SccGui.glyph(entry.glyph, menuX + 4, rowY, TAB_SIZE, TAB_SIZE, glyphColor);
            }
            int stateWidth = entry.state == null ? 0 : font.getStringWidth(entry.state);
            int textX = menuX + 4 + TAB_SIZE + 3;
            int room = menuWidth - (textX - menuX) - 6 - (stateWidth > 0 ? stateWidth + 10 : 0);
            String title = font.trimStringToWidth(entry.title, Math.max(10, room));
            font.drawString(title, textX, rowY + 3, entry.active ? SccGui.TEXT : SccGui.MUTED, false);
            if (entry.state != null) {
                font.drawString(
                    entry.state,
                    menuX + menuWidth - 5 - stateWidth,
                    rowY + 3,
                    entry.selected ? SccGui.ACCENT : SccGui.MUTED,
                    false);
            }
            if (overflow.contains(entry.id)) {
                SccGui.rect(menuX + 2, rowY + 6, menuX + 4, rowY + 8, SccGui.ACCENT);
            }
        }
        int footer = menuY + 2 + list.size() * MENU_ROW + 1;
        SccGui.rect(menuX + 3, footer, menuX + menuWidth - 3, footer + 1, SccGui.BORDER);
        String hint = font.trimStringToWidth(I18n.format("scc.gui.terminal.bar.pinhint"), Math.max(10, menuWidth - 8));
        font.drawString(hint, menuX + 4, footer + 2, SccGui.MUTED, false);
    }

    public List<String> menuTooltipLines(int mouseX, int mouseY) {
        List<Entry> list = menuList();
        int row = rowAt(mouseX, mouseY);
        if (row < 0 || row >= list.size()) {
            return null;
        }
        Entry entry = list.get(row);
        return tipLines(entry, isPinned(entry.id));
    }

    public List<String> tooltipLines(int mouseX, int mouseY) {
        if (open != null) {
            return null;
        }
        Button button = buttonAt(mouseX, mouseY);
        if (button == null) {
            return null;
        }
        String group = groupOf.get(button);
        if (group != null) {
            List<String> lines = new ArrayList<String>(2);
            if (RADIO.equals(group)) {
                lines.add(EnumChatFormatting.WHITE + I18n.format("scc.gui.terminal.bar.radio"));
                lines.add(EnumChatFormatting.GRAY + I18n.format("scc.gui.terminal.bar.radio.tip"));
            } else {
                lines.add(EnumChatFormatting.WHITE + I18n.format("scc.gui.terminal.bar.more"));
                lines.add(EnumChatFormatting.GRAY + I18n.format("scc.gui.terminal.bar.more.tip"));
            }
            return lines;
        }
        Entry entry = entryOf.get(button);
        return entry == null ? null : tipLines(entry, true);
    }

    private List<String> tipLines(Entry entry, boolean pinned) {
        List<String> lines = new ArrayList<String>(4);
        lines.add(EnumChatFormatting.WHITE + entry.title);
        if (entry.state != null) {
            lines.add((entry.selected ? EnumChatFormatting.GOLD : EnumChatFormatting.AQUA) + entry.state);
        }
        if (entry.help != null && !entry.help.isEmpty()) {
            lines.add(EnumChatFormatting.GRAY + entry.help);
        }
        boolean canUnpin = pinned || overflow.contains(entry.id);
        lines.add(
            EnumChatFormatting.DARK_GRAY
                + I18n.format(canUnpin ? "scc.gui.terminal.bar.unpinhint" : "scc.gui.terminal.bar.pinhint"));
        return lines;
    }

    private boolean isPinned(String id) {
        return pinHandler != null && pinHandler.pinnedIds()
            .contains(id);
    }

    public boolean isOver(int mouseX, int mouseY) {
        return buttonAt(mouseX, mouseY) != null || (open != null && overMenu(mouseX, mouseY));
    }

    private Button buttonAt(int mouseX, int mouseY) {
        for (Button button : buttons) {
            if (button.isOver(mouseX, mouseY)) {
                return button;
            }
        }
        return null;
    }

    public boolean mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (open != null) {
            if (overMenu(mouseX, mouseY)) {
                int row = rowAt(mouseX, mouseY);
                if (row < 0) {
                    return true;
                }
                Entry entry = menuList().get(row);
                if (mouseButton == 1) {
                    togglePin(entry);
                    return true;
                }
                if (mouseButton == 0 && entry.active) {
                    SccGui.clickSound();
                    if (!entry.keepOpen) {
                        open = null;
                    }
                    entry.action.run();
                    rebuild.run();
                }
                return true;
            }
            Button clicked = buttonAt(mouseX, mouseY);
            String old = open;
            open = null;
            String group = clicked == null ? null : groupOf.get(clicked);
            if (group != null && !group.equals(old) && mouseButton == 0) {
                SccGui.clickSound();
                open = group;
            }
            rebuild.run();
            return true;
        }
        Button button = buttonAt(mouseX, mouseY);
        if (button == null) {
            return false;
        }
        String group = groupOf.get(button);
        if (group != null) {
            if (mouseButton == 0) {
                SccGui.clickSound();
                open = group;
                rebuild.run();
            }
            return true;
        }
        Entry entry = entryOf.get(button);
        if (entry == null) {
            return true;
        }
        if (mouseButton == 1) {
            togglePin(entry);
            return true;
        }
        if (mouseButton == 0 && entry.active) {
            SccGui.clickSound();
            entry.action.run();
            rebuild.run();
        }
        return true;
    }

    private void togglePin(Entry entry) {
        if (pinHandler == null || entry == null || entry.reserved) {
            return;
        }
        SccGui.clickSound();
        pinHandler.togglePinned(entry.id);
        rebuild.run();
    }
}
