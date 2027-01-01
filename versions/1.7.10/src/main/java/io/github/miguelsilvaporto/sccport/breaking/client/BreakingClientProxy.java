package io.github.miguelsilvaporto.sccport.breaking.client;

import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.breaking.BreakingCommonProxy;
import io.github.miguelsilvaporto.sccport.breaking.BreakingRendererIds;
import io.github.miguelsilvaporto.sccport.client.SolidIcon;

/** Client setup: custom Breaking Calculator block renderer. */
@SideOnly(Side.CLIENT)
public class BreakingClientProxy extends BreakingCommonProxy {

    @Override
    public void preInit() {
        int renderId = RenderingRegistry.getNextAvailableRenderId();
        BreakingRendererIds.RENDER = renderId;
        SolidIcon.register(new BreakingCalculatorRenderer(renderId));
    }
}
