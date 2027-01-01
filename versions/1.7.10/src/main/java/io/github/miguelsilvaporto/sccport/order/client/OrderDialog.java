/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Order window layout, preview, colours, sounds and fade adapted from Super Cool Calculator 1.7.3
 * by XxRonaldxX (MIT), file client/screen/OrderDialog.java; button drawing from
 * client/screen/SccButton.java and SccGui.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.calculator.client.CalculatorText;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.craft.MissingReason;
import io.github.miguelsilvaporto.sccport.order.OrderAmount;
import io.github.miguelsilvaporto.sccport.order.OrderPlanData;
import io.github.miguelsilvaporto.sccport.order.OrderResultData;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalNumbers;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.WindowFade;
import io.github.miguelsilvaporto.sccport.window.client.ClientLanguage;
import io.github.miguelsilvaporto.sccport.window.client.FittedDraw;

/** Order dialog drawn over the terminal; uses {@link OrderDialogModel} for all rules. */
@SideOnly(Side.CLIENT)
public final class OrderDialog {

    private final int terminalX;
    private final int terminalY;
    private final int terminalZ;
    private final OrderDialogModel model;
    private final OrderDialogModel.Actions actions;
    private final OrderClientState.Listener listener;
    private final List<SccButton> buttons = new ArrayList<SccButton>();
    private final OrderTreePanel tree;
    private long builtRevision = Long.MIN_VALUE;
    private FittedDraw fitted;

    public OrderDialog(int terminalX, int terminalY, int terminalZ) {
        this.terminalX = terminalX;
        this.terminalY = terminalY;
        this.terminalZ = terminalZ;
        this.actions = new OrderDialogModel.Actions() {

            @Override
            public void setEnchanted(boolean allowed) {
                OrderClientState.wishEnchanted(allowed);
            }

            @Override
            public void sendPlan(ItemKey item, int amount, int nonce) {
                OrderClientState.requestPlan(
                    OrderDialog.this.terminalX,
                    OrderDialog.this.terminalY,
                    OrderDialog.this.terminalZ,
                    item,
                    amount,
                    nonce);
            }

            @Override
            public void sendMax(ItemKey item, int nonce) {
                OrderClientState.requestMax(
                    OrderDialog.this.terminalX,
                    OrderDialog.this.terminalY,
                    OrderDialog.this.terminalZ,
                    item,
                    nonce);
            }

            @Override
            public void sendOrder(ItemKey item, int amount) {
                OrderClientState.requestOrder(
                    OrderDialog.this.terminalX,
                    OrderDialog.this.terminalY,
                    OrderDialog.this.terminalZ,
                    item,
                    amount);
            }

            @Override
            public void openTree(ItemKey item, int amount) {
                openTreeAt(item, amount, null);
            }
        };
        this.model = new OrderDialogModel(actions);
        this.tree = new OrderTreePanel(terminalX, terminalY, terminalZ);
        this.tree.onChanged(new Runnable() {

            @Override
            public void run() {
                model.refreshPlan();
            }
        });
        this.listener = new OrderClientState.Listener() {

            @Override
            public void onOrderPlan(OrderPlanData plan) {
                model.onPlan(plan);
            }

            @Override
            public void onOrderResult(OrderResultData result) {}
        };
    }

    public OrderDialogModel getModel() {
        return model;
    }

    public boolean isOpen() {
        return model.isOpen();
    }

    public OrderTreePanel getTreePanel() {
        return tree;
    }

    /** Item drawn under the mouse in the order dialog or its craft tree, for the calculator key. */
    public ItemStack itemUnderMouse(int mouseX, int mouseY) {
        if (!model.isOpen()) {
            return null;
        }
        if (tree.isOpen()) {
            return tree.itemUnderMouse(mouseX, mouseY);
        }
        int x = model.getX();
        int y = model.getY();
        if (mouseX >= x + 5 && mouseX < x + 23 && mouseY >= y + 16 && mouseY < y + 34) {
            ItemKey target = model.getItem();
            return target == null ? null : target.toStack(1);
        }
        ItemKey material = model.materialAt(mouseX, mouseY);
        return material == null ? null : material.toStack(1);
    }

