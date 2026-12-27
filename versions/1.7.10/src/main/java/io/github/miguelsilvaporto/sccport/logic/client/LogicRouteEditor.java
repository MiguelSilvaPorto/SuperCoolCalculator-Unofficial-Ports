/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Recipe route modal of the Logic Calculator editor, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), client/screen/LogicEditorScreen.java (RouteEditor). Known recipes come
 * from the server recipe catalogue on demand; own recipes are edited with item pickers and
 * counts. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.logic.LogicItemKey;
import io.github.miguelsilvaporto.sccport.logic.LogicPlan;
import io.github.miguelsilvaporto.sccport.logic.LogicRouteInfo;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.StarFx;

/** Modal editor for one Recipe route node. */
@SideOnly(Side.CLIENT)
public final class LogicRouteEditor {

    private static final int ROW_H = 22;
    private static final int SLOT = 18;

    private final LogicEditorScreen host;
    private final int nodeId;
    private int x;
    private int y;
    private int w;
    private int h;
    private int sel;
    private boolean ownView;
    private int chainScroll;
    private int listScroll;
    private int catScroll;
    private int stepScroll;
    private List<LogicRouteInfo.Recipe> stepChoices = Collections.emptyList();
    private GuiTextField search;
    private GuiTextField catSearch;
    private String queryKey;
    private boolean waiting;
    private final List<SccButton> buttons = new ArrayList<SccButton>();
    private final List<SccButton> topButtons = new ArrayList<SccButton>();

    public LogicRouteEditor(LogicEditorScreen host, int nodeId) {
        this.host = host;
        this.nodeId = nodeId;
        List<LogicPlan.RouteEntry> list = entries();
        this.sel = start() == null ? -1 : list.size();
        requestForCurrent();
    }

    public LogicPlan.Node node() {
        return host.plan()
            .node(nodeId);
    }

    public boolean isOpen() {
        return node() != null;
    }

    List<LogicPlan.RouteEntry> entries() {
        LogicPlan.Node node = node();
        return node == null ? Collections.<LogicPlan.RouteEntry>emptyList() : LogicPlan.routeEntries(node);
    }

    void setEntries(List<LogicPlan.RouteEntry> next) {
        LogicPlan.Node node = node();
        if (node == null) {
            return;
        }
        host.snapshot();
        LogicPlan.setRouteEntries(node, next);
        host.changed();
    }

    LogicItemKey start() {
        LogicPlan.Node node = node();
        if (node == null) {
            return null;
        }
        String value = node.param("start");
        if (!value.isEmpty()) {
            LogicItemKey decoded = LogicItemKey.decode(value);
            if (decoded != null) {
                return decoded;
            }
        }
        List<LogicPlan.RouteEntry> list = entries();
        if (list.isEmpty()) {
            return null;
        }
        LogicPlan.RouteEntry first = list.get(0);
        if (first != null && first.inputs() != null
            && !first.inputs()
                .isEmpty()) {
            return first.inputs()
                .get(0);
        }
        return null;
    }

    void setStart(LogicItemKey key) {
        LogicPlan.Node node = node();
        if (node == null) {
            return;
        }
        host.snapshot();
        node.params.put("start", key == null ? "" : key.encode());
        host.changed();
    }

    LogicItemKey before(int index) {
        if (index <= 0) {
            return start();
        }
        List<LogicPlan.RouteEntry> list = entries();
        return index - 1 < list.size() ? list.get(index - 1)
            .item() : null;
    }

    private boolean takes(LogicPlan.RouteEntry entry, LogicItemKey previous) {
        if (entry == null || previous == null) {
            return true;
        }
        if (entry.own()) {
            for (LogicItemKey input : entry.inputs()) {
                if (previous.equals(input)) {
                    return true;
                }
            }
            return false;
        }
        LogicRouteInfo.Recipe recipe = known(entry);
        if (recipe == null) {
            return true;
        }
        if (entry.item() != null && entry.item()
            .equals(previous)) {
            return false;
        }
        boolean usesAny = false;
        boolean usesPrevious = false;
        for (LogicItemKey input : recipe.inputs()) {
            usesAny = true;
            if (previous.equals(input)) {
                usesPrevious = true;
            }
        }
        return !usesAny || usesPrevious;
    }

    private LogicRouteInfo.Recipe known(LogicPlan.RouteEntry entry) {
        if (entry == null || entry.own() || entry.item() == null) {
            return null;
        }
        LogicRouteInfo.Recipe recipe = host.findRouteRecipe(
            entry.item()
                .encode(),
            entry.recipeId());
        return recipe;
    }

    private List<String> categories() {
        List<String> result = new ArrayList<String>();
        String needle = catSearch == null ? ""
            : catSearch.getText()
                .trim()
                .toLowerCase(Locale.ROOT);
        List<String> machines = new ArrayList<String>(host.machines());
        Collections.sort(machines, String.CASE_INSENSITIVE_ORDER);
        for (String machine : machines) {
            if (!LogicPlan.ownCategoryAllowed(machine)) {
                continue;
            }
            String name = host.categoryName(machine);
            if (needle.isEmpty() || name.toLowerCase(Locale.ROOT)
                .contains(needle)
                || machine.toLowerCase(Locale.ROOT)
                    .contains(needle)) {
                result.add(machine);
            }
        }
        return result;
    }

    private String firstCategory() {
        List<String> list = categories();
        return list.isEmpty() ? "minecraft:furnace" : list.get(0);
    }

    private void requestForCurrent() {
        List<LogicPlan.RouteEntry> list = entries();
        String key;
        if (sel < 0) {
            key = start() == null ? "" : start().encode();
        } else if (sel == list.size()) {
            LogicItemKey prev = before(sel);
            key = prev == null ? "" : prev.encode();
        } else {
            LogicPlan.RouteEntry entry = list.get(sel);
            key = entry.item() == null ? ""
                : entry.item()
                    .encode();
        }
        queryKey = key;
        if (!key.isEmpty() && host.recipeCache(key) == null) {
            waiting = true;
            host.requestRouteRecipes(key);
        } else {
            waiting = false;
        }
    }

