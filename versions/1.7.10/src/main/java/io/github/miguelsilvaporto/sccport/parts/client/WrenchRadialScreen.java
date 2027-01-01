/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wrench radial menu adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/WrenchRadialScreen.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.ModNetwork;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.client.SccKeyMappings;
import io.github.miguelsilvaporto.sccport.parts.ItemWrench;
import io.github.miguelsilvaporto.sccport.parts.WrenchModeMessage;

/** Radial menu for selecting the SCC wrench mode. */
@SideOnly(Side.CLIENT)
public class WrenchRadialScreen extends GuiScreen {

    private static final RenderItem RENDER_ITEM = new RenderItem();

    private final List<ItemStack> icons = new ArrayList<ItemStack>();
    private final List<String> ids = new ArrayList<String>();
    private int hovered = -1;
    private int ticks;

    public WrenchRadialScreen() {
        buildEntries();
    }

    private void buildEntries() {
        icons.clear();
        ids.clear();
        // Default SCC wrench mode.
        ItemStack self = null;
        ItemStack held = Minecraft.getMinecraft() != null && Minecraft.getMinecraft().thePlayer != null
            ? Minecraft.getMinecraft().thePlayer.getCurrentEquippedItem()
            : null;
        if (held != null && held.getItem() instanceof ItemWrench) {
            self = new ItemStack(held.getItem(), 1, 0);
        }
        if (self == null) {
            // fallback: find SCC wrench
            for (Object obj : Item.itemRegistry) {
                if (obj instanceof ItemWrench) {
                    self = new ItemStack((Item) obj, 1, 0);
                    break;
                }
            }
        }
        if (self != null) {
            icons.add(self);
            ids.add("");
        }
        for (Object obj : Item.itemRegistry) {
            if (!(obj instanceof Item)) {
                continue;
            }
            Item item = (Item) obj;
            if (item instanceof ItemWrench) {
                continue;
            }
            String name = Item.itemRegistry.getNameForObject(item);
            if (name == null) {
                continue;
            }
            String lower = name.toLowerCase();
            if (!lower.contains("wrench")) {
                continue;
            }
            icons.add(new ItemStack(item, 1, 0));
            ids.add(name);
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void updateScreen() {
        ticks++;
        if (ticks < 2) {
            return;
        }
        int key = SccKeyMappings.WRENCH_MENU.getKeyCode();
        if (key > 0 && !Keyboard.isKeyDown(key)) {
            confirm();
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            this.mc.displayGuiScreen(null);
            return;
        }
        if (keyCode == SccKeyMappings.WRENCH_MENU.getKeyCode() && keyCode > 0) {
            confirm();
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button == 0 && hovered >= 0) {
            send(hovered);
            this.mc.displayGuiScreen(null);
            return;
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int state) {
        // Mouse release confirms like original radial when key was held.
        if (state == 0 && ticks >= 2) {
            int key = SccKeyMappings.WRENCH_MENU.getKeyCode();
            if (key > 0 && !Keyboard.isKeyDown(key) && hovered >= 0) {
                confirm();
                return;
            }
        }
        super.mouseMovedOrUp(mouseX, mouseY, state);
    }

    private void confirm() {
        if (hovered >= 0) {
            send(hovered);
        }
        this.mc.displayGuiScreen(null);
    }

    private void send(int index) {
        if (index < 0 || index >= ids.size()) {
            return;
        }
        String id = ids.get(index);
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null) {
            return;
        }
        ItemStack held = mc.thePlayer.getCurrentEquippedItem();
        if (held != null && held.getItem() instanceof ItemWrench) {
            ItemWrench.setMode(held, id);
        }
        NetworkMessageGuard.sendToServer(ModNetwork.channel, new WrenchModeMessage(id), mc.thePlayer);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        int cx = this.width / 2;
        int cy = this.height / 2;
        hovered = indexAt(mouseX, mouseY, cx, cy);
        int count = icons.size();
        float radius = 54F;
        for (int i = 0; i < count; i++) {
            double angle = Math.toRadians((360.0D * i / Math.max(1, count)) - 90.0D);
            int x = cx + (int) Math.round(Math.cos(angle) * radius) - 8;
            int y = cy + (int) Math.round(Math.sin(angle) * radius) - 8;
            boolean over = hovered == i;
            int box = over ? 0x80FFD966 : 0x60303030;
            drawRect(x - 4, y - 4, x + 20, y + 20, box);
            drawItem(icons.get(i), x, y);
        }
        String label = labelFor(hovered);
        drawCenteredString(this.fontRendererObj, label, cx, cy - 4, 0xFFFFFF);
        String hint = net.minecraft.util.StatCollector.translateToLocal("scc.gui.wrench.hint");
        drawCenteredString(this.fontRendererObj, hint, cx, this.height - 24, 0xAAAAAA);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private String labelFor(int index) {
        if (index >= 0 && index < icons.size()) {
            ItemStack stack = icons.get(index);
            if (stack != null) {
                if (index == 0) {
                    return net.minecraft.util.StatCollector.translateToLocal("scc.gui.wrench.default");
                }
                return stack.getDisplayName();
            }
        }
        ItemStack held = Minecraft.getMinecraft() != null && Minecraft.getMinecraft().thePlayer != null
            ? Minecraft.getMinecraft().thePlayer.getCurrentEquippedItem()
            : null;
        String name = ItemWrench.modeName(held);
        if (name == null || name.isEmpty()) {
            return net.minecraft.util.StatCollector.translateToLocal("scc.gui.wrench.default");
        }
        return name;
    }

    private int indexAt(int mouseX, int mouseY, int cx, int cy) {
        int count = icons.size();
        float radius = 54F;
        for (int i = 0; i < count; i++) {
            double angle = Math.toRadians((360.0D * i / Math.max(1, count)) - 90.0D);
            int x = cx + (int) Math.round(Math.cos(angle) * radius) - 8;
            int y = cy + (int) Math.round(Math.sin(angle) * radius) - 8;
            if (mouseX >= x - 4 && mouseX < x + 20 && mouseY >= y - 4 && mouseY < y + 20) {
                return i;
            }
        }
        // center = default
        int dx = mouseX - cx;
        int dy = mouseY - cy;
        if (dx * dx + dy * dy < 18 * 18) {
            return icons.isEmpty() ? -1 : 0;
        }
        return -1;
    }

    private void drawItem(ItemStack stack, int x, int y) {
        if (stack == null) {
            return;
        }
        ItemLight.gui();
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        RENDER_ITEM.renderItemAndEffectIntoGUI(this.fontRendererObj, this.mc.getTextureManager(), stack, x, y);
        RenderHelper.disableStandardItemLighting();
    }
}