    private void openTreeAt(ItemKey item, int amount, ItemKey focus) {
        if (item == null) {
            return;
        }
        model.layout(model.getScreenWidth(), model.getScreenHeight());
        tree.open(
            item,
            amount,
            model.getX(),
            model.getY(),
            model.getWidth(),
            model.getHeight(),
            model.getScreenWidth(),
            model.getScreenHeight(),
            focus);
    }

    public void open(ItemKey item, int screenWidth, int screenHeight) {
        open(item, 0L, screenWidth, screenHeight);
    }

    public void open(ItemKey item, long presetAmount, int screenWidth, int screenHeight) {
        if (item == null) {
            return;
        }
        buttons.clear();
        builtRevision = Long.MIN_VALUE;
        tree.close();
        model.open(item, presetAmount, System.currentTimeMillis(), screenWidth, screenHeight);
        OrderClientState.setListener(listener);
    }

    public void close() {
        model.close();
        cleanupIfClosed();
    }

    public void tick(long now) {
        model.tick(now);
        cleanupIfClosed();
    }

    private void cleanupIfClosed() {
        if (!model.isOpen()) {
            OrderClientState.clearListener(listener);
            tree.close();
            buttons.clear();
            builtRevision = Long.MIN_VALUE;
        }
    }

    public boolean mouseClicked(int mouseX, int mouseY, int button, int screenWidth, int screenHeight) {
        if (!model.isOpen()) {
            return false;
        }
        model.layout(screenWidth, screenHeight);
        if (tree.isOpen()) {
            return tree.mouseClicked(mouseX, mouseY, button);
        }
        if (button == 0) {
            ItemKey missing = model.missingAt(mouseX, mouseY);
            if (missing != null) {
                int wanted = model.previewAmount() > 0 ? model.previewAmount() : model.orderAmount();
                openTreeAt(model.getItem(), wanted, missing);
                return true;
            }
        }
        if (button == 0 && model.buttonAt(mouseX, mouseY) != null) {
            SccButton.clickSound();
        }
        boolean consumed = model.click(mouseX, mouseY, button);
        cleanupIfClosed();
        return consumed;
    }

    public boolean mouseScrolled(int mouseX, int mouseY, double wheel) {
        if (!model.isOpen()) {
            return false;
        }
        if (tree.isOpen()) {
            return tree.mouseScrolled(mouseX, mouseY, wheel);
        }
        boolean consumed = model
            .mouseScrolled(mouseX, mouseY, wheel, GuiScreen.isShiftKeyDown(), GuiScreen.isCtrlKeyDown());
        cleanupIfClosed();
        return consumed;
    }

    public boolean keyTyped(char typedChar, int keyCode) {
        if (!model.isOpen()) {
            return false;
        }
        if (tree.isOpen()) {
            return tree.keyTyped(typedChar, keyCode);
        }
        if (keyCode == 1) {
            model.escape();
            cleanupIfClosed();
            return true;
        }
        if (keyCode == 28 || keyCode == 156) {
            model.enter();
            cleanupIfClosed();
            return true;
        }
        if (keyCode == 14) {
            model.backspace();
            return true;
        }
        if (GuiScreen.isCtrlKeyDown()) {
            if (typedChar == 'v' || typedChar == 22 || keyCode == 47) {
                try {
                    model.paste(GuiScreen.getClipboardString());
                } catch (RuntimeException ignored) {
                    // Clipboard access can fail; typing still works.
                }
            }
            return true;
        }
        if (typedChar >= 32 && typedChar != 127) {
            model.typeChar(typedChar);
        }
        return true;
    }

