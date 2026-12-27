/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Screen layout, 1.7.3 colours, number placement, tooltips and texts adapted from
 * Super Cool Calculator 1.7.3 by XxRonaldxX (MIT):
 * client/screen/NetworkTerminalScreen.java, TerminalScreen.java, SccGui.java, SearchBox.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;
import io.github.miguelsilvaporto.sccport.terminal.TerminalClick;
import io.github.miguelsilvaporto.sccport.terminal.TerminalEntry;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;
import io.github.miguelsilvaporto.sccport.terminal.TerminalListAssembler;
import io.github.miguelsilvaporto.sccport.terminal.TerminalListState;
import io.github.miguelsilvaporto.sccport.terminal.TerminalNumbers;
import io.github.miguelsilvaporto.sccport.terminal.TerminalSearch;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalClickMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalDeltaMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalListMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalResyncMessage;

/** Client-only screen of the storage terminal, styled like the original 1.7.3 terminal. */
@SideOnly(Side.CLIENT)
public final class GuiTerminal extends GuiContainer {

    private static final int TITLE_X = 8;
    private static final int TITLE_Y = 4;

    private static final int SEARCH_X = 8;
    private static final int SEARCH_Y = 16;
    private static final int SEARCH_W = 148;
    private static final int SEARCH_H = 15;

    private static final int SORT_X = 158;
    private static final int SORT_Y = 16;
    private static final int SORT_W = 28;
    private static final int SORT_H = 15;

    private static final int GRID_X = 8;
    private static final int GRID_Y = ContainerTerminal.GRID_Y;
    private static final int CELL = 18;
    private static final int GRID_W = ContainerTerminal.GRID_COLUMNS * CELL;
    private static final int GRID_H = ContainerTerminal.GRID_ROWS * CELL;

    private static final int SCROLL_X = GRID_X + GRID_W + 2;
    private static final int SCROLL_Y = GRID_Y;
    private static final int SCROLL_H = GRID_H;

    private static final int INVENTORY_Y = ContainerTerminal.PLAYER_MAIN_Y;
    private static final int HOTBAR_Y = ContainerTerminal.PLAYER_HOTBAR_Y;

    private static final int MAX_QUERY_LENGTH = 64;

    private final int terminalX;
    private final int terminalY;
    private final int terminalZ;
    private final TerminalListAssembler assembler = new TerminalListAssembler();
    private final TerminalListState listState = new TerminalListState();

    private List<TerminalEntry> allEntries = Collections.emptyList();
    private List<TerminalEntry> view = Collections.emptyList();
    private boolean hasNetwork;
    private boolean limitReached;
    private boolean synced;
    private boolean awaitingFull;
    private String query = "";
    private TerminalSearch.SortMode sortMode = TerminalSearch.SortMode.COUNT;
    private int scrollRow;
    private boolean draggingScrollbar;

    public GuiTerminal(EntityPlayer player, int x, int y, int z) {
        super(new ContainerTerminal(player, x, y, z));
        this.terminalX = x;
        this.terminalY = y;
        this.terminalZ = z;
        this.xSize = ContainerTerminal.WINDOW_WIDTH;
        this.ySize = ContainerTerminal.WINDOW_HEIGHT;
    }

    public boolean matchesTerminal(int x, int y, int z) {
        return terminalX == x && terminalY == y && terminalZ == z;
    }

    public void handleListMessage(TerminalListMessage message) {
        if (message == null || !message.isValid()) {
            return;
        }
        TerminalListAssembler.Complete complete = assembler.accept(
            message.getSequence(),
            message.getChunkIndex(),
            message.getChunkCount(),
            message.hasNetwork(),
            message.isLimitReached(),
            message.getData());
        if (complete == null) {
            return;
        }
        try {
            byte[] raw = TerminalItemCodec.decompress(complete.getData());
            Map<ItemKey, Long> decoded = TerminalItemCodec.decode(raw);
            listState.applyFull(complete.getSequence(), decoded);
            hasNetwork = complete.hasNetwork();
            limitReached = complete.isLimitReached();
            synced = true;
            awaitingFull = false;
            rebuildFromState();
        } catch (IllegalArgumentException e) {
            SccPort.LOG.warn("Ignoring invalid terminal item list", e);
        }
    }

