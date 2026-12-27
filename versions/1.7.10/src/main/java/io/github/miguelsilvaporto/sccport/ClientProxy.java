package io.github.miguelsilvaporto.sccport;

import cpw.mods.fml.client.registry.RenderingRegistry;
import io.github.miguelsilvaporto.sccport.block.CableRendererIds;
import io.github.miguelsilvaporto.sccport.client.CableRenderer;

/** Client side of the proxy split: registers the cable/connector block renderer. */
public class ClientProxy extends CommonProxy {

    @Override
    public void preInit() {
        int renderId = RenderingRegistry.getNextAvailableRenderId();
        CableRendererIds.cable = renderId;
        CableRendererIds.connector = renderId;
        RenderingRegistry.registerBlockHandler(renderId, new CableRenderer(renderId));
    }
}
