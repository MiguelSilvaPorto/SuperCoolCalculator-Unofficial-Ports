/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Crafting grid window, Clear button and result click adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), client/screen/CraftingTerminalScreen.java and
 * network/CraftingTerminalMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.client.ItemUnderMouse;
import io.github.miguelsilvaporto.sccport.terminal.ContainerCraftingTerminal;
import io.github.miguelsilvaporto.sccport.terminal.CraftingGridLogic;
import io.github.miguelsilvaporto.sccport.terminal.CraftingGridState;
import io.github.miguelsilvaporto.sccport.terminal.CraftingTerminalLayout;
import io.github.miguelsilvaporto.sccport.terminal.TerminalNumbers;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;
import io.github.miguelsilvaporto.sccport.terminal.network.CraftingActionMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.CraftingGridSyncMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.CraftingTerminalNetwork;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalLayoutMessage;

/** Crafting Terminal window: the storage terminal plus the shared 3x3 grid and result slot. */
@SideOnly(Side.CLIENT)
public class GuiCraftingTerminal extends GuiTerminal implements ItemUnderMouse {

    private final ItemStack[] grid = new ItemStack[CraftingGridState.SLOTS];
    private ItemStack result;
    private List<ItemStack> choices = Collections.emptyList();
    private long gridRevision = Long.MIN_VALUE;
    /** Mouse button that drags the held stack over the grid, or -1. */
    private int spreadButton = -1;
    private int spreadFirst;
    private int spreadSlots;
    /** The real held stack while the cursor is drawn with what is left over. */
    private ItemStack drawnHeld;

    public GuiCraftingTerminal(EntityPlayer player, int x, int y, int z) {
        this(new ContainerCraftingTerminal(player, null, x, y, z, null, false), x, y, z);
    }

    public GuiCraftingTerminal(ContainerCraftingTerminal container, int x, int y, int z) {
        super(container, x, y, z);
    }

    public boolean matchesCraftingTerminal(int x, int y, int z) {
        return terminalX == x && terminalY == y && terminalZ == z;
    }

    @Override
    protected int windowHeightFor(int rowCount) {
        return CraftingTerminalLayout.windowHeight(rowCount);
    }

    @Override
    protected String windowTitle() {
        return I18n.format("scc.gui.crafting_terminal.title");
    }

    @Override
    public void initGui() {
        super.initGui();
        CraftingTerminalNetwork.requestGridSync(terminalX, terminalY, terminalZ);
        NeiCraftingTransfer.ensure();
    }

    /** The crafting terminal's own bar entry: steps the storage rows through the original list. */
    @Override
    protected void buildExtraEntries(java.util.List<TerminalBar.Entry> entries) {
        entries.add(TerminalBar.entry("layout", "sides", I18n.format("scc.gui.terminal.bar.layout"), new Runnable() {

            @Override
            public void run() {
                int next = TerminalPreferences.nextCraftingRows(rows(), fitRows());
                TerminalClientConfig.get()
                    .setCraftingRows(next);
                TerminalClientConfig.save();
                container.applyLayout(cols(), next);
                updateWindowState();
                SccPort.network.sendToServer(new TerminalLayoutMessage(terminalX, terminalY, terminalZ, cols(), next));
                buildTabs();
            }
        })
            .state(Integer.toString(rows()))
            .help(I18n.format("scc.gui.terminal.bar.layout.tip")));
    }

    public void handleGridMessage(CraftingGridSyncMessage message) {
        if (message == null || !message.isValid()
            || !matchesCraftingTerminal(message.getX(), message.getY(), message.getZ())) {
            return;
        }
        for (int i = 0; i < grid.length; i++) {
            ItemStack stack = message.getGridStack(i);
            grid[i] = stack == null ? null : stack.copy();
        }
        result = message.getResult();
        choices = message.getChoices();
        gridRevision = message.getRevision();
    }

    private int localX(int mouseX) {
        return mouseX - guiLeft;
    }

    private int localY(int mouseY) {
        return mouseY - guiTop;
    }

    private boolean overClear(int mouseX, int mouseY) {
        return CraftingTerminalLayout.overClear(localX(mouseX), localY(mouseY), cols(), rows()) && !modalOpen();
    }

    private boolean overResult(int mouseX, int mouseY) {
        return CraftingTerminalLayout.overResult(localX(mouseX), localY(mouseY), cols(), rows()) && !modalOpen();
    }

    private boolean overChoice(int mouseX, int mouseY) {
        return choices.size() > 1 && !modalOpen()
            && CraftingTerminalLayout.overChoice(localX(mouseX), localY(mouseY), cols(), rows());
    }