    public void render(FontRenderer font, int mouseX, int mouseY, int screenWidth, int screenHeight) {
        if (!model.isOpen() || font == null) {
            return;
        }
        long now = System.currentTimeMillis();
        model.layout(screenWidth, screenHeight);
        if (fitted == null || fitted.font() != font) {
            fitted = new FittedDraw(font);
        }
        fitted.reset();
        if (builtRevision != model.getRevision()) {
            rebuildButtons();
            builtRevision = model.getRevision();
        }
        int x = model.getX();
        int y = model.getY();
        int width = model.getWidth();
        int height = model.getHeight();
        ItemKey item = model.getItem();

        SccGui.rect(0, 0, screenWidth, screenHeight, SccGui.MODAL_VEIL);
        SccGui.panel(x, y, width, height, SccGui.BG);
        SccGui.header(x + 1, y + 1, width - 2, 14);
        font.drawString(I18n.format("scc.gui.order.title"), x + 6, y + 4, SccGui.ACCENT);

        ItemStack icon = item.toStack(1);
        SccGui.slot(x + 5, y + 16);
        beginItems();
        renderItem(font, icon, x + 6, y + 17);
        endItems();
        String name = icon.getDisplayName();
        fitted.nameBesideSlot(name, x + 26, y + 16, Math.max(20, width - 34), SccGui.TEXT);

        drawAmountRow(font, x, y, width);
        SccGui.rect(x + 8, y + 94, x + width - 8, y + 95, SccGui.BORDER);
        drawPreview(font, x, y, width, height, now);
        drawCosts(font, x, y, width, mouseX, mouseY);

        SccButton.renderAll(buttons, font, mouseX, mouseY);
        WindowFade.render(model.getOpenedAt(), x, y, width, height);
        if (tree.isOpen()) {
            tree.render(font, mouseX, mouseY, screenWidth, screenHeight);
            return;
        }
        drawTooltips(font, x, y, width, mouseX, mouseY, screenWidth, screenHeight);
        String cut = fitted.cutTooltipAt(mouseX, mouseY);
        if (cut != null) {
            SccGui.tooltip(font, Collections.singletonList("\u00a7f" + cut), mouseX, mouseY, screenWidth, screenHeight);
        }
    }

    private void drawAmountRow(FontRenderer font, int x, int y, int width) {
        int fieldX = x + OrderDialogModel.AMOUNT_X;
        int fieldY = y + OrderDialogModel.AMOUNT_Y;
        int fieldW = Math.max(20, width - OrderDialogModel.AMOUNT_X - 8);
        fitted.text(
            I18n.format("scc.gui.order.amount"),
            x + 8,
            fieldY - 9,
            Math.max(24, OrderDialogModel.AMOUNT_X - 10),
            SccGui.MUTED);
        SccGui.lightInset(fieldX, fieldY, fieldW, OrderDialogModel.AMOUNT_H);
        if (model.isFocused()) {
            SccGui.outline(fieldX, fieldY, fieldW, OrderDialogModel.AMOUNT_H, SccGui.ACCENT);
        }
        String text = model.getAmountText();
        String hint = null;
        int hintColor = SccGui.MUTED;
        int value = model.orderAmount();
        if (OrderAmount.isExpression(text)) {
            long evaluated = OrderAmount.eval(text);
            if (evaluated == OrderAmount.INVALID) {
                hint = I18n.format("scc.gui.amount.math.invalid");
                hintColor = SccGui.BAD;
            } else {
                hint = I18n.format(
                    evaluated > OrderDialogModel.MAX_AMOUNT ? "scc.gui.amount.math.capped"
                        : "scc.gui.amount.math.result",
                    ClientLanguage.grouped(value));
                hintColor = SccGui.ACCENT;
            }
        }
        int hintW = hint == null ? 0 : font.getStringWidth(hint) + 6;
        int textMax = Math.max(8, fieldW - 8 - hintW);
        if (text.isEmpty()) {
            font.drawString("1", fieldX + 4, fieldY + 3, SccGui.HINT_TEXT);
        } else {
            fitted.text(text, fieldX + 4, fieldY + 3, textMax, SccGui.LIGHT_TEXT);
        }
        if (hint != null) {
            font.drawString(hint, fieldX + fieldW - hintW + 2, fieldY + 3, hintColor);
        }
        if (model.isFocused() && (System.currentTimeMillis() / 500L) % 2L == 0L) {
            int caretX = fieldX + 4 + Math.min(font.getStringWidth(text), textMax);
            SccGui.rect(caretX, fieldY + 3, caretX + 1, fieldY + 11, SccGui.LIGHT_TEXT);
        }
    }

