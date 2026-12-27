/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Screen layout, 1.7.3 colours, rail, categories, filters, tooltips and texts adapted from
 * Super Cool Calculator 1.7.3 by XxRonaldxX (MIT):
 * client/screen/NetworkTerminalScreen.java, TerminalScreen.java, SccGui.java, SearchBox.java,
 * TerminalBar.java, TerminalFilters.java, TerminalCategory.java, CategoryMenu.java, SortMode.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;
import io.github.miguelsilvaporto.sccport.terminal.TerminalCategory;
import io.github.miguelsilvaporto.sccport.terminal.TerminalClick;
import io.github.miguelsilvaporto.sccport.terminal.TerminalEntry;
import io.github.miguelsilvaporto.sccport.terminal.TerminalFilters;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;
import io.github.miguelsilvaporto.sccport.terminal.TerminalListAssembler;
import io.github.miguelsilvaporto.sccport.terminal.TerminalListState;
import io.github.miguelsilvaporto.sccport.terminal.TerminalNumbers;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;
import io.github.miguelsilvaporto.sccport.terminal.TerminalRecency;
import io.github.miguelsilvaporto.sccport.terminal.TerminalSearch;
import io.github.miguelsilvaporto.sccport.terminal.TerminalSearchInput;
import io.github.miguelsilvaporto.sccport.terminal.TerminalViewModel;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalClickMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalDeltaMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalListMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalResyncMessage;

/** Client-only screen of the storage terminal, styled like the original 1.7.3 terminal. */
@SideOnly(Side.CLIENT)
public final class GuiTerminal extends GuiContainer {

    private static final int TITLE_X = 8;
    private static final int TITLE_Y = 4;

    private static final int SEARCH_X = 8;
    private static final int SEARCH_Y = 16;
    private static final int SEARCH_W = 148;
    private static final int SEARCH_H = 15;

    private static final int FILTER_X = 157;
    private static final int FILTER_Y = 16;
    private static final int FILTER_W = 14;
    private static final int FILTER_H = 15;
    private static final int FILTER_ANCHOR_X = 8 + ContainerTerminal.GRID_COLUMNS * 18 + 16;

    private static final int RAIL_X = -13;
    private static final int RAIL_Y = 32;

    private static final int GRID_X = 8;
    private static final int GRID_Y = ContainerTerminal.GRID_Y;
    private static final int CELL = 18;
    private static final int GRID_W = ContainerTerminal.GRID_COLUMNS * CELL;
    private static final int GRID_H = ContainerTerminal.GRID_ROWS * CELL;

    private static final int SCROLL_X = GRID_X + GRID_W + 2;
    private static final int SCROLL_Y = GRID_Y;
    private static final int SCROLL_H = GRID_H;

    private static final int INVENTORY_Y = ContainerTerminal.PLAYER_MAIN_Y;
    private static final int HOTBAR_Y = ContainerTerminal.PLAYER_HOTBAR_Y;

    private static final long NEI_SYNC_DELAY_MS = 250L;

    private final int terminalX;
    private final int terminalY;
    private final int terminalZ;
    private final TerminalListAssembler assembler = new TerminalListAssembler();
    private final TerminalListState listState = new TerminalListState();
    private final TerminalRecency recency = new TerminalRecency();
    private final TerminalViewModel viewModel = new TerminalViewModel();
    private final TerminalSearchInput searchInput = new TerminalSearchInput(TerminalPreferences.MAX_QUERY_LENGTH);
    private final TerminalPreferences preferences = TerminalClientConfig.get();
    private final TerminalBar bar = new TerminalBar();
    private final CategoryMenu categoryMenu = new CategoryMenu();
    private final FilterWindow filterWindow = new FilterWindow();

    private List<TerminalEntry> allEntries = Collections.emptyList();
    private boolean hasNetwork;
    private boolean limitReached;
    private boolean synced;
    private boolean awaitingFull;
    private TerminalSearch.SortMode sortMode;
    private TerminalCategory category;
    private String filterMod;
    private int scrollRow;
    private boolean draggingScrollbar;
    private long neiSyncAt;
    private boolean lastSearchDirty;

    public GuiTerminal(EntityPlayer player, int x, int y, int z) {
        super(new ContainerTerminal(player, x, y, z));
        this.terminalX = x;
        this.terminalY = y;
        this.terminalZ = z;
        this.xSize = ContainerTerminal.WINDOW_WIDTH;
        this.ySize = ContainerTerminal.WINDOW_HEIGHT;
        this.sortMode = preferences.getSortMode();
        this.category = preferences.getCategory();
        this.filterMod = preferences.getFilterMod();
        if (preferences.isRememberSearch()) {
            this.searchInput.setText(preferences.getLastSearch());
        }
        this.viewModel.setSortMode(sortMode);
        this.viewModel.setCategory(category);
        this.viewModel.setFilterMod(filterMod);
        this.viewModel.setQuery(searchInput.getText());
        this.viewModel.setRecency(recency);
    }

