package io.github.miguelsilvaporto.sccport.client.gear;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import io.github.miguelsilvaporto.sccport.terminal.client.SizedScreen;
import io.github.miguelsilvaporto.sccport.client.SccButton;
import io.github.miguelsilvaporto.sccport.client.SccGui;
import io.github.miguelsilvaporto.sccport.gear.GearModules;
import io.github.miguelsilvaporto.sccport.gear.GearNetwork;
import io.github.miguelsilvaporto.sccport.gear.GearScreens;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;

/**
 * Stellar Gear settings window, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/gear/StellarGearScreen.java and ExoScreen.java. Opened by sneak + use or by the
 * settings hook; every click is applied locally and sent to the server for the real check.
 */
public final class StellarGearScreen extends SizedScreen {

    private final int where;
    private final GearPanel panel = new GearPanel();
    private int left;
    private int top;
    private int panelW;
    private int panelH;
    private SccButton modules;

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
    public int[] windowBounds() {
        return new int[] { left, top, panelW, panelH };
    }

    @Override
    public void initGui() {
        panelW = Math.min(width - 16, 250);
        relayout();
    }

    private void relayout() {
        ItemStack stack = stack();
        modules = null;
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
        if (GearModules.modular(stack) && fontRendererObj != null) {
            String label = StatCollector.translateToLocalFormatted(
                "scc.module.ui.button",
                GearModules.usedSlots(stack),
                GearModules.slots(stack));
            int buttonW = Math.min(panelW - 76, fontRendererObj.getStringWidth(label) + 12);
            modules = new SccButton("modules", new Runnable() {

                @Override
                public void run() {
                    StellarModuleScreen.open(where, StellarGearScreen.this);
                }
            });
            modules.label = label;
            modules.bounds(left + panelW - buttonW - 4, top + 2, buttonW, 12);
        }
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
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        boolean texture = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        try {
            drawDefaultBackground();
            relayout();
            SccGui.panel(left, top, panelW, panelH, SccGui.BG);
            SccGui.header(left + 1, top + 1, panelW - 2, 14);
            fontRendererObj.drawString(
                StatCollector.translateToLocal("scc.gear.ui.title"),
                left + 6,
                top + 4,
                SccGui.ACCENT,
                false);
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
            fontRendererObj.drawString(
                energy,
                barX + barW - fontRendererObj.getStringWidth(energy),
                barY - 10,
                SccGui.MUTED,
                false);
            // the panel was laid out at its real place on the screen already
            panel.render(fontRendererObj, mouseX, mouseY);
            if (modules != null) {
                modules.render(fontRendererObj, mouseX, mouseY);
            }
            List<String> tip = panel.tooltip(mouseX, mouseY);
            if (tip != null && !tip.isEmpty()) {
                drawWrappedTip(tip, mouseX, mouseY);
            } else if (modules != null && modules.isOver(mouseX, mouseY)) {
                java.util.List<String> buttonTip = new java.util.ArrayList<String>();
                buttonTip.add(StatCollector.translateToLocal("scc.module.ui.button.tip"));
                drawWrappedTip(buttonTip, mouseX, mouseY);
            } else if (!StellarGear.isGear(stack)) {
                close();
            }
        } finally {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
            if (lighting) {
                GL11.glEnable(GL11.GL_LIGHTING);
            }
            if (depth) {
                GL11.glEnable(GL11.GL_DEPTH_TEST);
            } else {
                GL11.glDisable(GL11.GL_DEPTH_TEST);
            }
            if (blend) {
                GL11.glEnable(GL11.GL_BLEND);
            } else {
                GL11.glDisable(GL11.GL_BLEND);
            }
            if (texture) {
                GL11.glEnable(GL11.GL_TEXTURE_2D);
            } else {
                GL11.glDisable(GL11.GL_TEXTURE_2D);
            }
        }
    }

    private void drawWrappedTip(List<String> lines, int mouseX, int mouseY) {
        List<String> wrapped = new java.util.ArrayList<String>();
        int wrapWidth = Math.max(80, Math.min(200, width / 2 - 24));
        for (String line : lines) {
            for (Object part : fontRendererObj.listFormattedStringToWidth(line, wrapWidth)) {
                wrapped.add((String) part);
            }
        }
        if (!wrapped.isEmpty()) {
            drawHoveringText(wrapped, mouseX, mouseY, fontRendererObj);
        }
    }

    private void close() {
        if (mc != null) {
            mc.displayGuiScreen(null);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 0 && modules != null && modules.click(mouseX, mouseY)) {
            return;
        }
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
