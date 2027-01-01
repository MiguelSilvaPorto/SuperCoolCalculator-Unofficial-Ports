/*
 * Part of Super Cool Calculator (Unofficial Port).
 * The SCC Manual window, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/guide/GuideScreen.java: geometry, palette, sidebar, headings, text, tables, recipes,
 * links and pictures. Added for this port are the header search field and opening an item's
 * recipe/usage in NEI with a click. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.guide.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.client.ItemUnderMouse;
import io.github.miguelsilvaporto.sccport.guide.Guide;
import io.github.miguelsilvaporto.sccport.guide.GuideRecipes;
import io.github.miguelsilvaporto.sccport.guide.GuideSearch;
import io.github.miguelsilvaporto.sccport.guide.GuideText;
import io.github.miguelsilvaporto.sccport.guide.GuideViewport;
import io.github.miguelsilvaporto.sccport.terminal.client.SccButton;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.terminal.client.SizedScreen;

@SideOnly(Side.CLIENT)
public final class GuideScreen extends SizedScreen implements ItemUnderMouse {

    private static final int WANT_W = 352;
    private static final int WANT_H = 220;
    private static final int HEADER = 15;
    private static final int SIDE_W = 118;
    private static final int SIDE_ROW = 15;
    private static final int ICON = 18;
    private static final int SEARCH_ROW = 22;
    private static final int SEARCH_MAX = 60;

    private final String initialChapter;
    private final String initialHead;
    private boolean initialApplied;
    private boolean initialHeadApplied;
    private final GuideViewport viewport = new GuideViewport();
    private final List<SccButton> buttons = new ArrayList<SccButton>();
    private final List<GuideHot> hots = new ArrayList<GuideHot>();
    private final List<SearchHot> searchHots = new ArrayList<SearchHot>();
    private int left;
    private int top;
    private int panelW;
    private int panelH;
    private String query = "";
    private boolean searchFocused;
    private ItemStack hoveredItem;
    private boolean searchDirty = true;
    private List<GuideSearch.Doc> searchDocs = Collections.emptyList();
    private String searchLanguage = "";
    private List<GuideSearch.Match> results = Collections.emptyList();
    private int searchX;
    private int searchY;
    private int searchW;
    private int searchH;

    public GuideScreen() {
        this("", "");
    }

    public GuideScreen(String chapter, String head) {
        this.initialChapter = chapter == null ? "" : chapter;
        this.initialHead = head == null ? "" : head;
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    public boolean isSearchFocused() {
        return searchFocused;
    }

    @Override
    public int[] windowBounds() {
        return new int[] { left, top, panelW, panelH };
    }

    @Override
    public void initGui() {
        super.initGui();
        layout();
        buttons.clear();
        SccButton prev = new SccButton("<", new Runnable() {

            @Override
            public void run() {
                go(-1);
            }
        });
        prev.bounds(left + panelW - 46, top + panelH - 17, 18, 13)
            .icon("arrow_left")
            .tipLines(Collections.singletonList(EnumChatFormatting.GRAY + GuideText.tr(Guide.PREV_KEY)));
        buttons.add(prev);
        SccButton next = new SccButton(">", new Runnable() {

            @Override
            public void run() {
                go(1);
            }
        });
        next.bounds(left + panelW - 26, top + panelH - 17, 18, 13)
            .icon("arrow_right")
            .tipLines(Collections.singletonList(EnumChatFormatting.GRAY + GuideText.tr(Guide.NEXT_KEY)));
        buttons.add(next);
        int count = Guide.chapters()
            .size();
        viewport.setChapterCount(count);
        if (!initialApplied) {
            initialApplied = true;
            int index = Guide.chapterIndex(initialChapter);
            if (index >= 0) {
                viewport.select(index);
            } else {
                viewport.select(0);
            }
        }
        updateMetrics();
        if (!initialHeadApplied && !initialHead.isEmpty()) {
            initialHeadApplied = true;
            scrollToHead(initialHead);
        }
    }

    private void layout() {
        panelW = Math.max(0, Math.min(width - 12, WANT_W));
        panelH = Math.max(0, Math.min(height - 12, WANT_H));
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
    }

    private int sideRows() {
        return Math.max(1, (panelH - HEADER - 6) / SIDE_ROW);
    }

    private int contentLeft() {
        return left + SIDE_W + 10;
    }

    private int contentTop() {
        return top + HEADER + 5;
    }

    private int contentWidth() {
        return Math.max(80, panelW - SIDE_W - 24);
    }

    private int contentHeight() {
        return Math.max(1, panelH - HEADER - 26);
    }

    private Guide.Chapter currentChapter() {
        List<Guide.Chapter> chapters = Guide.chapters();
        if (chapters.isEmpty()) {
            return null;
        }
        return chapters.get(Math.max(0, Math.min(chapters.size() - 1, viewport.chapter())));
    }

    // -------------------------------------------------------------------------------------------
    // Drawing
    // -------------------------------------------------------------------------------------------

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        layout();
        updateMetrics();
        SccGui.panel(left, top, panelW, panelH, SccGui.BG);
        SccGui.header(left + 1, top + 1, panelW - 2, 14);
        Guide.Chapter chapter = currentChapter();
        fontRendererObj.drawString(GuideText.tr(Guide.TITLE_KEY), left + 6, top + 4, SccGui.ACCENT);
        drawHeaderSearch(chapter);
        if (chapter != null) {
            String title = GuideText.chapterTitle(chapter);
            int chapterX = left + panelW - 6 - fontRendererObj.getStringWidth(title);
            fontRendererObj.drawString(title, chapterX, top + 4, SccGui.MUTED);
        }
        drawSidebar(mouseX, mouseY);
        SccGui.rect(left + SIDE_W + 5, top + HEADER + 2, left + SIDE_W + 6, top + panelH - 4, SccGui.BORDER);
        ItemStack hovered;
        if (!query.isEmpty()) {
            hovered = drawSearchResults(mouseX, mouseY);
        } else if (chapter != null) {
            hovered = drawChapter(chapter, mouseX, mouseY);
        } else {
            hovered = null;
        }
        drawScrollbar();
        if (chapter != null) {
            String counter = (viewport.chapter() + 1) + " / "
                + Guide.chapters()
                    .size();
            fontRendererObj.drawString(counter, contentLeft(), top + panelH - 14, SccGui.MUTED);
        }
        SccButton.renderAll(buttons, fontRendererObj, mouseX, mouseY);
        hoveredItem = hovered == null ? null : hovered.copy();
        if (hovered != null) {
            List<String> tip = hoveredTooltip(hovered);
            SccGui.tooltip(fontRendererObj, tip, mouseX, mouseY, width, height);
        } else {
            List<String> tip = SccButton.tooltipAt(buttons, mouseX, mouseY);
            if (tip != null && !tip.isEmpty()) {
                SccGui.tooltip(fontRendererObj, tip, mouseX, mouseY, width, height);
            }
        }
        if (!query.isEmpty() && results.isEmpty()) {
            fontRendererObj
                .drawString(GuideText.tr("scc.guide.search.none"), contentLeft(), contentTop() + 4, SccGui.MUTED);
        }
    }

    private void drawHeaderSearch(Guide.Chapter chapter) {
        int titleWidth = chapter == null ? 0 : fontRendererObj.getStringWidth(GuideText.chapterTitle(chapter));
        int titleStart = left + panelW - 6 - titleWidth;
        searchX = left + 78;
        searchY = top + 2;
        searchH = 11;
        searchW = Math.min(110, titleStart - 8 - searchX);
        if (searchW < 44) {
            searchW = 0;
            return;
        }
        SccGui.inset(searchX, searchY, searchW, searchH);
        if (searchFocused) {
            SccGui.rect(searchX, searchY, searchX + searchW, searchY + 1, SccGui.ACCENT);
            SccGui.rect(searchX, searchY + searchH - 1, searchX + searchW, searchY + searchH, SccGui.ACCENT);
            SccGui.rect(searchX, searchY, searchX + 1, searchY + searchH, SccGui.ACCENT);
            SccGui.rect(searchX + searchW - 1, searchY, searchX + searchW, searchY + searchH, SccGui.ACCENT);
        }
        String text = query;
        int color = SccGui.LIGHT_TEXT;
        if (text.isEmpty()) {
            text = GuideText.tr("scc.guide.search.hint");
            color = SccGui.HINT_TEXT;
        } else {
            // Keep the end of a long query visible inside the narrow header field.
            while (fontRendererObj.getStringWidth(text) > searchW - 8 && text.length() > 1) {
                text = text.substring(1);
            }
        }
        fontRendererObj.drawString(text, searchX + 4, searchY + 2, color);
        if (searchFocused && (System.currentTimeMillis() / 500L) % 2L == 0L) {
            int caretX = searchX + 4 + (query.isEmpty() ? 0 : fontRendererObj.getStringWidth(text));
            SccGui.rect(caretX, searchY + 2, caretX + 1, searchY + 9, SccGui.ACCENT);
        }
    }

    private void drawSidebar(int mouseX, int mouseY) {
        List<Guide.Chapter> chapters = Guide.chapters();
        int rows = sideRows();
        int startY = top + HEADER + 3;
        for (int row = 0; row < rows; row++) {
            int index = row + viewport.sideScroll();
            if (index >= chapters.size()) {
                break;
            }
            Guide.Chapter chapter = chapters.get(index);
            int rowY = startY + row * SIDE_ROW;
            boolean selected = index == viewport.chapter();
            boolean hover = mouseX >= left + 3 && mouseX < left + 3 + SIDE_W
                && mouseY >= rowY
                && mouseY < rowY + SIDE_ROW - 1;
            if (selected) {
                SccGui.rect(left + 3, rowY, left + 3 + SIDE_W, rowY + SIDE_ROW - 1, SccGui.ROW_HOVER);
                SccGui.rect(left + 3, rowY, left + 4, rowY + SIDE_ROW - 1, SccGui.ACCENT);
            } else if (hover) {
                SccGui.rect(left + 3, rowY, left + 3 + SIDE_W, rowY + SIDE_ROW - 1, SccGui.ROW_ALT);
            }
            drawItem(selectedIcon(chapter), left + 6, rowY - 1);
            SccGui.fittedText(
                fontRendererObj,
                GuideText.chapterTitle(chapter),
                left + 25,
                rowY + 3,
                92,
                selected ? SccGui.TEXT : SccGui.MUTED);
        }
    }

    private static ItemStack selectedIcon(Guide.Chapter chapter) {
        ItemStack icon = chapter.icon();
        return icon == null ? new ItemStack(io.github.miguelsilvaporto.sccport.guide.GuideIcons.fallback(), 1) : icon;
    }

    @Override
    public ItemStack itemUnderMouse(int mouseX, int mouseY) {
        return hoveredItem == null ? null : hoveredItem.copy();
    }

    private ItemStack drawChapter(Guide.Chapter chapter, int mouseX, int mouseY) {
        int x = contentLeft();
        int topY = contentTop();
        int bottomY = topY + contentHeight();
        List<Guide.Part> parts = chapter.parts();
        int width = contentWidth();
        hots.clear();
        ItemStack hovered = null;
        int[][] columns = tableColumns(parts, width);
        int y = topY - viewport.scroll();
        int[] scissor = beginScissor(x - 2, topY, x + width + 8, bottomY);
        try {
            for (int i = 0; i < parts.size(); i++) {
                Guide.Part part = parts.get(i);
                int height = heightOf(part, width);
                if (y + height >= topY - 24 && y <= bottomY + 24) {
                    ItemStack hot = drawPart(part, i, x, y, width, columns[i], mouseX, mouseY, topY, bottomY);
                    if (hot != null) {
                        hovered = hot;
                    }
                }
                y += height;
            }
        } finally {
            endScissor(scissor);
        }
        return hovered;
    }

    private ItemStack drawSearchResults(int mouseX, int mouseY) {
        int x = contentLeft();
        int topY = contentTop();
        int bottomY = topY + contentHeight();
        int width = contentWidth();
        searchHots.clear();
        int[] scissor = beginScissor(x - 2, topY, x + width + 8, bottomY);
        try {
            int y = topY - viewport.scroll();
            for (int i = 0; i < results.size(); i++) {
                GuideSearch.Match match = results.get(i);
                int rowTop = y + i * SEARCH_ROW;
                if (rowTop + SEARCH_ROW >= topY && rowTop <= bottomY) {
                    boolean hover = mouseX >= x && mouseX < x + width
                        && mouseY >= rowTop
                        && mouseY < rowTop + SEARCH_ROW
                        && mouseY >= topY
                        && mouseY < bottomY;
                    if (hover) {
                        SccGui.rect(x, rowTop, x + width, rowTop + SEARCH_ROW - 1, SccGui.ROW_HOVER);
                    }
                    SccGui.fittedText(fontRendererObj, match.title, x + 2, rowTop + 2, width - 4, SccGui.ACCENT);
                    String line = match.part < 0 ? GuideText.tr("scc.guide.search.chapter") : match.snippet;
                    SccGui.clippedText(fontRendererObj, line, x + 2, rowTop + 11, width - 4, SccGui.TEXT);
                    int y0 = Math.max(rowTop, topY);
                    int y1 = Math.min(rowTop + SEARCH_ROW - 1, bottomY);
                    if (y1 > y0) {
                        searchHots.add(new SearchHot(x, y0, x + width, y1, match));
                    }
                }
            }
        } finally {
            endScissor(scissor);
        }
        return null;
    }

    private ItemStack drawPart(Guide.Part part, int index, int x, int y, int width, int[] columns, int mouseX,
        int mouseY, int contentTopY, int contentBottomY) {
        switch (part.kind()) {
            case HEAD:
                SccGui.fittedText(fontRendererObj, GuideText.tr(part.key()), x, y, width, SccGui.ACCENT);
                SccGui.rect(x, y + 11, x + width, y + 12, SccGui.BORDER);
                break;
            case TEXT:
                drawWrapped(GuideText.tr(part.key()), x, y, width, SccGui.TEXT);
                break;
            case BULLET:
                SccGui.rect(x + 1, y + 3, x + 4, y + 6, SccGui.ACCENT);
                drawWrapped(GuideText.tr(part.key()), x + 8, y, width - 8, SccGui.TEXT);
                break;
            case NOTE: {
                String text = GuideText.tr(part.key());
                int lines = wrappedLines(text, width - 10);
                SccGui.rect(x, y, x + 1, y + lines * 10 + 4, SccGui.WARN);
                SccGui.rect(x + 1, y, x + width, y + lines * 10 + 4, SccGui.ROW_ALT);
                drawWrapped(text, x + 6, y + 2, width - 10, SccGui.MUTED);
                break;
            }
            case ITEM: {
                SccGui.slot(x, y);
                ItemStack icon = part.icon();
                if (icon == null || icon.getItem() == null) {
                    icon = new ItemStack(io.github.miguelsilvaporto.sccport.guide.GuideIcons.fallback(), 1);
                }
                if (icon != null && icon.getItem() != null) {
                    if (icon.stackSize > 1) {
                        SccGui.count(fontRendererObj, x, y, String.valueOf(icon.stackSize), true);
                    }
                    drawItem(icon, x + 1, y + 1);
                }
                String name = GuideText.itemName(icon);
                fontRendererObj.drawString(name, x + 22, y + 1, SccGui.GOOD);
                String desc = GuideText.tr(part.key());
                drawWrapped(desc, x + 22, y + 11, width - 22, SccGui.TEXT);
                Hot hover = hot(icon, x, y, width, mouseX, mouseY, contentTopY, contentBottomY, "");
                if (hover != null) {
                    return hover.stack;
                }
                break;
            }
            case HEADROW:
                drawRow(part, x, y, columns, SccGui.ACCENT, SccGui.ACCENT);
                SccGui.rect(x, y + 10, x + width, y + 11, SccGui.BORDER);
                break;
            case ROW:
                drawRow(part, x, y, columns, SccGui.TEXT, SccGui.MUTED);
                break;
            case GAP:
                break;
            case RECIPE:
                return drawRecipe(part, x, y, width, mouseX, mouseY, contentTopY, contentBottomY);
            case LINK:
                return drawLink(part, x, y, mouseX, mouseY, contentTopY, contentBottomY);
            case IMAGE:
                drawImage(part, x, y, width);
                break;
            default:
                break;
        }
        return null;
    }

    private void drawWrapped(String text, int x, int y, int width, int color) {
        if (text == null || text.isEmpty()) {
            return;
        }
        List<String> lines;
        try {
            lines = fontRendererObj.listFormattedStringToWidth(text, Math.max(8, width));
        } catch (Throwable ignored) {
            lines = Collections.singletonList(text);
        }
        int lineY = y;
        for (String line : lines) {
            fontRendererObj.drawString(line, x, lineY, color);
            lineY += 10;
        }
    }

    private int wrappedLines(String text, int width) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        try {
            List<String> lines = fontRendererObj.listFormattedStringToWidth(text, Math.max(8, width));
            return Math.max(1, lines.size());
        } catch (Throwable ignored) {
            return 1;
        }
    }

    private void drawRow(Guide.Part part, int x, int y, int[] columns, int firstColor, int otherColor) {
        if (columns == null) {
            return;
        }
        List<String> cells = part.cells();
        int cellX = x;
        for (int i = 0; i < cells.size() && i < columns.length; i++) {
            SccGui.clippedText(
                fontRendererObj,
                GuideText.cell(cells.get(i)),
                cellX,
                y,
                columns[i] - 4,
                i == 0 ? firstColor : otherColor);
            cellX += columns[i];
        }
    }

    private void drawImage(Guide.Part part, int x, int y, int width) {
        int imageWidth = imageWidth(part, width);
        int imageHeight = imageHeight(part, width);
        SccGui.rect(x - 1, y - 1, x + imageWidth + 1, y + imageHeight + 1, SccGui.BORDER);
        ResourceLocation texture = new ResourceLocation(SccPort.MODID, part.key());
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LIGHTING_BIT);
        GL11.glPushMatrix();
        try {
            mc.getTextureManager()
                .bindTexture(texture);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glTranslatef(x, y, 0.0F);
            GL11.glScalef(
                imageWidth / (float) Math.max(1, part.imageWidth()),
                imageHeight / (float) Math.max(1, part.imageHeight()),
                1.0F);
            drawTexturedModalRect(0, 0, 0, 0, Math.max(1, part.imageWidth()), Math.max(1, part.imageHeight()));
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private ItemStack drawRecipe(Guide.Part part, int x, int y, int width, int mouseX, int mouseY, int contentTopY,
        int contentBottomY) {
        GuideRecipes.Shown shown = GuideRecipes.of(part.icon());
        if (shown == null) {
            return null;
        }
        ItemStack hovered = null;
        int startX = x + 4;
        int startY = y + 2;
        int resultX;
        int resultY;
        String label;
        if (shown.forge()) {
            for (int slot = 0; slot < 2; slot++) {
                ItemStack hot = recipeSlot(
                    shown.at(slot),
                    startX + slot * 30,
                    startY,
                    width,
                    mouseX,
                    mouseY,
                    contentTopY,
                    contentBottomY);
                if (hot != null) {
                    hovered = hot;
                }
            }
            fontRendererObj.drawString("+", startX + 21, startY + 5, SccGui.MUTED);
            SccGui.arrow(startX + 54, startY + 9, 16, SccGui.MUTED);
            resultX = startX + 76;
            resultY = startY;
            label = GuideText.tr("tile.star_forge.name") + "  " + SccGui.num(shown.energy()) + " FE";
        } else {
            for (int slot = 0; slot < 9; slot++) {
                ItemStack hot = recipeSlot(
                    shown.at(slot),
                    startX + (slot % 3) * 18,
                    startY + (slot / 3) * 18,
                    width,
                    mouseX,
                    mouseY,
                    contentTopY,
                    contentBottomY);
                if (hot != null) {
                    hovered = hot;
                }
            }
            SccGui.arrow(startX + 60, startY + 27, 18, SccGui.MUTED);
            resultX = startX + 84;
            resultY = startY + 18;
            label = GuideText.tr("scc.guide.recipe_table");
        }
        ItemStack resultHot = recipeSlot(
            shown.result(),
            resultX,
            resultY,
            width,
            mouseX,
            mouseY,
            contentTopY,
            contentBottomY);
        if (resultHot != null) {
            hovered = resultHot;
        }
        SccGui.clippedText(fontRendererObj, label, resultX + 24, resultY + 5, x + width - resultX - 24, SccGui.MUTED);
        return hovered;
    }

    private ItemStack recipeSlot(ItemStack stack, int x, int y, int width, int mouseX, int mouseY, int contentTopY,
        int contentBottomY) {
        SccGui.slot(x, y);
        if (stack == null || stack.getItem() == null) {
            return null;
        }
        if (stack.stackSize > 1) {
            SccGui.count(fontRendererObj, x, y, String.valueOf(stack.stackSize), true);
        }
        drawItem(stack, x + 1, y + 1);
        Hot hot = hot(stack, x, y, width, mouseX, mouseY, contentTopY, contentBottomY, "");
        return hot == null ? null : hot.stack;
    }

    private ItemStack drawLink(Guide.Part part, int x, int y, int mouseX, int mouseY, int contentTopY,
        int contentBottomY) {
        String label = "\u00bb " + GuideText.tr("scc.guide.chapter." + part.key());
        int labelWidth = fontRendererObj.getStringWidth(label);
        boolean hover = mouseX >= x && mouseX < x + labelWidth
            && mouseY >= y
            && mouseY < y + 10
            && mouseY >= contentTopY
            && mouseY < contentBottomY;
        fontRendererObj.drawString(label, x, y + 1, hover ? SccGui.TEXT : SccGui.ACCENT);
        if (hover) {
            SccGui.rect(x, y + 10, x + labelWidth, y + 11, SccGui.ACCENT);
        }
        int y0 = Math.max(y, contentTopY);
        int y1 = Math.min(y + 10, contentBottomY);
        if (y1 > y0) {
            hots.add(new GuideHot(x, y0, x + labelWidth, y1, null, part.key()));
        }
        return null;
    }

    private Hot hot(ItemStack stack, int x, int y, int width, int mouseX, int mouseY, int contentTopY,
        int contentBottomY, String chapter) {
        if (stack == null || stack.getItem() == null) {
            return null;
        }
        int y0 = Math.max(y, contentTopY);
        int y1 = Math.min(y + 16, contentBottomY);
        if (y1 <= y0) {
            return null;
        }
        hots.add(new GuideHot(x, y0, x + 18, y1, stack.copy(), chapter));
        if (mouseX >= x && mouseX < x + 18 && mouseY >= y0 && mouseY < y1) {
            return new Hot(stack);
        }
        return null;
    }

    private void drawItem(ItemStack stack, int x, int y) {
        if (stack == null || stack.getItem() == null || fontRendererObj == null) {
            return;
        }
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LIGHTING_BIT);
        try {
            ItemLight.gui();
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            RenderItem render = RenderItem.getInstance();
            render.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x, y);
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopAttrib();
        }
    }

    private void drawScrollbar() {
        int max = viewport.maxScroll();
        if (max <= 0) {
            return;
        }
        int contentTop = contentTop();
        int height = contentHeight();
        int total = Math.max(height + max, 1);
        int thumb = Math.max(12, height * height / total);
        int thumbY = contentTop + (height - thumb) * viewport.scroll() / max;
        int x = left + panelW - 8;
        SccGui.rect(x, contentTop, x + 3, contentTop + height, SccGui.SCROLL_THUMB);
        SccGui.rect(x, thumbY, x + 3, thumbY + thumb, SccGui.BORDER);
        SccGui.rect(x, thumbY, x + 1, thumbY + thumb, SccGui.ACCENT);
    }

    // -------------------------------------------------------------------------------------------
    // Layout sizes matching the original GuideScreen
    // -------------------------------------------------------------------------------------------

    private int heightOf(Guide.Part part, int width) {
        switch (part.kind()) {
            case HEAD:
                return 15;
            case TEXT:
                return wrappedLines(GuideText.tr(part.key()), width) * 10 + 3;
            case BULLET:
                return wrappedLines(GuideText.tr(part.key()), width - 8) * 10 + 2;
            case NOTE:
                return wrappedLines(GuideText.tr(part.key()), width - 10) * 10 + 8;
            case ITEM:
                return Math.max(20, 10 + wrappedLines(GuideText.tr(part.key()), Math.max(8, width - 22)) * 10) + 5;
            case HEADROW:
                return 13;
            case ROW:
                return 11;
            case GAP:
                return 6;
            case RECIPE: {
                GuideRecipes.Shown shown = GuideRecipes.of(part.icon());
                return shown == null ? 0 : shown.forge() ? 24 : 60;
            }
            case LINK:
                return 13;
            case IMAGE:
                return imageHeight(part, width) + 6;
            default:
                return 0;
        }
    }

    private static int imageWidth(Guide.Part part, int width) {
        return Math.max(1, Math.min(width, Math.max(1, part.imageWidth()) * 2));
    }

    private static int imageHeight(Guide.Part part, int width) {
        int sourceWidth = Math.max(1, part.imageWidth());
        int sourceHeight = Math.max(1, part.imageHeight());
        return Math.max(1, imageWidth(part, width) * sourceHeight / sourceWidth);
    }

    private int totalHeight(Guide.Chapter chapter, int width) {
        int total = 0;
        for (Guide.Part part : chapter.parts()) {
            total += heightOf(part, width);
        }
        return total;
    }

    private void updateMetrics() {
        int count = Guide.chapters()
            .size();
        viewport.setChapterCount(count);
        viewport.setSideRows(sideRows());
        if (!query.isEmpty()) {
            if (searchDirty) {
                searchDirty = false;
                String language = Minecraft.getMinecraft().gameSettings.language;
                if (searchDocs.isEmpty() || !language.equals(searchLanguage)) {
                    searchDocs = GuideSearch.documents();
                    searchLanguage = language;
                }
                results = GuideSearch.search(searchDocs, query);
            }
            int total = Math.max(SEARCH_ROW, results.size() * SEARCH_ROW) + 4;
            viewport.setContentHeight(total, contentHeight());
        } else {
            results = Collections.emptyList();
            Guide.Chapter chapter = currentChapter();
            int total = chapter == null ? 0 : totalHeight(chapter, contentWidth());
            viewport.setContentHeight(total, contentHeight());
        }
    }

    private int[][] tableColumns(List<Guide.Part> parts, int width) {
        int[][] result = new int[parts.size()][];
        int i = 0;
        while (i < parts.size()) {
            if (!isRow(parts.get(i))) {
                i++;
                continue;
            }
            int start = i;
            int maxCells = 0;
            while (i < parts.size() && isRow(parts.get(i))) {
                maxCells = Math.max(
                    maxCells,
                    parts.get(i)
                        .cells()
                        .size());
                i++;
            }
            int[] widths = new int[Math.max(1, maxCells)];
            for (int row = start; row < i; row++) {
                List<String> cells = parts.get(row)
                    .cells();
                for (int c = 0; c < cells.size() && c < widths.length; c++) {
                    widths[c] = Math.max(widths[c], fontRendererObj.getStringWidth(GuideText.cell(cells.get(c))) + 8);
                }
            }
            int total = 0;
            for (int cellWidth : widths) {
                total += cellWidth;
            }
            if (total < width && widths.length > 0) {
                int extra = (width - total) / widths.length;
                for (int c = 0; c < widths.length; c++) {
                    widths[c] += extra;
                }
            } else if (total > width && total > 0) {
                for (int c = 0; c < widths.length; c++) {
                    widths[c] = widths[c] * width / total;
                }
            }
            for (int row = start; row < i; row++) {
                result[row] = widths;
            }
        }
        return result;
    }

    private static boolean isRow(Guide.Part part) {
        return part.kind() == Guide.Kind.HEADROW || part.kind() == Guide.Kind.ROW;
    }

    private int[] beginScissor(int x, int y, int x2, int y2) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            return new int[0];
        }
        ScaledResolution resolution = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        int scale = Math.max(1, resolution.getScaleFactor());
        int sx = x * scale;
        int sy = mc.displayHeight - y2 * scale;
        int sw = Math.max(0, (x2 - x) * scale);
        int sh = Math.max(0, (y2 - y) * scale);
        GL11.glPushAttrib(GL11.GL_SCISSOR_BIT | GL11.GL_ENABLE_BIT);
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(sx, sy, sw, sh);
        return new int[] { 1 };
    }

    private void endScissor(int[] marker) {
        if (marker != null && marker.length > 0) {
            GL11.glPopAttrib();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private List<String> hoveredTooltip(ItemStack stack) {
        List<String> lines = new ArrayList<String>();
        try {
            List<?> raw = stack.getTooltip(mc.thePlayer, mc.gameSettings.advancedItemTooltips);
            if (raw != null) {
                for (Object line : raw) {
                    if (line != null) {
                        lines.add(String.valueOf(line));
                    }
                }
            }
        } catch (Throwable ignored) {
            lines.add(GuideText.itemName(stack));
        }
        if (NeiRecipeOpener.available()) {
            lines.add(EnumChatFormatting.GRAY + GuideText.tr("scc.guide.item.recipe_hint"));
            lines.add(EnumChatFormatting.GRAY + GuideText.tr("scc.guide.item.usage_hint"));
        }
        return lines;
    }

    // -------------------------------------------------------------------------------------------
    // Navigation, mouse and keyboard
    // -------------------------------------------------------------------------------------------

    private void go(int delta) {
        viewport.go(delta);
        afterChapterChange();
    }

    private void afterChapterChange() {
        query = "";
        searchFocused = false;
        searchDirty = true;
        viewport.resetScroll();
        updateMetrics();
        viewport.revealChapter();
    }

    private void scrollToHead(String head) {
        Guide.Chapter chapter = currentChapter();
        if (chapter == null || head == null || head.isEmpty()) {
            return;
        }
        int width = contentWidth();
        int offset = 0;
        for (Guide.Part part : chapter.parts()) {
            if (part.kind() == Guide.Kind.HEAD && Guide.matchesHead(part.key(), head)) {
                updateMetrics();
                viewport.scrollTo(offset);
                return;
            }
            offset += heightOf(part, width);
        }
    }

    private void jumpToMatch(GuideSearch.Match match) {
        if (match == null) {
            return;
        }
        query = "";
        searchFocused = false;
        searchDirty = true;
        results = Collections.emptyList();
        viewport.select(match.chapter);
        updateMetrics();
        if (match.part >= 0) {
            Guide.Chapter chapter = currentChapter();
            if (chapter != null) {
                int width = contentWidth();
                List<Integer> tops = new ArrayList<Integer>();
                int offset = 0;
                for (Guide.Part part : chapter.parts()) {
                    tops.add(Integer.valueOf(offset));
                    offset += heightOf(part, width);
                }
                int[] array = new int[tops.size()];
                for (int i = 0; i < array.length; i++) {
                    array[i] = tops.get(i)
                        .intValue();
                }
                viewport.scrollToPart(match.part, array);
                updateMetrics();
            }
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 0 && SccButton.clicked(buttons, mouseX, mouseY)) {
            return;
        }
        if (searchW > 0 && mouseX >= searchX
            && mouseX < searchX + searchW
            && mouseY >= searchY
            && mouseY < searchY + searchH) {
            searchFocused = true;
            if (mouseButton == 1) {
                clearSearch();
            }
            return;
        }
        if (searchFocused) {
            searchFocused = false;
        }
        if (!query.isEmpty()) {
            for (int i = searchHots.size() - 1; i >= 0; i--) {
                SearchHot hot = searchHots.get(i);
                if (hot.over(mouseX, mouseY)) {
                    jumpToMatch(hot.match);
                    return;
                }
            }
        }
        for (int i = hots.size() - 1; i >= 0; i--) {
            GuideHot hot = hots.get(i);
            if (!hot.over(mouseX, mouseY)) {
                continue;
            }
            if (hot.chapter != null && !hot.chapter.isEmpty()) {
                int index = Guide.chapterIndex(hot.chapter);
                if (index >= 0) {
                    query = "";
                    searchFocused = false;
                    searchDirty = true;
                    viewport.select(index);
                    updateMetrics();
                }
                return;
            }
            if (hot.stack != null) {
                if (NeiRecipeOpener.show(hot.stack, mouseButton == 1)) {
                    return;
                }
                return;
            }
        }
        int rows = sideRows();
        int startY = top + HEADER + 3;
        if (mouseX >= left + 3 && mouseX < left + 3 + SIDE_W) {
            for (int row = 0; row < rows; row++) {
                int index = row + viewport.sideScroll();
                if (index >= Guide.chapters()
                    .size()) {
                    break;
                }
                int rowY = startY + row * SIDE_ROW;
                if (mouseY >= rowY && mouseY < rowY + SIDE_ROW - 1) {
                    query = "";
                    searchFocused = false;
                    searchDirty = true;
                    viewport.select(index);
                    updateMetrics();
                    return;
                }
            }
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0 || mc == null) {
            return;
        }
        int mouseX = Mouse.getEventX() * width / Math.max(1, mc.displayWidth);
        int mouseY = height - Mouse.getEventY() * height / Math.max(1, mc.displayHeight) - 1;
        int direction = wheel > 0 ? -1 : 1;
        if (mouseX < left + SIDE_W) {
            viewport.scrollSideBy(direction);
            return;
        }
        if (!query.isEmpty()) {
            viewport.scrollBy(direction * SEARCH_ROW);
        } else {
            viewport.scrollBy(direction * 16);
        }
        updateMetrics();
        if (mouseY < 0) {
            viewport.resetScroll();
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (searchFocused) {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                if (!query.isEmpty()) {
                    clearSearch();
                } else {
                    searchFocused = false;
                }
                return;
            }
            if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
                if (!results.isEmpty()) {
                    jumpToMatch(results.get(0));
                } else {
                    searchFocused = false;
                }
                return;
            }
            if (keyCode == Keyboard.KEY_BACK || keyCode == Keyboard.KEY_DELETE) {
                if (!query.isEmpty()) {
                    query = query.substring(0, query.length() - 1);
                    searchDirty = true;
                    updateMetrics();
                }
                return;
            }
            if ((keyCode == Keyboard.KEY_V) && isCtrlKeyDown()) {
                try {
                    String pasted = getClipboardString();
                    if (pasted != null) {
                        pasted = pasted.replace('\r', ' ')
                            .replace('\n', ' ')
                            .trim();
                        if (pasted.length() > SEARCH_MAX) {
                            pasted = pasted.substring(0, SEARCH_MAX);
                        }
                        if (!pasted.isEmpty()) {
                            query = (query + pasted);
                            if (query.length() > SEARCH_MAX) {
                                query = query.substring(0, SEARCH_MAX);
                            }
                            searchDirty = true;
                            updateMetrics();
                        }
                    }
                } catch (Throwable ignored) {
                    // clipboard unavailable
                }
                return;
            }
            if (typedChar >= 32 && typedChar != 127 && query.length() < SEARCH_MAX) {
                query += typedChar;
                searchDirty = true;
                updateMetrics();
            }
            return;
        }
        switch (keyCode) {
            case Keyboard.KEY_LEFT:
                go(-1);
                return;
            case Keyboard.KEY_RIGHT:
                go(1);
                return;
            case Keyboard.KEY_UP:
                viewport.scrollBy(-16);
                updateMetrics();
                return;
            case Keyboard.KEY_DOWN:
                viewport.scrollBy(16);
                updateMetrics();
                return;
            case Keyboard.KEY_PRIOR:
                viewport.scrollBy(-contentHeight());
                updateMetrics();
                return;
            case Keyboard.KEY_NEXT:
                viewport.scrollBy(contentHeight());
                updateMetrics();
                return;
            default:
                break;
        }
        super.keyTyped(typedChar, keyCode);
    }

    private void clearSearch() {
        query = "";
        searchFocused = false;
        searchDirty = true;
        results = Collections.emptyList();
        viewport.resetScroll();
        updateMetrics();
    }

    private static final class Hot {

        final ItemStack stack;

        Hot(ItemStack stack) {
            this.stack = stack;
        }
    }

    private static final class GuideHot {

        final int x0;
        final int y0;
        final int x1;
        final int y1;
        final ItemStack stack;
        final String chapter;

        GuideHot(int x0, int y0, int x1, int y1, ItemStack stack, String chapter) {
            this.x0 = x0;
            this.y0 = y0;
            this.x1 = x1;
            this.y1 = y1;
            this.stack = stack;
            this.chapter = chapter;
        }

        boolean over(int mouseX, int mouseY) {
            return mouseX >= x0 && mouseX < x1 && mouseY >= y0 && mouseY < y1;
        }
    }

    private static final class SearchHot {

        final int x0;
        final int y0;
        final int x1;
        final int y1;
        final GuideSearch.Match match;

        SearchHot(int x0, int y0, int x1, int y1, GuideSearch.Match match) {
            this.x0 = x0;
            this.y0 = y0;
            this.x1 = x1;
            this.y1 = y1;
            this.match = match;
        }

        boolean over(int mouseX, int mouseY) {
            return mouseX >= x0 && mouseX < x1 && mouseY >= y0 && mouseY < y1;
        }
    }
}
