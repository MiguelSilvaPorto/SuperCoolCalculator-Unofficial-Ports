/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Manual machine picker window, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/MachinePickerScreen.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.client.SizedScreen;
import io.github.miguelsilvaporto.sccport.processing.MachinePickerOptions;
import io.github.miguelsilvaporto.sccport.processing.ProcessingNetwork;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;

/** Searchable list of machine categories; the server validates the chosen id again. */
@SideOnly(Side.CLIENT)
public final class MachinePickerScreen extends SizedScreen {

    private static final int ROW = 22;
    private static final int HEAD = 36;
    private static final int FOOT = 26;

    private final ProcessingCalculatorScreen parent;
    private final int x;
    private final int y;
    private final int z;
    private final String currentMachine;
    private final String currentCategory;
    private final List<MachinePickerOptions.Entry> all = new ArrayList<MachinePickerOptions.Entry>();
    private final List<MachinePickerOptions.Entry> shown = new ArrayList<MachinePickerOptions.Entry>();
    private final List<SccButton> buttons = new ArrayList<SccButton>();
    private int panelW;
    private int panelH;
    private int left;
    private int top;
    private int scroll;
    private String query = "";
    private boolean searchFocused = true;
    private int hidden;

    public MachinePickerScreen(ProcessingCalculatorScreen parent, int x, int y, int z, String currentMachine,
        String currentCategory) {
        this.parent = parent;
        this.x = x;
        this.y = y;
        this.z = z;
        this.currentMachine = currentMachine == null ? "" : currentMachine;
        this.currentCategory = currentCategory == null ? "" : currentCategory;
        all.addAll(MachinePickerOptions.entries());
    }

    private static String tr(String key) {
        return StatCollector.translateToLocal(key);
    }

    private static String tr(String key, Object... args) {
        return StatCollector.translateToLocalFormatted(key, args);
    }

    @Override
    public int[] windowBounds() {
        return new int[] { left, top, panelW, panelH };
    }

    @Override
    public void initGui() {
        panelW = Math.min(width - 20, 320);
        panelH = Math.min(height - 20, 240);
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        filter(query);
        buttons.clear();
        SccButton auto = new SccButton(tr("scc_processing.gui.machine.auto"), new Runnable() {

            @Override
            public void run() {
                pick(null);
            }
        });
        auto.bounds(left + 6, top + panelH - 20, 86, 15);
        auto.describe(tr("scc_processing.gui.machine.auto"), null, tr("scc_processing.gui.machine.auto.tip"));
        buttons.add(auto);
        SccButton close = new SccButton(tr("scc_processing.gui.machine.close"), new Runnable() {

            @Override
            public void run() {
                close();
            }
        });
        close.bounds(left + panelW - 66, top + panelH - 20, 60, 15);
        buttons.add(close);
        int currentRow = -1;
        for (int i = 0; i < shown.size(); i++) {
            if (isCurrent(shown.get(i))) {
                currentRow = i;
                break;
            }
        }
        if (currentRow >= 0) {
            scroll = Math.max(0, Math.min(maxScroll(), currentRow - 1));
        }
    }

