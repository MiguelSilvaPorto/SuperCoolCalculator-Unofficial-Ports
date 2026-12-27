package io.github.miguelsilvaporto.sccport.proxy;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidListMessage;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidNetwork;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalDeltaMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalLayoutSyncMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalListMessage;

/** Server side proxy; never loads client-only classes. */
public class CommonProxy {

    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return null;
    }

    /** Opens the controller window on the client; the dedicated server has no screen to open. */
    public void openCalculatorControllerGui(World world, int x, int y, int z) {}

    public void handleTerminalList(TerminalListMessage message) {}

    public void handleTerminalDelta(TerminalDeltaMessage message) {}

    public void handleTerminalLayout(TerminalLayoutSyncMessage message) {}

    public void handleTerminalFluidList(TerminalFluidListMessage message) {}

    public void preInit() {
        TerminalFluidNetwork.register();
    }
}