    @Override
    public void initGui() {
        super.initGui();
        buildTabs();
        if (preferences.isNeiSync() && NeiSearch.available()) {
            neiSyncAt = System.currentTimeMillis() + NEI_SYNC_DELAY_MS;
        }
    }

    public boolean matchesTerminal(int x, int y, int z) {
        return terminalX == x && terminalY == y && terminalZ == z;
    }

    public void handleListMessage(TerminalListMessage message) {
        if (message == null || !message.isValid()) {
            return;
        }
        TerminalListAssembler.Complete complete = assembler.accept(
            message.getSequence(),
            message.getChunkIndex(),
            message.getChunkCount(),
            message.hasNetwork(),
            message.isLimitReached(),
            message.getData());
        if (complete == null) {
            return;
        }
        try {
            boolean wasSynced = synced;
            Map<ItemKey, Long> previous = wasSynced ? listState.snapshot() : null;
            byte[] raw = TerminalItemCodec.decompress(complete.getData());
            Map<ItemKey, Long> decoded = TerminalItemCodec.decode(raw);
            listState.applyFull(complete.getSequence(), decoded);
            if (wasSynced) {
                recency.markDiff(previous, decoded);
            }
            hasNetwork = complete.hasNetwork();
            limitReached = complete.isLimitReached();
            synced = true;
            awaitingFull = false;
            rebuildFromState();
        } catch (IllegalArgumentException e) {
            SccPort.LOG.warn("Ignoring invalid terminal item list", e);
        }
    }

    public void handleDeltaMessage(TerminalDeltaMessage message) {
        if (message == null || !message.isValid() || !synced || awaitingFull) {
            return;
        }
        try {
            Map<ItemKey, Long> changes = TerminalItemCodec.decodeDelta(message.getData());
            TerminalListState.ApplyResult result = listState
                .applyDelta(message.getBaseVersion(), message.getVersion(), changes);
            if (result == TerminalListState.ApplyResult.GAP) {
                requestResync();
                return;
            }
            recency.markChanges(changes);
            hasNetwork = message.hasNetwork();
            limitReached = message.isLimitReached();
            rebuildFromState();
        } catch (IllegalArgumentException e) {
            SccPort.LOG.warn("Ignoring invalid terminal delta", e);
            requestResync();
        }
    }

    private void requestResync() {
        if (awaitingFull) {
            return;
        }
        awaitingFull = true;
        SccPort.network.sendToServer(new TerminalResyncMessage(terminalX, terminalY, terminalZ));
    }

    private void rebuildFromState() {
        allEntries = TerminalSearch.entries(listState.snapshot());
        viewModel.setEntries(allEntries);
        if (filterWindow.isOpen()) {
            filterWindow.updateEntries(allEntries, filterMod);
        }
        rebuildView();
    }

    private void syncModel() {
        viewModel.setQuery(searchInput.getText());
        viewModel.setSortMode(sortMode);
        viewModel.setCategory(category);
        viewModel.setFilterMod(filterMod);
    }

    private void rebuildView() {
        syncModel();
        int max = maxScrollRow();
        if (scrollRow > max) {
            scrollRow = max;
        }
        if (scrollRow < 0) {
            scrollRow = 0;
        }
    }

    private List<TerminalEntry> view() {
        return viewModel.getView();
    }

    private int maxScrollRow() {
        int rows = (view().size() + ContainerTerminal.GRID_COLUMNS - 1) / ContainerTerminal.GRID_COLUMNS;
        return Math.max(0, rows - ContainerTerminal.GRID_ROWS);
    }

    private TerminalEntry entryAt(int row, int col) {
        int index = (scrollRow + row) * ContainerTerminal.GRID_COLUMNS + col;
        if (col < 0 || col >= ContainerTerminal.GRID_COLUMNS || index < 0 || index >= view().size()) {
            return null;
        }
        return view().get(index);
    }

