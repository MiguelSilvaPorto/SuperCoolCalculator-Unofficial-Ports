/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item picker adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX)
 * client/screen/ItemPickerScreen.java: search field, craftable-only filter, 18 px grid,
 * scrolling, count and Enter. Choices are the items registered in 1.7.10.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorActionMessage;
import io.github.miguelsilvaporto.sccport.calculator.ItemPickerModel;
import io.github.miguelsilvaporto.sccport.order.client.CraftableClient;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.client.ScaledWindow;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGuiScale;

/** Searchable grid of all registered items. */
@SideOnly(Side.CLIENT)
public final class ItemPickerScreen extends GuiScreen implements ScaledWindow {

    private static final int ITEM_W = 400;
    private static final int ITEM_H = 300;
    private static final int HEADER_H = 44;
    private static final int FOOTER_H = 16;

    private static List<Entry> all;
    private static String lastQuery = "";
    private static boolean onlyCraftable;

    private final GuiScreen parent;
    private final List<Entry> shown = new ArrayList<Entry>();
    private final List<SccButton> buttons = new ArrayList<SccButton>();
    private final RenderItem itemRender = new RenderItem();
    private GuiTextField search;
    private String query = lastQuery;
    private int left;
    private int top;
    private int panelW;
    private int panelH;
    private int gridX;
    private int gridY;
    private int gridW;
    private int gridH;
    private int cols;
    private int scroll;
    private int seenRevision = -1;

    private static final class Entry implements ItemPickerModel.Entry {

        final ItemKey key;
        final String name;
        final String registry;
        final ItemStack icon;
        final String search;

        Entry(ItemKey key, String name, String registry, ItemStack icon) {
            this.key = key;
            this.name = name == null ? "" : name;
            this.registry = registry == null ? "" : registry;
            this.icon = icon;
            String mod = "";
            int colon = this.registry.indexOf(':');
            if (colon > 0) {
                mod = this.registry.substring(0, colon);
            }
            this.search = (this.name + " " + this.registry + " @" + mod).toLowerCase(Locale.ROOT);
        }

        @Override
        public ItemKey getKey() {
            return key;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public String getRegistryName() {
            return registry;
        }
    }

    public ItemPickerScreen(GuiScreen parent) {
        this.parent = parent;
    }

