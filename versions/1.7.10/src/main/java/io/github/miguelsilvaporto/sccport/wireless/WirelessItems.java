package io.github.miguelsilvaporto.sccport.wireless;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;

import cpw.mods.fml.common.registry.GameRegistry;

/** Registers the two wireless terminal items. */
public final class WirelessItems {

    public static final Item WIRELESS_TERMINAL = new WirelessTerminalItem(false);
    public static final Item WIRELESS_CRAFTING_TERMINAL = new WirelessTerminalItem(true);

    private WirelessItems() {}

    public static void register(CreativeTabs tab) {
        WIRELESS_TERMINAL.setCreativeTab(tab);
        WIRELESS_CRAFTING_TERMINAL.setCreativeTab(tab);
        GameRegistry.registerItem(WIRELESS_TERMINAL, "wireless_terminal");
        GameRegistry.registerItem(WIRELESS_CRAFTING_TERMINAL, "wireless_crafting_terminal");
    }
}