    void onRecipes(String key, List<LogicRouteInfo.Recipe> recipes) {
        if (queryKey != null && queryKey.equals(key)) {
            waiting = false;
        }
    }

    public void layout() {
        w = Math.min(host.panelW - 40, LogicEditorRules.ROUTE_W);
        h = Math.min(host.panelH - 40, LogicEditorRules.ROUTE_H);
        w = Math.max(260, w);
        h = Math.max(200, h);
        x = host.left + (host.panelW - w) / 2;
        y = host.top + (host.panelH - h) / 2;
        search = new GuiTextField(host.font(), x + 8, y + 52, w - 170, 12);
        search.setMaxStringLength(64);
        catSearch = new GuiTextField(host.font(), x + 8, y + 88, w / 2 - 16, 12);
        catSearch.setMaxStringLength(64);
        rebuildButtons();
    }

    private void rebuildButtons() {
        buttons.clear();
        topButtons.clear();
        topButtons.add(new SccButton(StatCollector.translateToLocal("scc.logic.route.done"), new Runnable() {

            @Override
            public void run() {
                host.closeRoute();
            }
        }).bounds(x + w - 60, y + 3, 52, 12));
    }

    private int chainY() {
        return y + 32;
    }

    private int detailY() {
        return chainY() + LogicEditorRules.CHAIN_H + 6;
    }

    private int chainX() {
        int max = Math.max(0, chainWidth() - (w - 16));
        chainScroll = Math.max(0, Math.min(chainScroll, max));
        return x + 8 - chainScroll;
    }

    private int chainWidth() {
        return 84 * (2 + 2 * entries().size());
    }

    public void draw(int mouseX, int mouseY) {
        if (!isOpen()) {
            return;
        }
        int rgb = LogicEditorRules.ROUTE_RGB;
        SccGui.rect(host.left, host.top, host.left + host.panelW, host.top + host.panelH, 0x90000000);
        SccGui.panel(x, y, w, h, SccGui.BG);
        SccGui.header(x + 1, y + 1, w - 2, 14);
        StarFx.frame(x, y, w, h, rgb);
        SccGui.fittedText(
            host.font(),
            StatCollector.translateToLocal("scc.logic.route.title"),
            x + 8,
            y + 4,
            w - 74,
            0xFF000000 | rgb);
        host.drawWrapped(
            StatCollector.translateToLocal("scc.logic.route.intro"),
            x + 8,
            y + 18,
            w - 16,
            2,
            SccGui.MUTED);
        drawChain(mouseX, mouseY);
        int detail = detailY();
        List<LogicPlan.RouteEntry> list = entries();
        if (sel == -1) {
            drawStart(detail, mouseX, mouseY);
        } else if (sel == list.size()) {
            drawAdd(detail, mouseX, mouseY);
        } else if (ownView) {
            drawOwn(detail, list.get(sel), mouseX, mouseY);
        } else {
            drawStep(detail, list.get(sel), mouseX, mouseY);
        }
        for (SccButton button : buttons) {
            button.render(host.font(), mouseX, mouseY);
        }
        for (SccButton button : topButtons) {
            button.render(host.font(), mouseX, mouseY);
        }
    }

    private void drawChain(int mouseX, int mouseY) {
        int rgb = LogicEditorRules.ROUTE_RGB;
        int cy = chainY();
        int leftX = x + 6;
        int innerW = w - 12;
        SccGui.inset(leftX, cy, innerW, LogicEditorRules.CHAIN_H);
        int cx = chainX();
        List<LogicPlan.RouteEntry> list = entries();
        boolean overChain = mouseX >= leftX && mouseX < leftX + innerW
            && mouseY >= cy
            && mouseY < cy + LogicEditorRules.CHAIN_H;
        GL11.glPushAttrib(GL11.GL_SCISSOR_BIT | GL11.GL_ENABLE_BIT);
        try {
            int scale = host.clientScale();
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(
                (int) Math.floor((leftX + 2) * scale),
                (int) Math.floor((host.height - (cy + LogicEditorRules.CHAIN_H - 2)) * scale),
                Math.max(1, (int) Math.floor((innerW - 4) * scale)),
                Math.max(1, (int) Math.floor((LogicEditorRules.CHAIN_H - 4) * scale)));
            drawItemCell(
                cx,
                cy,
                start(),
                0,
                sel == -1,
                overChain && mouseX >= cx && mouseX < cx + 84,
                "scc.logic.route.start",
                false);
            for (int i = 0; i < list.size(); i++) {
                LogicPlan.RouteEntry entry = list.get(i);
                int ex = cx + 84 * (1 + 2 * i);
                boolean broken = !takes(entry, before(i));
                boolean selected = sel == i;
                boolean hover = overChain && mouseX >= ex && mouseX < ex + 168;
                if (selected) {
                    SccGui.rect(ex + 1, cy + 2, ex + 167, cy + LogicEditorRules.CHAIN_H - 2, StarFx.argb(rgb, 0.18F));
                } else if (hover) {
                    SccGui.rect(ex + 1, cy + 2, ex + 167, cy + LogicEditorRules.CHAIN_H - 2, SccGui.ROW_HOVER);
                }
                int lineColor = broken ? LogicEditorRules.BAD : 0xFF000000 | rgb;
                SccGui.rect(ex - 4, cy + 20, ex + 76, cy + 21, lineColor);
                SccGui.arrow(ex + 66, cy + 20, 8, lineColor);
                String category = entry.own() ? entry.category()
                    : (known(entry) == null ? null : known(entry).category());
                ItemStack icon = host.categoryIcon(category);
                SccGui.inset(ex + 32, cy + 5, 20, 20);
                StarFx.frame(ex + 32, cy + 5, 20, 20, broken ? LogicEditorRules.BAD : rgb);
                if (icon != null && icon.getItem() != null) {
                    host.drawItemIcon(icon, ex + 34, cy + 7);
                } else {
                    host.font()
                        .drawString("?", ex + 39, cy + 11, SccGui.MUTED);
                }
                String name = (entry.own() ? "\u270E " : "") + host.entryShort(entry);
                SccGui.clippedText(
                    host.font(),
                    name,
                    ex + 2,
                    cy + 29,
                    80,
                    broken ? LogicEditorRules.BAD : (entry.own() ? LogicEditorRules.WARN : 0xFFA4C4C6));
                host.font()
                    .drawString(Integer.toString(i + 1), ex + 55, cy + 7, SccGui.MUTED);
                drawItemCell(
                    ex + 84,
                    cy,
                    entry.item(),
                    entry.own() ? entry.count() : outputCount(entry),
                    false,
                    false,
                    null,
                    i == list.size() - 1);
            }
            LogicItemKey startKey = start();
            if (startKey != null && list.size() < LogicPlan.MAX_ROUTE_ENTRIES) {
                int ax = cx + 84 * (1 + 2 * list.size());
                boolean selected = sel == list.size();
                boolean hover = overChain && mouseX >= ax && mouseX < ax + 84;
                if (selected) {
                    SccGui.rect(ax + 1, cy + 2, ax + 83, cy + LogicEditorRules.CHAIN_H - 2, StarFx.argb(rgb, 0.25F));
                } else if (hover) {
                    SccGui.rect(ax + 1, cy + 2, ax + 83, cy + LogicEditorRules.CHAIN_H - 2, SccGui.ROW_HOVER);
                }
                SccGui.rect(ax + 3, cy + 19, ax + 25, cy + 20, StarFx.argb(rgb, 0.5F));
                SccGui.inset(ax + 25, cy + 5, 20, 20);
                StarFx.frame(ax + 25, cy + 5, 20, 20, rgb);
                host.font()
                    .drawString("+", ax + 32, cy + 11, 0xFF000000 | rgb);
                SccGui.clippedText(
                    host.font(),
                    StatCollector.translateToLocal("scc.logic.route.next"),
                    ax + 2,
                    cy + 29,
                    80,
                    0xFF000000 | rgb);
            }
        } finally {
            GL11.glPopAttrib();
        }
        if (chainScroll > 0) {
            host.font()
                .drawString("\u25C0", x + 8, cy + LogicEditorRules.CHAIN_H - 10, 0xFF000000 | rgb);
        }
        if (chainWidth() - chainScroll > w - 16) {
            host.font()
                .drawString("\u25B6", x + w - 14, cy + LogicEditorRules.CHAIN_H - 10, 0xFF000000 | rgb);
        }
    }

