/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Opens the cosmos windows; adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/SccRegistry menus and cosmos/SkySensorBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.IGuiHandler;

/** Server containers and (through the proxy) client screens of this package. */
public class CosmosGuiHandler implements IGuiHandler {

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (player == null || world == null || world.isRemote) {
            return null;
        }
        if (id == CosmosMod.GUI_SKY_SENSOR) {
            if (world.blockExists(x, y, z) && world.getBlock(x, y, z) instanceof BlockSkySensor) {
                return new ContainerSkySensor(player.inventory, world, x, y, z);
            }
            return null;
        }
        if (id == CosmosMod.GUI_CHRONO_DIAL) {
            if (world.blockExists(x, y, z) && world.getBlock(x, y, z) instanceof BlockChronoDial) {
                return new ContainerChronoDial(player.inventory, world, x, y, z);
            }
            return null;
        }
        if (id == CosmosMod.GUI_OBSERVATORY) {
            if (world.blockExists(x, y, z) && world.getBlock(x, y, z) instanceof BlockObservatory) {
                return new ContainerObservatory(player.inventory, world, x, y, z);
            }
            return null;
        }
        if (id == CosmosMod.GUI_PEDESTAL) {
            if (world.blockExists(x, y, z) && world.getBlock(x, y, z) instanceof BlockConstellationPedestal) {
                return new ContainerConstellationPedestal(player.inventory, world, x, y, z);
            }
            return null;
        }
        if (id == CosmosMod.GUI_PLANETARIUM) {
            if (world.blockExists(x, y, z) && world.getBlock(x, y, z) instanceof BlockPlanetarium) {
                return new ContainerPlanetarium(player.inventory, world, x, y, z);
            }
            return null;
        }
        return null;
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return CosmosMod.proxy == null ? null : CosmosMod.proxy.getClientGuiElement(id, player, world, x, y, z);
    }

    TileEntity tile(World world, int x, int y, int z) {
        return world != null && world.blockExists(x, y, z) ? world.getTileEntity(x, y, z) : null;
    }
}
