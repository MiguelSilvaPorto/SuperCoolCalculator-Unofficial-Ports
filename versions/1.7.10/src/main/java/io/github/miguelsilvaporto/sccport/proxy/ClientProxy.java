package io.github.miguelsilvaporto.sccport.proxy;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;

import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal;
import io.github.miguelsilvaporto.sccport.block.CableRendererIds;
import io.github.miguelsilvaporto.sccport.block.PlacementGuess;
import io.github.miguelsilvaporto.sccport.client.CableRenderer;
import io.github.miguelsilvaporto.sccport.terminal.client.GuiTerminal;
import io.github.miguelsilvaporto.sccport.terminal.client.SccSoundGate;
import io.github.miguelsilvaporto.sccport.terminal.client.TerminalBlockRenderer;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalDeltaMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalLayoutSyncMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalListMessage;

/** Client side GUI factory, block renderer and terminal message bridge. */
@SideOnly(Side.CLIENT)
public class ClientProxy extends CommonProxy {

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id == SccPort.GUI_TERMINAL) {
            return new GuiTerminal(player, x, y, z);
        }
        return null;
    }

    @Override
    public void preInit() {
        int cableId = RenderingRegistry.getNextAvailableRenderId();
        CableRendererIds.cable = cableId;
        CableRendererIds.connector = cableId;
        RenderingRegistry.registerBlockHandler(cableId, new CableRenderer(cableId));
        FMLCommonHandler.instance()
            .bus()
            .register(this);

        int renderId = RenderingRegistry.getNextAvailableRenderId();
        BlockStorageTerminal.renderId = renderId;
        RenderingRegistry.registerBlockHandler(new TerminalBlockRenderer(renderId));
        MinecraftForge.EVENT_BUS.register(SccSoundGate.INSTANCE);
    }

    @Override
    public void handleTerminalList(TerminalListMessage message) {
        GuiTerminal gui = activeTerminal(message.getX(), message.getY(), message.getZ());
        if (gui != null) {
            gui.handleListMessage(message);
        }
    }

    @Override
    public void handleTerminalDelta(TerminalDeltaMessage message) {
        GuiTerminal gui = activeTerminal(message.getX(), message.getY(), message.getZ());
        if (gui != null) {
            gui.handleDeltaMessage(message);
        }
    }

    @Override
    public void handleTerminalLayout(TerminalLayoutSyncMessage message) {
        GuiTerminal gui = activeTerminal(message.getX(), message.getY(), message.getZ());
        if (gui != null) {
            gui.handleLayoutMessage(message);
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            PlacementGuess.tick(Minecraft.getMinecraft().theWorld, System.currentTimeMillis());
        }
    }

    private static GuiTerminal activeTerminal(int x, int y, int z) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null || !(mc.currentScreen instanceof GuiTerminal)) {
            return null;
        }
        GuiTerminal gui = (GuiTerminal) mc.currentScreen;
        return gui.matchesTerminal(x, y, z) ? gui : null;
    }
}