    private int outputCount(LogicPlan.RouteEntry entry) {
        LogicRouteInfo.Recipe recipe = known(entry);
        return recipe == null ? 1 : Math.max(1, recipe.outputCount());
    }

    private void drawItemCell(int cellX, int cy, LogicItemKey key, int count, boolean selected, boolean hover,
        String labelKey, boolean last) {
        int rgb = LogicEditorRules.ROUTE_RGB;
        boolean over = hover && mouseX() >= cellX && mouseX() < cellX + 84;
        if (selected || over) {
            SccGui.rect(
                cellX + 1,
                cy + 2,
                cellX + 83,
                cy + LogicEditorRules.CHAIN_H - 2,
                selected ? StarFx.argb(rgb, 0.18F) : SccGui.ROW_HOVER);
        }
        SccGui.inset(cellX + 32, cy + 5, 20, 20);
        if (last) {
            StarFx.frame(cellX + 32, cy + 5, 20, 20, LogicEditorRules.ACTION_RGB);
        }
        if (key != null) {
            ItemStack stack = key.display();
            if (stack != null && stack.getItem() != null) {
                if (count > 1) {
                    stack = stack.copy();
                    stack.stackSize = Math.min(64, Math.max(1, count));
                }
                host.drawItemIcon(stack, cellX + 34, cy + 7);
                if (count > 1) {
                    String countText = count > 64 ? "x" + count : Integer.toString(count);
                    GL11.glPushMatrix();
                    GL11.glTranslatef(cellX + 34, cy + 7, 0.0F);
                    GL11.glScalef(0.75F, 0.75F, 1.0F);
                    host.font()
                        .drawStringWithShadow(countText, 1, 1, 0xFFFFFF);
                    GL11.glPopMatrix();
                }
            }
            SccGui.clippedText(host.font(), key.displayName(), cellX + 2, cy + 29, 80, SccGui.TEXT);
        } else {
            host.font()
                .drawString("?", cellX + 39, cy + 11, SccGui.ACCENT);
            String label = labelKey == null ? "" : StatCollector.translateToLocal(labelKey);
            SccGui.clippedText(host.font(), label, cellX + 2, cy + 29, 80, SccGui.ACCENT);
        }
        if (labelKey != null && key != null) {
            SccGui.clippedText(
                host.font(),
                StatCollector.translateToLocal(labelKey),
                cellX + 3,
                cy + 2,
                78,
                SccGui.MUTED);
        }
    }

    private int mouseX() {
        return host.lastMouseX;
    }

    private void drawStart(int top, int mouseX, int mouseY) {
        buttons.clear();
        format(
            StatCollector.translateToLocal("scc.logic.route.start"),
            x + 8,
            top,
            0xFF000000 | LogicEditorRules.ROUTE_RGB);
        SccGui.inset(x + 8, top + 12, SLOT, SLOT);
        LogicItemKey start = start();
        if (start != null) {
            ItemStack stack = start.display();
            if (stack != null) {
                host.drawItemIcon(stack, x + 9, top + 13);
            }
            SccGui.clippedText(host.font(), start.displayName(), x + 30, top + 13, w - 40, SccGui.TEXT);
        } else {
            SccGui.clippedText(
                host.font(),
                StatCollector.translateToLocal("scc.logic.route.start.pick"),
                x + 30,
                top + 13,
                w - 40,
                SccGui.ACCENT);
        }
        buttons.add(new SccButton(StatCollector.translateToLocal("scc.logic.route.start.pick"), new Runnable() {

            @Override
            public void run() {
                pickStart();
            }
        }).bounds(x + 8, top + 36, 130, 14));
        host.drawWrapped(
            StatCollector.translateToLocal("scc.logic.route.start.hint"),
            x + 8,
            top + 58,
            w - 16,
            4,
            SccGui.MUTED);
    }

