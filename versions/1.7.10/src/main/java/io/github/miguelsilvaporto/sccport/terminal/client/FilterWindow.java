/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Filter window adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/screen/TerminalFilters.java. Fluid, chemical and autocrafting chips are left out.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.resources.I18n;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.TerminalEntry;
import io.github.miguelsilvaporto.sccport.terminal.TerminalFilters;

/** The filters popup opened from the funnel next to the search field. */
@SideOnly(Side.CLIENT)
public final class FilterWindow {

    public interface ModChange {

        void picked(String modId);
    }

    private static final int WIDTH = 156;
    private static final int LIST_TOP = 30;
    private static final int ROW = 12;
    private static final int MOD_ROWS = 8;
    private static final int BUTTON_H = 14;
    private static final int BUTTON_X = 4;
    private static final int BUTTON_Y_GAP = 4;

    private static final class ModRow {

        private final String id;
        private final String name;
        private final int rows;

        private ModRow(String id, String name, int rows) {
            this.id = id;
            this.name = name;
            this.rows = rows;
        }
    }

    private boolean open;
    private int x;
    private int y;
    private int scroll;
    private String selectedMod = "";
    private ModChange onChange = new ModChange() {

        @Override
        public void picked(String modId) {}
    };
    private Collection<TerminalEntry> entries = new ArrayList<TerminalEntry>();
    private final List<ModRow> mods = new ArrayList<ModRow>();

    public boolean isOpen() {
        return open;
    }

    public void open(int anchorX, int y, Collection<TerminalEntry> entries, String selectedMod, ModChange onChange) {
        this.open = true;
        this.x = anchorX - WIDTH;
        this.y = y;
        this.scroll = 0;
        this.selectedMod = selectedMod == null ? "" : selectedMod;
        this.entries = entries == null ? new ArrayList<TerminalEntry>() : entries;
        this.onChange = onChange == null ? this.onChange : onChange;
        rebuildMods();
    }

    public void updateEntries(Collection<TerminalEntry> entries, String selectedMod) {
        this.entries = entries == null ? new ArrayList<TerminalEntry>() : entries;
        this.selectedMod = selectedMod == null ? "" : selectedMod;
        if (open) {
            rebuildMods();
        }
    }

    public void setSelectedMod(String selectedMod) {
        this.selectedMod = selectedMod == null ? "" : selectedMod;
        if (open) {
            rebuildMods();
        }
    }

    public void close() {
        open = false;
    }

    private void rebuildMods() {
        mods.clear();
        List<TerminalFilters.ModCount> counts = TerminalFilters.modCounts(entries, selectedMod);
        for (TerminalFilters.ModCount count : counts) {
            mods.add(new ModRow(count.getId(), modDisplayName(count.getId()), count.getRows()));
        }
        mods.sort(new Comparator<ModRow>() {

            @Override
            public int compare(ModRow a, ModRow b) {
                int byRows = Integer.compare(b.rows, a.rows);
                if (byRows != 0) {
                    return byRows;
                }
                return a.name.toLowerCase(Locale.ROOT)
                    .compareTo(b.name.toLowerCase(Locale.ROOT));
            }
        });
        int maxScroll = maxScroll();
        if (scroll > maxScroll) {
            scroll = maxScroll;
        }
        if (scroll < 0) {
            scroll = 0;
        }
    }

    private int maxScroll() {
        return Math.max(0, mods.size() + 1 - MOD_ROWS);
    }

    private int visibleMods() {
        return Math.min(MOD_ROWS, mods.size() + 1);
    }

    private int modTop() {
        return y + LIST_TOP;
    }

    private int buttonY() {
        return modTop() + visibleMods() * ROW + BUTTON_Y_GAP;
    }

    private int buttonX() {
        return x + BUTTON_X;
    }

    private int buttonWidth() {
        return WIDTH - BUTTON_X * 2;
    }

    private int height() {
        return buttonY() - y + BUTTON_H + 4;
    }

