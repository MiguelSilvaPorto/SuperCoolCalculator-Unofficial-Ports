package io.github.miguelsilvaporto.sccport.sky.client;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import io.github.miguelsilvaporto.sccport.client.SolidIcon;
import io.github.miguelsilvaporto.sccport.sky.SkyRendererIds;
import io.github.miguelsilvaporto.sccport.sky.SkyWorld;
import io.github.miguelsilvaporto.sccport.sky.TileEntitySkyHarvester;
import io.github.miguelsilvaporto.sccport.sky.TileEntityStarQuarry;

/** Registers the Overworld sky renderer and keeps client sky helpers in sync with worlds. */
public final class SkyClient {

    private static boolean initialized;

    private SkyClient() {}

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        int renderId = RenderingRegistry.getNextAvailableRenderId();
        SkyRendererIds.RENDER = renderId;
        SolidIcon.register(new SkyBlockRenderer(renderId));
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntitySkyHarvester.class, new SkyHarvesterRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityStarQuarry.class, new StarQuarryRenderer());
        MinecraftForge.EVENT_BUS.register(new Events());
        MinecraftForge.EVENT_BUS.register(new QuarrySurveyOverlay());
        for (Object each : net.minecraft.item.Item.itemRegistry) {
            String model = each instanceof io.github.miguelsilvaporto.sccport.sky.QuarrySurveyItem
                ? "quarry_survey_tool"
                : each instanceof io.github.miguelsilvaporto.sccport.sky.StarChartItem ? "star_chart"
                    : each instanceof io.github.miguelsilvaporto.sccport.cosmos.ItemStarLogbook ? "star_logbook" : null;
            if (model != null) {
                io.github.miguelsilvaporto.sccport.client.itemmodel.ItemModelClient
                    .register((net.minecraft.item.Item) each, "item/" + model);
            }
        }
    }

    public static final class Events {

        @SubscribeEvent
        public void onWorldLoad(WorldEvent.Load event) {
            if (event.world == null || !event.world.isRemote || event.world.provider == null) {
                return;
            }
            if (SkyWorld.isSkyWorld(event.world) && event.world.provider.getSkyRenderer() == null) {
                event.world.provider.setSkyRenderer(new StarSkyRenderer());
            }
        }

        @SubscribeEvent
        public void onWorldUnload(WorldEvent.Unload event) {
            if (event.world != null && event.world.isRemote) {
                HarvesterGlow.clear();
            }
        }
    }
}
