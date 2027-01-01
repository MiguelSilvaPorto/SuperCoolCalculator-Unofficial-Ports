/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item and fluid picker of the Logic Calculator editor, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), client/screen/ItemPickerScreen.java. The 1.7.10 registry lists items and
 * Forge fluids; click chooses, right click or Esc returns to the editor.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.client.ItemUnderMouse;
import io.github.miguelsilvaporto.sccport.logic.LogicItemKey;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGuiScale;
import io.github.miguelsilvaporto.sccport.terminal.client.SizedScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;

/** Full-screen picker of every item and fluid of the game, for the Logic and the Processing Calculator. */
@SideOnly(Side.CLIENT)
public final class LogicItemPickerScreen extends SizedScreen implements ItemUnderMouse {

    public interface Pick {

        void picked(LogicItemKey key);
    }

    private static final int ITEM_W = 400;
    private static final int ITEM_H = 300;

    private final GuiScreen parent;
    private final Pick callback;
    private final boolean allowFluids;
    /** Every item with all its variants takes a moment to name in a big pack, so it is done once per language. */
    private static List<Entry> cached;
    private static String cachedFor;
    private final List<Entry> all = new ArrayList<Entry>();
    private final List<Entry> shown = new ArrayList<Entry>();
    private GuiTextField search;
    private String filter = "";
    private int left;
    private int top;
    private int panelW;
    private int panelH;
    private int listX;
    private int listY;
    private int listW;
    private int listH;
    private int columns;
    private int rows;
    private int scroll;

    private static final class Entry {

        final LogicItemKey key;
        final String name;
        final String search;
        final ItemStack icon;

        Entry(LogicItemKey key, String name, ItemStack icon) {
            this.key = key;
            this.name = name == null ? "" : name;
            this.icon = icon;
            String encoded = key == null ? "" : key.encode();
            this.search = (this.name + " " + encoded).toLowerCase(Locale.ROOT);
        }
    }

