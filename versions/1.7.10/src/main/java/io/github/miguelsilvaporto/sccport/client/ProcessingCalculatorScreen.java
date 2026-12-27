/*
 * Processing Calculator window, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/ProcessorConfigScreen.java and SccContainerScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.processing.ProcessingActionMessage;
import io.github.miguelsilvaporto.sccport.processing.ProcessingCalculatorMenu;
import io.github.miguelsilvaporto.sccport.processing.ProcessingClientState;
import io.github.miguelsilvaporto.sccport.processing.ProcessingModules;
import io.github.miguelsilvaporto.sccport.processing.ProcessingNetwork;
import io.github.miguelsilvaporto.sccport.processing.ProcessingSettings;
import io.github.miguelsilvaporto.sccport.processing.RecipeBook;
import io.github.miguelsilvaporto.sccport.processing.TaughtRecipe;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.TierUpgrades;
import io.github.miguelsilvaporto.sccport.transfer.SideModes;

@SideOnly(Side.CLIENT)
public final class ProcessingCalculatorScreen extends SccContainerScreen<ProcessingCalculatorMenu> {

    private static final int IMAGE_W = 176;
    private static final int IMAGE_H = 230;
    private static final int RECIPE_X = 8;
    private static final int RECIPE_Y = 62;
    private static final int RECIPE_CELL = 18;
    private static final int RECIPE_COLS = 9;
    private static final int TAB_MAIN = 0;
    private static final int TAB_ROUTING = 1;
    private static final int TAB_SUPPLY = 2;
    private static final int TAB_PATTERN = 3;
    private static final int PATTERN_ROWS = 3;
    private static final int MODULE_BITS[] = { ProcessingModules.ROUTING, ProcessingModules.SUPPLY,
        ProcessingModules.PATTERN };

    private final ProcessingCalculatorMenu menu;
    private final ProcessingSettings fallback = new ProcessingSettings();
    private int page;
    private int selectedSlot = -1;
    private int tab = TAB_MAIN;
    private int patternScroll;

    private SccButton prevPage;
    private SccButton nextPage;
    private SccButton startButton;
    private SccButton cancelButton;
    private SccButton forgetButton;
    private SccButton autoPullButton;
    private SccButton autoDrainButton;
    private SccButton lockButton;
    private SccButton reverseButton;
    private SccButton batchMinus;
    private SccButton batchPlus;
    private SccButton priorityMinus;
    private SccButton priorityPlus;
    private SccButton bookButton;
    private SccButton jeiButton;
    private static final int[] ROUTE_KINDS = { SideModes.ITEMS, SideModes.FLUIDS };
    private static final String[] FACE_KEYS = { "scc_processing.face.down", "scc_processing.face.up",
        "scc_processing.face.north", "scc_processing.face.south", "scc_processing.face.west",
        "scc_processing.face.east" };
    private final SccButton[][] sideButtons = new SccButton[ROUTE_KINDS.length][SideModes.FACES];
    private final SccButton[] cycleAllSides = new SccButton[ROUTE_KINDS.length];
    private final SccButton[] offAllSides = new SccButton[ROUTE_KINDS.length];
    private final SccButton[] autoAllSides = new SccButton[ROUTE_KINDS.length];
    private SccButton fuelItemButton;
    private SccButton fuelFluidButton;
    private SccButton fuelKeepMinus;
    private SccButton fuelKeepPlus;
    private SccButton fuelFluidKeepMinus;
    private SccButton fuelFluidKeepPlus;
    private final List<TabButton> tabButtons = new ArrayList<TabButton>();

    private static final class TabButton {

        final int index;
        final int bit;

        TabButton(int index, int bit) {
            this.index = index;
            this.bit = bit;
        }
    }

    public ProcessingCalculatorScreen(ProcessingCalculatorMenu menu, InventoryPlayer inventory) {
        super(menu);
        this.menu = menu;
        this.xSize = IMAGE_W;
        this.ySize = IMAGE_H;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
        World world = clientWorld();
        if (world != null) {
            ProcessingClientState.remove(world, menu.x(), menu.y(), menu.z());
        }
    }

    private World clientWorld() {
        if (mc != null && mc.theWorld != null) {
            return mc.theWorld;
        }
        return menu.world();
    }

    private ProcessingClientState.Snapshot snapshot() {
        return ProcessingClientState.get(clientWorld(), menu.x(), menu.y(), menu.z());
    }

    private TileEntityProcessingCalculator clientTile() {
        World world = clientWorld();
        if (world == null || !world.blockExists(menu.x(), menu.y(), menu.z())) {
            return null;
        }
        TileEntity tile = world.getTileEntity(menu.x(), menu.y(), menu.z());
        return tile instanceof TileEntityProcessingCalculator ? (TileEntityProcessingCalculator) tile : null;
    }

    private ProcessingSettings settings() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.settings();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null ? null : tile.settings();
    }

    private ProcessingSettings viewSettings() {
        ProcessingSettings current = settings();
        return current == null ? fallback : current;
    }

    private SccTier tier() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.tier();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null ? SccTier.BASIC : tile.tier();
    }

    private RecipeBook recipes() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.recipes();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null ? null : tile.recipeBook();
    }

    private boolean working() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.working();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile != null && tile.isWorking();
    }

    private String statusName() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.status() == null ? "" : state.status();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null ? ""
            : tile.engine()
                .status()
                .name();
    }

    private String message() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.message() == null ? "" : state.message();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null ? ""
            : tile.engine()
                .message();
    }

    private String machineName() {
        ProcessingClientState.Snapshot state = snapshot();
        String name = state == null ? "" : state.targetBlock();
        if (name == null || name.isEmpty()) {
            TileEntityProcessingCalculator tile = clientTile();
            if (tile != null) {
                name = tile.targetBlockName();
            }
        }
        return name == null ? "" : name;
    }

    private long target() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.target();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null ? 0L
            : tile.engine()
                .targetAmount();
    }

    private long delivered() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.delivered();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null ? 0L
            : tile.engine()
                .delivered();
    }

    private static String tr(String key) {
        return StatCollector.translateToLocal(key);
    }

    private static String tr(String key, Object... args) {
        return StatCollector.translateToLocalFormatted(key, args);
    }

    private int slotsForTier() {
        return RecipeBook.slotsFor(tier());
    }

    private int pageCount() {
        return Math.max(1, (slotsForTier() + RECIPE_COLS - 1) / RECIPE_COLS);
    }

    private TaughtRecipe selectedRecipe() {
        RecipeBook book = recipes();
        if (book == null || selectedSlot < 0 || selectedSlot >= slotsForTier()) {
            return null;
        }
        return book.get(selectedSlot);
    }

    private boolean hasPatternModule() {
        return viewSettings().hasModule(ProcessingSettings.MODULE_PATTERN);
    }

    private boolean hasRoutingModule() {
        return viewSettings().hasModule(ProcessingSettings.MODULE_ROUTING);
    }

    private boolean hasSupplyModule() {
        return viewSettings().hasModule(ProcessingSettings.MODULE_SUPPLY);
    }

    @Override
    protected boolean hasRail() {
        return false;
    }

    @Override
    protected String windowTitle() {
        return tr("scc_processing.gui.title");
    }

    @Override
    protected int frameRgb() {
        SccTier current = tier();
        return current == null || current == SccTier.BASIC ? 0xE0A63A : current.color();
    }

    @Override
    protected String frameBadge() {
        SccTier current = tier();
        return current == null ? null : TierUpgrades.tierName(current);
    }

    private void sendAction(int action, int a, int b, int c) {
        ProcessingNetwork.sendAction(menu.x(), menu.y(), menu.z(), action, a, b, c);
    }

    @Override
    public void initGui() {
        super.initGui();
        clearButtons();
        tabButtons.clear();
        page = 0;
        selectedSlot = -1;
        patternScroll = 0;

        tabButtons.add(new TabButton(TAB_MAIN, 0));
        tabButtons.add(new TabButton(TAB_ROUTING, ProcessingSettings.MODULE_ROUTING));
        tabButtons.add(new TabButton(TAB_SUPPLY, ProcessingSettings.MODULE_SUPPLY));
        tabButtons.add(new TabButton(TAB_PATTERN, ProcessingSettings.MODULE_PATTERN));
        if (tab != TAB_MAIN && !tabVisible(tab)) {
            tab = TAB_MAIN;
        }

        prevPage = addButton(new SccButton("<", () -> {
            if (page > 0) {
                page--;
            }
        }).tabStyle(true)
            .bounds(guiLeft + 8, guiTop + 46, 12, 12));
        nextPage = addButton(new SccButton(">", () -> {
            if (page + 1 < pageCount()) {
                page++;
            }
        }).tabStyle(true)
            .bounds(guiLeft + 22, guiTop + 46, 12, 12));

        startButton = addButton(new SccButton(tr("scc_processing.gui.start"), () -> {
            TaughtRecipe recipe = selectedRecipe();
            if (recipe == null || working()) {
                return;
            }
            long netGain = recipe.selfConsuming() ? recipe.netGainPerRun() : recipe.outputCount();
            long batch = Math.max(1, viewSettings().batchMultiplier());
            long amount = Math.max(1L, netGain) * batch;
            amount = Math.min(1000000L, amount);
            sendAction(ProcessingActionMessage.START_RECIPE, selectedSlot, (int) amount, 0);
        }).bounds(guiLeft + 8, guiTop + 84, 48, 14));
        cancelButton = addButton(
            new SccButton(
                tr("scc_processing.gui.cancel"),
                () -> { sendAction(ProcessingActionMessage.CANCEL_TASK, 0, 0, 0); })
                    .bounds(guiLeft + 62, guiTop + 84, 48, 14));
        forgetButton = addButton(new SccButton(tr("scc_processing.gui.forget"), () -> {
            if (selectedRecipe() != null) {
                sendAction(ProcessingActionMessage.REMOVE_RECIPE, selectedSlot, 0, 0);
            }
        }).bounds(guiLeft + 114, guiTop + 84, 54, 14));

        autoPullButton = addButton(
            new SccButton(
                tr("scc_processing.gui.auto_pull"),
                () -> { sendAction(ProcessingActionMessage.TOGGLE_AUTO_PULL, 0, 0, 0); })
                    .bounds(guiLeft + 8, guiTop + 102, 38, 14));
        autoDrainButton = addButton(
            new SccButton(
                tr("scc_processing.gui.auto_drain"),
                () -> { sendAction(ProcessingActionMessage.TOGGLE_AUTO_DRAIN, 0, 0, 0); })
                    .bounds(guiLeft + 48, guiTop + 102, 38, 14));
        lockButton = addButton(
            new SccButton(
                tr("scc_processing.gui.lock"),
                () -> { sendAction(ProcessingActionMessage.CYCLE_LOCK, 0, 0, 0); })
                    .bounds(guiLeft + 88, guiTop + 102, 38, 14));
        reverseButton = addButton(
            new SccButton(
                tr("scc_processing.gui.reverse"),
                () -> { sendAction(ProcessingActionMessage.TOGGLE_REVERSE, 0, 0, 0); })
                    .bounds(guiLeft + 128, guiTop + 102, 40, 14));

        batchMinus = addButton(
            new SccButton("-", () -> sendAction(ProcessingActionMessage.ADJUST_BATCH, 0, 0, -1))
                .bounds(guiLeft + 8, guiTop + 121, 14, 14));
        batchPlus = addButton(
            new SccButton("+", () -> sendAction(ProcessingActionMessage.ADJUST_BATCH, 0, 0, 1))
                .bounds(guiLeft + 24, guiTop + 121, 14, 14));
        priorityMinus = addButton(
            new SccButton("-", () -> sendAction(ProcessingActionMessage.ADJUST_PRIORITY, 0, 0, -1))
                .bounds(guiLeft + 96, guiTop + 121, 14, 14));
        priorityPlus = addButton(
            new SccButton("+", () -> sendAction(ProcessingActionMessage.ADJUST_PRIORITY, 0, 0, 1))
                .bounds(guiLeft + 112, guiTop + 121, 14, 14));

        bookButton = addButton(
            new SccButton("", () -> sendAction(ProcessingActionMessage.TOGGLE_OWN_BOOK, 0, 0, 0)).icon("link")
                .bounds(guiLeft + 138, guiTop + 56, 16, 16));
        jeiButton = addButton(
            new SccButton("", () -> sendAction(ProcessingActionMessage.TOGGLE_ALSO_JEI, 0, 0, 0)).icon("eye")
                .bounds(guiLeft + 156, guiTop + 56, 16, 16));

        for (int k = 0; k < ROUTE_KINDS.length; k++) {
            final int kind = ROUTE_KINDS[k];
            for (int f = 0; f < SideModes.FACES; f++) {
                final int face = f;
                sideButtons[k][f] = addButton(new SccButton("", () -> {
                    ProcessingSettings shown = viewSettings();
                    sendAction(ProcessingActionMessage.SET_SIDE, kind, face, nextSideMode(shown, kind, face));
                }).bounds(guiLeft + 8 + f * 27, guiTop + (k == 0 ? 46 : 74), 25, 14));
            }
            cycleAllSides[k] = addButton(
                new SccButton(
                    tr("scc_processing.gui.routing.all_cycle"),
                    () -> { sendAction(ProcessingActionMessage.CYCLE_ALL_SIDES, kind, 0, 0); })
                        .bounds(guiLeft + 8, guiTop + 94, 48, 14));
            offAllSides[k] = addButton(
                new SccButton(
                    tr("scc_processing.gui.routing.all_off"),
                    () -> { sendAction(ProcessingActionMessage.SIDES_OFF, kind, 0, 0); })
                        .bounds(guiLeft + 60, guiTop + 94, 48, 14));
            autoAllSides[k] = addButton(
                new SccButton(
                    tr("scc_processing.gui.routing.all_auto"),
                    () -> { sendAction(ProcessingActionMessage.SIDES_AUTO, kind, 0, 0); })
                        .bounds(guiLeft + 112, guiTop + 94, 56, 14));
        }

        fuelItemButton = addButton(
            new SccButton(
                tr("scc_processing.gui.supply.fuel_item"),
                () -> { sendAction(ProcessingActionMessage.TOGGLE_FUEL_ITEM, 0, 0, 0); })
                    .bounds(guiLeft + 8, guiTop + 42, 112, 14));
        fuelFluidButton = addButton(
            new SccButton(
                tr("scc_processing.gui.supply.fuel_fluid"),
                () -> { sendAction(ProcessingActionMessage.TOGGLE_FUEL_FLUID, 0, 0, 0); })
                    .bounds(guiLeft + 8, guiTop + 62, 112, 14));
        fuelKeepMinus = addButton(
            new SccButton("-", () -> sendAction(ProcessingActionMessage.ADJUST_FUEL_KEEP, 0, 0, -1))
                .bounds(guiLeft + 136, guiTop + 82, 14, 14));
        fuelKeepPlus = addButton(
            new SccButton("+", () -> sendAction(ProcessingActionMessage.ADJUST_FUEL_KEEP, 0, 0, 1))
                .bounds(guiLeft + 152, guiTop + 82, 14, 14));
        fuelFluidKeepMinus = addButton(
            new SccButton("-", () -> sendAction(ProcessingActionMessage.ADJUST_FUEL_FLUID, 0, 0, -1))
                .bounds(guiLeft + 136, guiTop + 102, 14, 14));
        fuelFluidKeepPlus = addButton(
            new SccButton("+", () -> sendAction(ProcessingActionMessage.ADJUST_FUEL_FLUID, 0, 0, 1))
                .bounds(guiLeft + 152, guiTop + 102, 14, 14));
    }

    private static int nextSideMode(ProcessingSettings shown, int kind, int face) {
        SideModes sides = shown.sides();
        if (!sides.manual(kind)) {
            return SideModes.IN;
        }
        int current = sides.get(kind, face);
        switch (current) {
            case SideModes.IN:
                return SideModes.OUT;
            case SideModes.OUT:
                return SideModes.BOTH;
            case SideModes.BOTH:
                return kind == SideModes.ITEMS ? SideModes.FUEL : SideModes.OFF;
            case SideModes.FUEL:
                return SideModes.OFF;
            default:
                return SideModes.IN;
        }
    }

    private static String modeNameKey(int mode) {
        switch (mode) {
            case SideModes.IN:
                return "scc_processing.gui.routing.mode.in";
            case SideModes.OUT:
                return "scc_processing.gui.routing.mode.out";
            case SideModes.BOTH:
                return "scc_processing.gui.routing.mode.both";
            case SideModes.FUEL:
                return "scc_processing.gui.routing.mode.fuel";
            case SideModes.OFF:
                return "scc_processing.gui.routing.mode.off";
            default:
                return "scc_processing.gui.routing.mode.auto";
        }
    }

    private static String modeShortKey(int mode) {
        switch (mode) {
            case SideModes.IN:
                return "scc_processing.gui.routing.short.in";
            case SideModes.OUT:
                return "scc_processing.gui.routing.short.out";
            case SideModes.BOTH:
                return "scc_processing.gui.routing.short.both";
            case SideModes.FUEL:
                return "scc_processing.gui.routing.short.fuel";
            case SideModes.OFF:
                return "scc_processing.gui.routing.short.off";
            default:
                return "scc_processing.gui.routing.short.auto";
        }
    }

    private static String kindNameKey(int kind) {
        return kind == SideModes.ITEMS ? "scc_processing.gui.routing.items" : "scc_processing.gui.routing.fluids";
    }

    private boolean tabVisible(int index) {
        if (index == TAB_MAIN) {
            return true;
        }
        ProcessingSettings shown = viewSettings();
        if (index == TAB_ROUTING) {
            return ProcessingModules.isRegistered(ProcessingSettings.MODULE_ROUTING)
                && shown.hasModule(ProcessingSettings.MODULE_ROUTING);
        }
        if (index == TAB_SUPPLY) {
            return ProcessingModules.isRegistered(ProcessingSettings.MODULE_SUPPLY)
                && shown.hasModule(ProcessingSettings.MODULE_SUPPLY);
        }
        return index == TAB_PATTERN && ProcessingModules.isRegistered(ProcessingSettings.MODULE_PATTERN)
            && shown.hasModule(ProcessingSettings.MODULE_PATTERN);
    }

    private List<TabButton> visibleTabs() {
        List<TabButton> result = new ArrayList<TabButton>();
        for (TabButton each : tabButtons) {
            if (tabVisible(each.index)) {
                result.add(each);
            }
        }
        return result;
    }

    private int tabSlotX(int visibleIndex, int totalVisible) {
        int width = (IMAGE_W - 16 - (totalVisible - 1) * 2) / Math.max(1, totalVisible);
        return guiLeft + 8 + visibleIndex * (width + 2);
    }

    private int tabSlotWidth(int totalVisible) {
        return (IMAGE_W - 16 - (totalVisible - 1) * 2) / Math.max(1, totalVisible);
    }

    private int tabIndexAt(int mouseX, int mouseY) {
        List<TabButton> visible = visibleTabs();
        int width = tabSlotWidth(visible.size());
        int ly = mouseY - guiTop;
        if (ly < 18 || ly >= 32) {
            return -1;
        }
        for (int i = 0; i < visible.size(); i++) {
            int x = tabSlotX(i, visible.size());
            if (mouseX >= x && mouseX < x + width) {
                return visible.get(i).index;
            }
        }
        return -1;
    }

    private int recipeSlotAt(int mouseX, int mouseY) {
        int ox = guiLeft + RECIPE_X;
        int oy = guiTop + RECIPE_Y;
        int col = (mouseX - ox) / RECIPE_CELL;
        int row = (mouseY - oy) / RECIPE_CELL;
        if (tab != TAB_MAIN || mouseX < ox || mouseY < oy || col < 0 || col >= RECIPE_COLS || row < 0 || row > 0) {
            return -1;
        }
        int slot = page * RECIPE_COLS + col;
        return slot < slotsForTier() ? slot : -1;
    }

    private int moduleSlotAt(int mouseX, int mouseY) {
        if (tab != TAB_MAIN) {
            return -1;
        }
        int lx = mouseX - guiLeft;
        int ly = mouseY - guiTop;
        if (ly < 34 || ly >= 52) {
            return -1;
        }
        for (int i = 0; i < MODULE_BITS.length; i++) {
            if (!ProcessingModules.isRegistered(MODULE_BITS[i])) {
                continue;
            }
            int x = 118 + moduleSlotIndex(i) * 18;
            if (lx >= x && lx < x + 18) {
                return i;
            }
        }
        return -1;
    }

    private int moduleSlotIndex(int moduleIndex) {
        int index = 0;
        for (int i = 0; i < moduleIndex; i++) {
            if (ProcessingModules.isRegistered(MODULE_BITS[i])) {
                index++;
            }
        }
        return index;
    }

    private int patternRowAt(int mouseX, int mouseY) {
        if (tab != TAB_PATTERN) {
            return -1;
        }
        int lx = mouseX - guiLeft;
        int ly = mouseY - guiTop;
        if (lx < 8 || lx >= 128 || ly < 32 || ly >= 32 + PATTERN_ROWS * 20) {
            return -1;
        }
        return (ly - 32) / 20;
    }

    private int patternActionAt(int mouseX, int mouseY) {
        if (tab != TAB_PATTERN) {
            return -1;
        }
        int lx = mouseX - guiLeft;
        int ly = mouseY - guiTop;
        if (ly < 32 || ly >= 32 + PATTERN_ROWS * 20) {
            return -1;
        }
        int row = (ly - 32) / 20;
        if (row >= PATTERN_ROWS) {
            return -1;
        }
        if (lx >= 130 && lx < 146) {
            return row * 2;
        }
        if (lx >= 148 && lx < 164) {
            return row * 2 + 1;
        }
        if (lx >= 8 && lx < 104 && ly >= 104 && ly < 122) {
            return 100;
        }
        return -1;
    }

    private List<Integer> usedSlots() {
        List<Integer> result = new ArrayList<Integer>();
        RecipeBook book = recipes();
        if (book != null) {
            int limit = slotsForTier();
            for (int slot = 0; slot < limit; slot++) {
                if (book.get(slot) != null) {
                    result.add(Integer.valueOf(slot));
                }
            }
        }
        return result;
    }

    private int firstFreeSlot() {
        RecipeBook book = recipes();
        if (book == null) {
            return -1;
        }
        int limit = slotsForTier();
        for (int slot = 0; slot < limit; slot++) {
            if (book.get(slot) == null) {
                return slot;
            }
        }
        return -1;
    }

    private void openEditor(int slot) {
        if (slot < 0) {
            return;
        }
        selectedSlot = slot;
        CustomRecipeScreen.requestOpen(menu.x(), menu.y(), menu.z(), slot);
        sendAction(ProcessingActionMessage.OPEN_CUSTOM_EDITOR, slot, 0, 0);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 0) {
            int clickedTab = tabIndexAt(mouseX, mouseY);
            if (clickedTab >= 0) {
                tab = clickedTab;
                SccButton.clickSound();
                return;
            }
        }
        if (tab == TAB_MAIN && mouseButton == 0) {
            int module = moduleSlotAt(mouseX, mouseY);
            if (module >= 0) {
                handleModuleClick(module, mouseButton);
                return;
            }
            int slot = recipeSlotAt(mouseX, mouseY);
            if (slot >= 0) {
                RecipeBook book = recipes();
                if (book != null && book.get(slot) != null) {
                    selectedSlot = slot;
                    SccButton.clickSound();
                } else {
                    selectedSlot = -1;
                }
                return;
            }
        }
        if (tab == TAB_PATTERN && mouseButton == 0) {
            int action = patternActionAt(mouseX, mouseY);
            if (action == 100) {
                int free = firstFreeSlot();
                if (free >= 0) {
                    openEditor(free);
                }
                return;
            }
            if (action >= 0) {
                int row = action / 2;
                boolean delete = action % 2 == 1;
                List<Integer> used = usedSlots();
                int index = patternScroll + row;
                if (index >= 0 && index < used.size()) {
                    int slot = used.get(index)
                        .intValue();
                    if (delete) {
                        if (isShiftKeyDown()) {
                            sendAction(ProcessingActionMessage.REMOVE_RECIPE, slot, 0, 0);
                        }
                    } else {
                        openEditor(slot);
                    }
                }
                return;
            }
        }
        if (clickButtons(mouseX, mouseY, mouseButton)) {
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    private void handleModuleClick(int index, int button) {
        int bit = MODULE_BITS[index];
        ProcessingSettings shown = viewSettings();
        if (shown.hasModule(bit)) {
            sendAction(ProcessingActionMessage.REMOVE_MODULE, bit, 0, 0);
            return;
        }
        ItemStack carried = mc == null || mc.thePlayer == null ? null : mc.thePlayer.inventory.getItemStack();
        int carriedBit = ProcessingModules.bitOf(carried);
        if (carriedBit != 0) {
            if (carriedBit == bit) {
                sendAction(ProcessingActionMessage.INSTALL_MODULE, bit, 0, 0);
            }
            return;
        }
        // Without a carried module, let the server look in the player's inventory for this bit.
        sendAction(ProcessingActionMessage.INSTALL_MODULE, bit, 0, 0);
    }

    @Override
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && mc != null && tab == TAB_PATTERN) {
            int mouseX = Mouse.getEventX() * width / mc.displayWidth;
            int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            int lx = mouseX - guiLeft;
            int ly = mouseY - guiTop;
            if (lx >= 0 && lx < xSize && ly >= 20 && ly < 132) {
                List<Integer> used = usedSlots();
                int max = Math.max(0, used.size() - PATTERN_ROWS);
                if (wheel > 0 && patternScroll > 0) {
                    patternScroll--;
                } else if (wheel < 0 && patternScroll < max) {
                    patternScroll++;
                }
                return;
            }
        }
        super.handleMouseInput();
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        ProcessingSettings shown = viewSettings();
        int left = guiLeft;
        int top = guiTop;
        SccGui.panel(left, top, IMAGE_W, IMAGE_H, SccGui.BG);
        SccGui.header(left + 1, top + 1, IMAGE_W - 2, 14);
        drawTabs(left, top, shown);
        if (tab == TAB_MAIN) {
            SccGui.inset(left + 6, top + RECIPE_Y - 2, IMAGE_W - 12, RECIPE_CELL + 4);
            renderRecipes(left, top, mouseX, mouseY);
            renderModules(left, top, shown);
        } else if (tab == TAB_PATTERN) {
            renderPattern(left, top, shown, mouseX, mouseY);
        }
        SccGui.slotsAround(left + 8, top + ProcessingCalculatorMenu.INV_Y, 9, 3);
        SccGui.slotsAround(left + 8, top + ProcessingCalculatorMenu.HOTBAR_Y, 9, 1);
        updateButtons(shown);
    }

    private void drawTabs(int left, int top, ProcessingSettings shown) {
        String[] labels = { tr("scc_processing.tab.main"), tr("scc_processing.tab.routing"),
            tr("scc_processing.tab.supply"), tr("scc_processing.tab.pattern") };
        List<TabButton> visible = visibleTabs();
        int width = tabSlotWidth(visible.size());
        for (int i = 0; i < visible.size(); i++) {
            TabButton each = visible.get(i);
            int x = tabSlotX(i, visible.size());
            SccGui.tab(x, top + 18, width, 14, tab == each.index, false);
            SccGui.clippedText(
                fontRendererObj,
                labels[each.index],
                x + 3,
                top + 21,
                width - 6,
                tab == each.index ? SccGui.BTN_SEL_TEXT : SccGui.TEXT);
        }
    }

    private void renderRecipes(int left, int top, int mouseX, int mouseY) {
        RecipeBook book = recipes();
        RenderHelper.enableGUIStandardItemLighting();
        try {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            for (int col = 0; col < RECIPE_COLS; col++) {
                int slot = page * RECIPE_COLS + col;
                if (slot >= slotsForTier()) {
                    continue;
                }
                int x = left + RECIPE_X + col * RECIPE_CELL;
                int y = top + RECIPE_Y;
                SccGui.slot(x, y);
                if (selectedSlot == slot) {
                    SccGui.rect(x, y, x + 18, y + 1, SccGui.ACCENT);
                    SccGui.rect(x, y + 17, x + 18, y + 18, SccGui.ACCENT);
                    SccGui.rect(x, y, x + 1, y + 18, SccGui.ACCENT);
                    SccGui.rect(x + 17, y, x + 18, y + 18, SccGui.ACCENT);
                }
                TaughtRecipe recipe = book == null ? null : book.get(slot);
                if (recipe == null) {
                    continue;
                }
                ItemStack output = recipe.output()
                    .toStack(1);
                if (output != null && output.getItem() != null) {
                    itemRender
                        .renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), output, x + 1, y + 1);
                    if (recipe.outputCount() > 1) {
                        SccGui.count(fontRendererObj, x, y, Integer.toString(recipe.outputCount()), true);
                    }
                }
                if (!recipe.fluidIngredients()
                    .isEmpty()) {
                    SccGui.rect(x + 1, y + 15, x + 5, y + 17, SccGui.BADGE_FLUID);
                }
                if (!recipe.byproducts()
                    .isEmpty()) {
                    SccGui.rect(x + 13, y + 15, x + 17, y + 17, SccGui.BASE_COLOR);
                }
            }
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private void renderModules(int left, int top, ProcessingSettings shown) {
        String[] names = { tr("scc_processing.module.routing"), tr("scc_processing.module.supply"),
            tr("scc_processing.module.pattern") };
        RenderHelper.enableGUIStandardItemLighting();
        try {
            for (int i = 0; i < MODULE_BITS.length; i++) {
                int bit = MODULE_BITS[i];
                if (!ProcessingModules.isRegistered(bit)) {
                    continue;
                }
                int x = left + 118 + moduleSlotIndex(i) * 18;
                int y = top + 34;
                SccGui.slot(x, y);
                if (shown.hasModule(bit)) {
                    ItemStack icon = new ItemStack(ProcessingModules.item(bit), 1);
                    itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), icon, x + 1, y + 1);
                }
            }
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private void renderPattern(int left, int top, ProcessingSettings shown, int mouseX, int mouseY) {
        List<Integer> used = usedSlots();
        RecipeBook book = recipes();
        renderItemsHeader(left + 8, top + 36, book, used);
        RenderHelper.enableGUIStandardItemLighting();
        try {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            for (int row = 0; row < PATTERN_ROWS; row++) {
                int index = patternScroll + row;
                int y = top + 40 + row * 20;
                SccGui.inset(left + 8, y, 120, 18);
                if (index >= used.size()) {
                    continue;
                }
                int slot = used.get(index)
                    .intValue();
                TaughtRecipe recipe = book == null ? null : book.get(slot);
                if (recipe == null) {
                    continue;
                }
                int iconX = left + 10;
                int count = 0;
                for (int i = 0; i < Math.min(
                    3,
                    recipe.ingredients()
                        .size()); i++) {
                    ItemStack stack = recipe.ingredients()
                        .get(i)
                        .item()
                        .toStack(1);
                    if (stack != null) {
                        itemRender
                            .renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, iconX, y + 1);
                    }
                    iconX += 17;
                    count++;
                }
                ItemStack out = recipe.output()
                    .toStack(1);
                if (out != null && out.getItem() != null) {
                    itemRender
                        .renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), out, left + 88, y + 1);
                }
                // Edit and delete glyphs on the right of each row.
                SccGui.inset(left + 130, y + 1, 16, 16);
                SccGui.glyph("category", left + 132, y + 3, 12, 12, SccGui.ACCENT);
                SccGui.inset(left + 148, y + 1, 16, 16);
                SccGui.rect(left + 152, y + 5, left + 160, y + 6, SccGui.BAD);
                SccGui.rect(left + 152, y + 9, left + 160, y + 10, SccGui.BAD);
            }
            SccGui.inset(left + 8, top + 104, 96, 18);
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private void renderItemsHeader(int x, int y, RecipeBook book, List<Integer> used) {
        // Header text is drawn in the foreground layer; kept as a hook so both layers stay in sync.
        if (book == null) {
            return;
        }
    }

    private void updateButtons(ProcessingSettings shown) {
        boolean hasSettings = settings() != null;
        boolean working = working();
        boolean hasRecipe = selectedRecipe() != null;
        boolean main = tab == TAB_MAIN;

        for (SccButton button : new SccButton[] { prevPage, nextPage, startButton, cancelButton, forgetButton,
            autoPullButton, autoDrainButton, lockButton, reverseButton, batchMinus, batchPlus, priorityMinus,
            priorityPlus }) {
            if (button != null) {
                button.hidden(!main);
            }
        }
        bookButton.hidden(tab != TAB_PATTERN);
        jeiButton.hidden(tab != TAB_PATTERN);

        boolean routingTab = tab == TAB_ROUTING;
        boolean supplyTab = tab == TAB_SUPPLY;
        for (int k = 0; k < ROUTE_KINDS.length; k++) {
            int kind = ROUTE_KINDS[k];
            boolean auto = !shown.sides()
                .manual(kind);
            for (int f = 0; f < SideModes.FACES; f++) {
                SccButton button = sideButtons[k][f];
                if (button == null) {
                    continue;
                }
                button.hidden(!routingTab);
                int mode = auto ? SideModes.AUTO
                    : shown.sides()
                        .get(kind, f);
                button.selected(mode == SideModes.IN || mode == SideModes.BOTH || mode == SideModes.FUEL);
                button.describe(
                    tr("scc_processing.gui.routing.side", tr(FACE_KEYS[f])),
                    tr(modeNameKey(mode)) + " - " + tr(kindNameKey(kind)),
                    tr("scc_processing.gui.routing.side.tip"));
            }
            if (cycleAllSides[k] != null) {
                cycleAllSides[k].hidden(!routingTab);
                cycleAllSides[k].describe(
                    tr("scc_processing.gui.routing.all_cycle"),
                    tr(kindNameKey(kind)),
                    tr("scc_processing.gui.routing.all_cycle.tip"));
            }
            if (offAllSides[k] != null) {
                offAllSides[k].hidden(!routingTab);
                offAllSides[k].describe(
                    tr("scc_processing.gui.routing.all_off"),
                    tr(kindNameKey(kind)),
                    tr("scc_processing.gui.routing.all_off.tip"));
            }
            if (autoAllSides[k] != null) {
                autoAllSides[k].hidden(!routingTab);
                autoAllSides[k].describe(
                    tr("scc_processing.gui.routing.all_auto"),
                    tr(kindNameKey(kind)),
                    tr("scc_processing.gui.routing.all_auto.tip"));
            }
        }

        if (fuelItemButton != null) {
            fuelItemButton.hidden(!supplyTab);
            fuelItemButton.selected(shown.fuelItem());
            fuelItemButton.describe(
                tr("scc_processing.gui.supply.fuel_item"),
                tr(shown.fuelItem() ? "scc_processing.gui.on" : "scc_processing.gui.off"),
                tr("scc_processing.gui.supply.fuel_item.tip"));
            fuelFluidButton.hidden(!supplyTab);
            fuelFluidButton.selected(shown.fuelFluid());
            fuelFluidButton.describe(
                tr("scc_processing.gui.supply.fuel_fluid"),
                tr(shown.fuelFluid() ? "scc_processing.gui.on" : "scc_processing.gui.off"),
                tr("scc_processing.gui.supply.fuel_fluid.tip"));
            fuelKeepMinus.hidden(!supplyTab);
            fuelKeepMinus.active(hasSettings && shown.fuelKeep() > ProcessingSettings.FUEL_KEEP_MIN);
            fuelKeepMinus.describe(
                tr("scc_processing.gui.supply.fuel_keep", Integer.valueOf(shown.fuelKeep())),
                null,
                tr("scc_processing.gui.supply.fuel_keep.tip"));
            fuelKeepPlus.hidden(!supplyTab);
            fuelKeepPlus.active(hasSettings && shown.fuelKeep() < ProcessingSettings.FUEL_KEEP_MAX);
            fuelKeepPlus.describe(
                tr("scc_processing.gui.supply.fuel_keep", Integer.valueOf(shown.fuelKeep())),
                null,
                tr("scc_processing.gui.supply.fuel_keep.tip"));
            fuelFluidKeepMinus.hidden(!supplyTab);
            fuelFluidKeepMinus.active(hasSettings && shown.fuelFluidKeep() > ProcessingSettings.FUEL_FLUID_KEEP_MIN);
            fuelFluidKeepMinus.describe(
                tr("scc_processing.gui.supply.fuel_fluid_keep", Integer.valueOf(shown.fuelFluidKeep())),
                null,
                tr("scc_processing.gui.supply.fuel_fluid_keep.tip"));
            fuelFluidKeepPlus.hidden(!supplyTab);
            fuelFluidKeepPlus.active(hasSettings && shown.fuelFluidKeep() < ProcessingSettings.FUEL_FLUID_KEEP_MAX);
            fuelFluidKeepPlus.describe(
                tr("scc_processing.gui.supply.fuel_fluid_keep", Integer.valueOf(shown.fuelFluidKeep())),
                null,
                tr("scc_processing.gui.supply.fuel_fluid_keep.tip"));
        }

        startButton.active(hasRecipe && !working && hasSettings);
        cancelButton.active(working);
        forgetButton.active(hasRecipe && hasSettings);
        autoPullButton.active(hasSettings);
        autoPullButton.selected(shown.autoPull());
        autoPullButton.describe(
            tr("scc_processing.gui.auto_pull"),
            tr(shown.autoPull() ? "scc_processing.gui.on" : "scc_processing.gui.off"),
            tr("scc_processing.gui.auto_pull.tip"));
        autoDrainButton.active(hasSettings);
        autoDrainButton.selected(shown.autoDrain());
        autoDrainButton.describe(
            tr("scc_processing.gui.auto_drain"),
            tr(shown.autoDrain() ? "scc_processing.gui.on" : "scc_processing.gui.off"),
            tr("scc_processing.gui.auto_drain.tip"));
        lockButton.active(hasSettings);
        lockButton.describe(
            tr("scc_processing.gui.lock"),
            tr(
                "scc_processing.gui.lock." + shown.lockMode()
                    .id()),
            tr("scc_processing.gui.lock.tip"));
        reverseButton.active(hasSettings);
        reverseButton.selected(shown.reverseInsert());
        reverseButton.describe(
            tr("scc_processing.gui.reverse"),
            tr(shown.reverseInsert() ? "scc_processing.gui.on" : "scc_processing.gui.off"),
            tr("scc_processing.gui.reverse.tip"));
        batchMinus.active(hasSettings && shown.batchMultiplier() > ProcessingSettings.BATCH_MIN);
        batchPlus.active(hasSettings && shown.batchMultiplier() < ProcessingSettings.BATCH_MAX);
        batchMinus.describe(
            tr("scc_processing.gui.batch", Integer.valueOf(shown.batchMultiplier())),
            null,
            tr("scc_processing.gui.batch.tip"));
        batchPlus.describe(
            tr("scc_processing.gui.batch", Integer.valueOf(shown.batchMultiplier())),
            null,
            tr("scc_processing.gui.batch.tip"));
        priorityMinus.active(hasSettings && shown.priority() > ProcessingSettings.PRIORITY_MIN);
        priorityPlus.active(hasSettings && shown.priority() < ProcessingSettings.PRIORITY_MAX);
        priorityMinus.describe(
            tr("scc_processing.gui.priority", Integer.valueOf(shown.priority())),
            null,
            tr("scc_processing.gui.priority.tip"));
        priorityPlus.describe(
            tr("scc_processing.gui.priority", Integer.valueOf(shown.priority())),
            null,
            tr("scc_processing.gui.priority.tip"));
        prevPage.active(page > 0);
        nextPage.active(page + 1 < pageCount());
        prevPage.describe(tr("scc_processing.gui.prev"), null, null);
        nextPage.describe(tr("scc_processing.gui.next"), null, null);

        bookButton.icon("link");
        bookButton.describe(
            tr("scc_processing.gui.custom.book"),
            tr(shown.ownBook() ? "scc_processing.gui.custom.book.own" : "scc_processing.gui.custom.book.shared"),
            tr("scc_processing.gui.custom.book.tip"));
        jeiButton.icon("eye", shown.alsoJei());
        jeiButton.describe(
            tr("scc_processing.gui.custom.jei"),
            tr(shown.alsoJei() ? "scc_processing.gui.custom.jei.on" : "scc_processing.gui.custom.jei.off"),
            tr("scc_processing.gui.custom.jei.tip"));
    }

    private static String statusKey(String status) {
        if (status == null || status.isEmpty()) {
            return "scc_processing.state.idle";
        }
        return "scc_processing.state." + status.toLowerCase(Locale.ROOT);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        super.drawGuiContainerForegroundLayer(mouseX, mouseY);
        ProcessingSettings shown = viewSettings();
        if (tab == TAB_MAIN) {
            String machine = machineName();
            String machineText = machine.isEmpty() ? tr("scc_processing.gui.nomachine")
                : tr("scc_processing.gui.machine", machine);
            SccGui.clippedText(fontRendererObj, machineText, 8, 36, 102, SccGui.TEXT);

            String status = statusName();
            String statusText = tr(statusKey(status));
            int statusColor = working() ? SccGui.GOOD : SccGui.MUTED;
            SccGui.clippedText(fontRendererObj, statusText, 36, 48, 70, statusColor);
            String pageText = tr("scc_processing.gui.page", Integer.valueOf(page + 1), Integer.valueOf(pageCount()));
            SccGui.clippedText(fontRendererObj, pageText, 124, 48, IMAGE_W - 132, SccGui.MUTED);

            long target = target();
            long delivered = delivered();
            String message = message();
            boolean failed = status.startsWith("FAILED") || status.equals("STORAGE_FULL");
            if (!message.isEmpty() && failed) {
                SccGui.clippedText(fontRendererObj, message, 8, 138, IMAGE_W - 16, SccGui.BAD);
            } else if (working() || status.equals("DONE") || failed) {
                String progress = tr("scc_processing.gui.progress", Long.valueOf(delivered), Long.valueOf(target));
                SccGui.clippedText(fontRendererObj, progress, 8, 138, 164, SccGui.ACCENT);
            }
            String batch = tr("scc_processing.gui.batch", Integer.valueOf(shown.batchMultiplier()));
            fontRendererObj.drawString(batch, 42, 124, SccGui.TEXT, false);
            String priority = tr("scc_processing.gui.priority", Integer.valueOf(shown.priority()));
            fontRendererObj.drawString(priority, 128, 124, SccGui.TEXT, false);
            SccGui.clippedText(fontRendererObj, tr("scc_processing.gui.modules"), 8, 138, 100, SccGui.MUTED);
            return;
        }
        if (tab == TAB_PATTERN) {
            RecipeBook book = recipes();
            int used = book == null ? 0 : book.count(tier());
            SccGui.clippedText(
                fontRendererObj,
                tr("scc_processing.gui.proc.recipes.title", Integer.valueOf(used), Integer.valueOf(slotsForTier())),
                8,
                26,
                IMAGE_W - 16,
                SccGui.ACCENT);
            if (used == 0) {
                SccGui.clippedText(
                    fontRendererObj,
                    tr("scc_processing.gui.proc.recipes.none"),
                    8,
                    48,
                    IMAGE_W - 16,
                    SccGui.MUTED);
            } else {
                List<Integer> usedSlots = usedSlots();
                for (int row = 0; row < PATTERN_ROWS; row++) {
                    int index = patternScroll + row;
                    if (index >= usedSlots.size()) {
                        break;
                    }
                    TaughtRecipe recipe = book == null ? null
                        : book.get(
                            usedSlots.get(index)
                                .intValue());
                    if (recipe == null) {
                        continue;
                    }
                    int y = 40 + row * 20;
                    SccGui.clippedText(
                        fontRendererObj,
                        Integer.toString(recipe.outputCount()),
                        12,
                        y + 5,
                        14,
                        SccGui.COUNT_TEXT);
                    if (recipe.ingredients()
                        .size() > 3) {
                        String more = "+" + (recipe.ingredients()
                            .size() - 3);
                        fontRendererObj.drawString(more, 61, y + 5, SccGui.MUTED, false);
                    }
                }
            }
            String newRecipe = tr("scc_processing.gui.custom.new");
            boolean full = used >= slotsForTier();
            SccGui.clippedText(
                fontRendererObj,
                newRecipe,
                (IMAGE_W - fontRendererObj.getStringWidth(newRecipe)) / 2 - 12,
                106,
                86,
                full ? SccGui.MUTED : SccGui.TEXT);
        } else if (tab == TAB_ROUTING) {
            drawRoutingTab(shown);
        } else if (tab == TAB_SUPPLY) {
            drawSupplyTab(shown);
        }
    }

    private void drawRoutingTab(ProcessingSettings shown) {
        SccGui.clippedText(fontRendererObj, tr("scc_processing.gui.routing.title"), 8, 26, IMAGE_W - 16, SccGui.ACCENT);
        for (int k = 0; k < ROUTE_KINDS.length; k++) {
            int kind = ROUTE_KINDS[k];
            int labelY = k == 0 ? 36 : 64;
            int buttonY = k == 0 ? 46 : 74;
            SccGui.clippedText(fontRendererObj, tr(kindNameKey(kind)), 8, labelY, IMAGE_W - 16, SccGui.TEXT);
            boolean auto = !shown.sides()
                .manual(kind);
            for (int f = 0; f < SideModes.FACES; f++) {
                int mode = auto ? SideModes.AUTO
                    : shown.sides()
                        .get(kind, f);
                String label = tr(modeShortKey(mode));
                int x = 8 + f * 27 + (25 - fontRendererObj.getStringWidth(label)) / 2;
                int color = mode == SideModes.AUTO || mode == SideModes.OFF ? SccGui.MUTED : SccGui.TEXT;
                fontRendererObj.drawString(label, x, buttonY + 3, color, false);
            }
        }
        drawWrappedText(tr("scc_processing.gui.routing.hint"), 8, 114, IMAGE_W - 16, 146, SccGui.MUTED);
    }

    private void drawSupplyTab(ProcessingSettings shown) {
        SccGui.clippedText(fontRendererObj, tr("scc_processing.gui.supply.title"), 8, 26, IMAGE_W - 16, SccGui.ACCENT);
        fontRendererObj.drawString(
            tr(shown.fuelItem() ? "scc_processing.gui.on" : "scc_processing.gui.off"),
            124,
            45,
            shown.fuelItem() ? SccGui.GOOD : SccGui.MUTED,
            false);
        fontRendererObj.drawString(
            tr(shown.fuelFluid() ? "scc_processing.gui.on" : "scc_processing.gui.off"),
            124,
            65,
            shown.fuelFluid() ? SccGui.GOOD : SccGui.MUTED,
            false);
        SccGui.clippedText(
            fontRendererObj,
            tr("scc_processing.gui.supply.fuel_keep", Integer.valueOf(shown.fuelKeep())),
            8,
            85,
            126,
            SccGui.TEXT);
        SccGui.clippedText(
            fontRendererObj,
            tr("scc_processing.gui.supply.fuel_fluid_keep", Integer.valueOf(shown.fuelFluidKeep())),
            8,
            105,
            126,
            SccGui.TEXT);
        String hint = tr("scc_processing.gui.supply.hint") + " " + tr("scc_processing.gui.supply.fluid_hint");
        drawWrappedText(hint, 8, 121, IMAGE_W - 16, 146, SccGui.MUTED);
    }

    private void drawWrappedText(String text, int x, int y, int width, int maxY, int color) {
        int lineY = y;
        for (String line : fontRendererObj.listFormattedStringToWidth(text, width)) {
            if (lineY + 8 > maxY) {
                break;
            }
            fontRendererObj.drawString(line, x, lineY, color, false);
            lineY += 9;
        }
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        if (!modalOpen()) {
            if (tab == TAB_MAIN) {
                String status = statusName();
                String msg = message();
                boolean failed = status.startsWith("FAILED") || status.equals("STORAGE_FULL");
                if (failed && !msg.isEmpty()
                    && mouseX >= guiLeft + 8
                    && mouseX < guiLeft + IMAGE_W - 8
                    && mouseY >= guiTop + 134
                    && mouseY < guiTop + 146) {
                    drawTooltip(java.util.Collections.singletonList("\u00a7c" + msg), mouseX, mouseY);
                    return;
                }
            }
            int hoveredTab = tabIndexAt(mouseX, mouseY);
            if (hoveredTab >= 0) {
                drawTooltip(
                    java.util.Collections.singletonList(
                        "\u00a7f" + tr(
                            hoveredTab == TAB_MAIN ? "scc_processing.tab.main"
                                : hoveredTab == TAB_ROUTING ? "scc_processing.tab.routing"
                                    : hoveredTab == TAB_SUPPLY ? "scc_processing.tab.supply"
                                        : "scc_processing.tab.pattern")),
                    mouseX,
                    mouseY);
                return;
            }
            if (tab == TAB_PATTERN) {
                for (int row = 0; row < PATTERN_ROWS; row++) {
                    int index = patternScroll + row;
                    int ly = mouseY - guiTop;
                    int rowY = topPos() + 32 + row * 20;
                    if (mouseY >= rowY && mouseY < rowY + 20 && mouseX >= guiLeft && mouseX < guiLeft + IMAGE_W) {
                        List<String> lines = new ArrayList<String>();
                        if (mouseX >= guiLeft + 130 && mouseX < guiLeft + 146) {
                            lines.add("\u00a7f" + tr("scc_processing.gui.proc.recipes.edit"));
                        } else if (mouseX >= guiLeft + 148 && mouseX < guiLeft + 164) {
                            lines.add("\u00a7f" + tr("scc_processing.gui.proc.recipes.delete"));
                            lines.add("\u00a77" + tr("scc_processing.gui.proc.recipes.delete.tip"));
                        } else {
                            List<Integer> used = usedSlots();
                            if (index < used.size()) {
                                RecipeBook book = recipes();
                                TaughtRecipe recipe = book == null ? null
                                    : book.get(
                                        used.get(index)
                                            .intValue());
                                if (recipe != null) {
                                    ItemStack out = recipe.output()
                                        .toStack(1);
                                    lines.add(
                                        "\u00a7f" + (out == null ? recipe.output()
                                            .toString() : out.getDisplayName()));
                                    lines.add(
                                        "\u00a77" + tr(
                                            "scc_processing.gui.proc.recipes.tip",
                                            Integer.valueOf(recipe.outputCount())));
                                }
                            }
                        }
                        if (!lines.isEmpty()) {
                            drawTooltip(lines, mouseX, mouseY);
                            return;
                        }
                    }
                }
                if (mouseY >= guiTop + 104 && mouseY < guiTop + 122
                    && mouseX >= guiLeft + 8
                    && mouseX < guiLeft + 104) {
                    boolean full = usedSlots().size() >= slotsForTier();
                    drawTooltip(
                        java.util.Collections.singletonList(
                            full ? "\u00a77"
                                + tr("scc_processing.gui.proc.recipes.full", Integer.valueOf(slotsForTier()))
                                : "\u00a77" + tr("scc_processing.gui.proc.recipes.new.tip")),
                        mouseX,
                        mouseY);
                    return;
                }
            }
            if (tab == TAB_MAIN) {
                int module = moduleSlotAt(mouseX, mouseY);
                if (module >= 0) {
                    int bit = MODULE_BITS[module];
                    drawTooltip(
                        java.util.Collections.singletonList(
                            "\u00a7f" + tr(
                                bit == ProcessingSettings.MODULE_ROUTING ? "scc_processing.module.routing"
                                    : bit == ProcessingSettings.MODULE_SUPPLY ? "scc_processing.module.supply"
                                        : "scc_processing.module.pattern")),
                        mouseX,
                        mouseY);
                    return;
                }
            }
            if (drawButtonTooltip(mouseX, mouseY)) {
                return;
            }
            if (drawRailTooltip(mouseX, mouseY)) {
                return;
            }
        }
        int slot = recipeSlotAt(mouseX, mouseY);
        if (slot >= 0) {
            RecipeBook book = recipes();
            TaughtRecipe recipe = book == null ? null : book.get(slot);
            if (recipe != null) {
                List<String> lines = new ArrayList<String>();
                ItemStack output = recipe.output()
                    .toStack(1);
                lines.add(
                    "\u00a7f" + (output == null ? recipe.output()
                        .toString() : output.getDisplayName()));
                lines.add("\u00a77" + tr("scc_processing.gui.tooltip_slot", Integer.valueOf(slot + 1)));
                lines.add("\u00a77" + tr("scc_processing.gui.tooltip_recipe", recipe.id()));
                lines.add("\u00a77" + tr("scc_processing.gui.tooltip_machine", recipe.machineType()));
                if (!recipe.fluidIngredients()
                    .isEmpty()) {
                    lines.add(
                        "\u00a79" + tr(
                            "scc_processing.gui.tooltip_fluids",
                            Integer.valueOf(
                                recipe.fluidIngredients()
                                    .size())));
                }
                if (!recipe.fluidOutputs()
                    .isEmpty()) {
                    lines.add(
                        "\u00a79" + tr(
                            "scc_processing.gui.tooltip_fluid_outputs",
                            Integer.valueOf(
                                recipe.fluidOutputs()
                                    .size())));
                }
                if (!recipe.byproducts()
                    .isEmpty()) {
                    lines.add(
                        "\u00a76" + tr(
                            "scc_processing.gui.tooltip_byproducts",
                            Integer.valueOf(
                                recipe.byproducts()
                                    .size())));
                }
                if (recipe.selfConsuming()) {
                    lines
                        .add("\u00a76" + tr("scc_processing.gui.self_consuming", Long.valueOf(recipe.netGainPerRun())));
                }
                drawTooltip(lines, mouseX, mouseY);
            }
        }
    }

    private int topPos() {
        return guiTop;
    }
}
