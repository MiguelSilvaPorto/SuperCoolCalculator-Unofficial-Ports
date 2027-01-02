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
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.client.ItemUnderMouse;
import io.github.miguelsilvaporto.sccport.controller.GuiCalculatorController;
import io.github.miguelsilvaporto.sccport.order.OrderLimits;
import io.github.miguelsilvaporto.sccport.order.OrderRecentLine;
import io.github.miguelsilvaporto.sccport.order.client.AvailableClient;
import io.github.miguelsilvaporto.sccport.order.client.BlueprintScreen;
import io.github.miguelsilvaporto.sccport.order.client.CraftableClient;
import io.github.miguelsilvaporto.sccport.order.client.OrderClientState;
import io.github.miguelsilvaporto.sccport.order.client.OrderDialog;
import io.github.miguelsilvaporto.sccport.order.client.OrderListScreen;
import io.github.miguelsilvaporto.sccport.order.client.OrderRecentClient;
import io.github.miguelsilvaporto.sccport.order.client.OrderRecentRow;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.ContainerCraftingTerminal;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;
import io.github.miguelsilvaporto.sccport.terminal.ShiftDoubleClick;
import io.github.miguelsilvaporto.sccport.terminal.TerminalCategory;
import io.github.miguelsilvaporto.sccport.terminal.TerminalCell;
import io.github.miguelsilvaporto.sccport.terminal.TerminalClick;
import io.github.miguelsilvaporto.sccport.terminal.TerminalEntry;
import io.github.miguelsilvaporto.sccport.terminal.TerminalFilters;
import io.github.miguelsilvaporto.sccport.terminal.TerminalFlashes;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;
import io.github.miguelsilvaporto.sccport.terminal.TerminalLayout;
import io.github.miguelsilvaporto.sccport.terminal.TerminalListAssembler;
import io.github.miguelsilvaporto.sccport.terminal.TerminalListState;
import io.github.miguelsilvaporto.sccport.terminal.TerminalNumbers;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPins;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;
import io.github.miguelsilvaporto.sccport.terminal.TerminalRecency;
import io.github.miguelsilvaporto.sccport.terminal.TerminalSearch;
import io.github.miguelsilvaporto.sccport.terminal.TerminalSearchField;
import io.github.miguelsilvaporto.sccport.terminal.TerminalSweep;
import io.github.miguelsilvaporto.sccport.terminal.TerminalViewModel;
import io.github.miguelsilvaporto.sccport.terminal.fluid.FluidContainerAccess;
import io.github.miguelsilvaporto.sccport.terminal.fluid.ForgeFluidContainerAccess;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidEntry;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidRecency;
import io.github.miguelsilvaporto.sccport.terminal.fluid.client.TerminalFluidClient;
import io.github.miguelsilvaporto.sccport.terminal.fluid.client.TerminalFluidClientState;
import io.github.miguelsilvaporto.sccport.terminal.network.HoleInfoMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalClickMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalDeltaMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalLayoutMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalLayoutSyncMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalListMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalReadingMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalResyncMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalToolMessage;
import io.github.miguelsilvaporto.sccport.window.client.ClientLanguage;
import io.github.miguelsilvaporto.sccport.wireless.RestockConfig;
import io.github.miguelsilvaporto.sccport.wireless.WirelessAccess;
import io.github.miguelsilvaporto.sccport.wireless.network.WirelessNetwork;
import io.github.miguelsilvaporto.sccport.wireless.network.WirelessToolMessage;