    private void drawPreview(FontRenderer font, int x, int y, int width, int height, long now) {
        int top = y + 99;
        OrderPlanData plan = model.getPlan();
        if (model.getMaxErrorKey() != null) {
            fitted.text(I18n.format(model.getMaxErrorKey()), x + 8, top, width - 16, SccGui.BAD);
            return;
        }
        if (plan == null) {
            if (model.previewAmount() > 0) {
                String waitKey = model.isWaitingLong(now) ? "scc.gui.order.preview.working"
                    : "scc.gui.order.preview.wait";
                fitted.text(I18n.format(waitKey), x + 8, top, width - 16, SccGui.MUTED);
                if (model.isConfirmWhenReady()) {
                    fitted.text(I18n.format("scc.gui.order.confirm.wait"), x + 8, top + 10, width - 16, SccGui.ACCENT);
                }
            }
            return;
        }
        if (model.isWaitingLong(now)) {
            fitted.text(I18n.format("scc.gui.order.preview.working"), x + 8, top, width - 16, SccGui.MUTED);
            return;
        }
        if (plan.getKind() != OrderPlanData.Kind.PLAN) {
            String key = plan.getReasonKey();
            if (key != null) {
                fitted.text(translateTagRule(key), x + 8, top, width - 16, SccGui.BAD);
            }
            return;
        }
        if (plan.isPossible()) {
            int steps = plan.getSteps()
                .size();
            long crafts = 0L;
            for (OrderPlanData.Step step : plan.getSteps()) {
                crafts += step.getTimes();
            }
            String stepsText = I18n.format(
                steps == 1 ? "scc.gui.order.preview.step.one" : "scc.gui.order.preview.step.many",
                Integer.valueOf(steps));
            String craftsText = I18n.format(
                crafts == 1L ? "scc.gui.order.preview.craft.one" : "scc.gui.order.preview.craft.many",
                ClientLanguage.grouped(crafts));
            long sec = plan.estimatedSeconds();
            String duration = sec < 60L ? (sec + "s") : (sec < 3600L ? ((sec / 60L) + "m") : ((sec / 3600L) + "h"));
            String line = I18n.format("scc.gui.order.preview.line", stepsText, craftsText) + "  "
                + I18n.format("scc.gui.order.preview.duration", duration);
            fitted.text(line, x + 8, top, width - 16, SccGui.TEXT);
            int line2 = top + 10;
            if (!plan.getTools()
                .isEmpty()) {
                fitted.wrapped(
                    I18n.format("scc.gui.order.preview.tools", describeTools(plan)),
                    x + 8,
                    line2,
                    width - 16,
                    2,
                    SccGui.MUTED,
                    9);
            } else if (!plan.getFluidsUsed()
                .isEmpty()) {
                    fitted.text(
                        I18n.format(
                            "scc.gui.order.preview.fluids",
                            Integer.valueOf(
                                plan.getFluidsUsed()
                                    .size())),
                        x + 8,
                        line2,
                        width - 16,
                        SccGui.MUTED);
                }
            String fluidSteps = describeFluidSteps(plan);
            if (!fluidSteps.isEmpty()) {
                fitted.wrapped(
                    I18n.format("scc.gui.order.preview.fluidSteps", fluidSteps),
                    x + 8,
                    top + 29,
                    width - 16,
                    1,
                    SccGui.MUTED,
                    9);
            }
            return;
        }
        String reason = model.getReasonKey();
        if (reason != null) {
            fitted.text(I18n.format(reason), x + 8, top, width - 16, SccGui.BAD);
        }
        if (plan.isPinned()) {
            fitted.wrapped(
                I18n.format("scc.gui.order.missing.pinned.short"),
                x + 8,
                top + 9,
                width - 16,
                2,
                SccGui.WARN,
                8);
            fitted.rememberCut(x + 8, top + 9, width - 16, 16, I18n.format("scc.gui.order.missing.pinned"));
            return;
        }
        StringBuilder names = new StringBuilder();
        int total = 0;
        for (OrderPlanData.ItemAmount missing : plan.getMissingItems()) {
            total++;
            if (names.length() < 120) {
                if (names.length() > 0) {
                    names.append(", ");
                }
                names.append(ClientLanguage.grouped(missing.getAmount()))
                    .append("x ")
                    .append(
                        missing.getItem()
                            .toStack(1)
                            .getDisplayName());
                String why = whyText(missing.getWhy());
                if (why != null) {
                    names.append(" - ")
                        .append(why);
                }
            }
        }
        total += plan.getOmitted(OrderPlanData.LIST_MISSING_ITEMS);
        for (OrderPlanData.FluidAmount missing : plan.getMissingFluids()) {
            total++;
            if (names.length() < 160) {
                if (names.length() > 0) {
                    names.append(", ");
                }
                names.append(ClientLanguage.grouped(missing.getAmount()))
                    .append(" mB ")
                    .append(OrderPlanData.fluidName(missing.getFluid()));
            }
        }
        total += plan.getOmitted(OrderPlanData.LIST_MISSING_FLUIDS);
        if (names.length() > 0) {
            String text = I18n.format("scc.gui.order.missing.names", names.toString());
            fitted.wrapped(text, x + 8, top + 9, width - 16, 2, SccGui.BAD, 8);
            fitted.rememberCut(x + 8, top + 9, width - 16, 16, text);
            if (total > 2) {
                fitted.text(
                    I18n.format("scc.gui.order.missing.more", Integer.valueOf(total - 2)),
                    x + 8,
                    top + 30,
                    width - 16,
                    SccGui.MUTED);
            }
        } else if (reason == null) {
            fitted.text(I18n.format("scc.gui.order.preview.none"), x + 8, top, width - 16, SccGui.MUTED);
        }
    }

