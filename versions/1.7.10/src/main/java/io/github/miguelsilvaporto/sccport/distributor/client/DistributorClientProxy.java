package io.github.miguelsilvaporto.sccport.distributor.client;

import net.minecraftforge.common.MinecraftForge;

import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.SolidIcon;
import io.github.miguelsilvaporto.sccport.distributor.DistributorCommonProxy;
import io.github.miguelsilvaporto.sccport.distributor.DistributorRendererIds;

/** Client setup: custom block renderer and the world overlay. */
@SideOnly(Side.CLIENT)
public class DistributorClientProxy extends DistributorCommonProxy {

    @Override
    public void preInit() {
        int renderId = RenderingRegistry.getNextAvailableRenderId();
        DistributorRendererIds.RENDER = renderId;
        SolidIcon.register(new DistributorRenderer(renderId));
        MinecraftForge.EVENT_BUS.register(new DistributorOverlay());
    }
}
