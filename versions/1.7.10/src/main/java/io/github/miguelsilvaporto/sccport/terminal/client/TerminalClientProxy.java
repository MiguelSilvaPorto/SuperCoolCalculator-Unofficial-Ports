/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client proxy of the terminal additions: block renderers and GUI screens. Only loaded on
 * the physical client through @SidedProxy.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.client.SolidIcon;
import io.github.miguelsilvaporto.sccport.controller.GuiCalculatorController;
import io.github.miguelsilvaporto.sccport.terminal.BlockMonitor;
import io.github.miguelsilvaporto.sccport.terminal.BlockNetworkAntenna;
import io.github.miguelsilvaporto.sccport.terminal.BlockTerminalPanel;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessReceiver;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessTransmitter;
import io.github.miguelsilvaporto.sccport.terminal.ContainerNetworkAntenna;
import io.github.miguelsilvaporto.sccport.terminal.ContainerRestock;
import io.github.miguelsilvaporto.sccport.terminal.MonitorKind;
import io.github.miguelsilvaporto.sccport.terminal.TerminalCommonProxy;
import io.github.miguelsilvaporto.sccport.terminal.TerminalGuiHandler;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPanelState;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityMonitor;
import io.github.miguelsilvaporto.sccport.terminal.network.CraftingGridSyncMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.MonitorSyncMessage;
import io.github.miguelsilvaporto.sccport.wireless.client.WirelessClientEvents;
import io.github.miguelsilvaporto.sccport.wireless.client.WirelessKeys;
import io.github.miguelsilvaporto.sccport.wireless.network.RemoteControllerMessage;
import io.github.miguelsilvaporto.sccport.wireless.network.TransmitterViewMessage;

/** Client side proxy of scc_terminals. */
@SideOnly(Side.CLIENT)
public class TerminalClientProxy extends TerminalCommonProxy {