    private int hoveredIndex(int mouseX, int mouseY) {
        if (!synced || !hasNetwork) {
            return -1;
        }
        int localX = mouseX - guiLeft;
        int localY = mouseY - guiTop;
        if (!isInside(localX, localY, GRID_X, GRID_Y, GRID_W, GRID_H)) {
            return -1;
        }
        int col = (localX - GRID_X) / CELL;
        int row = (localY - GRID_Y) / CELL;
        int index = (scrollRow + row) * ContainerTerminal.GRID_COLUMNS + col;
        return index >= 0 && index < view().size() ? index : -1;
    }

    private TerminalEntry getHoveredEntry(int mouseX, int mouseY) {
        int index = hoveredIndex(mouseX, mouseY);
        return index < 0 ? null : view().get(index);
    }

    private Slot findPlayerSlot(int mouseX, int mouseY) {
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

    private static boolean isInside(int x, int y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    private void buildTabs() {
        if (fontRendererObj == null) {
            return;
        }
        List<TerminalBar.Entry> entries = new ArrayList<TerminalBar.Entry>();
        entries.add(TerminalBar.entry("sort", "sort", I18n.format("scc.gui.terminal.bar.sort"), new Runnable() {

            @Override
            public void run() {
                sortMode = sortMode.next();
                preferences.setSortMode(sortMode);
                TerminalClientConfig.save();
                scrollRow = 0;
                rebuildView();
            }
        })
            .state(I18n.format(sortMode.labelKey()))
            .help(I18n.format("scc.sort.tip"))
            .keepOpen());
        entries.add(
            TerminalBar.entry("category", "category", I18n.format("scc.gui.terminal.bar.category"), new Runnable() {

                @Override
                public void run() {
                    filterWindow.close();
                    categoryMenu.open(guiLeft + 2, guiTop + 20, category, new CategoryMenu.Pick() {

                        @Override
                        public void picked(TerminalCategory picked) {
                            category = picked;
                            preferences.setCategory(picked);
                            TerminalClientConfig.save();
                            scrollRow = 0;
                            rebuildView();
                            buildTabs();
                        }
                    });
                }
            })
                .state(category == TerminalCategory.ALL ? null : I18n.format(category.labelKey()))
                .selected(category != TerminalCategory.ALL)
                .help(I18n.format("scc.gui.terminal.category.tip")));
        entries.add(TerminalBar.reserved("craftable"));
        entries.add(TerminalBar.reserved("available"));
        if (NeiSearch.available()) {
            entries.add(
                TerminalBar
                    .entry("jeisync", "search", I18n.format("scc.gui.terminal.bar.jeisync", "NEI"), new Runnable() {

                        @Override
                        public void run() {
                            boolean next = !preferences.isNeiSync();
                            preferences.setNeiSync(next);
                            TerminalClientConfig.save();
                            if (next) {
                                neiSyncAt = 0L;
                                NeiSearch.sync(searchInput.getText());
                            } else {
                                neiSyncAt = 0L;
                            }
                        }
                    })
                    .state(TerminalBar.onOff(preferences.isNeiSync()))
                    .selected(preferences.isNeiSync())
                    .help(I18n.format("scc.jeisync.tip"))
                    .keepOpen());
        } else {
            entries.add(TerminalBar.reserved("jeisync"));
        }
        entries.add(TerminalBar.entry("remember", "pin", I18n.format("scc.gui.terminal.bar.remember"), new Runnable() {

            @Override
            public void run() {
                boolean next = !preferences.isRememberSearch();
                preferences.setRememberSearch(next);
                if (next) {
                    preferences.setLastSearch(searchInput.getText());
                } else {
                    preferences.setLastSearch("");
                }
                lastSearchDirty = false;
                TerminalClientConfig.save();
            }
        })
            .state(TerminalBar.onOff(preferences.isRememberSearch()))
            .selected(preferences.isRememberSearch())
            .help(I18n.format("scc.gui.terminal.remember.tip"))
            .keepOpen());
        entries.add(TerminalBar.reserved("jobs"));
        bar.layout(
            entries,
            fontRendererObj,
            guiLeft + RAIL_X,
            guiTop + RAIL_Y,
            guiTop + ySize,
            width,
            height,
            new Runnable() {

                @Override
                public void run() {
                    buildTabs();
                }
            },
            new TerminalBar.PinHandler() {

                @Override
                public List<String> pinnedIds() {
                    return preferences.getPinnedBar();
                }

                @Override
                public void togglePinned(String id) {
                    preferences.togglePinned(id);
                    TerminalClientConfig.save();
                }
            });
    }

    private void onQueryChanged() {
        syncModel();
        int max = maxScrollRow();
        if (scrollRow > max) {
            scrollRow = max;
        }
        if (scrollRow < 0) {
            scrollRow = 0;
        }
        if (preferences.isRememberSearch()) {
            preferences.setLastSearch(searchInput.getText());
            lastSearchDirty = true;
        }
        if (preferences.isNeiSync() && NeiSearch.available()) {
            neiSyncAt = System.currentTimeMillis() + NEI_SYNC_DELAY_MS;
        }
    }

    private String filterSummary() {
        if (TerminalFilters.any(filterMod)) {
            return I18n.format("scc.gui.terminal.filter.mod.one", FilterWindow.modDisplayName(filterMod));
        }
        return I18n.format("scc.gui.terminal.filter.none");
    }

    private void openFilters() {
        if (filterWindow.isOpen()) {
            filterWindow.close();
            return;
        }
        categoryMenu.close();
        filterWindow.open(guiLeft + FILTER_ANCHOR_X, guiTop + 32, allEntries, filterMod, new FilterWindow.ModChange() {

            @Override
            public void picked(String modId) {
                filterMod = modId == null ? "" : modId;
                preferences.setFilterMod(filterMod);
                TerminalClientConfig.save();
                filterWindow.setSelectedMod(filterMod);
                scrollRow = 0;
                rebuildView();
            }
        });
    }

    @Override
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            int mouseX = Mouse.getEventX() * this.width / this.mc.displayWidth;
            int mouseY = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
            if (!filterWindow.mouseScrolled(mouseX, mouseY, wheel) && !categoryMenu.isOpen()
                && !bar.isOpen()
                && mouseX >= guiLeft
                && mouseX < guiLeft + xSize
                && mouseY >= guiTop
                && mouseY < guiTop + ySize) {
                scrollBy(wheel > 0 ? -1 : 1);
            }
        }
        super.handleMouseInput();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton != 0 && mouseButton != 1) {
            return;
        }
        if (categoryMenu.isOpen()) {
            categoryMenu.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }
        if (filterWindow.isOpen()) {
            filterWindow.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }
        if (bar.isOpen()) {
            bar.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }
        if (bar.mouseClicked(mouseX, mouseY, mouseButton)) {
            return;
        }
        int localX = mouseX - guiLeft;
        int localY = mouseY - guiTop;
        if (isInside(localX, localY, FILTER_X, FILTER_Y, FILTER_W, FILTER_H)) {
            SccGui.clickSound();
            openFilters();
            return;
        }
        if (isInside(localX, localY, SEARCH_X, SEARCH_Y, SEARCH_W, SEARCH_H)) {
            if (mouseButton == 1 && searchInput.clear()) {
                onQueryChanged();
            }
            return;
        }
        if (mouseButton == 0 && SccGui.onScrollbar(localX, localY, SCROLL_X, SCROLL_Y, SCROLL_H)) {
            draggingScrollbar = true;
            scrollToMouse(mouseY);
            return;
        }
        if (isInside(localX, localY, GRID_X, GRID_Y, GRID_W, GRID_H)) {
            int col = (localX - GRID_X) / CELL;
            int row = (localY - GRID_Y) / CELL;
            TerminalEntry entry = entryAt(row, col);
            ItemStack target = entry == null ? null
                : entry.getKey()
                    .toStack(1);
            SccPort.network.sendToServer(
                new TerminalClickMessage(
                    terminalX,
                    terminalY,
                    terminalZ,
                    TerminalClick.AREA_STORAGE,
                    mouseButton,
                    GuiScreen.isShiftKeyDown(),
                    -1,
                    target));
            return;
        }
        Slot slot = findPlayerSlot(mouseX, mouseY);
        if (slot != null) {
            if (GuiScreen.isShiftKeyDown()) {
                SccPort.network.sendToServer(
                    new TerminalClickMessage(
                        terminalX,
                        terminalY,
                        terminalZ,
                        TerminalClick.AREA_PLAYER,
                        mouseButton,
                        true,
                        slot.getSlotIndex(),
                        null));
                return;
            }
            super.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }
        boolean outside = mouseX < guiLeft || mouseY < guiTop || mouseX >= guiLeft + xSize || mouseY >= guiTop + ySize;
        if (outside && mc.thePlayer.inventory.getItemStack() != null) {
            super.mouseClicked(mouseX, mouseY, mouseButton);
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        if (draggingScrollbar) {
            scrollToMouse(mouseY);
            return;
        }
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int state) {
        if (draggingScrollbar) {
            if (state != -1) {
                draggingScrollbar = false;
            }
            return;
        }
        super.mouseMovedOrUp(mouseX, mouseY, state);
    }

