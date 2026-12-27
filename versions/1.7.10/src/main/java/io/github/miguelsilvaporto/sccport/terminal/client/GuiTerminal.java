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
import io.github.miguelsilvaporto.sccport.terminal.ItemCountText;
import io.github.miguelsilvaporto.sccport.terminal.TerminalClick;
import io.github.miguelsilvaporto.sccport.terminal.TerminalEntry;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;
import io.github.miguelsilvaporto.sccport.terminal.TerminalListAssembler;
import io.github.miguelsilvaporto.sccport.terminal.TerminalSearch;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalClickMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalListMessage;

/** Client-only screen of the storage terminal. */
@SideOnly(Side.CLIENT)
public final class GuiTerminal extends GuiContainer {

    private static final int GRID_X = 7;
    private static final int GRID_Y = 25;
    private static final int CELL = 18;
    private static final int ITEM_GRID_X = GRID_X + 1;
    private static final int ITEM_GRID_Y = GRID_Y + 1;

    private static final int SEARCH_X = 8;
    private static final int SEARCH_Y = 6;
    private static final int SEARCH_W = 106;
    private static final int SEARCH_H = 16;

    private static final int SORT_X = 118;
    private static final int SORT_Y = 6;
    private static final int SORT_W = 50;
    private static final int SORT_H = 16;

    private static final int SCROLL_X = 170;
    private static final int SCROLL_Y = GRID_Y;
    private static final int SCROLL_W = 5;
    private static final int SCROLL_H = ContainerTerminal.GRID_ROWS * CELL;

    private static final int MAX_QUERY_LENGTH = 64;

    private final int terminalX;
    private final int terminalY;
    private final int terminalZ;
    private final TerminalListAssembler assembler = new TerminalListAssembler();

    private List<TerminalEntry> allEntries = Collections.emptyList();
    private List<TerminalEntry> view = Collections.emptyList();
    private boolean hasNetwork;
    private boolean limitReached;
    private boolean synced;
    private String query = "";
    private TerminalSearch.SortMode sortMode = TerminalSearch.SortMode.COUNT;
    private int scrollRow;
    private boolean draggingScrollbar;

    public GuiTerminal(EntityPlayer player, int x, int y, int z) {
        super(new ContainerTerminal(player, x, y, z));
        this.terminalX = x;
        this.terminalY = y;
        this.terminalZ = z;
        this.xSize = 176;
        this.ySize = 212;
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
            Map<ItemKey, Long> decoded = TerminalItemCodec.decode(complete.getData());
            allEntries = TerminalSearch.entries(decoded);
            hasNetwork = complete.hasNetwork();
            limitReached = complete.isLimitReached();
            synced = true;
            recomputeView();
        } catch (IllegalArgumentException e) {
            SccPort.LOG.warn("Ignoring invalid terminal item list", e);
        }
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
        if (localX < GRID_X || localX >= GRID_X + ContainerTerminal.GRID_COLUMNS * CELL) {
            return null;
        }
        if (localY < GRID_Y || localY >= GRID_Y + ContainerTerminal.GRID_ROWS * CELL) {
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
            return;
        }
        if (isInside(localX, localY, SORT_X, SORT_Y, SORT_W, SORT_H)) {
            if (mouseButton == 0) {
                sortMode = sortMode == TerminalSearch.SortMode.COUNT ? TerminalSearch.SortMode.NAME
                    : TerminalSearch.SortMode.COUNT;
                scrollRow = 0;
                recomputeView();
                mc.getSoundHandler()
                    .playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
            }
            return;
        }
        if (isInside(localX, localY, SCROLL_X, SCROLL_Y, SCROLL_W, SCROLL_H)) {
            draggingScrollbar = true;
            scrollToMouse(mouseY);
            return;
        }
        if (isInside(
            localX,
            localY,
            GRID_X,
            GRID_Y,
            ContainerTerminal.GRID_COLUMNS * CELL,
            ContainerTerminal.GRID_ROWS * CELL)) {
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
        int max = maxScrollRow();
        if (max <= 0) {
            scrollRow = 0;
            return;
        }
        int thumbHeight = thumbHeight();
        int range = SCROLL_H - thumbHeight;
        if (range <= 0) {
            scrollRow = 0;
            return;
        }
        int localY = mouseY - guiTop - SCROLL_Y;
        int position = localY - thumbHeight / 2;
        if (position < 0) {
            position = 0;
        }
        if (position > range) {
            position = range;
        }
        scrollRow = (int) Math.round((double) position * max / range);
        if (scrollRow < 0) {
            scrollRow = 0;
        }
        if (scrollRow > max) {
            scrollRow = max;
        }
    }

