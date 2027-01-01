/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Portable Scanner window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/ScannerScreen.java; 184x168 panel, 9x6 grid, search field and two left tabs.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.client.ItemUnderMouse;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;
import io.github.miguelsilvaporto.sccport.terminal.TerminalNumbers;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;
import io.github.miguelsilvaporto.sccport.terminal.TerminalSearch;
import io.github.miguelsilvaporto.sccport.terminal.TerminalSearchField;
import io.github.miguelsilvaporto.sccport.terminal.client.NeiLookup;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.TerminalClientConfig;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidAmount;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidCodec;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidNames;
import io.github.miguelsilvaporto.sccport.terminal.fluid.client.TerminalFluidDrawer;
import io.github.miguelsilvaporto.sccport.tools.ScannerRefreshMessage;
import io.github.miguelsilvaporto.sccport.tools.ScannerViewMessage;
import io.github.miguelsilvaporto.sccport.tools.ToolsMenu;
import io.github.miguelsilvaporto.sccport.tools.ToolsNetwork;

/** Read-only scanner window with item/fluid grid, search, sort and remember tabs. */
@SideOnly(Side.CLIENT)
public final class GuiScanner extends SccContainerScreen<ToolsMenu> implements ItemUnderMouse {

    public static final int PANEL_W = 184;
    public static final int PANEL_H = 168;
    public static final int COLS = 9;
    public static final int ROWS = 6;
    public static final int CELL = 18;
    public static final int PAD = 8;
    public static final int SEARCH_Y = 17;
    public static final int SEARCH_H = 15;
    public static final int SEARCH_W = 162;
    public static final int HEADER = 48;
    public static final int TAB_W = 14;
    public static final int TAB_H = 14;
    public static final int TAB_GAP = 2;
    public static final int REFRESH_TICKS = 20;

    private static final RenderItem ITEM_RENDER = new RenderItem();

    private static final class Entry {

        final ItemStack item;
        final TerminalFluidKey fluid;
        final long count;
        final String name;
        final String modId;
        final String registry;

        Entry(ItemStack item, long count, String name, String modId, String registry) {
            this.item = item;
            this.fluid = null;
            this.count = count;
            this.name = name == null ? "" : name;
            this.modId = modId == null ? "" : modId;
            this.registry = registry == null ? "" : registry;
        }

        Entry(TerminalFluidKey fluid, long count, String name, String modId, String registry) {
            this.item = null;
            this.fluid = fluid;
            this.count = count;
            this.name = name == null ? "" : name;
            this.modId = modId == null ? "" : modId;
            this.registry = registry == null ? "" : registry;
        }

        boolean fluid() {
            return fluid != null;
        }
    }

    private final int posX;
    private final int posY;
    private final int posZ;
    private final int side;
    private final int face;
    private String title;
    private final List<Entry> all = new ArrayList<Entry>();
    private final List<Entry> shown = new ArrayList<Entry>();
    private long totalItems;
    private int kinds;
    private int scroll;
    private int ticks;
    private TerminalSearchField search;
    private TerminalPreferences preferences;
    private TerminalSearch.SortMode sort = TerminalSearch.SortMode.COUNT;
    private String query = "";
    private final List<SccButton> tabs = new ArrayList<SccButton>();
    private boolean initialized;

    public GuiScanner(ScannerViewMessage message) {
        super(new ToolsMenu());
        this.posX = message.x();
        this.posY = message.y();
        this.posZ = message.z();
        this.side = message.side();
        this.face = message.face();
        this.title = message.title();
        this.xSize = PANEL_W;
        this.ySize = PANEL_H;
        this.search = new TerminalSearchField(TerminalPreferences.MAX_QUERY_LENGTH);
        accept(message);
    }

    /** Opens or refreshes the scanner from a server snapshot. */
    public static void receive(ScannerViewMessage view) {
        if (view == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            return;
        }
        if (mc.currentScreen instanceof GuiScanner) {
            GuiScanner current = (GuiScanner) mc.currentScreen;
            if (current.matches(view)) {
                current.accept(view);
                return;
            }
        }
        if (view.isOpen()) {
            mc.displayGuiScreen(new GuiScanner(view));
        }
    }

    public boolean matches(ScannerViewMessage view) {
        return view != null && view.x() == posX && view.y() == posY && view.z() == posZ && view.side() == side;
    }