    /** "1/2" below the result when this grid fits several recipes. */
    private void drawChoice(int x, int y, boolean hover) {
        String text = Math.max(1, ContainerCraftingTerminal.indexOf(choices, result) + 1) + "/" + choices.size();
        SccGui.rect(x, y, x + 26, y + 11, hover ? SccGui.ROW_HOVER : SccGui.BG);
        SccGui.outline(x, y, 26, 11, hover ? SccGui.ACCENT : SccGui.BORDER);
        int width = fontRendererObj.getStringWidth(text);
        fontRendererObj.drawString(text, x + (27 - width) / 2, y + 2, hover ? SccGui.ACCENT : SccGui.TEXT);
    }

    private int gridSlotAt(int mouseX, int mouseY) {
        return CraftingTerminalLayout.slotAt(localX(mouseX), localY(mouseY), cols(), rows());
    }

    @Override
    public ItemStack itemUnderMouse(int mouseX, int mouseY) {
        if (orderDialog.isOpen()) {
            return orderDialog.itemUnderMouse(mouseX, mouseY);
        }
        if (modalOpen()) {
            return null;
        }
        if (overResult(mouseX, mouseY) && result != null && result.getItem() != null) {
            return result.copy();
        }
        int slot = gridSlotAt(mouseX, mouseY);
        if (slot >= 0 && slot < grid.length && grid[slot] != null && grid[slot].getItem() != null) {
            return grid[slot].copy();
        }
        return super.itemUnderMouse(mouseX, mouseY);
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        super.drawWindowBackground(partialTicks, mouseX, mouseY);
        int left = guiLeft;
        int top = guiTop;
        int columns = cols();
        int rows = rows();
        int gx = left + CraftingTerminalLayout.gridX(columns);
        int gy = top + CraftingTerminalLayout.gridY(rows);
        SccGui.well(gx, gy, 3, 3);
        SccGui.slotGridLight(gx, gy, 3, 3);
        int rx = left + CraftingTerminalLayout.resultX(columns);
        int ry = top + CraftingTerminalLayout.resultY(rows);
        SccGui.well(rx, ry, 1, 1);
        SccGui.slotLight(rx, ry);
        drawArrow(gx + 58, gy + 27, result != null);
        int cx = left + CraftingTerminalLayout.clearX(columns);
        int cy = top + CraftingTerminalLayout.clearY(rows);
        boolean clearHover = overClear(mouseX, mouseY);
        SccGui.rect(cx, cy, cx + 12, cy + 12, clearHover ? SccGui.ROW_HOVER : SccGui.BG);
        SccGui.outline(cx, cy, 12, 12, clearHover ? SccGui.BAD : SccGui.BORDER);
    }

    /** Above the crafting grid as in the original, not behind it. */
    @Override
    protected int sectionY() {
        return CraftingTerminalLayout.sectionY(rows());
    }

    private static void drawArrow(int x, int y, boolean ready) {
        int color = ready ? SccGui.ACCENT : SccGui.MUTED;
        SccGui.rect(x, y + 4, x + 12, y + 5, color);
        SccGui.rect(x, y + 3, x + 1, y + 6, color);
        SccGui.rect(x + 11, y + 2, x + 12, y + 7, color);
        SccGui.rect(x + 12, y + 3, x + 13, y + 6, color);
        SccGui.rect(x + 13, y + 4, x + 14, y + 5, color);
    }

