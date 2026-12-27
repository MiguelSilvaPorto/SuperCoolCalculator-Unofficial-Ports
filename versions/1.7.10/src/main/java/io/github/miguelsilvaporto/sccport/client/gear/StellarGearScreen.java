package io.github.miguelsilvaporto.sccport.client.gear;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import io.github.miguelsilvaporto.sccport.client.SccGui;
import io.github.miguelsilvaporto.sccport.gear.GearNetwork;
import io.github.miguelsilvaporto.sccport.gear.GearScreens;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;

/**
 * Stellar Gear settings window, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/gear/StellarGearScreen.java and ExoScreen.java. Opened by sneak + use or by the
 * settings hook; every click is applied locally and sent to the server for the real check.
 */
public final class StellarGearScreen extends GuiScreen {

    private final int where;
    private final GearPanel panel = new GearPanel();
    private int left;
    private int top;
    private int panelW;
    private int panelH;

    public StellarGearScreen(int where) {
        this.where = where;
    }

    public static void open(int where) {
        if (!GearScreens.validWhere(where)) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null) {
            return;
        }
        minecraft.displayGuiScreen(new StellarGearScreen(where));
    }

    private ItemStack stack() {
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        return player == null ? null : GearScreens.stack(player, where);
    }

    @Override
    public void initGui() {
        panelW = Math.min(width - 16, 250);
        relayout();
    }

    private void relayout() {
        ItemStack stack = stack();
        if (!StellarGear.isGear(stack)) {
            return;
        }
        // The layout needs the real positions; compute the height with a dry run first.
        panel.layout(stack, 0, 0, panelW - 16, new java.util.function.IntConsumer() {

            @Override
            public void accept(int action) {
                send(action);
            }
        });
        panelH = 46 + panel.height() + 8;
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        panel.layout(stack, left + 8, top + 42, panelW - 16, new java.util.function.IntConsumer() {

            @Override
            public void accept(int action) {
                send(action);
            }
        });
    }

    private void send(int action) {
        ItemStack stack = stack();
        if (!StellarGear.isGear(stack)) {
            return;
        }
        StellarGear.apply(stack, action);
        GearNetwork.sendAction(where, action);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        ItemStack stack = stack();
        if (!StellarGear.isGear(stack)) {
            close();
            return;
        }
        drawDefaultBackground();
        relayout();
        SccGui.panel(left, top, panelW, panelH, SccGui.BG);
        SccGui.header(left + 1, top + 1, panelW - 2, 14);
        fontRendererObj
            .drawString(StatCollector.translateToLocal("scc.gear.ui.title"), left + 6, top + 4, SccGui.ACCENT, false);
        RenderHelper.enableGUIStandardItemLighting();
        itemRender.renderItemIntoGUI(fontRendererObj, mc.getTextureManager(), stack, left + 8, top + 19);
        RenderHelper.disableStandardItemLighting();
        fontRendererObj.drawString(stack.getDisplayName(), left + 30, top + 19, SccGui.TEXT, false);
        int tier = StellarGear.tier(stack);
        fontRendererObj.drawString(
            StellarGear.tierName(tier),
            left + 30,
            top + 29,
            0xFF000000 | StellarGear.tierColor(tier),
            false);
        int barW = 70;
        int barX = left + panelW - barW - 8;
        int barY = top + 31;
        SccGui.rect(barX, barY, barX + barW, barY + 5, SccGui.SLOT_BG);
        double fraction = StellarGear.capacity(stack) <= 0 ? 0.0D
            : (double) StellarGear.energy(stack) / (double) StellarGear.capacity(stack);
        int fill = (int) Math.round(barW * Math.max(0.0D, Math.min(1.0D, fraction)));
        SccGui.rect(barX, barY, barX + fill, barY + 5, 0xFF000000 | StellarGear.tierColor(tier));
        String energy = StellarGear.fe(StellarGear.energy(stack)) + " FE";
        fontRendererObj
            .drawString(energy, barX + barW - fontRendererObj.getStringWidth(energy), barY - 10, SccGui.MUTED, false);
        // the panel was laid out at its real place on the screen already
        panel.render(fontRendererObj, mouseX, mouseY);
        List<String> tip = panel.tooltip(mouseX, mouseY);
        if (tip != null && !tip.isEmpty()) {
            List<String> wrapped = new java.util.ArrayList<String>();
            for (String line : tip) {
                for (Object part : fontRendererObj.listFormattedStringToWidth(line, Math.min(200, width / 2 - 24))) {
                    wrapped.add((String) part);
                }
            }
            drawHoveringText(wrapped, mouseX, mouseY, fontRendererObj);
        } else if (!StellarGear.isGear(stack)) {
            close();
        }
    }

    private void close() {
        if (mc != null) {
            mc.displayGuiScreen(null);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 0 && panel.click(mouseX, mouseY)) {
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == 1 || keyCode == mc.gameSettings.keyBindInventory.getKeyCode()) {
            close();
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    public GearPanel panel() {
        return panel;
    }
}