    private void drawAdd(int top, int mouseX, int mouseY) {
        buttons.clear();
        LogicItemKey prev = before(sel);
        if (prev == null) {
            font().drawString(StatCollector.translateToLocal("scc.logic.route.nostart"), x + 8, top + 4, SccGui.WARN);
            return;
        }
        if (entries().size() >= LogicPlan.MAX_ROUTE_ENTRIES) {
            font().drawString(
                StatCollector
                    .translateToLocalFormatted("scc.logic.route.full", Integer.valueOf(LogicPlan.MAX_ROUTE_ENTRIES)),
                x + 8,
                top + 4,
                SccGui.WARN);
            return;
        }
        format(
            StatCollector.translateToLocalFormatted("scc.logic.route.add.title", prev.displayName()),
            x + 8,
            top,
            0xFF000000 | LogicEditorRules.ROUTE_RGB);
        search.xPosition = x + 8;
        search.yPosition = top + 14;
        search.width = Math.max(80, w - 170);
        search.height = 12;
        SccGui.inset(search.xPosition - 1, search.yPosition - 1, search.width + 2, search.height + 2);
        search.drawTextBox();
        buttons.add(new SccButton(StatCollector.translateToLocal("scc.logic.route.add.own"), new Runnable() {

            @Override
            public void run() {
                addOwnStep();
            }
        }).bounds(x + w - 150, top + 12, 142, 15));
        int listTop = top + 32;
        int listBottom = y + h - 16;
        int rowHeight = 24;
        int visibleRows = Math.max(1, (listBottom - listTop) / rowHeight);
        String needle = search.getText()
            .trim()
            .toLowerCase(Locale.ROOT);
        List<LogicRouteInfo.Recipe> cache = host.recipeCache(prev.encode());
        List<LogicRouteInfo.Recipe> choices = new ArrayList<LogicRouteInfo.Recipe>();
        if (cache != null) {
            for (LogicRouteInfo.Recipe recipe : cache) {
                if (!recipeUsesInput(recipe, prev)) {
                    continue;
                }
                if (!needle.isEmpty()) {
                    String text = (recipe.id() + " "
                        + recipe.category()
                        + " "
                        + (recipe.output() == null ? ""
                            : recipe.output()
                                .displayName())).toLowerCase(Locale.ROOT);
                    if (!text.contains(needle)) {
                        continue;
                    }
                }
                choices.add(recipe);
            }
        }
        if (waiting) {
            font().drawString(StatCollector.translateToLocal("scc.logic.search"), x + 12, listTop + 2, SccGui.MUTED);
            return;
        }
        if (choices.isEmpty()) {
            host.drawWrapped(
                StatCollector.translateToLocalFormatted("scc.logic.route.add.none", prev.displayName()),
                x + 12,
                listTop + 2,
                w - 24,
                3,
                SccGui.MUTED);
            return;
        }
        sortRecipes(choices);
        listScroll = Math.max(0, Math.min(listScroll, Math.max(0, choices.size() - visibleRows)));
        SccGui.inset(x + 8, listTop, w - 16, listBottom - listTop);
        for (int row = 0; row < visibleRows; row++) {
            int index = listScroll + row;
            if (index >= choices.size()) {
                break;
            }
            LogicRouteInfo.Recipe recipe = choices.get(index);
            int ry = listTop + 2 + row * rowHeight;
            boolean hover = mouseX >= x + 10 && mouseX < x + w - 10 && mouseY >= ry && mouseY < ry + rowHeight;
            if (hover) {
                SccGui.rect(x + 9, ry, x + w - 9, ry + rowHeight - 1, SccGui.ROW_HOVER);
            }
            host.drawRecipeCard(recipe, x + 12, ry + 1, w - 24, rowHeight - 2);
        }
    }

    private void sortRecipes(List<LogicRouteInfo.Recipe> recipes) {
        Collections.sort(recipes, new Comparator<LogicRouteInfo.Recipe>() {

            @Override
            public int compare(LogicRouteInfo.Recipe a, LogicRouteInfo.Recipe b) {
                String na = a.output() == null ? ""
                    : a.output()
                        .displayName();
                String nb = b.output() == null ? ""
                    : b.output()
                        .displayName();
                int byName = na.compareToIgnoreCase(nb);
                return byName != 0 ? byName
                    : a.id()
                        .compareTo(b.id());
            }
        });
    }

    private boolean recipeUsesInput(LogicRouteInfo.Recipe recipe, LogicItemKey input) {
        if (recipe == null || input == null) {
            return false;
        }
        List<LogicItemKey> list = recipe.inputs();
        for (LogicItemKey key : list) {
            if (input.equals(key)) {
                return true;
            }
        }
        return false;
    }