    @Override
    public void preInit() {
        super.preInit();
        io.github.miguelsilvaporto.sccport.client.itemmodel.ItemModelClient.register(
            io.github.miguelsilvaporto.sccport.wireless.WirelessItems.WIRELESS_TERMINAL,
            "item/wireless_terminal");
        io.github.miguelsilvaporto.sccport.client.itemmodel.ItemModelClient.register(
            io.github.miguelsilvaporto.sccport.wireless.WirelessItems.WIRELESS_CRAFTING_TERMINAL,
            "item/wireless_crafting_terminal");
        int panelId = RenderingRegistry.getNextAvailableRenderId();
        BlockTerminalPanel.renderId = panelId;
        SolidIcon.register(new TerminalPanelRenderer(panelId));

        int antennaId = RenderingRegistry.getNextAvailableRenderId();
        BlockNetworkAntenna.renderId = antennaId;
        SolidIcon.register(new WirelessBlockRenderer(antennaId, WirelessBlockRenderer.ANTENNA));

        int transmitterId = RenderingRegistry.getNextAvailableRenderId();
        BlockWirelessTransmitter.renderId = transmitterId;
        SolidIcon.register(new WirelessBlockRenderer(transmitterId, WirelessBlockRenderer.TRANSMITTER));

        int receiverId = RenderingRegistry.getNextAvailableRenderId();
        BlockWirelessReceiver.renderId = receiverId;
        SolidIcon.register(new WirelessBlockRenderer(receiverId, WirelessBlockRenderer.RECEIVER));

        int monitorId = RenderingRegistry.getNextAvailableRenderId();
        BlockMonitor.renderId = monitorId;
        SolidIcon.register(new MonitorBlockRenderer(monitorId));

        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityMonitor.class, new MonitorTileRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityCable.class, new CableMonitorRenderer());
        WirelessKeys.init();
        SccLanguage.init();
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(new WirelessClientEvents());
        net.minecraftforge.common.MinecraftForge.EVENT_BUS
            .register(new io.github.miguelsilvaporto.sccport.wireless.client.HotbarLocks());
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id == TerminalGuiHandler.GUI_CRAFTING_TERMINAL || id == TerminalGuiHandler.GUI_WALL_CRAFTING_TERMINAL
            || id == TerminalGuiHandler.GUI_WIRELESS_CRAFTING_TERMINAL
            || (id >= TerminalGuiHandler.GUI_WALL_CRAFTING_TERMINAL_BASE
                && id < TerminalGuiHandler.GUI_WALL_CRAFTING_TERMINAL_BASE + 6)) {
            GuiTerminal window = new GuiCraftingTerminal(player, x, y, z);
            return id == TerminalGuiHandler.GUI_WIRELESS_CRAFTING_TERMINAL ? window.wireless() : window;
        }
        if (id == TerminalGuiHandler.GUI_WALL_TERMINAL || id == TerminalGuiHandler.GUI_WIRELESS_TERMINAL
            || (id >= TerminalGuiHandler.GUI_WALL_TERMINAL_BASE
                && id < TerminalGuiHandler.GUI_WALL_TERMINAL_BASE + 6)) {
            GuiTerminal window = new GuiTerminal(player, x, y, z);
            return id == TerminalGuiHandler.GUI_WIRELESS_TERMINAL ? window.wireless() : window;
        }
        if (id == TerminalGuiHandler.GUI_RESTOCK) {
            return new RestockScreen(new ContainerRestock(player.inventory), player);
        }
        if (id == TerminalGuiHandler.GUI_NETWORK_ANTENNA) {
            return new NetworkAntennaScreen(
                new ContainerNetworkAntenna(player.inventory, world, x, y, z),
                player.inventory);
        }
        if (id == TerminalGuiHandler.GUI_CALCULATOR_MONITOR) {
            return new GuiCalculatorMonitor(player, world, x, y, z, -1);
        }
        if (id >= TerminalGuiHandler.GUI_CALCULATOR_MONITOR_BASE
            && id < TerminalGuiHandler.GUI_CALCULATOR_MONITOR_BASE + 6) {
            return new GuiCalculatorMonitor(
                player,
                world,
                x,
                y,
                z,
                id - TerminalGuiHandler.GUI_CALCULATOR_MONITOR_BASE);
        }
        return null;
    }

    @Override
    public void handleRemoteController(final RemoteControllerMessage message) {
        Minecraft.getMinecraft()
            .func_152344_a(new Runnable() {

                @Override
                public void run() {
                    GuiCalculatorController.receiveRemote(message);
                }
            });
    }

    @Override
    public void handleTransmitterView(final TransmitterViewMessage message) {
        if (message == null || !message.isValid()) {
            return;
        }
        Runnable action = new Runnable() {

            @Override
            public void run() {
                TransmitterScreen.receive(message);
            }
        };
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            action.run();
        } else {
            mc.func_152344_a(action);
        }
    }

    @Override
    public void handleMonitorSync(final MonitorSyncMessage message) {
        if (message == null) {
            return;
        }
        Runnable action = new Runnable() {

            @Override
            public void run() {
                applyMonitorSync(message);
            }
        };
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            action.run();
        } else {
            mc.func_152344_a(action);
        }
    }

    private static void applyMonitorSync(MonitorSyncMessage message) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.theWorld == null || message == null || !message.isValid()) {
            return;
        }
        World world = mc.theWorld;
        int x = message.getX();
        int y = message.getY();
        int z = message.getZ();
        if (!world.blockExists(x, y, z)) {
            return;
        }
        NBTTagCompound tag = message.getState();
        MonitorKind kind = MonitorKind.byId(message.getKind());
        if (message.getSide() < 0) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (!(tile instanceof TileEntityMonitor)) {
                return;
            }
            TileEntityMonitor monitor = (TileEntityMonitor) tile;
            if (monitor.monitorKind() != kind) {
                return;
            }
            if (kind == MonitorKind.STORAGE) {
                monitor.monitorState()
                    .readDisplayFromNBT(tag);
            } else if (kind == MonitorKind.CALCULATOR) {
                monitor.calculatorState()
                    .readDisplayFromNBT(tag);
            }
            return;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityCable)) {
            return;
        }
        TerminalPanelState panel = ((TileEntityCable) tile).getPanel(message.getSide());
        if (panel == null || panel.monitorKind() != kind) {
            return;
        }
        if (kind == MonitorKind.STORAGE && panel.monitorState() != null) {
            panel.monitorState()
                .readDisplayFromNBT(tag);
        } else if (kind == MonitorKind.CALCULATOR && panel.calculatorState() != null) {
            panel.calculatorState()
                .readDisplayFromNBT(tag);
        }
    }

    @Override
    public void handleReserved(io.github.miguelsilvaporto.sccport.terminal.network.ReservedMessage message) {
        io.github.miguelsilvaporto.sccport.order.client.ReservedClient
            .accept(message.getX(), message.getY(), message.getZ(), message.getAmounts());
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
