/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client key handling adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/SccClientEvents.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.ModNetwork;
import io.github.miguelsilvaporto.sccport.parts.ItemWrench;
import io.github.miguelsilvaporto.sccport.parts.client.WrenchRadialScreen;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;
import io.github.miguelsilvaporto.sccport.terminal.client.TerminalClientConfig;

/** Reads SCC key bindings and applies their client-side actions. */
@SideOnly(Side.CLIENT)
public final class SccKeyHandler {

    private int wirelessCooldown;

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event == null || event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        while (consume(SccKeyMappings.TOGGLE_ANIMATIONS)) {
            TerminalPreferences prefs = TerminalClientConfig.get();
            boolean value = toggleAnimations(prefs);
            TerminalClientConfig.save();
            announce(mc, "scc.settings.starAnimations", value);
        }
        while (consume(SccKeyMappings.TOGGLE_SOUNDS)) {
            TerminalPreferences prefs = TerminalClientConfig.get();
            boolean value = toggleSounds(prefs);
            TerminalClientConfig.save();
            announce(mc, "scc.settings.sounds", value);
        }
        while (consume(SccKeyMappings.WRENCH_MENU)) {
            if (mc.currentScreen == null && isHoldingWrench(mc)) {
                mc.displayGuiScreen(new WrenchRadialScreen());
            }
        }
        boolean wireless = false;
        boolean wirelessCrafting = false;
        while (consume(SccKeyMappings.WIRELESS)) {
            wireless = true;
        }
        while (consume(SccKeyMappings.WIRELESS_CRAFTING)) {
            wirelessCrafting = true;
        }
        if (wirelessCooldown > 0) {
            wirelessCooldown--;
        } else if ((wireless || wirelessCrafting) && mc.currentScreen == null) {
            wirelessCooldown = 10;
            ModNetwork.sendWirelessOpen(wirelessCrafting && !wireless);
        }
    }

    static boolean isHoldingWrench(Minecraft mc) {
        if (mc == null || mc.thePlayer == null) {
            return false;
        }
        net.minecraft.item.ItemStack held = mc.thePlayer.getCurrentEquippedItem();
        return held != null && held.getItem() instanceof ItemWrench;
    }

    static boolean toggleAnimations(TerminalPreferences prefs) {
        if (prefs == null) {
            return false;
        }
        boolean value = !prefs.isStarAnimations();
        prefs.setStarAnimations(value);
        return value;
    }

    static boolean toggleSounds(TerminalPreferences prefs) {
        if (prefs == null) {
            return false;
        }
        boolean value = !prefs.isSounds();
        prefs.setSounds(value);
        return value;
    }

    static boolean consume(KeyBinding key) {
        return key != null && key.isPressed();
    }

    static void announce(Minecraft mc, String key, boolean on) {
        if (mc == null || mc.thePlayer == null) {
            return;
        }
        ChatComponentTranslation name = new ChatComponentTranslation(key);
        ChatComponentTranslation value = new ChatComponentTranslation(on ? "scc.settings.on" : "scc.settings.off");
        ChatComponentText line = new ChatComponentText("");
        line.appendSibling(name);
        line.appendText(": ");
        line.appendSibling(value);
        mc.thePlayer.addChatMessage(line);
    }
}
