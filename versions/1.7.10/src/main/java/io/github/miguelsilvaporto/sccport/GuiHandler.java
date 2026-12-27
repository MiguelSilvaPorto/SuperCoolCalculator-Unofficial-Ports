package io.github.miguelsilvaporto.sccport;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.IGuiHandler;
import io.github.miguelsilvaporto.sccport.block.ConnectorLookup;
import io.github.miguelsilvaporto.sccport.client.GuiConnector;
import io.github.miguelsilvaporto.sccport.forge.ContainerStarAnvil;
import io.github.miguelsilvaporto.sccport.forge.ContainerStarForge;
import io.github.miguelsilvaporto.sccport.forge.TileEntityStarAnvil;
import io.github.miguelsilvaporto.sccport.forge.TileEntityStarForge;
import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.terminal.TerminalGuiHandler;

/**
 * Opens the windows of the mod. GUI ids 0..5 are connector parts on the sides of a cable,
 * id 6 is a standalone connector block, {@link SccPort#GUI_TERMINAL} is the terminal.
 */
public class GuiHandler implements IGuiHandler {

    public static final int BASE = 0;
    public static final int MAX_ID = BASE + ConnectorLookup.STANDALONE;

    private final TerminalGuiHandler terminal = new TerminalGuiHandler();

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id == SccPort.GUI_TERMINAL) {
            return terminal.getServerGuiElement(id, player, world, x, y, z);
        }
        if (id == SccPort.GUI_STAR_ANVIL) {
            if (player == null || world == null) {
                return null;
            }
            TileEntity tile = world.getTileEntity(x, y, z);
            if (!(tile instanceof TileEntityStarAnvil)) {
                return null;
            }
            return new ContainerStarAnvil(player.inventory, (TileEntityStarAnvil) tile, world, x, y, z);
        }
        if (id == SccPort.GUI_STAR_FORGE) {
            if (player == null || world == null) {
                return null;
            }
            TileEntity tile = world.getTileEntity(x, y, z);
            if (!(tile instanceof TileEntityStarForge)) {
                return null;
            }
            return new ContainerStarForge(player.inventory, (TileEntityStarForge) tile, world, x, y, z);
        }
        if (player == null || world == null || id < BASE || id > MAX_ID) {
            return null;
        }
        int encodedSide = id - BASE;
        ConnectorRef ref = ConnectorLookup.find(world, x, y, z, encodedSide);
        if (ref == null) {
            return null;
        }
        return new ContainerConnector(player.inventory, world, x, y, z, encodedSide);
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id == SccPort.GUI_TERMINAL) {
            return terminal.getClientGuiElement(id, player, world, x, y, z);
        }
        if (id == SccPort.GUI_STAR_ANVIL || id == SccPort.GUI_STAR_FORGE) {
            return SccPort.proxy == null ? null : SccPort.proxy.getClientGuiElement(id, player, world, x, y, z);
        }
        if (player == null || world == null || id < BASE || id > MAX_ID) {
            return null;
        }
        return new GuiConnector(player.inventory, world, x, y, z, id - BASE);
    }
}