    private void drawStep(int top, LogicPlan.RouteEntry entry, int mouseX, int mouseY) {
        buttons.clear();
        int index = sel;
        format(
            StatCollector
                .translateToLocalFormatted("scc.logic.route.step", Integer.valueOf(index + 1), host.entryShort(entry)),
            x + 8,
            top,
            0xFF000000 | LogicEditorRules.ROUTE_RGB);
        buttons.add(new SccButton(StatCollector.translateToLocal("scc.logic.route.choose"), new Runnable() {

            @Override
            public void run() {
                ownView = false;
                requestForCurrent();
                rebuildButtons();
            }
        }).bounds(x + 8, top + 14, 100, 14)
            .selected(!ownView));
        buttons.add(new SccButton(StatCollector.translateToLocal("scc.logic.route.own"), new Runnable() {

            @Override
            public void run() {
                ensureOwn();
                ownView = true;
                rebuildButtons();
            }
        }).bounds(x + 112, top + 14, 100, 14)
            .selected(ownView));
        buttons.add(new SccButton(StatCollector.translateToLocal("scc.logic.route.remove"), new Runnable() {

            @Override
            public void run() {
                removeSelected();
            }
        }).bounds(x + w - 100, top + 14, 92, 14));
        int listTop = top + 34;
        int listBottom = y + h - 16;
        if (ownView) {
            drawOwnDetail(listTop, listBottom, entry, mouseX, mouseY);
            return;
        }
        requestForCurrent();
        LogicItemKey query = entry.item();
        if (query == null && before(index) != null) {
            query = before(index);
        }
        List<LogicRouteInfo.Recipe> cache = query == null ? null : host.recipeCache(query.encode());
        if (waiting) {
            font().drawString(StatCollector.translateToLocal("scc.logic.search"), x + 12, listTop + 2, SccGui.MUTED);
            return;
        }
        if (cache == null || cache.isEmpty()) {
            host.drawWrapped(
                StatCollector.translateToLocal("scc.logic.route.recipe.none"),
                x + 12,
                listTop + 2,
                w - 24,
                3,
                SccGui.MUTED);
            return;
        }
        stepChoices = new ArrayList<LogicRouteInfo.Recipe>(cache);
        sortRecipes(stepChoices);
        int visibleRows = Math.max(1, (listBottom - listTop - 2) / 24);
        stepScroll = Math.max(0, Math.min(stepScroll, Math.max(0, stepChoices.size() - visibleRows)));
        SccGui.inset(x + 8, listTop, w - 16, listBottom - listTop);
        for (int row = 0; row < visibleRows; row++) {
            int rowIndex = stepScroll + row;
            if (rowIndex >= stepChoices.size()) {
                break;
            }
            LogicRouteInfo.Recipe recipe = stepChoices.get(rowIndex);
            int ry = listTop + 2 + row * 24;
            boolean selected = recipe.id()
                .equals(entry.recipeId());
            if (selected) {
                SccGui.rect(x + 9, ry, x + w - 9, ry + 23, StarFx.argb(LogicEditorRules.ROUTE_RGB, 0.24F));
            }
            boolean hover = mouseX >= x + 10 && mouseX < x + w - 10 && mouseY >= ry && mouseY < ry + 24;
            if (hover && !selected) {
                SccGui.rect(x + 9, ry, x + w - 9, ry + 23, SccGui.ROW_HOVER);
            }
            host.drawRecipeCard(recipe, x + 12, ry + 1, w - 24, 22);
        }
    }

    private void drawOwnDetail(int listTop, int listBottom, LogicPlan.RouteEntry entry, int mouseX, int mouseY) {
        int leftW = Math.min(180, (w - 24) / 2);
        format(StatCollector.translateToLocal("scc.logic.route.category"), x + 8, listTop, SccGui.MUTED);
        catSearch.xPosition = x + 8;
        catSearch.yPosition = listTop + 11;
        catSearch.width = leftW - 8;
        SccGui.inset(catSearch.xPosition - 1, catSearch.yPosition - 1, catSearch.width + 2, 14);
        catSearch.drawTextBox();
        List<String> cats = categories();
        int catRows = Math.max(1, (listBottom - (listTop + 30)) / ROW_H);
        SccGui.inset(x + 8, listTop + 28, leftW, listBottom - (listTop + 28));
        catScroll = Math.max(0, Math.min(catScroll, Math.max(0, cats.size() - catRows)));
        for (int row = 0; row < catRows; row++) {
            int index = catScroll + row;
            if (index >= cats.size()) {
                break;
            }
            String category = cats.get(index);
            int ry = listTop + 30 + row * ROW_H;
            boolean hover = mouseX >= x + 10 && mouseX < x + 10 + leftW - 4 && mouseY >= ry && mouseY < ry + ROW_H - 2;
            boolean selected = category.equals(entry.category());
            if (selected) {
                SccGui
                    .rect(x + 9, ry, x + 8 + leftW - 1, ry + ROW_H - 2, StarFx.argb(LogicEditorRules.ROUTE_RGB, 0.25F));
            } else if (hover) {
                SccGui.rect(x + 9, ry, x + 8 + leftW - 1, ry + ROW_H - 2, SccGui.ROW_HOVER);
            }
            SccGui.clippedText(
                font(),
                host.categoryName(category),
                x + 12,
                ry + 6,
                leftW - 12,
                selected ? SccGui.TEXT : SccGui.MUTED);
            if (host.machines()
                .contains(category)) {
                SccGui.clippedText(
                    font(),
                    StatCollector.translateToLocal("scc.logic.route.runs"),
                    x + 12,
                    ry + 14,
                    leftW - 16,
                    SccGui.GOOD);
            }
        }
        int rightX = x + 16 + leftW;
        int rightW = w - 24 - leftW;
        int y0 = listTop;
        LogicRouteInfo.Recipe recipe = known(entry);
        format(StatCollector.translateToLocal("scc.logic.route.inputs"), rightX, y0, SccGui.MUTED);
        int slotY = y0 + 12;
        for (int i = 0; i < LogicPlan.MAX_OWN_INPUTS; i++) {
            int sx = rightX + i * (SLOT + 4);
            if (sx + SLOT > x + w - 8) {
                break;
            }
            SccGui.inset(sx, slotY, SLOT, SLOT);
            if (i < entry.inputs()
                .size()) {
                LogicItemKey input = entry.inputs()
                    .get(i);
                Integer count = i < entry.counts()
                    .size() ? entry.counts()
                        .get(i) : Integer.valueOf(1);
                ItemStack stack = input == null ? null : input.display();
                if (stack != null) {
                    host.drawItemIcon(stack, sx + 1, slotY + 1);
                    host.drawItemCount(count == null ? 1 : count.intValue(), sx + 1, slotY + 1);
                }
            } else if (i == entry.inputs()
                .size()) {
                    font().drawString("+", sx + 6, slotY + 5, SccGui.MUTED);
                }
        }
        int arrowX = Math.min(x + w - 70, rightX + Math.min(LogicPlan.MAX_OWN_INPUTS, 9) * (SLOT + 4) + 2);
        if (arrowX > rightX + 20) {
            SccGui.arrow(arrowX, slotY + 9, 10, SccGui.MUTED);
        }
        int outX = Math.min(x + w - 30, arrowX + 16);
        format(StatCollector.translateToLocal("scc.logic.route.output"), outX, y0, SccGui.MUTED);
        SccGui.inset(outX, slotY, SLOT, SLOT);
        if (entry.item() != null) {
            ItemStack stack = entry.item()
                .display();
            if (stack != null) {
                host.drawItemIcon(stack, outX + 1, slotY + 1);
                host.drawItemCount(entry.count(), outX + 1, slotY + 1);
            }
        }
        host.drawWrapped(
            StatCollector.translateToLocal("scc.logic.route.own.hint"),
            x + 8,
            listBottom - 30,
            w - 16,
            3,
            SccGui.MUTED);
    }