    private void accept(ScannerViewMessage view) {
        if (view == null) {
            return;
        }
        this.title = view.title();
        all.clear();
        totalItems = 0L;
        kinds = 0;
        try {
            java.util.Map<ItemKey, Long> items = TerminalItemCodec.decode(view.items());
            for (java.util.Map.Entry<ItemKey, Long> entry : items.entrySet()) {
                ItemKey key = entry.getKey();
                Long count = entry.getValue();
                if (key == null || count == null || count.longValue() <= 0L) {
                    continue;
                }
                ItemStack stack = key.toStack(1);
                String name;
                try {
                    name = stack.getDisplayName();
                } catch (Throwable ignored) {
                    name = key.getItem() == null ? "?" : String.valueOf(key.getItem());
                }
                String registry = Item.itemRegistry.getNameForObject(key.getItem());
                all.add(
                    new Entry(
                        stack,
                        count.longValue(),
                        name,
                        TerminalSearch.modIdOf(key.getItem()),
                        registry == null ? "" : registry));
                totalItems += count.longValue();
                kinds++;
            }
        } catch (RuntimeException ignored) {
            // A malformed item list is treated as empty.
        }
        try {
            List<TerminalFluidAmount> fluids = TerminalFluidCodec.decode(view.fluids());
            for (TerminalFluidAmount fluid : fluids) {
                if (fluid == null || fluid.getKey() == null || fluid.getAmount() <= 0L) {
                    continue;
                }
                TerminalFluidKey key = fluid.getKey();
                String name = TerminalFluidNames.nameOf(key);
                String mod = TerminalFluidNames.modIdOf(key);
                String registry = key.getFluid() == null ? ""
                    : String.valueOf(
                        key.getFluid()
                            .getName());
                all.add(new Entry(key, fluid.getAmount(), name, mod, registry));
            }
        } catch (RuntimeException ignored) {
            // A malformed fluid list is treated as empty.
        }
        filter();
    }

    private void filter() {
        shown.clear();
        for (Entry entry : all) {
            boolean matches;
            if (entry.fluid()) {
                String combined = entry.name + " " + entry.registry;
                matches = TerminalSearch.matches(combined, entry.modId, query);
                if (!matches && query != null
                    && !query.trim()
                        .isEmpty()) {
                    matches = combined.toLowerCase(Locale.ROOT)
                        .contains(
                            query.trim()
                                .toLowerCase(Locale.ROOT));
                }
            } else {
                matches = TerminalSearch.matches(entry.item, query);
            }
            if (matches) {
                shown.add(entry);
            }
        }
        Collections.sort(shown, new Comparator<Entry>() {

            @Override
            public int compare(Entry first, Entry second) {
                return compareEntries(first, second, sort);
            }
        });
        scroll = Math.max(0, Math.min(scroll, scrollMax()));
    }

    public static int compareEntries(Entry first, Entry second, TerminalSearch.SortMode mode) {
        TerminalSearch.SortMode selected = mode == null ? TerminalSearch.SortMode.COUNT : mode;
        if (selected == TerminalSearch.SortMode.NAME) {
            int byName = first.name.compareToIgnoreCase(second.name);
            if (byName != 0) {
                return byName;
            }
            return Long.compare(second.count, first.count);
        }
        if (selected == TerminalSearch.SortMode.MOD) {
            int byMod = first.modId.compareToIgnoreCase(second.modId);
            if (byMod != 0) {
                return byMod;
            }
            int byName = first.name.compareToIgnoreCase(second.name);
            if (byName != 0) {
                return byName;
            }
            return Long.compare(second.count, first.count);
        }
        if (selected == TerminalSearch.SortMode.ID) {
            String a = first.registry;
            String b = second.registry;
            int byId = a.compareToIgnoreCase(b);
            if (byId != 0) {
                return byId;
            }
            int byName = first.name.compareToIgnoreCase(second.name);
            if (byName != 0) {
                return byName;
            }
            return Long.compare(second.count, first.count);
        }
        int byCount = Long.compare(second.count, first.count);
        if (byCount != 0) {
            return byCount;
        }
        return first.name.compareToIgnoreCase(second.name);
    }

    private int maxScrollFor(int size) {
        return Math.max(0, (size + COLS - 1) / COLS - ROWS);
    }

    private int scrollMax() {
        return maxScrollFor(shown.size());
    }