    public LogicItemPickerScreen(GuiScreen parent, boolean allowFluids, Pick callback) {
        this.parent = parent;
        this.allowFluids = allowFluids;
        this.callback = callback;
        buildEntries();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public int[] windowBounds() {
        return new int[] { left, top, panelW, panelH };
    }

    @Override
    public int wantedGuiScale() {
        return SccGuiScale.wanted(chosenGuiScale(), ITEM_W + 8, ITEM_H + 8);
    }

    @SuppressWarnings("unchecked")
    private void buildEntries() {
        all.clear();
        String wanted = allowFluids + " " + net.minecraft.client.Minecraft.getMinecraft().gameSettings.language;
        if (cached != null && wanted.equals(cachedFor)) {
            all.addAll(cached);
            refresh();
            return;
        }
        java.util.LinkedHashMap<String, Entry> unique = new java.util.LinkedHashMap<String, Entry>();
        try {
            for (Object object : Item.itemRegistry) {
                if (!(object instanceof Item)) {
                    continue;
                }
                for (ItemStack stack : variants((Item) object)) {
                    addItem(unique, stack);
                }
            }
        } catch (Throwable ignored) {
            // registry unavailable
        }
        if (allowFluids) {
            try {
                Map<String, Fluid> fluids = FluidRegistry.getRegisteredFluids();
                if (fluids != null) {
                    for (Map.Entry<String, Fluid> fluidEntry : fluids.entrySet()) {
                        Fluid fluid = fluidEntry.getValue();
                        if (fluid == null) {
                            continue;
                        }
                        LogicItemKey key = LogicItemKey.ofFluid(TerminalFluidKey.of(fluid, null));
                        if (key == null || unique.containsKey(key.encode())) {
                            continue;
                        }
                        String name = null;
                        try {
                            name = fluid.getLocalizedName(new net.minecraftforge.fluids.FluidStack(fluid, 1000));
                        } catch (Throwable ignored) {
                            name = null;
                        }
                        if (name == null || name.isEmpty()) {
                            name = fluidEntry.getKey();
                        }
                        unique.put(key.encode(), new Entry(key, name, key.display()));
                    }
                }
            } catch (Throwable ignored) {
                // no fluids registered
            }
        }
        for (Entry entry : unique.values()) {
            all.add(entry);
        }
        Collections.sort(all, new Comparator<Entry>() {

            @Override
            public int compare(Entry a, Entry b) {
                int byName = a.name.compareToIgnoreCase(b.name);
                return byName != 0 ? byName
                    : a.key.encode()
                        .compareTo(b.key.encode());
            }
        });
        cached = new ArrayList<Entry>(all);
        cachedFor = wanted;
        refresh();
    }

    /** The item as the creative inventory shows it: charcoal beside coal, every plate of a material item. */
    @SuppressWarnings("unchecked")
    private static List<ItemStack> variants(Item item) {
        List<ItemStack> found = new ArrayList<ItemStack>();
        try {
            for (net.minecraft.creativetab.CreativeTabs tab : item.getCreativeTabs()) {
                item.getSubItems(item, tab, found);
            }
        } catch (RuntimeException ignored) {
            // an item of another mod that cannot list itself still has its plain form
        } catch (LinkageError ignored) {
            // the same
        }
        if (found.isEmpty()) {
            found.add(new ItemStack(item, 1, 0));
        }
        return found;
    }

    private static void addItem(Map<String, Entry> unique, ItemStack stack) {
        try {
            LogicItemKey key = stack == null || stack.getItem() == null ? null : LogicItemKey.ofStack(stack);
            if (key != null && key.isItem() && !unique.containsKey(key.encode())) {
                String name = stack.getDisplayName();
                unique.put(key.encode(), new Entry(key, name == null || name.isEmpty() ? key.encode() : name, stack));
            }
        } catch (RuntimeException ignored) {
            // one broken item must not empty the list
        } catch (LinkageError ignored) {
            // the same
        }
    }

    private void refresh() {
        shown.clear();
        String needle = filter == null ? ""
            : filter.trim()
                .toLowerCase(Locale.ROOT);
        for (Entry entry : all) {
            if (needle.isEmpty() || entry.search.contains(needle)) {
                shown.add(entry);
            }
        }
        scroll = 0;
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
        listX = left + 8;
        listY = top + 32;
        listW = panelW - 16;
        listH = panelH - 32 - 18;
        columns = Math.max(1, listW / 18);
        rows = Math.max(1, listH / 18);
        search = new GuiTextField(fontRendererObj, left + 8, top + 18, panelW - 16, 11);
        search.setMaxStringLength(64);
        search.setText(filter == null ? "" : filter);
        search.setFocused(false);
        search.setEnableBackgroundDrawing(false);
        refresh();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        panelW = Math.max(260, Math.min(ITEM_W, width - 16));
        panelH = Math.max(180, Math.min(ITEM_H, height - 16));
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        listX = left + 8;
        listY = top + 32;
        listW = panelW - 16;
        listH = panelH - 32 - 18;
        columns = Math.max(1, listW / 18);
        rows = Math.max(1, listH / 18);
        SccGui.panel(left, top, panelW, panelH, SccGui.BG);
        SccGui.header(left + 1, top + 1, panelW - 2, 14);
        StarFx.frame(left, top, panelW, panelH, 15909198);
        SccGui.clippedText(
            fontRendererObj,
            StatCollector.translateToLocal("scc.gui.pick.title"),
            left + 8,
            top + 4,
            panelW - 16,
            SccGui.ACCENT);
        SccGui.inset(left + 6, top + 16, panelW - 12, 14);
        search.xPosition = left + 8;
        search.yPosition = top + 19;
        search.width = panelW - 16;
        search.height = 10;
        search.drawTextBox();
        if (search.getText()
            .isEmpty() && !search.isFocused()) {
            fontRendererObj.drawStringWithShadow(
                StatCollector.translateToLocal("scc.gui.pick.search"),
                left + 10,
                top + 20,
                SccGui.HINT_TEXT);
        }
        SccGui.inset(listX, listY, listW, listH);
        int maxScroll = Math.max(0, (shown.size() + columns - 1) / columns - rows);
        if (scroll > maxScroll) {
            scroll = maxScroll;
        }
        if (scroll < 0) {
            scroll = 0;
        }
        int hovered = -1;
        int shownCount = columns * rows;
        int start = scroll * columns;
        ItemStack hoveredStack = null;
        String hoveredName = null;
        ItemLight.gui();
        try {
            GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            for (int i = 0; i < shownCount; i++) {
                int index = start + i;
                if (index >= shown.size()) {
                    break;
                }
                int col = i % columns;
                int row = i / columns;
                int sx = listX + 3 + col * 18;
                int sy = listY + 3 + row * 18;
                Entry entry = shown.get(index);
                boolean hover = mouseX >= sx && mouseX < sx + 18 && mouseY >= sy && mouseY < sy + 18;
                if (hover) {
                    hovered = index;
                    SccGui.rect(sx, sy, sx + 18, sy + 18, StarFx.argb(0xFFFFFF, 0.16F));
                    hoveredStack = entry.icon;
                    hoveredName = entry.name;
                } else {
                    SccGui.rect(sx, sy, sx + 18, sy + 18, 0x16161C27);
                }
                if (entry.icon != null && entry.icon.getItem() != null) {
                    try {
                        itemRender.renderItemAndEffectIntoGUI(
                            fontRendererObj,
                            mc.getTextureManager(),
                            entry.icon,
                            sx + 1,
                            sy + 1);
                    } catch (Throwable ignored) {
                        // a broken foreign item must not break the picker
                    }
                }
                SccGui.rect(sx, sy, sx + 18, sy + 1, 0x55FFFFFF);
            }
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glPopAttrib();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
        // Restore GUI blending after RenderHelper changed it.
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        String count = StatCollector.translateToLocalFormatted("scc.gui.pick.count", Integer.valueOf(shown.size()));
        SccGui.fittedText(fontRendererObj, count, left + 8, top + panelH - 14, panelW - 16, SccGui.MUTED);
        if (hoveredStack != null) {
            List<String> tip = new ArrayList<String>(1);
            tip.add(hoveredName == null ? hoveredStack.getDisplayName() : hoveredName);
            SccGui.tooltip(fontRendererObj, tip, mouseX, mouseY, width, height);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public ItemStack itemUnderMouse(int mouseX, int mouseY) {
        int index = slotAt(mouseX, mouseY);
        if (index < 0 || index >= shown.size()) {
            return null;
        }
        ItemStack icon = shown.get(index).icon;
        return icon != null && icon.getItem() != null ? icon.copy() : null;
    }

    private int slotAt(int mouseX, int mouseY) {
        if (mouseX < listX + 3 || mouseX >= listX + 3 + columns * 18
            || mouseY < listY + 3
            || mouseY >= listY + 3 + rows * 18) {
            return -1;
        }
        int col = (mouseX - listX - 3) / 18;
        int row = (mouseY - listY - 3) / 18;
        int index = (scroll + row) * columns + col;
        return index >= 0 && index < shown.size() ? index : -1;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 1) {
            mc.displayGuiScreen(parent);
            return;
        }
        if (search != null && mouseX >= search.xPosition
            && mouseX < search.xPosition + search.width
            && mouseY >= search.yPosition - 1
            && mouseY < search.yPosition + search.height + 2) {
            search.mouseClicked(mouseX, mouseY, mouseButton);
            search.setFocused(true);
            return;
        }
        if (search != null) {
            search.setFocused(false);
        }
        if (mouseButton == 0) {
            int index = slotAt(mouseX, mouseY);
            if (index >= 0) {
                Entry entry = shown.get(index);
                mc.displayGuiScreen(parent);
                if (callback != null) {
                    callback.picked(entry.key);
                }
            }
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(parent);
            return;
        }
        if (search != null && search.isFocused()) {
            if (search.textboxKeyTyped(typedChar, keyCode)) {
                filter = search.getText();
                refresh();
                return;
            }
            if (keyCode == Keyboard.KEY_RETURN) {
                if (!shown.isEmpty()) {
                    Entry entry = shown.get(0);
                    mc.displayGuiScreen(parent);
                    if (callback != null) {
                        callback.picked(entry.key);
                    }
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

    private void scrollBy(int lines) {
        int max = Math.max(0, (shown.size() + columns - 1) / columns - rows);
        scroll = Math.max(0, Math.min(max, scroll + lines));
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            scrollBy(wheel > 0 ? -2 : 2);
        }
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (search != null) {
            search.updateCursorCounter();
        }
    }
}
