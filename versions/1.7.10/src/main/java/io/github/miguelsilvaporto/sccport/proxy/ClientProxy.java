package io.github.miguelsilvaporto.sccport.proxy;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.terminal.client.GuiTerminal;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalListMessage;

/** Client side GUI factory and list message bridge. */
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
    public void handleTerminalList(TerminalListMessage message) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null) {
            return;
        }
        if (!(mc.currentScreen instanceof GuiTerminal)) {
            return;
        }
        GuiTerminal gui = (GuiTerminal) mc.currentScreen;
        if (!gui.matchesTerminal(message.getX(), message.getY(), message.getZ())) {
            return;
        }
        gui.handleListMessage(message);
    }
}