/** Client-only screen of the storage terminal, styled like the original 1.7.3 terminal. */
@SideOnly(Side.CLIENT)
public class GuiTerminal extends SccContainerScreen<ContainerTerminal>
    implements TerminalScreens.Tracked, ItemUnderMouse {

    private static final int SEARCH_X = TerminalLayout.SEARCH_X;
    private static final int SEARCH_Y = TerminalLayout.SEARCH_Y;
    private static final int SEARCH_H = TerminalLayout.SEARCH_H;
    private static final int FILTER_Y = TerminalLayout.SEARCH_Y;
    private static final int FILTER_W = TerminalLayout.FILTER_W;
    private static final int FILTER_H = TerminalLayout.FILTER_H;

    private static final int RAIL_X = -13;
    private static final int RAIL_Y = 32;
    private static final int CELL = TerminalLayout.CELL;

    private static final long NEI_SYNC_DELAY_MS = 250L;

    private static final long LIST_NANOS_PER_PICTURE = 1_500_000L;
    private static final int CRAFTABLE_PER_PICTURE = 300;

    protected final ContainerTerminal container;
    protected final int terminalX;
    protected final int terminalY;
    protected final int terminalZ;
    private final TerminalListAssembler assembler = new TerminalListAssembler();
    private final TerminalListState listState = new TerminalListState();
    private final TerminalRecency recency = new TerminalRecency();
    private final TerminalFlashes flashes = new TerminalFlashes();
    private final TerminalViewModel viewModel = new TerminalViewModel();
    private final TerminalSearchField searchField = new TerminalSearchField(TerminalPreferences.MAX_QUERY_LENGTH);
    private final TerminalPreferences preferences = TerminalClientConfig.get();
    private final TerminalBar bar = new TerminalBar();
    private final CategoryMenu categoryMenu = new CategoryMenu();
    private final FilterWindow filterWindow = new FilterWindow();
    private final SccButton filterButton;
    private final SccButton worldButton;
    private final TerminalPins pins;
    private final TerminalPinRow pinRow = new TerminalPinRow();
    protected final OrderDialog orderDialog;
    private final HoleDialog holeDialog;
    private final RecentOrdersScreen.Picker recentPicker = new RecentOrdersScreen.Picker() {

        @Override
        public void recentPicked(OrderRecentLine line, boolean shift) {
            if (line == null || line.getKey() == null) {
                return;
            }
            if (shift) {
                OrderClientState.requestOrder(
                    terminalX,
                    terminalY,
                    terminalZ,
                    line.getKey(),
                    (int) Math.max(1L, Math.min(OrderLimits.MAX_AMOUNT, line.getAmount())));
            } else {
                openOrderDialog(line.getKey(), line.getAmount());
            }
        }
    };
    private final JobsPanel jobsPanel = new JobsPanel();
    private final JobStrip jobStrip = new JobStrip();
    private final JobPolling jobPolling = new JobPolling();
    private int lastMouseX;
    private int lastMouseY;
    private int hiddenPrefsRevision = -1;
    private int radioRefresh;
    private int craftableRevision = -1;
    private boolean crafterShown;
    private List<ItemKey> machineOnly = Collections.emptyList();
    private int availableRevision = -1;
    private int recentRevision = -1;
    private int hiddenRevision = -1;
    private boolean availableRequested;

    /** Craftable items that have a line even when none is stored. */
    private final Set<ItemKey> shownCraftable = new LinkedHashSet<ItemKey>();
    private Iterator<ItemKey> newCraftable = Collections.<ItemKey>emptyList()
        .iterator();
    private boolean rowsOld;
    private int ticks;
    private List<OrderRecentLine> recentLines = Collections.emptyList();
    private final Map<ItemKey, Long> stock = listState.items();
    private boolean hasNetwork;
    private boolean limitReached;
    private boolean synced;
    private boolean awaitingFull;
    private final TerminalReadingState readingState = new TerminalReadingState();
    private TerminalSearch.SortMode sortMode;
    private TerminalCategory category;
    private String filterMod;
    private int scrollRow;
    private final TerminalFluidRecency fluidRecency = new TerminalFluidRecency();
    private List<TerminalCell> cells = Collections.emptyList();
    private List<TerminalEntry> cellItems;
    private Map<TerminalFluidKey, Long> cellFluids;
    private String cellLook;
    private final TerminalSweep sweep = new TerminalSweep();
    private boolean draggingScrollbar;
    private final ShiftDoubleClick shiftDoubleClick = new ShiftDoubleClick();
    private long neiSyncAt;
    private final NeiSearchLink neiLink = new NeiSearchLink();
    private ItemStack recipeOrder;
    private boolean lastSearchDirty;
    private final TerminalLifecycle lifecycle = new TerminalLifecycle();

    private boolean resizing;
    private int resizeFromRows;
    private int resizeWantRows;
    private int resizeFromCols;
    private int resizeWantCols;
    private double resizeX;
    private double resizeY;

    public GuiTerminal(EntityPlayer player, int x, int y, int z) {
        this(new ContainerTerminal(player, x, y, z), x, y, z);
    }

    protected GuiTerminal(ContainerTerminal container, int x, int y, int z) {
        super(container);
        this.container = (ContainerTerminal) this.inventorySlots;
        this.terminalX = x;
        this.terminalY = y;
        this.terminalZ = z;
        this.orderDialog = new OrderDialog(terminalX, terminalY, terminalZ);
        this.holeDialog = new HoleDialog(terminalX, terminalY, terminalZ);
        this.hiddenPrefsRevision = preferences.hiddenRevision();
        this.jobsPanel.setSource(
            io.github.miguelsilvaporto.sccport.jobs.JobDetailRequestMessage.VIA_TERMINAL,
            terminalX,
            terminalY,
            terminalZ);
        this.jobsPanel.setOnClose(new Runnable() {

            @Override
            public void run() {
                buildTabs();
            }
        });
        this.xSize = TerminalLayout.windowWidth(container.getColumns());
        this.ySize = windowHeightFor(container.getRows());
        this.sortMode = preferences.getSortMode();
        this.category = preferences.getCategory();
        this.filterMod = preferences.getFilterMod();
        AvailableClient.resetTerminal(terminalX, terminalY, terminalZ);
        hiddenRevision = NeiHidden.revision();
        this.pins = new TerminalPins();
        this.pins.setEncoded(preferences.getPinnedItems());
        this.searchField.setHistory(preferences.getSearchHistory());
        if (preferences.isRememberSearch()) {
            this.searchField.setText(preferences.getLastSearch());
        }
        this.searchField.enableHistory();
        this.searchField.setHistoryListener(new Runnable() {

            @Override
            public void run() {
                preferences.setSearchHistory(searchField.getHistory());
                TerminalClientConfig.save();
            }
        });
        this.viewModel.setSortMode(sortMode);
        this.viewModel.setCategory(category);
        this.viewModel.setFilterMod(filterMod);
        this.viewModel.setQuery(searchField.getText());
        this.viewModel.setRecency(recency);
        this.filterButton = new SccButton("", new Runnable() {

            @Override
            public void run() {
                openFilters();
            }
        }).glyph("funnel");
        addButton(filterButton);
        this.worldButton = new SccButton("", new Runnable() {

            @Override
            public void run() {
                searchInWorld();
            }
        }).icon("beams");
        addButton(worldButton);
    }

    /** Asks which storages hold what the list shows for the search. */
    private void searchInWorld() {
        List<TerminalEntry> held = new ArrayList<TerminalEntry>();
        for (TerminalEntry entry : viewModel.getView()) {
            if (entry.getCount() > 0L) {
                held.add(entry);
            }
        }
        java.util.Collections.sort(held, new java.util.Comparator<TerminalEntry>() {

            @Override
            public int compare(TerminalEntry first, TerminalEntry second) {
                return Long.compare(second.getCount(), first.getCount());
            }
        });
        List<ItemKey> keys = new ArrayList<ItemKey>();
        for (TerminalEntry entry : held) {
            keys.add(entry.getKey());
        }
        locate("\"" + worldQuery() + "\"", keys);
    }

    private void locate(String name, List<ItemKey> keys) {
        if (!keys.isEmpty()) {
            LocateOverlay.asking(name);
            io.github.miguelsilvaporto.sccport.SccPort.network.sendToServer(
                new io.github.miguelsilvaporto.sccport.terminal.network.LocateMessage(
                    terminalX,
                    terminalY,
                    terminalZ,
                    keys));
        }
    }

    private String worldQuery() {
        String typed = searchField.getText();
        return typed == null ? "" : typed.trim();
    }

    private void updateWorldButton() {
        String query = worldQuery();
        boolean found = false;
        if (!query.isEmpty()) {
            for (TerminalEntry entry : viewModel.getView()) {
                if (entry.getCount() > 0L) {
                    found = true;
                    break;
                }
            }
        }
        worldButton.bounds(guiLeft + filterX() + FILTER_W + 1, guiTop + FILTER_Y, FILTER_W, FILTER_H);
        worldButton.active(found);
        worldButton.describe(
            I18n.format("scc.gui.terminal.world"),
            query.isEmpty() ? I18n.format("scc.gui.terminal.world.empty") : "\"" + query + "\"",
            I18n.format("scc.gui.terminal.world.tip"));
    }

    @Override
    public void initGui() {
        super.initGui();
        TerminalScreens.opened(this);
        boolean first = lifecycle.onInitGui();
        if (first) {
            searchField.blur();
        }
        if (lifecycle.consumeOpenSound()) {
            SccSounds.terminalOpen();
        }
        buildTabs();
        updateFilterButton();
        syncAvailable();
        rebuildView();
        OrderRecentClient.request(terminalX, terminalY, terminalZ);
        if (!availableRequested) {
            availableRequested = true;
            AvailableClient.requestFull(terminalX, terminalY, terminalZ);
        }
        JobDetailsClient.requestOverview(terminalX, terminalY, terminalZ);
        io.github.miguelsilvaporto.sccport.tag.TagNetwork.sendAction(
            io.github.miguelsilvaporto.sccport.tag.TagActionMessage.refresh(terminalX, terminalY, terminalZ));
        if (preferences.isNeiSync() && NeiSearch.available()) {
            neiSyncAt = System.currentTimeMillis() + NEI_SYNC_DELAY_MS;
        }
    }

    @Override
    protected int leftGutter() {
        // Reserve 72 px on the left so the 58x49 job strip always fits beside the rail without covering the window.
        return 72;
    }

    @Override
    protected boolean ownGrip() {
        return true;
    }

    @Override
    protected boolean modalOpen() {
        return holeDialog.isOpen() || orderDialog
            .isOpen() || categoryMenu.isOpen() || filterWindow.isOpen() || bar.isOpen() || jobsPanel.isOpen();
    }

    @Override
    protected void onWindowMoved() {
        updateFilterButton();
        buildTabs();
    }

    @Override
    protected String windowTitle() {
        return I18n.format("gui.scc_unofficial.terminal.title");
    }

    @Override
    protected int[] railFadeBounds() {
        int[] bounds = bar.fadeBounds();
        if (bounds == null) {
            return new int[] { guiLeft + RAIL_X, guiTop + RAIL_Y, 14, 104 };
        }
        return bounds;
    }

    public boolean matchesTerminal(int x, int y, int z) {
        return terminalX == x && terminalY == y && terminalZ == z;
    }

    public void handleLayoutMessage(TerminalLayoutSyncMessage message) {
        if (message == null || !message.isValid()) {
            return;
        }
        int columns = TerminalLayout.clampColumns(message.getColumns());
        int rows = TerminalLayout.clampRows(message.getRows());
        if (columns != cols() || rows != rows()) {
            container.applyLayout(columns, rows);
        }
        updateWindowState();
    }

    protected int windowHeightFor(int rowCount) {
        return TerminalLayout.windowHeight(rowCount);
    }

    protected void updateWindowState() {
        this.xSize = TerminalLayout.windowWidth(cols());
        this.ySize = windowHeightFor(rows());
        applySavedWindowPosition();
        updateFilterButton();
        rebuildView();
        buildTabs();
    }

    private void updateFilterButton() {
        filterButton.bounds(guiLeft + filterX(), guiTop + FILTER_Y, FILTER_W, FILTER_H);
        filterButton.selected(TerminalFilters.any(filterMod));
        filterButton.tipLines(filterTooltipLines());
        updateWorldButton();
    }

    public void handleReadingMessage(TerminalReadingMessage message) {
        if (message == null || !message.isValid()) {
            return;
        }
        readingState.message(message);
        if (readingState.isReading()) {
            awaitingFull = false;
            assembler.reset();
        }
    }

    public void handleListMessage(TerminalListMessage message) {
        if (message == null || !message.isValid()) {
            return;
        }
        readingState.listReceived();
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
            // The first part of a list; the others follow as differences.
            Map<ItemKey, Long> decoded = TerminalItemCodec.decode(TerminalItemCodec.unpack(complete.getData()));
            if (synced) {
                recency.markDiff(listState.items(), decoded);
            }
            listState.applyFull(complete.getSequence(), decoded);
            hasNetwork = complete.hasNetwork();
            limitReached = complete.isLimitReached();
            synced = true;
            awaitingFull = false;
            for (TerminalEntry line : new ArrayList<TerminalEntry>(viewModel.all())) {
                if (!decoded.containsKey(line.getKey())) {
                    showCount(line.getKey(), 0L);
                }
            }
            showChanges(decoded);
        } catch (IllegalArgumentException e) {
            SccPort.LOG.warn("Ignoring invalid terminal item list", e);
        }
    }

    public void handleDeltaMessage(TerminalDeltaMessage message) {
        if (message == null || !message.isValid() || !synced || awaitingFull) {
            return;
        }
        readingState.listReceived();
        try {
            Map<ItemKey, Long> changes = TerminalItemCodec.decodeDelta(TerminalItemCodec.unpack(message.getData()));
            TerminalListState.ApplyResult result = listState
                .applyDelta(message.getBaseVersion(), message.getVersion(), changes);
            if (result == TerminalListState.ApplyResult.GAP) {
                requestResync();
                return;
            }
            if (!message.isLoading()) {
                recency.markChanges(changes);
                flashes.recordChanges(changes, System.currentTimeMillis());
            }
            hasNetwork = message.hasNetwork();
            limitReached = message.isLimitReached();
            showChanges(changes);
        } catch (IllegalArgumentException e) {
            SccPort.LOG.warn("Ignoring invalid terminal delta", e);
            requestResync();
        }
    }

    private void tickReading() {
        if (!readingState.tick()) {
            return;
        }
        if (!synced) {
            synced = true;
            hasNetwork = false;
            limitReached = false;
        }
        requestResync();
    }

    private void requestResync() {
        if (awaitingFull) {
            return;
        }
        awaitingFull = true;
        if (SccPort.network != null) {
            SccPort.network.sendToServer(new TerminalResyncMessage(terminalX, terminalY, terminalZ));
        }
    }

    /**
     * The plus of a stored item: made by the crafting table, or possible with the machines of this network. With "only
     * with ingredients" on it means the same as for the other items: the network can make one more right now.
     */
    private boolean canOrder(ItemKey key) {
        return AvailableClient.contains(terminalX, terminalY, terminalZ, key)
            || !preferences.isOnlyAvailableCraftable() && (container.hasCrafter() && CraftableClient.isCraftable(key)
                || AvailableClient.machineMakes(terminalX, terminalY, terminalZ, key));
    }

    private List<ItemKey> machineOnlyKeys() {
        List<ItemKey> result = new ArrayList<ItemKey>();
        Set<ItemKey> all = new LinkedHashSet<ItemKey>(AvailableClient.keys(terminalX, terminalY, terminalZ));
        all.addAll(AvailableClient.machineKeys(terminalX, terminalY, terminalZ));
        for (ItemKey key : all) {
            if (!CraftableClient.isCraftable(key)) {
                result.add(key);
            }
        }
        return result;
    }

    private void showChanges(Map<ItemKey, Long> changes) {
        for (Map.Entry<ItemKey, Long> change : changes.entrySet()) {
            showCount(
                change.getKey(),
                change.getValue()
                    .longValue());
        }
        rowsOld = true;
    }

    /** What a recipe could use here: the network, and the grid and inventory beside it. Amounts stop at ten stacks. */
    public List<ItemStack> itemsAtHand() {
        List<ItemStack> result = new ArrayList<ItemStack>();
        for (TerminalEntry entry : viewModel.all()) {
            if (entry.getCount() > 0L && entry.getKey() != null) {
                ItemStack stack = entry.getKey()
                    .toStack((int) Math.min(640L, entry.getCount()));
                if (stack != null && stack.getItem() != null) {
                    result.add(stack);
                }
            }
        }
        for (Object each : inventorySlots.inventorySlots) {
            Slot slot = (Slot) each;
            ItemStack stack = slot.getStack();
            if (stack != null && stack.getItem() != null && stack.stackSize > 0 && slot.isItemValid(stack)) {
                result.add(stack.copy());
            }
        }
        return result;
    }

    private void showCount(ItemKey key, long count) {
        if (count > 0L || shownCraftable.contains(key)) {
            viewModel.set(key, count);
        } else {
            viewModel.remove(key);
        }
    }

    private List<ItemKey> filterHidden(List<ItemKey> keys) {
        if (keys == null || keys.isEmpty()) {
            return Collections.emptyList();
        }
        if (preferences.hiddenCraftableCount() == 0) {
            return keys;
        }
        List<ItemKey> visible = new ArrayList<ItemKey>(keys.size());
        for (ItemKey key : keys) {
            if (!isHiddenCraftable(key)) {
                visible.add(key);
            }
        }
        return visible;
    }

    private boolean isHiddenCraftable(ItemKey key) {
        return key != null && key.getItem() != null && preferences.isHiddenCraftable(itemIdOf(key.getItem()));
    }

    private static String itemIdOf(Item item) {
        if (item == null || Item.itemRegistry == null) {
            return "";
        }
        try {
            String name = Item.itemRegistry.getNameForObject(item);
            return name == null ? "" : name;
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    private void toggleHiddenCraftable(ItemKey key) {
        if (key == null || key.getItem() == null) {
            return;
        }
        String id = itemIdOf(key.getItem());
        if (id.isEmpty()) {
            return;
        }
        preferences.toggleHiddenCraftable(id);
        TerminalClientConfig.save();
        hiddenPrefsRevision = preferences.hiddenRevision();
        scrollRow = 0;
        reloadCraftable(true);
        buildTabs();
    }

    /** Compares the craftable items with those shown; new ones are taken in a few with each picture. */
    private void reloadCraftable(boolean askNeiAgain) {
        List<ItemKey> keys;
        if (!preferences.isShowCraftable()) {
            keys = Collections.emptyList();
        } else if (preferences.isOnlyAvailableCraftable()) {
            keys = AvailableClient.keys(terminalX, terminalY, terminalZ);
        } else {
            machineOnly = machineOnlyKeys();
            keys = container.hasCrafter() ? new ArrayList<ItemKey>(CraftableClient.keys()) : new ArrayList<ItemKey>();
            keys.addAll(machineOnly);
        }
        keys = filterHidden(keys);
        Set<ItemKey> wanted = new LinkedHashSet<ItemKey>(keys);
        Iterator<ItemKey> shown = shownCraftable.iterator();
        while (shown.hasNext()) {
            ItemKey key = shown.next();
            if (askNeiAgain || !wanted.contains(key)) {
                shown.remove();
                TerminalEntry line = viewModel.get(key);
                if (line != null && line.getCount() <= 0L) {
                    viewModel.remove(key);
                }
            }
        }
        wanted.removeAll(shownCraftable);
        newCraftable = wanted.iterator();
        rowsOld = true;
    }

    private void takeCraftable() {
        if (!newCraftable.hasNext()) {
            return;
        }
        Map<ItemKey, Long> some = new LinkedHashMap<ItemKey, Long>();
        while (newCraftable.hasNext() && some.size() < CRAFTABLE_PER_PICTURE) {
            ItemKey next = newCraftable.next();
            if (!isHiddenCraftable(next)) {
                some.put(next, Long.valueOf(0L));
            }
        }
        for (ItemKey key : NeiHidden.filterEntries(some)
            .keySet()) {
            shownCraftable.add(key);
            if (viewModel.get(key) == null) {
                viewModel.set(key, 0L);
            }
        }
    }

    /** The share of one picture for keeping the list in order. */
    private void workOnList() {
        takeCraftable();
        viewModel.step(LIST_NANOS_PER_PICTURE);
        scrollRow = Math.max(0, Math.min(scrollRow, maxScrollRow()));
    }

    private void syncModel() {
        viewModel.setQuery(searchField.getText());
        viewModel.setSortMode(sortMode);
        viewModel.setCategory(category);
        viewModel.setFilterMod(filterMod);
        io.github.miguelsilvaporto.sccport.tag.NetworkTags tags = io.github.miguelsilvaporto.sccport.tag.client.TagClientState
            .get(terminalX, terminalY, terminalZ);
        viewModel.setNetworkTags(tags);
        viewModel.setCollapsedTagGroups(collapsedTagIndexes(tags));
    }

    private java.util.Set<Integer> collapsedTagIndexes(io.github.miguelsilvaporto.sccport.tag.NetworkTags tags) {
        java.util.Set<Integer> out = new java.util.HashSet<Integer>();
        if (tags == null || preferences == null) {
            return out;
        }
        for (int i = 0; i < tags.size(); i++) {
            io.github.miguelsilvaporto.sccport.tag.NetworkTag tag = tags.get(i);
            if (tag != null && preferences.isTagCollapsed(tag.getName())) {
                out.add(Integer.valueOf(i));
            }
        }
        if (preferences.isTagCollapsed("__untagged__")) {
            out.add(Integer.valueOf(-1));
        }
        return out;
    }

    private void rebuildView() {
        syncModel();
        pinRow.update(pins, cols(), stock);
        recentLines = new ArrayList<OrderRecentLine>(NeiHidden.filterRecent(OrderRecentClient.lines(), stock));
        // An order that is still up there with its progress is not shown a second time.
        java.util.Set<ItemKey> above = pinRow.keys();
        recentLines.removeIf(line -> above.contains(line.getKey()));
        int max = maxScrollRow();
        if (scrollRow > max) {
            scrollRow = max;
        }
        if (scrollRow < 0) {
            scrollRow = 0;
        }
    }

    private List<TerminalEntry> view() {
        return viewModel.view();
    }

    /** Items and fluids in the order of the grid. Made anew only when something changed. */
    private List<TerminalCell> cells() {
        List<TerminalEntry> items = view();
        Map<TerminalFluidKey, Long> fluids = TerminalFluidClientState.list(terminalX, terminalY, terminalZ);
        io.github.miguelsilvaporto.sccport.tag.TagGrouping.Result<TerminalEntry> g = viewModel.grouped();
        // An item in the row above leaves the list, unless it is searched for.
        java.util.Set<ItemKey> above = pinRows() > 0 && searchField.getText()
            .trim()
            .isEmpty() ? pinRow.keys() : Collections.<ItemKey>emptySet();
        String look = searchField.getText() + '|'
            + sortMode
            + '|'
            + category
            + '|'
            + filterMod
            + '|'
            + (g == null ? "nog"
                : (g.tagsVersion + ":" + g.sections.size() + ":" + items.size() + ":" + preferences.collapsedTags()))
            + '|'
            + above.hashCode();
        if (items != cellItems || !fluids.equals(cellFluids) || !look.equals(cellLook)) {
            cellItems = items;
            cellFluids = fluids;
            cellLook = look;
            if (g != null && !g.sections.isEmpty() && above.isEmpty()) {
                cells = buildGroupedCells(g, fluids);
            } else {
                List<TerminalEntry> below = items;
                if (!above.isEmpty()) {
                    below = new ArrayList<TerminalEntry>(items.size());
                    for (TerminalEntry entry : items) {
                        if (!above.contains(entry.getKey())) {
                            below.add(entry);
                        }
                    }
                }
                cells = TerminalCell.join(
                    below,
                    TerminalFluidClient.view(
                        terminalX,
                        terminalY,
                        terminalZ,
                        searchField.getText(),
                        sortMode,
                        category,
                        filterMod,
                        fluidRecency),
                    sortMode);
            }
        }
        return cells;
    }

    private List<TerminalCell> buildGroupedCells(
        io.github.miguelsilvaporto.sccport.tag.TagGrouping.Result<TerminalEntry> g,
        Map<TerminalFluidKey, Long> fluids) {
        int cols = cols();
        if (cols < 1) {
            cols = 1;
        }
        List<TerminalCell> out = new ArrayList<TerminalCell>();
        for (int s = 0; s < g.sections.size(); s++) {
            io.github.miguelsilvaporto.sccport.tag.TagGrouping.Section section = g.sections.get(s);
            padToRowStart(out, cols);
            String name = section.tag == null ? I18n.format("scc.gui.tags.ungrouped") : section.tag.getName();
            net.minecraft.item.ItemStack icon = section.tag == null ? null : section.tag.getIcon();
            int color = section.tag == null ? 0x888888 : section.tag.getColor();
            boolean collapsed = isSectionCollapsed(section);
            out.add(
                TerminalCell
                    .header(new TerminalCell.Header(name, icon, color, section.tagIndex, collapsed, section.count)));
            for (int i = 1; i < cols; i++) {
                out.add(TerminalCell.empty());
            }
            if (!collapsed) {
                for (int i = section.start; i < section.start + section.count; i++) {
                    out.add(TerminalCell.ofItem(g.flatEntries.get(i)));
                }
                padToRowStart(out, cols);
            }
        }
        // Fluids (ungrouped) after tagged sections.
        List<TerminalFluidEntry> fluidList = TerminalFluidClient
            .view(terminalX, terminalY, terminalZ, searchField.getText(), sortMode, category, filterMod, fluidRecency);
        if (fluidList != null && !fluidList.isEmpty()) {
            padToRowStart(out, cols);
            for (int i = 0; i < fluidList.size(); i++) {
                out.add(TerminalCell.ofFluid(fluidList.get(i)));
            }
            padToRowStart(out, cols);
        }
        return out;
    }

    private boolean isSectionCollapsed(io.github.miguelsilvaporto.sccport.tag.TagGrouping.Section section) {
        if (section == null) {
            return false;
        }
        String name = section.tag == null ? "__untagged__" : section.tag.getName();
        return preferences.isTagCollapsed(name);
    }

    private void toggleTagHeader(TerminalCell.Header header) {
        if (header == null) {
            return;
        }
        String name = header.tagIndex < 0 ? "__untagged__" : header.name;
        boolean collapsed = preferences.isTagCollapsed(name);
        preferences.setTagCollapsed(name, !collapsed);
        TerminalClientConfig.save();
        rebuildView();
    }

    private static void padToRowStart(List<TerminalCell> out, int cols) {
        int rem = out.size() % cols;
        if (rem == 0) {
            return;
        }
        for (int i = rem; i < cols; i++) {
            out.add(TerminalCell.empty());
        }
    }

    protected int cols() {
        return container.getColumns();
    }

    protected int rows() {
        return container.getRows();
    }

    private int gridW() {
        return TerminalLayout.gridWidth(cols());
    }

    private int searchWidth() {
        return TerminalLayout.searchFieldWidth(cols());
    }

    private int filterX() {
        return TerminalLayout.filterX(cols());
    }

    private int filterAnchorX() {
        return TerminalLayout.filterAnchorX(cols());
    }

    private int inventoryX() {
        return container.getInventoryX();
    }

    private int inventoryY() {
        return container.getPlayerMainY();
    }

    private int hotbarY() {
        return container.getPlayerHotbarY();
    }

    private int scrollX() {
        return TerminalLayout.scrollX(cols());
    }

    private int pinRows() {
        return !pinRow.isEmpty() && rows() >= 3 ? 1 : 0;
    }

    private int recentRows() {
        return preferences.isRecentRow() && !recentLines.isEmpty() && rows() - pinRows() >= 2 ? 1 : 0;
    }

    private int pinRowY() {
        return TerminalLayout.GRID_Y + recentRows() * CELL;
    }

    private int listY() {
        return TerminalLayout.GRID_Y + (recentRows() + pinRows()) * CELL;
    }

    private int listRows() {
        return Math.max(1, rows() - pinRows() - recentRows());
    }

    private boolean inRecentRow(int localX, int localY) {
        return recentRows() > 0
            && isInside(localX, localY, TerminalLayout.GRID_X, TerminalLayout.GRID_Y, gridW(), CELL);
    }

    private int recentIndexAt(int localX, int localY) {
        if (!inRecentRow(localX, localY)) {
            return -1;
        }
        return OrderRecentRow
            .indexAt(localX, localY, TerminalLayout.GRID_X, TerminalLayout.GRID_Y, cols(), recentLines);
    }

    private int maxScrollRow() {
        int rowCount = (cells().size() + cols() - 1) / cols();
        return Math.max(0, rowCount - listRows());
    }

    private TerminalCell cellAt(int row, int col) {
        int index = (scrollRow + row) * cols() + col;
        if (col < 0 || col >= cols() || row < 0 || row >= listRows() || index < 0 || index >= cells().size()) {
            return null;
        }
        return cells().get(index);
    }

    private int hoveredIndex(int mouseX, int mouseY) {
        if (!readingState.listUsable(synced, hasNetwork)) {
            return -1;
        }
        int localX = mouseX - guiLeft;
        int localY = mouseY - guiTop;
        if (!isInside(localX, localY, TerminalLayout.GRID_X, listY(), gridW(), listRows() * CELL)) {
            return -1;
        }
        int col = (localX - TerminalLayout.GRID_X) / CELL;
        int row = (localY - listY()) / CELL;
        if (col < 0 || col >= cols() || row < 0 || row >= listRows()) {
            return -1;
        }
        int index = (scrollRow + row) * cols() + col;
        return index >= 0 && index < cells().size() ? index : -1;
    }

    public int terminalX() {
        return terminalX;
    }

    public int terminalY() {
        return terminalY;
    }

    public int terminalZ() {
        return terminalZ;
    }

    /** Live stock of the terminal network for the blueprint and order list previews. */
    public Map<ItemKey, Long> stockSnapshot() {
        return Collections.unmodifiableMap(stock);
    }

    /** The terminal's pinned items, the 1.7.10 counterpart of JEI bookmarks for imports. */
    public List<ItemKey> pinnedItems() {
        return pins.decoded();
    }

    /** Opens the normal order dialog for an item chosen in the order list. */
    public void openOrderFromList(ItemKey key, long presetAmount) {
        openOrderDialog(key, presetAmount);
    }

    private long stockFor(ItemKey key) {
        if (key == null || stock == null) {
            return 0L;
        }
        return stock.getOrDefault(key, Long.valueOf(0L));
    }

    private TerminalCell getHoveredCell(int mouseX, int mouseY) {
        int index = hoveredIndex(mouseX, mouseY);
        return index < 0 ? null : cells().get(index);
    }

    private ItemStack stackAtMouse() {
        int mouseX = Mouse.getX() * width / mc.displayWidth;
        int mouseY = height - Mouse.getY() * height / mc.displayHeight - 1;
        // The same answer as for every other question about the mouse, so that no row is forgotten here.
        return itemUnderMouse(mouseX, mouseY);
    }

    @Override
    public ItemStack itemUnderMouse(int mouseX, int mouseY) {
        if (orderDialog.isOpen()) {
            return orderDialog.itemUnderMouse(mouseX, mouseY);
        }
        if (modalOpen()) {
            return null;
        }
        int localX = mouseX - guiLeft;
        int localY = mouseY - guiTop;
        int recent = recentIndexAt(localX, localY);
        if (recent >= 0 && recent < recentLines.size()) {
            ItemKey key = recentLines.get(recent)
                .getKey();
            if (key != null) {
                return key.toStack(1);
            }
        }
        int pin = pinRow.indexAt(mouseX, mouseY, guiLeft + TerminalLayout.GRID_X, guiTop + pinRowY());
        if (pin >= 0) {
            ItemKey pinned = pinRow.keyAt(pin);
            if (pinned != null) {
                return pinned.toStack(1);
            }
        }
        TerminalCell cell = getHoveredCell(mouseX, mouseY);
        if (cell != null && cell.item() != null
            && cell.item()
                .getKey() != null) {
            return cell.item()
                .getKey()
                .toStack(1);
        }
        Slot playerSlot = findPlayerSlot(mouseX, mouseY);
        if (playerSlot != null && playerSlot.getStack() != null
            && playerSlot.getStack()
                .getItem() != null) {
            return playerSlot.getStack()
                .copy();
        }
        return null;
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

    private void togglePin(ItemKey key) {
        if (key == null) {
            return;
        }
        pins.toggle(key);
        savePins();
    }

    private void unpin(ItemKey key) {
        if (key == null || !pins.remove(key)) {
            return;
        }
        savePins();
    }

    private void savePins() {
        preferences.setPinnedItems(pins.getEncoded());
        TerminalClientConfig.save();
        rebuildView();
    }

    private boolean cursorEmpty() {
        return mc == null || mc.thePlayer == null || mc.thePlayer.inventory.getItemStack() == null;
    }

    /**
     * Fluid part of a click on the list: an empty hand or an empty container on a fluid fills one, a
     * right click with a filled container empties it into the network.
     */
    private boolean clickFluid(TerminalCell cell, int mouseButton) {
        if (mouseButton == 2 && cell != null && cell.fluid() != null) {
            TerminalFluidClient.sendOrderFluid(
                terminalX,
                terminalY,
                terminalZ,
                cell.fluid()
                    .getKey());
            return true;
        }
        if (mouseButton != 0 && mouseButton != 1) {
            return false;
        }
        ItemStack held = mc.thePlayer.inventory.getItemStack();
        FluidContainerAccess containers = ForgeFluidContainerAccess.INSTANCE;
        boolean container = held != null && containers.isFluidContainer(held);
        boolean filled = container && containers.fluidOf(held) != null;
        boolean shift = GuiScreen.isShiftKeyDown();
        boolean ctrl = GuiScreen.isCtrlKeyDown();
        if (cell != null && cell.fluid() != null && (held == null || container && !filled)) {
            TerminalFluidClient.sendRowClick(
                terminalX,
                terminalY,
                terminalZ,
                cell.fluid()
                    .getKey(),
                mouseButton,
                shift,
                ctrl);
            return true;
        }
        if (filled && mouseButton == 1) {
            TerminalFluidClient.sendCarriedClick(terminalX, terminalY, terminalZ, held, mouseButton, shift, ctrl);
            return true;
        }
        return false;
    }

    private void sendStorageClick(int mouseButton, ItemStack target) {
        NetworkMessageGuard.sendToServer(
            SccPort.network,
            new TerminalClickMessage(
                terminalX,
                terminalY,
                terminalZ,
                TerminalClick.AREA_STORAGE,
                mouseButton,
                GuiScreen.isShiftKeyDown(),
                -1,
                target),
            mc.thePlayer);
    }

    protected void buildTabs() {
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
        entries.add(
            TerminalBar.entry("craftable", "hammer", I18n.format("scc.gui.terminal.bar.craftable"), new Runnable() {

                @Override
                public void run() {
                    boolean next = !preferences.isShowCraftable();
                    preferences.setShowCraftable(next);
                    TerminalClientConfig.save();
                    scrollRow = 0;
                    reloadCraftable(false);
                    buildTabs();
                }
            })
                .state(TerminalBar.onOff(preferences.isShowCraftable()))
                .selected(preferences.isShowCraftable())
                .help(I18n.format("scc.gui.terminal.craftable.tip"))
                .keepOpen());
        entries
            .add(TerminalBar.entry("available", "check", I18n.format("scc.gui.terminal.bar.available"), new Runnable() {

                @Override
                public void run() {
                    boolean next = !preferences.isOnlyAvailableCraftable();
                    preferences.setOnlyAvailableCraftable(next);
                    TerminalClientConfig.save();
                    scrollRow = 0;
                    reloadCraftable(false);
                    buildTabs();
                }
            })
                .state(TerminalBar.onOff(preferences.isOnlyAvailableCraftable()))
                .selected(preferences.isOnlyAvailableCraftable())
                .help(I18n.format("scc.gui.terminal.available.tip"))
                .keepOpen());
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
                                NeiSearch.sync(searchField.getText());
                            } else {
                                neiSyncAt = 0L;
                            }
                        }
                    })
                    .state(TerminalBar.onOff(preferences.isNeiSync()))
                    .selected(preferences.isNeiSync())
                    .help(I18n.format("scc.jeisync.tip"))
                    .keepOpen());
        }
        entries.add(TerminalBar.entry("remember", "pin", I18n.format("scc.gui.terminal.bar.remember"), new Runnable() {

            @Override
            public void run() {
                boolean next = !preferences.isRememberSearch();
                preferences.setRememberSearch(next);
                if (next) {
                    preferences.setLastSearch(searchField.getText());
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
        entries.add(TerminalBar.entry("fade", "fade", I18n.format("scc.settings.windowFade"), new Runnable() {

            @Override
            public void run() {
                preferences.setWindowFade(!preferences.isWindowFade());
                TerminalClientConfig.save();
            }
        })
            .state(TerminalBar.onOff(preferences.isWindowFade()))
            .selected(preferences.isWindowFade())
            .help(I18n.format("scc.gui.terminal.fade.tip"))
            .keepOpen());
        entries.add(TerminalBar.entry("sound", "sound", I18n.format("scc.settings.sounds"), new Runnable() {

            @Override
            public void run() {
                preferences.setSounds(!preferences.isSounds());
                TerminalClientConfig.save();
            }
        })
            .state(TerminalBar.onOff(preferences.isSounds()))
            .selected(preferences.isSounds())
            .help(I18n.format("scc.gui.terminal.sound.tip"))
            .keepOpen());
        final int storedScale = preferences.getWindowGuiScale(windowKey());
        entries.add(TerminalBar.entry("scale", "scale", I18n.format("scc.gui.terminal.bar.scale"), new Runnable() {

            @Override
            public void run() {
                int next = SccGuiScale.nextStoredScale(preferences.getWindowGuiScale(windowKey()), SccGuiScale.max());
                preferences.setWindowGuiScale(windowKey(), next);
                TerminalClientConfig.save();
            }
        })
            .state(storedScale <= 0 ? I18n.format("scc.gui.terminal.bar.scale.auto") : "x" + storedScale)
            .selected(storedScale > 0)
            .help(I18n.format("scc.gui.terminal.bar.scale.tip"))
            .keepOpen());
        entries.add(TerminalBar.entry("jobs", "list", I18n.format("scc.gui.terminal.bar.jobs"), new Runnable() {

            @Override
            public void run() {
                openJobs();
            }
        })
            .selected(jobsPanel.isOpen())
            .help(I18n.format("scc.gui.terminal.bar.jobs.tip")));
        entries.add(TerminalBar.entry("netcheck", "netcheck", I18n.format("scc.netcheck.open"), new Runnable() {

            @Override
            public void run() {
                NetCheckScreen.openFromTerminal(GuiTerminal.this, terminalX, terminalY, terminalZ);
            }
        })
            .help(I18n.format("scc.netcheck.open.tip")));
        entries.add(TerminalBar.entry("machines", "craft", I18n.format("scc.gui.machines.title"), new Runnable() {

            @Override
            public void run() {
                MachineOverviewScreen.open(GuiTerminal.this, terminalX, terminalY, terminalZ);
            }
        })
            .help(I18n.format("scc.gui.machines.open.tip")));
        entries.add(TerminalBar.entry("lists", "orders", I18n.format("scc.gui.orderlist.tab"), new Runnable() {

            @Override
            public void run() {
                OrderListScreen.open(GuiTerminal.this);
            }
        })
            .help(I18n.format("scc.gui.orderlist.tab.tip")));
        entries.add(TerminalBar.entry("blueprint", "layout", I18n.format("scc.gui.blueprint.open"), new Runnable() {

            @Override
            public void run() {
                BlueprintScreen.openFromTerminal(GuiTerminal.this);
            }
        })
            .help(I18n.format("scc.gui.blueprint.open.tip")));
        entries.add(TerminalBar.entry("recentlist", "history", I18n.format("scc.gui.recent.title"), new Runnable() {

            @Override
            public void run() {
                RecentOrdersScreen.open(GuiTerminal.this, recentPicker, terminalX, terminalY, terminalZ);
            }
        })
            .help(I18n.format("scc.gui.recent.open.tip")));
        final String noticeLevel = JobNoticeSettings.level();
        entries.add(TerminalBar.entry("notices", "bell", I18n.format("scc.settings.autocraftNotices"), new Runnable() {

            @Override
            public void run() {
                JobNoticeSettings.cycle();
                JobDetailsClient.requestOverview(terminalX, terminalY, terminalZ);
                buildTabs();
            }
        })
            .state(JobNoticeSettings.label(noticeLevel))
            .selected(!JobNoticeSettings.OFF.equals(noticeLevel))
            .help(I18n.format("scc.gui.terminal.notices.tip"))
            .keepOpen());
        entries
            .add(TerminalBar.entry("explain", "question", I18n.format("scc.gui.terminal.bar.explain"), new Runnable() {

                @Override
                public void run() {
                    JobDetailsClient.explain(terminalX, terminalY, terminalZ);
                }
            })
                .help(I18n.format("scc.gui.terminal.explain.tip")));
        buildExtraEntries(entries);
        entries.add(
            TerminalBar.entry("recentrow", "history", I18n.format("scc.gui.terminal.bar.recentrow"), new Runnable() {

                @Override
                public void run() {
                    preferences.setRecentRow(!preferences.isRecentRow());
                    TerminalClientConfig.save();
                    scrollRow = 0;
                    buildTabs();
                }
            })
                .state(TerminalBar.onOff(preferences.isRecentRow()))
                .selected(preferences.isRecentRow())
                .help(I18n.format("scc.gui.terminal.bar.recentrow.tip"))
                .keepOpen());
        entries
            .add(TerminalBar.entry("storeinv", "flow_in", I18n.format("scc.gui.terminal.bar.storeinv"), new Runnable() {

                @Override
                public void run() {
                    NetworkMessageGuard.sendToServer(
                        SccPort.network,
                        TerminalToolMessage.storeInventory(terminalX, terminalY, terminalZ),
                        mc == null ? null : mc.thePlayer);
                }
            })
                .help(I18n.format("scc.gui.terminal.bar.storeinv.tip"))
                .keepOpen());
        entries.add(TerminalBar.entry("hole", "hole", I18n.format("scc.gui.terminal.bar.hole"), new Runnable() {

            @Override
            public void run() {
                ItemStack cursor = mc == null || mc.thePlayer == null ? null : mc.thePlayer.inventory.getItemStack();
                if (cursor != null && cursor.getItem() != null) {
                    holeDialog.openCarried(cursor, width, height);
                } else {
                    holeDialog.openHint(width, height);
                }
            }
        })
            .help(I18n.format("scc.gui.terminal.bar.hole.tip", HoleKey.keyName())));
        entries.add(TerminalBar.entry("hidden", "hidden", I18n.format("scc.gui.terminal.bar.hidden"), new Runnable() {

            @Override
            public void run() {
                HiddenItemsScreen.open(GuiTerminal.this);
            }
        })
            .state(Integer.toString(preferences.hiddenCraftableCount()))
            .help(I18n.format("scc.gui.terminal.bar.hidden.tip")));
        entries.add(TerminalBar.entry("settings", "gear", I18n.format("scc.gui.terminal.bar.settings"), new Runnable() {

            @Override
            public void run() {
                SettingsScreen.open(GuiTerminal.this);
            }
        })
            .help(I18n.format("scc.gui.terminal.bar.settings.tip")));
        if (wirelessWindow()) {
            addRadioEntries(entries);
        }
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

    /** Extra rail entries of a terminal kind (the crafting terminal adds its layout switch). */
    protected void buildExtraEntries(List<TerminalBar.Entry> entries) {}

    /** True when this window was opened with a wireless terminal. */
    private boolean wireless;

    private boolean wirelessWindow() {
        return wireless;
    }

    /** The container of the player's side is the same for all terminals, so the window itself has to know. */
    GuiTerminal wireless() {
        wireless = true;
        return this;
    }

    /** What the carried wireless terminal does on its own, and the middle mouse button in the world. */
    private void addRadioEntries(List<TerminalBar.Entry> entries) {
        if (!wirelessWindow()) {
            return;
        }
        ItemStack terminal = WirelessAccess.findAny(mc.thePlayer);
        RestockConfig config = terminal == null ? RestockConfig.EMPTY : RestockConfig.of(terminal);
        entries.add(
            TerminalBar
                .entry("keep", "bag", I18n.format("scc.gui.restock.title"), tool(WirelessToolMessage.OPEN_RESTOCK))
                .help(I18n.format("scc.gui.terminal.keep.tip"))
                .radio());
        entries.add(
            TerminalBar
                .entry(
                    "magnet",
                    "magnet",
                    I18n.format("scc.gui.restock.magnet"),
                    tool(WirelessToolMessage.TOGGLE_MAGNET))
                .state(TerminalBar.onOff(config.magnet()))
                .selected(config.magnet())
                .help(I18n.format("scc.gui.terminal.magnet.tip"))
                .keepOpen()
                .radio());
        entries.add(
            TerminalBar
                .entry("feed", "food", I18n.format("scc.gui.restock.feed"), tool(WirelessToolMessage.TOGGLE_FEED))
                .state(TerminalBar.onOff(config.feed()))
                .selected(config.feed())
                .help(I18n.format("scc.gui.restock.feed.tip"))
                .keepOpen()
                .radio());
        entries.add(
            TerminalBar.entry("controller", "controller", I18n.format("scc.gui.terminal.controller"), new Runnable() {

                @Override
                public void run() {
                    GuiCalculatorController
                        .openRemote(mc.thePlayer, inventorySlots instanceof ContainerCraftingTerminal);
                }
            })
                .help(I18n.format("scc.gui.terminal.controller.tip"))
                .radio());
        final TerminalPreferences own = preferences;
        entries.add(pickEntry("pick", "mouse", own.isWirelessPick(), new Runnable() {

            @Override
            public void run() {
                own.setWirelessPick(!own.isWirelessPick());
            }
        }));
        if (own.isWirelessPick()) {
            entries.add(pickEntry("pickorder", "mouse_plus", own.isWirelessPickOrder(), new Runnable() {

                @Override
                public void run() {
                    own.setWirelessPickOrder(!own.isWirelessPickOrder());
                }
            }));
            entries.add(pickEntry("picktools", "lock", own.isPickKeepTools(), new Runnable() {

                @Override
                public void run() {
                    own.setPickKeepTools(!own.isPickKeepTools());
                }
            }));
        }
    }

    private Runnable tool(final int action) {
        return new Runnable() {

            @Override
            public void run() {
                WirelessNetwork.sendToServer(new WirelessToolMessage(action), mc.thePlayer);
                radioRefresh = 10;
            }
        };
    }

    private TerminalBar.Entry pickEntry(String id, String icon, boolean on, final Runnable change) {
        return TerminalBar.entry(id, icon, I18n.format("scc.gui.terminal.bar." + id), new Runnable() {

            @Override
            public void run() {
                change.run();
                TerminalClientConfig.save();
                buildTabs();
            }
        })
            .state(TerminalBar.onOff(on))
            .selected(on)
            .help(I18n.format("scc.gui.terminal." + id + ".tip"))
            .keepOpen()
            .radio();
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
            preferences.setLastSearch(searchField.getText());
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
        filterWindow
            .open(guiLeft + filterAnchorX(), guiTop + 32, viewModel.all(), filterMod, new FilterWindow.ModChange() {

                @Override
                public void picked(String modId) {
                    filterMod = modId == null ? "" : modId;
                    preferences.setFilterMod(filterMod);
                    TerminalClientConfig.save();
                    filterWindow.setSelectedMod(filterMod);
                    scrollRow = 0;
                    rebuildView();
                    updateFilterButton();
                }
            });
    }

    @Override
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            int mouseX = Mouse.getEventX() * this.width / this.mc.displayWidth;
            int mouseY = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
            if (jobsPanel.isOpen()) {
                jobsPanel.mouseScrolled(wheel);
            } else if (orderDialog.isOpen()) {
                orderDialog.mouseScrolled(mouseX, mouseY, wheel);
            } else if (!filterWindow.mouseScrolled(mouseX, mouseY, wheel) && !categoryMenu.isOpen()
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

    private int minRows() {
        return TerminalLayout.MIN_ROWS;
    }

    private int maxRows() {
        return TerminalLayout.MAX_ROWS;
    }

    private int minCols() {
        return TerminalLayout.MIN_COLUMNS;
    }

    private int maxCols() {
        return TerminalLayout.MAX_COLUMNS;
    }

    protected int fitRows() {
        int fit = TerminalLayout.maxRowsForScreen(this.height);
        return Math.max(minRows(), Math.min(maxRows(), fit));
    }

    private int fitCols() {
        int fit = TerminalLayout.maxColumnsForScreen(this.width);
        return Math.max(minCols(), Math.min(maxCols(), fit));
    }

    private void beginResize(int mouseX, int mouseY) {
        resizing = true;
        resizeFromRows = rows();
        resizeWantRows = rows();
        resizeFromCols = cols();
        resizeWantCols = cols();
        resizeX = mouseX;
        resizeY = mouseY;
    }

    private void updateResize(int mouseX, int mouseY) {
        int deltaRows = (int) Math.round((mouseY - resizeY) / 18.0D);
        int deltaCols = (int) Math.round((mouseX - resizeX) / 18.0D);
        resizeWantRows = Math.min(fitRows(), TerminalLayout.resizedRows(resizeFromRows, deltaRows, this.height));
        resizeWantCols = Math.min(fitCols(), TerminalLayout.resizedColumns(resizeFromCols, deltaCols, this.width));
    }

    private void finishResize() {
        resizing = false;
        if (resizeWantRows != rows() || resizeWantCols != cols()) {
            int chosenCols = resizeWantCols;
            int chosenRows = resizeWantRows;
            SccButton.clickSound();
            container.applyLayout(chosenCols, chosenRows);
            updateWindowState();
            SccPort.network
                .sendToServer(new TerminalLayoutMessage(terminalX, terminalY, terminalZ, chosenCols, chosenRows));
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (holeDialog.isOpen()) {
            holeDialog.mouseClicked(mouseX, mouseY, mouseButton, width, height);
            return;
        }
        if (jobsPanel.isOpen()) {
            jobsPanel.mouseClicked(mouseX, mouseY, mouseButton);
            if (!jobsPanel.isOpen()) {
                buildTabs();
            }
            return;
        }
        if (jobStrip.over(mouseX, mouseY)) {
            if (mouseButton == 1) {
                io.github.miguelsilvaporto.sccport.storage.ItemKey done = jobStrip.finishedAt(mouseX, mouseY);
                if (done != null) {
                    jobStrip.dismiss(done);
                    return;
                }
            }
            if (mouseButton == 0) {
                openJobs();
            }
            return;
        }
        if (orderDialog.mouseClicked(mouseX, mouseY, mouseButton, width, height)) {
            return;
        }
        if (mouseButton != 0 && mouseButton != 1 && mouseButton != 2) {
            return;
        }
        int localX = mouseX - guiLeft;
        int localY = mouseY - guiTop;
        boolean overSearch = isInside(localX, localY, SEARCH_X, SEARCH_Y, searchWidth(), SEARCH_H);
        if (!overSearch) {
            searchField.clickOutside();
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
        if (clickButtons(mouseX, mouseY, mouseButton)) {
            return;
        }
        if (handleWindowChromeClick(mouseX, mouseY, mouseButton)) {
            return;
        }
        if (mouseButton == 0 && slotUnderMouse(mouseX, mouseY) == null && overGrip(mouseX, mouseY)) {
            if (GuiScreen.isCtrlKeyDown()) {
                beginSizing(mouseX, mouseY);
            } else {
                beginResize(mouseX, mouseY);
            }
            return;
        }
        if (mouseButton == 2) {
            int above = pinRows() > 0
                ? pinRow.indexAt(mouseX, mouseY, guiLeft + TerminalLayout.GRID_X, guiTop + pinRowY())
                : -1;
            if (above >= 0) {
                if (cursorEmpty()) {
                    openOrderDialog(pinRow.keyAt(above), pinRow.ordered(above));
                }
                return;
            }
            if (isInside(localX, localY, TerminalLayout.GRID_X, listY(), gridW(), listRows() * CELL)) {
                int col = (localX - TerminalLayout.GRID_X) / CELL;
                int row = (localY - listY()) / CELL;
                TerminalCell cell = cellAt(row, col);
                TerminalEntry entry = cell == null ? null : cell.item();
                if (entry != null && GuiScreen.isShiftKeyDown() && !GuiScreen.isCtrlKeyDown() && cursorEmpty()) {
                    toggleHiddenCraftable(entry.getKey());
                } else if (entry != null && !GuiScreen.isShiftKeyDown()
                    && !GuiScreen.isCtrlKeyDown()
                    && canOrder(entry.getKey())) {
                        openOrderDialog(entry.getKey(), 0L);
                    }
            }
            return;
        }
        if (overSearch) {
            searchField.click();
            if (mouseButton == 1 && searchField.clear()) {
                onQueryChanged();
            }
            return;
        }
        if (inRecentRow(localX, localY)) {
            int index = recentIndexAt(localX, localY);
            if (index >= 0 && cursorEmpty()) {
                OrderRecentLine line = recentLines.get(index);
                if (mouseButton == 1) {
                    OrderRecentClient.forget(terminalX, terminalY, terminalZ, line.getKey());
                } else if (mouseButton == 0) {
                    if (GuiScreen.isShiftKeyDown()) {
                        OrderClientState.requestOrder(
                            terminalX,
                            terminalY,
                            terminalZ,
                            line.getKey(),
                            (int) Math.max(1L, Math.min(OrderLimits.MAX_AMOUNT, line.getAmount())));
                    } else {
                        openOrderDialog(line.getKey(), line.getAmount());
                    }
                }
            }
            return;
        }
        int pinIndex = pinRow.indexAt(mouseX, mouseY, guiLeft + TerminalLayout.GRID_X, guiTop + pinRowY());
        if (pinIndex >= 0) {
            ItemKey pinned = pinRow.keyAt(pinIndex);
            if (pinned != null) {
                if (mouseButton == 1 && cursorEmpty()) {
                    if (GuiScreen.isShiftKeyDown() && !pins.contains(pinned)) {
                        togglePin(pinned);
                    } else {
                        pinRow.dismiss(pinned);
                        unpin(pinned);
                        rebuildView();
                    }
                    return;
                }
                if (cursorEmpty() && (mouseButton == 2 || mouseButton == 0 && stockFor(pinned) <= 0L)) {
                    openOrderDialog(pinned, pinRow.ordered(pinIndex));
                    return;
                }
                sendStorageClick(mouseButton, pinned.toStack(1));
            }
            return;
        }
        if (mouseButton == 0 && SccGui.onScrollbar(localX, localY, scrollX(), listY(), listRows() * CELL)) {
            draggingScrollbar = true;
            scrollToMouse(mouseY);
            return;
        }
        if (isInside(localX, localY, TerminalLayout.GRID_X, listY(), gridW(), listRows() * CELL)) {
            int col = (localX - TerminalLayout.GRID_X) / CELL;
            int row = (localY - listY()) / CELL;
            TerminalCell cell = cellAt(row, col);
            if (cell != null && cell.isHeader()) {
                if (mouseButton == 0) {
                    toggleTagHeader(cell.header());
                }
                return;
            }
            if (clickFluid(cell, mouseButton)) {
                return;
            }
            TerminalEntry entry = cell == null ? null : cell.item();
            if (mouseButton == 0 && entry != null
                && entry.getCount() > 0L
                && cursorEmpty()
                && (org.lwjgl.input.Keyboard.isKeyDown(org.lwjgl.input.Keyboard.KEY_LMENU)
                    || org.lwjgl.input.Keyboard.isKeyDown(org.lwjgl.input.Keyboard.KEY_RMENU))) {
                locate(
                    entry.getKey()
                        .toStack(1)
                        .getDisplayName(),
                    java.util.Collections.singletonList(entry.getKey()));
                return;
            }
            if (mouseButton == 0 && entry != null && entry.getCount() <= 0L && cursorEmpty()) {
                openOrderDialog(entry.getKey(), 0L);
                return;
            }
            if (mouseButton == 1 && GuiScreen.isShiftKeyDown() && cursorEmpty() && entry != null) {
                togglePin(entry.getKey());
                return;
            }
            ItemStack target = entry == null ? null
                : entry.getKey()
                    .toStack(1);
            sendStorageClick(mouseButton, target);
            if (mouseButton == 0 && GuiScreen.isShiftKeyDown() && cursorEmpty()) {
                sweep.begin(TerminalClick.AREA_STORAGE, row * cols() + col, mouseX, mouseY);
            }
            return;
        }
        Slot slot = findPlayerSlot(mouseX, mouseY);
        if (slot != null) {
            if (GuiScreen.isShiftKeyDown()) {
                ItemStack all = mouseButton == 0
                    ? shiftDoubleClick.click(slot.slotNumber, slot.getStack(), Minecraft.getSystemTime())
                    : null;
                if (all != null) {
                    sendAllOfKind(all, slot);
                    return;
                }
                sendPlayerShiftClick(slot, mouseButton);
                if (mouseButton == 0 && cursorEmpty()) {
                    sweep.begin(TerminalClick.AREA_PLAYER, slot.getSlotIndex(), mouseX, mouseY);
                }
                return;
            }
            super.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }
        boolean outside = mouseX < guiLeft || mouseY < guiTop || mouseX >= guiLeft + xSize || mouseY >= guiTop + ySize;
        if (outside && mc.thePlayer.inventory.getItemStack() != null) {
            super.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }
        if (outside) {
            NeiWindowGap.mouseClicked(this, mouseX, mouseY, mouseButton);
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        if (resizing) {
            if (clickedMouseButton == 0) {
                updateResize(mouseX, mouseY);
            }
            return;
        }
        if (draggingScrollbar) {
            if (clickedMouseButton == 0) {
                scrollToMouse(mouseY);
            }
            return;
        }
        if (dragSizing(mouseX, mouseY, clickedMouseButton)) {
            return;
        }
        if (dragWindow(mouseX, mouseY, clickedMouseButton)) {
            return;
        }
        if (sweep.active()) {
            sweepTo(mouseX, mouseY, clickedMouseButton);
            return;
        }
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
    }

    private void sendAllOfKind(ItemStack kind, Slot clicked) {
        for (Object each : inventorySlots.inventorySlots) {
            Slot slot = (Slot) each;
            if (slot.inventory == clicked.inventory && ShiftDoubleClick.same(kind, slot.getStack())) {
                sendPlayerShiftClick(slot, 0);
            }
        }
    }

    private void sendPlayerShiftClick(Slot slot, int mouseButton) {
        NetworkMessageGuard.sendToServer(
            SccPort.network,
            new TerminalClickMessage(
                terminalX,
                terminalY,
                terminalZ,
                TerminalClick.AREA_PLAYER,
                mouseButton,
                true,
                slot.getSlotIndex(),
                null),
            mc.thePlayer);
    }

    private void sweepTo(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton != 0 || !GuiScreen.isShiftKeyDown() || !cursorEmpty()) {
            sweep.end();
            return;
        }
        for (int[] point : sweep.path(mouseX, mouseY)) {
            int localX = point[0] - guiLeft;
            int localY = point[1] - guiTop;
            if (isInside(localX, localY, TerminalLayout.GRID_X, listY(), gridW(), listRows() * CELL)) {
                int col = (localX - TerminalLayout.GRID_X) / CELL;
                int row = (localY - listY()) / CELL;
                if (sweep.enters(TerminalClick.AREA_STORAGE, row * cols() + col)) {
                    TerminalCell cell = cellAt(row, col);
                    TerminalEntry entry = cell == null ? null : cell.item();
                    if (entry != null && entry.getCount() > 0L) {
                        sendStorageClick(
                            0,
                            entry.getKey()
                                .toStack(1));
                    }
                }
                continue;
            }
            Slot slot = findPlayerSlot(point[0], point[1]);
            if (sweep.enters(TerminalClick.AREA_PLAYER, slot == null ? -1 : slot.getSlotIndex())
                && slot.getHasStack()) {
                sendPlayerShiftClick(slot, 0);
            }
        }
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int state) {
        if (state >= 0) {
            sweep.end();
        }
        if (resizing) {
            if (state == 0) {
                finishResize();
            }
            return;
        }
        if (draggingScrollbar) {
            if (state == 0) {
                draggingScrollbar = false;
            }
            return;
        }
        if (releaseSizing(state)) {
            return;
        }
        if (releaseWindowDrag(mouseX, mouseY, state)) {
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
        scrollRow = SccGui
            .scrollFromMouse(mouseY, guiTop + listY(), listRows() * CELL, cells().size(), cols(), listRows());
        int max = maxScrollRow();
        if (scrollRow > max) {
            scrollRow = max;
        }
        if (scrollRow < 0) {
            scrollRow = 0;
        }
    }

    /** Receives the black hole answer while this terminal's dialog is open. */
    public void handleHoleInfo(HoleInfoMessage message) {
        holeDialog.receive(message);
    }

    private boolean holeKeyAction() {
        ItemStack cursor = mc == null || mc.thePlayer == null ? null : mc.thePlayer.inventory.getItemStack();
        if (cursor != null && cursor.getItem() != null) {
            holeDialog.openCarried(cursor, width, height);
            return true;
        }
        ItemKey key = hoveredHoleItem();
        if (key == null) {
            return false;
        }
        holeDialog.openNetwork(key, width, height);
        return true;
    }

    private ItemKey hoveredHoleItem() {
        int pinIndex = pinRow.indexAt(lastMouseX, lastMouseY, guiLeft + TerminalLayout.GRID_X, guiTop + pinRowY());
        if (pinIndex >= 0) {
            ItemKey pinned = pinRow.keyAt(pinIndex);
            if (pinned != null) {
                return pinned;
            }
        }
        int localX = lastMouseX - guiLeft;
        int localY = lastMouseY - guiTop;
        if (!isInside(localX, localY, TerminalLayout.GRID_X, listY(), gridW(), listRows() * CELL)) {
            return null;
        }
        int col = (localX - TerminalLayout.GRID_X) / CELL;
        int row = (localY - listY()) / CELL;
        TerminalCell cell = cellAt(row, col);
        TerminalEntry entry = cell == null ? null : cell.item();
        return entry == null ? null : entry.getKey();
    }

    private void closeWindow() {
        if (mc == null) {
            return;
        }
        if (mc.thePlayer != null) {
            mc.thePlayer.closeScreen();
        } else {
            mc.displayGuiScreen(null);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (holeDialog.keyTyped(typedChar, keyCode)) {
            return;
        }
        if (jobsPanel.isOpen()) {
            jobsPanel.keyPressed(keyCode);
            if (!jobsPanel.isOpen()) {
                buildTabs();
            }
            return;
        }
        if (orderDialog.keyTyped(typedChar, keyCode)) {
            return;
        }
        if (keyCode == TerminalSearchField.KEY_ESCAPE) {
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
        }
        if (!searchField.isFocused() && !GuiScreen.isCtrlKeyDown()
            && !categoryMenu.isOpen()
            && !filterWindow.isOpen()
            && !bar.isOpen()
            && keyCode != 0
            && keyCode == HoleKey.keyCode()
            && holeKeyAction()) {
            return;
        }
        // As in the original: without focus in the search field the recipe keys come before typing.
        if (!searchField.isFocused() && !GuiScreen.isCtrlKeyDown()
            && !categoryMenu.isOpen()
            && !filterWindow.isOpen()
            && !bar.isOpen()
            && NeiLookup.open(stackAtMouse())) {
            return;
        }
        TerminalSearchField.Result result = searchField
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
                if (!searchField.isFocused()) {
                    super.keyTyped(typedChar, keyCode);
                }
                return;
        }
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        tickReading();
        if (radioRefresh > 0 && --radioRefresh == 0) {
            buildTabs(); // the server has changed the terminal item by now
        }
        ItemStack hint = io.github.miguelsilvaporto.sccport.wireless.network.OrderHintMessage.take();
        if (hint != null) {
            openOrderDialog(ItemKey.of(hint), 0L);
        }
        if (recipeOrder != null) {
            ItemStack wanted = recipeOrder;
            recipeOrder = null;
            openOrderDialog(ItemKey.of(wanted), wanted.stackSize);
        }
        orderDialog.tick(System.currentTimeMillis());
        int hidden = NeiHidden.revision();
        if (hiddenRevision != hidden) {
            hiddenRevision = hidden;
            reloadCraftable(true);
        }
        if (hiddenPrefsRevision != preferences.hiddenRevision()) {
            hiddenPrefsRevision = preferences.hiddenRevision();
            reloadCraftable(false);
            buildTabs();
        }
        if (craftableRevision != CraftableClient.revision() || crafterShown != container.hasCrafter()) {
            crafterShown = container.hasCrafter();
            craftableRevision = CraftableClient.revision();
            reloadCraftable(false);
        }
        syncAvailable();
        if (recentRevision != OrderRecentClient.revision()) {
            recentRevision = OrderRecentClient.revision();
            rebuildView();
        }
        ticks++;
        if (jobPolling.tick(jobsPanel)) {
            JobDetailsClient.requestOverview(terminalX, terminalY, terminalZ);
        }
        if (rowsOld && ticks % 5 == 0) {
            rowsOld = false;
            rebuildView();
        }
        if (filterWindow.isOpen() && ticks % 20 == 0) {
            filterWindow.updateEntries(viewModel.all(), filterMod);
        }
        searchField.settle(System.currentTimeMillis());
        if (neiSyncAt > 0L && System.currentTimeMillis() >= neiSyncAt) {
            neiSyncAt = 0L;
            if (preferences.isNeiSync() && NeiSearch.available()) {
                NeiSearch.sync(searchField.getText());
                neiLink.sent(searchField.getText());
            }
        } else if (neiSyncAt == 0L && preferences.isNeiSync() && NeiSearch.available()) {
            String typed = neiLink.heard(NeiSearch.text());
            if (typed != null && !typed.equals(searchField.getText())) {
                searchField.setText(typed);
                onQueryChanged();
                neiSyncAt = 0L;
            }
        }
    }

    @Override
    public void onGuiClosed() {
        Object openContainer = mc == null || mc.thePlayer == null ? null : mc.thePlayer.openContainer;
        TerminalLifecycle.CloseResult result = lifecycle
            .onGuiClosed(TerminalScreens.replacedByChild(container, openContainer));
        if (result == TerminalLifecycle.CloseResult.IGNORED) {
            return;
        }
        if (result == TerminalLifecycle.CloseResult.SUSPENDED) {
            searchField.remember();
            flushNeiSync();
            return;
        }
        TerminalScreens.closed(this);
        readingState.closed();
        holeDialog.close();
        orderDialog.close();
        jobsPanel.close();
        jobStrip.clear();
        searchField.remember();
        flushNeiSync();
        if (lastSearchDirty) {
            if (preferences.isRememberSearch()) {
                preferences.setLastSearch(searchField.getText());
            }
            TerminalClientConfig.save();
            lastSearchDirty = false;
        }
        if (lifecycle.consumeCloseSound()) {
            SccSounds.terminalClose();
        }
        AvailableClient.forget(terminalX, terminalY, terminalZ);
        super.onGuiClosed();
    }

    /** Reloads the craftable list when a new available set arrived, keeping entries that stay in place. */
    private void syncAvailable() {
        int revision = AvailableClient.revision();
        if (availableRevision == revision) {
            return;
        }
        availableRevision = revision;
        if (preferences.isOnlyAvailableCraftable()
            || preferences.isShowCraftable() && !machineOnly.equals(machineOnlyKeys())) {
            reloadCraftable(false);
        }
    }

    /** Sends the pending NEI search sync before the terminal is hidden or closed, as the original did. */
    private void flushNeiSync() {
        if (neiSyncAt > 0L) {
            neiSyncAt = 0L;
            if (preferences.isNeiSync() && NeiSearch.available()) {
                NeiSearch.sync(searchField.getText());
            }
        }
    }

    private static void beginOverlay() {
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_TEXTURE_BIT);
        // The items of the terminal behind are as near as the icons of the window on top and would cut pieces out.
        GL11.glDepthMask(true);
        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void endOverlay() {
        GL11.glPopAttrib();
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
        lines.add(EnumChatFormatting.GRAY + I18n.format("gui.scc_unofficial.terminal.search.tip8"));
        return lines;
    }

    private List<String> pinTooltipLines(ItemKey key, int index) {
        List<String> lines = new ArrayList<String>(5);
        ItemStack stack = key.toStack(1);
        String name;
        try {
            name = stack.getDisplayName();
        } catch (RuntimeException e) {
            name = "";
        }
        lines.add(name);
        lines.addAll(pinRow.orderLines(index));
        lines.add(EnumChatFormatting.GRAY + I18n.format("scc.gui.pin.stock", ClientLanguage.grouped(stockFor(key))));
        String wear = ItemWear.line(stack);
        if (wear != null) {
            lines.add(EnumChatFormatting.GRAY + wear);
        }
        lines.add("");
        if (stockFor(key) > 0L) {
            lines.add(EnumChatFormatting.AQUA + I18n.format("scc.gui.pin.take"));
            lines.add(EnumChatFormatting.AQUA + I18n.format("scc.gui.terminal.order.middle"));
        } else {
            lines.add(EnumChatFormatting.AQUA + I18n.format("scc.gui.pin.order"));
        }
        if (pins.contains(key)) {
            lines.add(EnumChatFormatting.DARK_GRAY + I18n.format("scc.gui.pin.unpin"));
        } else {
            lines.add(EnumChatFormatting.DARK_GRAY + I18n.format("scc.gui.pin.dismiss"));
            lines.add(EnumChatFormatting.DARK_GRAY + I18n.format("scc.gui.pin.keep"));
        }
        return lines;
    }

    /** Shift and the plus of a recipe in NEI: the order window for its result, as soon as this window is back. */
    public void orderFromRecipe(ItemStack made) {
        recipeOrder = made.copy();
    }

    private void openOrderDialog(ItemKey key, long presetAmount) {
        if (key == null) {
            return;
        }
        categoryMenu.close();
        filterWindow.close();
        bar.close();
        jobsPanel.close();
        orderDialog.open(key, presetAmount, width, height);
    }

    private void openJobs() {
        categoryMenu.close();
        filterWindow.close();
        bar.close();
        orderDialog.close();
        jobsPanel.setSource(
            io.github.miguelsilvaporto.sccport.jobs.JobDetailRequestMessage.VIA_TERMINAL,
            terminalX,
            terminalY,
            terminalZ);
        jobsPanel.open(width / 2, height / 2, new Runnable() {

            @Override
            public void run() {
                JobDetailsClient.stopAll(terminalX, terminalY, terminalZ);
            }
        }, jobStrip.knownReport(), width, height);
        jobsPanel.refresh(true);
        buildTabs();
    }

    public void handleJobAnswer(io.github.miguelsilvaporto.sccport.jobs.JobDetailResponseMessage message,
        String overview, String detail) {
        if (message == null || !matchesTerminal(message.getX(), message.getY(), message.getZ())) {
            return;
        }
        jobStrip.update(overview);
        if (pinRow.orders(overview, System.currentTimeMillis())) {
            rebuildView();
        }
        if (jobsPanel.isOpen()) {
            jobsPanel.accept(message, overview, detail);
        }
    }

    private void drawGrip(int mouseX, int mouseY) {
        boolean scaleSizing = isSizing();
        renderGripDots(resizing || scaleSizing || !modalOpen() && overGrip(mouseX, mouseY));
        if (scaleSizing) {
            float factor = (float) sizeWant() / Math.max(1, SccGuiScale.current());
            renderSizePreview(
                guiLeft,
                guiTop,
                Math.round(xSize * factor),
                Math.round(ySize * factor),
                "x" + sizeWant());
        } else if (resizing) {
            renderSizePreview(
                guiLeft,
                guiTop,
                TerminalLayout.windowWidth(resizeWantCols),
                windowHeightFor(resizeWantRows),
                resizeWantCols + " x " + resizeWantRows);
        }
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        if (holeDialog.isOpen()) {
            beginOverlay();
            try {
                holeDialog.render(fontRendererObj, mouseX, mouseY, width, height);
            } finally {
                endOverlay();
            }
            return;
        }
        if (jobsPanel.isOpen()) {
            beginOverlay();
            try {
                jobsPanel.render(fontRendererObj, mouseX, mouseY, width, height);
            } finally {
                endOverlay();
            }
            return;
        }
        if (orderDialog.isOpen()) {
            beginOverlay();
            try {
                orderDialog.render(fontRendererObj, mouseX, mouseY, width, height);
            } finally {
                endOverlay();
            }
            return;
        }
        drawGrip(mouseX, mouseY);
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
            } finally {
                endOverlay();
            }
            List<String> filterTip = filterWindow.tooltipLines(mouseX, mouseY);
            if (filterTip != null) {
                drawTooltip(filterTip, mouseX, mouseY);
            }
            return;
        }
        if (bar.isOpen()) {
            beginOverlay();
            try {
                bar.renderMenu(mouseX, mouseY);
            } finally {
                endOverlay();
            }
            List<String> menuTip = bar.menuTooltipLines(mouseX, mouseY);
            if (menuTip != null) {
                drawTooltip(menuTip, mouseX, mouseY);
            }
            return;
        }
        if (resizing || isSizing()) {
            return;
        }
        if (jobStrip.over(mouseX, mouseY)) {
            List<String> stripTip = jobStrip.tooltip(mouseX, mouseY);
            if (stripTip != null && !stripTip.isEmpty()) {
                drawTooltip(stripTip, mouseX, mouseY);
            }
            return;
        }
        if (overGrip(mouseX, mouseY)) {
            if (GuiScreen.isCtrlKeyDown()) {
                drawTooltip(
                    Collections.singletonList(
                        I18n.format(
                            "scc.gui.window.size",
                            Integer.valueOf(SccGuiScale.current()),
                            Integer.valueOf(SccGuiScale.max()))),
                    mouseX,
                    mouseY);
            } else {
                drawTooltip(Collections.singletonList(I18n.format("scc.gui.terminal.resize.tip")), mouseX, mouseY);
            }
            return;
        }
        List<String> barTip = bar.tooltipLines(mouseX, mouseY);
        if (barTip != null) {
            drawTooltip(barTip, mouseX, mouseY);
            return;
        }
        if (drawButtonTooltip(mouseX, mouseY)) {
            return;
        }
        int localX = mouseX - guiLeft;
        int localY = mouseY - guiTop;
        if (isInside(localX, localY, SEARCH_X, SEARCH_Y, searchWidth(), SEARCH_H)) {
            drawTooltip(searchTooltipLines(), mouseX, mouseY);
            return;
        }
        int recentIndex = recentIndexAt(localX, localY);
        if (recentIndex >= 0) {
            drawTooltip(OrderRecentRow.tooltip(recentLines.get(recentIndex)), mouseX, mouseY);
            return;
        }
        int pinIndex = pinRow.indexAt(mouseX, mouseY, guiLeft + TerminalLayout.GRID_X, guiTop + pinRowY());
        if (pinIndex >= 0) {
            ItemKey pinned = pinRow.keyAt(pinIndex);
            if (pinned != null) {
                drawTooltip(pinTooltipLines(pinned, pinIndex), mouseX, mouseY);
                return;
            }
        }
        TerminalCell hovered = getHoveredCell(mouseX, mouseY);
        if (hovered == null || hovered.isEmpty()) {
            return;
        }
        if (hovered.isHeader()) {
            TerminalCell.Header h = hovered.header();
            if (h != null) {
                String name = h.name == null || h.name.isEmpty() ? I18n.format("scc.gui.tags.unnamed") : h.name;
                String state = h.collapsed ? I18n.format("scc.gui.tags.collapsed")
                    : I18n.format("scc.gui.tags.expanded");
                drawTooltip(java.util.Arrays.asList(name, EnumChatFormatting.GRAY + state), mouseX, mouseY);
            }
            return;
        }
        if (hovered.item() != null) {
            drawTooltip(itemTooltip(hovered.item()), mouseX, mouseY);
        } else if (hovered.fluid() != null) {
            TerminalFluidEntry fluid = hovered.fluid();
            drawTooltip(TerminalFluidClient.tooltipLines(fluid.getKey(), fluid.getAmount(), true), mouseX, mouseY);
        }
    }

    private void drawTagHeaderRow(TerminalCell.Header header, int x, int y, int rowWidth, int localMouseX,
        int localMouseY) {
        if (header == null) {
            return;
        }
        int rowH = CELL;
        boolean hover = localMouseX >= x && localMouseX < x + rowWidth && localMouseY >= y && localMouseY < y + rowH;
        int bg = hover ? SccGui.ROW_HOVER : SccGui.ROW_ALT;
        SccGui.rect(x, y + 1, x + rowWidth, y + rowH - 1, bg);
        SccGui.rect(x, y + rowH - 2, x + rowWidth, y + rowH - 1, SccGui.BORDER);
        String arrow = header.collapsed ? ">" : "v";
        int textX = x + 4;
        fontRendererObj.drawStringWithShadow(arrow, textX, y + 5, SccGui.ACCENT);
        textX += 10;
        if (header.icon != null) {
            // icon already rendered in item pass at x+12; leave room
            textX = x + 12 + CELL + 2;
        }
        String name = header.name == null || header.name.isEmpty() ? I18n.format("scc.gui.tags.unnamed") : header.name;
        String label = name + " (" + header.count + ")";
        int maxW = rowWidth - (textX - x) - 6;
        String shown = fontRendererObj.trimStringToWidth(label, Math.max(20, maxW));
        fontRendererObj.drawStringWithShadow(shown, textX, y + 5, 0xFFFFFF);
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
        if (entry.getCount() <= 0L) {
            lines.add(EnumChatFormatting.AQUA + I18n.format("scc.gui.terminal.craftable"));
            lines.add(EnumChatFormatting.AQUA + I18n.format("scc.gui.terminal.order.tip"));
            lines.add(EnumChatFormatting.AQUA + I18n.format("scc.gui.terminal.order.middle"));
            appendTagTooltip(lines, entry);
            lines.add(
                EnumChatFormatting.DARK_GRAY
                    + I18n.format(pins.contains(entry.getKey()) ? "scc.gui.pin.tip.off" : "scc.gui.pin.tip"));
            return lines;
        }
        String stacks = TerminalNumbers.stacks(entry.getCount(), stack.getMaxStackSize());
        String count = ClientLanguage.grouped(entry.getCount()) + (stacks.isEmpty() ? "" : "  (" + stacks + ")");
        lines.add(1, EnumChatFormatting.GRAY + I18n.format("gui.scc_unofficial.terminal.stock.total", count));
        int next = 2;
        long reserved = io.github.miguelsilvaporto.sccport.order.client.ReservedClient
            .amount(terminalX, terminalY, terminalZ, entry.getKey());
        if (reserved > 0L) {
            long free = Math.max(0L, entry.getCount() - reserved);
            lines.add(
                next++,
                EnumChatFormatting.GOLD
                    + I18n.format("scc.gui.terminal.stock.reserved", ClientLanguage.grouped(reserved)));
            lines.add(
                next++,
                free <= 0L ? EnumChatFormatting.RED + I18n.format("scc.gui.terminal.stock.none")
                    : EnumChatFormatting.GREEN
                        + I18n.format("scc.gui.terminal.stock.free", ClientLanguage.grouped(free)));
        }
        String wear = ItemWear.line(stack);
        if (wear != null) {
            lines.add(next, EnumChatFormatting.GRAY + wear);
        }
        lines.add(EnumChatFormatting.DARK_GRAY + I18n.format("gui.scc_unofficial.terminal.take.hint"));
        lines.add(EnumChatFormatting.DARK_GRAY + I18n.format("gui.scc_unofficial.terminal.take.hint2"));
        lines.add(EnumChatFormatting.DARK_GRAY + I18n.format("scc.gui.terminal.locate.tip"));
        if (canOrder(entry.getKey())) {
            lines.add(EnumChatFormatting.AQUA + I18n.format("scc.gui.terminal.craftable"));
            lines.add(EnumChatFormatting.AQUA + I18n.format("scc.gui.terminal.order.middle"));
        }
        appendTagTooltip(lines, entry);
        lines.add(
            EnumChatFormatting.DARK_GRAY
                + I18n.format(pins.contains(entry.getKey()) ? "scc.gui.pin.tip.off" : "scc.gui.pin.tip"));
        return lines;
    }

    private void appendTagTooltip(List<String> lines, TerminalEntry entry) {
        if (entry == null || entry.getIcon() == null) {
            return;
        }
        io.github.miguelsilvaporto.sccport.tag.NetworkTags tags = io.github.miguelsilvaporto.sccport.tag.client.TagClientState
            .get(terminalX, terminalY, terminalZ);
        if (tags == null) {
            return;
        }
        io.github.miguelsilvaporto.sccport.tag.NetworkTags.RuleDecision decision = tags.decide(entry.getIcon());
        if (decision == null || !decision.hasRule() || decision.tag == null) {
            return;
        }
        String rule = tagRuleText(decision.rule);
        String tagName = decision.tag.getName();
        lines.add(EnumChatFormatting.GOLD + I18n.format("scc.gui.tags.tooltip.rule", tagName, rule));
        if (decision.losingTags != null && !decision.losingTags.isEmpty()) {
            StringBuilder names = new StringBuilder();
            for (int i = 0; i < decision.losingTags.size(); i++) {
                if (i > 0) {
                    names.append(", ");
                }
                names.append(
                    decision.losingTags.get(i)
                        .getName());
            }
            lines.add(EnumChatFormatting.DARK_GRAY + I18n.format("scc.gui.tags.tooltip.losers", names.toString()));
        }
    }

    private static String tagRuleText(io.github.miguelsilvaporto.sccport.tag.TagRule rule) {
        if (rule == null) {
            return I18n.format("scc.gui.tags.rule.none");
        }
        switch (rule.getKind()) {
            case NONE:
                return I18n.format("scc.gui.tags.rule.none");
            case ALLOW:
                return I18n.format("scc.gui.tags.rule.allow");
            case NEVER:
                return I18n.format("scc.gui.tags.rule.never");
            case KEEP_ITEMS:
                return I18n.format("scc.gui.tags.rule.keep_items") + " (" + rule.getAmount() + ")";
            case KEEP_TOOL_USES:
                return I18n.format("scc.gui.tags.rule.keep_uses") + " (" + rule.getAmount() + ")";
            case KEEP_TOOL_PERCENT:
                return I18n.format("scc.gui.tags.rule.keep_percent") + " (" + rule.getAmount() + "%)";
            default:
                return I18n.format("scc.gui.tags.rule.none");
        }
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        workOnList();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        int left = guiLeft;
        int top = guiTop;
        SccGui.panel(left, top, xSize, ySize, SccGui.BG);
        SccGui.header(left + 1, top + 1, xSize - 2, 14);

        SccGui.well(left + TerminalLayout.GRID_X, top + TerminalLayout.GRID_Y, cols(), rows());
        SccGui.slotGridLight(left + TerminalLayout.GRID_X, top + TerminalLayout.GRID_Y, cols(), rows());
        if (recentRows() > 0) {
            OrderRecentRow.renderBackground(left + TerminalLayout.GRID_X, top + TerminalLayout.GRID_Y, cols());
        }
        if (pinRows() > 0) {
            pinRow.renderBackground(left + TerminalLayout.GRID_X, top + pinRowY());
        }

        int inventoryLeft = left + inventoryX();
        int inventoryTop = top + inventoryY();
        SccGui.well(inventoryLeft - 1, inventoryTop - 1, 9, 3);
        SccGui.slotsAround(inventoryLeft, inventoryTop, 9, 3);
        SccGui.well(inventoryLeft - 1, top + hotbarY() - 1, 9, 1);
        SccGui.slotsAround(inventoryLeft, top + hotbarY(), 9, 1);
        SccGui.section(left + 7, top + sectionY(), left + xSize - 7, SccGui.ACCENT & 0xFFFFFF);

        bar.render(mouseX, mouseY);
        updateFilterButton();
        jobStrip.render(
            fontRendererObj,
            net.minecraft.client.renderer.entity.RenderItem.getInstance(),
            mc.getTextureManager(),
            left + RAIL_X - JobStrip.W,
            top + RAIL_Y,
            mouseX,
            mouseY);

        int hoveredIndex = hoveredIndex(mouseX, mouseY);
        if (hoveredIndex >= 0 && !categoryMenu.isOpen() && !filterWindow.isOpen() && !bar.isOpen()) {
            int col = hoveredIndex % cols();
            int row = hoveredIndex / cols() - scrollRow;
            int slotX = left + TerminalLayout.GRID_X + col * CELL;
            int slotY = top + listY() + row * CELL;
            SccGui.rect(slotX + 1, slotY + 1, slotX + 17, slotY + 17, SccGui.GRID_HOVER);
        }
    }

    /** The line between the network and what is below it. */
    protected int sectionY() {
        return inventoryY() - 9;
    }

    private void drawPlateText(String text, int centerX, int centerY, int color) {
        if (text == null || text.isEmpty()) {
            return;
        }
        int maxWidth = gridW() - 16;
        List<String> lines = fontRendererObj.listFormattedStringToWidth(text, Math.max(40, maxWidth));
        if (lines == null || lines.isEmpty()) {
            lines = Collections.singletonList(text);
        }
        int width = 0;
        for (String line : lines) {
            width = Math.max(width, fontRendererObj.getStringWidth(line));
        }
        int top = centerY - (lines.size() - 1) * 5;
        SccGui.rect(
            centerX - width / 2 - 4,
            top - 4,
            centerX + width / 2 + 4,
            top + lines.size() * 10 + 2,
            SccGui.PLATE_BG);
        SccGui.outline(centerX - width / 2 - 4, top - 4, width + 8, lines.size() * 10 + 6, SccGui.BORDER);
        int textY = top;
        for (String line : lines) {
            fontRendererObj.drawString(line, centerX - fontRendererObj.getStringWidth(line) / 2, textY, color);
            textY += 10;
        }
    }

    @Override
    protected void drawWindowForeground(int mouseX, int mouseY) {
        super.drawWindowForeground(mouseX, mouseY);

        int searchW = searchWidth();
        SccGui.lightInset(SEARCH_X, SEARCH_Y, searchW, SEARCH_H);
        if (searchField.drawsAccentBorder()) {
            SccGui.outline(SEARCH_X, SEARCH_Y, searchW, SEARCH_H, SccGui.ACCENT);
        }
        int searchTextX = SEARCH_X + 4;
        int searchTextY = SEARCH_Y + (SEARCH_H - 8) / 2;
        int searchTextW = searchW - 8;
        String fullQuery = searchField.getText();
        if (searchField.showsHint()) {
            fontRendererObj.drawString(
                fontRendererObj.trimStringToWidth(I18n.format("gui.scc_unofficial.terminal.search"), searchTextW),
                searchTextX,
                searchTextY,
                SccGui.HINT_TEXT);
        } else {
            int visibleStart = 0;
            while (visibleStart < fullQuery.length()
                && fontRendererObj.getStringWidth(fullQuery.substring(visibleStart)) > searchTextW) {
                visibleStart++;
            }
            String visibleQuery = fullQuery.substring(visibleStart);
            int selectedFrom = -1;
            int selectedTo = -1;
            int selectedX = 0;
            if (searchField.hasSelection()) {
                int selectionStart = Math.max(searchField.getSelectionStart(), visibleStart) - visibleStart;
                int selectionEnd = Math.max(searchField.getSelectionEnd(), visibleStart) - visibleStart;
                selectionStart = Math.min(selectionStart, visibleQuery.length());
                selectionEnd = Math.min(selectionEnd, visibleQuery.length());
                if (selectionEnd > selectionStart) {
                    int x1 = searchTextX + fontRendererObj.getStringWidth(visibleQuery.substring(0, selectionStart));
                    int x2 = searchTextX + fontRendererObj.getStringWidth(visibleQuery.substring(0, selectionEnd));
                    SccGui.rect(x1, searchTextY - 1, x2, searchTextY + 9, SccGui.SEARCH_SEL);
                    selectedFrom = selectionStart;
                    selectedTo = selectionEnd;
                    selectedX = x1;
                }
            }
            fontRendererObj.drawString(visibleQuery, searchTextX, searchTextY, SccGui.LIGHT_TEXT);
            if (selectedFrom >= 0) {
                fontRendererObj.drawString(
                    visibleQuery.substring(selectedFrom, selectedTo),
                    selectedX,
                    searchTextY,
                    SccGui.SEARCH_SEL_TEXT);
            }
            if (searchField.showsCaret(System.currentTimeMillis())) {
                int caretX = searchTextX + fontRendererObj.getStringWidth(visibleQuery);
                if (caretX > searchTextX + searchTextW) {
                    caretX = searchTextX + searchTextW;
                }
                SccGui.rect(caretX, searchTextY - 1, caretX + 1, searchTextY + 9, SccGui.LIGHT_TEXT);
            }
        }

        int width = gridW();
        int listTop = listY();
        int height = listRows() * CELL;
        int gridCenter = TerminalLayout.GRID_X + width / 2;
        if (readingState.isReading()) {
            drawPlateText(
                I18n.format("gui.scc_unofficial.terminal.reading", Integer.valueOf(readingState.percent())),
                gridCenter,
                listTop + height / 2 - 5,
                SccGui.MUTED);
        } else if (synced && !hasNetwork) {
            drawPlateText(
                I18n.format("gui.scc_unofficial.terminal.nonetwork"),
                gridCenter,
                listTop + height / 2 - 5,
                SccGui.MUTED);
        } else if (synced && hasNetwork && cells().isEmpty() && !viewModel.isBusy()) {
            String message;
            boolean storageEmpty = !TerminalFilters.any(filterMod) && category == TerminalCategory.ALL
                && fullQuery.trim()
                    .isEmpty();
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
            if (storageEmpty && height >= 90) {
                SccGui.rect(
                    TerminalLayout.GRID_X,
                    listTop,
                    TerminalLayout.GRID_X + width,
                    listTop + height,
                    SccGui.PLATE_BG);
                SccGui.outline(TerminalLayout.GRID_X, listTop, width, height, SccGui.BORDER);
                StarFx.emptyState(
                    fontRendererObj,
                    TerminalLayout.GRID_X,
                    listTop,
                    width,
                    height,
                    message,
                    SccGui.ACCENT & 0xFFFFFF);
            } else {
                drawPlateText(message, gridCenter, listTop + height / 2 - 5, SccGui.MUTED);
            }
        }
        if (synced && limitReached) {
            String line1 = I18n.format("gui.scc_unofficial.terminal.limit.line1");
            String line2 = I18n.format("gui.scc_unofficial.terminal.limit.line2");
            int lineWidth = Math.max(fontRendererObj.getStringWidth(line1), fontRendererObj.getStringWidth(line2));
            int top = listTop + height - 26;
            SccGui.rect(
                gridCenter - lineWidth / 2 - 4,
                top - 4,
                gridCenter + lineWidth / 2 + 4,
                top + 16,
                SccGui.PLATE_BG);
            SccGui.outline(gridCenter - lineWidth / 2 - 4, top - 4, lineWidth + 8, 20, SccGui.BORDER);
            fontRendererObj.drawString(line1, gridCenter - fontRendererObj.getStringWidth(line1) / 2, top, SccGui.WARN);
            fontRendererObj
                .drawString(line2, gridCenter - fontRendererObj.getStringWidth(line2) / 2, top + 10, SccGui.WARN);
        }

        int columns = cols();
        int rowCount = listRows();
        int visibleSlots = columns * rowCount;
        List<TerminalCell> shown = cells();
        boolean drawGrid = readingState.listUsable(synced, hasNetwork) && !shown.isEmpty();
        boolean drawPins = pinRows() > 0;
        boolean drawRecent = recentRows() > 0;
        if (drawGrid || drawPins || drawRecent) {
            ItemLight.gui();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
            this.zLevel = 200.0F;
            itemRender.zLevel = 200.0F;
            if (drawRecent) {
                OrderRecentRow.renderItems(
                    fontRendererObj,
                    itemRender,
                    mc.getTextureManager(),
                    TerminalLayout.GRID_X,
                    TerminalLayout.GRID_Y,
                    columns,
                    recentLines);
            }
            if (drawPins) {
                pinRow
                    .renderItems(fontRendererObj, itemRender, mc.getTextureManager(), TerminalLayout.GRID_X, pinRowY());
            }
            if (drawGrid) {
                for (int i = 0; i < visibleSlots; i++) {
                    int index = scrollRow * columns + i;
                    if (index >= shown.size()) {
                        break;
                    }
                    TerminalCell cell = shown.get(index);
                    if (cell == null || cell.isEmpty()) {
                        continue;
                    }
                    if (cell.isHeader()) {
                        TerminalCell.Header h = cell.header();
                        if (h != null && h.icon != null) {
                            int col = i % columns;
                            int row = i / columns;
                            int x = TerminalLayout.GRID_X + col * CELL + 12;
                            int y = listTop + row * CELL + 1;
                            itemRender
                                .renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), h.icon, x, y);
                        }
                        continue;
                    }
                    TerminalEntry entry = cell.item();
                    if (entry == null) {
                        continue;
                    }
                    int col = i % columns;
                    int row = i / columns;
                    int x = TerminalLayout.GRID_X + col * CELL + 1;
                    int y = listTop + row * CELL + 1;
                    itemRender
                        .renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), entry.getIcon(), x, y);
                }
            }
            this.zLevel = 0.0F;
            itemRender.zLevel = 0.0F;
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            RenderHelper.disableStandardItemLighting();
            long now = System.currentTimeMillis();
            int localMouseX = mouseX - guiLeft;
            int localMouseY = mouseY - guiTop;
            if (drawRecent) {
                OrderRecentRow.renderOverlay(
                    fontRendererObj,
                    TerminalLayout.GRID_X,
                    TerminalLayout.GRID_Y,
                    columns,
                    recentLines,
                    localMouseX,
                    localMouseY);
            }
            if (drawPins) {
                pinRow
                    .renderOverlay(fontRendererObj, TerminalLayout.GRID_X, pinRowY(), stock, localMouseX, localMouseY);
            }
            if (drawGrid) {
                for (int i = 0; i < visibleSlots; i++) {
                    int index = scrollRow * columns + i;
                    if (index >= shown.size()) {
                        break;
                    }
                    TerminalCell cell = shown.get(index);
                    int col = i % columns;
                    int row = i / columns;
                    int x = TerminalLayout.GRID_X + col * CELL;
                    int y = listTop + row * CELL;
                    if (cell == null || cell.isEmpty()) {
                        continue;
                    }
                    if (cell.isHeader()) {
                        // Draw once per row (col 0).
                        if (col == 0) {
                            drawTagHeaderRow(cell.header(), x, y, gridW(), localMouseX, localMouseY);
                        }
                        continue;
                    }
                    TerminalEntry entry = cell.item();
                    if (entry == null) {
                        TerminalFluidEntry fluid = cell.fluid();
                        if (fluid != null) {
                            TerminalFluidClient
                                .drawSlot(fontRendererObj, fluid.getKey(), fluid.getAmount(), x + 1, y + 1);
                        }
                        continue;
                    }
                    float flash = flashes.intensity(entry.getKey(), now);
                    if (flash > 0.0F) {
                        final int flashX = x;
                        final int flashY = y;
                        final int flashColor = SccGui.argb(0xFFFFFF, 0.35F * TerminalFlashes.STRENGTH * flash);
                        SccGui
                            .aboveItem(() -> SccGui.rect(flashX + 1, flashY + 1, flashX + 17, flashY + 17, flashColor));
                    }
                    ItemWear.draw(entry.getIcon(), x + 1, y + 1);
                    // Also a single one: without its number it looks like a thing that could only be made.
                    boolean wornOne = entry.getCount() == 1L && ItemWear.worn(entry.getIcon()) > 0.0D;
                    if (entry.getCount() > 0L && !wornOne) {
                        int color = SccGui.blend(SccGui.COUNT_TEXT, SccGui.FLASH_TO, TerminalFlashes.STRENGTH * flash);
                        SccGui.count(fontRendererObj, x, y, TerminalNumbers.shortNumber(entry.getCount()), true, color);
                    }
                    if (canOrder(entry.getKey())) {
                        if (entry.getCount() <= 0L) {
                            SccGui.craftBadge(x, y);
                        } else {
                            SccGui.craftBadgeAt(x + 1, y + 1);
                        }
                    }
                }
            }
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
        SccGui.verticalScrollbar(scrollX(), listTop, height, shown.size(), columns, rowCount, scrollRow);
    }
}