    @Override
    protected void drawWindowForeground(int mouseX, int mouseY) {
        super.drawWindowForeground(mouseX, mouseY);
        int columns = cols();
        int rows = rows();
        int gx = CraftingTerminalLayout.gridX(columns);
        int gy = CraftingTerminalLayout.gridY(rows);
        int rx = CraftingTerminalLayout.resultX(columns);
        int ry = CraftingTerminalLayout.resultY(rows);
        ItemStack[] shown = new ItemStack[CraftingGridState.SLOTS];
        spreadPreview(shown);
        boolean depthWasEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        ItemLight.gui();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
        this.zLevel = 200.0F;
        this.itemRender.zLevel = 200.0F;
        for (int slot = 0; slot < CraftingGridState.SLOTS; slot++) {
            ItemStack stack = shown[slot];
            if (stack == null || stack.getItem() == null) {
                continue;
            }
            int col = slot % 3;
            int row = slot / 3;
            int x = gx + col * 18 + 1;
            int y = gy + row * 18 + 1;
            this.itemRender.renderItemAndEffectIntoGUI(this.fontRendererObj, this.mc.getTextureManager(), stack, x, y);
        }
        if (result != null && result.getItem() != null) {
            this.itemRender
                .renderItemAndEffectIntoGUI(this.fontRendererObj, this.mc.getTextureManager(), result, rx + 1, ry + 1);
        }
        this.zLevel = 0.0F;
        this.itemRender.zLevel = 0.0F;
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        RenderHelper.disableStandardItemLighting();
        if (depthWasEnabled) {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
        }
        for (int slot = 0; spreadButton >= 0 && slot < CraftingGridState.SLOTS; slot++) {
            if ((spreadSlots & 1 << slot) != 0) {
                int x = gx + slot % 3 * 18 + 1;
                int y = gy + slot / 3 * 18 + 1;
                SccGui.rect(x, y, x + 16, y + 16, 0x60FFFFFF);
            }
        }
        for (int slot = 0; slot < CraftingGridState.SLOTS; slot++) {
            ItemStack stack = shown[slot];
            ItemWear.draw(stack, gx + slot % 3 * 18 + 1, gy + slot / 3 * 18 + 1);
            if (stack != null && stack.stackSize > 1) {
                int col = slot % 3;
                int row = slot / 3;
                SccGui.count(
                    this.fontRendererObj,
                    gx + col * 18,
                    gy + row * 18,
                    TerminalNumbers.shortNumber(stack.stackSize),
                    true,
                    SccGui.COUNT_TEXT);
            }
        }
        ItemWear.draw(result, rx + 1, ry + 1);
        if (result != null && result.stackSize > 1) {
            SccGui.count(
                this.fontRendererObj,
                rx,
                ry,
                TerminalNumbers.shortNumber(result.stackSize),
                true,
                SccGui.COUNT_TEXT);
        }
        if (choices.size() > 1) {
            drawChoice(rx - 4, ry + 21, overChoice(mouseX, mouseY));
        }
        drawClearCross(
            CraftingTerminalLayout.clearX(columns),
            CraftingTerminalLayout.clearY(rows),
            overClear(mouseX, mouseY));
        if (depthWasEnabled) {
            GL11.glEnable(GL11.GL_DEPTH_TEST);
        }
    }

