/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Cost calculator window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX)
 * client/screen/CalculatorScreen.java: base resources, recipe tree, amount with presets and
 * arithmetic, subtract inventory, copy, expand/collapse, reset, analysis and item picker.
 * Planning happens on the server's worker threads; clicks never plan on a game thread.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorActionMessage;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorAnswerData;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorChoiceMessage;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorCopy;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorInventory;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorLayouts;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorModel;
import io.github.miguelsilvaporto.sccport.calculator.CraftTree;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.order.OrderTreeData;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.client.ScaledWindow;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.terminal.fluid.client.TerminalFluidDrawer;
import io.github.miguelsilvaporto.sccport.window.TextSource;
import io.github.miguelsilvaporto.sccport.window.client.ClientFont;

/** The cost calculator window opened on any item. */
@SideOnly(Side.CLIENT)
public final class CalculatorScreen extends GuiScreen implements ScaledWindow {

    private static final int ROW_H = 19;
    private static final int HEADER_H = 48;
    private static final int FOOTER_H = 44;

    private static int lastMode = CalculatorModel.MODE_BASE;

    private enum RowType {
        HEADER,
        ITEM,
        FLUID,
        TREE,
        STEP
    }

    private static final class Row {

        RowType type;
        String label = "";
        String right = "";
        int color = SccGui.TEXT;
        int rightColor = SccGui.MUTED;
        ItemKey item;
        FluidKey fluid;
        long amount;
        CraftTree.Row treeRow;
        String recipeId;
        String machineType;

        boolean hasItem() {
            return item != null || treeRow != null && treeRow.node() != null
                && treeRow.node()
                    .getItem() != null;
        }

        ItemKey itemKey() {
            if (item != null) {
                return item;
            }
            return treeRow == null || treeRow.node() == null ? null
                : treeRow.node()
                    .getItem();
        }
    }

    private final GuiScreen parent;
    private ItemStack targetStack;
    private final CalculatorModel model;
    private final CraftTree tree = new CraftTree();
    private final List<SccButton> buttons = new ArrayList<SccButton>();
    private final List<Row> rows = new ArrayList<Row>();
    private final RenderItem itemRender = new RenderItem();
    private final TextSource text = CalculatorText.TEXT;
    private final CalculatorClientState.Listener listener = new CalculatorClientState.Listener() {

        @Override
        public void onAnswer(CalculatorAnswerData data) {
            acceptAnswer(data);
        }
    };

    private CalculatorAnswerData result;
    private Map<ItemKey, Long> inventory = Collections.emptyMap();
    private GuiTextField amountBox;
    private int left;
    private int top;
    private int panelW;
    private int panelH;
    private int listX;
    private int listY;
    private int listW;
    private int listH;
    private int scroll;
    private String status = "";
    private int pendingNonce;
    private ItemKey inFlightTarget;
    private long inFlightAmount;
    private long requestDue = -1L;

