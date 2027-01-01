/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client setup of the Logic Calculator: renderer, editor payload dispatch and overlay hooks.
 * Lives in logic/client so the dedicated server never loads client classes.
 */
package io.github.miguelsilvaporto.sccport.logic.client;

import net.minecraftforge.common.MinecraftForge;

import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.SolidIcon;
import io.github.miguelsilvaporto.sccport.logic.LogicCommonProxy;
import io.github.miguelsilvaporto.sccport.logic.LogicRendererIds;

/** Client proxy of scc_logic. */
@SideOnly(Side.CLIENT)
public class LogicClientProxy extends LogicCommonProxy {

    @Override
    public void preInit() {
        int renderId = RenderingRegistry.getNextAvailableRenderId();
        LogicRendererIds.RENDER = renderId;
        SolidIcon.register(new LogicCalculatorRenderer(renderId));
        FMLCommonHandler.instance()
            .bus()
            .register(new LogicClientBridge());
        MinecraftForge.EVENT_BUS.register(new LogicHud());
    }

    @Override
    public void receivePayload(int x, int y, int z, int mode, String text, String extra) {
        LogicClientBridge.receive(x, y, z, mode, text, extra);
    }
}