    private static String describeFluidSteps(OrderPlanData plan) {
        StringBuilder all = new StringBuilder();
        for (OrderPlanData.Step step : plan.getSteps()) {
            if (step == null || !step.isFluid()) {
                continue;
            }
            if (all.length() > 0) {
                all.append(", ");
            }
            all.append(ClientLanguage.grouped(step.getFluidAmount()))
                .append(" mB ")
                .append(OrderPlanData.fluidName(step.getOutputFluid()));
        }
        return all.toString();
    }

    private static String translateTagRule(String key) {
        if (key == null) {
            return "";
        }
        int idx = key.indexOf(": ");
        if (idx < 0) {
            return I18n.format(key);
        }
        String name = key.substring(0, idx);
        String rule = key.substring(idx + 2)
            .trim();
        if (rule.startsWith("scc.tag.rule.keep_items:")) {
            String n = rule.substring("scc.tag.rule.keep_items:".length());
            return name + ": " + I18n.format("scc.tag.rule.keep_items", n);
        }
        if (rule.startsWith("scc.tag.rule.keep_tool_uses:")) {
            String n = rule.substring("scc.tag.rule.keep_tool_uses:".length());
            return name + ": " + I18n.format("scc.tag.rule.keep_tool_uses", n);
        }
        if (rule.startsWith("scc.tag.rule.keep_tool_percent:")) {
            String n = rule.substring("scc.tag.rule.keep_tool_percent:".length());
            return name + ": " + I18n.format("scc.tag.rule.keep_tool_percent", n);
        }
        return name + ": " + I18n.format(rule);
    }

