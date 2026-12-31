/*
 * Transfer Calculator window in the look of Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * adapted from de/scc/calculator/client/screen/TransferCalculatorScreen.java and SccIcons.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.block.TileEntityTransferCalculator;
import io.github.miguelsilvaporto.sccport.client.ItemUnderMouse;
import io.github.miguelsilvaporto.sccport.terminal.ItemCountText;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.TierUpgrades;
import io.github.miguelsilvaporto.sccport.transfer.FilterFluids;
import io.github.miguelsilvaporto.sccport.transfer.FilterList;
import io.github.miguelsilvaporto.sccport.transfer.SideModes;
import io.github.miguelsilvaporto.sccport.transfer.TransferActionMessage;
import io.github.miguelsilvaporto.sccport.transfer.TransferCalculatorMenu;
import io.github.miguelsilvaporto.sccport.transfer.TransferCalculatorNetwork;
import io.github.miguelsilvaporto.sccport.transfer.TransferClientState;
import io.github.miguelsilvaporto.sccport.transfer.TransferSettings;
import io.github.miguelsilvaporto.sccport.transfer.TransferTier;

@SideOnly(Side.CLIENT)
public final class TransferCalculatorScreen extends SccContainerScreen<TransferCalculatorMenu> implements ItemUnderMouse {

    private static final int IMAGE_W = 176;
    private static final int IMAGE_H = 230;
    private static final int FILTER_X = 8;
    private static final int FILTER_Y = 73;
    private static final int FILTER_COLS = 9;
    private static final int STATUS_Y = 129;
    private static final int STAGE_X = 7;
    private static final int STAGE_Y = 18;
    private static final int STAGE_W = 162;
    private static final int STAGE_H = 36;
    private static final int SIDE_CELL = 18;
    private static final int SIDE_TAB_Y = 56;
    private static final int SIDE_Y = 72;
    private static final int RATE_COLOR = 0xFF9FB3C8;
    private static final int DASH_COLOR = 0xFF8A95A8;

    /** Original screen order: UP, DOWN, NORTH, SOUTH, WEST, EAST (ForgeDirection ordinals). */
    private static final int[] SIDE_ORDER = { ForgeDirection.UP.ordinal(), ForgeDirection.DOWN.ordinal(),
        ForgeDirection.NORTH.ordinal(), ForgeDirection.SOUTH.ordinal(), ForgeDirection.WEST.ordinal(),
        ForgeDirection.EAST.ordinal() };

    private final TransferCalculatorMenu menu;
    private final TransferSettings fallback = new TransferSettings();
    private int page;
    private int shownMode = -1;
    private boolean sidesOpen;
    private int sideTab;
    private SccButton modeButton;
    private SccButton redstoneButton;
    private SccButton listButton;
    private SccButton craftButton;
    private SccButton energyButton;
    private SccButton sidesButton;
    private SccButton quietButton;
    private SccButton importTab;
    private SccButton exportTab;
    private final List<SccButton> sideTabs = new ArrayList<SccButton>();
    private final List<SccButton> sideCells = new ArrayList<SccButton>();
    private final List<SccButton> sideActions = new ArrayList<SccButton>();

    public TransferCalculatorScreen(TransferCalculatorMenu menu, InventoryPlayer inventory) {
        super(menu);
        this.menu = menu;
        this.xSize = IMAGE_W;
        this.ySize = IMAGE_H;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
        World world = clientWorld();
        if (world != null) {
            TransferClientState.remove(world, menu.x(), menu.y(), menu.z(), menu.side());
        }
    }

    private World clientWorld() {
        if (mc != null && mc.theWorld != null) {
            return mc.theWorld;
        }
        return menu.world();
    }

    private TransferClientState.Snapshot snapshot() {
        return TransferClientState.get(clientWorld(), menu.x(), menu.y(), menu.z(), menu.side());
    }

    private TileEntityTransferCalculator clientTile() {
        World world = clientWorld();
        if (world == null) {
            return null;
        }
        if (!world.blockExists(menu.x(), menu.y(), menu.z())) {
            return null;
        }
        net.minecraft.tileentity.TileEntity tile = world.getTileEntity(menu.x(), menu.y(), menu.z());
        return tile instanceof TileEntityTransferCalculator ? (TileEntityTransferCalculator) tile : null;
    }

    private TransferSettings settings() {
        TransferClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.settings();
        }
        TileEntityTransferCalculator tile = clientTile();
        return tile == null ? null : tile.settings();
    }

    private TransferSettings viewSettings() {
        TransferSettings current = settings();
        return current == null ? fallback : current;
    }

    private String status() {
        TransferClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.status() == null ? "" : state.status();
        }
        TileEntityTransferCalculator tile = clientTile();
        return tile == null || tile.status() == null ? "" : tile.status();
    }

    private SccTier tier() {
        TransferClientState.Snapshot state = snapshot();
        if (state != null && state.tierId() != null
            && !state.tierId()
                .isEmpty()) {
            return state.tier();
        }
        TileEntityTransferCalculator tile = clientTile();
        return tile == null ? SccTier.BASIC : tile.tier();
    }

    private int facing() {
        TransferClientState.Snapshot state = snapshot();
        if (state != null && state.facing() >= 0 && state.facing() <= 5) {
            return state.facing();
        }
        TileEntityTransferCalculator tile = clientTile();
        return tile == null ? ForgeDirection.NORTH.ordinal() : tile.facing();
    }

    private String targetBlockName() {
        TransferClientState.Snapshot state = snapshot();
        if (state != null && state.targetBlock() != null
            && !state.targetBlock()
                .isEmpty()) {
            return state.targetBlock();
        }
        World world = clientWorld();
        if (world == null) {
            return "";
        }
        ForgeDirection direction = ForgeDirection.getOrientation(facing());
        int tx = menu.x() + direction.offsetX;
        int ty = menu.y() + direction.offsetY;
        int tz = menu.z() + direction.offsetZ;
        if (!world.blockExists(tx, ty, tz)) {
            return "";
        }
        Block block = world.getBlock(tx, ty, tz);
        if (block == null || block.getMaterial() == net.minecraft.block.material.Material.air) {
            return "";
        }
        String name = Block.blockRegistry.getNameForObject(block);
        return name == null ? "" : name;
    }

    private ItemStack targetBlockItem() {
        String name = targetBlockName();
        if (name == null || name.isEmpty()) {
            return null;
        }
        Object object = Block.blockRegistry.getObject(name);
        if (!(object instanceof Block)) {
            return null;
        }
        Item item = Item.getItemFromBlock((Block) object);
        return item == null ? null : new ItemStack(item, 1, 0);
    }

    private static String tr(String key) {
        return StatCollector.translateToLocal(key);
    }

    private static String tr(String key, Object... args) {
        return StatCollector.translateToLocalFormatted(key, args);
    }

    private static String sideName(int direction) {
        switch (direction) {
            case 0:
                return tr("scc.side.down");
            case 1:
                return tr("scc.side.up");
            case 2:
                return tr("scc.side.north");
            case 3:
                return tr("scc.side.south");
            case 4:
                return tr("scc.side.west");
            default:
                return tr("scc.side.east");
        }
    }

    private static int[] sideCellOf(int direction) {
        int x = 8;
        int y = SIDE_Y;
        int cell = SIDE_CELL;
        switch (direction) {
            case 1:
                return new int[] { x + 3 * cell + 14, y };
            case 0:
                return new int[] { x + 3 * cell + 14, y + 2 * cell + 4 };
            case 2:
                return new int[] { x + cell + 2, y };
            case 3:
                return new int[] { x + cell + 2, y + 2 * cell + 4 };
            case 4:
                return new int[] { x, y + cell + 2 };
            default:
                return new int[] { x + 2 * cell + 4, y + cell + 2 };
        }
    }

    @Override
    protected boolean hasRail() {
        return true;
    }

    @Override
    protected String windowTitle() {
        return tr("scc.gui.transfer.title");
    }

    @Override
    protected int frameRgb() {
        SccTier current = tier();
        if (current == null || current == SccTier.BASIC) {
            return 0xE0A63A;
        }
        return current.color();
    }

    @Override
    protected String frameBadge() {
        SccTier current = tier();
        return current == null ? null : TierUpgrades.tierName(current);
    }

    @Override
    public void initGui() {
        super.initGui();
        clearRail();
        clearButtons();
        sideTabs.clear();
        sideCells.clear();
        sideActions.clear();
        page = 0;
        shownMode = -1;
        sidesOpen = false;
        sideTab = 0;

        modeButton = rail(new SccButton("", () -> sendAction(TransferActionMessage.CYCLE_MODE, 0, 0, 0, null)));
        redstoneButton = rail(new SccButton("", () -> sendAction(TransferActionMessage.CYCLE_REDSTONE, 0, 0, 0, null)));
        listButton = rail(new SccButton("", () -> sendAction(TransferActionMessage.TOGGLE_BLACKLIST, 0, 0, 0, null)));
        craftButton = rail(new SccButton("", () -> sendAction(TransferActionMessage.TOGGLE_CRAFT, 0, 0, 0, null)));
        energyButton = rail(new SccButton("", () -> sendAction(TransferActionMessage.TOGGLE_ENERGY, 0, 0, 0, null)));
        sidesButton = rail(new SccButton("", () -> sidesOpen = !sidesOpen).icon("area"));
        quietButton = rail(new SccButton("", () -> sendAction(TransferActionMessage.TOGGLE_QUIET, 0, 0, 0, null)));

        int half = (IMAGE_W - 16 - 2) / 2;
        importTab = addButton(
            new SccButton(tr("scc.gui.transfer.list.import"), () -> setPage(0)).tabStyle(true)
                .bounds(guiLeft + 8, guiTop + SIDE_TAB_Y, half, 14));
        exportTab = addButton(
            new SccButton(tr("scc.gui.transfer.list.export"), () -> setPage(1)).tabStyle(true)
                .bounds(guiLeft + 10 + half, guiTop + SIDE_TAB_Y, half, 14));
        buildSides();
    }

    private void buildSides() {
        int tabWidth = (IMAGE_W - 16 - 4) / 3;
        for (int kind = 0; kind < 2; kind++) {
            final int selectedKind = kind;
            SccButton tab = new SccButton(tr("scc.gui.sides.tab." + kind), () -> sideTab = selectedKind);
            tab.tabStyle(true)
                .bounds(guiLeft + 8 + kind * (tabWidth + 2), guiTop + SIDE_TAB_Y, tabWidth, 14);
            sideTabs.add(tab);
        }
        for (final int direction : SIDE_ORDER) {
            int[] cell = sideCellOf(direction);
            SccButton button = new SccButton(sideName(direction), () -> cycleSide(direction, false));
            button.bounds(guiLeft + cell[0], guiTop + cell[1], SIDE_CELL, SIDE_CELL);
            sideCells.add(button);
        }
        int actionsX = guiLeft + 8 + 54 + 40;
        int actionsY = guiTop + SIDE_Y + SIDE_CELL + 3;
        sideActions.add(
            new SccButton(tr("scc.gui.sides.all"), () -> sendSideAll(TransferActionMessage.CYCLE_ALL_SIDES, false))
                .icon("cycle")
                .bounds(actionsX, actionsY, 16, 16));
        sideActions.add(
            new SccButton(tr("scc.gui.sides.none"), () -> sendSideAll(TransferActionMessage.SIDES_OFF, false))
                .icon("sides_none")
                .bounds(actionsX + 18, actionsY, 16, 16));
        sideActions.add(
            new SccButton(tr("scc.gui.sides.res.reset"), () -> sendSideAll(TransferActionMessage.SIDES_AUTO, false))
                .icon("wand")
                .bounds(actionsX + 36, actionsY, 16, 16));
    }

    private void sendAction(int action, int a, int b, int c, ItemStack stack) {
        TransferCalculatorNetwork.sendAction(menu.x(), menu.y(), menu.z(), action, a, b, c, stack, mc.thePlayer);
    }

    private void setPage(int value) {
        page = value == 1 ? 1 : 0;
        sendAction(TransferActionMessage.SET_PAGE, page, 0, 0, null);
    }

    private void cycleSide(int direction, boolean backward) {
        TransferClientState.Snapshot state = snapshot();
        if (state != null) {
            state.settings()
                .sides()
                .cycle(sideTab, direction, backward);
        }
        sendAction(TransferActionMessage.CYCLE_SIDE, sideTab, direction, backward ? 1 : 0, null);
    }

    private void sendSideAll(int action, boolean backward) {
        TransferClientState.Snapshot state = snapshot();
        if (state != null) {
            SideModes sides = state.settings()
                .sides();
            if (action == TransferActionMessage.CYCLE_ALL_SIDES) {
                sides.cycleAll(sideTab, backward);
            } else if (action == TransferActionMessage.SIDES_OFF) {
                sides.allOff(sideTab);
            } else {
                sides.reset(sideTab);
            }
        }
        sendAction(action, sideTab, 0, backward ? 1 : 0, null);
    }

    private void followMode(TransferSettings settings) {
        if (settings == null) {
            return;
        }
        int mode = settings.mode()
            .id();
        if (mode != shownMode) {
            shownMode = mode;
            if (mode != 2) {
                int wanted = mode == 1 ? 1 : 0;
                if (page != wanted) {
                    page = wanted;
                    sendAction(TransferActionMessage.SET_PAGE, page, 0, 0, null);
                }
            }
        }
    }

    private void updateButtons(TransferSettings settings, String status) {
        TransferSettings shown = settings == null ? fallback : settings;
        followMode(settings);
        int mode = shown.mode()
            .id();
        boolean hasSettings = settings != null;

        modeButton.icon(mode == 1 ? "dir_out" : mode == 2 ? "dir_both" : "dir_in");
        modeButton.describe(
            tr("scc.gui.transfer.mode.title"),
            tr("scc.gui.transfer.mode." + mode),
            tr("scc.gui.transfer.mode.tip"));
        modeButton.active(hasSettings);

        int redstone = shown.redstone()
            .id();
        redstoneButton.icon(redstone == 1 ? "rs_high" : redstone == 2 ? "rs_low" : "rs_ignore");
        redstoneButton.describe(
            tr("scc.gui.redstone.title"),
            tr("scc.gui.redstone.state." + redstone),
            tr("scc.gui.transfer.redstone.tip"));
        redstoneButton.active(hasSettings);

        listButton.icon(shown.importBlacklist() ? "list_black" : "list_white");
        listButton.describe(
            tr("scc.gui.filter.title"),
            tr(shown.importBlacklist() ? "scc.gui.transfer.blacklist" : "scc.gui.transfer.whitelist"),
            tr("scc.gui.transfer.filtermode.tip"));
        listButton.active(hasSettings && mode != 1);

        craftButton.icon("craft", shown.craftExports());
        craftButton.selected(shown.craftExports());
        craftButton.describe(
            tr("scc.gui.transfer.autocraft.title"),
            tr(shown.craftExports() ? "scc.gui.transfer.autocraft.on" : "scc.gui.transfer.autocraft.off"),
            tr("scc.gui.transfer.autocraft.tip"));
        craftButton.active(hasSettings && mode != 0);

        energyButton.icon("energy", shown.energyMode());
        energyButton.selected(shown.energyMode());
        energyButton.describe(
            tr("scc.gui.transfer.energy.title"),
            tr(shown.energyMode() ? "scc.gui.state.on" : "scc.gui.state.off"),
            tr("scc.gui.transfer.energy.tip"));
        energyButton.active(hasSettings);

        boolean manual = shown.sides()
            .manual(SideModes.ITEMS)
            || shown.sides()
                .manual(SideModes.FLUIDS);
        sidesButton.selected(sidesOpen || manual);
        sidesButton.describe(
            tr("scc.gui.transfer.sides"),
            tr(manual ? "scc.gui.sides.res.manual" : "scc.gui.sides.res.auto"),
            tr("scc.gui.transfer.sides.tip"));
        sidesButton.active(hasSettings);

        boolean quiet = shown.quiet();
        quietButton.icon(quiet ? "sound_off" : "sound", !quiet);
        quietButton.selected(!quiet);
        quietButton.describe(
            tr("scc.gui.transfer.quiet.title"),
            tr(quiet ? "scc.gui.transfer.quiet.on.state" : "scc.gui.transfer.quiet.off.state"),
            tr(quiet ? "scc.gui.transfer.quiet.on" : "scc.gui.transfer.quiet.off"));
        quietButton.active(hasSettings && mode != 0);

        boolean tabsVisible = !sidesOpen;
        updateTab(importTab, 0, tabsVisible, settings, "scc.gui.transfer.list.import");
        updateTab(exportTab, 1, tabsVisible, settings, "scc.gui.transfer.list.export");

        for (int kind = 0; kind < sideTabs.size(); kind++) {
            SccButton tab = sideTabs.get(kind);
            tab.active(hasSettings);
            tab.selected(kind == sideTab);
            String state = tr(
                shown.sides()
                    .manual(kind) ? "scc.gui.sides.res.manual" : "scc.gui.sides.res.auto");
            tab.describe(tr("scc.gui.sides.tab." + kind), state, tr("scc.gui.sides.tab.tip"));
        }
        for (int i = 0; i < sideCells.size(); i++) {
            int direction = SIDE_ORDER[i];
            SccButton cell = sideCells.get(i);
            int faceMode = shown.sides()
                .get(sideTab, direction);
            int own = ForgeDirection.getOrientation(facing())
                .getOpposite()
                .ordinal();
            String state = shown.sides()
                .manual(sideTab) ? sideModeLabel(faceMode)
                    : (direction == own ? tr("scc.gui.transfer.side.auto.own") : tr("scc.gui.sides.off"));
            cell.describe(
                sideName(direction) + " - " + tr("scc.gui.sides.tab." + sideTab),
                state,
                tr(direction == own ? "scc.gui.transfer.side.own" : "scc.gui.transfer.side.tip"));
            cell.active(hasSettings);
        }
        sideActions.get(0)
            .describe(tr("scc.gui.sides.all"), null, tr("scc.gui.sides.res.all.tip"))
            .active(hasSettings);
        sideActions.get(1)
            .describe(tr("scc.gui.sides.none"), null, tr("scc.gui.sides.res.none.tip"))
            .active(hasSettings);
        sideActions.get(2)
            .describe(tr("scc.gui.sides.res.reset"), null, tr("scc.gui.transfer.sides.reset.tip"))
            .active(hasSettings);
    }

    private void updateTab(SccButton tab, int list, boolean visible, TransferSettings settings, String labelKey) {
        tab.hidden(!visible);
        tab.active(visible && settings != null);
        tab.selected(page == list);
        boolean used = settings == null || TileEntityTransferCalculator.listUsed(settings, list);
        if (used) {
            tab.tipLines(Collections.<String>emptyList());
        } else {
            tab.describe(tr(labelKey), null, tr("scc.gui.transfer.list.unused"));
        }
    }

    private static String sideModeLabel(int mode) {
        switch (mode) {
            case SideModes.IN:
                return tr("scc.gui.transfer.side.in");
            case SideModes.OUT:
                return tr("scc.gui.transfer.side.out");
            case SideModes.BOTH:
                return tr("scc.gui.transfer.side.both");
            case SideModes.OFF:
                return tr("scc.gui.sides.off");
            default:
                return tr("scc.gui.sides.res.auto");
        }
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        TransferSettings settings = settings();
        TransferSettings shown = viewSettings();
        String status = status();
        int left = guiLeft;
        int top = guiTop;

        SccGui.panel(left, top, IMAGE_W, IMAGE_H, SccGui.BG);
        SccGui.header(left + 1, top + 1, IMAGE_W - 2, 14);
        renderStage(left, top, shown, status, tier());

        if (sidesOpen) {
            renderSides(left, top, shown, mouseX, mouseY);
        } else {
            SccGui.slotsAround(left + FILTER_X, top + FILTER_Y, FILTER_COLS, 3);
            SccGui.inset(left + 7, top + STATUS_Y, IMAGE_W - 14, 14);
            renderFilterItems(
                left,
                top,
                shown,
                page,
                settings == null || !TileEntityTransferCalculator.listUsed(settings, page));
        }
        SccGui.slotsAround(left + 8, top + TransferCalculatorMenu.INV_Y, 9, 3);
        SccGui.slotsAround(left + 8, top + TransferCalculatorMenu.HOTBAR_Y, 9, 1);
        updateButtons(settings, status);
    }

    private void renderFilterItems(int left, int top, TransferSettings settings, int list, boolean veiled) {
        RenderHelper.enableGUIStandardItemLighting();
        try {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            FilterList filters = list == 1 ? settings.exportList() : settings.importList();
            for (int slot = 0; slot < FilterList.SLOTS; slot++) {
                ItemStack stack = filters.getFilter(slot);
                if (stack == null || stack.getItem() == null) {
                    continue;
                }
                int x = left + FILTER_X + (slot % FILTER_COLS) * 18;
                int y = top + FILTER_Y + (slot / FILTER_COLS) * 18;
                itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x + 1, y + 1);
                if (filters.isFluid(slot)) {
                    drawFluidBadge(x + 9, y + 9);
                } else if (filters.isExact(slot)) {
                    SccGui.rectAmongItems(x + 9, y + 9, x + 17, y + 17, SccGui.BADGE_BG);
                    fontRendererObj.drawString("=", x + 11, y + 10, SccGui.BADGE_EXACT);
                }
                if (filters.isDenied(slot)) {
                    drawDeny(x, y);
                }
                int keep = filters.getKeep(slot);
                if (keep > 0) {
                    SccGui.count(fontRendererObj, x, y, ItemCountText.format(keep), true);
                }
            }
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
        if (veiled) {
            FilterList filters = list == 1 ? settings.exportList() : settings.importList();
            for (int slot = 0; slot < FilterList.SLOTS; slot++) {
                if (filters.getFilter(slot) == null) {
                    continue;
                }
                int x = left + FILTER_X + (slot % FILTER_COLS) * 18;
                int y = top + FILTER_Y + (slot / FILTER_COLS) * 18;
                SccGui.rect(x - 1, y - 1, x + 17, y + 17, 0x99000000 | (SccGui.BG & 0xFFFFFF));
            }
        }
    }

    private static void drawFluidBadge(int x, int y) {
        SccGui.rect(x, y, x + 7, y + 7, SccGui.BADGE_BG);
        SccGui.rect(x + 3, y + 1, x + 4, y + 2, SccGui.BADGE_FLUID);
        SccGui.rect(x + 2, y + 2, x + 5, y + 4, SccGui.BADGE_FLUID);
        SccGui.rect(x + 1, y + 4, x + 6, y + 6, SccGui.BADGE_FLUID);
        SccGui.rect(x + 2, y + 6, x + 5, y + 7, SccGui.BADGE_FLUID);
    }

    private static void drawDeny(int x, int y) {
        for (int i = 0; i < 4; i++) {
            SccGui.rect(x + 1 + i, y + 1 + i, x + 3 + i, y + 3 + i, SccGui.BAD);
            SccGui.rect(x + 7 - i, y + 1 + i, x + 9 - i, y + 3 + i, SccGui.BAD);
        }
    }

    private void renderStage(int left, int top, TransferSettings settings, String status, SccTier tier) {
        int rgb = frameRgb();
        int stageX = left + STAGE_X;
        int stageY = top + STAGE_Y;
        long seed = (long) menu.x() * 3129871L ^ (long) menu.z() * 116129781L ^ (long) menu.y() * 31L;
        StarFx.stage(stageX, stageY, STAGE_W, STAGE_H, rgb, seed * 17L + menu.side());
        float time = StarFx.time();
        boolean working = "working".equals(status);
        int midY = stageY + 13;
        int leftCenter = stageX + 18;
        int rightCenter = stageX + STAGE_W - 18;

        StarFx.disc(leftCenter, midY, 11, 0xC00E1219);
        StarFx.ring(leftCenter, midY, 11, StarFx.argb(rgb, 0.35F));
        ItemStack target = targetBlockItem();
        if (target == null) {
            for (int dx = -6; dx <= 6; dx += 3) {
                SccGui.rect(leftCenter + dx, midY - 7, leftCenter + dx + 2, midY - 6, StarFx.argb(0x8A95A8, 0.6F));
                SccGui.rect(leftCenter + dx, midY + 7, leftCenter + dx + 2, midY + 8, StarFx.argb(0x8A95A8, 0.6F));
            }
        } else {
            RenderHelper.enableGUIStandardItemLighting();
            try {
                itemRender.renderItemAndEffectIntoGUI(
                    fontRendererObj,
                    mc.getTextureManager(),
                    target,
                    leftCenter - 8,
                    midY - 8);
            } finally {
                RenderHelper.disableStandardItemLighting();
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            }
        }

        float pulse = working ? 0.7F + 0.3F * (float) Math.sin(time * 0.18F) : 0.3F;
        StarFx.glow(rightCenter, midY, 13, rgb, pulse);
        StarFx.ring(rightCenter, midY, 11, StarFx.argb(rgb, 0.35F));
        StarFx.ring(rightCenter, midY, 7, StarFx.argb(rgb, 0.25F));
        StarFx.disc(rightCenter, midY, 5, StarFx.argb(rgb, 0.4F + 0.3F * pulse));
        StarFx.disc(rightCenter, midY, 2, StarFx.argb(0xFFFFFF, 0.6F + 0.4F * pulse));
        for (int i = 0; i < 3; i++) {
            double angle = i * Math.PI * 2.0D / 3.0D + (working ? time * 0.05D : 0.0D);
            StarFx.px(
                rightCenter + (int) Math.round(Math.cos(angle) * 10.0D),
                midY + (int) Math.round(Math.sin(angle) * 10.0D),
                StarFx.argb(0xFFFFFF, working ? 0.9F : 0.4F));
        }

        int fromX = leftCenter + 14;
        int toX = rightCenter - 14;
        SccGui.rect(fromX, midY - 1, toX, midY + 2, StarFx.argb(rgb, working ? 0.18F : 0.08F));
        SccGui.rect(fromX, midY, toX, midY + 1, StarFx.argb(rgb, working ? 0.65F : 0.25F));
        int mode = settings.mode()
            .id();
        boolean imports = mode != 1;
        boolean exports = mode != 0;
        int arrow = StarFx.argb(rgb, working ? 0.9F : 0.45F);
        if (imports) {
            SccGui.rect(toX - 2, midY - 2, toX - 1, midY + 3, arrow);
            SccGui.rect(toX - 1, midY - 1, toX, midY + 2, arrow);
        }
        if (exports) {
            SccGui.rect(fromX + 1, midY - 2, fromX + 2, midY + 3, arrow);
            SccGui.rect(fromX, midY - 1, fromX + 1, midY + 2, arrow);
        }

        if (working) {
            int period = Math.max(4, tier.ticksPerOperation());
            long cycle = (long) (time / period);
            float t = time % period / period;
            boolean leftToRight = mode == 2 ? cycle % 2L == 0L : imports;
            float smooth = Math.min(1.0F, t / 0.8F);
            smooth = smooth * smooth * (3.0F - 2.0F * smooth);
            int span = toX - fromX;
            int tokenX = leftToRight ? fromX + Math.round(span * smooth) : toX - Math.round(span * smooth);
            for (int trail = 1; trail <= 10; trail++) {
                int x = tokenX + (leftToRight ? -trail * 2 : trail * 2);
                if (x >= fromX && x <= toX) {
                    SccGui.rect(x, midY - 1, x + 2, midY + 2, StarFx.argb(0xFFFFFF, 0.35F * (1.0F - trail / 10.0F)));
                }
            }
            if (settings.energyMode()) {
                StarFx.glow(tokenX, midY, 6, 0xFFD45A, 1.0F);
                StarFx.disc(tokenX, midY, 2, 0xFFFFF2EE);
            } else {
                ItemStack token = token(settings, mode == 2 ? page : (mode == 1 ? 1 : 0), cycle);
                if (token == null) {
                    StarFx.glow(tokenX, midY, 6, rgb, 1.0F);
                    SccGui.rect(tokenX - 3, midY - 3, tokenX + 3, midY + 3, StarFx.argb(rgb, 0.95F));
                } else {
                    RenderHelper.enableGUIStandardItemLighting();
                    try {
                        GL11.glPushMatrix();
                        GL11.glTranslatef(tokenX - 6.0F, midY - 7.0F, 0.0F);
                        GL11.glScalef(0.75F, 0.75F, 1.0F);
                        itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), token, 0, 0);
                        GL11.glPopMatrix();
                    } finally {
                        RenderHelper.disableStandardItemLighting();
                        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                    }
                }
            }
            if (t >= 0.8F) {
                float fade = (t - 0.8F) / 0.2F;
                int center = leftToRight ? rightCenter : leftCenter;
                StarFx.ring(center, midY, 11 + Math.round(fade * 4.0F), StarFx.argb(0xFFFFFF, 0.6F * (1.0F - fade)));
            }
        }
    }

    private static ItemStack token(TransferSettings settings, int list, long cycle) {
        FilterList filters = list == 1 ? settings.exportList() : settings.importList();
        List<ItemStack> icons = new ArrayList<ItemStack>();
        for (int slot = 0; slot < FilterList.SLOTS; slot++) {
            ItemStack stack = filters.getFilter(slot);
            if (stack != null && stack.getItem() != null && !filters.isDenied(slot)) {
                icons.add(stack);
            }
        }
        if (icons.isEmpty()) {
            return null;
        }
        return icons.get((int) Math.floorMod(cycle, icons.size()));
    }

    private void renderSides(int left, int top, TransferSettings settings, int mouseX, int mouseY) {
        boolean manual = settings.sides()
            .manual(sideTab);
        int own = ForgeDirection.getOrientation(facing())
            .getOpposite()
            .ordinal();

        for (int i = 0; i < sideCells.size(); i++) {
            int direction = SIDE_ORDER[i];
            SccButton button = sideCells.get(i);
            int x = button.getX();
            int y = button.getY();
            int width = button.getWidth();
            int height = button.getHeight();
            boolean hover = button.isOver(mouseX, mouseY);
            int mode = settings.sides()
                .get(sideTab, direction);
            boolean ownAuto = !manual && direction == own;
            int topColor = hover ? SccGui.BTN_HOVER_TOP : SccGui.BTN_TOP;
            int bottomColor = hover ? SccGui.BTN_HOVER_BOT : SccGui.BTN_BOT;
            int edge = hover || ownAuto ? SccGui.ACCENT : SccGui.BORDER;
            if (manual && mode == SideModes.IN) {
                topColor = 0xFF3A7CA5;
                bottomColor = 0xFF23516B;
            } else if (manual && mode == SideModes.OUT) {
                topColor = 0xFF9A5A32;
                bottomColor = 0xFF5B341C;
            } else if (manual && mode == SideModes.BOTH) {
                topColor = 0xFF3E8A5E;
                bottomColor = 0xFF225036;
            } else if (manual && mode == SideModes.OFF) {
                topColor = SccGui.BTN_OFF_TOP;
                bottomColor = SccGui.BTN_OFF_BOT;
            }
            SccGui.raised(x, y, width, height, topColor, bottomColor, edge);
            String letter = sideName(direction).substring(0, 1)
                .toUpperCase(Locale.ROOT);
            if (ownAuto) {
                fontRendererObj.drawString(letter, x + 3, y + 2, SccGui.MUTED, false);
                fontRendererObj.drawString("A", x + 10, y + 9, SccGui.ACCENT, false);
            } else if (manual && (mode == SideModes.IN || mode == SideModes.OUT || mode == SideModes.BOTH)) {
                fontRendererObj.drawString(letter, x + 3, y + 2, SccGui.BTN_SEL_TEXT, false);
                String glyph = mode == SideModes.IN ? "flow_in" : mode == SideModes.OUT ? "flow_out" : "flow_both";
                SccGui.glyph(glyph, x + 9, y + 9, 8, 8, SccGui.BTN_SEL_TEXT);
            } else {
                int color = manual ? SccGui.TEXT : SccGui.MUTED;
                fontRendererObj.drawString(
                    letter,
                    x + (width - fontRendererObj.getStringWidth(letter)) / 2 + 1,
                    y + 5,
                    color,
                    false);
            }
        }

        SccButton.renderAll(sideTabs, fontRendererObj, mouseX, mouseY);
        SccButton.renderAll(sideActions, fontRendererObj, mouseX, mouseY);

        int[] north = sideCellOf(ForgeDirection.NORTH.ordinal());
        int iconX = left + north[0];
        int iconY = top + north[1] + SIDE_CELL + 2;
        SccGui.slot(iconX, iconY);
        ItemStack target = targetBlockItem();
        if (target != null) {
            RenderHelper.enableGUIStandardItemLighting();
            try {
                itemRender
                    .renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), target, iconX + 1, iconY + 1);
            } finally {
                RenderHelper.disableStandardItemLighting();
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            }
        }
        int[] up = sideCellOf(ForgeDirection.UP.ordinal());
        int separatorX = left + up[0] + 9;
        int separatorY = top + up[1] + SIDE_CELL + 2;
        SccGui.rect(separatorX, separatorY, separatorX + 1, separatorY + 18, SccGui.BORDER);
    }

    @Override
    protected void drawWindowForeground(int mouseX, int mouseY) {
        super.drawWindowForeground(mouseX, mouseY);
        TransferSettings settings = settings();
        TransferSettings shown = viewSettings();
        SccTier current = tier();
        int rgb = frameRgb();
        if (sidesOpen) {
            boolean manual = shown.sides()
                .manual(sideTab);
            int actionsX = 8 + 54 + 40;
            text().text(
                tr(manual ? "scc.gui.sides.res.manual" : "scc.gui.sides.res.auto"),
                actionsX,
                SIDE_Y + 6,
                IMAGE_W - actionsX - 6,
                manual ? SccGui.ACCENT : SccGui.MUTED);
            text().text(tr("scc.gui.transfer.sides.legend"), 8, SIDE_Y + 54 + 8, IMAGE_W - 16, SccGui.MUTED);
        }
        String rateText = tr(
            "scc.gui.transfer.rate",
            Integer.valueOf(shown == null ? 32 : batch(shown)),
            Integer.valueOf(current.ticksPerOperation()));
        text().centered(rateText, 8, STAGE_Y + STAGE_H - 10, IMAGE_W - 16, RATE_COLOR);
        if (!sidesOpen) {
            boolean listUsed = settings == null || TileEntityTransferCalculator.listUsed(settings, page);
            String statusText;
            int color;
            boolean working = false;
            if (!listUsed) {
                statusText = tr("scc.gui.transfer.list.unused");
                color = SccGui.MUTED;
            } else {
                String status = status();
                statusText = status.isEmpty() ? "" : tr("scc.gui.transfer.state." + status);
                color = colourOf(status);
                working = "working".equals(status);
            }
            int dotColor = color & 0xFFFFFF;
            int pulse = working ? (int) (140 + 115 * (0.5D + 0.5D * Math.sin(StarFx.time() * 0.25D))) : 255;
            SccGui.rect(10, STATUS_Y + 4, 13, STATUS_Y + 7, 0xFF000000 | dotColor);
            if (pulse != 255) {
                SccGui.rect(10, STATUS_Y + 4, 13, STATUS_Y + 7, (pulse << 24) | dotColor);
            }
            if (!statusText.isEmpty()) {
                text().text(statusText, 19, STATUS_Y + 3, IMAGE_W - 27, color);
            }
        }
    }

    private int batch(TransferSettings settings) {
        TransferTier mapped = TransferTier.byId(tier().id());
        return (mapped == null ? TransferTier.BASIC : mapped).itemsPerPass();
    }

    private static int colourOf(String status) {
        if ("working".equals(status)) {
            return SccGui.GOOD;
        }
        if ("notarget".equals(status) || "nostorage".equals(status)
            || "offline".equals(status)
            || "protected".equals(status)) {
            return SccGui.BAD;
        }
        return SccGui.MUTED;
    }

    @Override
    public ItemStack itemUnderMouse(int mouseX, int mouseY) {
        if (sidesOpen) {
            return null;
        }
        int slot = filterAt(mouseX, mouseY);
        TransferSettings current = settings();
        if (slot < 0 || current == null) {
            return null;
        }
        FilterList list = page == 1 ? current.exportList() : current.importList();
        ItemStack stack = list.getFilter(slot);
        return stack != null && stack.getItem() != null ? stack.copy() : null;
    }

    private int filterAt(int mouseX, int mouseY) {
        int originX = guiLeft + FILTER_X;
        int originY = guiTop + FILTER_Y;
        int col = (mouseX - originX) / 18;
        int row = (mouseY - originY) / 18;
        if (mouseX < originX || mouseY < originY || col < 0 || col >= FILTER_COLS || row < 0 || row >= 3) {
            return -1;
        }
        return row * FILTER_COLS + col;
    }

    private boolean overStage(int mouseX, int mouseY) {
        return mouseX >= guiLeft + STAGE_X && mouseX < guiLeft + STAGE_X + STAGE_W
            && mouseY >= guiTop + STAGE_Y
            && mouseY < guiTop + STAGE_Y + STAGE_H;
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        if (!modalOpen()) {
            if (drawRailTooltip(mouseX, mouseY) || drawButtonTooltip(mouseX, mouseY)) {
                return;
            }
        }
        if (sidesOpen) {
            for (SccButton tab : sideTabs) {
                if (tab.isOver(mouseX, mouseY) && !tab.tooltipLines()
                    .isEmpty()) {
                    drawTooltip(tab.tooltipLines(), mouseX, mouseY);
                    return;
                }
            }
            for (SccButton cell : sideCells) {
                if (cell.isOver(mouseX, mouseY) && !cell.tooltipLines()
                    .isEmpty()) {
                    drawTooltip(cell.tooltipLines(), mouseX, mouseY);
                    return;
                }
            }
            for (SccButton action : sideActions) {
                if (action.isOver(mouseX, mouseY) && !action.tooltipLines()
                    .isEmpty()) {
                    drawTooltip(action.tooltipLines(), mouseX, mouseY);
                    return;
                }
            }
        } else {
            int slot = filterAt(mouseX, mouseY);
            if (slot >= 0) {
                List<String> lines = filterTooltip(slot);
                if (lines != null && !lines.isEmpty()) {
                    drawTooltip(lines, mouseX, mouseY);
                    return;
                }
            }
        }
        if (overStage(mouseX, mouseY)) {
            drawTooltip(stageTooltip(), mouseX, mouseY);
        }
    }

    private List<String> filterTooltip(int slot) {
        TransferSettings settings = settings();
        if (settings == null) {
            return null;
        }
        FilterList list = page == 1 ? settings.exportList() : settings.importList();
        ItemStack stack = list.getFilter(slot);
        if (stack == null || stack.getItem() == null) {
            ItemStack carried = mc == null || mc.thePlayer == null ? null : mc.thePlayer.inventory.getItemStack();
            if (carried == null || carried.stackSize <= 0 || carried.getItem() == null) {
                return Collections.singletonList("\u00a7b" + tr("scc.gui.transfer.filter.empty"));
            }
            return null;
        }
        List<String> lines = new ArrayList<String>();
        lines.add("\u00a7f" + stack.getDisplayName());
        String tag = list.getTag(slot);
        if (tag != null) {
            lines.add("\u00a7e#" + tag);
        }
        io.github.miguelsilvaporto.sccport.fluid.FluidKey fluid = tag == null ? FilterFluids.fluidOf(stack) : null;
        if (list.isFluid(slot)) {
            lines.add("\u00a7b" + tr("scc.gui.transfer.filter.fluid"));
        } else if (fluid != null) {
            lines.add("\u00a77" + tr("scc.gui.transfer.filter.item"));
        }
        if (fluid != null) {
            lines.add("\u00a78" + tr("scc.gui.transfer.filter.switch"));
        }
        if (list.matchesAnyDamage(slot) && !list.isExact(slot)
            && tag == null
            && !list.isFluid(slot)
            && stack.getItem()
                .getHasSubtypes()) {
            lines.add("\u00a77" + tr("scc.gui.transfer.filter.anydamage"));
        }
        if (list.isExact(slot)) {
            lines.add("\u00a76" + tr("scc.gui.transfer.filter.exact"));
        } else if (tag == null && fluid == null) {
            lines.add("\u00a78" + tr("scc.gui.transfer.filter.exact.tip"));
        }
        int keep = list.getKeep(slot);
        boolean export = page == 1;
        if (keep > 0) {
            lines.add(
                "\u00a7b" + tr(export ? "scc.gui.transfer.keep" : "scc.gui.transfer.leave", Integer.valueOf(keep)));
        } else {
            lines.add("\u00a7b" + tr(export ? "scc.gui.transfer.keep.full" : "scc.gui.transfer.leave.none"));
        }
        lines.add("\u00a78" + tr(export ? "scc.gui.transfer.keep.tip" : "scc.gui.transfer.leave.tip"));
        if (list.isDenied(slot)) {
            lines.add("\u00a7c" + tr("scc.gui.connector.filter.deny"));
        }
        lines.add("\u00a78" + tr("scc.gui.connector.filter.deny.tip"));
        lines.add("\u00a78" + tr("scc.gui.connector.filter.clear"));
        return lines;
    }

    private List<String> stageTooltip() {
        TransferSettings settings = viewSettings();
        List<String> lines = new ArrayList<String>(3);
        lines.add(
            "\u00a7f" + tr("scc.gui.transfer.mode.title")
                + ": "
                + tr(
                    "scc.gui.transfer.mode." + settings.mode()
                        .id()));
        SccTier current = tier();
        lines.add(
            "\u00a77" + tr(
                "scc.gui.transfer.rate",
                Integer.valueOf(batch(settings)),
                Integer.valueOf(current.ticksPerOperation())));
        String status = status();
        if (!status.isEmpty()) {
            lines.add(("working".equals(status) ? "\u00a7a" : "\u00a78") + tr("scc.gui.transfer.state." + status));
        }
        return lines;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (sidesOpen) {
            if (mouseButton == 1) {
                for (int i = 0; i < sideCells.size(); i++) {
                    if (sideCells.get(i)
                        .isOver(mouseX, mouseY)) {
                        SccButton.clickSound();
                        cycleSide(SIDE_ORDER[i], true);
                        return;
                    }
                }
            }
            for (SccButton tab : sideTabs) {
                if (tab.click(mouseX, mouseY)) {
                    return;
                }
            }
            for (SccButton action : sideActions) {
                if (action.click(mouseX, mouseY)) {
                    return;
                }
            }
            for (SccButton cell : sideCells) {
                if (cell.click(mouseX, mouseY)) {
                    return;
                }
            }
        } else {
            int slot = filterAt(mouseX, mouseY);
            if (slot >= 0) {
                clickFilter(slot, mouseButton);
                return;
            }
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    private void clickFilter(int slot, int mouseButton) {
        TransferSettings settings = settings();
        TransferSettings shown = viewSettings();
        FilterList list = page == 1 ? shown.exportList() : shown.importList();
        ItemStack existing = list.getFilter(slot);
        if (mouseButton == 1) {
            if (existing == null) {
                return;
            }
            if (isShiftKeyDown()) {
                sendAction(TransferActionMessage.TOGGLE_EXACT, page, slot, 0, null);
            } else if (FilterFluids.fluidOf(existing) != null) {
                sendAction(TransferActionMessage.TOGGLE_FLUID, page, slot, 0, null);
            } else {
                sendAction(TransferActionMessage.SET_FILTER, page, slot, 0, null);
            }
            return;
        }
        if (mouseButton != 0) {
            return;
        }
        ItemStack carried = mc == null || mc.thePlayer == null ? null : mc.thePlayer.inventory.getItemStack();
        boolean emptyCarried = carried == null || carried.stackSize <= 0 || carried.getItem() == null;
        if (isShiftKeyDown() && emptyCarried) {
            if (existing != null) {
                sendAction(TransferActionMessage.TOGGLE_DENY, page, slot, 0, null);
            }
            return;
        }
        if (!emptyCarried) {
            sendAction(TransferActionMessage.SET_FILTER, page, slot, 0, carried.copy());
        }
        // Empty slot with an empty cursor: the 1.7.10 port has no item picker window here; the
        // click changes nothing, so the ghost slot never takes or creates an item.
        if (settings == null) {
            return;
        }
    }

    @Override
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && !sidesOpen && mc != null) {
            int mouseX = Mouse.getEventX() * width / mc.displayWidth;
            int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            int slot = filterAt(mouseX, mouseY);
            if (slot >= 0) {
                TransferSettings settings = settings();
                TransferSettings shown = viewSettings();
                FilterList list = page == 1 ? shown.exportList() : shown.importList();
                if (list.getFilter(slot) != null) {
                    int step = isCtrlKeyDown() ? 64 : (isShiftKeyDown() ? 8 : 1);
                    int delta = wheel > 0 ? step : -step;
                    if (settings != null) {
                        int before = list.getKeep(slot);
                        list.setKeep(slot, before + delta);
                    }
                    sendAction(TransferActionMessage.ADJUST_KEEP, page, slot, delta, null);
                    return;
                }
            }
        }
        super.handleMouseInput();
    }

    @Override
    public void onGuiClosed() {
        World world = clientWorld();
        if (world != null) {
            TransferClientState.remove(world, menu.x(), menu.y(), menu.z(), menu.side());
        }
        super.onGuiClosed();
    }
}
