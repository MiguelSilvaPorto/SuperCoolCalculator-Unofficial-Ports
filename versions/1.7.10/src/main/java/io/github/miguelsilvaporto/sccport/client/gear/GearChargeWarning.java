/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Low charge warning adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * client/gear/GearChargeWarning.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.gear;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.gear.GearChargeRules;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.sound.SoundCues;
import io.github.miguelsilvaporto.sccport.sound.client.FxSounds;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;
import io.github.miguelsilvaporto.sccport.terminal.client.TerminalClientConfig;

/**
 * Checks the worn Exo armour and the held hand every 20 ticks. A Stellar gear piece below 10 %
 * charge warns once (chat notice + note chime 0.35/1.4); it is re-armed only after reaching 25 %.
 * Creative mode and the gearChargeWarning setting disable the warning completely.
 */
@SideOnly(Side.CLIENT)
public final class GearChargeWarning {

    public static final float LOW = GearChargeRules.LOW;
    public static final float RESET = GearChargeRules.RESET;

    private static final GearChargeRules RULES = new GearChargeRules();
    private static int ticks;

    private GearChargeWarning() {}

    public static void clear() {
        RULES.clear();
        ticks = 0;
    }

    public static void tick(Minecraft mc) {
        if (mc == null) {
            return;
        }
        if (++ticks % 20 != 0) {
            return;
        }
        EntityPlayer player = mc.thePlayer;
        if (player == null) {
            RULES.clear();
            return;
        }
        if (player.capabilities != null && player.capabilities.isCreativeMode) {
            // Original leaves WARNED untouched in creative mode and when the setting is off.
            return;
        }
        if (!settingOn()) {
            return;
        }
        ItemStack[] armor = player.inventory.armorInventory;
        check(player, "head", armor.length > 3 ? armor[3] : null);
        check(player, "chest", armor.length > 2 ? armor[2] : null);
        check(player, "legs", armor.length > 1 ? armor[1] : null);
        check(player, "feet", armor.length > 0 ? armor[0] : null);
        check(player, "mainhand", player.getCurrentEquippedItem());
    }

    public static boolean watched(ItemStack stack) {
        // Original: StellarGear.isGear || StarGadgets.isPowered. Gadgets are not built in this port.
        return StellarGear.isGear(stack);
    }

    private static void check(EntityPlayer player, String slot, ItemStack stack) {
        if (stack == null || !watched(stack)) {
            return;
        }
        int capacity = StellarGear.capacity(stack);
        if (capacity <= 0) {
            return;
        }
        float ratio = GearChargeRules.ratio(StellarGear.energy(stack), capacity);
        String key = GearChargeRules.key(slot, itemName(stack));
        if (RULES.update(key, ratio)) {
            warn(player, stack, Math.round(ratio * 100.0F));
        }
    }

    private static String itemName(ItemStack stack) {
        Item item = stack.getItem();
        if (item == null) {
            return "";
        }
        Object name = Item.itemRegistry.getNameForObject(item);
        return name == null ? item.getClass()
            .getName() : name.toString();
    }

    private static boolean settingOn() {
        try {
            TerminalPreferences preferences = TerminalClientConfig.get();
            return preferences.isGearChargeWarning();
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static void warn(EntityPlayer player, ItemStack stack, int percent) {
        FxSounds.playUi(SoundCues.CHARGE_WARNING_CHIME);
        player.addChatMessage(
            new ChatComponentTranslation("scc.msg.gear.lowcharge", stack.getDisplayName(), Integer.valueOf(percent)));
    }
}
