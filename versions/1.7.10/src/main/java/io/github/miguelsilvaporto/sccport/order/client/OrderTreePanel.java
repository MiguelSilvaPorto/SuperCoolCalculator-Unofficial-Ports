/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Craft tree panel, ingredient option menu and recipe picker rendering adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), files client/screen/CraftTreePanel.java and
 * client/screen/RecipePicker.java, and drawing primitives SccGui.java / SccButton.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.craft.MissingReason;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.craft.ToolMaterials;
import io.github.miguelsilvaporto.sccport.order.OrderIngredientData;
import io.github.miguelsilvaporto.sccport.order.OrderLimits;
import io.github.miguelsilvaporto.sccport.order.OrderPlanData;
import io.github.miguelsilvaporto.sccport.order.OrderRecipeData;
import io.github.miguelsilvaporto.sccport.order.OrderTreeData;
import io.github.miguelsilvaporto.sccport.order.OrderTreeRequestMessage;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;

/** Client-side craft tree window drawn over the order dialog. */
@SideOnly(Side.CLIENT)
public final class OrderTreePanel {

    private static final int HEADER_ICON_SLOT = 18;

    private static final class Icon {

        final ItemStack stack;
        final int x;
        final int y;

        /** Twelve pixels instead of sixteen: a title bar is lower than an item. */
        final boolean small;

        Icon(ItemStack stack, int x, int y) {
            this(stack, x, y, false);
        }

        Icon(ItemStack stack, int x, int y, boolean small) {
            this.small = small;
            this.stack = stack;
            this.x = x;
            this.y = y;
        }
    }

    private final int terminalX;
    private final int terminalY;
    private final int terminalZ;
    private final OrderTreeModel model = new OrderTreeModel();
    private final OrderRecipePickerModel picker = new OrderRecipePickerModel();
    private final OrderTreeClientState.Listener listener;
    private int pendingTreeNonce;
    private int pendingOptionsNonce;
    private boolean choicePending;
    /** Opened from a missing item: the other items that fit are shown at once. */
    private boolean offerOthers;
    private Runnable onChanged;
    private List<String> tooltipLines = Collections.emptyList();
    private final List<Runnable> itemOverlays = new ArrayList<Runnable>();

    public OrderTreePanel(int terminalX, int terminalY, int terminalZ) {
        this.terminalX = terminalX;
        this.terminalY = terminalY;
        this.terminalZ = terminalZ;
        this.listener = new OrderTreeClientState.Listener() {

            @Override
            public void onTree(OrderTreeData data) {
                if (!model.isOpen() || data == null || data.getNonce() != pendingTreeNonce) {
                    return;
                }
                pendingTreeNonce = 0;
                boolean wasChoice = choicePending;
                choicePending = false;
                if (!model.apply(data, System.currentTimeMillis())) {
                    return;
                }
                if (wasChoice && onChanged != null) {
                    onChanged.run();
                }
                if (offerOthers) {
                    offerOthers = false;
                    OrderTreeModel.Row row = model.choiceRow();
                    if (row != null
                        && model.openOptions(row, model.left() + OrderTreeModel.WIDTH / 3, model.rowY(row) + 18)) {
                        requestOptions();
                    }
                }
            }

            @Override
            public void onRecipePage(OrderRecipeData data) {
                if (picker.isOpen()) {
                    picker.accept(data);
                }
            }

            @Override
            public void onIngredientOptions(OrderIngredientData data) {
                if (!model.optionMenuOpen() || data == null || data.getNonce() != pendingOptionsNonce) {
                    return;
                }
                pendingOptionsNonce = 0;
                model.applyOptions(data);
            }
        };
    }

    public OrderTreeModel getModel() {
        return model;
    }

    public OrderRecipePickerModel getPickerModel() {
        return picker;
    }

    /** Item drawn under the mouse in the tree header, rows, option menu or recipe picker. */
    public ItemStack itemUnderMouse(int mouseX, int mouseY) {
        if (!model.isOpen()) {
            return null;
        }
        int left = model.left();
        int top = model.top();
        if (picker.isOpen()) {
            if (inRect(mouseX, mouseY, picker.left() + 5, picker.top() + 1, 18, 18)) {
                ItemKey item = picker.getItem();
                return item == null ? null : item.toStack(1);
            }
            if (picker.isLoading() || picker.getErrorKey() != null) {
                return null;
            }
            int ax = picker.areaX();
            int ay = picker.areaY();
            int aw = picker.areaW();
            int ah = picker.areaH();
            if (!inRect(mouseX, mouseY, ax, ay, aw, ah)) {
                return null;
            }
            for (OrderRecipePickerModel.CardLayout layout : picker.cards()) {
                int cardY = picker.cardY(layout);
                if (cardY + layout.height() < ay || cardY >= ay + ah) {
                    continue;
                }
                List<OrderRecipeData.Slot> slots = layout.card()
                    .getSlots();
                for (int index = 0; index < slots.size(); index++) {
                    if (picker.slotHovered(layout, index, mouseX, mouseY)) {
                        ItemKey shown = slots.get(index)
                            .getShownItem();
                        return shown == null ? null : shown.toStack(1);
                    }
                }
                if (picker.outputHovered(layout, mouseX, mouseY)) {
                    ItemKey output = picker.getItem();
                    return output == null ? null : output.toStack(1);
                }
                if (picker.machineHovered(layout, mouseX, mouseY)) {
                    return machineStack(
                        layout.card()
                            .getMachineType());
                }
            }
            return null;
        }
        if (model.optionMenuOpen()) {
            int optionLeft = model.optionLeft();
            int optionTop = model.optionTop();
            int optionHeight = model.optionHeight();
            if (!inRect(mouseX, mouseY, optionLeft, optionTop, OrderTreeModel.OPTION_W, optionHeight)) {
                return null;
            }
            int row = (int) ((mouseY - (optionTop + 2)) / OrderTreeModel.OPTION_ROW);
            if (row >= 0 && row < model.optionShown()) {
                OrderTreeModel.OptionEntry entry = model.optionEntry(row);
                if (entry != null && entry.getKind() == OrderTreeModel.OptionEntry.ITEM && entry.getItem() != null) {
                    return entry.getItem()
                        .toStack(1);
                }
            }
            return null;
        }
        if (inRect(mouseX, mouseY, left + 5, top + 1, 18, 18)) {
            ItemKey target = model.getTarget();
            return target == null ? null : target.toStack(1);
        }
        OrderTreeModel.Row row = model.rowAt(mouseX, mouseY);
        if (row != null && row.node() != null
            && row.node()
                .getItem() != null) {
            return row.node()
                .getItem()
                .toStack(1);
        }
        return null;
    }

    public void onChanged(Runnable callback) {
        this.onChanged = callback;
    }

    public boolean isOpen() {
        return model.isOpen();
    }

    public void open(ItemKey target, int amount, int orderX, int orderY, int orderWidth, int orderHeight,
        int screenWidth, int screenHeight, ItemKey focus) {
        if (target == null) {
            return;
        }
        int left = orderX + orderWidth / 2 - OrderTreeModel.WIDTH / 2;
        int top = orderY + orderHeight / 2 - OrderTreeModel.HEIGHT / 2;
        left = Math.max(0, Math.min(left, Math.max(0, screenWidth - OrderTreeModel.WIDTH)));
        top = Math.max(0, Math.min(top, Math.max(0, screenHeight - OrderTreeModel.HEIGHT)));
        picker.close();
        model.openLoading(target, Math.max(1, amount), left, top, focus);
        offerOthers = focus != null;
        pendingOptionsNonce = 0;
        choicePending = false;
        tooltipLines = Collections.emptyList();
        OrderTreeClientState.setListener(listener);
        pendingTreeNonce = OrderTreeClientState
            .requestTree(terminalX, terminalY, terminalZ, target.toStack(1), Math.max(1, amount));
    }