    public void handleDeltaMessage(TerminalDeltaMessage message) {
        if (message == null || !message.isValid() || !synced || awaitingFull) {
            return;
        }
        try {
            Map<ItemKey, Long> changes = TerminalItemCodec.decodeDelta(message.getData());
            TerminalListState.ApplyResult result = listState
                .applyDelta(message.getBaseVersion(), message.getVersion(), changes);
            if (result == TerminalListState.ApplyResult.GAP) {
                requestResync();
                return;
            }
            hasNetwork = message.hasNetwork();
            limitReached = message.isLimitReached();
            rebuildFromState();
        } catch (IllegalArgumentException e) {
            SccPort.LOG.warn("Ignoring invalid terminal delta", e);
            requestResync();
        }
    }

    private void requestResync() {
        if (awaitingFull) {
            return;
        }
        awaitingFull = true;
        SccPort.network.sendToServer(new TerminalResyncMessage(terminalX, terminalY, terminalZ));
    }

    private void rebuildFromState() {
        allEntries = TerminalSearch.entries(listState.snapshot());
        recomputeView();
    }

    private void recomputeView() {
        view = TerminalSearch.sort(TerminalSearch.filter(allEntries, query), sortMode);
        int max = maxScrollRow();
        if (scrollRow > max) {
            scrollRow = max;
        }
        if (scrollRow < 0) {
            scrollRow = 0;
        }
    }

    private int maxScrollRow() {
        int rows = (view.size() + ContainerTerminal.GRID_COLUMNS - 1) / ContainerTerminal.GRID_COLUMNS;
        return Math.max(0, rows - ContainerTerminal.GRID_ROWS);
    }

    private TerminalEntry entryAt(int row, int col) {
        int index = (scrollRow + row) * ContainerTerminal.GRID_COLUMNS + col;
        if (index < 0 || index >= view.size()) {
            return null;
        }
        return view.get(index);
    }

    private TerminalEntry getHoveredEntry(int mouseX, int mouseY) {
        int localX = mouseX - guiLeft;
        int localY = mouseY - guiTop;
        if (localX < GRID_X || localX >= GRID_X + GRID_W) {
            return null;
        }
        if (localY < GRID_Y || localY >= GRID_Y + GRID_H) {
            return null;
        }
        int col = (localX - GRID_X) / CELL;
        int row = (localY - GRID_Y) / CELL;
        return entryAt(row, col);
    }

    private Slot findPlayerSlot(int mouseX, int mouseY) {
        for (int i = 0; i < inventorySlots.inventorySlots.size(); i++) {
            Slot slot = (Slot) inventorySlots.inventorySlots.get(i);
            int x = guiLeft + slot.xDisplayPosition;
            int y = guiTop + slot.yDisplayPosition;
            if (mouseX >= x - 1 && mouseX < x + 17 && mouseY >= y - 1 && mouseY < y + 17) {
                return slot;
            }
        }
        return null;
    }

