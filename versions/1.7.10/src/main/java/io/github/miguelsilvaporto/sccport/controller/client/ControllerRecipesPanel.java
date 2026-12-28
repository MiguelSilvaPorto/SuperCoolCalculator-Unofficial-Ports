/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Recipes tab panel adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/ControllerRecipeRulesPanel.java and ControllerMaterialPanel.java: recipe rule
 * list/editor, preferred order/never entries, material preference cards and the Ore Dictionary
 * tag chooser (1.7.10's equivalent of item tags).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.controller.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.SccGui;
import io.github.miguelsilvaporto.sccport.controller.ControllerSyncData;
import io.github.miguelsilvaporto.sccport.controller.ControllerTabsLayout;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Recipes and Materials sub-tabs of the Calculator Controller. */
@SideOnly(Side.CLIENT)
public final class ControllerRecipesPanel {

    public interface Sink {

        void sendRecipeOp(String op);

        void openItemPicker(ItemPick callback);
    }

    public interface ItemPick {

        void picked(ItemStack stack);
    }

    private static final int SUBTAB_H = 15;
    private static final int ROW = 24;
    private static final int ENTRY_ROW = 18;
    private static final int CARD_HEADER = 16;
    private static final int CELL = 18;

    private static final class Hit {

        final String kind;
        final int x;
        final int y;
        final int w;
        final int h;
        final String ruleKey;
        final String entry;
        final int index;

        Hit(String kind, int x, int y, int w, int h, String ruleKey, String entry, int index) {
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.ruleKey = ruleKey;
            this.entry = entry;
            this.index = index;
        }
    }

    private int subTab;
    private String openKey;
    private int listScroll;
    private int editorScroll;
    private int materialScroll;
    private ItemStack tagItem;
    private int tagScroll;
    private List<String> tags = Collections.emptyList();
    private Sink sink;
    private List<String> tooltip = Collections.emptyList();
    private final List<Hit> hits = new ArrayList<Hit>();

    private String lastRulesText;
    private RecipeRules rules = new RecipeRules();

    public void setSink(Sink sink) {
        this.sink = sink;
    }

    public boolean isMaterials() {
        return subTab == 1;
    }

    public List<String> tooltip() {
        return tooltip;
    }

    public void closeTransient() {
        openKey = null;
        tagItem = null;
        tags = Collections.emptyList();
        tagScroll = 0;
        editorScroll = 0;
    }

    public void back() {
        openKey = null;
        editorScroll = 0;
    }

    public void startNew() {
        if (sink == null) {
            return;
        }
        if (subTab == 1) {
            pickInto("~*");
            return;
        }
        sink.openItemPicker(new ItemPick() {

            @Override
            public void picked(ItemStack stack) {
                String encoded = encode(stack);
                if (encoded != null) {
                    openKey = encoded;
                    editorScroll = 0;
                    subTab = 0;
                }
            }
        });
    }

    public boolean escape() {
        if (tagItem != null) {
            tagItem = null;
            tags = Collections.emptyList();
            return true;
        }
        if (openKey != null) {
            openKey = null;
            return true;
        }
        return false;
    }

    private void pickInto(final String ruleKey) {
        if (sink == null) {
            return;
        }
        sink.openItemPicker(new ItemPick() {

            @Override
            public void picked(ItemStack stack) {
                String encoded = encode(stack);
                if (encoded != null) {
                    sink.sendRecipeOp("move\t" + ruleKey + "\t" + encoded + "\t1");
                }
            }
        });
    }

    private static String encode(ItemStack stack) {
        if (stack == null) {
            return null;
        }
        ItemKey key = ItemKey.of(stack);
        return key == null ? null : RecipeRules.REGISTRY.encode(key);
    }

    private RecipeRules rules(ControllerSyncData data) {
        String text = data == null ? "" : data.getRulesText();
        if (lastRulesText == null || !lastRulesText.equals(text)) {
            lastRulesText = text;
            rules = RecipeRules.decode(text);
        }
        return rules;
    }

    // ---------------------------------------------------------------------------------------
    // Drawing
    // ---------------------------------------------------------------------------------------

    public void draw(FontRenderer font, int x, int y, int w, int h, int mouseX, int mouseY, ControllerSyncData data) {
        tooltip = Collections.emptyList();
        hits.clear();
        drawSubTabs(font, x, y, w, mouseX, mouseY);
        int cy = y + SUBTAB_H + 2;
        int ch = h - SUBTAB_H - 2;
        if (subTab == 1) {
            if (tagItem != null) {
                drawTagChooser(font, x, cy, w, ch, mouseX, mouseY);
            } else {
                drawMaterials(font, x, cy, w, ch, mouseX, mouseY, rules(data));
            }
            return;
        }
        if (openKey != null) {
            drawEditor(font, x, cy, w, ch, mouseX, mouseY, rules(data), data);
        } else {
            drawRecipeList(font, x, cy, w, ch, mouseX, mouseY, rules(data));
        }
    }

    private void drawSubTabs(FontRenderer font, int x, int y, int w, int mouseX, int mouseY) {
        int half = (w - 2) / 2;
        boolean hoverRecipes = in(mouseX, mouseY, x, y, half, SUBTAB_H);
        boolean hoverMaterials = in(mouseX, mouseY, x + half + 2, y, half, SUBTAB_H);
        ControllerUi.drawButton(
            font,
            x,
            y,
            half,
            SUBTAB_H,
            ControllerUi.tr("scc.gui.reciperules.tab.recipes", "Recipes"),
            subTab == 0,
            true,
            hoverRecipes);
        ControllerUi.drawButton(
            font,
            x + half + 2,
            y,
            half,
            SUBTAB_H,
            ControllerUi.tr("scc.gui.reciperules.tab.materials", "Materials"),
            subTab == 1,
            true,
            hoverMaterials);
        if (hoverRecipes) {
            tooltip = Collections.singletonList(
                "\u00a77" + ControllerUi.tr(
                    "scc.gui.reciperules.tab.recipes.tip",
                    "Which recipe and which machine the network uses for an item."));
        } else if (hoverMaterials) {
            tooltip = Collections.singletonList(
                "\u00a77" + ControllerUi.tr(
                    "scc.gui.reciperules.tab.materials.tip",
                    "Which kind is taken first when a recipe accepts several (any planks, any logs ...)."));
        }
    }

    private void drawRecipeList(FontRenderer font, int x, int y, int w, int h, int mouseX, int mouseY,
        RecipeRules current) {
        List<RecipeRules.Rule> list = new ArrayList<RecipeRules.Rule>();
        for (RecipeRules.Rule rule : current.all()) {
            if (rule != null && !rule.materialRule()) {
                list.add(rule);
            }
        }
        if (list.isEmpty()) {
            String empty = ControllerUi.tr(
                "scc.gui.reciperules.empty",
                "No recipe rules yet - the network plans as usual.");
            List<?> emptyLines = font.listFormattedStringToWidth(empty, w - 4);
            int ey = y + 6;
            int shownEmpty = Math.min(emptyLines.size(), ControllerTabsLayout.RECIPE_EMPTY_MAX_LINES);
            for (int i = 0; i < shownEmpty; i++) {
                font.drawString((String) emptyLines.get(i), x + 2, ey, SccGui.TEXT);
                ey += 10;
            }
            String tip = ControllerUi.tr(
                "scc.gui.reciperules.empty.tip",
                "Rules apply to every order on this network: all players, Requesters and order lists. In the order window: click a recipe or machine to choose it, Shift-click a recipe card to try its recipe type first, right-click to never use that type. Or add a rule with the button on the left.");
            int ty = ey + 4;
            for (Object line : font.listFormattedStringToWidth(tip, w - 6)) {
                if (ty > y + h - 10) {
                    break;
                }
                font.drawString((String) line, x + 2, ty, SccGui.MUTED);
                ty += 10;
            }
            return;
        }
        int visible = Math.max(1, h / ROW);
        int max = Math.max(0, list.size() - visible);
        listScroll = Math.max(0, Math.min(max, listScroll));
        int listW = w - 7;
        for (int i = 0; i < visible && i + listScroll < list.size(); i++) {
            RecipeRules.Rule rule = list.get(i + listScroll);
            int ry = y + i * ROW;
            boolean hover = mouseX >= x && mouseX < x + listW && mouseY >= ry && mouseY < ry + ROW - 2;
            SccGui.rect(x, ry, x + listW, ry + ROW - 2, hover ? SccGui.ROW_HOVER : SccGui.ROW_ALT);
            ItemStack icon = rule.machineRule() ? ControllerUi.machineStack(rule.category())
                : ControllerUi.stackForKey(rule.key());
            if (icon == null && rule.item() != null) {
                icon = rule.item()
                    .toStack(1);
            }
            if (icon != null) {
                ControllerUi.drawItem(font, icon, x + 2, ry + 3);
            } else {
                SccGui.glyph("gear", x + 2, ry + 3, 16, 16, SccGui.GLYPH);
            }
            if (rule.machineRule()) {
                SccGui.glyph("gear", x + 10, ry + 11, 8, 8, SccGui.ACCENT);
            }
            String title = ControllerUi.ruleTitle(rule);
            String who = (rule.by()
                .isEmpty() ? "" : rule.by() + " \u00b7 ") + ago(rule.at());
            SccGui.clipped(font, title, x + 22, ry + 2, listW - 22 - (who.isEmpty() ? 18 : 60), SccGui.TEXT);
            if (!who.isEmpty()) {
                int whoW = font.getStringWidth(who);
                SccGui.clipped(font, who, x + listW - 18 - whoW, ry + 2, Math.min(whoW, listW - 40), SccGui.MUTED);
            }
            String line = ControllerUi.ruleLine(rule);
            int lineColour = !rule.never()
                .isEmpty() && rule.order()
                    .isEmpty()
                && rule.pick()
                    .isEmpty() ? SccGui.BAD : SccGui.WARN;
            SccGui.clipped(font, line, x + 22, ry + 12, listW - 40, lineColour);
            boolean delHover = in(mouseX, mouseY, x + listW - 16, ry + 4, 14, 14);
            drawSmallButton(x + listW - 16, ry + 4, delHover, "trash", SccGui.MUTED);
            hits.add(new Hit("recipe-row", x, ry, listW - 18, ROW - 2, rule.key(), null, i));
            hits.add(new Hit("recipe-delete", x + listW - 16, ry + 4, 14, 14, rule.key(), null, i));
            if (delHover) {
                tooltip = wrap(
                    font,
                    "\u00a7f" + ControllerUi.tr("scc.gui.reciperules.delete", "Delete rule"),
                    "\u00a77" + ControllerUi
                        .tr("scc.gui.reciperules.delete.tip", "The network plans this item as usual again."));
            } else if (hover) {
                List<String> lines = new ArrayList<String>();
                lines.add("\u00a7f" + title);
                String pick = ControllerUi.pickSummary(rule);
                if (!pick.isEmpty()) {
                    lines.add("\u00a76" + pick);
                }
                String summary = ControllerUi.entrySummary(rule);
                if (!summary.isEmpty()) {
                    lines.add("\u00a77" + summary);
                }
                if (!rule.by()
                    .isEmpty()) {
                    lines.add("\u00a78" + rule.by());
                }
                lines.add("\u00a78" + ControllerUi.tr("scc.gui.reciperules.edit.tip", "Click to edit"));
                tooltip = lines;
            }
        }
        if (list.size() > visible) {
            SccGui.verticalScrollbar(x + w - 5, y, h, list.size(), 1, visible, listScroll);
        }
    }

    private void drawEditor(FontRenderer font, int x, int y, int w, int h, int mouseX, int mouseY, RecipeRules current,
        ControllerSyncData data) {
        RecipeRules.Rule rule = current.get(openKey);
        boolean machine = openKey.startsWith(RecipeRules.CAT);
        int hy = y;
        drawSmallButton(x, hy, in(mouseX, mouseY, x, hy, 16, 16), "arrow_left", SccGui.TEXT);
        hits.add(new Hit("editor-back", x, hy, 16, 16, openKey, null, 0));
        if (in(mouseX, mouseY, x, hy, 16, 16)) {
            tooltip = Collections
                .singletonList("\u00a7f" + ControllerUi.tr("scc.gui.reciperules.back", "Back to the list"));
        }
        ItemStack icon = machine ? ControllerUi.machineStack(openKey.substring(1)) : ControllerUi.stackForKey(openKey);
        if (icon != null) {
            ControllerUi.drawItem(font, icon, x + 20, hy);
        }
        String title = machine
            ? ControllerUi
                .tr("scc.gui.reciperules.machines", "Machines for %s", ControllerUi.machineName(openKey.substring(1)))
            : (rule != null ? ControllerUi.ruleTitle(rule) : itemTitle(font, icon));
        SccGui.clipped(font, title, x + 40, hy + 4, w - 60, SccGui.ACCENT);
        if (rule != null) {
            boolean delHover = in(mouseX, mouseY, x + w - 16, hy, 16, 16);
            drawSmallButton(x + w - 16, hy, delHover, "trash", SccGui.MUTED);
            hits.add(new Hit("editor-delete", x + w - 16, hy, 14, 14, openKey, null, 0));
            if (delHover) {
                tooltip = Collections
                    .singletonList("\u00a7f" + ControllerUi.tr("scc.gui.reciperules.delete", "Delete rule"));
            }
        }
        int py = hy + 20;
        String pickLabel = machine ? ControllerUi.tr("scc.gui.reciperules.pick.machine", "Chosen machine:")
            : ControllerUi.tr("scc.gui.reciperules.pick.recipe", "Preferred recipe:");
        String pick = rule == null ? "" : rule.pick();
        SccGui.clipped(font, pickLabel, x, py, w - 20, SccGui.MUTED);
        boolean pickHover = in(mouseX, mouseY, x, py, w - 20, 11);
        String pickText = pick.isEmpty()
            ? ControllerUi.tr("scc.gui.reciperules.nopick", "none - the calculator decides")
            : (machine ? ControllerUi.machineName(pick) : ControllerUi.recipeEntryLabel(pick));
        SccGui.clipped(font, pickText, x + 2, py + 11, w - 20, pick.isEmpty() ? SccGui.MUTED : SccGui.WARN);
        if (pickHover) {
            tooltip = wrap(
                font,
                "\u00a7f" + pickLabel,
                "\u00a77" + ControllerUi.tr(
                    machine ? "scc.gui.reciperules.pick.machine.tip" : "scc.gui.reciperules.pick.recipe.tip",
                    machine
                        ? "Set in the order window by clicking the machine on a recipe card. Only this machine gets the steps while it is on the network."
                        : "Set in the order window by clicking a recipe card. Used whenever it can run; otherwise the order below applies."));
        }
        if (!pick.isEmpty()) {
            boolean clearHover = in(mouseX, mouseY, x + w - 16, py, 14, 14);
            drawSmallButton(x + w - 16, py, clearHover, "cross", SccGui.MUTED);
            hits.add(new Hit("editor-clear-pick", x + w - 16, py, 14, 14, openKey, null, 0));
            if (clearHover) {
                tooltip = Collections
                    .singletonList("\u00a7f" + ControllerUi.tr("scc.gui.reciperules.clearpick", "Clear choice"));
            }
        }
        int listY = py + 24;
        int listH = Math.max(18, h - (listY - y));
        List<String> entries = entries(openKey, rule, machine, data);
        if (entries.isEmpty()) {
            String noEntries = ControllerUi.tr(
                "scc.gui.reciperules.noentries",
                "The recipe book knows no recipe types here yet - open the order window once after the analysis.");
            List<?> noEntryLines = font.listFormattedStringToWidth(noEntries, w - 6);
            int ny = listY + 4;
            int maxNoEntries = Math.max(1, (listH - 4) / 10);
            int shownNoEntries = Math.min(noEntryLines.size(), maxNoEntries);
            for (int i = 0; i < shownNoEntries; i++) {
                SccGui.clipped(font, (String) noEntryLines.get(i), x + 2, ny, w - 6, SccGui.MUTED);
                ny += 10;
            }
            return;
        }
        int visible = Math.max(1, listH / ENTRY_ROW);
        editorScroll = Math.max(0, Math.min(Math.max(0, entries.size() - visible), editorScroll));
        int listW = w - 6;
        for (int i = 0; i < visible && i + editorScroll < entries.size(); i++) {
            String entry = entries.get(i + editorScroll);
            int ry = listY + i * ENTRY_ROW;
            boolean hover = mouseX >= x && mouseX < x + listW && mouseY >= ry && mouseY < ry + ENTRY_ROW - 1;
            SccGui.rect(x, ry, x + listW, ry + ENTRY_ROW - 1, hover ? SccGui.ROW_HOVER : SccGui.ROW_ALT);
            boolean never = rule != null && rule.never()
                .contains(entry);
            int rank = rule == null ? -1
                : rule.order()
                    .indexOf(entry);
            if (never) {
                SccGui.clipped(
                    font,
                    ControllerUi.tr("scc.gui.reciperules.state.never", "never"),
                    x + 1,
                    ry + 5,
                    30,
                    SccGui.BAD);
            } else if (rank >= 0) {
                font.drawString("#" + (rank + 1), x + 1, ry + 5, SccGui.WARN);
            } else {
                font.drawString("-", x + 1, ry + 5, SccGui.MUTED);
            }
            ItemStack entryIcon = machine ? ControllerUi.machineStack(entry) : ControllerUi.machineStack(entry);
            if (entryIcon != null) {
                ControllerUi.drawItem(font, entryIcon, x + 30, ry + 1, 0.875F);
            } else if (RecipeRules.isRecipeEntry(entry)) {
                SccGui.glyph("gear", x + 30, ry + 1, 16, 16, SccGui.GLYPH);
            }
            String label = machine ? ControllerUi.machineName(entry) : ControllerUi.recipeEntryLabel(entry);
            SccGui.clipped(font, label, x + 48, ry + 5, Math.max(10, listW - 48 - 46), SccGui.TEXT);
            boolean recipeEntry = RecipeRules.isRecipeEntry(entry);
            boolean upActive = !recipeEntry;
            boolean downActive = !recipeEntry && rank >= 0;
            boolean upHover = upActive && in(mouseX, mouseY, x + listW - 44, ry + 2, 14, 14);
            boolean downHover = downActive && in(mouseX, mouseY, x + listW - 28, ry + 2, 14, 14);
            boolean neverHover = in(mouseX, mouseY, x + listW - 14, ry + 2, 14, 14);
            drawSmallButton(x + listW - 44, ry + 2, upHover, "up", upActive ? SccGui.TEXT : SccGui.GLYPH_OFF);
            drawSmallButton(x + listW - 28, ry + 2, downHover, "down", downActive ? SccGui.TEXT : SccGui.GLYPH_OFF);
            SccGui.raised(
                x + listW - 14,
                ry + 2,
                14,
                14,
                neverHover ? SccGui.BTN_HOVER_TOP : SccGui.BTN_TOP,
                neverHover ? SccGui.BTN_HOVER_BOT : SccGui.BTN_BOT,
                never ? SccGui.BAD : (neverHover ? SccGui.ACCENT : SccGui.BORDER));
            SccGui.glyph("stop", x + listW - 14, ry + 2, 14, 14, never ? SccGui.BAD : SccGui.MUTED);
            if (upActive) {
                hits.add(new Hit("editor-up", x + listW - 44, ry + 2, 14, 14, openKey, entry, i));
            }
            if (downActive) {
                hits.add(new Hit("editor-down", x + listW - 28, ry + 2, 14, 14, openKey, entry, i));
            }
            hits.add(new Hit("editor-never", x + listW - 14, ry + 2, 14, 14, openKey, entry, i));
            if (upHover) {
                tooltip = wrap(
                    font,
                    "\u00a7f" + ControllerUi.tr("scc.gui.reciperules.up", "Earlier"),
                    "\u00a77" + ControllerUi.tr(
                        "scc.gui.reciperules.up.tip",
                        "Try this one sooner. Without a place yet, it joins the order at the end."));
            } else if (downHover) {
                tooltip = wrap(
                    font,
                    "\u00a7f" + ControllerUi.tr("scc.gui.reciperules.down", "Later"),
                    "\u00a77" + ControllerUi.tr(
                        "scc.gui.reciperules.down.tip",
                        "Try this one later. From the last place it leaves the order."));
            } else if (neverHover) {
                tooltip = wrap(
                    font,
                    "\u00a7f" + ControllerUi.tr("scc.gui.reciperules.never.toggle", "Never"),
                    "\u00a77" + ControllerUi.tr(
                        machine ? "scc.gui.reciperules.never.machine.tip" : "scc.gui.reciperules.never.toggle.tip",
                        machine
                            ? "This machine never gets this recipe type - another one does it, or the plan takes another way."
                            : "Never build this item with this recipe type - for every order on this network."));
            } else if (hover) {
                List<String> lines = new ArrayList<String>();
                lines.add("\u00a7f" + label);
                lines.add("\u00a78" + entry);
                if (never) {
                    lines.add(
                        "\u00a7c" + ControllerUi
                            .tr("scc.gui.reciperules.state.never.tip", "Never used - plans and orders skip it."));
                } else if (rank >= 0) {
                    lines.add(
                        "\u00a76" + ControllerUi.tr(
                            "scc.gui.reciperules.state.rank.tip",
                            "Place %s - tried before everything below it, even if another way looks cheaper.",
                            Integer.valueOf(rank + 1)));
                } else {
                    lines.add(
                        "\u00a77" + ControllerUi.tr(
                            "scc.gui.reciperules.state.auto.tip",
                            "No rule - the calculator decides by cost and stock."));
                }
                tooltip = lines;
            }
        }
        if (entries.size() > visible) {
            SccGui.verticalScrollbar(x + w - 4, listY, listH, entries.size(), 1, visible, editorScroll);
        }
    }

    private static String itemTitle(FontRenderer font, ItemStack icon) {
        if (icon == null) {
            return "";
        }
        try {
            return icon.getDisplayName();
        } catch (RuntimeException e) {
            return "";
        }
    }

    private List<String> entries(String key, RecipeRules.Rule rule, boolean machine, ControllerSyncData data) {
        Set<String> result = new LinkedHashSet<String>();
        if (rule != null) {
            result.addAll(rule.order());
        }
        List<String> types = data == null ? Collections.<String>emptyList() : data.getRecipeTypes();
        if (machine) {
            for (String type : types) {
                if (type != null && !type.isEmpty() && !RecipeRules.CRAFTING_TYPE.equals(type)) {
                    result.add(type);
                }
            }
            if (key.length() > 1) {
                result.add(key.substring(1));
            }
        } else {
            result.addAll(types);
        }
        if (rule != null) {
            result.addAll(rule.never());
        }
        return new ArrayList<String>(result);
    }

    private void drawMaterials(FontRenderer font, int x, int y, int w, int h, int mouseX, int mouseY,
        RecipeRules current) {
        int top = y;
        String intro = ControllerUi.tr(
            "scc.gui.material.intro",
            "When a recipe accepts several kinds (any planks, any logs ...), the planner takes the first kind of the list that is in stock or can be made from stock. If none is enough, it chooses as before.");
        int introLines = 0;
        for (Object line : font.listFormattedStringToWidth(intro, w - 4)) {
            if (introLines >= ControllerTabsLayout.MATERIAL_INTRO_MAX_LINES) {
                break;
            }
            font.drawString((String) line, x, top, SccGui.MUTED);
            top += 10;
            introLines++;
        }
        top += 3;
        int bottomY = y + h - 16;
        List<Card> cards = new ArrayList<Card>();
        cards.add(new Card(RecipeRules.MAT_ALL, current.get(RecipeRules.MAT_ALL)));
        for (RecipeRules.Rule rule : current.materialRules()) {
            if (!rule.materialTag()
                .isEmpty()) {
                cards.add(new Card(rule.key(), rule));
            }
        }
        int cols = Math.max(4, (w - 16) / CELL);
        int visibleCards = Math.max(0, bottomY - top - 4);
        materialScroll = Math.max(0, Math.min(Math.max(0, cards.size() - 1), materialScroll));
        int cy = top;
        int index = materialScroll;
        int drawn = 0;
        while (index < cards.size() && drawn < 12) {
            Card card = cards.get(index);
            List<String> entries = card.rule == null ? Collections.<String>emptyList() : card.rule.order();
            int rows = Math.max(1, (entries.size() + cols) / cols);
            int cardH = CARD_HEADER + rows * CELL + 4;
            if (cy + cardH > bottomY && drawn > 0) {
                break;
            }
            drawMaterialCard(font, x, cy, w - 4, cardH, cols, card, entries, mouseX, mouseY);
            cy += cardH + 3;
            index++;
            drawn++;
        }
        if (cards.size() > 1) {
            SccGui.verticalScrollbar(x + w - 3, top, Math.max(8, bottomY - top), cards.size(), 1, 1, materialScroll);
        }
        int buttonW = Math.min(w - 4, ControllerTabsLayout.MATERIAL_BUTTON_W);
        boolean hoverButton = in(mouseX, mouseY, x, bottomY, buttonW, 15);
        ControllerUi.drawButton(
            font,
            x,
            bottomY,
            buttonW,
            15,
            ControllerUi.tr("scc.gui.material.addtag", "List for one Ore Dictionary name"),
            false,
            true,
            hoverButton);
        hits.add(new Hit("material-tag-add", x, bottomY, buttonW, 15, null, null, 0));
        if (hoverButton) {
            tooltip = wrap(
                font,
                "\u00a7f" + ControllerUi.tr("scc.gui.material.addtag", "List for one Ore Dictionary name"),
                "\u00a77" + ControllerUi.tr(
                    "scc.gui.material.addtag.tip",
                    "Pick an item, then one of its Ore Dictionary names (e.g. #ingotIron). A list for one name is used before the list for all ingredients."));
        }
    }

    private static final class Card {

        final String key;
        final RecipeRules.Rule rule;

        Card(String key, RecipeRules.Rule rule) {
            this.key = key;
            this.rule = rule;
        }
    }

    private void drawMaterialCard(FontRenderer font, int x, int y, int w, int h, int cols, Card card,
        List<String> entries, int mouseX, int mouseY) {
        boolean all = !card.key.startsWith("~#");
        int accent = all ? 0xFFD3D5B9 : 0xFFB8A7E8;
        SccGui.inset(x, y, w, h);
        SccGui.rect(x + 1, y + 1, x + w - 1, y + 2, accent);
        String title = all ? ControllerUi.tr("scc.gui.material.all", "All interchangeable ingredients")
            : ControllerUi.tr("scc.gui.material.tag", "Only for tag #%s", card.key.substring(2));
        SccGui.glyph("star", x + 3, y + 4, 9, 9, accent);
        SccGui.clipped(font, title, x + 13, y + 4, w - 13 - 36, accent);
        boolean headerHover = in(mouseX, mouseY, x, y, w - 36, 14);
        if (headerHover) {
            List<String> lines = new ArrayList<String>();
            lines.add("\u00a7f" + title);
            lines.add(
                "\u00a77" + ControllerUi.tr(
                    all ? "scc.gui.material.all.tip" : "scc.gui.material.tag.tip",
                    all ? "Used for every ingredient that accepts several kinds - after the single-name lists below."
                        : "Used first, but only for ingredients that have this Ore Dictionary name."));
            if (card.rule != null && !card.rule.by()
                .isEmpty()) {
                lines.add("\u00a78" + card.rule.by());
            }
            tooltip = lines;
        }
        boolean addHover = in(mouseX, mouseY, x + w - 34, y + 2, 14, 13);
        drawSmallButton(x + w - 34, y + 2, addHover, "plus", SccGui.TEXT);
        hits.add(new Hit("material-add", x + w - 34, y + 2, 14, 13, card.key, null, 0));
        if (addHover) {
            tooltip = wrap(
                font,
                "\u00a7f" + ControllerUi.tr("scc.gui.material.add", "Add a kind"),
                "\u00a77" + ControllerUi
                    .tr("scc.gui.material.add.tip", "Pick an item - it is added at the end of this list."));
        }
        if (card.rule != null) {
            boolean delHover = in(mouseX, mouseY, x + w - 18, y + 2, 14, 13);
            drawSmallButton(x + w - 18, y + 2, delHover, "trash", SccGui.MUTED);
            hits.add(new Hit("material-delete", x + w - 18, y + 2, 14, 13, card.key, null, 0));
            if (delHover) {
                tooltip = Collections.singletonList(
                    "\u00a7f" + ControllerUi.tr("scc.gui.material.delete.tip", "Delete this whole list."));
            }
        }
        int gx = x + 6;
        int gy = y + CARD_HEADER;
        if (entries.isEmpty()) {
            SccGui.fitted(
                font,
                ControllerUi.tr("scc.gui.material.empty", "No preference yet - add a kind with +."),
                gx,
                gy + 5,
                w - 12,
                SccGui.MUTED);
            return;
        }
        for (int i = 0; i < entries.size(); i++) {
            String entry = entries.get(i);
            int sx = gx + (i % cols) * CELL;
            int sy = gy + (i / cols) * CELL;
            SccGui.slot(sx, sy);
            boolean hover = in(mouseX, mouseY, sx, sy, 18, 18);
            if (hover) {
                SccGui.rect(sx + 1, sy + 1, sx + 17, sy + 17, SccGui.GRID_HOVER);
            }
            ItemStack icon = ControllerUi.stackForKey(entry);
            if (icon != null) {
                ControllerUi.drawItem(font, icon, sx + 1, sy + 1);
            }
            String rank = String.valueOf(i + 1);
            int rw = font.getStringWidth(rank);
            SccGui.rect(sx + 1, sy + 1, sx + 2 + rw, sy + 10, 0x80000000);
            font.drawString(rank, sx + 2, sy + 2, accent);
            if (i == 0) {
                SccGui.outline(sx - 1, sy - 1, 20, 20, accent);
            }
            hits.add(new Hit("material-entry", sx, sy, 18, 18, card.key, entry, i));
            if (hover) {
                List<String> lines = new ArrayList<String>();
                lines.add("\u00a7f" + (icon == null ? entry : icon.getDisplayName()));
                lines.add(
                    "\u00a76" + ControllerUi.tr("scc.gui.material.rank", "Preference #%s", Integer.valueOf(i + 1)));
                lines.add(
                    "\u00a78" + ControllerUi.tr(
                        "scc.gui.material.controls",
                        "Click: move forward \u00b7 Shift-click: move back \u00b7 Right-click: remove"));
                tooltip = lines;
            }
        }
    }

    private void drawTagChooser(FontRenderer font, int x, int y, int w, int h, int mouseX, int mouseY) {
        drawSmallButton(x, y, in(mouseX, mouseY, x, y, 16, 16), "arrow_left", SccGui.TEXT);
        hits.add(new Hit("tag-back", x, y, 16, 16, null, null, 0));
        if (in(mouseX, mouseY, x, y, 16, 16)) {
            tooltip = Collections
                .singletonList("\u00a7f" + ControllerUi.tr("scc.gui.reciperules.back", "Back to the list"));
        }
        ControllerUi.drawItem(font, tagItem, x + 20, y);
        String itemName;
        try {
            itemName = tagItem.getDisplayName();
        } catch (RuntimeException e) {
            itemName = "";
        }
        String title = ControllerUi
            .tr("scc.gui.material.choosetag", "Ore Dictionary names of %s - which one?", itemName);
        SccGui.fitted(font, title, x + 40, y + 4, w - 44, SccGui.ACCENT);
        if (in(mouseX, mouseY, x + 40, y, w - 44, 16)) {
            tooltip = wrap(font, "\u00a7f" + title);
        }
        List<String> current = tagsFor(tagItem);
        int ty = y + 20;
        if (current.isEmpty()) {
            String none = ControllerUi
                .tr("scc.gui.material.notags", "This item has no Ore Dictionary name - pick another one.");
            int ny = ty + 2;
            for (Object line : font.listFormattedStringToWidth(none, w - 4)) {
                font.drawString((String) line, x, ny, SccGui.MUTED);
                ny += 10;
            }
            return;
        }
        int rows = Math.max(1, (y + h - ty) / 13);
        tagScroll = Math.max(0, Math.min(Math.max(0, current.size() - rows), tagScroll));
        for (int i = 0; i < rows && i + tagScroll < current.size(); i++) {
            String tag = current.get(i + tagScroll);
            int ry = ty + i * 13;
            boolean hover = in(mouseX, mouseY, x, ry, w - 4, 12);
            SccGui.rect(x, ry, x + w - 4, ry + 12, hover ? SccGui.ROW_HOVER : SccGui.ROW_ALT);
            font.drawString("#" + tag, x + 4, ry + 2, SccGui.TEXT);
            int size = oreSize(tag);
            String sizeText = ControllerUi.tr("scc.gui.material.tagsize", "%s items", Integer.valueOf(size));
            font.drawString(sizeText, x + w - 8 - font.getStringWidth(sizeText), ry + 2, SccGui.MUTED);
            hits.add(new Hit("tag-row", x, ry, w - 4, 12, tag, null, i));
            if (hover) {
                tooltip = Collections.singletonList(
                    "\u00a77" + ControllerUi.tr(
                        "scc.gui.material.choosetag.tip",
                        "Creates a preference list for this Ore Dictionary name with %s at the top.",
                        itemName));
            }
        }
        if (current.size() > rows) {
            SccGui.verticalScrollbar(x + w - 4, ty, Math.max(8, y + h - ty), current.size(), 1, rows, tagScroll);
        }
    }

    private static List<String> tagsFor(ItemStack stack) {
        if (stack == null) {
            return Collections.emptyList();
        }
        return ControllerUi.tagsFor(stack);
    }

    private static int oreSize(String tag) {
        try {
            List<ItemStack> ores = OreDictionary.getOres(tag, false);
            return ores == null ? 0 : ores.size();
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static void drawSmallButton(int x, int y, boolean hover, String glyph, int colour) {
        SccGui.raised(
            x,
            y,
            14,
            14,
            hover ? SccGui.BTN_HOVER_TOP : SccGui.BTN_TOP,
            hover ? SccGui.BTN_HOVER_BOT : SccGui.BTN_BOT,
            hover ? SccGui.ACCENT : SccGui.BORDER);
        SccGui.glyph(glyph, x, y, 14, 14, hover ? SccGui.ACCENT : colour);
    }

    private static String ago(long at) {
        if (at <= 0L) {
            return "0 s";
        }
        long delta = Math.max(0L, System.currentTimeMillis() - at);
        long seconds = delta / 1000L;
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

    private static List<String> wrap(FontRenderer font, String... lines) {
        List<String> result = new ArrayList<String>();
        for (String line : lines) {
            for (Object part : font.listFormattedStringToWidth(line, 190)) {
                result.add((String) part);
            }
        }
        return result;
    }

    // ---------------------------------------------------------------------------------------
    // Input
    // ---------------------------------------------------------------------------------------

    public boolean mouseClicked(int mouseX, int mouseY, int button, int x, int y, int w, int h,
        ControllerSyncData data) {
        int half = (w - 2) / 2;
        if (in(mouseX, mouseY, x, y, half, SUBTAB_H)) {
            if (subTab != 0) {
                subTab = 0;
                openKey = null;
                tagItem = null;
            }
            return true;
        }
        if (in(mouseX, mouseY, x + half + 2, y, half, SUBTAB_H)) {
            if (subTab != 1) {
                subTab = 1;
                openKey = null;
                tagItem = null;
            }
            return true;
        }
        RecipeRules current = rules(data);
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (!in(mouseX, mouseY, hit.x, hit.y, hit.w, hit.h)) {
                continue;
            }
            handleHit(hit, button, current, data);
            return true;
        }
        return false;
    }

    private void handleHit(Hit hit, int button, RecipeRules current, ControllerSyncData data) {
        if ("recipe-row".equals(hit.kind)) {
            if (button == 0) {
                openKey = hit.ruleKey;
                editorScroll = 0;
            }
            return;
        }
        if ("recipe-delete".equals(hit.kind) || "editor-delete".equals(hit.kind)
            || "material-delete".equals(hit.kind)) {
            if (button == 0 && sink != null) {
                sink.sendRecipeOp("del\t" + hit.ruleKey);
                if ("editor-delete".equals(hit.kind)) {
                    openKey = null;
                }
            }
            return;
        }
        if ("editor-back".equals(hit.kind) || "tag-back".equals(hit.kind)) {
            if (button == 0) {
                if ("tag-back".equals(hit.kind)) {
                    tagItem = null;
                    tags = Collections.emptyList();
                } else {
                    openKey = null;
                }
            }
            return;
        }
        if ("editor-clear-pick".equals(hit.kind)) {
            if (button == 0 && sink != null) {
                sink.sendRecipeOp("pick\t" + hit.ruleKey + "\t");
            }
            return;
        }
        if ("editor-up".equals(hit.kind)) {
            if (button == 0 && sink != null) {
                sink.sendRecipeOp("move\t" + hit.ruleKey + "\t" + hit.entry + "\t-1");
            }
            return;
        }
        if ("editor-down".equals(hit.kind)) {
            if (button == 0 && sink != null) {
                RecipeRules.Rule rule = current.get(hit.ruleKey);
                boolean last = rule != null && rule.order()
                    .indexOf(hit.entry)
                    == rule.order()
                        .size() - 1;
                sink.sendRecipeOp(
                    (last ? "unrank\t" : "move\t") + hit.ruleKey + "\t" + hit.entry + (last ? "" : "\t1"));
            }
            return;
        }
        if ("editor-never".equals(hit.kind)) {
            if (button == 0 && sink != null) {
                RecipeRules.Rule rule = current.get(hit.ruleKey);
                boolean never = rule != null && rule.never()
                    .contains(hit.entry);
                sink.sendRecipeOp("never\t" + hit.ruleKey + "\t" + hit.entry + "\t" + (never ? "0" : "1"));
            }
            return;
        }
        if ("material-add".equals(hit.kind)) {
            if (button == 0) {
                pickInto(hit.ruleKey);
            }
            return;
        }
        if ("material-tag-add".equals(hit.kind)) {
            if (button == 0 && sink != null) {
                sink.openItemPicker(new ItemPick() {

                    @Override
                    public void picked(ItemStack stack) {
                        if (stack != null) {
                            tagItem = stack.copy();
                            tagScroll = 0;
                        }
                    }
                });
            }
            return;
        }
        if ("material-entry".equals(hit.kind)) {
            if (sink == null) {
                return;
            }
            if (button == 1) {
                sink.sendRecipeOp("unrank\t" + hit.ruleKey + "\t" + hit.entry);
            } else if (button == 0) {
                boolean back = GuiScreen.isShiftKeyDown();
                sink.sendRecipeOp("move\t" + hit.ruleKey + "\t" + hit.entry + "\t" + (back ? "1" : "-1"));
            }
            return;
        }
        if ("tag-row".equals(hit.kind)) {
            if (button == 0 && sink != null && tagItem != null) {
                String encoded = encode(tagItem);
                if (encoded != null) {
                    sink.sendRecipeOp("move\t~#" + hit.ruleKey + "\t" + encoded + "\t1");
                    tagItem = null;
                    tags = Collections.emptyList();
                }
            }
        }
    }

    public boolean mouseScrolled(int wheel, int mouseX, int mouseY, int x, int y, int w, int h) {
        if (wheel == 0) {
            return false;
        }
        int delta = wheel > 0 ? -1 : 1;
        if (subTab == 1) {
            if (tagItem != null) {
                tagScroll = Math.max(0, tagScroll + delta);
            } else {
                materialScroll = Math.max(0, materialScroll + delta);
            }
            return true;
        }
        if (openKey != null) {
            editorScroll = Math.max(0, editorScroll + delta);
        } else {
            listScroll = Math.max(0, listScroll + delta);
        }
        return true;
    }

    private static boolean in(double x, double y, int rx, int ry, int rw, int rh) {
        return x >= rx && x < rx + rw && y >= ry && y < ry + rh;
    }
}
