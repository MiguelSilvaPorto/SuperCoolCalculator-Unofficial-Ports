package io.github.miguelsilvaporto.sccport;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.IGuiHandler;
import io.github.miguelsilvaporto.sccport.block.ConnectorLookup;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageTerminal;
import io.github.miguelsilvaporto.sccport.block.TileEntityTransferCalculator;
import io.github.miguelsilvaporto.sccport.client.GuiConnector;
import io.github.miguelsilvaporto.sccport.client.ProcessingCalculatorScreen;
import io.github.miguelsilvaporto.sccport.client.TransferCalculatorScreen;
import io.github.miguelsilvaporto.sccport.forge.ContainerStarAnvil;
import io.github.miguelsilvaporto.sccport.forge.ContainerStarForge;
import io.github.miguelsilvaporto.sccport.forge.TileEntityStarAnvil;
import io.github.miguelsilvaporto.sccport.forge.TileEntityStarForge;
import io.github.miguelsilvaporto.sccport.processing.ProcessingCalculatorMenu;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.sky.ContainerSkyHarvester;
import io.github.miguelsilvaporto.sccport.sky.ContainerStarQuarry;
import io.github.miguelsilvaporto.sccport.sky.Sky;
import io.github.miguelsilvaporto.sccport.sky.TileEntitySkyHarvester;
import io.github.miguelsilvaporto.sccport.sky.TileEntityStarQuarry;
import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;
import io.github.miguelsilvaporto.sccport.transfer.TransferCalculatorMenu;

/**
 * Opens the windows of the mod. GUI ids 0..5 are connector parts on the sides of a cable,
 * id 6 is a standalone connector block, {@link SccPort#GUI_TERMINAL} is the terminal and
 * {@link SccPort#GUI_TRANSFER} is the Transfer Calculator.
 */
public class GuiHandler implements IGuiHandler {

    public static final int BASE = 0;
    public static final int MAX_ID = BASE + ConnectorLookup.STANDALONE;

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id == SccPort.GUI_TERMINAL) {
            if (!(player instanceof EntityPlayerMP) || world == null
                || world.isRemote
                || !(world.getTileEntity(x, y, z) instanceof TileEntityStorageTerminal)) {
                return null;
            }
            return new ContainerTerminal(player, world, x, y, z, true);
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
        if (id == SccPort.GUI_PROCESSING) {
            if (player == null || world == null || world.isRemote) {
                return null;
            }
            if (!(world.getTileEntity(x, y, z) instanceof TileEntityProcessingCalculator)) {
                return null;
            }
            return new ProcessingCalculatorMenu(player, world, x, y, z);
        }
        if (id == Sky.GUI_SKY_HARVESTER) {
            if (player == null || world == null) {
                return null;
            }
            TileEntity tile = world.getTileEntity(x, y, z);
            if (!(tile instanceof TileEntitySkyHarvester)) {
                return null;
            }
            return new ContainerSkyHarvester(player, (TileEntitySkyHarvester) tile);
        }
        if (id == Sky.GUI_STAR_QUARRY) {
            if (player == null || world == null) {
                return null;
            }
            TileEntity tile = world.getTileEntity(x, y, z);
            if (!(tile instanceof TileEntityStarQuarry)) {
                return null;
            }
            return new ContainerStarQuarry(player, (TileEntityStarQuarry) tile);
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
            return SccPort.proxy.getClientGuiElement(id, player, world, x, y, z);
        }
        if (id == SccPort.GUI_TRANSFER) {
            if (player == null || world == null) {
                return null;
            }
            TransferCalculatorMenu menu = new TransferCalculatorMenu(player, world, x, y, z);
            return new TransferCalculatorScreen(menu, player.inventory);
        }
        if (id == SccPort.GUI_STAR_ANVIL || id == SccPort.GUI_STAR_FORGE
            || id == Sky.GUI_SKY_HARVESTER
            || id == Sky.GUI_STAR_QUARRY) {
            return SccPort.proxy == null ? null : SccPort.proxy.getClientGuiElement(id, player, world, x, y, z);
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
        if (world.getBlock(x, y, z) instanceof io.github.miguelsilvaporto.sccport.vault.BlockVaultStorage) {
            return new io.github.miguelsilvaporto.sccport.vault.client.GuiVaultStorage(
                player.inventory,
                world,
                x,
                y,
                z);
        }
        return new GuiConnector(player.inventory, world, x, y, z, id - BASE);
    }
}
