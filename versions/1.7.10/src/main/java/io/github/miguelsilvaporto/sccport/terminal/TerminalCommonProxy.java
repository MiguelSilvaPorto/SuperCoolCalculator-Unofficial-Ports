/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server side proxy of the terminal additions; never loads client-only classes.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.terminal.network.CraftingGridSyncMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.MonitorSyncMessage;
import io.github.miguelsilvaporto.sccport.wireless.network.TransmitterViewMessage;

public class TerminalCommonProxy {

    public void preInit() {}

    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return null;
    }

    public void handleCraftingGridSync(CraftingGridSyncMessage message) {}

    public void handleReserved(io.github.miguelsilvaporto.sccport.terminal.network.ReservedMessage message) {}

    public void handleMonitorSync(MonitorSyncMessage message) {}

    public void handleRemoteController(
        io.github.miguelsilvaporto.sccport.wireless.network.RemoteControllerMessage message) {}

    public void handleTransmitterView(TransmitterViewMessage message) {}
}
