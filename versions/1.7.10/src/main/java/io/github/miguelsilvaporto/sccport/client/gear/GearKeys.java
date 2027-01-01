/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), client/gear/ExoClient.java and StarWingsClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.gear;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;

import org.lwjgl.input.Keyboard;

import cpw.mods.fml.client.registry.ClientRegistry;
import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.GearNetwork;
import io.github.miguelsilvaporto.sccport.gear.GearScreens;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;

/** Keys of the worn suit: its settings, the gravity boots and the flight mode of the wings. */
public final class GearKeys {

    public static final KeyBinding SETTINGS = key("key.scc.exo_settings");
    public static final KeyBinding GRAVITY = key("key.scc.exo_gravity");
    public static final KeyBinding WINGS = key("key.scc.exo_wings");

    private static final int CHEST = GearScreens.ARMOR_BASE + 1;
    private static final int FEET = GearScreens.ARMOR_BASE + 3;

    private GearKeys() {}

    private static KeyBinding key(String name) {
        return new KeyBinding(name, Keyboard.KEY_NONE, "key.categories.scc");
    }

    static void register() {
        ClientRegistry.registerKeyBinding(SETTINGS);
        ClientRegistry.registerKeyBinding(GRAVITY);
        ClientRegistry.registerKeyBinding(WINGS);
    }

    static void tick(Minecraft mc) {
        if (mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        while (SETTINGS.isPressed()) {
            if (mc.currentScreen == null) {
                ExoScreen.open();
            }
        }
        while (GRAVITY.isPressed()) {
            toggleGravity(mc);
        }
        while (WINGS.isPressed()) {
            switchWings(mc);
        }
    }

    static void toggleGravity(Minecraft mc) {
        ItemStack boots = GearScreens.stack(mc.thePlayer, FEET);
        if (!StellarGear.isGear(boots) || !StellarGear.unlocked(boots, GearEffect.GRAVITY_BOOTS)) {
            return;
        }
        send(boots, FEET, GearEffect.GRAVITY_BOOTS.ordinal());
        SccNotices.actionBar(
            mc.thePlayer,
            "scc.gear.msg.toggled",
            GearEffect.GRAVITY_BOOTS.title(),
            new ChatComponentTranslation(
                StellarGear.active(boots, GearEffect.GRAVITY_BOOTS) ? "scc.gear.ui.on" : "scc.gear.ui.off"));
    }

    static void switchWings(Minecraft mc) {
        ItemStack chest = GearScreens.stack(mc.thePlayer, CHEST);
        if (!StellarGear.isGear(chest) || !StellarGear.hasWings(chest)) {
            SccNotices.actionBar(mc.thePlayer, "scc.gear.msg.wings.none");
            return;
        }
        send(chest, CHEST, StellarGear.ACT_WINGS_MODE);
        SccNotices.actionBar(
            mc.thePlayer,
            "scc.gear.msg.wings",
            new ChatComponentTranslation(
                StellarGear.wingsElytra(chest) ? "scc.gear.ui.wings.elytra" : "scc.gear.ui.wings.creative"));
    }

    private static void send(ItemStack stack, int where, int action) {
        StellarGear.apply(stack, action);
        GearNetwork.sendAction(where, action);
    }
}
