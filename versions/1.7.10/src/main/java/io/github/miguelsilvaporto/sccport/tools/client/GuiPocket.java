/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Paper-doll Stellar Pocket window adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/gear/PocketScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools.client;

import java.util.Collections;

import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.client.SccContainerScreen;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;
import io.github.miguelsilvaporto.sccport.tools.ContainerPocket;

/** 178-pixel wide pocket window; title is the pocket's hover name, locked slot and slot hint. */
@SideOnly(Side.CLIENT)
public final class GuiPocket extends SccContainerScreen<ContainerPocket> {

    private final ContainerPocket pocketContainer;
    private final String title;

    public GuiPocket(ContainerPocket container, ItemStack pocket) {
        super(container);
        this.pocketContainer = container;
        this.title = pocket == null ? StatCollector.translateToLocal("item.stellar_pocket.name")
            : pocket.getDisplayName();
        this.xSize = ContainerPocket.WIDTH;
        this.ySize = ContainerPocket.height(container.size());
        this.titleLabelX = ContainerPocket.PAD;
        this.titleLabelY = 5;
    }

    @Override
    protected String windowTitle() {
        return title;
    }

    @Override
    protected void drawWindowBackground(float partialTicks, int mouseX, int mouseY) {
        SccGui.panel(guiLeft, guiTop, xSize, ySize, SccGui.BG);
        SccGui.header(guiLeft + 1, guiTop + 1, xSize - 2, 14);
        int rows = Math.max(1, (pocketContainer.size() + 8) / 9);
        SccGui.slotsAround(guiLeft + ContainerPocket.PAD, guiTop + ContainerPocket.TOP, 9, rows);
        int invY = ContainerPocket.invY(pocketContainer.size());
        SccGui.slotsAround(guiLeft + ContainerPocket.PAD, guiTop + invY, 9, 3);
        SccGui.slotsAround(guiLeft + ContainerPocket.PAD, guiTop + invY + 58, 9, 1);
    }

    @Override
    protected void drawOverlay(int mouseX, int mouseY) {
        if (mc == null || mc.thePlayer == null || mc.thePlayer.inventory == null) {
            return;
        }
        if (mc.thePlayer.inventory.getItemStack() != null) {
            return;
        }
        Slot slot = slotUnderMouse(mouseX, mouseY);
        if (slot != null && !slot.getHasStack() && slot.slotNumber >= 0 && slot.slotNumber < pocketContainer.size()) {
            drawTooltip(
                Collections.singletonList(EnumChatFormatting.GRAY + StatCollector.translateToLocal("scc.pocket.slot")),
                mouseX,
                mouseY);
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