    public void close() {
        model.close();
        picker.close();
        pendingTreeNonce = 0;
        pendingOptionsNonce = 0;
        choicePending = false;
        tooltipLines = Collections.emptyList();
        OrderTreeClientState.clearListener(listener);
    }

    private void requestPage(int page) {
        ItemKey item = picker.getItem();
        if (item == null || page < 0) {
            return;
        }
        int nonce = OrderTreeClientState
            .requestRecipes(terminalX, terminalY, terminalZ, item.toStack(1), page, picker.getPageSize());
        picker.beginRequest(page, nonce);
    }

    private void requestOptions() {
        if (!model.optionMenuOpen()) {
            return;
        }
        ItemKey item = model.optionRequestItem();
        String key = model.optionIngredientKey();
        if (item == null || key == null) {
            return;
        }
        pendingOptionsNonce = OrderTreeClientState
            .requestIngredientOptions(terminalX, terminalY, terminalZ, item.toStack(1), key);
    }

    private void openPicker(OrderTreeModel.Row row) {
        if (row == null || row.node()
            .getRecipeCount() <= 0) {
            return;
        }
        ItemKey item = row.node()
            .getItem();
        if (item == null) {
            return;
        }
        int amount = (int) Math.max(
            1L,
            Math.min(
                Integer.MAX_VALUE,
                row.node()
                    .getAmount()));
        String planned = row.node()
            .getRecipeId();
        String fixed = row.node()
            .isFixedRecipe() ? planned : null;
        picker.open(
            item,
            amount,
            planned,
            fixed,
            model.left() + 5,
            model.top() + 5,
            OrderTreeModel.WIDTH - 10,
            OrderTreeModel.HEIGHT - 10,
            OrderLimits.MAX_RECIPE_PAGE);
        requestPage(0);
    }

    private void sendRuleAction(OrderRecipePickerModel.Pick pick) {
        ItemKey item = picker.getItem();
        if (item == null || pick == null) {
            return;
        }
        String encoded = RecipeRules.REGISTRY.encode(item);
        String op = OrderRecipePickerModel.actionOp(pick, encoded);
        if (op == null) {
            return;
        }
        int nonce = OrderTreeClientState
            .rule(terminalX, terminalY, terminalZ, item.toStack(1), picker.getPage(), picker.getPageSize(), op);
        picker.beginRequest(picker.getPage(), nonce);
    }

    private void pickRecipe(ItemKey item, String recipeId) {
        if (item == null || model.getTarget() == null) {
            return;
        }
        picker.close();
        int nonce = OrderTreeClientState.fixRecipe(
            terminalX,
            terminalY,
            terminalZ,
            model.getTarget()
                .toStack(1),
            model.getAmount(),
            item.toStack(1),
            recipeId);
        pendingTreeNonce = nonce;
        choicePending = true;
    }

    private void pickIngredient(OrderTreeModel.OptionEntry entry, ItemKey requestItem, String ingredientKey) {
        if (entry == null || model.getTarget() == null) {
            return;
        }
        if (requestItem == null || ingredientKey == null) {
            return;
        }
        byte kind;
        ItemStack choiceItem = null;
        if (entry.getKind() == OrderTreeModel.OptionEntry.AUTO) {
            kind = OrderTreeRequestMessage.CHOICE_AUTO;
        } else if (entry.getKind() == OrderTreeModel.OptionEntry.ANY) {
            kind = OrderTreeRequestMessage.CHOICE_ANY;
        } else {
            kind = OrderTreeRequestMessage.CHOICE_ITEM;
            choiceItem = entry.getItem() == null ? null
                : entry.getItem()
                    .toStack(1);
        }
        pendingOptionsNonce = 0;
        int nonce = OrderTreeClientState.fixIngredient(
            terminalX,
            terminalY,
            terminalZ,
            model.getTarget()
                .toStack(1),
            model.getAmount(),
            requestItem.toStack(1),
            ingredientKey,
            kind,
            choiceItem);
        pendingTreeNonce = nonce;
        choicePending = true;
    }

