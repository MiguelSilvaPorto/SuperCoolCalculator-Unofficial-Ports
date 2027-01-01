/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client tick listener for the wireless magnet toggle key.
 */
package io.github.miguelsilvaporto.sccport.wireless.client;

import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MovingObjectPosition;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;
import io.github.miguelsilvaporto.sccport.terminal.client.TerminalClientConfig;
import io.github.miguelsilvaporto.sccport.wireless.WirelessAccess;
import io.github.miguelsilvaporto.sccport.wireless.network.WirelessNetwork;
import io.github.miguelsilvaporto.sccport.wireless.network.WirelessPickMessage;
import io.github.miguelsilvaporto.sccport.wireless.network.WirelessToolMessage;

/** Sends the magnet toggle action when its key is pressed. */
@SideOnly(Side.CLIENT)
public final class WirelessClientEvents {

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event == null || event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null) {
            return;
        }
        HotbarLocks.tick(mc);
        while (WirelessKeys.TOGGLE_MAGNET.isPressed()) {
            WirelessNetwork.sendToServer(new WirelessToolMessage(WirelessToolMessage.TOGGLE_MAGNET), mc.thePlayer);
        }
    }

    @SubscribeEvent
    public void onMouse(InputEvent.MouseInputEvent event) {
        if (Mouse.getEventButtonState()) {
            pressed(Mouse.getEventButton() - 100);
        }
    }

    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        if (Keyboard.getEventKeyState() && !Keyboard.isRepeatEvent()) {
            pressed(Keyboard.getEventKey());
        }
    }

    /** The pick block key: a block that the player has not comes from the network, in the air the hand is stored. */
    private static void pressed(int key) {
        Minecraft mc = Minecraft.getMinecraft();
        if (key != mc.gameSettings.keyBindPickBlock.getKeyCode() || mc.currentScreen != null
            || mc.thePlayer == null
            || mc.theWorld == null
            || WirelessAccess.findAny(mc.thePlayer) == null) {
            return;
        }
        TerminalPreferences preferences = TerminalClientConfig.get();
        MovingObjectPosition aim = mc.objectMouseOver;
        if (aim == null || aim.typeOfHit == MovingObjectPosition.MovingObjectType.MISS) {
            boolean creative = mc.thePlayer.capabilities.isCreativeMode && !mc.thePlayer.isSneaking();
            if (preferences.isWirelessStoreAir() && !creative
                && !mc.thePlayer.isUsingItem()
                && mc.thePlayer.getCurrentEquippedItem() != null) {
                WirelessNetwork.sendToServer(new WirelessPickMessage(null, false, 0, true), mc.thePlayer);
            }
            return;
        }
        if (!preferences.isWirelessPick() || mc.thePlayer.capabilities.isCreativeMode
            || aim.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            return;
        }
        ItemStack wanted;
        try {
            wanted = mc.theWorld.getBlock(aim.blockX, aim.blockY, aim.blockZ)
                .getPickBlock(aim, mc.theWorld, aim.blockX, aim.blockY, aim.blockZ, mc.thePlayer);
        } catch (RuntimeException broken) {
            return; // a block of another mod
        }
        if (wanted == null || wanted.getItem() == null) {
            return;
        }
        for (ItemStack own : mc.thePlayer.inventory.mainInventory) {
            if (own != null && own.isItemEqual(wanted)) {
                return;
            }
        }
        WirelessNetwork.sendToServer(
            new WirelessPickMessage(
                wanted,
                preferences.isWirelessPickOrder(),
                preferences.getPickLockedSlots(),
                preferences.isPickKeepTools()),
            mc.thePlayer);
    }
}