    private int scrollX() {
        return guiLeft + PAD + COLS * CELL + 1;
    }

    private int gridX() {
        return guiLeft + PAD;
    }

    private int gridY() {
        return guiTop + HEADER;
    }

    private boolean overSearch(double mouseX, double mouseY) {
        return mouseX >= guiLeft + PAD && mouseX < guiLeft + PAD + SEARCH_W
            && mouseY >= guiTop + SEARCH_Y
            && mouseY < guiTop + SEARCH_Y + SEARCH_H;
    }

    @Override
    public void initGui() {
        super.initGui();
        if (!initialized) {
            initialized = true;
            preferences = TerminalClientConfig.get();
            sort = preferences.getSortMode();
            if (sort == null || sort == TerminalSearch.SortMode.RECENT) {
                sort = TerminalSearch.SortMode.COUNT;
            }
            query = preferences.isRememberSearch() ? preferences.getLastSearch() : "";
            search.setText(query);
            search.enableHistory();
            search.setHistory(preferences.getSearchHistory());
            search.setHistoryListener(new Runnable() {

                @Override
                public void run() {
                    if (preferences != null) {
                        preferences.setSearchHistory(search.getHistory());
                        TerminalClientConfig.save();
                    }
                }
            });
            filter();
        }
        buildTabs();
    }

    private void buildTabs() {
        tabs.clear();
        int tx = guiLeft - 13;
        int ty = guiTop + HEADER;
        SccButton sortButton = new SccButton("", new Runnable() {

            @Override
            public void run() {
                TerminalSearch.SortMode next = sort.next();
                if (next == TerminalSearch.SortMode.RECENT) {
                    next = next.next();
                }
                sort = next;
                if (preferences != null) {
                    preferences.setSortMode(sort);
                    TerminalClientConfig.save();
                }
                scroll = 0;
                filter();
                buildTabs();
            }
        }).bounds(tx, ty, TAB_W, TAB_H)
            .tabStyle(true)
            .glyph("sort")
            .tipLines(
                Collections.singletonList(
                    StatCollector.translateToLocal("scc.sort.tip") + "  ("
                        + StatCollector.translateToLocal(sort.labelKey())
                        + ")"));
        tabs.add(sortButton);
        boolean remember = preferences != null && preferences.isRememberSearch();
        SccButton pinButton = new SccButton("", new Runnable() {

            @Override
            public void run() {
                if (preferences == null) {
                    return;
                }
                boolean next = !preferences.isRememberSearch();
                preferences.setRememberSearch(next);
                if (next) {
                    preferences.setLastSearch(query);
                } else {
                    preferences.setLastSearch("");
                }
                TerminalClientConfig.save();
                buildTabs();
            }
        }).bounds(tx, ty + TAB_H + TAB_GAP, TAB_W, TAB_H)
            .tabStyle(true)
            .glyph("pin")
            .selected(remember)
            .tipLines(Collections.singletonList(StatCollector.translateToLocal("scc.gui.terminal.remember.tip")));
        tabs.add(pinButton);
    }