    private static String describeTools(OrderPlanData plan) {
        StringBuilder all = new StringBuilder();
        for (OrderPlanData.Tool tool : plan.getTools()) {
            if (tool == null || tool.getTemplate() == null) {
                continue;
            }
            ItemStack stack = tool.getTemplate()
                .toStack(1);
            String name = stack.getDisplayName();
            String material = tool.getMaterial();
            String label = name;
            if (material != null && !material.trim()
                .isEmpty()
                && !name.toLowerCase(java.util.Locale.ROOT)
                    .contains(material.toLowerCase(java.util.Locale.ROOT))) {
                label = material + " " + name;
            }
            String entry;
            if (tool.getToolsCrafted() > 0L) {
                entry = I18n.format(
                    "scc.gui.order.preview.tool.made",
                    label,
                    ClientLanguage.grouped(tool.getToolsCrafted()),
                    describeToolCost(tool));
                if (tool.getToolsTaken() > 0L) {
                    entry = entry + " + "
                        + I18n.format(
                            "scc.gui.order.preview.tool.used",
                            label,
                            ClientLanguage.grouped(tool.getToolsTaken()));
                }
            } else if (tool.getToolsTaken() > 0L) {
                entry = I18n
                    .format("scc.gui.order.preview.tool.used", label, ClientLanguage.grouped(tool.getToolsTaken()));
            } else {
                continue;
            }
            if (all.length() > 0) {
                all.append("; ");
            }
            all.append(entry);
        }
        return all.toString();
    }

    private static String describeToolCost(OrderPlanData.Tool tool) {
        StringBuilder cost = new StringBuilder();
        for (OrderPlanData.ItemAmount part : tool.getCost()) {
            if (part == null || part.getItem() == null) {
                continue;
            }
            if (cost.length() > 0) {
                cost.append(", ");
            }
            cost.append(
                I18n.format(
                    "scc.gui.order.preview.tool.cost",
                    ClientLanguage.grouped(part.getAmount()),
                    part.getItem()
                        .toStack(1)
                        .getDisplayName()));
        }
        return cost.length() == 0 ? I18n.format("scc.gui.order.preview.tool.noCost") : cost.toString();
    }

    private void drawCosts(FontRenderer font, int x, int y, int width, int mouseX, int mouseY) {
        List<OrderPlanData.Material> materials = model.getMaterials();
        int rows = model.getCostRows();
        int cols = model.getCostCols();
        if (materials.isEmpty() || rows <= 0) {
            return;
        }
        int left = x + 8;
        int top = y + OrderDialogModel.COST_TOP;
        SccGui.rect(x + 8, top - 4, x + width - 8, top - 3, SccGui.BORDER);
        SccGui.slotGrid(left, top, cols, rows);
        int start = model.getCostScroll() * cols;
        int cells = rows * cols;
        int visible = Math.min(cells, materials.size() - start);
        beginItems();
        for (int i = 0; i < visible; i++) {
            OrderPlanData.Material material = materials.get(start + i);
            int slotX = left + (i % cols) * OrderDialogModel.COST_CELL;
            int slotY = top + (i / cols) * OrderDialogModel.COST_CELL;
            int color = costColor(material);
            if (color != 0) {
                SccGui.rectAmongItems(slotX + 1, slotY + 1, slotX + 17, slotY + 17, color);
            }
            renderItem(
                font,
                material.getItem()
                    .toStack(1),
                slotX + 1,
                slotY + 1);
        }
        endItems();
        for (int i = 0; i < visible; i++) {
            OrderPlanData.Material material = materials.get(start + i);
            int slotX = left + (i % cols) * OrderDialogModel.COST_CELL;
            int slotY = top + (i / cols) * OrderDialogModel.COST_CELL;
            String count = TerminalNumbers.shortNumber(material.getTotal());
            SccGui.countAt(font, slotX, slotY, count, true, SccGui.COUNT_TEXT, SccGui.DIALOG_ITEM_Z);
        }
        if (model.getCostTotalRows() > rows) {
            SccGui.verticalScrollbar(
                left + cols * OrderDialogModel.COST_CELL + 2,
                top,
                rows * OrderDialogModel.COST_CELL,
                materials.size(),
                cols,
                rows,
                model.getCostScroll());
        }
    }