    private void scrollBy(int delta) {
        int max = maxScrollRow();
        int next = scrollRow + delta;
        if (next < 0) {
            next = 0;
        }
        if (next > max) {
            next = max;
        }
        scrollRow = next;
    }

    private void scrollToMouse(int mouseY) {
        scrollRow = SccGui.scrollFromMouse(
            mouseY,
            guiTop + SCROLL_Y,
            SCROLL_H,
            view().size(),
            ContainerTerminal.GRID_COLUMNS,
            ContainerTerminal.GRID_ROWS);
        int max = maxScrollRow();
        if (scrollRow > max) {
            scrollRow = max;
        }
        if (scrollRow < 0) {
            scrollRow = 0;
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            if (categoryMenu.isOpen()) {
                categoryMenu.close();
                return;
            }
            if (filterWindow.isOpen()) {
                filterWindow.close();
                return;
            }
            if (bar.isOpen()) {
                bar.close();
                return;
            }
            if (mc.thePlayer != null) {
                mc.thePlayer.closeScreen();
            }
            return;
        }
        if (GuiScreen.isCtrlKeyDown()) {
            if (keyCode == Keyboard.KEY_A || typedChar == 1) {
                searchInput.selectAll();
                return;
            }
            if (keyCode == Keyboard.KEY_V || typedChar == 22) {
                if (searchInput.paste(GuiScreen.getClipboardString())) {
                    onQueryChanged();
                }
                return;
            }
            if (keyCode == Keyboard.KEY_BACK) {
                if (searchInput.deleteWordBack()) {
                    onQueryChanged();
                }
                return;
            }
            return;
        }
        if (keyCode == Keyboard.KEY_BACK) {
            if (searchInput.backspace()) {
                onQueryChanged();
            }
            return;
        }
        if (keyCode == Keyboard.KEY_DELETE) {
            if (searchInput.delete()) {
                onQueryChanged();
            }
            return;
        }
        if (typedChar >= 32 && typedChar != 127) {
            if (searchInput.typeChar(typedChar)) {
                onQueryChanged();
            }
            return;
        }
        // Deliberately do not call super: the inventory key (E) must type into the search box.
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (neiSyncAt > 0L && System.currentTimeMillis() >= neiSyncAt) {
            neiSyncAt = 0L;
            if (preferences.isNeiSync() && NeiSearch.available()) {
                NeiSearch.sync(searchInput.getText());
            }
        }
    }

