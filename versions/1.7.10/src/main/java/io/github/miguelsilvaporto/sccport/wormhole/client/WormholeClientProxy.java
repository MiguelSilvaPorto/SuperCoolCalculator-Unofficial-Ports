/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client proxy and render registration of the wormhole feature.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole.client;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.SolidIcon;
import io.github.miguelsilvaporto.sccport.wormhole.BlockWormholeGate;
import io.github.miguelsilvaporto.sccport.wormhole.ContainerWormholeGate;
import io.github.miguelsilvaporto.sccport.wormhole.TileEntityWormholeGate;
import io.github.miguelsilvaporto.sccport.wormhole.WormholeCommonProxy;
import io.github.miguelsilvaporto.sccport.wormhole.WormholeMod;
import io.github.miguelsilvaporto.sccport.wormhole.WormholePortalEntity;
import io.github.miguelsilvaporto.sccport.wormhole.WormholeWindowMessage;

/** Client side proxy of scc_wormhole; loaded only on the physical client. */
@SideOnly(Side.CLIENT)
public class WormholeClientProxy extends WormholeCommonProxy {

    private static final Map<Integer, WormholeWindowMessage> PENDING = new HashMap<Integer, WormholeWindowMessage>();

    @Override
    public void preInit() {
        io.github.miguelsilvaporto.sccport.client.itemmodel.ItemModelClient
            .register(WormholeMod.wormholeRemote, "item/wormhole_remote");
        BlockWormholeGate.renderId = RenderingRegistry.getNextAvailableRenderId();
        SolidIcon.register(new WormholeGateRenderer(BlockWormholeGate.renderId));
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityWormholeGate.class, new WormholeRiftRenderer());
        RenderingRegistry.registerEntityRenderingHandler(WormholePortalEntity.class, new WormholePortalRenderer());
        FMLCommonHandler.instance()
            .bus()
            .register(new WormholeClickClient());
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        PENDING.clear();
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (player == null || world == null) {
            return null;
        }
        if (id == WormholeMod.GUI_GATE || id == WormholeMod.GUI_REMOTE) {
            ContainerWormholeGate container = new ContainerWormholeGate(world, x, y, z, id == WormholeMod.GUI_REMOTE);
            return new GuiWormholeGate(container, player.inventory);
        }
        return null;
    }

    @Override
    public void gateParticles(World world, int x, int y, int z, Random random, int color) {
        WormholeFx.gateParticles(world, x, y, z, random, color);
    }

    @Override
    public void portalClientTick(WormholePortalEntity portal) {
        WormholeFx.portalTick(portal);
    }

    @Override
    public void handleWindow(final WormholeWindowMessage message) {
        if (message == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null) {
            return;
        }
        minecraft.func_152344_a(new Runnable() {

            @Override
            public void run() {
                applyWindow(message);
            }
        });
    }

    private static void applyWindow(WormholeWindowMessage message) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null) {
            return;
        }
        Container open = minecraft.thePlayer.openContainer;
        if (open instanceof ContainerWormholeGate && open.windowId == message.windowId()) {
            ((ContainerWormholeGate) open).applyWindow(message);
        } else {
            PENDING.put(Integer.valueOf(message.windowId()), message);
        }
    }

    /** Called by the window from updateScreen until its window id is assigned. */
    static void applyPending(ContainerWormholeGate container) {
        if (container == null) {
            return;
        }
        WormholeWindowMessage message = PENDING.remove(Integer.valueOf(container.windowId));
        if (message != null) {
            container.applyWindow(message);
        }
    }
}