    public CalculatorScreen(ItemStack target, GuiScreen parent) {
        this.targetStack = target == null ? null : target.copy();
        this.parent = parent;
        ItemKey key = target == null ? null : ItemKey.of(target);
        this.model = new CalculatorModel(key);
        this.model.setMode(lastMode);
        this.model.setAmountText("1");
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public int wantedGuiScale() {
        return CalculatorLayouts.PLAYER_GUI_SCALE;
    }

    @Override
    public void initGui() {
        super.initGui();
        panelW = Math.max(200, Math.min(width - 16, 480));
        panelH = Math.max(160, Math.min(height - 16, 320));
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        listX = left + 5;
        listY = top + HEADER_H;
        listW = panelW - 10;
        listH = panelH - HEADER_H - FOOTER_H;
        amountBox = new GuiTextField(fontRendererObj, left + 8, top + 26, 52, 14);
        amountBox.setMaxStringLength(24);
        amountBox.setText(model.getAmountText());
        amountBox.setFocused(false);
        refreshInventory();
        buildButtons();
        rebuildRows();
        CalculatorClientState.setListener(listener);
        ensureRequest();
    }

    private void refreshInventory() {
        if (!model.isSubtractInventory()) {
            inventory = Collections.emptyMap();
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null || mc.thePlayer.inventory == null) {
            inventory = Collections.emptyMap();
            return;
        }
        inventory = CalculatorInventory
            .count(mc.thePlayer.inventory.mainInventory, mc.thePlayer.inventory.armorInventory);
    }

    private void ensureRequest() {
        if (model.getTarget() == null) {
            return;
        }
        if (result != null && result.getKind() == CalculatorAnswerData.Kind.RESULT
            && model.getTarget()
                .equals(result.getTarget())
            && model.getAmount() == result.getAmount()) {
            return;
        }
        if (inFlightTarget != null && inFlightTarget.equals(model.getTarget())
            && inFlightAmount == model.getAmount()
            && pendingNonce != 0) {
            return;
        }
        requestNow();
    }

    private void requestNow() {
        if (model.getTarget() == null) {
            return;
        }
        inFlightTarget = model.getTarget();
        inFlightAmount = model.getAmount();
        pendingNonce = CalculatorClientState.request(inFlightTarget.toStack(1), inFlightAmount);
        requestDue = -1L;
        if (result == null) {
            status = tr("scc.gui.calc.loading");
        }
    }

    private void scheduleRequest() {
        if (result == null) {
            status = tr("scc.gui.calc.loading");
        }
        requestDue = System.currentTimeMillis() + CalculatorModel.REQUEST_DELAY_MS;
    }

    private void acceptAnswer(CalculatorAnswerData data) {
        if (data == null) {
            return;
        }
        if (pendingNonce == 0 || data.getNonce() != pendingNonce) {
            return;
        }
        pendingNonce = 0;
        inFlightTarget = null;
        if (!model.getTarget()
            .equals(data.getTarget()) || model.getAmount() != data.getAmount()) {
            return;
        }
        if (data.getKind() == CalculatorAnswerData.Kind.NOT_READY) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.currentScreen == this) {
                mc.displayGuiScreen(new AnalysisScreen(parent, model.getTarget()));
            }
            return;
        }
        if (data.getKind() == CalculatorAnswerData.Kind.BUSY || data.getKind() == CalculatorAnswerData.Kind.FAILED) {
            result = null;
            rows.clear();
            status = tr(data.getReasonKey());
            return;
        }
        result = data;
        status = "";
        tree.setRoot(data.getRoot(), 2);
        refreshInventory();
        rebuildRows();
        clampScroll();
    }

    private void buildButtons() {
        buttons.clear();
        int v1 = top + 26;
        buttons.add(
            new SccButton("x1", () -> { setAmount(1L, true); }).bounds(left + 63, v1, 20, 14)
                .describe("x1", null, tr("scc.tip.amount1")));
        buttons.add(
            new SccButton("x8", () -> { setAmount(8L, true); }).bounds(left + 85, v1, 20, 14)
                .describe("x8", null, null));
        buttons.add(
            new SccButton("x64", () -> { setAmount(64L, true); }).bounds(left + 107, v1, 24, 14)
                .describe("x64", null, null));
        buttons.add(
            new SccButton("", () -> { setAmount(model.getAmount() + 1L, true); }).icon("plus")
                .bounds(left + 133, v1, 14, 14)
                .describe(tr("scc.gui.calc.more"), null, null));
        buttons.add(
            new SccButton("", () -> { setAmount(Math.max(1L, model.getAmount() - 1L), true); }).icon("minus")
                .bounds(left + 149, v1, 14, 14)
                .describe(tr("scc.gui.calc.less"), null, null));
        buttons.add(new SccButton("", () -> {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null) {
                mc.displayGuiScreen(new ItemPickerScreen(this));
            }
        }).icon("search")
            .bounds(left + 167, v1, 18, 14)
            .describe(tr("scc.gui.pick"), null, tr("scc.tip.pick")));

        int right = left + panelW - 8;
        String baseLabel = tr("scc.gui.mode.base");
        String treeLabel = tr("scc.gui.mode.tree");
        int[] modeWidths = CalculatorLayouts
            .modeButtonWidths(ClientFont.width(fontRendererObj), baseLabel, treeLabel, right - (left + 189));
        int treeX = right - modeWidths[1];
        SccButton baseButton = new SccButton(baseLabel, () -> { setMode(CalculatorModel.MODE_BASE); })
            .bounds(treeX - 2 - modeWidths[0], v1, modeWidths[0], 14)
            .selected(model.getMode() == CalculatorModel.MODE_BASE)
            .describe(baseLabel, null, tr("scc.tip.mode.base"));
        SccButton treeButton = new SccButton(treeLabel, () -> { setMode(CalculatorModel.MODE_TREE); })
            .bounds(treeX, v1, modeWidths[1], 14)
            .selected(model.getMode() == CalculatorModel.MODE_TREE)
            .describe(treeLabel, null, tr("scc.tip.mode.tree"));
        buttons.add(baseButton);
        buttons.add(treeButton);

        SccButton back = new SccButton("<", () -> { goBack(); }).bounds(left + panelW - 26, top + 6, 16, 14)
            .icon("arrow_left")
            .active(model.canGoBack())
            .describe(tr("scc.gui.calc.back"), null, null);
        buttons.add(back);

        int footerY = top + panelH - 20;
        buttons.add(
            new SccButton("", () -> { copyToClipboard(); }).icon("copy")
                .bounds(left + 8, footerY, 18, 14)
                .describe(tr("scc.gui.copy"), null, tr("scc.tip.copy")));
        boolean subtract = model.isSubtractInventory();
        buttons.add(
            new SccButton("", () -> { toggleInventory(); }).icon("chest", subtract)
                .selected(subtract)
                .bounds(left + 28, footerY, 18, 14)
                .describe(
                    tr("scc.gui.inventory"),
                    tr(subtract ? "scc.gui.state.on" : "scc.gui.state.off"),
                    tr("scc.tip.inventory")));
        SccButton expand = new SccButton("", () -> {
            tree.expandAll();
            rebuildRows();
            clampScroll();
        }).icon("tree_expand")
            .bounds(left + 52, footerY, 18, 14)
            .hidden(model.getMode() != CalculatorModel.MODE_TREE)
            .describe(tr("scc.gui.expand"), null, null);
        SccButton collapse = new SccButton("", () -> {
            tree.collapseAll();
            rebuildRows();
            clampScroll();
        }).icon("tree_collapse")
            .bounds(left + 72, footerY, 18, 14)
            .hidden(model.getMode() != CalculatorModel.MODE_TREE)
            .describe(tr("scc.gui.collapse"), null, null);
        buttons.add(expand);
        buttons.add(collapse);
        buttons.add(new SccButton("", () -> {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null) {
                mc.displayGuiScreen(new AnalysisScreen(this, null));
            }
        }).icon("chart")
            .bounds(left + panelW - 8 - 38, footerY, 18, 14)
            .describe(tr("scc.gui.analysis"), null, tr("scc.tip.analysis")));
        buttons.add(
            new SccButton("", () -> { resetChoices(); }).icon("cycle")
                .bounds(left + panelW - 8 - 18, footerY, 18, 14)
                .describe(tr("scc.gui.reset"), null, tr("scc.tip.reset")));
    }

    private void setAmount(long amount, boolean immediate) {
        if (!model.setAmount(amount)) {
            return;
        }
        if (amountBox != null) {
            amountBox.setText(model.getAmountText());
        }
        afterAmountChange(immediate);
    }

    private void afterAmountChange(boolean immediate) {
        if (immediate) {
            requestNow();
        } else {
            scheduleRequest();
        }
    }

    private void setMode(int mode) {
        model.setMode(mode);
        lastMode = mode;
        scroll = 0;
        buildButtons();
        rebuildRows();
        clampScroll();
    }

    private void toggleInventory() {
        model.toggleInventory();
        refreshInventory();
        buildButtons();
        rebuildRows();
    }

    private void resetChoices() {
        CalculatorClientState.action(CalculatorActionMessage.OP_RESET_CHOICES);
        tree.clear();
        result = null;
        rebuildRows();
        requestNow();
    }

    private void goBack() {
        if (!model.goBack()) {
            return;
        }
        tree.clear();
        result = null;
        scroll = 0;
        buildButtons();
        rebuildRows();
        requestNow();
    }

    /** Called by the item picker when the calculator is its parent. */
    public void pickTarget(ItemKey key) {
        if (key == null) {
            return;
        }
        model.setTarget(key);
        targetStack = key.toStack(1);
        tree.clear();
        result = null;
        scroll = 0;
        pendingNonce = 0;
        inFlightTarget = null;
        requestDue = -1L;
    }

    private void setTarget(ItemKey key) {
        if (key == null) {
            return;
        }
        boolean changed = model.setTarget(key);
        if (!changed) {
            return;
        }
        targetStack = key.toStack(1);
        tree.clear();
        result = null;
        scroll = 0;
        buildButtons();
        rebuildRows();
        requestNow();
    }

    private void copyToClipboard() {
        if (result == null) {
            return;
        }
        String targetName = CalculatorText.itemName(model.getTarget());
        String copied = CalculatorCopy
            .build(result, targetName, text, CalculatorText.names(), CalculatorText.language());
        GuiScreen.setClipboardString(copied);
        status = tr("scc.msg.copied");
    }

    private void rebuildRows() {
        rows.clear();
        if (result == null) {
            return;
        }
        String language = CalculatorText.language();
        if (model.getMode() == CalculatorModel.MODE_BASE) {
            int kinds = result.getBaseResources()
                .size()
                + result.getBaseFluids()
                    .size();
            Row header = new Row();
            header.type = RowType.HEADER;
            header.label = text.text("scc.gui.section.base", CalculatorText.grouped(kinds));
            rows.add(header);
            for (CalculatorAnswerData.Entry entry : result.getBaseResources()) {
                Row row = new Row();
                row.type = RowType.ITEM;
                row.item = entry.getItem();
                row.amount = entry.getAmount();
                row.color = SccGui.BASE_COLOR;
                row.label = CalculatorText.grouped(entry.getAmount()) + "x " + CalculatorText.itemName(entry.getItem());
                if (model.isSubtractInventory()) {
                    long have = CalculatorInventory.amountOf(inventory, entry.getItem());
                    row.right = CalculatorInventory.haveText(have, entry.getAmount(), text, language);
                    row.rightColor = have >= entry.getAmount() ? SccGui.GOOD : SccGui.BAD;
                }
                rows.add(row);
            }
            for (CalculatorAnswerData.FluidEntry entry : result.getBaseFluids()) {
                Row row = new Row();
                row.type = RowType.FLUID;
                row.fluid = entry.getFluid();
                row.amount = entry.getAmount();
                row.color = SccGui.BASE_COLOR;
                row.label = CalculatorText.grouped(entry.getAmount()) + " mB "
                    + CalculatorText.fluidName(entry.getFluid());
                rows.add(row);
            }
            if (!result.getLeftovers()
                .isEmpty()) {
                Row leftoverHeader = new Row();
                leftoverHeader.type = RowType.HEADER;
                leftoverHeader.label = text.text("scc.gui.section.leftover");
                rows.add(leftoverHeader);
                for (CalculatorAnswerData.Entry entry : result.getLeftovers()) {
                    Row row = new Row();
                    row.type = RowType.ITEM;
                    row.item = entry.getItem();
                    row.amount = entry.getAmount();
                    row.color = SccGui.MUTED;
                    row.label = CalculatorText.grouped(entry.getAmount()) + "x "
                        + CalculatorText.itemName(entry.getItem());
                    rows.add(row);
                }
            }
        } else {
            Row treeHeader = new Row();
            treeHeader.type = RowType.HEADER;
            treeHeader.label = text.text("scc.gui.section.tree");
            rows.add(treeHeader);
            if (result.getRoot() != null) {
                if (tree.isEmpty() || !rootMatches(result.getRoot())) {
                    tree.setRoot(result.getRoot(), 2);
                }
                for (CraftTree.Row treeRow : tree.rows()) {
                    Row row = new Row();
                    row.type = RowType.TREE;
                    row.treeRow = treeRow;
                    rows.add(row);
                }
            }
            Row stepsHeader = new Row();
            stepsHeader.type = RowType.HEADER;
            stepsHeader.label = text.text(
                "scc.gui.section.steps",
                CalculatorText.grouped(
                    result.getSteps()
                        .size()));
            rows.add(stepsHeader);
            int index = 1;
            for (CalculatorAnswerData.Step step : result.getSteps()) {
                Row row = new Row();
                row.type = RowType.STEP;
                row.item = step.getItem();
                row.amount = step.getProduced();
                row.recipeId = step.getRecipeId();
                row.machineType = step.getMachineType();
                row.color = SccGui.TEXT;
                row.label = index++ + ". "
                    + CalculatorText.grouped(step.getProduced())
                    + "x "
                    + CalculatorText.itemName(step.getItem());
                row.right = CalculatorText.machineName(step.getMachineType()) + "  x"
                    + CalculatorText.grouped(step.getCrafts());
                rows.add(row);
            }
        }
    }

    private boolean rootMatches(OrderTreeData.Node rootNode) {
        return tree.root() == rootNode;
    }

    private void clampScroll() {
        int max = Math.max(0, rows.size() * ROW_H - listH);
        scroll = Math.max(0, Math.min(max, scroll));
    }

    private int hoveredListRow(int mouseX, int mouseY) {
        if (mouseX < listX || mouseX >= listX + listW || mouseY < listY || mouseY >= listY + listH) {
            return -1;
        }
        int index = (mouseY - listY + scroll) / ROW_H;
        return index >= 0 && index < rows.size() ? index : -1;
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (amountBox != null) {
            amountBox.updateCursorCounter();
        }
        if (requestDue > 0L && System.currentTimeMillis() >= requestDue) {
            requestNow();
        }
    }

    @Override
    public void onGuiClosed() {
        CalculatorClientState.clearListener(listener);
        super.onGuiClosed();
    }

    private void close() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null) {
            mc.displayGuiScreen(parent);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            close();
            return;
        }
        if (keyCode == Keyboard.KEY_TAB) {
            setMode(
                model.getMode() == CalculatorModel.MODE_BASE ? CalculatorModel.MODE_TREE : CalculatorModel.MODE_BASE);
            return;
        }
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
            boolean changed = model.applyEnter();
            if (amountBox != null) {
                amountBox.setText(model.getAmountText());
            }
            if (changed) {
                requestNow();
            }
            return;
        }
        if (keyCode == Keyboard.KEY_E && (amountBox == null || !amountBox.isFocused())) {
            close();
            return;
        }
        if (amountBox != null && amountBox.isFocused()) {
            if (keyCode == 0 && !CalculatorModel.allowedAmountText(String.valueOf(typedChar))) {
                return;
            }
            if (amountBox.textboxKeyTyped(typedChar, keyCode)) {
                boolean changed = model.setAmountText(amountBox.getText());
                if (changed) {
                    afterAmountChange(false);
                }
                return;
            }
            if (typedChar != 0) {
                return;
            }
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        for (SccButton each : buttons) {
            if (each != null && each.click(mouseX, mouseY)) {
                return;
            }
        }
        if (amountBox != null && overAmountField(mouseX, mouseY)) {
            amountBox.mouseClicked(mouseX - amountBox.xPosition, mouseY - amountBox.yPosition, button);
            amountBox.setFocused(true);
            return;
        }
        if (amountBox != null) {
            amountBox.setFocused(false);
        }
        int index = hoveredListRow(mouseX, mouseY);
        if (index >= 0) {
            Row row = rows.get(index);
            ItemKey key = row.itemKey();
            if (key != null && button == 1) {
                applyChoice(CalculatorChoiceMessage.OP_CYCLE_RECIPE, key);
                return;
            }
            if (key != null && button == 0 && isShiftKeyDown()) {
                applyChoice(CalculatorChoiceMessage.OP_TOGGLE_BASE, key);
                return;
            }
            boolean ctrl = isCtrlKeyDown();
            if (row.type == RowType.TREE && row.treeRow != null) {
                OrderTreeData.Node node = row.treeRow.node();
                if (ctrl && node != null && node.getItem() != null) {
                    setTarget(node.getItem());
                } else if (row.treeRow.expandable()) {
                    tree.toggle(row.treeRow.path());
                    rebuildRows();
                    clampScroll();
                }
                return;
            }
            if (key != null && (ctrl || row.type == RowType.ITEM && model.getMode() == CalculatorModel.MODE_BASE)) {
                setTarget(key);
                return;
            }
            return;
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    private void applyChoice(byte operation, ItemKey key) {
        if (key == null) {
            return;
        }
        CalculatorClientState.choice(operation, key.toStack(1));
        pendingNonce = 0;
        inFlightTarget = null;
        requestDue = -1L;
        requestNow();
    }

    private boolean overAmountField(int mouseX, int mouseY) {
        return amountBox != null && mouseX >= amountBox.xPosition
            && mouseX < amountBox.xPosition + amountBox.width
            && mouseY >= amountBox.yPosition
            && mouseY < amountBox.yPosition + amountBox.height;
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
        boolean shift = isShiftKeyDown();
        boolean ctrl = isCtrlKeyDown();
        if (overAmountField(mouseX, mouseY)) {
            if (model.wheelAmount(Math.signum(wheel), shift, ctrl)) {
                if (amountBox != null) {
                    amountBox.setText(model.getAmountText());
                }
                requestNow();
            }
            return;
        }
        if (mouseX >= listX && mouseX < listX + listW && mouseY >= listY && mouseY < listY + listH) {
            scroll -= (int) (Math.signum(wheel) * (shift ? 95 : 38));
            clampScroll();
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        SccGui.panel(left, top, panelW, panelH, SccGui.BG);
        SccGui.rect(left + 1, top + 1, left + panelW - 1, top + HEADER_H - 2, SccGui.HEADER);
        SccGui.rect(left + 1, top + HEADER_H - 2, left + panelW - 1, top + HEADER_H - 1, SccGui.BORDER);
        if (targetStack != null) {
            ItemStack icon = targetStack.copy();
            icon.stackSize = 1;
            CraftTreePanel.drawItem(fontRendererObj, itemRender, mc.getTextureManager(), icon, left + 7, top + 5);
        }
        String name = CalculatorText.itemName(model.getTarget());
        int titleWidth = Math.min(fontRendererObj.getStringWidth(name), Math.max(40, panelW - 70));
        SccGui.clippedText(fontRendererObj, name, left + 28, top + 9, titleWidth, SccGui.ACCENT);
        String subtitle = text.text("scc.gui.subtitle", CalculatorText.grouped(model.getAmount()));
        int maxStack = 64;
        try {
            if (targetStack != null && targetStack.getItem() != null) {
                maxStack = targetStack.getMaxStackSize();
            }
        } catch (Throwable ignored) {
            maxStack = 64;
        }
        String stacks = CalculatorModel.stacksText(model.getAmount(), maxStack);
        if (!stacks.isEmpty()) {
            subtitle = subtitle + "  (" + stacks + ")";
        }
        int subtitleX = left + 28 + titleWidth + 8;
        SccGui.clippedText(
            fontRendererObj,
            subtitle,
            subtitleX,
            top + 9,
            Math.max(20, left + panelW - 8 - subtitleX),
            SccGui.MUTED);
        if (amountBox != null) {
            amountBox.drawTextBox();
        }
        SccButton.renderAll(buttons, fontRendererObj, mouseX, mouseY);

        SccGui.rect(listX, listY, listX + listW, listY + listH, SccGui.PANEL);
        beginScissor(listX, listY, listW, listH);
        int firstY = listY - scroll;
        int hoveredRow = hoveredListRow(mouseX, mouseY);
        for (int i = 0; i < rows.size(); i++) {
            int rowY = firstY + i * ROW_H;
            if (rowY + ROW_H < listY || rowY > listY + listH) {
                continue;
            }
            Row row = rows.get(i);
            boolean hover = i == hoveredRow;
            if (row.type == RowType.HEADER) {
                SccGui.rect(listX + 1, rowY, listX + listW - 1, rowY + ROW_H, SccGui.ROW_SELECTED);
                SccGui.clippedText(fontRendererObj, row.label, listX + 6, rowY + 5, listW - 12, SccGui.ACCENT);
            } else if (row.type == RowType.TREE) {
                CraftTreePanel.drawRow(
                    fontRendererObj,
                    itemRender,
                    mc.getTextureManager(),
                    row.treeRow,
                    listX,
                    listY,
                    listW,
                    rowY,
                    hover,
                    text,
                    CalculatorText.language(),
                    inventory,
                    model.isSubtractInventory());
            } else {
                if (hover) {
                    SccGui.rect(listX + 1, rowY, listX + listW - 1, rowY + ROW_H, SccGui.ROW_HOVER);
                }
                int x = listX + 5;
                if (row.type == RowType.FLUID && row.fluid != null) {
                    TerminalFluidDrawer.INSTANCE.drawSlot(
                        fontRendererObj,
                        TerminalFluidKey.of(row.fluid.getFluid(), row.fluid.getTag()),
                        0L,
                        x,
                        rowY + 1);
                    x += 20;
                } else if (row.item != null) {
                    CraftTreePanel.drawItem(
                        fontRendererObj,
                        itemRender,
                        mc.getTextureManager(),
                        row.item.toStack(1),
                        x,
                        rowY + 1);
                    x += 20;
                }
                int rightWidth = row.right.isEmpty() ? 0 : fontRendererObj.getStringWidth(row.right);
                int maxText = Math.max(20, listX + listW - 6 - rightWidth - 8 - x);
                SccGui.clippedText(fontRendererObj, row.label, x, rowY + 5, maxText, row.color);
                if (!row.right.isEmpty()) {
                    fontRendererObj.drawString(row.right, listX + listW - rightWidth - 6, rowY + 5, row.rightColor);
                }
            }
        }
        endScissor();
        SccGui.panel(listX, listY, listW, listH, 0);
        renderScrollbar();
        renderFooter();
        renderTooltips(mouseX, mouseY, hoveredRow);
    }

    private void renderScrollbar() {
        int total = rows.size() * ROW_H;
        if (total > listH) {
            int x = listX + listW - 3;
            int thumb = Math.max(16, listH * listH / total);
            int range = Math.max(1, total - listH);
            int y = listY + (int) ((long) (listH - thumb) * scroll / range);
            SccGui.rect(x, listY, x + 2, listY + listH, SccGui.SCROLL_THUMB);
            SccGui.rect(x, y, x + 2, y + thumb, SccGui.ACCENT);
        }
    }

    private void renderFooter() {
        int y = top + panelH - FOOTER_H + 3;
        String line;
        if (result == null) {
            line = status.isEmpty() ? tr("scc.msg.nodata") : status;
        } else if (result.getBaseResources()
            .isEmpty()
            && result.getBaseFluids()
                .isEmpty()) {
                    line = tr("scc.msg.norecipe");
                } else {
                    long total = 0L;
                    for (CalculatorAnswerData.Entry entry : result.getBaseResources()) {
                        total += entry.getAmount();
                    }
                    int baseCount = result.getBaseResources()
                        .size()
                        + result.getBaseFluids()
                            .size();
                    line = text.text(
                        "scc.gui.summary",
                        CalculatorText.grouped(baseCount),
                        CalculatorText.grouped(total),
                        CalculatorText.grouped(
                            result.getSteps()
                                .size()));
                    if (result.isTruncated()) {
                        line = line + "  " + tr("scc.gui.truncated");
                    }
                }
        SccGui.clippedText(fontRendererObj, line, left + 8, y, panelW - 16, SccGui.MUTED);
        String hint = tr(model.getMode() == CalculatorModel.MODE_BASE ? "scc.gui.hint.base" : "scc.gui.hint");
        SccGui.clippedText(fontRendererObj, hint, left + 8, y + 10, panelW - 16, SccGui.MUTED);
    }

    private void renderTooltips(int mouseX, int mouseY, int hoveredRow) {
        List<String> buttonTip = SccButton.tooltipAt(buttons, mouseX, mouseY);
        if (buttonTip != null && !buttonTip.isEmpty()) {
            SccGui.tooltip(fontRendererObj, buttonTip, mouseX, mouseY, width, height);
            return;
        }
        if (overAmountField(mouseX, mouseY)) {
            List<String> lines = new ArrayList<String>(2);
            lines.add(EnumChatFormatting.WHITE + tr("scc.gui.amount.math.tip"));
            lines.add(EnumChatFormatting.GRAY + tr("scc.gui.amount.wheel.tip"));
            SccGui.tooltip(fontRendererObj, lines, mouseX, mouseY, width, height);
            return;
        }
        if (hoveredRow >= 0 && hoveredRow < rows.size()) {
            Row row = rows.get(hoveredRow);
            if (row.type == RowType.TREE && row.treeRow != null) {
                SccGui.tooltip(
                    fontRendererObj,
                    CraftTreePanel.tooltip(
                        row.treeRow,
                        text,
                        CalculatorText.language(),
                        CalculatorText.names(),
                        inventory,
                        model.isSubtractInventory()),
                    mouseX,
                    mouseY,
                    width,
                    height);
            } else if (row.item != null) {
                List<String> lines = new ArrayList<String>(5);
                lines.add(EnumChatFormatting.WHITE + CalculatorText.itemName(row.item));
                lines
                    .add(EnumChatFormatting.GRAY + text.text("scc.tooltip.amount", CalculatorText.grouped(row.amount)));
                if (row.machineType != null || row.recipeId != null) {
                    lines.add(
                        EnumChatFormatting.AQUA
                            + text.text("scc.tooltip.recipe", CalculatorText.machineName(row.machineType)));
                }
                if (row.type == RowType.STEP) {
                    lines.add(EnumChatFormatting.DARK_GRAY + tr("scc.tooltip.help4"));
                } else if (model.isSubtractInventory() && row.rightColor == SccGui.BAD) {
                    lines.add(EnumChatFormatting.RED + row.right);
                }
                SccGui.tooltip(fontRendererObj, lines, mouseX, mouseY, width, height);
            } else if (row.type == RowType.FLUID && row.fluid != null) {
                List<String> lines = new ArrayList<String>(2);
                lines.add(EnumChatFormatting.WHITE + CalculatorText.fluidName(row.fluid));
                lines
                    .add(EnumChatFormatting.GRAY + text.text("scc.tooltip.amount", CalculatorText.grouped(row.amount)));
                SccGui.tooltip(fontRendererObj, lines, mouseX, mouseY, width, height);
            }
        }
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

    private static String tr(String key, Object... args) {
        return CalculatorText.tr(key, args);
    }
}
