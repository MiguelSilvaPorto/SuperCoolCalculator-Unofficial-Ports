/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client bootstrap of the cost calculator: key bindings, screen open helpers and events.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Client side registration and opening helpers of the cost calculator. */
@SideOnly(Side.CLIENT)
public final class CalculatorClient {

    private CalculatorClient() {}

    public static void init() {
        ClientRegistry.registerKeyBinding(CalculatorKeys.OPEN);
        ClientRegistry.registerKeyBinding(CalculatorKeys.SEARCH);
        CalculatorClientEvents events = new CalculatorClientEvents();
        MinecraftForge.EVENT_BUS.register(events);
        FMLCommonHandler.instance()
            .bus()
            .register(events);
    }

    /** Opens the cost calculator for the given item, returning to {@code parent} on close. */
    public static void openCalculator(ItemStack stack, GuiScreen parent) {
        if (stack == null || stack.getItem() == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null) {
            mc.displayGuiScreen(new CalculatorScreen(stack, parent));
        }
    }
}
