/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Shared client drawing and item/tag helpers for the controller window tabs, adapted from the
 * original SccGui/ControllerRecipeRulesPanel/ControllerMaterialPanel/ControllerRulesPanel.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.controller.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraftforge.oredict.OreDictionary;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.client.SccGui;
import io.github.miguelsilvaporto.sccport.controller.StandingOrders;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.storage.ItemFilter;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.window.TextFit;

/** Drawing and display helpers of the Map, Rules and Recipes tabs. */
@SideOnly(Side.CLIENT)
public final class ControllerUi {

    private ControllerUi() {}

    public static String tr(String key, String fallback, Object... args) {
        try {
            String value = args == null || args.length == 0 ? StatCollector.translateToLocal(key)
                : StatCollector.translateToLocalFormatted(key, args);
            if (value != null && !value.isEmpty() && !value.equals(key)) {
                return value;
            }
        } catch (Throwable ignored) {
            // fallback
        }
        return fallback;
    }

    public static void drawItem(FontRenderer font, ItemStack stack, int x, int y) {
        drawItem(font, stack, x, y, 1.0F);
    }

    public static void drawItem(FontRenderer font, ItemStack stack, int x, int y, float scale) {
        if (stack == null || stack.getItem() == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            return;
        }
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LIGHTING_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        RenderItem render = RenderItem.getInstance();
        render.zLevel = 250.0F;
        try {
            if (scale != 1.0F) {
                GL11.glPushMatrix();
                GL11.glTranslatef(x, y, 0.0F);
                GL11.glScalef(scale, scale, 1.0F);
                GL11.glTranslatef(-x, -y, 0.0F);
            }
            ItemLight.gui();
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(true);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            render.renderItemAndEffectIntoGUI(font, mc.getTextureManager(), stack, x, y);
            if (stack.stackSize > 1) {
                render.renderItemOverlayIntoGUI(font, mc.getTextureManager(), stack, x, y);
            }
            if (scale != 1.0F) {
                GL11.glPopMatrix();
            }
        } catch (Throwable ignored) {
            // A broken item renderer must never take the window down.
        } finally {
            render.zLevel = 0.0F;
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL12.GL_RESCALE_NORMAL);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopAttrib();
        }
    }

    public static String machineName(String machineType) {
        if (machineType == null || machineType.isEmpty()) {
            return tr("tile.calculation_crafter.name", "Calculation Crafter");
        }
        if (CraftRecipe.AE2_TYPE.equals(machineType)) {
            return tr("scc_processing.machine.ae2", "AE2 network");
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

    public static ItemStack machineStack(String machineType) {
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

    public static ItemStack stackForKey(String encoded) {
        if (encoded == null || encoded.isEmpty()) {
            return null;
        }
        try {
            ItemKey key = RecipeRules.REGISTRY.decode(encoded);
            return key == null ? null : key.toStack(1);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static ItemStack stackForEntry(String entry) {
        if (entry == null || entry.isEmpty()) {
            return null;
        }
        if (entry.startsWith("i:")) {
            Item item = ItemFilter.itemOf(entry.substring(2));
            return item == null ? null : new ItemStack(item, 1);
        }
        if (entry.startsWith("t:")) {
            String tag = entry.substring(2);
            int at = tag.indexOf('@');
            String pattern = at >= 0 ? tag.substring(at + 1) : tag;
            Item icon = ItemFilter.itemOf(pattern);
            if (icon != null) {
                return new ItemStack(icon, 1);
            }
            ItemStack found = firstOre(tag);
            if (found != null) {
                return found;
            }
            return StandingOrders.iconForInput(entry);
        }
        return stackForKey(entry);
    }

    public static ItemStack firstOre(String tag) {
        if (tag == null || tag.isEmpty()) {
            return null;
        }
        try {
            List<ItemStack> ores = OreDictionary.getOres(tag, false);
            if (ores != null) {
                for (ItemStack stack : ores) {
                    if (stack != null && stack.getItem() != null) {
                        return new ItemStack(stack.getItem(), 1, stack.getItemDamage());
                    }
                }
            }
        } catch (Throwable ignored) {
            // no ore dictionary in a test or before recipes
        }
        return null;
    }

    public static List<String> tagsFor(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return Collections.emptyList();
        }
        List<String> result = new ArrayList<String>();
        try {
            int[] ids = OreDictionary.getOreIDs(stack);
            if (ids != null) {
                for (int id : ids) {
                    String name = OreDictionary.getOreName(id);
                    if (name != null && !name.isEmpty() && !result.contains(name)) {
                        result.add(name);
                    }
                }
            }
        } catch (Throwable ignored) {
            // fallback below
        }
        if (result.isEmpty()) {
            try {
                String[] names = OreDictionary.getOreNames();
                if (names != null) {
                    for (String name : names) {
                        if (name == null || name.isEmpty()) {
                            continue;
                        }
                        List<ItemStack> ores = OreDictionary.getOres(name, false);
                        for (ItemStack ore : ores) {
                            if (ore == null || ore.getItem() != stack.getItem()) {
                                continue;
                            }
                            if (ore.getItemDamage() == OreDictionary.WILDCARD_VALUE
                                || ore.getItemDamage() == stack.getItemDamage()) {
                                result.add(name);
                                break;
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {
                // no ore dictionary
            }
        }
        Collections.sort(result);
        return result;
    }

    public static String ruleTitle(RecipeRules.Rule rule) {
        if (rule == null) {
            return "";
        }
        if (rule.materialRule()) {
            String tag = rule.materialTag();
            return tag.isEmpty() ? tr("scc.gui.material.all", "All interchangeable ingredients")
                : tr("scc.gui.material.tag", "Only for tag #%s", tag);
        }
        if (rule.machineRule()) {
            return tr("scc.gui.reciperules.machines", "Machines for %s", machineName(rule.category()));
        }
        ItemKey item = rule.item();
        if (item == null) {
            item = RecipeRules.REGISTRY.decode(rule.key());
        }
        if (item != null) {
            try {
                return item.toStack(1)
                    .getDisplayName();
            } catch (RuntimeException ignored) {
                // fall through
            }
        }
        return rule.key();
    }

    public static String recipeEntryLabel(String entry) {
        if (entry == null) {
            return "";
        }
        if (RecipeRules.isRecipeEntry(entry)) {
            return RecipeRules.recipeEntryName(entry);
        }
        if (RecipeRules.CRAFTING_TYPE.equals(entry)) {
            return "minecraft:crafting";
        }
        String name = machineName(entry);
        return name.equals(entry) ? shortId(entry) : name;
    }

    public static String shortId(String id) {
        if (id == null) {
            return "";
        }
        int colon = id.indexOf(':');
        return colon >= 0 && colon + 1 < id.length() ? id.substring(colon + 1) : id;
    }

    public static String pickSummary(RecipeRules.Rule rule) {
        if (rule == null || rule.pick()
            .isEmpty()) {
            return "";
        }
        String pick = rule.pick();
        if (rule.machineRule()) {
            return tr("scc.gui.reciperules.machine", "Machine: %s", machineName(pick));
        }
        return tr("scc.gui.reciperules.prefers", "Prefers %s", recipeEntryLabel(pick));
    }

    public static String entrySummary(RecipeRules.Rule rule) {
        if (rule == null) {
            return "";
        }
        StringBuilder order = new StringBuilder();
        for (int i = 0; i < rule.order()
            .size(); i++) {
            if (order.length() > 0) {
                order.append(", ");
            }
            order.append(i + 1)
                .append(' ')
                .append(
                    recipeEntryLabel(
                        rule.order()
                            .get(i)));
        }
        StringBuilder never = new StringBuilder();
        for (String entry : rule.never()) {
            if (never.length() > 0) {
                never.append(", ");
            }
            never.append(recipeEntryLabel(entry));
        }
        StringBuilder result = new StringBuilder();
        if (order.length() > 0) {
            result.append(tr("scc.gui.reciperules.order", "Order: %s", order.toString()));
        }
        if (never.length() > 0) {
            if (result.length() > 0) {
                result.append("  ·  ");
            }
            result.append(tr("scc.gui.reciperules.never", "never %s", never.toString()));
        }
        if (result.length() == 0 && !rule.pick()
            .isEmpty()) {
            result.append(tr("scc.gui.reciperules.pickonly", "Preferred recipe only"));
        }
        return result.toString();
    }

    public static String ruleLine(RecipeRules.Rule rule) {
        String pick = pickSummary(rule);
        String summary = entrySummary(rule);
        if (!pick.isEmpty() && !summary.isEmpty()) {
            return pick + "  ·  " + summary;
        }
        return !pick.isEmpty() ? pick : summary;
    }

    public static List<String> orderedEntries(RecipeRules.Rule rule, List<String> recipeTypes) {
        List<String> result = new ArrayList<String>();
        if (rule != null) {
            for (String entry : rule.order()) {
                if (!result.contains(entry)) {
                    result.add(entry);
                }
            }
        }
        if (recipeTypes != null) {
            for (String type : recipeTypes) {
                if (type != null && !type.isEmpty() && !result.contains(type)) {
                    result.add(type);
                }
            }
        }
        if (rule != null) {
            for (String entry : rule.never()) {
                if (!result.contains(entry)) {
                    result.add(entry);
                }
            }
        }
        return result;
    }

    public static String duration(long ticks) {
        long seconds = Math.max(0L, ticks / 20L);
        if (seconds < 60L) {
            return seconds + " s";
        }
        long minutes = seconds / 60L;
        if (minutes < 60L) {
            return minutes + " min";
        }
        long hours = minutes / 60L;
        if (hours < 24L) {
            return hours + " h";
        }
        return hours / 24L + " d";
    }

    public static void drawButton(FontRenderer font, int x, int y, int w, int h, String label, boolean selected,
        boolean enabled, boolean hover) {
        int top = selected ? (hover ? SccGui.BTN_SEL_HOVER_TOP : SccGui.BTN_SEL_TOP)
            : (hover ? SccGui.BTN_HOVER_TOP : SccGui.BTN_TOP);
        int bottom = selected ? (hover ? SccGui.BTN_SEL_HOVER_BOT : SccGui.BTN_SEL_BOT)
            : (hover ? SccGui.BTN_HOVER_BOT : SccGui.BTN_BOT);
        SccGui.raised(x, y, w, h, top, bottom, hover ? SccGui.ACCENT : SccGui.BORDER);
        String text = label == null ? "" : label;
        int colour = !enabled ? SccGui.MUTED : (selected ? SccGui.BTN_SEL_TEXT : SccGui.TEXT);
        TextFit.Fit fit = TextFit.single(text, Math.max(1, w - 4), SccGui.widthOf(font), true);
        if (fit.cut) {
            SccGui.clipped(font, text, x + 1, y + (h - 8) / 2, w - 2, colour);
        } else {
            int tx = x + (w - fit.width(SccGui.widthOf(font))) / 2;
            int ty = y + (h - fit.height(8)) / 2;
            io.github.miguelsilvaporto.sccport.window.client.ClientFont.draw(font, fit, tx, ty, colour, false);
        }
    }
}