    private int thumbHeight() {
        int rows = (view.size() + ContainerTerminal.GRID_COLUMNS - 1) / ContainerTerminal.GRID_COLUMNS;
        if (rows <= ContainerTerminal.GRID_ROWS) {
            return SCROLL_H;
        }
        int height = SCROLL_H * ContainerTerminal.GRID_ROWS / rows;
        return Math.max(16, height);
    }

    private int thumbOffset() {
        int max = maxScrollRow();
        if (max <= 0) {
            return 0;
        }
        return (int) Math.round((double) (SCROLL_H - thumbHeight()) * scrollRow / max);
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
        if (!synced || !hasNetwork) {
            return;
        }
        TerminalEntry hovered = getHoveredEntry(mouseX, mouseY);
        if (hovered == null) {
            return;
        }
        ItemStack stack = hovered.getIcon();
        List<String> lines = new ArrayList<String>();
        lines.add(stack.getRarity().rarityColor + stack.getDisplayName());
        lines.add(
            EnumChatFormatting.GRAY
                + I18n.format("gui.scc_unofficial.terminal.tooltip.count", Long.toString(hovered.getCount())));
        drawHoveringText(lines, mouseX, mouseY, fontRendererObj);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        int left = guiLeft;
        int top = guiTop;
        drawRect(left, top, left + xSize, top + ySize, 0xFFC6C6C6);
        drawRect(left, top, left + xSize, top + 1, 0xFFFFFFFF);
        drawRect(left, top, left + 1, top + ySize, 0xFFFFFFFF);
        drawRect(left, top + ySize - 1, left + xSize, top + ySize, 0xFF555555);
        drawRect(left + xSize - 1, top, left + xSize, top + ySize, 0xFF555555);
        drawRect(left + 1, top + 1, left + xSize - 1, top + 2, 0xFFFFFFFF);
        drawRect(left + xSize - 2, top + 1, left + xSize - 1, top + ySize - 1, 0xFF8B8B8B);
        drawRect(left + 1, top + ySize - 2, left + xSize - 1, top + ySize - 1, 0xFF8B8B8B);

        int searchX = left + SEARCH_X;
        int searchY = top + SEARCH_Y;
        drawRect(searchX - 1, searchY - 1, searchX + SEARCH_W + 1, searchY + SEARCH_H + 1, 0xFF373737);
        drawRect(searchX, searchY, searchX + SEARCH_W, searchY + SEARCH_H, 0xFF1E1E1E);
        drawRect(searchX + 1, searchY + 1, searchX + SEARCH_W - 1, searchY + 2, 0xFF000000);

        int sortX = left + SORT_X;
        int sortY = top + SORT_Y;
        drawRect(sortX - 1, sortY - 1, sortX + SORT_W + 1, sortY + SORT_H + 1, 0xFF373737);
        drawRect(sortX, sortY, sortX + SORT_W, sortY + SORT_H, 0xFFB8B8B8);
        drawRect(sortX + 1, sortY + 1, sortX + SORT_W - 1, sortY + 2, 0xFFFFFFFF);
        drawRect(sortX + 1, sortY + 1, sortX + 2, sortY + SORT_H - 1, 0xFFFFFFFF);
        drawRect(sortX + 1, sortY + SORT_H - 2, sortX + SORT_W - 1, sortY + SORT_H - 1, 0xFF555555);
        drawRect(sortX + SORT_W - 2, sortY + 1, sortX + SORT_W - 1, sortY + SORT_H - 1, 0xFF555555);

        for (int row = 0; row < ContainerTerminal.GRID_ROWS; row++) {
            for (int col = 0; col < ContainerTerminal.GRID_COLUMNS; col++) {
                drawSlotBackground(left + GRID_X + col * CELL, top + GRID_Y + row * CELL);
            }
        }
        for (int i = 0; i < inventorySlots.inventorySlots.size(); i++) {
            Slot slot = (Slot) inventorySlots.inventorySlots.get(i);
            drawSlotBackground(left + slot.xDisplayPosition - 1, top + slot.yDisplayPosition - 1);
        }

        int scrollX = left + SCROLL_X;
        int scrollY = top + SCROLL_Y;
        drawRect(scrollX, scrollY, scrollX + SCROLL_W, scrollY + SCROLL_H, 0xFF373737);
        drawRect(scrollX + 1, scrollY + 1, scrollX + SCROLL_W - 1, scrollY + SCROLL_H - 1, 0xFF777777);
        int thumbY = scrollY + thumbOffset();
        int thumbH = thumbHeight();
        drawRect(scrollX + 1, thumbY, scrollX + SCROLL_W - 1, thumbY + thumbH, 0xFFDDDDDD);
        drawRect(scrollX + 1, thumbY, scrollX + SCROLL_W - 1, thumbY + 1, 0xFFFFFFFF);
        drawRect(scrollX + 1, thumbY + thumbH - 1, scrollX + SCROLL_W - 1, thumbY + thumbH, 0xFF555555);
    }