    public void render(int mouseX, int mouseY, FontRenderer font) {
        if (!open) {
            return;
        }
        int height = height();
        SccGui.panel(x, y, WIDTH, height, SccGui.PANEL);
        SccGui.header(x + 1, y + 1, WIDTH - 2, 12);
        font.drawString(I18n.format("scc.gui.terminal.filter.title"), x + 5, y + 3, SccGui.ACCENT, false);
        font.drawString(I18n.format("scc.gui.terminal.filter.mod"), x + 5, y + 20, SccGui.MUTED, false);

        int top = modTop();
        int visible = visibleMods();
        SccGui.inset(x + 3, top - 1, WIDTH - 6, visible * ROW + 2);
        boolean overRows = mouseX >= x + 4 && mouseX < x + WIDTH - 4 && mouseY >= top && mouseY < top + visible * ROW;
        int hoveredRow = overRows ? (mouseY - top) / ROW : -1;
        for (int i = 0; i < visible; i++) {
            int index = scroll + i;
            int rowY = top + i * ROW;
            String id = index == 0 ? "" : mods.get(index - 1).id;
            String name = index == 0 ? I18n.format("scc.gui.terminal.filter.mod.all") : mods.get(index - 1).name;
            String countText = index == 0 ? "" : String.valueOf(mods.get(index - 1).rows);
            boolean selected = selectedMod.equals(id);
            if (selected) {
                SccGui.rect(x + 4, rowY, x + WIDTH - 4, rowY + ROW, SccGui.ROW_SELECTED);
            } else if (i == hoveredRow) {
                SccGui.rect(x + 4, rowY, x + WIDTH - 4, rowY + ROW, SccGui.ROW_HOVER);
            }
            if (selected) {
                SccGui.rect(x + 4, rowY + 1, x + 6, rowY + ROW - 1, SccGui.ACCENT);
            }
            int countWidth = font.getStringWidth(countText);
            int room = WIDTH - 9 - 4 - countWidth - (countText.isEmpty() ? 0 : 4);
            font.drawString(
                font.trimStringToWidth(name, Math.max(10, room)),
                x + 9,
                rowY + 2,
                selected ? SccGui.ACCENT : SccGui.TEXT,
                false);
            if (!countText.isEmpty()) {
                font.drawString(countText, x + WIDTH - 7 - countWidth, rowY + 2, SccGui.MUTED, false);
            }
        }

        int totalRows = mods.size() + 1;
        if (totalRows > MOD_ROWS) {
            int thumbHeight = Math.max(6, 768 / totalRows);
            int thumbY = top + (96 - thumbHeight) * scroll / Math.max(1, totalRows - MOD_ROWS);
            SccGui.rect(x + WIDTH - 5, thumbY, x + WIDTH - 4, thumbY + thumbHeight, SccGui.ACCENT);
        }

        boolean active = TerminalFilters.any(selectedMod);
        int buttonX = buttonX();
        int buttonY = buttonY();
        boolean hover = mouseX >= buttonX && mouseX < buttonX + buttonWidth()
            && mouseY >= buttonY
            && mouseY < buttonY + BUTTON_H;
        int topColor = !active ? SccGui.BTN_OFF_TOP : (hover ? SccGui.BTN_HOVER_TOP : SccGui.BTN_TOP);
        int bottomColor = !active ? SccGui.BTN_OFF_BOT : (hover ? SccGui.BTN_HOVER_BOT : SccGui.BTN_BOT);
        SccGui.raised(
            buttonX,
            buttonY,
            buttonWidth(),
            BUTTON_H,
            topColor,
            bottomColor,
            hover && active ? SccGui.ACCENT : SccGui.BORDER);
        int textColor = !active ? SccGui.MUTED : SccGui.TEXT;
        SccGui.glyph("cross", buttonX + 4, buttonY, 10, BUTTON_H, textColor);
        String label = font
            .trimStringToWidth(I18n.format("scc.gui.terminal.filter.reset"), Math.max(10, buttonWidth() - 20));
        font.drawString(
            label,
            buttonX + 14 + (buttonWidth() - 14 - font.getStringWidth(label)) / 2,
            buttonY + 3,
            textColor,
            false);
    }

    public List<String> tooltipLines(int mouseX, int mouseY) {
        if (!open) {
            return null;
        }
        int buttonX = buttonX();
        int buttonY = buttonY();
        if (mouseX >= buttonX && mouseX < buttonX + buttonWidth() && mouseY >= buttonY && mouseY < buttonY + BUTTON_H) {
            List<String> lines = new ArrayList<String>(1);
            lines.add(I18n.format("scc.gui.terminal.filter.reset.tip"));
            return lines;
        }
        return null;
    }

    public boolean mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (!open) {
            return false;
        }
        if (!(mouseX >= x && mouseX < x + WIDTH && mouseY >= y && mouseY < y + height())) {
            open = false;
            return true;
        }
        int buttonX = buttonX();
        int buttonY = buttonY();
        if (mouseX >= buttonX && mouseX < buttonX + buttonWidth() && mouseY >= buttonY && mouseY < buttonY + BUTTON_H) {
            if (TerminalFilters.any(selectedMod)) {
                SccGui.clickSound();
                onChange.picked("");
            }
            return true;
        }
        int top = modTop();
        int visible = visibleMods();
        if (mouseX >= x + 4 && mouseX < x + WIDTH - 4 && mouseY >= top && mouseY < top + visible * ROW) {
            int row = scroll + (mouseY - top) / ROW;
            String id;
            if (row == 0) {
                id = "";
            } else if (row > 0 && row <= mods.size()) {
                id = mods.get(row - 1).id;
            } else {
                id = null;
            }
            if (id != null) {
                SccGui.clickSound();
                onChange.picked(id.equals(selectedMod) ? "" : id);
            }
        }
        return true;
    }

    public boolean mouseScrolled(int mouseX, int mouseY, int delta) {
        if (!open) {
            return false;
        }
        if (mouseX < x || mouseX >= x + WIDTH || mouseY < y || mouseY >= y + height()) {
            return false;
        }
        scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.signum(delta)));
        return true;
    }

    public static String modDisplayName(String modId) {
        if (modId == null || modId.isEmpty()) {
            return "";
        }
        try {
            Loader loader = Loader.instance();
            if (loader != null) {
                Map<String, ModContainer> indexed = loader.getIndexedModList();
                ModContainer container = indexed == null ? null : indexed.get(modId);
                if (container == null && indexed != null) {
                    for (Map.Entry<String, ModContainer> entry : indexed.entrySet()) {
                        if (entry.getKey()
                            .equalsIgnoreCase(modId)) {
                            container = entry.getValue();
                            break;
                        }
                    }
                }
                if (container != null && container.getName() != null
                    && !container.getName()
                        .isEmpty()) {
                    return container.getName();
                }
            }
        } catch (Throwable ignored) {
            // A missing mod list (tests, early startup) falls back to the namespace.
        }
        return modId;
    }
}