    private String reasonFor(io.github.miguelsilvaporto.sccport.storage.ItemKey item) {
        OrderPlanData plan = model.getPlan();
        if (plan != null) {
            for (OrderPlanData.ItemAmount missing : plan.getMissingItems()) {
                if (missing.getItem()
                    .equals(item)) {
                    return missing.getWhy();
                }
            }
        }
        return null;
    }

    /** Why the network cannot get a missing thing, in the player's words, or null when it is not known. */
    private static String whyText(String why) {
        if (why == null || why.isEmpty()) {
            return null;
        }
        String machine = MissingReason.machineOf(why);
        if (machine != null) {
            return I18n.format("scc.gui.order.why.machine", CalculatorText.machineName(machine));
        }
        return I18n.format(MissingReason.RAW.equals(why) ? "scc.gui.order.why.raw" : "scc.gui.order.why.nosource");
    }

    private static int costColor(OrderPlanData.Material material) {
        if (material.getMissing() > 0L) {
            return SccGui.BAD & 0xFFFFFF | 0x40000000;
        }
        if (material.getStored() <= 0L && material.getCrafted() > 0L) {
            return SccGui.WARN & 0xFFFFFF | 0x40000000;
        }
        return 0;
    }

    private void drawTooltips(FontRenderer font, int x, int y, int width, int mouseX, int mouseY, int screenWidth,
        int screenHeight) {
        List<String> buttonTip = SccButton.tooltipAt(buttons, mouseX, mouseY);
        if (buttonTip != null && !buttonTip.isEmpty()) {
            SccGui.tooltip(font, buttonTip, mouseX, mouseY, screenWidth, screenHeight);
            return;
        }
        List<OrderPlanData.Material> materials = model.getMaterials();
        if (model.isOverCostGrid(mouseX, mouseY) && !materials.isEmpty()) {
            int cols = model.getCostCols();
            int relX = (mouseX - (x + 8)) / OrderDialogModel.COST_CELL;
            int relY = (mouseY - (y + OrderDialogModel.COST_TOP)) / OrderDialogModel.COST_CELL;
            int index = model.getCostScroll() * cols + relY * cols + relX;
            if (index >= 0 && index < materials.size()) {
                OrderPlanData.Material material = materials.get(index);
                List<String> lines = new ArrayList<String>();
                lines.add(
                    material.getItem()
                        .toStack(1)
                        .getDisplayName());
                if (material.getStored() > 0L) {
                    lines.add(
                        EnumChatFormatting.WHITE
                            + I18n.format("scc.gui.order.cost.stored", ClientLanguage.grouped(material.getStored())));
                }
                if (material.getCrafted() > 0L) {
                    lines.add(
                        EnumChatFormatting.YELLOW
                            + I18n.format("scc.gui.order.cost.crafted", ClientLanguage.grouped(material.getCrafted())));
                }
                if (material.getMissing() > 0L) {
                    lines.add(
                        EnumChatFormatting.RED
                            + I18n.format("scc.gui.order.cost.missing", ClientLanguage.grouped(material.getMissing())));
                    String why = whyText(reasonFor(material.getItem()));
                    if (why != null) {
                        lines.add(EnumChatFormatting.GOLD + why);
                    }
                    lines.add(EnumChatFormatting.GRAY + I18n.format("scc.gui.order.missing.others"));
                }
                SccGui.tooltip(font, lines, mouseX, mouseY, screenWidth, screenHeight);
                return;
            }
        }
        if (model.isOverAmountField(mouseX, mouseY)) {
            List<String> lines = new ArrayList<String>();
            lines.add(EnumChatFormatting.WHITE + I18n.format("scc.gui.amount.math.tip"));
            lines.add(EnumChatFormatting.GRAY + I18n.format("scc.gui.amount.wheel.tip"));
            SccGui.tooltip(font, lines, mouseX, mouseY, screenWidth, screenHeight);
        }
    }