    private void drawOwn(int top, LogicPlan.RouteEntry entry, int mouseX, int mouseY) {
        // Handled from drawStep -> drawOwnDetail; buttons stay built here.
        drawStep(top, entry, mouseX, mouseY);
    }

    private void format(String text, int tx, int ty, int color) {
        SccGui.clippedText(font(), text, tx, ty, Math.max(20, w - 16), color);
    }

    private FontRenderer font() {
        return host.font();
    }

    // ------------------------------------------------------------------
    // Actions
    // ------------------------------------------------------------------

    private void pickStart() {
        host.openPicker(true, new LogicItemPickerScreen.Pick() {

            @Override
            public void picked(LogicItemKey key) {
                setStart(key);
                sel = entries().size();
                ownView = false;
                requestForCurrent();
            }
        });
    }

    private void addOwnStep() {
        final LogicItemKey prev = before(sel);
        host.openPicker(false, new LogicItemPickerScreen.Pick() {

            @Override
            public void picked(LogicItemKey output) {
                if (output == null || !output.isItem()) {
                    return;
                }
                List<LogicPlan.RouteEntry> list = new ArrayList<LogicPlan.RouteEntry>(entries());
                List<LogicItemKey> inputs = new ArrayList<LogicItemKey>();
                List<Integer> counts = new ArrayList<Integer>();
                if (prev != null) {
                    inputs.add(prev);
                    counts.add(Integer.valueOf(1));
                }
                String category = firstCategory();
                if (list.size() < LogicPlan.MAX_ROUTE_ENTRIES) {
                    list.add(new LogicPlan.RouteEntry(output, null, category, 1, inputs, counts));
                    setEntries(list);
                    sel = list.size() - 1;
                    ownView = true;
                    rebuildButtons();
                }
            }
        });
    }

    private void ensureOwn() {
        List<LogicPlan.RouteEntry> list = new ArrayList<LogicPlan.RouteEntry>(entries());
        if (sel < 0 || sel >= list.size()) {
            return;
        }
        LogicPlan.RouteEntry entry = list.get(sel);
        if (entry.own()) {
            return;
        }
        LogicRouteInfo.Recipe recipe = known(entry);
        List<LogicItemKey> inputs = new ArrayList<LogicItemKey>();
        List<Integer> counts = new ArrayList<Integer>();
        int outputCount = entry.item() == null ? 1 : 1;
        String category = firstCategory();
        if (recipe != null) {
            inputs.addAll(recipe.inputs());
            counts.addAll(recipe.counts());
            outputCount = recipe.outputCount();
            if (LogicPlan.ownCategoryAllowed(recipe.category())) {
                category = recipe.category();
            }
        } else if (before(sel) != null) {
            inputs.add(before(sel));
            counts.add(Integer.valueOf(1));
        }
        list.set(sel, new LogicPlan.RouteEntry(entry.item(), null, category, Math.max(1, outputCount), inputs, counts));
        setEntries(list);
    }

    private void removeSelected() {
        List<LogicPlan.RouteEntry> list = new ArrayList<LogicPlan.RouteEntry>(entries());
        if (sel < 0 || sel >= list.size()) {
            return;
        }
        list.remove(sel);
        setEntries(list);
        if (sel >= list.size()) {
            sel = list.size();
        }
        ownView = false;
        requestForCurrent();
        rebuildButtons();
    }

    private void addKnown(LogicRouteInfo.Recipe recipe, LogicItemKey prev) {
        List<LogicPlan.RouteEntry> list = new ArrayList<LogicPlan.RouteEntry>(entries());
        if (list.size() >= LogicPlan.MAX_ROUTE_ENTRIES) {
            return;
        }
        list.add(
            new LogicPlan.RouteEntry(
                recipe.output(),
                recipe.id(),
                null,
                0,
                Collections.<LogicItemKey>emptyList(),
                Collections.<Integer>emptyList()));
        setEntries(list);
        sel = list.size() - 1;
        ownView = false;
        rebuildButtons();
    }

    private void replaceKnown(LogicRouteInfo.Recipe recipe) {
        List<LogicPlan.RouteEntry> list = new ArrayList<LogicPlan.RouteEntry>(entries());
        if (sel < 0 || sel >= list.size()) {
            return;
        }
        list.set(
            sel,
            new LogicPlan.RouteEntry(
                recipe.output(),
                recipe.id(),
                null,
                0,
                Collections.<LogicItemKey>emptyList(),
                Collections.<Integer>emptyList()));
        setEntries(list);
    }

    private void replaceOwn(LogicPlan.RouteEntry entry, LogicItemKey output, String category, int outputCount,
        List<LogicItemKey> inputs, List<Integer> counts) {
        List<LogicPlan.RouteEntry> list = new ArrayList<LogicPlan.RouteEntry>(entries());
        if (sel < 0 || sel >= list.size()) {
            return;
        }
        list.set(
            sel,
            new LogicPlan.RouteEntry(
                output,
                null,
                category,
                clampCount(outputCount),
                new ArrayList<LogicItemKey>(inputs),
                new ArrayList<Integer>(counts)));
        setEntries(list);
    }

