/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Hidden items window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/HiddenItemsScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;

/** Shows the craftables hidden from the terminal again, one by one or all at once. */
@SideOnly(Side.CLIENT)
public final class HiddenItemsScreen extends TerminalPanelScreen {

    private static final int ROW = 22;
    private static final int HEAD = 44;
    private static final int FOOT = 24;
    private static final int SHOW_W = 74;

    private final TerminalPreferences preferences = TerminalClientConfig.get();
    private final List<String> filtered = new ArrayList<String>();
    private GuiTextField search;
    private String query = "";
    private int scroll;
    private boolean confirming;
    private int listX;
    private int listY;
    private int listW;
    private int listH;
    private SccButton showAllButton;
    private SccButton doneButton;

    public HiddenItemsScreen(GuiScreen parent) {
        super(parent);
    }

    public static void open(GuiScreen parent) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        if (mc != null) {
            mc.displayGuiScreen(new HiddenItemsScreen(parent));
        }
    }

    private List<String> hidden() {
        return preferences.getHiddenCraftables();
    }

    private static Item itemOf(String id) {
        if (id == null || id.isEmpty() || Item.itemRegistry == null) {
            return null;
        }
        try {
            Object found = Item.itemRegistry.getObject(id);
            return found instanceof Item ? (Item) found : null;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static String nameOf(String id) {
        Item item = itemOf(id);
        if (item == null) {
            return id;
        }
        try {
            return new ItemStack(item).getDisplayName();
        } catch (RuntimeException ignored) {
            return id;
        }
    }

    @Override
    protected String windowTitle() {
        return TerminalPanelScreen.tr("scc.hidden.title");
    }

    @Override
    protected int preferredWidth() {
        return 320;
    }

    @Override
    protected int preferredHeight() {
        return 260;
    }

    @Override
    protected void layout() {
        listX = left + 6;
        listY = top + HEAD;
        listW = panelW - 12;
        listH = Math.max(20, panelH - HEAD - FOOT - 2);
        if (search == null) {
            search = new GuiTextField(fontRendererObj, left + 8, top + 24, panelW - 16, 14);
            search.setMaxStringLength(64);
            search.setEnableBackgroundDrawing(false);
            search.setText(query);
        }
        search.xPosition = left + 8;
        search.yPosition = top + 26;
        search.width = panelW - 16;
        search.height = 12;
        buildButtons();
        applyFilter();
    }

    private void buildButtons() {
        buttons.clear();
        showAllButton = null;
        doneButton = null;
        if (confirming) {
            int cx = width / 2;
            int cy = height / 2;
            buttons.add(new SccButton(TerminalPanelScreen.tr("scc.hidden.showAll"), new Runnable() {

                @Override
                public void run() {
                    showAllNow();
                }
            }).bounds(cx - 84, cy + 8, 80, 16));
            buttons.add(new SccButton(TerminalPanelScreen.tr("gui.cancel"), new Runnable() {

                @Override
                public void run() {
                    setConfirming(false);
                }
            }).bounds(cx + 4, cy + 8, 80, 16));
            return;
        }
        showAllButton = new SccButton(TerminalPanelScreen.tr("scc.hidden.showAll"), new Runnable() {

            @Override
            public void run() {
                setConfirming(true);
            }
        }).bounds(left + 8, top + panelH - 20, 80, 16);
        buttons.add(showAllButton);
        doneButton = new SccButton(TerminalPanelScreen.tr("gui.done"), new Runnable() {

            @Override
            public void run() {
                closeScreen();
            }
        }).bounds(left + panelW - 88, top + panelH - 20, 80, 16);
        buttons.add(doneButton);
    }

    private void setConfirming(boolean value) {
        confirming = value;
        if (search != null) {
            search.setFocused(false);
        }
        buildButtons();
    }

    private void applyFilter() {
        filtered.clear();
        String needle = query == null ? ""
            : query.trim()
                .toLowerCase(Locale.ROOT);
        for (String id : hidden()) {
            if (needle.isEmpty()) {
                filtered.add(id);
            } else if (needle.startsWith("@")) {
                if (id.toLowerCase(Locale.ROOT)
                    .startsWith(needle.substring(1))) {
                    filtered.add(id);
                }
            } else {
                String haystack = (nameOf(id) + " " + id).toLowerCase(Locale.ROOT);
                boolean all = true;
                for (String token : needle.split("\\s+")) {
                    if (!haystack.contains(token)) {
                        all = false;
                        break;
                    }
                }
                if (all) {
                    filtered.add(id);
                }
            }
        }
        clampScroll();
    }

    private void clampScroll() {
        int max = Math.max(0, filtered.size() * ROW - listH);
        scroll = Math.max(0, Math.min(max, scroll));
    }

    private void show(String id) {
        preferences.unhideCraftable(id);
        TerminalClientConfig.save();
        applyFilter();
    }

    private void showAllNow() {
        preferences.clearHiddenCraftables();
        TerminalClientConfig.save();
        confirming = false;
        buildButtons();
        applyFilter();
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (search != null) {
            search.updateCursorCounter();
        }
    }

    @Override
    protected void renderBody(int mouseX, int mouseY, float partialTicks) {
        String countText = TerminalPanelScreen.tr("scc.hidden.count", Integer.toString(hidden().size()));
        fitted.right(countText, left + panelW - 8, top + 4, panelW - 16, SccGui.MUTED);
        if (confirming) {
            SccGui.rect(0, 0, width, height, 0x80000000);
            int boxW = Math.min(width - 16, 220);
            int boxH = 64;
            int boxX = (width - boxW) / 2;
            int boxY = height / 2 - 34;
            SccGui.panel(boxX, boxY, boxW, boxH, SccGui.BG);
            int textY = boxY + 8;
            for (Object part : fontRendererObj.listFormattedStringToWidth(
                TerminalPanelScreen.tr("scc.hidden.confirm", Integer.toString(hidden().size())),
                boxW - 16)) {
                fontRendererObj.drawString(String.valueOf(part), boxX + 8, textY, SccGui.TEXT, false);
                textY += 10;
            }
            return;
        }
        SccGui.inset(left + 6, top + 20, panelW - 12, 16);
        search.drawTextBox();
        if (search.getText()
            .isEmpty() && !search.isFocused()) {
            fontRendererObj
                .drawString(TerminalPanelScreen.tr("scc.hidden.search"), left + 12, top + 28, SccGui.HINT_TEXT, false);
        }
        SccGui.inset(listX, listY - 2, listW, listH + 4);
        clampScroll();
        if (showAllButton != null) {
            showAllButton.active(!hidden().isEmpty());
            showAllButton.hidden(hidden().isEmpty());
        }
        if (filtered.isEmpty()) {
            String key = hidden().isEmpty() ? "scc.hidden.empty" : "scc.hidden.noMatch";
            int textY = listY + 8;
            for (Object part : fontRendererObj.listFormattedStringToWidth(TerminalPanelScreen.tr(key), listW - 16)) {
                fontRendererObj.drawString(String.valueOf(part), listX + 8, textY, SccGui.MUTED, false);
                textY += 10;
            }
            return;
        }
        boolean scissored = beginScissor(listX, listY, listX + listW - listX, listH);
        int first = Math.max(0, scroll / ROW);
        int buttonX = listX + listW - 8 - SHOW_W;
        for (int index = first; index < filtered.size(); index++) {
            int rowY = listY + index * ROW - scroll;
            if (rowY > listY + listH) {
                break;
            }
            int right = listX + listW - 8;
            boolean hover = mouseX >= listX && mouseX < right
                && mouseY >= rowY
                && mouseY < rowY + ROW
                && mouseY >= listY
                && mouseY < listY + listH;
            if (hover) {
                SccGui.rectAmongItems(listX + 1, rowY, right, rowY + ROW, SccGui.ROW_HOVER);
            }
            String id = filtered.get(index);
            Item item = itemOf(id);
            if (item != null) {
                drawItemStack(new ItemStack(item), listX + 4, rowY + 3);
            } else {
                SccGui.rectAmongItems(listX + 4, rowY + 3, listX + 20, rowY + 19, SccGui.BORDER);
                fontRendererObj.drawString("?", listX + 10, rowY + 7, SccGui.MUTED, false);
            }
            int textX = listX + 24;
            int textW = buttonX - 6 - textX;
            if (item != null) {
                fitted.text(nameOf(id), textX, rowY + 2, textW, SccGui.TEXT);
                fitted.text(id, textX, rowY + 12, textW, SccGui.MUTED);
            } else {
                fitted.text(id, textX, rowY + 2, textW, SccGui.TEXT);
                fitted.text(TerminalPanelScreen.tr("scc.hidden.missing"), textX, rowY + 12, textW, SccGui.MUTED);
            }
            SccButton rowButton = new SccButton(TerminalPanelScreen.tr("scc.hidden.show"), new Runnable() {

                @Override
                public void run() {
                    show(id);
                }
            }).bounds(buttonX, rowY + 3, SHOW_W, 16);
            rowButton.render(fontRendererObj, mouseX, mouseY);
        }
        if (scissored) {
            endScissor();
        }
        drawScroll(listX + listW - 6, listY, listH, filtered.size(), Math.max(1, listH / ROW), scroll / ROW);
    }

    @Override
    protected boolean clickBody(int mouseX, int mouseY, int mouseButton) {
        if (confirming) {
            return true;
        }
        if (inside(mouseX, mouseY, search.xPosition, search.yPosition - 2, search.width, 18)) {
            search.mouseClicked(mouseX, mouseY, mouseButton);
            search.setFocused(true);
            return true;
        }
        if (search.isFocused()) {
            search.setFocused(false);
        }
        if (mouseButton == 0 && inside(mouseX, mouseY, listX, listY, listW - 8, listH)) {
            int index = (int) ((mouseY - listY + scroll) / (double) ROW);
            if (index >= 0 && index < filtered.size()) {
                SccButton.clickSound();
                show(filtered.get(index));
                return true;
            }
        }
        return false;
    }

    @Override
    protected boolean scrollBody(int direction) {
        int max = Math.max(0, filtered.size() * ROW - listH);
        if (max > 0) {
            scroll = Math.max(0, Math.min(max, scroll + direction * ROW * 2));
            return true;
        }
        return false;
    }

    @Override
    protected boolean keyBody(char typedChar, int keyCode) {
        if (confirming) {
            return true;
        }
        if (search != null && search.isFocused()) {
            if (search.textboxKeyTyped(typedChar, keyCode)) {
                query = search.getText();
                scroll = 0;
                applyFilter();
                return true;
            }
            if (keyCode == 200) {
                scrollBody(-1);
                return true;
            }
            if (keyCode == 208) {
                scrollBody(1);
                return true;
            }
        }
        return false;
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (confirming) {
            if (keyCode == 1) {
                setConfirming(false);
                return;
            }
            if (keyCode == 28 || keyCode == 156) {
                showAllNow();
                return;
            }
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    protected List<String> tooltipAt(int mouseX, int mouseY) {
        if (confirming) {
            return null;
        }
        if (inside(mouseX, mouseY, listX, listY, listW - 8, listH)) {
            return java.util.Collections.singletonList(TerminalPanelScreen.tr("scc.hidden.showTip"));
        }
        return null;
    }
}