    private static boolean isInside(int x, int y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    @Override
    public void handleMouseInput() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            int mouseX = Mouse.getEventX() * this.width / this.mc.displayWidth;
            int mouseY = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
            if (mouseX >= guiLeft && mouseX < guiLeft + xSize && mouseY >= guiTop && mouseY < guiTop + ySize) {
                scrollBy(wheel > 0 ? -1 : 1);
            }
        }
        super.handleMouseInput();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton != 0 && mouseButton != 1) {
            return;
        }
        int localX = mouseX - guiLeft;
        int localY = mouseY - guiTop;
        if (isInside(localX, localY, SEARCH_X, SEARCH_Y, SEARCH_W, SEARCH_H)) {
            if (mouseButton == 1 && !query.isEmpty()) {
                query = "";
                scrollRow = 0;
                recomputeView();
            }
            return;
        }
        if (isInside(localX, localY, SORT_X, SORT_Y, SORT_W, SORT_H)) {
            if (mouseButton == 0) {
                sortMode = sortMode.next();
                scrollRow = 0;
                recomputeView();
                mc.getSoundHandler()
                    .playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
            }
            return;
        }
        if (mouseButton == 0 && SccGui.onScrollbar(localX, localY, SCROLL_X, SCROLL_Y, SCROLL_H)) {
            draggingScrollbar = true;
            scrollToMouse(mouseY);
            return;
        }
        if (isInside(localX, localY, GRID_X, GRID_Y, GRID_W, GRID_H)) {
            int col = (localX - GRID_X) / CELL;
            int row = (localY - GRID_Y) / CELL;
            TerminalEntry entry = entryAt(row, col);
            ItemStack target = entry == null ? null
                : entry.getKey()
                    .toStack(1);
            SccPort.network.sendToServer(
                new TerminalClickMessage(
                    terminalX,
                    terminalY,
                    terminalZ,
                    TerminalClick.AREA_STORAGE,
                    mouseButton,
                    GuiScreen.isShiftKeyDown(),
                    -1,
                    target));
            return;
        }
        Slot slot = findPlayerSlot(mouseX, mouseY);
        if (slot != null) {
            if (GuiScreen.isShiftKeyDown()) {
                SccPort.network.sendToServer(
                    new TerminalClickMessage(
                        terminalX,
                        terminalY,
                        terminalZ,
                        TerminalClick.AREA_PLAYER,
                        mouseButton,
                        true,
                        slot.getSlotIndex(),
                        null));
                return;
            }
            super.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }
        boolean outside = mouseX < guiLeft || mouseY < guiTop || mouseX >= guiLeft + xSize || mouseY >= guiTop + ySize;
        if (outside && mc.thePlayer.inventory.getItemStack() != null) {
            super.mouseClicked(mouseX, mouseY, mouseButton);
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        if (draggingScrollbar) {
            scrollToMouse(mouseY);
            return;
        }
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int state) {
        if (draggingScrollbar) {
            if (state != -1) {
                draggingScrollbar = false;
            }
            return;
        }
        super.mouseMovedOrUp(mouseX, mouseY, state);
    }

    private void scrollBy(int delta) {
        int max = maxScrollRow();
        int next = scrollRow + delta;
        if (next < 0) {
            next = 0;
        }
        if (next > max) {
            next = max;
        }
        scrollRow = next;
    }

    private void scrollToMouse(int mouseY) {
        scrollRow = SccGui.scrollFromMouse(
            mouseY,
            guiTop + SCROLL_Y,
            SCROLL_H,
            view.size(),
            ContainerTerminal.GRID_COLUMNS,
            ContainerTerminal.GRID_ROWS);
        int max = maxScrollRow();
        if (scrollRow > max) {
            scrollRow = max;
        }
        if (scrollRow < 0) {
            scrollRow = 0;
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            mc.thePlayer.closeScreen();
            return;
        }
        if (keyCode == Keyboard.KEY_BACK) {
            if (!query.isEmpty()) {
                query = query.substring(0, query.length() - 1);
                scrollRow = 0;
                recomputeView();
            }
            return;
        }
        if (keyCode == Keyboard.KEY_DELETE) {
            return;
        }
        if (typedChar >= 32 && typedChar != 127) {
            if (query.length() < MAX_QUERY_LENGTH) {
                query = query + typedChar;
                scrollRow = 0;
                recomputeView();
            }
            return;
        }
        // Deliberately do not call super: the inventory key (E) must type into the search box.
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        super.drawScreen(mouseX, mouseY, partialTicks);
        TerminalEntry hovered = synced && hasNetwork ? getHoveredEntry(mouseX, mouseY) : null;
        if (hovered != null) {
            drawHoveringText(itemTooltip(hovered), mouseX, mouseY, fontRendererObj);
            return;
        }
        int localX = mouseX - guiLeft;
        int localY = mouseY - guiTop;
        if (isInside(localX, localY, SEARCH_X, SEARCH_Y, SEARCH_W, SEARCH_H)) {
            List<String> lines = new ArrayList<String>();
            lines.add(EnumChatFormatting.AQUA + I18n.format("gui.scc_unofficial.terminal.search.tip"));
            lines.add(EnumChatFormatting.GRAY + I18n.format("gui.scc_unofficial.terminal.search.tip1"));
            lines.add(EnumChatFormatting.GRAY + I18n.format("gui.scc_unofficial.terminal.search.tip2"));
            lines.add(EnumChatFormatting.GRAY + I18n.format("gui.scc_unofficial.terminal.search.tip7"));
            drawHoveringText(lines, mouseX, mouseY, fontRendererObj);
            return;
        }
        if (isInside(localX, localY, SORT_X, SORT_Y, SORT_W, SORT_H)) {
            List<String> lines = new ArrayList<String>();
            lines.add(EnumChatFormatting.WHITE + I18n.format("gui.scc_unofficial.terminal.sort.label"));
            lines.add(EnumChatFormatting.AQUA + I18n.format(sortLabelKey()));
            lines.add(EnumChatFormatting.GRAY + I18n.format("gui.scc_unofficial.terminal.sort.tip"));
            drawHoveringText(lines, mouseX, mouseY, fontRendererObj);
        }
    }

    private String sortLabelKey() {
        return "gui.scc_unofficial.terminal.sort." + sortMode.key();
    }

    private List<String> itemTooltip(TerminalEntry entry) {
        ItemStack stack = entry.getIcon();
        List<String> lines = new ArrayList<String>();
        try {
            lines.addAll(stack.getTooltip(mc.thePlayer, mc.gameSettings.advancedItemTooltips));
        } catch (RuntimeException e) {
            lines.add(stack.getDisplayName());
        }
        if (lines.isEmpty()) {
            lines.add(stack.getDisplayName());
        } else {
            lines.set(0, stack.getRarity().rarityColor + lines.get(0));
        }
        String stacks = TerminalNumbers.stacks(entry.getCount(), stack.getMaxStackSize());
        String count = TerminalNumbers.grouped(entry.getCount()) + (stacks.isEmpty() ? "" : "  (" + stacks + ")");
        lines.add(1, EnumChatFormatting.GRAY + I18n.format("gui.scc_unofficial.terminal.stock.total", count));
        lines.add(EnumChatFormatting.DARK_GRAY + I18n.format("gui.scc_unofficial.terminal.take.hint"));
        lines.add(EnumChatFormatting.DARK_GRAY + I18n.format("gui.scc_unofficial.terminal.take.hint2"));
        return lines;
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        int left = guiLeft;
        int top = guiTop;
        SccGui.panel(left, top, xSize, ySize, SccGui.BG);
        SccGui.header(left + 1, top + 1, xSize - 2, 14);
        SccGui.frame(left, top, xSize, ySize, SccGui.ACCENT & 0xFFFFFF);

        SccGui.well(left + GRID_X, top + GRID_Y, ContainerTerminal.GRID_COLUMNS, ContainerTerminal.GRID_ROWS);
        SccGui.slotGridLight(left + GRID_X, top + GRID_Y, ContainerTerminal.GRID_COLUMNS, ContainerTerminal.GRID_ROWS);

        int inventoryLeft = left + GRID_X;
        int inventoryTop = top + INVENTORY_Y;
        SccGui.well(inventoryLeft - 1, inventoryTop - 1, 9, 3);
        SccGui.slotsAround(inventoryLeft, inventoryTop, 9, 3);
        SccGui.well(inventoryLeft - 1, top + HOTBAR_Y - 1, 9, 1);
        SccGui.slotsAround(inventoryLeft, top + HOTBAR_Y, 9, 1);
        SccGui.section(left + 7, top + INVENTORY_Y - 9, left + xSize - 7, SccGui.ACCENT & 0xFFFFFF);

        int searchX = left + SEARCH_X;
        int searchY = top + SEARCH_Y;
        SccGui.lightInset(searchX, searchY, SEARCH_W, SEARCH_H);
        SccGui.outline(searchX, searchY, SEARCH_W, SEARCH_H, SccGui.ACCENT);

        int sortX = left + SORT_X;
        int sortY = top + SORT_Y;
        boolean sortHover = isInside(mouseX - left, mouseY - top, SORT_X, SORT_Y, SORT_W, SORT_H);
        SccGui.raised(
            sortX,
            sortY,
            SORT_W,
            SORT_H,
            sortHover ? SccGui.BTN_HOVER_TOP : SccGui.BTN_TOP,
            sortHover ? SccGui.BTN_HOVER_BOT : SccGui.BTN_BOT,
            sortHover ? SccGui.ACCENT : SccGui.BORDER);

        TerminalEntry hovered = synced && hasNetwork ? getHoveredEntry(mouseX, mouseY) : null;
        if (hovered != null) {
            int hoveredIndex = view.indexOf(hovered);
            if (hoveredIndex >= 0) {
                int col = hoveredIndex % ContainerTerminal.GRID_COLUMNS;
                int row = hoveredIndex / ContainerTerminal.GRID_COLUMNS - scrollRow;
                int slotX = left + GRID_X + col * CELL;
                int slotY = top + GRID_Y + row * CELL;
                SccGui.rect(slotX + 1, slotY + 1, slotX + 17, slotY + 17, SccGui.GRID_HOVER);
            }
        }
    }

    private void drawPlateText(String text, int centerX, int centerY, int color) {
        if (text == null || text.isEmpty()) {
            return;
        }
        int width = fontRendererObj.getStringWidth(text);
        SccGui.rect(centerX - width / 2 - 4, centerY - 4, centerX + width / 2 + 4, centerY + 10, SccGui.PLATE_BG);
        SccGui.outline(centerX - width / 2 - 4, centerY - 4, width + 8, 14, SccGui.BORDER);
        fontRendererObj.drawString(text, centerX - width / 2, centerY, color);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        SccGui.clippedText(
            fontRendererObj,
            I18n.format("gui.scc_unofficial.terminal.title"),
            TITLE_X,
            TITLE_Y,
            xSize - TITLE_X * 2,
            SccGui.ACCENT);

        int searchTextX = SEARCH_X + 4;
        int searchTextY = SEARCH_Y + (SEARCH_H - 8) / 2;
        int searchTextW = SEARCH_W - 8;
        String visibleQuery = query;
        while (visibleQuery.length() > 0 && fontRendererObj.getStringWidth(visibleQuery) > searchTextW) {
            visibleQuery = visibleQuery.substring(1);
        }
        if (query.isEmpty()) {
            fontRendererObj.drawString(
                fontRendererObj.trimStringToWidth(I18n.format("gui.scc_unofficial.terminal.search"), searchTextW),
                searchTextX,
                searchTextY,
                SccGui.HINT_TEXT);
        } else {
            fontRendererObj.drawString(visibleQuery, searchTextX, searchTextY, SccGui.LIGHT_TEXT);
        }
        if ((System.currentTimeMillis() / 500L) % 2L == 0L) {
            int caretX = searchTextX + (query.isEmpty() ? 0 : fontRendererObj.getStringWidth(visibleQuery));
            SccGui.rect(caretX, searchTextY - 1, caretX + 1, searchTextY + 9, SccGui.LIGHT_TEXT);
        }

        String sortLabel = sortMode.shortLabel();
        int sortTextX = SORT_X + (SORT_W - fontRendererObj.getStringWidth(sortLabel)) / 2;
        int sortTextY = SORT_Y + (SORT_H - 8) / 2;
        fontRendererObj.drawStringWithShadow(sortLabel, sortTextX, sortTextY, SccGui.TEXT);

        int gridCenter = GRID_X + GRID_W / 2;
        if (synced && !hasNetwork) {
            drawPlateText(
                I18n.format("gui.scc_unofficial.terminal.nonetwork"),
                gridCenter,
                GRID_Y + GRID_H / 2 - 5,
                SccGui.MUTED);
        } else if (synced && hasNetwork && view.isEmpty()) {
            String message = query.trim()
                .isEmpty() ? I18n.format("gui.scc_unofficial.terminal.empty.storage")
                    : I18n.format("gui.scc_unofficial.terminal.empty.search");
            drawPlateText(message, gridCenter, GRID_Y + GRID_H / 2 - 5, SccGui.MUTED);
        }
        if (synced && limitReached) {
            String line1 = I18n.format("gui.scc_unofficial.terminal.limit.line1");
            String line2 = I18n.format("gui.scc_unofficial.terminal.limit.line2");
            int width = Math.max(fontRendererObj.getStringWidth(line1), fontRendererObj.getStringWidth(line2));
            int top = GRID_Y + GRID_H - 26;
            SccGui.rect(gridCenter - width / 2 - 4, top - 4, gridCenter + width / 2 + 4, top + 16, SccGui.PLATE_BG);
            SccGui.outline(gridCenter - width / 2 - 4, top - 4, width + 8, 20, SccGui.BORDER);
            fontRendererObj.drawString(line1, gridCenter - fontRendererObj.getStringWidth(line1) / 2, top, SccGui.WARN);
            fontRendererObj
                .drawString(line2, gridCenter - fontRendererObj.getStringWidth(line2) / 2, top + 10, SccGui.WARN);
        }

        if (synced && hasNetwork && !view.isEmpty()) {
            RenderHelper.enableGUIStandardItemLighting();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
            for (int i = 0; i < ContainerTerminal.VISIBLE_SLOTS; i++) {
                int index = scrollRow * ContainerTerminal.GRID_COLUMNS + i;
                if (index >= view.size()) {
                    break;
                }
                TerminalEntry entry = view.get(index);
                int col = i % ContainerTerminal.GRID_COLUMNS;
                int row = i / ContainerTerminal.GRID_COLUMNS;
                int x = GRID_X + col * CELL + 1;
                int y = GRID_Y + row * CELL + 1;
                this.zLevel = 200.0F;
                itemRender.zLevel = 200.0F;
                itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), entry.getIcon(), x, y);
                this.zLevel = 0.0F;
                itemRender.zLevel = 0.0F;
            }
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            RenderHelper.disableStandardItemLighting();
            // Items are drawn with depth: without this the counts end up behind them.
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            for (int i = 0; i < ContainerTerminal.VISIBLE_SLOTS; i++) {
                int index = scrollRow * ContainerTerminal.GRID_COLUMNS + i;
                if (index >= view.size()) {
                    break;
                }
                TerminalEntry entry = view.get(index);
                int col = i % ContainerTerminal.GRID_COLUMNS;
                int row = i / ContainerTerminal.GRID_COLUMNS;
                int x = GRID_X + col * CELL;
                int y = GRID_Y + row * CELL;
                if (entry.getCount() > 1L) {
                    SccGui.count(fontRendererObj, x, y, TerminalNumbers.shortNumber(entry.getCount()), true);
                }
            }
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
        SccGui.verticalScrollbar(
            SCROLL_X,
            SCROLL_Y,
            SCROLL_H,
            view.size(),
            ContainerTerminal.GRID_COLUMNS,
            ContainerTerminal.GRID_ROWS,
            scrollRow);
    }
}