    @Override
    public void onGuiClosed() {
        if (lastSearchDirty) {
            if (preferences.isRememberSearch()) {
                preferences.setLastSearch(searchInput.getText());
            }
            TerminalClientConfig.save();
            lastSearchDirty = false;
        }
        super.onGuiClosed();
    }

    private static void beginOverlay() {
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_TEXTURE_BIT);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void endOverlay() {
        GL11.glPopAttrib();
    }

    private void drawDepthSafeTooltip(List<String> lines, int mouseX, int mouseY) {
        if (lines == null || lines.isEmpty()) {
            return;
        }
        beginOverlay();
        try {
            drawHoveringText(lines, mouseX, mouseY, fontRendererObj);
        } finally {
            endOverlay();
        }
    }

    private List<String> filterTooltipLines() {
        List<String> lines = new ArrayList<String>(3);
        lines.add(EnumChatFormatting.WHITE + I18n.format("scc.gui.terminal.filter.title"));
        lines.add(
            (TerminalFilters.any(filterMod) ? EnumChatFormatting.GOLD : EnumChatFormatting.AQUA) + filterSummary());
        lines.add(EnumChatFormatting.GRAY + I18n.format("scc.gui.terminal.filter.tip"));
        return lines;
    }

    private List<String> searchTooltipLines() {
        List<String> lines = new ArrayList<String>();
        lines.add(EnumChatFormatting.AQUA + I18n.format("gui.scc_unofficial.terminal.search.tip"));
        lines.add(EnumChatFormatting.GRAY + I18n.format("gui.scc_unofficial.terminal.search.tip1"));
        lines.add(EnumChatFormatting.GRAY + I18n.format("gui.scc_unofficial.terminal.search.tip2"));
        lines.add(EnumChatFormatting.GRAY + I18n.format("gui.scc_unofficial.terminal.search.tip7"));
        return lines;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        super.drawScreen(mouseX, mouseY, partialTicks);
        if (categoryMenu.isOpen()) {
            beginOverlay();
            try {
                categoryMenu.render(mouseX, mouseY, fontRendererObj);
            } finally {
                endOverlay();
            }
            return;
        }
        if (filterWindow.isOpen()) {
            beginOverlay();
            try {
                filterWindow.render(mouseX, mouseY, fontRendererObj);
                List<String> filterTip = filterWindow.tooltipLines(mouseX, mouseY);
                if (filterTip != null) {
                    drawHoveringText(filterTip, mouseX, mouseY, fontRendererObj);
                }
            } finally {
                endOverlay();
            }
            return;
        }
        if (bar.isOpen()) {
            beginOverlay();
            try {
                bar.renderMenu(mouseX, mouseY);
                List<String> menuTip = bar.menuTooltipLines(mouseX, mouseY);
                if (menuTip != null) {
                    drawHoveringText(menuTip, mouseX, mouseY, fontRendererObj);
                }
            } finally {
                endOverlay();
            }
            return;
        }
        List<String> barTip = bar.tooltipLines(mouseX, mouseY);
        if (barTip != null) {
            drawDepthSafeTooltip(barTip, mouseX, mouseY);
            return;
        }
        int localX = mouseX - guiLeft;
        int localY = mouseY - guiTop;
        if (isInside(localX, localY, FILTER_X, FILTER_Y, FILTER_W, FILTER_H)) {
            drawDepthSafeTooltip(filterTooltipLines(), mouseX, mouseY);
            return;
        }
        if (isInside(localX, localY, SEARCH_X, SEARCH_Y, SEARCH_W, SEARCH_H)) {
            drawDepthSafeTooltip(searchTooltipLines(), mouseX, mouseY);
            return;
        }
        TerminalEntry hovered = getHoveredEntry(mouseX, mouseY);
        if (hovered != null) {
            drawDepthSafeTooltip(itemTooltip(hovered), mouseX, mouseY);
        }
    }