    private void drawSlotBackground(int x, int y) {
        drawRect(x, y, x + 18, y + 18, 0xFF373737);
        drawRect(x + 1, y + 1, x + 17, y + 17, 0xFF8B8B8B);
        drawRect(x + 1, y + 1, x + 17, y + 2, 0xFF373737);
        drawRect(x + 1, y + 1, x + 2, y + 17, 0xFF373737);
        drawRect(x + 1, y + 16, x + 17, y + 17, 0xFFFFFFFF);
        drawRect(x + 16, y + 1, x + 17, y + 17, 0xFFFFFFFF);
        drawRect(x + 2, y + 2, x + 16, y + 16, 0xFF8B8B8B);
    }

    private void drawCenteredLocal(String text, int centerX, int y, int color) {
        fontRendererObj.drawString(text, centerX - fontRendererObj.getStringWidth(text) / 2, y, color);
    }

    private void drawScaledCenteredLocal(String text, int centerX, int y, float scale, int color) {
        int width = fontRendererObj.getStringWidth(text);
        GL11.glPushMatrix();
        GL11.glTranslatef((float) centerX, (float) y, 0.0F);
        GL11.glScalef(scale, scale, 1.0F);
        fontRendererObj.drawString(text, -width / 2, 0, color);
        GL11.glPopMatrix();
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        String visibleQuery = query;
        while (visibleQuery.length() > 0 && fontRendererObj.getStringWidth(visibleQuery) > SEARCH_W - 8) {
            visibleQuery = visibleQuery.substring(1);
        }
        int searchTextX = SEARCH_X + 4;
        int searchTextY = SEARCH_Y + 4;
        if (query.isEmpty()) {
            fontRendererObj
                .drawString(I18n.format("gui.scc_unofficial.terminal.search"), searchTextX, searchTextY, 0x808080);
        } else {
            fontRendererObj.drawString(visibleQuery, searchTextX, searchTextY, 0xE6E6E6);
        }
        if ((System.currentTimeMillis() / 500L) % 2L == 0L) {
            int caretX = searchTextX + (query.isEmpty() ? 0 : fontRendererObj.getStringWidth(visibleQuery));
            drawRect(caretX, searchTextY - 1, caretX + 1, searchTextY + fontRendererObj.FONT_HEIGHT, 0xFFFFFFFF);
        }

        String sortLabel = I18n.format(
            sortMode == TerminalSearch.SortMode.COUNT ? "gui.scc_unofficial.terminal.sort.count"
                : "gui.scc_unofficial.terminal.sort.name");
        fontRendererObj.drawString(
            sortLabel,
            SORT_X + (SORT_W - fontRendererObj.getStringWidth(sortLabel)) / 2,
            SORT_Y + 4,
            0x404040);

        int gridCenter = GRID_X + (ContainerTerminal.GRID_COLUMNS * CELL) / 2;
        if (synced && !hasNetwork) {
            drawCenteredLocal(I18n.format("gui.scc_unofficial.terminal.no_network"), gridCenter, 56, 0x404040);
            drawCenteredLocal(I18n.format("gui.scc_unofficial.terminal.no_network.hint"), gridCenter, 68, 0x606060);
        } else if (synced && hasNetwork && view.isEmpty()) {
            drawCenteredLocal(I18n.format("gui.scc_unofficial.terminal.empty"), gridCenter, 64, 0x606060);
        }
        if (synced && limitReached) {
            drawScaledCenteredLocal(
                I18n.format("gui.scc_unofficial.terminal.limit.line1"),
                gridCenter,
                117,
                0.75F,
                0xAA3300);
            drawScaledCenteredLocal(
                I18n.format("gui.scc_unofficial.terminal.limit.line2"),
                gridCenter,
                125,
                0.75F,
                0xAA3300);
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
                int x = ITEM_GRID_X + col * CELL;
                int y = ITEM_GRID_Y + row * CELL;
                ItemStack stack = entry.getIcon();
                this.zLevel = 200.0F;
                itemRender.zLevel = 200.0F;
                itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x, y);
                String countText = ItemCountText.format(entry.getCount());
                int width = fontRendererObj.getStringWidth(countText);
                float scale = width > 0 ? Math.min(0.5F, 16.0F / (float) width) : 0.5F;
                GL11.glPushMatrix();
                GL11.glTranslatef(x + 17.0F, y + 17.0F, 300.0F);
                GL11.glScalef(scale, scale, 1.0F);
                fontRendererObj.drawStringWithShadow(countText, -width, -8, 0xFFFFFF);
                GL11.glPopMatrix();
                this.zLevel = 0.0F;
                itemRender.zLevel = 0.0F;
            }
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            RenderHelper.disableStandardItemLighting();
        }
    }
}