    @Override
    protected String windowTitle() {
        return title == null ? "" : title;
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        SccGui.panel(guiLeft, guiTop, xSize, ySize, SccGui.BG);
        SccGui.lightInset(guiLeft + PAD, guiTop + SEARCH_Y, SEARCH_W, SEARCH_H);
        if (search != null && search.drawsAccentBorder()) {
            SccGui.outline(guiLeft + PAD, guiTop + SEARCH_Y, SEARCH_W, SEARCH_H, SccGui.ACCENT);
        }
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                SccGui.slot(guiLeft + PAD + col * CELL, guiTop + HEADER + row * CELL);
            }
        }
        SccGui.verticalScrollbar(scrollX(), gridY(), ROWS * CELL, shown.size(), COLS, ROWS, scroll);
    }

    @Override
    protected void drawWindowForeground(int mouseX, int mouseY) {
        String coords = posX + " " + posY + " " + posZ;
        int coordsW = fontRendererObj.getStringWidth(coords);
        SccGui.clippedText(
            fontRendererObj,
            title == null ? "?" : title,
            PAD,
            6,
            Math.max(10, PANEL_W - PAD * 2 - coordsW - 6),
            SccGui.ACCENT);
        fontRendererObj.drawString(coords, PANEL_W - PAD - coordsW, 6, SccGui.MUTED, false);

        String fullQuery = search.getText();
        int searchTextX = PAD + 4;
        int searchTextY = SEARCH_Y + (SEARCH_H - 8) / 2;
        int searchTextW = SEARCH_W - 8;
        if (search.showsHint()) {
            fontRendererObj.drawString(
                fontRendererObj.trimStringToWidth(
                    StatCollector.translateToLocal("gui.scc_unofficial.terminal.search"),
                    searchTextW),
                searchTextX,
                searchTextY,
                SccGui.HINT_TEXT);
        } else {
            String visibleQuery = fullQuery;
            while (visibleQuery.length() > 0 && fontRendererObj.getStringWidth(visibleQuery) > searchTextW) {
                visibleQuery = visibleQuery.substring(1);
            }
            fontRendererObj.drawString(visibleQuery, searchTextX, searchTextY, SccGui.LIGHT_TEXT);
            if (search.showsCaret(System.currentTimeMillis())) {
                int caretX = searchTextX + fontRendererObj.getStringWidth(visibleQuery);
                if (caretX > searchTextX + searchTextW) {
                    caretX = searchTextX + searchTextW;
                }
                SccGui.rect(caretX, searchTextY - 1, caretX + 1, searchTextY + 9, SccGui.LIGHT_TEXT);
            }
        }

        String summary = StatCollector
            .translateToLocalFormatted("scc.gui.scanner.summary", SccGui.num(kinds), SccGui.num(totalItems));
        SccGui.clippedText(fontRendererObj, summary, PAD, 36, PANEL_W - PAD * 2, SccGui.MUTED);

        int visibleStart = scroll * COLS;
        int visibleCount = COLS * ROWS;
        for (int i = 0; i < visibleCount; i++) {
            int index = visibleStart + i;
            if (index >= shown.size()) {
                break;
            }
            int col = i % COLS;
            int row = i / COLS;
            int x = PAD + col * CELL;
            int y = HEADER + row * CELL;
            Entry entry = shown.get(index);
            if (entry.fluid()) {
                TerminalFluidDrawer.INSTANCE.drawSlot(fontRendererObj, entry.fluid, entry.count, x + 1, y + 1);
            } else {
                drawItem(entry.item, x + 1, y + 1);
                if (entry.count > 1L) {
                    SccGui.count(fontRendererObj, x, y, TerminalNumbers.shortNumber(entry.count), true);
                }
            }
        }
        if (all.isEmpty()) {
            String empty = StatCollector.translateToLocal("scc.gui.scanner.empty");
            fontRendererObj.drawString(
                empty,
                (PANEL_W - fontRendererObj.getStringWidth(empty)) / 2,
                HEADER + 50,
                SccGui.MUTED,
                false);
        }
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void drawItem(ItemStack stack, int x, int y) {
        if (stack == null || stack.getItem() == null || mc == null) {
            return;
        }
        ItemLight.gui();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        ITEM_RENDER.zLevel = 200.0F;
        ITEM_RENDER.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x, y);
        ITEM_RENDER.zLevel = 0.0F;
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
    }

    @Override
    public ItemStack itemUnderMouse(int mouseX, int mouseY) {
        Entry entry = hoveredEntry(mouseX, mouseY);
        if (entry == null || entry.item == null || entry.item.getItem() == null) {
            return null;
        }
        return entry.item.copy();
    }

    private Entry hoveredEntry(int mouseX, int mouseY) {
        int localX = mouseX - guiLeft;
        int localY = mouseY - guiTop;
        if (localX < PAD || localX >= PAD + COLS * CELL || localY < HEADER || localY >= HEADER + ROWS * CELL) {
            return null;
        }
        int col = (localX - PAD) / CELL;
        int row = (localY - HEADER) / CELL;
        int index = scroll * COLS + row * COLS + col;
        return index >= 0 && index < shown.size() ? shown.get(index) : null;
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        SccButton.renderAll(tabs, fontRendererObj, mouseX, mouseY);
        List<String> buttonTip = SccButton.tooltipAt(tabs, mouseX, mouseY);
        if (buttonTip != null && !buttonTip.isEmpty()) {
            SccGui.tooltip(fontRendererObj, buttonTip, mouseX, mouseY, width, height);
            return;
        }
        if (overSearch(mouseX, mouseY)) {
            List<String> help = new ArrayList<String>();
            help.add(
                EnumChatFormatting.WHITE + StatCollector.translateToLocal("gui.scc_unofficial.terminal.search.tip"));
            // What the search of this port understands, the same lines as in the terminal.
            for (String line : new String[] { "tip1", "tip2", "tip7", "tip8" }) {
                help.add(
                    EnumChatFormatting.GRAY
                        + StatCollector.translateToLocal("gui.scc_unofficial.terminal.search." + line));
            }
            SccGui.tooltip(fontRendererObj, help, mouseX, mouseY, width, height);
            return;
        }
        Entry entry = hoveredEntry(mouseX, mouseY);
        if (entry == null) {
            return;
        }
        List<String> lines = new ArrayList<String>();
        if (entry.fluid()) {
            lines.add(EnumChatFormatting.WHITE + entry.name);
            lines.add(
                EnumChatFormatting.GRAY + SccGui.num(entry.count)
                    + " mB  ("
                    + SccGui.num(entry.count / 1000L)
                    + " x bucket)");
        } else {
            ItemStack stack = entry.item;
            try {
                List raw = stack.getTooltip(mc.thePlayer, mc.gameSettings.advancedItemTooltips);
                if (raw != null) {
                    for (Object line : raw) {
                        lines.add(String.valueOf(line));
                    }
                }
            } catch (Throwable ignored) {
                lines.add(entry.name);
            }
            if (lines.isEmpty()) {
                lines.add(entry.name);
            }
            String stacks = SccGui.stacks(entry.count, stack.getMaxStackSize());
            int at = Math.min(1, lines.size());
            lines.add(
                at,
                EnumChatFormatting.GRAY + SccGui.num(entry.count) + (stacks.isEmpty() ? "" : "  (" + stacks + ")"));
        }
        SccGui.tooltip(fontRendererObj, lines, mouseX, mouseY, width, height);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        for (SccButton tab : tabs) {
            if (tab.click(mouseX, mouseY)) {
                return;
            }
        }
        if (overSearch(mouseX, mouseY)) {
            search.click();
            if (mouseButton == 1 && search.clear()) {
                onQueryChanged();
            }
            return;
        }
        search.clickOutside();
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            scroll = Math.max(0, Math.min(scrollMax(), scroll - (wheel > 0 ? 1 : -1)));
        }
    }

    private void onQueryChanged() {
        query = search.getText();
        scroll = 0;
        if (preferences != null && preferences.isRememberSearch()) {
            preferences.setLastSearch(query);
        }
        filter();
    }

    private void closeWindow() {
        mc.thePlayer.closeScreen();
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (!search.isFocused()) {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                closeWindow();
                return;
            }
            if (mc != null && mc.gameSettings != null && keyCode == mc.gameSettings.keyBindInventory.getKeyCode()) {
                closeWindow();
                return;
            }
        }
        if (!search.isFocused() && !GuiScreen.isCtrlKeyDown()) {
            int mouseX = Mouse.getX() * width / Math.max(1, mc.displayWidth);
            int mouseY = height - Mouse.getY() * height / Math.max(1, mc.displayHeight) - 1;
            Entry entry = hoveredEntry(mouseX, mouseY);
            if (entry != null && !entry.fluid() && NeiLookup.open(entry.item)) {
                return;
            }
        }
        TerminalSearchField.Result result = search
            .pressKey(keyCode, typedChar, GuiScreen.isCtrlKeyDown(), GuiScreen.getClipboardString());
        switch (result) {
            case CHANGED:
                onQueryChanged();
                return;
            case HANDLED:
                return;
            case CLOSE_WINDOW:
                closeWindow();
                return;
            default:
                super.keyTyped(typedChar, keyCode);
                return;
        }
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (search != null) {
            search.settle(System.currentTimeMillis());
        }
        ticks++;
        if (ticks % REFRESH_TICKS == 0) {
            ToolsNetwork.sendToServer(new ScannerRefreshMessage(posX, posY, posZ, side, face));
        }
    }

    @Override
    public void onGuiClosed() {
        if (search != null) {
            search.remember();
        }
        if (preferences != null) {
            if (preferences.isRememberSearch()) {
                preferences.setLastSearch(query);
            }
            TerminalClientConfig.save();
        }
        super.onGuiClosed();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
