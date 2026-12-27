/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client proxy of the terminal additions: block renderers and GUI screens. Only loaded on
 * the physical client through @SidedProxy.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.BlockMonitor;
import io.github.miguelsilvaporto.sccport.terminal.BlockNetworkAntenna;
import io.github.miguelsilvaporto.sccport.terminal.BlockTerminalPanel;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessReceiver;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessTransmitter;
import io.github.miguelsilvaporto.sccport.terminal.TerminalCommonProxy;
import io.github.miguelsilvaporto.sccport.terminal.TerminalGuiHandler;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityMonitor;
import io.github.miguelsilvaporto.sccport.terminal.network.CraftingGridSyncMessage;

/** Client side proxy of scc_terminals. */
@SideOnly(Side.CLIENT)
public class TerminalClientProxy extends TerminalCommonProxy {

    @Override
    public void preInit() {
        super.preInit();
        int panelId = RenderingRegistry.getNextAvailableRenderId();
        BlockTerminalPanel.renderId = panelId;
        RenderingRegistry.registerBlockHandler(new TerminalPanelRenderer(panelId));

        int antennaId = RenderingRegistry.getNextAvailableRenderId();
        BlockNetworkAntenna.renderId = antennaId;
        RenderingRegistry.registerBlockHandler(new WirelessBlockRenderer(antennaId, WirelessBlockRenderer.ANTENNA));

        int transmitterId = RenderingRegistry.getNextAvailableRenderId();
        BlockWirelessTransmitter.renderId = transmitterId;
        RenderingRegistry
            .registerBlockHandler(new WirelessBlockRenderer(transmitterId, WirelessBlockRenderer.TRANSMITTER));

        int receiverId = RenderingRegistry.getNextAvailableRenderId();
        BlockWirelessReceiver.renderId = receiverId;
        RenderingRegistry.registerBlockHandler(new WirelessBlockRenderer(receiverId, WirelessBlockRenderer.RECEIVER));

        int monitorId = RenderingRegistry.getNextAvailableRenderId();
        BlockMonitor.renderId = monitorId;
        RenderingRegistry.registerBlockHandler(new MonitorBlockRenderer(monitorId));
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityMonitor.class, new MonitorTextRenderer());
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id == TerminalGuiHandler.GUI_CRAFTING_TERMINAL || id == TerminalGuiHandler.GUI_WALL_CRAFTING_TERMINAL
            || id == TerminalGuiHandler.GUI_WIRELESS_CRAFTING_TERMINAL
            || (id >= TerminalGuiHandler.GUI_WALL_CRAFTING_TERMINAL_BASE
                && id < TerminalGuiHandler.GUI_WALL_CRAFTING_TERMINAL_BASE + 6)) {
            return new GuiCraftingTerminal(player, x, y, z);
        }
        if (id == TerminalGuiHandler.GUI_WALL_TERMINAL || id == TerminalGuiHandler.GUI_WIRELESS_TERMINAL
            || (id >= TerminalGuiHandler.GUI_WALL_TERMINAL_BASE
                && id < TerminalGuiHandler.GUI_WALL_TERMINAL_BASE + 6)) {
            return new GuiTerminal(player, x, y, z);
        }
        return null;
    }

    @Override
    public void handleCraftingGridSync(final CraftingGridSyncMessage message) {
        if (message == null) {
            return;
        }
        Runnable action = new Runnable() {

            @Override
            public void run() {
                Minecraft mc = Minecraft.getMinecraft();
                if (mc == null || !(mc.currentScreen instanceof GuiCraftingTerminal)) {
                    return;
                }
                GuiCraftingTerminal gui = (GuiCraftingTerminal) mc.currentScreen;
                if (gui.matchesCraftingTerminal(message.getX(), message.getY(), message.getZ())) {
                    gui.handleGridMessage(message);
                }
            }
        };
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            action.run();
        } else {
            mc.func_152344_a(action);
        }
    }
}
