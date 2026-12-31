/*
 * Processing Calculator window, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/ProcessorConfigScreen.java and SccContainerScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.lang.Localized;
import io.github.miguelsilvaporto.sccport.logic.client.LogicItemPickerScreen;
import io.github.miguelsilvaporto.sccport.processing.ProcessingActionMessage;
import io.github.miguelsilvaporto.sccport.processing.ProcessingCalculatorLayout;
import io.github.miguelsilvaporto.sccport.processing.ProcessingCalculatorMenu;
import io.github.miguelsilvaporto.sccport.processing.ProcessingClientState;
import io.github.miguelsilvaporto.sccport.processing.ProcessingDilation;
import io.github.miguelsilvaporto.sccport.processing.ProcessingModules;
import io.github.miguelsilvaporto.sccport.processing.ProcessingNetwork;
import io.github.miguelsilvaporto.sccport.processing.ProcessingSettings;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTime;
import io.github.miguelsilvaporto.sccport.processing.RecipeBook;
import io.github.miguelsilvaporto.sccport.processing.RecipeNbt;
import io.github.miguelsilvaporto.sccport.processing.TableStation;
import io.github.miguelsilvaporto.sccport.processing.TaughtRecipe;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.TierUpgrades;
import io.github.miguelsilvaporto.sccport.transfer.SideModes;

@SideOnly(Side.CLIENT)
public final class ProcessingCalculatorScreen extends SccContainerScreen<ProcessingCalculatorMenu> {

    private static final int IMAGE_W = ProcessingCalculatorLayout.WIDTH;
    private static final int IMAGE_H = ProcessingCalculatorLayout.HEIGHT;
    private static final int RECIPE_X = ProcessingCalculatorLayout.RECIPE_X;
    private static final int RECIPE_Y = ProcessingCalculatorLayout.RECIPE_Y;
    private static final int RECIPE_CELL = ProcessingCalculatorLayout.RECIPE_CELL;
    private static final int RECIPE_COLS = ProcessingCalculatorLayout.RECIPE_COLS;
    private static final int TAB_MAIN = 0;
    private static final int TAB_ROUTING = 1;
    private static final int TAB_SUPPLY = 2;
    private static final int TAB_PATTERN = 3;
    private static final int TAB_INFO = 4;
    private static final int PATTERN_ROWS = 3;
    private static final int MODULE_BITS[] = { ProcessingModules.ROUTING, ProcessingModules.SUPPLY,
        ProcessingModules.PATTERN };
    private static final int INFO_ROWS = 7;

    private final ProcessingCalculatorMenu menu;
    private final ProcessingSettings fallback = new ProcessingSettings();
    private int page;
    private int selectedSlot = -1;
    private int tab = TAB_MAIN;
    private int patternScroll;
    private int infoScroll;

    private SccButton prevPage;
    private SccButton nextPage;
    private SccButton startButton;
    private SccButton cancelButton;
    private SccButton forgetButton;
    private SccButton autoPullButton;
    private SccButton autoDrainButton;
    private SccButton lockButton;
    private SccButton reverseButton;
    private SccButton repeatButton;
    private SccButton batchMinus;
    private SccButton batchPlus;
    private SccButton priorityMinus;
    private SccButton priorityPlus;
    private SccButton jeiButton;
    private SccButton detectButton;
    private SccButton manualButton;
    private SccButton dilationButton;
    private SccButton stationItemButton;
    private SccButton stationExtraButton;
    private SccButton stationMinusButton;
    private SccButton stationPlusButton;
    private SccButton stationSlotButton;
    private SccButton overviewButton;
    private static final int[] ROUTE_KINDS = { SideModes.ITEMS, SideModes.FLUIDS };
    private static final String[] FACE_KEYS = { "scc_processing.face.down", "scc_processing.face.up",
        "scc_processing.face.north", "scc_processing.face.south", "scc_processing.face.west",
        "scc_processing.face.east" };
    private final SccButton[][] sideButtons = new SccButton[ROUTE_KINDS.length][SideModes.FACES];
    private final SccButton[] cycleAllSides = new SccButton[ROUTE_KINDS.length];
    private final SccButton[] offAllSides = new SccButton[ROUTE_KINDS.length];
    private final SccButton[] autoAllSides = new SccButton[ROUTE_KINDS.length];
    private SccButton fuelButton;
    private SccButton fuelMinus;
    private SccButton fuelPlus;
    private SccButton energyButton;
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

    private int stationKind() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.stationKind();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null ? TableStation.NONE : tile.stationKind();
    }

    private TableStation stationConfig() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.station();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null ? new TableStation() : tile.station();
    }

    private int dilationStep() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.dilation();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null ? 0 : tile.dilation();
    }

    private boolean chrononStarved() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.chrononStarved();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile != null && tile.chrononStarved();
    }

    private int chrononCost() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.chrononCost();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null ? 0 : tile.shownChrononCost();
    }

    private String manualMachine() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.manualMachine();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null || tile.manualMachine() == null ? "" : tile.manualMachine();
    }

    private String manualCategory() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.manualCategory();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null || tile.manualCategory() == null ? "" : tile.manualCategory();
    }

    private boolean manualPick() {
        return !manualMachine().isEmpty() || !manualCategory().isEmpty();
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
            return Localized.translate(state.message() == null ? "" : state.message());
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null ? ""
            : Localized.translate(
                tile.engine()
                    .message());
    }

    private long etaTicks() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.etaTicks();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null ? -1L : tile.externalEtaTicks();
    }

    private int stepMachines() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.stepMachines();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null ? 0 : tile.externalStepMachines();
    }

    private String machineLines() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.machineLines();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null ? "" : tile.externalMachineLines();
    }

    private List<String> jobDetailLines() {
        List<String> lines = new ArrayList<String>();
        long eta = etaTicks();
        int machines = stepMachines();
        if (eta >= 0L) {
            lines.add(tr("scc_processing.gui.eta", ProcessingTime.formatTicks(eta)));
        }
        if (machines > 0) {
            lines.add(tr("scc_processing.gui.step_machines", Integer.valueOf(machines)));
        }
        String raw = machineLines();
        int shown = 0;
        if (raw != null && !raw.isEmpty()) {
            for (String row : raw.split("\n")) {
                String[] parts = row.split("\\t");
                if (parts.length < 4 || shown >= 4) {
                    continue;
                }
                try {
                    int x = Integer.parseInt(parts[1]);
                    int y = Integer.parseInt(parts[2]);
                    int z = Integer.parseInt(parts[3]);
                    String name = parts[0] == null || parts[0].isEmpty() ? "" : blockDisplayName(parts[0]);
                    lines.add(
                        tr(
                            "scc_processing.gui.step_machine",
                            name,
                            Integer.valueOf(x),
                            Integer.valueOf(y),
                            Integer.valueOf(z)));
                    shown++;
                } catch (NumberFormatException ignored) {
                    // ignore malformed remote line
                }
            }
        }
        if (machines > shown && shown > 0) {
            lines.add(tr("scc_processing.gui.step_more", Integer.valueOf(machines - shown)));
        }
        return lines;
    }

    private String machineName() {
        ProcessingClientState.Snapshot state = snapshot();
        String name = state == null ? "" : state.structureBlock();
        if (name == null || name.isEmpty() && state != null) {
            name = state.targetBlock();
        }
        if (name == null || name.isEmpty()) {
            TileEntityProcessingCalculator tile = clientTile();
            if (tile != null) {
                name = tile.targetBlockName();
            }
        }
        return blockDisplayName(name);
    }

    /** The server syncs the registry id; the window shows the block's own translated name. */
    private static String blockDisplayName(String id) {
        if (id == null || id.isEmpty()) {
            return "";
        }
        try {
            Object block = Block.blockRegistry.getObject(id);
            if (block instanceof Block) {
                String localized = ((Block) block).getLocalizedName();
                if (localized != null && !localized.isEmpty()) {
                    return localized;
                }
            }
            Object item = Item.itemRegistry.getObject(id);
            if (item instanceof Item) {
                return new ItemStack((Item) item, 1, 0).getDisplayName();
            }
        } catch (Throwable ignored) {
            // Fall back to the id when the block is not registered on this client.
        }
        return id;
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
        tabButtons.add(new TabButton(TAB_INFO, 0));
        if (tab != TAB_MAIN && !tabVisible(tab)) {
            tab = TAB_MAIN;
        }

        prevPage = addButton(new SccButton("<", () -> {
            if (page > 0) {
                page--;
            }
        }).tabStyle(true)
            .bounds(guiLeft + ProcessingCalculatorLayout.PREV_X, guiTop + ProcessingCalculatorLayout.PREV_Y, 12, 12));
        nextPage = addButton(new SccButton(">", () -> {
            if (page + 1 < pageCount()) {
                page++;
            }
        }).tabStyle(true)
            .bounds(guiLeft + ProcessingCalculatorLayout.NEXT_X, guiTop + ProcessingCalculatorLayout.PREV_Y, 12, 12));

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
        }).bounds(
            guiLeft + ProcessingCalculatorLayout.START_X,
            guiTop + ProcessingCalculatorLayout.ACTION_Y,
            ProcessingCalculatorLayout.START_W,
            ProcessingCalculatorLayout.ACTION_H));
        cancelButton = addButton(
            new SccButton(
                tr("scc_processing.gui.cancel"),
                () -> { sendAction(ProcessingActionMessage.CANCEL_TASK, 0, 0, 0); }).bounds(
                    guiLeft + ProcessingCalculatorLayout.CANCEL_X,
                    guiTop + ProcessingCalculatorLayout.ACTION_Y,
                    ProcessingCalculatorLayout.CANCEL_W,
                    ProcessingCalculatorLayout.ACTION_H));
        forgetButton = addButton(new SccButton(tr("scc_processing.gui.forget"), () -> {
            if (selectedRecipe() != null) {
                sendAction(ProcessingActionMessage.REMOVE_RECIPE, selectedSlot, 0, 0);
            }
        }).bounds(
            guiLeft + ProcessingCalculatorLayout.FORGET_X,
            guiTop + ProcessingCalculatorLayout.ACTION_Y,
            ProcessingCalculatorLayout.FORGET_W,
            ProcessingCalculatorLayout.ACTION_H));

        autoPullButton = addButton(
            new SccButton(
                tr("scc_processing.gui.auto_pull"),
                () -> { sendAction(ProcessingActionMessage.TOGGLE_AUTO_PULL, 0, 0, 0); }).bounds(
                    guiLeft + ProcessingCalculatorLayout.PULL_X,
                    guiTop + ProcessingCalculatorLayout.TOGGLE_Y,
                    ProcessingCalculatorLayout.PULL_W,
                    ProcessingCalculatorLayout.TOGGLE_H));
        autoDrainButton = addButton(
            new SccButton(
                tr("scc_processing.gui.auto_drain"),
                () -> { sendAction(ProcessingActionMessage.TOGGLE_AUTO_DRAIN, 0, 0, 0); }).bounds(
                    guiLeft + ProcessingCalculatorLayout.DRAIN_X,
                    guiTop + ProcessingCalculatorLayout.TOGGLE_Y,
                    ProcessingCalculatorLayout.DRAIN_W,
                    ProcessingCalculatorLayout.TOGGLE_H));
        lockButton = addButton(
            new SccButton(
                tr("scc_processing.gui.lock"),
                () -> { sendAction(ProcessingActionMessage.CYCLE_LOCK, 0, 0, 0); })
                    .icon(lockIcon(viewSettings().lockMode()))
                    .bounds(
                        guiLeft + ProcessingCalculatorLayout.LOCK_X,
                        guiTop + ProcessingCalculatorLayout.TOGGLE_Y,
                        ProcessingCalculatorLayout.LOCK_W,
                        ProcessingCalculatorLayout.TOGGLE_H));
        reverseButton = addButton(
            new SccButton(
                tr("scc_processing.gui.reverse"),
                () -> { sendAction(ProcessingActionMessage.TOGGLE_REVERSE, 0, 0, 0); }).bounds(
                    guiLeft + ProcessingCalculatorLayout.REVERSE_X,
                    guiTop + ProcessingCalculatorLayout.TOGGLE_Y,
                    ProcessingCalculatorLayout.REVERSE_W,
                    ProcessingCalculatorLayout.TOGGLE_H));
        repeatButton = addButton(
            new SccButton(
                tr("scc_processing.gui.repeat"),
                () -> { sendAction(ProcessingActionMessage.TOGGLE_REPEAT, 0, 0, 0); }).bounds(
                    guiLeft + ProcessingCalculatorLayout.REPEAT_X,
                    guiTop + ProcessingCalculatorLayout.TOGGLE_Y,
                    ProcessingCalculatorLayout.REPEAT_W,
                    ProcessingCalculatorLayout.TOGGLE_H));

        batchMinus = addButton(
            new SccButton("-", () -> sendAction(ProcessingActionMessage.ADJUST_BATCH, 0, 0, -1)).bounds(
                guiLeft + ProcessingCalculatorLayout.BATCH_MINUS_X,
                guiTop + ProcessingCalculatorLayout.CONTROL_Y,
                ProcessingCalculatorLayout.CONTROL_BTN,
                ProcessingCalculatorLayout.CONTROL_BTN));
        batchPlus = addButton(
            new SccButton("+", () -> sendAction(ProcessingActionMessage.ADJUST_BATCH, 0, 0, 1)).bounds(
                guiLeft + ProcessingCalculatorLayout.BATCH_PLUS_X,
                guiTop + ProcessingCalculatorLayout.CONTROL_Y,
                ProcessingCalculatorLayout.CONTROL_BTN,
                ProcessingCalculatorLayout.CONTROL_BTN));
        priorityMinus = addButton(
            new SccButton("-", () -> sendAction(ProcessingActionMessage.ADJUST_PRIORITY, 0, 0, -1)).bounds(
                guiLeft + ProcessingCalculatorLayout.PRIORITY_MINUS_X,
                guiTop + ProcessingCalculatorLayout.CONTROL_Y,
                ProcessingCalculatorLayout.CONTROL_BTN,
                ProcessingCalculatorLayout.CONTROL_BTN));
        priorityPlus = addButton(
            new SccButton("+", () -> sendAction(ProcessingActionMessage.ADJUST_PRIORITY, 0, 0, 1)).bounds(
                guiLeft + ProcessingCalculatorLayout.PRIORITY_PLUS_X,
                guiTop + ProcessingCalculatorLayout.CONTROL_Y,
                ProcessingCalculatorLayout.CONTROL_BTN,
                ProcessingCalculatorLayout.CONTROL_BTN));

        jeiButton = addButton(
            new SccButton("", () -> sendAction(ProcessingActionMessage.TOGGLE_ALSO_JEI, 0, 0, 0)).icon("eye")
                .bounds(guiLeft + 138, guiTop + 56, 16, 16));

        detectButton = addButton(
            new SccButton("", () -> sendAction(ProcessingActionMessage.DETECT_MACHINE, 0, 0, 0)).icon("search")
                .bounds(
                    guiLeft + ProcessingCalculatorLayout.DETECT_X,
                    guiTop + ProcessingCalculatorLayout.MACHINE_BTN_Y,
                    ProcessingCalculatorLayout.MACHINE_BTN,
                    ProcessingCalculatorLayout.MACHINE_BTN));
        manualButton = addButton(
            new SccButton("", () -> openMachinePicker()).icon("rename")
                .bounds(
                    guiLeft + ProcessingCalculatorLayout.MANUAL_X,
                    guiTop + ProcessingCalculatorLayout.MACHINE_BTN_Y,
                    ProcessingCalculatorLayout.MACHINE_BTN,
                    ProcessingCalculatorLayout.MACHINE_BTN));
        dilationButton = addButton(
            new SccButton("", () -> sendAction(ProcessingActionMessage.CYCLE_DILATION, 1, 0, 0)).bounds(
                guiLeft + ProcessingCalculatorLayout.DILATION_X,
                guiTop + ProcessingCalculatorLayout.DILATION_Y,
                ProcessingCalculatorLayout.DILATION_W,
                ProcessingCalculatorLayout.DILATION_H));
        stationItemButton = addButton(
            new SccButton("", () -> sendStationKey(0)).bounds(
                guiLeft + ProcessingCalculatorLayout.STATION_ITEM_X,
                guiTop + ProcessingCalculatorLayout.STATION_Y,
                ProcessingCalculatorLayout.STATION_ITEM_W,
                ProcessingCalculatorLayout.STATION_H));
        stationExtraButton = addButton(
            new SccButton("", () -> sendStationKey(1)).bounds(
                guiLeft + ProcessingCalculatorLayout.STATION_EXTRA_X,
                guiTop + ProcessingCalculatorLayout.STATION_Y,
                ProcessingCalculatorLayout.STATION_EXTRA_W,
                ProcessingCalculatorLayout.STATION_H));
        stationMinusButton = addButton(
            new SccButton("-", () -> sendStationAdjust(-1)).bounds(
                guiLeft + ProcessingCalculatorLayout.STATION_MINUS_X,
                guiTop + ProcessingCalculatorLayout.STATION_Y,
                ProcessingCalculatorLayout.STATION_MINUS_W,
                ProcessingCalculatorLayout.STATION_H));
        stationPlusButton = addButton(
            new SccButton("+", () -> sendStationAdjust(1)).bounds(
                guiLeft + ProcessingCalculatorLayout.STATION_PLUS_X,
                guiTop + ProcessingCalculatorLayout.STATION_Y,
                ProcessingCalculatorLayout.STATION_PLUS_W,
                ProcessingCalculatorLayout.STATION_H));
        stationSlotButton = addButton(
            new SccButton("", () -> sendAction(ProcessingActionMessage.STATION_CYCLE_SLOT, 0, 0, 0)).bounds(
                guiLeft + ProcessingCalculatorLayout.STATION_SLOT_X,
                guiTop + ProcessingCalculatorLayout.STATION_Y,
                ProcessingCalculatorLayout.STATION_SLOT_W,
                ProcessingCalculatorLayout.STATION_H));
        overviewButton = addButton(
            new SccButton("", () -> openMachineOverview()).icon("eye")
                .bounds(guiLeft + IMAGE_W - 24, guiTop + 33, 14, 14));

        for (int k = 0; k < ROUTE_KINDS.length; k++) {
            final int kind = ROUTE_KINDS[k];
            for (int f = 0; f < SideModes.FACES; f++) {
                final int face = f;
                sideButtons[k][f] = addButton(new SccButton("", () -> {
                    ProcessingSettings shown = viewSettings();
                    sendAction(ProcessingActionMessage.SET_SIDE, kind, face, nextSideMode(shown, kind, face));
                }).bounds(
                    guiLeft + 8 + f * 27,
                    guiTop + (k == 0 ? ProcessingCalculatorLayout.ROUTING_BUTTON_Y0
                        : ProcessingCalculatorLayout.ROUTING_BUTTON_Y1),
                    25,
                    14));
            }
            cycleAllSides[k] = addButton(
                new SccButton(
                    tr("scc_processing.gui.routing.all_cycle"),
                    () -> { sendAction(ProcessingActionMessage.CYCLE_ALL_SIDES, kind, 0, 0); }).bounds(
                        guiLeft + 8,
                        guiTop + (k == 0 ? ProcessingCalculatorLayout.ROUTING_TOGGLE_Y0
                            : ProcessingCalculatorLayout.ROUTING_TOGGLE_Y1),
                        52,
                        14));
            offAllSides[k] = addButton(
                new SccButton(
                    tr("scc_processing.gui.routing.all_off"),
                    () -> { sendAction(ProcessingActionMessage.SIDES_OFF, kind, 0, 0); }).bounds(
                        guiLeft + 62,
                        guiTop + (k == 0 ? ProcessingCalculatorLayout.ROUTING_TOGGLE_Y0
                            : ProcessingCalculatorLayout.ROUTING_TOGGLE_Y1),
                        52,
                        14));
            autoAllSides[k] = addButton(
                new SccButton(
                    tr("scc_processing.gui.routing.all_auto"),
                    () -> { sendAction(ProcessingActionMessage.SIDES_AUTO, kind, 0, 0); }).bounds(
                        guiLeft + 116,
                        guiTop + (k == 0 ? ProcessingCalculatorLayout.ROUTING_TOGGLE_Y0
                            : ProcessingCalculatorLayout.ROUTING_TOGGLE_Y1),
                        52,
                        14));
        }

        fuelButton = addButton(
            new SccButton(tr("scc_processing.gui.supply.fuel"), this::pickFuel).bounds(
                guiLeft + ProcessingCalculatorLayout.SUPPLY_FUEL_X,
                guiTop + ProcessingCalculatorLayout.SUPPLY_FUEL_Y,
                ProcessingCalculatorLayout.SUPPLY_FUEL_W,
                14));
        fuelMinus = addButton(
            new SccButton("-", () -> changeFuel(-1)).bounds(
                guiLeft + ProcessingCalculatorLayout.SUPPLY_MINUS_X,
                guiTop + ProcessingCalculatorLayout.SUPPLY_FUEL_Y,
                14,
                14));
        fuelPlus = addButton(
            new SccButton("+", () -> changeFuel(1)).bounds(
                guiLeft + ProcessingCalculatorLayout.SUPPLY_PLUS_X,
                guiTop + ProcessingCalculatorLayout.SUPPLY_FUEL_Y,
                14,
                14));
        energyButton = addButton(
            new SccButton(
                tr("scc_processing.gui.supply.fe"),
                () -> sendAction(ProcessingActionMessage.TOGGLE_FUEL_ENERGY, 0, 0, 0)).bounds(
                    guiLeft + 8,
                    guiTop + ProcessingCalculatorLayout.SUPPLY_FE_Y,
                    ProcessingCalculatorLayout.SUPPLY_FE_W,
                    14));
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
        if (index == TAB_MAIN || index == TAB_INFO) {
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
        return guiLeft + ProcessingCalculatorLayout.tabX(visibleIndex, totalVisible);
    }

    private int tabSlotWidth(int totalVisible) {
        return ProcessingCalculatorLayout.tabWidth(totalVisible);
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
        if (ly < ProcessingCalculatorLayout.MODULE_SLOT_Y || ly >= ProcessingCalculatorLayout.MODULE_SLOT_Y + 18) {
            return -1;
        }
        for (int i = 0; i < MODULE_BITS.length; i++) {
            if (!ProcessingModules.isRegistered(MODULE_BITS[i])) {
                continue;
            }
            int x = ProcessingCalculatorLayout.moduleSlotX(moduleSlotIndex(i));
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
        int top = ProcessingCalculatorLayout.PATTERN_ROW_Y;
        if (lx < 8 || lx >= 128 || ly < top || ly >= top + PATTERN_ROWS * ProcessingCalculatorLayout.PATTERN_ROW_STEP) {
            return -1;
        }
        return (ly - top) / ProcessingCalculatorLayout.PATTERN_ROW_STEP;
    }

    private int patternActionAt(int mouseX, int mouseY) {
        if (tab != TAB_PATTERN) {
            return -1;
        }
        int lx = mouseX - guiLeft;
        int ly = mouseY - guiTop;
        int top = ProcessingCalculatorLayout.PATTERN_ROW_Y;
        int step = ProcessingCalculatorLayout.PATTERN_ROW_STEP;
        if (ly >= top && ly < top + PATTERN_ROWS * step) {
            int row = (ly - top) / step;
            if (lx >= 130 && lx < 146) {
                return row * 2;
            }
            if (lx >= 148 && lx < 164) {
                return row * 2 + 1;
            }
        }
        if (lx >= ProcessingCalculatorLayout.PATTERN_NEW_X
            && lx < ProcessingCalculatorLayout.PATTERN_NEW_X + ProcessingCalculatorLayout.PATTERN_NEW_W
            && ly >= ProcessingCalculatorLayout.PATTERN_NEW_Y
            && ly < ProcessingCalculatorLayout.PATTERN_NEW_Y + ProcessingCalculatorLayout.PATTERN_NEW_H) {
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
        if (tab == TAB_MAIN && mouseButton == 1) {
            if (stationKind() != TableStation.NONE) {
                if (inside(
                    mouseX,
                    mouseY,
                    ProcessingCalculatorLayout.STATION_ITEM_X,
                    ProcessingCalculatorLayout.STATION_Y,
                    ProcessingCalculatorLayout.STATION_ITEM_W,
                    ProcessingCalculatorLayout.STATION_H)) {
                    clearStationKey(0);
                    return;
                }
                if (stationKind() == TableStation.ANVIL && inside(
                    mouseX,
                    mouseY,
                    ProcessingCalculatorLayout.STATION_EXTRA_X,
                    ProcessingCalculatorLayout.STATION_Y,
                    ProcessingCalculatorLayout.STATION_EXTRA_W,
                    ProcessingCalculatorLayout.STATION_H)) {
                    clearStationKey(1);
                    return;
                }
            }
            if (inside(
                mouseX,
                mouseY,
                ProcessingCalculatorLayout.DILATION_X,
                ProcessingCalculatorLayout.DILATION_Y,
                ProcessingCalculatorLayout.DILATION_W,
                ProcessingCalculatorLayout.DILATION_H)) {
                sendAction(ProcessingActionMessage.CYCLE_DILATION, -1, 0, 0);
                return;
            }
        }
        if (mouseButton == 0 && overFuelSlot(mouseX, mouseY)) {
            SccButton.clickSound();
            pickFuel();
            return;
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

    private void openMachineOverview() {
        if (mc == null) {
            return;
        }
        mc.displayGuiScreen(new MachineOverviewScreen(this, menu.x(), menu.y(), menu.z()));
    }

    private void openMachinePicker() {
        if (mc == null) {
            return;
        }
        mc.displayGuiScreen(
            new MachinePickerScreen(this, menu.x(), menu.y(), menu.z(), manualMachine(), manualCategory()));
    }

    private void sendStationKey(int field) {
        if (mc == null || mc.thePlayer == null) {
            return;
        }
        if (isShiftKeyDown()) {
            clearStationKey(field);
            return;
        }
        ItemStack carried = mc.thePlayer.inventory.getItemStack();
        if (carried == null || carried.getItem() == null || carried.stackSize <= 0) {
            mc.displayGuiScreen(new LogicItemPickerScreen(this, false, picked -> sendStationKey(field, picked.item())));
            return;
        }
        sendStationKey(field, ItemKey.of(carried));
    }

    private void sendStationKey(int field, ItemKey key) {
        if (key != null) {
            ProcessingNetwork
                .sendStationItem(menu.x(), menu.y(), menu.z(), field, RecipeNbt.writeKey(key), mc.thePlayer);
        }
    }

    private void sendStationAdjust(int direction) {
        int flags = (isShiftKeyDown() ? 1 : 0) | (isCtrlKeyDown() ? 2 : 0);
        sendAction(ProcessingActionMessage.STATION_ADJUST, direction, flags, 0);
    }

    private void clearStationKey(int field) {
        if (mc == null || mc.thePlayer == null) {
            return;
        }
        ProcessingNetwork.sendStationItem(menu.x(), menu.y(), menu.z(), field, null, mc.thePlayer);
    }

    private boolean inside(int mouseX, int mouseY, int x, int y, int w, int h) {
        return mouseX >= guiLeft + x && mouseX < guiLeft + x + w && mouseY >= guiTop + y && mouseY < guiTop + y + h;
    }

    private void handleModuleClick(int index, int button) {
        int bit = MODULE_BITS[index];
        ProcessingSettings shown = viewSettings();
        ItemStack carried = mc == null || mc.thePlayer == null ? null : mc.thePlayer.inventory.getItemStack();
        int carriedBit = ProcessingModules.bitOf(carried);
        if (carriedBit != 0) {
            // Every one of the slots takes the module in the hand; it finds its own place.
            if (!shown.hasModule(carriedBit)) {
                sendAction(ProcessingActionMessage.INSTALL_MODULE, carriedBit, 0, 0);
            }
            return;
        }
        if (shown.hasModule(bit)) {
            sendAction(ProcessingActionMessage.REMOVE_MODULE, bit, 0, 0);
            return;
        }
        // Without a carried module, let the server look in the player's inventory for this bit.
        sendAction(ProcessingActionMessage.INSTALL_MODULE, bit, 0, 0);
    }

    @Override
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && mc != null && tab == TAB_INFO) {
            int mouseX = Mouse.getEventX() * width / mc.displayWidth;
            int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            int lx = mouseX - guiLeft;
            int ly = mouseY - guiTop;
            if (lx >= 0 && lx < xSize && ly >= 32 && ly < ProcessingCalculatorMenu.INV_Y) {
                ProcessingClientState.Snapshot state = snapshot();
                int parts = state == null ? 0
                    : state.structureParts()
                        .size();
                int max = Math.max(0, parts - INFO_ROWS);
                if (wheel > 0 && infoScroll > 0) {
                    infoScroll--;
                } else if (wheel < 0 && infoScroll < max) {
                    infoScroll++;
                }
                return;
            }
        }
        if (wheel != 0 && mc != null && tab == TAB_PATTERN) {
            int mouseX = Mouse.getEventX() * width / mc.displayWidth;
            int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            int lx = mouseX - guiLeft;
            int ly = mouseY - guiTop;
            if (lx >= 0 && lx < xSize && ly >= 32 && ly < ProcessingCalculatorLayout.PATTERN_NEW_Y + 20) {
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
        if (tab == TAB_SUPPLY) {
            renderSupply(left, top);
        }
        if (tab == TAB_MAIN) {
            SccGui.inset(left + 6, top + RECIPE_Y - 2, IMAGE_W - 12, RECIPE_CELL + 4);
            renderRecipes(left, top, mouseX, mouseY);
            renderModules(left, top, shown);
        } else if (tab == TAB_PATTERN) {
            renderPattern(left, top, shown, mouseX, mouseY);
        }
        SccGui.slotsAround(left + ProcessingCalculatorLayout.SLOT_X, top + ProcessingCalculatorMenu.INV_Y, 9, 3);
        SccGui.slotsAround(left + ProcessingCalculatorLayout.SLOT_X, top + ProcessingCalculatorMenu.HOTBAR_Y, 9, 1);
        updateButtons(shown);
    }

    private void drawTabs(int left, int top, ProcessingSettings shown) {
        String[] labels = { tr("scc_processing.tab.main"), tr("scc_processing.tab.routing"),
            tr("scc_processing.tab.supply"), tr("scc_processing.tab.pattern"), tr("scc_processing.tab.info") };
        List<TabButton> visible = visibleTabs();
        int width = tabSlotWidth(visible.size());
        for (int i = 0; i < visible.size(); i++) {
            TabButton each = visible.get(i);
            int x = tabSlotX(i, visible.size());
            SccGui.tab(
                x,
                top + ProcessingCalculatorLayout.TAB_Y,
                width,
                ProcessingCalculatorLayout.TAB_H,
                tab == each.index,
                false);
            text().text(
                labels[each.index],
                x + 3,
                top + ProcessingCalculatorLayout.TAB_Y + 3,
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
                    SccGui.rectAmongItems(x, y, x + 18, y + 1, SccGui.ACCENT);
                    SccGui.rectAmongItems(x, y + 17, x + 18, y + 18, SccGui.ACCENT);
                    SccGui.rectAmongItems(x, y, x + 1, y + 18, SccGui.ACCENT);
                    SccGui.rectAmongItems(x + 17, y, x + 18, y + 18, SccGui.ACCENT);
                }
                TaughtRecipe recipe = book == null ? null : book.get(slot);
                if (recipe == null) {
                    continue;
                }
                ItemStack output = recipeIcon(recipe);
                if (output != null && output.getItem() != null) {
                    itemRender
                        .renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), output, x + 1, y + 1);
                    if (recipe.outputCount() > 1) {
                        SccGui.count(fontRendererObj, x, y, Integer.toString(recipe.outputCount()), true);
                    }
                }
                if (!recipe.fluidIngredients()
                    .isEmpty()) {
                    SccGui.rectAmongItems(x + 1, y + 15, x + 5, y + 17, SccGui.BADGE_FLUID);
                }
                if (!recipe.byproducts()
                    .isEmpty()) {
                    SccGui.rectAmongItems(x + 13, y + 15, x + 17, y + 17, SccGui.BASE_COLOR);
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
                int x = left + ProcessingCalculatorLayout.moduleSlotX(moduleSlotIndex(i));
                int y = top + ProcessingCalculatorLayout.MODULE_SLOT_Y;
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
                int y = top + ProcessingCalculatorLayout.PATTERN_ROW_Y + row * 20;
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
                ItemStack out = recipeIcon(recipe);
                if (out != null && out.getItem() != null) {
                    itemRender
                        .renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), out, left + 88, y + 1);
                }
                // Edit and delete glyphs on the right of each row.
                SccGui.inset(left + 130, y + 1, 16, 16);
                SccGui.glyph("category", left + 132, y + 3, 12, 12, SccGui.ACCENT);
                SccGui.inset(left + 148, y + 1, 16, 16);
                SccGui.rectAmongItems(left + 152, y + 5, left + 160, y + 6, SccGui.BAD);
                SccGui.rectAmongItems(left + 152, y + 9, left + 160, y + 10, SccGui.BAD);
            }
            SccGui.inset(
                left + ProcessingCalculatorLayout.PATTERN_NEW_X,
                top + ProcessingCalculatorLayout.PATTERN_NEW_Y,
                ProcessingCalculatorLayout.PATTERN_NEW_W,
                ProcessingCalculatorLayout.PATTERN_NEW_H);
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
            autoPullButton, autoDrainButton, lockButton, reverseButton, repeatButton, batchMinus, batchPlus,
            priorityMinus, priorityPlus, detectButton, manualButton, dilationButton, stationItemButton,
            stationExtraButton, stationMinusButton, stationPlusButton, stationSlotButton }) {
            if (button != null) {
                button.hidden(!main);
            }
        }
        jeiButton.hidden(tab != TAB_PATTERN);
        if (overviewButton != null) {
            overviewButton.hidden(tab != TAB_INFO);
            overviewButton.describe(tr("scc_processing.gui.overview"), null, tr("scc_processing.gui.overview.tip"));
        }
        boolean stationActive = stationKind() != TableStation.NONE;
        boolean enchant = stationKind() == TableStation.ENCHANT;
        boolean anvil = stationKind() == TableStation.ANVIL;
        if (batchMinus != null) {
            batchMinus.hidden(!main || stationActive);
            batchPlus.hidden(!main || stationActive);
            priorityMinus.hidden(!main || stationActive);
            priorityPlus.hidden(!main || stationActive);
        }
        if (dilationButton != null) {
            dilationButton.hidden(!main || tier() != SccTier.SINGULARITY);
        }
        if (detectButton != null) {
            detectButton.describe(tr("scc_processing.gui.detect"), null, tr("scc_processing.gui.detect.tip"));
            manualButton.selected(manualPick());
            manualButton.describe(
                tr("scc_processing.gui.manual"),
                manualPick() ? (manualCategory().isEmpty() ? manualMachine() : manualCategory()) : null,
                tr("scc_processing.gui.manual.tip"));
            int step = dilationStep();
            String dilationState = step <= 0 ? tr("scc_processing.gui.off")
                : tr("scc_processing.gui.dilation.state", Integer.valueOf(ProcessingDilation.factor(step)));
            dilationButton.describe(
                tr("scc_processing.gui.dilation"),
                chrononStarved() ? tr("scc_processing.gui.dilation.starved") : dilationState,
                tr("scc_processing.gui.dilation.tip", Integer.valueOf(chrononCost())));
            stationItemButton.hidden(!main || !stationActive);
            stationExtraButton.hidden(!main || !anvil);
            stationMinusButton.hidden(!main || !stationActive);
            stationPlusButton.hidden(!main || !stationActive);
            stationSlotButton.hidden(!main || !enchant);
            if (stationActive) {
                TableStation st = stationConfig();
                stationItemButton.describe(
                    tr("scc_processing.gui.station.item"),
                    st.item() == null ? null : displayKey(st.item()),
                    tr("scc_processing.gui.station.item.tip"));
                stationExtraButton.describe(
                    tr("scc_processing.gui.station.extra"),
                    st.extra() == null ? null : displayKey(st.extra()),
                    tr("scc_processing.gui.station.extra.tip"));
                stationMinusButton.describe(
                    tr(
                        enchant ? "scc_processing.gui.station.keep" : "scc_processing.gui.station.levels",
                        Integer.valueOf(enchant ? st.keep() : st.maxLevels())),
                    null,
                    tr("scc_processing.gui.station.minus.tip"));
                stationPlusButton.describe(
                    tr(
                        enchant ? "scc_processing.gui.station.keep" : "scc_processing.gui.station.levels",
                        Integer.valueOf(enchant ? st.keep() : st.maxLevels())),
                    null,
                    tr(enchant ? "scc_processing.gui.station.keep.tip" : "scc_processing.gui.station.levels.tip"));
                stationSlotButton.describe(
                    tr("scc_processing.gui.station.slot"),
                    tr("scc_processing.gui.station.slot." + st.slotMode()),
                    tr("scc_processing.gui.station.slot.tip"));
            }
        }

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

        if (fuelButton != null) {
            boolean fluid = shown.fuelFluid() != null;
            fuelButton.hidden(!supplyTab);
            fuelButton.active(hasSettings);
            fuelButton
                .describe(tr("scc_processing.gui.supply.fuel"), fuelName(shown), tr("scc_processing.gui.supply.fuel.tip"));
            String keeps = keepText(shown);
            fuelMinus.hidden(!supplyTab);
            fuelMinus.active(
                hasSettings && (fluid ? shown.fuelFluidKeep() > ProcessingSettings.FUEL_FLUID_KEEP_MIN
                    : shown.fuelKeep() > ProcessingSettings.FUEL_KEEP_MIN));
            fuelMinus.describe(keeps, null, tr("scc_processing.gui.supply.amount.tip"));
            fuelPlus.hidden(!supplyTab);
            fuelPlus.active(
                hasSettings && (fluid ? shown.fuelFluidKeep() < ProcessingSettings.FUEL_FLUID_KEEP_MAX
                    : shown.fuelKeep() < ProcessingSettings.FUEL_KEEP_MAX));
            fuelPlus.describe(keeps, null, tr("scc_processing.gui.supply.amount.tip"));
            energyButton.hidden(!supplyTab);
            energyButton.active(hasSettings);
            energyButton.selected(shown.fuelEnergy());
            energyButton.describe(
                tr("scc_processing.gui.supply.fe"),
                tr(shown.fuelEnergy() ? "scc_processing.gui.on" : "scc_processing.gui.off"),
                tr("scc_processing.gui.supply.fe.tip"));
        }

        startButton.active(hasRecipe && !working && hasSettings);
        cancelButton.active(working);
        forgetButton.active(hasRecipe && hasSettings);
        autoPullButton.active(hasSettings);
        autoPullButton.selected(shown.autoPull());
        autoPullButton.describe(
            tr("scc_processing.gui.auto_pull"),
            tr(
                shown.pullsFromAny() ? "scc_processing.gui.on"
                    : shown.autoPull() ? "scc_processing.gui.on.known" : "scc_processing.gui.off"),
            tr("scc_processing.gui.auto_pull.tip"));
        autoDrainButton.active(hasSettings);
        autoDrainButton.selected(shown.autoDrain());
        autoDrainButton.describe(
            tr("scc_processing.gui.auto_drain"),
            tr(
                shown.drainsFromAny() ? "scc_processing.gui.on"
                    : shown.autoDrain() ? "scc_processing.gui.on.known" : "scc_processing.gui.off"),
            tr("scc_processing.gui.auto_drain.tip"));
        lockButton.icon(lockIcon(shown.lockMode()));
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
        repeatButton.active(hasSettings);
        repeatButton.selected(shown.repeatSame());
        repeatButton.describe(
            tr("scc_processing.gui.repeat"),
            tr(shown.repeatSame() ? "scc_processing.gui.on" : "scc_processing.gui.off"),
            tr("scc_processing.gui.repeat.tip"));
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

        jeiButton.icon("eye", shown.alsoJei());
        jeiButton.describe(
            tr("scc_processing.gui.custom.jei"),
            tr(shown.alsoJei() ? "scc_processing.gui.custom.jei.on" : "scc_processing.gui.custom.jei.off"),
            tr("scc_processing.gui.custom.jei.tip"));
    }

    private static boolean stationStatusTakesArg(String key) {
        return key.endsWith(".nexp") || key.endsWith(".done")
            || key.endsWith(".expensive")
            || key.endsWith(".expensive_min")
            || key.endsWith(".repaired")
            || key.endsWith(".applied");
    }

    private static ItemStack recipeIcon(TaughtRecipe recipe) {
        if (recipe == null) {
            return null;
        }
        if (recipe.flow() != null && recipe.flow()
            .icon() != null) {
            ItemStack icon = recipe.flow()
                .icon()
                .toStack(1);
            if (icon != null && icon.getItem() != null) {
                return icon;
            }
        }
        return recipe.output()
            .toStack(1);
    }

    private String displayKey(ItemKey key) {
        try {
            ItemStack stack = key.toStack(1);
            if (stack != null && stack.getItem() != null) {
                return stack.getDisplayName();
            }
        } catch (Throwable ignored) {
            // fall through
        }
        return key.toString();
    }

    private static String lockIcon(ProcessingSettings.LockMode mode) {
        if (mode == ProcessingSettings.LockMode.RESULT) {
            return "lock_result";
        }
        if (mode == ProcessingSettings.LockMode.EMPTY) {
            return "lock_empty";
        }
        if (mode == ProcessingSettings.LockMode.REDSTONE) {
            return "lock_signal";
        }
        return "lock_open";
    }

    private static boolean showsReasonStatus(String status) {
        return status.startsWith("FAILED") || status.equals("STORAGE_FULL")
            || status.equals("WAITING_FOREIGN")
            || status.equals("WAITING_STALLED")
            || status.equals("WAITING_POWER")
            || status.equals("WAITING_VOLTAGE")
            || status.equals("WAITING_OUTPUT_FULL")
            || status.equals("WAITING_MAINTENANCE")
            || status.equals("WAITING_REDSTONE");
    }

    private static String statusKey(String status) {
        if (status == null || status.isEmpty()) {
            return "scc_processing.state.idle";
        }
        return "scc_processing.state." + status.toLowerCase(Locale.ROOT);
    }

    private void drawInfoTab() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state == null) {
            text().text(
                tr("scc_processing.info.empty"),
                ProcessingCalculatorLayout.MACHINE_X,
                ProcessingCalculatorLayout.MACHINE_Y,
                ProcessingCalculatorLayout.MACHINE_W,
                SccGui.MUTED);
            return;
        }
        String block = state.structureBlock();
        if (block.isEmpty()) {
            block = blockDisplayName(state.targetBlock());
        } else {
            block = blockDisplayName(block);
        }
        String title = tr("scc_processing.info.title", block.isEmpty() ? tr("scc_processing.gui.nomachine") : block);
        text().text(
            title,
            ProcessingCalculatorLayout.MACHINE_X,
            ProcessingCalculatorLayout.MACHINE_Y,
            ProcessingCalculatorLayout.MACHINE_W - 22,
            SccGui.TEXT);
        String stateKey = state.structureState();
        String stateText = stateKey.isEmpty() ? tr("scc_processing.info.empty") : tr(stateKey);
        int stateColor = "scc_processing.structure.formed".equals(stateKey) ? SccGui.GOOD : SccGui.WARN;
        text().text(
            tr("scc_processing.info.state", stateText),
            ProcessingCalculatorLayout.STATUS_X,
            ProcessingCalculatorLayout.STATUS_Y,
            ProcessingCalculatorLayout.STATUS_W,
            stateColor);
        List<ProcessingClientState.StructurePart> parts = state.structureParts();
        if (parts.isEmpty()) {
            text().text(
                tr("scc_processing.info.empty"),
                ProcessingCalculatorLayout.MACHINE_X,
                62,
                ProcessingCalculatorLayout.MACHINE_W,
                SccGui.MUTED);
            return;
        }
        int max = Math.max(0, parts.size() - INFO_ROWS);
        if (infoScroll > max) {
            infoScroll = max;
        }
        if (infoScroll < 0) {
            infoScroll = 0;
        }
        for (int row = 0; row < INFO_ROWS && infoScroll + row < parts.size(); row++) {
            ProcessingClientState.StructurePart part = parts.get(infoScroll + row);
            String role = tr("scc_processing.role." + part.role);
            int y = 63 + row * 10;
            List<String> flags = new ArrayList<String>();
            if (!part.usable) {
                flags.add(tr("scc_processing.info.flag_unusable"));
            }
            if (part.me) {
                flags.add(tr("scc_processing.info.flag_me"));
            }
            if (part.voided) {
                flags.add(tr("scc_processing.info.flag_void"));
            }
            if (part.crafting) {
                flags.add(tr("scc_processing.info.flag_crafting"));
            }
            String line;
            if (flags.isEmpty()) {
                line = tr(
                    "scc_processing.info.line",
                    role,
                    Integer.valueOf(part.number),
                    Integer.valueOf(part.x),
                    Integer.valueOf(part.y),
                    Integer.valueOf(part.z));
            } else {
                StringBuilder joined = new StringBuilder();
                for (String flag : flags) {
                    if (joined.length() > 0) {
                        joined.append("/");
                    }
                    joined.append(flag);
                }
                line = tr(
                    "scc_processing.info.line_flags",
                    role,
                    Integer.valueOf(part.number),
                    Integer.valueOf(part.x),
                    Integer.valueOf(part.y),
                    Integer.valueOf(part.z),
                    joined.toString());
            }
            text()
                .text(line, ProcessingCalculatorLayout.MACHINE_X, y, ProcessingCalculatorLayout.MACHINE_W, SccGui.TEXT);
        }
        if (parts.size() > INFO_ROWS) {
            text().text(
                tr(
                    "scc_processing.info.scroll",
                    Integer.valueOf(infoScroll + 1),
                    Integer.valueOf(Math.min(parts.size(), infoScroll + INFO_ROWS)),
                    Integer.valueOf(parts.size())),
                ProcessingCalculatorLayout.MACHINE_X,
                ProcessingCalculatorLayout.INFO_SCROLL_Y,
                ProcessingCalculatorLayout.MACHINE_W,
                SccGui.MUTED);
        }
    }

    @Override
    protected void drawWindowForeground(int mouseX, int mouseY) {
        super.drawWindowForeground(mouseX, mouseY);
        ProcessingSettings shown = viewSettings();
        if (tab == TAB_INFO) {
            drawInfoTab();
            return;
        }
        if (tab == TAB_MAIN) {
            String machine = machineName();
            String machineText = machine.isEmpty() ? tr("scc_processing.gui.nomachine")
                : tr("scc_processing.gui.machine", machine);
            text().text(
                machineText,
                ProcessingCalculatorLayout.MACHINE_X,
                ProcessingCalculatorLayout.MACHINE_Y,
                ProcessingCalculatorLayout.MACHINE_TEXT_W,
                SccGui.TEXT);
            if (tier() == SccTier.SINGULARITY) {
                int step = dilationStep();
                String dilationLabel = tr(
                    "scc_processing.gui.dilation.short",
                    Integer.valueOf(ProcessingDilation.factor(step)));
                text().text(
                    dilationLabel,
                    ProcessingCalculatorLayout.DILATION_X + 2,
                    ProcessingCalculatorLayout.DILATION_Y + 2,
                    ProcessingCalculatorLayout.DILATION_W - 4,
                    chrononStarved() ? SccGui.BAD : SccGui.TEXT);
            }

            String status = statusName();
            String statusText = tr(statusKey(status));
            int machineCount = stepMachines();
            if (machineCount > 0) {
                statusText = statusText + "  " + tr("scc_processing.gui.step_machines", Integer.valueOf(machineCount));
            }
            int statusColor = working() ? SccGui.GOOD : SccGui.MUTED;
            text().text(
                statusText,
                ProcessingCalculatorLayout.STATUS_X,
                ProcessingCalculatorLayout.STATUS_Y,
                ProcessingCalculatorLayout.STATUS_W,
                statusColor);
            String pageText = tr("scc_processing.gui.page", Integer.valueOf(page + 1), Integer.valueOf(pageCount()));
            text().text(
                pageText,
                ProcessingCalculatorLayout.PAGE_X,
                ProcessingCalculatorLayout.PAGE_Y,
                ProcessingCalculatorLayout.PAGE_W,
                SccGui.MUTED);

            long target = target();
            long delivered = delivered();
            String message = message();
            boolean failed = status.startsWith("FAILED") || status.equals("STORAGE_FULL");
            int station = stationKind();
            if (station != TableStation.NONE) {
                TableStation st = stationConfig();
                String itemLabel = st.item() == null ? tr("scc_processing.gui.station.item") : displayKey(st.item());
                text().text(
                    itemLabel,
                    ProcessingCalculatorLayout.STATION_ITEM_X + 2,
                    ProcessingCalculatorLayout.STATION_Y + 2,
                    ProcessingCalculatorLayout.STATION_ITEM_W - 4,
                    SccGui.TEXT);
                if (station == TableStation.ANVIL) {
                    String extraLabel = st.extra() == null ? tr("scc_processing.gui.station.extra")
                        : displayKey(st.extra());
                    text().text(
                        extraLabel,
                        ProcessingCalculatorLayout.STATION_EXTRA_X + 2,
                        ProcessingCalculatorLayout.STATION_Y + 2,
                        ProcessingCalculatorLayout.STATION_EXTRA_W - 4,
                        SccGui.TEXT);
                }
                String value = station == TableStation.ENCHANT ? Integer.toString(st.keep())
                    : Integer.toString(st.maxLevels());
                text().text(
                    value,
                    ProcessingCalculatorLayout.STATION_VALUE_X,
                    ProcessingCalculatorLayout.STATION_Y + 2,
                    ProcessingCalculatorLayout.STATION_VALUE_W,
                    SccGui.TEXT);
                if (station == TableStation.ENCHANT) {
                    text().text(
                        tr("scc_processing.gui.station.slot." + st.slotMode()),
                        ProcessingCalculatorLayout.STATION_SLOT_X + 2,
                        ProcessingCalculatorLayout.STATION_Y + 2,
                        ProcessingCalculatorLayout.STATION_SLOT_W - 4,
                        SccGui.TEXT);
                }
                String stationKey = st.statusKey();
                String stationStatus;
                if (stationKey == null || stationKey.isEmpty()) {
                    stationStatus = tr(
                        station == TableStation.ENCHANT ? "scc_processing.station.enchant.idle"
                            : "scc_processing.station.anvil.idle");
                } else if (stationStatusTakesArg(stationKey)) {
                    stationStatus = tr(stationKey, Integer.valueOf(st.statusArg()));
                } else {
                    stationStatus = tr(stationKey);
                }
                int stationColor = st.statusLevel() >= 2 ? SccGui.BAD
                    : st.statusLevel() == 1 ? SccGui.GOOD : SccGui.MUTED;
                text().text(
                    stationStatus,
                    ProcessingCalculatorLayout.MESSAGE_X,
                    ProcessingCalculatorLayout.MESSAGE_Y,
                    ProcessingCalculatorLayout.MESSAGE_W,
                    stationColor);
            } else if (!message.isEmpty() && showsReasonStatus(status)) {
                text().text(
                    message,
                    ProcessingCalculatorLayout.MESSAGE_X,
                    ProcessingCalculatorLayout.MESSAGE_Y,
                    ProcessingCalculatorLayout.MESSAGE_W,
                    failed ? SccGui.BAD : SccGui.WARN);
            } else if (working() || status.equals("DONE") || failed) {
                long eta = etaTicks();
                String progress = eta >= 0L
                    ? tr(
                        "scc_processing.gui.progress_eta",
                        Long.valueOf(delivered),
                        Long.valueOf(target),
                        ProcessingTime.formatTicks(eta))
                    : tr("scc_processing.gui.progress", Long.valueOf(delivered), Long.valueOf(target));
                text().text(
                    progress,
                    ProcessingCalculatorLayout.MESSAGE_X,
                    ProcessingCalculatorLayout.MESSAGE_Y,
                    ProcessingCalculatorLayout.MESSAGE_W,
                    SccGui.ACCENT);
            }
            if (station == TableStation.NONE) {
                String batch = tr("scc_processing.gui.batch", Integer.valueOf(shown.batchMultiplier()));
                text().text(
                    batch,
                    ProcessingCalculatorLayout.BATCH_LABEL_X,
                    ProcessingCalculatorLayout.BATCH_LABEL_Y,
                    ProcessingCalculatorLayout.BATCH_LABEL_W,
                    SccGui.TEXT);
                String priority = tr("scc_processing.gui.priority", Integer.valueOf(shown.priority()));
                text().text(
                    priority,
                    ProcessingCalculatorLayout.PRIORITY_LABEL_X,
                    ProcessingCalculatorLayout.PRIORITY_LABEL_Y,
                    ProcessingCalculatorLayout.PRIORITY_LABEL_W,
                    SccGui.TEXT);
            }
            text().text(
                tr("scc_processing.gui.modules"),
                ProcessingCalculatorLayout.MODULE_LABEL_X,
                ProcessingCalculatorLayout.MODULE_LABEL_Y,
                ProcessingCalculatorLayout.MODULE_LABEL_W,
                SccGui.MUTED);
            return;
        }
        if (tab == TAB_PATTERN) {
            RecipeBook book = recipes();
            int used = book == null ? 0 : book.count(tier());
            text().text(
                tr("scc_processing.gui.proc.recipes.title", Integer.valueOf(used), Integer.valueOf(slotsForTier())),
                8,
                ProcessingCalculatorLayout.PATTERN_TITLE_Y,
                IMAGE_W - 16,
                SccGui.ACCENT);
            if (used == 0) {
                text().wrapped(tr("scc_processing.gui.proc.recipes.none"), 8, 50, IMAGE_W - 16, 2, SccGui.MUTED, 9);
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
                    int y = ProcessingCalculatorLayout.PATTERN_ROW_Y
                        + row * ProcessingCalculatorLayout.PATTERN_ROW_STEP;
                    text().text(Integer.toString(recipe.outputCount()), 12, y + 5, 14, SccGui.COUNT_TEXT);
                    if (recipe.ingredients()
                        .size() > 3) {
                        String more = "+" + (recipe.ingredients()
                            .size() - 3);
                        text().text(more, 61, y + 5, 14, SccGui.MUTED);
                    }
                }
            }
            String newRecipe = tr("scc_processing.gui.custom.new");
            boolean full = used >= slotsForTier();
            text().centered(
                newRecipe,
                8,
                ProcessingCalculatorLayout.PATTERN_NEW_Y + 5,
                ProcessingCalculatorLayout.PATTERN_NEW_W,
                full ? SccGui.MUTED : SccGui.TEXT);
        } else if (tab == TAB_ROUTING) {
            drawRoutingTab(shown);
        } else if (tab == TAB_SUPPLY) {
            drawSupplyTab(shown);
        }
    }

    private void drawRoutingTab(ProcessingSettings shown) {
        text().text(
            tr("scc_processing.gui.routing.title"),
            8,
            ProcessingCalculatorLayout.ROUTING_TITLE_Y,
            IMAGE_W - 16,
            SccGui.ACCENT);
        for (int k = 0; k < ROUTE_KINDS.length; k++) {
            int kind = ROUTE_KINDS[k];
            int labelY = k == 0 ? ProcessingCalculatorLayout.ROUTING_LABEL_Y0
                : ProcessingCalculatorLayout.ROUTING_LABEL_Y1;
            int buttonY = k == 0 ? ProcessingCalculatorLayout.ROUTING_BUTTON_Y0
                : ProcessingCalculatorLayout.ROUTING_BUTTON_Y1;
            text().text(tr(kindNameKey(kind)), 8, labelY, IMAGE_W - 16, SccGui.TEXT);
            boolean auto = !shown.sides()
                .manual(kind);
            for (int f = 0; f < SideModes.FACES; f++) {
                int mode = auto ? SideModes.AUTO
                    : shown.sides()
                        .get(kind, f);
                String label = tr(modeShortKey(mode));
                int color = mode == SideModes.AUTO || mode == SideModes.OFF ? SccGui.MUTED : SccGui.TEXT;
                text().centered(label, 8 + f * 27, buttonY + 3, 25, color);
            }
        }
        String hint = tr("scc_processing.gui.routing.hint");
        text().wrapped(hint, 8, ProcessingCalculatorLayout.ROUTING_HINT_Y, IMAGE_W - 16, 2, SccGui.MUTED, 9);
    }

    private static String keepText(ProcessingSettings shown) {
        return shown.fuelFluid() != null
            ? tr("scc_processing.gui.supply.keep_fluid", SccGui.num(shown.fuelFluidKeep()))
            : tr("scc_processing.gui.supply.keep", Integer.valueOf(shown.fuelKeep()));
    }

    private static String fuelName(ProcessingSettings shown) {
        if (shown.fuelFluid() != null) {
            return new FluidStack(
                shown.fuelFluid()
                    .getFluid(),
                1).getLocalizedName();
        }
        return shown.fuelItem() == null ? tr("scc_processing.gui.supply.nofuel")
            : shown.fuelItem()
                .toStack(1)
                .getDisplayName();
    }

    /** Fuel for a click with this item: a lava bucket is fuel for a furnace, and liquid for a machine with a tank. */
    private boolean chooseFuel(Object dragged) {
        ItemStack stack = dragged instanceof ItemStack[] && ((ItemStack[]) dragged).length > 0
            ? ((ItemStack[]) dragged)[0]
            : dragged instanceof ItemStack ? (ItemStack) dragged : null;
        FluidStack fluid = dragged instanceof FluidStack ? (FluidStack) dragged : null;
        ProcessingClientState.Snapshot state = snapshot();
        boolean furnace = state != null && state.settings()
            .fuelFluid() == null && state.fuelInside() >= 0;
        if (stack != null && !furnace) {
            fluid = FluidContainerRegistry.getFluidForFilledItem(stack);
        }
        if (fluid != null && fluid.getFluid() != null) {
            sendAction(
                ProcessingActionMessage.CHOOSE_FUEL,
                ProcessingActionMessage.FUEL_FLUID,
                FluidRegistry.getFluidID(fluid.getFluid()),
                0);
            return true;
        }
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        sendAction(
            ProcessingActionMessage.CHOOSE_FUEL,
            ProcessingActionMessage.FUEL_ITEM,
            Item.getIdFromItem(stack.getItem()),
            stack.getItemDamage());
        return true;
    }

    private void pickFuel() {
        if (isShiftKeyDown()) {
            sendAction(ProcessingActionMessage.CHOOSE_FUEL, ProcessingActionMessage.FUEL_CLEAR, 0, 0);
        } else {
            ItemStack carried = mc.thePlayer.inventory.getItemStack();
            if (carried != null) {
                chooseFuel(carried);
            } else {
                // With an empty hand the list of everything opens, as in the original.
                mc.displayGuiScreen(
                    new LogicItemPickerScreen(
                        this,
                        true,
                        picked -> chooseFuel(
                            picked.isFluid() ? new FluidStack(
                                picked.fluid()
                                    .getFluid(),
                                1000)
                                : picked.item()
                                    .toStack(1))));
            }
        }
    }

    private void changeFuel(int direction) {
        int step = direction * (isCtrlKeyDown() ? 64 : isShiftKeyDown() ? 8 : 1);
        sendAction(
            viewSettings().fuelFluid() != null ? ProcessingActionMessage.ADJUST_FUEL_FLUID
                : ProcessingActionMessage.ADJUST_FUEL_KEEP,
            0,
            0,
            step);
    }

    private boolean overFuelSlot(int mouseX, int mouseY) {
        int x = guiLeft + 8;
        int y = guiTop + ProcessingCalculatorLayout.SUPPLY_FUEL_Y - 2;
        return tab == TAB_SUPPLY && mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18;
    }

    /** An item or fluid dragged out of NEI onto the fuel. */
    boolean dropFuelAt(int mouseX, int mouseY, Object dragged) {
        boolean button = tab == TAB_SUPPLY && mouseX >= guiLeft + ProcessingCalculatorLayout.SUPPLY_FUEL_X
            && mouseX < guiLeft + ProcessingCalculatorLayout.SUPPLY_FUEL_X + ProcessingCalculatorLayout.SUPPLY_FUEL_W
            && mouseY >= guiTop + ProcessingCalculatorLayout.SUPPLY_FUEL_Y
            && mouseY < guiTop + ProcessingCalculatorLayout.SUPPLY_FUEL_Y + 14;
        return (button || overFuelSlot(mouseX, mouseY)) && chooseFuel(dragged);
    }

    /** The chosen fuel and the bar of the machine's energy. */
    private void renderSupply(int left, int top) {
        ProcessingSettings shown = viewSettings();
        int x = left + 8;
        int y = top + ProcessingCalculatorLayout.SUPPLY_FUEL_Y - 2;
        SccGui.slot(x, y);
        IIcon fluid = shown.fuelFluid() == null ? null
            : shown.fuelFluid()
                .getFluid()
                .getStillIcon();
        if (fluid != null) {
            int color = shown.fuelFluid()
                .getFluid()
                .getColor();
            mc.getTextureManager()
                .bindTexture(TextureMap.locationBlocksTexture);
            GL11.glColor4f((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F, 1.0F);
            drawTexturedModelRectFromIcon(x + 1, y + 1, fluid, 16, 16);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        } else if (shown.fuelItem() != null) {
            SccGui.item(
                itemRender,
                fontRendererObj,
                mc.getTextureManager(),
                shown.fuelItem()
                    .toStack(1),
                x + 1,
                y + 1);
        }
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null && state.feRoom() > 0L) {
            int bar = left + ProcessingCalculatorLayout.SUPPLY_BAR_X;
            int barY = top + ProcessingCalculatorLayout.SUPPLY_FE_Y + 4;
            SccGui.inset(bar, barY, ProcessingCalculatorLayout.SUPPLY_BAR_W, 6);
            int filled = (int) Math.round(
                (ProcessingCalculatorLayout.SUPPLY_BAR_W - 2)
                    * Math.min(1.0D, (double) state.feInside() / state.feRoom()));
            if (filled > 0) {
                SccGui.rectAmongItems(
                    bar + 1,
                    barY + 1,
                    bar + 1 + filled,
                    barY + 5,
                    shown.fuelEnergy() ? SccGui.WARN : SccGui.MUTED);
            }
        }
    }

    private void drawSupplyTab(ProcessingSettings shown) {
        text().text(
            tr("scc_processing.gui.supply.title"),
            8,
            ProcessingCalculatorLayout.SUPPLY_TITLE_Y,
            IMAGE_W - 16,
            SccGui.ACCENT);
        boolean fluid = shown.fuelFluid() != null;
        boolean chosen = fluid || shown.fuelItem() != null;
        text().centered(
            fluid ? shown.fuelFluidKeep() % 1000 == 0 ? shown.fuelFluidKeep() / 1000 + "B"
                : String.format(java.util.Locale.ROOT, "%.1fB", Double.valueOf(shown.fuelFluidKeep() / 1000.0D))
                : Integer.toString(shown.fuelKeep()),
            ProcessingCalculatorLayout.SUPPLY_MINUS_X + 14,
            ProcessingCalculatorLayout.SUPPLY_FUEL_Y + 3,
            ProcessingCalculatorLayout.SUPPLY_PLUS_X - ProcessingCalculatorLayout.SUPPLY_MINUS_X - 14,
            chosen ? SccGui.ACCENT : SccGui.MUTED);
        ProcessingClientState.Snapshot state = snapshot();
        String line = fuelName(shown);
        if (chosen && state != null && state.fuelInside() >= 0) {
            line = tr("scc_processing.gui.supply.inside", SccGui.num(state.fuelInside()), line);
        }
        text().text(
            line,
            ProcessingCalculatorLayout.SUPPLY_FUEL_X,
            ProcessingCalculatorLayout.SUPPLY_NAME_Y,
            IMAGE_W - ProcessingCalculatorLayout.SUPPLY_FUEL_X - 8,
            chosen ? SccGui.TEXT : SccGui.WARN);
        if (state == null || state.feRoom() <= 0L) {
            text().text(
                tr("scc_processing.gui.supply.fe.none"),
                ProcessingCalculatorLayout.SUPPLY_BAR_X,
                ProcessingCalculatorLayout.SUPPLY_FE_Y + 3,
                ProcessingCalculatorLayout.SUPPLY_BAR_W,
                SccGui.MUTED);
        }
        text().wrapped(
            tr("scc_processing.gui.supply.hint"),
            8,
            ProcessingCalculatorLayout.SUPPLY_HINT_Y,
            IMAGE_W - 16,
            3,
            SccGui.MUTED,
            9);
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        if (!modalOpen()) {
            if (tab == TAB_MAIN) {
                String status = statusName();
                String msg = message();
                boolean failed = status.startsWith("FAILED") || status.equals("STORAGE_FULL");
                boolean overMessage = mouseX >= guiLeft + 8 && mouseX < guiLeft + IMAGE_W - 8
                    && mouseY >= guiTop + 134
                    && mouseY < guiTop + 146;
                boolean overStatus = mouseX >= guiLeft + 8 && mouseX < guiLeft + 112
                    && mouseY >= guiTop + 44
                    && mouseY < guiTop + 55;
                if ((overMessage || overStatus) && (stepMachines() > 0 || etaTicks() >= 0L)) {
                    List<String> lines = new ArrayList<String>();
                    if (showsReasonStatus(status) && !msg.isEmpty()) {
                        lines.add((failed ? "\u00a7c" : "\u00a76") + msg);
                    }
                    lines.addAll(jobDetailLines());
                    if (!lines.isEmpty()) {
                        drawTooltip(lines, mouseX, mouseY);
                        return;
                    }
                }
                if (showsReasonStatus(status) && !msg.isEmpty() && overMessage) {
                    drawTooltip(
                        java.util.Collections.singletonList((failed ? "\u00a7c" : "\u00a76") + msg),
                        mouseX,
                        mouseY);
                    return;
                }
            }
            ProcessingClientState.Snapshot supply = tab == TAB_SUPPLY ? snapshot() : null;
            if (supply != null && supply.feRoom() > 0L
                && mouseX >= guiLeft + ProcessingCalculatorLayout.SUPPLY_BAR_X
                && mouseX
                    < guiLeft + ProcessingCalculatorLayout.SUPPLY_BAR_X + ProcessingCalculatorLayout.SUPPLY_BAR_W
                && mouseY >= guiTop + ProcessingCalculatorLayout.SUPPLY_FE_Y
                && mouseY < guiTop + ProcessingCalculatorLayout.SUPPLY_FE_Y + 14) {
                drawTooltip(
                    java.util.Collections.singletonList(
                        tr(
                            "scc_processing.gui.supply.fe.level",
                            SccGui.num(supply.feInside()),
                            SccGui.num(supply.feRoom()))),
                    mouseX,
                    mouseY);
                return;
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
                    int rowY = topPos() + ProcessingCalculatorLayout.PATTERN_ROW_Y
                        + row * ProcessingCalculatorLayout.PATTERN_ROW_STEP;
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
                                    ItemStack out = recipeIcon(recipe);
                                    if (recipe.flow() != null && !recipe.flow()
                                        .name()
                                        .isEmpty()) {
                                        lines.add(
                                            "\u00a7b" + recipe.flow()
                                                .name());
                                    }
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
                if (mouseY >= guiTop + ProcessingCalculatorLayout.PATTERN_NEW_Y
                    && mouseY
                        < guiTop + ProcessingCalculatorLayout.PATTERN_NEW_Y + ProcessingCalculatorLayout.PATTERN_NEW_H
                    && mouseX >= guiLeft + ProcessingCalculatorLayout.PATTERN_NEW_X
                    && mouseX < guiLeft + ProcessingCalculatorLayout.PATTERN_NEW_X
                        + ProcessingCalculatorLayout.PATTERN_NEW_W) {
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
                ItemStack output = recipeIcon(recipe);
                if (recipe.flow() != null && !recipe.flow()
                    .name()
                    .isEmpty()) {
                    lines.add(
                        "\u00a7b" + recipe.flow()
                            .name());
                }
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
