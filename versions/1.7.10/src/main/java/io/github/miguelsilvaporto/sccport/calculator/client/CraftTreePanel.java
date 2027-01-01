/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Drawing and tooltips of the calculator's recipe tree rows, adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX) client/screen/CalculatorScreen.java addTreeRows/renderRow and
 * CraftTreePanel.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.calculator.CalculatorInventory;
import io.github.miguelsilvaporto.sccport.calculator.CraftTree;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.order.OrderTreeData;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.terminal.fluid.client.TerminalFluidDrawer;
import io.github.miguelsilvaporto.sccport.window.TextSource;

/** Draws one recipe tree row of the calculator list and builds its tooltip. */
@SideOnly(Side.CLIENT)
public final class CraftTreePanel {

    public static final int ROW_H = 19;
    public static final int INDENT = 9;

    private CraftTreePanel() {}

    public static void drawRow(FontRenderer font, RenderItem itemRender, TextureManager textures, CraftTree.Row row,
        int listX, int listY, int listW, int rowY, boolean hover, TextSource text, String language,
        Map<ItemKey, Long> inventory, boolean subtractInventory) {
        if (row == null || row.node() == null) {
            return;
        }
        OrderTreeData.Node node = row.node();
        if (hover) {
            SccGui.rect(listX + 1, rowY, listX + listW - 1, rowY + ROW_H, SccGui.ROW_HOVER);
        }
        int x = listX + 5 + Math.min(row.depth(), 12) * INDENT;
        if (row.expandable()) {
            font.drawString(row.expanded() ? "-" : "+", x, rowY + 5, SccGui.ACCENT);
        }
        x += 8;
        FluidKey fluid = node.getFluid();
        if (fluid != null) {
            TerminalFluidDrawer.INSTANCE
                .drawSlot(font, TerminalFluidKey.of(fluid.getFluid(), fluid.getTag()), 0L, x, rowY + 1);
            x += 20;
        } else {
            ItemStack stack = node.getItem() == null ? null
                : node.getItem()
                    .toStack(1);
            if (stack != null) {
                drawItem(font, itemRender, textures, stack, x, rowY + 1);
                x += 20;
            }
        }
        boolean baseLeaf = node.getKind() == OrderTreeData.NodeKind.MISSING && node.getRecipeId() == null;
        int color;
        if (baseLeaf) {
            color = SccGui.BASE_COLOR;
        } else if (node.getKind() == OrderTreeData.NodeKind.MISSING) {
            color = SccGui.BAD;
        } else if (node.getKind() == OrderTreeData.NodeKind.STORAGE) {
            color = SccGui.GOOD;
        } else {
            color = SccGui.TEXT;
        }
        String name = fluid != null ? CalculatorText.fluidName(fluid) : CalculatorText.itemName(node.getItem());
        String label = fluid != null ? CalculatorText.grouped(node.getAmount()) + " mB " + name
            : CalculatorText.grouped(node.getAmount()) + "x " + name;
        if (node.isTool()) {
            label = label + " " + text.text("scc.gui.tree.tool");
        }
        String right;
        int rightColor = SccGui.MUTED;
        if (baseLeaf) {
            if (subtractInventory && fluid == null) {
                long have = CalculatorInventory.amountOf(inventory, node.getItem());
                right = CalculatorInventory.haveText(have, node.getAmount(), text, language);
                rightColor = have >= node.getAmount() ? SccGui.GOOD : SccGui.BAD;
            } else {
                right = text.text("scc.gui.baseitem");
                rightColor = SccGui.BASE_COLOR;
            }
        } else if (node.getRecipeId() != null || node.getRuns() > 0) {
            String machine = CalculatorText.machineName(node.getMachineType());
            right = machine + "  x" + CalculatorText.grouped(node.getRuns());
            if (node.getRecipeCount() > 1) {
                right = right + "  [" + node.getRecipeCount() + "]";
            }
        } else {
            right = "";
        }
        int rightWidth = right.isEmpty() ? 0 : font.getStringWidth(right);
        int textMax = Math.max(20, listX + listW - 6 - rightWidth - 8 - x);
        SccGui.clippedText(font, label, x, rowY + 5, textMax, color);
        if (!right.isEmpty()) {
            font.drawString(right, listX + listW - rightWidth - 6, rowY + 5, rightColor);
        }
    }

    public static void drawItem(FontRenderer font, RenderItem itemRender, TextureManager textures, ItemStack stack,
        int x, int y) {
        if (stack == null || itemRender == null || textures == null) {
            return;
        }
        try {
            GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
            ItemLight.gui();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            itemRender.renderItemAndEffectIntoGUI(font, textures, stack, x, y);
            RenderHelper.disableStandardItemLighting();
            GL11.glPopAttrib();
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        } catch (Throwable ignored) {
            // A broken foreign item must not break the list.
        }
    }

    public static List<String> tooltip(CraftTree.Row row, TextSource text, String language,
        io.github.miguelsilvaporto.sccport.calculator.CalculatorCopy.Names names, Map<ItemKey, Long> inventory,
        boolean subtractInventory) {
        List<String> lines = new ArrayList<String>(6);
        if (row == null || row.node() == null) {
            return lines;
        }
        OrderTreeData.Node node = row.node();
        FluidKey fluid = node.getFluid();
        String name = fluid != null ? (names == null ? CalculatorText.fluidName(fluid) : names.fluidName(fluid))
            : (names == null ? CalculatorText.itemName(node.getItem()) : names.itemName(node.getItem()));
        lines.add(EnumChatFormatting.WHITE + name);
        String amount = fluid != null ? CalculatorText.grouped(node.getAmount()) + " mB"
            : CalculatorText.grouped(node.getAmount());
        lines.add(EnumChatFormatting.GRAY + text.text("scc.tooltip.amount", amount));
        boolean baseLeaf = node.getKind() == OrderTreeData.NodeKind.MISSING && node.getRecipeId() == null;
        if (baseLeaf) {
            if (subtractInventory && fluid == null) {
                long have = CalculatorInventory.amountOf(inventory, node.getItem());
                lines.add(
                    (have >= node.getAmount() ? EnumChatFormatting.GREEN : EnumChatFormatting.RED)
                        + CalculatorInventory.haveText(have, node.getAmount(), text, language));
            }
            lines.add(EnumChatFormatting.GRAY + text.text("scc.tooltip.help1.base"));
        } else if (node.getRecipeId() != null) {
            String machine = names == null ? CalculatorText.machineName(node.getMachineType())
                : names.machineName(node.getMachineType());
            lines.add(EnumChatFormatting.AQUA + text.text("scc.tooltip.recipe", machine));
        }
        if (node.getKind() == OrderTreeData.NodeKind.MISSING && node.getRecipeId() != null) {
            lines.add(EnumChatFormatting.RED + text.text("scc.gui.limit"));
        }
        if (node.isTool()) {
            lines.add(EnumChatFormatting.GRAY + text.text("scc.gui.tree.tool.tip"));
        }
        if (row.expandable()) {
            lines.add(EnumChatFormatting.DARK_GRAY + text.text("scc.tooltip.help1"));
        }
        lines.add(EnumChatFormatting.DARK_GRAY + text.text("scc.tooltip.help4"));
        return lines;
    }
}