    private static int clampCount(int value) {
        return Math.max(1, Math.min(4096, value));
    }

    private int inputSlot(int index, int rowY) {
        int leftW = Math.min(180, (w - 24) / 2);
        int rightX = x + 16 + leftW;
        return rightX + index * (SLOT + 4);
    }

    private int outputSlotX(int rowY) {
        int leftW = Math.min(180, (w - 24) / 2);
        int rightX = x + 16 + leftW;
        int arrowX = Math.min(x + w - 70, rightX + LogicPlan.MAX_OWN_INPUTS * (SLOT + 4) + 2);
        return Math.min(x + w - 30, arrowX + 16);
    }

    // ------------------------------------------------------------------
    // Input events from the host
    // ------------------------------------------------------------------

    public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if (!isOpen()) {
            return false;
        }
        if (SccButton.clicked(topButtons, mouseX, mouseY)) {
            return true;
        }
        if (SccButton.clicked(buttons, mouseX, mouseY)) {
            return true;
        }
        int cy = chainY();
        if (mouseX >= x + 6 && mouseX < x + w - 6 && mouseY >= cy && mouseY < cy + LogicEditorRules.CHAIN_H) {
            int cx = chainX();
            if (mouseY < cy + LogicEditorRules.CHAIN_H) {
                List<LogicPlan.RouteEntry> list = entries();
                if (mouseX >= cx && mouseX < cx + 84) {
                    sel = -1;
                    ownView = false;
                    requestForCurrent();
                    rebuildButtons();
                    return true;
                }
                for (int i = 0; i < list.size(); i++) {
                    int ex = cx + 84 * (1 + 2 * i);
                    if (mouseX >= ex && mouseX < ex + 168) {
                        sel = i;
                        ownView = false;
                        requestForCurrent();
                        rebuildButtons();
                        return true;
                    }
                }
                if (start() != null && list.size() < LogicPlan.MAX_ROUTE_ENTRIES) {
                    int ax = cx + 84 * (1 + 2 * list.size());
                    if (mouseX >= ax && mouseX < ax + 84) {
                        sel = list.size();
                        ownView = false;
                        requestForCurrent();
                        rebuildButtons();
                        return true;
                    }
                }
            }
            return true;
        }
        int detail = detailY();
        List<LogicPlan.RouteEntry> list = entries();
        if (sel == list.size() && sel >= 0) {
            if (search != null && mouseX >= search.xPosition
                && mouseX < search.xPosition + search.width
                && mouseY >= search.yPosition - 1
                && mouseY < search.yPosition + search.height + 2) {
                search.mouseClicked(mouseX, mouseY, button);
                search.setFocused(true);
                return true;
            }
            if (search != null) {
                search.setFocused(false);
            }
            LogicItemKey prev = before(sel);
            if (prev == null || waiting) {
                return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
            }
            int listTop = detail + 32;
            int listBottom = y + h - 16;
            int rowHeight = 24;
            if (mouseX >= x + 10 && mouseX < x + w - 10 && mouseY >= listTop && mouseY < listBottom) {
                int row = (mouseY - listTop - 2) / rowHeight;
                String needle = search == null ? ""
                    : search.getText()
                        .trim()
                        .toLowerCase(Locale.ROOT);
                List<LogicRouteInfo.Recipe> choices = new ArrayList<LogicRouteInfo.Recipe>();
                List<LogicRouteInfo.Recipe> cache = host.recipeCache(prev.encode());
                if (cache != null) {
                    for (LogicRouteInfo.Recipe recipe : cache) {
                        if (!recipeUsesInput(recipe, prev)) {
                            continue;
                        }
                        if (!needle.isEmpty()) {
                            String text = (recipe.id() + " "
                                + recipe.category()
                                + " "
                                + (recipe.output() == null ? ""
                                    : recipe.output()
                                        .displayName())).toLowerCase(Locale.ROOT);
                            if (!text.contains(needle)) {
                                continue;
                            }
                        }
                        choices.add(recipe);
                    }
                }
                sortRecipes(choices);
                int index = listScroll + row;
                if (index >= 0 && index < choices.size()) {
                    addKnown(choices.get(index), prev);
                    if (search != null) {
                        search.setText("");
                        search.setFocused(false);
                    }
                    return true;
                }
            }
            return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        }
        if (sel >= 0 && sel < list.size() && ownView) {
            int listTop = detail + 34;
            int listBottom = y + h - 16;
            LogicPlan.RouteEntry entry = list.get(sel);
            int leftW = Math.min(180, (w - 24) / 2);
            if (mouseX >= x + 8 && mouseX < x + 8 + leftW && mouseY >= listTop + 28 && mouseY < listBottom) {
                List<String> cats = categories();
                int catRows = Math.max(1, (listBottom - (listTop + 30)) / ROW_H);
                int row = (mouseY - (listTop + 30)) / ROW_H;
                int index = catScroll + row;
                if (index >= 0 && index < cats.size() && row < catRows) {
                    replaceOwn(entry, entry.item(), cats.get(index), entry.count(), entry.inputs(), entry.counts());
                    return true;
                }
            }
            if (catSearch != null && mouseX >= catSearch.xPosition
                && mouseX < catSearch.xPosition + catSearch.width
                && mouseY >= catSearch.yPosition - 1
                && mouseY < catSearch.yPosition + catSearch.height + 2) {
                catSearch.mouseClicked(mouseX, mouseY, button);
                catSearch.setFocused(true);
                return true;
            }
            if (catSearch != null) {
                catSearch.setFocused(false);
            }
            int slotY = listTop + 12;
            if (mouseY >= slotY && mouseY < slotY + SLOT) {
                for (int i = 0; i < LogicPlan.MAX_OWN_INPUTS; i++) {
                    int sx = inputSlot(i, slotY);
                    if (mouseX >= sx && mouseX < sx + SLOT) {
                        if (button == 1) {
                            if (i < entry.inputs()
                                .size()) {
                                List<LogicItemKey> inputs = new ArrayList<LogicItemKey>(entry.inputs());
                                List<Integer> counts = new ArrayList<Integer>(entry.counts());
                                inputs.remove(i);
                                if (i < counts.size()) {
                                    counts.remove(i);
                                }
                                replaceOwn(entry, entry.item(), entry.category(), entry.count(), inputs, counts);
                            }
                        } else if (i < entry.inputs()
                            .size()) {
                                pickInput(entry, i);
                            } else if (i == entry.inputs()
                                .size()) {
                                    pickNewInput(entry);
                                }
                        return true;
                    }
                }
                int outX = outputSlotX(slotY);
                if (mouseX >= outX && mouseX < outX + SLOT) {
                    pickOutput(entry);
                    return true;
                }
            }
        }
        if (sel >= 0 && sel < list.size() && !ownView && mouseX >= x + 10 && mouseX < x + w - 10) {
            LogicPlan.RouteEntry entry = list.get(sel);
            int listTop = detail + 34;
            int listBottom = y + h - 16;
            if (mouseY >= listTop + 2 && mouseY < listBottom && mouseY <= listTop + 2 + stepChoices.size() * 24) {
                int row = (mouseY - listTop - 2) / 24;
                int index = stepScroll + row;
                if (index >= 0 && index < stepChoices.size()) {
                    replaceKnown(stepChoices.get(index));
                    return true;
                }
            }
        }
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private void pickInput(final LogicPlan.RouteEntry entry, final int index) {
        host.openPicker(true, new LogicItemPickerScreen.Pick() {

            @Override
            public void picked(LogicItemKey key) {
                List<LogicItemKey> inputs = new ArrayList<LogicItemKey>(entry.inputs());
                List<Integer> counts = new ArrayList<Integer>(entry.counts());
                while (counts.size() < inputs.size()) {
                    counts.add(Integer.valueOf(1));
                }
                if (key == null) {
                    if (index < inputs.size()) {
                        inputs.remove(index);
                        if (index < counts.size()) {
                            counts.remove(index);
                        }
                    }
                } else if (index < inputs.size()) {
                    inputs.set(index, key);
                } else {
                    inputs.add(key);
                    counts.add(Integer.valueOf(1));
                }
                replaceOwn(entry, entry.item(), entry.category(), entry.count(), inputs, counts);
            }
        });
    }