    private void rebuildButtons() {
        buttons.clear();
        for (OrderDialogModel.Button def : model.getButtons()) {
            final String id = def.getId();
            String label = buttonLabel(id);
            SccButton button = new SccButton(label, new Runnable() {

                @Override
                public void run() {
                    model.pressButton(id);
                    cleanupIfClosed();
                }
            });
            button.bounds(def.getX(), def.getY(), def.getWidth(), def.getHeight());
            if (id.equals("add:1") || id.equals("add:8") || id.equals("add:32") || id.equals("add:64")) {
                button.tipLines(
                    Collections.singletonList(
                        EnumChatFormatting.GRAY
                            + I18n.format("scc.gui.order.add.tip", id.substring(id.indexOf(':') + 1))));
            } else if (id.startsWith("sub:")) {
                button.tipLines(
                    Collections.singletonList(
                        EnumChatFormatting.GRAY
                            + I18n.format("scc.gui.order.sub.tip", id.substring(id.indexOf(':') + 1))));
            } else if (id.startsWith("preset:")) {
                button.tipLines(
                    Collections.singletonList(
                        EnumChatFormatting.GRAY
                            + I18n.format("scc.gui.order.set.tip", id.substring(id.indexOf(':') + 1))));
            } else if (id.equals("max")) {
                button.tipLines(
                    Collections.singletonList(EnumChatFormatting.GRAY + I18n.format("scc.gui.order.max.tip")));
            } else if (id.equals("confirm")) {
                button.active(model.canConfirm() || model.isWaitingForPlan());
            } else if (id.equals("enchanted")) {
                OrderPlanData plan = model.getPlan();
                boolean allowed = plan != null && plan.isEnchantedAllowed();
                button.icon("wand", allowed);
                button.selected(allowed);
                button.active(plan != null && plan.getKind() == OrderPlanData.Kind.PLAN);
                button.tipLines(
                    Arrays.asList(
                        EnumChatFormatting.WHITE + I18n.format("scc.gui.order.enchanted"),
                        EnumChatFormatting.AQUA
                            + I18n.format(allowed ? "scc.gui.order.enchanted.on" : "scc.gui.order.enchanted.off"),
                        EnumChatFormatting.GRAY + I18n.format("scc.gui.order.enchanted.tip")));
            } else if (id.equals("tree")) {
                button.glyph("list")
                    .tipLines(
                        Collections.singletonList(EnumChatFormatting.GRAY + I18n.format("scc.gui.order.tree.tip")));
            }
            buttons.add(button);
        }
    }

    private static String buttonLabel(String id) {
        if (id.startsWith("preset:")) {
            return id.substring(id.indexOf(':') + 1);
        }
        if (id.startsWith("add:")) {
            return "+";
        }
        if (id.startsWith("sub:")) {
            return "-";
        }
        if ("max".equals(id)) {
            return I18n.format("scc.gui.order.max");
        }
        if ("confirm".equals(id)) {
            return I18n.format("scc.gui.order.confirm");
        }
        if ("cancel".equals(id)) {
            return I18n.format("scc.gui.order.cancel");
        }
        if ("tree".equals(id)) {
            return "";
        }
        return "";
    }

    private static void beginItems() {
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LIGHTING_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        // The window lies over the list without depth; its icons need depth and lie in front of the icons of the list.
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
        } catch (Throwable ignored) {
            // A broken item renderer must not take the dialog or terminal down.
        } finally {
            render.zLevel = 0.0F;
        }
    }
}
