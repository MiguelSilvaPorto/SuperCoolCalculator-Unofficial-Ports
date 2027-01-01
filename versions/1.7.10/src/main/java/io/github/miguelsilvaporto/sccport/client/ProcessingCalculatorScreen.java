/*
 * Processing Calculator window, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/ProcessorConfigScreen.java and SccContainerScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.StatCollector;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.lwjgl.input.Keyboard;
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
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.TierUpgrades;
import io.github.miguelsilvaporto.sccport.tier.client.MachineTierTab;
import io.github.miguelsilvaporto.sccport.transfer.SideModes;

@SideOnly(Side.CLIENT)
public final class ProcessingCalculatorScreen extends SccContainerScreen<ProcessingCalculatorMenu>
    implements ItemUnderMouse {

    private static final int IMAGE_W = ProcessingCalculatorLayout.WIDTH;
    private static final int IMAGE_H = ProcessingCalculatorLayout.HEIGHT;
    private static final int TAB_MAIN = 0;
    private static final int TAB_ROUTING = 1;
    private static final int TAB_SUPPLY = 2;
    private static final int TAB_PATTERN = 3;
    private static final int TAB_INFO = 4;
    private static final int PATTERN_ROWS = 3;
    private static final int[] MODULE_BITS = { ProcessingModules.ROUTING, ProcessingModules.SUPPLY,
        ProcessingModules.PATTERN };
    private static final String[] MODULE_KEYS = { "routing", "supply", "pattern" };
    private static final int INFO_ROWS = 7;
    private static final int[] ROUTE_KINDS = { SideModes.ITEMS, SideModes.FLUIDS };
    private static final String[] FACE_KEYS = { "scc_processing.face.down", "scc_processing.face.up",
        "scc_processing.face.north", "scc_processing.face.south", "scc_processing.face.west",
        "scc_processing.face.east" };
    private final ProcessingCalculatorMenu menu;
    private final io.github.miguelsilvaporto.sccport.client.MachineTierTab machineTierTab;
    private final ProcessingSettings fallback = ProcessingSettings.ofNewCalculator();
    private int tab = TAB_MAIN;
    private int patternScroll;
    private int infoScroll;
    /** Items or fluids on the routing page. */
    private int routeKind;
    /** What is being typed into the batch field, or null. */
    private String batchText;
    private ItemStack machine;
    private int machineBlock = -1;
    private int machineMeta;

    private SccButton autoPullButton;
    private SccButton autoDrainButton;
    private SccButton lockButton;
    private SccButton reverseButton;
    private SccButton batchButton;
    private SccButton priorityButton;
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
    private final SccButton[] sideButtons = new SccButton[SideModes.FACES];
    private final SccButton[] kindButtons = new SccButton[ROUTE_KINDS.length];
    private SccButton autoSidesButton;
    private SccButton fuelButton;
    private SccButton fuelMinus;
    private SccButton fuelPlus;
    private SccButton energyButton;

    public ProcessingCalculatorScreen(ProcessingCalculatorMenu menu, InventoryPlayer inventory) {
        super(menu);
        this.menu = menu;
        this.machineTierTab = new MachineTierTab(menu.x(), menu.y(), menu.z());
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
        return tr("scc_processing.gui.title.short");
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

    /** The block in front as an item, with its variant: a machine of GregTech is one block with many numbers. */
    private ItemStack machineStack() {
        World world = clientWorld();
        TileEntityProcessingCalculator tile = clientTile();
        if (world == null || tile == null) {
            return null;
        }
        int x = tile.targetX();
        int y = tile.targetY();
        int z = tile.targetZ();
        Block block = world.blockExists(x, y, z) ? world.getBlock(x, y, z) : null;
        if (block == null || block.isAir(world, x, y, z) || machineName().isEmpty()) {
            machineBlock = -1;
            machine = null;
            return null;
        }
        int meta = world.getBlockMetadata(x, y, z);
        int id = Block.getIdFromBlock(block);
        if (id != machineBlock || meta != machineMeta) {
            machineBlock = id;
            machineMeta = meta;
            machine = null;
            try {
                machine = block.getPickBlock(
                    new MovingObjectPosition(x, y, z, 1, Vec3.createVectorHelper(x, y, z), true),
                    world,
                    x,
                    y,
                    z,
                    mc.thePlayer);
            } catch (Throwable ignored) {
                // A foreign block that cannot be picked is shown by its plain item.
            }
            if (machine == null || machine.getItem() == null) {
                Item item = Item.getItemFromBlock(block);
                machine = item == null ? null : new ItemStack(item, 1, block.damageDropped(meta));
            }
        }
        return machine;
    }

    private String shownMachineName() {
        String name = manualCategory().isEmpty() ? blockDisplayName(manualMachine()) : manualCategory();
        if (name.isEmpty()) {
            ItemStack stack = machineStack();
            name = stack == null ? machineName() : stack.getDisplayName();
        }
        return name.isEmpty() ? tr("scc_processing.gui.nomachine") : name;
    }

    private SccButton button(String icon, Runnable action, int x, int y, int w, int h) {
        SccButton made = addButton(new SccButton("", action).bounds(guiLeft + x, guiTop + y, w, h));
        return icon == null ? made : made.icon(icon);
    }

    private SccButton toggle(String icon, int column, int action) {
        return button(
            icon,
            () -> sendAction(action, 0, 0, 0),
            ProcessingCalculatorLayout.toggleX(column),
            ProcessingCalculatorLayout.TOGGLE_Y,
            ProcessingCalculatorLayout.ICON,
            ProcessingCalculatorLayout.ICON);
    }

    /** The tabs above the window need their room too. */
    @Override
    public int wantedGuiScale() {
        ySize = IMAGE_H + ProcessingCalculatorLayout.TAB_UP;
        try {
            return super.wantedGuiScale();
        } finally {
            ySize = IMAGE_H;
        }
    }

    @Override
    public void initGui() {
        super.initGui();
        // The tabs stand above the window and need their room on a small screen.
        guiTop = Math.max(guiTop, Math.min(ProcessingCalculatorLayout.TAB_UP, height - ySize));
        clearButtons();
        patternScroll = 0;
        batchText = null;
        if (!tabVisible(tab)) {
            tab = TAB_MAIN;
        }
        int icon = ProcessingCalculatorLayout.ICON;
        detectButton = button(
            "search",
            () -> sendAction(ProcessingActionMessage.DETECT_MACHINE, 0, 0, 0),
            ProcessingCalculatorLayout.DETECT_X,
            ProcessingCalculatorLayout.MACHINE_BTN_Y,
            icon,
            icon);
        manualButton = button(
            "rename",
            this::openMachinePicker,
            ProcessingCalculatorLayout.MANUAL_X,
            ProcessingCalculatorLayout.MACHINE_BTN_Y,
            icon,
            icon);
        autoPullButton = toggle("magnet", 0, ProcessingActionMessage.TOGGLE_AUTO_PULL);
        autoDrainButton = toggle("drain", 1, ProcessingActionMessage.TOGGLE_AUTO_DRAIN);
        lockButton = toggle(lockIcon(viewSettings().lockMode()), 2, ProcessingActionMessage.CYCLE_LOCK);
        dilationButton = button(
            "clock",
            () -> sendAction(ProcessingActionMessage.CYCLE_DILATION, 1, 0, 0),
            ProcessingCalculatorLayout.toggleX(3),
            ProcessingCalculatorLayout.TOGGLE_Y,
            icon,
            icon);
        reverseButton = toggle("reverse_order", 4, ProcessingActionMessage.TOGGLE_REVERSE);

        batchButton = button(null, () -> {
            if (isShiftKeyDown()) {
                int now = viewSettings().batchMultiplier();
                setBatch(now >= ProcessingSettings.BATCH_MAX ? 1 : now * 2);
            } else {
                batchText = "";
            }
        },
            ProcessingCalculatorLayout.BATCH_X,
            ProcessingCalculatorLayout.BATCH_Y,
            ProcessingCalculatorLayout.BATCH_W,
            14);
        priorityButton = button(
            null,
            () -> stepPriority(1),
            ProcessingCalculatorLayout.PRIORITY_X,
            ProcessingCalculatorLayout.BATCH_Y,
            ProcessingCalculatorLayout.PRIORITY_W,
            14);

        int stationY = ProcessingCalculatorLayout.STATION_Y;
        stationItemButton = button(
            null,
            () -> sendStationKey(0),
            ProcessingCalculatorLayout.STATION_ITEM_X,
            stationY,
            ProcessingCalculatorLayout.STATION_ITEM_W,
            14);
        stationExtraButton = button(
            null,
            () -> sendStationKey(1),
            ProcessingCalculatorLayout.STATION_ITEM_X,
            stationY + 20,
            ProcessingCalculatorLayout.STATION_ITEM_W,
            14);
        stationMinusButton = button(
            "minus",
            () -> sendStationAdjust(-1),
            ProcessingCalculatorLayout.STATION_MINUS_X,
            stationY,
            14,
            14);
        stationPlusButton = button(
            "plus",
            () -> sendStationAdjust(1),
            ProcessingCalculatorLayout.STATION_PLUS_X,
            stationY,
            14,
            14);
        stationSlotButton = button(
            null,
            () -> sendAction(ProcessingActionMessage.STATION_CYCLE_SLOT, 0, 0, 0),
            ProcessingCalculatorLayout.STATION_ITEM_X,
            stationY + 20,
            ProcessingCalculatorLayout.STATION_ITEM_W,
            14);

        jeiButton = button(
            "eye",
            () -> sendAction(ProcessingActionMessage.TOGGLE_ALSO_JEI, 0, 0, 0),
            ProcessingCalculatorLayout.PATTERN_NEW_X + ProcessingCalculatorLayout.PATTERN_NEW_W + 4,
            ProcessingCalculatorLayout.PATTERN_NEW_Y + 1,
            icon,
            icon);
        overviewButton = button("eye", this::openMachineOverview, IMAGE_W - 24, 17, 14, 14);

        for (int f = 0; f < SideModes.FACES; f++) {
            final int face = f;
            sideButtons[f] = button(
                null,
                () -> sendAction(
                    ProcessingActionMessage.SET_SIDE,
                    ROUTE_KINDS[routeKind],
                    face,
                    nextSideMode(viewSettings(), ROUTE_KINDS[routeKind], face)),
                ProcessingCalculatorLayout.sideX(f),
                ProcessingCalculatorLayout.sideY(f),
                ProcessingCalculatorLayout.SIDE_CELL,
                ProcessingCalculatorLayout.SIDE_CELL);
        }
        for (int k = 0; k < ROUTE_KINDS.length; k++) {
            final int kind = k;
            kindButtons[k] = button(
                k == 0 ? "chest" : "bucket",
                () -> routeKind = kind,
                ProcessingCalculatorLayout.ROUTING_COL_X + k * 18,
                ProcessingCalculatorLayout.SIDE_Y,
                icon,
                icon);
        }
        autoSidesButton = addButton(
            new SccButton(
                tr("scc_processing.gui.routing.all_auto"),
                () -> sendAction(
                    isShiftKeyDown() ? ProcessingActionMessage.SIDES_OFF
                        : isCtrlKeyDown() ? ProcessingActionMessage.CYCLE_ALL_SIDES
                            : ProcessingActionMessage.SIDES_AUTO,
                    ROUTE_KINDS[routeKind],
                    0,
                    0)).icon("wand")
                        .bounds(
                            guiLeft + ProcessingCalculatorLayout.ROUTING_COL_X,
                            guiTop + ProcessingCalculatorLayout.SIDE_Y + 20,
                            52,
                            icon));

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

    private void setBatch(int amount) {
        int wanted = Math.max(ProcessingSettings.BATCH_MIN, Math.min(ProcessingSettings.BATCH_MAX, amount));
        int delta = wanted - viewSettings().batchMultiplier();
        if (delta != 0) {
            sendAction(ProcessingActionMessage.ADJUST_BATCH, 0, 0, delta);
        }
    }

    private void commitBatch() {
        String typed = batchText;
        batchText = null;
        if (typed != null && !typed.isEmpty()) {
            setBatch(Integer.parseInt(typed));
        }
    }

    private void stepPriority(int direction) {
        sendAction(ProcessingActionMessage.ADJUST_PRIORITY, 0, 0, direction * (isShiftKeyDown() ? 10 : 1));
    }

    @Override
    protected void keyTyped(char typed, int key) {
        if (batchText == null) {
            super.keyTyped(typed, key);
        } else if (key == Keyboard.KEY_ESCAPE) {
            batchText = null;
        } else if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
            commitBatch();
        } else if (key == Keyboard.KEY_BACK) {
            batchText = batchText.isEmpty() ? "" : batchText.substring(0, batchText.length() - 1);
        } else if (typed >= '0' && typed <= '9' && batchText.length() < 4) {
            batchText += typed;
        }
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
        ProcessingSettings shown = viewSettings();
        switch (index) {
            case TAB_ROUTING:
                return ProcessingModules.isRegistered(ProcessingSettings.MODULE_ROUTING) && hasRoutingModule();
            case TAB_SUPPLY:
                return ProcessingModules.isRegistered(ProcessingSettings.MODULE_SUPPLY) && hasSupplyModule()
                    && stationKind() == TableStation.NONE;
            case TAB_PATTERN:
                // Recipes left behind by a module that was taken out can still be deleted.
                return ProcessingModules.isRegistered(ProcessingSettings.MODULE_PATTERN)
                    && (hasPatternModule() || !usedSlots().isEmpty());
            case TAB_INFO:
                // Only a big machine built of many blocks has parts to list.
                ProcessingClientState.Snapshot state = snapshot();
                return state != null && !state.structureParts()
                    .isEmpty();
            default:
                return shown != null;
        }
    }

    /** With the machine page alone there is nothing to choose, so no tab is drawn, as in the original. */
    private List<Integer> visibleTabs() {
        List<Integer> result = new ArrayList<Integer>();
        for (int index = TAB_MAIN; index <= TAB_INFO; index++) {
            if (tabVisible(index)) {
                result.add(Integer.valueOf(index));
            }
        }
        if (result.size() == 1) {
            result.clear();
        }
        return result;
    }

    private int tabIndexAt(int mouseX, int mouseY) {
        if (mouseY < guiTop - ProcessingCalculatorLayout.TAB_UP || mouseY >= guiTop) {
            return -1;
        }
        List<Integer> visible = visibleTabs();
        for (int i = 0; i < visible.size(); i++) {
            int x = guiLeft + ProcessingCalculatorLayout.tabX(i);
            if (mouseX >= x && mouseX < x + ProcessingCalculatorLayout.TAB_W) {
                return visible.get(i)
                    .intValue();
            }
        }
        return -1;
    }

    @Override
    public ItemStack itemUnderMouse(int mouseX, int mouseY) {
        if (tab == TAB_MAIN) {
            int slot = recipeSlotAt(mouseX, mouseY);
            RecipeBook book = recipes();
            TaughtRecipe recipe = slot >= 0 && book != null ? book.get(slot) : null;
            if (recipe != null && recipe.output() != null) {
                ItemStack out = recipe.output()
                    .toStack(1);
                if (out != null && out.getItem() != null) {
                    return out;
                }
            }
            int module = moduleSlotAt(mouseX, mouseY);
            if (module >= 0 && module < MODULE_BITS.length) {
                int bit = MODULE_BITS[module];
                if (ProcessingModules.isRegistered(bit)) {
                    return new ItemStack(ProcessingModules.item(bit), 1);
                }
            }
        }
        return null;
    }

    private static String tabKey(int index) {
        return index == TAB_ROUTING ? "routing"
            : index == TAB_SUPPLY ? "supply" : index == TAB_PATTERN ? "pattern" : index == TAB_INFO ? "info" : "main";
    }

    private ItemStack tabIcon(int index) {
        if (index == TAB_INFO) {
            return new ItemStack(Items.map);
        }
        if (index != TAB_MAIN) {
            return new ItemStack(ProcessingModules.item(MODULE_BITS[index - 1]), 1);
        }
        ItemStack front = machineStack();
        World world = clientWorld();
        return front != null ? front : new ItemStack(world.getBlock(menu.x(), menu.y(), menu.z()));
    }

    /** The chosen tab is joined to the window, the others stand behind it. */
    private void drawTabs(int mouseX, int mouseY, boolean chosen) {
        List<Integer> visible = visibleTabs();
        int over = tabIndexAt(mouseX, mouseY);
        for (int i = 0; i < visible.size(); i++) {
            int index = visible.get(i)
                .intValue();
            if ((index == tab) != chosen) {
                continue;
            }
            int x = guiLeft + ProcessingCalculatorLayout.tabX(i);
            int y = guiTop - ProcessingCalculatorLayout.TAB_UP + (chosen ? 0 : 2);
            SccGui.tab(x, y, ProcessingCalculatorLayout.TAB_W, chosen ? 22 : 20, chosen, over == index);
            if (chosen) {
                SccGui.rect(x + 1, guiTop, x + ProcessingCalculatorLayout.TAB_W - 1, guiTop + 2, SccGui.HEADER_TOP);
            }
            icon(tabIcon(index), x + 5, y + (chosen ? 3 : 2));
        }
    }

    private void icon(ItemStack stack, int x, int y) {
        if (stack != null && stack.getItem() != null) {
            SccGui.item(itemRender, fontRendererObj, mc.getTextureManager(), stack, x, y);
        }
    }

    private int moduleSlotY() {
        return stationKind() == TableStation.NONE ? ProcessingCalculatorLayout.MODULES_Y
            : ProcessingCalculatorLayout.MODULES_Y - 20;
    }

    private int moduleSlotAt(int mouseX, int mouseY) {
        for (int i = 0; tab == TAB_MAIN && i < MODULE_BITS.length; i++) {
            if (ProcessingModules.isRegistered(MODULE_BITS[i])
                && inside(mouseX, mouseY, ProcessingCalculatorLayout.moduleSlotX(i), moduleSlotY() - 1, 18, 18)) {
                return i;
            }
        }
        return -1;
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
        CustomRecipeScreen.requestOpen(menu.x(), menu.y(), menu.z(), slot);
        sendAction(ProcessingActionMessage.OPEN_CUSTOM_EDITOR, slot, 0, 0);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (machineTierTab != null && machineTierTab.mouseClicked(guiLeft, guiTop, mouseX, mouseY, mouseButton)) {
            return;
        }
        if (batchText != null && !batchButton.isOver(mouseX, mouseY)) {
            commitBatch();
        }
        if (mouseButton == 0) {
            int clickedTab = tabIndexAt(mouseX, mouseY);
            if (clickedTab >= 0) {
                tab = clickedTab;
                SccButton.clickSound();
                return;
            }
            int module = moduleSlotAt(mouseX, mouseY);
            if (module >= 0) {
                handleModuleClick(module);
                return;
            }
        }
        if (tab == TAB_MAIN && mouseButton == 1) {
            if (!stationItemButton.isHidden() && stationItemButton.isOver(mouseX, mouseY)) {
                clearStationKey(0);
                return;
            }
            if (!stationExtraButton.isHidden() && stationExtraButton.isOver(mouseX, mouseY)) {
                clearStationKey(1);
                return;
            }
            if (!dilationButton.isHidden() && dilationButton.isOver(mouseX, mouseY)) {
                sendAction(ProcessingActionMessage.CYCLE_DILATION, -1, 0, 0);
                return;
            }
            if (!priorityButton.isHidden() && priorityButton.isOver(mouseX, mouseY)) {
                SccButton.clickSound();
                stepPriority(-1);
                return;
            }
            if (inside(mouseX, mouseY, 14, 20, 118, 30)) {
                openMachinePicker();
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

    private void handleModuleClick(int index) {
        int bit = MODULE_BITS[index];
        ProcessingSettings shown = viewSettings();
        int carriedBit = ProcessingModules.bitOf(mc.thePlayer.inventory.getItemStack());
        if (carriedBit != 0) {
            // Every one of the slots takes the module in the hand; it finds its own place.
            if (!shown.hasModule(carriedBit)) {
                sendAction(ProcessingActionMessage.INSTALL_MODULE, carriedBit, 0, 0);
            }
        } else if (!shown.hasModule(bit)) {
            // The server looks in the inventory first and then in the storage.
            sendAction(ProcessingActionMessage.INSTALL_MODULE, bit, 0, 0);
        } else if (isShiftKeyDown()) {
            sendAction(ProcessingActionMessage.REMOVE_MODULE, bit, 0, 0);
        } else {
            return;
        }
        SccButton.clickSound();
    }

    @Override
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && mc != null && tab == TAB_MAIN) {
            int mouseX = Mouse.getEventX() * width / mc.displayWidth;
            int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            int direction = wheel > 0 ? 1 : -1;
            if (!batchButton.isHidden() && batchButton.isOver(mouseX, mouseY)) {
                batchText = null;
                setBatch(
                    viewSettings().batchMultiplier() + direction * (isCtrlKeyDown() ? 64 : isShiftKeyDown() ? 8 : 1));
                return;
            }
            if (!priorityButton.isHidden() && priorityButton.isOver(mouseX, mouseY)) {
                stepPriority(direction);
                return;
            }
        }
        if (wheel != 0 && mc != null && tab == TAB_INFO) {
            int mouseX = Mouse.getEventX() * width / mc.displayWidth;
            int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            int lx = mouseX - guiLeft;
            int ly = mouseY - guiTop;
            if (lx >= 0 && lx < xSize && ly >= 16 && ly < ProcessingCalculatorMenu.INV_Y) {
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
            if (lx >= 0 && lx < xSize && ly >= 16 && ly < ProcessingCalculatorLayout.PATTERN_NEW_Y + 20) {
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
        if (!tabVisible(tab)) {
            tab = TAB_MAIN;
        }
        int left = guiLeft;
        int top = guiTop;
        drawTabs(mouseX, mouseY, false);
        SccGui.panel(left, top, IMAGE_W, IMAGE_H, SccGui.BG);
        SccGui.header(left + 1, top + 1, IMAGE_W - 2, 14);
        drawTabs(mouseX, mouseY, true);
        updateButtons(shown);
        if (tab == TAB_MAIN) {
            drawStage(left + 7, top + 17, IMAGE_W - 14, 50);
            renderModules(shown);
            renderStation();
            SccGui.rect(left + 8, top + statusY() - 3, left + IMAGE_W - 8, top + statusY() - 2, SccGui.HEADER_LINE);
        } else if (tab == TAB_SUPPLY) {
            renderSupply(left, top);
        } else if (tab == TAB_PATTERN) {
            renderPattern(left, top, shown, mouseX, mouseY);
        }
        SccGui.slotsAround(left + ProcessingCalculatorLayout.SLOT_X, top + ProcessingCalculatorMenu.INV_Y, 9, 3);
        SccGui.slotsAround(left + ProcessingCalculatorLayout.SLOT_X, top + ProcessingCalculatorMenu.HOTBAR_Y, 9, 1);
    }

    private int statusY() {
        return stationKind() == TableStation.NONE ? ProcessingCalculatorLayout.STATUS_Y
            : ProcessingCalculatorLayout.STATION_STATUS_Y;
    }

    /** The machine in a ring on the left, the network on the right, and the job travelling between them. */
    private void drawStage(int x, int y, int width, int height) {
        int rgb = frameRgb() & 0xFFFFFF;
        StarFx.stage(x, y, width, height, rgb, menu.x() * 31L + menu.y() * 17L + menu.z() * 13L);
        float time = StarFx.time();
        String status = statusName();
        boolean running = working();
        boolean blocked = running && showsReasonStatus(status) || status.startsWith("FAILED");
        ItemStack front = machineStack();
        int cx = guiLeft + 23;
        int cy = guiTop + 33;
        int period = Math.max(10, tier().ticksPerOperation());
        long round = (long) (time / period);
        float part = time % period / period;
        float wave = (float) Math.sin(time * 0.2F);
        int amber = 0xF2C14E;
        StarFx.glow(cx, cy, 20, running ? rgb : blocked ? amber : 0x5D6D7A, running ? 0.8F + 0.2F * wave : 0.35F);
        StarFx.disc(cx, cy, 15, 0xC0101822);
        StarFx.ring(cx, cy, 15, StarFx.argb(front == null ? 0x8A95A8 : blocked ? amber : rgb, 0.4F));
        if (front != null && running && !blocked) {
            StarFx.arc(cx, cy, 15, 0.0F, Math.max(0.02F, part), rgb, 1.0F);
        }
        StarFx.corners(cx - 12, cy - 12, 24, 24, 4, StarFx.argb(running ? 0xFFFFFF : rgb, running ? 0.75F : 0.45F));

        int nx = x + width - 12;
        int ny = y + height - 17;
        float light = running ? 0.7F + 0.3F * wave : 0.3F;
        StarFx.glow(nx, ny, 10, rgb, light);
        StarFx.ring(nx, ny, 7, StarFx.argb(rgb, 0.4F));
        StarFx.disc(nx, ny, 3, StarFx.argb(rgb, 0.5F + 0.3F * light));
        StarFx.disc(nx, ny, 1, StarFx.argb(0xFFFFFF, 0.8F));
        int from = cx + 17;
        int to = nx - 9;
        int in = ny - 5;
        int out = ny + 6;
        int green = 0x7BD88F;
        SccGui.rect(from, in, to, in + 1, StarFx.argb(rgb, running ? 0.45F : 0.15F));
        SccGui.rect(from, out, to, out + 1, StarFx.argb(green, running ? 0.45F : 0.12F));

        SccGui.slot(guiLeft + 14, guiTop + 24);
        icon(front, guiLeft + 15, guiTop + 25);
        if (!running || blocked) {
            return;
        }
        ProcessingClientState.Snapshot state = snapshot();
        int inputs = state == null ? 0
            : state.goingIn()
                .size();
        for (int i = 0; i < 3; i++) {
            float along = (part + i / 3.0F) % 1.0F;
            int at = to - Math.round((to - from) * along);
            if (inputs == 0) {
                StarFx.disc(at, in, 1, StarFx.argb(rgb, Math.min(1.0F, Math.min(along, 1.0F - along) * 10.0F)));
            } else {
                smallIcon(
                    state.goingIn()
                        .get((int) ((round + i) % inputs))
                        .toStack(1),
                    at,
                    in);
            }
        }
        int at = from + Math.round((to - from) * part);
        for (int i = 1; i <= 8 && at - i * 2 >= from; i++) {
            SccGui.rect(at - i * 2, out, at - i * 2 + 2, out + 1, StarFx.argb(green, 0.5F * (1.0F - i / 8.0F)));
        }
        if (state == null || state.making() == null) {
            StarFx.disc(at, out, 2, 0xFFB8F0C4);
        } else {
            smallIcon(
                state.making()
                    .toStack(1),
                at,
                out);
        }
    }

    private void smallIcon(ItemStack stack, int centerX, int centerY) {
        GL11.glPushMatrix();
        GL11.glTranslatef(centerX - 5, centerY - 5, 0.0F);
        GL11.glScalef(0.625F, 0.625F, 1.0F);
        icon(stack, 0, 0);
        GL11.glPopMatrix();
    }

    private void renderModules(ProcessingSettings shown) {
        for (int i = 0; i < MODULE_BITS.length; i++) {
            if (!ProcessingModules.isRegistered(MODULE_BITS[i])) {
                continue;
            }
            int x = guiLeft + ProcessingCalculatorLayout.moduleSlotX(i);
            int y = guiTop + moduleSlotY() - 1;
            SccGui.slot(x, y);
            icon(new ItemStack(ProcessingModules.item(MODULE_BITS[i]), 1), x + 1, y + 1);
            if (!shown.hasModule(MODULE_BITS[i])) {
                // What is missing shows as a shadow of itself.
                SccGui.aboveItem(
                    () -> SccGui.rect(x + 1, y + 1, x + 17, y + 17, SccGui.argb(SccGui.SLOT_BG & 0xFFFFFF, 0.7F)));
            }
        }
    }

    private void renderStation() {
        int kind = stationKind();
        if (kind == TableStation.NONE) {
            return;
        }
        TableStation station = stationConfig();
        int x = guiLeft + 8;
        int y = guiTop + ProcessingCalculatorLayout.STATION_Y - 2;
        SccGui.slot(x, y);
        icon(
            station.item() == null ? null
                : station.item()
                    .toStack(1),
            x + 1,
            y + 1);
        if (kind == TableStation.ANVIL) {
            SccGui.slot(x, y + 20);
            icon(
                station.extra() == null ? null
                    : station.extra()
                        .toStack(1),
                x + 1,
                y + 21);
        }
    }

    private void renderPattern(int left, int top, ProcessingSettings shown, int mouseX, int mouseY) {
        List<Integer> used = usedSlots();
        RecipeBook book = recipes();
        RenderHelper.enableGUIStandardItemLighting();
        try {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            for (int row = 0; row < PATTERN_ROWS; row++) {
                int index = patternScroll + row;
                int y = top + ProcessingCalculatorLayout.PATTERN_ROW_Y + row * 20;
                if (index >= used.size()) {
                    continue;
                }
                SccGui.inset(left + 8, y, 120, 18);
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

    private void updateButtons(ProcessingSettings shown) {
        boolean ready = settings() != null;
        boolean main = tab == TAB_MAIN;
        int kind = stationKind();
        boolean station = main && kind != TableStation.NONE;
        for (SccButton button : new SccButton[] { detectButton, manualButton, autoPullButton, autoDrainButton,
            lockButton, reverseButton }) {
            button.hidden(!main);
            button.active(ready);
        }
        detectButton.describe(tr("scc_processing.gui.detect"), null, tr("scc_processing.gui.detect.tip"));
        manualButton.selected(manualPick());
        manualButton.describe(
            tr("scc_processing.gui.manual"),
            manualPick() ? shownMachineName() : null,
            tr("scc_processing.gui.manual.tip"));
        autoPullButton.selected(shown.autoPull());
        autoPullButton.describe(
            tr("scc_processing.gui.auto_pull"),
            tr(
                shown.pullsFromAny() ? "scc_processing.gui.on"
                    : shown.autoPull() ? "scc_processing.gui.on.known" : "scc_processing.gui.off"),
            tr("scc_processing.gui.auto_pull.tip"));
        autoDrainButton.selected(shown.autoDrain());
        autoDrainButton.describe(
            tr("scc_processing.gui.auto_drain"),
            tr(
                shown.drainsFromAny() ? "scc_processing.gui.on"
                    : shown.autoDrain() ? "scc_processing.gui.on.known" : "scc_processing.gui.off"),
            tr("scc_processing.gui.auto_drain.tip"));
        lockButton.icon(lockIcon(shown.lockMode()));
        lockButton.describe(
            tr("scc_processing.gui.lock"),
            tr(
                "scc_processing.gui.lock." + shown.lockMode()
                    .id()),
            tr("scc_processing.gui.lock.tip"));
        reverseButton.selected(shown.reverseInsert());
        reverseButton.describe(
            tr("scc_processing.gui.reverse"),
            tr(shown.reverseInsert() ? "scc_processing.gui.on" : "scc_processing.gui.off"),
            tr("scc_processing.gui.reverse.tip"));
        int step = dilationStep();
        dilationButton.hidden(!main || tier() != SccTier.SINGULARITY);
        dilationButton.selected(step > 0);
        dilationButton.describe(
            tr("scc_processing.gui.dilation"),
            chrononStarved() ? tr("scc_processing.gui.dilation.starved")
                : step <= 0 ? tr("scc_processing.gui.off")
                    : tr("scc_processing.gui.dilation.state", Integer.valueOf(ProcessingDilation.factor(step))),
            tr("scc_processing.gui.dilation.tip", Integer.valueOf(chrononCost())));

        batchButton.hidden(!main || station);
        batchButton.active(ready);
        batchButton.label(batchText != null ? batchText + "_" : "x" + shown.batchMultiplier());
        batchButton.selected(batchText != null || shown.batchMultiplier() > 1);
        batchButton.describe(
            tr("scc_processing.gui.batch", Integer.valueOf(shown.batchMultiplier())),
            null,
            tr("scc_processing.gui.batch.tip") + " " + tr("scc_processing.gui.batch.click"));
        priorityButton.hidden(!main || station);
        priorityButton.active(ready);
        priorityButton.label(Integer.toString(shown.priority()));
        priorityButton.selected(shown.priority() != 0);
        priorityButton.describe(
            tr("scc_processing.gui.priority", Integer.valueOf(shown.priority())),
            null,
            tr("scc_processing.gui.priority.tip") + " " + tr("scc_processing.gui.priority.click"));

        boolean enchant = station && kind == TableStation.ENCHANT;
        stationItemButton.hidden(!station);
        stationMinusButton.hidden(!station);
        stationPlusButton.hidden(!station);
        stationExtraButton.hidden(!station || enchant);
        stationSlotButton.hidden(!enchant);
        if (station) {
            TableStation st = stationConfig();
            String item = st.item() == null ? null : displayKey(st.item());
            String extra = st.extra() == null ? null : displayKey(st.extra());
            stationItemButton.label(item == null ? tr("scc_processing.gui.station.item") : item);
            stationItemButton
                .describe(tr("scc_processing.gui.station.item"), item, tr("scc_processing.gui.station.item.tip"));
            stationExtraButton.label(extra == null ? tr("scc_processing.gui.station.extra") : extra);
            stationExtraButton
                .describe(tr("scc_processing.gui.station.extra"), extra, tr("scc_processing.gui.station.extra.tip"));
            String amount = tr(
                enchant ? "scc_processing.gui.station.keep" : "scc_processing.gui.station.levels",
                Integer.valueOf(enchant ? st.keep() : st.maxLevels()));
            stationMinusButton.describe(amount, null, tr("scc_processing.gui.station.minus.tip"));
            stationPlusButton.describe(
                amount,
                null,
                tr(enchant ? "scc_processing.gui.station.keep.tip" : "scc_processing.gui.station.levels.tip"));
            stationSlotButton.label(tr("scc_processing.gui.station.slot." + st.slotMode()));
            stationSlotButton.describe(
                tr("scc_processing.gui.station.slot"),
                tr("scc_processing.gui.station.slot." + st.slotMode()),
                tr("scc_processing.gui.station.slot.tip"));
        }

        jeiButton.hidden(tab != TAB_PATTERN);
        jeiButton.icon("eye", shown.alsoJei());
        jeiButton.describe(
            tr("scc_processing.gui.custom.jei"),
            tr(shown.alsoJei() ? "scc_processing.gui.custom.jei.on" : "scc_processing.gui.custom.jei.off"),
            tr("scc_processing.gui.custom.jei.tip"));
        overviewButton.hidden(tab != TAB_INFO);
        overviewButton.describe(tr("scc_processing.gui.overview"), null, tr("scc_processing.gui.overview.tip"));

        int route = ROUTE_KINDS[routeKind];
        for (int f = 0; f < SideModes.FACES; f++) {
            sideButtons[f].hidden(tab != TAB_ROUTING);
            sideButtons[f].describe(
                tr("scc_processing.gui.routing.side", tr(FACE_KEYS[f])),
                tr(modeNameKey(sideMode(shown, f))) + " - " + tr(kindNameKey(route)),
                tr("scc_processing.gui.routing.side.tip"));
        }
        for (int k = 0; k < kindButtons.length; k++) {
            kindButtons[k].hidden(tab != TAB_ROUTING);
            kindButtons[k].selected(k == routeKind);
            kindButtons[k].describe(tr(kindNameKey(ROUTE_KINDS[k])), null, tr("scc_processing.gui.routing.kind.tip"));
        }
        autoSidesButton.hidden(tab != TAB_ROUTING);
        autoSidesButton.describe(
            tr("scc_processing.gui.routing.all_auto"),
            tr(kindNameKey(route)),
            tr("scc_processing.gui.routing.auto.click"));
        if (fuelButton != null) {
            boolean supplyTab = tab == TAB_SUPPLY;
            boolean fluid = shown.fuelFluid() != null;
            fuelButton.hidden(!supplyTab);
            fuelButton.active(ready);
            fuelButton.describe(
                tr("scc_processing.gui.supply.fuel"),
                fuelName(shown),
                tr("scc_processing.gui.supply.fuel.tip"));
            String keeps = keepText(shown);
            fuelMinus.hidden(!supplyTab);
            fuelMinus.active(
                ready && (fluid ? shown.fuelFluidKeep() > ProcessingSettings.FUEL_FLUID_KEEP_MIN
                    : shown.fuelKeep() > ProcessingSettings.FUEL_KEEP_MIN));
            fuelMinus.describe(keeps, null, tr("scc_processing.gui.supply.amount.tip"));
            fuelPlus.hidden(!supplyTab);
            fuelPlus.active(
                ready && (fluid ? shown.fuelFluidKeep() < ProcessingSettings.FUEL_FLUID_KEEP_MAX
                    : shown.fuelKeep() < ProcessingSettings.FUEL_KEEP_MAX));
            fuelPlus.describe(keeps, null, tr("scc_processing.gui.supply.amount.tip"));
            energyButton.hidden(!supplyTab);
            energyButton.active(ready);
            energyButton.selected(shown.fuelEnergy());
            energyButton.describe(
                tr("scc_processing.gui.supply.fe"),
                tr(shown.fuelEnergy() ? "scc_processing.gui.on" : "scc_processing.gui.off"),
                tr("scc_processing.gui.supply.fe.tip"));
        }
    }

    private int sideMode(ProcessingSettings shown, int face) {
        int kind = ROUTE_KINDS[routeKind];
        return shown.sides()
            .manual(kind)
                ? shown.sides()
                    .get(kind, face)
                : SideModes.AUTO;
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
            text().text(tr("scc_processing.info.empty"), 8, 19, IMAGE_W - 16, SccGui.MUTED);
            return;
        }
        String block = state.structureBlock();
        if (block.isEmpty()) {
            block = blockDisplayName(state.targetBlock());
        } else {
            block = blockDisplayName(block);
        }
        String title = tr("scc_processing.info.title", block.isEmpty() ? tr("scc_processing.gui.nomachine") : block);
        text().text(title, 8, 19, IMAGE_W - 16 - 22, SccGui.TEXT);
        String stateKey = state.structureState();
        String stateText = stateKey.isEmpty() ? tr("scc_processing.info.empty") : tr(stateKey);
        int stateColor = "scc_processing.structure.formed".equals(stateKey) ? SccGui.GOOD : SccGui.WARN;
        text().text(tr("scc_processing.info.state", stateText), 8, 30, IMAGE_W - 16, stateColor);
        List<ProcessingClientState.StructurePart> parts = state.structureParts();
        if (parts.isEmpty()) {
            text().text(tr("scc_processing.info.empty"), 8, 45, IMAGE_W - 16, SccGui.MUTED);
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
            int y = 45 + row * 10;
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
            text().text(line, 8, y, IMAGE_W - 16, SccGui.TEXT);
        }
        if (parts.size() > INFO_ROWS) {
            text().text(
                tr(
                    "scc_processing.info.scroll",
                    Integer.valueOf(infoScroll + 1),
                    Integer.valueOf(Math.min(parts.size(), infoScroll + INFO_ROWS)),
                    Integer.valueOf(parts.size())),
                8,
                ProcessingCalculatorLayout.INFO_SCROLL_Y,
                IMAGE_W - 16,
                SccGui.MUTED);
        }
    }

    @Override
    protected void drawWindowForeground(int mouseX, int mouseY) {
        super.drawWindowForeground(mouseX, mouseY);
        ProcessingSettings shown = viewSettings();
        if (tab == TAB_INFO) {
            drawInfoTab();
        } else if (tab == TAB_ROUTING) {
            drawRoutingTab(shown);
        } else if (tab == TAB_SUPPLY) {
            drawSupplyTab(shown);
        } else if (tab == TAB_PATTERN) {
            drawPatternTab();
        } else {
            drawMachineTab();
        }
    }

    private void drawMachineTab() {
        boolean found = machineStack() != null || manualPick();
        int station = stationKind();
        text().text(
            shownMachineName(),
            ProcessingCalculatorLayout.NAME_X,
            ProcessingCalculatorLayout.NAME_Y,
            ProcessingCalculatorLayout.NAME_W,
            found ? SccGui.GOOD : SccGui.BAD);
        if (found) {
            text().text(
                tr(
                    station != TableStation.NONE ? "scc_processing.gui.ready.station"
                        : manualPick() ? "scc_processing.gui.ready.manual" : "scc_processing.gui.ready"),
                ProcessingCalculatorLayout.NAME_X,
                ProcessingCalculatorLayout.NAME_Y + 10,
                ProcessingCalculatorLayout.NAME_W,
                StarFx.onStage(SccGui.MUTED));
        }
        text().text(
            tr("scc_processing.gui.modules"),
            8,
            moduleSlotY() + 4,
            ProcessingCalculatorLayout.moduleSlotX(0) - 12,
            SccGui.MUTED);
        if (station == TableStation.NONE) {
            text()
                .text(tr("scc_processing.gui.batch.name"), 8, ProcessingCalculatorLayout.BATCH_Y + 3, 40, SccGui.MUTED);
            text().text(
                tr("scc_processing.gui.priority.name"),
                ProcessingCalculatorLayout.PRIORITY_LABEL_X,
                ProcessingCalculatorLayout.BATCH_Y + 3,
                ProcessingCalculatorLayout.PRIORITY_LABEL_W,
                SccGui.MUTED);
        } else {
            TableStation st = stationConfig();
            text().centered(
                Integer.toString(station == TableStation.ENCHANT ? st.keep() : st.maxLevels()),
                ProcessingCalculatorLayout.STATION_MINUS_X + 14,
                ProcessingCalculatorLayout.STATION_Y + 3,
                ProcessingCalculatorLayout.STATION_PLUS_X - ProcessingCalculatorLayout.STATION_MINUS_X - 14,
                st.item() == null ? SccGui.MUTED : SccGui.ACCENT);
        }
        List<String> now = statusLines();
        int width = IMAGE_W - 16;
        String head = tr("scc_processing.gui.now") + " ";
        int headWidth = fontRendererObj.getStringWidth(head);
        text().text(head, 8, statusY(), headWidth, SccGui.MUTED);
        text().text(now.get(0), 8 + headWidth, statusY(), width - headWidth, statusColor());
        if (now.size() > 1 && station == TableStation.NONE) {
            text().text(now.get(1), 8, statusY() + 10, width, SccGui.ACCENT);
        }
    }

    private int statusColor() {
        String status = statusName();
        if (stationKind() != TableStation.NONE) {
            int level = stationConfig().statusLevel();
            return level >= 2 ? SccGui.BAD : level == 1 ? SccGui.GOOD : SccGui.MUTED;
        }
        if (status.startsWith("FAILED") || status.equals("STORAGE_FULL")) {
            return SccGui.BAD;
        }
        return showsReasonStatus(status) ? SccGui.WARN : working() ? SccGui.GOOD : SccGui.TEXT;
    }

    /** What happens now: the state first, then the amounts or the reason. */
    private List<String> statusLines() {
        List<String> lines = new ArrayList<String>();
        int kind = stationKind();
        if (kind != TableStation.NONE) {
            TableStation st = stationConfig();
            String key = st.statusKey();
            if (key == null || key.isEmpty()) {
                key = kind == TableStation.ENCHANT ? "scc_processing.station.enchant.idle"
                    : "scc_processing.station.anvil.idle";
            }
            lines.add(stationStatusTakesArg(key) ? tr(key, Integer.valueOf(st.statusArg())) : tr(key));
            return lines;
        }
        String status = statusName();
        // The reason says more than the state, and only one of them fits the line.
        lines.add(showsReasonStatus(status) && !message().isEmpty() ? message() : tr(statusKey(status)));
        if (working() || status.equals("DONE")) {
            long eta = etaTicks();
            lines.add(
                eta >= 0L
                    ? tr(
                        "scc_processing.gui.progress_eta",
                        Long.valueOf(delivered()),
                        Long.valueOf(target()),
                        ProcessingTime.formatTicks(eta))
                    : tr("scc_processing.gui.progress", Long.valueOf(delivered()), Long.valueOf(target())));
        }
        return lines;
    }

    private void drawPatternTab() {
        RecipeBook book = recipes();
        int used = book == null ? 0 : book.count(tier());
        text().text(
            tr("scc_processing.gui.proc.recipes.title", Integer.valueOf(used), Integer.valueOf(slotsForTier())),
            8,
            ProcessingCalculatorLayout.PATTERN_TITLE_Y,
            IMAGE_W - 16,
            SccGui.ACCENT);
        if (used == 0) {
            text().wrapped(tr("scc_processing.gui.proc.recipes.none"), 8, 34, IMAGE_W - 16, 2, SccGui.MUTED, 9);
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
                int y = ProcessingCalculatorLayout.PATTERN_ROW_Y + row * ProcessingCalculatorLayout.PATTERN_ROW_STEP;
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
    }

    private static int modeColor(int mode) {
        switch (mode) {
            case SideModes.IN:
                return 0xFF4F8DF5;
            case SideModes.OUT:
                return 0xFFF29B4B;
            case SideModes.BOTH:
                return 0xFF58C98A;
            case SideModes.FUEL:
                return 0xFFD9573F;
            default:
                return SccGui.BORDER;
        }
    }

    /** The unfolded machine: every side stands where it is on the block, in the colour of its use. */
    private void drawRoutingTab(ProcessingSettings shown) {
        text().text(shownMachineName(), 8, 19, IMAGE_W - 16, SccGui.TEXT);
        World world = clientWorld();
        TileEntityProcessingCalculator tile = clientTile();
        Block front = tile == null || machineStack() == null ? null
            : world.getBlock(tile.targetX(), tile.targetY(), tile.targetZ());
        for (int f = 0; f < SideModes.FACES; f++) {
            int x = ProcessingCalculatorLayout.sideX(f);
            int y = ProcessingCalculatorLayout.sideY(f);
            int size = ProcessingCalculatorLayout.SIDE_CELL;
            int mode = sideMode(shown, f);
            IIcon face = null;
            try {
                face = front == null ? null : front.getIcon(world, tile.targetX(), tile.targetY(), tile.targetZ(), f);
            } catch (Throwable ignored) {
                // A foreign block without a picture for this side keeps the plain button.
            }
            if (face != null) {
                mc.getTextureManager()
                    .bindTexture(TextureMap.locationBlocksTexture);
                GL11.glColor4f(0.5F, 0.5F, 0.5F, 1.0F);
                drawTexturedModelRectFromIcon(x + 2, y + 2, face, size - 4, size - 4);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            }
            int color = modeColor(mode);
            SccGui.rect(x, y, x + size, y + 2, color);
            SccGui.rect(x, y + size - 2, x + size, y + size, color);
            SccGui.rect(x, y + 2, x + 2, y + size - 2, color);
            SccGui.rect(x + size - 2, y + 2, x + size, y + size - 2, color);
            String label = tr(modeShortKey(mode));
            fontRendererObj.drawStringWithShadow(
                label,
                x + (size - fontRendererObj.getStringWidth(label)) / 2 + 1,
                y + 8,
                mode == SideModes.OFF ? 0xFF9AA4B2 : 0xFFFFFFFF);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
        text().wrapped(
            tr("scc_processing.gui.routing.hint"),
            8,
            ProcessingCalculatorLayout.ROUTING_HINT_Y,
            IMAGE_W - 16,
            4,
            SccGui.MUTED,
            9);
    }

    private static String keepText(ProcessingSettings shown) {
        return shown.fuelFluid() != null ? tr("scc_processing.gui.supply.keep_fluid", SccGui.num(shown.fuelFluidKeep()))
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
            fluid
                ? shown.fuelFluidKeep() % 1000 == 0 ? shown.fuelFluidKeep() / 1000 + "B"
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
        if (machineTierTab != null) {
            machineTierTab.draw(this, fontRendererObj, guiLeft, guiTop, mouseX, mouseY);
        }
        if (modalOpen()) {
            return;
        }
        int hoveredTab = tabIndexAt(mouseX, mouseY);
        if (hoveredTab >= 0) {
            String key = "scc_processing.tab." + tabKey(hoveredTab);
            drawTooltip(Arrays.asList("\u00a7f" + tr(key), "\u00a77" + tr(key + ".tip")), mouseX, mouseY);
            return;
        }
        int module = moduleSlotAt(mouseX, mouseY);
        if (module >= 0) {
            boolean in = viewSettings().hasModule(MODULE_BITS[module]);
            drawTooltip(
                Arrays.asList(
                    "\u00a7f" + tr("scc_processing.module." + MODULE_KEYS[module]),
                    (in ? "\u00a76" : "\u00a7b")
                        + tr(in ? "scc_processing.module.in" : "scc_processing.module.missing"),
                    "\u00a77" + tr("scc_processing.module." + MODULE_KEYS[module] + ".tip"),
                    "\u00a78" + tr(in ? "scc_processing.module.remove" : "scc_processing.module.add")),
                mouseX,
                mouseY);
            return;
        }
        ProcessingClientState.Snapshot supply = tab == TAB_SUPPLY ? snapshot() : null;
        if (supply != null && supply.feRoom() > 0L
            && mouseX >= guiLeft + ProcessingCalculatorLayout.SUPPLY_BAR_X
            && mouseX < guiLeft + ProcessingCalculatorLayout.SUPPLY_BAR_X + ProcessingCalculatorLayout.SUPPLY_BAR_W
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
        if (tab == TAB_PATTERN) {
            for (int row = 0; row < PATTERN_ROWS; row++) {
                int index = patternScroll + row;
                int ly = mouseY - guiTop;
                int rowY = guiTop + ProcessingCalculatorLayout.PATTERN_ROW_Y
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
                && mouseY < guiTop + ProcessingCalculatorLayout.PATTERN_NEW_Y + ProcessingCalculatorLayout.PATTERN_NEW_H
                && mouseX >= guiLeft + ProcessingCalculatorLayout.PATTERN_NEW_X
                && mouseX
                    < guiLeft + ProcessingCalculatorLayout.PATTERN_NEW_X + ProcessingCalculatorLayout.PATTERN_NEW_W) {
                boolean full = usedSlots().size() >= slotsForTier();
                drawTooltip(
                    java.util.Collections.singletonList(
                        full ? "\u00a77" + tr("scc_processing.gui.proc.recipes.full", Integer.valueOf(slotsForTier()))
                            : "\u00a77" + tr("scc_processing.gui.proc.recipes.new.tip")),
                    mouseX,
                    mouseY);
                return;
            }
        }
        if (drawButtonTooltip(mouseX, mouseY) || drawRailTooltip(mouseX, mouseY)) {
            return;
        }
        if (tab == TAB_MAIN && inside(mouseX, mouseY, 14, 20, 118, 30)) {
            drawTooltip(
                Arrays.asList("\u00a7f" + shownMachineName(), "\u00a77" + tr("scc_processing.gui.manual.click")),
                mouseX,
                mouseY);
        } else if (tab == TAB_MAIN && inside(mouseX, mouseY, 8, statusY() - 1, IMAGE_W - 16, 22)) {
            List<String> lines = statusLines();
            lines.set(0, "\u00a7f" + lines.get(0));
            for (String line : jobDetailLines()) {
                lines.add("\u00a77" + line);
            }
            drawTooltip(lines, mouseX, mouseY);
        }
    }
}
