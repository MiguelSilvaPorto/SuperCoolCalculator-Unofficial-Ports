package io.github.miguelsilvaporto.sccport;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.IGuiHandler;
import io.github.miguelsilvaporto.sccport.block.ConnectorLookup;
import io.github.miguelsilvaporto.sccport.block.TileEntityTransferCalculator;
import io.github.miguelsilvaporto.sccport.client.GuiConnector;
import io.github.miguelsilvaporto.sccport.client.ProcessingCalculatorScreen;
import io.github.miguelsilvaporto.sccport.client.TransferCalculatorScreen;
import io.github.miguelsilvaporto.sccport.processing.ProcessingCalculatorMenu;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.terminal.TerminalGuiHandler;
import io.github.miguelsilvaporto.sccport.transfer.TransferCalculatorMenu;

/**
 * Opens the windows of the mod. GUI ids 0..5 are connector parts on the sides of a cable,
 * id 6 is a standalone connector block, {@link SccPort#GUI_TERMINAL} is the terminal and
 * {@link SccPort#GUI_TRANSFER} is the Transfer Calculator.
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
        if (id == SccPort.GUI_TRANSFER) {
            if (player == null || world == null || world.isRemote) {
                return null;
            }
            if (!(world.getTileEntity(x, y, z) instanceof TileEntityTransferCalculator)) {
                return null;
            }
            return new TransferCalculatorMenu(player, world, x, y, z);
        }
        if (id == SccPort.GUI_PROCESSING) {
            if (player == null || world == null || world.isRemote) {
                return null;
            }
            if (!(world.getTileEntity(x, y, z) instanceof TileEntityProcessingCalculator)) {
                return null;
            }
            return new ProcessingCalculatorMenu(player, world, x, y, z);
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
        if (id == SccPort.GUI_TRANSFER) {
            if (player == null || world == null) {
                return null;
            }
            TransferCalculatorMenu menu = new TransferCalculatorMenu(player, world, x, y, z);
            return new TransferCalculatorScreen(menu, player.inventory);
        }
        if (id == SccPort.GUI_PROCESSING) {
            if (player == null || world == null) {
                return null;
            }
            ProcessingCalculatorMenu menu = new ProcessingCalculatorMenu(player, world, x, y, z);
            return new ProcessingCalculatorScreen(menu, player.inventory);
        }
        if (player == null || world == null || id < BASE || id > MAX_ID) {
            return null;
        }
        return new GuiConnector(player.inventory, world, x, y, z, id - BASE);
    }
}
