/*
 * Processing Calculator window, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/ProcessorConfigScreen.java and SccContainerScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.processing.ProcessingActionMessage;
import io.github.miguelsilvaporto.sccport.processing.ProcessingCalculatorMenu;
import io.github.miguelsilvaporto.sccport.processing.ProcessingClientState;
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

@SideOnly(Side.CLIENT)
public final class ProcessingCalculatorScreen extends SccContainerScreen<ProcessingCalculatorMenu> {

    private static final int IMAGE_W = 176;
    private static final int IMAGE_H = 230;
    private static final int RECIPE_X = 8;
    private static final int RECIPE_Y = 44;
    private static final int RECIPE_CELL = 18;
    private static final int RECIPE_COLS = 9;

    private final ProcessingCalculatorMenu menu;
    private final ProcessingSettings fallback = new ProcessingSettings();
    private int page;
    private int selectedSlot = -1;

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

    private long runsPlanned() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.runsPlanned();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null ? 0L
            : tile.engine()
                .runsPlanned();
    }

    private long runsDone() {
        ProcessingClientState.Snapshot state = snapshot();
        if (state != null) {
            return state.runsDone();
        }
        TileEntityProcessingCalculator tile = clientTile();
        return tile == null ? 0L
            : tile.engine()
                .runsDone();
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
        page = 0;
        selectedSlot = -1;

        prevPage = addButton(new SccButton("<", () -> {
            if (page > 0) {
                page--;
            }
        }).tabStyle(true)
            .bounds(guiLeft + 8, guiTop + 28, 14, 12));
        nextPage = addButton(new SccButton(">", () -> {
            if (page + 1 < pageCount()) {
                page++;
            }
        }).tabStyle(true)
            .bounds(guiLeft + 24, guiTop + 28, 14, 12));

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
        }).bounds(guiLeft + 8, guiTop + 66, 48, 14));
        cancelButton = addButton(
            new SccButton(
                tr("scc_processing.gui.cancel"),
                () -> sendAction(ProcessingActionMessage.CANCEL_TASK, 0, 0, 0))
                    .bounds(guiLeft + 62, guiTop + 66, 48, 14));
        forgetButton = addButton(new SccButton(tr("scc_processing.gui.forget"), () -> {
            if (selectedRecipe() != null) {
                sendAction(ProcessingActionMessage.REMOVE_RECIPE, selectedSlot, 0, 0);
            }
        }).bounds(guiLeft + 114, guiTop + 66, 54, 14));

        autoPullButton = addButton(
            new SccButton(
                tr("scc_processing.gui.auto_pull"),
                () -> sendAction(ProcessingActionMessage.TOGGLE_AUTO_PULL, 0, 0, 0))
                    .bounds(guiLeft + 8, guiTop + 88, 38, 14));
        autoDrainButton = addButton(
            new SccButton(
                tr("scc_processing.gui.auto_drain"),
                () -> sendAction(ProcessingActionMessage.TOGGLE_AUTO_DRAIN, 0, 0, 0))
                    .bounds(guiLeft + 48, guiTop + 88, 38, 14));
        lockButton = addButton(
            new SccButton(tr("scc_processing.gui.lock"), () -> sendAction(ProcessingActionMessage.CYCLE_LOCK, 0, 0, 0))
                .bounds(guiLeft + 88, guiTop + 88, 38, 14));
        reverseButton = addButton(
            new SccButton(
                tr("scc_processing.gui.reverse"),
                () -> sendAction(ProcessingActionMessage.TOGGLE_REVERSE, 0, 0, 0))
                    .bounds(guiLeft + 128, guiTop + 88, 40, 14));

        batchMinus = addButton(
            new SccButton("-", () -> sendAction(ProcessingActionMessage.ADJUST_BATCH, 0, 0, -1))
                .bounds(guiLeft + 8, guiTop + 104, 14, 14));
        batchPlus = addButton(
            new SccButton("+", () -> sendAction(ProcessingActionMessage.ADJUST_BATCH, 0, 0, 1))
                .bounds(guiLeft + 24, guiTop + 104, 14, 14));
        priorityMinus = addButton(
            new SccButton("-", () -> sendAction(ProcessingActionMessage.ADJUST_PRIORITY, 0, 0, -1))
                .bounds(guiLeft + 96, guiTop + 104, 14, 14));
        priorityPlus = addButton(
            new SccButton("+", () -> sendAction(ProcessingActionMessage.ADJUST_PRIORITY, 0, 0, 1))
                .bounds(guiLeft + 112, guiTop + 104, 14, 14));
    }

    private int recipeSlotAt(int mouseX, int mouseY) {
        int ox = guiLeft + RECIPE_X;
        int oy = guiTop + RECIPE_Y;
        int col = (mouseX - ox) / RECIPE_CELL;
        int row = (mouseY - oy) / RECIPE_CELL;
        if (mouseX < ox || mouseY < oy || col < 0 || col >= RECIPE_COLS || row < 0 || row > 0) {
            return -1;
        }
        int slot = page * RECIPE_COLS + col;
        return slot < slotsForTier() ? slot : -1;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 0) {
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
            if (clickButtons(mouseX, mouseY, mouseButton)) {
                return;
            }
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        ProcessingSettings shown = viewSettings();
        int left = guiLeft;
        int top = guiTop;
        SccGui.panel(left, top, IMAGE_W, IMAGE_H, SccGui.BG);
        SccGui.header(left + 1, top + 1, IMAGE_W - 2, 14);
        SccGui.inset(left + 6, top + 40, IMAGE_W - 12, RECIPE_CELL + 2);
        renderRecipes(left, top, shown, mouseX, mouseY);
        SccGui.slotsAround(left + 8, top + ProcessingCalculatorMenu.INV_Y, 9, 3);
        SccGui.slotsAround(left + 8, top + ProcessingCalculatorMenu.HOTBAR_Y, 9, 1);
        updateButtons(shown);
    }

    private void renderRecipes(int left, int top, ProcessingSettings settings, int mouseX, int mouseY) {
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
            }
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private void updateButtons(ProcessingSettings shown) {
        boolean hasSettings = settings() != null;
        boolean working = working();
        boolean hasRecipe = selectedRecipe() != null;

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
    }

    private static String statusKey(String status) {
        if (status == null || status.isEmpty()) {
            return "scc_processing.state.idle";
        }
        return "scc_processing.state." + status.toLowerCase(java.util.Locale.ROOT);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        super.drawGuiContainerForegroundLayer(mouseX, mouseY);
        ProcessingSettings shown = viewSettings();
        String machine = machineName();
        String machineText = machine.isEmpty() ? tr("scc_processing.gui.nomachine")
            : tr("scc_processing.gui.machine", machine);
        SccGui.clippedText(fontRendererObj, machineText, 8, 16, IMAGE_W - 16, SccGui.TEXT);

        String status = statusName();
        String statusText = tr(statusKey(status));
        int statusColor = working() ? SccGui.GOOD : SccGui.MUTED;
        SccGui.clippedText(fontRendererObj, statusText, 8, 28, 112, statusColor);
        String pageText = tr("scc_processing.gui.page", Integer.valueOf(page + 1), Integer.valueOf(pageCount()));
        SccGui.clippedText(fontRendererObj, pageText, 142, 31, IMAGE_W - 150, SccGui.MUTED);

        long target = target();
        long delivered = delivered();
        String message = message();
        boolean failed = status.startsWith("FAILED") || status.equals("STORAGE_FULL");
        if (!message.isEmpty() && failed) {
            SccGui.clippedText(fontRendererObj, message, 8, 122, IMAGE_W - 16, SccGui.BAD);
        } else if (working() || status.equals("DONE") || failed) {
            String progress = tr("scc_processing.gui.progress", Long.valueOf(delivered), Long.valueOf(target));
            SccGui.clippedText(fontRendererObj, progress, 8, 122, 164, SccGui.ACCENT);
            if (working() && target > 0L) {
                int width = (int) Math.max(0L, Math.min(154L, (154L * delivered) / target));
                SccGui.rect(8, 134, 162, 136, SccGui.BAR_BG);
                if (width > 0) {
                    SccGui.rect(8, 134, 8 + width, 136, SccGui.ACCENT);
                }
            }
        }
        String batch = tr("scc_processing.gui.batch", Integer.valueOf(shown.batchMultiplier()));
        fontRendererObj.drawString(batch, 44, 108, SccGui.TEXT, false);
        String priority = tr("scc_processing.gui.priority", Integer.valueOf(shown.priority()));
        fontRendererObj.drawString(priority, 130, 108, SccGui.TEXT, false);
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        if (!modalOpen()) {
            if (drawButtonTooltip(mouseX, mouseY)) {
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
                if (recipe.selfConsuming()) {
                    lines
                        .add("\u00a76" + tr("scc_processing.gui.self_consuming", Long.valueOf(recipe.netGainPerRun())));
                }
                drawTooltip(lines, mouseX, mouseY);
                return;
            }
        }
    }
}