    private void drawClearCross(int x, int y, boolean hover) {
        int color = hover ? SccGui.BAD_HOVER : SccGui.BAD;
        for (int i = 0; i < 8; i++) {
            SccGui.rect(x + 2 + i, y + 2 + i, x + 4 + i, y + 4 + i, color);
            SccGui.rect(x + 9 - i, y + 2 + i, x + 11 - i, y + 4 + i, color);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (!modalOpen()) {
            if (overClear(mouseX, mouseY)) {
                if (mouseButton == 0) {
                    SccButton.clickSound();
                    CraftingTerminalNetwork
                        .sendAction(terminalX, terminalY, terminalZ, CraftingActionMessage.ACTION_CLEAR, -1, 0, false);
                }
                return;
            }
            if (overChoice(mouseX, mouseY)) {
                if (mouseButton == 0 || mouseButton == 1) {
                    SccButton.clickSound();
                    CraftingTerminalNetwork.sendAction(
                        terminalX,
                        terminalY,
                        terminalZ,
                        CraftingActionMessage.ACTION_CHOICE,
                        -1,
                        mouseButton,
                        false);
                }
                return;
            }
            if (overResult(mouseX, mouseY)) {
                if (mouseButton == 0 || mouseButton == 1) {
                    CraftingTerminalNetwork.sendAction(
                        terminalX,
                        terminalY,
                        terminalZ,
                        CraftingActionMessage.ACTION_RESULT,
                        -1,
                        mouseButton,
                        GuiScreen.isShiftKeyDown());
                }
                return;
            }
            int slot = gridSlotAt(mouseX, mouseY);
            if (slot >= 0) {
                if (spreadButton >= 0) {
                    // The other button during a drag gives it up, as in the game's own windows.
                    spreadButton = -1;
                } else if (mouseButton == 0 || mouseButton == 1) {
                    if (heldStack() != null && !GuiScreen.isShiftKeyDown()) {
                        spreadButton = mouseButton;
                        spreadFirst = slot;
                        spreadSlots = 1 << slot;
                    } else {
                        clickSlot(slot, mouseButton, GuiScreen.isShiftKeyDown());
                    }
                }
                return;
            }
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    /** Fills in what the grid would hold after letting go now, and returns what would stay on the cursor. */
    private ItemStack spreadPreview(ItemStack[] shown) {
        System.arraycopy(grid, 0, shown, 0, Math.min(grid.length, shown.length));
        ItemStack held = heldStack();
        if (spreadButton < 0 || held == null || Integer.bitCount(spreadSlots) < 2) {
            return held;
        }
        return CraftingGridLogic.previewSpread(shown, held, spreadSlots, spreadButton);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        ItemStack held = heldStack();
        if (spreadButton < 0 || held == null) {
            super.drawScreen(mouseX, mouseY, partialTicks);
            return;
        }
        // As in the game's own crafting table the cursor shows what is left over during a drag.
        ItemStack rest = spreadPreview(new ItemStack[CraftingGridState.SLOTS]);
        ItemStack picture = held.copy();
        picture.stackSize = rest == null ? 0 : rest.stackSize;
        drawnHeld = held;
        this.mc.thePlayer.inventory.setItemStack(picture);
        try {
            super.drawScreen(mouseX, mouseY, partialTicks);
        } finally {
            drawnHeld = null;
            if (this.mc.thePlayer != null && this.mc.thePlayer.inventory.getItemStack() == picture) {
                this.mc.thePlayer.inventory.setItemStack(held);
            }
        }
    }

    private ItemStack heldStack() {
        if (drawnHeld != null) {
            return drawnHeld;
        }
        return this.mc.thePlayer == null ? null : this.mc.thePlayer.inventory.getItemStack();
    }

    private void clickSlot(int slot, int mouseButton, boolean shift) {
        CraftingTerminalNetwork
            .sendAction(terminalX, terminalY, terminalZ, CraftingActionMessage.ACTION_GRID, slot, mouseButton, shift);
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        if (spreadButton < 0) {
            super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
            return;
        }
        int slot = modalOpen() ? -1 : gridSlotAt(mouseX, mouseY);
        ItemStack held = heldStack();
        if (slot >= 0 && held != null
            && Integer.bitCount(spreadSlots) < held.stackSize
            && CraftingGridLogic.takesSpread(held, grid[slot])) {
            spreadSlots |= 1 << slot;
        }
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int state) {
        if (spreadButton < 0 || state < 0) {
            super.mouseMovedOrUp(mouseX, mouseY, state);
            return;
        }
        if (state != spreadButton) {
            return;
        }
        int button = spreadButton;
        spreadButton = -1;
        if (Integer.bitCount(spreadSlots) < 2) {
            clickSlot(spreadFirst, button, false);
        } else {
            SccPort.network
                .sendToServer(CraftingActionMessage.spread(terminalX, terminalY, terminalZ, spreadSlots, button));
        }
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        super.drawOverlay(mouseX, mouseY);
        if (modalOpen()) {
            return;
        }
        if (overClear(mouseX, mouseY)) {
            drawTooltip(Collections.singletonList(I18n.format("scc.gui.crafting_terminal.clear.tip")), mouseX, mouseY);
            return;
        }
        if (overChoice(mouseX, mouseY)) {
            List<String> lines = new ArrayList<String>();
            lines.add(I18n.format("scc.gui.crafting_terminal.choice.title"));
            int picked = ContainerCraftingTerminal.indexOf(choices, result);
            for (int i = 0; i < choices.size(); i++) {
                ItemStack choice = choices.get(i);
                lines.add(
                    (i == picked ? EnumChatFormatting.GREEN + "> " : EnumChatFormatting.GRAY + "  ") + choice.stackSize
                        + "x "
                        + choice.getDisplayName());
            }
            lines.add(EnumChatFormatting.DARK_GRAY + I18n.format("scc.gui.crafting_terminal.choice.tip"));
            drawTooltip(lines, mouseX, mouseY);
            return;
        }
        if (overResult(mouseX, mouseY) && result != null && result.getItem() != null) {
            List<String> lines = new ArrayList<String>();
            try {
                lines.addAll(result.getTooltip(this.mc.thePlayer, this.mc.gameSettings.advancedItemTooltips));
            } catch (RuntimeException e) {
                lines.add(result.getDisplayName());
            }
            if (lines.isEmpty()) {
                lines.add(result.getDisplayName());
            } else {
                lines.set(0, result.getRarity().rarityColor + lines.get(0));
            }
            drawTooltip(lines, mouseX, mouseY);
        }
    }

    /** Called by the optional NEI recipe transfer adapter; sends the nine target stacks. */
    /** What a recipe can use here also lies in the grid, which is emptied into the network first. */
    @Override
    public List<ItemStack> itemsAtHand() {
        List<ItemStack> result = super.itemsAtHand();
        for (ItemStack stack : currentGrid()) {
            if (stack != null && stack.getItem() != null) {
                result.add(stack);
            }
        }
        return result;
    }

    public void requestRecipeTransfer(ItemStack[] targets) {
        if (targets == null) {
            return;
        }
        ItemStack[] copy = new ItemStack[CraftingGridState.SLOTS];
        for (int i = 0; i < copy.length; i++) {
            copy[i] = i < targets.length && targets[i] != null ? targets[i].copy() : null;
        }
        CraftingTerminalNetwork.sendTransfer(terminalX, terminalY, terminalZ, copy, mc.thePlayer);
    }

    public ItemStack[] currentGrid() {
        ItemStack[] copy = new ItemStack[CraftingGridState.SLOTS];
        for (int i = 0; i < copy.length; i++) {
            copy[i] = grid[i] == null ? null : grid[i].copy();
        }
        return copy;
    }

    public long gridRevision() {
        return gridRevision;
    }
}