    private void pickNewInput(final LogicPlan.RouteEntry entry) {
        pickInput(
            entry,
            entry.inputs()
                .size());
    }

    private void pickOutput(final LogicPlan.RouteEntry entry) {
        host.openPicker(false, new LogicItemPickerScreen.Pick() {

            @Override
            public void picked(LogicItemKey key) {
                if (key != null) {
                    replaceOwn(entry, key, entry.category(), entry.count(), entry.inputs(), entry.counts());
                }
            }
        });
    }

    public boolean keyTyped(char typedChar, int keyCode) {
        if (!isOpen()) {
            return false;
        }
        if (keyCode == Keyboard.KEY_ESCAPE) {
            host.closeRoute();
            return true;
        }
        if (search != null && search.isFocused()) {
            if (search.textboxKeyTyped(typedChar, keyCode)) {
                listScroll = 0;
                return true;
            }
            if (keyCode == Keyboard.KEY_RETURN) {
                search.setFocused(false);
                return true;
            }
        }
        if (catSearch != null && catSearch.isFocused()) {
            if (catSearch.textboxKeyTyped(typedChar, keyCode)) {
                catScroll = 0;
                return true;
            }
            if (keyCode == Keyboard.KEY_RETURN) {
                catSearch.setFocused(false);
                return true;
            }
        }
        return false;
    }

    public boolean scroll(int mouseX, int mouseY, int wheel) {
        if (!isOpen()) {
            return false;
        }
        int dir = wheel > 0 ? 1 : -1;
        int cy = chainY();
        if (mouseY >= cy && mouseY < cy + LogicEditorRules.CHAIN_H) {
            chainScroll -= dir * 84;
            int max = Math.max(0, chainWidth() - (w - 16));
            chainScroll = Math.max(0, Math.min(max, chainScroll));
            return true;
        }
        List<LogicPlan.RouteEntry> list = entries();
        if (sel >= 0 && sel < list.size() && ownView) {
            LogicPlan.RouteEntry entry = list.get(sel);
            int detail = detailY();
            int listTop = detail + 34;
            int slotY = listTop + 12;
            int step = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT) ? 8 : 1;
            if (mouseY >= slotY && mouseY < slotY + SLOT) {
                for (int i = 0; i < entry.inputs()
                    .size() && i < LogicPlan.MAX_OWN_INPUTS; i++) {
                    int sx = inputSlot(i, slotY);
                    if (mouseX >= sx && mouseX < sx + SLOT) {
                        List<Integer> counts = new ArrayList<Integer>(entry.counts());
                        while (counts.size() <= i) {
                            counts.add(Integer.valueOf(1));
                        }
                        counts.set(i, Integer.valueOf(clampCount(counts.get(i) + dir * step)));
                        replaceOwn(entry, entry.item(), entry.category(), entry.count(), entry.inputs(), counts);
                        return true;
                    }
                }
                int outX = outputSlotX(slotY);
                if (mouseX >= outX && mouseX < outX + SLOT) {
                    replaceOwn(
                        entry,
                        entry.item(),
                        entry.category(),
                        clampCount(entry.count() + dir * step),
                        entry.inputs(),
                        entry.counts());
                    return true;
                }
            }
            int leftW = Math.min(180, (w - 24) / 2);
            if (mouseX >= x + 8 && mouseX < x + 8 + leftW && mouseY >= listTop + 28 && mouseY < y + h - 16) {
                catScroll = Math.max(0, catScroll - dir);
                return true;
            }
            return true;
        }
        if (sel >= 0 && sel < list.size() && !ownView) {
            stepScroll = Math.max(0, stepScroll - dir);
            return true;
        }
        listScroll = Math.max(0, listScroll - dir);
        return true;
    }
}
