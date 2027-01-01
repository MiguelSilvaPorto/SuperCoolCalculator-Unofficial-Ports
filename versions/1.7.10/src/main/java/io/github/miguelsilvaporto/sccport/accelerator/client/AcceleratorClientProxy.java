package io.github.miguelsilvaporto.sccport.accelerator.client;

import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.accelerator.AcceleratorCommonProxy;
import io.github.miguelsilvaporto.sccport.accelerator.AcceleratorRendererIds;
import io.github.miguelsilvaporto.sccport.client.SolidIcon;

/** Client setup: the Job Accelerator block renderer. */
@SideOnly(Side.CLIENT)
public class AcceleratorClientProxy extends AcceleratorCommonProxy {

    @Override
    public void preInit() {
        int renderId = RenderingRegistry.getNextAvailableRenderId();
        AcceleratorRendererIds.RENDER = renderId;
        SolidIcon.register(new AcceleratorRenderer(renderId));
    }
}