    public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if (!model.isOpen()) {
            return false;
        }
        if (choicePending) {
            return true;
        }
        if (picker.isOpen()) {
            if (button == 0 && OrderRecipePickerModel.in(mouseX, mouseY, picker.closeButton())) {
                picker.close();
                return true;
            }
            if (button == 0 && OrderRecipePickerModel.in(mouseX, mouseY, picker.prevButton())) {
                if (picker.hasPrev()) {
                    requestPage(picker.getPage() - 1);
                }
                return true;
            }
            if (button == 0 && OrderRecipePickerModel.in(mouseX, mouseY, picker.nextButton())) {
                if (picker.hasNext()) {
                    requestPage(picker.getPage() + 1);
                }
                return true;
            }
            OrderRecipePickerModel.Pick pick = picker
                .click(mouseX, mouseY, button, GuiScreen.isShiftKeyDown(), GuiScreen.isCtrlKeyDown());
            if (pick != null) {
                if (pick.isRuleAction()) {
                    sendRuleAction(pick);
                } else {
                    pickRecipe(picker.getItem(), pick.automatic ? null : pick.recipeId);
                }
            }
            return true;
        }
        if (model.optionMenuOpen()) {
            // The click closes the menu, and with it goes the answer to what was being chosen for.
            ItemKey requestItem = model.optionRequestItem();
            String ingredientKey = model.optionIngredientKey();
            OrderTreeModel.OptionEntry entry = model.clickOptions(mouseX, mouseY);
            if (entry != null) {
                pickIngredient(entry, requestItem, ingredientKey);
            }
            return true;
        }
        if (!model.contains(mouseX, mouseY)) {
            close();
            return true;
        }
        OrderTreeModel.Row row = model.rowAt(mouseX, mouseY);
        if (row == null) {
            return true;
        }
        int rowY = model.rowY(row);
        boolean shift = GuiScreen.isShiftKeyDown();
        if (button == 2 || (button == 1 && shift)) {
            if (model.openOptions(row, mouseX, mouseY)) {
                requestOptions();
            }
            return true;
        }
        if (button == 1) {
            openPicker(row);
            return true;
        }
        if (button == 0) {
            if (model.onVariant(row, rowY, mouseX, mouseY)) {
                if (model.openOptions(row, mouseX, mouseY)) {
                    requestOptions();
                }
                return true;
            }
            if (model.onSwap(row, rowY, mouseX, mouseY)) {
                openPicker(row);
                return true;
            }
            if (row.node()
                .expandable()) {
                model.toggleCollapse(row);
            }
        }
        return true;
    }

    public boolean mouseScrolled(int mouseX, int mouseY, double wheel) {
        if (!model.isOpen()) {
            return false;
        }
        if (picker.isOpen()) {
            picker.mouseScrolled(wheel);
            return true;
        }
        if (model.optionMenuOpen()) {
            model.mouseScrolled(wheel);
            return true;
        }
        model.mouseScrolled(wheel);
        return true;
    }

    public boolean keyTyped(char typedChar, int keyCode) {
        if (!model.isOpen()) {
            return false;
        }
        if (keyCode == 1) {
            if (picker.isOpen()) {
                picker.close();
            } else if (model.optionMenuOpen()) {
                model.closeOptions();
            } else {
                close();
            }
        }
        return true;
    }

    public void render(FontRenderer font, int mouseX, int mouseY, int screenWidth, int screenHeight) {
        if (!model.isOpen() || font == null) {
            return;
        }
        tooltipLines = Collections.emptyList();
        itemOverlays.clear();
        int x = model.left();
        int y = model.top();
        SccGui.panel(x, y, OrderTreeModel.WIDTH, OrderTreeModel.HEIGHT, SccGui.BG);
        SccGui.header(x + 1, y + 1, OrderTreeModel.WIDTH - 2, 14);
        List<Icon> treeIcons = new ArrayList<Icon>();
        drawHeader(font, x, y, treeIcons);
        drawRows(font, x, y, mouseX, mouseY, treeIcons);
        drawLegend(font, x, y);
        if (model.getRoot() == null) {
            if (model.isLoading()) {
                drawCentered(font, I18n.format("scc.gui.order.preview.wait"), x, y, SccGui.MUTED);
            } else if (model.getReasonKey() != null) {
                drawCentered(font, I18n.format(model.getReasonKey()), x, y, SccGui.BAD);
            }
        } else if (model.getRows()
            .size() > OrderTreeModel.VISIBLE_ROWS) {
                SccGui.verticalScrollbar(
                    x + OrderTreeModel.WIDTH - 9,
                    y + OrderTreeModel.TOP,
                    OrderTreeModel.LIST_HEIGHT,
                    model.getRows()
                        .size(),
                    1,
                    OrderTreeModel.VISIBLE_ROWS,
                    model.getScroll());
            }
        drawIcons(font, treeIcons);
        if (model.optionMenuOpen()) {
            drawOptionMenu(font, x, y, mouseX, mouseY);
        }
        if (picker.isOpen()) {
            drawPicker(font, mouseX, mouseY);
        }
        if (!tooltipLines.isEmpty()) {
            SccGui.aboveItem(SccGui.DIALOG_ITEM_Z, new Runnable() {

                @Override
                public void run() {
                    SccGui.tooltip(font, tooltipLines, mouseX, mouseY, screenWidth, screenHeight);
                }
            });
        }
    }

    private void drawHeader(FontRenderer font, int x, int y, List<Icon> icons) {
        ItemKey target = model.getTarget();
        if (target == null) {
            return;
        }
        ItemStack stack = target.toStack(1);
        icons.add(new Icon(stack, x + 7, y + 2, true));
        String title = I18n.format("scc.gui.tree.title", SccGui.num(model.getAmount()), stack.getDisplayName());
        if (font.getStringWidth(title) > 286) {
            // The name matters more than the words in front of it.
            title = SccGui.num(model.getAmount()) + "\u00d7 " + stack.getDisplayName();
        }
        SccGui.fittedText(font, title, x + 25, y + 5, 286, SccGui.ACCENT);
    }

    private void drawRows(FontRenderer font, int x, int y, int mouseX, int mouseY, List<Icon> icons) {
        if (model.getRoot() == null) {
            return;
        }
        int listTop = y + OrderTreeModel.TOP;
        SccGui.inset(
            x + OrderTreeModel.LIST_X_INSET,
            listTop - 2,
            OrderTreeModel.LIST_WIDTH,
            OrderTreeModel.LIST_HEIGHT + 4);
        boolean overlay = picker.isOpen() || model.optionMenuOpen();
        OrderTreeModel.Row hovered = overlay ? null : model.rowAt(mouseX, mouseY);
        int visible = model.visibleRowCount();
        for (int slot = 0; slot < visible; slot++) {
            OrderTreeModel.Row row = model.visibleRow(slot);
            if (row == null) {
                break;
            }
            final int rowY = listTop + slot * OrderTreeModel.ROW_H;
            final OrderTreeData.Node node = row.node();
            final boolean hover = hovered == row;
            final boolean focused = model.getFocusItem() != null && model.getFocusItem()
                .equals(node.getItem());
            itemOverlays.add(new Runnable() {

                @Override
                public void run() {
                    if (focused) {
                        long elapsed = System.currentTimeMillis() - model.getFocusSince();
                        int alpha = elapsed < 2000L ? 34 + (int) (48.0D * (0.5D + 0.5D * Math.sin(elapsed / 120.0D)))
                            : 34;
                        SccGui.rect(
                            x + 6,
                            rowY,
                            x + OrderTreeModel.WIDTH - 10,
                            rowY + OrderTreeModel.ROW_H,
                            alpha << 24 | SccGui.WARN & 0xFFFFFF);
                        SccGui.outline(x + 6, rowY, OrderTreeModel.WIDTH - 16, OrderTreeModel.ROW_H, SccGui.WARN);
                    }
                    if (hover) {
                        SccGui.rect(
                            x + 6,
                            rowY,
                            x + OrderTreeModel.WIDTH - 10,
                            rowY + OrderTreeModel.ROW_H,
                            SccGui.ROW_HOVER);
                    }
                }
            });
            int color = colourOf(node.getKind());
            SccGui.rect(x + 6, rowY + 1, x + 8, rowY + OrderTreeModel.ROW_H - 1, color);
            int railX = x + 12;
            for (int rail = 0; rail < row.rails().length; rail++) {
                if (row.rails()[rail]) {
                    int px = railX + rail * OrderTreeModel.INDENT + 3;
                    SccGui.rect(px, rowY, px + 1, rowY + OrderTreeModel.ROW_H, SccGui.TREE_LINE);
                }
            }
            if (row.depth() > 0) {
                int px = railX + (row.depth() - 1) * OrderTreeModel.INDENT + 3;
                int bottom = row.last() ? rowY + 9 : rowY + OrderTreeModel.ROW_H;
                SccGui.rect(px, rowY, px + 1, bottom, SccGui.TREE_LINE);
                SccGui.rect(px, rowY + 9, px + 7, rowY + 10, SccGui.TREE_LINE);
            }
            int markerX = railX + row.depth() * OrderTreeModel.INDENT;
            if (node.expandable()) {
                drawMarker(markerX, rowY + 9, !model.isCollapsed(row.path()));
            }
            int iconX = markerX + 7;
            if (node.getItem() != null) {
                icons.add(
                    new Icon(
                        node.getItem()
                            .toStack(1),
                        iconX,
                        rowY + 1));
            }
            int textX = iconX + 20;
            String itemName = node.isFluid() ? OrderPlanData.fluidName(node.getFluid())
                : node.getItem()
                    .toStack(1)
                    .getDisplayName();
            if (node.isTool() && node.getItem() != null) {
                String material = ToolMaterials.materialName(node.getItem());
                if (material != null && !material.trim()
                    .isEmpty()
                    && !itemName.toLowerCase(java.util.Locale.ROOT)
                        .contains(material.toLowerCase(java.util.Locale.ROOT))) {
                    itemName = material + " " + itemName;
                }
            }
            String text = node.isFluid() ? SccGui.num(node.getAmount()) + " mB " + itemName
                : SccGui.num(node.getAmount()) + "\u00d7 " + itemName;
            if (node.getPart() > 0) {
                text = text + "  (" + node.getPart() + "/" + node.getParts() + ")";
            }
            if (node.isRepeat()) {
                text = text + "  \u21b5";
            }
            if (node.isTool()) {
                boolean made = node.getRecipeId() != null;
                text = text + "  " + I18n.format(made ? "scc.gui.tree.tool.made" : "scc.gui.tree.tool.used");
            }
            int rightEdge = x + OrderTreeModel.WIDTH - 14;
            if (model.hasSwap(row)) {
                int bx = model.swapX();
                int by = rowY + 3;
                boolean over = hover && model.onSwap(row, rowY, mouseX, mouseY);
                SccGui.raised(
                    bx,
                    by,
                    OrderTreeModel.SWAP,
                    OrderTreeModel.SWAP,
                    over ? SccGui.BTN_HOVER_TOP : SccGui.BTN_TOP,
                    over ? SccGui.BTN_HOVER_BOT : SccGui.BTN_BOT,
                    over ? SccGui.ACCENT : SccGui.BORDER);
                SccGui.glyph(
                    "swap",
                    bx,
                    by,
                    OrderTreeModel.SWAP,
                    OrderTreeModel.SWAP,
                    over ? SccGui.GLYPH_ON : SccGui.GLYPH);
                rightEdge = bx - 3;
            }
            if (model.hasVariants(row)) {
                int bx = model.variantX(row);
                int by = rowY + 3;
                boolean over = hover && model.onVariant(row, rowY, mouseX, mouseY);
                SccGui.raised(
                    bx,
                    by,
                    OrderTreeModel.SWAP,
                    OrderTreeModel.SWAP,
                    over ? SccGui.BTN_HOVER_TOP : SccGui.BTN_TOP,
                    over ? SccGui.BTN_HOVER_BOT : SccGui.BTN_BOT,
                    over ? SccGui.ACCENT : SccGui.BORDER);
                SccGui.glyph(
                    "category",
                    bx,
                    by,
                    OrderTreeModel.SWAP,
                    OrderTreeModel.SWAP,
                    over ? SccGui.GLYPH_ON : SccGui.GLYPH);
                rightEdge = bx - 3;
            }
            if (node.isFixedRecipe() || node.isFixedIngredient()) {
                SccGui.glyph("pin", rightEdge - 8, rowY + 4, 8, 8, SccGui.WARN);
                rightEdge -= 11;
            }
            // Only something that is made has a maker; a stored item has none.
            String elsewhere = MissingReason.machineOf(node.getWhyMissing());
            String machine = elsewhere != null ? machineName(elsewhere)
                : node.getWhyMissing() != null
                    || node.getMachineType() == null && !node.expandable() && !model.hasSwap(row) ? ""
                        : machineName(node.getMachineType());
            if (!machine.isEmpty()) {
                int maxMachine = Math.min(font.getStringWidth(machine), 96);
                SccGui.clippedText(font, machine, rightEdge - maxMachine, rowY + 5, maxMachine, SccGui.MUTED);
                rightEdge -= maxMachine + 6;
            }
            int maxText = Math.max(20, rightEdge - textX);
            io.github.miguelsilvaporto.sccport.window.client.ClientFont.drawInRow(
                font,
                text,
                textX,
                rowY,
                maxText,
                node.getKind() == OrderTreeData.NodeKind.MISSING ? SccGui.BAD : SccGui.TEXT);
            if (hover) {
                if (model.hasSwap(row) && model.onSwap(row, rowY, mouseX, mouseY)) {
                    tooltipLines = java.util.Arrays.asList(
                        EnumChatFormatting.WHITE
                            + I18n.format("scc.gui.tree.swap.tip", Integer.valueOf(node.getRecipeCount())),
                        EnumChatFormatting.GRAY + I18n.format("scc.gui.tree.swap.tip2"));
                } else if (model.hasVariants(row) && model.onVariant(row, rowY, mouseX, mouseY)) {
                    tooltipLines = java.util.Arrays.asList(
                        EnumChatFormatting.WHITE
                            + I18n.format("scc.gui.tree.variant.tip", Integer.valueOf(node.getAcceptedCount())),
                        EnumChatFormatting.GRAY + I18n.format("scc.gui.tree.variant.tip2"));
                } else {
                    tooltipLines = rowTooltip(row);
                }
            }
        }
    }

    private static void drawMarker(int x, int y, boolean expanded) {
        int color = SccGui.ACCENT;
        if (expanded) {
            SccGui.rect(x, y - 2, x + 5, y - 1, color);
            SccGui.rect(x + 1, y - 1, x + 4, y, color);
            SccGui.rect(x + 2, y, x + 3, y + 1, color);
        } else {
            SccGui.rect(x + 1, y - 3, x + 2, y + 2, color);
            SccGui.rect(x + 2, y - 2, x + 3, y + 1, color);
            SccGui.rect(x + 3, y - 1, x + 4, y, color);
        }
    }

    private void drawLegend(FontRenderer font, int x, int y) {
        int ty = y + OrderTreeModel.HEIGHT - OrderTreeModel.FOOTER + 5;
        if (model.getNoteKey() != null) {
            // The long explanation does not fit one line; its short form does.
            String note = model.getNoteKey();
            String shortNote = I18n.format(note + ".short");
            SccGui.fittedText(
                font,
                shortNote.equals(note + ".short") ? I18n.format(note) : shortNote,
                x + 8,
                ty,
                304,
                SccGui.WARN);
            return;
        }
        int tx = x + 8;
        tx = legend(font, tx, ty, colourOf(OrderTreeData.NodeKind.STORAGE), "scc.gui.tree.legend.storage");
        tx = legend(font, tx, ty, colourOf(OrderTreeData.NodeKind.CRAFT), "scc.gui.tree.legend.craft");
        legend(font, tx, ty, colourOf(OrderTreeData.NodeKind.MISSING), "scc.gui.tree.legend.missing");
        String close = I18n.format("scc.gui.tree.close");
        int width = font.getStringWidth(close);
        font.drawString(close, x + OrderTreeModel.WIDTH - 8 - width, ty, SccGui.MUTED);
    }

    private static int legend(FontRenderer font, int x, int y, int color, String key) {
        SccGui.rect(x, y, x + 3, y + 7, color);
        String label = I18n.format(key);
        font.drawString(label, x + 6, y, SccGui.MUTED);
        return x + 6 + font.getStringWidth(label) + 8;
    }

    private void drawCentered(FontRenderer font, String text, int x, int y, int color) {
        int width = font.getStringWidth(text);
        font.drawString(text, x + OrderTreeModel.WIDTH / 2 - width / 2, y + 105, color);
    }

    private static int colourOf(OrderTreeData.NodeKind kind) {
        if (kind == null) {
            return SccGui.MUTED;
        }
        switch (kind) {
            case TARGET:
                return SccGui.ACCENT;
            case CRAFT:
                return SccGui.TREE_CRAFT;
            case STORAGE:
                return SccGui.GOOD;
            case MISSING:
            default:
                return SccGui.BAD;
        }
    }

    private List<String> rowTooltip(OrderTreeModel.Row row) {
        OrderTreeData.Node node = row.node();
        List<String> lines = new ArrayList<String>(8);
        ItemStack stack = node.getItem() == null ? null
            : node.getItem()
                .toStack(1);
        lines.add(
            EnumChatFormatting.WHITE
                + (node.isFluid() ? OrderPlanData.fluidName(node.getFluid()) : stack.getDisplayName()));
        lines.add(
            EnumChatFormatting.GRAY + I18n
                .format(node.isFluid() ? "scc.gui.tree.needFluid" : "scc.gui.tree.need", SccGui.num(node.getAmount())));
        if (node.getRecipeId() != null || node.getRuns() > 0) {
            long perRun = node.getRuns() > 0 ? Math.max(1L, node.getAmount() / node.getRuns()) : 1L;
            lines.add(
                EnumChatFormatting.AQUA
                    + I18n.format("scc.gui.tree.runs", SccGui.num(node.getRuns()), SccGui.num(perRun)));
            String machine = machineName(node.getMachineType());
            if (!machine.isEmpty()) {
                lines.add(EnumChatFormatting.DARK_AQUA + machine);
            }
            if (node.getRecipeId() != null) {
                lines.add(EnumChatFormatting.DARK_GRAY + node.getRecipeId());
            }
        } else if (node.getKind() == OrderTreeData.NodeKind.MISSING) {
            String why = OrderDialog.whyText(node.getWhyMissing());
            lines.add(
                EnumChatFormatting.RED + (why == null ? I18n.format("scc.gui.tree.kind.missing")
                    : I18n.format("scc.gui.tree.kind.missing.why", why)));
        } else {
            lines.add(EnumChatFormatting.GREEN + I18n.format("scc.gui.tree.kind.storage"));
        }
        if (node.getPart() > 0) {
            lines.add(
                EnumChatFormatting.LIGHT_PURPLE + I18n.format(
                    "scc.gui.tree.part.tip",
                    Integer.valueOf(node.getPart()),
                    Integer.valueOf(node.getParts())));
        } else if (node.getParts() > 1) {
            lines.add(
                EnumChatFormatting.LIGHT_PURPLE
                    + I18n.format("scc.gui.tree.split.tip", Integer.valueOf(node.getParts())));
        }
        if (node.isRepeat()) {
            lines.add(EnumChatFormatting.YELLOW + I18n.format("scc.gui.tree.repeat"));
        }
        if (node.isTool() && node.getItem() != null) {
            boolean made = node.getRecipeId() != null;
            lines.add(
                EnumChatFormatting.GRAY
                    + I18n.format(made ? "scc.gui.tree.tool.made.tip" : "scc.gui.tree.tool.used.tip"));
            String material = ToolMaterials.materialName(node.getItem());
            if (material != null && !material.trim()
                .isEmpty()) {
                lines.add(EnumChatFormatting.GRAY + I18n.format("scc.gui.tree.tool.material", material));
            }
        }
        if (node.isFixedRecipe()) {
            lines.add(EnumChatFormatting.GOLD + I18n.format("scc.gui.tree.fixed"));
        }
        if (node.isFixedIngredient()) {
            lines.add(
                EnumChatFormatting.GOLD
                    + I18n.format(node.isFixedAny() ? "scc.gui.choice.any" : "scc.gui.tree.option.fixed"));
        }
        if (node.getRecipeCount() > 1) {
            lines.add(
                EnumChatFormatting.DARK_GRAY
                    + I18n.format("scc.gui.tree.pick.tip", Integer.valueOf(node.getRecipeCount())));
        } else if (node.getRecipeCount() == 1) {
            lines.add(EnumChatFormatting.DARK_GRAY + I18n.format("scc.gui.tree.pick.tip.one"));
        }
        if (node.getIngredientKey() != null && node.getAcceptedCount() >= 2) {
            lines.add(
                EnumChatFormatting.DARK_GRAY
                    + I18n.format("scc.gui.tree.option.tip", Integer.valueOf(node.getAcceptedCount())));
        }
        return lines;
    }

    private void drawOptionMenu(FontRenderer font, int x, int y, int mouseX, int mouseY) {
        forgetDepth();
        List<Icon> icons = new ArrayList<Icon>();
        int left = model.optionLeft();
        int top = model.optionTop();
        int width = OrderTreeModel.OPTION_W;
        int height = model.optionHeight();
        SccGui.panel(left, top, width, height, SccGui.PANEL);
        int shown = model.optionShown();
        int scroll = model.optionScroll();
        for (int slot = 0; slot < shown; slot++) {
            OrderTreeModel.OptionEntry entry = model.optionEntry(slot);
            if (entry == null) {
                break;
            }
            int ey = top + 2 + slot * OrderTreeModel.OPTION_ROW;
            boolean hover = mouseX >= left && mouseX < left + width
                && mouseY >= ey
                && mouseY < ey + OrderTreeModel.OPTION_ROW;
            if (hover) {
                final int hoverTop = ey;
                itemOverlays.add(new Runnable() {

                    @Override
                    public void run() {
                        SccGui.rect(
                            left + 1,
                            hoverTop,
                            left + width - 1,
                            hoverTop + OrderTreeModel.OPTION_ROW,
                            SccGui.ROW_HOVER);
                    }
                });
            }
            if (entry.getKind() == OrderTreeModel.OptionEntry.AUTO) {
                boolean selected = model.optionFixedItem() == null && !model.optionFixedAny();
                if (selected) {
                    SccGui.glyph("pin", left + 3, ey + 5, 8, 8, SccGui.WARN);
                }
                SccGui.clippedText(
                    font,
                    I18n.format("scc.gui.tree.pick.auto"),
                    left + 14,
                    ey + 5,
                    200,
                    selected ? SccGui.WARN : SccGui.MUTED);
                if (hover) {
                    tooltipLines = java.util.Arrays.asList(
                        EnumChatFormatting.WHITE + I18n.format("scc.gui.tree.pick.auto"),
                        EnumChatFormatting.GRAY + I18n.format("scc.gui.tree.pick.auto.tip"));
                }
            } else if (entry.getKind() == OrderTreeModel.OptionEntry.ANY) {
                SccGui.glyph("category", left + 4, ey + 5, 8, 8, SccGui.ACCENT);
                if (model.optionFixedAny()) {
                    SccGui.glyph("pin", left + width - 11, ey + 5, 8, 8, SccGui.WARN);
                }
                SccGui.clippedText(
                    font,
                    I18n.format("scc.gui.choice.any"),
                    left + 16,
                    ey + 5,
                    196,
                    model.optionFixedAny() ? SccGui.WARN : SccGui.TEXT);
                if (hover) {
                    tooltipLines = java.util.Arrays.asList(
                        EnumChatFormatting.WHITE + I18n.format("scc.gui.choice.any"),
                        EnumChatFormatting.GRAY + I18n.format("scc.gui.choice.any.tip"));
                }
            } else {
                ItemKey item = entry.getItem();
                if (item == null) {
                    continue;
                }
                boolean fixed = item.equals(model.optionFixedItem());
                boolean planned = item.equals(model.optionPlannedItem());
                if (fixed) {
                    SccGui.glyph("pin", left + 4, ey + 5, 8, 8, SccGui.WARN);
                } else if (planned) {
                    SccGui.rect(left + 7, ey + 8, left + 10, ey + 11, SccGui.ACCENT);
                }
                SccGui.slot(left + 14, ey + 1);
                icons.add(new Icon(item.toStack(1), left + 15, ey + 2));
                String stock = SccGui.num(entry.getHave());
                int stockWidth = font.getStringWidth(stock);
                font.drawString(
                    stock,
                    left + width - stockWidth - 8,
                    ey + 5,
                    entry.getHave() > 0L ? SccGui.GOOD : SccGui.BAD);
                String name = item.toStack(1)
                    .getDisplayName();
                SccGui.clippedText(
                    font,
                    name,
                    left + 33,
                    ey + 5,
                    Math.max(20, width - 33 - stockWidth - 10),
                    fixed ? SccGui.WARN : (planned ? SccGui.TEXT : SccGui.MUTED));
                if (hover) {
                    tooltipLines = java.util.Arrays.asList(
                        EnumChatFormatting.WHITE + name,
                        EnumChatFormatting.GRAY + I18n.format("scc.gui.choice.pick.tip"));
                }
            }
        }
        if (model.optionEntryCount() > shown) {
            SccGui.verticalScrollbar(
                left + width - 5,
                top + 2,
                shown * OrderTreeModel.OPTION_ROW,
                model.optionEntryCount(),
                1,
                shown,
                scroll);
        }
        drawIcons(font, icons);
    }

    private void drawPicker(FontRenderer font, int mouseX, int mouseY) {
        forgetDepth();
        List<Icon> headerIcons = new ArrayList<Icon>();
        int left = picker.left();
        int top = picker.top();
        int width = picker.width();
        int height = picker.height();
        SccGui.panel(left, top, width, height, SccGui.PANEL);
        SccGui.header(left + 1, top + 1, width - 2, 15);
        ItemKey item = picker.getItem();
        if (item != null) {
            headerIcons.add(new Icon(item.toStack(1), left + 7, top + 2, true));
        }
        int badgeX = -1;
        int badgeW = 0;
        if (picker.hasRule()) {
            String badge = I18n.format("scc.gui.reciperules.badge");
            badgeW = font.getStringWidth(badge) + 6;
            badgeX = picker.prevButton()[0] - badgeW - 3;
            SccGui.rect(badgeX, top + 3, badgeX + badgeW, top + 14, SccGui.BADGE_BG);
            SccGui.outline(badgeX, top + 3, badgeW, 11, SccGui.WARN);
            font.drawString(badge, badgeX + 3, top + 5, SccGui.WARN);
            if (inRect(mouseX, mouseY, badgeX, top + 3, badgeW, 11)) {
                tooltipLines = ruleBadgeTooltip();
            }
        }
        int titleRight = (badgeX > 0 ? badgeX : picker.prevButton()[0]) - 4;
        if (item != null) {
            SccGui.clippedText(
                font,
                I18n.format(
                    "scc.gui.tree.pick.title",
                    item.toStack(1)
                        .getDisplayName()),
                left + 23,
                top + 5,
                Math.max(20, titleRight - left - 23),
                SccGui.ACCENT);
        }
        drawPickerButton(font, "arrow_left", picker.prevButton(), picker.hasPrev(), mouseX, mouseY);
        drawPickerButton(font, "arrow_right", picker.nextButton(), picker.hasNext(), mouseX, mouseY);
        int[] close = picker.closeButton();
        boolean closeHover = OrderRecipePickerModel.in(mouseX, mouseY, close);
        SccGui.raised(
            close[0],
            close[1],
            close[2],
            close[3],
            closeHover ? SccGui.BTN_HOVER_TOP : SccGui.BTN_TOP,
            closeHover ? SccGui.BTN_HOVER_BOT : SccGui.BTN_BOT,
            closeHover ? SccGui.ACCENT : SccGui.BORDER);
        SccGui.glyph("cross", close[0], close[1], close[2], close[3], closeHover ? SccGui.BAD : SccGui.MUTED);
        if (closeHover) {
            tooltipLines = Collections.singletonList(EnumChatFormatting.WHITE + I18n.format("scc.gui.tree.close"));
        }
        int ax = picker.areaX();
        int ay = picker.areaY();
        int aw = picker.areaW();
        int ah = picker.areaH();
        SccGui.inset(ax - 1, ay - 1, aw + 2, ah + 2);
        if (picker.isLoading()) {
            String wait = I18n.format("scc.gui.order.preview.wait");
            int tw = font.getStringWidth(wait);
            font.drawString(wait, left + width / 2 - tw / 2, ay + ah / 2 - 4, SccGui.MUTED);
        } else if (picker.getErrorKey() != null) {
            String error = I18n.format(picker.getErrorKey());
            int tw = font.getStringWidth(error);
            font.drawString(error, left + width / 2 - tw / 2, ay + ah / 2 - 4, SccGui.BAD);
        } else {
            List<Icon> cardIcons = new ArrayList<Icon>();
            boolean scissors = beginScissor(ax, ay, aw, ah);
            try {
                drawAutomaticCard(font, ax, ay, aw, mouseX, mouseY, cardIcons);
                for (OrderRecipePickerModel.CardLayout card : picker.cards()) {
                    int cardY = picker.cardY(card);
                    if (cardY + card.height() < ay || cardY >= ay + ah) {
                        continue;
                    }
                    drawCard(font, card, ax, cardY, aw, mouseX, mouseY, cardIcons);
                }
                drawIcons(font, cardIcons);
            } finally {
                if (scissors) {
                    endScissor();
                }
            }
            if (picker.contentHeight() > ah) {
                SccGui.verticalScrollbar(
                    left + width - 9,
                    ay,
                    ah,
                    picker.contentHeight(),
                    1,
                    Math.max(1, ah - 1),
                    picker.getScroll());
            }
        }
        drawPickerFooter(font, left, top, width, height);
        drawIcons(font, headerIcons);
    }

    private void drawPickerButton(FontRenderer font, String glyph, int[] rect, boolean active, int mouseX, int mouseY) {
        boolean hover = active && OrderRecipePickerModel.in(mouseX, mouseY, rect);
        SccGui.raised(
            rect[0],
            rect[1],
            rect[2],
            rect[3],
            hover ? SccGui.BTN_HOVER_TOP : SccGui.BTN_TOP,
            hover ? SccGui.BTN_HOVER_BOT : SccGui.BTN_BOT,
            hover ? SccGui.ACCENT : SccGui.BORDER);
        SccGui.glyph(glyph, rect[0], rect[1], rect[2], rect[3], active ? SccGui.GLYPH : SccGui.GLYPH_OFF);
    }

    private void drawAutomaticCard(FontRenderer font, int ax, int ay, int aw, int mouseX, int mouseY,
        List<Icon> icons) {
        int cardX = ax + 1;
        int cardY = picker.automaticY();
        int cardW = aw - 2;
        boolean fixed = picker.isAutomaticFixed();
        boolean hover = picker.overAutomatic(mouseX, mouseY);
        SccGui.rect(
            cardX,
            cardY,
            cardX + cardW,
            cardY + OrderRecipePickerModel.AUTOMATIC_H,
            hover ? SccGui.ROW_HOVER : SccGui.ROW_ALT);
        int outline = fixed ? SccGui.WARN : (hover ? SccGui.BORDER : 0);
        if (outline != 0) {
            SccGui.outline(cardX, cardY, cardW, OrderRecipePickerModel.AUTOMATIC_H, outline);
        }
        if (fixed) {
            SccGui.glyph("pin", cardX + 2, cardY + (OrderRecipePickerModel.AUTOMATIC_H - 8) / 2, 8, 8, SccGui.WARN);
        }
        SccGui.slot(cardX + 14, cardY + 3);
        SccGui.glyph("refresh", cardX + 14, cardY + 3, 18, 18, SccGui.ACCENT);
        SccGui.clippedText(
            font,
            I18n.format("scc.gui.tree.pick.auto"),
            cardX + 38,
            cardY + 8,
            cardW - 42,
            fixed ? SccGui.WARN : SccGui.TEXT);
        if (hover) {
            tooltipLines = java.util.Arrays.asList(
                EnumChatFormatting.WHITE + I18n.format("scc.gui.tree.pick.auto"),
                EnumChatFormatting.GRAY + I18n.format("scc.gui.tree.pick.auto.tip"));
        }
    }

    private void drawCard(FontRenderer font, OrderRecipePickerModel.CardLayout layout, int ax, int cardY, int aw,
        int mouseX, int mouseY, List<Icon> icons) {
        OrderRecipeData.Card card = layout.card();
        int cardX = ax + 1;
        int cardW = aw - 2;
        int height = layout.height();
        boolean forbidden = card.isForbidden() || picker.forbidsType(OrderRecipePickerModel.recipeType(card))
            || picker.forbidsRecipeId(card.getRecipeId());
        String effectiveFixed = picker.effectiveFixedRecipe();
        boolean fixed = !forbidden
            && (card.isFixed() || effectiveFixed != null && effectiveFixed.equals(card.getRecipeId()));
        boolean planned = !fixed && !forbidden
            && picker.getPlannedRecipeId() != null
            && picker.getPlannedRecipeId()
                .equals(card.getRecipeId());
        boolean hoverCard = picker.cardAt(mouseX, mouseY) == layout;
        SccGui.rect(cardX, cardY, cardX + cardW, cardY + height, hoverCard ? SccGui.ROW_HOVER : SccGui.ROW_ALT);
        if (forbidden) {
            SccGui.rect(cardX, cardY, cardX + cardW, cardY + height, 0x66000000);
        }
        int outline = forbidden ? SccGui.BAD
            : (fixed ? SccGui.WARN : (planned ? SccGui.ACCENT : (hoverCard ? SccGui.BORDER : 0)));
        if (outline != 0) {
            SccGui.outline(cardX, cardY, cardW, height, outline);
        }
        if (fixed) {
            SccGui.glyph("pin", cardX + 2, cardY + (height - 8) / 2, 8, 8, SccGui.WARN);
        } else if (planned) {
            SccGui.rect(cardX + 5, cardY + height / 2 - 1, cardX + 8, cardY + height / 2 + 2, SccGui.ACCENT);
        }
        if (card.getRank() > 0) {
            final String rankText = "#" + card.getRank();
            itemOverlays.add(new Runnable() {

                @Override
                public void run() {
                    font.drawStringWithShadow(
                        rankText,
                        cardX + cardW - 4 - font.getStringWidth(rankText),
                        cardY + 2,
                        SccGui.WARN);
                }
            });
        }
        long runs = (picker.getAmount() + card.getOutputCount() - 1L) / Math.max(1, card.getOutputCount());
        List<OrderRecipeData.Slot> slots = card.getSlots();
        boolean overSlot = false;
        for (int index = 0; index < slots.size(); index++) {
            OrderRecipeData.Slot slot = slots.get(index);
            int sx = cardX + layout.slotX(index);
            int sy = cardY + layout.slotY(index);
            boolean hover = picker.slotHovered(layout, index, mouseX, mouseY);
            SccGui.slot(sx, sy);
            if (hover) {
                final int hoverX = sx;
                final int hoverY = sy;
                itemOverlays.add(new Runnable() {

                    @Override
                    public void run() {
                        SccGui.rect(hoverX + 1, hoverY + 1, hoverX + 17, hoverY + 17, SccGui.GRID_HOVER);
                    }
                });
                overSlot = true;
            }
            ItemKey shown = slot.getShownItem();
            if (shown != null) {
                icons.add(new Icon(shown.toStack(1), sx + 1, sy + 1));
            }
            long have = 0L;
            boolean craftable = false;
            for (OrderIngredientData.Option option : slot.getOptions()) {
                have += option.getHave();
                craftable |= CraftableClient.isCraftable(option.getItem());
            }
            long need = slot.isTool() ? 1L : Math.max(1L, runs);
            final int stateColor = have >= need ? SccGui.GOOD : (craftable ? SccGui.TREE_CRAFT : SccGui.BAD);
            final int outlineX = sx;
            final int outlineY = sy;
            itemOverlays.add(new Runnable() {

                @Override
                public void run() {
                    SccGui.outline(outlineX, outlineY, 18, 18, stateColor);
                }
            });
            if (hover && shown != null) {
                List<String> lines = new ArrayList<String>();
                ItemStack stack = shown.toStack(1);
                lines.add(EnumChatFormatting.WHITE + stack.getDisplayName());
                lines.add(EnumChatFormatting.GRAY + I18n.format("scc.gui.tree.pick.need", SccGui.num(need)));
                if (have >= need) {
                    lines.add(EnumChatFormatting.GREEN + I18n.format("scc.gui.tree.pick.have", SccGui.num(have)));
                } else if (craftable) {
                    lines.add(EnumChatFormatting.BLUE + I18n.format("scc.gui.tree.pick.craft", SccGui.num(have)));
                } else {
                    lines.add(EnumChatFormatting.RED + I18n.format("scc.gui.tree.pick.missing", SccGui.num(have)));
                }
                if (slot.getOptions()
                    .size() > 1) {
                    lines.add(
                        EnumChatFormatting.DARK_GRAY + I18n.format(
                            "scc.gui.tree.pick.any",
                            Integer.valueOf(
                                slot.getOptions()
                                    .size())));
                }
                if (slot.isTool()) {
                    lines.add(EnumChatFormatting.GRAY + I18n.format("scc.gui.tree.tool.tip"));
                }
                tooltipLines = lines;
            }
        }
        SccGui.arrow(cardX + layout.arrowX(), cardY + height / 2, 16, forbidden ? SccGui.BAD : SccGui.MUTED);
        int outX = cardX + layout.outputX();
        int outY = cardY + (height - 18) / 2;
        SccGui.slot(outX, outY);
        ItemKey output = picker.getItem();
        if (output != null) {
            int count = Math.max(1, card.getOutputCount());
            icons.add(new Icon(output.toStack(Math.min(64, count)), outX + 1, outY + 1));
            List<String> lines = new ArrayList<String>();
            lines.add(
                EnumChatFormatting.WHITE + output.toStack(count)
                    .getDisplayName());
            lines.add(
                EnumChatFormatting.AQUA + I18n.format("scc.gui.tree.pick.makes", SccGui.num(card.getOutputCount())));
            if (picker.outputHovered(layout, mouseX, mouseY)) {
                tooltipLines = lines;
            }
        }
        int machineX = cardX + layout.machineX();
        int machineY = cardY + (height - 18) / 2;
        boolean machineHover = picker.machineHovered(layout, mouseX, mouseY);
        SccGui.slot(machineX, machineY);
        final int machineSlotX = machineX;
        final int machineSlotY = machineY;
        final boolean machineHovered = machineHover;
        final boolean machinePinned = card.getMachinePick() != null && card.isMachineChoosable();
        final boolean machineRunnable = card.isMachineRunnable();
        itemOverlays.add(new Runnable() {

            @Override
            public void run() {
                if (machineHovered) {
                    SccGui.rect(
                        machineSlotX + 1,
                        machineSlotY + 1,
                        machineSlotX + 17,
                        machineSlotY + 17,
                        SccGui.GRID_HOVER);
                }
                if (machinePinned) {
                    SccGui.outline(machineSlotX, machineSlotY, 18, 18, SccGui.WARN);
                }
                if (!machineRunnable) {
                    SccGui.outline(machineSlotX, machineSlotY, 18, 18, SccGui.BAD);
                }
            }
        });
        ItemStack machineStack = machineStack(card.getMachineType());
        String machineLabel = machineName(card.getMachineType());
        if (machineStack != null) {
            icons.add(new Icon(machineStack, machineX + 1, machineY + 1));
        } else {
            SccGui.glyph("gear", machineX, machineY, 18, 18, card.isMachineRunnable() ? SccGui.GLYPH : SccGui.BAD);
        }
        int textX = machineX + 22;
        int textWidth = Math.max(10, cardX + cardW - 4 - textX);
        int lineCount = height >= 30 ? 2 : 1;
        int textY = cardY + (height - lineCount * 10) / 2 + 1;
        SccGui.fittedText(font, machineLabel, textX, textY, textWidth, SccGui.TEXT);
        if (lineCount > 1) {
            String sub = null;
            int subColor = SccGui.MUTED;
            if (forbidden) {
                sub = I18n.format("scc.gui.reciperules.card.never");
                subColor = SccGui.BAD;
            } else if (fixed) {
                sub = I18n.format("scc.gui.tree.pick.fixed");
                subColor = SccGui.WARN;
            } else if (planned) {
                sub = I18n.format("scc.gui.tree.pick.planned");
                subColor = SccGui.ACCENT;
            } else if (card.getMachineType() != null) {
                sub = card.getMachineType();
            }
            if (sub != null) {
                SccGui.fittedText(font, sub, textX, textY + 10, textWidth, subColor);
            }
        }
        String typeName = machineLabel;
        if (machineHover) {
            List<String> lines = new ArrayList<String>();
            lines.add(EnumChatFormatting.WHITE + machineLabel);
            lines.add(EnumChatFormatting.GRAY + card.getRecipeId());
            if (!card.isMachineRunnable()) {
                lines.add(EnumChatFormatting.RED + I18n.format("scc.gui.tree.pick.nomachine"));
            }
            if (card.isMachineChoosable()) {
                if (machinePinned) {
                    lines.add(EnumChatFormatting.GOLD + I18n.format("scc.gui.tree.pick.machine.fixed", typeName));
                } else {
                    lines.add(EnumChatFormatting.AQUA + I18n.format("scc.gui.tree.pick.machine.auto", typeName));
                }
                int count = card.getMachineChoices()
                    .size();
                lines.add(
                    EnumChatFormatting.GRAY
                        + I18n.format("scc.gui.tree.pick.machine.cycle", typeName, Integer.valueOf(count)));
            }
            tooltipLines = lines;
        } else if (hoverCard && !overSlot && tooltipLines.isEmpty()) {
            List<String> lines = new ArrayList<String>();
            if (forbidden) {
                if (card.isForbiddenType()) {
                    lines.add(EnumChatFormatting.RED + I18n.format("scc.gui.reciperules.card.never.tip", typeName));
                } else {
                    lines.add(EnumChatFormatting.RED + I18n.format("scc.gui.reciperules.card.never.one.tip"));
                }
                lines.add(EnumChatFormatting.GRAY + I18n.format("scc.gui.tree.pick.card.tip"));
            } else if (fixed) {
                lines.add(EnumChatFormatting.GOLD + I18n.format("scc.gui.tree.pick.fixed"));
                lines.add(EnumChatFormatting.GRAY + I18n.format("scc.gui.tree.pick.card.chosen"));
            } else if (planned) {
                lines.add(EnumChatFormatting.AQUA + I18n.format("scc.gui.tree.pick.planned"));
                lines.add(EnumChatFormatting.GRAY + I18n.format("scc.gui.tree.pick.card.tip"));
            } else {
                lines.add(EnumChatFormatting.GRAY + I18n.format("scc.gui.tree.pick.card.tip"));
            }
            if (card.getRank() > 0) {
                lines.add(
                    EnumChatFormatting.GOLD
                        + I18n.format("scc.gui.reciperules.card.rank", Integer.valueOf(card.getRank()), typeName));
            }
            lines.add(EnumChatFormatting.DARK_GRAY + I18n.format("scc.gui.reciperules.card.keys", typeName));
            lines.add(EnumChatFormatting.DARK_GRAY + I18n.format("scc.gui.reciperules.card.keys2", typeName));
            tooltipLines = lines;
        }
    }

    private List<String> ruleBadgeTooltip() {
        List<String> lines = new ArrayList<String>();
        lines.add(EnumChatFormatting.GOLD + I18n.format("scc.gui.reciperules.badge.title"));
        if (picker.getPreferredRecipe() != null) {
            lines.add(
                EnumChatFormatting.GRAY
                    + I18n.format("scc.gui.reciperules.prefers", shortRuleName(picker.getPreferredRecipe())));
        }
        String summary = ruleSummary();
        if (!summary.isEmpty()) {
            lines.add(EnumChatFormatting.GRAY + summary);
        }
        lines.add(EnumChatFormatting.DARK_GRAY + I18n.format("scc.gui.reciperules.badge.tip"));
        return lines;
    }

    private String ruleSummary() {
        StringBuilder order = new StringBuilder();
        List<String> ordered = picker.getRuleOrder();
        for (int i = 0; i < ordered.size(); i++) {
            if (order.length() > 0) {
                order.append(", ");
            }
            order.append(i + 1)
                .append(' ')
                .append(shortRuleName(ordered.get(i)));
        }
        StringBuilder never = new StringBuilder();
        for (String entry : picker.getRuleNever()) {
            if (never.length() > 0) {
                never.append(", ");
            }
            never.append(shortRuleName(entry));
        }
        StringBuilder result = new StringBuilder();
        if (order.length() > 0) {
            result.append(I18n.format("scc.gui.reciperules.order", order.toString()));
        }
        if (never.length() > 0) {
            if (result.length() > 0) {
                result.append("  ·  ");
            }
            result.append(I18n.format("scc.gui.reciperules.never", never.toString()));
        }
        if (result.length() == 0 && picker.getPreferredRecipe() != null) {
            result.append(I18n.format("scc.gui.reciperules.pickonly"));
        }
        return result.toString();
    }

    private static String shortRuleName(String entry) {
        if (entry == null) {
            return "";
        }
        if (RecipeRules.isRecipeEntry(entry)) {
            return RecipeRules.recipeEntryName(entry);
        }
        int colon = entry.indexOf(':');
        return colon >= 0 && colon + 1 < entry.length() ? entry.substring(colon + 1) : entry;
    }

    private static boolean inRect(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private void drawPickerFooter(FontRenderer font, int left, int top, int width, int height) {
        int ty = top + height - OrderRecipePickerModel.FOOT + 4;
        int tx = left + 6;
        tx = legend(font, tx, ty, SccGui.GOOD, "scc.gui.tree.legend.storage");
        tx = legend(font, tx, ty, SccGui.TREE_CRAFT, "scc.gui.tree.legend.craft");
        tx = legend(font, tx, ty, SccGui.BAD, "scc.gui.tree.legend.missing");
        if (picker.getTotalPages() > 1) {
            String page = (picker.getPage() + 1) + "/" + picker.getTotalPages();
            int w = font.getStringWidth(page);
            font.drawString(page, left + width - 6 - w, ty, SccGui.MUTED);
            return;
        }
        String hint = I18n.format("scc.gui.tree.pick.hint");
        int maxWidth = left + width - 6 - tx;
        if (maxWidth > 30) {
            int w = Math.min(font.getStringWidth(hint), maxWidth);
            SccGui.clippedText(font, hint, left + width - 6 - w, ty, w, SccGui.MUTED);
        }
    }

    private void drawIcons(FontRenderer font, List<Icon> icons) {
        if (!icons.isEmpty()) {
            beginItems();
            try {
                for (Icon icon : icons) {
                    if (icon.small) {
                        GL11.glPushMatrix();
                        GL11.glTranslatef(icon.x, icon.y, 0.0F);
                        GL11.glScalef(0.75F, 0.75F, 1.0F);
                        renderItem(font, icon.stack, 0, 0);
                        GL11.glPopMatrix();
                    } else {
                        renderItem(font, icon.stack, icon.x, icon.y);
                    }
                }
            } finally {
                endItems();
            }
        }
        if (!itemOverlays.isEmpty()) {
            final List<Runnable> pending = new ArrayList<Runnable>(itemOverlays);
            itemOverlays.clear();
            SccGui.aboveItem(SccGui.DIALOG_ITEM_Z, new Runnable() {

                @Override
                public void run() {
                    for (Runnable draw : pending) {
                        draw.run();
                    }
                }
            });
        }
    }

    /** What lies behind this window is as near as its own icons; the blocks there would cut pieces out of them. */
    private static void forgetDepth() {
        GL11.glDepthMask(true);
        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
    }

    private static void beginItems() {
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LIGHTING_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(true);
        ItemLight.gui();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void endItems() {
        RenderHelper.disableStandardItemLighting();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glPopAttrib();
    }

    private static void renderItem(FontRenderer font, ItemStack stack, int x, int y) {
        if (stack == null || stack.getItem() == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            return;
        }
        RenderItem render = RenderItem.getInstance();
        render.zLevel = 300.0F;
        try {
            render.renderItemAndEffectIntoGUI(font, mc.getTextureManager(), stack, x, y);
            if (stack.stackSize > 1) {
                render.renderItemOverlayIntoGUI(font, mc.getTextureManager(), stack, x, y);
            }
        } catch (Throwable ignored) {
            // A broken item renderer must never take the window down.
        } finally {
            render.zLevel = 0.0F;
        }
    }

    private static boolean beginScissor(int x, int y, int width, int height) {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null) {
                return false;
            }
            ScaledResolution resolution = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
            int scale = Math.max(1, resolution.getScaleFactor());
            GL11.glPushAttrib(GL11.GL_SCISSOR_BIT);
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(x * scale, mc.displayHeight - (y + height) * scale, width * scale, height * scale);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void endScissor() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glPopAttrib();
    }

    private static String machineName(String machineType) {
        if (machineType == null || machineType.isEmpty()) {
            return I18n.format("tile.calculation_crafter.name");
        }
        if (CraftRecipe.AE2_TYPE.equals(machineType)) {
            return I18n.format("scc_processing.machine.ae2");
        }
        try {
            Object block = Block.blockRegistry.getObject(machineType);
            if (block instanceof Block) {
                String name = ((Block) block).getLocalizedName();
                if (name != null && !name.isEmpty()) {
                    return name;
                }
            }
        } catch (RuntimeException ignored) {
            // fall through
        }
        try {
            Object item = Item.itemRegistry.getObject(machineType);
            if (item instanceof Item) {
                String name = new ItemStack((Item) item).getDisplayName();
                if (name != null && !name.isEmpty()) {
                    return name;
                }
            }
        } catch (RuntimeException ignored) {
            // fall through
        }
        return machineType;
    }

    private static ItemStack machineStack(String machineType) {
        if (machineType == null || machineType.isEmpty()) {
            machineType = "scc_crafters:calculation_crafter";
        }
        try {
            Object block = Block.blockRegistry.getObject(machineType);
            if (block instanceof Block) {
                Item item = Item.getItemFromBlock((Block) block);
                if (item != null) {
                    return new ItemStack(item, 1);
                }
            }
            Object item = Item.itemRegistry.getObject(machineType);
            if (item instanceof Item) {
                return new ItemStack((Item) item, 1);
            }
        } catch (RuntimeException ignored) {
            return null;
        }
        return null;
    }
}