    private List<String> itemTooltip(TerminalEntry entry) {
        ItemStack stack = entry.getIcon();
        List<String> lines = new ArrayList<String>();
        try {
            lines.addAll(stack.getTooltip(mc.thePlayer, mc.gameSettings.advancedItemTooltips));
        } catch (RuntimeException e) {
            lines.add(stack.getDisplayName());
        }
        if (lines.isEmpty()) {
            lines.add(stack.getDisplayName());
        } else {
            lines.set(0, stack.getRarity().rarityColor + lines.get(0));
        }
        String stacks = TerminalNumbers.stacks(entry.getCount(), stack.getMaxStackSize());
        String count = TerminalNumbers.grouped(entry.getCount()) + (stacks.isEmpty() ? "" : "  (" + stacks + ")");
        lines.add(1, EnumChatFormatting.GRAY + I18n.format("gui.scc_unofficial.terminal.stock.total", count));
        lines.add(EnumChatFormatting.DARK_GRAY + I18n.format("gui.scc_unofficial.terminal.take.hint"));
        lines.add(EnumChatFormatting.DARK_GRAY + I18n.format("gui.scc_unofficial.terminal.take.hint2"));
        return lines;
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        int left = guiLeft;
        int top = guiTop;
        SccGui.panel(left, top, xSize, ySize, SccGui.BG);
        SccGui.header(left + 1, top + 1, xSize - 2, 14);
        SccGui.frame(left, top, xSize, ySize, SccGui.ACCENT & 0xFFFFFF);

        SccGui.well(left + GRID_X, top + GRID_Y, ContainerTerminal.GRID_COLUMNS, ContainerTerminal.GRID_ROWS);
        SccGui.slotGridLight(left + GRID_X, top + GRID_Y, ContainerTerminal.GRID_COLUMNS, ContainerTerminal.GRID_ROWS);

        int inventoryLeft = left + GRID_X;
        int inventoryTop = top + INVENTORY_Y;
        SccGui.well(inventoryLeft - 1, inventoryTop - 1, 9, 3);
        SccGui.slotsAround(inventoryLeft, inventoryTop, 9, 3);
        SccGui.well(inventoryLeft - 1, top + HOTBAR_Y - 1, 9, 1);
        SccGui.slotsAround(inventoryLeft, top + HOTBAR_Y, 9, 1);
        SccGui.section(left + 7, top + INVENTORY_Y - 9, left + xSize - 7, SccGui.ACCENT & 0xFFFFFF);

        int searchX = left + SEARCH_X;
        int searchY = top + SEARCH_Y;
        SccGui.lightInset(searchX, searchY, SEARCH_W, SEARCH_H);
        SccGui.outline(searchX, searchY, SEARCH_W, SEARCH_H, SccGui.ACCENT);

        int filterX = left + FILTER_X;
        int filterY = top + FILTER_Y;
        boolean filterHover = isInside(mouseX - left, mouseY - top, FILTER_X, FILTER_Y, FILTER_W, FILTER_H);
        boolean filterSelected = TerminalFilters.any(filterMod);
        int filterTop = filterSelected ? SccGui.BTN_SEL_TOP : SccGui.BTN_TOP;
        int filterBottom = filterSelected ? SccGui.BTN_SEL_BOT : SccGui.BTN_BOT;
        if (filterHover) {
            filterTop = filterSelected ? SccGui.BTN_SEL_HOVER_TOP : SccGui.BTN_HOVER_TOP;
            filterBottom = filterSelected ? SccGui.BTN_SEL_HOVER_BOT : SccGui.BTN_HOVER_BOT;
        }
        SccGui.raised(
            filterX,
            filterY,
            FILTER_W,
            FILTER_H,
            filterTop,
            filterBottom,
            filterSelected ? SccGui.ACCENT : SccGui.BORDER);
        SccGui
            .glyph("funnel", filterX, filterY, FILTER_W, FILTER_H, filterSelected ? SccGui.BTN_SEL_TEXT : SccGui.TEXT);

        bar.render(mouseX, mouseY);

        int hoveredIndex = hoveredIndex(mouseX, mouseY);
        if (hoveredIndex >= 0 && !categoryMenu.isOpen() && !filterWindow.isOpen() && !bar.isOpen()) {
            int col = hoveredIndex % ContainerTerminal.GRID_COLUMNS;
            int row = hoveredIndex / ContainerTerminal.GRID_COLUMNS - scrollRow;
            int slotX = left + GRID_X + col * CELL;
            int slotY = top + GRID_Y + row * CELL;
            SccGui.rect(slotX + 1, slotY + 1, slotX + 17, slotY + 17, SccGui.GRID_HOVER);
        }
    }