    private void close() {
        mc.displayGuiScreen(parent);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private void pick(MachinePickerOptions.Entry entry) {
        String machine = entry == null ? "" : entry.machine;
        String category = entry == null ? "" : entry.category;
        ProcessingNetwork.sendMachinePick(x, y, z, machine, category, mc.thePlayer);
        close();
    }

    private boolean isCurrent(MachinePickerOptions.Entry entry) {
        if (currentCategory.isEmpty() && currentMachine.isEmpty()) {
            return false;
        }
        if (currentCategory.equals(entry.category)) {
            return currentMachine.isEmpty() || currentMachine.equals(entry.machine);
        }
        return currentMachine.equals(entry.machine) && !currentMachine.isEmpty();
    }

    private void filter(String text) {
        shown.clear();
        hidden = 0;
        String needle = text == null ? ""
            : text.trim()
                .toLowerCase(Locale.ROOT);
        for (MachinePickerOptions.Entry entry : all) {
            if (entry.category.equals(TaughtRecipeAnyMarker.ANY) && !needle.isEmpty()
                && !entry.search.contains(needle)) {
                hidden++;
                continue;
            }
            if (needle.isEmpty() || entry.search.contains(needle)) {
                shown.add(entry);
            }
        }
        int rows = Math.max(1, (panelH - HEAD - FOOT) / ROW);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, shown.size() - rows)));
    }

    private int maxScroll() {
        int rows = Math.max(1, (panelH - HEAD - FOOT) / ROW);
        return Math.max(0, shown.size() - rows);
    }

    private int rowAt(int mouseX, int mouseY) {
        int listTop = top + HEAD;
        int listBottom = top + panelH - FOOT;
        if (mouseX < left + 4 || mouseX >= left + panelW - 4 || mouseY < listTop || mouseY >= listBottom) {
            return -1;
        }
        int index = scroll + (mouseY - listTop) / ROW;
        return index >= 0 && index < shown.size() ? index : -1;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 0 && SccButton.clicked(buttons, mouseX, mouseY)) {
            return;
        }
        if (mouseButton == 0) {
            int row = rowAt(mouseX, mouseY);
            if (row >= 0) {
                SccButton.clickSound();
                pick(shown.get(row));
                return;
            }
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            close();
            return;
        }
        if (keyCode == Keyboard.KEY_BACK && !query.isEmpty()) {
            query = query.substring(0, query.length() - 1);
            scroll = 0;
            filter(query);
            return;
        }
        if (typedChar >= 32 && typedChar != 127 && query.length() < 64) {
            query += typedChar;
            scroll = 0;
            filter(query);
        }
    }

    @Override
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            scroll = Math.max(0, Math.min(maxScroll(), scroll + (wheel > 0 ? -1 : 1)));
            return;
        }
        super.handleMouseInput();
    }

    /** The machine as an item, or null when only its kind of recipe is known. */
    private static net.minecraft.item.ItemStack icon(MachinePickerOptions.Entry entry) {
        net.minecraft.item.Item item = null;
        if (!entry.machine.isEmpty()) {
            // Some blocks, such as the brewing stand, are held as an item of the same name.
            item = (net.minecraft.item.Item) net.minecraft.item.Item.itemRegistry.getObject(entry.machine);
            if (item == null) {
                item = net.minecraft.item.Item
                    .getItemFromBlock(net.minecraft.block.Block.getBlockFromName(entry.machine));
            }
        }
        return item == null ? null : new net.minecraft.item.ItemStack(item);
    }

    private String displayName(MachinePickerOptions.Entry entry) {
        try {
            net.minecraft.item.ItemStack stack = icon(entry);
            if (stack != null) {
                return stack.getDisplayName();
            }
        } catch (RuntimeException ignored) {
            // A foreign item that cannot name itself is shown by the name of its recipes.
        }
        return entry.category;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        SccGui.panel(left, top, panelW, panelH, SccGui.BG);
        SccGui.header(left + 1, top + 1, panelW - 2, 14);
        SccGui.clippedText(
            fontRendererObj,
            tr("scc_processing.gui.machine.title"),
            left + 6,
            top + 4,
            panelW - 12,
            SccGui.ACCENT);
        SccGui.inset(left + 6, top + 19, panelW - 12, 14);
        String queryShown = query.isEmpty() ? "\u00a77" + tr("scc_processing.gui.machine.search") : query;
        SccGui.clippedText(fontRendererObj, queryShown, left + 9, top + 22, panelW - 18, SccGui.TEXT);
        int listTop = top + HEAD;
        int listBottom = top + panelH - FOOT;
        SccGui.inset(left + 4, listTop - 2, panelW - 8, listBottom - listTop + 4);
        int mouseRow = rowAt(mouseX, mouseY);
        int rows = (listBottom - listTop) / ROW;
        for (int i = 0; i <= rows; i++) {
            int index = scroll + i;
            if (index >= shown.size()) {
                break;
            }
            MachinePickerOptions.Entry entry = shown.get(index);
            int rowY = listTop + i * ROW;
            if (rowY + ROW > listBottom) {
                break;
            }
            if (index == mouseRow) {
                SccGui.rect(left + 5, rowY, left + panelW - 5, rowY + ROW, SccGui.ROW_HOVER);
            }
            if (isCurrent(entry)) {
                SccGui.rect(left + 5, rowY, left + panelW - 5, rowY + ROW, SccGui.ROW_SELECTED);
            }
            SccGui.slot(left + 6, rowY + 2);
            net.minecraft.item.ItemStack stack = icon(entry);
            if (stack != null) {
                SccGui.item(itemRender, fontRendererObj, mc.getTextureManager(), stack, left + 7, rowY + 3);
            }
            SccGui.clippedText(
                fontRendererObj,
                displayName(entry),
                left + 28,
                rowY + 3,
                panelW - 36,
                isCurrent(entry) ? SccGui.ACCENT : SccGui.TEXT);
            SccGui.clippedText(fontRendererObj, entry.category, left + 28, rowY + 13, panelW - 36, SccGui.MUTED);
        }
        if (shown.isEmpty()) {
            SccGui.clippedText(
                fontRendererObj,
                tr("scc_processing.gui.machine.none"),
                left + 8,
                listTop + 4,
                panelW - 16,
                SccGui.MUTED);
        }
        SccButton.renderAll(buttons, fontRendererObj, mouseX, mouseY);
        if (mouseRow >= 0) {
            MachinePickerOptions.Entry entry = shown.get(mouseRow);
            List<String> lines = new ArrayList<String>();
            lines.add("\u00a7f" + displayName(entry));
            lines.add("\u00a77" + entry.category);
            if (!entry.machine.isEmpty()) {
                lines.add("\u00a78" + entry.machine);
            }
            SccGui.tooltip(fontRendererObj, lines, mouseX, mouseY, width, height);
        } else {
            List<String> lines = SccButton.tooltipAt(buttons, mouseX, mouseY);
            if (lines != null && !lines.isEmpty()) {
                SccGui.tooltip(fontRendererObj, lines, mouseX, mouseY, width, height);
            }
        }
    }

    /** Tiny indirection so the screen needs no import of the ANY_MACHINE constant. */
    private static final class TaughtRecipeAnyMarker {

        static final String ANY = "*";
    }
}