    @SuppressWarnings("unchecked")
    private static List<Entry> allItems() {
        if (all != null) {
            return all;
        }
        Map<String, Entry> unique = new LinkedHashMap<String, Entry>();
        try {
            for (Object object : Item.itemRegistry) {
                if (!(object instanceof Item)) {
                    continue;
                }
                Item item = (Item) object;
                String registry;
                try {
                    registry = Item.itemRegistry.getNameForObject(item);
                } catch (Throwable ignored) {
                    registry = null;
                }
                if (registry == null || registry.isEmpty() || "minecraft:air".equals(registry)) {
                    continue;
                }
                ItemPickerModel.RegistryEntry modelEntry = ItemPickerModel.registryEntry(item, registry);
                if (modelEntry == null) {
                    continue;
                }
                ItemStack icon = modelEntry.getKey()
                    .toStack(1);
                String keyText = registry + "|"
                    + modelEntry.getKey()
                        .getDamage();
                if (!unique.containsKey(keyText)) {
                    unique.put(keyText, new Entry(modelEntry.getKey(), modelEntry.getName(), registry, icon));
                }
            }
        } catch (Throwable ignored) {
            // Registry unavailable: leave the list empty instead of breaking the window.
        }
        List<Entry> list = new ArrayList<Entry>(unique.values());
        Collections.sort(list, new Comparator<Entry>() {

            @Override
            public int compare(Entry first, Entry second) {
                int byName = first.name.compareToIgnoreCase(second.name);
                return byName != 0 ? byName : first.registry.compareToIgnoreCase(second.registry);
            }
        });
        all = Collections.unmodifiableList(list);
        return all;
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public int wantedGuiScale() {
        return SccGuiScale.wanted(0, ITEM_W + 8, ITEM_H + 8);
    }

    @Override
    public void initGui() {
        int wanted = wantedGuiScale();
        if (wanted > 0 && SccGuiScale.apply(wanted)) {
            return;
        }
        super.initGui();
        panelW = Math.max(260, Math.min(ITEM_W, width - 16));
        panelH = Math.max(180, Math.min(ITEM_H, height - 16));
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        gridX = left + 6;
        gridY = top + HEADER_H;
        gridW = panelW - 12;
        gridH = Math.max(18, panelH - HEADER_H - FOOTER_H - 6);
        cols = ItemPickerModel.columns(gridW);
        search = new GuiTextField(fontRendererObj, left + 8, top + 24, Math.max(40, panelW - 116), 14);
        search.setMaxStringLength(ItemPickerModel.MAX_QUERY);
        search.setText(query == null ? "" : query);
        search.setFocused(true);
        search.setEnableBackgroundDrawing(false);
        buttons.clear();
        SccButton craft = new SccButton(tr("scc.gui.pick.craftable"), () -> {
            onlyCraftable = !onlyCraftable;
            scroll = 0;
            if (onlyCraftable && !CraftableClient.isReceived()) {
                CalculatorClientState.action(CalculatorActionMessage.OP_CRAFTABLE);
            }
            rebuildButtons();
            applyFilter();
        }).icon("craft", onlyCraftable)
            .selected(onlyCraftable)
            .bounds(left + panelW - 104, top + 24, 96, 14)
            .describe(
                tr("scc.gui.pick.craftable"),
                tr(onlyCraftable ? "scc.gui.state.on" : "scc.gui.state.off"),
                tr("scc.tip.craftable"));
        buttons.add(craft);
        if (onlyCraftable && !CraftableClient.isReceived()) {
            CalculatorClientState.action(CalculatorActionMessage.OP_CRAFTABLE);
        }
        seenRevision = CraftableClient.revision();
        applyFilter();
    }

    private void rebuildButtons() {
        if (buttons.size() == 1) {
            SccButton old = buttons.get(0);
            old.icon("craft", onlyCraftable)
                .selected(onlyCraftable)
                .describe(
                    tr("scc.gui.pick.craftable"),
                    tr(onlyCraftable ? "scc.gui.state.on" : "scc.gui.state.off"),
                    tr("scc.tip.craftable"));
        }
    }

    private void applyFilter() {
        shown.clear();
        List<Entry> entries = allItems();
        if (onlyCraftable && !CraftableClient.isReceived()) {
            scroll = 0;
            return;
        }
        List<Entry> filtered = new ArrayList<Entry>();
        List<? extends ItemPickerModel.Entry> raw = ItemPickerModel
            .filter(entries, query, onlyCraftable, key -> CraftableClient.isCraftable(key));
        for (ItemPickerModel.Entry entry : raw) {
            if (entry instanceof Entry) {
                filtered.add((Entry) entry);
            }
        }
        if (query == null || query.trim()
            .isEmpty()) {
            shown.addAll(filtered);
        } else {
            String needle = query.trim()
                .toLowerCase(Locale.ROOT);
            String[] words = needle.split("\\s+");
            List<Entry> starts = new ArrayList<Entry>();
            List<Entry> contains = new ArrayList<Entry>();
            for (Entry entry : filtered) {
                String name = entry.name.toLowerCase(Locale.ROOT);
                boolean matches = words.length > 0 && words[0].charAt(0) != '@' && name.equals(needle);
                if (matches) {
                    starts.add(entry);
                } else {
                    contains.add(entry);
                }
            }
            shown.addAll(starts);
            shown.addAll(contains);
        }
        clampScroll();
    }

    private void clampScroll() {
        scroll = ItemPickerModel.clampScroll(scroll, shown.size(), cols, gridH);
    }

    private void pick(Entry entry) {
        if (entry == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            return;
        }
        if (parent instanceof CalculatorScreen) {
            ((CalculatorScreen) parent).pickTarget(entry.key);
            mc.displayGuiScreen(parent);
        } else {
            mc.displayGuiScreen(new CalculatorScreen(entry.icon.copy(), parent));
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (seenRevision != CraftableClient.revision()) {
            seenRevision = CraftableClient.revision();
            if (onlyCraftable) {
                applyFilter();
            }
        }
        drawDefaultBackground();
        SccGui.panel(left, top, panelW, panelH, SccGui.BG);
        SccGui.rect(left + 1, top + 1, left + panelW - 1, top + HEADER_H - 2, SccGui.HEADER);
        SccGui.rect(left + 1, top + HEADER_H - 2, left + panelW - 1, top + HEADER_H - 1, SccGui.BORDER);
        SccGui.clippedText(fontRendererObj, tr("scc.gui.pick.title"), left + 8, top + 9, panelW - 16, SccGui.ACCENT);
        SccGui.inset(left + 6, top + 21, panelW - 12, 18);
        if (search != null) {
            search.drawTextBox();
            if (search.getText()
                .isEmpty() && !search.isFocused()) {
                fontRendererObj.drawString(tr("scc.gui.pick.search"), left + 10, top + 27, SccGui.HINT_TEXT);
            }
        }
        SccButton.renderAll(buttons, fontRendererObj, mouseX, mouseY);
        SccGui.rect(gridX, gridY, gridX + gridW, gridY + gridH, SccGui.PANEL);
        beginScissor(gridX, gridY, gridW, gridH);
        Entry hovered = null;
        int firstRow = Math.max(0, (scroll - 2) / 18 - 1);
        int lastRow = (scroll + gridH) / 18 + 1;
        int firstIndex = Math.min(shown.size(), firstRow * cols);
        int lastIndex = Math.min(shown.size(), (lastRow + 1) * cols);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        RenderHelper.enableGUIStandardItemLighting();
        try {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            for (int index = firstIndex; index < lastIndex; index++) {
                int col = index % cols;
                int row = index / cols;
                int x = gridX + 2 + col * 18;
                int y = gridY + 2 + row * 18 - scroll;
                if (y + 18 < gridY || y > gridY + gridH) {
                    continue;
                }
                boolean hover = mouseX >= x && mouseX < x + 18
                    && mouseY >= y
                    && mouseY < y + 18
                    && mouseY >= gridY
                    && mouseY < gridY + gridH;
                SccGui.rect(x, y, x + 18, y + 18, hover ? SccGui.GRID_HOVER : 0x16161C27);
                if (hover) {
                    hovered = shown.get(index);
                }
                try {
                    itemRender.renderItemAndEffectIntoGUI(
                        fontRendererObj,
                        mc.getTextureManager(),
                        shown.get(index).icon,
                        x + 1,
                        y + 1);
                } catch (Throwable ignored) {
                    // a broken foreign item must not break the picker
                }
                SccGui.rect(x, y, x + 18, y + 1, 0x55FFFFFF);
            }
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glPopAttrib();
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
        endScissor();
        SccGui.panel(gridX, gridY, gridW, gridH, 0);
        int totalHeight = ItemPickerModel.rows(shown.size(), cols) * 18 + 4;
        if (totalHeight > gridH) {
            int x = gridX + gridW - 3;
            int thumb = Math.max(16, gridH * gridH / totalHeight);
            int y = gridY + (int) ((long) (gridH - thumb) * scroll / Math.max(1, totalHeight - gridH));
            SccGui.rect(x, gridY, x + 2, gridY + gridH, SccGui.SCROLL_THUMB);
            SccGui.rect(x, y, x + 2, y + thumb, SccGui.ACCENT);
        }
        SccGui.clippedText(
            fontRendererObj,
            tr("scc.gui.pick.count", CalculatorText.grouped(shown.size())),
            left + 8,
            top + panelH - 13,
            panelW - 16,
            SccGui.MUTED);
        List<String> buttonTip = SccButton.tooltipAt(buttons, mouseX, mouseY);
        if (buttonTip != null && !buttonTip.isEmpty()) {
            SccGui.tooltip(fontRendererObj, buttonTip, mouseX, mouseY, width, height);
        } else if (hovered != null) {
            List<String> lines = new ArrayList<String>(1);
            lines.add("\u00a7f" + hovered.name);
            SccGui.tooltip(fontRendererObj, lines, mouseX, mouseY, width, height);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        for (SccButton each : buttons) {
            if (each != null && each.click(mouseX, mouseY)) {
                return;
            }
        }
        if (search != null && mouseX >= left + 6
            && mouseX < left + panelW - 6
            && mouseY >= top + 21
            && mouseY < top + 39) {
            search.mouseClicked(mouseX - search.xPosition, mouseY - search.yPosition, button);
            search.setFocused(true);
            return;
        }
        if (search != null) {
            search.setFocused(false);
        }
        int index = ItemPickerModel.slotAt(mouseX, mouseY, gridX, gridY, gridW, gridH, cols, scroll, shown.size());
        if (index >= 0) {
            pick(shown.get(index));
            return;
        }
        if (mouseX >= gridX && mouseX < gridX + gridW && mouseY >= gridY && mouseY < gridY + gridH) {
            return;
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null) {
                mc.displayGuiScreen(parent);
            }
            return;
        }
        if (search != null && search.isFocused()) {
            if (search.textboxKeyTyped(typedChar, keyCode)) {
                query = search.getText();
                lastQuery = query;
                scroll = 0;
                applyFilter();
                return;
            }
            if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
                if (!shown.isEmpty()) {
                    pick(shown.get(0));
                }
                return;
            }
        }
        if (keyCode == Keyboard.KEY_DOWN) {
            scrollBy(1);
            return;
        }
        if (keyCode == Keyboard.KEY_UP) {
            scrollBy(-1);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    private void scrollBy(int rows) {
        scroll += rows * 18;
        clampScroll();
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.displayWidth <= 0 || mc.displayHeight <= 0) {
            return;
        }
        int mouseX = Mouse.getEventX() * width / mc.displayWidth;
        int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        if (mouseX >= gridX && mouseX < gridX + gridW && mouseY >= gridY && mouseY < gridY + gridH) {
            scroll -= (int) (Math.signum(wheel) * 36);
            clampScroll();
        }
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (search != null) {
            search.updateCursorCounter();
        }
    }

    private static String tr(String key, Object... args) {
        return CalculatorText.tr(key, args);
    }

    private void beginScissor(int x, int y, int w, int h) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || width <= 0 || height <= 0) {
            return;
        }
        float scale = (float) mc.displayWidth / (float) width;
        int sx = (int) (x * scale);
        int sy = mc.displayHeight - (int) ((y + h) * scale);
        int sw = (int) (w * scale);
        int sh = (int) (h * scale);
        GL11.glPushAttrib(GL11.GL_SCISSOR_BIT);
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(sx, sy, Math.max(0, sw), Math.max(0, sh));
    }

    private void endScissor() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glPopAttrib();
    }
}
