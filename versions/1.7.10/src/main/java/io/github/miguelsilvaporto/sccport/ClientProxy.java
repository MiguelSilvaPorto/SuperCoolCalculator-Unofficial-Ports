package io.github.miguelsilvaporto.sccport;

import net.minecraft.client.Minecraft;

import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.miguelsilvaporto.sccport.block.CableRendererIds;
import io.github.miguelsilvaporto.sccport.block.PlacementGuess;
import io.github.miguelsilvaporto.sccport.client.CableRenderer;
import io.github.miguelsilvaporto.sccport.client.gear.GearClient;

/** Client side of the proxy split: registers the cable/connector block renderer. */
public class ClientProxy extends CommonProxy {

    @Override
    public void preInit() {
        super.preInit();
        GearClient.init();
        int renderId = RenderingRegistry.getNextAvailableRenderId();
        CableRendererIds.cable = renderId;
        CableRendererIds.connector = renderId;
        RenderingRegistry.registerBlockHandler(renderId, new CableRenderer(renderId));
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            PlacementGuess.tick(Minecraft.getMinecraft().theWorld, System.currentTimeMillis());
        }
    }
}