    private void drawPlateText(String text, int centerX, int centerY, int color) {
        if (text == null || text.isEmpty()) {
            return;
        }
        int maxWidth = GRID_W - 16;
        String shown = fontRendererObj.getStringWidth(text) <= maxWidth ? text
            : fontRendererObj.trimStringToWidth(text, Math.max(0, maxWidth - fontRendererObj.getStringWidth("...")))
                + "...";
        int width = fontRendererObj.getStringWidth(shown);
        SccGui.rect(centerX - width / 2 - 4, centerY - 4, centerX + width / 2 + 4, centerY + 10, SccGui.PLATE_BG);
        SccGui.outline(centerX - width / 2 - 4, centerY - 4, width + 8, 14, SccGui.BORDER);
        fontRendererObj.drawString(shown, centerX - width / 2, centerY, color);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        SccGui.clippedText(
            fontRendererObj,
            I18n.format("gui.scc_unofficial.terminal.title"),
            TITLE_X,
            TITLE_Y,
            xSize - TITLE_X * 2,
            SccGui.ACCENT);

        int searchTextX = SEARCH_X + 4;
        int searchTextY = SEARCH_Y + (SEARCH_H - 8) / 2;
        int searchTextW = SEARCH_W - 8;
        String fullQuery = searchInput.getText();
        int visibleStart = 0;
        while (visibleStart < fullQuery.length()
            && fontRendererObj.getStringWidth(fullQuery.substring(visibleStart)) > searchTextW) {
            visibleStart++;
        }
        String visibleQuery = fullQuery.substring(visibleStart);
        if (fullQuery.isEmpty()) {
            fontRendererObj.drawString(
                fontRendererObj.trimStringToWidth(I18n.format("gui.scc_unofficial.terminal.search"), searchTextW),
                searchTextX,
                searchTextY,
                SccGui.HINT_TEXT);
        } else {
            if (searchInput.hasSelection()) {
                int selectionStart = Math.max(searchInput.getSelectionStart(), visibleStart) - visibleStart;
                int selectionEnd = Math.max(searchInput.getSelectionEnd(), visibleStart) - visibleStart;
                selectionStart = Math.min(selectionStart, visibleQuery.length());
                selectionEnd = Math.min(selectionEnd, visibleQuery.length());
                if (selectionEnd > selectionStart) {
                    int x1 = searchTextX + fontRendererObj.getStringWidth(visibleQuery.substring(0, selectionStart));
                    int x2 = searchTextX + fontRendererObj.getStringWidth(visibleQuery.substring(0, selectionEnd));
                    SccGui.rect(x1, searchTextY - 1, x2, searchTextY + 9, 0x805FC9F8);
                }
            }
            fontRendererObj.drawString(visibleQuery, searchTextX, searchTextY, SccGui.LIGHT_TEXT);
        }
        if ((System.currentTimeMillis() / 500L) % 2L == 0L && !searchInput.hasSelection()) {
            int caretX = searchTextX + fontRendererObj.getStringWidth(visibleQuery);
            if (caretX > searchTextX + searchTextW) {
                caretX = searchTextX + searchTextW;
            }
            SccGui.rect(caretX, searchTextY - 1, caretX + 1, searchTextY + 9, SccGui.LIGHT_TEXT);
        }

        int gridCenter = GRID_X + GRID_W / 2;
        if (synced && !hasNetwork) {
            drawPlateText(
                I18n.format("gui.scc_unofficial.terminal.nonetwork"),
                gridCenter,
                GRID_Y + GRID_H / 2 - 5,
                SccGui.MUTED);
        } else if (synced && hasNetwork && view().isEmpty()) {
            String message;
            if (TerminalFilters.any(filterMod)) {
                message = I18n.format("scc.gui.terminal.empty.filter", filterSummary());
            } else if (category != TerminalCategory.ALL) {
                message = I18n.format("scc.gui.terminal.empty.category", I18n.format(category.labelKey()));
            } else if (!fullQuery.trim()
                .isEmpty()) {
                    message = I18n.format("gui.scc_unofficial.terminal.empty.search");
                } else {
                    message = I18n.format("gui.scc_unofficial.terminal.empty.storage");
                }
            drawPlateText(message, gridCenter, GRID_Y + GRID_H / 2 - 5, SccGui.MUTED);
        }
        if (synced && limitReached) {
            String line1 = I18n.format("gui.scc_unofficial.terminal.limit.line1");
            String line2 = I18n.format("gui.scc_unofficial.terminal.limit.line2");
            int width = Math.max(fontRendererObj.getStringWidth(line1), fontRendererObj.getStringWidth(line2));
            int top = GRID_Y + GRID_H - 26;
            SccGui.rect(gridCenter - width / 2 - 4, top - 4, gridCenter + width / 2 + 4, top + 16, SccGui.PLATE_BG);
            SccGui.outline(gridCenter - width / 2 - 4, top - 4, width + 8, 20, SccGui.BORDER);
            fontRendererObj.drawString(line1, gridCenter - fontRendererObj.getStringWidth(line1) / 2, top, SccGui.WARN);
            fontRendererObj
                .drawString(line2, gridCenter - fontRendererObj.getStringWidth(line2) / 2, top + 10, SccGui.WARN);
        }

        if (synced && hasNetwork && !view().isEmpty()) {
            boolean depthWasEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
            RenderHelper.enableGUIStandardItemLighting();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
            for (int i = 0; i < ContainerTerminal.VISIBLE_SLOTS; i++) {
                int index = scrollRow * ContainerTerminal.GRID_COLUMNS + i;
                if (index >= view().size()) {
                    break;
                }
                TerminalEntry entry = view().get(index);
                int col = i % ContainerTerminal.GRID_COLUMNS;
                int row = i / ContainerTerminal.GRID_COLUMNS;
                int x = GRID_X + col * CELL + 1;
                int y = GRID_Y + row * CELL + 1;
                this.zLevel = 200.0F;
                itemRender.zLevel = 200.0F;
                itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), entry.getIcon(), x, y);
                this.zLevel = 0.0F;
                itemRender.zLevel = 0.0F;
            }
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            RenderHelper.disableStandardItemLighting();
            // Everything drawn over the items needs the depth test off.
            if (depthWasEnabled) {
                GL11.glDisable(GL11.GL_DEPTH_TEST);
            }
            for (int i = 0; i < ContainerTerminal.VISIBLE_SLOTS; i++) {
                int index = scrollRow * ContainerTerminal.GRID_COLUMNS + i;
                if (index >= view().size()) {
                    break;
                }
                TerminalEntry entry = view().get(index);
                int col = i % ContainerTerminal.GRID_COLUMNS;
                int row = i / ContainerTerminal.GRID_COLUMNS;
                int x = GRID_X + col * CELL;
                int y = GRID_Y + row * CELL;
                if (entry.getCount() > 1L) {
                    SccGui.count(fontRendererObj, x, y, TerminalNumbers.shortNumber(entry.getCount()), true);
                }
            }
            if (depthWasEnabled) {
                GL11.glEnable(GL11.GL_DEPTH_TEST);
            }
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
        SccGui.verticalScrollbar(
            SCROLL_X,
            SCROLL_Y,
            SCROLL_H,
            view().size(),
            ContainerTerminal.GRID_COLUMNS,
            ContainerTerminal.GRID_ROWS,
            scrollRow);
    }
}
