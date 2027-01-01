/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Module quick menu adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * client/gear/ModuleQuickScreen.java. Click toggles a module on the gear it is installed on,
 * right-click closes; the key set in Controls opens and closes it.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.md.
 */
package io.github.miguelsilvaporto.sccport.client.gear;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.client.ItemUnderMouse;
import io.github.miguelsilvaporto.sccport.client.StarFx;
import io.github.miguelsilvaporto.sccport.gear.GearModules;
import io.github.miguelsilvaporto.sccport.gear.GearNetwork;
import io.github.miguelsilvaporto.sccport.gear.ModuleActionMessage;
import io.github.miguelsilvaporto.sccport.gear.ModuleInfo;
import io.github.miguelsilvaporto.sccport.gear.StellarModule;

/** Circular quick menu of the active modules; left click toggles, right click closes. */
@SideOnly(Side.CLIENT)
public final class ModuleQuickScreen extends GuiScreen implements ItemUnderMouse {

    private static final int HOVER_RADIUS_SQ = 196;
    private List<ModuleHud.Active> entries = new ArrayList<ModuleHud.Active>();
    private final Map<String, Long> pulse = new HashMap<String, Long>();
    private int hovered = -1;
    private long opened;

    public ModuleQuickScreen() {}

    public static void open() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.thePlayer != null) {
            mc.displayGuiScreen(new ModuleQuickScreen());
        }
    }

    @Override
    public void initGui() {
        opened = Minecraft.getSystemTime();
        refresh();
    }

    private void refresh() {
        Minecraft mc = Minecraft.getMinecraft();
        entries = mc == null || mc.thePlayer == null ? new ArrayList<ModuleHud.Active>()
            : ModuleHud.active(mc.thePlayer, true);
    }

    private int radius() {
        return Math.max(62, Math.min(92, 34 + entries.size() * 4));
    }

    private int[] pos(int index) {
        double angle = -Math.PI / 2.0D + index * Math.PI * 2.0D / Math.max(1, entries.size());
        int radius = radius();
        return new int[] { width / 2 + (int) Math.round(Math.cos(angle) * radius),
            height / 2 + (int) Math.round(Math.sin(angle) * radius) };
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            return;
        }
        if (mc.thePlayer == null) {
            mc.displayGuiScreen(null);
            return;
        }
        refresh();
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glPushMatrix();
        float oldLightX = OpenGlHelper.lastBrightnessX;
        float oldLightY = OpenGlHelper.lastBrightnessY;
        int oldTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GuiScreen.drawRect(0, 0, width, height, -2012936176);
            int cx = width / 2;
            int cy = height / 2;
            float elapsed = Math.min(1.0F, (Minecraft.getSystemTime() - opened) / 180.0F);
            int openRadius = Math.round(radius() * (0.6F + 0.4F * elapsed));
            StarFx.glow(cx, cy, openRadius + 30, 7329023, 0.35F * elapsed);
            StarFx.ellipse(cx, cy, openRadius, openRadius, StarFx.argb(7329023, 0.25F));
            StarFx.ellipse(cx, cy, openRadius - 18, openRadius - 18, StarFx.argb(7329023, 0.12F));
            float time = StarFx.time();
            for (int i = 0; i < 3; i++) {
                double angle = time * 0.03D + i * Math.PI * 2.0D / 3.0D;
                StarFx.star(
                    cx + (int) Math.round(Math.cos(angle) * Math.max(1, openRadius - 18)),
                    cy + (int) Math.round(Math.sin(angle) * Math.max(1, openRadius - 18)),
                    2,
                    StarFx.argb(16777215, 0.8F));
            }
            hovered = -1;
            if (entries.isEmpty()) {
                drawCenteredString(
                    fontRendererObj,
                    StatCollector.translateToLocal("scc.module.quick.none"),
                    cx,
                    cy - 4,
                    -7497813);
                return;
            }
            long now = Minecraft.getSystemTime();
            for (int i = 0; i < entries.size(); i++) {
                int[] point = scaled(pos(i), cx, cy, elapsed);
                ModuleHud.Active active = entries.get(i);
                if (active.powered) {
                    StarFx.pulseBeam(point[0], point[1], cx, cy, active.module.color(), 0.55F, 0.02F);
                } else {
                    StarFx.wire(point[0], point[1], cx, cy, StarFx.argb(active.module.color(), 0.12F));
                }
            }
            for (int i = 0; i < entries.size(); i++) {
                int[] point = scaled(pos(i), cx, cy, elapsed);
                int dx = mouseX - point[0];
                int dy = mouseY - point[1];
                boolean over = dx * dx + dy * dy <= HOVER_RADIUS_SQ;
                if (over) {
                    hovered = i;
                }
                ModuleHud.Active active = entries.get(i);
                boolean on = GearModules.on(active.gear, active.module);
                int color = active.module.color();
                if (on) {
                    StarFx.glow(point[0], point[1], 20, color, over ? 0.9F : 0.6F);
                }
                StellarModuleScreen.hex(
                    point[0],
                    point[1],
                    12 + (over ? 2 : 0),
                    -267710440,
                    StarFx.argb(on ? color : 5923443, on ? 0.95F : 0.7F));
                Long stamp = pulse.get(key(active));
                if (stamp != null) {
                    float fade = 1.0F - (now - stamp.longValue()) / 500.0F;
                    if (fade > 0.0F) {
                        StellarModuleScreen.hex(
                            point[0],
                            point[1],
                            14 + Math.round((1.0F - fade) * 12.0F),
                            0,
                            StarFx.argb(on ? color : 9279403, fade));
                    } else {
                        pulse.remove(key(active));
                    }
                }
            }
            ItemLight.gui();
            RenderItem itemRenderer = RenderItem.getInstance();
            for (int i = 0; i < entries.size(); i++) {
                ModuleHud.Active active = entries.get(i);
                ItemStack icon = new ItemStack(GearModules.item(active.module));
                if (icon.getItem() == null) {
                    continue;
                }
                int[] point = scaled(pos(i), cx, cy, elapsed);
                itemRenderer
                    .renderItemIntoGUI(fontRendererObj, mc.getTextureManager(), icon, point[0] - 8, point[1] - 8);
            }
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            for (int i = 0; i < entries.size(); i++) {
                ModuleHud.Active active = entries.get(i);
                int[] point = scaled(pos(i), cx, cy, elapsed);
                boolean on = GearModules.on(active.gear, active.module);
                if (!on) {
                    StellarModuleScreen.hex(point[0], point[1], 10, -1878521070, 0);
                }
                String roman = StellarModule.roman(active.level);
                GL11.glPushMatrix();
                GL11.glTranslatef(point[0] + 12 - 2 - fontRendererObj.getStringWidth(roman) * 0.6F, point[1] + 4, 0.0F);
                GL11.glScalef(0.6F, 0.6F, 1.0F);
                fontRendererObj.drawString(roman, 0, 0, on ? StarFx.argb(active.module.color(), 1.0F) : -7497813, true);
                GL11.glPopMatrix();
            }
            StarFx.disc(cx, cy, 40, -536145896);
            StarFx.ellipse(cx, cy, 40, 40, StarFx.argb(7329023, 0.4F));
            if (hovered >= 0 && hovered < entries.size()) {
                ModuleHud.Active active = entries.get(hovered);
                boolean on = GearModules.on(active.gear, active.module);
                drawCenteredString(
                    fontRendererObj,
                    active.module.title() + " " + StellarModule.roman(active.level),
                    cx,
                    cy - 20,
                    StarFx.argb(active.module.color(), 1.0F));
                drawSmall(ModuleInfo.effect(active.module, active.level, active.gear), cx, cy - 8, -1642760, true);
                drawSmall(ModuleInfo.costText(active.module, active.level), cx, cy + 1, -7358519, true);
                drawSmall(active.gear.getDisplayName(), cx, cy + 10, -7497813, true);
                drawSmall(
                    StatCollector.translateToLocal(on ? "scc.module.ui.state.on" : "scc.module.ui.state.off"),
                    cx,
                    cy + 19,
                    on ? -8592501 : -7497813,
                    true);
            } else {
                drawCenteredString(
                    fontRendererObj,
                    StatCollector.translateToLocal("scc.module.quick.title"),
                    cx,
                    cy - 8,
                    -9448193);
                drawSmall(StatCollector.translateToLocal("scc.module.quick.hint"), cx, cy + 4, -7497813, true);
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, oldLightX, oldLightY);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, oldTexture);
        }
    }

    private static int[] scaled(int[] point, int cx, int cy, float elapsed) {
        float scale = 0.6F + 0.4F * elapsed;
        return new int[] { cx + Math.round((point[0] - cx) * scale), cy + Math.round((point[1] - cy) * scale) };
    }

    private void drawSmall(String text, int centerX, int y, int color, boolean centered) {
        if (text == null || text.isEmpty()) {
            return;
        }
        float scale = 0.75F;
        int maxWidth = 74;
        int width = Math.round(fontRendererObj.getStringWidth(text) * scale);
        if (width > maxWidth) {
            scale = scale * maxWidth / width;
        }
        GL11.glPushMatrix();
        GL11.glTranslatef(centerX - fontRendererObj.getStringWidth(text) * scale / 2.0F, y, 0.0F);
        GL11.glScalef(scale, scale, 1.0F);
        fontRendererObj.drawString(text, 0, 0, color, false);
        GL11.glPopMatrix();
    }

    private static String key(ModuleHud.Active active) {
        return active.where + ":" + active.module.id;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton == 1) {
            mc.displayGuiScreen(null);
            return;
        }
        if (mouseButton == 0 && hovered >= 0 && hovered < entries.size()) {
            toggle(entries.get(hovered));
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    private void toggle(ModuleHud.Active active) {
        EntityPlayer player = mc == null ? null : mc.thePlayer;
        if (player == null) {
            return;
        }
        boolean changed = GearModules.apply(active.gear, ModuleActionMessage.TOGGLE, active.module, 0);
        GearNetwork.sendModuleAction(active.where, ModuleActionMessage.TOGGLE, active.module.ordinal(), 0);
        if (changed) {
            ModuleSounds.toggle(GearModules.on(active.gear, active.module));
            pulse.put(key(active), Long.valueOf(Minecraft.getSystemTime()));
        } else {
            ModuleSounds.refused();
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE || keyCode != 0 && ModuleHud.MODULE_MENU.getKeyCode() != 0
            && keyCode == ModuleHud.MODULE_MENU.getKeyCode()) {
            mc.displayGuiScreen(null);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    public List<ModuleHud.Active> entries() {
        return entries;
    }

    @Override
    public ItemStack itemUnderMouse(int mouseX, int mouseY) {
        if (hovered < 0 || hovered >= entries.size()) {
            return null;
        }
        ModuleHud.Active active = entries.get(hovered);
        if (active == null || active.module == null) {
            return null;
        }
        return new ItemStack(GearModules.item(active.module));
    }

    public int hovered() {
        return hovered;
    }
}
